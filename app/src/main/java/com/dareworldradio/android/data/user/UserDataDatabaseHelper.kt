// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.user

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.dareworldradio.android.domain.model.DeletedFavoriteEntry
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecentStationEntry

/**
 * Separate user data SQLite database (`user_data.db`) storing:
 * - Multiple favorite categories (`favorite_categories`)
 * - Favorites with station_uuid + metadata snapshots (`favorites`)
 * - Custom user-added stations (`custom_stations`)
 * - Listening history (`listening_history`)
 *
 * Completely isolated from `catalog.db` so catalog or app updates NEVER lose user data.
 */
class UserDataDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS favorite_categories (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL UNIQUE,
                sort_order INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT OR IGNORE INTO favorite_categories (id, name, sort_order)
            VALUES ('default', 'Opšte', 0);
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS favorites (
                station_uuid TEXT PRIMARY KEY,
                category_id TEXT NOT NULL DEFAULT 'default',
                sort_order INTEGER NOT NULL DEFAULT 0,
                added_at_utc TEXT NOT NULL,
                updated_at_utc TEXT NOT NULL,
                snapshot_name TEXT NOT NULL DEFAULT '',
                snapshot_url TEXT NOT NULL DEFAULT '',
                snapshot_country TEXT NOT NULL DEFAULT '',
                snapshot_city TEXT NOT NULL DEFAULT '',
                snapshot_tags TEXT NOT NULL DEFAULT '',
                snapshot_language TEXT NOT NULL DEFAULT '',
                snapshot_codec TEXT NOT NULL DEFAULT '',
                snapshot_bitrate INTEGER NOT NULL DEFAULT 0,
                snapshot_favicon TEXT NOT NULL DEFAULT ''
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_favorites_sort ON favorites(sort_order ASC);")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS custom_stations (
                station_uuid TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                url TEXT NOT NULL,
                country TEXT NOT NULL DEFAULT '',
                city TEXT NOT NULL DEFAULT '',
                tags TEXT NOT NULL DEFAULT '',
                language TEXT NOT NULL DEFAULT '',
                added_at_utc TEXT NOT NULL
            );
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS listening_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                station_uuid TEXT NOT NULL,
                station_name TEXT NOT NULL,
                country TEXT NOT NULL DEFAULT '',
                city TEXT NOT NULL DEFAULT '',
                stream_url TEXT NOT NULL,
                tags TEXT NOT NULL DEFAULT '',
                codec TEXT NOT NULL DEFAULT '',
                bitrate INTEGER NOT NULL DEFAULT 0,
                favicon TEXT NOT NULL DEFAULT '',
                played_at_utc TEXT NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_played_at ON listening_history(played_at_utc DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_uuid ON listening_history(station_uuid);")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS deleted_favorites_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                station_uuid TEXT NOT NULL,
                category_id TEXT NOT NULL DEFAULT 'default',
                snapshot_name TEXT NOT NULL DEFAULT '',
                snapshot_url TEXT NOT NULL DEFAULT '',
                snapshot_country TEXT NOT NULL DEFAULT '',
                snapshot_city TEXT NOT NULL DEFAULT '',
                snapshot_tags TEXT NOT NULL DEFAULT '',
                snapshot_language TEXT NOT NULL DEFAULT '',
                snapshot_codec TEXT NOT NULL DEFAULT '',
                snapshot_bitrate INTEGER NOT NULL DEFAULT 0,
                snapshot_favicon TEXT NOT NULL DEFAULT '',
                deleted_at_utc TEXT NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_deleted_favorites_at ON deleted_favorites_history(deleted_at_utc DESC);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE favorites ADD COLUMN snapshot_favicon TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE listening_history ADD COLUMN favicon TEXT NOT NULL DEFAULT ''") }
        }
    }

    fun getCategories(): List<FavoriteCategory> {
        val list = mutableListOf<FavoriteCategory>()
        readableDatabase.rawQuery(
            "SELECT id, name, sort_order FROM favorite_categories ORDER BY sort_order ASC, name ASC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    FavoriteCategory(
                        id = cursor.getString(0),
                        name = cursor.getString(1),
                        sortOrder = cursor.getInt(2),
                    )
                )
            }
        }
        return list
    }

    fun insertCategory(category: FavoriteCategory): Boolean {
        val values = ContentValues().apply {
            put("id", category.id)
            put("name", category.name)
            put("sort_order", category.sortOrder)
        }
        val rowId = writableDatabase.insertWithOnConflict(
            "favorite_categories",
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE,
        )
        return rowId != -1L
    }

    fun deleteCategory(categoryId: String) {
        if (categoryId == FavoriteStation.DEFAULT_CATEGORY_ID) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val moveValues = ContentValues().apply {
                put("category_id", FavoriteStation.DEFAULT_CATEGORY_ID)
            }
            db.update("favorites", moveValues, "category_id = ?", arrayOf(categoryId))
            db.delete("favorite_categories", "id = ?", arrayOf(categoryId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun moveFavoriteToCategory(stationUuid: String, categoryId: String, updatedAtUtc: String) {
        val values = ContentValues().apply {
            put("category_id", categoryId)
            put("updated_at_utc", updatedAtUtc)
        }
        writableDatabase.update("favorites", values, "station_uuid = ?", arrayOf(stationUuid))
    }

    fun getFavorites(): List<FavoriteStation> {
        val list = mutableListOf<FavoriteStation>()
        readableDatabase.rawQuery(
            "SELECT * FROM favorites ORDER BY sort_order ASC, added_at_utc DESC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val favIdx = cursor.getColumnIndex("snapshot_favicon")
                list.add(
                    FavoriteStation(
                        stationUuid = cursor.getString(cursor.getColumnIndexOrThrow("station_uuid")),
                        categoryId = cursor.getString(cursor.getColumnIndexOrThrow("category_id")),
                        sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow("sort_order")),
                        addedAtUtc = cursor.getString(cursor.getColumnIndexOrThrow("added_at_utc")),
                        updatedAtUtc = cursor.getString(cursor.getColumnIndexOrThrow("updated_at_utc")),
                        snapshotName = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_name")),
                        snapshotUrl = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_url")),
                        snapshotCountry = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_country")),
                        snapshotCity = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_city")),
                        snapshotTags = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_tags")),
                        snapshotLanguage = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_language")),
                        snapshotCodec = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_codec")),
                        snapshotBitrate = cursor.getInt(cursor.getColumnIndexOrThrow("snapshot_bitrate")),
                        snapshotFavicon = if (favIdx >= 0 && !cursor.isNull(favIdx)) cursor.getString(favIdx) else "",
                    )
                )
            }
        }
        return list
    }

    fun isFavorite(stationUuid: String): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM favorites WHERE station_uuid = ? LIMIT 1",
            arrayOf(stationUuid),
        ).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    fun upsertFavorite(favorite: FavoriteStation) {
        val values = ContentValues().apply {
            put("station_uuid", favorite.stationUuid)
            put("category_id", favorite.categoryId)
            put("sort_order", favorite.sortOrder)
            put("added_at_utc", favorite.addedAtUtc)
            put("updated_at_utc", favorite.updatedAtUtc)
            put("snapshot_name", favorite.snapshotName)
            put("snapshot_url", favorite.snapshotUrl)
            put("snapshot_country", favorite.snapshotCountry)
            put("snapshot_city", favorite.snapshotCity)
            put("snapshot_tags", favorite.snapshotTags)
            put("snapshot_language", favorite.snapshotLanguage)
            put("snapshot_codec", favorite.snapshotCodec)
            put("snapshot_bitrate", favorite.snapshotBitrate)
            put("snapshot_favicon", favorite.snapshotFavicon)
        }
        writableDatabase.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Updates a favorited station's stream URL and catalog metadata by stable [stationUuid]
     * without ever altering category, sort order, added timestamp, or deleting the favorite.
     */
    fun updateFavoriteSnapshotFromCatalog(
        stationUuid: String,
        station: RadioStation,
        updatedAtUtc: String,
    ): Boolean {
        val values = ContentValues().apply {
            put("updated_at_utc", updatedAtUtc)
            put("snapshot_name", station.name)
            put("snapshot_url", station.effectiveStreamUrl)
            put("snapshot_country", station.country)
            put("snapshot_city", station.city)
            put("snapshot_tags", station.tags)
            put("snapshot_language", station.language)
            put("snapshot_codec", station.codec)
            put("snapshot_bitrate", station.bitrate)
            if (station.favicon.isNotBlank()) {
                put("snapshot_favicon", station.favicon)
            }
        }
        return writableDatabase.update("favorites", values, "station_uuid = ?", arrayOf(stationUuid)) > 0
    }

    /** Inserts a newly added favorite at the very TOP (sort_order = 0), shifting existing favorites down by 1. */
    fun insertFavoriteAtTop(favorite: FavoriteStation) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("UPDATE favorites SET sort_order = sort_order + 1")
            val values = ContentValues().apply {
                put("station_uuid", favorite.stationUuid)
                put("category_id", favorite.categoryId)
                put("sort_order", 0)
                put("added_at_utc", favorite.addedAtUtc)
                put("updated_at_utc", favorite.updatedAtUtc)
                put("snapshot_name", favorite.snapshotName)
                put("snapshot_url", favorite.snapshotUrl)
                put("snapshot_country", favorite.snapshotCountry)
                put("snapshot_city", favorite.snapshotCity)
                put("snapshot_tags", favorite.snapshotTags)
                put("snapshot_language", favorite.snapshotLanguage)
                put("snapshot_codec", favorite.snapshotCodec)
                put("snapshot_bitrate", favorite.snapshotBitrate)
                put("snapshot_favicon", favorite.snapshotFavicon)
            }
            db.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun removeFavorite(stationUuid: String, deletedAtUtc: String? = null) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (!deletedAtUtc.isNullOrBlank()) {
                db.rawQuery(
                    "SELECT * FROM favorites WHERE station_uuid = ? LIMIT 1",
                    arrayOf(stationUuid),
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val favIdx = cursor.getColumnIndex("snapshot_favicon")
                        val archive = ContentValues().apply {
                            put("station_uuid", cursor.getString(cursor.getColumnIndexOrThrow("station_uuid")))
                            put("category_id", cursor.getString(cursor.getColumnIndexOrThrow("category_id")))
                            put("snapshot_name", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_name")))
                            put("snapshot_url", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_url")))
                            put("snapshot_country", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_country")))
                            put("snapshot_city", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_city")))
                            put("snapshot_tags", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_tags")))
                            put("snapshot_language", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_language")))
                            put("snapshot_codec", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_codec")))
                            put("snapshot_bitrate", cursor.getInt(cursor.getColumnIndexOrThrow("snapshot_bitrate")))
                            put("snapshot_favicon", if (favIdx >= 0 && !cursor.isNull(favIdx)) cursor.getString(favIdx) else "")
                            put("deleted_at_utc", deletedAtUtc)
                        }
                        db.insert("deleted_favorites_history", null, archive)
                    }
                }
            }
            db.delete("favorites", "station_uuid = ?", arrayOf(stationUuid))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Archives all favorites into the 30-day deleted history and removes all rows from favorites. */
    fun clearAllFavorites(deletedAtUtc: String): Int {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            db.rawQuery("SELECT * FROM favorites", null).use { cursor ->
                val favIdx = cursor.getColumnIndex("snapshot_favicon")
                while (cursor.moveToNext()) {
                    val archive = ContentValues().apply {
                        put("station_uuid", cursor.getString(cursor.getColumnIndexOrThrow("station_uuid")))
                        put("category_id", cursor.getString(cursor.getColumnIndexOrThrow("category_id")))
                        put("snapshot_name", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_name")))
                        put("snapshot_url", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_url")))
                        put("snapshot_country", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_country")))
                        put("snapshot_city", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_city")))
                        put("snapshot_tags", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_tags")))
                        put("snapshot_language", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_language")))
                        put("snapshot_codec", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_codec")))
                        put("snapshot_bitrate", cursor.getInt(cursor.getColumnIndexOrThrow("snapshot_bitrate")))
                        put("snapshot_favicon", if (favIdx >= 0 && !cursor.isNull(favIdx)) cursor.getString(favIdx) else "")
                        put("deleted_at_utc", deletedAtUtc)
                    }
                    db.insert("deleted_favorites_history", null, archive)
                }
            }
            val deleted = db.delete("favorites", null, null)
            db.setTransactionSuccessful()
            deleted
        } finally {
            db.endTransaction()
        }
    }

    /** Persists the exact manual sort_order for all provided favorite UUIDs. */
    fun reorderFavorites(orderedUuids: List<String>) {
        if (orderedUuids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            orderedUuids.forEachIndexed { index, uuid ->
                val values = ContentValues().apply { put("sort_order", index) }
                db.update("favorites", values, "station_uuid = ?", arrayOf(uuid))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Inserts multiple new favorites cleanly at the top in a single atomic transaction. */
    fun insertFavoritesBulkAtTop(favoritesToInsert: List<FavoriteStation>): Int {
        if (favoritesToInsert.isEmpty()) return 0
        val db = writableDatabase
        db.beginTransaction()
        return try {
            db.execSQL("UPDATE favorites SET sort_order = sort_order + ${favoritesToInsert.size}")
            var added = 0
            favoritesToInsert.forEachIndexed { idx, fav ->
                val values = ContentValues().apply {
                    put("station_uuid", fav.stationUuid)
                    put("category_id", fav.categoryId)
                    put("sort_order", idx)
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
                val rowId = db.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_IGNORE)
                if (rowId != -1L) added++
            }
            db.setTransactionSuccessful()
            added
        } finally {
            db.endTransaction()
        }
    }

    /** Archives and deletes multiple favorites by UUID in a single atomic transaction. */
    fun removeFavoritesBulk(stationUuids: Collection<String>, deletedAtUtc: String): Int {
        if (stationUuids.isEmpty()) return 0
        val db = writableDatabase
        db.beginTransaction()
        return try {
            var removed = 0
            for (uuid in stationUuids) {
                db.rawQuery("SELECT * FROM favorites WHERE station_uuid = ? LIMIT 1", arrayOf(uuid)).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val favIdx = cursor.getColumnIndex("snapshot_favicon")
                        val archive = ContentValues().apply {
                            put("station_uuid", cursor.getString(cursor.getColumnIndexOrThrow("station_uuid")))
                            put("category_id", cursor.getString(cursor.getColumnIndexOrThrow("category_id")))
                            put("snapshot_name", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_name")))
                            put("snapshot_url", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_url")))
                            put("snapshot_country", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_country")))
                            put("snapshot_city", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_city")))
                            put("snapshot_tags", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_tags")))
                            put("snapshot_language", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_language")))
                            put("snapshot_codec", cursor.getString(cursor.getColumnIndexOrThrow("snapshot_codec")))
                            put("snapshot_bitrate", cursor.getInt(cursor.getColumnIndexOrThrow("snapshot_bitrate")))
                            put("snapshot_favicon", if (favIdx >= 0 && !cursor.isNull(favIdx)) cursor.getString(favIdx) else "")
                            put("deleted_at_utc", deletedAtUtc)
                        }
                        db.insert("deleted_favorites_history", null, archive)
                    }
                }
                removed += db.delete("favorites", "station_uuid = ?", arrayOf(uuid))
            }
            db.setTransactionSuccessful()
            removed
        } finally {
            db.endTransaction()
        }
    }

    fun purgeExpiredDeletedFavorites(cutoffUtc: String): Int =
        writableDatabase.delete("deleted_favorites_history", "deleted_at_utc < ?", arrayOf(cutoffUtc))

    fun getDeletedFavoritesHistory(): List<DeletedFavoriteEntry> {
        val list = mutableListOf<DeletedFavoriteEntry>()
        readableDatabase.rawQuery(
            "SELECT * FROM deleted_favorites_history ORDER BY deleted_at_utc DESC, id DESC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val favIdx = cursor.getColumnIndex("snapshot_favicon")
                list.add(
                    DeletedFavoriteEntry(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        stationUuid = cursor.getString(cursor.getColumnIndexOrThrow("station_uuid")),
                        categoryId = cursor.getString(cursor.getColumnIndexOrThrow("category_id")),
                        snapshotName = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_name")),
                        snapshotUrl = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_url")),
                        snapshotCountry = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_country")),
                        snapshotCity = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_city")),
                        snapshotTags = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_tags")),
                        snapshotLanguage = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_language")),
                        snapshotCodec = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_codec")),
                        snapshotBitrate = cursor.getInt(cursor.getColumnIndexOrThrow("snapshot_bitrate")),
                        snapshotFavicon = if (favIdx >= 0 && !cursor.isNull(favIdx)) cursor.getString(favIdx) else "",
                        deletedAtUtc = cursor.getString(cursor.getColumnIndexOrThrow("deleted_at_utc")),
                    )
                )
            }
        }
        return list
    }

    fun restoreDeletedFavorite(entryId: Long, restoredAtUtc: String): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val entry = db.rawQuery(
                "SELECT * FROM deleted_favorites_history WHERE id = ? LIMIT 1",
                arrayOf(entryId.toString()),
            ).use { cursor ->
                if (!cursor.moveToFirst()) return false
                val favIdx = cursor.getColumnIndex("snapshot_favicon")
                DeletedFavoriteEntry(
                    id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                    stationUuid = cursor.getString(cursor.getColumnIndexOrThrow("station_uuid")),
                    categoryId = cursor.getString(cursor.getColumnIndexOrThrow("category_id")),
                    snapshotName = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_name")),
                    snapshotUrl = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_url")),
                    snapshotCountry = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_country")),
                    snapshotCity = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_city")),
                    snapshotTags = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_tags")),
                    snapshotLanguage = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_language")),
                    snapshotCodec = cursor.getString(cursor.getColumnIndexOrThrow("snapshot_codec")),
                    snapshotBitrate = cursor.getInt(cursor.getColumnIndexOrThrow("snapshot_bitrate")),
                    snapshotFavicon = if (favIdx >= 0 && !cursor.isNull(favIdx)) cursor.getString(favIdx) else "",
                    deletedAtUtc = cursor.getString(cursor.getColumnIndexOrThrow("deleted_at_utc")),
                )
            }
            db.execSQL("UPDATE favorites SET sort_order = sort_order + 1")
            val fav = entry.toFavoriteStation(restoredAtUtc)
            val values = ContentValues().apply {
                put("station_uuid", fav.stationUuid)
                put("category_id", fav.categoryId)
                put("sort_order", 0)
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
            db.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("deleted_favorites_history", "id = ?", arrayOf(entryId.toString()))
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    fun permanentlyDeleteFavoriteHistory(entryId: Long) {
        writableDatabase.delete("deleted_favorites_history", "id = ?", arrayOf(entryId.toString()))
    }

    fun replaceMergedFavorites(
        categories: List<FavoriteCategory>,
        favorites: List<FavoriteStation>,
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            categories.forEach { cat ->
                val values = ContentValues().apply {
                    put("id", cat.id)
                    put("name", cat.name)
                    put("sort_order", cat.sortOrder)
                }
                db.insertWithOnConflict("favorite_categories", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
            favorites.forEach { fav ->
                val values = ContentValues().apply {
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
                db.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getCustomStations(): List<RadioStation> {
        val list = mutableListOf<RadioStation>()
        readableDatabase.rawQuery(
            "SELECT * FROM custom_stations ORDER BY added_at_utc DESC, name ASC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    RadioStation(
                        stationUuid = cursor.getString(cursor.getColumnIndexOrThrow("station_uuid")),
                        name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        streamUrl = cursor.getString(cursor.getColumnIndexOrThrow("url")),
                        country = cursor.getString(cursor.getColumnIndexOrThrow("country")),
                        city = cursor.getString(cursor.getColumnIndexOrThrow("city")),
                        tags = cursor.getString(cursor.getColumnIndexOrThrow("tags")),
                        language = cursor.getString(cursor.getColumnIndexOrThrow("language")),
                        isCustom = true,
                        source = "custom",
                        addedAtUtc = cursor.getString(cursor.getColumnIndexOrThrow("added_at_utc")),
                    )
                )
            }
        }
        return list
    }

    fun upsertCustomStation(station: RadioStation) {
        val values = ContentValues().apply {
            put("station_uuid", station.stationUuid)
            put("name", station.name)
            put("url", station.streamUrl)
            put("country", station.country)
            put("city", station.city)
            put("tags", station.tags)
            put("language", station.language)
            put("added_at_utc", station.addedAtUtc)
        }
        writableDatabase.insertWithOnConflict("custom_stations", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteCustomStation(stationUuid: String) {
        writableDatabase.delete("custom_stations", "station_uuid = ?", arrayOf(stationUuid))
        writableDatabase.delete("favorites", "station_uuid = ?", arrayOf(stationUuid))
    }

    fun recordListening(entry: RecentStationEntry, maxEntries: Int = 50) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("listening_history", "station_uuid = ?", arrayOf(entry.stationUuid))
            val values = ContentValues().apply {
                put("station_uuid", entry.stationUuid)
                put("station_name", entry.stationName)
                put("country", entry.country)
                put("city", entry.city)
                put("stream_url", entry.streamUrl)
                put("tags", entry.tags)
                put("codec", entry.codec)
                put("bitrate", entry.bitrate)
                put("favicon", entry.favicon)
                put("played_at_utc", entry.playedAtUtc)
            }
            db.insert("listening_history", null, values)

            db.execSQL(
                """
                DELETE FROM listening_history
                WHERE id NOT IN (
                    SELECT id FROM listening_history
                    ORDER BY played_at_utc DESC
                    LIMIT ?
                )
                """.trimIndent(),
                arrayOf(maxEntries),
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getRecentHistory(limit: Int = 50): List<RecentStationEntry> {
        val list = mutableListOf<RecentStationEntry>()
        readableDatabase.rawQuery(
            "SELECT * FROM listening_history ORDER BY played_at_utc DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val favIdx = cursor.getColumnIndex("favicon")
                list.add(
                    RecentStationEntry(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        stationUuid = cursor.getString(cursor.getColumnIndexOrThrow("station_uuid")),
                        stationName = cursor.getString(cursor.getColumnIndexOrThrow("station_name")),
                        country = cursor.getString(cursor.getColumnIndexOrThrow("country")),
                        city = cursor.getString(cursor.getColumnIndexOrThrow("city")),
                        streamUrl = cursor.getString(cursor.getColumnIndexOrThrow("stream_url")),
                        tags = cursor.getString(cursor.getColumnIndexOrThrow("tags")),
                        codec = cursor.getString(cursor.getColumnIndexOrThrow("codec")),
                        bitrate = cursor.getInt(cursor.getColumnIndexOrThrow("bitrate")),
                        favicon = if (favIdx >= 0 && !cursor.isNull(favIdx)) cursor.getString(favIdx) else "",
                        playedAtUtc = cursor.getString(cursor.getColumnIndexOrThrow("played_at_utc")),
                    )
                )
            }
        }
        return list
    }

    fun clearHistory() {
        writableDatabase.delete("listening_history", null, null)
    }

    companion object {
        const val DATABASE_NAME = "user_data.db"
        const val DATABASE_VERSION = 3
    }
}
