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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.dareworldradio.android.data.update.AppUpdateUiState
import com.dareworldradio.android.data.update.UpdateCheckStatus
import com.dareworldradio.android.data.update.UpdateCheckWorker
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AppThemeMode
import com.dareworldradio.android.domain.model.CatalogScope
import com.dareworldradio.android.domain.model.CatalogStats
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.TextScaleOption
import com.dareworldradio.android.recording.IcyStreamTrackSplitter
import com.dareworldradio.android.recording.RecordingUiState
import com.dareworldradio.android.recording.ScheduledRecordingConfig
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.components.formatDurationSeconds
import com.dareworldradio.android.ui.components.formatUpdateDate
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    catalogStats: CatalogStats,
    updateState: AppUpdateUiState,
    recordingState: RecordingUiState,
    scheduledRecordingConfig: ScheduledRecordingConfig,
    alarmConfig: RadioAlarmConfig,
    activeStation: RadioStation?,
    isUpdatingCatalogOta: Boolean,
    sleepTimerSelectedMinutes: Int,
    sleepTimerRemainingSec: Int,
    onSelectLanguage: (AppLanguage, String) -> Unit,
    onSelectCatalogScope: (CatalogScope, String) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectTextScale: (TextScaleOption) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onToggleAutoResumeAfterCall: (Boolean) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleTalkBackVerbose: (Boolean) -> Unit,
    onToggleStopOnBluetoothDisconnect: (Boolean) -> Unit,
    onSelectExitBehavior: (AppExitBehavior) -> Unit,
    onExitAppNow: () -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectEqualizerPreset: (EqualizerPreset) -> Unit,
    onChangeEqualizerBand: (Int, Int) -> Unit,
    onToggleAlc: (Boolean) -> Unit,
    onSelectRecordingMode: (RecordingMode) -> Unit,
    onChooseRecordingFolder: () -> Unit,
    onToggleRecordingNow: () -> Unit,
    onScheduleRecordingTimer: (hour: Int, minute: Int, durationMin: Int) -> Unit,
    onCancelRecordingTimer: () -> Unit,
    onSetRadioAlarm: (hour: Int, minute: Int, repeatDaily: Boolean, volumePercent: Int, gradual: Boolean) -> Unit,
    onCancelRadioAlarm: () -> Unit,
    onSelectSleepTimer: (Int) -> Unit,
    onToggleAutoUpdateCheck: (Boolean) -> Unit,
    onCheckAppUpdatesNow: () -> Unit,
    onViewAppUpdateChangelog: () -> Unit,
    onUpdateCatalogOta: () -> Unit,
    onExportFavorites: () -> Unit,
    onExportFavoritesCsv: () -> Unit,
    onImportFavorites: () -> Unit,
) {
    val selectedState = stringResource(R.string.state_selected)
    val notSelectedState = stringResource(R.string.state_not_selected)
    val stateOn = stringResource(R.string.state_on)
    val stateOff = stringResource(R.string.state_off)

    var recTimerTimeText by remember(scheduledRecordingConfig.formattedStartTime) {
        mutableStateOf(scheduledRecordingConfig.formattedStartTime)
    }
    var recTimerDurationText by remember(scheduledRecordingConfig.durationMinutes) {
        mutableStateOf(scheduledRecordingConfig.durationMinutes.toString())
    }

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

    val eqBandLabels = remember { listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz") }
    val activeEqBands = if (settings.equalizerPreset == EqualizerPreset.CUSTOM) {
        settings.equalizerCustomBandsDb
    } else {
        settings.equalizerPreset.bandsDb
    }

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

        // 1. Language selector (Serbian Latin, Serbian Cyrillic, Slovenian, English)
        SectionHeading(stringResource(R.string.settings_language_heading))
        Column(modifier = Modifier.selectableGroup()) {
            val languages = listOf(
                AppLanguage.SR_LATN to stringResource(R.string.language_sr_latn),
                AppLanguage.SR_CYRL to stringResource(R.string.language_sr_cyrl),
                AppLanguage.SL to stringResource(R.string.language_sl),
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

        // 1b. Catalog Display Scope (All / Domestic Ex-YU only / World only)
        SectionHeading(stringResource(R.string.catalog_scope_heading))
        Column(modifier = Modifier.selectableGroup()) {
            val scopes = listOf(
                CatalogScope.ALL to stringResource(R.string.catalog_scope_all),
                CatalogScope.DOMESTIC_ONLY to stringResource(R.string.catalog_scope_domestic),
                CatalogScope.WORLD_ONLY to stringResource(R.string.catalog_scope_world),
            )
            scopes.forEach { (scope, label) ->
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
            title = stringResource(R.string.setting_auto_resume_call),
            description = stringResource(R.string.setting_auto_resume_call_desc),
            checked = settings.autoResumeAfterCall,
            stateOn = stateOn,
            stateOff = stateOff,
            onCheckedChange = onToggleAutoResumeAfterCall,
            tag = "setting_auto_resume_call_switch",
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

        // 4c. Audio Equalizer (EQ)
        SectionHeading(stringResource(R.string.eq_heading))
        AccessibleSwitchRow(
            title = stringResource(R.string.eq_enable),
            description = stringResource(R.string.eq_preset_label),
            checked = settings.equalizerEnabled,
            stateOn = stateOn,
            stateOff = stateOff,
            onCheckedChange = onToggleEqualizer,
            tag = "setting_eq_enable_switch",
        )
        if (settings.equalizerEnabled) {
            Column(modifier = Modifier.selectableGroup()) {
                val eqPresets = listOf(
                    EqualizerPreset.NORMAL to stringResource(R.string.eq_preset_normal),
                    EqualizerPreset.BASS_BOOST to stringResource(R.string.eq_preset_bass),
                    EqualizerPreset.TREBLE_BOOST to stringResource(R.string.eq_preset_treble),
                    EqualizerPreset.POP to stringResource(R.string.eq_preset_pop),
                    EqualizerPreset.ROCK to stringResource(R.string.eq_preset_rock),
                    EqualizerPreset.JAZZ to stringResource(R.string.eq_preset_jazz),
                    EqualizerPreset.CLASSICAL to stringResource(R.string.eq_preset_classical),
                    EqualizerPreset.CUSTOM to stringResource(R.string.eq_preset_custom),
                )
                eqPresets.forEach { (preset, label) ->
                    AccessibleRadioRow(
                        label = label,
                        selected = settings.equalizerPreset == preset,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { onSelectEqualizerPreset(preset) },
                    )
                }
            }
            eqBandLabels.forEachIndexed { idx, freqLabel ->
                val bandValue = activeEqBands.getOrNull(idx) ?: 0
                val bandText = stringResource(R.string.eq_band_label, freqLabel, bandValue)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(text = bandText, style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = bandValue.toFloat(),
                        onValueChange = { newVal -> onChangeEqualizerBand(idx, newVal.roundToInt()) },
                        valueRange = -12f..12f,
                        steps = 23,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = bandText },
                    )
                }
            }
        }

        HorizontalDivider()

        // 4d. Automatic Level Control (ALC)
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

        // 4e. Radio Recorder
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
                text = if (recordingState.isRecording) {
                    stringResource(R.string.recording_stop)
                } else {
                    stringResource(R.string.recording_start)
                }
            )
        }
        Text(
            text = stringResource(R.string.recording_mode_label),
            style = MaterialTheme.typography.labelLarge,
        )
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

        HorizontalDivider()

        // 4f. Scheduled Recording Timer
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
            color = if (scheduledRecordingConfig.enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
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

        HorizontalDivider()

        // 4g. Radio Alarm
        SectionHeading(stringResource(R.string.alarm_heading))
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
            color = if (alarmConfig.enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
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
            description = if (alarmRepeatDaily) {
                stringResource(R.string.alarm_daily_label)
            } else {
                stringResource(R.string.alarm_once_label)
            },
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

        // 7. Windows & Android Favorites Sync + CSV / M3U / PLS Universal Import
        SectionHeading(stringResource(R.string.settings_sync_heading))
        Text(
            text = stringResource(R.string.settings_sync_desc),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.settings_sync_formats_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        // 9. About Dare World Radio 2.8.0 / Darko Tadić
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
