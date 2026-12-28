// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.size.Precision
import com.dareworldradio.android.alarm.RadioAlarmManager
import com.dareworldradio.android.data.catalog.BundledCatalogInstaller
import com.dareworldradio.android.data.catalog.CatalogDatabaseHelper
import com.dareworldradio.android.data.catalog.SqliteStationCatalogRepository
import com.dareworldradio.android.data.catalog.StationCatalogRepository
import com.dareworldradio.android.data.preferences.AppSettingsRepository
import com.dareworldradio.android.data.sync.FavoritesCloudSyncClient
import com.dareworldradio.android.data.update.AppUpdateManager
import com.dareworldradio.android.data.user.UserDataDatabaseHelper
import com.dareworldradio.android.data.user.UserDataRepository
import com.dareworldradio.android.player.RadioPlayerController
import com.dareworldradio.android.recording.RecordingPlaybackController
import com.dareworldradio.android.recording.RecordingTimerManager
import com.dareworldradio.android.recording.SavedRecordingsRepository
import java.io.File

/**
 * Simple, transparent manual dependency container keeping build times fast
 * and all Android dependencies strictly self-contained.
 */
class AppContainer(application: Application) {
    private val appContext = application.applicationContext

    private val catalogDbHelper = CatalogDatabaseHelper(appContext)
    private val catalogInstaller = BundledCatalogInstaller(appContext)
    private val userDataDbHelper = UserDataDatabaseHelper(appContext)

    val catalogRepository: StationCatalogRepository = SqliteStationCatalogRepository(
        dbHelper = catalogDbHelper,
        installer = catalogInstaller,
    )
    val userDataRepository: UserDataRepository = UserDataRepository(userDataDbHelper)
    val favoritesCloudSyncClient: FavoritesCloudSyncClient = FavoritesCloudSyncClient(appContext)
    val settingsRepository: AppSettingsRepository = AppSettingsRepository(appContext)
    val playerController: RadioPlayerController = RadioPlayerController(appContext)
    val recordingTimerManager: RecordingTimerManager = RecordingTimerManager(appContext)
    val savedRecordingsRepository: SavedRecordingsRepository = SavedRecordingsRepository(appContext)
    val recordingPlaybackController: RecordingPlaybackController = RecordingPlaybackController(appContext)
    val radioAlarmManager: RadioAlarmManager = RadioAlarmManager(appContext)
    val appUpdateManager: AppUpdateManager = AppUpdateManager(
        context = appContext,
        settingsRepository = settingsRepository,
    )

    init {
        // Keep local recording playback and live radio stream completely independent without audio overlap
        recordingPlaybackController.setOnBeforeStartPlayback {
            playerController.stop()
        }
        playerController.setOnBeforePlayLiveStream {
            recordingPlaybackController.pause()
        }
    }
}

class DareRadioApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashDiagnosticsLogger.install(this)
        // 3.8.5: load the persisted language choice (Automatic by default) before anything else.
        com.dareworldradio.android.ui.localization.AppLocaleResolver.init(this)
        container = AppContainer(this)
    }

    /**
     * Memory- and CPU-tuned Coil [ImageLoader] for older and low-RAM Android devices:
     * - Caps memory cache (8% on low-RAM devices, 14% otherwise) and disk cache (20 MB)
     * - Uses RGB_565 bitmaps on low-RAM devices (half the RAM per station icon)
     * - Uses Precision.INEXACT to avoid unnecessary exact bitmap rescaling
     * - Disables crossfade animations during fast scrolling for consistent 60 FPS
     */
    override fun newImageLoader(): ImageLoader {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice == true

        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (isLowRam) 0.08 else 0.14)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "station_icons"))
                    .maxSizeBytes(20L * 1024L * 1024L)
                    .build()
            }
            .bitmapConfig(if (isLowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }
}
