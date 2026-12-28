// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.user

import com.dareworldradio.android.data.playlist.StationSourceFileParser
import com.dareworldradio.android.domain.model.DeletedFavoriteEntry
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecentStationEntry
import com.dareworldradio.android.domain.sync.FavoritesImportPreview
import com.dareworldradio.android.domain.sync.FavoritesMergeResult
import com.dareworldradio.android.domain.sync.FavoritesSyncCodec
import com.dareworldradio.android.domain.sync.FavoritesSyncMerger
import com.dareworldradio.android.domain.sync.FavoritesSyncPayload
import com.dareworldradio.android.domain.sync.FavoritesUniversalImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

class UserDataRepository(
    private val dbHelper: UserDataDatabaseHelper,
) {
    data class FavoriteReconciliationReport(
        val updatedUrlsCount: Int = 0,
        val missingFromCatalogCount: Int = 0,
        val preservedCount: Int = 0,
    )

    private val writeMutex = Mutex()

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

    private val _deletedFavorites = MutableStateFlow<List<DeletedFavoriteEntry>>(emptyList())
    val deletedFavorites: StateFlow<List<DeletedFavoriteEntry>> = _deletedFavorites.asStateFlow()

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val cutoffUtc = Instant.now().minus(DELETED_FAVORITES_RETENTION_DAYS, ChronoUnit.DAYS).toString()
            dbHelper.purgeExpiredDeletedFavorites(cutoffUtc)
            refreshInMemory()
        }
    }

    /**
     * Reconciles all locally saved favorites against the latest central catalog by stable [stationUuid]:
     * - If a station's URL or metadata changed in the catalog, updates the persisted snapshot via stable ID
     *   and enriches in-memory favorites with live backup streams (`backupUrl1`, `backupUrl2`).
     * - If a station is no longer present in the central catalog (and is not a custom station), strictly
     *   preserves the favorite (NEVER deletes it) and flags `isMissingFromCatalog = true` so the user gets
     *   a clear notice.
     */
    suspend fun reconcileFavoritesWithCatalog(
        catalogLookup: suspend (Collection<String>) -> Map<String, RadioStation>,
    ): FavoriteReconciliationReport = withContext(Dispatchers.IO) {
        val currentFavs = writeMutex.withLock { dbHelper.getFavorites() }
        if (currentFavs.isEmpty()) return@withContext FavoriteReconciliationReport()

        val catalogByUuid = runCatching {
            catalogLookup(currentFavs.map { it.stationUuid })
        }.getOrDefault(emptyMap())
        // If catalog isn't loaded/empty yet, keep favorites untouched without false missing warnings
        if (catalogByUuid.isEmpty() && currentFavs.none { it.stationUuid.startsWith("custom-", ignoreCase = true) }) {
            return@withContext FavoriteReconciliationReport(preservedCount = currentFavs.size)
        }

        writeMutex.withLock {
            val freshFavs = dbHelper.getFavorites()
            val customUuids = dbHelper.getCustomStations().map { it.stationUuid.lowercase() }.toSet()
            val nowUtc = Instant.now().toString()
            var updatedUrls = 0
            var missingCount = 0

            val enriched = freshFavs.map { fav ->
                val catStation = catalogByUuid[fav.stationUuid]
                if (catStation != null) {
                    val catUrl = catStation.effectiveStreamUrl.trim()
                    val urlChanged = catUrl.isNotEmpty() &&
                        !fav.snapshotUrl.trim().equals(catUrl, ignoreCase = true)
                    val metaChanged = catStation.name != fav.snapshotName ||
                        catStation.country != fav.snapshotCountry ||
                        catStation.city != fav.snapshotCity
                    if (urlChanged || metaChanged) {
                        dbHelper.updateFavoriteSnapshotFromCatalog(fav.stationUuid, catStation, nowUtc)
                        if (urlChanged) updatedUrls++
                    }
                    fav.copy(
                        snapshotName = catStation.name.ifBlank { fav.snapshotName },
                        snapshotUrl = catUrl.ifBlank { fav.snapshotUrl },
                        snapshotCountry = catStation.country.ifBlank { fav.snapshotCountry },
                        snapshotCity = catStation.city.ifBlank { fav.snapshotCity },
                        snapshotTags = catStation.tags.ifBlank { fav.snapshotTags },
                        snapshotLanguage = catStation.language.ifBlank { fav.snapshotLanguage },
                        snapshotCodec = catStation.codec.ifBlank { fav.snapshotCodec },
                        snapshotBitrate = if (catStation.bitrate > 0) catStation.bitrate else fav.snapshotBitrate,
                        snapshotFavicon = catStation.favicon.ifBlank { fav.snapshotFavicon },
                        backupUrl1 = catStation.backupUrl1,
                        backupUrl2 = catStation.backupUrl2,
                        isMissingFromCatalog = false,
                    )
                } else {
                    val isCustom = fav.stationUuid.lowercase() in customUuids ||
                        fav.stationUuid.startsWith("custom-", ignoreCase = true) ||
                        fav.stationUuid.startsWith("import-", ignoreCase = true)
                    if (!isCustom) missingCount++
                    fav.copy(isMissingFromCatalog = !isCustom)
                }
            }

            _favorites.value = enriched
            _favoriteUuids.value = enriched.map { it.stationUuid }.toSet()
            FavoriteReconciliationReport(
                updatedUrlsCount = updatedUrls,
                missingFromCatalogCount = missingCount,
                preservedCount = enriched.size,
            )
        }
    }

    private fun refreshInMemory() {
        _categories.value = dbHelper.getCategories()
        val loadedFavs = dbHelper.getFavorites()
        _favorites.value = loadedFavs
        _favoriteUuids.value = loadedFavs.map { it.stationUuid }.toSet()
        _customStations.value = dbHelper.getCustomStations()
        _recentHistory.value = dbHelper.getRecentHistory(limit = maxHistoryLimit)
        _deletedFavorites.value = dbHelper.getDeletedFavoritesHistory()
    }

    fun isStationFavorite(station: RadioStation): Boolean {
        if (_favoriteUuids.value.contains(station.stationUuid)) return true
        val normUrl = FavoritesUniversalImporter.normalizeStreamUrlKey(station.effectiveStreamUrl)
        if (normUrl.isEmpty()) return false
        return _favorites.value.any {
            FavoritesUniversalImporter.normalizeStreamUrlKey(it.snapshotUrl) == normUrl
        }
    }

    /** Returns true if the station is now in favorites, false if it was removed. */
    suspend fun toggleFavorite(
        station: RadioStation,
        categoryId: String = FavoriteStation.DEFAULT_CATEGORY_ID,
    ): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val currentFavs = dbHelper.getFavorites()
            val normUrl = FavoritesUniversalImporter.normalizeStreamUrlKey(station.effectiveStreamUrl)
            val matching = currentFavs.filter { fav ->
                fav.stationUuid.equals(station.stationUuid, ignoreCase = true) ||
                    (normUrl.isNotEmpty() && FavoritesUniversalImporter.normalizeStreamUrlKey(fav.snapshotUrl) == normUrl)
            }
            val nowUtc = Instant.now().toString()
            val nowFavorite = if (matching.isNotEmpty()) {
                matching.forEach { dbHelper.removeFavorite(it.stationUuid, deletedAtUtc = nowUtc) }
                false
            } else {
                val fav = FavoriteStation.fromStation(
                    station = station,
                    addedAtUtc = nowUtc,
                    categoryId = categoryId.ifBlank { FavoriteStation.DEFAULT_CATEGORY_ID },
                    sortOrder = 0,
                )
                dbHelper.insertFavoriteAtTop(fav)
                true
            }
            refreshInMemory()
            nowFavorite
        }
    }

    suspend fun removeFavoriteConfirmed(station: RadioStation) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val nowUtc = Instant.now().toString()
            val currentFavs = dbHelper.getFavorites()
            val normUrl = FavoritesUniversalImporter.normalizeStreamUrlKey(station.effectiveStreamUrl)
            currentFavs.filter { fav ->
                fav.stationUuid.equals(station.stationUuid, ignoreCase = true) ||
                    (normUrl.isNotEmpty() && FavoritesUniversalImporter.normalizeStreamUrlKey(fav.snapshotUrl) == normUrl)
            }.forEach { dbHelper.removeFavorite(it.stationUuid, deletedAtUtc = nowUtc) }
            dbHelper.removeFavorite(station.stationUuid, deletedAtUtc = nowUtc)
            refreshInMemory()
        }
    }

    suspend fun clearAllFavorites(): Int = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val removed = dbHelper.clearAllFavorites(Instant.now().toString())
            refreshInMemory()
            removed
        }
    }

    suspend fun reorderFavorites(orderedUuids: List<String>) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            dbHelper.reorderFavorites(orderedUuids)
            refreshInMemory()
        }
    }

    /** Bulk-adds multiple stations to favorites atomically, deduplicating by UUID & normalized URL. */
    suspend fun bulkAddFavorites(
        stations: List<RadioStation>,
        categoryId: String = FavoriteStation.DEFAULT_CATEGORY_ID,
    ): Int = withContext(Dispatchers.IO) {
        if (stations.isEmpty()) return@withContext 0
        writeMutex.withLock {
            val currentFavs = dbHelper.getFavorites()
            val existingUuids = currentFavs.map { it.stationUuid.lowercase() }.toMutableSet()
            val existingUrlKeys = currentFavs
                .map { FavoritesUniversalImporter.normalizeStreamUrlKey(it.snapshotUrl) }
                .filter { it.isNotEmpty() }
                .toMutableSet()

            val cleanCat = categoryId.ifBlank { FavoriteStation.DEFAULT_CATEGORY_ID }
            val baseInstant = Instant.now()
            val toInsert = ArrayList<FavoriteStation>(stations.size)
            stations.forEachIndexed { idx, st ->
                val uuidLower = st.stationUuid.lowercase()
                if (uuidLower.isBlank() || uuidLower in existingUuids) return@forEachIndexed
                val urlKey = FavoritesUniversalImporter.normalizeStreamUrlKey(st.effectiveStreamUrl)
                if (urlKey.isNotEmpty() && urlKey in existingUrlKeys) return@forEachIndexed

                existingUuids.add(uuidLower)
                if (urlKey.isNotEmpty()) existingUrlKeys.add(urlKey)
                val ts = baseInstant.plusMillis((stations.size - idx).toLong()).toString()
                toInsert.add(
                    FavoriteStation.fromStation(
                        station = st,
                        addedAtUtc = ts,
                        categoryId = cleanCat,
                        sortOrder = idx,
                    )
                )
            }
            if (toInsert.isEmpty()) return@withContext 0
            val added = dbHelper.insertFavoritesBulkAtTop(toInsert)
            refreshInMemory()
            added
        }
    }

    /** Bulk-removes multiple stations from favorites atomically (archiving all into 30-day history). */
    suspend fun bulkRemoveFavorites(stations: List<RadioStation>): Int = withContext(Dispatchers.IO) {
        if (stations.isEmpty()) return@withContext 0
        writeMutex.withLock {
            val targetUuids = stations.map { it.stationUuid.lowercase() }.toSet()
            val targetUrlKeys = stations
                .map { FavoritesUniversalImporter.normalizeStreamUrlKey(it.effectiveStreamUrl) }
                .filter { it.isNotEmpty() }
                .toSet()

            val matchedUuids = dbHelper.getFavorites()
                .filter { fav ->
                    fav.stationUuid.lowercase() in targetUuids ||
                        (FavoritesUniversalImporter.normalizeStreamUrlKey(fav.snapshotUrl).let { it.isNotEmpty() && it in targetUrlKeys })
                }
                .map { it.stationUuid }

            if (matchedUuids.isEmpty()) return@withContext 0
            val removed = dbHelper.removeFavoritesBulk(matchedUuids, Instant.now().toString())
            refreshInMemory()
            removed
        }
    }

    suspend fun restoreDeletedFavorite(entryId: Long): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val restored = dbHelper.restoreDeletedFavorite(entryId, Instant.now().toString())
            refreshInMemory()
            restored
        }
    }

    suspend fun permanentlyDeleteFavoriteHistory(entryId: Long) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            dbHelper.permanentlyDeleteFavoriteHistory(entryId)
            refreshInMemory()
        }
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

    data class StationFileImportPreview(
        val fileName: String,
        val sourceFormat: String,
        val totalFound: Int,
        val newStations: List<com.dareworldradio.android.data.playlist.ParsedStationEntry>,
        val duplicateStations: List<com.dareworldradio.android.data.playlist.ParsedStationEntry>,
    )

    suspend fun previewStationsFromSourceFile(
        content: String,
        fileName: String,
        existingCatalogUrls: Set<String> = emptySet(),
    ): Result<StationFileImportPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val format = StationSourceFileParser.detectFormat(fileName, content)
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
            StationFileImportPreview(
                fileName = fileName,
                sourceFormat = format.name,
                totalFound = parsed.size,
                newStations = dedup.newStations,
                duplicateStations = dedup.duplicateStations,
            )
        }
    }

    suspend fun commitImportedStationEntries(
        entries: List<com.dareworldradio.android.data.playlist.ParsedStationEntry>,
        duplicateCount: Int = 0,
        totalFound: Int = entries.size + duplicateCount,
    ): Result<StationImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val added = mutableListOf<RadioStation>()
            val nowUtc = Instant.now().toString()
            entries.forEach { entry ->
                val station = RadioStation(
                    stationUuid = "custom-${UUID.randomUUID()}",
                    name = entry.name,
                    streamUrl = entry.streamUrl,
                    resolvedUrl = entry.streamUrl,
                    country = entry.country,
                    city = entry.city,
                    tags = entry.genre.ifBlank { entry.sourceFormat.name.lowercase() },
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
                totalFound = totalFound,
                addedCount = added.size,
                duplicateCount = duplicateCount,
                addedStations = added,
            )
        }
    }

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
                    country = entry.country,
                    city = entry.city,
                    tags = entry.genre.ifBlank { entry.sourceFormat.name.lowercase() },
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

    @Volatile
    private var maxHistoryLimit: Int = 250

    fun setMaxHistoryLimit(limit: Int) {
        maxHistoryLimit = limit.coerceIn(50, 500)
    }

    suspend fun recordListening(station: RadioStation, maxEntries: Int = maxHistoryLimit) = withContext(Dispatchers.IO) {
        val safeMax = maxEntries.coerceIn(50, 500)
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
            ),
            maxEntries = safeMax,
        )
        _recentHistory.value = dbHelper.getRecentHistory(limit = safeMax)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dbHelper.clearHistory()
        _recentHistory.value = emptyList()
    }

    suspend fun exportFavoritesJson(): String = exportFavoritesJsonForSync(
        includeCategories = true,
        syncDeletions = false,
    )

    suspend fun exportFavoritesJsonForSync(
        includeCategories: Boolean = true,
        syncDeletions: Boolean = true,
    ): String = withContext(Dispatchers.IO) {
        val favs = dbHelper.getFavorites()
        val activeUuids = favs.map { it.stationUuid.lowercase() }.toSet()
        val tombstones = if (syncDeletions) {
            dbHelper.getDeletedFavoritesHistory()
                .filter { it.stationUuid.isNotBlank() && it.stationUuid.lowercase() !in activeUuids }
                .groupBy { it.stationUuid.lowercase() }
                .map { (_, entries) ->
                    val latest = entries.maxBy { it.deletedAtUtc }
                    com.dareworldradio.android.domain.sync.DeletedFavoriteTombstone(
                        stationUuid = latest.stationUuid,
                        deletedAtUtc = latest.deletedAtUtc,
                    )
                }
        } else {
            emptyList()
        }
        val payload = FavoritesSyncPayload(
            schemaVersion = FavoritesSyncPayload.CURRENT_SCHEMA_VERSION,
            sourcePlatform = FavoritesSyncPayload.PLATFORM_ANDROID,
            exportedAtUtc = Instant.now().toString(),
            categories = if (includeCategories) dbHelper.getCategories() else emptyList(),
            favorites = favs,
            deletedFavorites = tombstones,
        )
        FavoritesSyncCodec.encode(payload)
    }

    suspend fun mergeCloudFavoritesJson(
        remoteJson: String,
        includeCategories: Boolean = true,
        syncDeletions: Boolean = true,
    ): FavoritesMergeResult = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val incoming = FavoritesSyncCodec.decode(remoteJson)
            val localDeleted = if (syncDeletions) {
                dbHelper.getDeletedFavoritesHistory().map {
                    com.dareworldradio.android.domain.sync.DeletedFavoriteTombstone(
                        stationUuid = it.stationUuid,
                        deletedAtUtc = it.deletedAtUtc,
                    )
                }
            } else {
                emptyList()
            }
            val result = FavoritesSyncMerger.merge(
                localCategories = dbHelper.getCategories(),
                localFavorites = dbHelper.getFavorites(),
                incoming = incoming,
                localDeleted = localDeleted,
                syncDeletions = syncDeletions,
                includeCategories = includeCategories,
            )
            dbHelper.replaceMergedFavorites(
                categories = result.mergedCategories,
                favorites = result.mergedFavorites,
            )
            refreshInMemory()
            result
        }
    }

    suspend fun exportFavoritesCsv(): String = withContext(Dispatchers.IO) {
        FavoritesUniversalImporter.exportToCsv(dbHelper.getFavorites())
    }

    suspend fun previewImportFavorites(content: String, fileName: String): FavoritesImportPreview =
        withContext(Dispatchers.IO) {
            FavoritesUniversalImporter.parseForPreview(
                content = content,
                fileName = fileName,
                existingFavorites = dbHelper.getFavorites(),
            )
        }

    suspend fun commitImportFavorites(preview: FavoritesImportPreview): Int = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val existingCats = dbHelper.getCategories()
            val catIds = existingCats.map { it.id }.toMutableSet()
            preview.categories.forEach { cat ->
                if (cat.id !in catIds && dbHelper.insertCategory(cat)) {
                    catIds.add(cat.id)
                }
            }
            var nextOrder = (dbHelper.getFavorites().maxOfOrNull { it.sortOrder } ?: -1) + 1
            var added = 0
            preview.newFavorites.forEach { fav ->
                val validCat = if (fav.categoryId in catIds) fav.categoryId else FavoriteStation.DEFAULT_CATEGORY_ID
                dbHelper.upsertFavorite(fav.copy(categoryId = validCat, sortOrder = nextOrder++))
                added++
            }
            refreshInMemory()
            added
        }
    }

    suspend fun importFavoritesJson(json: String): FavoritesMergeResult = withContext(Dispatchers.IO) {
        writeMutex.withLock {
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

    companion object {
        const val DELETED_FAVORITES_RETENTION_DAYS = 30L
    }
}
