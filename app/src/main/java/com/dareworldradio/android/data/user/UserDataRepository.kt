package com.dareworldradio.android.data.user

import com.dareworldradio.android.data.playlist.StationSourceFileParser
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecentStationEntry
import com.dareworldradio.android.domain.sync.FavoritesMergeResult
import com.dareworldradio.android.domain.sync.FavoritesSyncCodec
import com.dareworldradio.android.domain.sync.FavoritesSyncMerger
import com.dareworldradio.android.domain.sync.FavoritesSyncPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

class UserDataRepository(
    private val dbHelper: UserDataDatabaseHelper,
) {

    private val _categories = MutableStateFlow<List<FavoriteCategory>>(emptyList())
    val categories: StateFlow<List<FavoriteCategory>> = _categories.asStateFlow()

    private val _favorites = MutableStateFlow<List<FavoriteStation>>(emptyList())
    val favorites: StateFlow<List<FavoriteStation>> = _favorites.asStateFlow()

    private val _favoriteUuids = MutableStateFlow<Set<String>>(emptySet())
    val favoriteUuids: StateFlow<Set<String>> = _favoriteUuids.asStateFlow()

    private val _customStations = MutableStateFlow<List<RadioStation>>(emptyList())
    val customStations: StateFlow<List<RadioStation>> = _customStations.asStateFlow()

    private val _recentHistory = MutableStateFlow<List<RecentStationEntry>>(emptyList())
    val recentHistory: StateFlow<List<RecentStationEntry>> = _recentHistory.asStateFlow()

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        refreshInMemory()
    }

    private fun refreshInMemory() {
        _categories.value = dbHelper.getCategories()
        val loadedFavs = dbHelper.getFavorites()
        _favorites.value = loadedFavs
        _favoriteUuids.value = loadedFavs.map { it.stationUuid }.toSet()
        _customStations.value = dbHelper.getCustomStations()
        _recentHistory.value = dbHelper.getRecentHistory()
    }

    /** Returns true if the station is now in favorites, false if it was removed. */
    suspend fun toggleFavorite(
        station: RadioStation,
        categoryId: String = FavoriteStation.DEFAULT_CATEGORY_ID,
    ): Boolean = withContext(Dispatchers.IO) {
        val nowFavorite = if (dbHelper.isFavorite(station.stationUuid)) {
            dbHelper.removeFavorite(station.stationUuid)
            false
        } else {
            val nextOrder = (_favorites.value.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val fav = FavoriteStation.fromStation(
                station = station,
                addedAtUtc = Instant.now().toString(),
                categoryId = categoryId,
                sortOrder = nextOrder,
            )
            dbHelper.upsertFavorite(fav)
            true
        }
        refreshInMemory()
        nowFavorite
    }

    suspend fun createFavoriteCategory(name: String): FavoriteCategory? = withContext(Dispatchers.IO) {
        val clean = name.trim()
        if (clean.isEmpty()) return@withContext null
        val id = "cat_${UUID.randomUUID().toString().take(8)}"
        val sortOrder = (_categories.value.maxOfOrNull { it.sortOrder } ?: 0) + 1
        val category = FavoriteCategory(id = id, name = clean, sortOrder = sortOrder)
        val created = dbHelper.insertCategory(category)
        refreshInMemory()
        if (created) category else null
    }

    suspend fun deleteFavoriteCategory(categoryId: String) = withContext(Dispatchers.IO) {
        dbHelper.deleteCategory(categoryId)
        refreshInMemory()
    }

    suspend fun moveFavoriteToCategory(stationUuid: String, categoryId: String) = withContext(Dispatchers.IO) {
        dbHelper.moveFavoriteToCategory(stationUuid, categoryId, Instant.now().toString())
        refreshInMemory()
    }

    suspend fun addCustomStation(
        name: String,
        streamUrl: String,
        country: String = "",
        city: String = "",
        genre: String = "",
        language: String = "",
    ): Result<RadioStation> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            val cleanUrl = streamUrl.trim()
            require(cleanName.isNotEmpty()) { "Station name is required" }
            require(
                cleanUrl.startsWith("http://", ignoreCase = true) ||
                    cleanUrl.startsWith("https://", ignoreCase = true)
            ) { "Stream URL must start with http:// or https://" }

            val station = RadioStation(
                stationUuid = "custom-${UUID.randomUUID()}",
                name = cleanName,
                streamUrl = cleanUrl,
                country = country.trim(),
                city = city.trim(),
                tags = genre.trim(),
                language = language.trim(),
                isHls = cleanUrl.contains(".m3u8", ignoreCase = true),
                isCustom = true,
                source = "custom",
                addedAtUtc = Instant.now().toString(),
            )
            dbHelper.upsertCustomStation(station)
            refreshInMemory()
            station
        }
    }

    suspend fun deleteCustomStation(stationUuid: String) = withContext(Dispatchers.IO) {
        dbHelper.deleteCustomStation(stationUuid)
        refreshInMemory()
    }

    data class StationImportSummary(
        val totalFound: Int,
        val addedCount: Int,
        val duplicateCount: Int,
        val addedStations: List<RadioStation>,
    )

    suspend fun importStationsFromSourceFile(
        content: String,
        fileName: String,
        existingCatalogUrls: Set<String> = emptySet(),
    ): Result<StationImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = StationSourceFileParser.parse(content = content, fileName = fileName)
            val existingCustom = dbHelper.getCustomStations()
            val allExistingUrls = HashSet<String>(existingCatalogUrls.size + existingCustom.size).apply {
                addAll(existingCatalogUrls)
                existingCustom.forEach { add(it.effectiveStreamUrl) }
            }
            val dedup = StationSourceFileParser.filterDuplicates(
                candidates = parsed,
                existingUrls = allExistingUrls,
            )
            val added = mutableListOf<RadioStation>()
            val nowUtc = Instant.now().toString()
            dedup.newStations.forEach { entry ->
                val station = RadioStation(
                    stationUuid = "custom-${UUID.randomUUID()}",
                    name = entry.name,
                    streamUrl = entry.streamUrl,
                    resolvedUrl = entry.streamUrl,
                    tags = entry.sourceFormat.name.lowercase(),
                    isHls = entry.isHls,
                    isCustom = true,
                    source = "imported-${entry.sourceFormat.name.lowercase()}",
                    addedAtUtc = nowUtc,
                )
                dbHelper.upsertCustomStation(station)
                added.add(station)
            }
            if (added.isNotEmpty()) {
                refreshInMemory()
            }
            StationImportSummary(
                totalFound = parsed.size,
                addedCount = added.size,
                duplicateCount = dedup.duplicateStations.size,
                addedStations = added,
            )
        }
    }

    suspend fun recordListening(station: RadioStation) = withContext(Dispatchers.IO) {
        dbHelper.recordListening(
            RecentStationEntry(
                stationUuid = station.stationUuid,
                stationName = station.name,
                country = station.country,
                city = station.city,
                streamUrl = station.effectiveStreamUrl,
                tags = station.tags,
                codec = station.codec,
                bitrate = station.bitrate,
                favicon = station.favicon,
                playedAtUtc = Instant.now().toString(),
            )
        )
        _recentHistory.value = dbHelper.getRecentHistory()
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dbHelper.clearHistory()
        _recentHistory.value = emptyList()
    }

    suspend fun exportFavoritesJson(): String = withContext(Dispatchers.IO) {
        val payload = FavoritesSyncPayload(
            schemaVersion = FavoritesSyncPayload.CURRENT_SCHEMA_VERSION,
            sourcePlatform = FavoritesSyncPayload.PLATFORM_ANDROID,
            exportedAtUtc = Instant.now().toString(),
            categories = dbHelper.getCategories(),
            favorites = dbHelper.getFavorites(),
        )
        FavoritesSyncCodec.encode(payload)
    }

    suspend fun importFavoritesJson(json: String): FavoritesMergeResult = withContext(Dispatchers.IO) {
        val incoming = FavoritesSyncCodec.decode(json)
        val result = FavoritesSyncMerger.merge(
            localCategories = dbHelper.getCategories(),
            localFavorites = dbHelper.getFavorites(),
            incoming = incoming,
        )
        dbHelper.replaceMergedFavorites(
            categories = result.mergedCategories,
            favorites = result.mergedFavorites,
        )
        refreshInMemory()
        result
    }
}
