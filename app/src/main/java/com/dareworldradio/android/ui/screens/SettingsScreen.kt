// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.screens

import com.dareworldradio.android.ui.localization.effectiveTag
import com.dareworldradio.android.ui.localization.effective
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.R
import com.dareworldradio.android.alarm.RadioAlarmConfig
import com.dareworldradio.android.data.history.VersionChangeEntry
import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.history.VersionPlatformFilter
import com.dareworldradio.android.data.history.VersionReleaseRecord
import com.dareworldradio.android.data.remote.GitHubStationSubmission
import com.dareworldradio.android.data.remote.StreamProbeResult
import com.dareworldradio.android.data.remote.SubmissionStatus
import com.dareworldradio.android.data.stats.DownloadStatisticsSnapshot
import com.dareworldradio.android.data.stats.GitHubDownloadStatsRepository
import com.dareworldradio.android.data.update.AppUpdateUiState
import com.dareworldradio.android.data.update.UpdateCheckStatus
import com.dareworldradio.android.data.update.UpdateCheckWorker
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AppThemeMode
import com.dareworldradio.android.domain.model.AudioOutputMode
import com.dareworldradio.android.domain.model.CatalogScope
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.CustomEqualizerProfile
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteSortMode
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecordingFormat
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.RecordingQuality
import com.dareworldradio.android.domain.model.TextScaleOption
import com.dareworldradio.android.recording.IcyStreamTrackSplitter
import com.dareworldradio.android.recording.RecordingPlaybackState
import com.dareworldradio.android.recording.RecordingUiState
import com.dareworldradio.android.recording.SavedRecordingItem
import com.dareworldradio.android.recording.ScheduledRecordingConfig
import com.dareworldradio.android.ui.components.AdminReportsDialog
import com.dareworldradio.android.ui.accessibility.PluralFormatter
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import com.dareworldradio.android.ui.community.CommunityLinks
import com.dareworldradio.android.ui.components.formatDurationSeconds
import com.dareworldradio.android.ui.components.formatLocalizedUpdateError
import com.dareworldradio.android.ui.components.formatUpdateDate
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class SettingsCategory {
    GENERAL,
    LANGUAGE,
    PLAYBACK,
    RECORDING,
    EQUALIZER,
    ALARM,
    TIMER,
    NOTIFICATIONS,
    ACCESSIBILITY,
    CATALOG_SYNC,
    SUBMIT_STATIONS,
    ADMIN_PROPOSALS,
    WHATS_NEW,
    DOWNLOAD_STATS,
    COMMUNITY,
    ABOUT_APP,
    ABOUT_AUTHOR,
    PRIVACY_HISTORY,
    KEYBOARD_SHORTCUTS,
    IMPORT_EXPORT,
    FAVORITES_COLLECTIONS,
    AUDIO_DEVICES_SOUND,
    PERSONALIZATION,
    NETWORK_QUALITY,
    AUDIO_OUTPUT_ROUTING,
    BACKGROUND_POWER,
    STORAGE_CACHE,
    DATA_TRANSFER,
    PRIVACY_PERMISSIONS,
    DIAGNOSTICS_REPORTING,
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    catalogStats: CatalogStats,
    updateState: AppUpdateUiState,
    recordingState: RecordingUiState,
    recordingPlaybackState: RecordingPlaybackState = RecordingPlaybackState(),
    savedRecordings: List<SavedRecordingItem> = emptyList(),
    isLoadingSavedRecordings: Boolean = false,
    scheduledRecordingConfig: ScheduledRecordingConfig,
    scheduledRecordings: List<ScheduledRecordingConfig> = emptyList(),
    canScheduleExactAlarms: Boolean = true,
    favoriteStations: List<RadioStation> = emptyList(),
    recentStations: List<RadioStation> = emptyList(),
    alarmConfig: RadioAlarmConfig,
    activeStation: RadioStation?,
    isUpdatingCatalogOta: Boolean,
    isRefreshingCatalog: Boolean,
    sleepTimerSelectedMinutes: Int,
    sleepTimerRemainingSec: Int,
    stationSubmissions: List<GitHubStationSubmission>,
    isLoadingSubmissions: Boolean,
    submissionsError: String?,
    onSelectLanguage: (AppLanguage, String) -> Unit,
    onSelectCatalogScope: (CatalogScope, String) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectTextScale: (TextScaleOption) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onToggleAutoResumeAfterCall: (Boolean) -> Unit,
    onToggleAutoPlayLastStation: (Boolean) -> Unit = {},
    onToggleShowSongMetadata: (Boolean) -> Unit,
    onSelectPlaybackBufferSeconds: (Int) -> Unit = {},
    onChangeMaxReconnectAttempts: (Int) -> Unit = {},
    onToggleAutoSkipBrokenStation: (Boolean) -> Unit = {},
    onToggleFadeOnPlayStop: (Boolean) -> Unit = {},
    onToggleNotifyOnStreamError: (Boolean) -> Unit = {},
    onToggleAnnounceSongChanges: (Boolean) -> Unit = {},
    onSelectMaxHistoryItems: (Int) -> Unit = {},
    onChangePlayerVolumePercent: (Int) -> Unit = {},
    onChangeStreamConnectTimeoutSeconds: (Int) -> Unit = {},
    onToggleLowBandwidthMode: (Boolean) -> Unit = {},
    onToggleKeepScreenAwakeWhilePlaying: (Boolean) -> Unit = {},
    cloudSyncState: com.dareworldradio.android.ui.components.CloudSyncUiState = com.dareworldradio.android.ui.components.CloudSyncUiState(),
    onOpenCloudSync: () -> Unit = {},
    onSyncFavoritesCloudNow: () -> Unit = {},
    onSignOutCloudSync: () -> Unit = {},
    onSetV464Boolean: (String, Boolean) -> Unit = { _, _ -> },
    onSetV464Int: (String, Int) -> Unit = { _, _ -> },
    onSetV464String: (String, String) -> Unit = { _, _ -> },
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleTalkBackVerbose: (Boolean) -> Unit,
    onToggleVisualAnimations: (Boolean) -> Unit = {},
    onToggleStopOnBluetoothDisconnect: (Boolean) -> Unit,
    onSelectExitBehavior: (AppExitBehavior) -> Unit,
    onExitAppNow: () -> Unit,
    initialCategoryToOpen: String? = null,
    initialWhatsNewExpandAll: Boolean = false,
    versionHistory: List<VersionReleaseRecord> = emptyList(),
    onConsumedInitialCategory: () -> Unit = {},
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectEqualizerPreset: (EqualizerPreset) -> Unit,
    onChangeEqualizerBand: (Int, Float) -> Unit,
    onChangeEqualizerPreamp: (Float) -> Unit,
    onChangeEqualizerBass: (Float) -> Unit,
    onChangeEqualizerMid: (Float) -> Unit,
    onChangeEqualizerTreble: (Float) -> Unit,
    onToggleBassBoost: (Boolean) -> Unit,
    onChangeBassBoostStrength: (Int) -> Unit,
    onToggleVirtualSurround: (Boolean) -> Unit,
    onChangeVirtualSurroundStrength: (Int) -> Unit,
    onToggleLoudness: (Boolean) -> Unit,
    onChangeLoudnessStrength: (Int) -> Unit,
    onChangeAudioBalance: (Int) -> Unit,
    onSelectAudioOutputMode: (AudioOutputMode) -> Unit,
    onSaveCustomEqProfile: (String) -> Unit,
    onLoadCustomEqProfile: (CustomEqualizerProfile) -> Unit,
    onDeleteCustomEqProfile: (String) -> Unit,
    onResetEqualizerDefaults: () -> Unit,
    onToggleAlc: (Boolean) -> Unit,
    onSelectRecordingMode: (RecordingMode) -> Unit,
    onSelectRecordingFormat: (RecordingFormat) -> Unit = {},
    onSelectRecordingQuality: (RecordingQuality) -> Unit = {},
    onChooseRecordingFolder: () -> Unit,
    onToggleRecordingNow: () -> Unit,
    onStartRecordingWithCustomName: (String) -> Unit = { onToggleRecordingNow() },
    onPauseRecording: () -> Unit = {},
    onResumeRecording: () -> Unit = {},
    onStopRecordingNow: () -> Unit = { onToggleRecordingNow() },
    onRefreshSavedRecordings: () -> Unit = {},
    onPlaySavedRecording: (SavedRecordingItem) -> Unit = {},
    onToggleSavedRecordingPlayPause: () -> Unit = {},
    onSeekSavedRecordingTo: (Long) -> Unit = {},
    onSeekSavedRecordingBy: (Long) -> Unit = {},
    onStopSavedRecordingPlayback: () -> Unit = {},
    onRenameSavedRecording: (SavedRecordingItem, String) -> Unit = { _, _ -> },
    onDeleteSavedRecording: (SavedRecordingItem) -> Unit = {},
    onSearchStationsForScheduler: (String, (List<RadioStation>) -> Unit) -> Unit = { _, cb -> cb(emptyList()) },
    onSaveScheduledRecording: (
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onCancelScheduledRecordingById: (String) -> Unit = {},
    onScheduleRecordingTimer: (hour: Int, minute: Int, durationMin: Int) -> Unit,
    onCancelRecordingTimer: () -> Unit,
    onSetRadioAlarm: (hour: Int, minute: Int, repeatDaily: Boolean, volumePercent: Int, gradual: Boolean) -> Unit,
    onCancelRadioAlarm: () -> Unit,
    onSelectSleepTimer: (Int) -> Unit,
    onToggleAutoUpdateCheck: (Boolean) -> Unit,
    onToggleAutoCatalogUpdate: (Boolean) -> Unit,
    onSyncCentralCatalogNow: () -> Unit,
    onCheckAppUpdatesNow: () -> Unit,
    onViewAppUpdateChangelog: () -> Unit,
    onUpdateCatalogOta: () -> Unit,
    onExportFavorites: () -> Unit,
    onExportFavoritesCsv: () -> Unit,
    onExportFavoritesFormat: ((String) -> Unit)? = null,
    onImportFavorites: () -> Unit,
    onImportLocalStations: () -> Unit,
    onOpenSubmitStation: () -> Unit,
    onRefreshSubmissions: () -> Unit,
    onPlaySubmissionStream: (GitHubStationSubmission) -> Unit,
    onCheckSubmissionStreamAndDuplicate: (GitHubStationSubmission, (StreamProbeResult, Boolean) -> Unit) -> Unit,
    onAdminAuthChanged: () -> Unit = {},
    onLocalCatalogChanged: (RadioStation?, String?) -> Unit = { _, _ -> },
    onPreviewStream: ((String, String) -> Unit)? = null,
    onStopPreview: (() -> Unit)? = null,
    favoriteCategories: List<FavoriteCategory> = emptyList(),
    onCreateFavoriteCategory: (String) -> Unit = {},
    onSelectFavoriteSortMode: (FavoriteSortMode) -> Unit = {},
    onSelectStartupScreen: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
) {
    val context = LocalContext.current
    var activeCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var whatsNewShowAll by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialCategoryToOpen, initialWhatsNewExpandAll) {
        if (!initialCategoryToOpen.isNullOrBlank()) {
            activeCategoryName = initialCategoryToOpen
            if (initialCategoryToOpen == SettingsCategory.WHATS_NEW.name) {
                whatsNewShowAll = initialWhatsNewExpandAll
            }
            onConsumedInitialCategory()
        }
    }
    val activeCategory = activeCategoryName?.let { name ->
        SettingsCategory.entries.firstOrNull { it.name == name }
    }

    val pendingProposalCount = remember(stationSubmissions) {
        stationSubmissions.count { it.status == SubmissionStatus.PENDING }
    }

    BackHandler(enabled = activeCategory != null) {
        activeCategoryName = null
    }

    if (activeCategory == null) {
        SettingsHubScreen(
            pendingProposalCount = pendingProposalCount,
            onOpenCategory = { cat -> activeCategoryName = cat.name },
        )
        return
    }

    val selectedState = stringResource(R.string.state_selected)
    val notSelectedState = stringResource(R.string.state_not_selected)
    val stateOn = stringResource(R.string.state_on)
    val stateOff = stringResource(R.string.state_off)

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Consistent pinned top-left "Nazad" button + section title on EVERY Android Settings sub-page
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { activeCategoryName = null },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("settings_back_button")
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
                text = categoryTitle(activeCategory),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .weight(1f)
                    .accessibleHeading(),
            )
        }
        HorizontalDivider()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

        when (activeCategory) {
            SettingsCategory.GENERAL -> {
                SectionHeading(stringResource(R.string.settings_theme_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        AppThemeMode.SYSTEM to stringResource(R.string.theme_system),
                        AppThemeMode.LIGHT to stringResource(R.string.theme_light),
                        AppThemeMode.DARK to stringResource(R.string.theme_dark),
                        AppThemeMode.HIGH_CONTRAST to stringResource(R.string.theme_high_contrast),
                    ).forEach { (mode, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.themeMode == mode,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectTheme(mode) },
                        )
                    }
                }
                HorizontalDivider()

                SectionHeading(stringResource(R.string.settings_text_size_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        TextScaleOption.NORMAL to stringResource(R.string.text_scale_normal),
                        TextScaleOption.LARGE to stringResource(R.string.text_scale_large),
                        TextScaleOption.EXTRA_LARGE to stringResource(R.string.text_scale_extra_large),
                        TextScaleOption.HUGE to stringResource(R.string.text_scale_huge),
                    ).forEach { (scale, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.textScale == scale,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectTextScale(scale) },
                        )
                    }
                }
                HorizontalDivider()

                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_bluetooth_auto_stop),
                    description = stringResource(R.string.setting_bluetooth_auto_stop_desc),
                    checked = settings.stopOnBluetoothDisconnect,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleStopOnBluetoothDisconnect,
                    tag = "setting_bluetooth_auto_stop_switch",
                )
                HorizontalDivider()

                SectionHeading(stringResource(R.string.settings_exit_behavior_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    AccessibleRadioRow(
                        label = stringResource(R.string.setting_exit_continue_background),
                        description = stringResource(R.string.setting_exit_continue_background_desc),
                        selected = settings.exitBehavior == AppExitBehavior.CONTINUE_IN_BACKGROUND,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { onSelectExitBehavior(AppExitBehavior.CONTINUE_IN_BACKGROUND) },
                        tag = "setting_exit_continue_background",
                    )
                    AccessibleRadioRow(
                        label = stringResource(R.string.setting_exit_stop_completely),
                        description = stringResource(R.string.setting_exit_stop_completely_desc),
                        selected = settings.exitBehavior == AppExitBehavior.STOP_ON_EXIT,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { onSelectExitBehavior(AppExitBehavior.STOP_ON_EXIT) },
                        tag = "setting_exit_stop_completely",
                    )
                }
                OutlinedButton(
                    onClick = onExitAppNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("action_exit_app_now")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_exit_app_now))
                }
            }

            SettingsCategory.LANGUAGE -> {
                SectionHeading(stringResource(R.string.settings_language_heading))
                val systemLabel = stringResource(R.string.language_system)
                val effectiveLabel = stringResource(appLanguageLabelRes(settings.language.effective()))
                var langQuery by rememberSaveable { mutableStateOf("") }
                Text(
                    text = stringResource(R.string.language_manual_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                OutlinedTextField(
                    value = langQuery,
                    onValueChange = { langQuery = it },
                    label = { Text(stringResource(R.string.lang_search_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(modifier = Modifier.selectableGroup()) {
                    if (langQuery.isBlank() || systemLabel.contains(langQuery.trim(), ignoreCase = true)) {
                        AccessibleRadioRow(
                            label = systemLabel,
                            description = stringResource(R.string.language_system_desc) + " " +
                                stringResource(R.string.language_system_current, effectiveLabel),
                            selected = settings.language.isSystem,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectLanguage(AppLanguage.SYSTEM, systemLabel) },
                            tag = "setting_language_system",
                        )
                    }
                    AppLanguage.manualLanguages.forEach { lang ->
                        val label = stringResource(appLanguageLabelRes(lang))
                        if (langQuery.isBlank() ||
                            label.contains(langQuery.trim(), ignoreCase = true) ||
                            lang.tag.contains(langQuery.trim(), ignoreCase = true)
                        ) {
                            AccessibleRadioRow(
                                label = label,
                                selected = settings.language == lang,
                                selectedState = selectedState,
                                notSelectedState = notSelectedState,
                                onSelect = { onSelectLanguage(lang, label) },
                                tag = "setting_language_${lang.name.lowercase(Locale.ROOT)}",
                                labelLanguageTag = lang.tag,
                            )
                        }
                    }
                }
            }

            SettingsCategory.PLAYBACK -> {
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_auto_play_last_station),
                    description = stringResource(R.string.setting_auto_play_last_station_desc),
                    checked = settings.autoPlayLastStation,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAutoPlayLastStation,
                    tag = "setting_auto_play_last_station_switch",
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_auto_reconnect),
                    description = stringResource(R.string.setting_auto_reconnect_desc),
                    checked = settings.autoReconnect,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAutoReconnect,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_auto_resume_call),
                    description = stringResource(R.string.setting_auto_resume_call_desc),
                    checked = settings.autoResumeAfterCall,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAutoResumeAfterCall,
                    tag = "setting_auto_resume_call_switch",
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_show_song_metadata),
                    description = stringResource(R.string.setting_show_song_metadata_desc),
                    checked = settings.showSongMetadata,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleShowSongMetadata,
                    tag = "setting_show_song_metadata_switch",
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_save_history),
                    description = stringResource(R.string.setting_save_history_desc),
                    checked = settings.saveListeningHistory,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleSaveHistory,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_auto_skip_broken),
                    description = stringResource(R.string.setting_auto_skip_broken_desc),
                    checked = settings.autoSkipBrokenStation,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAutoSkipBrokenStation,
                    tag = "setting_auto_skip_broken_switch",
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_fade_on_play_stop),
                    description = stringResource(R.string.setting_fade_on_play_stop_desc),
                    checked = settings.fadeOnPlayStopEnabled,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleFadeOnPlayStop,
                    tag = "setting_fade_on_play_stop_switch",
                )

                HorizontalDivider()
                SectionHeading(stringResource(R.string.setting_playback_buffer_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        5 to stringResource(R.string.setting_playback_buffer_fast),
                        15 to stringResource(R.string.setting_playback_buffer_balanced),
                        30 to stringResource(R.string.setting_playback_buffer_stable),
                    ).forEach { (sec, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.playbackBufferSeconds == sec,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectPlaybackBufferSeconds(sec) },
                        )
                    }
                }
                val reconnectLabel = stringResource(R.string.setting_max_reconnect_label, settings.maxReconnectAttempts)
                Text(
                    text = reconnectLabel,
                    style = MaterialTheme.typography.titleSmall,
                )
                Slider(
                    value = settings.maxReconnectAttempts.toFloat(),
                    onValueChange = { onChangeMaxReconnectAttempts(it.roundToInt().coerceIn(1, 10)) },
                    valueRange = 1f..10f,
                    steps = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = reconnectLabel },
                )

                HorizontalDivider()
                SectionHeading(stringResource(R.string.eq_heading))
                AccessibleSwitchRow(
                    title = stringResource(R.string.eq_enable),
                    description = stringResource(R.string.settings_cat_equalizer_sub),
                    checked = settings.equalizerEnabled,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleEqualizer,
                    tag = "setting_eq_enable_switch",
                )
                Button(
                    onClick = { activeCategoryName = SettingsCategory.EQUALIZER.name },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("playback_open_equalizer_btn")
                        .accessibleFocusRing(),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.eq_open_advanced_btn))
                }

                HorizontalDivider()
                SectionHeading(stringResource(R.string.alc_heading))
                AccessibleSwitchRow(
                    title = stringResource(R.string.alc_enable),
                    description = stringResource(R.string.alc_enable_desc),
                    checked = settings.alcEnabled,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAlc,
                    tag = "setting_alc_enable_switch",
                )

                HorizontalDivider()
                SectionHeading(stringResource(R.string.recording_section_heading))
                if (recordingState.isRecording) {
                    Text(
                        text = stringResource(
                            R.string.recording_active_label,
                            recordingState.stationName,
                            IcyStreamTrackSplitter.formatDuration(recordingState.elapsedSeconds),
                            IcyStreamTrackSplitter.formatBytes(recordingState.bytesWritten),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    if (recordingState.qualityLabel.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.recording_quality_label, recordingState.qualityLabel),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Button(
                    onClick = onToggleRecordingNow,
                    enabled = recordingState.isRecording || activeStation != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(
                        if (recordingState.isRecording) stringResource(R.string.recording_stop)
                        else stringResource(R.string.recording_start)
                    )
                }
                Text(text = stringResource(R.string.recording_mode_label), style = MaterialTheme.typography.labelLarge)
                Column(modifier = Modifier.selectableGroup()) {
                    AccessibleRadioRow(
                        label = stringResource(R.string.recording_mode_single),
                        selected = settings.recordingMode == RecordingMode.SINGLE_FILE,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { onSelectRecordingMode(RecordingMode.SINGLE_FILE) },
                    )
                    AccessibleRadioRow(
                        label = stringResource(R.string.recording_mode_split),
                        selected = settings.recordingMode == RecordingMode.SPLIT_BY_TRACK,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { onSelectRecordingMode(RecordingMode.SPLIT_BY_TRACK) },
                    )
                }
                val folderDisplay = settings.recordingFolderUri.ifBlank {
                    stringResource(R.string.recording_folder_default)
                }
                Text(
                    text = stringResource(R.string.recording_folder_label, folderDisplay),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onChooseRecordingFolder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.recording_choose_folder))
                }
                OutlinedButton(
                    onClick = { activeCategoryName = SettingsCategory.RECORDING.name },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.rec_open_full_hub_btn))
                }
            }

            SettingsCategory.RECORDING -> {
                RecordingHubSection(
                    settings = settings,
                    recordingState = recordingState,
                    recordingPlaybackState = recordingPlaybackState,
                    savedRecordings = savedRecordings,
                    isLoadingSavedRecordings = isLoadingSavedRecordings,
                    scheduledRecordings = scheduledRecordings,
                    canScheduleExactAlarms = canScheduleExactAlarms,
                    activeStation = activeStation,
                    favoriteStations = favoriteStations,
                    recentStations = recentStations,
                    onStartRecording = onStartRecordingWithCustomName,
                    onPauseRecording = onPauseRecording,
                    onResumeRecording = onResumeRecording,
                    onStopRecording = onStopRecordingNow,
                    onSelectRecordingMode = onSelectRecordingMode,
                    onSelectRecordingFormat = onSelectRecordingFormat,
                    onSelectRecordingQuality = onSelectRecordingQuality,
                    onChooseRecordingFolder = onChooseRecordingFolder,
                    onRefreshSavedRecordings = onRefreshSavedRecordings,
                    onPlaySavedRecording = onPlaySavedRecording,
                    onToggleSavedRecordingPlayPause = onToggleSavedRecordingPlayPause,
                    onSeekSavedRecordingTo = onSeekSavedRecordingTo,
                    onSeekSavedRecordingBy = onSeekSavedRecordingBy,
                    onStopSavedRecordingPlayback = onStopSavedRecordingPlayback,
                    onRenameSavedRecording = onRenameSavedRecording,
                    onDeleteSavedRecording = onDeleteSavedRecording,
                    onSearchStationsForScheduler = onSearchStationsForScheduler,
                    onSaveScheduledRecording = onSaveScheduledRecording,
                    onCancelScheduledRecording = onCancelScheduledRecordingById,
                )
            }

            SettingsCategory.EQUALIZER -> {
                EqualizerSection(
                    settings = settings,
                    onToggleEqualizer = onToggleEqualizer,
                    onSelectEqualizerPreset = onSelectEqualizerPreset,
                    onChangeEqualizerBand = onChangeEqualizerBand,
                    onChangePreamp = onChangeEqualizerPreamp,
                    onChangeBass = onChangeEqualizerBass,
                    onChangeMid = onChangeEqualizerMid,
                    onChangeTreble = onChangeEqualizerTreble,
                    onToggleBassBoost = onToggleBassBoost,
                    onChangeBassBoostStrength = onChangeBassBoostStrength,
                    onToggleVirtualSurround = onToggleVirtualSurround,
                    onChangeVirtualSurroundStrength = onChangeVirtualSurroundStrength,
                    onToggleLoudness = onToggleLoudness,
                    onChangeLoudnessStrength = onChangeLoudnessStrength,
                    onChangeBalance = onChangeAudioBalance,
                    onSelectOutputMode = onSelectAudioOutputMode,
                    onSaveCustomProfile = onSaveCustomEqProfile,
                    onLoadCustomProfile = onLoadCustomEqProfile,
                    onDeleteCustomProfile = onDeleteCustomEqProfile,
                    onResetDefaults = onResetEqualizerDefaults,
                )
            }

            SettingsCategory.ALARM -> {
                var alarmTimeText by remember(alarmConfig.formattedTime) {
                    mutableStateOf(alarmConfig.formattedTime)
                }
                var alarmRepeatDaily by remember(alarmConfig.repeatDaily) {
                    mutableStateOf(alarmConfig.repeatDaily)
                }
                var alarmVolumePercent by remember(alarmConfig.volumePercent) {
                    mutableIntStateOf(alarmConfig.volumePercent)
                }
                var alarmGradual by remember(alarmConfig.gradualVolume) {
                    mutableStateOf(alarmConfig.gradualVolume)
                }

                Text(
                    text = if (alarmConfig.enabled) {
                        val repeatText = if (alarmConfig.repeatDaily) {
                            stringResource(R.string.alarm_daily_label)
                        } else {
                            stringResource(R.string.alarm_once_label)
                        }
                        stringResource(
                            R.string.alarm_active_summary,
                            alarmConfig.formattedTime,
                            alarmConfig.stationName,
                            repeatText,
                        )
                    } else {
                        stringResource(R.string.alarm_none)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (alarmConfig.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.alarm_station_label,
                        activeStation?.name ?: alarmConfig.stationName.ifBlank {
                            stringResource(R.string.player_no_station)
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = alarmTimeText,
                    onValueChange = { alarmTimeText = it.take(5) },
                    label = { Text(stringResource(R.string.alarm_time_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.alarm_repeat_daily),
                    description = if (alarmRepeatDaily) stringResource(R.string.alarm_daily_label) else stringResource(R.string.alarm_once_label),
                    checked = alarmRepeatDaily,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = { alarmRepeatDaily = it },
                )
                val alarmVolLabel = stringResource(R.string.alarm_volume_label, alarmVolumePercent)
                Text(text = alarmVolLabel, style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = alarmVolumePercent.toFloat(),
                    onValueChange = { alarmVolumePercent = it.roundToInt().coerceIn(10, 100) },
                    valueRange = 10f..100f,
                    steps = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = alarmVolLabel },
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.alarm_gradual_volume),
                    description = stringResource(R.string.alarm_gradual_volume),
                    checked = alarmGradual,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = { alarmGradual = it },
                )
                Button(
                    onClick = {
                        val (h, m) = parseHourMinute(alarmTimeText, 7, 0)
                        onSetRadioAlarm(h, m, alarmRepeatDaily, alarmVolumePercent, alarmGradual)
                    },
                    enabled = activeStation != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.alarm_set_btn))
                }
                if (alarmConfig.enabled) {
                    OutlinedButton(
                        onClick = onCancelRadioAlarm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.alarm_cancel_btn))
                    }
                }
            }

            SettingsCategory.TIMER -> {
                var recTimerTimeText by remember(scheduledRecordingConfig.formattedStartTime) {
                    mutableStateOf(scheduledRecordingConfig.formattedStartTime)
                }
                var recTimerDurationText by remember(scheduledRecordingConfig.durationMinutes) {
                    mutableStateOf(scheduledRecordingConfig.durationMinutes.toString())
                }

                SectionHeading(stringResource(R.string.settings_sleep_timer_heading))
                if (sleepTimerRemainingSec > 0) {
                    Text(
                        text = stringResource(
                            R.string.sleep_timer_remaining,
                            formatDurationSeconds(sleepTimerRemainingSec),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(0, 15, 30, 45, 60, 90, 120).forEach { mins ->
                        val label = if (mins == 0) {
                            stringResource(R.string.sleep_timer_off)
                        } else {
                            stringResource(R.string.sleep_timer_minutes, mins)
                        }
                        val isSelected = if (mins == 0) {
                            sleepTimerRemainingSec == 0
                        } else {
                            sleepTimerRemainingSec > 0 && sleepTimerSelectedMinutes == mins
                        }
                        AccessibleRadioRow(
                            label = label,
                            selected = isSelected,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectSleepTimer(mins) },
                        )
                    }
                }

                HorizontalDivider()
                SectionHeading(stringResource(R.string.rec_timer_heading))
                Text(
                    text = if (scheduledRecordingConfig.enabled) {
                        stringResource(
                            R.string.rec_timer_active_summary,
                            scheduledRecordingConfig.stationName,
                            scheduledRecordingConfig.formattedStartTime,
                            scheduledRecordingConfig.durationMinutes,
                        )
                    } else {
                        stringResource(R.string.rec_timer_none)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (scheduledRecordingConfig.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.rec_timer_station_label,
                        activeStation?.name ?: scheduledRecordingConfig.stationName.ifBlank {
                            stringResource(R.string.player_no_station)
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = recTimerTimeText,
                        onValueChange = { recTimerTimeText = it.take(5) },
                        label = { Text(stringResource(R.string.rec_timer_start_time_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = recTimerDurationText,
                        onValueChange = { recTimerDurationText = it.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.rec_timer_duration_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(
                    onClick = {
                        val (h, m) = parseHourMinute(recTimerTimeText, 21, 0)
                        val dur = recTimerDurationText.toIntOrNull()?.coerceIn(5, 360) ?: 60
                        onScheduleRecordingTimer(h, m, dur)
                    },
                    enabled = activeStation != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.rec_timer_schedule_btn))
                }
                if (scheduledRecordingConfig.enabled) {
                    OutlinedButton(
                        onClick = onCancelRecordingTimer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.rec_timer_cancel_btn))
                    }
                }
                OutlinedButton(
                    onClick = { activeCategoryName = SettingsCategory.RECORDING.name },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.rec_open_full_hub_btn))
                }
            }

            SettingsCategory.NOTIFICATIONS -> {
                Text(
                    text = stringResource(R.string.settings_notifications_desc),
                    style = MaterialTheme.typography.bodyMedium,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_show_song_metadata),
                    description = stringResource(R.string.setting_show_song_metadata_desc),
                    checked = settings.showSongMetadata,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleShowSongMetadata,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_notify_stream_error),
                    description = stringResource(R.string.setting_notify_stream_error_desc),
                    checked = settings.notifyOnStreamError,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleNotifyOnStreamError,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_announce_song_changes),
                    description = stringResource(R.string.setting_announce_song_changes_desc),
                    checked = settings.announceSongChanges,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAnnounceSongChanges,
                )
                var notifFeedback by remember { mutableStateOf("") }
                val notifTestMsg = stringResource(R.string.notif_test_msg)
                OutlinedButton(
                    onClick = {
                        notifFeedback = notifTestMsg
                        Toast.makeText(context, notifTestMsg, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.notif_test_btn))
                }
                if (notifFeedback.isNotBlank()) {
                    Text(
                        text = notifFeedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.settings_open_system_notifications))
                }
            }

            SettingsCategory.ACCESSIBILITY -> {
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_talkback_verbose),
                    description = stringResource(R.string.setting_talkback_verbose_desc),
                    checked = settings.talkBackVerbose,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleTalkBackVerbose,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_visual_animations),
                    description = stringResource(R.string.setting_visual_animations_desc),
                    checked = settings.enableVisualAnimations,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleVisualAnimations,
                    tag = "setting_visual_animations_switch",
                )
                HorizontalDivider()
                SectionHeading(stringResource(R.string.settings_text_size_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        TextScaleOption.NORMAL to stringResource(R.string.text_scale_normal),
                        TextScaleOption.LARGE to stringResource(R.string.text_scale_large),
                        TextScaleOption.EXTRA_LARGE to stringResource(R.string.text_scale_extra_large),
                        TextScaleOption.HUGE to stringResource(R.string.text_scale_huge),
                    ).forEach { (scale, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.textScale == scale,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectTextScale(scale) },
                        )
                    }
                }
                HorizontalDivider()
                var a11yTestFeedback by remember { mutableStateOf("") }
                val a11yTestMsg = stringResource(R.string.a11y_test_talkback_msg)
                Button(
                    onClick = { a11yTestFeedback = a11yTestMsg },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.a11y_test_talkback_btn))
                }
                if (a11yTestFeedback.isNotBlank()) {
                    Text(
                        text = a11yTestFeedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
                HorizontalDivider()
                SectionHeading(stringResource(R.string.settings_keyboard_heading))
                Text(
                    text = stringResource(R.string.settings_keyboard_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            SettingsCategory.CATALOG_SYNC -> {
                SectionHeading(stringResource(R.string.catalog_scope_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        CatalogScope.ALL to stringResource(R.string.catalog_scope_all),
                        CatalogScope.DOMESTIC_ONLY to stringResource(R.string.catalog_scope_domestic),
                        CatalogScope.WORLD_ONLY to stringResource(R.string.catalog_scope_world),
                    ).forEach { (scope, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.catalogScope == scope,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectCatalogScope(scope, label) },
                            tag = "setting_catalog_scope_${scope.name.lowercase()}",
                        )
                    }
                }

                HorizontalDivider()
                // Separate Auto-Update App & Auto-Update Catalog toggles!
                SectionHeading(stringResource(R.string.settings_app_update_heading))
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_auto_update_check),
                    description = stringResource(R.string.setting_auto_update_check_desc),
                    checked = settings.autoUpdateCheckEnabled,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAutoUpdateCheck,
                    tag = "setting_auto_update_switch",
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_auto_catalog_update),
                    description = stringResource(R.string.setting_auto_catalog_update_desc),
                    checked = settings.autoCatalogUpdateEnabled,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAutoCatalogUpdate,
                    tag = "setting_auto_catalog_update_switch",
                )

                Text(
                    text = stringResource(R.string.update_current_version, updateState.currentVersionName),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val availableVersionText = if (updateState.hasNewerVersion && updateState.availableRelease != null) {
                    stringResource(R.string.update_available_version, updateState.availableRelease.versionName)
                } else {
                    stringResource(R.string.update_available_none)
                }
                Text(
                    text = availableVersionText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (updateState.hasNewerVersion) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val lastCheckFormatted = formatUpdateDate(
                    updateState.lastCheckUtc.ifBlank { settings.lastUpdateCheckUtc }
                ).ifBlank { stringResource(R.string.update_last_check_never) }
                Text(
                    text = stringResource(R.string.update_last_check, lastCheckFormatted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val statusLabel = when {
                    updateState.checkStatus == UpdateCheckStatus.CHECKING -> stringResource(R.string.update_status_checking)
                    updateState.checkStatus == UpdateCheckStatus.OFFLINE_OR_ERROR ->
                        formatLocalizedUpdateError(context, updateState.errorKind, updateState.errorDetail)
                    updateState.hasNewerVersion && updateState.availableRelease != null ->
                        stringResource(R.string.update_status_available, updateState.availableRelease.versionName)
                    updateState.checkStatus == UpdateCheckStatus.UP_TO_DATE ->
                        stringResource(R.string.update_status_up_to_date)
                    settings.lastUpdateStatus == UpdateCheckWorker.STATUS_ERROR ->
                        stringResource(R.string.update_status_error)
                    settings.lastUpdateStatus == UpdateCheckWorker.STATUS_UP_TO_DATE ->
                        stringResource(R.string.update_status_up_to_date)
                    else -> stringResource(R.string.update_status_idle)
                }
                Text(
                    text = stringResource(R.string.update_last_status, statusLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (updateState.checkStatus == UpdateCheckStatus.OFFLINE_OR_ERROR) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Button(
                    onClick = onCheckAppUpdatesNow,
                    enabled = updateState.checkStatus != UpdateCheckStatus.CHECKING,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("action_check_app_updates")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_check_app_updates))
                }
                if (updateState.availableRelease != null) {
                    OutlinedButton(
                        onClick = onViewAppUpdateChangelog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("action_view_update_changelog")
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.action_view_update_changelog))
                    }
                }

                // Direct manual download links & installation procedures for Android, Windows, and Linux
                val androidDirectUrl = updateState.availableRelease?.apkDownloadUrl?.takeIf { it.isNotBlank() }
                    ?: com.dareworldradio.android.data.update.GitHubReleaseChecker.ANDROID_LATEST_DOWNLOAD_URL
                val windowsDirectUrl = com.dareworldradio.android.data.update.GitHubReleaseChecker.WINDOWS_LATEST_DOWNLOAD_URL
                val linuxDirectUrl = com.dareworldradio.android.data.update.GitHubReleaseChecker.LINUX_LATEST_DOWNLOAD_URL
                val openDirectUrl: (String) -> Unit = { url ->
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_direct_links_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.update_direct_links_heading),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.accessibleHeading(),
                        )
                        OutlinedButton(
                            onClick = { openDirectUrl(androidDirectUrl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_direct_download_android")
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.update_direct_download_android))
                        }
                        Text(
                            text = androidDirectUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { openDirectUrl(windowsDirectUrl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_direct_download_windows")
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.update_direct_download_windows))
                        }
                        Text(
                            text = windowsDirectUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { openDirectUrl(linuxDirectUrl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_direct_download_linux")
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.update_direct_download_linux))
                        }
                        Text(
                            text = linuxDirectUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = stringResource(R.string.update_install_guides_heading),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.accessibleHeading(),
                        )
                        Text(
                            text = stringResource(R.string.update_install_guides_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("settings_install_guides_body"),
                        )
                    }
                }

                HorizontalDivider()
                SectionHeading(stringResource(R.string.settings_catalog_heading))
                Text(
                    text = "${catalogStats.catalogVersion} • ${PluralFormatter.formatCatalogStatsSummary(catalogStats.totalStations, catalogStats.countryCount, catalogStats.cityCount, settings.language.effectiveTag())}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                val lastSyncFormatted = formatUpdateDate(settings.lastCatalogSyncUtc)
                    .ifBlank { stringResource(R.string.update_last_check_never) }
                Text(
                    text = stringResource(R.string.catalog_last_sync_label, lastSyncFormatted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onSyncCentralCatalogNow,
                    enabled = !isRefreshingCatalog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.catalog_sync_central_now))
                }
                OutlinedButton(
                    onClick = onUpdateCatalogOta,
                    enabled = !isUpdatingCatalogOta,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.catalog_ota_update))
                }

                HorizontalDivider()
                SectionHeading(stringResource(R.string.settings_sync_heading))
                Text(
                    text = stringResource(R.string.settings_sync_desc),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = onExportFavorites,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_export_favorites))
                }
                OutlinedButton(
                    onClick = onExportFavoritesCsv,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_export_favorites_csv))
                }
                if (onExportFavoritesFormat != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onExportFavoritesFormat("txt") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).accessibleFocusRing(),
                        ) { Text("TXT") }
                        OutlinedButton(
                            onClick = { onExportFavoritesFormat("m3u") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).accessibleFocusRing(),
                        ) { Text("M3U") }
                        OutlinedButton(
                            onClick = { onExportFavoritesFormat("pls") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).accessibleFocusRing(),
                        ) { Text("PLS") }
                        OutlinedButton(
                            onClick = { onExportFavoritesFormat("xml") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).accessibleFocusRing(),
                        ) { Text("XML") }
                    }
                }
                OutlinedButton(
                    onClick = onImportFavorites,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_import_favorites))
                }
                OutlinedButton(
                    onClick = onImportLocalStations,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_import_station_file))
                }
            }

            SettingsCategory.SUBMIT_STATIONS -> {
                LaunchedEffect(Unit) {
                    if (stationSubmissions.isEmpty() && !isLoadingSubmissions) {
                        onRefreshSubmissions()
                    }
                }
                Text(
                    text = stringResource(R.string.settings_submit_stations_intro),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = onOpenSubmitStation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_submit_station_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.settings_submit_station_cta))
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_submit_guide_title),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.accessibleHeading(),
                        )
                        Text(
                            text = stringResource(R.string.settings_submit_guide_body),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = stringResource(R.string.settings_submit_review_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { activeCategoryName = SettingsCategory.ADMIN_PROPOSALS.name },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(
                        if (pendingProposalCount > 0) {
                            "${stringResource(R.string.settings_cat_admin_proposals)} (${stringResource(R.string.admin_new_proposals_badge, pendingProposalCount)})"
                        } else {
                            stringResource(R.string.settings_cat_admin_proposals)
                        }
                    )
                }
                if (stationSubmissions.isNotEmpty()) {
                    HorizontalDivider()
                    SectionHeading(stringResource(R.string.settings_submit_public_status_heading))
                    stationSubmissions.take(10).forEach { item ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "#${item.issueNumber} • ${item.stationName}",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${item.country.ifBlank { "-" }} • ${statusLabelFor(item.status)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            SettingsCategory.ADMIN_PROPOSALS -> {
                var showProblemAdminDialog by remember { mutableStateOf(false) }
                Button(
                    onClick = { showProblemAdminDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_open_problem_reports_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.admin_btn_open_reports))
                }
                if (showProblemAdminDialog) {
                    val hostContext = LocalContext.current
                    AdminReportsDialog(
                        onDismiss = { showProblemAdminDialog = false },
                        onAnnounce = { msg ->
                            Toast.makeText(hostContext, msg, Toast.LENGTH_SHORT).show()
                        },
                        onAdminAuthChanged = onAdminAuthChanged,
                        onLocalCatalogChanged = onLocalCatalogChanged,
                        onPreviewStream = onPreviewStream,
                        onStopPreview = onStopPreview,
                    )
                }
                AdminProposalsSubScreen(
                    submissions = stationSubmissions,
                    isLoading = isLoadingSubmissions,
                    error = submissionsError,
                    onRefresh = onRefreshSubmissions,
                    onPlayStream = onPlaySubmissionStream,
                    onCheckStreamAndDuplicate = onCheckSubmissionStreamAndDuplicate,
                )
            }

            SettingsCategory.ABOUT_APP -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0C2256)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = null,
                                modifier = Modifier.size(80.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${stringResource(R.string.app_name)} • ${stringResource(R.string.app_version_label, BuildConfig.VERSION_NAME)}",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.accessibleHeading(),
                            )
                            Text(
                                text = stringResource(R.string.app_author),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    text = "${catalogStats.catalogVersion} • ${PluralFormatter.formatCatalogStatsSummary(catalogStats.totalStations, catalogStats.countryCount, catalogStats.cityCount, settings.language.effectiveTag())}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.app_about_summary),
                    style = MaterialTheme.typography.bodyMedium,
                )
                var showLicenseDialog by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { showLicenseDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("about_view_license_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.about_view_license))
                }
                if (showLicenseDialog) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showLicenseDialog = false },
                        title = { Text(stringResource(R.string.license_dialog_title)) },
                        text = { Text(stringResource(R.string.license_dialog_summary)) },
                        confirmButton = {
                            Button(
                                onClick = { showLicenseDialog = false },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("license_i_agree_btn"),
                            ) {
                                Text(stringResource(R.string.license_btn_i_agree))
                            }
                        },
                    )
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/daretadija-code/dare-world-radio"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.about_open_windows_repo))
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/daretadija-code/dare-world-radio-android"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.about_open_android_repo))
                }
                val diagCopiedMsg = stringResource(R.string.about_app_diagnostics_copied)
                var diagFeedback by remember { mutableStateOf("") }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val diag = buildString {
                            appendLine("Dare World Radio ${BuildConfig.VERSION_NAME} (Android)")
                            appendLine("Version Code: ${BuildConfig.VERSION_CODE}")
                            appendLine("Android SDK: ${android.os.Build.VERSION.SDK_INT}")
                            appendLine("Language: ${settings.language.effectiveTag()}")
                            appendLine("Stations: ${catalogStats.totalStations}")
                            appendLine("GitHub: https://github.com/daretadija-code/dare-world-radio-android")
                        }
                        cm?.setPrimaryClip(ClipData.newPlainText("Dare World Radio Diagnostics", diag))
                        diagFeedback = diagCopiedMsg
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.about_app_copy_diagnostics))
                }
                if (diagFeedback.isNotBlank()) {
                    Text(
                        text = diagFeedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
            }

            SettingsCategory.WHATS_NEW -> {
                WhatsNewCategoryContent(
                    versionHistory = versionHistory,
                    languageTag = settings.language.effectiveTag(),
                    showAllReleases = whatsNewShowAll,
                    onToggleShowAll = { whatsNewShowAll = !whatsNewShowAll },
                    selectedState = selectedState,
                    notSelectedState = notSelectedState,
                )
            }

            SettingsCategory.DOWNLOAD_STATS -> {
                DownloadStatsSubScreen()
            }

            SettingsCategory.COMMUNITY -> {
                CommunityCategoryContent()
                val shareText = stringResource(R.string.community_share_text)
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(
                                Intent.createChooser(sendIntent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.community_share_app))
                }
                OutlinedButton(
                    onClick = { activeCategoryName = SettingsCategory.SUBMIT_STATIONS.name },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.settings_cat_submit))
                }
            }

            SettingsCategory.ABOUT_AUTHOR -> {
                Text(
                    text = stringResource(R.string.app_author),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.accessibleHeading(),
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Text(
                        text = stringResource(R.string.about_author_bio),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp),
                    )
                }
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Dare988"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.about_author_telegram))
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:dare.tadija@gmail.com"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.about_author_email))
                }
                val contactCopiedMsg = stringResource(R.string.about_author_contact_copied)
                var authorCopyFeedback by remember { mutableStateOf("") }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val contact = "Darko Tadić – Dare\nEmail: dare.tadija@gmail.com\nTelegram: https://t.me/Dare988\nGitHub: https://github.com/daretadija-code/dare-world-radio"
                        cm?.setPrimaryClip(ClipData.newPlainText("Author Contact", contact))
                        authorCopyFeedback = contactCopiedMsg
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.about_author_copy_contact))
                }
                if (authorCopyFeedback.isNotBlank()) {
                    Text(
                        text = authorCopyFeedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
                OutlinedButton(
                    onClick = { activeCategoryName = SettingsCategory.COMMUNITY.name },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.settings_cat_community))
                }
            }

            SettingsCategory.PRIVACY_HISTORY -> {
                SectionHeading(stringResource(R.string.settings_cat_privacy_history))
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_save_history),
                    description = stringResource(R.string.setting_save_history_desc),
                    checked = settings.saveListeningHistory,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleSaveHistory,
                )
                HorizontalDivider()
                SectionHeading(stringResource(R.string.setting_max_history_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(50, 100, 250, 500).forEach { limit ->
                        AccessibleRadioRow(
                            label = stringResource(R.string.setting_max_history_option, limit),
                            selected = settings.maxHistoryItems == limit,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectMaxHistoryItems(limit) },
                        )
                    }
                }
                HorizontalDivider()
                Text(
                    text = stringResource(R.string.privacy_local_notice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onClearHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.privacy_clear_history_btn))
                }
            }

            SettingsCategory.KEYBOARD_SHORTCUTS -> {
                SectionHeading(stringResource(R.string.shortcuts_heading))
                var shortcutQuery by rememberSaveable { mutableStateOf("") }
                var shortcutCopyFeedback by remember { mutableStateOf("") }
                val shortcutsCopiedMsg = stringResource(R.string.shortcuts_copied)
                val shortcuts = listOf(
                    "F2 / Ctrl+P" to stringResource(R.string.shortcut_play_pause),
                    "Ctrl+S" to stringResource(R.string.shortcut_stop),
                    "Ctrl+Up / Ctrl+Down" to stringResource(R.string.shortcut_volume),
                    "Ctrl+M" to stringResource(R.string.shortcut_mute),
                    "Ctrl+Right / Ctrl+Left" to stringResource(R.string.shortcut_next_prev),
                    "F3" to stringResource(R.string.shortcut_record),
                    "F4" to stringResource(R.string.shortcut_record_song),
                    "Shift+F5" to stringResource(R.string.shortcut_quick_fav),
                    "F11" to stringResource(R.string.shortcut_announce),
                    "Ctrl+F" to stringResource(R.string.shortcut_search),
                    "Ctrl+L" to stringResource(R.string.shortcut_random),
                )
                OutlinedTextField(
                    value = shortcutQuery,
                    onValueChange = { shortcutQuery = it },
                    label = { Text(stringResource(R.string.shortcuts_search_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val text = shortcuts.joinToString("\n") { (k, d) -> "$k: $d" }
                        cm?.setPrimaryClip(ClipData.newPlainText("Dare World Radio Shortcuts", text))
                        shortcutCopyFeedback = shortcutsCopiedMsg
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.shortcuts_copy_btn))
                }
                if (shortcutCopyFeedback.isNotBlank()) {
                    Text(
                        text = shortcutCopyFeedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
                shortcuts.filter { (k, d) ->
                    shortcutQuery.isBlank() ||
                        k.contains(shortcutQuery.trim(), ignoreCase = true) ||
                        d.contains(shortcutQuery.trim(), ignoreCase = true)
                }.forEach { (keys, desc) ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(keys, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text(desc, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }

            SettingsCategory.IMPORT_EXPORT -> {
                SectionHeading(stringResource(R.string.import_export_heading))
                Text(
                    text = stringResource(R.string.import_export_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onExportFavorites,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.import_export_json_btn))
                }
                OutlinedButton(
                    onClick = onExportFavoritesCsv,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.import_export_csv_btn))
                }
                OutlinedButton(
                    onClick = onImportFavorites,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.import_export_import_btn))
                }
                OutlinedButton(
                    onClick = onImportLocalStations,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.import_export_local_btn))
                }
            }

            SettingsCategory.FAVORITES_COLLECTIONS -> {
                SectionHeading(stringResource(R.string.settings_cat_favorites_collections))
                Text(
                    text = stringResource(R.string.collections_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                var newCollectionInput by rememberSaveable { mutableStateOf("") }
                var collectionFeedback by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = newCollectionInput,
                    onValueChange = { newCollectionInput = it },
                    label = { Text(stringResource(R.string.collections_new_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val clean = newCollectionInput.trim()
                        if (clean.isNotEmpty()) {
                            onCreateFavoriteCategory(clean)
                            newCollectionInput = ""
                            collectionFeedback = context.getString(R.string.collections_created_msg, clean)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.collections_create_btn))
                }
                if (collectionFeedback.isNotBlank()) {
                    Text(
                        text = collectionFeedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
                HorizontalDivider()
                SectionHeading(stringResource(R.string.collections_existing_heading, favoriteCategories.size))
                favoriteCategories.forEach { cat ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(cat.name, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                HorizontalDivider()
                SectionHeading(stringResource(R.string.collections_sort_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        FavoriteSortMode.ADDED_NEWEST_FIRST to stringResource(R.string.fav_sort_newest),
                        FavoriteSortMode.ADDED_OLDEST_FIRST to stringResource(R.string.fav_sort_oldest),
                        FavoriteSortMode.NAME_ASC to stringResource(R.string.fav_sort_name_asc),
                        FavoriteSortMode.NAME_DESC to stringResource(R.string.fav_sort_name_desc),
                        FavoriteSortMode.MANUAL to stringResource(R.string.fav_sort_manual),
                    ).forEach { (mode, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.favoriteSortMode == mode,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectFavoriteSortMode(mode) },
                        )
                    }
                }
            }

            SettingsCategory.AUDIO_DEVICES_SOUND -> {
                SectionHeading(stringResource(R.string.audio_devices_heading))
                var refreshTick by remember { mutableIntStateOf(0) }
                var audioResetFeedback by remember { mutableStateOf("") }
                val audioResetDoneMsg = stringResource(R.string.audio_reset_done)
                val typeSpeaker = stringResource(R.string.audio_type_speaker)
                val typeWired = stringResource(R.string.audio_type_wired)
                val typeBluetooth = stringResource(R.string.audio_type_bluetooth)
                val typeUsb = stringResource(R.string.audio_type_usb)
                val typeHdmi = stringResource(R.string.audio_type_hdmi)
                val typeGeneric = stringResource(R.string.audio_type_generic)
                val outputDevices = remember(refreshTick, context, typeSpeaker, typeWired, typeBluetooth, typeUsb, typeHdmi, typeGeneric) {
                    runCatching {
                        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                            ?.map { dev ->
                                val typeName = when (dev.type) {
                                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> typeSpeaker
                                    AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> typeWired
                                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> typeBluetooth
                                    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> typeUsb
                                    AudioDeviceInfo.TYPE_HDMI -> typeHdmi
                                    else -> typeGeneric
                                }
                                val label = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeName
                                "$typeName — $label"
                            }
                            ?.distinct()
                            .orEmpty()
                    }.getOrDefault(emptyList())
                }
                Text(
                    text = stringResource(R.string.audio_devices_available),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (outputDevices.isEmpty()) {
                    Text(
                        text = stringResource(R.string.audio_devices_default),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    outputDevices.forEach { devLabel ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = devLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { refreshTick++ },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.audio_refresh_btn))
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.audio_system_settings_btn))
                }
                HorizontalDivider()
                SectionHeading(stringResource(R.string.audio_output_mode_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        AudioOutputMode.STEREO to stringResource(R.string.audio_mode_stereo),
                        AudioOutputMode.MONO to stringResource(R.string.audio_mode_mono),
                    ).forEach { (mode, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.audioOutputMode == mode,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectAudioOutputMode(mode) },
                        )
                    }
                }
                HorizontalDivider()
                Text(
                    text = stringResource(R.string.audio_balance_label, settings.audioBalance),
                    style = MaterialTheme.typography.titleSmall,
                )
                val balanceCd = stringResource(R.string.audio_balance_cd, settings.audioBalance)
                Slider(
                    value = settings.audioBalance.toFloat(),
                    onValueChange = { onChangeAudioBalance(it.roundToInt()) },
                    valueRange = -100f..100f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = balanceCd },
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.audio_alc_title),
                    description = stringResource(R.string.audio_alc_desc),
                    checked = settings.alcEnabled,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAlc,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_bluetooth_auto_stop),
                    description = stringResource(R.string.setting_bluetooth_auto_stop_desc),
                    checked = settings.stopOnBluetoothDisconnect,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleStopOnBluetoothDisconnect,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_fade_on_play_stop),
                    description = stringResource(R.string.setting_fade_on_play_stop_desc),
                    checked = settings.fadeOnPlayStopEnabled,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleFadeOnPlayStop,
                )
                OutlinedButton(
                    onClick = {
                        onSelectAudioOutputMode(AudioOutputMode.STEREO)
                        onChangeAudioBalance(0)
                        if (settings.alcEnabled) onToggleAlc(false)
                        if (!settings.fadeOnPlayStopEnabled) onToggleFadeOnPlayStop(true)
                        audioResetFeedback = audioResetDoneMsg
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.audio_reset_btn))
                }
                if (audioResetFeedback.isNotBlank()) {
                    Text(
                        text = audioResetFeedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
            }

            SettingsCategory.PERSONALIZATION -> {
                SectionHeading(stringResource(R.string.pers_heading))
                var persResetFeedback by remember { mutableStateOf("") }
                val persResetDoneMsg = stringResource(R.string.pers_reset_done)
                Text(
                    text = stringResource(R.string.pers_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        "HOME" to stringResource(R.string.pers_startup_home),
                        "FAVORITES" to stringResource(R.string.pers_startup_favorites),
                        "SEARCH" to stringResource(R.string.pers_startup_search),
                        "RECENT" to stringResource(R.string.pers_startup_recent),
                    ).forEach { (key, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.startupScreen.equals(key, ignoreCase = true),
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectStartupScreen(key) },
                        )
                    }
                }
                HorizontalDivider()
                SectionHeading(stringResource(R.string.settings_theme_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        AppThemeMode.SYSTEM to stringResource(R.string.theme_system),
                        AppThemeMode.LIGHT to stringResource(R.string.theme_light),
                        AppThemeMode.DARK to stringResource(R.string.theme_dark),
                        AppThemeMode.HIGH_CONTRAST to stringResource(R.string.theme_high_contrast),
                    ).forEach { (mode, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.themeMode == mode,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectTheme(mode) },
                        )
                    }
                }
                HorizontalDivider()
                SectionHeading(stringResource(R.string.settings_text_size_heading))
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        TextScaleOption.NORMAL to stringResource(R.string.text_scale_normal),
                        TextScaleOption.LARGE to stringResource(R.string.text_scale_large),
                        TextScaleOption.EXTRA_LARGE to stringResource(R.string.text_scale_extra_large),
                        TextScaleOption.HUGE to stringResource(R.string.text_scale_huge),
                    ).forEach { (scale, label) ->
                        AccessibleRadioRow(
                            label = label,
                            selected = settings.textScale == scale,
                            selectedState = selectedState,
                            notSelectedState = notSelectedState,
                            onSelect = { onSelectTextScale(scale) },
                        )
                    }
                }
                HorizontalDivider()
                AccessibleSwitchRow(
                    title = stringResource(R.string.pers_animations_title),
                    description = stringResource(R.string.pers_animations_desc),
                    checked = settings.enableVisualAnimations,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleVisualAnimations,
                )
                OutlinedButton(
                    onClick = {
                        onSelectStartupScreen("HOME")
                        onSelectTheme(AppThemeMode.SYSTEM)
                        onSelectTextScale(TextScaleOption.NORMAL)
                        if (!settings.enableVisualAnimations) onToggleVisualAnimations(true)
                        persResetFeedback = persResetDoneMsg
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.pers_reset_btn))
                }
                if (persResetFeedback.isNotBlank()) {
                    Text(
                        text = persResetFeedback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
            }

            SettingsCategory.NETWORK_QUALITY -> {
                val netScope = rememberCoroutineScope()
                val netHostView = LocalView.current
                var isTestingNet by remember { mutableStateOf(false) }
                var netTestResult by remember { mutableStateOf("") }

                SectionHeading(stringResource(R.string.set460_net_title))
                Text(
                    text = stringResource(R.string.set460_net_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.set460_net_timeout_label, settings.streamConnectTimeoutSeconds),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.streamConnectTimeoutSeconds.toFloat(),
                    onValueChange = { onChangeStreamConnectTimeoutSeconds(it.roundToInt()) },
                    valueRange = 5f..30f,
                    steps = 24,
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = context.getString(R.string.set460_net_timeout_label, settings.streamConnectTimeoutSeconds)
                    },
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_auto_reconnect),
                    description = stringResource(R.string.setting_auto_reconnect_desc),
                    checked = settings.autoReconnect,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAutoReconnect,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.set460_net_low_bandwidth_title),
                    description = stringResource(R.string.set460_net_low_bandwidth_desc),
                    checked = settings.lowBandwidthMode,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleLowBandwidthMode,
                )
                Button(
                    onClick = {
                        if (isTestingNet) return@Button
                        isTestingNet = true
                        netTestResult = "..."
                        netScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            val start = System.currentTimeMillis()
                            val probe = runCatching {
                                val conn = (java.net.URL("https://de1.api.radio-browser.info/json/stats").openConnection() as java.net.HttpURLConnection).apply {
                                    requestMethod = "HEAD"
                                    connectTimeout = settings.streamConnectTimeoutSeconds * 1000
                                    readTimeout = 8_000
                                }
                                try {
                                    val code = conn.responseCode
                                    val ms = System.currentTimeMillis() - start
                                    "OK (HTTP $code, ${ms} ms)"
                                } finally {
                                    conn.disconnect()
                                }
                            }.getOrElse { err ->
                                "Error: ${err.localizedMessage ?: "Offline"}"
                            }
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                isTestingNet = false
                                netTestResult = probe
                                netHostView.announceForAccessibility(probe)
                            }
                        }
                    },
                    enabled = !isTestingNet,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(if (isTestingNet) "..." else stringResource(R.string.admin_check_stream_dup_btn))
                }
                if (netTestResult.isNotBlank()) {
                    Text(
                        text = netTestResult,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
            }

            SettingsCategory.AUDIO_OUTPUT_ROUTING -> {
                var outputDevicesSummary by remember { mutableStateOf("") }
                fun detectOutputs(): String = runCatching {
                    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    val devices = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
                    devices.map { d ->
                        when (d.type) {
                            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth: ${d.productName}"
                            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headphones"
                            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio"
                            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
                            else -> d.productName?.toString().orEmpty()
                        }
                    }.filter { it.isNotBlank() }.distinct().take(4).joinToString(" • ")
                }.getOrDefault("Speaker")
                LaunchedEffect(Unit) { outputDevicesSummary = detectOutputs() }

                SectionHeading(stringResource(R.string.set460_out_title))
                Text(
                    text = stringResource(R.string.set460_out_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${outputDevicesSummary.ifBlank { "Speaker" }} • ${settings.audioOutputMode.name} • Balance ${settings.audioBalance}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.set460_out_volume_label, settings.playerVolumePercent),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.playerVolumePercent.toFloat().coerceIn(0f, 100f),
                    onValueChange = { onChangePlayerVolumePercent(it.roundToInt()) },
                    valueRange = 0f..100f,
                    steps = 19,
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = context.getString(R.string.set460_out_volume_label, settings.playerVolumePercent)
                    },
                )
                OutlinedButton(
                    onClick = { onChangePlayerVolumePercent(50) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.set460_out_btn_reset50))
                }
                OutlinedButton(
                    onClick = { outputDevicesSummary = detectOutputs() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.admin_refresh_btn))
                }
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_bluetooth_auto_stop),
                    description = stringResource(R.string.setting_bluetooth_auto_stop_desc),
                    checked = settings.stopOnBluetoothDisconnect,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleStopOnBluetoothDisconnect,
                )
            }

            SettingsCategory.BACKGROUND_POWER -> {
                val powerManager = remember(context) {
                    context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                }
                val unrestrictedBattery = remember(powerManager) {
                    runCatching { powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(false)
                }
                SectionHeading(stringResource(R.string.set460_bg_title))
                Text(
                    text = stringResource(R.string.set460_bg_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) • Battery: ${if (unrestrictedBattery) "Unrestricted" else "Optimized"}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                AccessibleSwitchRow(
                    title = stringResource(R.string.set460_bg_keep_awake_title),
                    description = stringResource(R.string.set460_bg_keep_awake_desc),
                    checked = settings.keepScreenAwakeWhilePlaying,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleKeepScreenAwakeWhilePlaying,
                )
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_auto_resume_call),
                    description = stringResource(R.string.setting_auto_resume_call_desc),
                    checked = settings.autoResumeAfterCall,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleAutoResumeAfterCall,
                )
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.set460_bg_btn_battery_settings))
                }
            }

            SettingsCategory.STORAGE_CACHE -> {
                SectionHeading(stringResource(R.string.set460_store_title))
                var storageInfo by remember { mutableStateOf("") }
                fun calcStorage(): String {
                    fun dirBytes(f: java.io.File?): Long =
                        f?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
                    val cacheMb = dirBytes(context.cacheDir) / (1024.0 * 1024.0)
                    val filesMb = dirBytes(context.filesDir) / (1024.0 * 1024.0)
                    val dbMb = dirBytes(context.getDatabasePath("catalog.db").parentFile) / (1024.0 * 1024.0)
                    return context.getString(
                        R.string.set460_store_summary_fmt,
                        String.format(Locale.US, "%.1f", dbMb),
                        String.format(Locale.US, "%.1f", filesMb),
                        String.format(Locale.US, "%.2f", cacheMb),
                    )
                }
                LaunchedEffect(Unit) { storageInfo = calcStorage() }
                Text(
                    text = stringResource(R.string.set460_store_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = storageInfo.ifBlank { calcStorage() },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp).politeLiveRegion(),
                    )
                }
                OutlinedButton(
                    onClick = { storageInfo = calcStorage() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.admin_refresh_btn))
                }
                OutlinedButton(
                    onClick = {
                        runCatching { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                        storageInfo = calcStorage()
                        Toast.makeText(context, context.getString(R.string.set460_store_cleared), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.set460_store_btn_clear_cache))
                }
            }

            SettingsCategory.DATA_TRANSFER -> {
                SectionHeading(stringResource(R.string.set460_transfer_title))
                Text(
                    text = stringResource(R.string.set460_transfer_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onExportFavorites,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_export_favorites))
                }
                OutlinedButton(
                    onClick = onExportFavoritesCsv,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_export_favorites_csv))
                }
                OutlinedButton(
                    onClick = onImportFavorites,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_import_favorites))
                }
                OutlinedButton(
                    onClick = onImportLocalStations,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_import_station_file))
                }
                OutlinedButton(
                    onClick = { activeCategoryName = SettingsCategory.IMPORT_EXPORT.name },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.set460_transfer_btn_open_impexp))
                }
            }

            SettingsCategory.PRIVACY_PERMISSIONS -> {
                SectionHeading(stringResource(R.string.set460_priv_title))
                Text(
                    text = stringResource(R.string.set460_priv_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) • Exact alarms: ${if (canScheduleExactAlarms) "OK" else "Restricted"}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                AccessibleSwitchRow(
                    title = stringResource(R.string.setting_save_history),
                    description = stringResource(R.string.setting_save_history_desc),
                    checked = settings.saveListeningHistory,
                    stateOn = stateOn,
                    stateOff = stateOff,
                    onCheckedChange = onToggleSaveHistory,
                )
                OutlinedButton(
                    onClick = {
                        onClearHistory()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_clear_history))
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.set460_priv_btn_permissions))
                }
            }

            SettingsCategory.DIAGNOSTICS_REPORTING -> {
                SectionHeading(stringResource(R.string.set460_diag_title))
                Text(
                    text = stringResource(R.string.set460_diag_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                var diagRefreshTick by remember { mutableIntStateOf(0) }
                val diagSummary = remember(catalogStats, settings, activeStation, diagRefreshTick) {
                    val rt = Runtime.getRuntime()
                    val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
                    val maxMb = rt.maxMemory() / (1024 * 1024)
                    "Dare World Radio ${BuildConfig.VERSION_NAME} (Android ${android.os.Build.VERSION.RELEASE}, API ${android.os.Build.VERSION.SDK_INT})\n" +
                        "Catalog: ${catalogStats.catalogVersion} • ${catalogStats.totalStations} stations, ${catalogStats.countryCount} countries, ${catalogStats.cityCount} cities\n" +
                        "Heap: ${usedMb} MB / ${maxMb} MB | Volume: ${settings.playerVolumePercent}% | Timeout: ${settings.streamConnectTimeoutSeconds}s | Buffer: ${settings.playbackBufferSeconds}s\n" +
                        "Active: ${activeStation?.name ?: "-"}"
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = diagSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp).politeLiveRegion(),
                    )
                }
                OutlinedButton(
                    onClick = { diagRefreshTick++ },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.admin_refresh_btn))
                }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("DareWorldRadioDiagnostics", diagSummary))
                        Toast.makeText(context, context.getString(R.string.set460_diag_copied), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.set460_diag_btn_copy))
                }
            }
        }
        SettingsV464TabExpansion(
            category = activeCategory,
            settings = settings,
            catalogStats = catalogStats,
            favoriteStations = favoriteStations,
            activeStation = activeStation,
            cloudSyncState = cloudSyncState,
            onSetV464Boolean = onSetV464Boolean,
            onSetV464Int = onSetV464Int,
            onSetV464String = onSetV464String,
            onOpenCloudSync = onOpenCloudSync,
            onSyncFavoritesCloudNow = onSyncFavoritesCloudNow,
            onSignOutCloudSync = onSignOutCloudSync,
            onSelectLanguage = onSelectLanguage,
            onSelectEqualizerPreset = onSelectEqualizerPreset,
            onSelectSleepTimer = onSelectSleepTimer,
            onCheckAppUpdatesNow = onCheckAppUpdatesNow,
            onChangePlayerVolumePercent = onChangePlayerVolumePercent,
            onChangeStreamConnectTimeoutSeconds = onChangeStreamConnectTimeoutSeconds,
            onToggleAutoReconnect = onToggleAutoReconnect,
            onToggleLowBandwidthMode = onToggleLowBandwidthMode,
            onOpenCategory = { cat -> activeCategoryName = cat.name },
            onRefreshSubmissions = onRefreshSubmissions,
        )
        Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsHubScreen(
    pendingProposalCount: Int,
    onOpenCategory: (SettingsCategory) -> Unit,
) {
    var hubFilterQuery by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_heading),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier
                .padding(bottom = 4.dp)
                .accessibleHeading(),
        )

        OutlinedTextField(
            value = hubFilterQuery,
            onValueChange = { hubFilterQuery = it },
            singleLine = true,
            label = { Text(stringResource(R.string.nav_search)) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_hub_search"),
        )

        val entries = listOf(
            Triple(SettingsCategory.GENERAL, Icons.Rounded.Tune, stringResource(R.string.settings_cat_general_sub)),
            Triple(SettingsCategory.LANGUAGE, Icons.Rounded.Language, stringResource(R.string.settings_cat_language_sub)),
            Triple(SettingsCategory.PLAYBACK, Icons.Rounded.PlayCircleOutline, stringResource(R.string.settings_cat_playback_sub)),
            Triple(SettingsCategory.RECORDING, Icons.Rounded.FiberManualRecord, stringResource(R.string.settings_cat_recording_sub)),
            Triple(SettingsCategory.EQUALIZER, Icons.Rounded.GraphicEq, stringResource(R.string.settings_cat_equalizer_sub)),
            Triple(SettingsCategory.ALARM, Icons.Rounded.Alarm, stringResource(R.string.settings_cat_alarm_sub)),
            Triple(SettingsCategory.TIMER, Icons.Rounded.Timer, stringResource(R.string.settings_cat_timer_sub)),
            Triple(SettingsCategory.NOTIFICATIONS, Icons.Rounded.Notifications, stringResource(R.string.settings_cat_notifications_sub)),
            Triple(SettingsCategory.ACCESSIBILITY, Icons.Rounded.AccessibilityNew, stringResource(R.string.settings_cat_accessibility_sub)),
            Triple(SettingsCategory.CATALOG_SYNC, Icons.Rounded.Sync, stringResource(R.string.settings_cat_catalog_sync_sub)),
            Triple(SettingsCategory.SUBMIT_STATIONS, Icons.Rounded.AddCircleOutline, stringResource(R.string.settings_cat_submit_sub)),
            Triple(
                SettingsCategory.ADMIN_PROPOSALS,
                Icons.Rounded.Inbox,
                if (pendingProposalCount > 0) {
                    stringResource(R.string.admin_new_proposals_badge, pendingProposalCount)
                } else {
                    stringResource(R.string.settings_cat_admin_proposals_sub)
                },
            ),
            Triple(
                SettingsCategory.WHATS_NEW,
                Icons.Rounded.NewReleases,
                stringResource(R.string.settings_cat_whats_new_sub, BuildConfig.VERSION_NAME),
            ),
            Triple(
                SettingsCategory.DOWNLOAD_STATS,
                Icons.Rounded.BarChart,
                stringResource(R.string.settings_cat_download_stats_sub),
            ),
            Triple(
                SettingsCategory.COMMUNITY,
                Icons.Rounded.Groups,
                stringResource(R.string.settings_cat_community_sub),
            ),
            Triple(SettingsCategory.ABOUT_APP, Icons.Rounded.Info, stringResource(R.string.app_version_label, BuildConfig.VERSION_NAME)),
            Triple(SettingsCategory.ABOUT_AUTHOR, Icons.Rounded.Person, stringResource(R.string.app_author)),
            Triple(SettingsCategory.PRIVACY_HISTORY, Icons.Rounded.Info, stringResource(R.string.settings_cat_privacy_history_sub)),
            Triple(SettingsCategory.KEYBOARD_SHORTCUTS, Icons.Rounded.AccessibilityNew, stringResource(R.string.settings_cat_keyboard_shortcuts_sub)),
            Triple(SettingsCategory.IMPORT_EXPORT, Icons.Rounded.Sync, stringResource(R.string.settings_cat_import_export_sub)),
            Triple(SettingsCategory.FAVORITES_COLLECTIONS, Icons.Rounded.AddCircleOutline, stringResource(R.string.settings_cat_favorites_collections_sub)),
            Triple(SettingsCategory.AUDIO_DEVICES_SOUND, Icons.Rounded.GraphicEq, stringResource(R.string.settings_cat_audio_devices_sub)),
            Triple(SettingsCategory.PERSONALIZATION, Icons.Rounded.Tune, stringResource(R.string.settings_cat_personalization_sub)),
            Triple(SettingsCategory.NETWORK_QUALITY, Icons.Rounded.Sync, stringResource(R.string.settings_cat_network_quality_sub)),
            Triple(SettingsCategory.AUDIO_OUTPUT_ROUTING, Icons.Rounded.GraphicEq, stringResource(R.string.settings_cat_audio_output_routing_sub)),
            Triple(SettingsCategory.BACKGROUND_POWER, Icons.Rounded.PlayCircleOutline, stringResource(R.string.settings_cat_background_power_sub)),
            Triple(SettingsCategory.STORAGE_CACHE, Icons.Rounded.Info, stringResource(R.string.settings_cat_storage_cache_sub)),
            Triple(SettingsCategory.DATA_TRANSFER, Icons.Rounded.Sync, stringResource(R.string.settings_cat_data_transfer_sub)),
            Triple(SettingsCategory.PRIVACY_PERMISSIONS, Icons.Rounded.Info, stringResource(R.string.settings_cat_privacy_permissions_sub)),
            Triple(SettingsCategory.DIAGNOSTICS_REPORTING, Icons.Rounded.BarChart, stringResource(R.string.settings_cat_diagnostics_reporting_sub)),
        )

        val cleanHubQuery = hubFilterQuery.trim().lowercase()
        entries.forEachIndexed { index, (cat, icon, subtitle) ->
            val title = categoryTitle(cat)
            if (cleanHubQuery.isNotEmpty() &&
                !title.lowercase().contains(cleanHubQuery) &&
                !subtitle.lowercase().contains(cleanHubQuery)
            ) {
                return@forEachIndexed
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("settings_cat_${cat.name.lowercase()}")
                    .accessibleFocusRing()
                    .clickable(role = Role.Button) { onOpenCategory(cat) }
                    .semantics(mergeDescendants = true) {},
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "${index + 1}. $title", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AdminProposalsSubScreen(
    submissions: List<GitHubStationSubmission>,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onPlayStream: (GitHubStationSubmission) -> Unit,
    onCheckStreamAndDuplicate: (GitHubStationSubmission, (StreamProbeResult, Boolean) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var searchText by rememberSaveable { mutableStateOf("") }
    var countryFilter by rememberSaveable { mutableStateOf("") }
    var statusFilterName by rememberSaveable { mutableStateOf("ALL") }
    var sortNewestFirst by rememberSaveable { mutableStateOf(true) }
    var selectedIssueNumber by rememberSaveable { mutableStateOf<Int?>(null) }
    var checkSummary by remember { mutableStateOf<String?>(null) }
    var checkingStream by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    val pendingCount = remember(submissions) {
        submissions.count { it.status == SubmissionStatus.PENDING }
    }

    val filtered = remember(submissions, searchText, countryFilter, statusFilterName, sortNewestFirst) {
        val q = searchText.trim().lowercase()
        val cf = countryFilter.trim().lowercase()
        submissions.filter { item ->
            val matchesStatus = when (statusFilterName) {
                "PENDING" -> item.status == SubmissionStatus.PENDING
                "REVIEWING" -> item.status == SubmissionStatus.REVIEWING
                "APPROVED" -> item.status == SubmissionStatus.APPROVED
                "REJECTED" -> item.status == SubmissionStatus.REJECTED
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                item.stationName.lowercase().contains(q) ||
                item.city.lowercase().contains(q)
            val matchesCountry = cf.isEmpty() || item.country.lowercase().contains(cf)
            matchesStatus && matchesQuery && matchesCountry
        }.let { list ->
            if (sortNewestFirst) list.sortedByDescending { it.createdAtUtc }
            else list.sortedBy { it.createdAtUtc }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.admin_new_proposals_badge, pendingCount),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.politeLiveRegion(),
            )
            OutlinedButton(
                onClick = onRefresh,
                enabled = !isLoading,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing(),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                Text(stringResource(R.string.admin_refresh_btn))
            }
        }
    }

    Text(
        text = stringResource(R.string.admin_github_auth_notice),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    OutlinedTextField(
        value = searchText,
        onValueChange = { searchText = it },
        label = { Text(stringResource(R.string.admin_search_station_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = countryFilter,
        onValueChange = { countryFilter = it },
        label = { Text(stringResource(R.string.admin_filter_country_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val filters = listOf(
            "ALL" to R.string.admin_filter_all,
            "PENDING" to R.string.admin_status_pending,
            "REVIEWING" to R.string.admin_status_reviewing,
            "APPROVED" to R.string.admin_status_approved,
            "REJECTED" to R.string.admin_status_rejected,
        )
        filters.forEach { (key, resId) ->
            item(key = key) {
                FilterChip(
                    selected = statusFilterName == key,
                    onClick = { statusFilterName = key },
                    label = { Text(stringResource(resId)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        item(key = "sort_toggle") {
            FilterChip(
                selected = !sortNewestFirst,
                onClick = { sortNewestFirst = !sortNewestFirst },
                label = {
                    Text(
                        if (sortNewestFirst) stringResource(R.string.admin_sort_newest)
                        else stringResource(R.string.admin_sort_oldest)
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    if (isLoading) {
        Row(
            modifier = Modifier.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.padding(4.dp))
            Text(stringResource(R.string.admin_loading_proposals))
        }
    }

    if (!error.isNullOrBlank()) {
        Text(
            text = stringResource(R.string.admin_load_error, error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }

    if (!isLoading && filtered.isEmpty()) {
        Text(
            text = stringResource(R.string.admin_no_proposals),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    val openUrl: (String) -> Unit = { url ->
        if (url.isNotBlank()) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    filtered.forEach { item ->
        val isExpanded = selectedIssueNumber == item.issueNumber
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    selectedIssueNumber = if (isExpanded) null else item.issueNumber
                    checkSummary = null
                },
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "#${item.issueNumber} • ${item.stationName}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "${item.country.ifBlank { "-" }}${if (item.city.isNotBlank()) " • ${item.city}" else ""} • ${statusLabelFor(item.status)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isExpanded) {
                    HorizontalDivider()
                    if (item.streamUrl.isNotBlank()) {
                        Text(text = "Stream: ${item.streamUrl}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (item.genre.isNotBlank()) {
                        Text(text = "${stringResource(R.string.submit_field_genre)}: ${item.genre}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (item.website.isNotBlank()) {
                        Text(text = "${stringResource(R.string.submit_field_website)}: ${item.website}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (item.notes.isNotBlank()) {
                        Text(text = "${stringResource(R.string.submit_field_notes)}: ${item.notes}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        text = "${item.platform} • ${formatUpdateDate(item.createdAtUtc)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!checkSummary.isNullOrBlank()) {
                        Text(
                            text = checkSummary!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.politeLiveRegion(),
                        )
                    }

                    val checkOkFmt = stringResource(R.string.admin_check_result_ok)
                    val checkFailFmt = stringResource(R.string.admin_check_result_fail)
                    val dupYes = stringResource(R.string.admin_check_duplicate_yes)
                    val dupNo = stringResource(R.string.admin_check_duplicate_no)

                    OutlinedButton(
                        onClick = {
                            checkingStream = true
                            onCheckStreamAndDuplicate(item) { probe, isDup ->
                                checkingStream = false
                                val streamPart = if (probe.reachable) {
                                    "$checkOkFmt (HTTP ${probe.statusCode}, ${probe.contentType.ifBlank { "audio" }})"
                                } else {
                                    "$checkFailFmt (${probe.errorMessage.ifBlank { "HTTP ${probe.statusCode}" }})"
                                }
                                val dupPart = if (isDup) dupYes else dupNo
                                checkSummary = "$streamPart • $dupPart"
                            }
                        },
                        enabled = !checkingStream,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.admin_check_stream_dup_btn))
                    }

                    Button(
                        onClick = { onPlayStream(item) },
                        enabled = item.streamUrl.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.admin_play_stream_btn))
                    }

                    if (item.website.isNotBlank()) {
                        OutlinedButton(
                            onClick = { openUrl(item.website) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.admin_open_website_btn))
                        }
                    }

                    OutlinedButton(
                        onClick = { openUrl(item.htmlUrl) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.admin_open_github_issue_btn))
                    }

                    // Privileged admin actions open GitHub Issue in browser (GitHub authenticates the owner!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(
                            onClick = { openUrl(item.htmlUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.admin_action_reviewing))
                        }
                        Button(
                            onClick = { openUrl(item.htmlUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.admin_action_approve))
                        }
                        OutlinedButton(
                            onClick = { openUrl(item.htmlUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.admin_action_reject))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun statusLabelFor(status: SubmissionStatus): String = when (status) {
    SubmissionStatus.PENDING -> stringResource(R.string.admin_status_pending)
    SubmissionStatus.REVIEWING -> stringResource(R.string.admin_status_reviewing)
    SubmissionStatus.APPROVED -> stringResource(R.string.admin_status_approved)
    SubmissionStatus.REJECTED -> stringResource(R.string.admin_status_rejected)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhatsNewCategoryContent(
    versionHistory: List<VersionReleaseRecord>,
    languageTag: String,
    showAllReleases: Boolean,
    onToggleShowAll: () -> Unit,
    selectedState: String,
    notSelectedState: String,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val copiedMsg = stringResource(R.string.whats_new_msg_copied)
    var copyFeedback by remember { mutableStateOf("") }
    val copyLabels = VersionHistoryRepository.CopyLabels(
        allVersionsHeading = stringResource(R.string.whats_new_all_versions_heading),
        sectionNew = stringResource(R.string.whats_new_sec4_new),
        sectionFixed = stringResource(R.string.whats_new_sec4_fixed),
        sectionChanged = stringResource(R.string.whats_new_sec4_changed),
        sectionRemoved = stringResource(R.string.whats_new_sec4_removed),
        platformBoth = stringResource(R.string.whats_new_platform_both),
        platformWindows = stringResource(R.string.whats_new_platform_windows_only),
        platformAndroid = stringResource(R.string.whats_new_platform_android_only),
        platformLinux = stringResource(R.string.whats_new_platform_linux_only),
        platformAll3 = stringResource(R.string.whats_new_platform_all3),
    )

    fun copyToClipboard(text: String) {
        if (text.isBlank()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Dare World Radio", text))
        copyFeedback = copiedMsg
        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
        @Suppress("DEPRECATION")
        hostView.announceForAccessibility(copiedMsg)
    }

    var platformFilterName by rememberSaveable { mutableStateOf(VersionPlatformFilter.ALL.name) }
    val activeFilter = VersionPlatformFilter.entries.firstOrNull { it.name == platformFilterName }
        ?: VersionPlatformFilter.ALL

    val filtered = remember(versionHistory, activeFilter) {
        VersionHistoryRepository.filterReleases(versionHistory, activeFilter)
    }
    val latestVersionKey = versionHistory.firstOrNull()?.version
    var expandedVersions by remember(latestVersionKey) {
        mutableStateOf(
            if (showAllReleases) versionHistory.map { it.version }.toSet()
            else setOfNotNull(latestVersionKey),
        )
    }

    LaunchedEffect(showAllReleases, filtered) {
        expandedVersions = if (showAllReleases) {
            filtered.map { it.first.version }.toSet()
        } else {
            setOfNotNull(filtered.firstOrNull()?.first?.version)
        }
    }

    Text(
        text = stringResource(R.string.whats_new_filter_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.accessibleHeading(),
    )

    val filterOptions = listOf(
        VersionPlatformFilter.ALL to R.string.whats_new_filter_all,
        VersionPlatformFilter.WINDOWS to R.string.whats_new_filter_windows,
        VersionPlatformFilter.ANDROID to R.string.whats_new_filter_android,
        VersionPlatformFilter.LINUX to R.string.whats_new_filter_linux,
        VersionPlatformFilter.SHARED to R.string.whats_new_filter_shared,
    )

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whats_new_filter_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        filterOptions.forEach { (filter, labelRes) ->
            val selected = activeFilter == filter
            FilterChip(
                selected = selected,
                onClick = { platformFilterName = filter.name },
                label = { Text(stringResource(labelRes)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("whats_new_filter_${filter.name.lowercase()}")
                    .accessibleFocusRing()
                    .semantics {
                        stateDescription = if (selected) selectedState else notSelectedState
                    },
            )
        }
    }

    if (filtered.isEmpty()) {
        Text(
            text = stringResource(R.string.whats_new_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    if (filtered.size > 1) {
        Button(
            onClick = onToggleShowAll,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("whats_new_view_all_btn")
                .accessibleFocusRing(),
        ) {
            Text(
                if (showAllReleases) {
                    stringResource(R.string.whats_new_hide_older_btn)
                } else {
                    "${stringResource(R.string.whats_new_view_all_short)} (${PluralFormatter.formatVersionsCount(filtered.size, languageTag)})"
                }
            )
        }
    }

    // Copy buttons (3.7.0): "Kopiraj šta je novo" & "Kopiraj istoriju svih verzija"
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedButton(
            onClick = {
                val target = filtered.firstOrNull { it.first.version in expandedVersions }?.first
                    ?: filtered.firstOrNull()?.first
                if (target != null) {
                    copyToClipboard(
                        VersionHistoryRepository.formatSingleVersionForCopy(target, activeFilter, languageTag, copyLabels)
                    )
                }
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("whats_new_copy_current_btn")
                .accessibleFocusRing(),
        ) {
            Text(stringResource(R.string.whats_new_btn_copy_current))
        }
        OutlinedButton(
            onClick = {
                copyToClipboard(
                    VersionHistoryRepository.formatAllVersionsForCopy(versionHistory, activeFilter, languageTag, copyLabels)
                )
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("whats_new_copy_all_btn")
                .accessibleFocusRing(),
        ) {
            Text(stringResource(R.string.whats_new_btn_copy_all))
        }
    }

    if (copyFeedback.isNotBlank()) {
        Text(
            text = copyFeedback,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    Text(
        text = stringResource(R.string.whats_new_all_versions_heading),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(top = 4.dp)
            .accessibleHeading(),
    )

    filtered.forEach { (rel, relEntries) ->
        val isExpanded = rel.version in expandedVersions
        VersionReleaseCard(
            release = rel,
            entries = relEntries,
            isLatest = rel.version == latestVersionKey,
            isExpanded = isExpanded,
            onToggleExpand = {
                expandedVersions = if (isExpanded) {
                    expandedVersions - rel.version
                } else {
                    expandedVersions + rel.version
                }
            },
            onCopyVersion = {
                copyToClipboard(
                    VersionHistoryRepository.formatSingleVersionForCopy(rel, activeFilter, languageTag, copyLabels)
                )
            },
            onCopySection = { bucket ->
                copyToClipboard(
                    VersionHistoryRepository.formatSectionForCopy(rel, bucket, activeFilter, languageTag, copyLabels)
                )
            },
            languageTag = languageTag,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VersionReleaseCard(
    release: VersionReleaseRecord,
    entries: List<VersionChangeEntry>,
    isLatest: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopyVersion: () -> Unit,
    onCopySection: (String) -> Unit,
    languageTag: String,
) {
    val platformBadge = formatReleasePlatformBadge(release.platforms)
    val latestBadge = stringResource(R.string.whats_new_badge_latest)
    val expandedState = stringResource(R.string.whats_new_state_expanded)
    val collapsedState = stringResource(R.string.whats_new_state_collapsed)
    val toggleActionLabel = if (isExpanded) {
        stringResource(R.string.whats_new_action_collapse, release.version)
    } else {
        stringResource(R.string.whats_new_action_expand, release.version)
    }
    val title = VersionHistoryRepository.localizedText(release.titleByLang, release.titleSr, release.titleEn, languageTag)
    val summary = VersionHistoryRepository.localizedText(release.summaryByLang, release.summarySr, release.summaryEn, languageTag)

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isLatest) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whats_new_release_${release.version}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("whats_new_header_${release.version}")
                    .accessibleFocusRing()
                    .clickable(
                        role = Role.Button,
                        onClickLabel = toggleActionLabel,
                        onClick = onToggleExpand,
                    )
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (isExpanded) expandedState else collapsedState
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (isLatest) {
                        Text(
                            text = latestBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = "Dare World Radio ${release.version} • ${release.releaseDate}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = platformBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            if (isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whats_new_body_${release.version}"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (summary.isNotBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    val hasNew = entries.any { VersionHistoryRepository.normalizeToFourSectionBucket(it.category) == "added" }
                    val hasFixed = entries.any { VersionHistoryRepository.normalizeToFourSectionBucket(it.category) == "fixed" }
                    val hasChanged = entries.any { VersionHistoryRepository.normalizeToFourSectionBucket(it.category) == "changed" }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCopyVersion,
                            modifier = Modifier.heightIn(min = 48.dp).accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.whats_new_btn_copy_current))
                        }
                        if (hasNew) {
                            OutlinedButton(
                                onClick = { onCopySection("added") },
                                modifier = Modifier.heightIn(min = 48.dp).accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.whats_new_btn_copy_sec_new))
                            }
                        }
                        if (hasFixed) {
                            OutlinedButton(
                                onClick = { onCopySection("fixed") },
                                modifier = Modifier.heightIn(min = 48.dp).accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.whats_new_btn_copy_sec_fixed))
                            }
                        }
                        if (hasChanged) {
                            OutlinedButton(
                                onClick = { onCopySection("changed") },
                                modifier = Modifier.heightIn(min = 48.dp).accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.whats_new_btn_copy_sec_changed))
                            }
                        }
                    }

                    val platformGroups: List<Pair<(VersionChangeEntry) -> Boolean, Int>> = listOf(
                        { e: VersionChangeEntry -> e.platform.equals("all", ignoreCase = true) || e.platform.equals("both", ignoreCase = true) } to R.string.whats_new_sec_shared,
                        { e: VersionChangeEntry -> e.platform.equals("windows", ignoreCase = true) } to R.string.whats_new_sec_windows,
                        { e: VersionChangeEntry -> e.platform.equals("android", ignoreCase = true) } to R.string.whats_new_sec_android,
                        { e: VersionChangeEntry -> e.platform.equals("linux", ignoreCase = true) } to R.string.whats_new_sec_linux,
                    )

                    platformGroups.forEach { (predicate, headingRes) ->
                        val groupEntries = entries.filter(predicate)
                        if (groupEntries.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = stringResource(headingRes),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.accessibleHeading(),
                            )
                            VersionHistoryRepository.CATEGORY_ORDER.forEach { cat ->
                                val catItems = groupEntries.filter { it.category == cat }
                                if (catItems.isNotEmpty()) {
                                    Text(
                                        text = versionCategoryHeading(cat),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.accessibleHeading(),
                                    )
                                    catItems.forEach { item ->
                                        val text = VersionHistoryRepository.localizedText(item.translations, item.sr, item.en, languageTag)
                                        val badge = formatItemPlatformBadge(item.platform)
                                        Text(
                                            text = "• [$badge] $text",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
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
private fun formatReleasePlatformBadge(platforms: List<String>): String {
    val hasWin = platforms.any { it.equals("windows", ignoreCase = true) }
    val hasAnd = platforms.any { it.equals("android", ignoreCase = true) }
    val hasLin = platforms.any { it.equals("linux", ignoreCase = true) }
    return when {
        hasWin && hasAnd && hasLin -> stringResource(R.string.whats_new_platform_all3)
        hasWin && hasAnd -> stringResource(R.string.whats_new_platform_both)
        hasWin && hasLin -> "Windows + Linux"
        hasAnd && hasLin -> "Android + Linux"
        hasWin -> stringResource(R.string.whats_new_platform_windows_only)
        hasAnd -> stringResource(R.string.whats_new_platform_android_only)
        hasLin -> stringResource(R.string.whats_new_platform_linux_only)
        else -> stringResource(R.string.whats_new_platform_all3)
    }
}

@Composable
private fun formatItemPlatformBadge(platform: String): String = when (platform.lowercase(Locale.ROOT)) {
    "windows" -> stringResource(R.string.whats_new_platform_windows_only)
    "android" -> stringResource(R.string.whats_new_platform_android_only)
    "linux" -> stringResource(R.string.whats_new_platform_linux_only)
    "all" -> stringResource(R.string.whats_new_platform_all3)
    else -> stringResource(R.string.whats_new_platform_both)
}

@Composable
private fun versionCategoryHeading(category: String): String = when (category) {
    "added" -> stringResource(R.string.whats_new_cat_added)
    "improved" -> stringResource(R.string.whats_new_cat_improved)
    "fixed" -> stringResource(R.string.whats_new_cat_fixed)
    "changed" -> stringResource(R.string.whats_new_cat_changed)
    "removed" -> stringResource(R.string.whats_new_cat_removed)
    "optimizations" -> stringResource(R.string.whats_new_cat_optimizations)
    else -> stringResource(R.string.whats_new_cat_optimizations)
}

@Composable
private fun categoryTitle(category: SettingsCategory): String = when (category) {
    SettingsCategory.GENERAL -> stringResource(R.string.settings_cat_general)
    SettingsCategory.LANGUAGE -> stringResource(R.string.settings_cat_language)
    SettingsCategory.PLAYBACK -> stringResource(R.string.settings_cat_playback)
    SettingsCategory.RECORDING -> stringResource(R.string.settings_cat_recording)
    SettingsCategory.EQUALIZER -> stringResource(R.string.settings_cat_equalizer)
    SettingsCategory.ALARM -> stringResource(R.string.settings_cat_alarm)
    SettingsCategory.TIMER -> stringResource(R.string.settings_cat_timer)
    SettingsCategory.NOTIFICATIONS -> stringResource(R.string.settings_cat_notifications)
    SettingsCategory.ACCESSIBILITY -> stringResource(R.string.settings_cat_accessibility)
    SettingsCategory.CATALOG_SYNC -> stringResource(R.string.settings_cat_catalog_sync)
    SettingsCategory.SUBMIT_STATIONS -> stringResource(R.string.settings_cat_submit)
    SettingsCategory.ADMIN_PROPOSALS -> stringResource(R.string.settings_cat_admin_proposals)
    SettingsCategory.WHATS_NEW -> stringResource(R.string.settings_cat_whats_new)
    SettingsCategory.DOWNLOAD_STATS -> stringResource(R.string.settings_cat_download_stats)
    SettingsCategory.COMMUNITY -> stringResource(R.string.settings_cat_community)
    SettingsCategory.ABOUT_APP -> stringResource(R.string.settings_cat_about_app)
    SettingsCategory.ABOUT_AUTHOR -> stringResource(R.string.settings_cat_about_author)
    SettingsCategory.PRIVACY_HISTORY -> stringResource(R.string.settings_cat_privacy_history)
    SettingsCategory.KEYBOARD_SHORTCUTS -> stringResource(R.string.settings_cat_keyboard_shortcuts)
    SettingsCategory.IMPORT_EXPORT -> stringResource(R.string.settings_cat_import_export)
    SettingsCategory.FAVORITES_COLLECTIONS -> stringResource(R.string.settings_cat_favorites_collections)
    SettingsCategory.AUDIO_DEVICES_SOUND -> stringResource(R.string.settings_cat_audio_devices)
    SettingsCategory.PERSONALIZATION -> stringResource(R.string.settings_cat_personalization)
    SettingsCategory.NETWORK_QUALITY -> stringResource(R.string.settings_cat_network_quality)
    SettingsCategory.AUDIO_OUTPUT_ROUTING -> stringResource(R.string.settings_cat_audio_output_routing)
    SettingsCategory.BACKGROUND_POWER -> stringResource(R.string.settings_cat_background_power)
    SettingsCategory.STORAGE_CACHE -> stringResource(R.string.settings_cat_storage_cache)
    SettingsCategory.DATA_TRANSFER -> stringResource(R.string.settings_cat_data_transfer)
    SettingsCategory.PRIVACY_PERMISSIONS -> stringResource(R.string.settings_cat_privacy_permissions)
    SettingsCategory.DIAGNOSTICS_REPORTING -> stringResource(R.string.settings_cat_diagnostics_reporting)
}

private fun parseHourMinute(input: String, defaultHour: Int, defaultMinute: Int): Pair<Int, Int> {
    val parts = input.trim().split(':', '.')
    val h = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: defaultHour
    val m = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: defaultMinute
    return h to m
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )
}

/** String resource holding the self-name (endonym) of each UI language. */
internal fun appLanguageLabelRes(language: AppLanguage): Int = when (language) {
    AppLanguage.SYSTEM -> R.string.language_system
    AppLanguage.EN -> R.string.language_en
    AppLanguage.SR_LATN -> R.string.language_sr_latn
    AppLanguage.SR_CYRL -> R.string.language_sr_cyrl
    AppLanguage.HR -> R.string.language_hr
    AppLanguage.BS -> R.string.language_bs
    AppLanguage.MK -> R.string.language_mk
    AppLanguage.SL -> R.string.language_sl
    AppLanguage.DE -> R.string.language_de
    AppLanguage.FR -> R.string.language_fr
    AppLanguage.ES -> R.string.language_es
    AppLanguage.IT -> R.string.language_it
    AppLanguage.PT -> R.string.language_pt
    AppLanguage.RU -> R.string.language_ru
    AppLanguage.PL -> R.string.language_pl
    AppLanguage.TR -> R.string.language_tr
    AppLanguage.SV -> R.string.language_sv
    AppLanguage.NL -> R.string.language_nl
    AppLanguage.CS -> R.string.language_cs
    AppLanguage.HU -> R.string.language_hu
    AppLanguage.UK -> R.string.language_uk
    AppLanguage.BG -> R.string.language_bg
    AppLanguage.RO -> R.string.language_ro
    AppLanguage.EL -> R.string.language_el
    AppLanguage.SQ -> R.string.language_sq
    AppLanguage.AR -> R.string.language_ar
    AppLanguage.JA -> R.string.language_ja
    AppLanguage.ZH_CN -> R.string.language_zh_cn
}

@Composable
private fun AccessibleRadioRow(
    label: String,
    selected: Boolean,
    selectedState: String,
    notSelectedState: String,
    onSelect: () -> Unit,
    description: String = "",
    tag: String? = null,
    labelLanguageTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (description.isNotEmpty()) 60.dp else 52.dp)
            .let { if (tag != null) it.testTag(tag) else it }
            .accessibleFocusRing()
            .selectable(
                selected = selected,
                onClick = onSelect,
                role = Role.RadioButton,
            )
            .semantics(mergeDescendants = true) {
                stateDescription = if (selected) selectedState else notSelectedState
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            if (labelLanguageTag.isNullOrBlank()) {
                Text(text = label, style = MaterialTheme.typography.bodyLarge)
            } else {
                // Language self-names carry their own locale so TalkBack pronounces them correctly
                // (e.g. "Deutsch" with a German voice even when the UI is in English).
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(localeList = androidx.compose.ui.text.intl.LocaleList(labelLanguageTag))) {
                            append(label)
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (description.isNotEmpty()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AccessibleSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    stateOn: String,
    stateOff: String,
    onCheckedChange: (Boolean) -> Unit,
    tag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .let { if (tag != null) it.testTag(tag) else it }
            .accessibleFocusRing()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics(mergeDescendants = true) {
                stateDescription = if (checked) stateOn else stateOff
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (description.isNotEmpty()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun CommunityCategoryContent() {
    val context = LocalContext.current
    val view = LocalView.current
    var statusMessage by rememberSaveable { mutableStateOf("") }

    val telegramA11y = stringResource(R.string.community_a11y_telegram)
    val whatsappA11y = stringResource(R.string.community_a11y_whatsapp)
    val msgTelegramOpened = stringResource(R.string.community_msg_telegram_opened)
    val msgWhatsAppOpened = stringResource(R.string.community_msg_whatsapp_opened)
    val msgOpenFailed = stringResource(R.string.community_err_open_failed)

    Text(
        text = stringResource(R.string.community_heading),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.accessibleHeading(),
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Text(
            text = stringResource(R.string.community_welcome_text),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .padding(16.dp)
                .testTag("community_welcome_text"),
        )
    }

    SectionHeading(stringResource(R.string.community_groups_header))

    Button(
        onClick = {
            val opened = CommunityLinks.openTelegramGroup(context)
            val feedback = if (opened) msgTelegramOpened else msgOpenFailed
            statusMessage = feedback
            view.announceForAccessibility(feedback)
            Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show()
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("community_btn_telegram")
            .accessibleFocusRing()
            .semantics { contentDescription = telegramA11y },
    ) {
        Text(stringResource(R.string.community_btn_telegram))
    }

    Button(
        onClick = {
            val opened = CommunityLinks.openWhatsAppGroup(context)
            val feedback = if (opened) msgWhatsAppOpened else msgOpenFailed
            statusMessage = feedback
            view.announceForAccessibility(feedback)
            Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show()
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("community_btn_whatsapp")
            .accessibleFocusRing()
            .semantics { contentDescription = whatsappA11y },
    ) {
        Text(stringResource(R.string.community_btn_whatsapp))
    }

    Text(
        text = stringResource(R.string.community_open_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (statusMessage.isNotEmpty()) {
        Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.politeLiveRegion(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadStatsSubScreen() {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { GitHubDownloadStatsRepository(context.applicationContext) }
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val dateTimeFmt = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm", Locale.ROOT) }

    var snapshot by remember { mutableStateOf<DownloadStatisticsSnapshot?>(repository.loadCachedSnapshot()) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }

    val msgLoading = stringResource(R.string.stats_loading)
    val msgFromCache = stringResource(R.string.stats_loaded_from_cache)
    val msgRefreshed = stringResource(R.string.stats_refreshed_success)
    val msgOfflineCached = stringResource(R.string.stats_offline_cached_notice)
    val msgUnavailable = stringResource(R.string.stats_unavailable_no_cache)
    val msgCopied = stringResource(R.string.stats_copied_summary)
    val neverRefreshed = stringResource(R.string.stats_never_refreshed)
    val titleOverall = stringResource(R.string.stats_section_overall)
    val lblTotalWin = stringResource(R.string.stats_total_windows_label)
    val lblTotalAnd = stringResource(R.string.stats_total_android_label)
    val lblTotalLin = stringResource(R.string.stats_total_linux_label)
    val lblTotalCombined = stringResource(R.string.stats_total_combined_label)
    val lblWinSetup = stringResource(R.string.stats_win_setup_label)
    val lblWinPortable = stringResource(R.string.stats_win_portable_label)
    val lblWinUpdateZip = stringResource(R.string.stats_win_update_zip_label)
    val lblAndApk = stringResource(R.string.stats_android_apk_label)
    val lblLinDeb = stringResource(R.string.stats_linux_deb_label)
    val lblLinAppImage = stringResource(R.string.stats_linux_appimage_label)
    val lblLinPortable = stringResource(R.string.stats_linux_portable_label)
    val lblLatest = stringResource(R.string.stats_latest_version_label)

    fun formatEpoch(epochMs: Long): String = runCatching {
        if (epochMs <= 0L) neverRefreshed
        else dateTimeFmt.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
    }.getOrDefault(neverRefreshed)

    fun runLoad(forceRefresh: Boolean) {
        if (isLoading) return
        scope.launch {
            isLoading = true
            statusMessage = msgLoading
            val res = repository.loadStatistics(forceRefresh = forceRefresh)
            isLoading = false
            if (res.snapshot != null) {
                snapshot = res.snapshot
            }
            statusMessage = when {
                res.gitHubUnavailableFallback && res.snapshot != null ->
                    String.format(msgOfflineCached, formatEpoch(res.snapshot.fetchedAtEpochMs))
                res.gitHubUnavailableFallback -> msgUnavailable
                res.fromCache -> msgFromCache
                else -> msgRefreshed
            }
            if (forceRefresh || res.gitHubUnavailableFallback) {
                view.announceForAccessibility(statusMessage)
            }
        }
    }

    LaunchedEffect(Unit) {
        runLoad(forceRefresh = false)
    }

    val lastRefreshedDisplay = snapshot?.let { formatEpoch(it.fetchedAtEpochMs) } ?: neverRefreshed

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = { runLoad(forceRefresh = true) },
            enabled = !isLoading,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("stats_btn_refresh")
                .accessibleFocusRing(),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
            Text(stringResource(R.string.stats_btn_refresh))
        }

        OutlinedButton(
            onClick = {
                val s = snapshot ?: return@OutlinedButton
                val summaryText = buildString {
                    appendLine("$titleOverall (${formatEpoch(s.fetchedAtEpochMs)})")
                    appendLine("$lblTotalWin: ${numberFmt.format(s.totalWindowsDownloads)}")
                    appendLine("  $lblWinSetup: ${numberFmt.format(s.windowsSetupDownloads)}")
                    appendLine("  $lblWinPortable: ${numberFmt.format(s.windowsPortableDownloads)}")
                    appendLine("  $lblWinUpdateZip: ${numberFmt.format(s.windowsUpdateZipDownloads)}")
                    appendLine("  $lblLatest: v${s.latestWindowsVersion} (${s.latestWindowsDate}, ${numberFmt.format(s.latestWindowsDownloads)})")
                    appendLine("$lblTotalAnd: ${numberFmt.format(s.totalAndroidDownloads)}")
                    appendLine("  $lblAndApk: ${numberFmt.format(s.androidApkDownloads)}")
                    appendLine("  $lblLatest: v${s.latestAndroidVersion} (${s.latestAndroidDate}, ${numberFmt.format(s.latestAndroidDownloads)})")
                    appendLine("$lblTotalLin: ${numberFmt.format(s.totalLinuxDownloads)}")
                    appendLine("  $lblLinDeb: ${numberFmt.format(s.linuxDebDownloads)}")
                    appendLine("  $lblLinAppImage: ${numberFmt.format(s.linuxAppImageDownloads)}")
                    appendLine("  $lblLinPortable: ${numberFmt.format(s.linuxPortableDownloads)}")
                    appendLine("  $lblLatest: v${s.latestLinuxVersion} (${s.latestLinuxDate}, ${numberFmt.format(s.latestLinuxDownloads)})")
                    appendLine("$lblTotalCombined: ${numberFmt.format(s.totalCombinedDownloads)}")
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Dare World Radio Stats", summaryText))
                Toast.makeText(context, msgCopied, Toast.LENGTH_SHORT).show()
                view.announceForAccessibility(msgCopied)
            },
            enabled = snapshot != null,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("stats_btn_copy_summary")
                .accessibleFocusRing(),
        ) {
            Text(stringResource(R.string.stats_btn_copy_summary))
        }

        OutlinedButton(
            onClick = {
                val s = snapshot ?: return@OutlinedButton
                val csvText = buildString {
                    appendLine("Category,LatestVersion,LatestDate,Downloads")
                    appendLine("\"Windows (Total)\",\"${s.latestWindowsVersion}\",\"${s.latestWindowsDate}\",${s.totalWindowsDownloads}")
                    appendLine("\"Windows Setup EXE\",\"${s.latestWindowsVersion}\",\"${s.latestWindowsDate}\",${s.windowsSetupDownloads}")
                    appendLine("\"Windows Portable ZIP\",\"${s.latestWindowsVersion}\",\"${s.latestWindowsDate}\",${s.windowsPortableDownloads}")
                    appendLine("\"Windows Update ZIP\",\"${s.latestWindowsVersion}\",\"${s.latestWindowsDate}\",${s.windowsUpdateZipDownloads}")
                    appendLine("\"Android (Total)\",\"${s.latestAndroidVersion}\",\"${s.latestAndroidDate}\",${s.totalAndroidDownloads}")
                    appendLine("\"Android APK\",\"${s.latestAndroidVersion}\",\"${s.latestAndroidDate}\",${s.androidApkDownloads}")
                    appendLine("\"Linux (Total)\",\"${s.latestLinuxVersion}\",\"${s.latestLinuxDate}\",${s.totalLinuxDownloads}")
                    appendLine("\"Linux DEB (amd64)\",\"${s.latestLinuxVersion}\",\"${s.latestLinuxDate}\",${s.linuxDebDownloads}")
                    appendLine("\"Linux AppImage (x86_64)\",\"${s.latestLinuxVersion}\",\"${s.latestLinuxDate}\",${s.linuxAppImageDownloads}")
                    appendLine("\"Linux Portable tar.gz\",\"${s.latestLinuxVersion}\",\"${s.latestLinuxDate}\",${s.linuxPortableDownloads}")
                    appendLine("\"Combined Total (All 3 Platforms)\",\"\",\"\",${s.totalCombinedDownloads}")
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Dare World Radio Stats CSV", csvText))
                Toast.makeText(context, msgCopied, Toast.LENGTH_SHORT).show()
                view.announceForAccessibility(msgCopied)
            },
            enabled = snapshot != null,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("stats_btn_copy_csv")
                .accessibleFocusRing(),
        ) {
            Text(stringResource(R.string.stats_btn_copy_csv))
        }
    }

    Text(
        text = "${stringResource(R.string.stats_last_refreshed_label)}: $lastRefreshedDisplay",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("stats_last_refreshed"),
    )

    if (isLoading) {
        Row(
            modifier = Modifier.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.padding(2.dp))
            Text(text = msgLoading, style = MaterialTheme.typography.bodyMedium)
        }
    }

    if (statusMessage.isNotBlank()) {
        Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .politeLiveRegion()
                .testTag("stats_status_message"),
        )
    }

    val s = snapshot
    if (s != null) {
        // 14.1 Ukupna statistika (Windows, Android i Linux)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stats_card_overall"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionHeading(titleOverall)
                Text(
                    text = "$lblTotalWin: ${numberFmt.format(s.totalWindowsDownloads)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "$lblTotalAnd: ${numberFmt.format(s.totalAndroidDownloads)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "$lblTotalLin: ${numberFmt.format(s.totalLinuxDownloads)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "$lblTotalCombined: ${numberFmt.format(s.totalCombinedDownloads)}",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }

        // 14.2 Windows statistika
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stats_card_windows"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionHeading(stringResource(R.string.stats_section_windows))
                Text(text = "$lblTotalWin: ${numberFmt.format(s.totalWindowsDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(text = "$lblWinSetup: ${numberFmt.format(s.windowsSetupDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(text = "$lblWinPortable: ${numberFmt.format(s.windowsPortableDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(text = "$lblWinUpdateZip: ${numberFmt.format(s.windowsUpdateZipDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "$lblLatest: v${s.latestWindowsVersion} (${s.latestWindowsDate}): ${numberFmt.format(s.latestWindowsDownloads)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // 14.3 Android statistika
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stats_card_android"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionHeading(stringResource(R.string.stats_section_android))
                Text(text = "$lblTotalAnd: ${numberFmt.format(s.totalAndroidDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(text = "$lblAndApk: ${numberFmt.format(s.androidApkDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "$lblLatest: v${s.latestAndroidVersion} (${s.latestAndroidDate}): ${numberFmt.format(s.latestAndroidDownloads)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // 14.4 Linux statistika
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stats_card_linux"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionHeading(stringResource(R.string.stats_section_linux))
                Text(text = "$lblTotalLin: ${numberFmt.format(s.totalLinuxDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(text = "$lblLinDeb: ${numberFmt.format(s.linuxDebDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(text = "$lblLinAppImage: ${numberFmt.format(s.linuxAppImageDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(text = "$lblLinPortable: ${numberFmt.format(s.linuxPortableDownloads)}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "$lblLatest: v${s.latestLinuxVersion} (${s.latestLinuxDate}): ${numberFmt.format(s.latestLinuxDownloads)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // 14.5 Statistika ažuriranja i poređenje verzija (Windows, Android i Linux)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stats_card_updates_comparison"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SectionHeading(stringResource(R.string.stats_section_updates_comparison))
                Text(
                    text = stringResource(
                        R.string.stats_updates_windows_detail,
                        numberFmt.format(s.windowsUpdateZipDownloads),
                        numberFmt.format(s.windowsUpdateReleasesDownloads),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(
                        R.string.stats_updates_android_detail,
                        numberFmt.format(s.androidUpdateReleasesDownloads),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(
                        R.string.stats_updates_linux_detail,
                        numberFmt.format(s.linuxUpdateReleasesDownloads),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                s.versionComparisons.forEach { row ->
                    Text(
                        text = "v${row.version} • Windows: ${numberFmt.format(row.windowsDownloads)} (${row.windowsDate}) • Android: ${numberFmt.format(row.androidDownloads)} (${row.androidDate}) • Linux: ${numberFmt.format(row.linuxDownloads)} (${row.linuxDate}) • Σ ${numberFmt.format(row.combinedDownloads)}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {},
                    )
                }
            }
        }

        // 14.5 Kompletna istorija svih izdanja (od prvog do najnovijeg)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stats_card_release_history"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionHeading(stringResource(R.string.stats_section_release_history))
                s.allReleasesHistory.forEachIndexed { idx, rel ->
                    if (idx > 0) HorizontalDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {},
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "v${rel.version} • ${rel.platform} • ${rel.publishedDateDisplay()} • ${numberFmt.format(rel.totalPackageDownloads)}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = rel.fileTypesSummary(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    // 14.7 Tačnost statistike (obavezna transparentna napomena)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_card_accuracy_note"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SectionHeading(stringResource(R.string.stats_accuracy_heading))
            Text(
                text = stringResource(R.string.stats_accuracy_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
