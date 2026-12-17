// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.DareRadioApp
import com.dareworldradio.android.MainActivity
import com.dareworldradio.android.R
import com.dareworldradio.android.data.preferences.AppSettingsRepository
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Periodic background worker that checks GitHub Releases for stable updates of Dare World Radio
 * and posts an accessible notification when a newer version is available.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settingsRepo = (applicationContext as? DareRadioApp)?.container?.settingsRepository
            ?: AppSettingsRepository(applicationContext)
        val currentSettings = runCatching { settingsRepo.settingsFlow.first() }.getOrNull()
        if (currentSettings != null && !currentSettings.autoUpdateCheckEnabled) {
            return Result.success()
        }

        val checker = GitHubReleaseChecker(
            internetReachabilityChecker = GitHubReleaseChecker.createAndroidConnectivityChecker(applicationContext),
        )
        val nowUtc = Instant.now().toString()
        val result = checker.checkForStableUpdate(
            installedVersionName = BuildConfig.VERSION_NAME,
            installedVersionCode = BuildConfig.VERSION_CODE,
        )

        result.onSuccess { outcome ->
            val latest = outcome.latestStableRelease
            if (outcome.isUpdateAvailable && latest != null) {
                settingsRepo.recordUpdateCheckResult(
                    checkedAtUtc = nowUtc,
                    statusCode = STATUS_UPDATE_AVAILABLE,
                    availableVersion = latest.versionName,
                    releaseJson = latest.toJson(),
                )
                val isSnoozed = currentSettings != null &&
                    currentSettings.snoozedUpdateVersion == latest.versionName &&
                    currentSettings.snoozedUntilEpochMs > System.currentTimeMillis()
                if (!isSnoozed) {
                    postUpdateNotification(latest)
                }
            } else {
                settingsRepo.recordUpdateCheckResult(
                    checkedAtUtc = nowUtc,
                    statusCode = STATUS_UP_TO_DATE,
                    availableVersion = latest?.versionName ?: BuildConfig.VERSION_NAME,
                    releaseJson = latest?.toJson().orEmpty(),
                )
            }
        }.onFailure {
            settingsRepo.recordUpdateCheckResult(
                checkedAtUtc = nowUtc,
                statusCode = STATUS_ERROR,
                availableVersion = currentSettings?.lastAvailableVersion.orEmpty(),
                releaseJson = currentSettings?.lastAvailableReleaseJson.orEmpty(),
            )
        }

        return Result.success()
    }

    @SuppressLint("MissingPermission")
    private fun postUpdateNotification(release: AppReleaseInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            com.dareworldradio.android.ui.localization.AppLocaleResolver.wrap(applicationContext).getString(R.string.update_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = com.dareworldradio.android.ui.localization.AppLocaleResolver.wrap(applicationContext).getString(R.string.update_notification_channel_desc)
        }
        manager.createNotificationChannel(channel)

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE_DIALOG, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = com.dareworldradio.android.ui.localization.AppLocaleResolver.wrap(applicationContext).getString(
            R.string.update_notification_title,
            release.versionName,
        )
        val body = com.dareworldradio.android.ui.localization.AppLocaleResolver.wrap(applicationContext).getString(
            R.string.update_notification_body,
            BuildConfig.VERSION_NAME,
            release.versionName,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "dare_world_radio_periodic_update_check"
        const val CHANNEL_ID = "dare_world_radio_app_updates"
        const val NOTIFICATION_ID = 2605
        const val EXTRA_OPEN_UPDATE_DIALOG = "com.dareworldradio.android.EXTRA_OPEN_UPDATE_DIALOG"

        const val STATUS_UP_TO_DATE = "up_to_date"
        const val STATUS_UPDATE_AVAILABLE = "update_available"
        const val STATUS_ERROR = "error"

        fun schedulePeriodicChecks(context: Context, enabled: Boolean) {
            runCatching {
                val wm = WorkManager.getInstance(context)
                if (!enabled) {
                    wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                    return@runCatching
                }
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(24, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }
        }
    }
}
