package com.dareworldradio.android

import android.app.Application
import com.dareworldradio.android.alarm.RadioAlarmManager
import com.dareworldradio.android.data.catalog.BundledCatalogInstaller
import com.dareworldradio.android.data.catalog.CatalogDatabaseHelper
import com.dareworldradio.android.data.catalog.SqliteStationCatalogRepository
import com.dareworldradio.android.data.catalog.StationCatalogRepository
import com.dareworldradio.android.data.preferences.AppSettingsRepository
import com.dareworldradio.android.data.update.AppUpdateManager
import com.dareworldradio.android.data.user.UserDataDatabaseHelper
import com.dareworldradio.android.data.user.UserDataRepository
import com.dareworldradio.android.player.RadioPlayerController
import com.dareworldradio.android.recording.RecordingTimerManager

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
    val settingsRepository: AppSettingsRepository = AppSettingsRepository(appContext)
    val playerController: RadioPlayerController = RadioPlayerController(appContext)
    val recordingTimerManager: RecordingTimerManager = RecordingTimerManager(appContext)
    val radioAlarmManager: RadioAlarmManager = RadioAlarmManager(appContext)
    val appUpdateManager: AppUpdateManager = AppUpdateManager(
        context = appContext,
        settingsRepository = settingsRepository,
    )
}

class DareRadioApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
