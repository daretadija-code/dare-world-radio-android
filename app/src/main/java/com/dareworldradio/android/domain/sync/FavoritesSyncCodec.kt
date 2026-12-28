// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.sync

import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import org.json.JSONArray
import org.json.JSONObject

/**
 * Serializes and parses the shared JSON format for Windows/Android favorites sync.
 * Uses the exact snake_case field names matching the SQLite favorites schema
 * (station_uuid, category_id, sort_order, added_at_utc, updated_at_utc, snapshot_*, deleted_favorites).
 */
object FavoritesSyncCodec {

    fun encode(payload: FavoritesSyncPayload): String {
        val root = JSONObject().apply {
            put("schema_version", payload.schemaVersion)
            put("source_platform", payload.sourcePlatform)
            put("exported_at_utc", payload.exportedAtUtc)

            val categoriesArray = JSONArray()
            payload.categories.forEach { category ->
                categoriesArray.put(
                    JSONObject().apply {
                        put("id", category.id)
                        put("name", category.name)
                        put("sort_order", category.sortOrder)
                    }
                )
            }
            put("categories", categoriesArray)

            val favoritesArray = JSONArray()
            payload.favorites.forEach { fav ->
                favoritesArray.put(
                    JSONObject().apply {
                        put("station_uuid", fav.stationUuid)
                        put("category_id", fav.categoryId)
                        put("sort_order", fav.sortOrder)
                        put("added_at_utc", fav.addedAtUtc)
                        put("updated_at_utc", fav.updatedAtUtc)
                        put("snapshot_name", fav.snapshotName)
                        put("snapshot_url", fav.snapshotUrl)
                        put("snapshot_country", fav.snapshotCountry)
                        put("snapshot_city", fav.snapshotCity)
                        put("snapshot_tags", fav.snapshotTags)
                        put("snapshot_language", fav.snapshotLanguage)
                        put("snapshot_codec", fav.snapshotCodec)
                        put("snapshot_bitrate", fav.snapshotBitrate)
                        put("snapshot_favicon", fav.snapshotFavicon)
                    }
                )
            }
            put("favorites", favoritesArray)

            if (payload.deletedFavorites.isNotEmpty()) {
                val deletedArray = JSONArray()
                payload.deletedFavorites.forEach { del ->
                    if (del.stationUuid.isNotBlank() && del.deletedAtUtc.isNotBlank()) {
                        deletedArray.put(
                            JSONObject().apply {
                                put("station_uuid", del.stationUuid)
                                put("deleted_at_utc", del.deletedAtUtc)
                            }
                        )
                    }
                }
                put("deleted_favorites", deletedArray)
            }
        }
        return root.toString(2)
    }

    fun decode(json: String): FavoritesSyncPayload {
        val root = JSONObject(json)
        val schemaVersion = root.optInt("schema_version", FavoritesSyncPayload.CURRENT_SCHEMA_VERSION)
        val sourcePlatform = root.optCleanString("source_platform", "unknown")
        val exportedAtUtc = root.optCleanString("exported_at_utc")

        val categories = buildList {
            val arr = root.optJSONArray("categories") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optCleanString("id")
                val name = obj.optCleanString("name")
                if (id.isNotEmpty() && name.isNotEmpty()) {
                    add(
                        FavoriteCategory(
                            id = id,
                            name = name,
                            sortOrder = obj.optInt("sort_order", i),
                        )
                    )
                }
            }
        }

        val favorites = buildList {
            val arr = root.optJSONArray("favorites") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uuid = obj.optCleanString("station_uuid")
                val name = obj.optCleanString("snapshot_name")
                val url = obj.optCleanString("snapshot_url")
                if (uuid.isEmpty() || (name.isEmpty() && url.isEmpty())) continue

                val addedAt = obj.optCleanString("added_at_utc", exportedAtUtc)
                val updatedAt = obj.optCleanString("updated_at_utc", addedAt).ifBlank { addedAt }

                add(
                    FavoriteStation(
                        stationUuid = uuid,
                        categoryId = obj.optCleanString("category_id", FavoriteStation.DEFAULT_CATEGORY_ID)
                            .ifBlank { FavoriteStation.DEFAULT_CATEGORY_ID },
                        sortOrder = obj.optInt("sort_order", i),
                        addedAtUtc = addedAt,
                        updatedAtUtc = updatedAt,
                        snapshotName = name.ifBlank { uuid },
                        snapshotUrl = url,
                        snapshotCountry = obj.optCleanString("snapshot_country"),
                        snapshotCity = obj.optCleanString("snapshot_city"),
                        snapshotTags = obj.optCleanString("snapshot_tags"),
                        snapshotLanguage = obj.optCleanString("snapshot_language"),
                        snapshotCodec = obj.optCleanString("snapshot_codec"),
                        snapshotBitrate = obj.optInt("snapshot_bitrate", 0),
                        snapshotFavicon = obj.optCleanString("snapshot_favicon"),
                    )
                )
            }
        }

        val deletedFavorites = buildList {
            val arr = root.optJSONArray("deleted_favorites") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uuid = obj.optCleanString("station_uuid")
                val deletedAt = obj.optCleanString("deleted_at_utc")
                if (uuid.isNotEmpty() && deletedAt.isNotEmpty()) {
                    add(DeletedFavoriteTombstone(stationUuid = uuid, deletedAtUtc = deletedAt))
                }
            }
        }

        return FavoritesSyncPayload(
            schemaVersion = schemaVersion,
            sourcePlatform = sourcePlatform,
            exportedAtUtc = exportedAtUtc,
            categories = categories,
            favorites = favorites,
            deletedFavorites = deletedFavorites,
        )
    }

    private fun JSONObject.optCleanString(key: String, fallback: String = ""): String {
        if (!has(key) || isNull(key)) return fallback
        return optString(key, fallback).trim()
    }
}
