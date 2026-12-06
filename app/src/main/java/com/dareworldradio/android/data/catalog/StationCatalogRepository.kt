package com.dareworldradio.android.data.catalog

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
 * Full catalog repository managing:
 * - Verified bundled compressed SQLite catalog (65,377+ stations, 7 continents, 234+ countries, 3,877+ cities)
 * - Background FTS5 indexing for millisecond full-text search
 * - Over-the-air SHA-256 verified catalog updates without app reinstall
 * - Live Radio Browser API supplement
 */
interface StationCatalogRepository {
    suspend fun ensureCatalogReady()
    suspend fun ensureFts5Ready(): Boolean
    suspend fun getCatalogStats(): CatalogStats
    suspend fun getContinents(): List<FacetItem>
    suspend fun getCountries(continent: String? = null, exYuOnly: Boolean = false, worldOnly: Boolean = false): List<FacetItem>
    suspend fun getCities(country: String): List<FacetItem>
    suspend fun getTopGenres(limit: Int = 40): List<FacetItem>
    suspend fun getCategories(): List<FacetItem>
    suspend fun getStations(filter: BrowseFilter = BrowseFilter(), limit: Int = 200): List<RadioStation>
    suspend fun getStationByUuid(stationUuid: String): RadioStation? = null
    suspend fun getAllStreamUrls(): Set<String> = emptySet()
    suspend fun getRandomStation(): RadioStation?
    suspend fun searchStations(query: String, scope: SearchScope = SearchScope.ALL, limit: Int = 150): List<RadioStation>
    suspend fun refreshFromRadioBrowser(): Result<Int>
    suspend fun updateCatalogFromGitHub(): Result<CatalogManifest>
    suspend fun syncCentralCuratedCatalog(forceApply: Boolean = false): Result<CuratedCatalogSyncOutcome> =
        Result.success(CuratedCatalogSyncOutcome(false, "", 0, 0))
}

class SqliteStationCatalogRepository(
    private val dbHelper: CatalogDatabaseHelper,
    private val installer: BundledCatalogInstaller,
    private val remoteUpdater: RemoteCatalogUpdater = RemoteCatalogUpdater(installer),
    private val apiClient: RadioBrowserApiClient = RadioBrowserApiClient(),
) : StationCatalogRepository {

    override suspend fun ensureCatalogReady() = withContext(Dispatchers.IO) {
        val installedBundled = installer.ensureBundledCatalogInstalled(dbHelper)
        if (!installedBundled && dbHelper.getStationCount() == 0) {
            dbHelper.upsertStations(StarterStationsSeed.stations)
        }
    }

    override suspend fun ensureFts5Ready(): Boolean = withContext(Dispatchers.IO) {
        dbHelper.ensureFts5IndexBuilt()
    }

    override suspend fun getCatalogStats(): CatalogStats = withContext(Dispatchers.IO) {
        dbHelper.getCatalogStats(installer.installedCatalogVersion())
    }

    override suspend fun getContinents(): List<FacetItem> = withContext(Dispatchers.IO) {
        dbHelper.getContinents()
    }

    override suspend fun getCountries(continent: String?, exYuOnly: Boolean, worldOnly: Boolean): List<FacetItem> =
        withContext(Dispatchers.IO) {
            dbHelper.getCountries(continent = continent, exYuOnly = exYuOnly, worldOnly = worldOnly)
        }

    override suspend fun getCities(country: String): List<FacetItem> = withContext(Dispatchers.IO) {
        dbHelper.getCities(country)
    }

    override suspend fun getTopGenres(limit: Int): List<FacetItem> = withContext(Dispatchers.IO) {
        dbHelper.getTopGenres(limit)
    }

    override suspend fun getCategories(): List<FacetItem> = withContext(Dispatchers.IO) {
        dbHelper.getCategories()
    }

    override suspend fun getStations(filter: BrowseFilter, limit: Int): List<RadioStation> =
        withContext(Dispatchers.IO) {
            dbHelper.getStations(filter, limit)
        }

    override suspend fun getStationByUuid(stationUuid: String): RadioStation? =
        withContext(Dispatchers.IO) {
            dbHelper.getStationByUuid(stationUuid)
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
        val topWorldResult = apiClient.fetchTopStations(limit = 500)
        val topStations = topWorldResult.getOrElse { err ->
            return@withContext Result.failure(err)
        }

        val fetched = ArrayList<RadioStation>(topStations.size + 600)
        fetched.addAll(topStations)

        val regionalCodes = listOf("RS", "BA", "HR", "ME", "SI", "MK")
        for (code in regionalCodes) {
            apiClient.fetchStationsByCountryCode(code, limit = 150).onSuccess { fetched.addAll(it) }
        }

        val deduplicated = fetched.distinctBy { it.stationUuid }
        dbHelper.upsertStations(deduplicated)
        // Always re-apply central curated overrides after Radio Browser refresh so fixed URLs take priority
        remoteUpdater.syncCuratedCatalogFromGitHub(dbHelper, forceApply = true)
        Result.success(deduplicated.size)
    }

    override suspend fun updateCatalogFromGitHub(): Result<CatalogManifest> =
        withContext(Dispatchers.IO) {
            remoteUpdater.updateCatalogFromGitHub(dbHelper).also { result ->
                if (result.isSuccess) {
                    dbHelper.ensureFts5IndexBuilt()
                    remoteUpdater.syncCuratedCatalogFromGitHub(dbHelper, forceApply = true)
                }
            }
        }

    override suspend fun syncCentralCuratedCatalog(forceApply: Boolean): Result<CuratedCatalogSyncOutcome> =
        withContext(Dispatchers.IO) {
            remoteUpdater.syncCuratedCatalogFromGitHub(dbHelper, forceApply = forceApply)
        }
}
