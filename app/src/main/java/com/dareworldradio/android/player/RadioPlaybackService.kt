// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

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
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.domain.metadata.NowPlayingMetadataParser
import com.dareworldradio.android.domain.metadata.ParsedNowPlaying
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.dareworldradio.android.DareRadioApp
import com.dareworldradio.android.MainActivity
import com.dareworldradio.android.domain.model.AppExitBehavior
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

/**
 * Background Media3 playback service supporting:
 * - Screen-off foreground playback with WAKE_MODE_NETWORK and resilient live-stream buffering
 * - Reliable Lock-screen, Notification & Bluetooth AVRCP controls (Next/Previous/Play/Pause)
 *   even while the phone screen is locked or after a transient stream stall/error
 * - Explicit Android AudioFocus handling for phone calls with configurable auto-resume
 * - Real 10-band DSP Equalizer, Preamp, Bass Boost, Virtual Surround, Loudness, ALC, plus
 *   PCM Balance & Mono/Stereo processing that works seamlessly over Bluetooth & screen-off
 * - Configurable full shutdown on app exit ([AppExitBehavior.STOP_ON_EXIT])
 * - Optional automatic stop on Bluetooth headphone disconnect
 */
@OptIn(UnstableApi::class)
class RadioPlaybackService : MediaSessionService() {

    private val serviceExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("RadioPlaybackService", "Unhandled coroutine error caught safely", throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + serviceExceptionHandler)

    private var icyPollerJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var bluetoothAudioMonitor: BluetoothAudioMonitor? = null
    private val audioEffectsController = AudioEffectsController()
    private val radioAudioDspProcessor = RadioAudioDspProcessor()

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var pausedByTransientFocusLoss: Boolean = false
    private var isInternalFocusPause: Boolean = false
    private var isDucked: Boolean = false

    private var currentExitBehavior: AppExitBehavior = AppExitBehavior.CONTINUE_IN_BACKGROUND
    private var autoResumeAfterCall: Boolean = true
    private var fadeOnPlayStopEnabled: Boolean = true
    @Volatile
    private var showSongMetadata: Boolean = true
    @Volatile
    private var activeStationUuid: String = ""
    @Volatile
    private var liveParsedMetadata: ParsedNowPlaying = ParsedNowPlaying.EMPTY

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val player = exoPlayer ?: return@OnAudioFocusChangeListener
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if ((player.playWhenReady || isPlayerActive()) && player.mediaItemCount > 0) {
                    pausedByTransientFocusLoss = true
                    isInternalFocusPause = true
                    try {
                        player.playWhenReady = false
                    } finally {
                        isInternalFocusPause = false
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (player.playWhenReady) {
                    isDucked = true
                    fadeInJob?.cancel()
                    player.volume = minOf(0.25f, targetPlaybackVolume * 0.35f)
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                if (isDucked) {
                    isDucked = false
                    player.volume = targetPlaybackVolume
                }
                if (pausedByTransientFocusLoss) {
                    pausedByTransientFocusLoss = false
                    if (autoResumeAfterCall && player.mediaItemCount > 0) {
                        // Reconnect cleanly to the live stream edge after phone call ends
                        if (player.isCurrentMediaItemLive ||
                            player.playbackState == Player.STATE_IDLE ||
                            player.playbackState == Player.STATE_ENDED ||
                            player.playerError != null
                        ) {
                            player.seekToDefaultPosition()
                        }
                        player.prepare()
                        player.playWhenReady = true
                        startSoftFadeIn(player)
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                pausedByTransientFocusLoss = false
                isDucked = false
                fadeInJob?.cancel()
                player.volume = targetPlaybackVolume
                isInternalFocusPause = true
                try {
                    player.playWhenReady = false
                } finally {
                    isInternalFocusPause = false
                }
            }
        }
    }

    @Volatile
    private var targetPlaybackVolume: Float = DEFAULT_SAFE_PLAYBACK_VOLUME
    private var fadeInJob: kotlinx.coroutines.Job? = null

    private fun startSoftFadeIn(player: ExoPlayer) {
        if (isDucked) return
        fadeInJob?.cancel()
        val initialTarget = targetPlaybackVolume.coerceIn(0f, 1.0f)
        if (!fadeOnPlayStopEnabled || initialTarget <= 0.01f) {
            player.volume = initialTarget
            return
        }
        player.volume = (initialTarget * 0.20f).coerceAtLeast(0.02f)
        fadeInJob = serviceScope.launch {
            val steps = 8
            val stepMs = 40L
            for (i in 1..steps) {
                kotlinx.coroutines.delay(stepMs)
                if (isDucked || !player.playWhenReady) break
                val liveTarget = targetPlaybackVolume.coerceIn(0f, 1.0f)
                val fraction = i.toFloat() / steps.toFloat()
                player.volume = (liveTarget * (0.20f + 0.80f * fraction)).coerceAtMost(liveTarget)
            }
            if (!isDucked) {
                player.volume = targetPlaybackVolume.coerceIn(0f, 1.0f)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                activeStationUuid = currentStationUuid()
                exoPlayer?.let { startSoftFadeIn(it) }
                startLiveIcyPollerForCurrentMedia()
            } else {
                icyPollerJob?.cancel()
            }
            notifyMonitorPlaybackState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                icyPollerJob?.cancel()
            }
            notifyMonitorPlaybackState()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            // Software 32-bit float PCM DSP (RadioAudioDspProcessor) handles all EQ & tone effects cleanly
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            exoPlayer?.let { p ->
                if (!isDucked) {
                    // 4.6.5 FIX: Never leave ExoPlayer stuck at 15% volume across seamless transitions
                    // or when soft fade-in is disabled.
                    if (fadeOnPlayStopEnabled) {
                        if (p.isPlaying) {
                            startSoftFadeIn(p)
                        } else {
                            p.volume = (targetPlaybackVolume * 0.20f).coerceAtLeast(0.02f)
                        }
                    } else {
                        fadeInJob?.cancel()
                        p.volume = targetPlaybackVolume.coerceIn(0f, 1.0f)
                    }
                }
            }
            icyPollerJob?.cancel()
            activeStationUuid = mediaItem?.mediaId.orEmpty()
            liveParsedMetadata = ParsedNowPlaying.EMPTY
            emitLiveMetadata(
                stationUuid = activeStationUuid,
                parsed = ParsedNowPlaying.EMPTY,
                unavailable = false,
            )
        }

        override fun onMetadata(metadata: Metadata) {
            if (!showSongMetadata) {
                liveParsedMetadata = ParsedNowPlaying.EMPTY
                emitLiveMetadata(activeStationUuid.ifBlank { currentStationUuid() }, ParsedNowPlaying.EMPTY, unavailable = false)
                return
            }
            runCatching {
                val stationName = exoPlayer?.currentMediaItem?.mediaMetadata?.station?.toString()
                    ?: exoPlayer?.currentMediaItem?.mediaMetadata?.title?.toString()
                    ?: ""
                val stationUuid = currentStationUuid().also { if (it.isNotBlank()) activeStationUuid = it }
                var icyTitle: String? = null
                var id3Title: String? = null
                var id3Artist: String? = null
                for (i in 0 until metadata.length()) {
                    when (val entry = metadata[i]) {
                        is IcyInfo -> if (!entry.title.isNullOrBlank()) icyTitle = entry.title
                        is TextInformationFrame -> {
                            val value = entry.values.firstOrNull()?.trim()
                            if (!value.isNullOrBlank()) {
                                when (entry.id) {
                                    "TIT2" -> id3Title = value
                                    "TPE1" -> id3Artist = value
                                }
                            }
                        }
                    }
                }
                val parsed = NowPlayingMetadataParser.parse(
                    rawNowPlaying = icyTitle,
                    rawArtist = id3Artist,
                    rawTitle = id3Title,
                    stationName = stationName,
                )
                // 4.0.5: Never wipe valid live track metadata with a station-name echo or noisy ICY title
                if (parsed.hasTrackInfo || !liveParsedMetadata.hasTrackInfo) {
                    liveParsedMetadata = parsed
                    emitLiveMetadata(
                        stationUuid = stationUuid,
                        parsed = parsed,
                        unavailable = false,
                    )
                }
            }.onFailure { err ->
                android.util.Log.w("RadioPlaybackService", "onMetadata parse failed safely", err)
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            if (!showSongMetadata) {
                liveParsedMetadata = ParsedNowPlaying.EMPTY
                emitLiveMetadata(activeStationUuid.ifBlank { currentStationUuid() }, ParsedNowPlaying.EMPTY, unavailable = false)
                return
            }
            runCatching {
                val stationName = exoPlayer?.currentMediaItem?.mediaMetadata?.station?.toString()
                    ?: exoPlayer?.currentMediaItem?.mediaMetadata?.title?.toString()
                    ?: ""
                val stationUuid = currentStationUuid().also { if (it.isNotBlank()) activeStationUuid = it }
                val parsed = NowPlayingMetadataParser.parse(
                    rawNowPlaying = (mediaMetadata.title ?: mediaMetadata.displayTitle)?.toString(),
                    rawArtist = mediaMetadata.artist?.toString(),
                    rawTitle = mediaMetadata.title?.toString(),
                    stationName = stationName,
                )
                // 4.0.4/4.0.5: Do NOT wipe valid ICY/ID3 artist+song metadata when Media3 emits a follow-up station-only or empty MediaMetadata update.
                if (parsed.hasTrackInfo || !liveParsedMetadata.hasTrackInfo) {
                    liveParsedMetadata = parsed
                    if (parsed.hasTrackInfo) {
                        emitLiveMetadata(
                            stationUuid = stationUuid,
                            parsed = parsed,
                            unavailable = false,
                        )
                    }
                }
            }.onFailure { err ->
                android.util.Log.w("RadioPlaybackService", "onMediaMetadataChanged parse failed safely", err)
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) {
                pausedByTransientFocusLoss = false
                if (!requestAudioFocus()) {
                    isInternalFocusPause = true
                    try {
                        exoPlayer?.playWhenReady = false
                    } finally {
                        isInternalFocusPause = false
                    }
                    return
                }
                notifyMonitorPlaybackState()
            } else if (!isInternalFocusPause && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                // Explicit user pause/stop: respect user intent, do NOT auto-resume after future calls
                pausedByTransientFocusLoss = false
                abandonAudioFocus()
                bluetoothAudioMonitor?.notifyExplicitUserStop()
            } else {
                notifyMonitorPlaybackState()
            }
        }
    }

    /**
     * Wraps [ExoPlayer] for [MediaSession] so Bluetooth AVRCP headphones/speakers, car multimedia
     * systems, and the Android lock-screen ALWAYS see Next/Previous/Play/Pause as enabled and
     * delegate directly to [RadioPlayerController]'s unlimited unified queue (zero 50/100/500 cap!).
     */
    private class RadioSessionForwardingPlayer(
        private val wrapped: ExoPlayer,
        private val hasMultipleStations: () -> Boolean,
        private val onSeekNextStation: () -> Unit,
        private val onSeekPreviousStation: () -> Unit,
        private val liveMetadataProvider: () -> ParsedNowPlaying,
        private val showMetadataProvider: () -> Boolean,
    ) : ForwardingPlayer(wrapped) {

        override fun getMediaMetadata(): MediaMetadata {
            val base = runCatching { super.getMediaMetadata() }.getOrElse { MediaMetadata.EMPTY }
            val stationName = runCatching {
                (wrapped.currentMediaItem?.mediaMetadata?.station
                    ?: wrapped.currentMediaItem?.mediaMetadata?.title
                    ?: base.station
                    ?: base.title)?.toString().orEmpty()
            }.getOrDefault("")
            if (!showMetadataProvider()) {
                return base.buildUpon()
                    .setTitle(stationName.ifBlank { base.title })
                    .setDisplayTitle(stationName.ifBlank { base.displayTitle })
                    .setArtist(null)
                    .setStation(stationName.ifBlank { base.station })
                    .build()
            }
            val parsed = liveMetadataProvider()
            return if (parsed.hasTrackInfo) {
                val trackTitle = parsed.title.ifBlank { parsed.displayText }
                val artistLine = parsed.artist.ifBlank { stationName }
                base.buildUpon()
                    .setTitle(trackTitle)
                    .setDisplayTitle(parsed.displayText.ifBlank { trackTitle })
                    .setArtist(artistLine)
                    .setSubtitle(stationName.ifBlank { base.subtitle })
                    .setStation(stationName.ifBlank { base.station })
                    .build()
            } else {
                base.buildUpon()
                    .setTitle(stationName.ifBlank { base.title })
                    .setDisplayTitle(stationName.ifBlank { base.displayTitle })
                    .setArtist(null)
                    .setStation(stationName.ifBlank { base.station })
                    .build()
            }
        }

        override fun getAvailableCommands(): Player.Commands {
            val base = super.getAvailableCommands()
            val builder = base.buildUpon()
            if (wrapped.mediaItemCount > 0) {
                builder.add(Player.COMMAND_PLAY_PAUSE)
                builder.add(Player.COMMAND_STOP)
            }
            if (hasMultipleStations() || wrapped.mediaItemCount > 1) {
                builder.add(Player.COMMAND_SEEK_TO_NEXT)
                builder.add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                builder.add(Player.COMMAND_SEEK_TO_PREVIOUS)
                builder.add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            }
            return builder.build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return when (command) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                -> hasMultipleStations() || wrapped.mediaItemCount > 1 || super.isCommandAvailable(command)
                Player.COMMAND_PLAY_PAUSE -> wrapped.mediaItemCount > 0 || super.isCommandAvailable(command)
                else -> super.isCommandAvailable(command)
            }
        }

        override fun hasNextMediaItem(): Boolean = hasMultipleStations() || wrapped.mediaItemCount > 1

        override fun hasPreviousMediaItem(): Boolean = hasMultipleStations() || wrapped.mediaItemCount > 1

        override fun seekToNext() {
            if (hasMultipleStations()) {
                onSeekNextStation()
            } else {
                seekWrappedToOffset(+1)
            }
        }

        override fun seekToNextMediaItem() {
            if (hasMultipleStations()) {
                onSeekNextStation()
            } else {
                seekWrappedToOffset(+1)
            }
        }

        override fun seekToPrevious() {
            if (hasMultipleStations()) {
                onSeekPreviousStation()
            } else {
                seekWrappedToOffset(-1)
            }
        }

        override fun seekToPreviousMediaItem() {
            if (hasMultipleStations()) {
                onSeekPreviousStation()
            } else {
                seekWrappedToOffset(-1)
            }
        }

        override fun play() {
            if (wrapped.mediaItemCount > 0 &&
                (wrapped.playbackState == Player.STATE_IDLE || wrapped.playbackState == Player.STATE_ENDED || wrapped.playerError != null)
            ) {
                wrapped.prepare()
            }
            wrapped.playWhenReady = true
            super.play()
        }

        private fun seekWrappedToOffset(delta: Int) {
            val count = wrapped.mediaItemCount
            if (count <= 0) return
            val current = wrapped.currentMediaItemIndex.coerceIn(0, count - 1)
            val target = Math.floorMod(current + delta, count)
            wrapped.seekToDefaultPosition(target)
            wrapped.prepare()
            wrapped.playWhenReady = true
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Custom renderers factory injecting our real-time PCM Balance + Mono/Stereo processor
        // 4.1.5: Use EXTENSION_RENDERER_MODE_ON and safe fallback to default sink if OEM AudioSink rejects DSP.
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return runCatching {
                    DefaultAudioSink.Builder(context)
                        .setAudioProcessors(arrayOf(radioAudioDspProcessor))
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .build()
                }.getOrElse { err ->
                    android.util.Log.e("RadioPlaybackService", "Custom DSP AudioSink init failed, falling back", err)
                    DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .build()
                }
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        // Resilient HTTP/ICY DataSource with cross-protocol (HTTP <-> HTTPS) redirect support,
        // non-browser User-Agent (avoids SHOUTcast/SonicPanel HTML status page traps), and generous timeouts.
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setUserAgent("DareWorldRadioAndroid/${BuildConfig.VERSION_NAME} (Media3)")
            .setDefaultRequestProperties(mapOf("Icy-MetaData" to "1"))
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(this, httpDataSourceFactory),
            extractorsFactory,
        ).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 4))

        // Resilient buffering profile for live internet radio streams (fewer dropouts on mobile data/Wi-Fi)
        // 4.3.5: Buffer profile from Settings → Playback (Fast 5 s / Balanced 15 s / Stable 30 s).
        // Read once per service start (new value applies from the next playback session).
        val bufferSeconds = readInitialBufferSeconds()
        val minBufferMs = bufferSeconds * 1_000
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ minBufferMs,
                /* maxBufferMs = */ maxOf(minBufferMs * 2, 20_000).coerceAtMost(60_000),
                /* bufferForPlaybackMs = */ if (bufferSeconds <= 5) 1_500 else if (bufferSeconds >= 30) 3_000 else 2_000,
                /* bufferForPlaybackAfterRebufferMs = */ if (bufferSeconds <= 5) 3_000 else if (bufferSeconds >= 30) 6_000 else 4_000,
            )
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        // Wrap around queue continuously so Bluetooth Next/Previous never dead-end while locked
        player.repeatMode = Player.REPEAT_MODE_ALL
        targetPlaybackVolume = mapVolumePercentToExoPlayerGain(readInitialVolumePercent())
        player.volume = targetPlaybackVolume
        player.addListener(playerListener)
        exoPlayer = player

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val forwardingPlayer = RadioSessionForwardingPlayer(
            wrapped = player,
            hasMultipleStations = {
                (application as? DareRadioApp)?.container?.playerController?.hasMultipleInQueue() == true
            },
            onSeekNextStation = {
                serviceScope.launch {
                    (application as? DareRadioApp)?.container?.playerController?.playNextStationAsync()
                }
            },
            onSeekPreviousStation = {
                serviceScope.launch {
                    (application as? DareRadioApp)?.container?.playerController?.playPreviousStationAsync()
                }
            },
            liveMetadataProvider = { liveParsedMetadata },
            showMetadataProvider = { showSongMetadata },
        )
        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controller)
                val playerCommands = base.availablePlayerCommands.buildUpon()
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .add(Player.COMMAND_STOP)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(base.availableSessionCommands)
                    .setAvailablePlayerCommands(playerCommands)
                    .build()
            }
        }

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .build()

        bluetoothAudioMonitor = runCatching {
            BluetoothAudioMonitor(
                context = this,
                isPlaybackActive = { isPlayerActive() },
                onResumeAfterTransientDrop = {
                    val p = exoPlayer
                    if (!pausedByTransientFocusLoss && p != null && p.mediaItemCount > 0 && !p.playWhenReady) {
                        p.prepare()
                        p.play()
                    }
                },
                onStopPlaybackAndService = {
                    if (!pausedByTransientFocusLoss) {
                        stopPlaybackAndService(fromBluetoothDisconnect = true)
                    }
                },
            ).also { it.start() }
        }.onFailure { err ->
            android.util.Log.e("RadioPlaybackService", "BluetoothAudioMonitor init failed", err)
        }.getOrNull()

        observeSettings()
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        // 4.1.5: Guard Android 13-15 ForegroundServiceStartNotAllowedException / SecurityException
        // so starting a station or updating media notification NEVER crashes the app process.
        try {
            super.onUpdateNotification(session, startInForegroundRequired)
        } catch (err: Throwable) {
            android.util.Log.e("RadioPlaybackService", "Notification/foreground update failed safely", err)
        }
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
        val player = exoPlayer
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    private fun currentStationUuid(): String =
        exoPlayer?.currentMediaItem?.mediaId.orEmpty()

    private fun readInitialBufferSeconds(): Int {
        val app = application as? DareRadioApp ?: return 15
        return runCatching {
            runBlocking {
                withTimeoutOrNull(400L) { app.container.settingsRepository.settingsFlow.first().playbackBufferSeconds }
            }
        }.getOrNull()?.let { s -> if (s <= 5) 5 else if (s >= 30) 30 else 15 } ?: 15
    }

    private fun readInitialVolumePercent(): Int {
        val app = application as? DareRadioApp ?: return DEFAULT_PLAYER_VOLUME_PERCENT
        return runCatching {
            runBlocking {
                withTimeoutOrNull(400L) { app.container.settingsRepository.settingsFlow.first().playerVolumePercent }
            }
        }.getOrNull()?.coerceIn(0, 100) ?: DEFAULT_PLAYER_VOLUME_PERCENT
    }

    private fun emitLiveMetadata(stationUuid: String, parsed: ParsedNowPlaying, unavailable: Boolean) {
        _liveMetadataFlow.value = LiveMetadataEvent(
            stationUuid = stationUuid,
            parsed = parsed,
            isMetadataUnavailable = unavailable,
        )
    }

    /**
     * 4.0.5: Lightweight background ICY metadata poller for normal playback (without requiring recording).
     * Complements ExoPlayer's IcyInfo extractor for HTTP/HTTPS streams and detects stations that
     * do not advertise icy-metaint so the UI can show a clear "Station does not send song metadata" note.
     */
    private fun startLiveIcyPollerForCurrentMedia() {
        icyPollerJob?.cancel()
        if (!showSongMetadata) return
        val item = exoPlayer?.currentMediaItem ?: return
        val streamUrl = item.localConfiguration?.uri?.toString().orEmpty()
        if (streamUrl.isBlank() ||
            (!streamUrl.startsWith("http://", ignoreCase = true) && !streamUrl.startsWith("https://", ignoreCase = true)) ||
            streamUrl.contains(".m3u8", ignoreCase = true)
        ) {
            return
        }
        val stationUuid = item.mediaId
        activeStationUuid = stationUuid
        val stationName = (item.mediaMetadata.station ?: item.mediaMetadata.title)?.toString().orEmpty()

        icyPollerJob = serviceScope.launch(Dispatchers.IO) {
            try {
                delay(1500L)
                while (isActive && showSongMetadata) {
                    // 4.3.5 FIX: Read @Volatile activeStationUuid instead of touching ExoPlayer on Dispatchers.IO!
                    // Accessing ExoPlayer.currentMediaItem from a background thread throws IllegalStateException
                    // ("Player is accessed on the wrong thread"), which crashed the app 1.5s after playback started.
                    if (activeStationUuid != stationUuid) break
                    val probe = runCatching { probeSingleIcyMetadata(streamUrl) }.getOrNull()
                    if (!isActive || !showSongMetadata || activeStationUuid != stationUuid) break
                    if (probe == null || !probe.first) {
                        if (!liveParsedMetadata.hasTrackInfo) {
                            emitLiveMetadata(stationUuid, ParsedNowPlaying.EMPTY, unavailable = true)
                        }
                        break
                    }
                    val rawTitle = probe.second
                    if (rawTitle.isNotBlank()) {
                        val parsed = runCatching {
                            NowPlayingMetadataParser.parse(rawNowPlaying = rawTitle, stationName = stationName)
                        }.getOrDefault(ParsedNowPlaying.EMPTY)
                        if (parsed.hasTrackInfo) {
                            liveParsedMetadata = parsed
                            emitLiveMetadata(stationUuid, parsed, unavailable = false)
                        } else if (!liveParsedMetadata.hasTrackInfo) {
                            emitLiveMetadata(stationUuid, ParsedNowPlaying.EMPTY, unavailable = true)
                        }
                    } else if (!liveParsedMetadata.hasTrackInfo) {
                        emitLiveMetadata(stationUuid, ParsedNowPlaying.EMPTY, unavailable = true)
                    }
                    delay(12_000L)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                android.util.Log.w("RadioPlaybackService", "ICY metadata poller exited safely", err)
            }
        }
    }

    override fun onDestroy() {
        icyPollerJob?.cancel()
        abandonAudioFocus()
        audioEffectsController.release()
        bluetoothAudioMonitor?.stop()
        bluetoothAudioMonitor = null
        serviceScope.cancel()
        mediaSession?.release()
        mediaSession = null
        exoPlayer?.run {
            removeListener(playerListener)
            release()
        }
        exoPlayer = null
        super.onDestroy()
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        if (hasAudioFocus) return true
        return runCatching {
            val platformAttrs = PlatformAudioAttributes.Builder()
                .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(platformAttrs)
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            audioFocusRequest = request
            val result = am.requestAudioFocus(request)
            if (result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
                pausedByTransientFocusLoss = true
                hasAudioFocus = false
                return@runCatching false
            }
            hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            hasAudioFocus
        }.onFailure { err ->
            android.util.Log.w("RadioPlaybackService", "AudioFocus request failed, continuing safely", err)
        }.getOrDefault(true)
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
                fadeOnPlayStopEnabled = settings.fadeOnPlayStopEnabled
                // 4.6.5: Apply calibrated in-app player volume (default 70%) immediately without touching system volume
                val newVol = mapVolumePercentToExoPlayerGain(settings.playerVolumePercent)
                val volumeChanged = kotlin.math.abs(newVol - targetPlaybackVolume) > 0.001f
                targetPlaybackVolume = newVol
                if (volumeChanged) {
                    fadeInJob?.cancel()
                }
                if (!isDucked) {
                    exoPlayer?.volume = newVol
                }
                val wasShowingMetadata = showSongMetadata
                showSongMetadata = settings.showSongMetadata
                if (!showSongMetadata) {
                    icyPollerJob?.cancel()
                    liveParsedMetadata = ParsedNowPlaying.EMPTY
                    emitLiveMetadata(activeStationUuid, ParsedNowPlaying.EMPTY, unavailable = false)
                } else if (!wasShowingMetadata && isPlayerActive()) {
                    startLiveIcyPollerForCurrentMedia()
                }
                bluetoothAudioMonitor?.setEnabled(settings.stopOnBluetoothDisconnect)
                // All EQ, Preamp, Bass/Mid/Treble, Bass Boost, Loudness, Surround, Balance & Mono
                // are processed cleanly in our 32-bit float PCM DSP without OEM DynamicsProcessing conflicts.
                radioAudioDspProcessor.updateSettings(settings)
            }
        }
    }

    private fun isPlayerActive(): Boolean {
        val player = exoPlayer ?: return false
        return player.playWhenReady &&
            (player.isPlaying || player.playbackState == Player.STATE_BUFFERING)
    }

    private fun notifyMonitorPlaybackState() {
        val player = exoPlayer
        if (player == null || player.mediaItemCount == 0) {
            bluetoothAudioMonitor?.notifyExplicitUserStop()
            return
        }
        bluetoothAudioMonitor?.notifyPlaybackStateChanged(isPlayerActive())
    }

    private fun stopPlaybackAndService(fromBluetoothDisconnect: Boolean) {
        pausedByTransientFocusLoss = false
        icyPollerJob?.cancel()
        activeStationUuid = ""
        liveParsedMetadata = ParsedNowPlaying.EMPTY
        abandonAudioFocus()
        bluetoothAudioMonitor?.notifyExplicitUserStop()
        exoPlayer?.let { player ->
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

    data class LiveMetadataEvent(
        val stationUuid: String = "",
        val parsed: ParsedNowPlaying = ParsedNowPlaying.EMPTY,
        val isMetadataUnavailable: Boolean = false,
    )

    companion object {
        const val ACTION_STOP_AND_EXIT = "com.dareworldradio.android.action.STOP_AND_EXIT"
        const val DEFAULT_PLAYER_VOLUME_PERCENT = 70
        const val DEFAULT_SAFE_PLAYBACK_VOLUME = 0.70f

        /**
         * Maps the 0..100 in-app volume slider onto ExoPlayer/AudioTrack linear gain (0.0..1.0)
         * cleanly without digital clipping (100% == exact 1.0f unity gain, 0% == silent).
         * - 30% -> 0.30f (-10.5 dB, quiet)
         * - 50% -> 0.50f (-6.0 dB, moderate)
         * - 70% -> 0.70f (-3.1 dB, normal & clear; 2x power vs old 50% default)
         * - 100% -> 1.00f (0.0 dB, full clean output with zero distortion)
         */
        fun mapVolumePercentToExoPlayerGain(percent: Int): Float {
            val clamped = percent.coerceIn(0, 100)
            return clamped / 100f
        }

        private val _liveMetadataFlow = MutableStateFlow(LiveMetadataEvent())
        val liveMetadataFlow: StateFlow<LiveMetadataEvent> = _liveMetadataFlow.asStateFlow()

        /**
         * Probes a single ICY metadata block (~16 KB) from an HTTP/HTTPS stream without keeping
         * a permanent duplicate audio stream open. Returns (hasIcyMetaInt, streamTitle).
         */
        fun probeSingleIcyMetadata(streamUrl: String): Pair<Boolean, String> {
            val conn = (URL(streamUrl).openConnection() as? HttpURLConnection) ?: return false to ""
            return try {
                conn.requestMethod = "GET"
                conn.connectTimeout = 6_000
                conn.readTimeout = 6_000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("Icy-MetaData", "1")
                conn.setRequestProperty("User-Agent", "DareWorldRadio/${BuildConfig.VERSION_NAME}")
                val code = conn.responseCode
                if (code !in 200..299) return false to ""
                val metaInt = conn.getHeaderField("icy-metaint")?.trim()?.toIntOrNull() ?: 0
                if (metaInt <= 0 || metaInt > 1024 * 1024) return false to ""

                conn.inputStream.use { input ->
                    val skipBuf = ByteArray(minOf(16384, metaInt))
                    var remaining = metaInt
                    while (remaining > 0) {
                        val n = input.read(skipBuf, 0, minOf(skipBuf.size, remaining))
                        if (n <= 0) return true to ""
                        remaining -= n
                    }
                    val lenByte = input.read()
                    if (lenByte <= 0) return true to ""
                    val metaLen = lenByte * 16
                    val metaBuf = ByteArray(metaLen)
                    var offset = 0
                    while (offset < metaLen) {
                        val n = input.read(metaBuf, offset, metaLen - offset)
                        if (n <= 0) break
                        offset += n
                    }
                    val payload = String(metaBuf, 0, offset, Charsets.UTF_8).trimEnd('\u0000')
                    val marker = "StreamTitle='"
                    val start = payload.indexOf(marker, ignoreCase = true)
                    if (start < 0) return true to ""
                    val end = payload.indexOf("';", start + marker.length)
                    val title = if (end > start) {
                        payload.substring(start + marker.length, end).trim()
                    } else {
                        payload.substring(start + marker.length).trimEnd('\'', ';', ' ')
                    }
                    true to title
                }
            } finally {
                runCatching { conn.disconnect() }
            }
        }
    }
}
