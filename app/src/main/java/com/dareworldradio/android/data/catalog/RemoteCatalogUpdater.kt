// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import com.dareworldradio.android.domain.model.CatalogManifest
import com.dareworldradio.android.domain.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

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
) {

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
        private val USER_AGENT: String
            get() = "DareWorldRadioAndroid/${com.dareworldradio.android.BuildConfig.VERSION_NAME}"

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
