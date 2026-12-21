// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import java.text.Normalizer

enum class TrackRecordingDecision {
    NONE,
    START_WISHLIST_RECORDING,
    STOP_SINGLE_SONG_RECORDING,
    STOP_WISHLIST_RECORDING,
    SPLIT_TRACK,
    SKIP_EXCLUDED_TRACK,
}

enum class AndroidRecordingAutomationMode {
    SINGLE_FILE,
    SPLIT_BY_TRACK,
    SINGLE_SONG,
}

/**
 * Independent 4.0.0 Android recording automation engine (parity with Windows RecordingAutomationService):
 * - Keyword-based Wishlist auto-recording
 * - Exclude list filtering (commercials, jingles, promos)
 * - Single-song auto-stop detection on ICY metadata change
 * - Safe per-station folder naming and M3U playlist formatting
 */
object RecordingAutomationEngine {

    fun normalizeForMatch(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val decomposed = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFKD)
        val stripped = buildString(decomposed.length) {
            for (ch in decomposed) {
                if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) {
                    append(
                        when (ch) {
                            'đ' -> 'd'
                            'š' -> 's'
                            'ž' -> 'z'
                            'č', 'ć' -> 'c'
                            else -> ch
                        }
                    )
                }
            }
        }
        return stripped.replace(Regex("\\s+"), " ").trim()
    }

    fun matchesAnyKeyword(trackTitle: String?, keywords: Collection<String>): Boolean {
        val normTitle = normalizeForMatch(trackTitle)
        if (normTitle.isEmpty() || keywords.isEmpty()) return false
        return keywords.any { raw ->
            val kw = normalizeForMatch(raw)
            kw.isNotEmpty() && normTitle.contains(kw, ignoreCase = true)
        }
    }

    fun isExcludedTrack(trackTitle: String?, excludeKeywords: Collection<String>): Boolean =
        matchesAnyKeyword(trackTitle, excludeKeywords)

    fun isWishlistMatch(trackTitle: String?, wishlistKeywords: Collection<String>): Boolean =
        matchesAnyKeyword(trackTitle, wishlistKeywords)

    fun evaluateTrackChange(
        newTrackTitle: String?,
        previousTrackTitle: String?,
        isRecording: Boolean,
        activeMode: AndroidRecordingAutomationMode,
        startedByWishlist: Boolean,
        wishlistEnabled: Boolean,
        wishlistKeywords: Collection<String>,
        excludeKeywords: Collection<String>,
    ): TrackRecordingDecision {
        val cleanNew = newTrackTitle?.trim().orEmpty()
        val cleanPrev = previousTrackTitle?.trim().orEmpty()
        if (cleanNew.isEmpty() || cleanNew.equals(cleanPrev, ignoreCase = true)) {
            return TrackRecordingDecision.NONE
        }

        val excluded = isExcludedTrack(cleanNew, excludeKeywords)

        if (isRecording) {
            if (activeMode == AndroidRecordingAutomationMode.SINGLE_SONG) {
                return TrackRecordingDecision.STOP_SINGLE_SONG_RECORDING
            }
            if (startedByWishlist) {
                return if (excluded || !isWishlistMatch(cleanNew, wishlistKeywords)) {
                    TrackRecordingDecision.STOP_WISHLIST_RECORDING
                } else {
                    TrackRecordingDecision.SPLIT_TRACK
                }
            }
            if (activeMode == AndroidRecordingAutomationMode.SPLIT_BY_TRACK) {
                return if (excluded) {
                    TrackRecordingDecision.SKIP_EXCLUDED_TRACK
                } else {
                    TrackRecordingDecision.SPLIT_TRACK
                }
            }
            return TrackRecordingDecision.NONE
        }

        if (wishlistEnabled && !excluded && isWishlistMatch(cleanNew, wishlistKeywords)) {
            return TrackRecordingDecision.START_WISHLIST_RECORDING
        }

        return TrackRecordingDecision.NONE
    }

    fun sanitizeStationFolderName(stationName: String): String {
        val cleaned = stationName.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .trimEnd('.')
        return if (cleaned.isEmpty()) "RadioStation" else cleaned.take(64).trim()
    }

    fun parseKeywordList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',', ';', '\n', '\r')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    fun buildM3uPlaylistContent(entries: List<Pair<String, String>>): String = buildString {
        appendLine("#EXTM3U")
        for ((title, fileName) in entries) {
            appendLine("#EXTINF:-1,${title.ifBlank { fileName }}")
            appendLine(fileName)
        }
    }
}
