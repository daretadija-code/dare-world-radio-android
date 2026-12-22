// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.sync.FavoritesUniversalImporter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version401AndroidTests {

    private fun findRepoRoot(): File {
        var cur: File? = File(System.getProperty("user.dir") ?: ".")
        while (cur != null && !File(cur, "version.json").exists()) {
            cur = cur.parentFile
        }
        return requireNotNull(cur) { "Could not locate repository root with version.json" }
    }

    @Test
    fun version401MetadataAndHistoryParity() {
        val root = findRepoRoot()
        val vJson = JSONObject(File(root, "version.json").readText())
        assertEquals("4.2.5", vJson.getString("version"))
        assertEquals(40205, vJson.getInt("androidVersionCode"))
        assertEquals("v4.2.5", vJson.getString("releaseTag"))

        val historyFile = File(root, "app/src/main/assets/catalog/version-history.json")
        val hJson = JSONObject(historyFile.readText())
        assertEquals("4.2.5", hJson.getString("latestVersion"))
        assertEquals("4.2.5", hJson.getJSONArray("releases").getJSONObject(0).getString("version"))
    }

    @Test
    fun universalImportExportSupportsTxtM3uPlsTapinRadioXmlAndMultiFile() {
        val cats = listOf(FavoriteCategory(id = "rock", name = "Rock", sortOrder = 1))
        val favs = listOf(
            FavoriteStation(
                stationUuid = "s1",
                categoryId = "rock",
                sortOrder = 0,
                addedAtUtc = "2026-12-21T10:00:00Z",
                updatedAtUtc = "2026-12-21T10:00:00Z",
                snapshotName = "Radio Beograd 1",
                snapshotUrl = "https://rts.example.com/rb1.mp3",
                snapshotCountry = "Serbia",
                snapshotCodec = "MP3",
                snapshotBitrate = 128,
            ),
            FavoriteStation(
                stationUuid = "s2",
                categoryId = "rock",
                sortOrder = 1,
                addedAtUtc = "2026-12-21T10:00:00Z",
                updatedAtUtc = "2026-12-21T10:00:00Z",
                snapshotName = "Rock FM",
                snapshotUrl = "https://rock.example.com/live.aac",
                snapshotCountry = "Serbia",
                snapshotCodec = "AAC",
                snapshotBitrate = 192,
            ),
        )

        val txt = FavoritesUniversalImporter.exportToTxt(favs)
        val txtPreview = FavoritesUniversalImporter.parseForPreview(txt, "stations.txt", emptyList())
        assertEquals(2, txtPreview.newFavorites.size)

        val m3u = FavoritesUniversalImporter.exportToM3u(favs)
        val m3uPreview = FavoritesUniversalImporter.parseForPreview(m3u, "stations.m3u", emptyList())
        assertEquals(2, m3uPreview.newFavorites.size)

        val pls = FavoritesUniversalImporter.exportToPls(favs)
        val plsPreview = FavoritesUniversalImporter.parseForPreview(pls, "stations.pls", emptyList())
        assertEquals(2, plsPreview.newFavorites.size)

        val xml = FavoritesUniversalImporter.exportToXml(cats, favs)
        assertTrue(xml.contains("<Favorites"))
        val xmlPreview = FavoritesUniversalImporter.parseForPreview(xml, "favorites.xml", emptyList())
        assertEquals("XML", xmlPreview.sourceFormat)
        assertEquals(2, xmlPreview.newFavorites.size)
        assertEquals(1, xmlPreview.categories.size)
        assertEquals("Rock", xmlPreview.categories[0].name)

        val multi = FavoritesUniversalImporter.parseMultipleFiles(
            listOf("a.txt" to txt, "b.xml" to xml, "c.pls" to pls),
            emptyList(),
        )
        assertEquals(2, multi.newFavorites.size)
        assertEquals(4, multi.duplicateCount)
    }
}
