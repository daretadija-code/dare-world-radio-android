package com.dareworldradio.android.domain.sync

import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation

/**
 * Shared cross-platform favorites transfer payload designed for future
 * Windows <-> Android sync using canonical [FavoriteStation.stationUuid].
 */
data class FavoritesSyncPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val sourcePlatform: String = PLATFORM_ANDROID,
    val exportedAtUtc: String,
    val categories: List<FavoriteCategory> = emptyList(),
    val favorites: List<FavoriteStation> = emptyList(),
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
)
