// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import com.dareworldradio.android.domain.model.RecordingFormat
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin helper for ICY stream metadata parsing, format resolution, frame sync on resume,
 * duplicate-safe filename generation, and accessible time/size formatting.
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

    /**
     * Resolves the safest playable audio extension matching both user preference and true stream codec
     * so recorded files are never mislabeled or corrupted on Android.
     */
    fun resolveExtension(
        preferredFormat: RecordingFormat,
        contentType: String?,
        streamUrl: String,
    ): String {
        val detected = extensionForContentType(contentType, streamUrl)
        val ct = contentType.orEmpty().lowercase(Locale.ROOT)
        val isExplicitStreamCodec = ct.contains("mpeg") || ct.contains("mp3") ||
            ct.contains("aac") || ct.contains("mp4") ||
            ct.contains("ogg") || ct.contains("opus") || ct.contains("flac")

        return when (preferredFormat) {
            RecordingFormat.AUTO -> detected
            RecordingFormat.MP3 -> if (!isExplicitStreamCodec || detected == ".mp3") ".mp3" else detected
            RecordingFormat.AAC -> if (!isExplicitStreamCodec || detected == ".aac") ".aac" else detected
            RecordingFormat.OGG -> if (!isExplicitStreamCodec || detected == ".ogg") ".ogg" else detected
            RecordingFormat.OPUS -> if (!isExplicitStreamCodec || detected == ".opus") ".opus" else detected
            RecordingFormat.FLAC -> if (!isExplicitStreamCodec || detected == ".flac") ".flac" else detected
            RecordingFormat.WAV -> if (!isExplicitStreamCodec || detected == ".wav") ".wav" else detected
        }
    }

    fun mimeTypeForExtension(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
        ".aac", ".m4a" -> "audio/aac"
        ".ogg", ".opus" -> "audio/ogg"
        ".flac" -> "audio/flac"
        ".wav" -> "audio/wav"
        else -> "audio/mpeg"
    }

    fun buildFileName(
        stationName: String,
        trackTitle: String?,
        extension: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): String = buildRecordingFileName(
        stationName = stationName,
        customName = null,
        trackTitle = trackTitle,
        extension = extension,
        nowMillis = nowMillis,
    )

    fun buildRecordingFileName(
        stationName: String,
        customName: String?,
        trackTitle: String?,
        extension: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        val ext = if (extension.startsWith(".")) extension else ".$extension"
        val cleanTrack = normalizeTrackTitle(trackTitle, stationName)
        val cleanCustom = customName?.trim().orEmpty()
        val base = when {
            cleanTrack.isNotBlank() -> {
                sanitizeBaseName(
                    cleanTrack
                        .replace(" - ", "_")
                        .replace(" – ", "_")
                        .replace(" — ", "_")
                        .replace(' ', '_')
                ).ifBlank { "Track" }
            }
            cleanCustom.isNotBlank() -> {
                val withoutExt = cleanCustom.replace(Regex("""\.(mp3|aac|m4a|ogg|flac|wav)$""", RegexOption.IGNORE_CASE), "")
                sanitizeBaseName(withoutExt.replace(' ', '_')).ifBlank { "Recording" }
            }
            else -> {
                val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(nowMillis))
                val safeStation = sanitizeBaseName(stationName.replace(' ', '_')).ifBlank { "Radio" }
                "${safeStation}_$stamp"
            }
        }
        return "$base$ext"
    }

    /**
     * Prevents duplicate/overwritten filenames by appending `_2`, `_3`, ... when a name already exists.
     */
    fun ensureUniqueFileName(desiredName: String, existingNamesLower: Set<String>): String {
        if (desiredName.lowercase(Locale.ROOT) !in existingNamesLower) return desiredName
        val dot = desiredName.lastIndexOf('.')
        val base = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var suffix = 2
        while (suffix < 10_000) {
            val candidate = "${base}_$suffix$ext"
            if (candidate.lowercase(Locale.ROOT) !in existingNamesLower) return candidate
            suffix++
        }
        return "${base}_${System.currentTimeMillis()}$ext"
    }

    /**
     * Locates the first clean MPEG/ADTS frame sync word (`0xFF` + `0xE0` mask) so resuming a paused
     * recording joins seamlessly into the same audio file without corrupt frames or clicks.
     */
    fun findAudioFrameSyncOffset(buffer: ByteArray, length: Int, extension: String): Int {
        val ext = extension.lowercase(Locale.ROOT)
        if (ext != ".mp3" && ext != ".aac" && ext != ".m4a") return 0
        val limit = (length - 1).coerceAtMost(buffer.size - 1)
        for (i in 0 until limit) {
            val b0 = buffer[i].toInt() and 0xFF
            val b1 = buffer[i + 1].toInt() and 0xFF
            if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
                return i
            }
        }
        return 0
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

    fun formatTimeMs(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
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
