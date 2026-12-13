// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class RecordingPlaybackState(
    val activeRecording: SavedRecordingItem? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val isLoaded: Boolean
        get() = activeRecording != null

    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val positionFormatted: String
        get() = IcyStreamTrackSplitter.formatTimeMs(positionMs)

    val durationFormatted: String
        get() = IcyStreamTrackSplitter.formatTimeMs(durationMs)
}

/**
 * Independent local recording player with full seekbar + forward/rewind support,
 * completely decoupled from live internet radio streaming.
 * Uses constant-bitrate seeking in Media3 so raw MP3/AAC radio recordings seek reliably.
 */
@OptIn(UnstableApi::class)
class RecordingPlaybackController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(RecordingPlaybackState())
    val state: StateFlow<RecordingPlaybackState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var progressJob: Job? = null
    private var onBeforeStartPlayback: (() -> Unit)? = null

    fun setOnBeforeStartPlayback(callback: () -> Unit) {
        onBeforeStartPlayback = callback
    }

    private fun ensurePlayer(): ExoPlayer {
        val existing = player
        if (existing != null) return existing

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exo = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context, extractorsFactory))
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncFromPlayer()
                if (isPlaying) startProgressPolling() else progressJob?.cancel()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    exo.pause()
                    exo.seekTo(0L)
                }
                syncFromPlayer()
            }

            override fun onPlayerError(error: PlaybackException) {
                progressJob?.cancel()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        errorMessage = error.localizedMessage ?: error.errorCodeName,
                    )
                }
            }
        })
        player = exo
        return exo
    }

    fun play(item: SavedRecordingItem) {
        onBeforeStartPlayback?.invoke()
        val exo = ensurePlayer()
        val current = _state.value.activeRecording
        if (current?.id == item.id && exo.mediaItemCount > 0) {
            if (exo.playbackState == Player.STATE_ENDED) {
                exo.seekTo(0L)
            }
            exo.play()
            syncFromPlayer()
            return
        }

        _state.value = RecordingPlaybackState(
            activeRecording = item,
            isPlaying = false,
            positionMs = 0L,
            durationMs = item.durationMs.coerceAtLeast(0L),
            errorMessage = null,
        )
        runCatching {
            val mediaItem = MediaItem.fromUri(Uri.parse(item.uriString))
            exo.stop()
            exo.setMediaItem(mediaItem)
            exo.prepare()
            exo.play()
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = err.localizedMessage ?: err.javaClass.simpleName,
                )
            }
        }
    }

    fun togglePlayPause() {
        val exo = player ?: return
        if (_state.value.activeRecording == null) return
        if (exo.isPlaying) {
            exo.pause()
        } else {
            onBeforeStartPlayback?.invoke()
            if (exo.playbackState == Player.STATE_ENDED) {
                exo.seekTo(0L)
            }
            if (exo.playbackState == Player.STATE_IDLE) {
                exo.prepare()
            }
            exo.play()
        }
        syncFromPlayer()
    }

    fun pause() {
        player?.pause()
        syncFromPlayer()
    }

    fun seekTo(positionMs: Long) {
        val exo = player ?: return
        val dur = resolvedDurationMs(exo)
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        exo.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped, durationMs = dur.coerceAtLeast(it.durationMs)) }
    }

    fun seekBy(deltaMs: Long) {
        val exo = player ?: return
        val currentPos = exo.currentPosition.coerceAtLeast(0L)
        seekTo(currentPos + deltaMs)
    }

    fun stop() {
        progressJob?.cancel()
        player?.let { exo ->
            runCatching {
                exo.pause()
                exo.stop()
                exo.clearMediaItems()
            }
        }
        _state.value = RecordingPlaybackState()
    }

    fun release() {
        progressJob?.cancel()
        player?.let { runCatching { it.release() } }
        player = null
        _state.value = RecordingPlaybackState()
    }

    private fun startProgressPolling() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                syncFromPlayer()
                delay(350L)
            }
        }
    }

    private fun syncFromPlayer() {
        val exo = player ?: return
        val dur = resolvedDurationMs(exo)
        val pos = exo.currentPosition.coerceAtLeast(0L).let { if (dur > 0L) it.coerceAtMost(dur) else it }
        _state.update { cur ->
            if (cur.activeRecording == null) cur else cur.copy(
                isPlaying = exo.isPlaying,
                positionMs = pos,
                durationMs = if (dur > 0L) dur else cur.durationMs,
            )
        }
    }

    private fun resolvedDurationMs(exo: ExoPlayer): Long {
        val raw = exo.duration
        return if (raw != C.TIME_UNSET && raw > 0L) raw else 0L
    }

    companion object {
        const val DEFAULT_SEEK_STEP_MS = 10_000L
    }
}
