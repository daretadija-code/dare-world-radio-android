// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.sync

import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import java.time.Instant

/**
 * Deterministic, lossless merge algorithm for favorites keyed by canonical [FavoriteStation.stationUuid].
 * Preserves existing local favorites, merges incoming Windows/Android entries without duplicates,
 * reconciles 30-day deletions cleanly via tombstones, and enriches missing snapshot metadata safely.
 */
object FavoritesSyncMerger {

    fun merge(
        localCategories: List<FavoriteCategory>,
        localFavorites: List<FavoriteStation>,
        incoming: FavoritesSyncPayload,
        localDeleted: List<DeletedFavoriteTombstone> = emptyList(),
        syncDeletions: Boolean = true,
        includeCategories: Boolean = true,
    ): FavoritesMergeResult {
        val categoryMap = LinkedHashMap<String, FavoriteCategory>()
        localCategories.forEach { categoryMap[it.id] = it }
        if (includeCategories) {
            incoming.categories.forEach { incomingCat ->
                if (!categoryMap.containsKey(incomingCat.id)) {
                    categoryMap[incomingCat.id] = incomingCat
                }
            }
        }

        val favMap = LinkedHashMap<String, FavoriteStation>()
        localFavorites.forEach { favMap[it.stationUuid] = it }

        val localDeletedByUuid = localDeleted
            .groupBy { it.stationUuid.lowercase() }
            .mapValues { (_, list) -> list.maxOf { it.deletedAtUtc } }

        var added = 0
        var updated = 0
        var unchanged = 0
        var removed = 0
        var nextSortOrder = (localFavorites.maxOfOrNull { it.sortOrder } ?: -1) + 1

        if (syncDeletions && incoming.deletedFavorites.isNotEmpty()) {
            incoming.deletedFavorites.forEach { del ->
                val existing = favMap.entries.firstOrNull { it.key.equals(del.stationUuid, ignoreCase = true) }?.value
                if (existing != null) {
                    val localTs = existing.updatedAtUtc.ifBlank { existing.addedAtUtc }
                    if (isTimestampNewer(del.deletedAtUtc, localTs)) {
                        favMap.remove(existing.stationUuid)
                        removed++
                    }
                }
            }
        }

        incoming.favorites.forEach { remote ->
            val existing = favMap[remote.stationUuid]
            if (existing == null) {
                val remoteTs = remote.updatedAtUtc.ifBlank { remote.addedAtUtc }
                val localDelTs = localDeletedByUuid[remote.stationUuid.lowercase()]
                if (syncDeletions && localDelTs != null && isTimestampNewer(localDelTs, remoteTs)) {
                    return@forEach
                }
                val resolvedCategory = if (includeCategories && categoryMap.containsKey(remote.categoryId)) {
                    remote.categoryId
                } else {
                    FavoriteStation.DEFAULT_CATEGORY_ID
                }
                favMap[remote.stationUuid] = remote.copy(
                    categoryId = resolvedCategory,
                    sortOrder = nextSortOrder++,
                )
                added++
            } else {
                val remoteIsNewer = isTimestampNewer(remote.updatedAtUtc, existing.updatedAtUtc)
                val merged = if (remoteIsNewer) {
                    existing.copy(
                        categoryId = if (includeCategories && remote.categoryId.isNotBlank() && categoryMap.containsKey(remote.categoryId)) {
                            remote.categoryId
                        } else {
                            existing.categoryId
                        },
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
            removedCount = removed,
        )
    }

    internal fun isTimestampNewer(candidateUtc: String, baselineUtc: String): Boolean {
        if (candidateUtc.isBlank()) return false
        if (baselineUtc.isBlank()) return true
        return runCatching {
            Instant.parse(candidateUtc).isAfter(Instant.parse(baselineUtc))
        }.getOrElse {
            candidateUtc > baselineUtc
        }
    }
}
