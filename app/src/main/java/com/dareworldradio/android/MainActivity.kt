package com.dareworldradio.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.ui.DareRadioRootScreen
import com.dareworldradio.android.ui.RadioViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as DareRadioApp).container

        setContent {
            val radioViewModel: RadioViewModel = viewModel(
                factory = RadioViewModel.provideFactory(
                    catalogRepository = container.catalogRepository,
                    userDataRepository = container.userDataRepository,
                    settingsRepository = container.settingsRepository,
                    playerController = container.playerController,
                )
            )
            DareRadioRootScreen(viewModel = radioViewModel)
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
