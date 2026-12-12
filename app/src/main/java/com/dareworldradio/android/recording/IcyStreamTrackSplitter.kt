// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin helper for ICY stream metadata parsing and track-split filename generation.
 * Strips Shoutcast/Icecast `StreamTitle='...'` metadata blocks cleanly from raw audio streams
 * and produces clean, safe filenames (e.g. `Zdravko_Colic_Ti_mozes_sve.mp3`).
 */
object IcyStreamTrackSplitter {

    private val STREAM_TITLE_REGEX = Regex("""StreamTitle='([^']*)'""")
    private val INVALID_FILE_CHARS = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

    fun parseStreamTitle(rawMetadataBlock: String): String {
        val match = STREAM_TITLE_REGEX.find(rawMetadataBlock) ?: return ""
        return match.groupValues.getOrNull(1)?.trim().orEmpty()
    }

    fun normalizeTrackTitle(rawTitle: String?, stationName: String): String {
        val trimmed = rawTitle?.trim().orEmpty()
        if (trimmed.length < 3) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) return ""
        if (stationName.isNotBlank() && trimmed.equals(stationName.trim(), ignoreCase = true)) {
            return ""
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in setOf("unknown", "no title", "stream", "live", "advert", "commercial")) {
            return ""
        }
        return trimmed
    }

    fun trackDedupKey(cleanTitle: String): String {
        if (cleanTitle.isBlank()) return ""
        val decomposed = Normalizer.normalize(cleanTitle.trim(), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
        return decomposed.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    }

    fun extensionForContentType(contentType: String?, streamUrl: String): String {
        val ct = contentType.orEmpty().lowercase(Locale.ROOT)
        val urlLower = streamUrl.substringBefore('?').lowercase(Locale.ROOT)
        return when {
            ct.contains("aac") || ct.contains("mp4") || urlLower.endsWith(".aac") || urlLower.endsWith(".m4a") -> ".aac"
            ct.contains("ogg") || ct.contains("opus") || urlLower.endsWith(".ogg") || urlLower.endsWith(".opus") -> ".ogg"
            ct.contains("flac") || urlLower.endsWith(".flac") -> ".flac"
            else -> ".mp3"
        }
    }

    fun mimeTypeForExtension(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
        ".aac", ".m4a" -> "audio/aac"
        ".ogg" -> "audio/ogg"
        ".flac" -> "audio/flac"
        else -> "audio/mpeg"
    }

    fun buildFileName(
        stationName: String,
        trackTitle: String?,
        extension: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        val ext = if (extension.startsWith(".")) extension else ".$extension"
        val cleanTrack = normalizeTrackTitle(trackTitle, stationName)
        val base = if (cleanTrack.isNotBlank()) {
            sanitizeBaseName(
                cleanTrack
                    .replace(" - ", "_")
                    .replace(" – ", "_")
                    .replace(" — ", "_")
                    .replace(' ', '_')
            ).ifBlank { "Track" }
        } else {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(nowMillis))
            val safeStation = sanitizeBaseName(stationName.replace(' ', '_')).ifBlank { "Radio" }
            "${safeStation}_$stamp"
        }
        return "$base$ext"
    }

    fun sanitizeBaseName(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
        var cleaned = INVALID_FILE_CHARS.replace(decomposed, "_")
            .replace('\'', '_')
            .replace('`', '_')
            .trim(' ', '.', '_')
        while (cleaned.contains("__")) {
            cleaned = cleaned.replace("__", "_")
        }
        if (cleaned.length > 80) {
            cleaned = cleaned.substring(0, 80).trimEnd(' ', '.', '_')
        }
        return cleaned
    }

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
        }
    }
}
