package com.dareworldradio.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.R
import com.dareworldradio.android.data.update.AppUpdateUiState
import com.dareworldradio.android.data.update.UpdateCheckStatus
import com.dareworldradio.android.data.update.UpdateCheckWorker
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AppThemeMode
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.TextScaleOption
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.components.formatDurationSeconds
import com.dareworldradio.android.ui.components.formatUpdateDate

@Composable
fun SettingsScreen(
    settings: AppSettings,
    catalogStats: CatalogStats,
    updateState: AppUpdateUiState,
    isUpdatingCatalogOta: Boolean,
    sleepTimerSelectedMinutes: Int,
    sleepTimerRemainingSec: Int,
    onSelectLanguage: (AppLanguage, String) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectTextScale: (TextScaleOption) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleTalkBackVerbose: (Boolean) -> Unit,
    onToggleStopOnBluetoothDisconnect: (Boolean) -> Unit,
    onSelectExitBehavior: (AppExitBehavior) -> Unit,
    onExitAppNow: () -> Unit,
    onSelectSleepTimer: (Int) -> Unit,
    onToggleAutoUpdateCheck: (Boolean) -> Unit,
    onCheckAppUpdatesNow: () -> Unit,
    onViewAppUpdateChangelog: () -> Unit,
    onUpdateCatalogOta: () -> Unit,
    onExportFavorites: () -> Unit,
    onImportFavorites: () -> Unit,
) {
    val selectedState = stringResource(R.string.state_selected)
    val notSelectedState = stringResource(R.string.state_not_selected)
    val stateOn = stringResource(R.string.state_on)
    val stateOff = stringResource(R.string.state_off)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_heading),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.accessibleHeading(),
        )

        // 1. Language selector (Serbian Latin, Serbian Cyrillic, English)
        SectionHeading(stringResource(R.string.settings_language_heading))
        Column(modifier = Modifier.selectableGroup()) {
            val languages = listOf(
                AppLanguage.SR_LATN to stringResource(R.string.language_sr_latn),
                AppLanguage.SR_CYRL to stringResource(R.string.language_sr_cyrl),
                AppLanguage.EN to stringResource(R.string.language_en),
            )
            languages.forEach { (lang, label) ->
                AccessibleRadioRow(
                    label = label,
                    selected = settings.language == lang,
                    selectedState = selectedState,
                    notSelectedState = notSelectedState,
                    onSelect = { onSelectLanguage(lang, label) },
                )
            }
        }

        HorizontalDivider()

        // 2. Contrast & Color Theme
        SectionHeading(stringResource(R.string.settings_theme_heading))
        Column(modifier = Modifier.selectableGroup()) {
            val themes = listOf(
                AppThemeMode.SYSTEM to stringResource(R.string.theme_system),
                AppThemeMode.LIGHT to stringResource(R.string.theme_light),
                AppThemeMode.DARK to stringResource(R.string.theme_dark),
                AppThemeMode.HIGH_CONTRAST to stringResource(R.string.theme_high_contrast),
            )
            themes.forEach { (mode, label) ->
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

        // 3. Text size scale
        SectionHeading(stringResource(R.string.settings_text_size_heading))
        Column(modifier = Modifier.selectableGroup()) {
            val scales = listOf(
                TextScaleOption.NORMAL to stringResource(R.string.text_scale_normal),
                TextScaleOption.LARGE to stringResource(R.string.text_scale_large),
                TextScaleOption.EXTRA_LARGE to stringResource(R.string.text_scale_extra_large),
                TextScaleOption.HUGE to stringResource(R.string.text_scale_huge),
            )
            scales.forEach { (scale, label) ->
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

        // 4. Playback & Accessibility switches
        SectionHeading(stringResource(R.string.settings_playback_heading))
        AccessibleSwitchRow(
            title = stringResource(R.string.setting_auto_reconnect),
            description = stringResource(R.string.setting_auto_reconnect_desc),
            checked = settings.autoReconnect,
            stateOn = stateOn,
            stateOff = stateOff,
            onCheckedChange = onToggleAutoReconnect,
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
            title = stringResource(R.string.setting_talkback_verbose),
            description = stringResource(R.string.setting_talkback_verbose_desc),
            checked = settings.talkBackVerbose,
            stateOn = stateOn,
            stateOff = stateOff,
            onCheckedChange = onToggleTalkBackVerbose,
        )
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

        // 4b. App Exit Behavior (independent from Bluetooth auto-stop)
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
        val exitNowDesc = stringResource(R.string.action_exit_app_now_desc)
        OutlinedButton(
            onClick = onExitAppNow,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("action_exit_app_now")
                .accessibleFocusRing()
                .semantics { contentDescription = exitNowDesc },
        ) {
            Text(stringResource(R.string.action_exit_app_now))
        }

        HorizontalDivider()

        // 5. Sleep Timer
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
            val timerOptions = listOf(0, 15, 30, 45, 60)
            timerOptions.forEach { mins ->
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

        // 5b. Automatic App Updates (GitHub Releases)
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
            color = if (updateState.hasNewerVersion) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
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
            updateState.checkStatus == UpdateCheckStatus.CHECKING ->
                stringResource(R.string.update_status_checking)
            updateState.hasNewerVersion && updateState.availableRelease != null ->
                stringResource(R.string.update_status_available, updateState.availableRelease.versionName)
            updateState.checkStatus == UpdateCheckStatus.UP_TO_DATE ||
                settings.lastUpdateStatus == UpdateCheckWorker.STATUS_UP_TO_DATE ->
                stringResource(R.string.update_status_up_to_date)
            updateState.checkStatus == UpdateCheckStatus.OFFLINE_OR_ERROR ||
                settings.lastUpdateStatus == UpdateCheckWorker.STATUS_ERROR ->
                stringResource(R.string.update_status_error)
            else -> stringResource(R.string.update_status_idle)
        }
        Text(
            text = stringResource(R.string.update_last_status, statusLabel),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val checkUpdatesDesc = stringResource(R.string.action_check_app_updates_desc)
        Button(
            onClick = onCheckAppUpdatesNow,
            enabled = updateState.checkStatus != UpdateCheckStatus.CHECKING,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("action_check_app_updates")
                .accessibleFocusRing()
                .semantics { contentDescription = checkUpdatesDesc },
        ) {
            Text(stringResource(R.string.action_check_app_updates))
        }
        if (updateState.availableRelease != null) {
            val changelogDesc = stringResource(
                R.string.action_view_update_changelog_desc,
                updateState.availableRelease.versionName,
            )
            OutlinedButton(
                onClick = onViewAppUpdateChangelog,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("action_view_update_changelog")
                    .accessibleFocusRing()
                    .semantics { contentDescription = changelogDesc },
            ) {
                Text(stringResource(R.string.action_view_update_changelog))
            }
        }

        HorizontalDivider()

        // 6. Full Catalog Info & SHA-256 OTA Update
        SectionHeading(stringResource(R.string.settings_catalog_heading))
        Text(
            text = stringResource(
                R.string.settings_catalog_info,
                catalogStats.catalogVersion,
                catalogStats.totalStations,
                catalogStats.countryCount,
                catalogStats.cityCount,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.catalog_ota_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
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

        // 7. Windows & Android Favorites Sync Preparation (shared station_uuid JSON)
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
            onClick = onImportFavorites,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .accessibleFocusRing(),
        ) {
            Text(stringResource(R.string.action_import_favorites))
        }

        HorizontalDivider()

        // 8. Keyboard & TalkBack navigation summary
        SectionHeading(stringResource(R.string.settings_keyboard_heading))
        Text(
            text = stringResource(R.string.settings_keyboard_hint),
            style = MaterialTheme.typography.bodyMedium,
        )

        HorizontalDivider()

        // 9. About Dare World Radio 2.6.1 / Darko Tadić
        SectionHeading(stringResource(R.string.app_about_heading))
        Text(
            text = "${stringResource(R.string.app_name)} • ${stringResource(R.string.app_version_label, BuildConfig.VERSION_NAME)}",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.app_author),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.app_about_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )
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
        RadioButton(
            selected = selected,
            onClick = null,
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
            )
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
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}
