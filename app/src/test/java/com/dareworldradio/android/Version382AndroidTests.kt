// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only

package com.dareworldradio.android

import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.recording.IcyStreamTrackSplitter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class Version382AndroidTests {

    @Test
    fun favoriteStation_preservesBackupStreamsAndMissingCatalogFlag() {
        val fav = FavoriteStation(
            stationUuid = "dwr-382-si-aktual-galama",
            addedAtUtc = "2026-12-14T03:00:00Z",
            snapshotName = "Radio Aktual Galama - Fešta",
            snapshotUrl = "https://live.radio.si/AktualGalama",
            snapshotCountry = "Slovenia",
            snapshotCity = "Ljubljana",
            backupUrl1 = "https://live.radio.si/Aktual",
            backupUrl2 = "https://live.radio.si/AktualNostalgija",
            isMissingFromCatalog = false,
        )
        val station = fav.toRadioStation()
        val ordered = station.orderedFallbackUrls()
        assertEquals(3, ordered.size)
        assertEquals("https://live.radio.si/AktualGalama", ordered[0].first)
        assertEquals(0, ordered[0].second)
        assertEquals("https://live.radio.si/Aktual", ordered[1].first)
        assertEquals(1, ordered[1].second)
        assertEquals("https://live.radio.si/AktualNostalgija", ordered[2].first)
        assertEquals(2, ordered[2].second)

        val missingFav = fav.copy(isMissingFromCatalog = true)
        assertTrue(missingFav.isMissingFromCatalog)
        assertEquals("dwr-382-si-aktual-galama", missingFav.stationUuid)
    }

    @Test
    fun icySplitter_handlesRealTrackNamesAndNeverFabricatesWhenMetadataMissing() {
        val parsed = IcyStreamTrackSplitter.parseStreamTitle("StreamTitle='MEJASI - 5 6 PIVA';StreamUrl='';")
        val clean = IcyStreamTrackSplitter.normalizeTrackTitle(parsed, "Radio Aktual Galama - Fešta")
        assertEquals("MEJASI - 5 6 PIVA", clean)

        val emptyParsed = IcyStreamTrackSplitter.parseStreamTitle("StreamTitle='';")
        val emptyClean = IcyStreamTrackSplitter.normalizeTrackTitle(emptyParsed, "Radio Aktual Galama - Fešta")
        assertTrue("Missing ICY metadata must remain empty (never fabricated)", emptyClean.isEmpty())

        val fallbackName = IcyStreamTrackSplitter.buildRecordingFileName(
            stationName = "Radio Aktual Galama - Fešta",
            customName = null,
            trackTitle = null,
            extension = ".mp3",
            nowMillis = 1_765_680_000_000L,
        )
        assertTrue(fallbackName.endsWith(".mp3"))
        assertTrue(fallbackName.contains("Radio_Aktual", ignoreCase = true))
    }

    @Test
    fun bundledAssets_areUnifiedVersion382WithVersionCode30802AndValidCatalogSha256() {
        val repoRoot = findRepoRoot()
        val versionJson = File(repoRoot, "version.json").readText()
        assertTrue(versionJson.contains("\"version\": \"3.8.2\""))
        assertTrue(versionJson.contains("\"androidVersionCode\": 30802"))
        assertTrue(versionJson.contains("\"releaseTag\": \"v3.8.2\""))

        val manifestFile = File(repoRoot, "app/src/main/assets/catalog/catalog-manifest.json")
        val manifest = JSONObject(manifestFile.readText())
        assertEquals("3.8.2", manifest.getString("catalog_version"))
        assertTrue(manifest.getInt("station_count") >= 63_090)

        val binFile = File(repoRoot, "app/src/main/assets/catalog/catalog.db.bin")
        val actualSha = MessageDigest.getInstance("SHA-256")
            .digest(binFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        assertEquals(manifest.getString("gzip_sha256"), actualSha)

        val historyFile = File(repoRoot, "app/src/main/assets/catalog/version-history.json")
        val history = JSONObject(historyFile.readText())
        assertEquals("3.8.2", history.getString("latestVersion"))
        assertFalse(history.getJSONArray("releases").length() == 0)
    }

    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (File(dir, "version.json").exists() && File(dir, "app/src/main/assets/catalog").exists()) {
                return dir
            }
            dir = dir.parentFile ?: return dir
        }
        return File(".")
    }
}
