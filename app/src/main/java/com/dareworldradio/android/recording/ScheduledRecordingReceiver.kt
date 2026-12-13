// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

class ScheduledRecordingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TRIGGER_RECORDING) return
        val appContext = context.applicationContext
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DareWorldRadio:ScheduledRecordingHandoff")?.apply {
                setReferenceCounted(false)
                acquire(10_000L)
            }
        }.getOrNull()

        try {
            val manager = RecordingTimerManager(appContext)
            val scheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID)
            val cfg = if (!scheduleId.isNullOrBlank()) {
                manager.getScheduleById(scheduleId)
            } else {
                manager.config.value
            } ?: return
            if (!cfg.enabled || cfg.streamUrl.isBlank()) return

            manager.markTriggeredAndRemove(cfg.id)
            RadioRecorderService.startRecording(
                context = appContext,
                stationUuid = cfg.stationUuid,
                stationName = cfg.stationName,
                streamUrl = cfg.streamUrl,
                mode = cfg.mode,
                folderUri = cfg.folderUri,
                durationMinutes = cfg.durationMinutes,
                format = cfg.format,
                quality = cfg.quality,
            )
        } finally {
            runCatching {
                if (wakeLock?.isHeld == true) wakeLock.release()
            }
        }
    }

    companion object {
        const val ACTION_TRIGGER_RECORDING = "com.dareworldradio.android.recording.TRIGGER_SCHEDULED"
        const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    }
}
