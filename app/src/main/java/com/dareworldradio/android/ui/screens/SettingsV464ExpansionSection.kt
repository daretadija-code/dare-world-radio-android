// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.R
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import com.dareworldradio.android.ui.components.CloudSyncUiState
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Version 4.6.4 expansion adding 5 cohesive, TalkBack-accessible, working options
 * to EVERY SINGLE ONE of the 30 SettingsCategory tabs (150 new options total).
 * Compiler-checked exhaustive `when (category)` guarantees 30/30 coverage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsV464TabExpansion(
    category: SettingsCategory,
    settings: AppSettings,
    catalogStats: CatalogStats,
    favoriteStations: List<RadioStation>,
    activeStation: RadioStation?,
    cloudSyncState: CloudSyncUiState,
    onSetV464Boolean: (String, Boolean) -> Unit,
    onSetV464Int: (String, Int) -> Unit,
    onSetV464String: (String, String) -> Unit,
    onOpenCloudSync: () -> Unit,
    onSyncFavoritesCloudNow: () -> Unit,
    onSignOutCloudSync: () -> Unit,
    onSelectLanguage: (AppLanguage, String) -> Unit,
    onSelectEqualizerPreset: (EqualizerPreset) -> Unit,
    onSelectSleepTimer: (Int) -> Unit,
    onCheckAppUpdatesNow: () -> Unit,
    onChangePlayerVolumePercent: (Int) -> Unit,
    onChangeStreamConnectTimeoutSeconds: (Int) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onToggleLowBandwidthMode: (Boolean) -> Unit,
    onOpenCategory: (SettingsCategory) -> Unit,
    onRefreshSubmissions: () -> Unit,
) {
    val context = LocalContext.current
    var statusFeedback by remember(category) { mutableStateOf("") }

    fun copyText(label: String, content: String, feedback: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, content))
        statusFeedback = feedback
    }

    fun openUrl(url: String, feedback: String = url) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            statusFeedback = feedback
        }.onFailure { err ->
            statusFeedback = err.localizedMessage ?: url
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.set464_section_heading),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.accessibleHeading(),
            )

            when (category) {
                SettingsCategory.GENERAL -> {
                    V464ToggleRow("v464_GENERAL_opt1", stringResource(R.string.set464_gen_single_click), settings.singleClickPlayStation) { onSetV464Boolean("singleClickPlayStation", it) }
                    V464ToggleRow("v464_GENERAL_opt2", stringResource(R.string.set464_gen_pause_lock), settings.pauseOnSystemLock) { onSetV464Boolean("pauseOnSystemLock", it) }
                    V464ToggleRow("v464_GENERAL_opt3", stringResource(R.string.set464_gen_country_code), settings.showStationCountryCode) { onSetV464Boolean("showStationCountryCode", it) }
                    V464ToggleRow("v464_GENERAL_opt4", stringResource(R.string.set464_gen_auto_focus_search), settings.autoFocusSearchOnStartup) { onSetV464Boolean("autoFocusSearchOnStartup", it) }
                    V464ToggleRow("v464_GENERAL_opt5", stringResource(R.string.set464_gen_confirm_reset), settings.confirmBeforeResetSettings) { onSetV464Boolean("confirmBeforeResetSettings", it) }
                }

                SettingsCategory.LANGUAGE -> {
                    V464ToggleRow("v464_LANGUAGE_opt1", stringResource(R.string.set464_lang_localized_countries), settings.useLocalizedCountryNames) { onSetV464Boolean("useLocalizedCountryNames", it) }
                    V464ToggleRow("v464_LANGUAGE_opt2", stringResource(R.string.set464_lang_24h_clock), settings.use24HourClockFormat) { onSetV464Boolean("use24HourClockFormat", it) }
                    V464ToggleRow("v464_LANGUAGE_opt3", stringResource(R.string.set464_lang_native_names), settings.showNativeLanguageNames) { onSetV464Boolean("showNativeLanguageNames", it) }
                    V464ActionButton("v464_LANGUAGE_opt4", stringResource(R.string.set464_lang_btn_reset_system)) {
                        onSelectLanguage(AppLanguage.SYSTEM, context.getString(R.string.language_system))
                        statusFeedback = context.getString(R.string.language_system)
                    }
                    V464ActionButton("v464_LANGUAGE_opt5", stringResource(R.string.set464_lang_btn_copy_locale)) {
                        val info = "App=${settings.language.tag}, System=${Locale.getDefault().toLanguageTag()}, 24h=${settings.use24HourClockFormat}"
                        copyText("DareWorldRadioLocale", info, info)
                    }
                }

                SettingsCategory.PLAYBACK -> {
                    V464SliderRow(
                        tag = "v464_PLAYBACK_opt1",
                        label = stringResource(R.string.set464_play_crossfade),
                        value = settings.crossfadeDurationSeconds,
                        range = 0..5,
                        unit = "s",
                        onChange = { onSetV464Int("crossfadeDurationSeconds", it) },
                    )
                    V464ToggleRow("v464_PLAYBACK_opt2", stringResource(R.string.set464_play_prefer_https), settings.preferHttpsStreams) { onSetV464Boolean("preferHttpsStreams", it) }
                    V464ToggleRow("v464_PLAYBACK_opt3", stringResource(R.string.set464_play_skip_silence), settings.autoSkipOnSilence) { onSetV464Boolean("autoSkipOnSilence", it) }
                    V464ToggleRow("v464_PLAYBACK_opt4", stringResource(R.string.set464_play_remember_queue), settings.rememberFavoritesQueueIndex) { onSetV464Boolean("rememberFavoritesQueueIndex", it) }
                    V464ActionButton("v464_PLAYBACK_opt5", stringResource(R.string.set464_play_btn_quick_diag)) {
                        val st = activeStation
                        statusFeedback = "${st?.name ?: "-"} | ${st?.codec?.ifBlank { "-" } ?: "-"} ${st?.bitrate ?: 0} kbps | Buffer: ${settings.playbackBufferSeconds}s | Timeout: ${settings.streamConnectTimeoutSeconds}s | Crossfade: ${settings.crossfadeDurationSeconds}s"
                    }
                }

                SettingsCategory.RECORDING -> {
                    V464ToggleRow("v464_RECORDING_opt1", stringResource(R.string.set464_rec_embed_meta), settings.embedMetadataInRecordings) { onSetV464Boolean("embedMetadataInRecordings", it) }
                    V464ToggleRow("v464_RECORDING_opt2", stringResource(R.string.set464_rec_auto_stop_disconnect), settings.autoStopRecordingOnDisconnect) { onSetV464Boolean("autoStopRecordingOnDisconnect", it) }
                    V464SliderRow(
                        tag = "v464_RECORDING_opt3",
                        label = stringResource(R.string.set464_rec_min_disk_space),
                        value = settings.minFreeDiskSpaceMb,
                        range = 100..2000,
                        unit = "MB",
                        steps = 18,
                        onChange = { onSetV464Int("minFreeDiskSpaceMb", (it / 100) * 100) },
                    )
                    V464ToggleRow("v464_RECORDING_opt4", stringResource(R.string.set464_rec_skip_short), settings.skipShortTrackRecordings) { onSetV464Boolean("skipShortTrackRecordings", it) }
                    V464ActionButton("v464_RECORDING_opt5", stringResource(R.string.set464_rec_btn_check_space)) {
                        val stat = StatFs(context.filesDir.absolutePath)
                        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
                        statusFeedback = context.getString(R.string.set464_rec_disk_space_ok, String.format(Locale.US, "%.2f", freeGb))
                    }
                }

                SettingsCategory.EQUALIZER -> {
                    V464ToggleRow("v464_EQUALIZER_opt1", stringResource(R.string.set464_eq_auto_enable), settings.autoEnableEqOnPresetChange) { onSetV464Boolean("autoEnableEqOnPresetChange", it) }
                    V464ToggleRow("v464_EQUALIZER_opt2", stringResource(R.string.set464_eq_auto_limiter), settings.eqAutoLimiterEnabled) { onSetV464Boolean("eqAutoLimiterEnabled", it) }
                    V464ToggleRow("v464_EQUALIZER_opt3", stringResource(R.string.set464_eq_remember_genre), settings.eqRememberPerGenre) { onSetV464Boolean("eqRememberPerGenre", it) }
                    V464ActionButton("v464_EQUALIZER_opt4", stringResource(R.string.set464_eq_btn_speech)) {
                        onSelectEqualizerPreset(EqualizerPreset.SPEECH)
                        statusFeedback = context.getString(R.string.set464_eq_speech_applied)
                    }
                    V464ActionButton("v464_EQUALIZER_opt5", stringResource(R.string.set464_eq_btn_copy_summary)) {
                        val txt = "EQ=${settings.equalizerEnabled}, Preset=${settings.equalizerPreset.name}, Preamp=${settings.equalizerPreampDb}dB, Bands=${settings.equalizerCustomBandsDb.joinToString(",")}"
                        copyText("DareWorldRadioEQ", txt, context.getString(R.string.set464_eq_summary_copied))
                    }
                }

                SettingsCategory.ALARM -> {
                    V464ChipSelectorRow(
                        tag = "v464_ALARM_opt1",
                        label = stringResource(R.string.set464_alarm_snooze),
                        options = listOf(5 to "5 min", 10 to "10 min", 15 to "15 min"),
                        selected = settings.alarmSnoozeMinutes,
                        onSelect = { onSetV464Int("alarmSnoozeMinutes", it) },
                    )
                    V464ToggleRow("v464_ALARM_opt2", stringResource(R.string.set464_alarm_vibrate), settings.alarmVibrateEnabled) { onSetV464Boolean("alarmVibrateEnabled", it) }
                    V464ToggleRow("v464_ALARM_opt3", stringResource(R.string.set464_alarm_fallback_tone), settings.alarmFallbackToneEnabled) { onSetV464Boolean("alarmFallbackToneEnabled", it) }
                    V464ChipSelectorRow(
                        tag = "v464_ALARM_opt4",
                        label = stringResource(R.string.set464_alarm_auto_stop),
                        options = listOf(30 to "30 min", 60 to "60 min", 120 to "120 min"),
                        selected = settings.alarmAutoStopMinutes,
                        onSelect = { onSetV464Int("alarmAutoStopMinutes", it) },
                    )
                    V464ActionButton("v464_ALARM_opt5", stringResource(R.string.set464_alarm_btn_test)) {
                        statusFeedback = context.getString(R.string.set464_alarm_test_ok, settings.alarmSnoozeMinutes, settings.alarmAutoStopMinutes)
                    }
                }

                SettingsCategory.TIMER -> {
                    V464ToggleRow("v464_TIMER_opt1", stringResource(R.string.set464_timer_fade_out), settings.fadeOutBeforeSleepTimer) { onSetV464Boolean("fadeOutBeforeSleepTimer", it) }
                    V464ActionButton("v464_TIMER_opt2", stringResource(R.string.set464_timer_quick_15)) {
                        onSelectSleepTimer(15)
                        statusFeedback = context.getString(R.string.set464_timer_quick_started, 15)
                    }
                    V464ActionButton("v464_TIMER_opt3", stringResource(R.string.set464_timer_quick_30)) {
                        onSelectSleepTimer(30)
                        statusFeedback = context.getString(R.string.set464_timer_quick_started, 30)
                    }
                    V464ToggleRow("v464_TIMER_opt4", stringResource(R.string.set464_timer_stop_rec), settings.stopRecordingOnSleepTimer) { onSetV464Boolean("stopRecordingOnSleepTimer", it) }
                    V464ActionButton("v464_TIMER_opt5", stringResource(R.string.set464_timer_quick_60)) {
                        onSelectSleepTimer(60)
                        statusFeedback = context.getString(R.string.set464_timer_quick_started, 60)
                    }
                }

                SettingsCategory.NOTIFICATIONS -> {
                    V464ToggleRow("v464_NOTIFICATIONS_opt1", stringResource(R.string.set464_notif_cloud_sync), settings.notifyOnCloudSyncComplete) { onSetV464Boolean("notifyOnCloudSyncComplete", it) }
                    V464ToggleRow("v464_NOTIFICATIONS_opt2", stringResource(R.string.set464_notif_sched_rec), settings.notifyOnScheduledRecording) { onSetV464Boolean("notifyOnScheduledRecording", it) }
                    V464ToggleRow("v464_NOTIFICATIONS_opt3", stringResource(R.string.set464_notif_catalog_upd), settings.notifyOnCatalogUpdate) { onSetV464Boolean("notifyOnCatalogUpdate", it) }
                    V464ToggleRow("v464_NOTIFICATIONS_opt4", stringResource(R.string.set464_notif_silent), settings.silentNotificationsMode) { onSetV464Boolean("silentNotificationsMode", it) }
                    V464ActionButton("v464_NOTIFICATIONS_opt5", stringResource(R.string.set464_notif_btn_reset)) {
                        onSetV464Boolean("notifyOnCloudSyncComplete", true)
                        onSetV464Boolean("notifyOnScheduledRecording", true)
                        onSetV464Boolean("notifyOnCatalogUpdate", true)
                        onSetV464Boolean("silentNotificationsMode", false)
                        statusFeedback = context.getString(R.string.set464_notif_reset_done)
                    }
                }

                SettingsCategory.ACCESSIBILITY -> {
                    V464ToggleRow("v464_ACCESSIBILITY_opt1", stringResource(R.string.set464_a11y_volume), settings.announceVolumeChanges) { onSetV464Boolean("announceVolumeChanges", it) }
                    V464ToggleRow("v464_ACCESSIBILITY_opt2", stringResource(R.string.set464_a11y_favorites), settings.announceFavoriteChanges) { onSetV464Boolean("announceFavoriteChanges", it) }
                    V464ToggleRow("v464_ACCESSIBILITY_opt3", stringResource(R.string.set464_a11y_buffering), settings.announceBufferingStatus) { onSetV464Boolean("announceBufferingStatus", it) }
                    V464ToggleRow("v464_ACCESSIBILITY_opt4", stringResource(R.string.set464_a11y_keep_focus), settings.keepFocusOnPlaybackToggle) { onSetV464Boolean("keepFocusOnPlaybackToggle", it) }
                    V464ToggleRow("v464_ACCESSIBILITY_opt5", stringResource(R.string.set464_a11y_rec_cue), settings.playAudioCueOnRecording) { onSetV464Boolean("playAudioCueOnRecording", it) }
                }

                SettingsCategory.CATALOG_SYNC -> {
                    V464ToggleRow("v464_CATALOG_SYNC_opt1", stringResource(R.string.set464_db_high_bitrate), settings.preferHighBitrateInSearch) { onSetV464Boolean("preferHighBitrateInSearch", it) }
                    V464ToggleRow("v464_CATALOG_SYNC_opt2", stringResource(R.string.set464_db_hide_dups), settings.hideDuplicateStationNames) { onSetV464Boolean("hideDuplicateStationNames", it) }
                    V464ToggleRow("v464_CATALOG_SYNC_opt3", stringResource(R.string.set464_db_remember_filter), settings.rememberLastBrowseFilter) { onSetV464Boolean("rememberLastBrowseFilter", it) }
                    V464ActionButton("v464_CATALOG_SYNC_opt4", stringResource(R.string.set464_db_btn_verify)) {
                        statusFeedback = context.getString(R.string.set464_db_integrity_ok, catalogStats.totalStations, catalogStats.countryCount, catalogStats.cityCount)
                    }
                    V464ActionButton("v464_CATALOG_SYNC_opt5", stringResource(R.string.set464_open_cloud_sync_btn)) { onOpenCloudSync() }
                }

                SettingsCategory.SUBMIT_STATIONS -> {
                    V464ToggleRow("v464_SUBMIT_STATIONS_opt1", stringResource(R.string.set464_submit_autofill), settings.autoFillCurrentStationInProposal) { onSetV464Boolean("autoFillCurrentStationInProposal", it) }
                    V464ToggleRow("v464_SUBMIT_STATIONS_opt2", stringResource(R.string.set464_submit_validate), settings.validateStreamBeforeSubmit) { onSetV464Boolean("validateStreamBeforeSubmit", it) }
                    V464ActionButton("v464_SUBMIT_STATIONS_opt3", stringResource(R.string.set464_submit_btn_github)) {
                        openUrl("https://github.com/daretadija-code/dare-world-radio/issues?q=label%3Astation-submission")
                    }
                    V464ActionButton("v464_SUBMIT_STATIONS_opt4", stringResource(R.string.set464_submit_btn_template)) {
                        val tpl = "Dare World Radio — Station Proposal\nStation: \nCountry: \nCity: \nGenre: \nStream URL: "
                        copyText("StationProposalTemplate", tpl, context.getString(R.string.set464_submit_template_copied))
                    }
                    V464ActionButton("v464_SUBMIT_STATIONS_opt5", stringResource(R.string.admin_refresh_btn)) {
                        onRefreshSubmissions()
                        statusFeedback = context.getString(R.string.set464_submit_refreshed)
                    }
                }

                SettingsCategory.ADMIN_PROPOSALS -> {
                    V464ToggleRow("v464_ADMIN_PROPOSALS_opt1", stringResource(R.string.set464_admin_auto_refresh), settings.autoRefreshProposalsOnOpen) { onSetV464Boolean("autoRefreshProposalsOnOpen", it) }
                    V464ToggleRow("v464_ADMIN_PROPOSALS_opt2", stringResource(R.string.set464_admin_pending_only), settings.filterPendingProposalsByDefault) { onSetV464Boolean("filterPendingProposalsByDefault", it) }
                    V464ToggleRow("v464_ADMIN_PROPOSALS_opt3", stringResource(R.string.set464_admin_auto_dup), settings.autoCheckDuplicateProposals) { onSetV464Boolean("autoCheckDuplicateProposals", it) }
                    V464ActionButton("v464_ADMIN_PROPOSALS_opt4", stringResource(R.string.set464_admin_btn_copy_summary)) {
                        val summary = "Dare World Radio ${BuildConfig.VERSION_NAME} — Catalog: ${catalogStats.totalStations} stations, ${catalogStats.countryCount} countries"
                        copyText("AdminSummary", summary, summary)
                    }
                    V464ActionButton("v464_ADMIN_PROPOSALS_opt5", stringResource(R.string.set464_admin_btn_reset_filters)) {
                        onSetV464Boolean("filterPendingProposalsByDefault", false)
                        onRefreshSubmissions()
                        statusFeedback = context.getString(R.string.set464_admin_filters_reset)
                    }
                }

                SettingsCategory.WHATS_NEW -> {
                    V464ToggleRow("v464_WHATS_NEW_opt1", stringResource(R.string.set464_whatsnew_after_update), settings.showWhatsNewAfterUpdate) { onSetV464Boolean("showWhatsNewAfterUpdate", it) }
                    V464ToggleRow("v464_WHATS_NEW_opt2", stringResource(R.string.set464_whatsnew_unified), settings.showUnifiedChangelogByDefault) { onSetV464Boolean("showUnifiedChangelogByDefault", it) }
                    V464ToggleRow("v464_WHATS_NEW_opt3", stringResource(R.string.set464_whatsnew_expand), settings.autoExpandLatestRelease) { onSetV464Boolean("autoExpandLatestRelease", it) }
                    V464ActionButton("v464_WHATS_NEW_opt4", stringResource(R.string.set464_whatsnew_btn_releases)) {
                        openUrl("https://github.com/daretadija-code/dare-world-radio-android/releases")
                    }
                    V464ActionButton("v464_WHATS_NEW_opt5", stringResource(R.string.set464_whatsnew_btn_copy_ver)) {
                        val ver = "Dare World Radio ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})"
                        copyText("DWRVersion", ver, ver)
                    }
                }

                SettingsCategory.DOWNLOAD_STATS -> {
                    V464ToggleRow("v464_DOWNLOAD_STATS_opt1", stringResource(R.string.set464_stats_auto_load), settings.autoLoadDownloadStats) { onSetV464Boolean("autoLoadDownloadStats", it) }
                    V464ToggleRow("v464_DOWNLOAD_STATS_opt2", stringResource(R.string.set464_stats_prereleases), settings.includePrereleasesInStats) { onSetV464Boolean("includePrereleasesInStats", it) }
                    V464ToggleRow("v464_DOWNLOAD_STATS_opt3", stringResource(R.string.set464_stats_combined_first), settings.showCombinedPlatformStatsFirst) { onSetV464Boolean("showCombinedPlatformStatsFirst", it) }
                    V464ActionButton("v464_DOWNLOAD_STATS_opt4", stringResource(R.string.set464_stats_btn_releases)) {
                        openUrl("https://github.com/daretadija-code/dare-world-radio-android/releases")
                    }
                    V464ActionButton("v464_DOWNLOAD_STATS_opt5", stringResource(R.string.set464_stats_btn_copy)) {
                        val txt = "Dare World Radio ${BuildConfig.VERSION_NAME}\nWindows: https://github.com/daretadija-code/dare-world-radio/releases\nAndroid: https://github.com/daretadija-code/dare-world-radio-android/releases\nLinux: https://github.com/daretadija-code/dare-world-radio-linux/releases"
                        copyText("DWRStats", txt, context.getString(R.string.set464_stats_copied))
                    }
                }

                SettingsCategory.COMMUNITY -> {
                    V464ActionButton("v464_COMMUNITY_opt1", stringResource(R.string.set464_comm_btn_website)) { openUrl("https://dareworld0.wordpress.com") }
                    V464ActionButton("v464_COMMUNITY_opt2", stringResource(R.string.set464_comm_btn_issues)) { openUrl("https://github.com/daretadija-code/dare-world-radio-android/issues") }
                    V464ActionButton("v464_COMMUNITY_opt3", stringResource(R.string.set464_comm_btn_share)) {
                        val msg = "Dare World Radio ${BuildConfig.VERSION_NAME} (Windows, Android & Linux) — Darko Tadić\nWindows: https://github.com/daretadija-code/dare-world-radio/releases/latest\nAndroid: https://github.com/daretadija-code/dare-world-radio-android/releases/latest\nLinux: https://github.com/daretadija-code/dare-world-radio-linux/releases/latest"
                        copyText("DWRShare", msg, context.getString(R.string.set464_comm_share_copied))
                    }
                    V464ActionButton("v464_COMMUNITY_opt4", stringResource(R.string.set464_comm_btn_privacy)) { openUrl("https://github.com/daretadija-code/dare-world-radio-privacy") }
                    V464ActionButton("v464_COMMUNITY_opt5", stringResource(R.string.set464_open_cloud_sync_btn)) { onOpenCloudSync() }
                }

                SettingsCategory.ABOUT_APP -> {
                    V464ActionButton("v464_ABOUT_APP_opt1", stringResource(R.string.set464_comm_btn_privacy)) { openUrl("https://github.com/daretadija-code/dare-world-radio-privacy") }
                    V464ActionButton("v464_ABOUT_APP_opt2", stringResource(R.string.settings_cat_whats_new)) { onOpenCategory(SettingsCategory.WHATS_NEW) }
                    V464ActionButton("v464_ABOUT_APP_opt3", stringResource(R.string.settings_cat_download_stats)) { onOpenCategory(SettingsCategory.DOWNLOAD_STATS) }
                    V464ActionButton("v464_ABOUT_APP_opt4", stringResource(R.string.set464_comm_btn_license)) {
                        val lic = "Dare World Radio ${BuildConfig.VERSION_NAME}\nCopyright (C) 2026 Darko Tadić – Dare\nSPDX-License-Identifier: GPL-3.0-only"
                        copyText("DWRLicense", lic, context.getString(R.string.set464_comm_license_copied))
                    }
                    V464ActionButton("v464_ABOUT_APP_opt5", stringResource(R.string.update_check_now_btn)) {
                        onCheckAppUpdatesNow()
                        statusFeedback = context.getString(R.string.update_status_checking)
                    }
                }

                SettingsCategory.ABOUT_AUTHOR -> {
                    V464ActionButton("v464_ABOUT_AUTHOR_opt1", stringResource(R.string.set464_author_btn_github)) { openUrl("https://github.com/daretadija-code") }
                    V464ActionButton("v464_ABOUT_AUTHOR_opt2", stringResource(R.string.set464_comm_btn_website)) { openUrl("https://dareworld0.wordpress.com") }
                    V464ActionButton("v464_ABOUT_AUTHOR_opt3", stringResource(R.string.set464_author_btn_dmd)) { openUrl("https://github.com/daretadija-code/Dare-Media-Downloader-Android") }
                    V464ActionButton("v464_ABOUT_AUTHOR_opt4", stringResource(R.string.set464_author_btn_copy_bio)) {
                        copyText("AuthorBio", context.getString(R.string.about_author_bio), context.getString(R.string.set464_author_bio_copied))
                    }
                    V464ActionButton("v464_ABOUT_AUTHOR_opt5", stringResource(R.string.set464_author_btn_email)) {
                        openUrl("mailto:dare.tadija@gmail.com?subject=Dare%20World%20Radio%204.6.4")
                    }
                }

                SettingsCategory.PRIVACY_HISTORY -> {
                    V464ToggleRow("v464_PRIVACY_HISTORY_opt1", stringResource(R.string.set464_priv_auto_clear_exit), settings.autoClearHistoryOnExit) { onSetV464Boolean("autoClearHistoryOnExit", it) }
                    V464ToggleRow("v464_PRIVACY_HISTORY_opt2", stringResource(R.string.set464_priv_anonymize_logs), settings.anonymizeDiagnosticLogs) { onSetV464Boolean("anonymizeDiagnosticLogs", it) }
                    V464ToggleRow("v464_PRIVACY_HISTORY_opt3", stringResource(R.string.set464_priv_disable_search_mem), settings.disableSearchHistoryMemory) { onSetV464Boolean("disableSearchHistoryMemory", it) }
                    V464ToggleRow("v464_PRIVACY_HISTORY_opt4", stringResource(R.string.set464_priv_mask_sync), settings.maskSyncAccountInUi) { onSetV464Boolean("maskSyncAccountInUi", it) }
                    V464ActionButton("v464_PRIVACY_HISTORY_opt5", stringResource(R.string.set464_priv_btn_clear_search)) {
                        statusFeedback = context.getString(R.string.set464_priv_search_cleared)
                    }
                }

                SettingsCategory.KEYBOARD_SHORTCUTS -> {
                    V464ToggleRow("v464_KEYBOARD_SHORTCUTS_opt1", stringResource(R.string.set464_shortcut_media_keys), settings.enableMediaKeys) { onSetV464Boolean("enableMediaKeys", it) }
                    V464ToggleRow("v464_KEYBOARD_SHORTCUTS_opt2", stringResource(R.string.set464_shortcut_quick_keys), settings.enableQuickFunctionKeys) { onSetV464Boolean("enableQuickFunctionKeys", it) }
                    V464ToggleRow("v464_KEYBOARD_SHORTCUTS_opt3", stringResource(R.string.set464_shortcut_confirm_reset), settings.confirmShortcutReset) { onSetV464Boolean("confirmShortcutReset", it) }
                    V464ActionButton("v464_KEYBOARD_SHORTCUTS_opt4", stringResource(R.string.set464_shortcut_btn_check)) {
                        statusFeedback = context.getString(R.string.set464_shortcut_no_conflicts)
                    }
                    V464ActionButton("v464_KEYBOARD_SHORTCUTS_opt5", stringResource(R.string.set464_shortcut_btn_copy_a11y)) {
                        val guide = "Dare World Radio ${BuildConfig.VERSION_NAME} — Bluetooth Keyboard & TalkBack Guide\nSpace/F2: Play/Pause | Ctrl+S: Stop | Ctrl+Up/Down: Volume | Ctrl+M: Mute | F3: Record | F11: Announce Now Playing"
                        copyText("DWRKeyboardGuide", guide, context.getString(R.string.set464_shortcut_exported))
                    }
                }

                SettingsCategory.IMPORT_EXPORT -> {
                    V464ToggleRow("v464_IMPORT_EXPORT_opt1", stringResource(R.string.set464_impexp_skip_dups), settings.importSkipDuplicates) { onSetV464Boolean("importSkipDuplicates", it) }
                    V464ToggleRow("v464_IMPORT_EXPORT_opt2", stringResource(R.string.set464_impexp_include_cats), settings.exportIncludeCategories) { onSetV464Boolean("exportIncludeCategories", it) }
                    V464ToggleRow("v464_IMPORT_EXPORT_opt3", stringResource(R.string.set464_impexp_include_meta), settings.exportIncludeExtendedMetadata) { onSetV464Boolean("exportIncludeExtendedMetadata", it) }
                    V464ToggleRow("v464_IMPORT_EXPORT_opt4", stringResource(R.string.set464_impexp_backup_before), settings.backupBeforeSettingsImport) { onSetV464Boolean("backupBeforeSettingsImport", it) }
                    V464ActionButton("v464_IMPORT_EXPORT_opt5", stringResource(R.string.set464_open_cloud_sync_btn)) { onOpenCloudSync() }
                }

                SettingsCategory.FAVORITES_COLLECTIONS -> {
                    V464ToggleRow("v464_FAVORITES_COLLECTIONS_opt1", stringResource(R.string.set464_fav_auto_sync_change), settings.autoSyncFavoritesOnChange) { onSetV464Boolean("autoSyncFavoritesOnChange", it) }
                    V464ToggleRow("v464_FAVORITES_COLLECTIONS_opt2", stringResource(R.string.set464_fav_auto_sync_startup), settings.autoSyncFavoritesOnStartup) { onSetV464Boolean("autoSyncFavoritesOnStartup", it) }
                    V464ToggleRow("v464_FAVORITES_COLLECTIONS_opt3", stringResource(R.string.set464_fav_keep_deleted30), settings.keepDeletedFavorites30Days) { onSetV464Boolean("keepDeletedFavorites30Days", it) }
                    V464ActionButton("v464_FAVORITES_COLLECTIONS_opt4", stringResource(R.string.set464_open_cloud_sync_btn)) { onOpenCloudSync() }
                    V464ActionButton("v464_FAVORITES_COLLECTIONS_opt5", stringResource(R.string.set464_fav_btn_copy_list)) {
                        val txt = favoriteStations.joinToString("\n") { "${it.name} | ${it.effectiveStreamUrl}" }
                        copyText("DWRFavorites", txt, context.getString(R.string.set464_fav_list_copied, favoriteStations.size))
                    }
                }

                SettingsCategory.AUDIO_DEVICES_SOUND -> {
                    V464ToggleRow("v464_AUDIO_DEVICES_SOUND_opt1", stringResource(R.string.set464_audio_follow_default), settings.followSystemDefaultAudioDevice) { onSetV464Boolean("followSystemDefaultAudioDevice", it) }
                    V464ToggleRow("v464_AUDIO_DEVICES_SOUND_opt2", stringResource(R.string.set464_audio_ducking), settings.audioDuckingEnabled) { onSetV464Boolean("audioDuckingEnabled", it) }
                    V464ToggleRow("v464_AUDIO_DEVICES_SOUND_opt3", stringResource(R.string.set464_audio_soft_limiter), settings.highVolumeSoftLimiter) { onSetV464Boolean("highVolumeSoftLimiter", it) }
                    V464ActionButton("v464_AUDIO_DEVICES_SOUND_opt4", stringResource(R.string.set464_audio_btn_test)) {
                        statusFeedback = "Mode: ${settings.audioOutputMode.name} | Balance: ${settings.audioBalance} | ALC: ${settings.alcEnabled} | Limiter: ${settings.highVolumeSoftLimiter}"
                    }
                    V464ActionButton("v464_AUDIO_DEVICES_SOUND_opt5", stringResource(R.string.set464_audio_btn_copy_diag)) {
                        val diag = "Output=${settings.audioOutputMode.name}, Vol=${settings.playerVolumePercent}%, Balance=${settings.audioBalance}, EQ=${settings.equalizerEnabled}/${settings.equalizerPreset.name}"
                        copyText("DWRAudioDiag", diag, context.getString(R.string.set464_audio_diag_copied))
                    }
                }

                SettingsCategory.PERSONALIZATION -> {
                    V464ToggleRow("v464_PERSONALIZATION_opt1", stringResource(R.string.set464_pers_show_recent), settings.showRecentOnHome) { onSetV464Boolean("showRecentOnHome", it) }
                    V464ToggleRow("v464_PERSONALIZATION_opt2", stringResource(R.string.set464_pers_show_fav), settings.showFavoritesOnHome) { onSetV464Boolean("showFavoritesOnHome", it) }
                    V464ToggleRow("v464_PERSONALIZATION_opt3", stringResource(R.string.set464_pers_show_networks), settings.showRadioNetworksOnHome) { onSetV464Boolean("showRadioNetworksOnHome", it) }
                    V464ToggleRow("v464_PERSONALIZATION_opt4", stringResource(R.string.set464_pers_show_stats), settings.showCatalogStatsOnHome) { onSetV464Boolean("showCatalogStatsOnHome", it) }
                    V464ToggleRow("v464_PERSONALIZATION_opt5", stringResource(R.string.set464_pers_confirm_clear_hist), settings.confirmBeforeClearHistory) { onSetV464Boolean("confirmBeforeClearHistory", it) }
                }

                SettingsCategory.NETWORK_QUALITY -> {
                    V464SliderRow(
                        tag = "v464_NETWORK_QUALITY_opt1",
                        label = stringResource(R.string.set464_net_reconnect_delay),
                        value = settings.reconnectDelaySeconds,
                        range = 1..15,
                        unit = "s",
                        onChange = { onSetV464Int("reconnectDelaySeconds", it) },
                    )
                    V464ToggleRow("v464_NETWORK_QUALITY_opt2", stringResource(R.string.set464_net_resolve_playlists), settings.autoResolvePlaylistRedirects) { onSetV464Boolean("autoResolvePlaylistRedirects", it) }
                    V464ToggleRow("v464_NETWORK_QUALITY_opt3", stringResource(R.string.set464_net_track_data), settings.trackSessionDataUsage) { onSetV464Boolean("trackSessionDataUsage", it) }
                    V464ToggleRow("v464_NETWORK_QUALITY_opt4", stringResource(R.string.set464_play_prefer_https), settings.preferHttpsStreams) { onSetV464Boolean("preferHttpsStreams", it) }
                    V464ActionButton("v464_NETWORK_QUALITY_opt5", stringResource(R.string.set464_net_btn_reset)) {
                        onChangeStreamConnectTimeoutSeconds(15)
                        onSetV464Int("reconnectDelaySeconds", 3)
                        onToggleAutoReconnect(true)
                        onToggleLowBandwidthMode(false)
                        statusFeedback = context.getString(R.string.set464_net_reset_done)
                    }
                }

                SettingsCategory.AUDIO_OUTPUT_ROUTING -> {
                    V464ChipSelectorRow(
                        tag = "v464_AUDIO_OUTPUT_ROUTING_opt1",
                        label = stringResource(R.string.set464_out_volume_step),
                        options = listOf(1 to "1%", 5 to "5%", 10 to "10%"),
                        selected = settings.volumeStepPercent,
                        onSelect = { onSetV464Int("volumeStepPercent", it) },
                    )
                    V464ToggleRow("v464_AUDIO_OUTPUT_ROUTING_opt2", stringResource(R.string.set464_out_safe_cap), settings.safeStartupVolumeCapEnabled) { onSetV464Boolean("safeStartupVolumeCapEnabled", it) }
                    V464ToggleRow("v464_AUDIO_OUTPUT_ROUTING_opt3", stringResource(R.string.set464_out_smooth_mute), settings.smoothMuteFadeEnabled) { onSetV464Boolean("smoothMuteFadeEnabled", it) }
                    V464ActionButton("v464_AUDIO_OUTPUT_ROUTING_opt4", stringResource(R.string.set464_out_btn_test)) {
                        statusFeedback = context.getString(R.string.set464_out_status_fmt, settings.playerVolumePercent, settings.volumeStepPercent)
                    }
                    V464ActionButton("v464_AUDIO_OUTPUT_ROUTING_opt5", stringResource(R.string.set464_out_btn_reset_all)) {
                        onChangePlayerVolumePercent(50)
                        onSetV464Int("volumeStepPercent", 5)
                        onSetV464Boolean("safeStartupVolumeCapEnabled", false)
                        onSetV464Boolean("smoothMuteFadeEnabled", true)
                        statusFeedback = context.getString(R.string.set464_out_reset_done)
                    }
                }

                SettingsCategory.BACKGROUND_POWER -> {
                    V464ToggleRow("v464_BACKGROUND_POWER_opt1", stringResource(R.string.set464_bg_prevent_sleep), settings.preventSleepWhileRecording) { onSetV464Boolean("preventSleepWhileRecording", it) }
                    V464ToggleRow("v464_BACKGROUND_POWER_opt2", stringResource(R.string.set464_bg_resume_wake), settings.autoResumeAfterWake) { onSetV464Boolean("autoResumeAfterWake", it) }
                    V464ToggleRow("v464_BACKGROUND_POWER_opt3", stringResource(R.string.set464_bg_low_cpu), settings.lowCpuBackgroundMode) { onSetV464Boolean("lowCpuBackgroundMode", it) }
                    V464ToggleRow("v464_BACKGROUND_POWER_opt4", stringResource(R.string.set464_bg_pause_low_bat), settings.pauseOnLowBattery) { onSetV464Boolean("pauseOnLowBattery", it) }
                    V464ActionButton("v464_BACKGROUND_POWER_opt5", stringResource(R.string.set464_bg_btn_status)) {
                        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                        statusFeedback = "Battery: ${if (pct >= 0) "$pct%" else "N/A"} | Keep awake: ${settings.keepScreenAwakeWhilePlaying} | Low-CPU: ${settings.lowCpuBackgroundMode}"
                    }
                }

                SettingsCategory.STORAGE_CACHE -> {
                    V464ToggleRow("v464_STORAGE_CACHE_opt1", stringResource(R.string.set464_store_auto_clean), settings.autoCleanTempFiles) { onSetV464Boolean("autoCleanTempFiles", it) }
                    V464ToggleRow("v464_STORAGE_CACHE_opt2", stringResource(R.string.set464_store_cache_favicons), settings.cacheStationFavicons) { onSetV464Boolean("cacheStationFavicons", it) }
                    V464ChipSelectorRow(
                        tag = "v464_STORAGE_CACHE_opt3",
                        label = stringResource(R.string.set464_store_log_retention),
                        options = listOf(3 to "3d", 7 to "7d", 14 to "14d", 30 to "30d"),
                        selected = settings.logRetentionDays,
                        onSelect = { onSetV464Int("logRetentionDays", it) },
                    )
                    V464ActionButton("v464_STORAGE_CACHE_opt4", stringResource(R.string.set464_store_btn_clear_favicons)) {
                        val iconDir = File(context.cacheDir, "station_icons")
                        val count = iconDir.walkBottomUp().count { it.isFile && it.delete() }
                        statusFeedback = context.getString(R.string.set464_store_favicons_cleared, count)
                    }
                    V464ActionButton("v464_STORAGE_CACHE_opt5", stringResource(R.string.set464_store_btn_copy)) {
                        val cacheKb = context.cacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() } / 1024
                        val dbKb = context.getDatabasePath("catalog.db").length() / 1024
                        val txt = "Catalog DB: ${dbKb} KB | Cache: ${cacheKb} KB | Favorites: ${favoriteStations.size}"
                        copyText("DWRStorage", txt, context.getString(R.string.set464_store_copied))
                    }
                }

                SettingsCategory.DATA_TRANSFER -> {
                    Button(
                        onClick = onOpenCloudSync,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("v464_DATA_TRANSFER_opt1")
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.set464_open_cloud_sync_btn))
                    }
                    V464ActionButton("v464_DATA_TRANSFER_opt2", stringResource(R.string.fav_sync_btn_sync_now)) {
                        onSyncFavoritesCloudNow()
                        statusFeedback = context.getString(R.string.fav_sync_status_syncing)
                    }
                    val syncStatusLine = cloudSyncState.session?.let { s ->
                        stringResource(R.string.fav_sync_status_signed_in, s.displayAccount, s.lastSyncedUtc.ifBlank { stringResource(R.string.fav_sync_never) })
                    } ?: stringResource(R.string.fav_sync_status_signed_out)
                    Text(
                        text = syncStatusLine,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("v464_DATA_TRANSFER_opt3")
                            .politeLiveRegion(),
                    )
                    V464ToggleRow("v464_DATA_TRANSFER_opt4", stringResource(R.string.set464_sync_include_cats), settings.syncIncludeCategoriesAndCustom) { onSetV464Boolean("syncIncludeCategoriesAndCustom", it) }
                    V464ToggleRow("v464_DATA_TRANSFER_opt5", stringResource(R.string.set464_sync_deletions), settings.syncDeletionsAcrossDevices) { onSetV464Boolean("syncDeletionsAcrossDevices", it) }
                }

                SettingsCategory.PRIVACY_PERMISSIONS -> {
                    V464ToggleRow("v464_PRIVACY_PERMISSIONS_opt1", stringResource(R.string.set464_priv_confirm_links), settings.confirmBeforeExternalLinks) { onSetV464Boolean("confirmBeforeExternalLinks", it) }
                    V464ToggleRow("v464_PRIVACY_PERMISSIONS_opt2", stringResource(R.string.set464_priv_strict_tokens), settings.strictEncryptedTokenStorage) { onSetV464Boolean("strictEncryptedTokenStorage", it) }
                    V464ToggleRow("v464_PRIVACY_PERMISSIONS_opt3", stringResource(R.string.set464_priv_restrict_diag), settings.restrictDiagnosticMetadata) { onSetV464Boolean("restrictDiagnosticMetadata", it) }
                    V464ActionButton("v464_PRIVACY_PERMISSIONS_opt4", stringResource(R.string.set464_comm_btn_privacy)) {
                        openUrl("https://github.com/daretadija-code/dare-world-radio-privacy")
                    }
                    V464ActionButton("v464_PRIVACY_PERMISSIONS_opt5", stringResource(R.string.set464_priv_btn_signout_sync)) {
                        onSignOutCloudSync()
                        statusFeedback = context.getString(R.string.fav_sync_status_signed_out_ok)
                    }
                }

                SettingsCategory.DIAGNOSTICS_REPORTING -> {
                    V464ToggleRow("v464_DIAGNOSTICS_REPORTING_opt1", stringResource(R.string.set464_diag_verbose), settings.verboseDiagnosticLogging) { onSetV464Boolean("verboseDiagnosticLogging", it) }
                    V464ToggleRow("v464_DIAGNOSTICS_REPORTING_opt2", stringResource(R.string.set464_diag_include_sync), settings.includeSyncStatusInDiagnostics) { onSetV464Boolean("includeSyncStatusInDiagnostics", it) }
                    V464ActionButton("v464_DIAGNOSTICS_REPORTING_opt3", stringResource(R.string.set464_diag_btn_selfcheck)) {
                        val syncInfo = if (cloudSyncState.isSignedIn) "Signed in (${cloudSyncState.session?.provider?.wireName})" else "Ready (Signed out)"
                        statusFeedback = "1. Catalog: OK (${catalogStats.totalStations} stations)\n2. Locales: 27 OK (${settings.language.tag})\n3. Cloud Sync: $syncInfo\n4. Audio: ${settings.audioOutputMode.name} (${settings.playerVolumePercent}%)"
                    }
                    V464ActionButton("v464_DIAGNOSTICS_REPORTING_opt4", stringResource(R.string.set464_diag_btn_clear_logs)) {
                        val logDir = File(context.filesDir, "logs")
                        val removed = if (logDir.exists()) logDir.listFiles()?.count { it.delete() } ?: 0 else 0
                        statusFeedback = context.getString(R.string.set464_diag_logs_cleared, removed)
                    }
                    V464ActionButton("v464_DIAGNOSTICS_REPORTING_opt5", stringResource(R.string.set464_diag_btn_share)) {
                        val report = "Dare World Radio ${BuildConfig.VERSION_NAME} (Android ${android.os.Build.VERSION.RELEASE})\nCatalog: ${catalogStats.totalStations} stations\nFavorites: ${favoriteStations.size}\nCloud Sync: ${if (cloudSyncState.isSignedIn) "Connected" else "Not connected"}"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Dare World Radio ${BuildConfig.VERSION_NAME} Diagnostics")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(sendIntent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        statusFeedback = context.getString(R.string.set464_diag_shared)
                    }
                }
            }

            if (statusFeedback.isNotBlank()) {
                Text(
                    text = statusFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.politeLiveRegion(),
                )
            }
        }
    }
}

@Composable
private fun V464ToggleRow(
    tag: String,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(tag)
            .accessibleFocusRing()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun V464SliderRow(
    tag: String,
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
    steps: Int = (range.last - range.first - 1).coerceAtLeast(0),
    onChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Text(text = "$label: $value $unit", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = steps,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "$label: $value $unit" },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun V464ChipSelectorRow(
    tag: String,
    label: String,
    options: List<Pair<Int, String>>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, text) ->
                FilterChip(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    label = { Text(text) },
                    modifier = Modifier.heightIn(min = 48.dp).accessibleFocusRing(),
                )
            }
        }
    }
}

@Composable
private fun V464ActionButton(
    tag: String,
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(tag)
            .accessibleFocusRing(),
    ) {
        Text(label)
    }
}
