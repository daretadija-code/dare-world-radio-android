// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dareworldradio.android.domain.model.RecordingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale

data class ScheduledRecordingConfig(
    val enabled: Boolean = false,
    val stationUuid: String = "",
    val stationName: String = "",
    val streamUrl: String = "",
    val startHour: Int = 21,
    val startMinute: Int = 0,
    val durationMinutes: Int = 60,
    val mode: RecordingMode = RecordingMode.SINGLE_FILE,
    val folderUri: String = "",
    val triggerAtMillis: Long = 0L,
) {
    val formattedStartTime: String
        get() = String.format(Locale.US, "%02d:%02d", startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))
}

/**
 * Schedules automatic future radio recordings via Android [AlarmManager].
 * Respects Android 12+ exact alarm permissions by safely falling back to inexact
 * allow-while-idle scheduling if exact alarm access is not granted.
 */
class RecordingTimerManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<ScheduledRecordingConfig> = _config.asStateFlow()

    fun scheduleRecording(
        stationUuid: String,
        stationName: String,
        streamUrl: String,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        mode: RecordingMode,
        folderUri: String,
    ): ScheduledRecordingConfig {
        val h = startHour.coerceIn(0, 23)
        val m = startMinute.coerceIn(0, 59)
        val dur = durationMinutes.coerceIn(5, 360)
        val triggerMs = computeNextTriggerMillis(h, m)

        val cfg = ScheduledRecordingConfig(
            enabled = true,
            stationUuid = stationUuid,
            stationName = stationName,
            streamUrl = streamUrl,
            startHour = h,
            startMinute = m,
            durationMinutes = dur,
            mode = mode,
            folderUri = folderUri,
            triggerAtMillis = triggerMs,
        )
        saveConfig(cfg)
        scheduleAlarm(cfg)
        _config.value = cfg
        return cfg
    }

    fun cancelScheduledRecording() {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        am?.cancel(buildTriggerPendingIntent())
        val cleared = _config.value.copy(enabled = false, triggerAtMillis = 0L)
        saveConfig(cleared)
        _config.value = cleared
    }

    fun rescheduleIfActive() {
        val cfg = loadConfig()
        if (!cfg.enabled || cfg.streamUrl.isBlank()) return
        val nextMs = if (cfg.triggerAtMillis > System.currentTimeMillis()) {
            cfg.triggerAtMillis
        } else {
            computeNextTriggerMillis(cfg.startHour, cfg.startMinute)
        }
        val updated = cfg.copy(triggerAtMillis = nextMs)
        saveConfig(updated)
        scheduleAlarm(updated)
        _config.value = updated
    }

    fun markTriggeredAndClear() {
        val cleared = _config.value.copy(enabled = false, triggerAtMillis = 0L)
        saveConfig(cleared)
        _config.value = cleared
    }

    private fun scheduleAlarm(cfg: ScheduledRecordingConfig) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildTriggerPendingIntent()
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cfg.triggerAtMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cfg.triggerAtMillis, pi)
        }
    }

    private fun buildTriggerPendingIntent(): PendingIntent {
        val intent = Intent(context, ScheduledRecordingReceiver::class.java).apply {
            action = ScheduledRecordingReceiver.ACTION_TRIGGER_RECORDING
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun loadConfig(): ScheduledRecordingConfig = ScheduledRecordingConfig(
        enabled = prefs.getBoolean("enabled", false),
        stationUuid = prefs.getString("station_uuid", "").orEmpty(),
        stationName = prefs.getString("station_name", "").orEmpty(),
        streamUrl = prefs.getString("stream_url", "").orEmpty(),
        startHour = prefs.getInt("start_hour", 21),
        startMinute = prefs.getInt("start_minute", 0),
        durationMinutes = prefs.getInt("duration_minutes", 60),
        mode = RecordingMode.fromName(prefs.getString("mode", null)),
        folderUri = prefs.getString("folder_uri", "").orEmpty(),
        triggerAtMillis = prefs.getLong("trigger_ms", 0L),
    )

    private fun saveConfig(cfg: ScheduledRecordingConfig) {
        prefs.edit()
            .putBoolean("enabled", cfg.enabled)
            .putString("station_uuid", cfg.stationUuid)
            .putString("station_name", cfg.stationName)
            .putString("stream_url", cfg.streamUrl)
            .putInt("start_hour", cfg.startHour)
            .putInt("start_minute", cfg.startMinute)
            .putInt("duration_minutes", cfg.durationMinutes)
            .putString("mode", cfg.mode.name)
            .putString("folder_uri", cfg.folderUri)
            .putLong("trigger_ms", cfg.triggerAtMillis)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "dwr_recording_timer"
        private const val REQUEST_CODE = 5101

        fun computeNextTriggerMillis(hour: Int, minute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= nowMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }
    }
}
