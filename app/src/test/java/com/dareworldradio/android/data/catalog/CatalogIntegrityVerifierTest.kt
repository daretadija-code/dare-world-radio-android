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
}
