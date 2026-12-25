// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.remote

import android.util.JsonReader
import android.util.JsonToken
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.domain.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Low-memory streaming client for the public Radio Browser API (https://www.radio-browser.info/)
 * with automatic mirror failover, preferred healthy mirror reuse, and Android 11+ low-RAM safety.
 */
class RadioBrowserApiClient(
    private val mirrors: List<String> = DEFAULT_MIRRORS,
) {

    @Volatile
    private var lastWorkingMirror: String? = null

    suspend fun fetchTopStations(limit: Int = 350): Result<List<RadioStation>> =
        withContext(Dispatchers.IO) {
            val safeLimit = limit.coerceIn(20, 500)
            val path = "/json/stations/topvote/$safeLimit?hidebroken=true"
            fetchStationListWithFailover(path)
        }

    suspend fun fetchStationsByCountryCode(
        countryCode: String,
        limit: Int = 150,
    ): Result<List<RadioStation>> = withContext(Dispatchers.IO) {
        val cleanCode = countryCode.trim().uppercase()
        val safeLimit = limit.coerceIn(10, 300)
        val path = "/json/stations/bycountrycodeexact/$cleanCode?hidebroken=true&order=votes&reverse=true&limit=$safeLimit"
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
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        error("HTTP $code from $mirror")
                    }
                    conn.inputStream.use { stream ->
                        parseStationsStreaming(stream)
                    }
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
        val USER_AGENT: String
            get() = "DareWorldRadioAndroid/${BuildConfig.VERSION_NAME} (+https://github.com/daretadija-code/dare-world-radio-android)"

        val DEFAULT_MIRRORS = listOf(
            "de1.api.radio-browser.info",
            "fi1.api.radio-browser.info",
            "at1.api.radio-browser.info",
            "nl1.api.radio-browser.info",
        )

        private val whitespaceRegex = Regex("\\s+")

        /**
         * Streaming parser using Android's native [JsonReader] so older Android 11 devices
         * never allocate multi-megabyte JSON strings or DOM trees in heap memory.
         */
        fun parseStationsStreaming(inputStream: InputStream): List<RadioStation> {
            val nowUtc = Instant.now().toString()
            val results = ArrayList<RadioStation>(256)
            val seenUrls = HashSet<String>(256)

            JsonReader(BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 16_384)).use { reader ->
                reader.isLenient = true
                if (reader.peek() != JsonToken.BEGIN_ARRAY) return emptyList()
                reader.beginArray()
                while (reader.hasNext()) {
                    if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                        reader.skipValue()
                        continue
                    }
                    var uuid = ""
                    var name = ""
                    var url = ""
                    var resolved = ""
                    var country = ""
                    var countryCode = ""
                    var state = ""
                    var tags = ""
                    var language = ""
                    var codec = ""
                    var bitrate = 0
                    var votes = 0
                    var clickCount = 0
                    var hls = 0

                    reader.beginObject()
                    while (reader.hasNext()) {
                        val key = reader.nextName()
                        if (reader.peek() == JsonToken.NULL) {
                            reader.nextNull()
                            continue
                        }
                        when (key) {
                            "stationuuid" -> uuid = cleanText(reader.nextString())
                            "name" -> name = cleanText(reader.nextString())
                            "url" -> url = cleanText(reader.nextString())
                            "url_resolved" -> resolved = cleanText(reader.nextString())
                            "country" -> country = cleanText(reader.nextString())
                            "countrycode" -> countryCode = cleanText(reader.nextString()).uppercase()
                            "state" -> state = cleanText(reader.nextString())
                            "tags" -> tags = cleanText(reader.nextString())
                            "language" -> language = cleanText(reader.nextString())
                            "codec" -> codec = cleanText(reader.nextString())
                            "bitrate" -> bitrate = safeNextInt(reader)
                            "votes" -> votes = safeNextInt(reader)
                            "clickcount" -> clickCount = safeNextInt(reader)
                            "hls" -> hls = safeNextInt(reader)
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()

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
                            country = country,
                            countryCode = countryCode,
                            continent = "",
                            city = state,
                            tags = tags,
                            language = language,
                            codec = codec,
                            bitrate = bitrate.coerceAtLeast(0),
                            votes = votes.coerceAtLeast(0),
                            clickCount = clickCount.coerceAtLeast(0),
                            isHls = hls == 1 || effective.contains(".m3u8", ignoreCase = true),
                            isCustom = false,
                            source = "radio-browser.info",
                            addedAtUtc = nowUtc,
                        )
                    )
                }
                reader.endArray()
            }
            return results
        }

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
                        bitrate = obj.optInt("bitrate", 0).coerceAtLeast(0),
                        votes = obj.optInt("votes", 0).coerceAtLeast(0),
                        clickCount = obj.optInt("clickcount", 0).coerceAtLeast(0),
                        isHls = obj.optInt("hls", 0) == 1 || effective.contains(".m3u8", ignoreCase = true),
                        isCustom = false,
                        source = "radio-browser.info",
                        addedAtUtc = nowUtc,
                    )
                )
            }
            return results
        }

        private fun safeNextInt(reader: JsonReader): Int = try {
            when (reader.peek()) {
                JsonToken.NUMBER -> reader.nextDouble().toInt()
                JsonToken.STRING -> reader.nextString().trim().toIntOrNull() ?: 0
                JsonToken.BOOLEAN -> if (reader.nextBoolean()) 1 else 0
                else -> {
                    reader.skipValue()
                    0
                }
            }
        } catch (_: Exception) {
            runCatching { reader.skipValue() }
            0
        }

        private fun cleanText(raw: String): String =
            whitespaceRegex.replace(raw, " ").trim()

        private fun JSONObject.optCleanString(key: String): String {
            if (!has(key) || isNull(key)) return ""
            return cleanText(optString(key, ""))
        }
    }
}
