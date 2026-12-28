// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.sync

import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation

data class DeletedFavoriteTombstone(
    val stationUuid: String,
    val deletedAtUtc: String,
)

/**
 * Shared cross-platform favorites transfer & cloud sync payload for
 * Windows <-> Android two-way sync using canonical [FavoriteStation.stationUuid].
 */
data class FavoritesSyncPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val sourcePlatform: String = PLATFORM_ANDROID,
    val exportedAtUtc: String,
    val categories: List<FavoriteCategory> = emptyList(),
    val favorites: List<FavoriteStation> = emptyList(),
    val deletedFavorites: List<DeletedFavoriteTombstone> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val PLATFORM_ANDROID = "android"
        const val PLATFORM_WINDOWS = "windows"
    }
}

data class FavoritesMergeResult(
    val mergedCategories: List<FavoriteCategory>,
    val mergedFavorites: List<FavoriteStation>,
    val addedCount: Int,
    val updatedCount: Int,
    val unchangedCount: Int,
    val removedCount: Int = 0,
)
