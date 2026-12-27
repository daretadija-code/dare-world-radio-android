// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import android.util.LruCache
import com.dareworldradio.android.data.remote.RadioBrowserApiClient
import com.dareworldradio.android.domain.model.BrowseFilter
import com.dareworldradio.android.domain.model.CatalogManifest
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.SearchScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Paginated result returned by [StationCatalogRepository.getStationsPage].
 */
data class StationPageResult(
    val stations: List<RadioStation>,
    val totalCount: Int,
    val hasMore: Boolean,
)

/**
 * Full catalog repository managing:
 * - Verified bundled compressed SQLite catalog (63,244+ stations, 232 countries, 3,875 cities)
 * - In-memory facet & first-page LRU caching so folder switching and back navigation take < 1 ms
 * - True incremental pagination for smooth 500–2,000+ station browsing on older devices
 * - Background FTS5 indexing & composite SQLite indexes
 * - Over-the-air SHA-256 verified catalog updates without app reinstall
 */
interface StationCatalogRepository {
    suspend fun ensureCatalogReady()
    suspend fun ensurePerformanceIndexes() {}
    suspend fun ensureFts5Ready(): Boolean
    suspend fun getCatalogStats(): CatalogStats
    suspend fun getContinents(): List<FacetItem>
    suspend fun getCountries(continent: String? = null, exYuOnly: Boolean = false, worldOnly: Boolean = false): List<FacetItem>
    suspend fun getCities(country: String): List<FacetItem>
    suspend fun getTopGenres(limit: Int = 40): List<FacetItem>
    suspend fun getCategories(): List<FacetItem>
    suspend fun getStations(filter: BrowseFilter = BrowseFilter(), limit: Int = 200): List<RadioStation>
    suspend fun getStationsPage(
        filter: BrowseFilter = BrowseFilter(),
        limit: Int = 50,
        offset: Int = 0,
        inlineQuery: String = "",
    ): StationPageResult {
        val rows = getStations(filter = filter, limit = limit)
        return StationPageResult(stations = rows, totalCount = rows.size, hasMore = false)
    }
    fun getStationsSliceSync(
        filter: BrowseFilter = BrowseFilter(),
        limit: Int = 50,
        offset: Int = 0,
        inlineQuery: String = "",
    ): List<RadioStation> = emptyList()
    suspend fun getStationCountForFilter(filter: BrowseFilter = BrowseFilter(), inlineQuery: String = ""): Int = 0
    suspend fun getStationByUuid(stationUuid: String): RadioStation? = null
    suspend fun getStationsByUuids(stationUuids: Collection<String>): Map<String, RadioStation> = emptyMap()
    suspend fun getAllStreamUrls(): Set<String> = emptySet()
    suspend fun getRandomStation(): RadioStation?
    suspend fun searchStations(query: String, scope: SearchScope = SearchScope.ALL, limit: Int = 150): List<RadioStation>
    suspend fun refreshFromRadioBrowser(): Result<Int>
    suspend fun updateCatalogFromGitHub(): Result<CatalogManifest>
    suspend fun syncUnifiedCatalog(forceApply: Boolean = false): Result<UnifiedCatalogSyncOutcome> =
        Result.failure(UnsupportedOperationException("Not implemented"))
    suspend fun syncCentralCuratedCatalog(forceApply: Boolean = false): Result<CuratedCatalogSyncOutcome> =
        Result.success(CuratedCatalogSyncOutcome(false, "", 0, 0))
    suspend fun applyLocalAdminPatch(upsertStation: RadioStation? = null, removeUuid: String? = null) {}
}

class SqliteStationCatalogRepository(
    private val dbHelper: CatalogDatabaseHelper,
    private val installer: BundledCatalogInstaller,
    private val remoteUpdater: RemoteCatalogUpdater = RemoteCatalogUpdater(installer),
    private val apiClient: RadioBrowserApiClient = RadioBrowserApiClient(),
) : StationCatalogRepository {

    // Bounded in-memory caches for instant (< 1 ms) tab, folder, and back-button navigation
    @Volatile
    private var cachedStats: CatalogStats? = null

    @Volatile
    private var cachedContinents: List<FacetItem>? = null

    private val countriesCache = LruCache<String, List<FacetItem>>(16)
    private val citiesCache = LruCache<String, List<FacetItem>>(32)
    private val firstPageCache = LruCache<String, StationPageResult>(24)

    private fun invalidateCaches() {
        cachedStats = null
        cachedContinents = null
        countriesCache.evictAll()
        citiesCache.evictAll()
        firstPageCache.evictAll()
    }

    override suspend fun ensureCatalogReady() = withContext(Dispatchers.IO) {
        val prevSha = installer.installedDbSha256()
        val installedBundled = installer.ensureBundledCatalogInstalled(dbHelper)
        if (installedBundled) {
            val newSha = installer.installedDbSha256()
            if (prevSha != newSha || (cachedStats?.totalStations ?: 0) == 0) {
                dbHelper.resetCachedFlags()
                invalidateCaches()
            }
        } else if (dbHelper.getStationCount() == 0) {
            dbHelper.upsertStations(StarterStationsSeed.stations)
            invalidateCaches()
        }
    }

    override suspend fun ensurePerformanceIndexes() = withContext(Dispatchers.IO) {
        dbHelper.ensurePerformanceIndexes()
    }

    override suspend fun ensureFts5Ready(): Boolean = withContext(Dispatchers.IO) {
        dbHelper.ensureFts5IndexBuilt()
    }

    override suspend fun getCatalogStats(): CatalogStats = withContext(Dispatchers.IO) {
        cachedStats?.takeIf { it.totalStations > 0 }?.let { return@withContext it }

        // Never open an empty SQLite file or poison cache while bundled catalog extraction is in progress
        if (installer.isInstalling) {
            return@withContext CatalogStats(
                totalStations = 0,
                continentCount = 0,
                countryCount = 0,
                cityCount = 0,
                catalogVersion = installer.installedCatalogVersion(),
            )
        }

        // Fast path: when local DB matches bundled manifest SHA-256 verbatim, avoid 4 full-table scans on cold start
        val manifest = installer.readBundledManifest()
        val installedSha = installer.installedDbSha256()
        val stats = if (manifest != null && installedSha.equals(manifest.dbSha256, ignoreCase = true) &&
            manifest.stationCount > 0 && manifest.countryCount > 0
        ) {
            CatalogStats(
                totalStations = manifest.stationCount,
                continentCount = manifest.continentCount,
                countryCount = manifest.countryCount,
                cityCount = manifest.cityCount,
                catalogVersion = installer.installedCatalogVersion(),
            )
        } else {
            dbHelper.getCatalogStats(installer.installedCatalogVersion())
        }
        if (stats.totalStations > 0) {
            cachedStats = stats
        }
        stats
    }

    override suspend fun getContinents(): List<FacetItem> = withContext(Dispatchers.IO) {
        cachedContinents?.let { return@withContext it }
        dbHelper.getContinents().also { cachedContinents = it }
    }

    override suspend fun getCountries(
        continent: String?,
        exYuOnly: Boolean,
        worldOnly: Boolean,
    ): List<FacetItem> = withContext(Dispatchers.IO) {
        val key = "${continent.orEmpty()}|$exYuOnly|$worldOnly"
        countriesCache.get(key)?.let { return@withContext it }
        dbHelper.getCountries(continent = continent, exYuOnly = exYuOnly, worldOnly = worldOnly).also {
            countriesCache.put(key, it)
        }
    }

    override suspend fun getCities(country: String): List<FacetItem> = withContext(Dispatchers.IO) {
        citiesCache.get(country)?.let { return@withContext it }
        dbHelper.getCities(country).also { citiesCache.put(country, it) }
    }

    override suspend fun getTopGenres(limit: Int): List<FacetItem> = withContext(Dispatchers.IO) {
        dbHelper.getTopGenres(limit)
    }

    override suspend fun getCategories(): List<FacetItem> = withContext(Dispatchers.IO) {
        dbHelper.getCategories()
    }

    override suspend fun getStations(filter: BrowseFilter, limit: Int): List<RadioStation> =
        withContext(Dispatchers.IO) {
            dbHelper.getStations(filter = filter, limit = limit, offset = 0)
        }

    override suspend fun getStationsPage(
        filter: BrowseFilter,
        limit: Int,
        offset: Int,
        inlineQuery: String,
    ): StationPageResult = withContext(Dispatchers.IO) {
        val cleanQuery = inlineQuery.trim()
        val cacheKey = if (offset == 0 && cleanQuery.isEmpty()) {
            "${filter.continent.orEmpty()}|${filter.country.orEmpty()}|${filter.city.orEmpty()}|${filter.exYuOnly}|${filter.worldOnly}|${filter.diasporaOnly}|${filter.recentlyAddedOnly}|${filter.sortOrder.name}|$limit"
        } else {
            null
        }
        if (cacheKey != null) {
            firstPageCache.get(cacheKey)?.let { return@withContext it }
        }

        // Fetch limit + 1 to know if more pages exist without an extra COUNT(*) query when not needed
        val fetched = dbHelper.getStations(
            filter = filter,
            limit = limit + 1,
            offset = offset,
            inlineQuery = cleanQuery,
        )
        val hasMore = fetched.size > limit
        val pageRows = if (hasMore) fetched.subList(0, limit).toList() else fetched
        val totalCount = if (!hasMore) {
            offset + pageRows.size
        } else {
            dbHelper.getStationCountForFilter(filter, cleanQuery)
        }
        val result = StationPageResult(
            stations = pageRows,
            totalCount = totalCount,
            hasMore = hasMore,
        )
        if (cacheKey != null) {
            firstPageCache.put(cacheKey, result)
        }
        result
    }

    override fun getStationsSliceSync(
        filter: BrowseFilter,
        limit: Int,
        offset: Int,
        inlineQuery: String,
    ): List<RadioStation> = dbHelper.getStations(
        filter = filter,
        limit = limit,
        offset = offset,
        inlineQuery = inlineQuery.trim(),
    )

    override suspend fun getStationCountForFilter(
        filter: BrowseFilter,
        inlineQuery: String,
    ): Int = withContext(Dispatchers.IO) {
        dbHelper.getStationCountForFilter(filter, inlineQuery.trim())
    }

    override suspend fun getStationByUuid(stationUuid: String): RadioStation? =
        withContext(Dispatchers.IO) {
            dbHelper.getStationByUuid(stationUuid)
        }

    override suspend fun getStationsByUuids(stationUuids: Collection<String>): Map<String, RadioStation> =
        withContext(Dispatchers.IO) {
            dbHelper.getStationsByUuids(stationUuids)
        }

    override suspend fun getAllStreamUrls(): Set<String> =
        withContext(Dispatchers.IO) {
            dbHelper.getAllStreamUrls()
        }

    override suspend fun getRandomStation(): RadioStation? = withContext(Dispatchers.IO) {
        dbHelper.getRandomStation()
    }

    override suspend fun searchStations(
        query: String,
        scope: SearchScope,
        limit: Int,
    ): List<RadioStation> = withContext(Dispatchers.IO) {
        dbHelper.searchStations(query, scope, limit)
    }

    override suspend fun refreshFromRadioBrowser(): Result<Int> = withContext(Dispatchers.IO) {
        // v4.6.2: Never call Radio Browser API; synchronize strictly from the unified JSON catalog shared with Windows
        runCatching {
            val unified = remoteUpdater.syncUnifiedJsonCatalogFromGitHub(dbHelper, forceApply = true).getOrThrow()
            runCatching {
                remoteUpdater.syncCuratedCatalogFromGitHub(dbHelper, forceApply = true)
            }
            invalidateCaches()
            if (unified.syncedStationsCount > 0) unified.syncedStationsCount else dbHelper.getStationCount()
        }
    }

    override suspend fun syncUnifiedCatalog(forceApply: Boolean): Result<UnifiedCatalogSyncOutcome> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outcome = remoteUpdater.syncUnifiedJsonCatalogFromGitHub(dbHelper, forceApply = forceApply).getOrThrow()
                if (outcome.appliedUpdate) {
                    runCatching { dbHelper.ensurePerformanceIndexes() }
                    invalidateCaches()
                }
                outcome
            }
        }

    override suspend fun updateCatalogFromGitHub(): Result<CatalogManifest> =
        withContext(Dispatchers.IO) {
            runCatching {
                // Prefer the unified JSON catalog (shared identically with Windows); fall back to full SQLite archive if needed
                val manifest = remoteUpdater.syncUnifiedJsonCatalogFromGitHub(dbHelper, forceApply = true)
                    .map { it.manifest }
                    .getOrElse {
                        remoteUpdater.updateCatalogFromGitHub(dbHelper).getOrThrow()
                    }
                dbHelper.resetCachedFlags()
                runCatching { dbHelper.ensurePerformanceIndexes() }
                runCatching { dbHelper.ensureFts5IndexBuilt() }
                runCatching { remoteUpdater.syncCuratedCatalogFromGitHub(dbHelper, forceApply = true) }
                invalidateCaches()
                manifest
            }
        }

    override suspend fun syncCentralCuratedCatalog(forceApply: Boolean): Result<CuratedCatalogSyncOutcome> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outcome = remoteUpdater.syncCuratedCatalogFromGitHub(dbHelper, forceApply = forceApply).getOrThrow()
                if (outcome.appliedUpdate && (outcome.upsertedCount > 0 || outcome.removedCount > 0)) {
                    invalidateCaches()
                }
                outcome
            }
        }

    override suspend fun applyLocalAdminPatch(upsertStation: RadioStation?, removeUuid: String?) =
        withContext(Dispatchers.IO) {
            var changed = false
            if (!removeUuid.isNullOrBlank()) {
                dbHelper.removeStationUuids(listOf(removeUuid.trim()))
                changed = true
            }
            if (upsertStation != null) {
                dbHelper.upsertStations(listOf(upsertStation))
                changed = true
            }
            if (changed) {
                invalidateCaches()
            }
        }
}
