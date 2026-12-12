// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dareworldradio.android.recording.RecordingTimerManager

/**
 * Reschedules any active Radio Alarm and Scheduled Recording Timer after device reboot.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching { RadioAlarmManager(context.applicationContext).rescheduleIfActive() }
            runCatching { RecordingTimerManager(context.applicationContext).rescheduleIfActive() }
        }
    }
}
