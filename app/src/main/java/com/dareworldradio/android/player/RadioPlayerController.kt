// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.dareworldradio.android.data.playlist.PlaylistStreamResolver
import com.dareworldradio.android.domain.model.PlaybackStatus
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.domain.model.RadioStation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

/**
 * Application-scoped Media3 controller coordinating:
 * - Background playback via [RadioPlaybackService]
 * - Full MediaItem queue so Lock-Screen / Notification / Bluetooth Next & Previous work natively
 * - Wrapper playlist resolution (.pls, .m3u, .asx, .xspf) while preserving HLS (.m3u8)
 * - Live ICY Now Playing metadata & state restoration after Activity recreation
 * - Configurable auto-reconnect & Sleep Timer countdown
 */
class RadioPlayerController(private val context: Context) {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
                android.util.Log.e("RadioPlayerController", "Unhandled player coroutine error caught safely", throwable)
            },
    )

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    init {
        scope.launch {
            RadioPlaybackService.liveMetadataFlow.collect { event ->
                runCatching { applyLiveMetadataEvent(event) }
                    .onFailure { android.util.Log.w("RadioPlayerController", "Live metadata update failed safely", it) }
            }
        }
    }

    private fun applyLiveMetadataEvent(event: RadioPlaybackService.LiveMetadataEvent) {
                val currentUuid = _playbackState.value.currentStation?.stationUuid.orEmpty()
                if (event.stationUuid.isNotBlank() && currentUuid.isNotBlank() && event.stationUuid != currentUuid) {
                    return
                }
                if (!showSongMetadataEnabled) {
                    _playbackState.update {
                        it.copy(nowPlayingTitle = "", nowPlayingArtist = "", isMetadataUnavailable = false)
                    }
                    return
                }
                if (event.parsed.hasTrackInfo) {
                    _playbackState.update {
                        it.copy(
                            nowPlayingTitle = event.parsed.title,
                            nowPlayingArtist = event.parsed.artist,
                            isMetadataUnavailable = false,
                        )
                    }
                } else if (event.isMetadataUnavailable) {
                    _playbackState.update { cur ->
                        if (cur.nowPlayingTitle.isBlank() && cur.nowPlayingArtist.isBlank()) {
                            cur.copy(isMetadataUnavailable = true)
                        } else {
                            cur
                        }
                    }
                }
            }
        }
    }

    private var mediaController: MediaController? = null
    private var connectJob: Job? = null
    private var playJob: Job? = null
    private var stepJob: Job? = null
    private var prefetchJob: Job? = null
    private var reconnectJob: Job? = null
    private var bufferingWatchdogJob: Job? = null
    private var sleepTimerJob: Job? = null

    private val queueNavigator = StationQueueNavigator()

    @Volatile
    private var isFavoritesQueueActive: Boolean = false
    private var autoReconnectEnabled: Boolean = true
    private var maxReconnectAttempts: Int = MAX_RECONNECT_ATTEMPTS
    private var autoSkipBrokenStationEnabled: Boolean = false
    private var playbackBufferSeconds: Int = 15
    private var showSongMetadataEnabled: Boolean = true
    private var userStopped: Boolean = true
    private var reconnectAttempts: Int = 0
    private val triedStreamUrls: MutableSet<String> = LinkedHashSet()
    private var activeStreamUrl: String = ""
    private var activeStreamSlot: Int = 0
    private var pendingStationToPlay: RadioStation? = null
    private var networkCallbackRegistered: Boolean = false
    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch {
                if (userStopped || !autoReconnectEnabled) return@launch
                val state = _playbackState.value
                if (state.currentStation != null && state.status == PlaybackStatus.ERROR) {
                    reconnectAttempts = 0
                    scheduleReconnectIfAllowed(immediate = true)
                }
            }
        }
    }

    private var onSleepTimerFinishedCallback: (() -> Unit)? = null
    private var onStationStartedCallback: ((RadioStation) -> Unit)? = null
    private var onBluetoothDisconnectStoppedCallback: (() -> Unit)? = null
    private var onBeforePlayLiveStreamCallback: (() -> Unit)? = null

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> {
                    reconnectAttempts = 0
                    reconnectJob?.cancel()
                    bufferingWatchdogJob?.cancel()
                    unregisterNetworkRecoveryCallback()
                }
                Player.STATE_BUFFERING -> {
                    startBufferingWatchdog()
                }
                Player.STATE_ENDED -> {
                    bufferingWatchdogJob?.cancel()
                    if (!userStopped && _playbackState.value.currentStation != null) {
                        if (trySwitchToNextBackupStream()) return
                        if (autoReconnectEnabled) {
                            _playbackState.update {
                                it.copy(
                                    status = PlaybackStatus.ERROR,
                                    errorMessage = "Stream ended unexpectedly",
                                )
                            }
                            scheduleReconnectIfAllowed()
                            return
                        }
                    }
                }
                else -> {
                    bufferingWatchdogJob?.cancel()
                }
            }
            syncStateFromPlayer()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                reconnectAttempts = 0
                reconnectJob?.cancel()
                bufferingWatchdogJob?.cancel()
                unregisterNetworkRecoveryCallback()
            }
            syncStateFromPlayer()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val uuid = mediaItem?.mediaId ?: return
            val matched = queueNavigator.findByUuid(uuid)
                ?: restoreStationFromMediaItem(mediaItem)
                ?: return

            _playbackState.update {
                it.copy(
                    currentStation = matched,
                    nowPlayingTitle = "",
                    nowPlayingArtist = "",
                    errorMessage = null,
                )
            }

            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                onStationStartedCallback?.invoke(matched)
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            applyNowPlayingMetadata(mediaMetadata)
        }

        override fun onTracksChanged(tracks: Tracks) {
            applyLiveAudioTracks(tracks)
        }

        override fun onPlayerError(error: PlaybackException) {
            bufferingWatchdogJob?.cancel()
            if (!userStopped && trySwitchToNextBackupStream()) {
                return
            }
            val message = error.localizedMessage ?: error.errorCodeName
            _playbackState.update {
                it.copy(
                    status = PlaybackStatus.ERROR,
                    errorMessage = message,
                )
            }
            scheduleReconnectIfAllowed()
        }
    }

    fun setAutoReconnect(enabled: Boolean) {
        autoReconnectEnabled = enabled
        if (!enabled) {
            reconnectJob?.cancel()
        }
    }

    fun setMaxReconnectAttempts(attempts: Int) {
        maxReconnectAttempts = attempts.coerceIn(1, 10)
    }

    fun setAutoSkipBrokenStation(enabled: Boolean) {
        autoSkipBrokenStationEnabled = enabled
    }

    fun setPlaybackBufferSeconds(seconds: Int) {
        playbackBufferSeconds = seconds.coerceIn(5, 30)
    }

    fun setShowSongMetadata(enabled: Boolean) {
        showSongMetadataEnabled = enabled
        if (!enabled) {
            _playbackState.update { it.copy(nowPlayingTitle = "", nowPlayingArtist = "") }
        } else {
            mediaController?.mediaMetadata?.let { applyNowPlayingMetadata(it) }
        }
    }

    fun setOnSleepTimerFinished(callback: () -> Unit) {
        onSleepTimerFinishedCallback = callback
    }

    fun setOnStationStarted(callback: (RadioStation) -> Unit) {
        onStationStartedCallback = callback
    }

    fun setOnBluetoothDisconnectStopped(callback: () -> Unit) {
        onBluetoothDisconnectStoppedCallback = callback
    }

    fun setOnBeforePlayLiveStream(callback: () -> Unit) {
        onBeforePlayLiveStreamCallback = callback
    }

    internal fun notifyStoppedByBluetoothDisconnect() {
        userStopped = true
        playJob?.cancel()
        stepJob?.cancel()
        reconnectJob?.cancel()
        bufferingWatchdogJob?.cancel()
        unregisterNetworkRecoveryCallback()
        reconnectAttempts = 0
        pendingStationToPlay = null
        _playbackState.update {
            it.copy(
                status = PlaybackStatus.IDLE,
                nowPlayingTitle = "",
                nowPlayingArtist = "",
                errorMessage = null,
                liveCodec = "",
                liveBitrateKbps = 0,
                liveSampleRateHz = 0,
                liveChannels = 0,
                liveStreamType = "",
                liveDecoderName = "",
                activeStreamSlot = 0,
            )
        }
        onBluetoothDisconnectStoppedCallback?.invoke()
    }

    fun hasMultipleInQueue(): Boolean = queueNavigator.hasMultiple()

    fun currentQueueSize(): Int = queueNavigator.size()

    fun currentQueueIndex(): Int = queueNavigator.currentIndex()

    fun isPlayingFavoritesQueue(): Boolean = isFavoritesQueueActive

    /**
     * Sets a fallback browse queue ONLY when no favorites playback queue is active and
     * playback is idle/empty, so background catalog refreshes or folder switches NEVER
     * overwrite an active Favorites playlist or an active full-catalog session.
     */
    fun setStationQueue(stations: List<RadioStation>) {
        if (stations.isEmpty()) return
        if (isFavoritesQueueActive) return
        if (_playbackState.value.isActive && queueNavigator.size() > 1) return
        queueNavigator.setStaticList(stations)
    }

    /**
     * Sets a fallback full-catalog paged queue when idle so Next/Previous walks through the
     * ENTIRE active filter/country/catalog (1,000+ or 63,000+ stations) without any 50-station cap.
     */
    fun setPagedCatalogFallback(
        totalCount: Int,
        seedStations: List<RadioStation>,
        fetcher: (offset: Int, limit: Int) -> List<RadioStation>,
    ) {
        if (totalCount <= 0 || seedStations.isEmpty()) return
        if (isFavoritesQueueActive) return
        if (_playbackState.value.isActive && queueNavigator.size() > 1) return
        val active = _playbackState.value.currentStation ?: seedStations.first()
        val idx = seedStations.indexOfFirst { it.stationUuid == active.stationUuid }.coerceAtLeast(0)
        queueNavigator.setPagedCatalog(
            totalCount = totalCount,
            activeStation = active,
            activeIndex = idx,
            seedOffset = 0,
            seedStations = seedStations,
            fetcher = fetcher,
        )
        scheduleAdjacentPrefetch()
    }

    /**
     * Live-synchronizes the unlimited unified Favorites playback queue whenever favorites
     * are added, removed, reordered, or re-sorted (zero numeric cap).
     */
    fun updateFavoritesQueue(allSortedFavorites: List<RadioStation>) {
        if (isFavoritesQueueActive) {
            queueNavigator.setStaticList(allSortedFavorites, activeStation = _playbackState.value.currentStation)
        }
    }

    fun connect() {
        val existing = mediaController
        if ((existing != null && existing.isConnected) || connectJob?.isActive == true) return
        if (existing != null && !existing.isConnected) {
            existing.removeListener(playerListener)
            mediaController = null
        }
        connectJob = scope.launch {
            try {
                val sessionToken = SessionToken(
                    context,
                    ComponentName(context, RadioPlaybackService::class.java),
                )
                val controller = MediaController.Builder(context, sessionToken)
                    .setListener(
                        object : MediaController.Listener {
                            override fun onDisconnected(controller: MediaController) {
                                if (mediaController === controller) {
                                    controller.removeListener(playerListener)
                                    mediaController = null
                                }
                            }
                        }
                    )
                    .buildAsync()
                    .await()
                mediaController = controller
                controller.addListener(playerListener)
                syncStateFromPlayer()
                pendingStationToPlay?.let { pending ->
                    pendingStationToPlay = null
                    startPlaybackForStation(pending)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (throwable: Throwable) {
                _playbackState.update {
                    it.copy(
                        status = PlaybackStatus.ERROR,
                        errorMessage = throwable.localizedMessage ?: "MediaController connection error",
                    )
                }
            }
        }
    }

    fun playStation(
        station: RadioStation,
        queueContext: List<RadioStation>? = null,
        isFavoritesQueue: Boolean = false,
    ) {
        if (station.effectiveStreamUrl.isBlank()) return
        if (!queueContext.isNullOrEmpty()) {
            queueNavigator.setStaticList(queueContext, activeStation = station)
            isFavoritesQueueActive = isFavoritesQueue
        } else if (queueNavigator.findByUuid(station.stationUuid) == null) {
            queueNavigator.setStaticList(listOf(station), activeStation = station)
            isFavoritesQueueActive = isFavoritesQueue
        } else {
            queueNavigator.updateActiveStationIfPresent(station)
        }
        startPlaybackForStation(station)
    }

    /**
     * Starts playback within a FULL SQLite-backed catalog/country/category context so
     * Next/Previous steps smoothly across all stations (50 -> 51 -> 100 -> 1000 -> 63,000+ -> 1)
     * without ever wrapping prematurely after 50 stations.
     */
    fun playStationFromPagedCatalog(
        station: RadioStation,
        totalCount: Int,
        activeIndex: Int,
        seedStations: List<RadioStation>,
        fetcher: (offset: Int, limit: Int) -> List<RadioStation>,
    ) {
        if (station.effectiveStreamUrl.isBlank()) return
        isFavoritesQueueActive = false
        queueNavigator.setPagedCatalog(
            totalCount = totalCount,
            activeStation = station,
            activeIndex = activeIndex,
            seedOffset = 0,
            seedStations = seedStations,
            fetcher = fetcher,
        )
        startPlaybackForStation(station)
        scheduleAdjacentPrefetch()
    }

    private fun isSupportedStreamUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("mms://") ||
            lower.startsWith("mmsh://")
    }

    private fun startPlaybackForStation(station: RadioStation) {
        onBeforePlayLiveStreamCallback?.invoke()
        userStopped = false
        reconnectJob?.cancel()
        bufferingWatchdogJob?.cancel()
        unregisterNetworkRecoveryCallback()
        reconnectAttempts = 0
        triedStreamUrls.clear()
        activeStreamSlot = 0
        activeStreamUrl = station.effectiveStreamUrl.trim()
        if (!isSupportedStreamUrl(activeStreamUrl)) {
            _playbackState.update {
                it.copy(
                    currentStation = station,
                    status = PlaybackStatus.ERROR,
                    errorMessage = "Invalid or unsupported stream URL",
                )
            }
            return
        }
        triedStreamUrls.add(activeStreamUrl.lowercase())
        playJob?.cancel()

        _playbackState.update {
            it.copy(
                currentStation = station,
                status = PlaybackStatus.CONNECTING,
                nowPlayingTitle = "",
                nowPlayingArtist = "",
                errorMessage = null,
                liveCodec = "",
                liveBitrateKbps = 0,
                liveSampleRateHz = 0,
                liveChannels = 0,
                liveStreamType = "",
                liveDecoderName = "",
                activeStreamSlot = 0,
            )
        }

        val controller = mediaController
        if (controller == null || !controller.isConnected) {
            if (controller != null) {
                controller.removeListener(playerListener)
                mediaController = null
            }
            pendingStationToPlay = station
            connect()
            return
        }

        playJob = scope.launch {
            try {
                val rawUrl = station.effectiveStreamUrl
                val directUrl = if (needsPlaylistResolution(rawUrl)) {
                    PlaylistStreamResolver.resolveIfPlaylist(rawUrl)
                } else {
                    rawUrl
                }
                activeStreamUrl = directUrl
                triedStreamUrls.add(directUrl.trim().lowercase())
                val activeItem = buildMediaItem(station, directUrl)

                // Send only the single resolved MediaItem to ExoPlayer (zero Binder IPC size cap
                // even with 63,000+ stations!). Next/Previous from Bluetooth, car audio, lock screen,
                // notification, and in-app controls all route through StationQueueNavigator.
                controller.stop()
                controller.setMediaItem(activeItem)
                controller.prepare()
                controller.play()
                onStationStartedCallback?.invoke(station)
            } catch (ce: CancellationException) {
                throw ce
            } catch (throwable: Throwable) {
                _playbackState.update {
                    it.copy(
                        status = PlaybackStatus.ERROR,
                        errorMessage = throwable.localizedMessage ?: "Playback start error",
                    )
                }
            }
        }
    }

    fun playNextStation(): RadioStation? {
        val currentUuid = _playbackState.value.currentStation?.stationUuid
        val nextStation = queueNavigator.next(currentUuid) ?: return null
        startPlaybackForStation(nextStation)
        scheduleAdjacentPrefetch()
        return nextStation
    }

    fun playPreviousStation(): RadioStation? {
        val currentUuid = _playbackState.value.currentStation?.stationUuid
        val prevStation = queueNavigator.previous(currentUuid) ?: return null
        startPlaybackForStation(prevStation)
        scheduleAdjacentPrefetch()
        return prevStation
    }

    /**
     * Async-safe Next step: uses cached page instantaneously (0 ms) when warm, or fetches the next
     * SQLite page on Dispatchers.IO without blocking the UI/Main thread.
     */
    fun playNextStationAsync(onSwitched: ((RadioStation) -> Unit)? = null) {
        val currentUuid = _playbackState.value.currentStation?.stationUuid
        val cached = queueNavigator.tryStepCached(+1, currentUuid)
        if (cached != null) {
            startPlaybackForStation(cached)
            scheduleAdjacentPrefetch()
            onSwitched?.invoke(cached)
            return
        }
        stepJob?.cancel()
        stepJob = scope.launch {
            val nextStation = kotlinx.coroutines.withContext(Dispatchers.IO) {
                queueNavigator.next(currentUuid)
            } ?: return@launch
            startPlaybackForStation(nextStation)
            scheduleAdjacentPrefetch()
            onSwitched?.invoke(nextStation)
        }
    }

    /**
     * Async-safe Previous step: uses cached page instantaneously (0 ms) when warm, or fetches the
     * previous/last SQLite page on Dispatchers.IO without blocking the UI/Main thread.
     */
    fun playPreviousStationAsync(onSwitched: ((RadioStation) -> Unit)? = null) {
        val currentUuid = _playbackState.value.currentStation?.stationUuid
        val cached = queueNavigator.tryStepCached(-1, currentUuid)
        if (cached != null) {
            startPlaybackForStation(cached)
            scheduleAdjacentPrefetch()
            onSwitched?.invoke(cached)
            return
        }
        stepJob?.cancel()
        stepJob = scope.launch {
            val prevStation = kotlinx.coroutines.withContext(Dispatchers.IO) {
                queueNavigator.previous(currentUuid)
            } ?: return@launch
            startPlaybackForStation(prevStation)
            scheduleAdjacentPrefetch()
            onSwitched?.invoke(prevStation)
        }
    }

    private fun scheduleAdjacentPrefetch() {
        if (!queueNavigator.isPagedCatalog()) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            queueNavigator.prefetchAdjacentPages()
        }
    }

    fun togglePlayStop() {
        val state = _playbackState.value
        val station = state.currentStation ?: return
        if (state.isActive) {
            stop()
        } else {
            playStation(station)
        }
    }

    fun stop() {
        userStopped = true
        playJob?.cancel()
        stepJob?.cancel()
        prefetchJob?.cancel()
        reconnectJob?.cancel()
        bufferingWatchdogJob?.cancel()
        unregisterNetworkRecoveryCallback()
        reconnectAttempts = 0
        pendingStationToPlay = null

        mediaController?.stop()
        mediaController?.clearMediaItems()
        _playbackState.update {
            it.copy(
                status = PlaybackStatus.IDLE,
                nowPlayingTitle = "",
                nowPlayingArtist = "",
                errorMessage = null,
                liveCodec = "",
                liveBitrateKbps = 0,
                liveSampleRateHz = 0,
                liveChannels = 0,
                liveStreamType = "",
                liveDecoderName = "",
                activeStreamSlot = 0,
            )
        }
    }

    /**
     * Completely stops playback, cancels all active background jobs/timers, unbinds the
     * MediaController, and stops [RadioPlaybackService] so nothing remains running in the background.
     */
    fun stopAndShutdownService() {
        userStopped = true
        connectJob?.cancel()
        playJob?.cancel()
        stepJob?.cancel()
        prefetchJob?.cancel()
        reconnectJob?.cancel()
        bufferingWatchdogJob?.cancel()
        unregisterNetworkRecoveryCallback()
        sleepTimerJob?.cancel()
        reconnectAttempts = 0
        pendingStationToPlay = null

        mediaController?.let { controller ->
            runCatching {
                controller.playWhenReady = false
                controller.stop()
                controller.clearMediaItems()
                controller.removeListener(playerListener)
                controller.release()
            }
        }
        mediaController = null

        _playbackState.update {
            it.copy(
                status = PlaybackStatus.IDLE,
                nowPlayingTitle = "",
                nowPlayingArtist = "",
                errorMessage = null,
                sleepTimerSelectedMinutes = 0,
                sleepTimerRemainingSec = 0,
            )
        }

        runCatching {
            context.stopService(Intent(context, RadioPlaybackService::class.java))
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _playbackState.update {
                it.copy(
                    sleepTimerSelectedMinutes = 0,
                    sleepTimerRemainingSec = 0,
                )
            }
            return
        }
        val totalSeconds = minutes * 60
        _playbackState.update {
            it.copy(
                sleepTimerSelectedMinutes = minutes,
                sleepTimerRemainingSec = totalSeconds,
            )
        }
        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (remaining > 0) {
                delay(1_000L)
                remaining--
                _playbackState.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            _playbackState.update {
                it.copy(
                    sleepTimerSelectedMinutes = 0,
                    sleepTimerRemainingSec = 0,
                )
            }
            stop()
            onSleepTimerFinishedCallback?.invoke()
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _playbackState.update {
            it.copy(
                sleepTimerSelectedMinutes = 0,
                sleepTimerRemainingSec = 0,
            )
        }
    }

    fun release() {
        userStopped = true
        connectJob?.cancel()
        playJob?.cancel()
        stepJob?.cancel()
        prefetchJob?.cancel()
        reconnectJob?.cancel()
        bufferingWatchdogJob?.cancel()
        unregisterNetworkRecoveryCallback()
        sleepTimerJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        mediaController = null
    }

    private fun startBufferingWatchdog() {
        bufferingWatchdogJob?.cancel()
        if (userStopped || !autoReconnectEnabled) return
        val stationUuid = _playbackState.value.currentStation?.stationUuid ?: return
        val timeoutMs = maxOf(16_000L, playbackBufferSeconds * 1_500L)
        bufferingWatchdogJob = scope.launch {
            delay(timeoutMs)
            val controller = mediaController ?: return@launch
            if (!userStopped &&
                _playbackState.value.currentStation?.stationUuid == stationUuid &&
                controller.playbackState == Player.STATE_BUFFERING
            ) {
                if (trySwitchToNextBackupStream()) return@launch
                if (autoReconnectEnabled) {
                    _playbackState.update {
                        it.copy(
                            status = PlaybackStatus.ERROR,
                            errorMessage = "Buffering timeout",
                        )
                    }
                    scheduleReconnectIfAllowed()
                }
            }
        }
    }

    private fun registerNetworkRecoveryCallback() {
        if (networkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, networkCallback)
            networkCallbackRegistered = true
        }
    }

    private fun unregisterNetworkRecoveryCallback() {
        if (!networkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.unregisterNetworkCallback(networkCallback)
        }
        networkCallbackRegistered = false
    }

    private fun scheduleReconnectIfAllowed(immediate: Boolean = false) {
        if (userStopped) return
        val station = _playbackState.value.currentStation ?: return
        if (!autoReconnectEnabled) {
            if (autoSkipBrokenStationEnabled && hasMultipleInQueue()) {
                playNextStationAsync()
            }
            return
        }
        registerNetworkRecoveryCallback()
        if (reconnectAttempts >= maxReconnectAttempts) {
            if (autoSkipBrokenStationEnabled && hasMultipleInQueue()) {
                reconnectAttempts = 0
                playNextStationAsync()
            }
            return
        }

        reconnectAttempts++
        val delayMs = if (immediate) {
            800L
        } else {
            when (reconnectAttempts) {
                1 -> 2_000L
                2 -> 4_000L
                3 -> 8_000L
                4 -> 12_000L
                else -> 15_000L
            }
        }
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (userStopped) return@launch
            val current = _playbackState.value.currentStation
            if (current?.stationUuid == station.stationUuid && _playbackState.value.status == PlaybackStatus.ERROR) {
                val controller = mediaController
                if (controller == null || !controller.isConnected) {
                    pendingStationToPlay = station
                    connect()
                    return@launch
                }
                try {
                    _playbackState.update { it.copy(status = PlaybackStatus.CONNECTING, errorMessage = null) }
                    val targetUrl = activeStreamUrl.ifBlank { station.effectiveStreamUrl }
                    val directUrl = if (needsPlaylistResolution(targetUrl)) {
                        PlaylistStreamResolver.resolveIfPlaylist(targetUrl)
                    } else {
                        targetUrl
                    }
                    controller.setMediaItem(buildMediaItem(station, directUrl))
                    controller.prepare()
                    controller.play()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (throwable: Throwable) {
                    _playbackState.update {
                        it.copy(
                            status = PlaybackStatus.ERROR,
                            errorMessage = throwable.localizedMessage ?: "Reconnect error",
                        )
                    }
                    scheduleReconnectIfAllowed()
                }
            }
        }
    }

    /**
     * Controlled multi-stream failover (Primary -> Backup 1 -> Backup 2) guarded by [triedStreamUrls]
     * so each backup URL is attempted at most once per playback session (zero loops, zero duplicate playback).
     */
    private fun trySwitchToNextBackupStream(): Boolean {
        if (userStopped) return false
        val station = _playbackState.value.currentStation ?: return false
        val controller = mediaController
        if (controller == null || !controller.isConnected) return false

        val nextCandidate = station.orderedFallbackUrls().firstOrNull { (url, _) ->
            !triedStreamUrls.contains(url.trim().lowercase())
        } ?: return false

        val (candidateUrl, slotIndex) = nextCandidate
        triedStreamUrls.add(candidateUrl.trim().lowercase())
        activeStreamSlot = slotIndex
        activeStreamUrl = candidateUrl
        reconnectJob?.cancel()
        bufferingWatchdogJob?.cancel()
        playJob?.cancel()

        _playbackState.update {
            it.copy(
                status = PlaybackStatus.CONNECTING,
                errorMessage = null,
                activeStreamSlot = slotIndex,
                liveCodec = "",
                liveBitrateKbps = 0,
                liveSampleRateHz = 0,
                liveChannels = 0,
            )
        }

        playJob = scope.launch {
            try {
                val directUrl = if (needsPlaylistResolution(candidateUrl)) {
                    PlaylistStreamResolver.resolveIfPlaylist(candidateUrl)
                } else {
                    candidateUrl
                }
                if (userStopped) return@launch
                activeStreamUrl = directUrl
                triedStreamUrls.add(directUrl.trim().lowercase())
                controller.stop()
                controller.setMediaItem(buildMediaItem(station, directUrl))
                controller.prepare()
                controller.play()
            } catch (ce: CancellationException) {
                throw ce
            } catch (throwable: Throwable) {
                if (!userStopped && !trySwitchToNextBackupStream()) {
                    _playbackState.update {
                        it.copy(
                            status = PlaybackStatus.ERROR,
                            errorMessage = throwable.localizedMessage ?: "Backup stream failed",
                        )
                    }
                    scheduleReconnectIfAllowed()
                }
            }
        }
        return true
    }

    @OptIn(UnstableApi::class)
    private fun applyLiveAudioTracks(tracks: Tracks) {
        var detectedFormat: Format? = null
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (i in 0 until group.length) {
                if (group.isTrackSelected(i)) {
                    detectedFormat = group.getTrackFormat(i)
                    break
                }
            }
            if (detectedFormat != null) break
        }
        val fmt = detectedFormat ?: return
        val codecName = mapMedia3CodecName(fmt.sampleMimeType, fmt.codecs)
        val bitrateKbps = when {
            fmt.bitrate > 0 -> fmt.bitrate / 1000
            fmt.averageBitrate > 0 -> fmt.averageBitrate / 1000
            else -> 0
        }
        val sampleRateHz = if (fmt.sampleRate > 0) fmt.sampleRate else 0
        val channels = if (fmt.channelCount > 0) fmt.channelCount else 0
        val streamType = if (activeStreamUrl.contains(".m3u8", ignoreCase = true)) "HLS" else "HTTP/ICY"

        _playbackState.update {
            it.copy(
                liveCodec = codecName,
                liveBitrateKbps = bitrateKbps,
                liveSampleRateHz = sampleRateHz,
                liveChannels = channels,
                liveStreamType = streamType,
                liveDecoderName = "Media3 ExoPlayer",
                activeStreamSlot = activeStreamSlot,
            )
        }
    }

    private fun buildMediaItem(station: RadioStation, directUrl: String): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(station.name)
            .setSubtitle(station.subtitle)
            .setStation(station.name)
            .build()

        return MediaItem.Builder()
            .setMediaId(station.stationUuid)
            .setUri(directUrl)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun syncStateFromPlayer() {
        val controller = mediaController ?: return
        val status = when {
            controller.playerError != null -> PlaybackStatus.ERROR
            controller.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.CONNECTING
            controller.isPlaying -> PlaybackStatus.PLAYING
            else -> PlaybackStatus.IDLE
        }

        val restoredStation = _playbackState.value.currentStation
            ?: controller.currentMediaItem?.let { item ->
                queueNavigator.findByUuid(item.mediaId)
                    ?: restoreStationFromMediaItem(item)
            }

        _playbackState.update { current ->
            current.copy(
                currentStation = restoredStation,
                status = status,
                errorMessage = if (status == PlaybackStatus.ERROR) current.errorMessage else null,
            )
        }

        applyNowPlayingMetadata(controller.mediaMetadata)
        applyLiveAudioTracks(controller.currentTracks)
    }

    private fun applyNowPlayingMetadata(mediaMetadata: MediaMetadata) {
        if (!showSongMetadataEnabled) {
            _playbackState.update { it.copy(nowPlayingTitle = "", nowPlayingArtist = "") }
            return
        }
        val stationName = _playbackState.value.currentStation?.name.orEmpty()
        val rawTitle = (mediaMetadata.title ?: mediaMetadata.displayTitle)?.toString()?.trim().orEmpty()
        val rawArtist = mediaMetadata.artist?.toString()?.trim().orEmpty()
        val parsed = com.dareworldradio.android.domain.metadata.NowPlayingMetadataParser.parse(
            rawNowPlaying = rawTitle,
            rawArtist = rawArtist,
            rawTitle = rawTitle,
            stationName = stationName,
        )
        // 4.0.4: Preserve valid previously parsed artist/song when Media3 emits a station-only/blank MediaMetadata refresh.
        if (parsed.hasTrackInfo) {
            _playbackState.update {
                it.copy(
                    nowPlayingTitle = parsed.title,
                    nowPlayingArtist = parsed.artist,
                )
            }
        }
    }

    private fun restoreStationFromMediaItem(item: MediaItem): RadioStation? {
        val uuid = item.mediaId
        val uri = item.localConfiguration?.uri?.toString().orEmpty()
        val name = (item.mediaMetadata.station ?: item.mediaMetadata.title)?.toString().orEmpty()
        if (uuid.isBlank() || name.isBlank()) return null
        return RadioStation(
            stationUuid = uuid,
            name = name,
            streamUrl = uri,
        )
    }

    private fun needsPlaylistResolution(url: String): Boolean {
        if (PlaylistStreamResolver.isMrtPlayLiveUrl(url)) return true
        val lower = url.substringBefore('?').lowercase()
        return lower.endsWith(".pls") ||
            lower.endsWith(".m3u") ||
            lower.endsWith(".asx") ||
            lower.endsWith(".xspf")
    }

    private fun buildCenteredQueueWindow(
        source: List<RadioStation>,
        target: RadioStation,
        maxSize: Int,
    ): List<RadioStation> {
        if (source.isEmpty()) return listOf(target)
        val idx = source.indexOfFirst { it.stationUuid == target.stationUuid }
        if (idx < 0) {
            return listOf(target) + source.take((maxSize - 1).coerceAtLeast(0))
        }
        if (source.size <= maxSize) return source
        val half = maxSize / 2
        val start = (idx - half).coerceIn(0, (source.size - maxSize).coerceAtLeast(0))
        val end = (start + maxSize).coerceAtMost(source.size)
        return source.subList(start, end)
    }

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 5
        private const val BUFFERING_STALL_TIMEOUT_MS = 22_000L
        private const val MAX_LOCKSCREEN_QUEUE_SIZE = 500

        /**
         * Maps Media3 MIME type / codec string into a clean human-readable format name.
         * Returns empty string when unknown (never fabricates audio format labels).
         */
        @OptIn(UnstableApi::class)
        fun mapMedia3CodecName(sampleMimeType: String?, codecs: String?): String {
            val mime = sampleMimeType?.lowercase()?.trim().orEmpty()
            val c = codecs?.lowercase()?.trim().orEmpty()
            return when {
                c.contains("mp4a.40.5") || c.contains("mp4a.40.29") -> "HE-AAC"
                mime == MimeTypes.AUDIO_MPEG || mime == MimeTypes.AUDIO_MPEG_L1 || mime == MimeTypes.AUDIO_MPEG_L2 -> "MP3"
                mime == MimeTypes.AUDIO_AAC || mime == "audio/aacp" -> if (mime == "audio/aacp") "HE-AAC" else "AAC"
                mime == MimeTypes.AUDIO_VORBIS -> "OGG Vorbis"
                mime == MimeTypes.AUDIO_OPUS -> "Opus"
                mime == MimeTypes.AUDIO_FLAC -> "FLAC"
                mime == MimeTypes.AUDIO_RAW || mime == MimeTypes.AUDIO_ALAW || mime == MimeTypes.AUDIO_MLAW -> "WAV / PCM"
                mime.startsWith("audio/") -> mime.removePrefix("audio/").uppercase()
                else -> ""
            }
        }
    }
}
