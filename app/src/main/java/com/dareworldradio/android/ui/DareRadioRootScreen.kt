// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui

import com.dareworldradio.android.ui.localization.effectiveTag
import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dareworldradio.android.IncomingImportRequest
import com.dareworldradio.android.R
import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.history.VersionReleaseRecord
import com.dareworldradio.android.data.update.ApkVerificationFailureReason
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.CatalogScope
import com.dareworldradio.android.domain.model.DeletedFavoriteEntry
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteSortMode
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.PlaybackStatus
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecentStationEntry
import com.dareworldradio.android.domain.model.SearchScope
import com.dareworldradio.android.domain.model.StationSortOrder
import com.dareworldradio.android.domain.search.TextNormalizer
import com.dareworldradio.android.domain.sync.FavoritesUniversalImporter
import com.dareworldradio.android.ui.accessibility.PluralFormatter
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.share.StationShareHelper
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.assertiveLiveRegion
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import com.dareworldradio.android.ui.components.AddCustomStationDialog
import com.dareworldradio.android.ui.components.AppUpdateDialog
import com.dareworldradio.android.ui.components.LocalAdminDeleteStationHandler
import com.dareworldradio.android.ui.components.MiniPlayerBar
import com.dareworldradio.android.ui.components.MoveFavoriteCategoryDialog
import com.dareworldradio.android.ui.components.NewFavoriteCategoryDialog
import com.dareworldradio.android.ui.components.NowPlayingDialog
import com.dareworldradio.android.ui.components.StationCard
import com.dareworldradio.android.ui.components.StationCardLabels
import com.dareworldradio.android.ui.components.SubmitStationDialog
import com.dareworldradio.android.ui.components.FavoritesCloudSyncDialog
import com.dareworldradio.android.ui.components.rememberStationCardLabels
import com.dareworldradio.android.ui.localization.ProvideAppLocale
import com.dareworldradio.android.ui.screens.SettingsScreen
import com.dareworldradio.android.ui.theme.DareWorldRadioTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun DareRadioRootScreen(
    viewModel: RadioViewModel,
    incomingImportRequest: IncomingImportRequest? = null,
    onConsumeIncomingImport: () -> Unit = {},
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    // Phone language may change while Automatic is active (Activity is recreated, ViewModel survives).
    val effectiveLanguageTag = settings.language.effectiveTag()
    androidx.compose.runtime.LaunchedEffect(effectiveLanguageTag) {
        viewModel.refreshLocalizedCatalogLabels(effectiveLanguageTag)
    }

    ProvideAppLocale(language = settings.language) {
        DareWorldRadioTheme(
            themeMode = settings.themeMode,
            textScale = settings.textScale,
        ) {
            DareRadioScaffoldContent(
                viewModel = viewModel,
                incomingImportRequest = incomingImportRequest,
                onConsumeIncomingImport = onConsumeIncomingImport,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DareRadioScaffoldContent(
    viewModel: RadioViewModel,
    incomingImportRequest: IncomingImportRequest? = null,
    onConsumeIncomingImport: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val favoriteCategories by viewModel.favoriteCategories.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val favoriteUuids by viewModel.favoriteUuids.collectAsStateWithLifecycle()
    val customStations by viewModel.customStations.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val deletedFavorites by viewModel.deletedFavorites.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val recordingPlaybackState by viewModel.recordingPlaybackState.collectAsStateWithLifecycle()
    val savedRecordings by viewModel.savedRecordings.collectAsStateWithLifecycle()
    val isLoadingSavedRecordings by viewModel.isLoadingSavedRecordings.collectAsStateWithLifecycle()
    val scheduledRecordingConfig by viewModel.scheduledRecordingConfig.collectAsStateWithLifecycle()
    val scheduledRecordings by viewModel.scheduledRecordings.collectAsStateWithLifecycle()
    val alarmConfig by viewModel.alarmConfig.collectAsStateWithLifecycle()
    val alarmRingingState by viewModel.alarmRingingState.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()

    val stationCardLabels = rememberStationCardLabels()

    // Extract ONLY primitive playback fields for list sections so 1-second timer ticks & ICY updates
    // NEVER recompose any StationCard in the LazyColumn!
    val currentPlayingUuid = playbackState.currentStation?.stationUuid
    val currentPlaybackStatus = playbackState.status

    val favoriteNormalizedUrls = remember(favorites) {
        favorites.mapNotNull { fav ->
            FavoritesUniversalImporter.normalizeStreamUrlKey(fav.snapshotUrl).takeIf { it.isNotEmpty() }
        }.toSet()
    }

    val isStationFav: (RadioStation) -> Boolean = remember(favoriteUuids, favoriteNormalizedUrls) {
        { station: RadioStation ->
            if (favoriteUuids.contains(station.stationUuid)) {
                true
            } else {
                val norm = FavoritesUniversalImporter.normalizeStreamUrlKey(station.effectiveStreamUrl)
                norm.isNotEmpty() && favoriteNormalizedUrls.contains(norm)
            }
        }
    }

    val filteredFavorites = remember(favorites, uiState.selectedFavoriteCategoryId, settings.favoriteSortMode) {
        val catId = uiState.selectedFavoriteCategoryId
        val scoped = if (catId == null) favorites else favorites.filter { it.categoryId == catId }
        TextNormalizer.sortFavorites(scoped, settings.favoriteSortMode)
    }
    val favoriteStations = remember(filteredFavorites) { filteredFavorites.map { it.toRadioStation() } }
    val recentStations = remember(recentHistory) { recentHistory.map { it.toRadioStation() } }

    // Hoisted LazyListStates preserve scroll position & TalkBack focus across tabs
    val homeListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val favoritesListState = rememberLazyListState()
    val recentListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val context = LocalContext.current
    val hostView = LocalView.current
    val versionHistory = remember(context) { VersionHistoryRepository.loadFromAssets(context) }
    val latestReleaseRecord = versionHistory.firstOrNull()
    val searchFocusRequester = remember { FocusRequester() }
    var pendingExportJson by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var pendingExportCsv by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var askedNotificationPermission by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshAdminAuthState(context)
    }

    LaunchedEffect(uiState.announcementId) {
        if (uiState.announcementId > 0L && uiState.liveAnnouncement.isNotBlank()) {
            @Suppress("DEPRECATION")
            hostView.announceForAccessibility(uiState.liveAnnouncement)
        }
    }

    LaunchedEffect(playbackState.status, playbackState.errorMessage, playbackState.currentStation?.stationUuid) {
        // 4.3.5: "Notify on stream error" setting controls the spoken TalkBack error announcement.
        if (playbackState.status == PlaybackStatus.ERROR && settings.notifyOnStreamError) {
            val stationName = playbackState.currentStation?.name.orEmpty()
            val reason = playbackState.errorMessage.orEmpty()
            val errorAnnouncement = context.getString(
                R.string.state_error,
                reason.ifBlank { stationName.ifBlank { "Stream unavailable" } },
            )
            @Suppress("DEPRECATION")
            hostView.announceForAccessibility(errorAnnouncement)
        }
    }

    LaunchedEffect(uiState.scrollToTopTick) {
        if (uiState.scrollToTopTick > 0L) {
            when (uiState.currentDestination) {
                AppDestination.HOME -> homeListState.scrollToItem(0)
                AppDestination.SEARCH -> searchListState.scrollToItem(0)
                AppDestination.FAVORITES -> favoritesListState.scrollToItem(0)
                AppDestination.RECENT -> recentListState.scrollToItem(0)
                AppDestination.SETTINGS -> Unit
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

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
        contract = ActivityResultContracts.CreateDocument("*/*"),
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

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val payload = pendingExportCsv
        pendingExportCsv = null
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
        coroutineScope.launch {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val fileName = resolveDisplayName(context, uri)
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Cannot read selected file")
                    fileName to com.dareworldradio.android.data.playlist.StationSourceFileParser.decodeBytes(bytes)
                }
            }.onSuccess { (fileName, content) ->
                viewModel.previewImportFavorites(
                    content = content,
                    fileName = fileName,
                    onNoNewStations = { preview ->
                        viewModel.postAnnouncement(
                            context.getString(
                                R.string.favorites_import_none_new,
                                preview.duplicateCount,
                                preview.invalidUrlCount,
                            )
                        )
                    },
                    onError = { err ->
                        viewModel.postAnnouncement(
                            context.getString(R.string.announce_sync_error, err.localizedMessage ?: "Parse")
                        )
                    },
                )
            }.onFailure { err ->
                viewModel.postAnnouncement(
                    context.getString(R.string.announce_sync_error, err.localizedMessage ?: "I/O")
                )
            }
        }
    }

    val recordingFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        viewModel.setRecordingFolderUri(uri.toString())
        viewModel.postAnnouncement(
            context.getString(R.string.recording_folder_label, uri.lastPathSegment ?: uri.toString())
        )
    }

    val importStationFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val fileName = resolveDisplayName(context, uri)
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Cannot read selected file")
                    fileName to com.dareworldradio.android.data.playlist.StationSourceFileParser.decodeBytes(bytes)
                }
            }.onSuccess { (fileName, content) ->
                viewModel.previewStationsFromSourceFile(
                    content = content,
                    fileName = fileName,
                    onNoNewStations = { preview ->
                        val msg = if (preview.totalFound == 0) {
                            context.getString(R.string.announce_station_file_empty)
                        } else {
                            context.getString(
                                R.string.announce_station_file_all_duplicates,
                                preview.duplicateStations.size,
                            )
                        }
                        viewModel.postAnnouncement(msg)
                    },
                    onError = { err ->
                        viewModel.postAnnouncement(
                            context.getString(R.string.announce_station_file_error, err.localizedMessage ?: "Parse")
                        )
                    },
                )
            }.onFailure { err ->
                viewModel.postAnnouncement(
                    context.getString(R.string.announce_station_file_error, err.localizedMessage ?: "I/O")
                )
            }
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

    val copyStationUrl: (RadioStation) -> Unit = remember(context, viewModel) {
        { station: RadioStation ->
            val copied = com.dareworldradio.android.ui.share.StreamUrlCopyHelper.copyToClipboard(context, station)
            val msg = if (copied != null) {
                if (station.name.isNotBlank()) {
                    context.getString(R.string.announce_url_copied_station, station.name)
                } else {
                    context.getString(R.string.announce_url_copied)
                }
            } else {
                context.getString(R.string.announce_url_unavailable)
            }
            viewModel.postAnnouncement(msg)
        }
    }

    val requestFavoriteToggle: (RadioStation) -> Unit = remember(context, viewModel) {
        { station: RadioStation ->
            viewModel.onFavoriteActionRequested(
                station = station,
                onAdded = {
                    viewModel.postAnnouncement(context.getString(R.string.announce_favorite_added, station.name))
                },
                onBulkAdded = { added, alreadyExisted ->
                    val msg = if (alreadyExisted > 0) {
                        context.getString(R.string.bulk_announce_added_with_existing, added, alreadyExisted)
                    } else {
                        context.getString(R.string.bulk_announce_added, added)
                    }
                    viewModel.postAnnouncement(msg)
                },
            )
        }
    }

    fun activateStation(station: RadioStation, queue: List<RadioStation>) {
        ensureNotificationPermissionIfNeeded()
        viewModel.onStationActivated(station, queue)
    }

    val onActivateHomeStation: (RadioStation) -> Unit = remember(uiState.stations) {
        { station: RadioStation -> activateStation(station, uiState.stations) }
    }
    val onActivateSearchStation: (RadioStation) -> Unit = remember(uiState.searchResults) {
        { station: RadioStation -> activateStation(station, uiState.searchResults) }
    }
    val onActivateRecentStation: (RadioStation) -> Unit = remember(recentStations) {
        { station: RadioStation -> activateStation(station, recentStations) }
    }
    val onActivateFavoriteStation: (RadioStation) -> Unit = remember(viewModel) {
        { station: RadioStation ->
            ensureNotificationPermissionIfNeeded()
            viewModel.onFavoriteStationActivated(station)
        }
    }

    val checkedUuids = remember(uiState.checkedStations) { uiState.checkedStations.keys }
    val onToggleStationChecked: (RadioStation) -> Unit = remember(context, viewModel) {
        { station: RadioStation ->
            viewModel.toggleStationChecked(station) { isChecked, total ->
                val resId = if (isChecked) {
                    R.string.bulk_announce_checked
                } else {
                    R.string.bulk_announce_unchecked
                }
                context.getString(resId, station.name, total)
            }
        }
    }
    val visibleStationsForCurrentTab: List<RadioStation> = when (uiState.currentDestination) {
        AppDestination.HOME -> uiState.stations
        AppDestination.SEARCH -> uiState.searchResults
        AppDestination.FAVORITES -> favoriteStations + customStations
        AppDestination.RECENT -> recentStations
        AppDestination.SETTINGS -> emptyList()
    }
    val onSelectAllVisible: () -> Unit = remember(visibleStationsForCurrentTab, context, viewModel) {
        {
            viewModel.selectAllStations(visibleStationsForCurrentTab) { total ->
                context.getString(R.string.bulk_announce_selected_all, total)
            }
        }
    }
    val onClearStationSelection: () -> Unit = remember(context, viewModel) {
        {
            viewModel.clearStationSelection(context.getString(R.string.bulk_announce_cleared))
        }
    }
    val onBulkAddCheckedToFavorites: () -> Unit = remember(context, viewModel) {
        {
            viewModel.bulkAddCheckedToFavorites { added, alreadyExisted ->
                if (alreadyExisted > 0) {
                    context.getString(R.string.bulk_announce_added_with_existing, added, alreadyExisted)
                } else {
                    context.getString(R.string.bulk_announce_added, added)
                }
            }
        }
    }
    val onBulkRemoveCheckedFromFavorites: () -> Unit = remember(context, viewModel) {
        {
            viewModel.requestBulkRemoveFavoritesDialog(
                context.getString(R.string.bulk_announce_none_in_favorites)
            )
        }
    }

    fun toggleRecordingForStation(station: RadioStation?, customName: String = "") {
        if (recordingState.isSessionActive) {
            val savedName = recordingState.lastSavedFileName.ifBlank { recordingState.currentFileName }
            viewModel.stopRecording(context)
            if (savedName.isNotBlank()) {
                viewModel.postAnnouncement(context.getString(R.string.recording_saved_announce, savedName))
            }
        } else if (station != null) {
            ensureNotificationPermissionIfNeeded()
            viewModel.startRecording(context, station, customName)
            viewModel.postAnnouncement(context.getString(R.string.recording_notification_title, station.name))
        }
    }

    LaunchedEffect(recordingState.tracksSavedCount, recordingState.currentFileName) {
        if (recordingState.isRecording &&
            recordingState.mode == com.dareworldradio.android.domain.model.RecordingMode.SPLIT_BY_TRACK &&
            recordingState.tracksSavedCount > 0 &&
            recordingState.currentFileName.isNotBlank()
        ) {
            viewModel.postAnnouncement(
                context.getString(R.string.recording_track_split_announce, recordingState.currentFileName)
            )
        }
    }

    fun exitAppCompletelyNow() {
        viewModel.exitApplicationCompletely()
        context.findHostActivity()?.finishAndRemoveTask()
    }

    LaunchedEffect(incomingImportRequest?.id) {
        val req = incomingImportRequest ?: return@LaunchedEffect
        onConsumeIncomingImport()
        if (req.uri != null && StationShareHelper.DEEP_LINK_SCHEME.equals(req.uri.scheme, ignoreCase = true)) {
            val sharedStation = StationShareHelper.parseDeepLink(req.uri.toString())
            if (sharedStation != null) {
                viewModel.onStationActivated(sharedStation, listOf(sharedStation))
                viewModel.postAnnouncement(context.getString(R.string.announce_shared_station_opened, sharedStation.name))
            }
            return@LaunchedEffect
        }
        runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                when {
                    req.uri != null -> {
                        val fileName = resolveDisplayName(context, req.uri)
                        val bytes = context.contentResolver.openInputStream(req.uri)?.use { it.readBytes() }
                            ?: error("Cannot read shared file")
                        fileName to com.dareworldradio.android.data.playlist.StationSourceFileParser.decodeBytes(bytes)
                    }
                    !req.sharedText.isNullOrBlank() -> "shared.txt" to req.sharedText
                    else -> error("Empty import")
                }
            }
        }.onSuccess { (fileName, content) ->
            viewModel.previewStationsFromSourceFile(
                content = content,
                fileName = fileName,
                onNoNewStations = { preview ->
                    val msg = if (preview.totalFound == 0) {
                        context.getString(R.string.announce_station_file_empty)
                    } else {
                        context.getString(
                            R.string.announce_station_file_all_duplicates,
                            preview.duplicateStations.size,
                        )
                    }
                    viewModel.postAnnouncement(msg)
                },
                onError = { err ->
                    viewModel.postAnnouncement(
                        context.getString(R.string.announce_station_file_error, err.localizedMessage ?: "Parse")
                    )
                },
            )
        }.onFailure { err ->
            viewModel.postAnnouncement(
                context.getString(R.string.announce_station_file_error, err.localizedMessage ?: "I/O")
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.triggerStartupUpdateCheck { release ->
                    context.getString(R.string.announce_update_available, release.versionName)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(context) {
        viewModel.setOnBluetoothDisconnectStoppedAnnouncement {
            context.getString(R.string.announce_bluetooth_disconnect_stopped)
        }
        viewModel.triggerStartupUpdateCheck { release ->
            context.getString(R.string.announce_update_available, release.versionName)
        }
    }

    BackHandler(enabled = uiState.currentDestination == AppDestination.HOME && uiState.canNavigateFolderBack) {
        viewModel.navigateCatalogBack()
    }

    BackHandler(
        enabled = !(uiState.currentDestination == AppDestination.HOME && uiState.canNavigateFolderBack) &&
            settings.exitBehavior == AppExitBehavior.STOP_ON_EXIT,
    ) {
        exitAppCompletelyNow()
    }

    val refreshDesc = stringResource(R.string.catalog_refresh_desc)
    val catalogLoadingDesc = stringResource(R.string.catalog_loading)
    val activeStationForTools = playbackState.currentStation
        ?: favoriteStations.firstOrNull()
        ?: uiState.stations.firstOrNull()
    val activeFavoriteForMenu = remember(favoriteStations, playbackState.currentStation, checkedUuids) {
        favoriteStations.firstOrNull { it.stationUuid in checkedUuids }
            ?: favoriteStations.firstOrNull { it.stationUuid == playbackState.currentStation?.stationUuid }
            ?: favoriteStations.firstOrNull()
    }
    var topBarFavoritesMenuExpanded by remember { mutableStateOf(false) }

    CompositionLocalProvider(
        LocalAdminDeleteStationHandler provides if (uiState.isAdminAuthenticated) {
            viewModel::requestAdminDeleteStation
        } else {
            null
        }
    ) {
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
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0C2256)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                    contentDescription = null,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.app_name),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.accessibleHeading(),
                            )
                        }
                    },
                actions = {
                    IconButton(
                        onClick = viewModel::openRecordingHubScreen,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("topbar_recordings_button")
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FiberManualRecord,
                            contentDescription = if (recordingState.isSessionActive) {
                                stringResource(R.string.topbar_recordings_active_desc)
                            } else {
                                stringResource(R.string.topbar_recordings_section)
                            },
                            tint = if (recordingState.isRecording) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                    IconButton(
                        onClick = viewModel::openEqualizerScreen,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("topbar_equalizer_button")
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = stringResource(R.string.eq_heading),
                        )
                    }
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
                    if (uiState.currentDestination == AppDestination.FAVORITES) {
                        val menuTarget = activeFavoriteForMenu
                        val targetIdx = if (menuTarget != null) favoriteStations.indexOfFirst { it.stationUuid == menuTarget.stationUuid } else -1
                        Box {
                            IconButton(
                                onClick = { if (menuTarget != null) topBarFavoritesMenuExpanded = true },
                                enabled = menuTarget != null,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("topbar_favorites_menu_button")
                                    .accessibleFocusRing(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = if (menuTarget != null) {
                                        stringResource(R.string.favorites_topbar_menu_desc, menuTarget.name)
                                    } else {
                                        stringResource(R.string.favorites_topbar_menu_empty_desc)
                                    },
                                )
                            }
                            DropdownMenu(
                                expanded = topBarFavoritesMenuExpanded && menuTarget != null,
                                onDismissRequest = { topBarFavoritesMenuExpanded = false },
                            ) {
                                if (menuTarget != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.favorites_menu_move_to_top)) },
                                        enabled = targetIdx > 0,
                                        onClick = {
                                            topBarFavoritesMenuExpanded = false
                                            viewModel.moveFavoriteToEdge(
                                                menuTarget.stationUuid,
                                                toTop = true,
                                                announcement = context.getString(R.string.favorites_moved_to_top_announce, menuTarget.name),
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.favorites_menu_move_up)) },
                                        enabled = targetIdx > 0,
                                        onClick = {
                                            topBarFavoritesMenuExpanded = false
                                            viewModel.moveFavoriteOrder(
                                                menuTarget.stationUuid,
                                                -1,
                                                context.getString(R.string.favorites_moved_up_announce, menuTarget.name),
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.favorites_menu_move_down)) },
                                        enabled = targetIdx in 0 until favoriteStations.lastIndex,
                                        onClick = {
                                            topBarFavoritesMenuExpanded = false
                                            viewModel.moveFavoriteOrder(
                                                menuTarget.stationUuid,
                                                +1,
                                                context.getString(R.string.favorites_moved_down_announce, menuTarget.name),
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.favorites_menu_move_to_bottom)) },
                                        enabled = targetIdx in 0 until favoriteStations.lastIndex,
                                        onClick = {
                                            topBarFavoritesMenuExpanded = false
                                            viewModel.moveFavoriteToEdge(
                                                menuTarget.stationUuid,
                                                toTop = false,
                                                announcement = context.getString(R.string.favorites_moved_to_bottom_announce, menuTarget.name),
                                            )
                                        },
                                    )
                                    HorizontalDivider()
                                    if (favoriteCategories.size > 1) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.favorites_move_category)) },
                                            onClick = {
                                                topBarFavoritesMenuExpanded = false
                                                viewModel.openMoveCategoryDialog(menuTarget)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_share_station_title)) },
                                        onClick = {
                                            topBarFavoritesMenuExpanded = false
                                            com.dareworldradio.android.ui.share.StationShareHelper.shareStation(context, menuTarget)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.favorites_menu_remove),
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        onClick = {
                                            topBarFavoritesMenuExpanded = false
                                            requestFavoriteToggle(menuTarget)
                                        },
                                    )
                                }
                            }
                        }
                    } else {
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
                    }
                },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (uiState.currentDestination != AppDestination.SETTINGS && checkedUuids.isNotEmpty()) {
                    BulkSelectionBar(
                        checkedCount = checkedUuids.size,
                        canSelectAll = visibleStationsForCurrentTab.isNotEmpty(),
                        onSelectAll = onSelectAllVisible,
                        onClearSelection = onClearStationSelection,
                        onAddToFavorites = onBulkAddCheckedToFavorites,
                        onRemoveFromFavorites = onBulkRemoveCheckedFromFavorites,
                    )
                    HorizontalDivider()
                }
                MiniPlayerBar(
                    playbackState = playbackState,
                    onOpenNowPlaying = viewModel::openNowPlayingDialog,
                    onPrevious = viewModel::playPreviousStation,
                    onTogglePlayStop = {
                        ensureNotificationPermissionIfNeeded()
                        viewModel.togglePlayStop()
                    },
                    onNext = viewModel::playNextStation,
                    animationsEnabled = settings.enableVisualAnimations,
                    announceSongChanges = settings.announceSongChanges && settings.showSongMetadata,
                )
                HorizontalDivider()
                BottomNavBar(
                    currentDestination = uiState.currentDestination,
                    onSelectDestination = { dest ->
                        viewModel.selectDestination(
                            destination = dest,
                            reTapScrollAnnouncement = context.getString(R.string.announce_scrolled_to_top),
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (alarmRingingState.isRinging) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .assertiveLiveRegion(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null)
                            Text(
                                text = stringResource(R.string.alarm_ringing_body, alarmRingingState.stationName),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.snoozeAlarm(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.alarm_snooze_btn))
                            }
                            Button(
                                onClick = { viewModel.dismissAlarm(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.alarm_dismiss_btn))
                            }
                        }
                    }
                }
            }

            if (uiState.liveAnnouncement.isNotBlank()) {
                Text(
                    text = uiState.liveAnnouncement,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .politeLiveRegion(),
                )
            }

            when (uiState.currentDestination) {
                AppDestination.HOME -> HomeCatalogSection(
                    uiState = uiState,
                    catalogScope = settings.catalogScope,
                    languageTag = settings.language.effectiveTag(),
                    latestRelease = latestReleaseRecord,
                    currentPlayingUuid = currentPlayingUuid,
                    currentPlaybackStatus = currentPlaybackStatus,
                    listState = homeListState,
                    isStationFavorite = isStationFav,
                    checkedUuids = checkedUuids,
                    talkBackVerbose = settings.talkBackVerbose,
                    labels = stationCardLabels,
                    onOpenFolder = viewModel::openCatalogFolder,
                    onNavigateBack = { viewModel.navigateCatalogBack() },
                    onSelectCountryViewMode = viewModel::selectCountryViewMode,
                    onToggleExYu = viewModel::toggleExYuFilter,
                    onToggleDiaspora = viewModel::toggleDiasporaFilter,
                    onResetFilters = viewModel::resetBrowseFilters,
                    onFolderFilterQueryChanged = viewModel::onFolderFilterQueryChanged,
                    onSelectSortOrder = viewModel::setStationSortOrder,
                    onOpenSubmitStation = viewModel::openSubmitStationDialog,
                    onOpenWhatsNew = viewModel::openWhatsNewScreen,
                    onLoadMoreStations = viewModel::loadMoreStations,
                    onScrollToTop = {
                        coroutineScope.launch {
                            homeListState.scrollToItem(0)
                            viewModel.postAnnouncement(context.getString(R.string.announce_scrolled_to_top))
                        }
                    },
                    onStationActivated = onActivateHomeStation,
                    onSelectAllVisible = onSelectAllVisible,
                    onToggleChecked = onToggleStationChecked,
                    onToggleFavorite = requestFavoriteToggle,
                    onCopyStreamUrl = copyStationUrl,
                )

                AppDestination.SEARCH -> SearchSection(
                    query = uiState.searchQuery,
                    scope = uiState.searchScope,
                    results = uiState.searchResults,
                    focusRequestCount = uiState.focusSearchRequestCount,
                    currentPlayingUuid = currentPlayingUuid,
                    currentPlaybackStatus = currentPlaybackStatus,
                    listState = searchListState,
                    isStationFavorite = isStationFav,
                    checkedUuids = checkedUuids,
                    talkBackVerbose = settings.talkBackVerbose,
                    labels = stationCardLabels,
                    focusRequester = searchFocusRequester,
                    onQueryChanged = viewModel::onSearchQueryChanged,
                    onSearchClearedAnnouncement = {
                        viewModel.postAnnouncement(context.getString(R.string.search_cleared))
                    },
                    onScopeChanged = viewModel::onSearchScopeChanged,
                    onScrollToTop = {
                        coroutineScope.launch {
                            searchListState.scrollToItem(0)
                            viewModel.postAnnouncement(context.getString(R.string.announce_scrolled_to_top))
                        }
                    },
                    onStationActivated = onActivateSearchStation,
                    onSelectAllVisible = onSelectAllVisible,
                    onToggleChecked = onToggleStationChecked,
                    onToggleFavorite = requestFavoriteToggle,
                    onCopyStreamUrl = copyStationUrl,
                )

                AppDestination.FAVORITES -> FavoritesAndCustomSection(
                    categories = favoriteCategories,
                    selectedCategoryId = uiState.selectedFavoriteCategoryId,
                    favoriteSortMode = settings.favoriteSortMode,
                    favorites = favoriteStations,
                    hasMissingCatalogFavorites = favorites.any { it.isMissingFromCatalog },
                    customStations = customStations,
                    deletedFavorites = deletedFavorites,
                    showDeletedHistory = uiState.showDeletedFavoritesHistory,
                    currentPlayingUuid = currentPlayingUuid,
                    currentPlaybackStatus = currentPlaybackStatus,
                    listState = favoritesListState,
                    isStationFavorite = isStationFav,
                    checkedUuids = checkedUuids,
                    talkBackVerbose = settings.talkBackVerbose,
                    labels = stationCardLabels,
                    onSelectCategory = viewModel::selectFavoriteCategoryFilter,
                    onSelectFavoriteSortMode = { mode, label ->
                        viewModel.setFavoriteSortMode(
                            mode,
                            context.getString(R.string.favorites_sort_changed_announce, label),
                        )
                    },
                    onMoveFavoriteOrder = { station, delta ->
                        val announceRes = if (delta < 0) R.string.favorites_moved_up_announce else R.string.favorites_moved_down_announce
                        viewModel.moveFavoriteOrder(
                            station.stationUuid,
                            delta,
                            context.getString(announceRes, station.name),
                        )
                    },
                    onMoveFavoriteToEdge = { station, toTop ->
                        val announceRes = if (toTop) R.string.favorites_moved_to_top_announce else R.string.favorites_moved_to_bottom_announce
                        viewModel.moveFavoriteToEdge(
                            station.stationUuid,
                            toTop,
                            context.getString(announceRes, station.name),
                        )
                    },
                    onRequestClearAllFavorites = viewModel::requestClearAllFavoritesDialog,
                    onOpenNewCategory = viewModel::openNewCategoryDialog,
                    onDeleteCategory = { cat ->
                        viewModel.deleteFavoriteCategory(
                            cat,
                            context.getString(R.string.favorites_category_deleted, cat.name),
                        )
                    },
                    onOpenMoveCategory = viewModel::openMoveCategoryDialog,
                    onOpenAddCustom = viewModel::openAddCustomStationDialog,
                    onOpenCloudSync = viewModel::openCloudSyncDialog,
                    onToggleDeletedHistory = viewModel::toggleDeletedFavoritesHistory,
                    onRestoreDeletedFavorite = { entry ->
                        viewModel.restoreDeletedFavorite(
                            entry.id,
                            context.getString(R.string.announce_favorite_restored, entry.snapshotName),
                        )
                    },
                    onPermanentlyDeleteHistory = { entry ->
                        viewModel.permanentlyDeleteFavoriteHistory(
                            entry.id,
                            context.getString(R.string.announce_deleted_favorite_purged, entry.snapshotName),
                        )
                    },
                    onImportStationFile = {
                        importStationFileLauncher.launch(
                            arrayOf(
                                "text/plain",
                                "application/json",
                                "text/csv",
                                "text/comma-separated-values",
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
                    onFavoriteActivated = onActivateFavoriteStation,
                    onStationActivated = { station, queue -> activateStation(station, queue) },
                    onSelectAllVisible = onSelectAllVisible,
                    onToggleChecked = onToggleStationChecked,
                    onToggleFavorite = requestFavoriteToggle,
                    onCopyStreamUrl = copyStationUrl,
                )

                AppDestination.RECENT -> RecentSection(
                    entries = recentHistory,
                    recentStations = recentStations,
                    historyEnabled = settings.saveListeningHistory,
                    currentPlayingUuid = currentPlayingUuid,
                    currentPlaybackStatus = currentPlaybackStatus,
                    listState = recentListState,
                    isStationFavorite = isStationFav,
                    checkedUuids = checkedUuids,
                    talkBackVerbose = settings.talkBackVerbose,
                    labels = stationCardLabels,
                    onStationActivated = onActivateRecentStation,
                    onSelectAllVisible = onSelectAllVisible,
                    onToggleChecked = onToggleStationChecked,
                    onToggleFavorite = requestFavoriteToggle,
                    onCopyStreamUrl = copyStationUrl,
                    onRequestClearHistory = viewModel::requestClearHistoryDialog,
                )

                AppDestination.SETTINGS -> SettingsScreen(
                    settings = settings,
                    catalogStats = uiState.catalogStats,
                    updateState = updateState,
                    recordingState = recordingState,
                    recordingPlaybackState = recordingPlaybackState,
                    savedRecordings = savedRecordings,
                    isLoadingSavedRecordings = isLoadingSavedRecordings,
                    scheduledRecordingConfig = scheduledRecordingConfig,
                    scheduledRecordings = scheduledRecordings,
                    canScheduleExactAlarms = viewModel.canScheduleExactAlarms(),
                    favoriteStations = favoriteStations,
                    favoriteCategories = favoriteCategories,
                    onCreateFavoriteCategory = { name ->
                        viewModel.createFavoriteCategory(name) { created ->
                            viewModel.postAnnouncement(context.getString(R.string.collections_created_msg, created.name))
                        }
                    },
                    onSelectFavoriteSortMode = { mode ->
                        viewModel.setFavoriteSortMode(mode, context.getString(R.string.fav_sort_updated_msg))
                    },
                    onSelectStartupScreen = { screen ->
                        viewModel.setStartupScreen(screen, context.getString(R.string.pers_startup_saved_msg))
                    },
                    onClearHistory = { viewModel.requestClearHistoryDialog() },
                    recentStations = recentStations,
                    alarmConfig = alarmConfig,
                    activeStation = activeStationForTools,
                    isUpdatingCatalogOta = uiState.isUpdatingCatalogOta,
                    isRefreshingCatalog = uiState.isRefreshingCatalog,
                    sleepTimerSelectedMinutes = playbackState.sleepTimerSelectedMinutes,
                    sleepTimerRemainingSec = playbackState.sleepTimerRemainingSec,
                    stationSubmissions = uiState.stationSubmissions,
                    isLoadingSubmissions = uiState.isLoadingSubmissions,
                    submissionsError = uiState.submissionsError,
                    onSelectLanguage = { lang, label ->
                        val targetContext = createLocalizedContextFor(context, lang)
                        // Announce in the NEW language; "Automatic" is re-read in that language too.
                        val announcedLabel = if (lang.isSystem) {
                            targetContext.getString(R.string.language_system)
                        } else {
                            label
                        }
                        viewModel.setLanguage(
                            lang,
                            targetContext.getString(R.string.announce_language_changed, announcedLabel),
                        )
                    },
                    onSelectCatalogScope = { scope, label ->
                        viewModel.setCatalogScope(scope, label)
                    },
                    onSelectTheme = viewModel::setThemeMode,
                    onSelectTextScale = viewModel::setTextScale,
                    onToggleVisualAnimations = viewModel::setEnableVisualAnimations,
                    onToggleAutoReconnect = viewModel::setAutoReconnect,
                    onToggleAutoResumeAfterCall = { enabled ->
                        val resId = if (enabled) {
                            R.string.announce_auto_resume_call_on
                        } else {
                            R.string.announce_auto_resume_call_off
                        }
                        viewModel.setAutoResumeAfterCall(enabled, context.getString(resId))
                    },
                    onToggleAutoPlayLastStation = { enabled ->
                        val resId = if (enabled) {
                            R.string.announce_auto_play_last_on
                        } else {
                            R.string.announce_auto_play_last_off
                        }
                        viewModel.setAutoPlayLastStation(enabled, context.getString(resId))
                    },
                    onToggleShowSongMetadata = { enabled ->
                        val resId = if (enabled) {
                            R.string.announce_song_metadata_on
                        } else {
                            R.string.announce_song_metadata_off
                        }
                        viewModel.setShowSongMetadata(enabled, context.getString(resId))
                    },
                    onSelectPlaybackBufferSeconds = viewModel::setPlaybackBufferSeconds,
                    onChangeMaxReconnectAttempts = viewModel::setMaxReconnectAttempts,
                    onToggleAutoSkipBrokenStation = viewModel::setAutoSkipBrokenStation,
                    onToggleFadeOnPlayStop = viewModel::setFadeOnPlayStopEnabled,
                    onToggleNotifyOnStreamError = viewModel::setNotifyOnStreamError,
                    onToggleAnnounceSongChanges = viewModel::setAnnounceSongChanges,
                    onSelectMaxHistoryItems = viewModel::setMaxHistoryItems,
                    onChangePlayerVolumePercent = viewModel::setPlayerVolumePercent,
                    onChangeStreamConnectTimeoutSeconds = viewModel::setStreamConnectTimeoutSeconds,
                    onToggleLowBandwidthMode = viewModel::setLowBandwidthMode,
                    onToggleKeepScreenAwakeWhilePlaying = viewModel::setKeepScreenAwakeWhilePlaying,
                    cloudSyncState = cloudSyncState,
                    onOpenCloudSync = viewModel::openCloudSyncDialog,
                    onSyncFavoritesCloudNow = { viewModel.syncFavoritesCloudNow(silent = false) },
                    onSignOutCloudSync = viewModel::signOutCloudSync,
                    onSetV464Boolean = viewModel::setV464Boolean,
                    onSetV464Int = viewModel::setV464Int,
                    onSetV464String = viewModel::setV464String,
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
                    initialCategoryToOpen = uiState.pendingSettingsCategory,
                    initialWhatsNewExpandAll = uiState.pendingWhatsNewExpandAll,
                    versionHistory = versionHistory,
                    onConsumedInitialCategory = viewModel::consumePendingSettingsCategory,
                    onToggleEqualizer = viewModel::setEqualizerEnabled,
                    onSelectEqualizerPreset = viewModel::setEqualizerPreset,
                    onChangeEqualizerBand = viewModel::setEqualizerBandDb,
                    onChangeEqualizerPreamp = viewModel::setEqualizerPreampDb,
                    onChangeEqualizerBass = viewModel::setEqualizerBassDb,
                    onChangeEqualizerMid = viewModel::setEqualizerMidDb,
                    onChangeEqualizerTreble = viewModel::setEqualizerTrebleDb,
                    onToggleBassBoost = viewModel::setBassBoostEnabled,
                    onChangeBassBoostStrength = viewModel::setBassBoostStrength,
                    onToggleVirtualSurround = viewModel::setVirtualSurroundEnabled,
                    onChangeVirtualSurroundStrength = viewModel::setVirtualSurroundStrength,
                    onToggleLoudness = viewModel::setLoudnessEnabled,
                    onChangeLoudnessStrength = viewModel::setLoudnessStrength,
                    onChangeAudioBalance = viewModel::setAudioBalance,
                    onSelectAudioOutputMode = viewModel::setAudioOutputMode,
                    onSaveCustomEqProfile = { name ->
                        viewModel.saveCustomEqProfile(
                            name,
                            context.getString(R.string.eq_profile_saved_announce, name),
                        )
                    },
                    onLoadCustomEqProfile = { profile ->
                        viewModel.loadCustomEqProfile(
                            profile,
                            context.getString(R.string.eq_profile_loaded_announce, profile.name),
                        )
                    },
                    onDeleteCustomEqProfile = { name ->
                        viewModel.deleteCustomEqProfile(
                            name,
                            context.getString(R.string.eq_profile_deleted_announce, name),
                        )
                    },
                    onResetEqualizerDefaults = {
                        viewModel.resetEqualizerDefaults(context.getString(R.string.eq_reset_done_announce))
                    },
                    onToggleAlc = { enabled ->
                        val resId = if (enabled) R.string.announce_alc_on else R.string.announce_alc_off
                        viewModel.setAlcEnabled(enabled, context.getString(resId))
                    },
                    onSelectRecordingMode = viewModel::setRecordingMode,
                    onSelectRecordingFormat = viewModel::setRecordingFormat,
                    onSelectRecordingQuality = viewModel::setRecordingQuality,
                    onChooseRecordingFolder = { recordingFolderLauncher.launch(null) },
                    onToggleRecordingNow = { toggleRecordingForStation(activeStationForTools) },
                    onStartRecordingWithCustomName = { customName ->
                        toggleRecordingForStation(activeStationForTools, customName)
                    },
                    onPauseRecording = {
                        viewModel.pauseRecording(context, context.getString(R.string.recording_paused_announce))
                    },
                    onResumeRecording = {
                        viewModel.resumeRecording(context, context.getString(R.string.recording_resumed_announce))
                    },
                    onStopRecordingNow = { toggleRecordingForStation(activeStationForTools) },
                    onRefreshSavedRecordings = viewModel::refreshSavedRecordings,
                    onPlaySavedRecording = { item ->
                        viewModel.playSavedRecording(item)
                        viewModel.postAnnouncement(context.getString(R.string.rec_player_playing_announce, item.displayName))
                    },
                    onToggleSavedRecordingPlayPause = viewModel::toggleSavedRecordingPlayPause,
                    onSeekSavedRecordingTo = viewModel::seekSavedRecordingTo,
                    onSeekSavedRecordingBy = viewModel::seekSavedRecordingBy,
                    onStopSavedRecordingPlayback = {
                        viewModel.stopSavedRecordingPlayback()
                        viewModel.postAnnouncement(context.getString(R.string.rec_player_stopped_announce))
                    },
                    onRenameSavedRecording = { item, newName ->
                        viewModel.renameSavedRecording(item, newName) { res ->
                            res.onSuccess { renamed ->
                                viewModel.postAnnouncement(context.getString(R.string.rec_renamed_announce, renamed))
                            }.onFailure {
                                viewModel.postAnnouncement(context.getString(R.string.rec_rename_failed_announce))
                            }
                        }
                    },
                    onDeleteSavedRecording = { item ->
                        viewModel.deleteSavedRecording(item) { res ->
                            res.onSuccess {
                                viewModel.postAnnouncement(context.getString(R.string.rec_deleted_announce, item.displayName))
                            }.onFailure {
                                viewModel.postAnnouncement(context.getString(R.string.rec_delete_failed_announce))
                            }
                        }
                    },
                    onSearchStationsForScheduler = viewModel::searchStationsForScheduler,
                    onSaveScheduledRecording = { editId, st, year, month, day, sh, sm, dur, eh, em, mode ->
                        val formatted = String.format(Locale.US, "%02d:%02d", sh, sm)
                        val announce = if (dur <= 0 && eh < 0) {
                            context.getString(R.string.rec_timer_scheduled_unlimited_announce, st.name, formatted)
                        } else {
                            val effectiveDur = if (dur > 0) dur else {
                                com.dareworldradio.android.recording.RecordingTimerManager.computeDurationMinutesBetween(sh, sm, eh, em)
                            }
                            context.getString(R.string.rec_timer_scheduled_announce, st.name, formatted, effectiveDur)
                        }
                        viewModel.saveScheduledRecording(
                            editId = editId,
                            station = st,
                            year = year,
                            month = month,
                            dayOfMonth = day,
                            startHour = sh,
                            startMinute = sm,
                            durationMinutes = dur,
                            endHour = eh,
                            endMinute = em,
                            mode = mode,
                            announcement = announce,
                        )
                    },
                    onCancelScheduledRecordingById = { scheduleId ->
                        viewModel.cancelScheduledRecordingById(
                            scheduleId,
                            context.getString(R.string.rec_timer_cancelled_announce),
                        )
                    },
                    onScheduleRecordingTimer = { hour, minute, durationMin ->
                        activeStationForTools?.let { st ->
                            val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
                            viewModel.scheduleRecordingTimer(
                                station = st,
                                startHour = hour,
                                startMinute = minute,
                                durationMinutes = durationMin,
                                announcement = context.getString(
                                    R.string.rec_timer_scheduled_announce,
                                    st.name,
                                    formatted,
                                    durationMin,
                                ),
                            )
                        }
                    },
                    onCancelRecordingTimer = {
                        viewModel.cancelRecordingTimer(context.getString(R.string.rec_timer_cancelled_announce))
                    },
                    onSetRadioAlarm = { hour, minute, repeatDaily, volumePercent, gradual ->
                        activeStationForTools?.let { st ->
                            val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
                            viewModel.setRadioAlarm(
                                hour = hour,
                                minute = minute,
                                repeatDaily = repeatDaily,
                                station = st,
                                volumePercent = volumePercent,
                                gradualVolume = gradual,
                                announcement = context.getString(
                                    R.string.alarm_scheduled_announce,
                                    formatted,
                                    st.name,
                                ),
                            )
                        }
                    },
                    onCancelRadioAlarm = {
                        viewModel.cancelRadioAlarm(context.getString(R.string.alarm_cancelled_announce))
                    },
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
                    onToggleAutoCatalogUpdate = { enabled ->
                        val resId = if (enabled) {
                            R.string.announce_auto_catalog_update_on
                        } else {
                            R.string.announce_auto_catalog_update_off
                        }
                        viewModel.setAutoCatalogUpdateEnabled(enabled, context.getString(resId))
                    },
                    onSyncCentralCatalogNow = {
                        viewModel.syncCentralCatalogNow { result ->
                            result.onSuccess { outcome ->
                                viewModel.postAnnouncement(
                                    context.getString(
                                        R.string.catalog_central_sync_success,
                                        outcome.catalogVersion.ifBlank { uiState.catalogStats.catalogVersion },
                                        outcome.upsertedCount,
                                    )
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
                            }.onFailure { err ->
                                viewModel.postAnnouncement(
                                    com.dareworldradio.android.ui.components.formatLocalizedUpdateThrowable(context, err)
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
                    onExportFavoritesCsv = {
                        viewModel.exportFavoritesCsv { result ->
                            result.onSuccess { pair ->
                                pendingExportCsv = pair
                                exportCsvLauncher.launch("dare_world_radio_favorites.csv")
                            }.onFailure { err ->
                                viewModel.postAnnouncement(
                                    context.getString(R.string.announce_sync_error, err.localizedMessage ?: "Export")
                                )
                            }
                        }
                    },
                    onExportFavoritesFormat = { format ->
                        viewModel.exportFavoritesInFormat(format) { result ->
                            result.onSuccess { pair ->
                                pendingExportJson = pair
                                exportLauncher.launch("dare_world_radio_favorites.$format")
                            }.onFailure { err ->
                                viewModel.postAnnouncement(
                                    context.getString(R.string.announce_sync_error, err.localizedMessage ?: "Export")
                                )
                            }
                        }
                    },
                    onImportFavorites = {
                        importLauncher.launch(
                            arrayOf(
                                "application/json",
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "audio/x-mpegurl",
                                "audio/x-scpls",
                                "*/*",
                            )
                        )
                    },
                    onImportLocalStations = {
                        importStationFileLauncher.launch(
                            arrayOf(
                                "text/plain",
                                "application/json",
                                "text/csv",
                                "text/comma-separated-values",
                                "audio/x-mpegurl",
                                "application/vnd.apple.mpegurl",
                                "audio/x-scpls",
                                "application/octet-stream",
                                "*/*",
                            )
                        )
                    },
                    onOpenSubmitStation = viewModel::openSubmitStationDialog,
                    onRefreshSubmissions = { viewModel.refreshStationSubmissions() },
                    onPlaySubmissionStream = { sub ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playSubmissionStream(sub)
                    },
                    onCheckSubmissionStreamAndDuplicate = viewModel::checkSubmissionStreamAndDuplicate,
                    onAdminAuthChanged = { viewModel.refreshAdminAuthState(context) },
                    onLocalCatalogChanged = { upserted, removedUuid ->
                        viewModel.applyLocalAdminCatalogPatch(upserted, removedUuid)
                    },
                    onPreviewStream = { url, name ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.previewStreamUrl(url, name)
                    },
                    onStopPreview = viewModel::stopPreviewStream,
                )
            }
        }
    }
    }

    if (uiState.showNowPlayingDialog) {
        val currentStation = playbackState.currentStation
        NowPlayingDialog(
            playbackState = playbackState,
            recordingState = recordingState,
            isFavorite = currentStation != null && isStationFav(currentStation),
            onPrevious = viewModel::playPreviousStation,
            onTogglePlayStop = viewModel::togglePlayStop,
            onNext = viewModel::playNextStation,
            onToggleRecording = { toggleRecordingForStation(currentStation) },
            onPauseRecording = {
                viewModel.pauseRecording(context, context.getString(R.string.recording_paused_announce))
            },
            onResumeRecording = {
                viewModel.resumeRecording(context, context.getString(R.string.recording_resumed_announce))
            },
            onOpenRecordingHub = viewModel::openRecordingHubScreen,
            onToggleFavorite = {
                currentStation?.let(requestFavoriteToggle)
            },
            onCopyStreamUrl = {
                currentStation?.let(copyStationUrl)
            },
            onDismiss = viewModel::closeNowPlayingDialog,
            animationsEnabled = settings.enableVisualAnimations,
        )
    }

    uiState.pendingRemoveFavorite?.let { stationToRemove ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRemoveFavoriteDialog,
            title = {
                Text(
                    text = stringResource(R.string.favorites_remove_confirm_title),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = {
                Text(stringResource(R.string.favorites_remove_confirm_body, stationToRemove.name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.confirmRemoveFavorite(
                            context.getString(R.string.announce_favorite_removed, stationToRemove.name)
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.favorites_remove_confirm_yes))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissRemoveFavoriteDialog,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.favorites_remove_confirm_cancel))
                }
            },
        )
    }

    uiState.pendingStationFileImport?.let { preview ->
        val selectedUrls = remember(preview) {
            mutableStateOf(preview.newStations.map { it.streamUrl }.toSet())
        }
        val selectedList = preview.newStations.filter { selectedUrls.value.contains(it.streamUrl) }
        AlertDialog(
            onDismissRequest = viewModel::dismissStationFileImportDialog,
            title = {
                Text(
                    text = stringResource(R.string.import_preview_title),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(
                            R.string.import_preview_summary,
                            preview.sourceFormat,
                            preview.newStations.size,
                            preview.duplicateStations.size,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(preview.newStations, key = { it.streamUrl }) { entry ->
                            val isChecked = selectedUrls.value.contains(entry.streamUrl)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        selectedUrls.value = if (isChecked) {
                                            selectedUrls.value - entry.streamUrl
                                        } else {
                                            selectedUrls.value + entry.streamUrl
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = null,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = entry.streamUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedList.isNotEmpty(),
                    onClick = {
                        viewModel.confirmStationFileImport(selectedList) { result ->
                            result.onSuccess { summary ->
                                viewModel.postAnnouncement(
                                    context.getString(
                                        R.string.announce_station_file_imported,
                                        summary.addedCount,
                                        summary.duplicateCount,
                                    )
                                )
                                if (summary.addedCount > 0) {
                                    viewModel.selectDestination(AppDestination.FAVORITES)
                                }
                            }.onFailure { err ->
                                viewModel.postAnnouncement(
                                    context.getString(
                                        R.string.announce_station_file_error,
                                        err.localizedMessage ?: "Import",
                                    )
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.import_preview_confirm_btn, selectedList.size))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissStationFileImportDialog,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
        )
    }

    uiState.pendingFavoritesImport?.let { preview ->
        AlertDialog(
            onDismissRequest = viewModel::dismissImportFavoritesDialog,
            title = {
                Text(
                    text = stringResource(R.string.favorites_import_confirm_title),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = {
                Text(
                    stringResource(
                        R.string.favorites_import_confirm_body,
                        preview.newFavorites.size,
                        preview.duplicateCount,
                        preview.invalidUrlCount,
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.confirmImportFavorites { res ->
                            res.onSuccess { added ->
                                viewModel.postAnnouncement(
                                    context.getString(R.string.announce_import_success, added, 0)
                                )
                            }.onFailure { err ->
                                viewModel.postAnnouncement(
                                    context.getString(R.string.announce_sync_error, err.localizedMessage ?: "Import")
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.favorites_import_confirm_yes))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissImportFavoritesDialog,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
        )
    }

    if (uiState.showClearAllFavoritesDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissClearAllFavoritesDialog,
            title = {
                Text(
                    text = stringResource(R.string.dialog_clear_all_favorites_title),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = { Text(stringResource(R.string.dialog_clear_all_favorites_body, favorites.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.confirmClearAllFavorites { count ->
                            context.getString(R.string.announce_all_favorites_cleared, count)
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_clear_all_favorites_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissClearAllFavoritesDialog,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
        )
    }

    if (uiState.showBulkRemoveFavoritesDialog) {
        val checkedFavCount = uiState.checkedStations.values.count { isStationFav(it) }
        AlertDialog(
            onDismissRequest = viewModel::dismissBulkRemoveFavoritesDialog,
            title = {
                Text(
                    text = stringResource(R.string.bulk_remove_confirm_title),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = {
                Text(stringResource(R.string.bulk_remove_confirm_body, checkedFavCount))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.confirmBulkRemoveCheckedFromFavorites { removed ->
                            context.getString(R.string.bulk_announce_removed, removed)
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_bulk_remove_favorites_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissBulkRemoveFavoritesDialog,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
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

    if (uiState.showCloudSyncDialog) {
        FavoritesCloudSyncDialog(
            syncState = cloudSyncState,
            autoSyncEnabled = settings.autoSyncFavoritesOnChange,
            maskAccountInUi = settings.maskSyncAccountInUi,
            onToggleAutoSync = { enabled ->
                viewModel.setV464Boolean("autoSyncFavoritesOnChange", enabled)
                viewModel.setV464Boolean("autoSyncFavoritesOnStartup", enabled)
            },
            onSignInGitHubToken = viewModel::signInCloudSyncGitHub,
            onSignInCustomServer = viewModel::signInCloudSyncCustom,
            onRegisterCustomServer = viewModel::registerCloudSyncCustom,
            onSyncNow = { viewModel.syncFavoritesCloudNow(silent = false) },
            onSignOut = viewModel::signOutCloudSync,
            onDismiss = viewModel::dismissCloudSyncDialog,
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

    if (uiState.showSubmitStationDialog) {
        SubmitStationDialog(
            onSubmittedAnnouncement = { msg -> viewModel.postAnnouncement(msg) },
            onDismiss = viewModel::dismissSubmitStationDialog,
            onCheckStreamAndDuplicate = viewModel::checkDraftStreamAndDuplicate,
            onPreviewStream = { url, name ->
                ensureNotificationPermissionIfNeeded()
                viewModel.previewStreamUrl(url, name)
            },
            onStopPreview = viewModel::stopPreviewStream,
        )
    }

    uiState.pendingAdminDeleteStation?.let { stationToDelete ->
        AlertDialog(
            onDismissRequest = viewModel::dismissAdminDeleteStation,
            title = {
                Text(
                    text = stringResource(R.string.admin_menu_delete_shared_catalog),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = {
                Text(stringResource(R.string.admin_confirm_delete_station, stationToDelete.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.confirmAdminDeleteStation(context) { _, msg ->
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                        }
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
                    onClick = viewModel::dismissAdminDeleteStation,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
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
    val locale = com.dareworldradio.android.ui.localization.AppLocaleResolver.localeFor(language)
    val config = Configuration(context.resources.configuration).apply {
        setLocales(LocaleList(locale))
        setLayoutDirection(locale)
    }
    return context.createConfigurationContext(config)
}

@Composable
private fun BulkSelectionBar(
    checkedCount: Int,
    canSelectAll: Boolean,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onAddToFavorites: () -> Unit,
    onRemoveFromFavorites: () -> Unit,
) {
    val barDesc = stringResource(R.string.bulk_bar_desc)
    val compactBtnPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("bulk_selection_bar")
            .semantics { contentDescription = barDesc },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.bulk_selected_count, checkedCount),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bulk_selected_count_text")
                    .politeLiveRegion(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onSelectAll,
                    enabled = canSelectAll,
                    contentPadding = compactBtnPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bulk_select_all_btn")
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckBox,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                    Text(
                        text = stringResource(R.string.bulk_select_all),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onClearSelection,
                    contentPadding = compactBtnPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bulk_clear_selection_btn")
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                    Text(
                        text = stringResource(R.string.bulk_clear_selection),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onAddToFavorites,
                    contentPadding = compactBtnPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bulk_add_favorites_btn")
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                    Text(
                        text = stringResource(R.string.bulk_add_to_favorites),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onRemoveFromFavorites,
                    contentPadding = compactBtnPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bulk_remove_favorites_btn")
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                    Text(
                        text = stringResource(R.string.bulk_remove_from_favorites),
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectAllInlineButton(
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onSelectAll,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("bulk_select_all_btn")
            .accessibleFocusRing(),
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckBox,
            contentDescription = null,
            modifier = Modifier.padding(end = 6.dp),
        )
        Text(stringResource(R.string.bulk_select_all))
    }
}

@Composable
private fun HomeCatalogSection(
    uiState: RadioScreenState,
    catalogScope: CatalogScope,
    languageTag: String,
    latestRelease: VersionReleaseRecord?,
    currentPlayingUuid: String?,
    currentPlaybackStatus: PlaybackStatus,
    listState: LazyListState,
    isStationFavorite: (RadioStation) -> Boolean,
    checkedUuids: Set<String>,
    talkBackVerbose: Boolean,
    labels: StationCardLabels,
    onOpenFolder: (CatalogFolderNode) -> Unit,
    onNavigateBack: () -> Unit,
    onSelectCountryViewMode: (CountryViewMode) -> Unit,
    onToggleExYu: () -> Unit,
    onToggleDiaspora: () -> Unit,
    onResetFilters: () -> Unit,
    onFolderFilterQueryChanged: (String) -> Unit,
    onSelectSortOrder: (StationSortOrder) -> Unit,
    onOpenSubmitStation: () -> Unit,
    onOpenWhatsNew: (Boolean) -> Unit,
    onLoadMoreStations: () -> Unit,
    onScrollToTop: () -> Unit,
    onStationActivated: (RadioStation) -> Unit,
    onSelectAllVisible: () -> Unit,
    onToggleChecked: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onCopyStreamUrl: (RadioStation) -> Unit,
) {
    val selectedDesc = stringResource(R.string.state_selected)
    val notSelectedDesc = stringResource(R.string.state_not_selected)
    val currentFolder = uiState.currentFolder
    val isCountryCitiesView = currentFolder is CatalogFolderNode.CountryFolder &&
        uiState.countryViewMode == CountryViewMode.CITIES

    val showScrollTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }

    // Seamless infinite scroll: automatically loads next 60 stations when within 12 rows of end
    LaunchedEffect(
        listState,
        uiState.hasMoreStations,
        uiState.isLoadingMoreStations,
        uiState.stations.size,
        isCountryCitiesView,
    ) {
        if (isCountryCitiesView || !uiState.hasMoreStations || uiState.isLoadingMoreStations) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= (info.totalItemsCount - 12).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom) {
                    onLoadMoreStations()
                }
            }
    }

    val filteredCities = remember(uiState.cities, uiState.folderFilterQuery, isCountryCitiesView) {
        if (!isCountryCitiesView) return@remember emptyList()
        val normQ = TextNormalizer.normalize(uiState.folderFilterQuery)
        if (normQ.isEmpty()) {
            uiState.cities
        } else {
            val tokens = normQ.split(' ').filter { it.isNotBlank() }
            uiState.cities.filter { facet ->
                val normLabel = TextNormalizer.normalize(facet.label)
                tokens.all { token ->
                    TextNormalizer.expandDiacriticVariants(token).any { variant ->
                        normLabel.contains(variant)
                    }
                }
            }
        }
    }

    val filteredWorldCountries = remember(uiState.worldCountries, uiState.folderFilterQuery, currentFolder) {
        if (currentFolder !is CatalogFolderNode.ContinentCountries) return@remember emptyList()
        val normQ = TextNormalizer.normalize(uiState.folderFilterQuery)
        if (normQ.isEmpty()) {
            uiState.worldCountries
        } else {
            val tokens = normQ.split(' ').filter { it.isNotBlank() }
            uiState.worldCountries.filter { facet ->
                val normLabel = TextNormalizer.normalize(facet.label)
                tokens.all { token ->
                    TextNormalizer.expandDiacriticVariants(token).any { variant ->
                        normLabel.contains(variant)
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.canNavigateFolderBack) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("catalog_folder_back_button")
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                    Text(stringResource(R.string.catalog_folder_back))
                }
                Text(
                    text = folderDisplayTitle(currentFolder),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .accessibleHeading(),
                )
            }
        }

        if (showScrollTop) {
            OutlinedButton(
                onClick = onScrollToTop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .heightIn(min = 48.dp)
                    .testTag("catalog_scroll_top_button")
                    .accessibleFocusRing(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(stringResource(R.string.catalog_scroll_top))
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_catalog_list"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            item(key = "home_header", contentType = "header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.home_heading),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.accessibleHeading(),
                    )
                    Text(
                        text = PluralFormatter.formatCatalogStatsSummary(
                            stations = uiState.catalogStats.totalStations,
                            countries = uiState.catalogStats.countryCount,
                            cities = uiState.catalogStats.cityCount,
                            languageTag = languageTag,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                    )

                    if (!uiState.canNavigateFolderBack) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item {
                                AccessibleChip(
                                    label = stringResource(R.string.home_filter_all),
                                    selected = currentFolder == CatalogFolderNode.Root,
                                    selectedDesc = selectedDesc,
                                    notSelectedDesc = notSelectedDesc,
                                    onClick = onResetFilters,
                                )
                            }
                            if (catalogScope != CatalogScope.WORLD_ONLY) {
                                item {
                                    AccessibleChip(
                                        label = stringResource(R.string.home_filter_exyu),
                                        selected = currentFolder == CatalogFolderNode.ExYuFolder,
                                        selectedDesc = selectedDesc,
                                        notSelectedDesc = notSelectedDesc,
                                        onClick = onToggleExYu,
                                    )
                                }
                            }
                            if (catalogScope == CatalogScope.ALL) {
                                item {
                                    AccessibleChip(
                                        label = stringResource(R.string.home_filter_diaspora),
                                        selected = currentFolder == CatalogFolderNode.DiasporaFolder,
                                        selectedDesc = selectedDesc,
                                        notSelectedDesc = notSelectedDesc,
                                        onClick = onToggleDiaspora,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenSubmitStation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("home_add_station_button")
                                .accessibleFocusRing(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            Text(stringResource(R.string.home_add_station_btn))
                        }
                    }
                }
            }

            // Streamlined folder controls — minimal items before stations so TalkBack & older phones fly
            when (currentFolder) {
                CatalogFolderNode.Root -> {
                    if (catalogScope == CatalogScope.DOMESTIC_ONLY) {
                        items(
                            items = uiState.xyuCountries,
                            key = { "root_xyu_${it.key}" },
                            contentType = { "folder" },
                        ) { country ->
                            CatalogFolderCard(
                                title = country.label,
                                subtitle = PluralFormatter.formatStationCount(country.count, languageTag),
                                onClick = {
                                    onOpenFolder(
                                        CatalogFolderNode.CountryFolder(
                                            countryKey = country.key,
                                            countryLabel = country.label,
                                            fromExYu = true,
                                        )
                                    )
                                },
                            )
                        }
                    } else {
                        if (catalogScope == CatalogScope.ALL) {
                            val exYuCount = uiState.xyuCountries.sumOf { it.count }
                            item(key = "folder_exyu_root", contentType = "folder") {
                                CatalogFolderCard(
                                    title = stringResource(R.string.catalog_folder_exyu),
                                    subtitle = if (exYuCount > 0) {
                                        PluralFormatter.formatStationCount(exYuCount, languageTag)
                                    } else {
                                        ""
                                    },
                                    onClick = { onOpenFolder(CatalogFolderNode.ExYuFolder) },
                                )
                            }
                        }
                        item(key = "folder_world_root", contentType = "folder") {
                            CatalogFolderCard(
                                title = stringResource(R.string.catalog_folder_world),
                                subtitle = PluralFormatter.formatStationCount(
                                    uiState.continents.sumOf { it.count },
                                    languageTag,
                                ),
                                onClick = { onOpenFolder(CatalogFolderNode.WorldContinents) },
                            )
                        }
                        if (catalogScope == CatalogScope.ALL) {
                            item(key = "folder_diaspora_root", contentType = "folder") {
                                CatalogFolderCard(
                                    title = stringResource(R.string.catalog_folder_diaspora),
                                    subtitle = "",
                                    onClick = { onOpenFolder(CatalogFolderNode.DiasporaFolder) },
                                )
                            }
                        }
                    }
                    if (latestRelease != null) {
                        item(key = "home_whats_new_banner", contentType = "banner") {
                            val summary = VersionHistoryRepository.localizedText(
                                latestRelease.summarySr,
                                latestRelease.summaryEn,
                                languageTag,
                            )
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_whats_new_banner"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.whats_new_home_banner_title,
                                            latestRelease.version,
                                            latestRelease.releaseDate,
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.accessibleHeading(),
                                    )
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = { onOpenWhatsNew(false) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("home_whats_new_btn")
                                                .accessibleFocusRing(),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_cat_whats_new),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenWhatsNew(true) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("home_whats_new_all_btn")
                                                .accessibleFocusRing(),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.whats_new_view_all_short),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                CatalogFolderNode.ExYuFolder -> {
                    item(key = "exyu_quick_filter", contentType = "filter") {
                        FolderQuickFilterBox(
                            query = uiState.folderFilterQuery,
                            placeholder = stringResource(R.string.catalog_search_in_exyu),
                            onQueryChanged = onFolderFilterQueryChanged,
                            tag = "exyu_search_input",
                        )
                    }
                    if (uiState.folderFilterQuery.isBlank()) {
                        items(
                            items = uiState.xyuCountries,
                            key = { "exyu_country_${it.key}" },
                            contentType = { "folder" },
                        ) { country ->
                            CatalogFolderCard(
                                title = country.label,
                                subtitle = PluralFormatter.formatStationCount(country.count, languageTag),
                                onClick = {
                                    onOpenFolder(
                                        CatalogFolderNode.CountryFolder(
                                            countryKey = country.key,
                                            countryLabel = country.label,
                                            fromExYu = true,
                                        )
                                    )
                                },
                            )
                        }
                    }
                }

                CatalogFolderNode.WorldContinents -> {
                    items(
                        items = uiState.continents,
                        key = { "continent_${it.key}" },
                        contentType = { "folder" },
                    ) { continent ->
                        CatalogFolderCard(
                            title = localizedContinentLabel(continent.key),
                            subtitle = PluralFormatter.formatStationCount(continent.count, languageTag),
                            onClick = {
                                onOpenFolder(CatalogFolderNode.ContinentCountries(continent.key))
                            },
                        )
                    }
                }

                is CatalogFolderNode.ContinentCountries -> {
                    item(key = "continent_quick_filter", contentType = "filter") {
                        FolderQuickFilterBox(
                            query = uiState.folderFilterQuery,
                            placeholder = stringResource(R.string.catalog_quick_filter_hint),
                            onQueryChanged = onFolderFilterQueryChanged,
                        )
                    }
                    items(
                        items = filteredWorldCountries,
                        key = { "world_country_${it.key}" },
                        contentType = { "folder" },
                    ) { country ->
                        CatalogFolderCard(
                            title = country.label,
                            subtitle = PluralFormatter.formatStationCount(country.count, languageTag),
                            onClick = {
                                onOpenFolder(
                                    CatalogFolderNode.CountryFolder(
                                        countryKey = country.key,
                                        countryLabel = country.label,
                                        fromExYu = false,
                                        fromContinent = currentFolder.continentKey,
                                    )
                                )
                            },
                        )
                    }
                }

                is CatalogFolderNode.CountryFolder -> {
                    item(key = "country_mode_bar", contentType = "filter") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (uiState.cities.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AccessibleChip(
                                        label = stringResource(R.string.catalog_tab_stations),
                                        selected = uiState.countryViewMode == CountryViewMode.STATIONS,
                                        selectedDesc = selectedDesc,
                                        notSelectedDesc = notSelectedDesc,
                                        onClick = { onSelectCountryViewMode(CountryViewMode.STATIONS) },
                                    )
                                    AccessibleChip(
                                        label = stringResource(R.string.catalog_tab_cities, uiState.cities.size),
                                        selected = uiState.countryViewMode == CountryViewMode.CITIES,
                                        selectedDesc = selectedDesc,
                                        notSelectedDesc = notSelectedDesc,
                                        onClick = { onSelectCountryViewMode(CountryViewMode.CITIES) },
                                    )
                                }
                            }
                            FolderQuickFilterBox(
                                query = uiState.folderFilterQuery,
                                placeholder = stringResource(R.string.catalog_quick_filter_hint),
                                onQueryChanged = onFolderFilterQueryChanged,
                            )
                        }
                    }

                    if (isCountryCitiesView) {
                        items(
                            items = filteredCities,
                            key = { "city_${currentFolder.countryKey}_${it.key}" },
                            contentType = { "folder" },
                        ) { city ->
                            CatalogFolderCard(
                                title = city.label,
                                subtitle = PluralFormatter.formatStationCount(city.count, languageTag),
                                onClick = {
                                    onOpenFolder(
                                        CatalogFolderNode.CityStations(
                                            countryKey = currentFolder.countryKey,
                                            countryLabel = currentFolder.countryLabel,
                                            cityKey = city.key,
                                            cityLabel = city.label,
                                        )
                                    )
                                },
                            )
                        }
                    }
                }

                is CatalogFolderNode.CityStations,
                CatalogFolderNode.DiasporaFolder,
                CatalogFolderNode.AllStationsFolder -> {
                    if (currentFolder is CatalogFolderNode.CityStations || currentFolder is CatalogFolderNode.DiasporaFolder) {
                        item(key = "leaf_quick_filter", contentType = "filter") {
                            FolderQuickFilterBox(
                                query = uiState.folderFilterQuery,
                                placeholder = stringResource(R.string.catalog_quick_filter_hint),
                                onQueryChanged = onFolderFilterQueryChanged,
                            )
                        }
                    }
                }
            }

            if (!isCountryCitiesView) {
                item(key = "stations_section_heading", contentType = "section_heading") {
                    val sectionTitle = when (currentFolder) {
                        is CatalogFolderNode.CountryFolder ->
                            stringResource(R.string.catalog_folder_all_in_country, currentFolder.countryLabel)
                        is CatalogFolderNode.ContinentCountries ->
                            stringResource(
                                R.string.catalog_folder_all_in_continent,
                                localizedContinentLabel(currentFolder.continentKey),
                            )
                        is CatalogFolderNode.CityStations -> "${currentFolder.cityLabel} — ${currentFolder.countryLabel}"
                        CatalogFolderNode.ExYuFolder -> stringResource(R.string.catalog_folder_exyu)
                        CatalogFolderNode.DiasporaFolder -> stringResource(R.string.catalog_folder_diaspora)
                        else -> stringResource(R.string.catalog_folder_all_stations)
                    }
                    Column(modifier = Modifier.padding(top = 4.dp)) {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.accessibleHeading(),
                        )
                        if (!uiState.isCatalogLoading && uiState.totalStationsInView > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.catalog_showing_count,
                                        uiState.stations.size,
                                        uiState.totalStationsInView,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AccessibleChip(
                                        label = stringResource(R.string.catalog_sort_popular),
                                        selected = uiState.browseFilter.sortOrder == StationSortOrder.POPULARITY,
                                        selectedDesc = selectedDesc,
                                        notSelectedDesc = notSelectedDesc,
                                        onClick = { onSelectSortOrder(StationSortOrder.POPULARITY) },
                                    )
                                    AccessibleChip(
                                        label = stringResource(R.string.catalog_sort_alpha),
                                        selected = uiState.browseFilter.sortOrder == StationSortOrder.NAME_ASC,
                                        selectedDesc = selectedDesc,
                                        notSelectedDesc = notSelectedDesc,
                                        onClick = { onSelectSortOrder(StationSortOrder.NAME_ASC) },
                                    )
                                }
                            }
                            if (checkedUuids.isEmpty() && uiState.stations.isNotEmpty()) {
                                SelectAllInlineButton(
                                    onSelectAll = onSelectAllVisible,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }

                when {
                    uiState.isCatalogLoading -> {
                        item(key = "catalog_loading", contentType = "status") {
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
                        item(key = "catalog_empty", contentType = "status") {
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
                        items(
                            items = uiState.stations,
                            key = { it.stationUuid },
                            contentType = { "station" },
                        ) { station ->
                            val isCurrent = currentPlayingUuid == station.stationUuid
                            StationCard(
                                station = station,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && currentPlaybackStatus == PlaybackStatus.PLAYING,
                                isConnecting = isCurrent && currentPlaybackStatus == PlaybackStatus.CONNECTING,
                                isFavorite = isStationFavorite(station),
                                isChecked = checkedUuids.contains(station.stationUuid),
                                onToggleChecked = onToggleChecked,
                                talkBackVerbose = talkBackVerbose,
                                labels = labels,
                                onPlayOrStop = onStationActivated,
                                onToggleFavorite = onToggleFavorite,
                                onCopyStreamUrl = onCopyStreamUrl,
                            )
                        }

                        if (uiState.isLoadingMoreStations) {
                            item(key = "loading_more_spinner", contentType = "status") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        } else if (uiState.hasMoreStations) {
                            item(key = "load_more_button", contentType = "action") {
                                OutlinedButton(
                                    onClick = onLoadMoreStations,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("catalog_load_more_button")
                                        .accessibleFocusRing(),
                                ) {
                                    Text(stringResource(R.string.catalog_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderQuickFilterBox(
    query: String,
    placeholder: String,
    onQueryChanged: (String) -> Unit,
    tag: String? = null,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        label = { Text(placeholder) },
        singleLine = true,
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChanged("") },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = stringResource(R.string.search_clear),
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .let { if (tag != null) it.testTag(tag) else it },
    )
}

@Composable
private fun CatalogFolderCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .accessibleFocusRing()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun folderDisplayTitle(folder: CatalogFolderNode): String = when (folder) {
    CatalogFolderNode.Root -> stringResource(R.string.home_heading)
    CatalogFolderNode.ExYuFolder -> stringResource(R.string.catalog_folder_exyu)
    CatalogFolderNode.WorldContinents -> stringResource(R.string.catalog_folder_world)
    is CatalogFolderNode.ContinentCountries -> localizedContinentLabel(folder.continentKey)
    is CatalogFolderNode.CountryFolder -> folder.countryLabel
    is CatalogFolderNode.CityStations -> "${folder.cityLabel} (${folder.countryLabel})"
    CatalogFolderNode.DiasporaFolder -> stringResource(R.string.catalog_folder_diaspora)
    CatalogFolderNode.AllStationsFolder -> stringResource(R.string.catalog_folder_all_stations)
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
    currentPlayingUuid: String?,
    currentPlaybackStatus: PlaybackStatus,
    listState: LazyListState,
    isStationFavorite: (RadioStation) -> Boolean,
    checkedUuids: Set<String>,
    talkBackVerbose: Boolean,
    labels: StationCardLabels,
    focusRequester: FocusRequester,
    onQueryChanged: (String) -> Unit,
    onSearchClearedAnnouncement: () -> Unit,
    onScopeChanged: (SearchScope) -> Unit,
    onScrollToTop: () -> Unit,
    onStationActivated: (RadioStation) -> Unit,
    onSelectAllVisible: () -> Unit,
    onToggleChecked: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onCopyStreamUrl: (RadioStation) -> Unit,
) {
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
    val showScrollTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }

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

    val scopes = remember {
        listOf(
            SearchScope.ALL to R.string.search_scope_all,
            SearchScope.NAME to R.string.search_scope_name,
            SearchScope.COUNTRY to R.string.search_scope_country,
            SearchScope.CITY to R.string.search_scope_city,
            SearchScope.GENRE to R.string.search_scope_genre,
        )
    }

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
            if (showScrollTop) {
                OutlinedButton(
                    onClick = onScrollToTop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Text(stringResource(R.string.catalog_scroll_top))
                }
            }
            val searchLangTag = LocalConfiguration.current.locales[0]?.toLanguageTag() ?: Locale.getDefault().toLanguageTag()
            Text(
                text = PluralFormatter.formatSearchResultsCount(results.size, searchLangTag),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .politeLiveRegion(),
            )
            if (checkedUuids.isEmpty() && results.isNotEmpty()) {
                SelectAllInlineButton(
                    onSelectAll = onSelectAllVisible,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(
                    items = results,
                    key = { it.stationUuid },
                    contentType = { "station" },
                ) { station ->
                    val isCurrent = currentPlayingUuid == station.stationUuid
                    StationCard(
                        station = station,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && currentPlaybackStatus == PlaybackStatus.PLAYING,
                        isConnecting = isCurrent && currentPlaybackStatus == PlaybackStatus.CONNECTING,
                        isFavorite = isStationFavorite(station),
                        isChecked = checkedUuids.contains(station.stationUuid),
                        onToggleChecked = onToggleChecked,
                        talkBackVerbose = talkBackVerbose,
                        labels = labels,
                        onPlayOrStop = onStationActivated,
                        onToggleFavorite = onToggleFavorite,
                        onCopyStreamUrl = onCopyStreamUrl,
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
    favoriteSortMode: FavoriteSortMode,
    favorites: List<RadioStation>,
    hasMissingCatalogFavorites: Boolean = false,
    customStations: List<RadioStation>,
    deletedFavorites: List<DeletedFavoriteEntry>,
    showDeletedHistory: Boolean,
    currentPlayingUuid: String?,
    currentPlaybackStatus: PlaybackStatus,
    listState: LazyListState,
    isStationFavorite: (RadioStation) -> Boolean,
    checkedUuids: Set<String>,
    talkBackVerbose: Boolean,
    labels: StationCardLabels,
    onSelectCategory: (String?) -> Unit,
    onSelectFavoriteSortMode: (FavoriteSortMode, String) -> Unit,
    onMoveFavoriteOrder: (RadioStation, Int) -> Unit,
    onMoveFavoriteToEdge: (RadioStation, Boolean) -> Unit,
    onRequestClearAllFavorites: () -> Unit,
    onOpenNewCategory: () -> Unit,
    onDeleteCategory: (FavoriteCategory) -> Unit,
    onOpenMoveCategory: (RadioStation) -> Unit,
    onOpenAddCustom: () -> Unit,
    onOpenCloudSync: () -> Unit = {},
    onToggleDeletedHistory: () -> Unit,
    onRestoreDeletedFavorite: (DeletedFavoriteEntry) -> Unit,
    onPermanentlyDeleteHistory: (DeletedFavoriteEntry) -> Unit,
    onImportStationFile: () -> Unit,
    onDeleteCustom: (RadioStation) -> Unit,
    onFavoriteActivated: (RadioStation) -> Unit,
    onStationActivated: (RadioStation, List<RadioStation>) -> Unit,
    onSelectAllVisible: () -> Unit,
    onToggleChecked: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onCopyStreamUrl: (RadioStation) -> Unit,
) {
    val selectedDesc = stringResource(R.string.state_selected)
    val notSelectedDesc = stringResource(R.string.state_not_selected)
    val newCatDesc = stringResource(R.string.favorites_new_category_desc)
    val addCustomDesc = stringResource(R.string.action_add_custom_station_desc)
    val onActivateFav: (RadioStation) -> Unit = remember(onFavoriteActivated) {
        { st: RadioStation -> onFavoriteActivated(st) }
    }
    val onActivateCustom: (RadioStation) -> Unit = remember(customStations, onStationActivated) {
        { st: RadioStation -> onStationActivated(st, customStations) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        item(key = "favorites_header", contentType = "header") {
            Text(
                text = stringResource(R.string.favorites_heading),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.accessibleHeading(),
            )
            val favLangTag = LocalConfiguration.current.locales[0]?.toLanguageTag() ?: Locale.getDefault().toLanguageTag()
            Text(
                text = PluralFormatter.formatFavoritesCount(favorites.size, favLangTag),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )
            if (hasMissingCatalogFavorites) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("favorites_missing_catalog_notice"),
                ) {
                    Text(
                        text = stringResource(R.string.favorites_missing_from_catalog_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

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
                onClick = onOpenCloudSync,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .heightIn(min = 48.dp)
                    .testTag("action_favorites_cloud_sync")
                    .accessibleFocusRing(),
            ) {
                Text(stringResource(R.string.fav_sync_button))
            }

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

            OutlinedButton(
                onClick = onToggleDeletedHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .heightIn(min = 48.dp)
                    .testTag("favorites_deleted_history_button")
                    .accessibleFocusRing(),
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.favorites_deleted_history_btn, deletedFavorites.size))
            }

            if (favorites.isNotEmpty()) {
                if (checkedUuids.isEmpty()) {
                    SelectAllInlineButton(
                        onSelectAll = onSelectAllVisible,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                OutlinedButton(
                    onClick = onRequestClearAllFavorites,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .heightIn(min = 48.dp)
                        .testTag("favorites_clear_all_button")
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Text(
                        text = stringResource(R.string.favorites_clear_all_btn),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Text(
                text = stringResource(R.string.favorites_sort_heading),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .accessibleHeading(),
            )
            val sortOptions = remember {
                listOf(
                    FavoriteSortMode.ADDED_NEWEST_FIRST to R.string.favorites_sort_newest,
                    FavoriteSortMode.ADDED_OLDEST_FIRST to R.string.favorites_sort_oldest,
                    FavoriteSortMode.NAME_ASC to R.string.favorites_sort_az,
                    FavoriteSortMode.NAME_DESC to R.string.favorites_sort_za,
                    FavoriteSortMode.MANUAL to R.string.favorites_sort_manual,
                )
            }
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sortOptions, key = { it.first.name }) { (mode, labelRes) ->
                    val label = stringResource(labelRes)
                    FilterChip(
                        selected = favoriteSortMode == mode,
                        onClick = { onSelectFavoriteSortMode(mode, label) },
                        label = { Text(label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("fav_sort_${mode.name.lowercase()}")
                            .accessibleFocusRing()
                            .semantics {
                                stateDescription = if (favoriteSortMode == mode) selectedDesc else notSelectedDesc
                            },
                    )
                }
            }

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
                    val label = if (cat.id == FavoriteStation.DEFAULT_CATEGORY_ID) {
                        stringResource(R.string.favorites_default_category_name)
                    } else {
                        cat.name
                    }
                    AccessibleChip(
                        label = label,
                        selected = selectedCategoryId == cat.id,
                        selectedDesc = selectedDesc,
                        notSelectedDesc = notSelectedDesc,
                        onClick = { onSelectCategory(cat.id) },
                    )
                }
            }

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

        if (showDeletedHistory) {
            item(key = "deleted_history_header", contentType = "section_heading") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.favorites_deleted_history_title),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.accessibleHeading(),
                        )
                        Text(
                            text = stringResource(R.string.favorites_deleted_history_retention_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (deletedFavorites.isEmpty()) {
                            Text(
                                text = stringResource(R.string.favorites_deleted_history_empty),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            items(
                items = deletedFavorites,
                key = { "del_fav_${it.id}" },
                contentType = { "deleted_favorite" },
            ) { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = entry.snapshotName,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (entry.snapshotCountry.isNotBlank() || entry.snapshotCity.isNotBlank()) {
                            Text(
                                text = listOfNotNull(
                                    entry.snapshotCity.takeIf { it.isNotBlank() },
                                    entry.snapshotCountry.takeIf { it.isNotBlank() },
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { onRestoreDeletedFavorite(entry) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.favorites_deleted_restore_btn))
                            }
                            OutlinedButton(
                                onClick = { onPermanentlyDeleteHistory(entry) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.favorites_deleted_purge_btn))
                            }
                        }
                    }
                }
            }
        }

        if (favorites.isEmpty()) {
            item(key = "favorites_empty", contentType = "status") {
                Text(
                    text = stringResource(R.string.favorites_empty),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            val canReorder = selectedCategoryId == null && favorites.size > 1
            itemsIndexed(
                items = favorites,
                key = { _, it -> "fav_${it.stationUuid}" },
                contentType = { _, _ -> "station" },
            ) { idx, station ->
                val isCurrent = currentPlayingUuid == station.stationUuid
                StationCard(
                    station = station,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && currentPlaybackStatus == PlaybackStatus.PLAYING,
                    isConnecting = isCurrent && currentPlaybackStatus == PlaybackStatus.CONNECTING,
                    isFavorite = true,
                    isChecked = checkedUuids.contains(station.stationUuid),
                    onToggleChecked = onToggleChecked,
                    talkBackVerbose = talkBackVerbose,
                    labels = labels,
                    onPlayOrStop = onActivateFav,
                    onToggleFavorite = onToggleFavorite,
                    onCopyStreamUrl = onCopyStreamUrl,
                    onMoveCategory = if (categories.size > 1) onOpenMoveCategory else null,
                    onMoveToTop = if (canReorder && idx > 0) {
                        { onMoveFavoriteToEdge(station, true) }
                    } else null,
                    onMoveUp = if (canReorder && idx > 0) {
                        { onMoveFavoriteOrder(station, -1) }
                    } else null,
                    onMoveDown = if (canReorder && idx < favorites.lastIndex) {
                        { onMoveFavoriteOrder(station, +1) }
                    } else null,
                    onMoveToBottom = if (canReorder && idx < favorites.lastIndex) {
                        { onMoveFavoriteToEdge(station, false) }
                    } else null,
                    useCompactContextMenu = true,
                )
            }
        }

        if (customStations.isNotEmpty()) {
            item(key = "custom_heading", contentType = "section_heading") {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = stringResource(R.string.custom_stations_heading, customStations.size),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.accessibleHeading(),
                )
            }
            items(
                items = customStations,
                key = { "custom_${it.stationUuid}" },
                contentType = { "station" },
            ) { station ->
                val isCurrent = currentPlayingUuid == station.stationUuid
                StationCard(
                    station = station,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && currentPlaybackStatus == PlaybackStatus.PLAYING,
                    isConnecting = isCurrent && currentPlaybackStatus == PlaybackStatus.CONNECTING,
                    isFavorite = isStationFavorite(station),
                    isChecked = checkedUuids.contains(station.stationUuid),
                    onToggleChecked = onToggleChecked,
                    talkBackVerbose = talkBackVerbose,
                    labels = labels,
                    onPlayOrStop = onActivateCustom,
                    onToggleFavorite = onToggleFavorite,
                    onCopyStreamUrl = onCopyStreamUrl,
                    onDeleteCustom = onDeleteCustom,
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
    currentPlayingUuid: String?,
    currentPlaybackStatus: PlaybackStatus,
    listState: LazyListState,
    isStationFavorite: (RadioStation) -> Boolean,
    checkedUuids: Set<String>,
    talkBackVerbose: Boolean,
    labels: StationCardLabels,
    onStationActivated: (RadioStation) -> Unit,
    onSelectAllVisible: () -> Unit,
    onToggleChecked: (RadioStation) -> Unit,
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
        if (checkedUuids.isEmpty()) {
            SelectAllInlineButton(
                onSelectAll = onSelectAllVisible,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(
                items = recentStations,
                key = { it.stationUuid },
                contentType = { "station" },
            ) { station ->
                val isCurrent = currentPlayingUuid == station.stationUuid
                StationCard(
                    station = station,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && currentPlaybackStatus == PlaybackStatus.PLAYING,
                    isConnecting = isCurrent && currentPlaybackStatus == PlaybackStatus.CONNECTING,
                    isFavorite = isStationFavorite(station),
                    isChecked = checkedUuids.contains(station.stationUuid),
                    onToggleChecked = onToggleChecked,
                    talkBackVerbose = talkBackVerbose,
                    labels = labels,
                    onPlayOrStop = onStationActivated,
                    onToggleFavorite = onToggleFavorite,
                    onCopyStreamUrl = onCopyStreamUrl,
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
            modifier = Modifier.testTag("nav_tab_home"),
        )
        NavigationBarItem(
            selected = currentDestination == AppDestination.SEARCH,
            onClick = { onSelectDestination(AppDestination.SEARCH) },
            icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_search)) },
            modifier = Modifier.testTag("nav_tab_search"),
        )
        NavigationBarItem(
            selected = currentDestination == AppDestination.FAVORITES,
            onClick = { onSelectDestination(AppDestination.FAVORITES) },
            icon = { Icon(Icons.Rounded.Favorite, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_favorites)) },
            modifier = Modifier.testTag("nav_tab_favorites"),
        )
        NavigationBarItem(
            selected = currentDestination == AppDestination.RECENT,
            onClick = { onSelectDestination(AppDestination.RECENT) },
            icon = { Icon(Icons.Rounded.History, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_recent)) },
            modifier = Modifier.testTag("nav_tab_recent"),
        )
        NavigationBarItem(
            selected = currentDestination == AppDestination.SETTINGS,
            onClick = { onSelectDestination(AppDestination.SETTINGS) },
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_settings)) },
            modifier = Modifier.testTag("nav_tab_settings"),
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
