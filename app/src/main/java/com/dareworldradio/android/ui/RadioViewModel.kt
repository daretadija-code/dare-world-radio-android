package com.dareworldradio.android.ui

import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecentStationEntry
import com.dareworldradio.android.domain.model.SearchScope
import com.dareworldradio.android.domain.model.TextScaleOption
import com.dareworldradio.android.domain.sync.FavoritesMergeResult
import com.dareworldradio.android.player.RadioPlayerController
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

data class RadioScreenState(
    val currentDestination: AppDestination = AppDestination.HOME,
    val isCatalogLoading: Boolean = true,
    val isRefreshingCatalog: Boolean = false,
    val isUpdatingCatalogOta: Boolean = false,
    val catalogStats: CatalogStats = CatalogStats(),
    val browseFilter: BrowseFilter = BrowseFilter(),
    val continents: List<FacetItem> = emptyList(),
    val countries: List<FacetItem> = emptyList(),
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
    val showNowPlayingDialog: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val showAddCustomStationDialog: Boolean = false,
    val showNewCategoryDialog: Boolean = false,
    val moveCategoryTargetStation: RadioStation? = null,
    val liveAnnouncement: String = "",
    val announcementId: Long = 0L,
)

class RadioViewModel(
    private val catalogRepository: StationCatalogRepository,
    private val userDataRepository: UserDataRepository,
    private val settingsRepository: AppSettingsRepository,
    private val playerController: RadioPlayerController,
    private val appUpdateManager: AppUpdateManager,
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

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings(),
    )

    private var searchJob: Job? = null
    private var browseJob: Job? = null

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
            }
        }
    }

    private fun initializeData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCatalogLoading = true) }
            try {
                catalogRepository.ensureCatalogReady()
                userDataRepository.loadAll()
                reloadFullCatalogFacetsAndStations()
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                Log.e("RadioViewModel", "Catalog initialization failed", err)
            } finally {
                _uiState.update { it.copy(isCatalogLoading = false) }
            }
            // Build SQLite FTS5 index asynchronously in background for instant 62k+ search
            launch {
                try {
                    catalogRepository.ensureFts5Ready()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // LIKE fallback remains active if FTS5 indexing fails on any OEM device.
                }
            }
            // Non-blocking check for central GitHub curated catalog updates (shared with Windows)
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
                    xyuCountries = xyuCountries,
                    cities = cities,
                    stations = stations,
                )
            }
        }
    }

    fun selectDestination(destination: AppDestination, requestSearchFocus: Boolean = false) {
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
        val current = _uiState.value.browseFilter
        val nextExYu = !current.exYuOnly
        applyFilter(
            current.copy(
                exYuOnly = nextExYu,
                xyuGroupExpanded = nextExYu,
                diasporaOnly = if (nextExYu) false else current.diasporaOnly,
                continent = if (nextExYu) null else current.continent,
                country = null,
                city = null,
            )
        )
    }

    fun toggleDiasporaFilter() {
        val current = _uiState.value.browseFilter
        val nextDiaspora = !current.diasporaOnly
        applyFilter(
            current.copy(
                diasporaOnly = nextDiaspora,
                exYuOnly = if (nextDiaspora) false else current.exYuOnly,
                xyuGroupExpanded = if (nextDiaspora) false else current.xyuGroupExpanded,
                country = if (nextDiaspora) null else current.country,
                city = null,
            )
        )
    }

    fun toggleRecentlyAddedFilter() {
        val current = _uiState.value.browseFilter
        applyFilter(current.copy(recentlyAddedOnly = !current.recentlyAddedOnly))
    }

    fun selectContinent(continent: String?) {
        val current = _uiState.value.browseFilter
        val next = if (current.continent == continent) null else continent
        applyFilter(
            current.copy(
                continent = next,
                country = null,
                city = null,
                exYuOnly = false,
                xyuGroupExpanded = false,
            )
        )
    }

    fun selectCountry(country: String?) {
        val current = _uiState.value.browseFilter
        if (XyuCountryOrganizer.isXyuGroup(country)) {
            val nextExpanded = !current.xyuGroupExpanded
            applyFilter(
                current.copy(
                    xyuGroupExpanded = nextExpanded,
                    exYuOnly = nextExpanded,
                    diasporaOnly = false,
                    continent = null,
                    country = null,
                    city = null,
                )
            )
            return
        }
        val next = if (current.country == country) null else country
        val isFromXyu = next != null && _uiState.value.xyuCountries.any { it.key == next }
        applyFilter(
            current.copy(
                country = next,
                city = null,
                xyuGroupExpanded = if (isFromXyu) true else current.xyuGroupExpanded && next == null,
                exYuOnly = if (isFromXyu) false else current.exYuOnly && next == null,
            )
        )
    }

    fun selectCity(city: String?) {
        val current = _uiState.value.browseFilter
        val next = if (current.city == city) null else city
        applyFilter(current.copy(city = next))
    }

    fun selectGenre(genre: String?) {
        val current = _uiState.value.browseFilter
        val next = if (current.genre == genre) null else genre
        applyFilter(current.copy(genre = next))
    }

    fun selectCategory(category: String?) {
        val current = _uiState.value.browseFilter
        val next = if (current.category == category) null else category
        applyFilter(current.copy(category = next))
    }

    fun resetBrowseFilters() {
        applyFilter(BrowseFilter())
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

    fun toggleFavorite(station: RadioStation, onToggled: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val targetCategory = _uiState.value.selectedFavoriteCategoryId
                ?: FavoriteStation.DEFAULT_CATEGORY_ID
            val nowFav = userDataRepository.toggleFavorite(station, targetCategory)
            onToggled(nowFav)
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

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setTextScale(scale: TextScaleOption) {
        viewModelScope.launch { settingsRepository.setTextScale(scale) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoReconnect(enabled) }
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
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return RadioViewModel(
                    catalogRepository = catalogRepository,
                    userDataRepository = userDataRepository,
                    settingsRepository = settingsRepository,
                    playerController = playerController,
                    appUpdateManager = appUpdateManager,
                ) as T
            }
        }
    }
}
