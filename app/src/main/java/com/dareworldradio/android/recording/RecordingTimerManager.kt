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
import com.dareworldradio.android.MainActivity
import com.dareworldradio.android.domain.model.RecordingFormat
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.RecordingQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.UUID

data class ScheduledRecordingConfig(
    val id: String = "",
    val enabled: Boolean = false,
    val stationUuid: String = "",
    val stationName: String = "",
    val streamUrl: String = "",
    val year: Int = 0,
    val month: Int = 0,
    val dayOfMonth: Int = 0,
    val startHour: Int = 7,
    val startMinute: Int = 0,
    val durationMinutes: Int = 0, // 0 = unlimited (no preset end time)
    val endHour: Int = -1,
    val endMinute: Int = -1,
    val mode: RecordingMode = RecordingMode.SINGLE_FILE,
    val format: RecordingFormat = RecordingFormat.AUTO,
    val quality: RecordingQuality = RecordingQuality.ORIGINAL,
    val folderUri: String = "",
    val triggerAtMillis: Long = 0L,
) {
    val formattedStartTime: String
        get() = String.format(Locale.US, "%02d:%02d", startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))

    val formattedStartDate: String
        get() = if (year > 0 && month in 1..12 && dayOfMonth in 1..31) {
            String.format(Locale.US, "%02d.%02d.%04d.", dayOfMonth, month, year)
        } else if (triggerAtMillis > 0L) {
            val cal = Calendar.getInstance().apply { timeInMillis = triggerAtMillis }
            String.format(
                Locale.US,
                "%02d.%02d.%04d.",
                cal.get(Calendar.DAY_OF_MONTH),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.YEAR),
            )
        } else {
            ""
        }

    val formattedEndTime: String
        get() = if (endHour in 0..23 && endMinute in 0..59) {
            String.format(Locale.US, "%02d:%02d", endHour, endMinute)
        } else ""

    val isUnlimitedDuration: Boolean
        get() = durationMinutes <= 0
}

/**
 * Schedules one or many automatic future radio recordings via Android [AlarmManager].
 *
 * Reliability features for locked screen & background execution:
 * - Uses `setAlarmClock` (highest wake-from-Doze priority on Android 8–15) when exact alarms are permitted,
 *   safely falling back to `setAndAllowWhileIdle` if exact alarm permission is not yet granted.
 * - Supports full date + time (e.g., 07:00), station choice, recording mode, format, quality,
 *   optional end time / duration, OR unlimited recording (`durationMinutes = 0`).
 * - Supports listing, editing, and cancelling individual scheduled recordings.
 * - Automatically reschedules all upcoming schedules after device reboot or app update.
 */
class RecordingTimerManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _schedules = MutableStateFlow(loadSchedules())
    val schedules: StateFlow<List<ScheduledRecordingConfig>> = _schedules.asStateFlow()

    private val _config = MutableStateFlow(pickPrimarySchedule(_schedules.value))
    val config: StateFlow<ScheduledRecordingConfig> = _config.asStateFlow()

    fun canScheduleExactAlarms(): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    /**
     * Backward-compatible convenience entry point (schedules a recording at next HH:MM).
     */
    fun scheduleRecording(
        stationUuid: String,
        stationName: String,
        streamUrl: String,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        mode: RecordingMode,
        folderUri: String,
        format: RecordingFormat = RecordingFormat.AUTO,
        quality: RecordingQuality = RecordingQuality.ORIGINAL,
    ): ScheduledRecordingConfig = addOrUpdateSchedule(
        id = null,
        stationUuid = stationUuid,
        stationName = stationName,
        streamUrl = streamUrl,
        year = 0,
        month = 0,
        dayOfMonth = 0,
        startHour = startHour,
        startMinute = startMinute,
        durationMinutes = durationMinutes.coerceAtLeast(0),
        endHour = -1,
        endMinute = -1,
        mode = mode,
        format = format,
        quality = quality,
        folderUri = folderUri,
    )

    fun addOrUpdateSchedule(
        id: String?,
        stationUuid: String,
        stationName: String,
        streamUrl: String,
        year: Int = 0,
        month: Int = 0,
        dayOfMonth: Int = 0,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int = 0, // 0 = no end time / unlimited
        endHour: Int = -1,
        endMinute: Int = -1,
        mode: RecordingMode = RecordingMode.SINGLE_FILE,
        format: RecordingFormat = RecordingFormat.AUTO,
        quality: RecordingQuality = RecordingQuality.ORIGINAL,
        folderUri: String = "",
        nowMillis: Long = System.currentTimeMillis(),
    ): ScheduledRecordingConfig {
        val h = startHour.coerceIn(0, 23)
        val m = startMinute.coerceIn(0, 59)
        val effectiveDuration = when {
            durationMinutes > 0 -> durationMinutes
            endHour in 0..23 && endMinute in 0..59 -> computeDurationMinutesBetween(h, m, endHour, endMinute)
            else -> 0 // unlimited
        }
        val triggerMs = if (year > 0 && month in 1..12 && dayOfMonth in 1..31) {
            computeTriggerMillisForDateTime(year, month, dayOfMonth, h, m, nowMillis)
        } else {
            computeNextTriggerMillis(h, m, nowMillis)
        }
        val cal = Calendar.getInstance().apply { timeInMillis = triggerMs }
        val scheduleId = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()

        val cfg = ScheduledRecordingConfig(
            id = scheduleId,
            enabled = true,
            stationUuid = stationUuid,
            stationName = stationName,
            streamUrl = streamUrl,
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            startHour = h,
            startMinute = m,
            durationMinutes = effectiveDuration,
            endHour = if (endHour in 0..23) endHour else -1,
            endMinute = if (endMinute in 0..59) endMinute else -1,
            mode = mode,
            format = format,
            quality = quality,
            folderUri = folderUri,
            triggerAtMillis = triggerMs,
        )

        val current = loadSchedules().toMutableList()
        current.removeAll { it.id == scheduleId }
        current.add(cfg)
        val sorted = current.sortedBy { it.triggerAtMillis }
        saveSchedules(sorted)
        scheduleAlarm(cfg)
        publishState(sorted)
        return cfg
    }

    fun cancelSchedule(scheduleId: String) {
        val current = loadSchedules().toMutableList()
        val removed = current.firstOrNull { it.id == scheduleId }
        current.removeAll { it.id == scheduleId }
        cancelAlarmForId(scheduleId)
        if (removed != null && current.isEmpty()) {
            cancelLegacyAlarm()
        }
        saveSchedules(current)
        publishState(current)
    }

    fun cancelScheduledRecording() {
        val current = loadSchedules()
        current.forEach { cancelAlarmForId(it.id) }
        cancelLegacyAlarm()
        saveSchedules(emptyList())
        publishState(emptyList())
    }

    fun getScheduleById(scheduleId: String): ScheduledRecordingConfig? =
        loadSchedules().firstOrNull { it.id == scheduleId }

    fun markTriggeredAndRemove(scheduleId: String?) {
        val current = loadSchedules().toMutableList()
        if (scheduleId.isNullOrBlank()) {
            val primary = pickPrimarySchedule(current)
            if (primary.id.isNotBlank()) {
                current.removeAll { it.id == primary.id }
            }
        } else {
            current.removeAll { it.id == scheduleId }
        }
        saveSchedules(current)
        publishState(current)
    }

    fun markTriggeredAndClear() {
        markTriggeredAndRemove(null)
    }

    fun rescheduleIfActive() {
        val now = System.currentTimeMillis()
        val current = loadSchedules()
        val updated = mutableListOf<ScheduledRecordingConfig>()
        for (cfg in current) {
            if (!cfg.enabled || cfg.streamUrl.isBlank()) continue
            val nextMs = if (cfg.triggerAtMillis > now) {
                cfg.triggerAtMillis
            } else {
                // Skip schedules that already passed more than 5 minutes ago
                if (now - cfg.triggerAtMillis > 5 * 60_000L) continue
                now + 3_000L
            }
            val refreshed = cfg.copy(triggerAtMillis = nextMs)
            scheduleAlarm(refreshed)
            updated.add(refreshed)
        }
        val sorted = updated.sortedBy { it.triggerAtMillis }
        saveSchedules(sorted)
        publishState(sorted)
    }

    private fun publishState(list: List<ScheduledRecordingConfig>) {
        _schedules.value = list
        _config.value = pickPrimarySchedule(list)
    }

    private fun pickPrimarySchedule(list: List<ScheduledRecordingConfig>): ScheduledRecordingConfig =
        list.filter { it.enabled }.minByOrNull { it.triggerAtMillis } ?: ScheduledRecordingConfig()

    private fun scheduleAlarm(cfg: ScheduledRecordingConfig) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildTriggerPendingIntent(cfg.id)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCodeForId(cfg.id) + 10_000,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            // setAlarmClock wakes reliably from Doze even with screen locked & app closed
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(cfg.triggerAtMillis, showIntent), pi)
            }.onFailure {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cfg.triggerAtMillis, pi)
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cfg.triggerAtMillis, pi)
        }
    }

    private fun cancelAlarmForId(scheduleId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(buildTriggerPendingIntent(scheduleId))
    }

    private fun cancelLegacyAlarm() {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ScheduledRecordingReceiver::class.java).apply {
            action = ScheduledRecordingReceiver.ACTION_TRIGGER_RECORDING
        }
        val pi = PendingIntent.getBroadcast(
            context,
            LEGACY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.cancel(pi)
    }

    private fun buildTriggerPendingIntent(scheduleId: String): PendingIntent {
        val intent = Intent(context, ScheduledRecordingReceiver::class.java).apply {
            action = ScheduledRecordingReceiver.ACTION_TRIGGER_RECORDING
            putExtra(ScheduledRecordingReceiver.EXTRA_SCHEDULE_ID, scheduleId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeForId(scheduleId),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun requestCodeForId(scheduleId: String): Int =
        BASE_REQUEST_CODE + ((scheduleId.hashCode() and 0x7FFFFFFF) % 4000)

    private fun loadSchedules(): List<ScheduledRecordingConfig> {
        val rawJson = prefs.getString(KEY_SCHEDULES_JSON, null)
        if (!rawJson.isNullOrBlank()) {
            return decodeSchedulesJson(rawJson)
        }
        // Migrate legacy single-schedule preferences seamlessly
        val legacyEnabled = prefs.getBoolean("enabled", false)
        val legacyUrl = prefs.getString("stream_url", "").orEmpty()
        if (legacyEnabled && legacyUrl.isNotBlank()) {
            val migrated = ScheduledRecordingConfig(
                id = "legacy-default",
                enabled = true,
                stationUuid = prefs.getString("station_uuid", "").orEmpty(),
                stationName = prefs.getString("station_name", "").orEmpty(),
                streamUrl = legacyUrl,
                startHour = prefs.getInt("start_hour", 21),
                startMinute = prefs.getInt("start_minute", 0),
                durationMinutes = prefs.getInt("duration_minutes", 60),
                mode = RecordingMode.fromName(prefs.getString("mode", null)),
                folderUri = prefs.getString("folder_uri", "").orEmpty(),
                triggerAtMillis = prefs.getLong("trigger_ms", 0L),
            )
            saveSchedules(listOf(migrated))
            return listOf(migrated)
        }
        return emptyList()
    }

    private fun saveSchedules(list: List<ScheduledRecordingConfig>) {
        prefs.edit()
            .putString(KEY_SCHEDULES_JSON, encodeSchedulesJson(list))
            .putBoolean("enabled", list.any { it.enabled })
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "dwr_recording_timer"
        private const val KEY_SCHEDULES_JSON = "schedules_json_v2"
        private const val LEGACY_REQUEST_CODE = 5101
        private const val BASE_REQUEST_CODE = 5200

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

        fun computeTriggerMillisForDateTime(
            year: Int,
            month: Int,
            dayOfMonth: Int,
            hour: Int,
            minute: Int,
            nowMillis: Long = System.currentTimeMillis(),
        ): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
                set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, 31))
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            // If chosen date+time is already in the past, advance to tomorrow at that time
            if (cal.timeInMillis <= nowMillis) {
                return computeNextTriggerMillis(hour, minute, nowMillis)
            }
            return cal.timeInMillis
        }

        /**
         * Computes minutes between start time and end time, rolling across midnight cleanly.
         * Example: 07:00 -> 08:30 = 90 min; 23:30 -> 00:30 = 60 min.
         */
        fun computeDurationMinutesBetween(
            startHour: Int,
            startMinute: Int,
            endHour: Int,
            endMinute: Int,
        ): Int {
            val startTotal = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
            val endTotal = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
            val diff = if (endTotal > startTotal) {
                endTotal - startTotal
            } else {
                (24 * 60 - startTotal) + endTotal
            }
            return diff.coerceAtLeast(1)
        }

        fun encodeSchedulesJson(list: List<ScheduledRecordingConfig>): String {
            val arr = JSONArray()
            for (cfg in list) {
                arr.put(
                    JSONObject().apply {
                        put("id", cfg.id)
                        put("enabled", cfg.enabled)
                        put("station_uuid", cfg.stationUuid)
                        put("station_name", cfg.stationName)
                        put("stream_url", cfg.streamUrl)
                        put("year", cfg.year)
                        put("month", cfg.month)
                        put("day", cfg.dayOfMonth)
                        put("start_hour", cfg.startHour)
                        put("start_minute", cfg.startMinute)
                        put("duration_minutes", cfg.durationMinutes)
                        put("end_hour", cfg.endHour)
                        put("end_minute", cfg.endMinute)
                        put("mode", cfg.mode.name)
                        put("format", cfg.format.name)
                        put("quality", cfg.quality.name)
                        put("folder_uri", cfg.folderUri)
                        put("trigger_ms", cfg.triggerAtMillis)
                    }
                )
            }
            return arr.toString()
        }

        fun decodeSchedulesJson(raw: String): List<ScheduledRecordingConfig> = runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<ScheduledRecordingConfig>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("stream_url", "").trim()
                if (url.isEmpty()) continue
                list.add(
                    ScheduledRecordingConfig(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        enabled = obj.optBoolean("enabled", true),
                        stationUuid = obj.optString("station_uuid", ""),
                        stationName = obj.optString("station_name", ""),
                        streamUrl = url,
                        year = obj.optInt("year", 0),
                        month = obj.optInt("month", 0),
                        dayOfMonth = obj.optInt("day", 0),
                        startHour = obj.optInt("start_hour", 7),
                        startMinute = obj.optInt("start_minute", 0),
                        durationMinutes = obj.optInt("duration_minutes", 0).coerceAtLeast(0),
                        endHour = obj.optInt("end_hour", -1),
                        endMinute = obj.optInt("end_minute", -1),
                        mode = RecordingMode.fromName(obj.optString("mode", null)),
                        format = RecordingFormat.fromName(obj.optString("format", null)),
                        quality = RecordingQuality.fromName(obj.optString("quality", null)),
                        folderUri = obj.optString("folder_uri", ""),
                        triggerAtMillis = obj.optLong("trigger_ms", 0L),
                    )
                )
            }
            list.sortedBy { it.triggerAtMillis }
        }.getOrDefault(emptyList())
    }
}
