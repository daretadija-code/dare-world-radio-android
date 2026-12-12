// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.remote

import com.dareworldradio.android.domain.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Lightweight client for the public Radio Browser API (https://www.radio-browser.info/)
 * with automatic mirror failover, preferred healthy mirror reuse, and zero third-party HTTP deps.
 */
class RadioBrowserApiClient(
    private val mirrors: List<String> = DEFAULT_MIRRORS,
) {

    @Volatile
    private var lastWorkingMirror: String? = null

    suspend fun fetchTopStations(limit: Int = 500): Result<List<RadioStation>> =
        withContext(Dispatchers.IO) {
            val path = "/json/stations/topvote/$limit?hidebroken=true"
            fetchStationListWithFailover(path)
        }

    suspend fun fetchStationsByCountryCode(
        countryCode: String,
        limit: Int = 300,
    ): Result<List<RadioStation>> = withContext(Dispatchers.IO) {
        val cleanCode = countryCode.trim().uppercase()
        val path = "/json/stations/bycountrycodeexact/$cleanCode?hidebroken=true&order=votes&reverse=true&limit=$limit"
        fetchStationListWithFailover(path)
    }

    private fun fetchStationListWithFailover(path: String): Result<List<RadioStation>> {
        val orderedMirrors = buildList {
            lastWorkingMirror?.let { add(it) }
            mirrors.forEach { if (it != lastWorkingMirror) add(it) }
        }

        var lastError: Throwable? = null
        for (mirror in orderedMirrors) {
            val attempt = runCatching {
                val url = URL("https://$mirror$path")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 12_000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        error("HTTP $code from $mirror")
                    }
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    parseStationsJson(body)
                } finally {
                    conn.disconnect()
                }
            }
            if (attempt.isSuccess) {
                lastWorkingMirror = mirror
                return attempt
            }
            lastError = attempt.exceptionOrNull()
            if (mirror == lastWorkingMirror) {
                lastWorkingMirror = null
            }
        }
        return Result.failure(lastError ?: IllegalStateException("All Radio Browser mirrors failed"))
    }

    companion object {
        const val USER_AGENT = "DareWorldRadioAndroid/2.8.0 (+https://github.com/daretadija-code/dare-world-radio-android)"

        val DEFAULT_MIRRORS = listOf(
            "de1.api.radio-browser.info",
            "fi1.api.radio-browser.info",
            "at1.api.radio-browser.info",
            "nl1.api.radio-browser.info",
        )

        private val whitespaceRegex = Regex("\\s+")

        fun parseStationsJson(json: String): List<RadioStation> {
            val array = JSONArray(json)
            val nowUtc = Instant.now().toString()
            val results = ArrayList<RadioStation>(array.length())
            val seenUrls = HashSet<String>(array.length())

            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val uuid = obj.optCleanString("stationuuid")
                val name = obj.optCleanString("name")
                val url = obj.optCleanString("url")
                val resolved = obj.optCleanString("url_resolved")
                val effective = resolved.ifBlank { url }

                if (uuid.isEmpty() || name.isEmpty() || effective.isEmpty()) continue
                if (!effective.startsWith("http://", ignoreCase = true) &&
                    !effective.startsWith("https://", ignoreCase = true)
                ) {
                    continue
                }
                if (!seenUrls.add(effective.lowercase())) continue

                results.add(
                    RadioStation(
                        stationUuid = uuid,
                        name = name,
                        streamUrl = url.ifBlank { effective },
                        resolvedUrl = resolved,
                        country = obj.optCleanString("country"),
                        countryCode = obj.optCleanString("countrycode").uppercase(),
                        continent = "",
                        city = obj.optCleanString("state"),
                        tags = obj.optCleanString("tags"),
                        language = obj.optCleanString("language"),
                        codec = obj.optCleanString("codec"),
                        bitrate = obj.optInt("bitrate", 0),
                        votes = obj.optInt("votes", 0),
                        clickCount = obj.optInt("clickcount", 0),
                        isHls = obj.optInt("hls", 0) == 1 || effective.contains(".m3u8", ignoreCase = true),
                        isCustom = false,
                        source = "radio-browser.info",
                        addedAtUtc = nowUtc,
                    )
                )
            }
            return results
        }

        private fun JSONObject.optCleanString(key: String): String {
            if (!has(key) || isNull(key)) return ""
            return whitespaceRegex.replace(optString(key, ""), " ").trim()
        }
    }
}
