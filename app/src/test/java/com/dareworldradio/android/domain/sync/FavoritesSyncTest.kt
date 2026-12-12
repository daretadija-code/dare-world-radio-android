// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.sync

import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesSyncTest {

    @Test
    fun roundTripEncodeDecodePreservesStationUuidAndSnapshots() {
        val original = FavoritesSyncPayload(
            schemaVersion = 1,
            sourcePlatform = FavoritesSyncPayload.PLATFORM_ANDROID,
            exportedAtUtc = "2026-12-03T21:00:00Z",
            categories = listOf(
                FavoriteCategory(id = "default", name = "Opšte", sortOrder = 0),
                FavoriteCategory(id = "exyu", name = "Ex-YU", sortOrder = 1),
            ),
            favorites = listOf(
                FavoriteStation(
                    stationUuid = "96066202-0601-11e8-ae97-52543be04c81",
                    categoryId = "exyu",
                    sortOrder = 0,
                    addedAtUtc = "2026-12-03T20:00:00Z",
                    updatedAtUtc = "2026-12-03T20:30:00Z",
                    snapshotName = "Radio Beograd 1",
                    snapshotUrl = "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8",
                    snapshotCountry = "Serbia",
                    snapshotCity = "Beograd",
                    snapshotTags = "news,talk",
                    snapshotLanguage = "serbian",
                    snapshotCodec = "AAC",
                    snapshotBitrate = 128,
                )
            ),
        )

        val json = FavoritesSyncCodec.encode(original)
        val decoded = FavoritesSyncCodec.decode(json)

        assertEquals(1, decoded.schemaVersion)
        assertEquals(2, decoded.categories.size)
        assertEquals(1, decoded.favorites.size)
        assertEquals(original.favorites.first().stationUuid, decoded.favorites.first().stationUuid)
        assertEquals("Radio Beograd 1", decoded.favorites.first().snapshotName)
        assertEquals(128, decoded.favorites.first().snapshotBitrate)
    }

    @Test
    fun mergeReconcilesWindowsAndAndroidFavoritesByStationUuidWithoutDuplicates() {
        val localCategories = listOf(FavoriteCategory("default", "Opšte", 0))
        val localFavorites = listOf(
            FavoriteStation(
                stationUuid = "uuid-shared-1",
                categoryId = "default",
                sortOrder = 0,
                addedAtUtc = "2026-12-01T10:00:00Z",
                updatedAtUtc = "2026-12-01T10:00:00Z",
                snapshotName = "Radio Beograd 1",
                snapshotUrl = "https://example.com/rb1",
                snapshotCountry = "Serbia",
            )
        )

        val incomingFromWindows = FavoritesSyncPayload(
            schemaVersion = 1,
            sourcePlatform = FavoritesSyncPayload.PLATFORM_WINDOWS,
            exportedAtUtc = "2026-12-03T21:00:00Z",
            categories = listOf(
                FavoriteCategory("default", "Opšte", 0),
                FavoriteCategory("rock", "Rock", 1),
            ),
            favorites = listOf(
                // Newer update for same station_uuid
                FavoriteStation(
                    stationUuid = "uuid-shared-1",
                    categoryId = "default",
                    sortOrder = 0,
                    addedAtUtc = "2026-12-01T10:00:00Z",
                    updatedAtUtc = "2026-12-03T18:00:00Z",
                    snapshotName = "Radio Beograd 1",
                    snapshotUrl = "https://example.com/rb1-updated",
                    snapshotCountry = "Serbia",
                    snapshotCity = "Beograd",
                    snapshotBitrate = 128,
                ),
                // Brand new station from Windows
                FavoriteStation(
                    stationUuid = "uuid-windows-2",
                    categoryId = "rock",
                    sortOrder = 1,
                    addedAtUtc = "2026-12-02T12:00:00Z",
                    updatedAtUtc = "2026-12-02T12:00:00Z",
                    snapshotName = "Radio Beograd 202",
                    snapshotUrl = "https://example.com/rb202",
                    snapshotCountry = "Serbia",
                ),
            ),
        )

        val merged = FavoritesSyncMerger.merge(localCategories, localFavorites, incomingFromWindows)

        assertEquals(2, merged.mergedCategories.size)
        assertEquals(2, merged.mergedFavorites.size)
        assertEquals(1, merged.addedCount)
        assertEquals(1, merged.updatedCount)
        assertEquals(0, merged.unchangedCount)

        val updatedShared = merged.mergedFavorites.first { it.stationUuid == "uuid-shared-1" }
        assertEquals("https://example.com/rb1-updated", updatedShared.snapshotUrl)
        assertEquals("Beograd", updatedShared.snapshotCity)
        assertTrue(merged.mergedFavorites.any { it.stationUuid == "uuid-windows-2" })
    }
}
