// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.playlist

import com.dareworldradio.android.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resolves wrapper playlist formats (.pls, .m3u, .asx, .xspf) into a direct audio
 * stream URL while preserving native HLS (.m3u8 / #EXT-X-STREAM-INF) streams for Media3.
 */
object PlaylistStreamResolver {

    private val plsFileRegex = Regex("^File\\d+\\s*=\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val asxRefRegex = Regex("""<ref\s+[^>]*href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val xspfLocationRegex = Regex("""<location>\s*([^<]+?)\s*</location>""", RegexOption.IGNORE_CASE)
    private val mrtPlayHlsRegex = Regex("""https?:\\?/\\?/[^\s"'<>]+?\.m3u8(?:\?[^\s"'<>]+)?""", RegexOption.IGNORE_CASE)

    fun isMrtPlayLiveUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("https://play.mrt.com.mk/live/") ||
            lower.startsWith("http://play.mrt.com.mk/live/")
    }

    fun extractMrtPlayStreamUrl(originalUrl: String, html: String): String {
        val match = mrtPlayHlsRegex.find(html) ?: return originalUrl
        val candidate = match.value.replace("\\/", "/").replace("&amp;", "&").trim()
        return if (isHttpUrl(candidate)) candidate else originalUrl
    }

    fun extractDirectUrlFromContent(originalUrl: String, content: String): String {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return originalUrl

        // Keep HLS manifests intact for ExoPlayer's HLS extractor.
        if (trimmed.contains("#EXT-X-STREAM-INF", ignoreCase = true) ||
            trimmed.contains("#EXT-X-TARGETDURATION", ignoreCase = true)
        ) {
            return originalUrl
        }

        // PLS format
        if (trimmed.startsWith("[playlist]", ignoreCase = true)) {
            for (line in trimmed.lineSequence()) {
                val match = plsFileRegex.find(line.trim())
                if (match != null) {
                    val candidate = match.groupValues[1].trim()
                    if (isHttpUrl(candidate)) return candidate
                }
            }
        }

        // ASX format
        asxRefRegex.find(trimmed)?.let { match ->
            val candidate = match.groupValues[1].trim()
            if (isHttpUrl(candidate)) return candidate
        }

        // XSPF format
        xspfLocationRegex.find(trimmed)?.let { match ->
            val candidate = match.groupValues[1].trim()
            if (isHttpUrl(candidate)) return candidate
        }

        // Standard M3U format
        for (line in trimmed.lineSequence()) {
            val clean = line.trim()
            if (clean.isNotEmpty() && !clean.startsWith("#") && isHttpUrl(clean)) {
                return clean
            }
        }

        return originalUrl
    }

    suspend fun resolveIfPlaylist(url: String): String = withContext(Dispatchers.IO) {
        if (isMrtPlayLiveUrl(url)) {
            return@withContext resolveMrtPlayLiveStream(url)
        }

        val lower = url.substringBefore('?').lowercase()
        val isWrapperPlaylist = lower.endsWith(".pls") ||
            lower.endsWith(".m3u") ||
            lower.endsWith(".asx") ||
            lower.endsWith(".xspf")

        if (!isWrapperPlaylist) return@withContext url

        runCatching {
            val connection = openFollowingCrossProtocolRedirects(
                initialUrl = url,
                acceptHeader = "*/*",
            ) ?: return@runCatching url
            try {
                if (connection.responseCode in 200..299) {
                    val body = connection.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(16_384)
                        val count = reader.read(buffer)
                        if (count > 0) String(buffer, 0, count) else ""
                    }
                    extractDirectUrlFromContent(url, body)
                } else {
                    url
                }
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(url)
    }

    private fun resolveMrtPlayLiveStream(pageUrl: String): String = runCatching {
        val connection = openFollowingCrossProtocolRedirects(
            initialUrl = pageUrl,
            acceptHeader = "text/html,application/xhtml+xml",
        ) ?: return@runCatching pageUrl
        try {
            if (connection.responseCode in 200..299) {
                val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buffer = CharArray(65_536)
                    val sb = StringBuilder()
                    var total = 0
                    while (total < 131_072) {
                        val read = reader.read(buffer)
                        if (read <= 0) break
                        sb.append(buffer, 0, read)
                        total += read
                    }
                    sb.toString()
                }
                extractMrtPlayStreamUrl(pageUrl, html)
            } else {
                pageUrl
            }
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(pageUrl)

    private fun openFollowingCrossProtocolRedirects(
        initialUrl: String,
        acceptHeader: String,
        maxRedirects: Int = 5,
    ): HttpURLConnection? {
        var currentUrl = initialUrl
        repeat(maxRedirects + 1) {
            val connection = (URL(currentUrl).openConnection() as? HttpURLConnection) ?: return null
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "DareWorldRadioAndroid/${BuildConfig.VERSION_NAME}")
            connection.setRequestProperty("Accept", acceptHeader)
            val code = connection.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")?.trim().orEmpty()
                connection.disconnect()
                if (location.isBlank()) return null
                currentUrl = runCatching { URL(URL(currentUrl), location).toString() }.getOrElse { return null }
            } else {
                return connection
            }
        }
        return null
    }

    private fun isHttpUrl(candidate: String): Boolean {
        val lower = candidate.lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }
}
