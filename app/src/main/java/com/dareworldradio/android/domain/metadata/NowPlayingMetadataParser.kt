// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.metadata

import java.nio.charset.StandardCharsets
import java.util.Locale

data class ParsedNowPlaying(
    val artist: String,
    val title: String,
    val displayText: String,
) {
    val hasTrackInfo: Boolean
        get() = title.isNotBlank() || artist.isNotBlank()

    companion object {
        val EMPTY = ParsedNowPlaying("", "", "")
    }
}

/**
 * Parses, cleans, and repairs ICY / HLS ID3 radio stream track metadata into structured Artist & Song Title.
 * Filters out station-name duplicates, URLs, and placeholder junk, and repairs UTF-8-as-Latin-1 mojibake.
 */
object NowPlayingMetadataParser {

    private val noiseExactValues = setOf(
        "-", "--", "---", "unknown", "unknown artist", "unknown title",
        "no title", "live", "stream", "radio", "untitled", "n/a", "none", "null",
    )

    private val multiWhitespaceRegex = Regex("\\s+")
    private val separatorRegex = Regex("^(.+?)\\s+(?:-|–|—|\\|)\\s+(.+)$")
    private val nonAlphaNumRegex = Regex("[^\\p{L}\\p{Nd}]+")
    private val streamFilenameNoiseRegex = Regex("^[^\\s/]+\\.(?:m3u8|m3u|pls|mp3|aacp|aac|ogg|oga|opus|ts|asx|xspf)$", RegexOption.IGNORE_CASE)
    private val hexTokenNoiseRegex = Regex("^[0-9a-f]{24,64}$", RegexOption.IGNORE_CASE)

    fun parse(
        rawNowPlaying: String?,
        rawArtist: String? = null,
        rawTitle: String? = null,
        stationName: String? = null,
    ): ParsedNowPlaying {
        val cleanStation = normalizeForCompare(stationName)

        val explicitArtist = cleanField(repairMojibake(rawArtist))
        val explicitTitle = cleanField(repairMojibake(rawTitle))
        if (explicitArtist.isNotEmpty() &&
            explicitTitle.isNotEmpty() &&
            !isNoiseOrStation(explicitArtist, cleanStation) &&
            !isNoiseOrStation(explicitTitle, cleanStation)
        ) {
            return ParsedNowPlaying(explicitArtist, explicitTitle, "$explicitArtist - $explicitTitle")
        }

        val combined = cleanField(repairMojibake(rawNowPlaying)).ifEmpty {
            explicitTitle.ifEmpty { explicitArtist }
        }
        if (combined.isEmpty() || isNoiseOrStation(combined, cleanStation)) {
            return ParsedNowPlaying.EMPTY
        }

        val split = separatorRegex.matchEntire(combined)
        if (split != null) {
            val left = cleanField(split.groupValues[1])
            val right = cleanField(split.groupValues[2])
            if (isNoiseOrStation(left, cleanStation) && !isNoiseOrStation(right, cleanStation)) {
                return ParsedNowPlaying("", right, right)
            }
            if (isNoiseOrStation(right, cleanStation) && !isNoiseOrStation(left, cleanStation)) {
                return ParsedNowPlaying("", left, left)
            }
            if (!isNoiseOrStation(left, cleanStation) && !isNoiseOrStation(right, cleanStation)) {
                return ParsedNowPlaying(left, right, "$left - $right")
            }
        }

        return ParsedNowPlaying("", combined, combined)
    }

    fun repairMojibake(input: String?): String {
        if (input.isNullOrBlank()) return ""
        val text = input.trim()
        val hasLead = text.any { it == '\u00C3' || it == '\u00C4' || it == '\u00C5' || it == '\u00D0' || it == '\u00D1' || it == '\u00C2' }
        if (!hasLead) return text

        return runCatching {
            val latinBytes = text.toByteArray(StandardCharsets.ISO_8859_1)
            val decoded = String(latinBytes, StandardCharsets.UTF_8)
            if (!decoded.contains('\uFFFD') && decoded.length < text.length) decoded else text
        }.getOrDefault(text)
    }

    private fun cleanField(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return multiWhitespaceRegex.replace(raw.trim(), " ")
            .trim(' ', '-', '–', '—', '|', ':', ';', '"', '\'')
    }

    private fun isNoiseOrStation(value: String, normalizedStation: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.length <= 1) return true
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) {
            return true
        }
        if (lower in noiseExactValues) return true
        if (streamFilenameNoiseRegex.matches(lower) || hexTokenNoiseRegex.matches(lower)) return true
        val norm = normalizeForCompare(trimmed)
        if (norm.isEmpty()) return true
        if (normalizedStation.isNotEmpty() && norm.equals(normalizedStation, ignoreCase = true)) {
            return true
        }
        return false
    }

    private fun normalizeForCompare(text: String?): String {
        if (text.isNullOrBlank()) return ""
        return nonAlphaNumRegex.replace(text.trim().lowercase(Locale.ROOT), "")
    }
}
