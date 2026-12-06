package com.dareworldradio.android.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.dareworldradio.android.DareRadioApp
import com.dareworldradio.android.MainActivity
import com.dareworldradio.android.domain.model.AppExitBehavior
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Background Media3 playback service supporting:
 * - Screen-off foreground playback with WAKE_MODE_NETWORK
 * - Lock-screen & notification media controls (Play/Stop, Next/Previous)
 * - Explicit Android AudioFocus handling for phone calls with configurable auto-resume
 *   (privacy-friendly: uses standard AudioFocus without requiring READ_PHONE_STATE)
 * - Hardware Equalizer (8 presets + 5 manual bands) and Automatic Level Control (ALC)
 * - Configurable full shutdown on app exit ([AppExitBehavior.STOP_ON_EXIT])
 * - Optional automatic stop of playback and background service on Bluetooth headphone disconnect
 */
@OptIn(UnstableApi::class)
class RadioPlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var bluetoothAudioMonitor: BluetoothAudioMonitor? = null
    private val audioEffectsController = AudioEffectsController()

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var pausedByTransientFocusLoss: Boolean = false
    private var isDucked: Boolean = false

    private var currentExitBehavior: AppExitBehavior = AppExitBehavior.CONTINUE_IN_BACKGROUND
    private var autoResumeAfterCall: Boolean = true

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val player = exoPlayer ?: return@OnAudioFocusChangeListener
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (player.playWhenReady && player.mediaItemCount > 0) {
                    pausedByTransientFocusLoss = true
                    player.playWhenReady = false
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (player.playWhenReady) {
                    isDucked = true
                    player.volume = 0.25f
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (isDucked) {
                    isDucked = false
                    player.volume = 1.0f
                }
                if (pausedByTransientFocusLoss) {
                    pausedByTransientFocusLoss = false
                    if (autoResumeAfterCall && player.mediaItemCount > 0) {
                        // Re-prepare live stream cleanly after phone call so playback never stalls on stale buffer
                        player.prepare()
                        player.playWhenReady = true
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                pausedByTransientFocusLoss = false
                isDucked = false
                player.volume = 1.0f
                player.playWhenReady = false
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                exoPlayer?.audioSessionId?.let { audioEffectsController.attachToAudioSession(it) }
            }
            notifyMonitorPlaybackState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) {
                exoPlayer?.audioSessionId?.let { audioEffectsController.attachToAudioSession(it) }
            }
            notifyMonitorPlaybackState()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            audioEffectsController.attachToAudioSession(audioSessionId)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) {
                pausedByTransientFocusLoss = false
                if (!requestAudioFocus()) {
                    exoPlayer?.playWhenReady = false
                    return
                }
                notifyMonitorPlaybackState()
            } else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                pausedByTransientFocusLoss = false
                abandonAudioFocus()
                bluetoothAudioMonitor?.notifyExplicitUserStop()
            } else {
                notifyMonitorPlaybackState()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Explicit AudioFocus managed via AudioFocusRequest so phone-call auto-resume setting is honored
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(playerListener)
        exoPlayer = player
        audioEffectsController.attachToAudioSession(player.audioSessionId)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        bluetoothAudioMonitor = BluetoothAudioMonitor(
            context = this,
            isPlaybackActive = { isPlayerActive() },
            onResumeAfterTransientDrop = {
                val p = mediaSession?.player
                if (p != null && p.mediaItemCount > 0 && !p.playWhenReady) {
                    p.play()
                }
            },
            onStopPlaybackAndService = {
                stopPlaybackAndService(fromBluetoothDisconnect = true)
            },
        ).also { it.start() }

        observeSettings()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_AND_EXIT) {
            stopPlaybackAndService(fromBluetoothDisconnect = false)
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (currentExitBehavior == AppExitBehavior.STOP_ON_EXIT) {
            stopPlaybackAndService(fromBluetoothDisconnect = false)
            return
        }
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        abandonAudioFocus()
        audioEffectsController.release()
        bluetoothAudioMonitor?.stop()
        bluetoothAudioMonitor = null
        serviceScope.cancel()
        mediaSession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        super.onDestroy()
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        if (hasAudioFocus) return true
        val platformAttrs = PlatformAudioAttributes.Builder()
            .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(platformAttrs)
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
        audioFocusRequest = request
        val result = am.requestAudioFocus(request)
        hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        audioFocusRequest = null
        hasAudioFocus = false
    }

    private fun observeSettings() {
        val app = application as? DareRadioApp ?: return
        serviceScope.launch {
            app.container.settingsRepository.settingsFlow.collect { settings ->
                currentExitBehavior = settings.exitBehavior
                autoResumeAfterCall = settings.autoResumeAfterCall
                bluetoothAudioMonitor?.setEnabled(settings.stopOnBluetoothDisconnect)
                audioEffectsController.updateSettings(
                    equalizerEnabled = settings.equalizerEnabled,
                    preset = settings.equalizerPreset,
                    customBandsDb = settings.equalizerCustomBandsDb,
                    alcEnabled = settings.alcEnabled,
                )
            }
        }
    }

    private fun isPlayerActive(): Boolean {
        val player = mediaSession?.player ?: return false
        return player.playWhenReady &&
            (player.isPlaying || player.playbackState == Player.STATE_BUFFERING)
    }

    private fun notifyMonitorPlaybackState() {
        val player = mediaSession?.player
        if (player == null || player.mediaItemCount == 0) {
            bluetoothAudioMonitor?.notifyExplicitUserStop()
            return
        }
        bluetoothAudioMonitor?.notifyPlaybackStateChanged(isPlayerActive())
    }

    private fun stopPlaybackAndService(fromBluetoothDisconnect: Boolean) {
        pausedByTransientFocusLoss = false
        abandonAudioFocus()
        bluetoothAudioMonitor?.notifyExplicitUserStop()
        mediaSession?.player?.let { player ->
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
        }
        if (fromBluetoothDisconnect) {
            (application as? DareRadioApp)
                ?.container
                ?.playerController
                ?.notifyStoppedByBluetoothDisconnect()
        }
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    companion object {
        const val ACTION_STOP_AND_EXIT = "com.dareworldradio.android.action.STOP_AND_EXIT"
    }
}
