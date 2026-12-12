// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.sync

import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation

/**
 * Deterministic, lossless merge algorithm for favorites keyed by canonical [FavoriteStation.stationUuid].
 * Preserves existing local favorites, merges incoming Windows/Android entries without duplicates,
 * and enriches missing snapshot metadata safely.
 */
object FavoritesSyncMerger {

    fun merge(
        localCategories: List<FavoriteCategory>,
        localFavorites: List<FavoriteStation>,
        incoming: FavoritesSyncPayload,
    ): FavoritesMergeResult {
        val categoryMap = LinkedHashMap<String, FavoriteCategory>()
        localCategories.forEach { categoryMap[it.id] = it }
        incoming.categories.forEach { incomingCat ->
            if (!categoryMap.containsKey(incomingCat.id)) {
                categoryMap[incomingCat.id] = incomingCat
            }
        }

        val favMap = LinkedHashMap<String, FavoriteStation>()
        localFavorites.forEach { favMap[it.stationUuid] = it }

        var added = 0
        var updated = 0
        var unchanged = 0
        var nextSortOrder = (localFavorites.maxOfOrNull { it.sortOrder } ?: -1) + 1

        incoming.favorites.forEach { remote ->
            val existing = favMap[remote.stationUuid]
            if (existing == null) {
                favMap[remote.stationUuid] = remote.copy(sortOrder = nextSortOrder++)
                added++
            } else {
                val remoteIsNewer = remote.updatedAtUtc.isNotBlank() &&
                    remote.updatedAtUtc > existing.updatedAtUtc
                val merged = if (remoteIsNewer) {
                    existing.copy(
                        categoryId = remote.categoryId.ifBlank { existing.categoryId },
                        updatedAtUtc = remote.updatedAtUtc,
                        snapshotName = remote.snapshotName.ifBlank { existing.snapshotName },
                        snapshotUrl = remote.snapshotUrl.ifBlank { existing.snapshotUrl },
                        snapshotCountry = remote.snapshotCountry.ifBlank { existing.snapshotCountry },
                        snapshotCity = remote.snapshotCity.ifBlank { existing.snapshotCity },
                        snapshotTags = remote.snapshotTags.ifBlank { existing.snapshotTags },
                        snapshotLanguage = remote.snapshotLanguage.ifBlank { existing.snapshotLanguage },
                        snapshotCodec = remote.snapshotCodec.ifBlank { existing.snapshotCodec },
                        snapshotBitrate = if (remote.snapshotBitrate > 0) remote.snapshotBitrate else existing.snapshotBitrate,
                    )
                } else {
                    // Fill any empty metadata fields locally even when existing record is newer
                    existing.copy(
                        snapshotUrl = existing.snapshotUrl.ifBlank { remote.snapshotUrl },
                        snapshotCountry = existing.snapshotCountry.ifBlank { remote.snapshotCountry },
                        snapshotCity = existing.snapshotCity.ifBlank { remote.snapshotCity },
                        snapshotTags = existing.snapshotTags.ifBlank { remote.snapshotTags },
                        snapshotLanguage = existing.snapshotLanguage.ifBlank { remote.snapshotLanguage },
                        snapshotCodec = existing.snapshotCodec.ifBlank { remote.snapshotCodec },
                        snapshotBitrate = if (existing.snapshotBitrate > 0) existing.snapshotBitrate else remote.snapshotBitrate,
                    )
                }

                if (merged != existing) {
                    favMap[remote.stationUuid] = merged
                    updated++
                } else {
                    unchanged++
                }
            }
        }

        return FavoritesMergeResult(
            mergedCategories = categoryMap.values.sortedBy { it.sortOrder },
            mergedFavorites = favMap.values.sortedBy { it.sortOrder },
            addedCount = added,
            updatedCount = updated,
            unchangedCount = unchanged,
        )
    }
}
