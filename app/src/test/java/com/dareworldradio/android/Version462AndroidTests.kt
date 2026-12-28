// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only

package com.dareworldradio.android

import com.dareworldradio.android.data.catalog.CatalogIntegrityVerifier
import com.dareworldradio.android.data.catalog.RemoteCatalogUpdater
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class Version462AndroidTests {

    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(dir, "version.json").exists()) return dir
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate Android repository root.")
    }

    @Test
    fun version462_manifestIncludesUnifiedJsonCatalogFields_AndMatchesBundledDb() {
        val root = findRepoRoot()
        val vJson = JSONObject(File(root, "version.json").readText())
        assertEquals("4.6.4", vJson.getString("version"))
        assertEquals("4.6.4.0", vJson.getString("assemblyVersion"))
        assertEquals(40604, vJson.getInt("androidVersionCode"))
        assertEquals("v4.6.4", vJson.getString("releaseTag"))

        val catDir = File(root, "app/src/main/assets/catalog")
        val manifestRaw = File(catDir, "catalog-manifest.json").readText()
        val manifest = CatalogIntegrityVerifier.parseManifest(manifestRaw)

        assertEquals("4.6.3", manifest.catalogVersion)
        assertEquals(85002, manifest.stationCount)
        assertEquals(244, manifest.countryCount)
        assertTrue(manifest.cityCount >= 3968)
        assertTrue(manifest.jsonUrl.endsWith("stations_catalog.json.gz"))
        assertTrue(manifest.jsonFallbackUrl.endsWith("Catalog/stations_catalog.json.gz"))
        assertEquals(64, manifest.jsonSha256.length)
        assertEquals(64, manifest.jsonGzSha256.length)
        assertTrue(manifest.jsonSizeBytes > 10_000_000L)
        assertTrue(manifest.jsonGzSizeBytes > 1_000_000L)

        val binBytes = File(catDir, "catalog.db.bin").readBytes()
        val actualSha = MessageDigest.getInstance("SHA-256").digest(binBytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals(manifest.gzipSha256, actualSha)
    }

    @Test
    fun parseUnifiedCatalogJson_parsesStationsAndFiltersInvalidUrls() {
        val sampleJson = """
            {
              "schema_version": 2,
              "catalog_version": "4.6.2",
              "updated_at_utc": "2026-12-27T14:30:00Z",
              "station_count": 3,
              "stations": [
                {
                  "station_uuid": "dwr-rs-sputnik-srbija",
                  "name": "Sputnjik radio",
                  "url": "https://icecast-rian.cdnvideo.ru/voicesrb",
                  "url_resolved": "https://icecast-rian.cdnvideo.ru/voicesrb",
                  "backup_url_1": "http://nfw.ria.ru/flv/audio.aspx?ID=95025336",
                  "country": "Serbia",
                  "country_code": "RS",
                  "continent": "Europe",
                  "city": "Beograd",
                  "tags": "news, talk",
                  "language": "serbian",
                  "codec": "MP3",
                  "bitrate": 128,
                  "votes": 500,
                  "is_hls": false,
                  "source": "dare-curated"
                },
                {
                  "station_uuid": "invalid-scheme-1",
                  "name": "Bad Scheme Radio",
                  "url": "ftp://bad.example/stream.mp3",
                  "url_resolved": "ftp://bad.example/stream.mp3",
                  "country": "Serbia",
                  "country_code": "RS"
                }
              ]
            }
        """.trimIndent()

        val parsed = RemoteCatalogUpdater.parseUnifiedCatalogJson(sampleJson)
        assertEquals(1, parsed.size)
        val sputnik = parsed[0]
        assertEquals("dwr-rs-sputnik-srbija", sputnik.stationUuid)
        assertEquals("Sputnjik radio", sputnik.name)
        assertEquals("https://icecast-rian.cdnvideo.ru/voicesrb", sputnik.resolvedUrl)
        assertEquals("http://nfw.ria.ru/flv/audio.aspx?ID=95025336", sputnik.backupUrl1)
        assertEquals("Serbia", sputnik.country)
        assertEquals("RS", sputnik.countryCode)
        assertEquals("Beograd", sputnik.city)
        assertEquals(128, sputnik.bitrate)
        assertFalse(sputnik.isHls)
    }

    @Test
    fun stationCatalogRepository_usesUnifiedJsonCatalogNotRadioBrowserApi() {
        val root = findRepoRoot()
        val repoCode = File(root, "app/src/main/java/com/dareworldradio/android/data/catalog/StationCatalogRepository.kt").readText()
        assertTrue(repoCode.contains("syncUnifiedJsonCatalogFromGitHub"))
        assertFalse(repoCode.contains("apiClient.fetchTopStations"))
        assertFalse(repoCode.contains("apiClient.fetchStationsByCountryCode"))
    }
}
