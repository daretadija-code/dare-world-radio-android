package com.dareworldradio.android.ui

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dareworldradio.android.alarm.AlarmRingingState
import com.dareworldradio.android.alarm.RadioAlarmConfig
import com.dareworldradio.android.alarm.RadioAlarmManager
import com.dareworldradio.android.alarm.RadioAlarmService
import com.dareworldradio.android.data.catalog.StationCatalogRepository
import com.dareworldradio.android.data.preferences.AppSettingsRepository
import com.dareworldradio.android.data.update.ApkVerificationResult
import com.dareworldradio.android.data.update.AppReleaseInfo
import com.dareworldradio.android.data.update.AppUpdateManager
import com.dareworldradio.android.data.update.AppUpdateUiState
import com.dareworldradio.android.data.update.ReleaseCheckOutcome
import com.dareworldradio.android.data.user.UserDataRepository
import com.dareworldradio.android.domain.catalog.XyuCountryOrganizer
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AppThemeMode
import com.dareworldradio.android.domain.model.BrowseFilter
import com.dareworldradio.android.domain.model.CatalogManifest
import com.dareworldradio.android.domain.model.CatalogScope
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecentStationEntry
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.SearchScope
import com.dareworldradio.android.domain.model.TextScaleOption
import com.dareworldradio.android.domain.sync.FavoritesImportPreview
import com.dareworldradio.android.domain.sync.FavoritesMergeResult
import com.dareworldradio.android.domain.sync.FavoritesUniversalImporter
import com.dareworldradio.android.player.RadioPlayerController
import com.dareworldradio.android.recording.RadioRecorderService
import com.dareworldradio.android.recording.RecordingTimerManager
import com.dareworldradio.android.recording.RecordingUiState
import com.dareworldradio.android.recording.ScheduledRecordingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppDestination {
    HOME,
    SEARCH,
    FAVORITES,
    RECENT,
    SETTINGS,
}

sealed interface CatalogFolderNode {
    data object Root : CatalogFolderNode
    data object ExYuFolder : CatalogFolderNode
    data object WorldContinents : CatalogFolderNode
    data class ContinentCountries(val continentKey: String) : CatalogFolderNode
    data class CountryFolder(
        val countryKey: String,
        val countryLabel: String,
        val fromExYu: Boolean = false,
        val fromContinent: String? = null,
    ) : CatalogFolderNode
    data class CityStations(
        val countryKey: String,
        val countryLabel: String,
        val cityKey: String,
        val cityLabel: String,
    ) : CatalogFolderNode
    data object DiasporaFolder : CatalogFolderNode
    data object AllStationsFolder : CatalogFolderNode
}

data class RadioScreenState(
    val currentDestination: AppDestination = AppDestination.HOME,
    val isCatalogLoading: Boolean = true,
    val isRefreshingCatalog: Boolean = false,
    val isUpdatingCatalogOta: Boolean = false,
    val catalogStats: CatalogStats = CatalogStats(),
    val browseFilter: BrowseFilter = BrowseFilter(),
    val folderStack: List<CatalogFolderNode> = listOf(CatalogFolderNode.Root),
    val exYuSearchQuery: String = "",
    val continents: List<FacetItem> = emptyList(),
    val countries: List<FacetItem> = emptyList(),
    val worldCountries: List<FacetItem> = emptyList(),
    val xyuCountries: List<FacetItem> = emptyList(),
    val cities: List<FacetItem> = emptyList(),
    val genres: List<FacetItem> = emptyList(),
    val categories: List<FacetItem> = emptyList(),
    val stations: List<RadioStation> = emptyList(),
    val selectedFavoriteCategoryId: String? = null,
    val searchQuery: String = "",
    val searchScope: SearchScope = SearchScope.ALL,
    val searchResults: List<RadioStation> = emptyList(),
    val focusSearchRequestCount: Int = 0,
    val scrollToTopTick: Long = 0L,
    val showNowPlayingDialog: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val showAddCustomStationDialog: Boolean = false,
    val showNewCategoryDialog: Boolean = false,
    val moveCategoryTargetStation: RadioStation? = null,
    val pendingRemoveFavorite: RadioStation? = null,
    val pendingFavoritesImport: FavoritesImportPreview? = null,
    val liveAnnouncement: String = "",
    val announcementId: Long = 0L,
) {
    val currentFolder: CatalogFolderNode
        get() = folderStack.lastOrNull() ?: CatalogFolderNode.Root

    val canNavigateFolderBack: Boolean
        get() = folderStack.size > 1
}

class RadioViewModel(
    private val catalogRepository: StationCatalogRepository,
    private val userDataRepository: UserDataRepository,
    private val settingsRepository: AppSettingsRepository,
    private val playerController: RadioPlayerController,
    private val appUpdateManager: AppUpdateManager,
    private val recordingTimerManager: RecordingTimerManager,
    private val radioAlarmManager: RadioAlarmManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RadioScreenState())
    val uiState: StateFlow<RadioScreenState> = _uiState.asStateFlow()

    val playbackState: StateFlow<PlaybackUiState> = playerController.playbackState
    val updateState: StateFlow<AppUpdateUiState> = appUpdateManager.state
    val favoriteCategories: StateFlow<List<FavoriteCategory>> = userDataRepository.categories
    val favorites: StateFlow<List<FavoriteStation>> = userDataRepository.favorites
    val favoriteUuids: StateFlow<Set<String>> = userDataRepository.favoriteUuids
    val customStations: StateFlow<List<RadioStation>> = userDataRepository.customStations
    val recentHistory: StateFlow<List<RecentStationEntry>> = userDataRepository.recentHistory

    val recordingState: StateFlow<RecordingUiState> = RadioRecorderService.state
    val scheduledRecordingConfig: StateFlow<ScheduledRecordingConfig> = recordingTimerManager.config
    val alarmConfig: StateFlow<RadioAlarmConfig> = radioAlarmManager.config
    val alarmRingingState: StateFlow<AlarmRingingState> = RadioAlarmService.ringingState

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings(),
    )

    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var exYuSearchJob: Job? = null
    private var lastAppliedScope: CatalogScope? = null

    init {
        playerController.connect()
        playerController.setOnStationStarted { station ->
            if (settings.value.saveListeningHistory) {
                viewModelScope.launch { userDataRepository.recordListening(station) }
            }
        }
        observeSettings()
        initializeData()
        appUpdateManager.initializePeriodicScheduleAndHydrate()
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settings.collect { currentSettings ->
                playerController.setAutoReconnect(currentSettings.autoReconnect)
                if (lastAppliedScope != null && lastAppliedScope != currentSettings.catalogScope) {
                    lastAppliedScope = currentSettings.catalogScope
                    resetCatalogToRootForScope(currentSettings.catalogScope)
                } else {
                    lastAppliedScope = currentSettings.catalogScope
                }
            }
        }
    }

    private fun initializeData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCatalogLoading = true) }
            try {
                // Load user favorites, custom stations, and history FIRST so they are immediately available
                userDataRepository.loadAll()
                catalogRepository.ensureCatalogReady()
                val initialScope = settings.value.catalogScope
                lastAppliedScope = initialScope
                val rootFilter = filterForFolder(CatalogFolderNode.Root, initialScope)
                _uiState.update { it.copy(browseFilter = rootFilter, folderStack = listOf(CatalogFolderNode.Root)) }
                reloadFullCatalogFacetsAndStations()
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                Log.e("RadioViewModel", "Catalog initialization failed", err)
            } finally {
                _uiState.update { it.copy(isCatalogLoading = false) }
            }
            launch {
                try {
                    catalogRepository.ensureFts5Ready()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // LIKE fallback remains active if FTS5 indexing fails on any OEM device.
                }
            }
            launch {
                try {
                    val outcome = catalogRepository.syncCentralCuratedCatalog(forceApply = false).getOrNull()
                    if (outcome != null && outcome.appliedUpdate &&
                        (outcome.upsertedCount > 0 || outcome.removedCount > 0)
                    ) {
                        reloadFullCatalogFacetsAndStations()
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Silent when offline or unchanged.
                }
            }
        }
    }

    private fun filterForFolder(folder: CatalogFolderNode, scope: CatalogScope): BrowseFilter = when (folder) {
        CatalogFolderNode.Root -> when (scope) {
            CatalogScope.ALL -> BrowseFilter()
            CatalogScope.DOMESTIC_ONLY -> BrowseFilter(exYuOnly = true)
            CatalogScope.WORLD_ONLY -> BrowseFilter(worldOnly = true)
        }
        CatalogFolderNode.ExYuFolder -> BrowseFilter(exYuOnly = true, xyuGroupExpanded = true)
        CatalogFolderNode.WorldContinents -> BrowseFilter(worldOnly = true)
        is CatalogFolderNode.ContinentCountries -> BrowseFilter(
            continent = folder.continentKey,
            worldOnly = scope == CatalogScope.WORLD_ONLY,
        )
        is CatalogFolderNode.CountryFolder -> BrowseFilter(
            country = folder.countryKey,
            continent = folder.fromContinent,
        )
        is CatalogFolderNode.CityStations -> BrowseFilter(
            country = folder.countryKey,
            city = folder.cityKey,
        )
        CatalogFolderNode.DiasporaFolder -> BrowseFilter(diasporaOnly = true)
        CatalogFolderNode.AllStationsFolder -> when (scope) {
            CatalogScope.ALL -> BrowseFilter()
            CatalogScope.DOMESTIC_ONLY -> BrowseFilter(exYuOnly = true)
            CatalogScope.WORLD_ONLY -> BrowseFilter(worldOnly = true)
        }
    }

    private fun resetCatalogToRootForScope(scope: CatalogScope) {
        val rootFilter = filterForFolder(CatalogFolderNode.Root, scope)
        _uiState.update {
            it.copy(
                folderStack = listOf(CatalogFolderNode.Root),
                exYuSearchQuery = "",
                browseFilter = rootFilter,
                scrollToTopTick = it.scrollToTopTick + 1,
            )
        }
        applyFilter(rootFilter)
    }

    fun openCatalogFolder(folder: CatalogFolderNode) {
        val scope = settings.value.catalogScope
        val filter = filterForFolder(folder, scope)
        _uiState.update { state ->
            val nextStack = if (folder == CatalogFolderNode.Root) {
                listOf(CatalogFolderNode.Root)
            } else {
                state.folderStack + folder
            }
            state.copy(
                folderStack = nextStack,
                exYuSearchQuery = if (folder is CatalogFolderNode.ExYuFolder) state.exYuSearchQuery else "",
                browseFilter = filter,
                scrollToTopTick = state.scrollToTopTick + 1,
            )
        }
        applyFilter(filter)
    }

    fun navigateCatalogBack(): Boolean {
        val stack = _uiState.value.folderStack
        if (stack.size <= 1) return false
        val nextStack = stack.dropLast(1)
        val target = nextStack.last()
        val filter = filterForFolder(target, settings.value.catalogScope)
        _uiState.update {
            it.copy(
                folderStack = nextStack,
                exYuSearchQuery = "",
                browseFilter = filter,
                scrollToTopTick = it.scrollToTopTick + 1,
            )
        }
        applyFilter(filter)
        return true
    }

    fun onExYuSearchQueryChanged(query: String) {
        _uiState.update { it.copy(exYuSearchQuery = query) }
        exYuSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            applyFilter(filterForFolder(CatalogFolderNode.ExYuFolder, settings.value.catalogScope))
            return
        }
        exYuSearchJob = viewModelScope.launch {
            delay(150)
            val allHits = catalogRepository.searchStations(query = trimmed, scope = SearchScope.ALL, limit = 200)
            val exYuCodes = setOf("RS", "HR", "BA", "ME", "SI", "MK")
            val exYuHits = allHits.filter { station ->
                station.countryCode.uppercase() in exYuCodes ||
                    station.country.lowercase().let { c ->
                        c.contains("serbia") || c.contains("srbija") ||
                            c.contains("croatia") || c.contains("hrvatska") ||
                            c.contains("bosnia") || c.contains("bosna") ||
                            c.contains("montenegro") || c.contains("crna gora") ||
                            c.contains("slovenia") || c.contains("slovenija") ||
                            c.contains("macedonia") || c.contains("makedonija")
                    }
            }
            playerController.setStationQueue(exYuHits)
            _uiState.update { it.copy(stations = exYuHits) }
        }
    }

    fun requestScrollToTop(announcement: String? = null) {
        _uiState.update {
            it.copy(
                scrollToTopTick = it.scrollToTopTick + 1,
                liveAnnouncement = announcement ?: it.liveAnnouncement,
                announcementId = if (announcement != null) it.announcementId + 1 else it.announcementId,
            )
        }
    }

    private fun organizeCountriesForUi(
        rawCountries: List<FacetItem>,
        filter: BrowseFilter,
    ): Pair<List<FacetItem>, List<FacetItem>> {
        if (!filter.continent.isNullOrBlank()) {
            return rawCountries.sortedBy { it.label.lowercase() } to emptyList()
        }
        val primary = XyuCountryOrganizer.buildPrimaryCountriesMenu(rawCountries)
        val xyuSub = XyuCountryOrganizer.buildXyuSubCountries(rawCountries)
        return primary to xyuSub
    }

    private suspend fun reloadFullCatalogFacetsAndStations() {
        val filter = _uiState.value.browseFilter
        val stats = catalogRepository.getCatalogStats()
        val continents = catalogRepository.getContinents()
        val rawCountries = catalogRepository.getCountries(
            continent = filter.continent,
            exYuOnly = false,
            worldOnly = false,
        )
        val worldCountries = catalogRepository.getCountries(
            continent = filter.continent,
            exYuOnly = false,
            worldOnly = true,
        )
        val (countries, xyuCountries) = organizeCountriesForUi(rawCountries, filter)
        val cities = if (!filter.country.isNullOrBlank()) {
            catalogRepository.getCities(filter.country)
        } else {
            emptyList()
        }
        val genres = catalogRepository.getTopGenres(limit = 35)
        val categories = catalogRepository.getCategories()
        val stations = catalogRepository.getStations(filter = filter, limit = 200)
        playerController.setStationQueue(stations)
        _uiState.update {
            it.copy(
                catalogStats = stats,
                continents = continents,
                countries = countries,
                worldCountries = worldCountries,
                xyuCountries = xyuCountries,
                cities = cities,
                genres = genres,
                categories = categories,
                stations = stations,
            )
        }
    }

    private fun applyFilter(newFilter: BrowseFilter) {
        _uiState.update { it.copy(browseFilter = newFilter) }
        browseJob?.cancel()
        browseJob = viewModelScope.launch {
            val rawCountries = catalogRepository.getCountries(
                continent = newFilter.continent,
                exYuOnly = false,
                worldOnly = false,
            )
            val worldCountries = catalogRepository.getCountries(
                continent = newFilter.continent,
                exYuOnly = false,
                worldOnly = newFilter.worldOnly,
            )
            val (countries, xyuCountries) = organizeCountriesForUi(rawCountries, newFilter)
            val cities = if (!newFilter.country.isNullOrBlank()) {
                catalogRepository.getCities(newFilter.country)
            } else {
                emptyList()
            }
            val stations = catalogRepository.getStations(filter = newFilter, limit = 200)
            playerController.setStationQueue(stations)
            _uiState.update {
                it.copy(
                    countries = countries,
                    worldCountries = worldCountries,
                    xyuCountries = if (xyuCountries.isNotEmpty()) xyuCountries else it.xyuCountries,
                    cities = cities,
                    stations = stations,
                )
            }
        }
    }

    fun selectDestination(
        destination: AppDestination,
        requestSearchFocus: Boolean = false,
        reTapScrollAnnouncement: String? = null,
    ) {
        val isRetap = _uiState.value.currentDestination == destination
        if (isRetap && destination == AppDestination.HOME) {
            // Re-tapping active Home tab returns to top of catalog cleanly without switching tabs
            requestScrollToTop(reTapScrollAnnouncement)
            return
        }
        if (isRetap) {
            requestScrollToTop(reTapScrollAnnouncement)
            return
        }
        _uiState.update { current ->
            current.copy(
                currentDestination = destination,
                focusSearchRequestCount = if (destination == AppDestination.SEARCH && requestSearchFocus) {
                    current.focusSearchRequestCount + 1
                } else {
                    current.focusSearchRequestCount
                },
            )
        }
    }

    fun toggleExYuFilter() {
        val currentFolder = _uiState.value.currentFolder
        if (currentFolder is CatalogFolderNode.ExYuFolder) {
            resetCatalogToRootForScope(settings.value.catalogScope)
        } else {
            openCatalogFolder(CatalogFolderNode.ExYuFolder)
        }
    }

    fun toggleDiasporaFilter() {
        val currentFolder = _uiState.value.currentFolder
        if (currentFolder is CatalogFolderNode.DiasporaFolder) {
            resetCatalogToRootForScope(settings.value.catalogScope)
        } else {
            openCatalogFolder(CatalogFolderNode.DiasporaFolder)
        }
    }

    fun resetBrowseFilters() {
        resetCatalogToRootForScope(settings.value.catalogScope)
    }

    fun refreshCatalogOnline(onResult: (Result<Int>) -> Unit) {
        if (_uiState.value.isRefreshingCatalog) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingCatalog = true) }
            val result = catalogRepository.refreshFromRadioBrowser()
            if (result.isSuccess) {
                reloadFullCatalogFacetsAndStations()
                if (_uiState.value.searchQuery.isNotBlank()) {
                    executeSearch(_uiState.value.searchQuery, _uiState.value.searchScope)
                }
            }
            _uiState.update { it.copy(isRefreshingCatalog = false) }
            onResult(result)
        }
    }

    fun updateCatalogOta(onResult: (Result<CatalogManifest>) -> Unit) {
        if (_uiState.value.isUpdatingCatalogOta) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingCatalogOta = true) }
            val result = catalogRepository.updateCatalogFromGitHub()
            if (result.isSuccess) {
                reloadFullCatalogFacetsAndStations()
            }
            _uiState.update { it.copy(isUpdatingCatalogOta = false) }
            onResult(result)
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        executeSearch(query, _uiState.value.searchScope)
    }

    fun onSearchScopeChanged(scope: SearchScope) {
        _uiState.update { it.copy(searchScope = scope) }
        if (_uiState.value.searchQuery.isNotBlank()) {
            executeSearch(_uiState.value.searchQuery, scope)
        }
    }

    private fun executeSearch(query: String, scope: SearchScope) {
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(150)
            val results = catalogRepository.searchStations(query = query, scope = scope, limit = 150)
            _uiState.update { it.copy(searchResults = results) }
        }
    }

    fun onStationActivated(station: RadioStation, queueContext: List<RadioStation>? = null) {
        val current = playbackState.value
        if (current.currentStation?.stationUuid == station.stationUuid && current.isActive) {
            playerController.stop()
        } else {
            playStationAndRecordHistory(station, queueContext)
        }
    }

    fun playRandomStation() {
        viewModelScope.launch {
            val random = catalogRepository.getRandomStation() ?: return@launch
            playStationAndRecordHistory(random, _uiState.value.stations)
        }
    }

    fun playNextStation() {
        val next = playerController.playNextStation()
        if (next != null && settings.value.saveListeningHistory) {
            viewModelScope.launch { userDataRepository.recordListening(next) }
        }
    }

    fun playPreviousStation() {
        val prev = playerController.playPreviousStation()
        if (prev != null && settings.value.saveListeningHistory) {
            viewModelScope.launch { userDataRepository.recordListening(prev) }
        }
    }

    private fun playStationAndRecordHistory(
        station: RadioStation,
        queueContext: List<RadioStation>?,
    ) {
        if (!station.isCustom) {
            viewModelScope.launch {
                val refreshed = runCatching { catalogRepository.getStationByUuid(station.stationUuid) }
                    .getOrNull()
                val effective = if (refreshed != null && refreshed.effectiveStreamUrl.isNotBlank()) {
                    refreshed
                } else {
                    station
                }
                playerController.playStation(effective, queueContext)
                if (settings.value.saveListeningHistory) {
                    userDataRepository.recordListening(effective)
                }
            }
            return
        }
        playerController.playStation(station, queueContext)
        if (settings.value.saveListeningHistory) {
            viewModelScope.launch {
                userDataRepository.recordListening(station)
            }
        }
    }

    fun togglePlayStop() {
        playerController.togglePlayStop()
    }

    fun stopPlayback() {
        playerController.stop()
    }

    fun isStationFavorite(station: RadioStation): Boolean =
        userDataRepository.isStationFavorite(station)

    /**
     * Adds a station immediately to favorites (default category if outside Favorites tab),
     * or requests explicit confirmation before removing an existing favorite.
     */
    fun onFavoriteActionRequested(station: RadioStation, onAdded: () -> Unit) {
        if (userDataRepository.isStationFavorite(station)) {
            _uiState.update { it.copy(pendingRemoveFavorite = station) }
            return
        }
        viewModelScope.launch {
            val targetCategory = if (_uiState.value.currentDestination == AppDestination.FAVORITES) {
                _uiState.value.selectedFavoriteCategoryId ?: FavoriteStation.DEFAULT_CATEGORY_ID
            } else {
                FavoriteStation.DEFAULT_CATEGORY_ID
            }
            val nowFav = userDataRepository.toggleFavorite(station, targetCategory)
            if (nowFav) {
                onAdded()
            }
        }
    }

    fun dismissRemoveFavoriteDialog() {
        _uiState.update { it.copy(pendingRemoveFavorite = null) }
    }

    fun confirmRemoveFavorite(announcement: String) {
        val target = _uiState.value.pendingRemoveFavorite ?: return
        _uiState.update { it.copy(pendingRemoveFavorite = null) }
        viewModelScope.launch {
            userDataRepository.removeFavoriteConfirmed(target)
            postAnnouncement(announcement)
        }
    }

    fun selectFavoriteCategoryFilter(categoryId: String?) {
        _uiState.update { it.copy(selectedFavoriteCategoryId = categoryId) }
    }

    fun openNewCategoryDialog() {
        _uiState.update { it.copy(showNewCategoryDialog = true) }
    }

    fun dismissNewCategoryDialog() {
        _uiState.update { it.copy(showNewCategoryDialog = false) }
    }

    fun createFavoriteCategory(name: String, onCreated: (FavoriteCategory) -> Unit) {
        viewModelScope.launch {
            val created = userDataRepository.createFavoriteCategory(name)
            _uiState.update { it.copy(showNewCategoryDialog = false) }
            if (created != null) onCreated(created)
        }
    }

    fun deleteFavoriteCategory(category: FavoriteCategory, announcement: String) {
        viewModelScope.launch {
            userDataRepository.deleteFavoriteCategory(category.id)
            _uiState.update {
                it.copy(
                    selectedFavoriteCategoryId = if (it.selectedFavoriteCategoryId == category.id) null else it.selectedFavoriteCategoryId,
                    liveAnnouncement = announcement,
                    announcementId = it.announcementId + 1,
                )
            }
        }
    }

    fun openMoveCategoryDialog(station: RadioStation) {
        _uiState.update { it.copy(moveCategoryTargetStation = station) }
    }

    fun dismissMoveCategoryDialog() {
        _uiState.update { it.copy(moveCategoryTargetStation = null) }
    }

    fun moveFavoriteToCategory(station: RadioStation, category: FavoriteCategory, announcement: String) {
        viewModelScope.launch {
            userDataRepository.moveFavoriteToCategory(station.stationUuid, category.id)
            _uiState.update {
                it.copy(
                    moveCategoryTargetStation = null,
                    liveAnnouncement = announcement,
                    announcementId = it.announcementId + 1,
                )
            }
        }
    }

    fun openAddCustomStationDialog() {
        _uiState.update { it.copy(showAddCustomStationDialog = true) }
    }

    fun dismissAddCustomStationDialog() {
        _uiState.update { it.copy(showAddCustomStationDialog = false) }
    }

    fun addCustomStation(
        name: String,
        streamUrl: String,
        country: String,
        city: String,
        genre: String,
        onResult: (Result<RadioStation>) -> Unit,
    ) {
        viewModelScope.launch {
            val result = userDataRepository.addCustomStation(
                name = name,
                streamUrl = streamUrl,
                country = country,
                city = city,
                genre = genre,
            )
            if (result.isSuccess) {
                _uiState.update { it.copy(showAddCustomStationDialog = false) }
            }
            onResult(result)
        }
    }

    fun deleteCustomStation(station: RadioStation, announcement: String) {
        viewModelScope.launch {
            userDataRepository.deleteCustomStation(station.stationUuid)
            postAnnouncement(announcement)
        }
    }

    fun importStationsFromSourceFile(
        content: String,
        fileName: String,
        onDone: (Result<UserDataRepository.StationImportSummary>) -> Unit,
    ) {
        viewModelScope.launch {
            val catalogUrls = runCatching { catalogRepository.getAllStreamUrls() }.getOrDefault(emptySet())
            val result = userDataRepository.importStationsFromSourceFile(
                content = content,
                fileName = fileName,
                existingCatalogUrls = catalogUrls,
            )
            onDone(result)
        }
    }

    fun openNowPlayingDialog() {
        if (playbackState.value.currentStation != null) {
            _uiState.update { it.copy(showNowPlayingDialog = true) }
        }
    }

    fun closeNowPlayingDialog() {
        _uiState.update { it.copy(showNowPlayingDialog = false) }
    }

    fun requestClearHistoryDialog() {
        _uiState.update { it.copy(showClearHistoryDialog = true) }
    }

    fun dismissClearHistoryDialog() {
        _uiState.update { it.copy(showClearHistoryDialog = false) }
    }

    fun confirmClearHistory(announcement: String) {
        viewModelScope.launch {
            userDataRepository.clearHistory()
            _uiState.update {
                it.copy(
                    showClearHistoryDialog = false,
                    liveAnnouncement = announcement,
                    announcementId = it.announcementId + 1,
                )
            }
        }
    }

    fun setLanguage(language: AppLanguage, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
            postAnnouncement(announcement)
        }
    }

    fun setCatalogScope(scope: CatalogScope, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setCatalogScope(scope)
            postAnnouncement(announcement)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setTextScale(scale: TextScaleOption) {
        viewModelScope.launch { settingsRepository.setTextScale(scale) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoReconnect(enabled) }
    }

    fun setAutoResumeAfterCall(enabled: Boolean, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setAutoResumeAfterCall(enabled)
            postAnnouncement(announcement)
        }
    }

    fun setSaveListeningHistory(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSaveListeningHistory(enabled) }
    }

    fun setTalkBackVerbose(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setTalkBackVerbose(enabled) }
    }

    fun setExitBehavior(behavior: AppExitBehavior, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setExitBehavior(behavior)
            postAnnouncement(announcement)
        }
    }

    fun setStopOnBluetoothDisconnect(enabled: Boolean, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setStopOnBluetoothDisconnect(enabled)
            postAnnouncement(announcement)
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setEqualizerEnabled(enabled) }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        viewModelScope.launch { settingsRepository.setEqualizerPreset(preset) }
    }

    fun setEqualizerBandDb(bandIndex: Int, valueDb: Int) {
        viewModelScope.launch {
            val base = if (settings.value.equalizerPreset == EqualizerPreset.CUSTOM) {
                settings.value.equalizerCustomBandsDb
            } else {
                settings.value.equalizerPreset.bandsDb
            }
            val updated = List(5) { idx ->
                if (idx == bandIndex) valueDb.coerceIn(-12, 12) else (base.getOrNull(idx) ?: 0)
            }
            settingsRepository.setEqualizerCustomBandsDb(updated)
        }
    }

    fun setAlcEnabled(enabled: Boolean, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setAlcEnabled(enabled)
            postAnnouncement(announcement)
        }
    }

    fun setRecordingMode(mode: RecordingMode) {
        viewModelScope.launch { settingsRepository.setRecordingMode(mode) }
    }

    fun setRecordingFolderUri(uri: String) {
        viewModelScope.launch { settingsRepository.setRecordingFolderUri(uri) }
    }

    fun startRecording(context: Context, station: RadioStation) {
        val currentSettings = settings.value
        RadioRecorderService.startRecording(
            context = context,
            stationUuid = station.stationUuid,
            stationName = station.name,
            streamUrl = station.effectiveStreamUrl,
            mode = currentSettings.recordingMode,
            folderUri = currentSettings.recordingFolderUri,
            durationMinutes = 0,
        )
    }

    fun stopRecording(context: Context) {
        RadioRecorderService.stopRecording(context)
    }

    fun scheduleRecordingTimer(
        station: RadioStation,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        announcement: String,
    ) {
        val currentSettings = settings.value
        recordingTimerManager.scheduleRecording(
            stationUuid = station.stationUuid,
            stationName = station.name,
            streamUrl = station.effectiveStreamUrl,
            startHour = startHour,
            startMinute = startMinute,
            durationMinutes = durationMinutes,
            mode = currentSettings.recordingMode,
            folderUri = currentSettings.recordingFolderUri,
        )
        postAnnouncement(announcement)
    }

    fun cancelRecordingTimer(announcement: String) {
        recordingTimerManager.cancelScheduledRecording()
        postAnnouncement(announcement)
    }

    fun setRadioAlarm(
        hour: Int,
        minute: Int,
        repeatDaily: Boolean,
        station: RadioStation,
        volumePercent: Int,
        gradualVolume: Boolean,
        announcement: String,
    ) {
        radioAlarmManager.setAlarm(
            hour = hour,
            minute = minute,
            repeatDaily = repeatDaily,
            stationUuid = station.stationUuid,
            stationName = station.name,
            streamUrl = station.effectiveStreamUrl,
            volumePercent = volumePercent,
            gradualVolume = gradualVolume,
        )
        postAnnouncement(announcement)
    }

    fun cancelRadioAlarm(announcement: String) {
        radioAlarmManager.cancelAlarm()
        postAnnouncement(announcement)
    }

    fun snoozeAlarm(context: Context) {
        RadioAlarmService.snooze(context)
    }

    fun dismissAlarm(context: Context) {
        RadioAlarmService.dismiss(context)
    }

    fun setOnBluetoothDisconnectStoppedAnnouncement(provider: () -> String) {
        playerController.setOnBluetoothDisconnectStopped {
            postAnnouncement(provider())
        }
    }

    fun exitApplicationCompletely() {
        playerController.stopAndShutdownService()
    }

    fun triggerStartupUpdateCheck(onUpdateAvailableAnnouncement: (AppReleaseInfo) -> String) {
        appUpdateManager.checkOnStartupIfEnabled { release ->
            postAnnouncement(onUpdateAvailableAnnouncement(release))
        }
    }

    fun setAutoUpdateCheckEnabled(enabled: Boolean, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setAutoUpdateCheckEnabled(enabled)
            appUpdateManager.updatePeriodicSchedule(enabled)
            postAnnouncement(announcement)
        }
    }

    fun checkAppUpdatesManually(onFinished: (Result<ReleaseCheckOutcome>) -> Unit) {
        appUpdateManager.checkManually(onFinished)
    }

    fun openAppUpdateDialog() {
        appUpdateManager.openUpdateDialog()
    }

    fun dismissAppUpdateDialog() {
        appUpdateManager.dismissUpdateDialog()
    }

    fun remindMeLaterForUpdate(announcement: String) {
        appUpdateManager.remindMeLater()
        postAnnouncement(announcement)
    }

    fun startOrResumeAppUpdateDownload(
        onStarted: () -> Unit,
        onMilestonePercent: (Int) -> Unit,
        onDownloadCompleted: () -> Unit,
        onVerifiedReady: () -> Unit,
        onVerificationFailed: (ApkVerificationResult.Invalid) -> Unit,
        onInstallPermissionRequired: () -> Unit,
        onInstallerLaunched: () -> Unit,
        onFailed: (String) -> Unit,
    ) {
        appUpdateManager.startOrResumeDownload(
            onStarted = onStarted,
            onMilestonePercent = onMilestonePercent,
            onDownloadCompleted = onDownloadCompleted,
            onVerifiedReady = onVerifiedReady,
            onVerificationFailed = onVerificationFailed,
            onInstallPermissionRequired = onInstallPermissionRequired,
            onInstallerLaunched = onInstallerLaunched,
            onFailed = onFailed,
        )
    }

    fun cancelAppUpdateDownload(announcement: String) {
        appUpdateManager.cancelDownload {
            postAnnouncement(announcement)
        }
    }

    fun retryInstallVerifiedApk(
        onInstallPermissionRequired: () -> Unit,
        onInstallerLaunched: () -> Unit,
        onFailed: (String) -> Unit,
    ) {
        appUpdateManager.retryInstallVerifiedApk(
            onInstallPermissionRequired = onInstallPermissionRequired,
            onInstallerLaunched = onInstallerLaunched,
            onFailed = onFailed,
        )
    }

    fun createUnknownSourcesSettingsIntent(): Intent =
        appUpdateManager.createUnknownSourcesSettingsIntent()

    fun openGooglePlayForUpdate(): Boolean =
        appUpdateManager.openGooglePlayStore()

    fun setSleepTimer(minutes: Int, announcement: String, finishedAnnouncement: String) {
        playerController.setOnSleepTimerFinished {
            postAnnouncement(finishedAnnouncement)
        }
        if (minutes <= 0) {
            playerController.cancelSleepTimer()
        } else {
            playerController.startSleepTimer(minutes)
        }
        postAnnouncement(announcement)
    }

    fun exportFavoritesJson(onReady: (Result<Pair<Int, String>>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val count = userDataRepository.favorites.value.size
                val json = userDataRepository.exportFavoritesJson()
                count to json
            }
            onReady(result)
        }
    }

    fun exportFavoritesCsv(onReady: (Result<Pair<Int, String>>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val count = userDataRepository.favorites.value.size
                val csv = userDataRepository.exportFavoritesCsv()
                count to csv
            }
            onReady(result)
        }
    }

    fun previewImportFavorites(
        content: String,
        fileName: String,
        onNoNewStations: (FavoritesImportPreview) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                userDataRepository.previewImportFavorites(content, fileName)
            }.onSuccess { preview ->
                if (preview.newFavorites.isEmpty()) {
                    onNoNewStations(preview)
                } else {
                    _uiState.update { it.copy(pendingFavoritesImport = preview) }
                }
            }.onFailure(onError)
        }
    }

    fun dismissImportFavoritesDialog() {
        _uiState.update { it.copy(pendingFavoritesImport = null) }
    }

    fun confirmImportFavorites(onDone: (Result<Int>) -> Unit) {
        val preview = _uiState.value.pendingFavoritesImport ?: return
        _uiState.update { it.copy(pendingFavoritesImport = null) }
        viewModelScope.launch {
            val result = runCatching { userDataRepository.commitImportFavorites(preview) }
            onDone(result)
        }
    }

    fun importFavoritesJson(json: String, onDone: (Result<FavoritesMergeResult>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching { userDataRepository.importFavoritesJson(json) }
            onDone(result)
        }
    }

    fun postAnnouncement(message: String) {
        _uiState.update {
            it.copy(
                liveAnnouncement = message,
                announcementId = it.announcementId + 1,
            )
        }
    }

    companion object {
        fun provideFactory(
            catalogRepository: StationCatalogRepository,
            userDataRepository: UserDataRepository,
            settingsRepository: AppSettingsRepository,
            playerController: RadioPlayerController,
            appUpdateManager: AppUpdateManager,
            recordingTimerManager: RecordingTimerManager,
            radioAlarmManager: RadioAlarmManager,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return RadioViewModel(
                    catalogRepository = catalogRepository,
                    userDataRepository = userDataRepository,
                    settingsRepository = settingsRepository,
                    playerController = playerController,
                    appUpdateManager = appUpdateManager,
                    recordingTimerManager = recordingTimerManager,
                    radioAlarmManager = radioAlarmManager,
                ) as T
            }
        }
    }
}
