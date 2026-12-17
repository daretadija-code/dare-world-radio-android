// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.dareworldradio.android.MainActivity
import com.dareworldradio.android.R
import com.dareworldradio.android.data.playlist.PlaylistStreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AlarmRingingState(
    val isRinging: Boolean = false,
    val stationName: String = "",
    val usingFallbackTone: Boolean = false,
)

/**
 * Foreground service that wakes the user with the selected radio station.
 * Features:
 * - Target volume control & optional 30-second gradual volume fade-in
 * - Automatic fallback to Android's built-in alarm tone if the stream fails or times out within 12s
 * - High-priority notification with accessible Snooze (10 min) and Dismiss actions
 */
class RadioAlarmService : Service() {

    // 3.8.5: notifications follow the app language (Automatic = phone language, English fallback)
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.dareworldradio.android.ui.localization.AppLocaleResolver.wrap(newBase))
    }


    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var exoPlayer: ExoPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var watchdogJob: Job? = null
    private var rampJob: Job? = null
    private var reachedPlaying = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopAllAndFinish()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                RadioAlarmManager(applicationContext).scheduleSnooze(10)
                stopAllAndFinish()
                return START_NOT_STICKY
            }
            ACTION_START_RING -> {
                val stationName = intent.getStringExtra(EXTRA_STATION_NAME).orEmpty().ifBlank { "Dare World Radio" }
                val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty()
                val volumePercent = intent.getIntExtra(EXTRA_VOLUME_PERCENT, 70).coerceIn(10, 100)
                val gradual = intent.getBooleanExtra(EXTRA_GRADUAL_VOLUME, true)

                startForegroundSafe(buildNotification(stationName))
                startAlarmPlayback(stationName, streamUrl, volumePercent, gradual)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopAudioResources()
        scope.cancel()
        _ringingState.value = AlarmRingingState()
        super.onDestroy()
    }

    private fun startAlarmPlayback(
        stationName: String,
        streamUrl: String,
        volumePercent: Int,
        gradual: Boolean,
    ) {
        stopAudioResources()
        reachedPlaying = false
        _ringingState.value = AlarmRingingState(
            isRinging = true,
            stationName = stationName,
            usingFallbackTone = false,
        )

        if (streamUrl.isBlank()) {
            triggerFallbackRingtone(stationName)
            return
        }

        val targetVolume = (volumePercent / 100f).coerceIn(0.1f, 1.0f)
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_ALARM)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, false)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.volume = if (gradual) (targetVolume * 0.2f).coerceAtLeast(0.05f) else targetVolume
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    reachedPlaying = true
                    watchdogJob?.cancel()
                    if (gradual) startVolumeRamp(player, targetVolume)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!reachedPlaying) {
                    triggerFallbackRingtone(stationName)
                }
            }
        })
        exoPlayer = player

        scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching { PlaylistStreamResolver.resolveIfPlaylist(streamUrl) }.getOrDefault(streamUrl)
            }
            if (exoPlayer !== player) return@launch
            player.setMediaItem(MediaItem.fromUri(resolved))
            player.prepare()
            player.playWhenReady = true
        }

        watchdogJob = scope.launch {
            delay(12_000L)
            if (!reachedPlaying) {
                triggerFallbackRingtone(stationName)
            }
        }
    }

    private fun startVolumeRamp(player: ExoPlayer, targetVolume: Float) {
        rampJob?.cancel()
        rampJob = scope.launch {
            val steps = 30
            val startVol = player.volume
            for (i in 1..steps) {
                if (!isActive || exoPlayer !== player) break
                delay(1000L)
                val fraction = i.toFloat() / steps.toFloat()
                player.volume = (startVol + (targetVolume - startVol) * fraction).coerceIn(0.05f, 1.0f)
            }
        }
    }

    private fun triggerFallbackRingtone(stationName: String) {
        watchdogJob?.cancel()
        rampJob?.cancel()
        runCatching {
            exoPlayer?.stop()
            exoPlayer?.release()
        }
        exoPlayer = null

        _ringingState.value = AlarmRingingState(
            isRinging = true,
            stationName = stationName,
            usingFallbackTone = true,
        )

        runCatching {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val rt = RingtoneManager.getRingtone(applicationContext, alarmUri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                rt?.isLooping = true
            }
            rt?.play()
            fallbackRingtone = rt
        }
    }

    private fun stopAudioResources() {
        watchdogJob?.cancel()
        watchdogJob = null
        rampJob?.cancel()
        rampJob = null
        runCatching {
            exoPlayer?.stop()
            exoPlayer?.release()
        }
        exoPlayer = null
        runCatching { fallbackRingtone?.stop() }
        fallbackRingtone = null
    }

    private fun stopAllAndFinish() {
        stopAudioResources()
        _ringingState.value = AlarmRingingState()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(stationName: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            5210,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val snoozePending = PendingIntent.getService(
            this,
            5211,
            Intent(this, RadioAlarmService::class.java).apply { action = ACTION_SNOOZE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val dismissPending = PendingIntent.getService(
            this,
            5212,
            Intent(this, RadioAlarmService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.alarm_ringing_title))
            .setContentText(getString(R.string.alarm_ringing_body, stationName))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.alarm_snooze_btn), snoozePending)
            .addAction(0, getString(R.string.alarm_dismiss_btn), dismissPending)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.alarm_notification_channel),
                NotificationManager.IMPORTANCE_HIGH,
            )
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "dwr_radio_alarm_channel"
        private const val NOTIFICATION_ID = 4301

        const val ACTION_START_RING = "com.dareworldradio.android.alarm.START_RING"
        const val ACTION_SNOOZE = "com.dareworldradio.android.alarm.SNOOZE"
        const val ACTION_DISMISS = "com.dareworldradio.android.alarm.DISMISS"
        const val EXTRA_STATION_NAME = "extra_alarm_station_name"
        const val EXTRA_STREAM_URL = "extra_alarm_stream_url"
        const val EXTRA_VOLUME_PERCENT = "extra_alarm_volume_percent"
        const val EXTRA_GRADUAL_VOLUME = "extra_alarm_gradual_volume"

        private val _ringingState = MutableStateFlow(AlarmRingingState())
        val ringingState: StateFlow<AlarmRingingState> = _ringingState.asStateFlow()

        fun startRinging(
            context: Context,
            stationName: String,
            streamUrl: String,
            volumePercent: Int,
            gradualVolume: Boolean,
        ) {
            val intent = Intent(context, RadioAlarmService::class.java).apply {
                action = ACTION_START_RING
                putExtra(EXTRA_STATION_NAME, stationName)
                putExtra(EXTRA_STREAM_URL, streamUrl)
                putExtra(EXTRA_VOLUME_PERCENT, volumePercent)
                putExtra(EXTRA_GRADUAL_VOLUME, gradualVolume)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun snooze(context: Context) {
            runCatching {
                context.startService(Intent(context, RadioAlarmService::class.java).apply { action = ACTION_SNOOZE })
            }
        }

        fun dismiss(context: Context) {
            runCatching {
                context.startService(Intent(context, RadioAlarmService::class.java).apply { action = ACTION_DISMISS })
            }
        }
    }
}
