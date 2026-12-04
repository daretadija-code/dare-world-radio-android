package com.dareworldradio.android.data.playlist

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
        val lower = url.substringBefore('?').lowercase()
        val isWrapperPlaylist = lower.endsWith(".pls") ||
            lower.endsWith(".m3u") ||
            lower.endsWith(".asx") ||
            lower.endsWith(".xspf")

        if (!isWrapperPlaylist) return@withContext url

        runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 6_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DareWorldRadioAndroid/2.6.2")
            }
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

    private fun isHttpUrl(candidate: String): Boolean {
        val lower = candidate.lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }
}
