package com.dareworldradio.android.player

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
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
 * - Bluetooth / wired headset media button events
 * - Configurable full shutdown on app exit ([AppExitBehavior.STOP_ON_EXIT])
 * - Optional automatic stop of playback and background service on Bluetooth headphone disconnect
 */
class RadioPlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaSession: MediaSession? = null
    private var bluetoothAudioMonitor: BluetoothAudioMonitor? = null
    private var currentExitBehavior: AppExitBehavior = AppExitBehavior.CONTINUE_IN_BACKGROUND

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            notifyMonitorPlaybackState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            notifyMonitorPlaybackState()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                bluetoothAudioMonitor?.notifyExplicitUserStop()
            } else {
                notifyMonitorPlaybackState()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(playerListener)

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
        bluetoothAudioMonitor?.stop()
        bluetoothAudioMonitor = null
        serviceScope.cancel()
        mediaSession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun observeSettings() {
        val app = application as? DareRadioApp ?: return
        serviceScope.launch {
            app.container.settingsRepository.settingsFlow.collect { settings ->
                currentExitBehavior = settings.exitBehavior
                bluetoothAudioMonitor?.setEnabled(settings.stopOnBluetoothDisconnect)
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
