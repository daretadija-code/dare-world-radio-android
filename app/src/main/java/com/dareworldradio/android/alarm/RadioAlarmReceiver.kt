// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RadioAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TRIGGER_ALARM) return
        val manager = RadioAlarmManager(context.applicationContext)
        val cfg = manager.config.value
        if (!cfg.enabled) return

        manager.onAlarmFired()
        RadioAlarmService.startRinging(
            context = context.applicationContext,
            stationName = cfg.stationName,
            streamUrl = cfg.streamUrl,
            volumePercent = cfg.volumePercent,
            gradualVolume = cfg.gradualVolume,
        )
    }

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.dareworldradio.android.alarm.TRIGGER"
    }
}
