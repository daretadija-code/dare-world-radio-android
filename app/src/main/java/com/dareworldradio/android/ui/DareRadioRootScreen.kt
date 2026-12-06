package com.dareworldradio.android.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dareworldradio.android.R
import com.dareworldradio.android.domain.catalog.XyuCountryOrganizer
import com.dareworldradio.android.data.update.ApkVerificationFailureReason
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecentStationEntry
import com.dareworldradio.android.domain.model.SearchScope
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import com.dareworldradio.android.ui.components.AddCustomStationDialog
import com.dareworldradio.android.ui.components.AppUpdateDialog
import com.dareworldradio.android.ui.components.MiniPlayerBar
import com.dareworldradio.android.ui.components.MoveFavoriteCategoryDialog
import com.dareworldradio.android.ui.components.NewFavoriteCategoryDialog
import com.dareworldradio.android.ui.components.NowPlayingDialog
import com.dareworldradio.android.ui.components.StationCard
import com.dareworldradio.android.ui.localization.ProvideAppLocale
import com.dareworldradio.android.ui.screens.SettingsScreen
import com.dareworldradio.android.ui.theme.DareWorldRadioTheme
import java.util.Locale

@Composable
fun DareRadioRootScreen(viewModel: RadioViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    ProvideAppLocale(language = settings.language) {
        DareWorldRadioTheme(
            themeMode = settings.themeMode,
            textScale = settings.textScale,
        ) {
            DareRadioScaffoldContent(viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DareRadioScaffoldContent(viewModel: RadioViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val favoriteCategories by viewModel.favoriteCategories.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val favoriteUuids by viewModel.favoriteUuids.collectAsStateWithLifecycle()
    val customStations by viewModel.customStations.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val filteredFavorites = remember(favorites, uiState.selectedFavoriteCategoryId) {
        val catId = uiState.selectedFavoriteCategoryId
        if (catId == null) favorites else favorites.filter { it.categoryId == catId }
    }
    val favoriteStations = remember(filteredFavorites) { filteredFavorites.map { it.toRadioStation() } }
    val recentStations = remember(recentHistory) { recentHistory.map { it.toRadioStation() } }

    val context = LocalContext.current
    val searchFocusRequester = remember { FocusRequester() }
    var pendingExportJson by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var askedNotificationPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Media3 playback continues regardless; granting enables shade/lock-screen controls on Android 13+. */ }

    fun ensureNotificationPermissionIfNeeded() {
        if (askedNotificationPermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            askedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val payload = pendingExportJson
        pendingExportJson = null
        if (uri == null || payload == null) return@rememberLauncherForActivityResult

        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(payload.second.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open output file")
        }.onSuccess {
            viewModel.postAnnouncement(
                context.getString(R.string.announce_export_success, payload.first)
            )
        }.onFailure { err ->
            viewModel.postAnnouncement(
                context.getString(R.string.announce_sync_error, err.localizedMessage ?: "I/O")
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: error("Cannot read selected file")
        }.onSuccess { json ->
            viewModel.importFavoritesJson(json) { result ->
                result.onSuccess { merged ->
                    viewModel.postAnnouncement(
                        context.getString(
                            R.string.announce_import_success,
                            merged.addedCount,
                            merged.updatedCount,
                        )
                    )
                }.onFailure { err ->
                    viewModel.postAnnouncement(
                        context.getString(R.string.announce_sync_error, err.localizedMessage ?: "JSON")
                    )
                }
            }
        }.onFailure { err ->
            viewModel.postAnnouncement(
                context.getString(R.string.announce_sync_error, err.localizedMessage ?: "I/O")
            )
        }
    }

    val importStationFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val fileName = resolveDisplayName(context, uri)
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: error("Cannot read selected file")
            fileName to content
        }.onSuccess { (fileName, content) ->
            viewModel.importStationsFromSourceFile(content, fileName) { result ->
                result.onSuccess { summary ->
                    val msg = when {
                        summary.totalFound == 0 -> context.getString(R.string.announce_station_file_empty)
                        summary.addedCount == 0 -> context.getString(
                            R.string.announce_station_file_all_duplicates,
                            summary.duplicateCount,
                        )
                        else -> context.getString(
                            R.string.announce_station_file_imported,
                            summary.addedCount,
                            summary.duplicateCount,
                        )
                    }
                    viewModel.postAnnouncement(msg)
                }.onFailure { err ->
                    viewModel.postAnnouncement(
                        context.getString(R.string.announce_station_file_error, err.localizedMessage ?: "Parse")
                    )
                }
            }
        }.onFailure { err ->
            viewModel.postAnnouncement(
                context.getString(R.string.announce_station_file_error, err.localizedMessage ?: "I/O")
            )
        }
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.retryInstallVerifiedApk(
            onInstallPermissionRequired = {
                viewModel.postAnnouncement(context.getString(R.string.announce_update_permission_required))
            },
            onInstallerLaunched = {
                viewModel.postAnnouncement(context.getString(R.string.announce_update_installer_opened))
            },
            onFailed = { detail ->
                viewModel.postAnnouncement(context.getString(R.string.announce_update_failed, detail))
            },
        )
    }

    fun copyStationUrl(station: RadioStation) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(station.name, station.effectiveStreamUrl))
        viewModel.postAnnouncement(context.getString(R.string.announce_url_copied))
    }

    fun toggleFavoriteWithAnnouncement(station: RadioStation) {
        viewModel.toggleFavorite(station) { nowFav ->
            val resId = if (nowFav) R.string.announce_favorite_added else R.string.announce_favorite_removed
            viewModel.postAnnouncement(context.getString(resId, station.name))
        }
    }

    fun activateStation(station: RadioStation, queue: List<RadioStation>) {
        ensureNotificationPermissionIfNeeded()
        viewModel.onStationActivated(station, queue)
    }

    fun exitAppCompletelyNow() {
        viewModel.exitApplicationCompletely()
        context.findHostActivity()?.finishAndRemoveTask()
    }

    LaunchedEffect(context) {
        viewModel.setOnBluetoothDisconnectStoppedAnnouncement {
            context.getString(R.string.announce_bluetooth_disconnect_stopped)
        }
        viewModel.triggerStartupUpdateCheck { release ->
            context.getString(R.string.announce_update_available, release.versionName)
        }
    }

    BackHandler(enabled = settings.exitBehavior == AppExitBehavior.STOP_ON_EXIT) {
        exitAppCompletelyNow()
    }

    val refreshDesc = stringResource(R.string.catalog_refresh_desc)
    val catalogLoadingDesc = stringResource(R.string.catalog_loading)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.isCtrlPressed) {
                    when (keyEvent.key) {
                        Key.P -> {
                            ensureNotificationPermissionIfNeeded()
                            viewModel.togglePlayStop()
                            true
                        }
                        Key.S -> {
                            viewModel.stopPlayback()
                            true
                        }
                        Key.F -> {
                            viewModel.selectDestination(AppDestination.SEARCH, requestSearchFocus = true)
                            true
                        }
                        Key.One -> {
                            viewModel.selectDestination(AppDestination.HOME)
                            true
                        }
                        Key.Two -> {
                            viewModel.selectDestination(AppDestination.SEARCH)
                            true
                        }
                        Key.Three -> {
                            viewModel.selectDestination(AppDestination.FAVORITES)
                            true
                        }
                        Key.Four -> {
                            viewModel.selectDestination(AppDestination.RECENT)
                            true
                        }
                        Key.Five -> {
                            viewModel.selectDestination(AppDestination.SETTINGS)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        modifier = Modifier.accessibleHeading(),
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            ensureNotificationPermissionIfNeeded()
                            viewModel.playRandomStation()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = stringResource(R.string.home_random_station_desc),
                        )
                    }
                    IconButton(
                        onClick = {
                            viewModel.refreshCatalogOnline { result ->
                                result.onSuccess { count ->
                                    viewModel.postAnnouncement(
                                        context.getString(R.string.catalog_refresh_success, count)
                                    )
                                }.onFailure { err ->
                                    viewModel.postAnnouncement(
                                        context.getString(
                                            R.string.catalog_refresh_error,
                                            err.localizedMessage ?: "Network",
                                        )
                                    )
                                }
                            }
                        },
                        enabled = !uiState.isRefreshingCatalog,
                        modifier = Modifier
                            .size(48.dp)
                            .accessibleFocusRing()
                            .semantics {
                                contentDescription = if (uiState.isRefreshingCatalog) {
                                    catalogLoadingDesc
                                } else {
                                    refreshDesc
                                }
                            },
                    ) {
                        if (uiState.isRefreshingCatalog) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                MiniPlayerBar(
                    playbackState = playbackState,
                    onOpenNowPlaying = viewModel::openNowPlayingDialog,
                    onPrevious = viewModel::playPreviousStation,
                    onTogglePlayStop = {
                        ensureNotificationPermissionIfNeeded()
                        viewModel.togglePlayStop()
                    },
                    onNext = viewModel::playNextStation,
                )
                HorizontalDivider()
                BottomNavBar(
                    currentDestination = uiState.currentDestination,
                    onSelectDestination = viewModel::selectDestination,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            if (uiState.liveAnnouncement.isNotBlank()) {
                key(uiState.announcementId) {
                    Text(
                        text = uiState.liveAnnouncement,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .politeLiveRegion(),
                    )
                }
            }

            when (uiState.currentDestination) {
                AppDestination.HOME -> HomeCatalogSection(
                    uiState = uiState,
                    playbackState = playbackState,
                    favoriteUuids = favoriteUuids,
                    talkBackVerbose = settings.talkBackVerbose,
                    onToggleExYu = viewModel::toggleExYuFilter,
                    onToggleDiaspora = viewModel::toggleDiasporaFilter,
                    onToggleRecentlyAdded = viewModel::toggleRecentlyAddedFilter,
                    onSelectContinent = viewModel::selectContinent,
                    onSelectCountry = viewModel::selectCountry,
                    onSelectCity = viewModel::selectCity,
                    onSelectGenre = viewModel::selectGenre,
                    onSelectCategory = viewModel::selectCategory,
                    onResetFilters = viewModel::resetBrowseFilters,
                    onStationActivated = { station -> activateStation(station, uiState.stations) },
                    onToggleFavorite = ::toggleFavoriteWithAnnouncement,
                    onCopyStreamUrl = ::copyStationUrl,
                )

                AppDestination.SEARCH -> SearchSection(
                    query = uiState.searchQuery,
                    scope = uiState.searchScope,
                    results = uiState.searchResults,
                    focusRequestCount = uiState.focusSearchRequestCount,
                    playbackState = playbackState,
                    favoriteUuids = favoriteUuids,
                    talkBackVerbose = settings.talkBackVerbose,
                    focusRequester = searchFocusRequester,
                    onQueryChanged = viewModel::onSearchQueryChanged,
                    onSearchClearedAnnouncement = {
                        viewModel.postAnnouncement(context.getString(R.string.search_cleared))
                    },
                    onScopeChanged = viewModel::onSearchScopeChanged,
                    onStationActivated = { station -> activateStation(station, uiState.searchResults) },
                    onToggleFavorite = ::toggleFavoriteWithAnnouncement,
                    onCopyStreamUrl = ::copyStationUrl,
                )

                AppDestination.FAVORITES -> FavoritesAndCustomSection(
                    categories = favoriteCategories,
                    selectedCategoryId = uiState.selectedFavoriteCategoryId,
                    favorites = favoriteStations,
                    customStations = customStations,
                    playbackState = playbackState,
                    favoriteUuids = favoriteUuids,
                    talkBackVerbose = settings.talkBackVerbose,
                    onSelectCategory = viewModel::selectFavoriteCategoryFilter,
                    onOpenNewCategory = viewModel::openNewCategoryDialog,
                    onDeleteCategory = { cat ->
                        viewModel.deleteFavoriteCategory(
                            cat,
                            context.getString(R.string.favorites_category_deleted, cat.name),
                        )
                    },
                    onOpenMoveCategory = viewModel::openMoveCategoryDialog,
                    onOpenAddCustom = viewModel::openAddCustomStationDialog,
                    onImportStationFile = {
                        importStationFileLauncher.launch(
                            arrayOf(
                                "text/plain",
                                "audio/x-mpegurl",
                                "application/vnd.apple.mpegurl",
                                "audio/x-scpls",
                                "application/octet-stream",
                                "*/*",
                            )
                        )
                    },
                    onDeleteCustom = { st ->
                        viewModel.deleteCustomStation(
                            st,
                            context.getString(R.string.announce_custom_deleted, st.name),
                        )
                    },
                    onStationActivated = { station, queue -> activateStation(station, queue) },
                    onToggleFavorite = ::toggleFavoriteWithAnnouncement,
                    onCopyStreamUrl = ::copyStationUrl,
                )

                AppDestination.RECENT -> RecentSection(
                    entries = recentHistory,
                    recentStations = recentStations,
                    historyEnabled = settings.saveListeningHistory,
                    playbackState = playbackState,
                    favoriteUuids = favoriteUuids,
                    talkBackVerbose = settings.talkBackVerbose,
                    onStationActivated = { station -> activateStation(station, recentStations) },
                    onToggleFavorite = ::toggleFavoriteWithAnnouncement,
                    onCopyStreamUrl = ::copyStationUrl,
                    onRequestClearHistory = viewModel::requestClearHistoryDialog,
                )

                AppDestination.SETTINGS -> SettingsScreen(
                    settings = settings,
                    catalogStats = uiState.catalogStats,
                    updateState = updateState,
                    isUpdatingCatalogOta = uiState.isUpdatingCatalogOta,
                    sleepTimerSelectedMinutes = playbackState.sleepTimerSelectedMinutes,
                    sleepTimerRemainingSec = playbackState.sleepTimerRemainingSec,
                    onSelectLanguage = { lang, label ->
                        val targetContext = createLocalizedContextFor(context, lang)
                        viewModel.setLanguage(
                            lang,
                            targetContext.getString(R.string.announce_language_changed, label),
                        )
                    },
                    onSelectTheme = viewModel::setThemeMode,
                    onSelectTextScale = viewModel::setTextScale,
                    onToggleAutoReconnect = viewModel::setAutoReconnect,
                    onToggleSaveHistory = viewModel::setSaveListeningHistory,
                    onToggleTalkBackVerbose = viewModel::setTalkBackVerbose,
                    onToggleStopOnBluetoothDisconnect = { enabled ->
                        val resId = if (enabled) {
                            R.string.announce_bluetooth_auto_stop_on
                        } else {
                            R.string.announce_bluetooth_auto_stop_off
                        }
                        viewModel.setStopOnBluetoothDisconnect(enabled, context.getString(resId))
                    },
                    onSelectExitBehavior = { behavior ->
                        val resId = when (behavior) {
                            AppExitBehavior.CONTINUE_IN_BACKGROUND -> R.string.announce_exit_continue_background
                            AppExitBehavior.STOP_ON_EXIT -> R.string.announce_exit_stop_completely
                        }
                        viewModel.setExitBehavior(behavior, context.getString(resId))
                    },
                    onExitAppNow = ::exitAppCompletelyNow,
                    onSelectSleepTimer = { mins ->
                        val announce = if (mins <= 0) {
                            context.getString(R.string.announce_sleep_timer_cancelled)
                        } else {
                            context.getString(R.string.announce_sleep_timer_set, mins)
                        }
                        viewModel.setSleepTimer(
                            minutes = mins,
                            announcement = announce,
                            finishedAnnouncement = context.getString(R.string.announce_sleep_timer_finished),
                        )
                    },
                    onToggleAutoUpdateCheck = { enabled ->
                        val resId = if (enabled) {
                            R.string.announce_auto_update_on
                        } else {
                            R.string.announce_auto_update_off
                        }
                        viewModel.setAutoUpdateCheckEnabled(enabled, context.getString(resId))
                    },
                    onCheckAppUpdatesNow = {
                        viewModel.checkAppUpdatesManually { result ->
                            result.onSuccess { outcome ->
                                if (outcome.isUpdateAvailable && outcome.latestStableRelease != null) {
                                    viewModel.postAnnouncement(
                                        context.getString(
                                            R.string.announce_update_available,
                                            outcome.latestStableRelease.versionName,
                                        )
                                    )
                                } else {
                                    viewModel.postAnnouncement(
                                        context.getString(
                                            R.string.announce_update_up_to_date,
                                            updateState.currentVersionName,
                                        )
                                    )
                                }
                            }.onFailure {
                                viewModel.postAnnouncement(
                                    context.getString(R.string.announce_update_check_failed)
                                )
                            }
                        }
                    },
                    onViewAppUpdateChangelog = viewModel::openAppUpdateDialog,
                    onUpdateCatalogOta = {
                        viewModel.updateCatalogOta { result ->
                            result.onSuccess { manifest ->
                                viewModel.postAnnouncement(
                                    context.getString(
                                        R.string.catalog_ota_success,
                                        manifest.catalogVersion,
                                        manifest.stationCount,
                                    )
                                )
                            }.onFailure { err ->
                                viewModel.postAnnouncement(
                                    context.getString(
                                        R.string.catalog_ota_error,
                                        err.localizedMessage ?: "Network",
                                    )
                                )
                            }
                        }
                    },
                    onExportFavorites = {
                        viewModel.exportFavoritesJson { result ->
                            result.onSuccess { pair ->
                                pendingExportJson = pair
                                exportLauncher.launch("dare_world_radio_favorites.json")
                            }.onFailure { err ->
                                viewModel.postAnnouncement(
                                    context.getString(R.string.announce_sync_error, err.localizedMessage ?: "Export")
                                )
                            }
                        }
                    },
                    onImportFavorites = {
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    },
                )
            }
        }
    }

    if (uiState.showNowPlayingDialog) {
        val currentUuid = playbackState.currentStation?.stationUuid
        NowPlayingDialog(
            playbackState = playbackState,
            isFavorite = currentUuid != null && favoriteUuids.contains(currentUuid),
            onPrevious = viewModel::playPreviousStation,
            onTogglePlayStop = viewModel::togglePlayStop,
            onNext = viewModel::playNextStation,
            onToggleFavorite = {
                playbackState.currentStation?.let(::toggleFavoriteWithAnnouncement)
            },
            onCopyStreamUrl = {
                playbackState.currentStation?.let(::copyStationUrl)
            },
            onDismiss = viewModel::closeNowPlayingDialog,
        )
    }

    if (uiState.showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissClearHistoryDialog,
            title = {
                Text(
                    text = stringResource(R.string.dialog_clear_history_title),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = { Text(stringResource(R.string.dialog_clear_history_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.confirmClearHistory(
                            context.getString(R.string.announce_history_cleared)
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissClearHistoryDialog,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
        )
    }

    if (uiState.showAddCustomStationDialog) {
        AddCustomStationDialog(
            onSave = { name, url, country, city, genre ->
                viewModel.addCustomStation(name, url, country, city, genre) { result ->
                    result.onSuccess { added ->
                        viewModel.postAnnouncement(
                            context.getString(R.string.announce_custom_added, added.name)
                        )
                    }.onFailure { err ->
                        viewModel.postAnnouncement(err.localizedMessage ?: "Invalid station")
                    }
                }
            },
            onDismiss = viewModel::dismissAddCustomStationDialog,
        )
    }

    if (uiState.showNewCategoryDialog) {
        NewFavoriteCategoryDialog(
            onCreate = { name ->
                viewModel.createFavoriteCategory(name) { created ->
                    viewModel.postAnnouncement(
                        context.getString(R.string.favorites_category_created, created.name)
                    )
                }
            },
            onDismiss = viewModel::dismissNewCategoryDialog,
        )
    }

    uiState.moveCategoryTargetStation?.let { targetStation ->
        val currentFav = favorites.firstOrNull { it.stationUuid == targetStation.stationUuid }
        MoveFavoriteCategoryDialog(
            station = targetStation,
            categories = favoriteCategories,
            currentCategoryId = currentFav?.categoryId,
            onSelectCategory = { cat ->
                viewModel.moveFavoriteToCategory(
                    station = targetStation,
                    category = cat,
                    announcement = context.getString(
                        R.string.favorites_moved_to_category,
                        targetStation.name,
                        cat.name,
                    ),
                )
            },
            onDismiss = viewModel::dismissMoveCategoryDialog,
        )
    }

    if (updateState.showUpdateDialog) {
        updateState.availableRelease?.let { release ->
            AppUpdateDialog(
                updateState = updateState,
                release = release,
                onOpenPlayStore = {
                    viewModel.openGooglePlayForUpdate()
                    viewModel.dismissAppUpdateDialog()
                },
                onUpdateNow = {
                    viewModel.startOrResumeAppUpdateDownload(
                        onStarted = {
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_download_started))
                        },
                        onMilestonePercent = { percent ->
                            viewModel.postAnnouncement(
                                context.getString(R.string.announce_update_download_progress, percent)
                            )
                        },
                        onDownloadCompleted = {
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_download_completed))
                        },
                        onVerifiedReady = {
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_verified_ok))
                        },
                        onVerificationFailed = { invalid ->
                            val reasonRes = when (invalid.reason) {
                                ApkVerificationFailureReason.SHA256_MISSING -> R.string.update_verify_err_sha_missing
                                ApkVerificationFailureReason.SHA256_MISMATCH -> R.string.update_verify_err_sha_mismatch
                                ApkVerificationFailureReason.FILE_MISSING_OR_EMPTY,
                                ApkVerificationFailureReason.APK_PARSE_FAILED -> R.string.update_verify_err_parse
                                ApkVerificationFailureReason.APPLICATION_ID_MISMATCH -> R.string.update_verify_err_appid
                                ApkVerificationFailureReason.VERSION_NOT_NEWER,
                                ApkVerificationFailureReason.VERSION_NAME_MISMATCH -> R.string.update_verify_err_version
                                ApkVerificationFailureReason.MIN_SDK_UNSUPPORTED -> R.string.update_verify_err_min_sdk
                                ApkVerificationFailureReason.ABI_INCOMPATIBLE -> R.string.update_verify_err_abi
                                ApkVerificationFailureReason.SIGNATURE_MISSING,
                                ApkVerificationFailureReason.SIGNATURE_MISMATCH -> R.string.update_verify_err_signature
                            }
                            viewModel.postAnnouncement(context.getString(reasonRes))
                        },
                        onInstallPermissionRequired = {
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_permission_required))
                        },
                        onInstallerLaunched = {
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_installer_opened))
                        },
                        onFailed = { detail ->
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_failed, detail))
                        },
                    )
                },
                onCancelDownload = {
                    viewModel.cancelAppUpdateDownload(
                        context.getString(R.string.announce_update_download_cancelled)
                    )
                },
                onOpenInstallPermissionSettings = {
                    viewModel.postAnnouncement(context.getString(R.string.announce_update_permission_required))
                    installPermissionLauncher.launch(viewModel.createUnknownSourcesSettingsIntent())
                },
                onInstallVerifiedApk = {
                    viewModel.retryInstallVerifiedApk(
                        onInstallPermissionRequired = {
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_permission_required))
                            installPermissionLauncher.launch(viewModel.createUnknownSourcesSettingsIntent())
                        },
                        onInstallerLaunched = {
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_installer_opened))
                        },
                        onFailed = { detail ->
                            viewModel.postAnnouncement(context.getString(R.string.announce_update_failed, detail))
                        },
                    )
                },
                onRemindLater = {
                    viewModel.remindMeLaterForUpdate(
                        context.getString(R.string.announce_update_remind_later)
                    )
                },
                onClose = viewModel::dismissAppUpdateDialog,
            )
        }
    }
}

private fun createLocalizedContextFor(context: Context, language: AppLanguage): Context {
    val locale = Locale.forLanguageTag(language.tag)
    val config = Configuration(context.resources.configuration).apply {
        setLocales(LocaleList(locale))
        setLayoutDirection(locale)
    }
    return context.createConfigurationContext(config)
}

@Composable
private fun HomeCatalogSection(
    uiState: RadioScreenState,
    playbackState: PlaybackUiState,
    favoriteUuids: Set<String>,
    talkBackVerbose: Boolean,
    onToggleExYu: () -> Unit,
    onToggleDiaspora: () -> Unit,
    onToggleRecentlyAdded: () -> Unit,
    onSelectContinent: (String?) -> Unit,
    onSelectCountry: (String?) -> Unit,
    onSelectCity: (String?) -> Unit,
    onSelectGenre: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onResetFilters: () -> Unit,
    onStationActivated: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onCopyStreamUrl: (RadioStation) -> Unit,
) {
    val selectedDesc = stringResource(R.string.state_selected)
    val notSelectedDesc = stringResource(R.string.state_not_selected)
    val filter = uiState.browseFilter

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_catalog_list"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        item(key = "home_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.home_heading),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.accessibleHeading(),
                )
                Text(
                    text = stringResource(
                        R.string.catalog_stats_summary,
                        uiState.catalogStats.totalStations,
                        uiState.catalogStats.countryCount,
                        uiState.catalogStats.cityCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                )

                // Quick shortcuts: All, Ex-YU, Newest, Reset filters
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        AccessibleChip(
                            label = stringResource(R.string.home_filter_all),
                            selected = filter.isEmpty,
                            selectedDesc = selectedDesc,
                            notSelectedDesc = notSelectedDesc,
                            onClick = onResetFilters,
                        )
                    }
                    item {
                        AccessibleChip(
                            label = stringResource(R.string.home_filter_exyu),
                            selected = filter.exYuOnly,
                            selectedDesc = selectedDesc,
                            notSelectedDesc = notSelectedDesc,
                            onClick = onToggleExYu,
                        )
                    }
                    item {
                        AccessibleChip(
                            label = stringResource(R.string.home_filter_diaspora),
                            selected = filter.diasporaOnly,
                            selectedDesc = selectedDesc,
                            notSelectedDesc = notSelectedDesc,
                            onClick = onToggleDiaspora,
                        )
                    }
                    item {
                        AccessibleChip(
                            label = stringResource(R.string.home_filter_recent_added),
                            selected = filter.recentlyAddedOnly,
                            selectedDesc = selectedDesc,
                            notSelectedDesc = notSelectedDesc,
                            onClick = onToggleRecentlyAdded,
                        )
                    }
                    if (!filter.isEmpty) {
                        item {
                            OutlinedButton(
                                onClick = onResetFilters,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.home_clear_filters))
                            }
                        }
                    }
                }
            }
        }

        // Continents row
        if (uiState.continents.isNotEmpty()) {
            item(key = "facet_continents") {
                FacetFilterRow(
                    title = stringResource(R.string.home_filter_continents),
                    items = uiState.continents.map { item ->
                        item.copy(label = localizedContinentLabel(item.key))
                    },
                    selectedKey = filter.continent,
                    selectedDesc = selectedDesc,
                    notSelectedDesc = notSelectedDesc,
                    onSelect = onSelectContinent,
                )
            }
        }

        // Countries row (XYU logical group first, followed alphabetically by all other countries with no repetition)
        if (uiState.countries.isNotEmpty()) {
            val primarySelectedCountryKey = if (filter.xyuGroupExpanded) {
                XyuCountryOrganizer.XYU_GROUP_KEY
            } else {
                filter.country
            }
            item(key = "facet_countries") {
                FacetFilterRow(
                    title = stringResource(R.string.home_filter_country_label),
                    items = uiState.countries,
                    selectedKey = primarySelectedCountryKey,
                    selectedDesc = selectedDesc,
                    notSelectedDesc = notSelectedDesc,
                    onSelect = onSelectCountry,
                )
            }
        }

        // XYU sub-countries row (exact fixed order: Serbia, Montenegro, Bosnia and Herzegovina, Slovenia, North Macedonia, Croatia)
        if (filter.xyuGroupExpanded && uiState.xyuCountries.isNotEmpty()) {
            item(key = "facet_xyu_countries") {
                FacetFilterRow(
                    title = stringResource(R.string.home_xyu_countries_label),
                    items = uiState.xyuCountries,
                    selectedKey = filter.country,
                    selectedDesc = selectedDesc,
                    notSelectedDesc = notSelectedDesc,
                    onSelect = onSelectCountry,
                )
            }
        }

        // Cities row (appears whenever a country is selected)
        if (uiState.cities.isNotEmpty()) {
            item(key = "facet_cities") {
                FacetFilterRow(
                    title = stringResource(R.string.home_filter_city_label),
                    items = uiState.cities,
                    selectedKey = filter.city,
                    selectedDesc = selectedDesc,
                    notSelectedDesc = notSelectedDesc,
                    onSelect = onSelectCity,
                )
            }
        }

        // Categories row
        if (uiState.categories.isNotEmpty()) {
            item(key = "facet_categories") {
                FacetFilterRow(
                    title = stringResource(R.string.home_filter_category_label),
                    items = uiState.categories,
                    selectedKey = filter.category,
                    selectedDesc = selectedDesc,
                    notSelectedDesc = notSelectedDesc,
                    onSelect = onSelectCategory,
                )
            }
        }

        // Genres row
        if (uiState.genres.isNotEmpty()) {
            item(key = "facet_genres") {
                FacetFilterRow(
                    title = stringResource(R.string.home_filter_genre_label),
                    items = uiState.genres,
                    selectedKey = filter.genre,
                    selectedDesc = selectedDesc,
                    notSelectedDesc = notSelectedDesc,
                    onSelect = onSelectGenre,
                )
            }
        }

        when {
            uiState.isCatalogLoading -> {
                item {
                    Row(
                        modifier = Modifier.padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text(
                            text = stringResource(R.string.catalog_loading),
                            modifier = Modifier.politeLiveRegion(),
                        )
                    }
                }
            }

            uiState.stations.isEmpty() -> {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.home_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.home_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            else -> {
                items(uiState.stations, key = { it.stationUuid }) { station ->
                    StationCard(
                        station = station,
                        playbackState = playbackState,
                        isFavorite = favoriteUuids.contains(station.stationUuid),
                        talkBackVerbose = talkBackVerbose,
                        onPlayOrStop = { onStationActivated(station) },
                        onToggleFavorite = { onToggleFavorite(station) },
                        onCopyStreamUrl = { onCopyStreamUrl(station) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FacetFilterRow(
    title: String,
    items: List<FacetItem>,
    selectedKey: String?,
    selectedDesc: String,
    notSelectedDesc: String,
    onSelect: (String?) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .padding(bottom = 2.dp)
                .accessibleHeading(),
        )
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { paneTitle = title },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp),
        ) {
            items(items, key = { it.key }) { item ->
                val isSelected = selectedKey == item.key
                AccessibleChip(
                    label = "${item.label} (${item.count})",
                    selected = isSelected,
                    selectedDesc = selectedDesc,
                    notSelectedDesc = notSelectedDesc,
                    onClick = { onSelect(item.key) },
                )
            }
        }
    }
}

@Composable
private fun AccessibleChip(
    label: String,
    selected: Boolean,
    selectedDesc: String,
    notSelectedDesc: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier
            .heightIn(min = 48.dp)
            .accessibleFocusRing()
            .semantics {
                stateDescription = if (selected) selectedDesc else notSelectedDesc
            },
    )
}

@Composable
private fun localizedContinentLabel(key: String): String = when (key) {
    "Europe" -> stringResource(R.string.continent_europe)
    "NorthAmerica" -> stringResource(R.string.continent_north_america)
    "SouthAmerica" -> stringResource(R.string.continent_south_america)
    "Asia" -> stringResource(R.string.continent_asia)
    "Africa" -> stringResource(R.string.continent_africa)
    "Oceania" -> stringResource(R.string.continent_oceania)
    else -> stringResource(R.string.continent_other)
}

@Composable
private fun SearchSection(
    query: String,
    scope: SearchScope,
    results: List<RadioStation>,
    focusRequestCount: Int,
    playbackState: PlaybackUiState,
    favoriteUuids: Set<String>,
    talkBackVerbose: Boolean,
    focusRequester: FocusRequester,
    onQueryChanged: (String) -> Unit,
    onSearchClearedAnnouncement: () -> Unit,
    onScopeChanged: (SearchScope) -> Unit,
    onStationActivated: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onCopyStreamUrl: (RadioStation) -> Unit,
) {
    // Keep TextFieldValue synchronously in Compose state so Backspace, Delete, caret movement,
    // and single-character editing never conflict with asynchronous StateFlow search updates.
    var textFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(text = query, selection = TextRange(query.length)))
    }
    LaunchedEffect(query) {
        if (query != textFieldValue.text) {
            textFieldValue = TextFieldValue(text = query, selection = TextRange(query.length))
        }
    }

    LaunchedEffect(focusRequestCount) {
        if (focusRequestCount > 0) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val searchFieldDesc = stringResource(R.string.search_field_label)
    val selectedDesc = stringResource(R.string.state_selected)
    val notSelectedDesc = stringResource(R.string.state_not_selected)

    Text(
        text = stringResource(R.string.search_heading),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier
            .padding(bottom = 8.dp)
            .accessibleHeading(),
    )

    OutlinedTextField(
        value = textFieldValue,
        onValueChange = { updated ->
            val textChanged = updated.text != textFieldValue.text
            textFieldValue = updated
            if (textChanged) {
                onQueryChanged(updated.text)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag("search_input_field")
            .semantics { contentDescription = searchFieldDesc },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = { onQueryChanged(textFieldValue.text) },
        ),
        label = { Text(stringResource(R.string.search_placeholder)) },
        trailingIcon = {
            if (textFieldValue.text.isNotEmpty()) {
                IconButton(
                    onClick = {
                        textFieldValue = TextFieldValue(text = "", selection = TextRange.Zero)
                        onQueryChanged("")
                        onSearchClearedAnnouncement()
                        runCatching { focusRequester.requestFocus() }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("search_clear_button")
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = stringResource(R.string.search_clear),
                    )
                }
            }
        },
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = stringResource(R.string.search_scope_heading),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .padding(bottom = 4.dp)
            .accessibleHeading(),
    )

    val scopes = listOf(
        SearchScope.ALL to R.string.search_scope_all,
        SearchScope.NAME to R.string.search_scope_name,
        SearchScope.COUNTRY to R.string.search_scope_country,
        SearchScope.CITY to R.string.search_scope_city,
        SearchScope.GENRE to R.string.search_scope_genre,
    )

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(scopes, key = { it.first.name }) { (itemScope, labelRes) ->
            AccessibleChip(
                label = stringResource(labelRes),
                selected = scope == itemScope,
                selectedDesc = selectedDesc,
                notSelectedDesc = notSelectedDesc,
                onClick = { onScopeChanged(itemScope) },
            )
        }
    }

    when {
        query.isBlank() -> {
            Text(
                text = stringResource(R.string.search_prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        results.isEmpty() -> {
            Text(
                text = stringResource(R.string.search_empty_results),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.politeLiveRegion(),
            )
        }

        else -> {
            Text(
                text = stringResource(R.string.search_results_count, results.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .politeLiveRegion(),
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(results, key = { it.stationUuid }) { station ->
                    StationCard(
                        station = station,
                        playbackState = playbackState,
                        isFavorite = favoriteUuids.contains(station.stationUuid),
                        talkBackVerbose = talkBackVerbose,
                        onPlayOrStop = { onStationActivated(station) },
                        onToggleFavorite = { onToggleFavorite(station) },
                        onCopyStreamUrl = { onCopyStreamUrl(station) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoritesAndCustomSection(
    categories: List<FavoriteCategory>,
    selectedCategoryId: String?,
    favorites: List<RadioStation>,
    customStations: List<RadioStation>,
    playbackState: PlaybackUiState,
    favoriteUuids: Set<String>,
    talkBackVerbose: Boolean,
    onSelectCategory: (String?) -> Unit,
    onOpenNewCategory: () -> Unit,
    onDeleteCategory: (FavoriteCategory) -> Unit,
    onOpenMoveCategory: (RadioStation) -> Unit,
    onOpenAddCustom: () -> Unit,
    onImportStationFile: () -> Unit,
    onDeleteCustom: (RadioStation) -> Unit,
    onStationActivated: (RadioStation, List<RadioStation>) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onCopyStreamUrl: (RadioStation) -> Unit,
) {
    val selectedDesc = stringResource(R.string.state_selected)
    val notSelectedDesc = stringResource(R.string.state_not_selected)
    val newCatDesc = stringResource(R.string.favorites_new_category_desc)
    val addCustomDesc = stringResource(R.string.action_add_custom_station_desc)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.favorites_heading),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.accessibleHeading(),
            )
            Text(
                text = stringResource(R.string.favorites_count, favorites.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )

            // Action row: New category + Add custom station
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenNewCategory,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing()
                        .semantics { contentDescription = newCatDesc },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text(stringResource(R.string.favorites_new_category))
                }
                OutlinedButton(
                    onClick = onOpenAddCustom,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing()
                        .semantics { contentDescription = addCustomDesc },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text(stringResource(R.string.action_add_custom_station))
                }
            }

            val importFileDesc = stringResource(R.string.action_import_station_file_desc)
            OutlinedButton(
                onClick = onImportStationFile,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .heightIn(min = 48.dp)
                    .testTag("action_import_station_file")
                    .accessibleFocusRing()
                    .semantics { contentDescription = importFileDesc },
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.action_import_station_file))
            }

            // Favorite categories filter chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    AccessibleChip(
                        label = stringResource(R.string.favorites_all_categories),
                        selected = selectedCategoryId == null,
                        selectedDesc = selectedDesc,
                        notSelectedDesc = notSelectedDesc,
                        onClick = { onSelectCategory(null) },
                    )
                }
                items(categories, key = { it.id }) { cat ->
                    AccessibleChip(
                        label = cat.name,
                        selected = selectedCategoryId == cat.id,
                        selectedDesc = selectedDesc,
                        notSelectedDesc = notSelectedDesc,
                        onClick = { onSelectCategory(cat.id) },
                    )
                }
            }

            // Optional delete button for active custom category (never deletes 'default')
            val activeCustomCategory = categories.firstOrNull {
                it.id == selectedCategoryId && it.id != FavoriteStation.DEFAULT_CATEGORY_ID
            }
            if (activeCustomCategory != null) {
                OutlinedButton(
                    onClick = { onDeleteCategory(activeCustomCategory) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.favorites_category_delete, activeCustomCategory.name))
                }
            }
        }

        if (favorites.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.favorites_empty),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            items(favorites, key = { "fav_${it.stationUuid}" }) { station ->
                StationCard(
                    station = station,
                    playbackState = playbackState,
                    isFavorite = true,
                    talkBackVerbose = talkBackVerbose,
                    onPlayOrStop = { onStationActivated(station, favorites) },
                    onToggleFavorite = { onToggleFavorite(station) },
                    onCopyStreamUrl = { onCopyStreamUrl(station) },
                    onMoveCategory = if (categories.size > 1) {
                        { onOpenMoveCategory(station) }
                    } else {
                        null
                    },
                )
            }
        }

        // My Custom Stations section
        if (customStations.isNotEmpty()) {
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = stringResource(R.string.custom_stations_heading, customStations.size),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.accessibleHeading(),
                )
            }
            items(customStations, key = { "custom_${it.stationUuid}" }) { station ->
                StationCard(
                    station = station,
                    playbackState = playbackState,
                    isFavorite = favoriteUuids.contains(station.stationUuid),
                    talkBackVerbose = talkBackVerbose,
                    onPlayOrStop = { onStationActivated(station, customStations) },
                    onToggleFavorite = { onToggleFavorite(station) },
                    onCopyStreamUrl = { onCopyStreamUrl(station) },
                    onDeleteCustom = { onDeleteCustom(station) },
                )
            }
        }
    }
}

@Composable
private fun RecentSection(
    entries: List<RecentStationEntry>,
    recentStations: List<RadioStation>,
    historyEnabled: Boolean,
    playbackState: PlaybackUiState,
    favoriteUuids: Set<String>,
    talkBackVerbose: Boolean,
    onStationActivated: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onCopyStreamUrl: (RadioStation) -> Unit,
    onRequestClearHistory: () -> Unit,
) {
    val clearDesc = stringResource(R.string.action_clear_history_desc)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.recent_heading),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier
                .weight(1f)
                .accessibleHeading(),
        )
        if (entries.isNotEmpty()) {
            OutlinedButton(
                onClick = onRequestClearHistory,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing()
                    .semantics { contentDescription = clearDesc },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(stringResource(R.string.action_clear_history))
            }
        }
    }

    if (!historyEnabled) {
        Text(
            text = stringResource(R.string.recent_history_disabled),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }

    if (entries.isEmpty()) {
        Text(
            text = stringResource(R.string.recent_empty),
            style = MaterialTheme.typography.bodyLarge,
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(recentStations, key = { it.stationUuid }) { station ->
                StationCard(
                    station = station,
                    playbackState = playbackState,
                    isFavorite = favoriteUuids.contains(station.stationUuid),
                    talkBackVerbose = talkBackVerbose,
                    onPlayOrStop = { onStationActivated(station) },
                    onToggleFavorite = { onToggleFavorite(station) },
                    onCopyStreamUrl = { onCopyStreamUrl(station) },
                )
            }
        }
    }
}

@Composable
private fun BottomNavBar(
    currentDestination: AppDestination,
    onSelectDestination: (AppDestination) -> Unit,
) {
    val navBarLabel = stringResource(R.string.nav_bar_label)
    NavigationBar(
        modifier = Modifier.semantics { paneTitle = navBarLabel },
    ) {
        NavigationBarItem(
            selected = currentDestination == AppDestination.HOME,
            onClick = { onSelectDestination(AppDestination.HOME) },
            icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_home)) },
        )
        NavigationBarItem(
            selected = currentDestination == AppDestination.SEARCH,
            onClick = { onSelectDestination(AppDestination.SEARCH) },
            icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_search)) },
        )
        NavigationBarItem(
            selected = currentDestination == AppDestination.FAVORITES,
            onClick = { onSelectDestination(AppDestination.FAVORITES) },
            icon = { Icon(Icons.Rounded.Favorite, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_favorites)) },
        )
        NavigationBarItem(
            selected = currentDestination == AppDestination.RECENT,
            onClick = { onSelectDestination(AppDestination.RECENT) },
            icon = { Icon(Icons.Rounded.History, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_recent)) },
        )
        NavigationBarItem(
            selected = currentDestination == AppDestination.SETTINGS,
            onClick = { onSelectDestination(AppDestination.SETTINGS) },
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_settings)) },
        )
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && !c.isNull(idx)) {
                    val name = c.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
    }
    return uri.lastPathSegment.orEmpty().substringAfterLast('/')
}
