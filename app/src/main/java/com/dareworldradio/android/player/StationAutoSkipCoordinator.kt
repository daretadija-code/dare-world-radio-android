// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.player

import androidx.media3.common.PlaybackException
import com.dareworldradio.android.domain.model.RadioStation

enum class AutoSkipDecision {
    PROCEED,
    DISABLED,
    OFFLINE,
    ALREADY_SKIPPING,
    LIMIT_REACHED,
}

/**
 * Pure, thread-safe coordinator for automatic skipping of broken/unreachable radio stations
 * and single-station/single-favorite queue fallback rules.
 *
 * Parity-aligned with Windows and Linux `AutoSkipCoordinator` / `PlaybackQueueNavigator`.
 */
class StationAutoSkipCoordinator(
    val maxConsecutiveSkips: Int = DEFAULT_MAX_CONSECUTIVE_SKIPS,
) {
    private val lock = Any()
    private val failedKeys = LinkedHashSet<String>()
    private var consecutiveSkips: Int = 0
    private var skipping: Boolean = false
    private var generation: Long = 0L

    fun consecutiveSkipCount(): Int = synchronized(lock) { consecutiveSkips }

    fun isSkipping(): Boolean = synchronized(lock) { skipping }

    fun currentGeneration(): Long = synchronized(lock) { generation }

    fun isCurrentGeneration(expectedGeneration: Long): Boolean = synchronized(lock) {
        generation == expectedGeneration
    }

    fun failedKeysSnapshot(): Set<String> = synchronized(lock) { failedKeys.toSet() }

    fun reset() {
        synchronized(lock) {
            generation++
            consecutiveSkips = 0
            failedKeys.clear()
            skipping = false
        }
    }

    fun endSkipAttempt() {
        synchronized(lock) {
            skipping = false
        }
    }

    fun tryBeginAutoSkip(
        autoSkipEnabled: Boolean,
        isNetworkAvailable: Boolean,
        failedStation: RadioStation?,
    ): AutoSkipDecision {
        if (!autoSkipEnabled) return AutoSkipDecision.DISABLED
        if (!isNetworkAvailable) return AutoSkipDecision.OFFLINE
        return synchronized(lock) {
            if (skipping) return@synchronized AutoSkipDecision.ALREADY_SKIPPING
            if (consecutiveSkips >= maxConsecutiveSkips) return@synchronized AutoSkipDecision.LIMIT_REACHED
            recordFailedLocked(failedStation)
            consecutiveSkips++
            skipping = true
            AutoSkipDecision.PROCEED
        }
    }

    fun recordFailed(station: RadioStation?) {
        synchronized(lock) { recordFailedLocked(station) }
    }

    fun isStationFailed(station: RadioStation): Boolean = synchronized(lock) {
        isFailedLocked(station)
    }

    fun pickNextUntried(
        candidates: List<RadioStation>,
        failedStation: RadioStation?,
    ): RadioStation? = synchronized(lock) {
        recordFailedLocked(failedStation)
        val dedup = deduplicateStations(candidates)
        if (dedup.isEmpty()) return@synchronized null
        val failedUuid = failedStation?.stationUuid
        val failedUrl = failedStation?.effectiveStreamUrl
        val currentIdx = dedup.indexOfFirst { isSameStation(it, failedUuid, failedUrl) }
        val startIdx = if (currentIdx < 0) 0 else (currentIdx + 1) % dedup.size
        for (i in dedup.indices) {
            val candidate = dedup[(startIdx + i) % dedup.size]
            if (candidate.effectiveStreamUrl.isBlank()) continue
            if (isFailedLocked(candidate)) continue
            return@synchronized candidate
        }
        null
    }

    private fun recordFailedLocked(station: RadioStation?) {
        if (station == null) return
        val uuid = station.stationUuid.trim().lowercase()
        if (uuid.isNotEmpty()) failedKeys.add("uuid:$uuid")
        val url = station.effectiveStreamUrl.trim().lowercase()
        if (url.isNotEmpty()) failedKeys.add("url:$url")
    }

    private fun isFailedLocked(station: RadioStation): Boolean {
        val uuid = station.stationUuid.trim().lowercase()
        if (uuid.isNotEmpty() && failedKeys.contains("uuid:$uuid")) return true
        val url = station.effectiveStreamUrl.trim().lowercase()
        if (url.isNotEmpty() && failedKeys.contains("url:$url")) return true
        return false
    }

    companion object {
        const val DEFAULT_MAX_CONSECUTIVE_SKIPS = 10

        fun deduplicateStations(items: List<RadioStation>): List<RadioStation> {
            if (items.size <= 1) return items
            val seen = HashSet<String>(items.size)
            val result = ArrayList<RadioStation>(items.size)
            for (item in items) {
                val key = item.stationUuid.trim().lowercase().ifEmpty {
                    item.effectiveStreamUrl.trim().lowercase()
                }
                if (key.isEmpty() || seen.add(key)) {
                    result.add(item)
                }
            }
            return result
        }

        fun isSameStation(candidate: RadioStation, uuid: String?, url: String?): Boolean {
            val cUuid = candidate.stationUuid.trim()
            if (!uuid.isNullOrBlank() && cUuid.equals(uuid.trim(), ignoreCase = true)) return true
            val cUrl = candidate.effectiveStreamUrl.trim()
            if (!url.isNullOrBlank() && cUrl.isNotEmpty() && cUrl.equals(url.trim(), ignoreCase = true)) return true
            return false
        }

        /**
         * Returns true for stream errors that will not resolve via short reconnect retries
         * (HTTP 4xx/5xx, HTML error pages, unsupported containers, invalid URLs).
         */
        fun isPermanentStreamErrorCode(errorCode: Int): Boolean = when (errorCode) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            -> true
            else -> false
        }

        /**
         * Determines whether a failed station should skip immediately rather than burning
         * multiple long reconnect cycles:
         * - Always fast-skip when auto-reconnect is off.
         * - When auto-skip is ON and the station NEVER delivered audio in this session
         *   (initial dead server / DNS failure / HTTP 404 / timeout), skip promptly after backup URLs fail.
         * - When the error code is permanently fatal (HTTP 404/403, HTML page, unsupported format), skip promptly.
         * - When the station WAS playing fine and dropped mid-stream with a transient error, honor reconnect retries first.
         */
        fun shouldFastSkipWithoutRetries(
            autoSkipEnabled: Boolean,
            autoReconnectEnabled: Boolean,
            hasPlayedAudioInSession: Boolean,
            isPermanentError: Boolean,
        ): Boolean {
            if (!autoSkipEnabled) return false
            if (!autoReconnectEnabled) return true
            if (isPermanentError) return true
            return !hasPlayedAudioInSession
        }
    }
}
