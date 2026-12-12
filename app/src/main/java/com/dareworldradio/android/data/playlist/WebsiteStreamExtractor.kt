// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.playlist

import com.dareworldradio.android.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale

data class DiscoveredWebStream(
    val url: String,
    val formatLabel: String,
    val sourceHint: String,
) {
    val displayLabel: String get() = "$formatLabel — $url"
}

data class WebsiteStreamDiscoveryResult(
    val websiteUrl: String,
    val suggestedStationName: String = "",
    val streams: List<DiscoveredWebStream> = emptyList(),
    val errorDetail: String? = null,
) {
    val isSuccess: Boolean get() = streams.isNotEmpty()
}

/**
 * Extracts publicly available audio stream URLs (MP3, AAC, AAC+, OGG, OPUS, HLS .m3u8, PLS, M3U,
 * Icecast/Shoutcast/FastCast4u/Zeno/AzuraCast) from a radio station's official public website.
 * Does NOT bypass DRM, authentication, or protected endpoints.
 */
object WebsiteStreamExtractor {

    private val ignoredHosts = listOf(
        "youtube.com", "youtu.be", "facebook.com", "instagram.com", "twitter.com", "x.com",
        "tiktok.com", "googletagmanager.com", "google-analytics.com", "doubleclick.net",
        "googlesyndication.com", "recaptcha.net", "gstatic.com", "googleapis.com",
        "w3.org", "schema.org", "wordpress.org", "gravatar.com", "cloudflare.com",
    )

    private val ignoredExtensions = listOf(
        ".js", ".css", ".png", ".jpg", ".jpeg", ".gif", ".svg", ".webp", ".ico",
        ".woff", ".woff2", ".ttf", ".eot", ".pdf", ".xml", ".zip", ".rar", ".mp4", ".webm",
    )

    private val streamingHostKeywords = listOf(
        "fastcast4u.com", "shoutcast", "icecast", "zeno.fm", "azuracast", "radio.co",
        "streamguys", "streamtheworld", "streaming", "radiostream", "caster.fm",
        "radioking.com", "radionomy", "webtvstream", "listen2myradio", "myradiostream",
        "radiojar.com", "streamerr.co", "voscast.com", "centova",
    )

    private val audioTagRegex = Regex("""<(?:audio|source)\b[^>]*?\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val explicitAudioUrlRegex = Regex(
        """https?://[^\s"'<>\\]+?\.(?:m3u8|mp3|aacp|aac|ogg|oga|opus|pls|m3u)(?:\?[^\s"'<>\\]*)?""",
        RegexOption.IGNORE_CASE,
    )
    private val genericHttpUrlRegex = Regex("""https?://[^\s"'<>\\]{8,300}""", RegexOption.IGNORE_CASE)
    private val iframeSrcRegex = Regex("""<iframe\b[^>]*?\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val ogTitleRegex = Regex(
        """<meta\b[^>]*?(?:property|name)\s*=\s*["']og:title["'][^>]*?\bcontent\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )
    private val titleTagRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    suspend fun discoverStreams(rawInputUrl: String): WebsiteStreamDiscoveryResult = withContext(Dispatchers.IO) {
        val normalized = normalizeInputUrl(rawInputUrl)
        val baseUri = runCatching { URI(normalized) }.getOrNull()
        if (baseUri == null || (baseUri.scheme != "http" && baseUri.scheme != "https")) {
            return@withContext WebsiteStreamDiscoveryResult(
                websiteUrl = rawInputUrl.trim(),
                errorDetail = "Invalid URL",
            )
        }

        val directFormat = detectFormatLabel(normalized)
        if (directFormat in setOf("HLS", "MP3", "AAC", "AAC+", "OGG", "OPUS", "PLS", "M3U")) {
            return@withContext WebsiteStreamDiscoveryResult(
                websiteUrl = normalized,
                streams = listOf(DiscoveredWebStream(normalized, directFormat, "Direct URL")),
            )
        }

        runCatching {
            val page = fetchPage(normalized)
            if (page.contentType.startsWith("audio/", ignoreCase = true) ||
                page.contentType.contains("mpegurl", ignoreCase = true) ||
                page.contentType.contains("scpls", ignoreCase = true)
            ) {
                return@runCatching WebsiteStreamDiscoveryResult(
                    websiteUrl = page.finalUrl,
                    suggestedStationName = page.icyName,
                    streams = listOf(
                        DiscoveredWebStream(
                            url = page.finalUrl,
                            formatLabel = detectFormatFromContentType(page.contentType, page.finalUrl),
                            sourceHint = "Audio response",
                        )
                    ),
                )
            }

            val finalUri = runCatching { URI(page.finalUrl) }.getOrDefault(baseUri)
            val suggestedName = extractSuggestedTitle(page.body)
            val discovered = extractStreamsFromHtml(page.body, finalUri).toMutableList()

            if (discovered.size < 3) {
                val iframes = extractCandidateIframes(page.body, finalUri).take(2)
                for (iframeUrl in iframes) {
                    runCatching {
                        val iframePage = fetchPage(iframeUrl, referer = page.finalUrl)
                        val iframeUri = runCatching { URI(iframePage.finalUrl) }.getOrDefault(URI(iframeUrl))
                        for (st in extractStreamsFromHtml(iframePage.body, iframeUri)) {
                            if (discovered.none { it.url.equals(st.url, ignoreCase = true) }) {
                                discovered.add(st.copy(sourceHint = "Embedded player"))
                            }
                        }
                    }
                }
            }

            val ranked = rankAndDeduplicate(discovered)
            WebsiteStreamDiscoveryResult(
                websiteUrl = page.finalUrl,
                suggestedStationName = suggestedName,
                streams = ranked,
                errorDetail = if (ranked.isEmpty()) "No public audio streams found on this website." else null,
            )
        }.getOrElse { err ->
            WebsiteStreamDiscoveryResult(
                websiteUrl = normalized,
                errorDetail = err.localizedMessage ?: "Network error",
            )
        }
    }

    fun extractStreamsFromHtml(html: String, baseUri: URI): List<DiscoveredWebStream> {
        if (html.isBlank()) return emptyList()
        val unescaped = html.replace("""\/""", "/").replace("&amp;", "&")
        val results = mutableListOf<DiscoveredWebStream>()

        audioTagRegex.findAll(unescaped).forEach { m ->
            tryAddCandidate(results, m.groupValues[1], baseUri, "HTML audio tag", allowUnknownExtension = true)
        }

        explicitAudioUrlRegex.findAll(unescaped).forEach { m ->
            tryAddCandidate(results, m.value, baseUri, "Page media URL", allowUnknownExtension = false)
        }

        genericHttpUrlRegex.findAll(unescaped).forEach { m ->
            val candidate = m.value.trim().trimEnd(',', ';', ')', ']', '}', '"', '\'')
            if (looksLikeRadioStreamUrl(candidate)) {
                tryAddCandidate(results, candidate, baseUri, "Streaming server", allowUnknownExtension = true)
            }
        }

        return rankAndDeduplicate(results)
    }

    fun extractSuggestedTitle(html: String): String {
        if (html.isBlank()) return ""
        val raw = ogTitleRegex.find(html)?.groupValues?.get(1)
            ?: titleTagRegex.find(html)?.groupValues?.get(1)
            ?: return ""
        var clean = raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val pipeIdx = clean.indexOf(" | ")
        if (pipeIdx > 3) clean = clean.substring(0, pipeIdx).trim()
        return if (clean.length > 80) clean.substring(0, 80).trim() else clean
    }

    private fun extractCandidateIframes(html: String, baseUri: URI): List<String> {
        val seen = LinkedHashSet<String>()
        iframeSrcRegex.findAll(html).forEach { m ->
            val raw = m.groupValues[1].replace("&amp;", "&").trim()
            val resolved = runCatching { baseUri.resolve(raw) }.getOrNull() ?: return@forEach
            if (resolved.scheme != "http" && resolved.scheme != "https") return@forEach
            val host = resolved.host?.lowercase(Locale.ROOT).orEmpty()
            if (host.isEmpty() || isIgnoredHost(host)) return@forEach
            seen.add(resolved.toString())
        }
        return seen.toList()
    }

    private fun tryAddCandidate(
        list: MutableList<DiscoveredWebStream>,
        rawUrl: String,
        baseUri: URI,
        sourceHint: String,
        allowUnknownExtension: Boolean,
    ) {
        val cleaned = rawUrl.replace("&amp;", "&").trim().trim('"', '\'', ' ')
        if (cleaned.isEmpty()) return
        val resolved = runCatching { baseUri.resolve(cleaned) }.getOrNull() ?: return
        if (resolved.scheme != "http" && resolved.scheme != "https") return
        val host = resolved.host?.lowercase(Locale.ROOT).orEmpty()
        if (host.isEmpty() || isIgnoredHost(host)) return

        val abs = resolved.toString()
        val pathLower = resolved.path?.lowercase(Locale.ROOT).orEmpty()
        if (ignoredExtensions.any { pathLower.endsWith(it) }) return

        val format = detectFormatLabel(abs)
        if (!allowUnknownExtension && format == "Stream" && !looksLikeRadioStreamUrl(abs)) return

        if (list.none { it.url.equals(abs, ignoreCase = true) }) {
            list.add(DiscoveredWebStream(abs, format, sourceHint))
        }
    }

    private fun rankAndDeduplicate(items: List<DiscoveredWebStream>): List<DiscoveredWebStream> {
        fun score(item: DiscoveredWebStream): Int {
            val base = when (item.formatLabel) {
                "AAC+", "AAC" -> 100
                "MP3" -> 95
                "HLS" -> 90
                "OGG", "OPUS" -> 85
                "Stream" -> 70
                "PLS", "M3U" -> 60
                else -> 50
            }
            return base + if (item.sourceHint == "HTML audio tag") 20 else 0
        }
        return items
            .distinctBy { it.url.lowercase(Locale.ROOT) }
            .sortedByDescending(::score)
            .take(12)
    }

    private fun looksLikeRadioStreamUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (host.isEmpty() || isIgnoredHost(host)) return false
        val pathLower = uri.path?.lowercase(Locale.ROOT).orEmpty()
        if (ignoredExtensions.any { pathLower.endsWith(it) }) return false

        val fullLower = url.lowercase(Locale.ROOT)
        if (streamingHostKeywords.any { fullLower.contains(it) }) return true
        if (fullLower.contains("/proxy/") ||
            fullLower.contains("?mp=/") ||
            pathLower.endsWith("/;") ||
            pathLower.endsWith("/stream") ||
            pathLower.endsWith("/listen") ||
            pathLower.endsWith("/live") ||
            pathLower.contains("/stream/")
        ) {
            return true
        }
        if (uri.port in 1024..65535 && pathLower.length <= 40) return true
        return false
    }

    fun detectFormatLabel(url: String): String {
        val lower = url.substringBefore('?').lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".m3u8") -> "HLS"
            lower.endsWith(".mp3") -> "MP3"
            lower.endsWith(".aacp") -> "AAC+"
            lower.endsWith(".aac") -> "AAC"
            lower.endsWith(".ogg") || lower.endsWith(".oga") -> "OGG"
            lower.endsWith(".opus") -> "OPUS"
            lower.endsWith(".pls") -> "PLS"
            lower.endsWith(".m3u") -> "M3U"
            url.contains("aac", ignoreCase = true) -> "AAC"
            url.contains("mp3", ignoreCase = true) -> "MP3"
            else -> "Stream"
        }
    }

    private fun detectFormatFromContentType(contentType: String, url: String): String {
        val ct = contentType.lowercase(Locale.ROOT)
        return when {
            ct.contains("mpegurl") -> "HLS"
            ct.contains("aacp") -> "AAC+"
            ct.contains("aac") -> "AAC"
            ct.contains("mpeg") -> "MP3"
            ct.contains("ogg") -> "OGG"
            ct.contains("opus") -> "OPUS"
            ct.contains("scpls") -> "PLS"
            else -> detectFormatLabel(url)
        }
    }

    private fun isIgnoredHost(host: String): Boolean =
        ignoredHosts.any { host == it || host.endsWith(".$it") }

    private fun normalizeInputUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.contains("://")) trimmed else "https://$trimmed"
    }

    private data class FetchedPage(
        val finalUrl: String,
        val contentType: String,
        val icyName: String,
        val body: String,
    )

    private fun fetchPage(urlString: String, referer: String? = null): FetchedPage {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 DareWorldRadioAndroid/${BuildConfig.VERSION_NAME}",
            )
            setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            if (!referer.isNullOrBlank()) {
                setRequestProperty("Referer", referer)
            }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            val contentType = conn.contentType.orEmpty().substringBefore(';').trim()
            val icyName = conn.getHeaderField("icy-name").orEmpty().trim()
            val finalUrl = conn.url?.toString() ?: urlString
            if (contentType.startsWith("audio/", ignoreCase = true)) {
                return FetchedPage(finalUrl, contentType, icyName, "")
            }
            val body = conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16_384)
                var total = 0
                val maxBytes = 384 * 1024
                while (total < maxBytes) {
                    val n = input.read(buf, 0, minOf(buf.size, maxBytes - total))
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
                String(out.toByteArray(), StandardCharsets.UTF_8)
            }
            FetchedPage(finalUrl, contentType, icyName, body)
        } finally {
            conn.disconnect()
        }
    }
}
