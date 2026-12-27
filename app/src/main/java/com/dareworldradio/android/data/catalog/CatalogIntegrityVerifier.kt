// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import com.dareworldradio.android.domain.model.CatalogManifest
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Computes SHA-256 integrity checksums and parses catalog manifests for both
 * bundled and over-the-air catalog updates.
 */
object CatalogIntegrityVerifier {

    fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

    fun sha256Hex(inputStream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16_384)
        var read = inputStream.read(buffer)
        while (read > 0) {
            digest.update(buffer, 0, read)
            read = inputStream.read(buffer)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    fun matchesSha256(actualHex: String, expectedHex: String): Boolean {
        if (expectedHex.isBlank()) return false
        return actualHex.trim().equals(expectedHex.trim(), ignoreCase = true)
    }

    /** Returns true when [candidate] is strictly newer than [current] (e.g. "2.6.3" > "2.6.2"). */
    fun isVersionNewer(candidate: String, current: String): Boolean {
        val cParts = parseVersionParts(candidate)
        val curParts = parseVersionParts(current)
        val maxLen = maxOf(cParts.size, curParts.size)
        for (i in 0 until maxLen) {
            val a = cParts.getOrElse(i) { 0 }
            val b = curParts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> =
        raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }

    fun parseManifest(json: String): CatalogManifest {
        val obj = JSONObject(json)
        return CatalogManifest(
            catalogVersion = obj.optClean("catalog_version", "2.6.1"),
            generatedAtUtc = obj.optClean("generated_at_utc"),
            stationCount = obj.optInt("station_count", 0),
            continentCount = obj.optInt("continent_count", 0),
            countryCount = obj.optInt("country_count", 0),
            cityCount = obj.optInt("city_count", 0),
            dbSizeBytes = obj.optLong("db_size_bytes", 0L),
            dbSha256 = obj.optClean("db_sha256"),
            gzipSizeBytes = obj.optLong("gzip_size_bytes", 0L),
            gzipSha256 = obj.optClean("gzip_sha256"),
            downloadUrl = obj.optClean("download_url"),
            jsonSizeBytes = obj.optLong("json_size_bytes", 0L),
            jsonGzSizeBytes = obj.optLong("json_gz_size_bytes", 0L),
            jsonSha256 = obj.optClean("json_sha256"),
            jsonGzSha256 = obj.optClean("json_gz_sha256"),
            jsonUrl = obj.optClean("json_url"),
            jsonFallbackUrl = obj.optClean("json_fallback_url"),
        )
    }

    private fun JSONObject.optClean(key: String, fallback: String = ""): String {
        if (!has(key) || isNull(key)) return fallback
        return optString(key, fallback).trim()
    }
}
