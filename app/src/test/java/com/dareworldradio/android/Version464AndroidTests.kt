// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.sync.CloudSyncProvider
import com.dareworldradio.android.data.sync.FavoritesCloudSyncClient
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.sync.DeletedFavoriteTombstone
import com.dareworldradio.android.domain.sync.FavoritesSyncCodec
import com.dareworldradio.android.domain.sync.FavoritesSyncMerger
import com.dareworldradio.android.domain.sync.FavoritesSyncPayload
import com.dareworldradio.android.ui.screens.SettingsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version464AndroidTests {

    @Test
    fun browserAuthUrls_matchWindowsUnifiedSyncProvider() {
        assertEquals(
            "https://github.com/settings/tokens/new?scopes=gist&description=Dare+World+Radio+Sync",
            FavoritesCloudSyncClient.buildSignInPageUrl(CloudSyncProvider.GITHUB_GIST),
        )
        assertEquals(
            "https://github.com/signup",
            FavoritesCloudSyncClient.buildCreateAccountPageUrl(CloudSyncProvider.GITHUB_GIST),
        )
        assertEquals(
            "https://sync.example.com/login",
            FavoritesCloudSyncClient.buildSignInPageUrl(CloudSyncProvider.CUSTOM_SERVER, "https://sync.example.com/"),
        )
        assertEquals(
            "https://sync.example.com/register",
            FavoritesCloudSyncClient.buildCreateAccountPageUrl(CloudSyncProvider.CUSTOM_SERVER, "https://sync.example.com/"),
        )
    }

    @Test
    fun bidirectionalSync_windowsFavoritesAndDeletionsMergeCleanlyIntoAndroid() {
        val windowsPayloadJson = """
            {
              "schema_version": 1,
              "source_platform": "windows",
              "exported_at_utc": "2026-12-28T11:00:00Z",
              "categories": [
                { "id": "default", "name": "Opšte", "sort_order": 0 },
                { "id": "win_cat", "name": "PC Favoriti", "sort_order": 1 }
              ],
              "favorites": [
                {
                  "station_uuid": "win-fav-001",
                  "category_id": "win_cat",
                  "sort_order": 0,
                  "added_at_utc": "2026-12-28T10:30:00Z",
                  "updated_at_utc": "2026-12-28T10:30:00Z",
                  "snapshot_name": "Radio Trista",
                  "snapshot_url": "https://radiotrista.sp.radio.fm/stream",
                  "snapshot_country": "Germany",
                  "snapshot_city": "Hamburg",
                  "snapshot_bitrate": 320
                }
              ],
              "deleted_favorites": [
                {
                  "station_uuid": "removed-on-windows",
                  "deleted_at_utc": "2026-12-28T10:45:00Z"
                }
              ]
            }
        """.trimIndent()

        val decoded = FavoritesSyncCodec.decode(windowsPayloadJson)
        assertEquals(1, decoded.favorites.size)
        assertEquals(1, decoded.deletedFavorites.size)

        val localCategories = listOf(FavoriteCategory("default", "Opšte", 0))
        val localFavorites = listOf(
            FavoriteStation(
                stationUuid = "android-fav-001",
                categoryId = "default",
                sortOrder = 0,
                addedAtUtc = "2026-12-27T08:00:00Z",
                updatedAtUtc = "2026-12-27T08:00:00Z",
                snapshotName = "Radio Beograd 1",
                snapshotUrl = "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8",
                snapshotCountry = "Serbia",
            ),
            FavoriteStation(
                stationUuid = "removed-on-windows",
                categoryId = "default",
                sortOrder = 1,
                addedAtUtc = "2026-12-20T08:00:00Z",
                updatedAtUtc = "2026-12-20T08:00:00Z",
                snapshotName = "Old Station",
                snapshotUrl = "https://example.com/old",
            ),
        )

        val merged = FavoritesSyncMerger.merge(
            localCategories = localCategories,
            localFavorites = localFavorites,
            incoming = decoded,
            localDeleted = emptyList(),
            syncDeletions = true,
            includeCategories = true,
        )

        assertEquals(2, merged.mergedCategories.size)
        assertEquals(2, merged.mergedFavorites.size)
        assertEquals(1, merged.addedCount)
        assertEquals(1, merged.removedCount)
        assertTrue(merged.mergedFavorites.any { it.stationUuid == "win-fav-001" && it.categoryId == "win_cat" })
        assertTrue(merged.mergedFavorites.any { it.stationUuid == "android-fav-001" })
        assertFalse(merged.mergedFavorites.any { it.stationUuid == "removed-on-windows" })
    }

    @Test
    fun syncCodec_roundTripsDeletedFavoritesTombstones() {
        val payload = FavoritesSyncPayload(
            schemaVersion = 1,
            sourcePlatform = FavoritesSyncPayload.PLATFORM_ANDROID,
            exportedAtUtc = "2026-12-28T12:00:00Z",
            categories = listOf(FavoriteCategory("default", "Opšte", 0)),
            favorites = emptyList(),
            deletedFavorites = listOf(
                DeletedFavoriteTombstone("deleted-uuid-1", "2026-12-28T11:55:00Z")
            ),
        )
        val encoded = FavoritesSyncCodec.encode(payload)
        val decoded = FavoritesSyncCodec.decode(encoded)
        assertEquals(1, decoded.deletedFavorites.size)
        assertEquals("deleted-uuid-1", decoded.deletedFavorites.first().stationUuid)
    }

    @Test
    fun settingsV464_defaultsAnd30CategoriesAreComplete() {
        assertEquals(30, SettingsCategory.entries.size)
        val defaults = AppSettings()
        assertEquals(70, defaults.playerVolumePercent)
        assertTrue(defaults.autoSyncFavoritesOnChange)
        assertTrue(defaults.autoSyncFavoritesOnStartup)
        assertTrue(defaults.syncIncludeCategoriesAndCustom)
        assertTrue(defaults.syncDeletionsAcrossDevices)
        assertTrue(defaults.preferHttpsStreams)
        assertEquals(5, defaults.volumeStepPercent)
        assertEquals(7, defaults.logRetentionDays)
    }
}
