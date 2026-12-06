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
 * Full-scale Android station catalog SQLite database (`catalog.db`, 65,000+ stations).
 * Supports continent -> country -> city -> genre/category browsing, Ex-YU filtering,
 * and fast FTS5 full-text search with automatic escaped-LIKE fallback.
 */
class CatalogDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {

    @Volatile
    private var fts5Ready: Boolean = false

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        fts5Ready = checkFts5Populated(db)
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
                health_status TEXT NOT NULL DEFAULT 'unknown'
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_votes ON stations(votes DESC, name_lower ASC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_continent_country ON stations(continent, country);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_country_city ON stations(country, city);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_country_code ON stations(country_code);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_added ON stations(added_at_utc DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_name_norm ON stations(name_norm);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_country_norm ON stations(country_norm);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_city_norm ON stations(city_norm);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stations_tags_norm ON stations(tags_norm);")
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
        )
        extraColumns.forEach { (col, def) ->
            runCatching { db.execSQL("ALTER TABLE stations ADD COLUMN $col $def") }
        }
    }

    /**
     * Builds or rebuilds the SQLite FTS5 virtual table asynchronously so searches across
     * 65,000+ stations complete in milliseconds. Safe no-op on OEMs lacking FTS5.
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

        val ftsCount = db.rawQuery("SELECT COUNT(*) FROM stations_fts", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        ftsCount > 0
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
        if (stations.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            stations.forEach { station ->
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
                    put("url_resolved", station.resolvedUrl)
                    put("homepage", station.homepage)
                    put("favicon", station.favicon)
                    put("country", station.country)
                    put("country_code", station.countryCode)
                    put("continent", station.continent.ifBlank { "Other" })
                    put("state", station.state)
                    put("city", station.city)
                    put("tags", station.tags)
                    put("language", station.language)
                    put("codec", station.codec)
                    put("bitrate", station.bitrate)
                    put("votes", station.votes)
                    put("click_count", station.clickCount)
                    put("is_hls", if (station.isHls) 1 else 0)
                    put("is_custom", if (station.isCustom) 1 else 0)
                    put("categories", station.categories)
                    put("source", station.source)
                    put("added_at_utc", station.addedAtUtc)
                    put("name_norm", nameNorm)
                    put("country_norm", countryNorm)
                    put("city_norm", cityNorm)
                    put("tags_norm", tagsNorm)
                    put("language_norm", langNorm)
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
            db.endTransaction()
        }
    }

    fun removeStationUuids(uuids: List<String>): Int {
        if (uuids.isEmpty()) return 0
        val db = writableDatabase
        var removed = 0
        db.beginTransaction()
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
            db.endTransaction()
        }
        return removed
    }

    fun getContinents(): List<FacetItem> {
        val list = mutableListOf<FacetItem>()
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

        val list = mutableListOf<FacetItem>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)
                val cc = cursor.getString(1).orEmpty()
                list.add(FacetItem(key = name, label = name, count = cursor.getInt(2), countryCode = cc))
            }
        }
        return list
    }

    fun getCities(country: String, limit: Int = 200): List<FacetItem> {
        val list = mutableListOf<FacetItem>()
        readableDatabase.rawQuery(
            """
            SELECT city, COUNT(*) AS cnt
            FROM stations
            WHERE country = ? AND city != ''
            GROUP BY city
            ORDER BY cnt DESC, city ASC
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
            "SELECT tags FROM stations WHERE tags != '' ORDER BY votes DESC LIMIT 12000",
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

    fun getStations(filter: BrowseFilter, limit: Int = 200): List<RadioStation> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (filter.exYuOnly || (filter.xyuGroupExpanded && filter.country.isNullOrBlank())) {
            where.add("(country_code IN ('RS','ME','BA','SI','MK','HR') OR categories LIKE '%exyu%')")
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
            where.add("city = ?")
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

        val whereClause = if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"
        val orderBy = if (filter.recentlyAddedOnly) {
            "ORDER BY added_at_utc DESC, votes DESC, name_lower ASC"
        } else {
            "ORDER BY votes DESC, click_count DESC, name_lower ASC"
        }
        args.add(limit.toString())

        val sql = "SELECT * FROM stations $whereClause $orderBy LIMIT ?"
        return readableDatabase.rawQuery(sql, args.toTypedArray()).use { readStations(it) }
    }

    fun getStationByUuid(stationUuid: String): RadioStation? {
        if (stationUuid.isBlank()) return null
        readableDatabase.rawQuery(
            "SELECT * FROM stations WHERE station_uuid = ? LIMIT 1",
            arrayOf(stationUuid),
        ).use { cursor ->
            return if (cursor.moveToFirst()) readStationRow(cursor) else null
        }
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
        readableDatabase.rawQuery(
            "SELECT * FROM stations ORDER BY RANDOM() LIMIT 1",
            null,
        ).use { cursor ->
            return if (cursor.moveToFirst()) readStationRow(cursor) else null
        }
    }

    fun searchStations(query: String, scope: SearchScope, limit: Int = 150): List<RadioStation> {
        val normalized = TextNormalizer.normalize(query)
        if (normalized.isEmpty()) return emptyList()

        // Fast FTS5 path when available
        if (fts5Ready) {
            val ftsMatch = buildFts5MatchQuery(normalized, scope)
            if (ftsMatch.isNotEmpty()) {
                val ftsResult = runCatching {
                    val sql = """
                        SELECT s.*
                        FROM stations_fts f
                        JOIN stations s ON s.station_uuid = f.station_uuid
                        WHERE stations_fts MATCH ?
                        ORDER BY
                            CASE WHEN s.name_norm LIKE ? ESCAPE '\' THEN 0 ELSE 1 END,
                            s.votes DESC,
                            s.name_lower ASC
                        LIMIT ?
                    """.trimIndent()
                    val prefix = "${escapeLikePattern(normalized)}%"
                    readableDatabase.rawQuery(sql, arrayOf(ftsMatch, prefix, limit.toString()))
                        .use { readStations(it) }
                }.getOrNull()
                if (!ftsResult.isNullOrEmpty()) return ftsResult
            }
        }

        // Guaranteed escaped-LIKE fallback (handles substring & older OEMs without FTS5)
        val escaped = escapeLikePattern(normalized)
        val likePattern = "%$escaped%"
        val prefixPattern = "$escaped%"

        val sql = when (scope) {
            SearchScope.NAME ->
                "SELECT * FROM stations WHERE name_norm LIKE ? ESCAPE '\\' ORDER BY votes DESC, name_lower ASC LIMIT ?"
            SearchScope.COUNTRY ->
                "SELECT * FROM stations WHERE country_norm LIKE ? ESCAPE '\\' ORDER BY votes DESC, name_lower ASC LIMIT ?"
            SearchScope.CITY ->
                "SELECT * FROM stations WHERE city_norm LIKE ? ESCAPE '\\' ORDER BY votes DESC, name_lower ASC LIMIT ?"
            SearchScope.GENRE ->
                "SELECT * FROM stations WHERE tags_norm LIKE ? ESCAPE '\\' ORDER BY votes DESC, name_lower ASC LIMIT ?"
            SearchScope.ALL ->
                """
                SELECT * FROM stations
                WHERE name_norm LIKE ? ESCAPE '\'
                   OR country_norm LIKE ? ESCAPE '\'
                   OR city_norm LIKE ? ESCAPE '\'
                   OR tags_norm LIKE ? ESCAPE '\'
                   OR language_norm LIKE ? ESCAPE '\'
                ORDER BY
                    CASE WHEN name_norm LIKE ? ESCAPE '\' THEN 0 ELSE 1 END,
                    votes DESC,
                    name_lower ASC
                LIMIT ?
                """.trimIndent()
        }

        val args = when (scope) {
            SearchScope.ALL -> arrayOf(
                likePattern,
                likePattern,
                likePattern,
                likePattern,
                likePattern,
                prefixPattern,
                limit.toString(),
            )
            else -> arrayOf(likePattern, limit.toString())
        }

        return readableDatabase.rawQuery(sql, args).use { readStations(it) }
    }

    private fun scalarInt(db: SQLiteDatabase, sql: String): Int =
        db.rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    private fun readStations(cursor: Cursor): List<RadioStation> {
        val list = ArrayList<RadioStation>(cursor.count)
        while (cursor.moveToNext()) {
            list.add(readStationRow(cursor))
        }
        return list
    }

    private fun readStationRow(cursor: Cursor): RadioStation = RadioStation(
        stationUuid = cursor.optStringColumn("station_uuid"),
        name = cursor.optStringColumn("name"),
        streamUrl = cursor.optStringColumn("url"),
        resolvedUrl = cursor.optStringColumn("url_resolved"),
        homepage = cursor.optStringColumn("homepage"),
        favicon = cursor.optStringColumn("favicon"),
        country = cursor.optStringColumn("country"),
        countryCode = cursor.optStringColumn("country_code"),
        continent = cursor.optStringColumn("continent"),
        state = cursor.optStringColumn("state"),
        city = cursor.optStringColumn("city"),
        tags = cursor.optStringColumn("tags"),
        language = cursor.optStringColumn("language"),
        codec = cursor.optStringColumn("codec"),
        bitrate = cursor.optIntColumn("bitrate"),
        votes = cursor.optIntColumn("votes"),
        clickCount = cursor.optIntColumn("click_count"),
        isHls = cursor.optIntColumn("is_hls") == 1,
        isCustom = cursor.optIntColumn("is_custom") == 1,
        categories = cursor.optStringColumn("categories"),
        source = cursor.optStringColumn("source"),
        addedAtUtc = cursor.optStringColumn("added_at_utc"),
        description = cursor.optStringColumn("description"),
        frequency = cursor.optStringColumn("frequency"),
        sources = cursor.optStringColumn("sources"),
        lastCheckedUtc = cursor.optStringColumn("last_checked_utc"),
        healthStatus = cursor.optStringColumn("health_status").ifBlank { "unknown" },
    )

    private fun Cursor.optStringColumn(columnName: String): String {
        val idx = getColumnIndex(columnName)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else ""
    }

    private fun Cursor.optIntColumn(columnName: String): Int {
        val idx = getColumnIndex(columnName)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else 0
    }

    companion object {
        const val DATABASE_NAME = "catalog.db"
        const val DATABASE_VERSION = 3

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
            return tokens.joinToString(" AND ") { "$columnPrefix$it*" }
        }
    }
}
