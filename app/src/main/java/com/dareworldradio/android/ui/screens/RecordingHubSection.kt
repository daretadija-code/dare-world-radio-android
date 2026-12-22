// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.dareworldradio.android.recording.RecordingExportHelper
import com.dareworldradio.android.recording.RingtoneSetResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.R
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecordingFormat
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.RecordingQuality
import com.dareworldradio.android.recording.IcyStreamTrackSplitter
import com.dareworldradio.android.recording.RecordingPlaybackController
import com.dareworldradio.android.recording.RecordingPlaybackState
import com.dareworldradio.android.recording.RecordingUiState
import com.dareworldradio.android.recording.SavedRecordingItem
import com.dareworldradio.android.recording.ScheduledRecordingConfig
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import java.util.Calendar
import java.util.Locale

private enum class ScheduleEndMode {
    UNLIMITED,
    DURATION_MINUTES,
    END_TIME,
}

@Composable
fun RecordingHubSection(
    settings: AppSettings,
    recordingState: RecordingUiState,
    recordingPlaybackState: RecordingPlaybackState,
    savedRecordings: List<SavedRecordingItem>,
    isLoadingSavedRecordings: Boolean,
    scheduledRecordings: List<ScheduledRecordingConfig>,
    canScheduleExactAlarms: Boolean,
    activeStation: RadioStation?,
    favoriteStations: List<RadioStation>,
    recentStations: List<RadioStation>,
    onStartRecording: (customName: String) -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onSelectRecordingMode: (RecordingMode) -> Unit,
    onSelectRecordingFormat: (RecordingFormat) -> Unit,
    onSelectRecordingQuality: (RecordingQuality) -> Unit,
    onChooseRecordingFolder: () -> Unit,
    onRefreshSavedRecordings: () -> Unit,
    onPlaySavedRecording: (SavedRecordingItem) -> Unit,
    onToggleSavedRecordingPlayPause: () -> Unit,
    onSeekSavedRecordingTo: (Long) -> Unit,
    onSeekSavedRecordingBy: (Long) -> Unit,
    onStopSavedRecordingPlayback: () -> Unit,
    onRenameSavedRecording: (SavedRecordingItem, String) -> Unit,
    onDeleteSavedRecording: (SavedRecordingItem) -> Unit,
    onSearchStationsForScheduler: (String, (List<RadioStation>) -> Unit) -> Unit,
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
    ) -> Unit,
    onCancelScheduledRecording: (scheduleId: String) -> Unit,
) {
    val context = LocalContext.current
    val selectedState = stringResource(R.string.state_selected)
    val notSelectedState = stringResource(R.string.state_not_selected)

    var customFileName by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<SavedRecordingItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<SavedRecordingItem?>(null) }

    // Scheduler form state
    var showScheduleEditor by rememberSaveable { mutableStateOf(false) }
    var editingScheduleId by rememberSaveable { mutableStateOf<String?>(null) }
    var scheduleStation by remember { mutableStateOf<RadioStation?>(activeStation) }
    var showStationPickerDialog by remember { mutableStateOf(false) }
    val todayCal = remember { Calendar.getInstance() }
    var schedYear by rememberSaveable { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var schedMonth by rememberSaveable { mutableIntStateOf(todayCal.get(Calendar.MONTH) + 1) }
    var schedDay by rememberSaveable { mutableIntStateOf(todayCal.get(Calendar.DAY_OF_MONTH)) }
    var schedStartTimeText by rememberSaveable { mutableStateOf("07:00") }
    var schedMode by rememberSaveable { mutableStateOf(settings.recordingMode) }
    var schedEndMode by rememberSaveable { mutableStateOf(ScheduleEndMode.UNLIMITED) }
    var schedDurationText by rememberSaveable { mutableStateOf("60") }
    var schedEndTimeText by rememberSaveable { mutableStateOf("08:00") }

    LaunchedEffect(activeStation?.stationUuid) {
        if (scheduleStation == null && activeStation != null) {
            scheduleStation = activeStation
        }
    }

    LaunchedEffect(Unit) {
        onRefreshSavedRecordings()
    }

    // 1. LIVE RECORDING STATUS & MANUAL CONTROLS
    Text(
        text = stringResource(R.string.rec_hub_live_heading),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )

    Card(
        colors = CardDefaults.cardColors(
            containerColor = when {
                recordingState.isRecording -> MaterialTheme.colorScheme.errorContainer
                recordingState.isPaused -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rec_live_status_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val statusLine = when {
                recordingState.isRecording -> stringResource(
                    R.string.recording_active_label,
                    recordingState.stationName,
                    IcyStreamTrackSplitter.formatDuration(recordingState.elapsedSeconds),
                    IcyStreamTrackSplitter.formatBytes(recordingState.bytesWritten),
                )
                recordingState.isPaused -> stringResource(
                    R.string.recording_paused_label,
                    recordingState.stationName,
                    IcyStreamTrackSplitter.formatDuration(recordingState.elapsedSeconds),
                    IcyStreamTrackSplitter.formatBytes(recordingState.bytesWritten),
                )
                else -> stringResource(R.string.recording_status_idle)
            }
            Text(
                text = statusLine,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.politeLiveRegion(),
            )

            if (recordingState.isSessionActive) {
                if (recordingState.currentFileName.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.recording_current_file_label, recordingState.currentFileName),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (recordingState.currentTrackTitle.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.recording_current_track_label, recordingState.currentTrackTitle),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (recordingState.qualityLabel.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.recording_quality_label, recordingState.qualityLabel),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (recordingState.mode == RecordingMode.SPLIT_BY_TRACK && recordingState.tracksSavedCount > 0) {
                    Text(
                        text = stringResource(R.string.recording_tracks_saved_label, recordingState.tracksSavedCount),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                val activeLabel = activeStation?.name ?: stringResource(R.string.player_no_station)
                Text(
                    text = stringResource(R.string.rec_timer_station_label, activeLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!recordingState.lastError.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.recording_error_announce, recordingState.lastError),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (!recordingState.isSessionActive) {
                Button(
                    onClick = { onStartRecording(customFileName) },
                    enabled = activeStation != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("rec_btn_start")
                        .accessibleFocusRing(),
                ) {
                    Icon(Icons.Rounded.FiberManualRecord, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.recording_start))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (recordingState.isRecording) {
                        OutlinedButton(
                            onClick = onPauseRecording,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("rec_btn_pause")
                                .accessibleFocusRing(),
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                            Text(stringResource(R.string.recording_pause))
                        }
                    } else {
                        Button(
                            onClick = onResumeRecording,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("rec_btn_resume")
                                .accessibleFocusRing(),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                            Text(stringResource(R.string.recording_resume))
                        }
                    }
                    Button(
                        onClick = onStopRecording,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rec_btn_stop")
                            .accessibleFocusRing(),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(stringResource(R.string.recording_stop))
                    }
                }
            }
        }
    }

    Text(
        text = stringResource(R.string.recording_unlimited_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (settings.recordingMode == RecordingMode.SINGLE_FILE) {
        OutlinedTextField(
            value = customFileName,
            onValueChange = { customFileName = it.take(60) },
            enabled = !recordingState.isSessionActive,
            label = { Text(stringResource(R.string.recording_custom_name_label)) },
            placeholder = { Text(stringResource(R.string.recording_custom_name_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rec_custom_name_input"),
        )
    }

    // Recording Mode
    Text(
        text = stringResource(R.string.recording_mode_label),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.accessibleHeading(),
    )
    Column(modifier = Modifier.selectableGroup()) {
        RecordingRadioRow(
            label = stringResource(R.string.recording_mode_single_full),
            selected = settings.recordingMode == RecordingMode.SINGLE_FILE,
            enabled = !recordingState.isSessionActive,
            selectedState = selectedState,
            notSelectedState = notSelectedState,
            testTag = "rec_mode_single",
            onSelect = { onSelectRecordingMode(RecordingMode.SINGLE_FILE) },
        )
        RecordingRadioRow(
            label = stringResource(R.string.recording_mode_split),
            selected = settings.recordingMode == RecordingMode.SPLIT_BY_TRACK,
            enabled = !recordingState.isSessionActive,
            selectedState = selectedState,
            notSelectedState = notSelectedState,
            testTag = "rec_mode_split",
            onSelect = { onSelectRecordingMode(RecordingMode.SPLIT_BY_TRACK) },
        )
    }

    // Format & Quality
    Text(
        text = stringResource(R.string.recording_format_label),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.accessibleHeading(),
    )
    Column(modifier = Modifier.selectableGroup()) {
        listOf(
            RecordingFormat.MP3 to stringResource(R.string.recording_format_mp3),
            RecordingFormat.AAC to stringResource(R.string.recording_format_aac),
            RecordingFormat.OGG to stringResource(R.string.recording_format_ogg),
            RecordingFormat.OPUS to stringResource(R.string.recording_format_opus),
            RecordingFormat.FLAC to stringResource(R.string.recording_format_flac),
            RecordingFormat.WAV to stringResource(R.string.recording_format_wav),
            RecordingFormat.AUTO to stringResource(R.string.recording_format_auto),
        ).forEach { (fmt, label) ->
            RecordingRadioRow(
                label = label,
                selected = settings.recordingFormat == fmt,
                enabled = !recordingState.isSessionActive,
                selectedState = selectedState,
                notSelectedState = notSelectedState,
                testTag = "rec_format_${fmt.name.lowercase(Locale.US)}",
                onSelect = { onSelectRecordingFormat(fmt) },
            )
        }
    }

    Text(
        text = stringResource(R.string.recording_quality_pref_label),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.accessibleHeading(),
    )
    Column(modifier = Modifier.selectableGroup()) {
        listOf(
            RecordingQuality.LOW_64 to stringResource(R.string.recording_quality_64),
            RecordingQuality.STANDARD_128 to stringResource(R.string.recording_quality_128),
            RecordingQuality.HIGH_192 to stringResource(R.string.recording_quality_192),
            RecordingQuality.ULTRA_320 to stringResource(R.string.recording_quality_320),
            RecordingQuality.ORIGINAL to stringResource(R.string.recording_quality_original),
        ).forEach { (q, label) ->
            RecordingRadioRow(
                label = label,
                selected = settings.recordingQuality == q,
                enabled = !recordingState.isSessionActive,
                selectedState = selectedState,
                notSelectedState = notSelectedState,
                testTag = "rec_quality_${q.name.lowercase(Locale.US)}",
                onSelect = { onSelectRecordingQuality(q) },
            )
        }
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
            .testTag("rec_choose_folder_btn")
            .accessibleFocusRing(),
    ) {
        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text(stringResource(R.string.recording_choose_folder))
    }

    // 2. SCHEDULED RECORDINGS
    HorizontalDivider()
    Text(
        text = stringResource(R.string.rec_schedule_section_heading),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExactAlarms) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.rec_schedule_exact_alarm_note),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.rec_schedule_exact_alarm_btn))
                }
            }
        }
    }

    if (!showScheduleEditor) {
        Button(
            onClick = {
                editingScheduleId = null
                scheduleStation = activeStation ?: favoriteStations.firstOrNull() ?: recentStations.firstOrNull()
                val cal = Calendar.getInstance()
                schedYear = cal.get(Calendar.YEAR)
                schedMonth = cal.get(Calendar.MONTH) + 1
                schedDay = cal.get(Calendar.DAY_OF_MONTH)
                schedStartTimeText = "07:00"
                schedMode = settings.recordingMode
                schedEndMode = ScheduleEndMode.UNLIMITED
                schedDurationText = "60"
                schedEndTimeText = "08:00"
                showScheduleEditor = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("rec_schedule_add_btn")
                .accessibleFocusRing(),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(stringResource(R.string.rec_schedule_new_btn))
        }
    } else {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rec_schedule_editor_card"),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (editingScheduleId != null) {
                        stringResource(R.string.rec_schedule_edit_heading)
                    } else {
                        stringResource(R.string.rec_schedule_new_btn)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.accessibleHeading(),
                )

                Text(
                    text = stringResource(
                        R.string.rec_timer_station_label,
                        scheduleStation?.name ?: stringResource(R.string.player_no_station),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(
                    onClick = { showStationPickerDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("rec_schedule_pick_station_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.rec_schedule_pick_station_btn))
                }

                // Date selection (accessible buttons + DatePickerDialog)
                val formattedDate = String.format(Locale.US, "%02d.%02d.%04d.", schedDay, schedMonth, schedYear)
                Text(
                    text = stringResource(R.string.rec_schedule_date_label, formattedDate),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val c = Calendar.getInstance()
                            schedYear = c.get(Calendar.YEAR)
                            schedMonth = c.get(Calendar.MONTH) + 1
                            schedDay = c.get(Calendar.DAY_OF_MONTH)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.rec_schedule_today))
                    }
                    OutlinedButton(
                        onClick = {
                            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
                            schedYear = c.get(Calendar.YEAR)
                            schedMonth = c.get(Calendar.MONTH) + 1
                            schedDay = c.get(Calendar.DAY_OF_MONTH)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.rec_schedule_tomorrow))
                    }
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, y, mZero, d ->
                                    schedYear = y
                                    schedMonth = mZero + 1
                                    schedDay = d
                                },
                                schedYear,
                                (schedMonth - 1).coerceIn(0, 11),
                                schedDay.coerceIn(1, 31),
                            ).show()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text(stringResource(R.string.rec_schedule_pick_date_btn))
                    }
                }

                // Start Time (accessible text field + TimePickerDialog)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = schedStartTimeText,
                        onValueChange = { schedStartTimeText = it.take(5) },
                        label = { Text(stringResource(R.string.rec_timer_start_time_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rec_schedule_start_time_input"),
                    )
                    OutlinedButton(
                        onClick = {
                            val (h, m) = parseHourMinuteSafe(schedStartTimeText, 7, 0)
                            TimePickerDialog(
                                context,
                                { _, selH, selM ->
                                    schedStartTimeText = String.format(Locale.US, "%02d:%02d", selH, selM)
                                },
                                h,
                                m,
                                true,
                            ).show()
                        },
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text(stringResource(R.string.rec_schedule_pick_time_btn))
                    }
                }

                // Mode for this schedule
                Text(
                    text = stringResource(R.string.recording_mode_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                Column(modifier = Modifier.selectableGroup()) {
                    RecordingRadioRow(
                        label = stringResource(R.string.recording_mode_single_full),
                        selected = schedMode == RecordingMode.SINGLE_FILE,
                        enabled = true,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { schedMode = RecordingMode.SINGLE_FILE },
                    )
                    RecordingRadioRow(
                        label = stringResource(R.string.recording_mode_split),
                        selected = schedMode == RecordingMode.SPLIT_BY_TRACK,
                        enabled = true,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { schedMode = RecordingMode.SPLIT_BY_TRACK },
                    )
                }

                // End / Duration choice (Optional!)
                Text(
                    text = stringResource(R.string.rec_schedule_end_mode_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                Column(modifier = Modifier.selectableGroup()) {
                    RecordingRadioRow(
                        label = stringResource(R.string.rec_schedule_end_unlimited),
                        selected = schedEndMode == ScheduleEndMode.UNLIMITED,
                        enabled = true,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        testTag = "rec_schedule_end_unlimited",
                        onSelect = { schedEndMode = ScheduleEndMode.UNLIMITED },
                    )
                    RecordingRadioRow(
                        label = stringResource(R.string.rec_schedule_end_by_duration),
                        selected = schedEndMode == ScheduleEndMode.DURATION_MINUTES,
                        enabled = true,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { schedEndMode = ScheduleEndMode.DURATION_MINUTES },
                    )
                    RecordingRadioRow(
                        label = stringResource(R.string.rec_schedule_end_by_time),
                        selected = schedEndMode == ScheduleEndMode.END_TIME,
                        enabled = true,
                        selectedState = selectedState,
                        notSelectedState = notSelectedState,
                        onSelect = { schedEndMode = ScheduleEndMode.END_TIME },
                    )
                }

                if (schedEndMode == ScheduleEndMode.DURATION_MINUTES) {
                    OutlinedTextField(
                        value = schedDurationText,
                        onValueChange = { schedDurationText = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.rec_timer_duration_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (schedEndMode == ScheduleEndMode.END_TIME) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = schedEndTimeText,
                            onValueChange = { schedEndTimeText = it.take(5) },
                            label = { Text(stringResource(R.string.rec_schedule_end_time_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                val (eh, em) = parseHourMinuteSafe(schedEndTimeText, 8, 0)
                                TimePickerDialog(
                                    context,
                                    { _, selH, selM ->
                                        schedEndTimeText = String.format(Locale.US, "%02d:%02d", selH, selM)
                                    },
                                    eh,
                                    em,
                                    true,
                                ).show()
                            },
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.rec_schedule_pick_time_btn))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            showScheduleEditor = false
                            editingScheduleId = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            val st = scheduleStation ?: return@Button
                            val (sh, sm) = parseHourMinuteSafe(schedStartTimeText, 7, 0)
                            val dur = when (schedEndMode) {
                                ScheduleEndMode.UNLIMITED -> 0
                                ScheduleEndMode.DURATION_MINUTES -> schedDurationText.toIntOrNull()?.coerceAtLeast(1) ?: 60
                                ScheduleEndMode.END_TIME -> 0
                            }
                            val (eh, em) = if (schedEndMode == ScheduleEndMode.END_TIME) {
                                parseHourMinuteSafe(schedEndTimeText, (sh + 1) % 24, sm)
                            } else {
                                -1 to -1
                            }
                            onSaveScheduledRecording(
                                editingScheduleId,
                                st,
                                schedYear,
                                schedMonth,
                                schedDay,
                                sh,
                                sm,
                                dur,
                                eh,
                                em,
                                schedMode,
                            )
                            showScheduleEditor = false
                            editingScheduleId = null
                        },
                        enabled = scheduleStation != null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rec_schedule_save_btn")
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.rec_schedule_save_btn))
                    }
                }
            }
        }
    }

    if (scheduledRecordings.isEmpty()) {
        Text(
            text = stringResource(R.string.rec_timer_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            scheduledRecordings.forEach { sched ->
                val modeLabel = if (sched.mode == RecordingMode.SPLIT_BY_TRACK) {
                    stringResource(R.string.recording_mode_split)
                } else {
                    stringResource(R.string.recording_mode_single)
                }
                val durationSummary = when {
                    sched.isUnlimitedDuration -> stringResource(R.string.rec_schedule_unlimited_badge)
                    sched.formattedEndTime.isNotBlank() -> stringResource(
                        R.string.rec_schedule_until_summary,
                        sched.formattedEndTime,
                        sched.durationMinutes,
                    )
                    else -> stringResource(R.string.rec_schedule_duration_summary, sched.durationMinutes)
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = sched.stationName,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(
                                R.string.rec_schedule_item_time,
                                sched.formattedStartDate,
                                sched.formattedStartTime,
                                durationSummary,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = modeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    editingScheduleId = sched.id
                                    scheduleStation = RadioStation(
                                        stationUuid = sched.stationUuid,
                                        name = sched.stationName,
                                        streamUrl = sched.streamUrl,
                                        resolvedUrl = sched.streamUrl,
                                    )
                                    val c = Calendar.getInstance().apply {
                                        if (sched.triggerAtMillis > 0L) timeInMillis = sched.triggerAtMillis
                                    }
                                    schedYear = if (sched.year > 0) sched.year else c.get(Calendar.YEAR)
                                    schedMonth = if (sched.month in 1..12) sched.month else c.get(Calendar.MONTH) + 1
                                    schedDay = if (sched.dayOfMonth in 1..31) sched.dayOfMonth else c.get(Calendar.DAY_OF_MONTH)
                                    schedStartTimeText = sched.formattedStartTime
                                    schedMode = sched.mode
                                    schedEndMode = when {
                                        sched.isUnlimitedDuration -> ScheduleEndMode.UNLIMITED
                                        sched.formattedEndTime.isNotBlank() -> ScheduleEndMode.END_TIME
                                        else -> ScheduleEndMode.DURATION_MINUTES
                                    }
                                    if (sched.durationMinutes > 0) schedDurationText = sched.durationMinutes.toString()
                                    if (sched.formattedEndTime.isNotBlank()) schedEndTimeText = sched.formattedEndTime
                                    showScheduleEditor = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text(stringResource(R.string.rec_schedule_edit_btn))
                            }
                            OutlinedButton(
                                onClick = { onCancelScheduledRecording(sched.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text(stringResource(R.string.rec_schedule_cancel_item_btn))
                            }
                        }
                    }
                }
            }
        }
    }

    // SAF Save-As launcher for "My Recordings" -> Options -> Save
    val exportScope = rememberCoroutineScope()
    var pendingSaveItem by remember { mutableStateOf<SavedRecordingItem?>(null) }
    val saveSuccessTemplate = stringResource(R.string.rec_item_save_success)
    val saveErrorTemplate = stringResource(R.string.rec_item_save_error)
    val shareTitle = stringResource(R.string.rec_item_share)
    val ringtoneSuccessMsg = stringResource(R.string.rec_item_ringtone_success)
    val ringtonePermissionMsg = stringResource(R.string.rec_item_ringtone_permission_needed)
    val ringtoneFailedMsg = stringResource(R.string.rec_item_ringtone_failed)
    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/*"),
    ) { destUri ->
        val item = pendingSaveItem
        pendingSaveItem = null
        if (destUri != null && item != null) {
            exportScope.launch {
                val res = withContext(Dispatchers.IO) {
                    RecordingExportHelper.copyRecordingToSafUri(context, item, destUri)
                }
                val msg = if (res.isSuccess) saveSuccessTemplate else saveErrorTemplate
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 3. INDEPENDENT RECORDING PLAYER (PLAY / PAUSE / REWIND / FORWARD / SEEKBAR)
    HorizontalDivider()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.rec_saved_list_heading, savedRecordings.size),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .weight(1f)
                .accessibleHeading(),
        )
        IconButton(
            onClick = onRefreshSavedRecordings,
            modifier = Modifier
                .size(48.dp)
                .testTag("rec_list_refresh_btn")
                .accessibleFocusRing(),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.rec_list_refresh_desc),
            )
        }
    }

    recordingPlaybackState.activeRecording?.let { playingItem ->
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rec_player_card"),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.rec_player_heading),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.accessibleHeading(),
                )
                Text(
                    text = playingItem.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val timeDisplay = "${recordingPlaybackState.positionFormatted} / ${recordingPlaybackState.durationFormatted}"
                val seekDesc = stringResource(
                    R.string.rec_player_seek_desc,
                    recordingPlaybackState.positionFormatted,
                    recordingPlaybackState.durationFormatted,
                )
                Text(
                    text = timeDisplay,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = if (recordingPlaybackState.durationMs > 0L) {
                        recordingPlaybackState.positionMs.toFloat().coerceIn(0f, recordingPlaybackState.durationMs.toFloat())
                    } else 0f,
                    onValueChange = { pos -> onSeekSavedRecordingTo(pos.toLong()) },
                    valueRange = 0f..(recordingPlaybackState.durationMs.coerceAtLeast(1L).toFloat()),
                    enabled = recordingPlaybackState.durationMs > 0L,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rec_player_seek_slider")
                        .semantics { contentDescription = seekDesc },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { onSeekSavedRecordingBy(-RecordingPlaybackController.DEFAULT_SEEK_STEP_MS) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("rec_player_rewind_btn")
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = stringResource(R.string.rec_player_rewind_desc),
                        )
                    }
                    Button(
                        onClick = onToggleSavedRecordingPlayPause,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rec_player_play_pause_btn")
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = if (recordingPlaybackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                        Text(
                            if (recordingPlaybackState.isPlaying) {
                                stringResource(R.string.rec_player_pause)
                            } else {
                                stringResource(R.string.action_play)
                            }
                        )
                    }
                    IconButton(
                        onClick = { onSeekSavedRecordingBy(+RecordingPlaybackController.DEFAULT_SEEK_STEP_MS) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("rec_player_forward_btn")
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = stringResource(R.string.rec_player_forward_desc),
                        )
                    }
                    IconButton(
                        onClick = onStopSavedRecordingPlayback,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("rec_player_stop_btn")
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.rec_player_stop_desc),
                        )
                    }
                }
                if (!recordingPlaybackState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = recordingPlaybackState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    // 4. SAVED RECORDINGS LIST
    if (isLoadingSavedRecordings) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }
    } else if (savedRecordings.isEmpty()) {
        Text(
            text = stringResource(R.string.rec_saved_list_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            savedRecordings.forEach { item ->
                val isCurrentlyLoaded = recordingPlaybackState.activeRecording?.id == item.id
                val isActiveWriting = recordingState.isSessionActive &&
                    recordingState.currentFileName.equals(item.displayName, ignoreCase = true)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCurrentlyLoaded) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        val metaLine = buildString {
                            append(item.format)
                            append(" • ")
                            append(item.sizeDisplay)
                            if (item.createdDisplay.isNotBlank()) {
                                append(" • ")
                                append(item.createdDisplay)
                            }
                        }
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        var optionsExpanded by remember(item.id) { mutableStateOf(false) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { onPlaySavedRecording(item) },
                                enabled = !isActiveWriting,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text(stringResource(R.string.rec_item_play))
                            }
                            Box {
                                OutlinedButton(
                                    onClick = { optionsExpanded = true },
                                    enabled = !isActiveWriting,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .accessibleFocusRing(),
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                    Text(stringResource(R.string.rec_item_options))
                                }
                                DropdownMenu(
                                    expanded = optionsExpanded,
                                    onDismissRequest = { optionsExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rec_item_play)) },
                                        onClick = {
                                            optionsExpanded = false
                                            onPlaySavedRecording(item)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rec_item_rename)) },
                                        onClick = {
                                            optionsExpanded = false
                                            renameTarget = item
                                            renameInput = item.displayName.substringBeforeLast('.')
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rec_item_save_as)) },
                                        onClick = {
                                            optionsExpanded = false
                                            pendingSaveItem = item
                                            saveDocumentLauncher.launch(item.displayName)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rec_item_share)) },
                                        onClick = {
                                            optionsExpanded = false
                                            val shareRes = RecordingExportHelper.createShareChooserIntent(context, item, shareTitle)
                                            shareRes.onSuccess { intent ->
                                                runCatching { context.startActivity(intent) }
                                            }.onFailure {
                                                Toast.makeText(context, saveErrorTemplate, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rec_item_set_ringtone)) },
                                        onClick = {
                                            optionsExpanded = false
                                            exportScope.launch {
                                                val result = withContext(Dispatchers.IO) {
                                                    RecordingExportHelper.setAsRingtone(context, item)
                                                }
                                                when (result) {
                                                    RingtoneSetResult.Success ->
                                                        Toast.makeText(context, ringtoneSuccessMsg, Toast.LENGTH_SHORT).show()
                                                    RingtoneSetResult.NeedsWriteSettingsPermission -> {
                                                        Toast.makeText(context, ringtonePermissionMsg, Toast.LENGTH_LONG).show()
                                                        runCatching { context.startActivity(RecordingExportHelper.createWriteSettingsIntent(context)) }
                                                    }
                                                    is RingtoneSetResult.UnsupportedOrFailed ->
                                                        Toast.makeText(context, "$ringtoneFailedMsg (${result.message})", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rec_item_delete), color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            optionsExpanded = false
                                            deleteTarget = item
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Rename dialog
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.rec_rename_dialog_title),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it.take(80) },
                    label = { Text(stringResource(R.string.rec_rename_dialog_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = renameInput.trim()
                        if (clean.isNotEmpty()) {
                            onRenameSavedRecording(target, clean)
                        }
                        renameTarget = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { renameTarget = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Delete confirmation dialog
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.rec_delete_dialog_title),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = {
                Text(stringResource(R.string.rec_delete_dialog_body, target.displayName))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSavedRecording(target)
                        deleteTarget = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteTarget = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Station picker dialog for scheduler (Active, Favorites, Recent, or live catalog search)
    if (showStationPickerDialog) {
        var searchQuery by remember { mutableStateOf("") }
        var searchHits by remember { mutableStateOf<List<RadioStation>>(emptyList()) }

        val quickChoices = remember(activeStation, favoriteStations, recentStations) {
            val map = LinkedHashMap<String, RadioStation>()
            activeStation?.let { map[it.stationUuid] = it }
            favoriteStations.take(30).forEach { map.putIfAbsent(it.stationUuid, it) }
            recentStations.take(20).forEach { map.putIfAbsent(it.stationUuid, it) }
            map.values.toList()
        }
        val visibleStations = if (searchQuery.isNotBlank()) searchHits else quickChoices

        AlertDialog(
            onDismissRequest = { showStationPickerDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.rec_schedule_pick_station_btn),
                    modifier = Modifier.accessibleHeading(),
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { q ->
                            searchQuery = q
                            onSearchStationsForScheduler(q) { hits -> searchHits = hits }
                        },
                        label = { Text(stringResource(R.string.rec_schedule_search_station_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (visibleStations.isEmpty()) {
                        Text(
                            text = stringResource(R.string.rec_schedule_no_stations_found),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        visibleStations.take(25).forEach { st ->
                            OutlinedButton(
                                onClick = {
                                    scheduleStation = st
                                    showStationPickerDialog = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Text(
                                    text = if (st.country.isNotBlank()) "${st.name} (${st.country})" else st.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showStationPickerDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun RecordingRadioRow(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    selectedState: String,
    notSelectedState: String,
    testTag: String? = null,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .accessibleFocusRing()
            .selectable(
                selected = selected,
                enabled = enabled,
                onClick = onSelect,
                role = Role.RadioButton,
            )
            .semantics(mergeDescendants = true) {
                stateDescription = if (selected) selectedState else notSelectedState
            }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

private fun parseHourMinuteSafe(raw: String, fallbackHour: Int, fallbackMinute: Int): Pair<Int, Int> {
    val parts = raw.trim().split(":")
    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: fallbackHour
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: fallbackMinute
    return h to m
}
