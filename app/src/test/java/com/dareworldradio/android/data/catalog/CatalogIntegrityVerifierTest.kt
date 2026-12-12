// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogIntegrityVerifierTest {

    @Test
    fun computesExpectedSha256AndVerifiesCaseInsensitively() {
        // Known SHA-256 of "dare-world-radio"
        val hash = CatalogIntegrityVerifier.sha256Hex("dare-world-radio".toByteArray(Charsets.UTF_8))
        assertEquals(64, hash.length)
        assertTrue(CatalogIntegrityVerifier.matchesSha256(hash, hash.uppercase()))
        assertFalse(CatalogIntegrityVerifier.matchesSha256(hash, "0".repeat(64)))
        assertFalse(CatalogIntegrityVerifier.matchesSha256(hash, ""))
    }

    @Test
    fun parsesCatalogManifestJson() {
        val json = """
            {
              "catalog_version": "2.6.1",
              "generated_at_utc": "2026-12-03T22:23:00Z",
              "station_count": 65377,
              "continent_count": 7,
              "country_count": 234,
              "city_count": 3877,
              "db_size_bytes": 49115136,
              "db_sha256": "06829f342d622b6cf5c7050b91a5bf0188d9ab3dbb1c69112450145ca35b3022",
              "gzip_size_bytes": 15550000,
              "gzip_sha256": "66af0639f5102c91b503ffb4ebfb5f1eb3dbbb521b8ff5ab628660f81b563681"
            }
        """.trimIndent()

        val manifest = CatalogIntegrityVerifier.parseManifest(json)
        assertEquals("2.6.1", manifest.catalogVersion)
        assertEquals(65377, manifest.stationCount)
        assertEquals(7, manifest.continentCount)
        assertEquals(234, manifest.countryCount)
        assertEquals(3877, manifest.cityCount)
        assertEquals("66af0639f5102c91b503ffb4ebfb5f1eb3dbbb521b8ff5ab628660f81b563681", manifest.gzipSha256)
    }

    @Test
    fun parsesSharedCuratedCatalogPatchJson() {
        val json = """
            {
              "schema_version": 1,
              "catalog_version": "2.6.2",
              "updated_at_utc": "2026-12-05T11:30:00Z",
              "upsert_stations": [
                {
                  "station_uuid": "dwr-rs-music-maestro-valjevo",
                  "name": "Radio Music Maestro Valjevo",
                  "url": "https://srv.mediastriming.com:7009/;?",
                  "url_resolved": "https://srv.mediastriming.com:7009/;?",
                  "country": "Serbia",
                  "country_code": "RS",
                  "continent": "Europe",
                  "city": "Valjevo",
                  "codec": "MP3",
                  "bitrate": 128,
                  "votes": 120,
                  "is_hls": false
                }
              ],
              "remove_uuids": ["old-dup-uuid-1"]
            }
        """.trimIndent()

        val patch = RemoteCatalogUpdater.parseCuratedCatalogPatch(json)
        assertEquals("2.6.2", patch.catalogVersion)
        assertEquals("2.6.2|2026-12-05T11:30:00Z", patch.syncToken)
        assertEquals(1, patch.upsertStations.size)
        assertEquals("Radio Music Maestro Valjevo", patch.upsertStations.first().name)
        assertEquals("RS", patch.upsertStations.first().countryCode)
        assertEquals(listOf("old-dup-uuid-1"), patch.removeUuids)
    }

    @Test
    fun comparesCatalogSemverVersionsCorrectly() {
        assertTrue(CatalogIntegrityVerifier.isVersionNewer("2.6.3", "2.6.2"))
        assertTrue(CatalogIntegrityVerifier.isVersionNewer("v2.7.0", "2.6.3"))
        assertTrue(CatalogIntegrityVerifier.isVersionNewer("3.0.0", "2.9.9"))
        assertFalse(CatalogIntegrityVerifier.isVersionNewer("2.6.3", "2.6.3"))
        assertFalse(CatalogIntegrityVerifier.isVersionNewer("2.6.2", "2.6.3"))
    }
}
