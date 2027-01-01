// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui

import com.dareworldradio.android.ui.localization.effectiveTag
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
import com.dareworldradio.android.data.catalog.CuratedCatalogSyncOutcome
import com.dareworldradio.android.data.catalog.StationCatalogRepository
import com.dareworldradio.android.data.preferences.AppSettingsRepository
import com.dareworldradio.android.data.remote.GitHubStationSubmission
import com.dareworldradio.android.data.remote.GitHubSubmissionClient
import com.dareworldradio.android.data.remote.StreamProbeResult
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
import com.dareworldradio.android.domain.model.AudioOutputMode
import com.dareworldradio.android.domain.model.BrowseFilter
import com.dareworldradio.android.domain.model.CatalogManifest
import com.dareworldradio.android.domain.model.CatalogScope
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.CustomEqualizerProfile
import com.dareworldradio.android.domain.model.DeletedFavoriteEntry
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteSortMode
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.search.TextNormalizer
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecentStationEntry
import com.dareworldradio.android.domain.model.RecordingFormat
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.RecordingQuality
import com.dareworldradio.android.domain.model.SearchScope
import com.dareworldradio.android.domain.model.StationSortOrder
import com.dareworldradio.android.domain.model.TextScaleOption
import java.time.Instant
import com.dareworldradio.android.domain.sync.FavoritesImportPreview
import com.dareworldradio.android.domain.sync.FavoritesMergeResult
import com.dareworldradio.android.player.RadioPlayerController
import com.dareworldradio.android.recording.RadioRecorderService
import com.dareworldradio.android.recording.RecordingPlaybackController
import com.dareworldradio.android.recording.RecordingPlaybackState
import com.dareworldradio.android.recording.RecordingTimerManager
import com.dareworldradio.android.recording.RecordingUiState
import com.dareworldradio.android.recording.SavedRecordingItem
import com.dareworldradio.android.recording.SavedRecordingsRepository
import com.dareworldradio.android.recording.ScheduledRecordingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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

enum class CountryViewMode {
    STATIONS,
    CITIES,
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
    val countryViewMode: CountryViewMode = CountryViewMode.STATIONS,
    val folderFilterQuery: String = "",
    val continents: List<FacetItem> = emptyList(),
    val worldCountries: List<FacetItem> = emptyList(),
    val xyuCountries: List<FacetItem> = emptyList(),
    val cities: List<FacetItem> = emptyList(),
    val stations: List<RadioStation> = emptyList(),
    val totalStationsInView: Int = 0,
    val hasMoreStations: Boolean = false,
    val isLoadingMoreStations: Boolean = false,
    val selectedFavoriteCategoryId: String? = null,
    val searchQuery: String = "",
    val searchScope: SearchScope = SearchScope.ALL,
    val searchResults: List<RadioStation> = emptyList(),
    val focusSearchRequestCount: Int = 0,
    val scrollToTopTick: Long = 0L,
    val showNowPlayingDialog: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val showClearAllFavoritesDialog: Boolean = false,
    val showBulkRemoveFavoritesDialog: Boolean = false,
    val checkedStations: Map<String, RadioStation> = emptyMap(),
    val pendingSettingsCategory: String? = null,
    val pendingWhatsNewExpandAll: Boolean = false,
    val showAddCustomStationDialog: Boolean = false,
    val showSubmitStationDialog: Boolean = false,
    val showDeletedFavoritesHistory: Boolean = false,
    val showNewCategoryDialog: Boolean = false,
    val showCloudSyncDialog: Boolean = false,
    val moveCategoryTargetStation: RadioStation? = null,
    val pendingRemoveFavorite: RadioStation? = null,
    val pendingFavoritesImport: FavoritesImportPreview? = null,
    val pendingStationFileImport: UserDataRepository.StationFileImportPreview? = null,
    val stationSubmissions: List<GitHubStationSubmission> = emptyList(),
    val isLoadingSubmissions: Boolean = false,
    val submissionsError: String? = null,
    val isAdminAuthenticated: Boolean = false,
    val adminLoginName: String = "",
    val pendingAdminDeleteStation: RadioStation? = null,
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
    private val savedRecordingsRepository: SavedRecordingsRepository? = null,
    private val recordingPlaybackController: RecordingPlaybackController? = null,
    private val favoritesCloudSyncClient: com.dareworldradio.android.data.sync.FavoritesCloudSyncClient? = null,
) : ViewModel() {

    private val _cloudSyncState = MutableStateFlow(
        com.dareworldradio.android.ui.components.CloudSyncUiState(
            session = favoritesCloudSyncClient?.currentSession(),
            savedCustomServerUrl = favoritesCloudSyncClient?.savedCustomServerUrl().orEmpty(),
        )
    )
    val cloudSyncState: StateFlow<com.dareworldradio.android.ui.components.CloudSyncUiState> = _cloudSyncState.asStateFlow()
    private var autoCloudSyncJob: Job? = null

    private val _uiState = MutableStateFlow(RadioScreenState())
    val uiState: StateFlow<RadioScreenState> = _uiState.asStateFlow()

    val playbackState: StateFlow<PlaybackUiState> = playerController.playbackState
    val updateState: StateFlow<AppUpdateUiState> = appUpdateManager.state
    val favoriteCategories: StateFlow<List<FavoriteCategory>> = userDataRepository.categories
    val favorites: StateFlow<List<FavoriteStation>> = userDataRepository.favorites
    val favoriteUuids: StateFlow<Set<String>> = userDataRepository.favoriteUuids
    val customStations: StateFlow<List<RadioStation>> = userDataRepository.customStations
    val recentHistory: StateFlow<List<RecentStationEntry>> = userDataRepository.recentHistory
    val deletedFavorites: StateFlow<List<DeletedFavoriteEntry>> = userDataRepository.deletedFavorites

    val recordingState: StateFlow<RecordingUiState> = RadioRecorderService.state
    val scheduledRecordingConfig: StateFlow<ScheduledRecordingConfig> = recordingTimerManager.config
    val scheduledRecordings: StateFlow<List<ScheduledRecordingConfig>> = recordingTimerManager.schedules
    val recordingPlaybackState: StateFlow<RecordingPlaybackState> =
        recordingPlaybackController?.state ?: MutableStateFlow(RecordingPlaybackState()).asStateFlow()

    private val _savedRecordings = MutableStateFlow<List<SavedRecordingItem>>(emptyList())
    val savedRecordings: StateFlow<List<SavedRecordingItem>> = _savedRecordings.asStateFlow()

    private val _isLoadingSavedRecordings = MutableStateFlow(false)
    val isLoadingSavedRecordings: StateFlow<Boolean> = _isLoadingSavedRecordings.asStateFlow()

    val alarmConfig: StateFlow<RadioAlarmConfig> = radioAlarmManager.config
    val alarmRingingState: StateFlow<AlarmRingingState> = RadioAlarmService.ringingState

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings(),
    )

    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var loadMoreJob: Job? = null
    private var inlineFilterJob: Job? = null
    private var lastAppliedScope: CatalogScope? = null
    private var lastAppliedLanguageTag: String? = null

    init {
        playerController.connect()
        playerController.setOnStationStarted { station ->
            if (settings.value.saveListeningHistory) {
                viewModelScope.launch { userDataRepository.recordListening(station) }
            }
        }
        playerController.setOnPlayerAnnouncement { announcement ->
            postAnnouncement(announcement)
        }
        playerController.setAllFavoritesProvider {
            TextNormalizer.sortFavorites(
                userDataRepository.favorites.value,
                settings.value.favoriteSortMode,
            ).map { it.toRadioStation() }
        }
        playerController.setCatalogFallbackProvider { referenceStation ->
            buildCatalogFallbackQueue(referenceStation)
        }
        observeSettings()
        observeFavoritesQueue()
        observeSavedRecordingsAutoRefresh()
        initializeData()
        appUpdateManager.initializePeriodicScheduleAndHydrate()
        if (favoritesCloudSyncClient?.isSignedIn() == true) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(1500)
                if (settings.value.autoSyncFavoritesOnStartup) {
                    syncFavoritesCloudNow(silent = true)
                }
            }
        }
    }

    private fun observeSavedRecordingsAutoRefresh() {
        if (savedRecordingsRepository == null) return
        viewModelScope.launch {
            combine(recordingState, settings) { rec, set ->
                rec.savedCountVersion to set.recordingFolderUri
            }.collect { (_, folderUri) ->
                val list = runCatching { savedRecordingsRepository.listRecordings(folderUri) }.getOrDefault(emptyList())
                _savedRecordings.value = list
            }
        }
    }

    private fun observeFavoritesQueue() {
        viewModelScope.launch {
            combine(userDataRepository.favorites, settings, _uiState) { favs, currentSettings, state ->
                val catId = state.selectedFavoriteCategoryId
                val filtered = if (catId == null) favs else favs.filter { it.categoryId == catId }
                TextNormalizer.sortFavorites(filtered, currentSettings.favoriteSortMode)
                    .map { it.toRadioStation() }
            }.collect { activeFavoritesQueue ->
                playerController.updateFavoritesQueue(activeFavoritesQueue)
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settings.collect { currentSettings ->
                playerController.setAutoReconnect(currentSettings.autoReconnect)
                playerController.setMaxReconnectAttempts(currentSettings.maxReconnectAttempts)
                playerController.setAutoSkipBrokenStation(currentSettings.autoSkipBrokenStation)
                playerController.setPlaybackBufferSeconds(currentSettings.playbackBufferSeconds)
                playerController.setStreamConnectTimeoutSeconds(currentSettings.streamConnectTimeoutSeconds)
                playerController.setShowSongMetadata(currentSettings.showSongMetadata)
                userDataRepository.setMaxHistoryLimit(currentSettings.maxHistoryItems)
                if (lastAppliedScope != null && lastAppliedScope != currentSettings.catalogScope) {
                    lastAppliedScope = currentSettings.catalogScope
                    resetCatalogToRootForScope(currentSettings.catalogScope)
                } else {
                    lastAppliedScope = currentSettings.catalogScope
                }
                val langTag = currentSettings.language.effectiveTag()
                if (lastAppliedLanguageTag != null && lastAppliedLanguageTag != langTag) {
                    refreshLocalizedCatalogLabels(langTag)
                } else {
                    lastAppliedLanguageTag = langTag
                }
            }
        }
    }

    /**
     * Rebuilds language-dependent catalog labels (Ex-YU country names). Called when the in-app
     * language changes and when the phone language changes while Automatic is active.
     */
    fun refreshLocalizedCatalogLabels(langTag: String) {
        if (lastAppliedLanguageTag == langTag) return
        if (lastAppliedLanguageTag == null) {
            // First observation: initial catalog load already uses this language.
            lastAppliedLanguageTag = langTag
            return
        }
        lastAppliedLanguageTag = langTag
        viewModelScope.launch {
            runCatching {
                val rawExYu = catalogRepository.getCountries(continent = null, exYuOnly = true, worldOnly = false)
                val xyuCountries = XyuCountryOrganizer.buildXyuSubCountries(rawExYu, langTag)
                _uiState.update { it.copy(xyuCountries = xyuCountries) }
            }
        }
    }

    private fun initializeData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCatalogLoading = true) }
            try {
                // 1. Load user favorites, custom stations, and history immediately
                userDataRepository.loadAll()
                // 1a. Apply user's persisted startup screen (Personalization Category 23)
                val initialStartup = runCatching { settingsRepository.settingsFlow.first().startupScreen }.getOrDefault("HOME")
                val initialDest = AppDestination.entries.firstOrNull { it.name.equals(initialStartup, ignoreCase = true) }
                    ?: AppDestination.HOME
                if (initialDest != AppDestination.HOME && initialDest != AppDestination.SETTINGS) {
                    _uiState.update { it.copy(currentDestination = initialDest) }
                }
                // 1b. Auto-play last listened station if user enabled that option
                tryAutoPlayLastStationOnStartup()
                // 2. Ensure bundled catalog DB is extracted (0 ms when already installed)
                catalogRepository.ensureCatalogReady()
                // 2b. Reconcile locally saved favorites against central catalog by stable station_uuid
                runCatching {
                    userDataRepository.reconcileFavoritesWithCatalog { uuids ->
                        catalogRepository.getStationsByUuids(uuids)
                    }
                }
                val initialScope = settings.value.catalogScope
                lastAppliedScope = initialScope
                val rootFilter = filterForFolder(CatalogFolderNode.Root, initialScope)
                _uiState.update {
                    it.copy(
                        browseFilter = rootFilter,
                        folderStack = listOf(CatalogFolderNode.Root),
                    )
                }
                // 3. Fast first-paint load: manifest stats + Ex-YU countries + continents + first 50 stations
                loadMinimalStartupCatalog(rootFilter)
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                Log.e("RadioViewModel", "Catalog initialization failed", err)
            } finally {
                _uiState.update { it.copy(isCatalogLoading = false) }
            }

            // 4. Deferred background maintenance (zero contention with first paint or initial user taps)
            launch {
                try {
                    catalogRepository.ensurePerformanceIndexes()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Best-effort index creation
                }
                delay(3_500L)
                try {
                    catalogRepository.ensureFts5Ready()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // LIKE fallback remains active
                }
                delay(1_500L)
                if (settings.value.autoCatalogUpdateEnabled) {
                    try {
                        var catalogChanged = false
                        val unifiedOutcome = catalogRepository.syncUnifiedCatalog(forceApply = false).getOrNull()
                        if (unifiedOutcome != null && unifiedOutcome.appliedUpdate) {
                            catalogChanged = true
                        }
                        val syncRes = catalogRepository.syncCentralCuratedCatalog(forceApply = catalogChanged)
                        val outcome = syncRes.getOrNull()
                        if (unifiedOutcome != null || outcome != null) {
                            settingsRepository.recordCatalogSyncUtc(Instant.now().toString())
                            if (catalogChanged || (outcome != null && outcome.appliedUpdate &&
                                (outcome.upsertedCount > 0 || outcome.removedCount > 0))
                            ) {
                                runCatching {
                                    userDataRepository.reconcileFavoritesWithCatalog { uuids ->
                                        catalogRepository.getStationsByUuids(uuids)
                                    }
                                }
                                reloadActiveFolder()
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        // Silent when offline or unchanged
                    }
                }
            }
        }
    }

    private suspend fun loadMinimalStartupCatalog(rootFilter: BrowseFilter) {
        val stats = catalogRepository.getCatalogStats()
        val allCountriesForBalkan = catalogRepository.getCountries(continent = null, exYuOnly = false, worldOnly = false)
        val xyuCountries = XyuCountryOrganizer.buildBalkanSubCountries(allCountriesForBalkan, settings.value.language.effectiveTag())
        val continents = catalogRepository.getContinents()
        val firstPage = catalogRepository.getStationsPage(
            filter = rootFilter,
            limit = INITIAL_PAGE_SIZE,
            offset = 0,
        )
        playerController.setPagedCatalogFallback(
            totalCount = firstPage.totalCount,
            seedStations = firstPage.stations,
        ) { offset, limit ->
            catalogRepository.getStationsSliceSync(
                filter = rootFilter,
                limit = limit,
                offset = offset,
                inlineQuery = "",
            )
        }
        _uiState.update {
            it.copy(
                catalogStats = stats,
                continents = continents,
                xyuCountries = xyuCountries,
                stations = firstPage.stations,
                totalStationsInView = firstPage.totalCount,
                hasMoreStations = firstPage.hasMore,
                isLoadingMoreStations = false,
            )
        }
    }

    private suspend fun reloadActiveFolder() {
        val state = _uiState.value
        val stats = catalogRepository.getCatalogStats()
        val allCountriesForBalkan = catalogRepository.getCountries(continent = null, exYuOnly = false, worldOnly = false)
        val xyuCountries = XyuCountryOrganizer.buildBalkanSubCountries(allCountriesForBalkan, settings.value.language.effectiveTag())
        val continents = catalogRepository.getContinents()
        _uiState.update {
            it.copy(
                catalogStats = stats,
                continents = continents,
                xyuCountries = xyuCountries,
            )
        }
        loadFolderData(state.currentFolder, state.browseFilter, state.folderFilterQuery)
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
                countryViewMode = CountryViewMode.STATIONS,
                folderFilterQuery = "",
                browseFilter = rootFilter,
                scrollToTopTick = it.scrollToTopTick + 1,
            )
        }
        launchFolderLoad(CatalogFolderNode.Root, rootFilter, "")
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
                countryViewMode = CountryViewMode.STATIONS,
                folderFilterQuery = "",
                browseFilter = filter,
                scrollToTopTick = state.scrollToTopTick + 1,
            )
        }
        launchFolderLoad(folder, filter, "")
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
                countryViewMode = CountryViewMode.STATIONS,
                folderFilterQuery = "",
                browseFilter = filter,
                scrollToTopTick = it.scrollToTopTick + 1,
            )
        }
        launchFolderLoad(target, filter, "")
        return true
    }

    fun selectCountryViewMode(mode: CountryViewMode) {
        _uiState.update {
            if (it.countryViewMode == mode) it else it.copy(
                countryViewMode = mode,
                scrollToTopTick = it.scrollToTopTick + 1,
            )
        }
    }

    fun onFolderFilterQueryChanged(query: String) {
        _uiState.update { it.copy(folderFilterQuery = query) }
        inlineFilterJob?.cancel()
        val folder = _uiState.value.currentFolder
        val filter = _uiState.value.browseFilter
        if (folder is CatalogFolderNode.CountryFolder && _uiState.value.countryViewMode == CountryViewMode.CITIES) {
            // Cities list is already in memory and filtered instantaneously in UI
            return
        }
        inlineFilterJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(120)
            loadFolderData(folder, filter, query)
        }
    }

    private fun launchFolderLoad(folder: CatalogFolderNode, filter: BrowseFilter, query: String) {
        browseJob?.cancel()
        loadMoreJob?.cancel()
        browseJob = viewModelScope.launch {
            loadFolderData(folder, filter, query)
        }
    }

    private suspend fun loadFolderData(folder: CatalogFolderNode, filter: BrowseFilter, query: String) {
        // Load ONLY the facet needed for the current folder (hits LRU cache in < 1 ms on repeat visits!)
        val worldCountries: List<FacetItem> = when (folder) {
            is CatalogFolderNode.ContinentCountries -> catalogRepository.getCountries(
                continent = folder.continentKey,
                exYuOnly = false,
                worldOnly = filter.worldOnly,
            ).sortedBy { it.label.lowercase() }
            else -> emptyList()
        }
        val cities: List<FacetItem> = when (folder) {
            is CatalogFolderNode.CountryFolder -> catalogRepository.getCities(folder.countryKey)
            else -> emptyList()
        }
        val page = catalogRepository.getStationsPage(
            filter = filter,
            limit = INITIAL_PAGE_SIZE,
            offset = 0,
            inlineQuery = query,
        )
        playerController.setPagedCatalogFallback(
            totalCount = page.totalCount,
            seedStations = page.stations,
        ) { offset, limit ->
            catalogRepository.getStationsSliceSync(
                filter = filter,
                limit = limit,
                offset = offset,
                inlineQuery = query,
            )
        }
        _uiState.update { state ->
            state.copy(
                worldCountries = if (folder is CatalogFolderNode.ContinentCountries) worldCountries else state.worldCountries,
                cities = if (folder is CatalogFolderNode.CountryFolder) cities else emptyList(),
                stations = page.stations,
                totalStationsInView = page.totalCount,
                hasMoreStations = page.hasMore,
                isLoadingMoreStations = false,
            )
        }
    }

    /**
     * Appends the next page of stations incrementally as the user scrolls, keeping 500–2,000+
     * station lists just as fluid and low-RAM as a 20-station list on older phones.
     */
    fun loadMoreStations() {
        val current = _uiState.value
        if (current.isCatalogLoading || current.isLoadingMoreStations || !current.hasMoreStations) return
        if (current.stations.size >= MAX_LOADED_STATIONS) {
            _uiState.update { it.copy(hasMoreStations = false) }
            return
        }

        loadMoreJob?.cancel()
        _uiState.update { it.copy(isLoadingMoreStations = true) }
        val offset = current.stations.size
        val filter = current.browseFilter
        val query = current.folderFilterQuery

        loadMoreJob = viewModelScope.launch {
            try {
                val page = catalogRepository.getStationsPage(
                    filter = filter,
                    limit = NEXT_PAGE_SIZE,
                    offset = offset,
                    inlineQuery = query,
                )
                _uiState.update { state ->
                    // Guard against stale page if user switched folders mid-query
                    if (state.browseFilter != filter || state.folderFilterQuery != query) {
                        return@update state.copy(isLoadingMoreStations = false)
                    }
                    val existingUuids = HashSet<String>(state.stations.size + page.stations.size)
                    state.stations.forEach { existingUuids.add(it.stationUuid) }
                    val merged = ArrayList<RadioStation>(state.stations.size + page.stations.size)
                    merged.addAll(state.stations)
                    for (st in page.stations) {
                        if (existingUuids.add(st.stationUuid)) {
                            merged.add(st)
                        }
                    }
                    val stillHasMore = page.hasMore && merged.size < MAX_LOADED_STATIONS
                    val effectiveTotal = page.totalCount.coerceAtLeast(merged.size)
                    playerController.setPagedCatalogFallback(
                        totalCount = effectiveTotal,
                        seedStations = merged,
                    ) { sliceOffset, sliceLimit ->
                        catalogRepository.getStationsSliceSync(
                            filter = filter,
                            limit = sliceLimit,
                            offset = sliceOffset,
                            inlineQuery = query,
                        )
                    }
                    state.copy(
                        stations = merged,
                        totalStationsInView = effectiveTotal,
                        hasMoreStations = stillHasMore,
                        isLoadingMoreStations = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingMoreStations = false) }
            }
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

    fun selectDestination(
        destination: AppDestination,
        requestSearchFocus: Boolean = false,
        reTapScrollAnnouncement: String? = null,
    ) {
        val isRetap = _uiState.value.currentDestination == destination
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
        if (_uiState.value.isRefreshingCatalog || _uiState.value.isUpdatingCatalogOta) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingCatalog = true) }
            val result = try {
                val res = catalogRepository.refreshFromRadioBrowser()
                if (res.isSuccess) {
                    runCatching { settingsRepository.recordCatalogSyncUtc(Instant.now().toString()) }
                    runCatching { reloadActiveFolder() }
                    if (_uiState.value.searchQuery.isNotBlank()) {
                        runCatching { executeSearch(_uiState.value.searchQuery, _uiState.value.searchScope) }
                    }
                }
                res
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                _uiState.update { it.copy(isRefreshingCatalog = false) }
            }
            runCatching { onResult(result) }
        }
    }

    fun updateCatalogOta(onResult: (Result<CatalogManifest>) -> Unit) {
        if (_uiState.value.isUpdatingCatalogOta || _uiState.value.isRefreshingCatalog) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingCatalogOta = true) }
            val result = try {
                val res = catalogRepository.updateCatalogFromGitHub()
                if (res.isSuccess) {
                    runCatching { settingsRepository.recordCatalogSyncUtc(Instant.now().toString()) }
                    runCatching {
                        userDataRepository.reconcileFavoritesWithCatalog { uuids ->
                            catalogRepository.getStationsByUuids(uuids)
                        }
                    }
                    runCatching { reloadActiveFolder() }
                }
                res
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                _uiState.update { it.copy(isUpdatingCatalogOta = false) }
            }
            runCatching { onResult(result) }
        }
    }

    fun syncCentralCatalogNow(onResult: (Result<CuratedCatalogSyncOutcome>) -> Unit) {
        if (_uiState.value.isRefreshingCatalog || _uiState.value.isUpdatingCatalogOta) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingCatalog = true) }
            val result = try {
                val res = catalogRepository.syncCentralCuratedCatalog(forceApply = true)
                if (res.isSuccess) {
                    runCatching { settingsRepository.recordCatalogSyncUtc(Instant.now().toString()) }
                    runCatching {
                        userDataRepository.reconcileFavoritesWithCatalog { uuids ->
                            catalogRepository.getStationsByUuids(uuids)
                        }
                    }
                    runCatching { reloadActiveFolder() }
                }
                res
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                _uiState.update { it.copy(isRefreshingCatalog = false) }
            }
            runCatching { onResult(result) }
        }
    }

    fun setStationSortOrder(sortOrder: StationSortOrder) {
        val current = _uiState.value
        if (current.browseFilter.sortOrder == sortOrder) return
        val updatedFilter = current.browseFilter.copy(sortOrder = sortOrder)
        _uiState.update {
            it.copy(
                browseFilter = updatedFilter,
                scrollToTopTick = it.scrollToTopTick + 1,
            )
        }
        launchFolderLoad(current.currentFolder, updatedFilter, current.folderFilterQuery)
    }

    fun openSubmitStationDialog() {
        _uiState.update { it.copy(showSubmitStationDialog = true) }
    }

    fun dismissSubmitStationDialog() {
        _uiState.update { it.copy(showSubmitStationDialog = false) }
    }

    fun toggleDeletedFavoritesHistory() {
        _uiState.update { it.copy(showDeletedFavoritesHistory = !it.showDeletedFavoritesHistory) }
    }

    fun restoreDeletedFavorite(entryId: Long, announcement: String) {
        viewModelScope.launch {
            if (userDataRepository.restoreDeletedFavorite(entryId)) {
                postAnnouncement(announcement)
            }
        }
    }

    fun permanentlyDeleteFavoriteHistory(entryId: Long, announcement: String) {
        viewModelScope.launch {
            userDataRepository.permanentlyDeleteFavoriteHistory(entryId)
            postAnnouncement(announcement)
        }
    }

    fun refreshStationSubmissions(onDone: ((Result<Int>) -> Unit)? = null) {
        if (_uiState.value.isLoadingSubmissions) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSubmissions = true, submissionsError = null) }
            val result = GitHubSubmissionClient.fetchSubmissions()
            result.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        stationSubmissions = list,
                        isLoadingSubmissions = false,
                        submissionsError = null,
                    )
                }
                onDone?.invoke(Result.success(list.size))
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingSubmissions = false,
                        submissionsError = err.localizedMessage ?: "Network error",
                    )
                }
                onDone?.invoke(Result.failure(err))
            }
        }
    }

    fun playSubmissionStream(submission: GitHubStationSubmission) {
        if (submission.streamUrl.isBlank()) return
        val tempStation = RadioStation(
            stationUuid = "submission-${submission.issueNumber}",
            name = submission.stationName.ifBlank { submission.title },
            streamUrl = submission.streamUrl,
            resolvedUrl = submission.streamUrl,
            homepage = submission.website,
            country = submission.country,
            city = submission.city,
            tags = submission.genre,
            isHls = submission.streamUrl.contains(".m3u8", ignoreCase = true),
            source = "github-submission",
        )
        playerController.playStation(tempStation, listOf(tempStation))
    }

    fun checkSubmissionStreamAndDuplicate(
        submission: GitHubStationSubmission,
        onResult: (StreamProbeResult, Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            val probe = GitHubSubmissionClient.probeStreamUrl(submission.streamUrl)
            val normTarget = GitHubSubmissionClient.normalizeStreamUrl(submission.streamUrl)
            val isDuplicate = if (normTarget.isEmpty()) {
                false
            } else {
                val catalogUrls = runCatching { catalogRepository.getAllStreamUrls() }.getOrDefault(emptySet())
                catalogUrls.any { GitHubSubmissionClient.normalizeStreamUrl(it) == normTarget }
            }
            onResult(probe, isDuplicate)
        }
    }

    fun previewStreamUrl(url: String, name: String) {
        val clean = url.trim()
        if (clean.isBlank()) return
        val tempStation = RadioStation(
            stationUuid = "dwr-preview-temp",
            name = name.trim().ifBlank { "Preview" },
            streamUrl = clean,
            resolvedUrl = clean,
            isHls = clean.contains(".m3u8", ignoreCase = true),
            source = "preview",
        )
        playerController.playStation(tempStation, listOf(tempStation))
    }

    fun stopPreviewStream() {
        playerController.stop()
    }

    fun checkDraftStreamAndDuplicate(
        stationName: String,
        streamUrl: String,
        onResult: (com.dareworldradio.android.data.remote.StreamProbeAnalysis, RadioStation?) -> Unit,
    ) {
        viewModelScope.launch {
            val probe = GitHubSubmissionClient.probeStreamDetailed(streamUrl)
            val normTarget = GitHubSubmissionClient.normalizeStreamUrl(streamUrl)
            var existing: RadioStation? = null
            if (normTarget.isNotEmpty()) {
                val catalogUrls = runCatching { catalogRepository.getAllStreamUrls() }.getOrDefault(emptySet())
                if (catalogUrls.any { GitHubSubmissionClient.normalizeStreamUrl(it) == normTarget }) {
                    val byName = if (stationName.trim().length >= 2) {
                        runCatching { catalogRepository.searchStations(stationName.trim(), SearchScope.NAME, 5) }
                            .getOrDefault(emptyList())
                            .firstOrNull { GitHubSubmissionClient.normalizeStreamUrl(it.effectiveStreamUrl) == normTarget }
                    } else null
                    existing = byName ?: RadioStation(
                        stationUuid = "duplicate-url",
                        name = stationName.trim().ifBlank { streamUrl },
                        streamUrl = streamUrl,
                        resolvedUrl = streamUrl,
                    )
                }
            }
            if (existing == null && stationName.trim().length >= 2) {
                val matches = runCatching {
                    catalogRepository.searchStations(stationName.trim(), SearchScope.NAME, 10)
                }.getOrDefault(emptyList())
                existing = matches.firstOrNull { it.name.trim().equals(stationName.trim(), ignoreCase = true) }
            }
            onResult(probe, existing)
        }
    }

    fun refreshAdminAuthState(context: android.content.Context) {
        viewModelScope.launch {
            val prefs = context.getSharedPreferences("dwr_admin_session_private", android.content.Context.MODE_PRIVATE)
            val saved = prefs.getString("verified_owner_token", "").orEmpty().trim()
            if (saved.length < 12) {
                _uiState.update { it.copy(isAdminAuthenticated = false, adminLoginName = "") }
                return@launch
            }
            val auth = com.dareworldradio.android.data.remote.StationProblemReportClient.authenticateAdmin(saved)
            if (auth.isAuthenticated) {
                _uiState.update { it.copy(isAdminAuthenticated = true, adminLoginName = auth.adminLogin) }
            } else {
                prefs.edit().remove("verified_owner_token").apply()
                _uiState.update { it.copy(isAdminAuthenticated = false, adminLoginName = "") }
            }
        }
    }

    fun requestAdminDeleteStation(station: RadioStation) {
        if (!_uiState.value.isAdminAuthenticated) return
        _uiState.update { it.copy(pendingAdminDeleteStation = station) }
    }

    fun dismissAdminDeleteStation() {
        _uiState.update { it.copy(pendingAdminDeleteStation = null) }
    }

    fun confirmAdminDeleteStation(
        context: android.content.Context,
        onResult: (Boolean, String) -> Unit,
    ) {
        val target = _uiState.value.pendingAdminDeleteStation ?: return
        _uiState.update { it.copy(pendingAdminDeleteStation = null) }
        viewModelScope.launch {
            val prefs = context.getSharedPreferences("dwr_admin_session_private", android.content.Context.MODE_PRIVATE)
            val token = prefs.getString("verified_owner_token", "").orEmpty().trim()
            val login = _uiState.value.adminLoginName
            val res = com.dareworldradio.android.data.remote.StationProblemReportClient.archiveDeleteStationFromSharedCatalog(
                station = target,
                verifiedAdminToken = token,
                verifiedAdminLogin = login,
            )
            if (res.success) {
                applyLocalAdminCatalogPatch(upsertStation = null, removeUuid = target.stationUuid)
            }
            val localizedMsg = res.localizedMessage(context)
            postAnnouncement(localizedMsg)
            onResult(res.success, localizedMsg)
        }
    }

    fun applyLocalAdminCatalogPatch(upsertStation: RadioStation? = null, removeUuid: String? = null) {
        viewModelScope.launch {
            catalogRepository.applyLocalAdminPatch(upsertStation = upsertStation, removeUuid = removeUuid)
            val stats = catalogRepository.getCatalogStats()
            val current = _uiState.value
            _uiState.update { it.copy(catalogStats = stats) }
            launchFolderLoad(current.currentFolder, current.browseFilter, current.folderFilterQuery)
        }
    }

    fun setAutoCatalogUpdateEnabled(enabled: Boolean, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setAutoCatalogUpdateEnabled(enabled)
            postAnnouncement(announcement)
        }
    }

    fun setShowSongMetadata(enabled: Boolean, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setShowSongMetadata(enabled)
            postAnnouncement(announcement)
        }
    }

    fun setPlaybackBufferSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.setPlaybackBufferSeconds(seconds)
        }
    }

    fun setMaxReconnectAttempts(attempts: Int) {
        viewModelScope.launch {
            settingsRepository.setMaxReconnectAttempts(attempts)
        }
    }

    fun setAutoSkipBrokenStation(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoSkipBrokenStation(enabled)
        }
    }

    fun setFadeOnPlayStopEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setFadeOnPlayStopEnabled(enabled)
        }
    }

    fun setNotifyOnStreamError(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setNotifyOnStreamError(enabled)
        }
    }

    fun setAnnounceSongChanges(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAnnounceSongChanges(enabled)
        }
    }

    fun setMaxHistoryItems(maxItems: Int) {
        viewModelScope.launch {
            settingsRepository.setMaxHistoryItems(maxItems)
        }
    }

    fun setPlayerVolumePercent(percent: Int) {
        viewModelScope.launch {
            settingsRepository.setPlayerVolumePercent(percent)
        }
    }

    fun setStreamConnectTimeoutSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.setStreamConnectTimeoutSeconds(seconds)
        }
    }

    fun setLowBandwidthMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setLowBandwidthMode(enabled)
        }
    }

    fun setKeepScreenAwakeWhilePlaying(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setKeepScreenAwakeWhilePlaying(enabled)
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
            delay(120)
            val results = catalogRepository.searchStations(query = query, scope = scope, limit = 150)
            _uiState.update { it.copy(searchResults = results) }
        }
    }

    fun onStationActivated(station: RadioStation, queueContext: List<RadioStation>? = null) {
        val state = _uiState.value
        if (state.currentDestination == AppDestination.FAVORITES &&
            userDataRepository.isStationFavorite(station)
        ) {
            onFavoriteStationActivated(station)
            return
        }
        val current = playbackState.value
        if (current.currentStation?.stationUuid == station.stationUuid && current.isActive) {
            playerController.stop()
            return
        }
        if (state.currentDestination == AppDestination.HOME && state.totalStationsInView > 0) {
            val activeFilter = state.browseFilter
            val activeQuery = state.folderFilterQuery
            val seedList = state.stations
            val activeIdx = seedList.indexOfFirst { it.stationUuid == station.stationUuid }
            if (activeIdx >= 0) {
                playCatalogStationAndRecordHistory(
                    station = station,
                    totalCount = state.totalStationsInView.coerceAtLeast(seedList.size),
                    activeIndex = activeIdx,
                    seedStations = seedList,
                    filter = activeFilter,
                    inlineQuery = activeQuery,
                )
                return
            }
        }
        playStationAndRecordHistory(station, queueContext, isFavoritesQueue = false)
    }

    /**
     * Plays a favorite station using ALL favorites in the active category (or all favorites when
     * no category filter is active) as one unlimited playlist so Next/Previous never hits a 50/100 cap.
     */
    fun onFavoriteStationActivated(station: RadioStation) {
        val current = playbackState.value
        if (current.currentStation?.stationUuid == station.stationUuid && current.isActive) {
            playerController.stop()
            return
        }
        val selectedCatId = _uiState.value.selectedFavoriteCategoryId
        val sourceFavs = if (selectedCatId == null) {
            userDataRepository.favorites.value
        } else {
            userDataRepository.favorites.value.filter { it.categoryId == selectedCatId }
        }
        val allSortedFavorites = TextNormalizer.sortFavorites(
            sourceFavs,
            settings.value.favoriteSortMode,
        ).map { it.toRadioStation() }
        val unifiedQueue = if (allSortedFavorites.any { it.stationUuid == station.stationUuid }) {
            allSortedFavorites
        } else {
            listOf(station) + allSortedFavorites
        }
        playStationAndRecordHistory(station, unifiedQueue, isFavoritesQueue = true)
    }

    fun playRandomStation() {
        viewModelScope.launch {
            val random = catalogRepository.getRandomStation() ?: return@launch
            playStationAndRecordHistory(random, _uiState.value.stations, isFavoritesQueue = false)
        }
    }

    private var startupAutoPlayAttempted = false

    private suspend fun tryAutoPlayLastStationOnStartup() {
        if (startupAutoPlayAttempted) return
        startupAutoPlayAttempted = true
        val savedSettings = runCatching { settingsRepository.settingsFlow.first() }.getOrNull() ?: return
        if (!savedSettings.autoPlayLastStation) return
        if (playbackState.value.isActive) return
        if (alarmRingingState.value.isRinging) return

        val snapshotStation = decodeStationSnapshotJson(savedSettings.lastPlayedStationJson)
            ?: userDataRepository.recentHistory.value.firstOrNull()?.let { hist ->
                RadioStation(
                    stationUuid = hist.stationUuid,
                    name = hist.stationName,
                    streamUrl = hist.streamUrl,
                    country = hist.country,
                    city = hist.city,
                    tags = hist.tags,
                    codec = hist.codec,
                    bitrate = hist.bitrate,
                    favicon = hist.favicon,
                )
            }
            ?: return

        if (snapshotStation.effectiveStreamUrl.isBlank()) return
        runCatching {
            if (savedSettings.lastPlayedFromFavorites) {
                val allFavs = TextNormalizer.sortFavorites(
                    userDataRepository.favorites.value,
                    savedSettings.favoriteSortMode,
                ).map { it.toRadioStation() }
                val queue = if (allFavs.any { it.stationUuid == snapshotStation.stationUuid }) {
                    allFavs
                } else {
                    listOf(snapshotStation) + allFavs
                }
                playerController.playStation(snapshotStation, queue, isFavoritesQueue = true)
            } else {
                playerController.playStation(snapshotStation, listOf(snapshotStation), isFavoritesQueue = false)
            }
        }.onFailure { err ->
            Log.w("RadioViewModel", "Auto-play last station failed safely", err)
        }
    }

    private fun encodeStationSnapshotJson(station: RadioStation): String = org.json.JSONObject().apply {
        put("station_uuid", station.stationUuid)
        put("name", station.name)
        put("stream_url", station.effectiveStreamUrl)
        put("country", station.country)
        put("country_code", station.countryCode)
        put("city", station.city)
        put("tags", station.tags)
        put("language", station.language)
        put("codec", station.codec)
        put("bitrate", station.bitrate)
        put("favicon", station.favicon)
        put("homepage", station.homepage)
    }.toString()

    private fun decodeStationSnapshotJson(raw: String): RadioStation? = runCatching {
        if (raw.isBlank()) return@runCatching null
        val obj = org.json.JSONObject(raw)
        val uuid = obj.optString("station_uuid", "").trim()
        val name = obj.optString("name", "").trim()
        val url = obj.optString("stream_url", "").trim()
        if (uuid.isEmpty() || name.isEmpty() || url.isEmpty()) return@runCatching null
        RadioStation(
            stationUuid = uuid,
            name = name,
            streamUrl = url,
            resolvedUrl = url,
            country = obj.optString("country", ""),
            countryCode = obj.optString("country_code", ""),
            city = obj.optString("city", ""),
            tags = obj.optString("tags", ""),
            language = obj.optString("language", ""),
            codec = obj.optString("codec", ""),
            bitrate = obj.optInt("bitrate", 0),
            favicon = obj.optString("favicon", ""),
            homepage = obj.optString("homepage", ""),
        )
    }.getOrNull()

    fun setAutoPlayLastStation(enabled: Boolean, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setAutoPlayLastStation(enabled)
            postAnnouncement(announcement)
        }
    }

    fun playNextStation() {
        playerController.playNextStationAsync { next ->
            viewModelScope.launch {
                settingsRepository.saveLastPlayedStationSnapshot(
                    stationJson = encodeStationSnapshotJson(next),
                    fromFavorites = playerController.isPlayingFavoritesQueue(),
                )
                if (settings.value.saveListeningHistory) {
                    userDataRepository.recordListening(next)
                }
            }
        }
    }

    fun playPreviousStation() {
        playerController.playPreviousStationAsync { prev ->
            viewModelScope.launch {
                settingsRepository.saveLastPlayedStationSnapshot(
                    stationJson = encodeStationSnapshotJson(prev),
                    fromFavorites = playerController.isPlayingFavoritesQueue(),
                )
                if (settings.value.saveListeningHistory) {
                    userDataRepository.recordListening(prev)
                }
            }
        }
    }

    private suspend fun buildCatalogFallbackQueue(
        referenceStation: RadioStation?,
    ): RadioPlayerController.CatalogFallbackQueue? {
        return runCatching {
            // Prefer working stations in the active browse scope or full catalog
            val refCountry = referenceStation?.country?.trim().orEmpty()
            if (refCountry.isNotEmpty()) {
                val countryFilter = BrowseFilter(country = refCountry)
                val countryTotal = catalogRepository.getStationCountForFilter(countryFilter, "")
                if (countryTotal >= 2) {
                    val countrySeeds = catalogRepository.getStationsSliceSync(countryFilter, limit = 50, offset = 0, inlineQuery = "")
                    if (countrySeeds.size >= 2) {
                        return@runCatching RadioPlayerController.CatalogFallbackQueue(
                            totalCount = countryTotal,
                            seedStations = countrySeeds,
                            fetcher = { offset, limit ->
                                catalogRepository.getStationsSliceSync(countryFilter, limit = limit, offset = offset, inlineQuery = "")
                            },
                        )
                    }
                }
            }

            val allFilter = BrowseFilter()
            val total = catalogRepository.getStationCountForFilter(allFilter, "")
            if (total <= 0) return@runCatching null
            val seeds = catalogRepository.getStationsSliceSync(allFilter, limit = 50, offset = 0, inlineQuery = "")
            if (seeds.isEmpty()) return@runCatching null
            RadioPlayerController.CatalogFallbackQueue(
                totalCount = total,
                seedStations = seeds,
                fetcher = { offset, limit ->
                    catalogRepository.getStationsSliceSync(allFilter, limit = limit, offset = offset, inlineQuery = "")
                },
            )
        }.getOrNull()
    }

    private fun playCatalogStationAndRecordHistory(
        station: RadioStation,
        totalCount: Int,
        activeIndex: Int,
        seedStations: List<RadioStation>,
        filter: BrowseFilter,
        inlineQuery: String,
    ) {
        val fetcher: (Int, Int) -> List<RadioStation> = { offset, limit ->
            catalogRepository.getStationsSliceSync(
                filter = filter,
                limit = limit,
                offset = offset,
                inlineQuery = inlineQuery,
            )
        }
        if (station.effectiveStreamUrl.isNotBlank()) {
            playerController.playStationFromPagedCatalog(
                station = station,
                totalCount = totalCount,
                activeIndex = activeIndex,
                seedStations = seedStations,
                fetcher = fetcher,
            )
            viewModelScope.launch {
                settingsRepository.saveLastPlayedStationSnapshot(
                    stationJson = encodeStationSnapshotJson(station),
                    fromFavorites = false,
                )
                if (settings.value.saveListeningHistory) {
                    userDataRepository.recordListening(station)
                }
            }
            return
        }
        viewModelScope.launch {
            val refreshed = runCatching { catalogRepository.getStationByUuid(station.stationUuid) }.getOrNull()
            val effective = refreshed?.takeIf { it.effectiveStreamUrl.isNotBlank() } ?: station
            playerController.playStationFromPagedCatalog(
                station = effective,
                totalCount = totalCount,
                activeIndex = activeIndex,
                seedStations = seedStations,
                fetcher = fetcher,
            )
            settingsRepository.saveLastPlayedStationSnapshot(
                stationJson = encodeStationSnapshotJson(effective),
                fromFavorites = false,
            )
            if (settings.value.saveListeningHistory) {
                userDataRepository.recordListening(effective)
            }
        }
    }

    private fun playStationAndRecordHistory(
        station: RadioStation,
        queueContext: List<RadioStation>?,
        isFavoritesQueue: Boolean = false,
    ) {
        // Play immediately when streamUrl is present (zero extra SQLite round-trip latency!)
        if (station.effectiveStreamUrl.isNotBlank()) {
            playerController.playStation(station, queueContext, isFavoritesQueue = isFavoritesQueue)
            viewModelScope.launch {
                settingsRepository.saveLastPlayedStationSnapshot(
                    stationJson = encodeStationSnapshotJson(station),
                    fromFavorites = isFavoritesQueue,
                )
                if (settings.value.saveListeningHistory) {
                    userDataRepository.recordListening(station)
                }
            }
            return
        }
        viewModelScope.launch {
            val refreshed = runCatching { catalogRepository.getStationByUuid(station.stationUuid) }.getOrNull()
            val effective = refreshed?.takeIf { it.effectiveStreamUrl.isNotBlank() } ?: station
            playerController.playStation(effective, queueContext, isFavoritesQueue = isFavoritesQueue)
            settingsRepository.saveLastPlayedStationSnapshot(
                stationJson = encodeStationSnapshotJson(effective),
                fromFavorites = isFavoritesQueue,
            )
            if (settings.value.saveListeningHistory) {
                userDataRepository.recordListening(effective)
            }
        }
    }

    fun toggleStationChecked(
        station: RadioStation,
        announcementProvider: (isChecked: Boolean, totalChecked: Int) -> String,
    ) {
        var nowChecked = false
        var totalChecked = 0
        _uiState.update { state ->
            val next = LinkedHashMap(state.checkedStations)
            if (next.containsKey(station.stationUuid)) {
                next.remove(station.stationUuid)
                nowChecked = false
            } else {
                next[station.stationUuid] = station
                nowChecked = true
            }
            totalChecked = next.size
            state.copy(checkedStations = next)
        }
        postAnnouncement(announcementProvider(nowChecked, totalChecked))
    }

    fun selectAllStations(
        visibleStations: List<RadioStation>,
        announcementProvider: (totalChecked: Int) -> String,
    ) {
        if (visibleStations.isEmpty()) return
        var totalChecked = 0
        _uiState.update { state ->
            val next = LinkedHashMap(state.checkedStations)
            for (st in visibleStations) {
                next[st.stationUuid] = st
            }
            totalChecked = next.size
            state.copy(checkedStations = next)
        }
        postAnnouncement(announcementProvider(totalChecked))
    }

    fun clearStationSelection(announcement: String) {
        if (_uiState.value.checkedStations.isEmpty()) return
        _uiState.update { it.copy(checkedStations = emptyMap()) }
        postAnnouncement(announcement)
    }

    fun bulkAddCheckedToFavorites(
        announcementProvider: (added: Int, alreadyExisted: Int) -> String,
    ) {
        val selected = _uiState.value.checkedStations.values.toList()
        if (selected.isEmpty()) return
        val fromFavorites = _uiState.value.currentDestination == AppDestination.FAVORITES
        val targetCategory = if (fromFavorites) {
            _uiState.value.selectedFavoriteCategoryId ?: FavoriteStation.DEFAULT_CATEGORY_ID
        } else {
            FavoriteStation.DEFAULT_CATEGORY_ID
        }
        viewModelScope.launch {
            val added = userDataRepository.bulkAddFavorites(selected, targetCategory)
            val alreadyExisted = (selected.size - added).coerceAtLeast(0)
            _uiState.update {
                it.copy(
                    checkedStations = emptyMap(),
                    selectedFavoriteCategoryId = if (!fromFavorites) null else it.selectedFavoriteCategoryId,
                )
            }
            postAnnouncement(announcementProvider(added, alreadyExisted))
        }
    }

    fun requestBulkRemoveFavoritesDialog(noFavoritesAnnouncement: String) {
        val selected = _uiState.value.checkedStations.values
        val favMatches = selected.count { userDataRepository.isStationFavorite(it) }
        if (favMatches == 0) {
            postAnnouncement(noFavoritesAnnouncement)
            return
        }
        _uiState.update { it.copy(showBulkRemoveFavoritesDialog = true) }
    }

    fun dismissBulkRemoveFavoritesDialog() {
        _uiState.update { it.copy(showBulkRemoveFavoritesDialog = false) }
    }

    fun confirmBulkRemoveCheckedFromFavorites(announcementProvider: (removed: Int) -> String) {
        val selected = _uiState.value.checkedStations.values.toList()
        _uiState.update { it.copy(showBulkRemoveFavoritesDialog = false) }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val removed = userDataRepository.bulkRemoveFavorites(selected)
            _uiState.update { it.copy(checkedStations = emptyMap()) }
            postAnnouncement(announcementProvider(removed))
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

    fun onFavoriteActionRequested(
        station: RadioStation,
        onAdded: () -> Unit,
        onBulkAdded: ((added: Int, alreadyExisted: Int) -> Unit)? = null,
    ) {
        val checked = _uiState.value.checkedStations
        // If the user has checked multiple stations via checkboxes and taps "Add to favorites" on a station,
        // save ALL checked stations (plus this one if not checked) instead of silently saving only 1 station!
        if (checked.size > 1 && !userDataRepository.isStationFavorite(station)) {
            val combined = LinkedHashMap(checked)
            combined[station.stationUuid] = station
            val toAdd = combined.values.toList()
            val fromFavorites = _uiState.value.currentDestination == AppDestination.FAVORITES
            val targetCategory = if (fromFavorites) {
                _uiState.value.selectedFavoriteCategoryId ?: FavoriteStation.DEFAULT_CATEGORY_ID
            } else {
                FavoriteStation.DEFAULT_CATEGORY_ID
            }
            viewModelScope.launch {
                val added = userDataRepository.bulkAddFavorites(toAdd, targetCategory)
                val alreadyExisted = (toAdd.size - added).coerceAtLeast(0)
                _uiState.update {
                    it.copy(
                        checkedStations = emptyMap(),
                        selectedFavoriteCategoryId = if (!fromFavorites) null else it.selectedFavoriteCategoryId,
                    )
                }
                if (onBulkAdded != null) {
                    onBulkAdded(added, alreadyExisted)
                } else if (added > 0) {
                    onAdded()
                }
            }
            return
        }

        if (userDataRepository.isStationFavorite(station)) {
            _uiState.update { it.copy(pendingRemoveFavorite = station) }
            return
        }
        viewModelScope.launch {
            val fromFavorites = _uiState.value.currentDestination == AppDestination.FAVORITES
            val targetCategory = if (fromFavorites) {
                _uiState.value.selectedFavoriteCategoryId ?: FavoriteStation.DEFAULT_CATEGORY_ID
            } else {
                FavoriteStation.DEFAULT_CATEGORY_ID
            }
            val nowFav = userDataRepository.toggleFavorite(station, targetCategory)
            if (nowFav) {
                if (!fromFavorites) {
                    _uiState.update { it.copy(selectedFavoriteCategoryId = null) }
                }
                onAdded()
                scheduleAutoCloudSync()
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
            scheduleAutoCloudSync()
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

    fun previewStationsFromSourceFile(
        content: String,
        fileName: String,
        onNoNewStations: (UserDataRepository.StationFileImportPreview) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        viewModelScope.launch {
            val catalogUrls = runCatching { catalogRepository.getAllStreamUrls() }.getOrDefault(emptySet())
            userDataRepository.previewStationsFromSourceFile(
                content = content,
                fileName = fileName,
                existingCatalogUrls = catalogUrls,
            ).onSuccess { preview ->
                if (preview.newStations.isEmpty()) {
                    onNoNewStations(preview)
                } else {
                    _uiState.update { it.copy(pendingStationFileImport = preview) }
                }
            }.onFailure(onError)
        }
    }

    fun dismissStationFileImportDialog() {
        _uiState.update { it.copy(pendingStationFileImport = null) }
    }

    fun confirmStationFileImport(
        selectedEntries: List<com.dareworldradio.android.data.playlist.ParsedStationEntry>,
        onDone: (Result<UserDataRepository.StationImportSummary>) -> Unit,
    ) {
        val preview = _uiState.value.pendingStationFileImport ?: return
        _uiState.update { it.copy(pendingStationFileImport = null) }
        viewModelScope.launch {
            val result = userDataRepository.commitImportedStationEntries(
                entries = selectedEntries,
                duplicateCount = preview.duplicateStations.size,
                totalFound = preview.totalFound,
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

    fun setEnableVisualAnimations(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setEnableVisualAnimations(enabled) }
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

    fun setEqualizerBandDb(bandIndex: Int, valueDb: Float) {
        viewModelScope.launch {
            val base = if (settings.value.equalizerPreset == EqualizerPreset.CUSTOM) {
                CustomEqualizerProfile.ensureTenBands(settings.value.equalizerCustomBandsDb)
            } else {
                settings.value.equalizerPreset.bandsDb
            }
            val updated = List(EqualizerPreset.BAND_COUNT) { idx ->
                if (idx == bandIndex) valueDb.coerceIn(-12f, 12f) else base.getOrElse(idx) { 0f }
            }
            settingsRepository.setEqualizerTenBandsDb(updated)
        }
    }

    fun setEqualizerPreampDb(db: Float) {
        viewModelScope.launch { settingsRepository.setEqualizerTone(preampDb = db) }
    }

    fun setEqualizerBassDb(db: Float) {
        viewModelScope.launch { settingsRepository.setEqualizerTone(bassDb = db) }
    }

    fun setEqualizerMidDb(db: Float) {
        viewModelScope.launch { settingsRepository.setEqualizerTone(midDb = db) }
    }

    fun setEqualizerTrebleDb(db: Float) {
        viewModelScope.launch { settingsRepository.setEqualizerTone(trebleDb = db) }
    }

    fun setBassBoostEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBassBoost(enabled = enabled) }
    }

    fun setBassBoostStrength(strength: Int) {
        viewModelScope.launch { settingsRepository.setBassBoost(strength = strength) }
    }

    fun setVirtualSurroundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setVirtualSurround(enabled = enabled) }
    }

    fun setVirtualSurroundStrength(strength: Int) {
        viewModelScope.launch { settingsRepository.setVirtualSurround(strength = strength) }
    }

    fun setLoudnessEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLoudness(enabled = enabled) }
    }

    fun setLoudnessStrength(strength: Int) {
        viewModelScope.launch { settingsRepository.setLoudness(strength = strength) }
    }

    fun setAudioBalance(balance: Int) {
        viewModelScope.launch { settingsRepository.setAudioBalance(balance) }
    }

    fun setAudioOutputMode(mode: AudioOutputMode) {
        viewModelScope.launch { settingsRepository.setAudioOutputMode(mode) }
    }

    fun saveCustomEqProfile(name: String, announcement: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val profile = settings.value.toCustomEqualizerProfile(clean)
            settingsRepository.saveCustomEqProfile(profile)
            postAnnouncement(announcement)
        }
    }

    fun loadCustomEqProfile(profile: CustomEqualizerProfile, announcement: String) {
        viewModelScope.launch {
            settingsRepository.applyCustomEqProfile(profile)
            postAnnouncement(announcement)
        }
    }

    fun deleteCustomEqProfile(name: String, announcement: String) {
        viewModelScope.launch {
            settingsRepository.deleteCustomEqProfile(name)
            postAnnouncement(announcement)
        }
    }

    fun resetEqualizerDefaults(announcement: String) {
        viewModelScope.launch {
            settingsRepository.resetEqualizerDefaults()
            postAnnouncement(announcement)
        }
    }

    fun openEqualizerScreen() {
        _uiState.update {
            it.copy(
                currentDestination = AppDestination.SETTINGS,
                pendingSettingsCategory = "EQUALIZER",
            )
        }
    }

    fun openWhatsNewScreen(expandAll: Boolean = false) {
        _uiState.update {
            it.copy(
                currentDestination = AppDestination.SETTINGS,
                pendingSettingsCategory = "WHATS_NEW",
                pendingWhatsNewExpandAll = expandAll,
            )
        }
    }

    fun consumePendingSettingsCategory() {
        _uiState.update { it.copy(pendingSettingsCategory = null, pendingWhatsNewExpandAll = false) }
    }

    fun setFavoriteSortMode(mode: FavoriteSortMode, announcement: String) {
        viewModelScope.launch {
            settingsRepository.setFavoriteSortMode(mode)
            postAnnouncement(announcement)
        }
    }

    fun setStartupScreen(screen: String, announcement: String = "") {
        viewModelScope.launch {
            settingsRepository.setStartupScreen(screen)
            if (announcement.isNotBlank()) {
                postAnnouncement(announcement)
            }
        }
    }

    fun requestClearAllFavoritesDialog() {
        _uiState.update { it.copy(showClearAllFavoritesDialog = true) }
    }

    fun dismissClearAllFavoritesDialog() {
        _uiState.update { it.copy(showClearAllFavoritesDialog = false) }
    }

    fun confirmClearAllFavorites(announcementProvider: (Int) -> String) {
        _uiState.update { it.copy(showClearAllFavoritesDialog = false) }
        viewModelScope.launch {
            val removed = userDataRepository.clearAllFavorites()
            postAnnouncement(announcementProvider(removed))
        }
    }

    fun moveFavoriteOrder(stationUuid: String, delta: Int, announcement: String) {
        viewModelScope.launch {
            val currentOrdered = TextNormalizer.sortFavorites(
                userDataRepository.favorites.value,
                FavoriteSortMode.MANUAL,
            )
            val idx = currentOrdered.indexOfFirst { it.stationUuid == stationUuid }
            val targetIdx = idx + delta
            if (idx < 0 || targetIdx !in currentOrdered.indices) return@launch
            val mutable = currentOrdered.map { it.stationUuid }.toMutableList()
            val moved = mutable.removeAt(idx)
            mutable.add(targetIdx, moved)
            settingsRepository.setFavoriteSortMode(FavoriteSortMode.MANUAL)
            userDataRepository.reorderFavorites(mutable)
            postAnnouncement(announcement)
        }
    }

    fun moveFavoriteToEdge(stationUuid: String, toTop: Boolean, announcement: String) {
        viewModelScope.launch {
            val currentOrdered = TextNormalizer.sortFavorites(
                userDataRepository.favorites.value,
                FavoriteSortMode.MANUAL,
            )
            val idx = currentOrdered.indexOfFirst { it.stationUuid == stationUuid }
            if (idx < 0) return@launch
            val targetIdx = if (toTop) 0 else currentOrdered.lastIndex
            if (idx == targetIdx) return@launch
            val mutable = currentOrdered.map { it.stationUuid }.toMutableList()
            val moved = mutable.removeAt(idx)
            mutable.add(targetIdx, moved)
            settingsRepository.setFavoriteSortMode(FavoriteSortMode.MANUAL)
            userDataRepository.reorderFavorites(mutable)
            postAnnouncement(announcement)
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

    fun setRecordingFormat(format: RecordingFormat) {
        viewModelScope.launch { settingsRepository.setRecordingFormat(format) }
    }

    fun setRecordingQuality(quality: RecordingQuality) {
        viewModelScope.launch { settingsRepository.setRecordingQuality(quality) }
    }

    fun setRecordingFolderUri(uri: String) {
        viewModelScope.launch {
            settingsRepository.setRecordingFolderUri(uri)
            refreshSavedRecordings()
        }
    }

    fun openRecordingHubScreen() {
        _uiState.update {
            it.copy(
                currentDestination = AppDestination.SETTINGS,
                pendingSettingsCategory = "RECORDING",
                showNowPlayingDialog = false,
            )
        }
        refreshSavedRecordings()
    }

    fun startRecording(context: Context, station: RadioStation, customName: String = "") {
        val currentSettings = settings.value
        RadioRecorderService.startRecording(
            context = context,
            stationUuid = station.stationUuid,
            stationName = station.name,
            streamUrl = station.effectiveStreamUrl,
            mode = currentSettings.recordingMode,
            folderUri = currentSettings.recordingFolderUri,
            durationMinutes = 0, // No preset time limit
            format = currentSettings.recordingFormat,
            quality = currentSettings.recordingQuality,
            customName = customName.trim(),
        )
    }

    fun pauseRecording(context: Context, announcement: String) {
        RadioRecorderService.pauseRecording(context)
        postAnnouncement(announcement)
    }

    fun resumeRecording(context: Context, announcement: String) {
        RadioRecorderService.resumeRecording(context)
        postAnnouncement(announcement)
    }

    fun stopRecording(context: Context) {
        RadioRecorderService.stopRecording(context)
    }

    fun refreshSavedRecordings() {
        val repo = savedRecordingsRepository ?: return
        viewModelScope.launch {
            _isLoadingSavedRecordings.value = true
            try {
                _savedRecordings.value = repo.listRecordings(settings.value.recordingFolderUri)
            } finally {
                _isLoadingSavedRecordings.value = false
            }
        }
    }

    fun playSavedRecording(item: SavedRecordingItem) {
        recordingPlaybackController?.play(item)
    }

    fun toggleSavedRecordingPlayPause() {
        recordingPlaybackController?.togglePlayPause()
    }

    fun seekSavedRecordingTo(positionMs: Long) {
        recordingPlaybackController?.seekTo(positionMs)
    }

    fun seekSavedRecordingBy(deltaMs: Long) {
        recordingPlaybackController?.seekBy(deltaMs)
    }

    fun stopSavedRecordingPlayback() {
        recordingPlaybackController?.stop()
    }

    fun renameSavedRecording(
        item: SavedRecordingItem,
        newName: String,
        onResult: (Result<String>) -> Unit,
    ) {
        val repo = savedRecordingsRepository ?: return
        viewModelScope.launch {
            if (recordingPlaybackState.value.activeRecording?.id == item.id) {
                recordingPlaybackController?.stop()
            }
            val result = repo.renameRecording(item, newName)
            if (result.isSuccess) {
                _savedRecordings.value = repo.listRecordings(settings.value.recordingFolderUri)
            }
            onResult(result)
        }
    }

    fun deleteSavedRecording(
        item: SavedRecordingItem,
        onResult: (Result<Unit>) -> Unit,
    ) {
        val repo = savedRecordingsRepository ?: return
        viewModelScope.launch {
            if (recordingPlaybackState.value.activeRecording?.id == item.id) {
                recordingPlaybackController?.stop()
            }
            val result = repo.deleteRecording(item)
            if (result.isSuccess) {
                _savedRecordings.value = repo.listRecordings(settings.value.recordingFolderUri)
            }
            onResult(result)
        }
    }

    fun canScheduleExactAlarms(): Boolean = recordingTimerManager.canScheduleExactAlarms()

    fun searchStationsForScheduler(query: String, onResult: (List<RadioStation>) -> Unit) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            onResult(emptyList())
            return
        }
        viewModelScope.launch {
            val hits = runCatching {
                catalogRepository.searchStations(clean, SearchScope.ALL, 30)
            }.getOrDefault(emptyList())
            onResult(hits)
        }
    }

    fun saveScheduledRecording(
        editId: String?,
        station: RadioStation,
        year: Int,
        month: Int,
        dayOfMonth: Int,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        endHour: Int,
        endMinute: Int,
        mode: RecordingMode,
        announcement: String,
    ) {
        val currentSettings = settings.value
        recordingTimerManager.addOrUpdateSchedule(
            id = editId,
            stationUuid = station.stationUuid,
            stationName = station.name,
            streamUrl = station.effectiveStreamUrl,
            year = year,
            month = month,
            dayOfMonth = dayOfMonth,
            startHour = startHour,
            startMinute = startMinute,
            durationMinutes = durationMinutes.coerceAtLeast(0),
            endHour = endHour,
            endMinute = endMinute,
            mode = mode,
            format = currentSettings.recordingFormat,
            quality = currentSettings.recordingQuality,
            folderUri = currentSettings.recordingFolderUri,
        )
        postAnnouncement(announcement)
    }

    fun cancelScheduledRecordingById(scheduleId: String, announcement: String) {
        recordingTimerManager.cancelSchedule(scheduleId)
        postAnnouncement(announcement)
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
            durationMinutes = durationMinutes.coerceAtLeast(0),
            mode = currentSettings.recordingMode,
            folderUri = currentSettings.recordingFolderUri,
            format = currentSettings.recordingFormat,
            quality = currentSettings.recordingQuality,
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

    fun exportFavoritesInFormat(format: String, onReady: (Result<Pair<Int, String>>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val favs = userDataRepository.favorites.value
                val cats = userDataRepository.categories.value
                val text = when (format.lowercase()) {
                    "txt" -> com.dareworldradio.android.domain.sync.FavoritesUniversalImporter.exportToTxt(favs)
                    "m3u", "m3u8" -> com.dareworldradio.android.domain.sync.FavoritesUniversalImporter.exportToM3u(favs)
                    "pls" -> com.dareworldradio.android.domain.sync.FavoritesUniversalImporter.exportToPls(favs)
                    "xml" -> com.dareworldradio.android.domain.sync.FavoritesUniversalImporter.exportToXml(cats, favs)
                    "csv" -> com.dareworldradio.android.domain.sync.FavoritesUniversalImporter.exportToCsv(favs)
                    else -> userDataRepository.exportFavoritesJson()
                }
                favs.size to text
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

    fun openCloudSyncDialog() {
        _cloudSyncState.update {
            it.copy(
                session = favoritesCloudSyncClient?.currentSession(),
                savedCustomServerUrl = favoritesCloudSyncClient?.savedCustomServerUrl().orEmpty(),
            )
        }
        _uiState.update { it.copy(showCloudSyncDialog = true) }
    }

    fun dismissCloudSyncDialog() {
        _uiState.update { it.copy(showCloudSyncDialog = false) }
    }

    fun signInCloudSyncGitHub(token: String) {
        val client = favoritesCloudSyncClient ?: return
        viewModelScope.launch {
            _cloudSyncState.update { it.copy(isBusy = true, statusMessage = "") }
            val res = client.signInWithGitHubToken(token)
            _cloudSyncState.update {
                it.copy(
                    session = client.currentSession(),
                    isBusy = false,
                    statusMessage = res.message,
                )
            }
            if (res.success) {
                syncFavoritesCloudNow()
            }
        }
    }

    fun signInCloudSyncCustom(serverUrl: String, email: String, password: String) {
        val client = favoritesCloudSyncClient ?: return
        viewModelScope.launch {
            client.saveCustomServerUrl(serverUrl)
            _cloudSyncState.update { it.copy(isBusy = true, statusMessage = "", savedCustomServerUrl = serverUrl) }
            val res = client.signIn(serverUrl, email, password)
            _cloudSyncState.update {
                it.copy(
                    session = client.currentSession(),
                    isBusy = false,
                    statusMessage = res.message,
                )
            }
            if (res.success) {
                syncFavoritesCloudNow()
            }
        }
    }

    fun registerCloudSyncCustom(serverUrl: String, email: String, password: String) {
        val client = favoritesCloudSyncClient ?: return
        viewModelScope.launch {
            client.saveCustomServerUrl(serverUrl)
            _cloudSyncState.update { it.copy(isBusy = true, statusMessage = "", savedCustomServerUrl = serverUrl) }
            val res = client.register(serverUrl, email, password)
            _cloudSyncState.update {
                it.copy(
                    session = client.currentSession(),
                    isBusy = false,
                    statusMessage = res.message,
                )
            }
            if (res.success) {
                syncFavoritesCloudNow()
            }
        }
    }

    fun signOutCloudSync() {
        val client = favoritesCloudSyncClient ?: return
        client.signOut()
        _cloudSyncState.update {
            it.copy(session = null, isBusy = false, statusMessage = "")
        }
    }

    fun scheduleAutoCloudSync() {
        val client = favoritesCloudSyncClient ?: return
        if (!client.isSignedIn() || !settings.value.autoSyncFavoritesOnChange) return
        autoCloudSyncJob?.cancel()
        autoCloudSyncJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1800)
            syncFavoritesCloudNow(silent = true)
        }
    }

    fun syncFavoritesCloudNow(silent: Boolean = false) {
        val client = favoritesCloudSyncClient ?: return
        if (!client.isSignedIn()) {
            if (!silent) openCloudSyncDialog()
            return
        }
        viewModelScope.launch {
            if (!silent) _cloudSyncState.update { it.copy(isBusy = true) }
            val currentSettings = settings.value
            val pull = client.pullFavoritesJson()
            if (!pull.success) {
                _cloudSyncState.update { it.copy(isBusy = false, statusMessage = pull.message) }
                return@launch
            }
            var addedCount = 0
            val remoteJson = pull.remoteJson
            if (!remoteJson.isNullOrBlank() && remoteJson.contains("favorites", ignoreCase = true)) {
                runCatching {
                    val merged = userDataRepository.mergeCloudFavoritesJson(
                        remoteJson = remoteJson,
                        includeCategories = currentSettings.syncIncludeCategoriesAndCustom,
                        syncDeletions = currentSettings.syncDeletionsAcrossDevices,
                    )
                    addedCount = merged.addedCount
                }
            }
            val unifiedJson = userDataRepository.exportFavoritesJsonForSync(
                includeCategories = currentSettings.syncIncludeCategoriesAndCustom,
                syncDeletions = currentSettings.syncDeletionsAcrossDevices,
            )
            val push = client.pushFavoritesJson(unifiedJson)
            val totalCount = userDataRepository.favorites.value.size
            val summary = if (push.success) {
                "${push.message} (+$addedCount / $totalCount)"
            } else {
                push.message
            }
            _cloudSyncState.update {
                it.copy(
                    session = client.currentSession(),
                    isBusy = false,
                    statusMessage = summary,
                )
            }
            if (!silent && push.success) {
                postAnnouncement(summary)
            }
        }
    }

    fun setV464Boolean(key: String, value: Boolean) {
        viewModelScope.launch { settingsRepository.setV464Boolean(key, value) }
    }

    fun setV464Int(key: String, value: Int) {
        viewModelScope.launch { settingsRepository.setV464Int(key, value) }
    }

    fun setV464String(key: String, value: String) {
        viewModelScope.launch { settingsRepository.setV464String(key, value) }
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
        const val INITIAL_PAGE_SIZE = 50
        const val NEXT_PAGE_SIZE = 60
        const val MAX_LOADED_STATIONS = 2000

        fun provideFactory(
            catalogRepository: StationCatalogRepository,
            userDataRepository: UserDataRepository,
            settingsRepository: AppSettingsRepository,
            playerController: RadioPlayerController,
            appUpdateManager: AppUpdateManager,
            recordingTimerManager: RecordingTimerManager,
            radioAlarmManager: RadioAlarmManager,
            savedRecordingsRepository: SavedRecordingsRepository? = null,
            recordingPlaybackController: RecordingPlaybackController? = null,
            favoritesCloudSyncClient: com.dareworldradio.android.data.sync.FavoritesCloudSyncClient? = null,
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
                    savedRecordingsRepository = savedRecordingsRepository,
                    recordingPlaybackController = recordingPlaybackController,
                    favoritesCloudSyncClient = favoritesCloudSyncClient,
                ) as T
            }
        }
    }
}
