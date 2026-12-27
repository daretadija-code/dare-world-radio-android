// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.dareworldradio.android.domain.model.BrowseFilter
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.SearchScope
import com.dareworldradio.android.domain.search.TextNormalizer

/**
 * High-performance Android station catalog SQLite database (`catalog.db`, 63,000+ stations).
 * Optimized for older / low-RAM Android devices:
 * - Covering composite indexes for instant country, city, continent, and Ex-YU pagination
 * - Narrow projection + pre-resolved cursor column indices (zero per-row column-name lookups)
 * - Bounded 4 MB page cache + in-memory temp store
 * - Offset-based incremental pagination supporting 500–2,000+ stations smoothly
 * - Fast FTS5 full-text search with escaped-LIKE fallback
 */
class CatalogDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {

    private val writeLock = Any()

    @Volatile
    private var availableStationColumns: Set<String> = emptySet()

    @Volatile
    private var fts5Ready: Boolean = false

    @Volatile
    private var performanceIndexesEnsured: Boolean = false

    @Volatile
    private var extendedAudioColumnsAvailable: Boolean = false

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.enableWriteAheadLogging() }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        runCatching {
            db.rawQuery("PRAGMA busy_timeout = 5000", null).close()
            db.rawQuery("PRAGMA temp_store = MEMORY", null).close()
            db.rawQuery("PRAGMA cache_size = -4000", null).close()
            db.rawQuery("PRAGMA synchronous = NORMAL", null).close()
        }
        availableStationColumns = loadStationColumns(db)
        fts5Ready = checkFts5Populated(db)
        extendedAudioColumnsAvailable = "backup_url_1" in availableStationColumns
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS stations (
                station_uuid TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                name_lower TEXT NOT NULL,
                url TEXT NOT NULL,
                url_resolved TEXT NOT NULL DEFAULT '',
                homepage TEXT NOT NULL DEFAULT '',
                favicon TEXT NOT NULL DEFAULT '',
                tags TEXT NOT NULL DEFAULT '',
                country TEXT NOT NULL DEFAULT '',
                country_code TEXT NOT NULL DEFAULT '',
                continent TEXT NOT NULL DEFAULT 'Other',
                state TEXT NOT NULL DEFAULT '',
                city TEXT NOT NULL DEFAULT '',
                language TEXT NOT NULL DEFAULT '',
                codec TEXT NOT NULL DEFAULT '',
                bitrate INTEGER NOT NULL DEFAULT 0,
                votes INTEGER NOT NULL DEFAULT 0,
                click_count INTEGER NOT NULL DEFAULT 0,
                is_hls INTEGER NOT NULL DEFAULT 0,
                is_custom INTEGER NOT NULL DEFAULT 0,
                categories TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL DEFAULT 'radio-browser.info',
                added_at_utc TEXT NOT NULL DEFAULT '',
                name_norm TEXT NOT NULL DEFAULT '',
                country_norm TEXT NOT NULL DEFAULT '',
                city_norm TEXT NOT NULL DEFAULT '',
                tags_norm TEXT NOT NULL DEFAULT '',
                language_norm TEXT NOT NULL DEFAULT '',
                description TEXT NOT NULL DEFAULT '',
                frequency TEXT NOT NULL DEFAULT '',
                sources TEXT NOT NULL DEFAULT '',
                last_checked_utc TEXT NOT NULL DEFAULT '',
                health_status TEXT NOT NULL DEFAULT 'unknown',
                backup_url_1 TEXT NOT NULL DEFAULT '',
                backup_url_2 TEXT NOT NULL DEFAULT '',
                sample_rate INTEGER NOT NULL DEFAULT 0,
                channels INTEGER NOT NULL DEFAULT 0,
                stream_health_category TEXT NOT NULL DEFAULT ''
            );
            """.trimIndent()
        )
        createStandardIndexes(db)
        extendedAudioColumnsAvailable = true
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        val extraColumns = listOf(
            "homepage" to "TEXT NOT NULL DEFAULT ''",
            "favicon" to "TEXT NOT NULL DEFAULT ''",
            "state" to "TEXT NOT NULL DEFAULT ''",
            "categories" to "TEXT NOT NULL DEFAULT ''",
            "description" to "TEXT NOT NULL DEFAULT ''",
            "frequency" to "TEXT NOT NULL DEFAULT ''",
            "sources" to "TEXT NOT NULL DEFAULT ''",
            "last_checked_utc" to "TEXT NOT NULL DEFAULT ''",
            "health_status" to "TEXT NOT NULL DEFAULT 'unknown'",
            "backup_url_1" to "TEXT NOT NULL DEFAULT ''",
            "backup_url_2" to "TEXT NOT NULL DEFAULT ''",
            "sample_rate" to "INTEGER NOT NULL DEFAULT 0",
            "channels" to "INTEGER NOT NULL DEFAULT 0",
            "stream_health_category" to "TEXT NOT NULL DEFAULT ''",
            "sync_token" to "TEXT NOT NULL DEFAULT ''",
        )
        extraColumns.forEach { (col, def) ->
            runCatching { db.execSQL("ALTER TABLE stations ADD COLUMN $col $def") }
        }
        createStandardIndexes(db)
        extendedAudioColumnsAvailable = checkExtendedAudioColumns(db)
    }

    private fun createStandardIndexes(db: SQLiteDatabase) {
        val statements = listOf(
            "CREATE INDEX IF NOT EXISTS idx_stations_votes ON stations(votes DESC, name_lower ASC);",
            "CREATE INDEX IF NOT EXISTS idx_stations_continent_country ON stations(continent, country);",
            "CREATE INDEX IF NOT EXISTS idx_stations_country_city ON stations(country, city);",
            "CREATE INDEX IF NOT EXISTS idx_stations_country_code ON stations(country_code);",
            "CREATE INDEX IF NOT EXISTS idx_stations_added ON stations(added_at_utc DESC);",
            "CREATE INDEX IF NOT EXISTS idx_stations_name_norm ON stations(name_norm);",
            "CREATE INDEX IF NOT EXISTS idx_stations_country_norm ON stations(country_norm);",
            "CREATE INDEX IF NOT EXISTS idx_stations_city_norm ON stations(city_norm);",
            "CREATE INDEX IF NOT EXISTS idx_stations_tags_norm ON stations(tags_norm);",
            "CREATE INDEX IF NOT EXISTS idx_stations_country_votes ON stations(country, votes DESC, name_lower ASC);",
            "CREATE INDEX IF NOT EXISTS idx_stations_country_city_votes ON stations(country, city, votes DESC, name_lower ASC);",
            "CREATE INDEX IF NOT EXISTS idx_stations_continent_votes ON stations(continent, votes DESC, name_lower ASC);",
            "CREATE INDEX IF NOT EXISTS idx_stations_cc_votes ON stations(country_code, votes DESC, name_lower ASC);",
        )
        for (sql in statements) {
            runCatching { db.execSQL(sql) }
        }
    }

    /**
     * Ensures composite sort/browse indexes exist on bundled or OTA-replaced databases so
     * country, city, continent, and Ex-YU queries execute via index seeks with zero temp B-tree sorts.
     */
    fun ensurePerformanceIndexes() {
        if (performanceIndexesEnsured) return
        runCatching {
            val db = writableDatabase
            val hasComposite = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'index' AND name = 'idx_stations_country_city_votes' LIMIT 1",
                null,
            ).use { it.moveToFirst() }
            if (!hasComposite) {
                db.beginTransaction()
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_country_votes ON stations(country, votes DESC, name_lower ASC);")
                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_country_city_votes ON stations(country, city, votes DESC, name_lower ASC);")
                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_continent_votes ON stations(continent, votes DESC, name_lower ASC);")
                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_cc_votes ON stations(country_code, votes DESC, name_lower ASC);")
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            performanceIndexesEnsured = true
        }
    }

    fun resetCachedFlags() {
        fts5Ready = false
        performanceIndexesEnsured = false
        extendedAudioColumnsAvailable = false
        availableStationColumns = emptySet()
    }

    private fun loadStationColumns(db: SQLiteDatabase): Set<String> = runCatching {
        val cols = HashSet<String>(48)
        db.rawQuery("PRAGMA table_info(stations)", null).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)
                if (!name.isNullOrBlank()) cols.add(name.lowercase())
            }
        }
        cols
    }.getOrDefault(emptySet())

    private fun checkExtendedAudioColumns(db: SQLiteDatabase): Boolean =
        "backup_url_1" in loadStationColumns(db)

    private fun selectProjection(aliased: Boolean = false): String = when {
        extendedAudioColumnsAvailable && aliased -> LIST_PROJECTION_V381_ALIASED
        extendedAudioColumnsAvailable -> LIST_PROJECTION_V381
        aliased -> LIST_PROJECTION_ALIASED
        else -> LIST_PROJECTION
    }

    /**
     * Builds or rebuilds the SQLite FTS5 virtual table asynchronously so searches across
     * 63,000+ stations complete in milliseconds. Safe no-op on OEMs lacking FTS5.
     */
    fun ensureFts5IndexBuilt(): Boolean {
        val db = writableDatabase
        if (checkFts5Populated(db)) {
            fts5Ready = true
            return true
        }
        return try {
            db.beginTransaction()
            try {
                db.execSQL("DROP TABLE IF EXISTS stations_fts;")
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE stations_fts USING fts5(
                        station_uuid UNINDEXED,
                        name_norm,
                        country_norm,
                        city_norm,
                        tags_norm,
                        language_norm
                    );
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO stations_fts(station_uuid, name_norm, country_norm, city_norm, tags_norm, language_norm)
                    SELECT station_uuid, name_norm, country_norm, city_norm, tags_norm, language_norm
                    FROM stations;
                    """.trimIndent()
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            fts5Ready = true
            true
        } catch (_: Exception) {
            fts5Ready = false
            false
        }
    }

    private fun checkFts5Populated(db: SQLiteDatabase): Boolean = runCatching {
        val tableExists = db.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'stations_fts' LIMIT 1",
            null,
        ).use { it.moveToFirst() }
        if (!tableExists) return false

        db.rawQuery("SELECT 1 FROM stations_fts LIMIT 1", null).use { it.moveToFirst() }
    }.getOrDefault(false)

    fun getStationCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM stations", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun getCatalogStats(catalogVersion: String): CatalogStats {
        val db = readableDatabase
        val total = scalarInt(db, "SELECT COUNT(*) FROM stations")
        val continents = scalarInt(db, "SELECT COUNT(DISTINCT continent) FROM stations WHERE continent != ''")
        val countries = scalarInt(db, "SELECT COUNT(DISTINCT country) FROM stations WHERE country != ''")
        val cities = scalarInt(db, "SELECT COUNT(DISTINCT city) FROM stations WHERE city != ''")
        return CatalogStats(
            totalStations = total,
            continentCount = continents,
            countryCount = countries,
            cityCount = cities,
            catalogVersion = catalogVersion,
        )
    }

    fun upsertStations(stations: List<RadioStation>) {
        upsertStationsWithToken(stations, syncToken = null)
    }

    fun upsertUnifiedCatalogBatch(stations: List<RadioStation>, syncToken: String) {
        upsertStationsWithToken(stations, syncToken = syncToken)
    }

    fun pruneStaleUnifiedCatalogStations(activeSyncToken: String): Int {
        if (activeSyncToken.isBlank()) return 0
        synchronized(writeLock) {
            val db = writableDatabase
            val cols = availableStationColumns.ifEmpty { loadStationColumns(db).also { availableStationColumns = it } }
            if ("sync_token" !in cols) return 0
            db.beginTransactionNonExclusive()
            var removed = 0
            try {
                removed = db.delete(
                    "stations",
                    "is_custom = 0 AND COALESCE(sync_token, '') != ?",
                    arrayOf(activeSyncToken),
                )
                db.setTransactionSuccessful()
            } finally {
                runCatching { db.endTransaction() }
            }
            return removed
        }
    }

    private fun upsertStationsWithToken(stations: List<RadioStation>, syncToken: String?) {
        if (stations.isEmpty()) return
        synchronized(writeLock) {
            val db = writableDatabase
            var cols = availableStationColumns.ifEmpty { loadStationColumns(db).also { availableStationColumns = it } }
            if (syncToken != null && cols.isNotEmpty() && "sync_token" !in cols) {
                runCatching { db.execSQL("ALTER TABLE stations ADD COLUMN sync_token TEXT NOT NULL DEFAULT ''") }
                cols = loadStationColumns(db).also { availableStationColumns = it }
            }
            val hasCol: (String) -> Boolean = { cols.isEmpty() || it in cols }

            // Chunk into 150-row transactions so Android 11 WAL never bloats or starves UI readers
            stations.chunked(150).forEach { batch ->
                db.beginTransactionNonExclusive()
                try {
                    batch.forEach { station ->
                        val nameNorm = TextNormalizer.normalize(station.name)
                        val countryNorm = TextNormalizer.normalize(station.country)
                        val cityNorm = TextNormalizer.normalize(station.city)
                        val tagsNorm = TextNormalizer.normalize(station.tags)
                        val langNorm = TextNormalizer.normalize(station.language)

                        val values = ContentValues().apply {
                            put("station_uuid", station.stationUuid)
                            put("name", station.name)
                            put("name_lower", station.name.lowercase())
                            put("url", station.streamUrl)
                            if (hasCol("url_resolved")) put("url_resolved", station.resolvedUrl)
                            if (hasCol("homepage")) put("homepage", station.homepage)
                            if (hasCol("favicon")) put("favicon", station.favicon)
                            if (syncToken != null && hasCol("sync_token")) put("sync_token", syncToken)
                            if (hasCol("country")) put("country", station.country)
                            if (hasCol("country_code")) put("country_code", station.countryCode)
                            if (hasCol("continent")) put("continent", station.continent.ifBlank { "Other" })
                            if (hasCol("state")) put("state", station.state)
                            if (hasCol("city")) put("city", station.city)
                            if (hasCol("tags")) put("tags", station.tags)
                            if (hasCol("language")) put("language", station.language)
                            if (hasCol("codec")) put("codec", station.codec)
                            if (hasCol("bitrate")) put("bitrate", station.bitrate)
                            if (hasCol("votes")) put("votes", station.votes)
                            if (hasCol("click_count")) put("click_count", station.clickCount)
                            if (hasCol("is_hls")) put("is_hls", if (station.isHls) 1 else 0)
                            if (hasCol("is_custom")) put("is_custom", if (station.isCustom) 1 else 0)
                            if (hasCol("categories")) put("categories", station.categories)
                            if (hasCol("source")) put("source", station.source)
                            if (hasCol("added_at_utc")) put("added_at_utc", station.addedAtUtc)
                            if (hasCol("name_norm")) put("name_norm", nameNorm)
                            if (hasCol("country_norm")) put("country_norm", countryNorm)
                            if (hasCol("city_norm")) put("city_norm", cityNorm)
                            if (hasCol("tags_norm")) put("tags_norm", tagsNorm)
                            if (hasCol("language_norm")) put("language_norm", langNorm)
                            if (hasCol("backup_url_1")) put("backup_url_1", station.backupUrl1)
                            if (hasCol("backup_url_2")) put("backup_url_2", station.backupUrl2)
                            if (hasCol("sample_rate")) put("sample_rate", station.sampleRate)
                            if (hasCol("channels")) put("channels", station.channels)
                            if (hasCol("stream_health_category")) put("stream_health_category", station.streamHealthCategory)
                        }
                        db.insertWithOnConflict("stations", null, values, SQLiteDatabase.CONFLICT_REPLACE)

                        if (fts5Ready) {
                            runCatching {
                                db.delete("stations_fts", "station_uuid = ?", arrayOf(station.stationUuid))
                                val ftsValues = ContentValues().apply {
                                    put("station_uuid", station.stationUuid)
                                    put("name_norm", nameNorm)
                                    put("country_norm", countryNorm)
                                    put("city_norm", cityNorm)
                                    put("tags_norm", tagsNorm)
                                    put("language_norm", langNorm)
                                }
                                db.insert("stations_fts", null, ftsValues)
                            }
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    runCatching { db.endTransaction() }
                }
            }
        }
    }

    fun removeStationUuids(uuids: List<String>): Int {
        if (uuids.isEmpty()) return 0
        synchronized(writeLock) {
            val db = writableDatabase
            var removed = 0
            db.beginTransactionNonExclusive()
            try {
                uuids.forEach { raw ->
                    val uuid = raw.trim()
                    if (uuid.isNotEmpty()) {
                        removed += db.delete("stations", "station_uuid = ? AND is_custom = 0", arrayOf(uuid))
                        if (fts5Ready) {
                            runCatching {
                                db.delete("stations_fts", "station_uuid = ?", arrayOf(uuid))
                            }
                        }
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                runCatching { db.endTransaction() }
            }
            return removed
        }
    }

    fun getContinents(): List<FacetItem> {
        val list = ArrayList<FacetItem>(8)
        readableDatabase.rawQuery(
            """
            SELECT continent, COUNT(*) AS cnt
            FROM stations
            WHERE continent != ''
            GROUP BY continent
            ORDER BY cnt DESC, continent ASC
            """.trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val key = cursor.getString(0)
                list.add(FacetItem(key = key, label = key, count = cursor.getInt(1)))
            }
        }
        return list
    }

    fun getCountries(
        continent: String? = null,
        exYuOnly: Boolean = false,
        worldOnly: Boolean = false,
    ): List<FacetItem> {
        val whereParts = mutableListOf("country != ''")
        val args = mutableListOf<String>()
        if (!continent.isNullOrBlank()) {
            whereParts.add("continent = ?")
            args.add(continent)
        }
        if (exYuOnly) {
            whereParts.add("country_code IN ('RS','BA','HR','ME','MK','SI')")
        } else if (worldOnly) {
            whereParts.add("country_code NOT IN ('RS','BA','HR','ME','MK','SI')")
        }
        val sql = """
            SELECT country, MAX(country_code) AS cc, COUNT(*) AS cnt
            FROM stations
            WHERE ${whereParts.joinToString(" AND ")}
            GROUP BY country
            ORDER BY cnt DESC, country ASC
        """.trimIndent()

        val list = ArrayList<FacetItem>(240)
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)
                val cc = cursor.getString(1).orEmpty()
                list.add(FacetItem(key = name, label = name, count = cursor.getInt(2), countryCode = cc))
            }
        }
        return list
    }

    fun getCities(country: String, limit: Int = 2000): List<FacetItem> {
        val list = ArrayList<FacetItem>(64)
        readableDatabase.rawQuery(
            """
            SELECT TRIM(city) AS clean_city, COUNT(*) AS cnt
            FROM stations
            WHERE country = ? AND TRIM(city) != ''
            GROUP BY TRIM(city) COLLATE NOCASE
            ORDER BY cnt DESC, clean_city ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(country, limit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val city = cursor.getString(0)
                list.add(FacetItem(key = city, label = city, count = cursor.getInt(1)))
            }
        }
        return list
    }

    fun getTopGenres(limit: Int = 40): List<FacetItem> {
        val counts = HashMap<String, Int>(256)
        readableDatabase.rawQuery(
            "SELECT tags FROM stations WHERE tags != '' ORDER BY votes DESC LIMIT 4000",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val rawTags = cursor.getString(0)
                for (token in rawTags.split(',')) {
                    val clean = token.trim().lowercase()
                    if (clean.length in 2..28 && !clean.startsWith("http")) {
                        counts[clean] = (counts[clean] ?: 0) + 1
                    }
                }
            }
        }
        return counts.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { (tag, count) ->
                FacetItem(
                    key = tag,
                    label = tag.replaceFirstChar { it.uppercase() },
                    count = count,
                )
            }
    }

    fun getCategories(): List<FacetItem> {
        val counts = HashMap<String, Int>()
        readableDatabase.rawQuery(
            "SELECT categories FROM stations WHERE categories != ''",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val raw = cursor.getString(0)
                for (cat in raw.split(',')) {
                    val clean = cat.trim()
                    if (clean.isNotEmpty()) {
                        counts[clean] = (counts[clean] ?: 0) + 1
                    }
                }
            }
        }
        return counts.entries
            .sortedByDescending { it.value }
            .map { (cat, cnt) -> FacetItem(key = cat, label = cat, count = cnt) }
    }

    private fun buildWhereForFilter(filter: BrowseFilter, queryNorm: String = ""): Pair<String, MutableList<String>> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (filter.exYuOnly || (filter.xyuGroupExpanded && filter.country.isNullOrBlank())) {
            where.add("country_code IN ('RS','ME','BA','SI','MK','HR')")
        } else if (filter.worldOnly) {
            where.add("country_code NOT IN ('RS','ME','BA','SI','MK','HR')")
        }
        if (filter.diasporaOnly) {
            where.add("categories LIKE '%diaspora%'")
        }
        if (!filter.continent.isNullOrBlank()) {
            where.add("continent = ?")
            args.add(filter.continent)
        }
        if (!filter.country.isNullOrBlank()) {
            where.add("country = ?")
            args.add(filter.country)
        }
        if (!filter.city.isNullOrBlank()) {
            where.add("TRIM(city) = ? COLLATE NOCASE")
            args.add(filter.city)
        }
        if (!filter.genre.isNullOrBlank()) {
            val normGenre = escapeLikePattern(TextNormalizer.normalize(filter.genre))
            where.add("tags_norm LIKE ? ESCAPE '\\'")
            args.add("%$normGenre%")
        }
        if (!filter.category.isNullOrBlank()) {
            val escapedCat = escapeLikePattern(filter.category)
            where.add("categories LIKE ? ESCAPE '\\'")
            args.add("%$escapedCat%")
        }
        if (queryNorm.isNotEmpty()) {
            val tokens = ftsTokenRegex.findAll(queryNorm)
                .map { it.value }
                .filter { it.isNotEmpty() }
                .take(5)
                .toList()
                .ifEmpty { listOf(queryNorm) }
            for (token in tokens) {
                val variants = TextNormalizer.expandDiacriticVariants(token)
                val orParts = mutableListOf<String>()
                for (v in variants) {
                    val likePattern = "%${escapeLikePattern(v)}%"
                    orParts.add("name_norm LIKE ? ESCAPE '\\'")
                    orParts.add("city_norm LIKE ? ESCAPE '\\'")
                    orParts.add("country_norm LIKE ? ESCAPE '\\'")
                    orParts.add("tags_norm LIKE ? ESCAPE '\\'")
                    args.add(likePattern)
                    args.add(likePattern)
                    args.add(likePattern)
                    args.add(likePattern)
                }
                where.add("(${orParts.joinToString(" OR ")})")
            }
        }

        val whereClause = if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"
        return whereClause to args
    }

    fun getStationCountForFilter(filter: BrowseFilter, query: String = ""): Int {
        val queryNorm = TextNormalizer.normalize(query)
        val (whereClause, args) = buildWhereForFilter(filter, queryNorm)
        val sql = "SELECT COUNT(*) FROM stations $whereClause"
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun getStations(
        filter: BrowseFilter,
        limit: Int = 60,
        offset: Int = 0,
        inlineQuery: String = "",
    ): List<RadioStation> {
        val queryNorm = TextNormalizer.normalize(inlineQuery)
        val (whereClause, args) = buildWhereForFilter(filter, queryNorm)
        val orderBy = when {
            filter.recentlyAddedOnly -> "ORDER BY added_at_utc DESC, votes DESC, name_lower ASC, station_uuid ASC"
            filter.sortOrder == com.dareworldradio.android.domain.model.StationSortOrder.NAME_ASC ->
                "ORDER BY name_lower ASC, votes DESC, station_uuid ASC"
            else -> "ORDER BY votes DESC, name_lower ASC, station_uuid ASC"
        }
        args.add(limit.coerceAtLeast(1).toString())
        args.add(offset.coerceAtLeast(0).toString())

        val db = readableDatabase
        val sql = "SELECT ${selectProjection()} FROM stations $whereClause $orderBy LIMIT ? OFFSET ?"
        return db.rawQuery(sql, args.toTypedArray()).use { readStationsFast(it) }
    }

    fun getStationByUuid(stationUuid: String): RadioStation? {
        if (stationUuid.isBlank()) return null
        val db = readableDatabase
        db.rawQuery(
            "SELECT ${selectProjection()} FROM stations WHERE station_uuid = ? LIMIT 1",
            arrayOf(stationUuid),
        ).use { cursor ->
            return if (cursor.moveToFirst()) readStationRowFast(cursor, ListProjectionIndices) else null
        }
    }

    fun getStationsByUuids(stationUuids: Collection<String>): Map<String, RadioStation> {
        val clean = stationUuids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, RadioStation>(clean.size)
        val db = readableDatabase
        clean.chunked(200).forEach { batch ->
            val placeholders = batch.joinToString(",") { "?" }
            db.rawQuery(
                "SELECT ${selectProjection()} FROM stations WHERE station_uuid IN ($placeholders)",
                batch.toTypedArray(),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val st = readStationRowFast(cursor, ListProjectionIndices)
                    result[st.stationUuid] = st
                }
            }
        }
        return result
    }

    fun getAllStreamUrls(): Set<String> {
        val urls = HashSet<String>(65_536)
        readableDatabase.rawQuery("SELECT url, url_resolved FROM stations", null).use { cursor ->
            while (cursor.moveToNext()) {
                val u1 = cursor.getString(0)
                val u2 = cursor.getString(1)
                if (!u1.isNullOrBlank()) urls.add(u1)
                if (!u2.isNullOrBlank()) urls.add(u2)
            }
        }
        return urls
    }

    fun getRandomStation(): RadioStation? {
        // Much faster than ORDER BY RANDOM() over 63k rows: pick a random rowid offset
        val total = getStationCount()
        if (total <= 0) return null
        val randomOffset = (0 until total).random()
        val db = readableDatabase
        db.rawQuery(
            "SELECT ${selectProjection()} FROM stations LIMIT 1 OFFSET ?",
            arrayOf(randomOffset.toString()),
        ).use { cursor ->
            return if (cursor.moveToFirst()) readStationRowFast(cursor, ListProjectionIndices) else null
        }
    }

    fun searchStations(query: String, scope: SearchScope, limit: Int = 150): List<RadioStation> {
        val rawNormalized = TextNormalizer.normalize(query)
        if (rawNormalized.isEmpty()) return emptyList()
        val normalized = mapLocalizedCountryQuery(rawNormalized, scope)
        val db = readableDatabase

        // Fast FTS5 path when available
        if (fts5Ready) {
            val ftsMatch = buildFts5MatchQuery(normalized, scope)
            if (ftsMatch.isNotEmpty()) {
                val ftsResult = runCatching {
                    val sql = """
                        SELECT ${selectProjection(aliased = true)}
                        FROM stations_fts f
                        JOIN stations s ON s.station_uuid = f.station_uuid
                        WHERE stations_fts MATCH ?
                        ORDER BY
                            CASE
                                WHEN s.name_norm = ? THEN 0
                                WHEN s.city_norm = ? THEN 1
                                WHEN s.name_norm LIKE ? ESCAPE '\' THEN 2
                                WHEN s.city_norm LIKE ? ESCAPE '\' THEN 3
                                WHEN s.country_norm = ? THEN 4
                                ELSE 5
                            END,
                            s.votes DESC,
                            s.name_lower ASC
                        LIMIT ?
                    """.trimIndent()
                    val prefix = "${escapeLikePattern(normalized)}%"
                    db.rawQuery(
                        sql,
                        arrayOf(ftsMatch, normalized, normalized, prefix, prefix, normalized, limit.toString()),
                    ).use { readStationsFast(it) }
                }.getOrNull()
                if (!ftsResult.isNullOrEmpty()) return ftsResult
            }
        }

        // Guaranteed escaped-LIKE fallback (handles substring, d/dj/đ variants & older OEMs without FTS5)
        val tokens = ftsTokenRegex.findAll(normalized)
            .map { it.value }
            .filter { it.isNotEmpty() }
            .take(5)
            .toList()
            .ifEmpty { listOf(normalized) }

        val whereParts = mutableListOf<String>()
        val args = mutableListOf<String>()

        for (token in tokens) {
            val variants = TextNormalizer.expandDiacriticVariants(token)
            val orParts = mutableListOf<String>()
            for (v in variants) {
                val pat = "%${escapeLikePattern(v)}%"
                when (scope) {
                    SearchScope.NAME -> {
                        orParts.add("name_norm LIKE ? ESCAPE '\\'")
                        args.add(pat)
                    }
                    SearchScope.COUNTRY -> {
                        orParts.add("country_norm LIKE ? ESCAPE '\\'")
                        args.add(pat)
                    }
                    SearchScope.CITY -> {
                        orParts.add("city_norm LIKE ? ESCAPE '\\'")
                        args.add(pat)
                    }
                    SearchScope.GENRE -> {
                        orParts.add("tags_norm LIKE ? ESCAPE '\\'")
                        args.add(pat)
                    }
                    SearchScope.ALL -> {
                        orParts.add("name_norm LIKE ? ESCAPE '\\'")
                        orParts.add("country_norm LIKE ? ESCAPE '\\'")
                        orParts.add("city_norm LIKE ? ESCAPE '\\'")
                        orParts.add("tags_norm LIKE ? ESCAPE '\\'")
                        orParts.add("language_norm LIKE ? ESCAPE '\\'")
                        args.add(pat)
                        args.add(pat)
                        args.add(pat)
                        args.add(pat)
                        args.add(pat)
                    }
                }
            }
            whereParts.add("(${orParts.joinToString(" OR ")})")
        }

        val prefixPattern = "${escapeLikePattern(normalized)}%"
        args.add(normalized)
        args.add(normalized)
        args.add(prefixPattern)
        args.add(prefixPattern)
        val orderBy = """
            ORDER BY CASE
                WHEN name_norm = ? THEN 0
                WHEN city_norm = ? THEN 1
                WHEN name_norm LIKE ? ESCAPE '\' THEN 2
                WHEN city_norm LIKE ? ESCAPE '\' THEN 3
                ELSE 4
            END, votes DESC, name_lower ASC
        """.trimIndent()
        args.add(limit.toString())

        val sql = "SELECT ${selectProjection()} FROM stations WHERE ${whereParts.joinToString(" AND ")} $orderBy LIMIT ?"
        return db.rawQuery(sql, args.toTypedArray()).use { readStationsFast(it) }
    }

    private fun mapLocalizedCountryQuery(normalized: String, scope: SearchScope): String {
        if (scope != SearchScope.COUNTRY && scope != SearchScope.ALL) return normalized
        return when (normalized) {
            "srbija" -> "serbia"
            "hrvatska" -> "croatia"
            "bosna", "bosna i hercegovina", "bih" -> "bosnia and herzegovina"
            "crna gora" -> "montenegro"
            "slovenija" -> "slovenia"
            "makedonija", "severna makedonija", "sjeverna makedonija" -> "north macedonia"
            "nemacka", "njemacka" -> "germany"
            "austrija" -> "austria"
            "svajcarska", "svicarska" -> "switzerland"
            "italija" -> "italy"
            "francuska" -> "france"
            "grcka" -> "greece"
            "madjarska", "madarska" -> "hungary"
            "bugarska" -> "bulgaria"
            "rumunija", "rumunjska" -> "romania"
            else -> normalized
        }
    }

    private fun scalarInt(db: SQLiteDatabase, sql: String): Int =
        db.rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    private fun readStationsFast(cursor: Cursor): List<RadioStation> {
        val count = cursor.count
        if (count <= 0) return emptyList()
        val list = ArrayList<RadioStation>(count)
        val idx = ListProjectionIndices
        while (cursor.moveToNext()) {
            list.add(readStationRowFast(cursor, idx))
        }
        return list
    }

    private fun readStationRowFast(cursor: Cursor, idx: ListProjectionIndices): RadioStation {
        val hasExt = cursor.columnCount >= 22
        return RadioStation(
            stationUuid = cursor.safeString(idx.UUID),
            name = cursor.safeString(idx.NAME),
            streamUrl = cursor.safeString(idx.URL),
            resolvedUrl = cursor.safeString(idx.URL_RESOLVED),
            homepage = cursor.safeString(idx.HOMEPAGE),
            favicon = cursor.safeString(idx.FAVICON),
            country = cursor.safeString(idx.COUNTRY),
            countryCode = cursor.safeString(idx.COUNTRY_CODE),
            continent = cursor.safeString(idx.CONTINENT),
            city = cursor.safeString(idx.CITY),
            tags = cursor.safeString(idx.TAGS),
            language = cursor.safeString(idx.LANGUAGE),
            codec = cursor.safeString(idx.CODEC),
            bitrate = cursor.safeInt(idx.BITRATE),
            votes = cursor.safeInt(idx.VOTES),
            isHls = cursor.safeInt(idx.IS_HLS) == 1,
            isCustom = cursor.safeInt(idx.IS_CUSTOM) == 1,
            backupUrl1 = if (hasExt) cursor.safeString(idx.BACKUP_URL_1) else "",
            backupUrl2 = if (hasExt) cursor.safeString(idx.BACKUP_URL_2) else "",
            sampleRate = if (hasExt) cursor.safeInt(idx.SAMPLE_RATE) else 0,
            channels = if (hasExt) cursor.safeInt(idx.CHANNELS) else 0,
            streamHealthCategory = if (hasExt) cursor.safeString(idx.HEALTH_CATEGORY) else "",
        )
    }

    private fun Cursor.safeString(colIndex: Int): String =
        if (isNull(colIndex)) "" else getString(colIndex)

    private fun Cursor.safeInt(colIndex: Int): Int =
        if (isNull(colIndex)) 0 else getInt(colIndex)

    private object ListProjectionIndices {
        const val UUID = 0
        const val NAME = 1
        const val URL = 2
        const val URL_RESOLVED = 3
        const val HOMEPAGE = 4
        const val FAVICON = 5
        const val COUNTRY = 6
        const val COUNTRY_CODE = 7
        const val CONTINENT = 8
        const val CITY = 9
        const val TAGS = 10
        const val LANGUAGE = 11
        const val CODEC = 12
        const val BITRATE = 13
        const val VOTES = 14
        const val IS_HLS = 15
        const val IS_CUSTOM = 16
        const val BACKUP_URL_1 = 17
        const val BACKUP_URL_2 = 18
        const val SAMPLE_RATE = 19
        const val CHANNELS = 20
        const val HEALTH_CATEGORY = 21
    }

    companion object {
        const val DATABASE_NAME = "catalog.db"
        const val DATABASE_VERSION = 4

        private const val LIST_PROJECTION =
            "station_uuid, name, url, url_resolved, homepage, favicon, country, country_code, continent, city, tags, language, codec, bitrate, votes, is_hls, is_custom"

        private const val LIST_PROJECTION_ALIASED =
            "s.station_uuid, s.name, s.url, s.url_resolved, s.homepage, s.favicon, s.country, s.country_code, s.continent, s.city, s.tags, s.language, s.codec, s.bitrate, s.votes, s.is_hls, s.is_custom"

        private const val LIST_PROJECTION_V381 =
            "$LIST_PROJECTION, COALESCE(backup_url_1, ''), COALESCE(backup_url_2, ''), COALESCE(sample_rate, 0), COALESCE(channels, 0), COALESCE(stream_health_category, '')"

        private const val LIST_PROJECTION_V381_ALIASED =
            "$LIST_PROJECTION_ALIASED, COALESCE(s.backup_url_1, ''), COALESCE(s.backup_url_2, ''), COALESCE(s.sample_rate, 0), COALESCE(s.channels, 0), COALESCE(s.stream_health_category, '')"

        private val ftsTokenRegex = Regex("[a-z0-9]+")

        fun escapeLikePattern(raw: String): String = raw
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

        fun buildFts5MatchQuery(normalized: String, scope: SearchScope): String {
            val tokens = ftsTokenRegex.findAll(normalized)
                .map { it.value }
                .filter { it.isNotEmpty() }
                .take(6)
                .toList()
            if (tokens.isEmpty()) return ""

            val columnPrefix = when (scope) {
                SearchScope.NAME -> "name_norm:"
                SearchScope.COUNTRY -> "country_norm:"
                SearchScope.CITY -> "city_norm:"
                SearchScope.GENRE -> "tags_norm:"
                SearchScope.ALL -> ""
            }
            return tokens.joinToString(" AND ") { token ->
                val variants = TextNormalizer.expandDiacriticVariants(token)
                if (variants.size > 1) {
                    variants.joinToString(" OR ", prefix = "(", postfix = ")") { "$columnPrefix$it*" }
                } else {
                    "$columnPrefix$token*"
                }
            }
        }
    }
}
