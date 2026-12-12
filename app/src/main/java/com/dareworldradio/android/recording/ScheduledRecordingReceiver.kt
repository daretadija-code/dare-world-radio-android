// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ScheduledRecordingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TRIGGER_RECORDING) return
        val manager = RecordingTimerManager(context.applicationContext)
        val cfg = manager.config.value
        if (!cfg.enabled || cfg.streamUrl.isBlank()) return

        manager.markTriggeredAndClear()
        RadioRecorderService.startRecording(
            context = context.applicationContext,
            stationUuid = cfg.stationUuid,
            stationName = cfg.stationName,
            streamUrl = cfg.streamUrl,
            mode = cfg.mode,
            folderUri = cfg.folderUri,
            durationMinutes = cfg.durationMinutes,
        )
    }

    companion object {
        const val ACTION_TRIGGER_RECORDING = "com.dareworldradio.android.recording.TRIGGER_SCHEDULED"
    }
}
