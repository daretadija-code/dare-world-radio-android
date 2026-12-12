// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dareworldradio.android.recording.RecordingTimerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class RadioAlarmConfig(
    val enabled: Boolean = false,
    val hour: Int = 7,
    val minute: Int = 0,
    val repeatDaily: Boolean = false,
    val stationUuid: String = "",
    val stationName: String = "",
    val streamUrl: String = "",
    val volumePercent: Int = 70,
    val gradualVolume: Boolean = true,
    val triggerAtMillis: Long = 0L,
) {
    val formattedTime: String
        get() = String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
}

class RadioAlarmManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<RadioAlarmConfig> = _config.asStateFlow()

    fun setAlarm(
        hour: Int,
        minute: Int,
        repeatDaily: Boolean,
        stationUuid: String,
        stationName: String,
        streamUrl: String,
        volumePercent: Int,
        gradualVolume: Boolean,
    ): RadioAlarmConfig {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val vol = volumePercent.coerceIn(10, 100)
        val triggerMs = RecordingTimerManager.computeNextTriggerMillis(h, m)

        val cfg = RadioAlarmConfig(
            enabled = true,
            hour = h,
            minute = m,
            repeatDaily = repeatDaily,
            stationUuid = stationUuid,
            stationName = stationName,
            streamUrl = streamUrl,
            volumePercent = vol,
            gradualVolume = gradualVolume,
            triggerAtMillis = triggerMs,
        )
        saveConfig(cfg)
        scheduleTrigger(cfg.triggerAtMillis)
        _config.value = cfg
        return cfg
    }

    fun scheduleSnooze(minutes: Int = 10) {
        val cfg = loadConfig()
        val snoozeMs = System.currentTimeMillis() + minutes.coerceIn(1, 60) * 60_000L
        val updated = cfg.copy(enabled = true, triggerAtMillis = snoozeMs)
        saveConfig(updated)
        scheduleTrigger(snoozeMs)
        _config.value = updated
    }

    fun cancelAlarm() {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        am?.cancel(buildAlarmPendingIntent())
        val disabled = _config.value.copy(enabled = false, triggerAtMillis = 0L)
        saveConfig(disabled)
        _config.value = disabled
        RadioAlarmService.dismiss(context)
    }

    fun onAlarmFired() {
        val cfg = loadConfig()
        if (!cfg.enabled) return
        if (cfg.repeatDaily) {
            val nextMs = RecordingTimerManager.computeNextTriggerMillis(
                cfg.hour,
                cfg.minute,
                nowMillis = System.currentTimeMillis() + 61_000L,
            )
            val next = cfg.copy(triggerAtMillis = nextMs)
            saveConfig(next)
            scheduleTrigger(nextMs)
            _config.value = next
        } else {
            val done = cfg.copy(enabled = false, triggerAtMillis = 0L)
            saveConfig(done)
            _config.value = done
        }
    }

    fun rescheduleIfActive() {
        val cfg = loadConfig()
        if (!cfg.enabled) return
        val triggerMs = if (cfg.triggerAtMillis > System.currentTimeMillis()) {
            cfg.triggerAtMillis
        } else {
            RecordingTimerManager.computeNextTriggerMillis(cfg.hour, cfg.minute)
        }
        val updated = cfg.copy(triggerAtMillis = triggerMs)
        saveConfig(updated)
        scheduleTrigger(triggerMs)
        _config.value = updated
    }

    private fun scheduleTrigger(triggerAtMillis: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildAlarmPendingIntent()
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun buildAlarmPendingIntent(): PendingIntent {
        val intent = Intent(context, RadioAlarmReceiver::class.java).apply {
            action = RadioAlarmReceiver.ACTION_TRIGGER_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun loadConfig(): RadioAlarmConfig = RadioAlarmConfig(
        enabled = prefs.getBoolean("enabled", false),
        hour = prefs.getInt("hour", 7),
        minute = prefs.getInt("minute", 0),
        repeatDaily = prefs.getBoolean("repeat_daily", false),
        stationUuid = prefs.getString("station_uuid", "").orEmpty(),
        stationName = prefs.getString("station_name", "").orEmpty(),
        streamUrl = prefs.getString("stream_url", "").orEmpty(),
        volumePercent = prefs.getInt("volume_percent", 70),
        gradualVolume = prefs.getBoolean("gradual_volume", true),
        triggerAtMillis = prefs.getLong("trigger_ms", 0L),
    )

    private fun saveConfig(cfg: RadioAlarmConfig) {
        prefs.edit()
            .putBoolean("enabled", cfg.enabled)
            .putInt("hour", cfg.hour)
            .putInt("minute", cfg.minute)
            .putBoolean("repeat_daily", cfg.repeatDaily)
            .putString("station_uuid", cfg.stationUuid)
            .putString("station_name", cfg.stationName)
            .putString("stream_url", cfg.streamUrl)
            .putInt("volume_percent", cfg.volumePercent)
            .putBoolean("gradual_volume", cfg.gradualVolume)
            .putLong("trigger_ms", cfg.triggerAtMillis)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "dwr_radio_alarm"
        private const val REQUEST_CODE = 5201
    }
}
