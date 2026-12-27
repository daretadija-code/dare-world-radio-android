// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import android.util.JsonReader
import android.util.JsonToken
import com.dareworldradio.android.domain.model.CatalogManifest
import com.dareworldradio.android.domain.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.GZIPInputStream

data class UnifiedCatalogSyncOutcome(
    val appliedUpdate: Boolean,
    val catalogVersion: String,
    val syncedStationsCount: Int,
    val removedStaleCount: Int,
    val manifest: CatalogManifest,
)

data class CuratedCatalogPatch(
    val catalogVersion: String,
    val updatedAtUtc: String,
    val upsertStations: List<RadioStation>,
    val removeUuids: List<String>,
) {
    val syncToken: String
        get() = "$catalogVersion|$updatedAtUtc"
}

data class CuratedCatalogSyncOutcome(
    val appliedUpdate: Boolean,
    val catalogVersion: String,
    val upsertedCount: Int,
    val removedCount: Int,
)

/**
 * Downloads and verifies central catalog updates shared identically between Windows and Android:
 * 1. Lightweight `Catalog/curated_stations.json` delta updates (new stations, URL fixes, duplicate removals)
 * 2. Full standalone `catalog-manifest.json` + `catalog.db.gz` SHA-256 verified updates from GitHub.
 */
class RemoteCatalogUpdater(
    private val installer: BundledCatalogInstaller,
    private val manifestUrl: String = OFFICIAL_MANIFEST_URL,
    private val fallbackManifestUrl: String = FALLBACK_ANDROID_MANIFEST_URL,
    private val defaultCatalogGzUrl: String = OFFICIAL_CATALOG_GZ_URL,
    private val curatedCatalogUrl: String = OFFICIAL_CURATED_CATALOG_URL,
    private val defaultUnifiedJsonGzUrl: String = OFFICIAL_UNIFIED_JSON_GZ_URL,
    private val fallbackUnifiedJsonGzUrl: String = FALLBACK_UNIFIED_JSON_GZ_URL,
) {

    /**
     * Synchronizes Android with the single unified JSON radio catalog (`stations_catalog.json.gz`)
     * shared identically with Windows via `Catalog/catalog-manifest.json` (SHA-256 verified).
     * Streams JSON objects in 150-station WAL batches so Android 11+ low-RAM devices stay smooth.
     * Never calls Radio Browser API.
     */
    suspend fun syncUnifiedJsonCatalogFromGitHub(
        dbHelper: CatalogDatabaseHelper,
        forceApply: Boolean = false,
    ): Result<UnifiedCatalogSyncOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val manifestJson = runCatching { downloadText(manifestUrl) }
                .getOrElse { downloadText(fallbackManifestUrl) }
            val manifest = CatalogIntegrityVerifier.parseManifest(manifestJson)

            val installedJsonSha = installer.installedJsonSha256()
            if (!forceApply &&
                manifest.jsonSha256.isNotBlank() &&
                installedJsonSha.equals(manifest.jsonSha256, ignoreCase = true)
            ) {
                return@runCatching UnifiedCatalogSyncOutcome(
                    appliedUpdate = false,
                    catalogVersion = manifest.catalogVersion,
                    syncedStationsCount = 0,
                    removedStaleCount = 0,
                    manifest = manifest,
                )
            }

            val candidateUrls = buildList {
                if (manifest.jsonUrl.isNotBlank()) add(manifest.jsonUrl)
                if (manifest.jsonFallbackUrl.isNotBlank()) add(manifest.jsonFallbackUrl)
                add(defaultUnifiedJsonGzUrl)
                add(fallbackUnifiedJsonGzUrl)
            }.distinct()

            val tempGz = File(installer.cacheDir(), "stations_catalog_${System.currentTimeMillis()}.json.gz.tmp")
            try {
                downloadAndVerifyUnifiedJsonGz(candidateUrls, tempGz, manifest)

                val syncToken = "unified-${manifest.catalogVersion}-${UUID.randomUUID()}"
                var totalSynced = 0
                val isGzip = isGzipFile(tempGz)

                tempGz.inputStream().buffered(32_768).use { rawIn ->
                    val jsonStream: InputStream = if (isGzip) GZIPInputStream(rawIn, 32_768) else rawIn
                    jsonStream.use { stream ->
                        totalSynced = streamUnifiedCatalogJson(
                            inputStream = stream,
                            fallbackUpdatedAtUtc = manifest.generatedAtUtc,
                            batchSize = 150,
                        ) { batch ->
                            dbHelper.upsertUnifiedCatalogBatch(batch, syncToken)
                        }
                    }
                }

                check(totalSynced >= 100) {
                    "Unified JSON catalog contained too few valid stations ($totalSynced)"
                }

                val removedStale = dbHelper.pruneStaleUnifiedCatalogStations(syncToken)
                installer.markUnifiedJsonCatalogApplied(manifest.catalogVersion, manifest.jsonSha256)

                UnifiedCatalogSyncOutcome(
                    appliedUpdate = true,
                    catalogVersion = manifest.catalogVersion,
                    syncedStationsCount = totalSynced,
                    removedStaleCount = removedStale,
                    manifest = manifest,
                )
            } finally {
                if (tempGz.exists()) tempGz.delete()
            }
        }
    }

    private fun downloadAndVerifyUnifiedJsonGz(
        urls: List<String>,
        targetFile: File,
        manifest: CatalogManifest,
    ) {
        var lastError: Throwable? = null
        for (urlStr in urls) {
            val attempt = runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 60_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    val code = conn.responseCode
                    check(code in 200..299) { "HTTP $code downloading unified JSON catalog" }
                    val gzDigest = MessageDigest.getInstance("SHA-256")
                    conn.inputStream.use { netIn ->
                        DigestInputStream(netIn, gzDigest).use { checked ->
                            targetFile.outputStream().buffered(32_768).use { out ->
                                val buf = ByteArray(32_768)
                                var n = checked.read(buf)
                                while (n != -1) {
                                    if (n > 0) out.write(buf, 0, n)
                                    n = checked.read(buf)
                                }
                            }
                        }
                    }
                    val actualGzSha = gzDigest.digest().joinToString("") { "%02x".format(it) }
                    val isGzip = isGzipFile(targetFile)
                    if (isGzip && manifest.jsonGzSha256.isNotBlank()) {
                        check(CatalogIntegrityVerifier.matchesSha256(actualGzSha, manifest.jsonGzSha256)) {
                            "Unified JSON catalog GZip SHA-256 verification failed"
                        }
                    }
                    if (manifest.jsonSha256.isNotBlank()) {
                        val jsonDigest = MessageDigest.getInstance("SHA-256")
                        targetFile.inputStream().buffered(32_768).use { rawIn ->
                            val dec: InputStream = if (isGzip) GZIPInputStream(rawIn, 32_768) else rawIn
                            dec.use { s ->
                                val buf = ByteArray(32_768)
                                var n = s.read(buf)
                                while (n != -1) {
                                    if (n > 0) jsonDigest.update(buf, 0, n)
                                    n = s.read(buf)
                                }
                            }
                        }
                        val actualJsonSha = jsonDigest.digest().joinToString("") { "%02x".format(it) }
                        check(CatalogIntegrityVerifier.matchesSha256(actualJsonSha, manifest.jsonSha256)) {
                            "Unified JSON catalog SHA-256 verification failed"
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
            if (attempt.isSuccess) return
            lastError = attempt.exceptionOrNull()
            if (targetFile.exists()) targetFile.delete()
        }
        throw (lastError ?: IllegalStateException("Failed to download unified JSON catalog"))
    }

    private fun isGzipFile(file: File): Boolean {
        if (!file.exists() || file.length() < 2L) return false
        val header = ByteArray(2)
        file.inputStream().use { it.read(header) }
        return header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()
    }

    suspend fun syncCuratedCatalogFromGitHub(
        dbHelper: CatalogDatabaseHelper,
        forceApply: Boolean = false,
    ): Result<CuratedCatalogSyncOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val json = downloadText(curatedCatalogUrl)
            val patch = parseCuratedCatalogPatch(json)
            val currentToken = installer.installedCuratedToken()
            val installedVersion = installer.installedCatalogVersion()

            if (!forceApply && patch.catalogVersion.isNotBlank() &&
                CatalogIntegrityVerifier.isVersionNewer(installedVersion, patch.catalogVersion)
            ) {
                return@runCatching CuratedCatalogSyncOutcome(
                    appliedUpdate = false,
                    catalogVersion = installedVersion,
                    upsertedCount = 0,
                    removedCount = 0,
                )
            }

            if (!forceApply && patch.syncToken.isNotBlank() && patch.syncToken == currentToken) {
                return@runCatching CuratedCatalogSyncOutcome(
                    appliedUpdate = false,
                    catalogVersion = patch.catalogVersion,
                    upsertedCount = 0,
                    removedCount = 0,
                )
            }

            val removed = dbHelper.removeStationUuids(patch.removeUuids)
            if (patch.upsertStations.isNotEmpty()) {
                dbHelper.upsertStations(patch.upsertStations)
            }
            installer.markCuratedCatalogApplied(patch.catalogVersion, patch.syncToken)

            CuratedCatalogSyncOutcome(
                appliedUpdate = true,
                catalogVersion = patch.catalogVersion,
                upsertedCount = patch.upsertStations.size,
                removedCount = removed,
            )
        }
    }

    suspend fun updateCatalogFromGitHub(dbHelper: CatalogDatabaseHelper): Result<CatalogManifest> =
        withContext(Dispatchers.IO) {
            runCatching {
                val manifestJson = runCatching { downloadText(manifestUrl) }
                    .getOrElse { downloadText(fallbackManifestUrl) }
                val manifest = CatalogIntegrityVerifier.parseManifest(manifestJson)
                if (installer.installedCatalogVersion() == manifest.catalogVersion &&
                    installer.installedDbSha256().equals(manifest.dbSha256, ignoreCase = true)
                ) {
                    return@runCatching manifest
                }
                val downloadUrl = manifest.downloadUrl.ifBlank { defaultCatalogGzUrl }

                val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 60_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    val code = conn.responseCode
                    check(code in 200..299) { "HTTP $code downloading catalog" }
                    conn.inputStream.use { stream ->
                        installer.installFromVerifiedGzipStream(dbHelper, stream, manifest).getOrThrow()
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

    private fun downloadText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            check(code in 200..299) { "HTTP $code checking central catalog" }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val OFFICIAL_CURATED_CATALOG_URL =
            "https://raw.githubusercontent.com/daretadija-code/dare-world-radio/main/Catalog/curated_stations.json"
        const val OFFICIAL_MANIFEST_URL =
            "https://raw.githubusercontent.com/daretadija-code/dare-world-radio/main/Catalog/catalog-manifest.json"
        const val FALLBACK_ANDROID_MANIFEST_URL =
            "https://github.com/daretadija-code/dare-world-radio-android/releases/latest/download/catalog-manifest.json"
        const val OFFICIAL_CATALOG_GZ_URL =
            "https://github.com/daretadija-code/dare-world-radio/releases/latest/download/catalog.db.gz"
        const val OFFICIAL_UNIFIED_JSON_GZ_URL =
            "https://github.com/daretadija-code/dare-world-radio/releases/latest/download/stations_catalog.json.gz"
        const val FALLBACK_UNIFIED_JSON_GZ_URL =
            "https://raw.githubusercontent.com/daretadija-code/dare-world-radio/main/Catalog/stations_catalog.json.gz"
        private val USER_AGENT: String
            get() = "DareWorldRadioAndroid/${com.dareworldradio.android.BuildConfig.VERSION_NAME}"

        /**
         * Memory-safe streaming parser for `stations_catalog.json` (Android 11+ low-RAM safe).
         * Reads station objects incrementally via [JsonReader] and flushes batches of [batchSize].
         */
        fun streamUnifiedCatalogJson(
            inputStream: InputStream,
            fallbackUpdatedAtUtc: String = "",
            batchSize: Int = 150,
            onBatch: (List<RadioStation>) -> Unit,
        ): Int {
            var total = 0
            var docUpdatedAt = fallbackUpdatedAtUtc
            val batch = ArrayList<RadioStation>(batchSize)

            JsonReader(BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 16_384)).use { reader ->
                reader.isLenient = true
                if (reader.peek() != JsonToken.BEGIN_OBJECT) return 0
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "updated_at_utc" -> {
                            val v = readNextStringOrEmpty(reader)
                            if (v.isNotBlank()) docUpdatedAt = v
                        }
                        "stations" -> {
                            if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                                reader.beginArray()
                                while (reader.hasNext()) {
                                    if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                                        reader.skipValue()
                                        continue
                                    }
                                    val st = readUnifiedStationObject(reader, docUpdatedAt)
                                    if (st != null) {
                                        batch.add(st)
                                        total++
                                        if (batch.size >= batchSize) {
                                            onBatch(batch.toList())
                                            batch.clear()
                                        }
                                    }
                                }
                                reader.endArray()
                            } else {
                                reader.skipValue()
                            }
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
            if (batch.isNotEmpty()) {
                onBatch(batch.toList())
                batch.clear()
            }
            return total
        }

        /**
         * Parses a unified JSON catalog document (used in JVM unit tests and small-payload validation).
         */
        fun parseUnifiedCatalogJson(json: String): List<RadioStation> {
            val root = JSONObject(json)
            val updatedAt = root.optString("updated_at_utc", "").trim()
            val arr = root.optJSONArray("stations") ?: return emptyList()
            val result = ArrayList<RadioStation>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uuid = obj.optString("station_uuid", "").trim()
                val name = obj.optString("name", "").trim()
                val url = obj.optString("url", "").trim()
                val resolved = obj.optString("url_resolved", "").trim().ifBlank { url }
                if (uuid.isEmpty() || name.isEmpty() || resolved.isEmpty()) continue
                if (!resolved.startsWith("http://", ignoreCase = true) && !resolved.startsWith("https://", ignoreCase = true)) continue
                result.add(
                    RadioStation(
                        stationUuid = uuid,
                        name = name,
                        streamUrl = url.ifBlank { resolved },
                        resolvedUrl = resolved,
                        homepage = obj.optString("homepage", "").trim(),
                        favicon = obj.optString("favicon", "").trim(),
                        country = obj.optString("country", "").trim(),
                        countryCode = obj.optString("country_code", "").trim().uppercase(),
                        continent = obj.optString("continent", "Other").trim().ifBlank { "Other" },
                        state = obj.optString("state", "").trim(),
                        city = obj.optString("city", "").trim(),
                        tags = obj.optString("tags", "").trim(),
                        language = obj.optString("language", "").trim(),
                        codec = obj.optString("codec", "").trim().uppercase(),
                        bitrate = obj.optInt("bitrate", 0).coerceAtLeast(0),
                        votes = obj.optInt("votes", 0).coerceAtLeast(0),
                        clickCount = obj.optInt("click_count", obj.optInt("votes", 0)).coerceAtLeast(0),
                        isHls = obj.optBoolean("is_hls", resolved.contains(".m3u8", ignoreCase = true)),
                        isCustom = false,
                        categories = obj.optString("categories", "").trim(),
                        source = obj.optString("source", "dare-unified").trim().ifBlank { "dare-unified" },
                        addedAtUtc = obj.optString("added_at_utc", updatedAt).trim().ifBlank { updatedAt },
                        backupUrl1 = obj.optString("backup_url_1", "").trim(),
                        backupUrl2 = obj.optString("backup_url_2", "").trim(),
                        sampleRate = obj.optInt("sample_rate", 0).coerceAtLeast(0),
                        channels = obj.optInt("channels", 0).coerceAtLeast(0),
                        streamHealthCategory = obj.optString("stream_health_category", "").trim(),
                    )
                )
            }
            return result
        }

        private fun readUnifiedStationObject(reader: JsonReader, fallbackAddedAt: String): RadioStation? {
            var uuid = ""
            var name = ""
            var url = ""
            var resolved = ""
            var homepage = ""
            var favicon = ""
            var country = ""
            var countryCode = ""
            var continent = "Other"
            var state = ""
            var city = ""
            var tags = ""
            var language = ""
            var codec = ""
            var bitrate = 0
            var votes = 0
            var clickCount = -1
            var isHls = false
            var categories = ""
            var source = "dare-unified"
            var addedAt = ""
            var backup1 = ""
            var backup2 = ""
            var sampleRate = 0
            var channels = 0
            var healthCategory = ""

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "station_uuid" -> uuid = readNextStringOrEmpty(reader)
                    "name" -> name = readNextStringOrEmpty(reader)
                    "url" -> url = readNextStringOrEmpty(reader)
                    "url_resolved" -> resolved = readNextStringOrEmpty(reader)
                    "homepage" -> homepage = readNextStringOrEmpty(reader)
                    "favicon" -> favicon = readNextStringOrEmpty(reader)
                    "country" -> country = readNextStringOrEmpty(reader)
                    "country_code" -> countryCode = readNextStringOrEmpty(reader).uppercase()
                    "continent" -> continent = readNextStringOrEmpty(reader).ifBlank { "Other" }
                    "state" -> state = readNextStringOrEmpty(reader)
                    "city" -> city = readNextStringOrEmpty(reader)
                    "tags" -> tags = readNextStringOrEmpty(reader)
                    "language" -> language = readNextStringOrEmpty(reader)
                    "codec" -> codec = readNextStringOrEmpty(reader).uppercase()
                    "bitrate" -> bitrate = readNextIntOrZero(reader).coerceAtLeast(0)
                    "votes" -> votes = readNextIntOrZero(reader).coerceAtLeast(0)
                    "click_count" -> clickCount = readNextIntOrZero(reader).coerceAtLeast(0)
                    "is_hls" -> isHls = readNextBoolOrFalse(reader)
                    "categories" -> categories = readNextStringOrEmpty(reader)
                    "source" -> source = readNextStringOrEmpty(reader).ifBlank { "dare-unified" }
                    "added_at_utc" -> addedAt = readNextStringOrEmpty(reader)
                    "backup_url_1" -> backup1 = readNextStringOrEmpty(reader)
                    "backup_url_2" -> backup2 = readNextStringOrEmpty(reader)
                    "sample_rate" -> sampleRate = readNextIntOrZero(reader).coerceAtLeast(0)
                    "channels" -> channels = readNextIntOrZero(reader).coerceAtLeast(0)
                    "stream_health_category" -> healthCategory = readNextStringOrEmpty(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            val effUrl = resolved.ifBlank { url }
            if (uuid.isEmpty() || name.isEmpty() || effUrl.isEmpty()) return null
            if (!effUrl.startsWith("http://", ignoreCase = true) && !effUrl.startsWith("https://", ignoreCase = true)) return null

            return RadioStation(
                stationUuid = uuid,
                name = name,
                streamUrl = url.ifBlank { effUrl },
                resolvedUrl = effUrl,
                homepage = homepage,
                favicon = favicon,
                country = country,
                countryCode = countryCode,
                continent = continent,
                state = state,
                city = city,
                tags = tags,
                language = language,
                codec = codec,
                bitrate = bitrate,
                votes = votes,
                clickCount = if (clickCount >= 0) clickCount else votes,
                isHls = isHls || effUrl.contains(".m3u8", ignoreCase = true),
                isCustom = false,
                categories = categories,
                source = source,
                addedAtUtc = addedAt.ifBlank { fallbackAddedAt },
                backupUrl1 = backup1,
                backupUrl2 = backup2,
                sampleRate = sampleRate,
                channels = channels,
                streamHealthCategory = healthCategory,
            )
        }

        private fun readNextStringOrEmpty(reader: JsonReader): String = when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); "" }
            JsonToken.STRING -> reader.nextString().trim()
            JsonToken.NUMBER -> reader.nextString().trim()
            JsonToken.BOOLEAN -> reader.nextBoolean().toString()
            else -> { reader.skipValue(); "" }
        }

        private fun readNextIntOrZero(reader: JsonReader): Int = when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); 0 }
            JsonToken.NUMBER -> runCatching { reader.nextInt() }.getOrDefault(0)
            JsonToken.STRING -> reader.nextString().trim().toIntOrNull() ?: 0
            else -> { reader.skipValue(); 0 }
        }

        private fun readNextBoolOrFalse(reader: JsonReader): Boolean = when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); false }
            JsonToken.BOOLEAN -> reader.nextBoolean()
            JsonToken.NUMBER -> runCatching { reader.nextInt() != 0 }.getOrDefault(false)
            JsonToken.STRING -> reader.nextString().trim().let { it.equals("true", ignoreCase = true) || it == "1" }
            else -> { reader.skipValue(); false }
        }

        fun parseCuratedCatalogPatch(json: String): CuratedCatalogPatch {
            val root = JSONObject(json)
            val version = root.optString("catalog_version", "").trim()
            val updatedAt = root.optString("updated_at_utc", "").trim()

            val stations = mutableListOf<RadioStation>()
            val upsertArr = root.optJSONArray("upsert_stations")
            if (upsertArr != null) {
                for (i in 0 until upsertArr.length()) {
                    val obj = upsertArr.optJSONObject(i) ?: continue
                    val uuid = obj.optString("station_uuid", "").trim()
                    val name = obj.optString("name", "").trim()
                    val url = obj.optString("url", "").trim()
                    val resolved = obj.optString("url_resolved", "").trim().ifBlank { url }
                    if (uuid.isEmpty() || name.isEmpty() || resolved.isEmpty()) continue

                    stations.add(
                        RadioStation(
                            stationUuid = uuid,
                            name = name,
                            streamUrl = url.ifBlank { resolved },
                            resolvedUrl = resolved,
                            homepage = obj.optString("homepage", "").trim(),
                            favicon = obj.optString("favicon", "").trim(),
                            country = obj.optString("country", "").trim(),
                            countryCode = obj.optString("country_code", "").trim().uppercase(),
                            continent = obj.optString("continent", "Europe").trim().ifBlank { "Europe" },
                            state = obj.optString("state", "").trim(),
                            city = obj.optString("city", "").trim(),
                            tags = obj.optString("tags", "").trim(),
                            language = obj.optString("language", "").trim(),
                            codec = obj.optString("codec", "").trim().uppercase(),
                            bitrate = obj.optInt("bitrate", 0).coerceAtLeast(0),
                            votes = obj.optInt("votes", 0).coerceAtLeast(0),
                            clickCount = obj.optInt("votes", 0).coerceAtLeast(0),
                            isHls = obj.optBoolean("is_hls", resolved.contains(".m3u8", ignoreCase = true)),
                            isCustom = false,
                            categories = obj.optString("categories", "").trim(),
                            source = obj.optString("source", "dare-curated").trim().ifBlank { "dare-curated" },
                            addedAtUtc = updatedAt,
                            backupUrl1 = obj.optString("backup_url_1", "").trim(),
                            backupUrl2 = obj.optString("backup_url_2", "").trim(),
                            sampleRate = obj.optInt("sample_rate", 0).coerceAtLeast(0),
                            channels = obj.optInt("channels", 0).coerceAtLeast(0),
                            streamHealthCategory = obj.optString("stream_health_category", "").trim(),
                        )
                    )
                }
            }

            val removeUuids = mutableListOf<String>()
            val removeArr = root.optJSONArray("remove_uuids")
            if (removeArr != null) {
                for (i in 0 until removeArr.length()) {
                    val uuid = removeArr.optString(i, "").trim()
                    if (uuid.isNotEmpty()) removeUuids.add(uuid)
                }
            }

            return CuratedCatalogPatch(
                catalogVersion = version,
                updatedAtUtc = updatedAt,
                upsertStations = stations,
                removeUuids = removeUuids,
            )
        }
    }
}
