package com.dareworldradio.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dareworldradio.android.data.update.UpdateCheckWorker
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.ui.DareRadioRootScreen
import com.dareworldradio.android.ui.RadioViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as DareRadioApp).container
        if (intent?.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATE_DIALOG, false) == true) {
            container.appUpdateManager.openUpdateDialog()
        }

        setContent {
            val radioViewModel: RadioViewModel = viewModel(
                factory = RadioViewModel.provideFactory(
                    catalogRepository = container.catalogRepository,
                    userDataRepository = container.userDataRepository,
                    settingsRepository = container.settingsRepository,
                    playerController = container.playerController,
                    appUpdateManager = container.appUpdateManager,
                    recordingTimerManager = container.recordingTimerManager,
                    radioAlarmManager = container.radioAlarmManager,
                )
            )
            DareRadioRootScreen(viewModel = radioViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATE_DIALOG, false)) {
            (application as? DareRadioApp)?.container?.appUpdateManager?.openUpdateDialog()
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations && isFinishing) {
            val container = (application as? DareRadioApp)?.container
            if (container != null && container.settingsRepository.latestExitBehavior == AppExitBehavior.STOP_ON_EXIT) {
                container.playerController.stopAndShutdownService()
            }
        }
        super.onDestroy()
    }
}
