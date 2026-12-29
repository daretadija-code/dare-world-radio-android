// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import com.dareworldradio.android.ui.accessibility.HardwareShortcutAction
import com.dareworldradio.android.ui.accessibility.KeyboardShortcutMapper
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dareworldradio.android.data.update.UpdateCheckWorker
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.ui.DareRadioRootScreen
import com.dareworldradio.android.ui.RadioViewModel
import com.dareworldradio.android.ui.localization.AppLocaleResolver
import com.dareworldradio.android.ui.share.StreamUrlCopyHelper
import kotlinx.coroutines.flow.MutableStateFlow

data class IncomingImportRequest(
    val uri: Uri? = null,
    val sharedText: String? = null,
    val id: Long = System.nanoTime(),
)

class MainActivity : ComponentActivity() {

    private val incomingImportFlow = MutableStateFlow<IncomingImportRequest?>(null)

    override fun attachBaseContext(newBase: Context) {
        val wrapped = runCatching { AppLocaleResolver.wrap(newBase) }.getOrDefault(newBase)
        super.attachBaseContext(wrapped)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Always bind hardware volume buttons to media playback stream (never ringtone/system)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge()

        val container = (application as DareRadioApp).container
        handleIncomingIntent(intent, container)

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
                    savedRecordingsRepository = container.savedRecordingsRepository,
                    recordingPlaybackController = container.recordingPlaybackController,
                    favoritesCloudSyncClient = container.favoritesCloudSyncClient,
                )
            )
            val incomingImport by incomingImportFlow.collectAsStateWithLifecycle()
            DareRadioRootScreen(
                viewModel = radioViewModel,
                incomingImportRequest = incomingImport,
                onConsumeIncomingImport = { incomingImportFlow.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val container = (application as? DareRadioApp)?.container ?: return
        handleIncomingIntent(intent, container)
    }

    private fun handleIncomingIntent(intent: Intent?, container: AppContainer) {
        if (intent == null) return
        if (intent.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATE_DIALOG, false)) {
            container.appUpdateManager.openUpdateDialog()
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri != null) {
                    incomingImportFlow.value = IncomingImportRequest(uri = uri)
                }
            }
            Intent.ACTION_SEND -> {
                val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (streamUri != null || !sharedText.isNullOrBlank()) {
                    incomingImportFlow.value = IncomingImportRequest(
                        uri = streamUri,
                        sharedText = sharedText,
                    )
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val action = KeyboardShortcutMapper.mapKeyEvent(
            keyCode = keyCode,
            isCtrlPressed = event?.isCtrlPressed == true,
            isShiftPressed = event?.isShiftPressed == true,
        )
        if (action != null) {
            val container = (application as? DareRadioApp)?.container
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            when (action) {
                HardwareShortcutAction.PLAY_STOP -> {
                    container?.playerController?.togglePlayStop()
                    return true
                }
                HardwareShortcutAction.VOLUME_UP -> {
                    audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    return true
                }
                HardwareShortcutAction.VOLUME_DOWN -> {
                    audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    return true
                }
                HardwareShortcutAction.TOGGLE_MUTE -> {
                    audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
                    return true
                }
                HardwareShortcutAction.NEXT_STATION -> {
                    container?.playerController?.playNextStation()
                    return true
                }
                HardwareShortcutAction.PREVIOUS_STATION -> {
                    container?.playerController?.playPreviousStation()
                    return true
                }
                HardwareShortcutAction.ANNOUNCE_NOW_PLAYING -> {
                    val state = container?.playerController?.playbackState?.value
                    val station = state?.currentStation?.name.orEmpty()
                    val track = listOf(state?.nowPlayingArtist.orEmpty(), state?.nowPlayingTitle.orEmpty())
                        .filter { it.isNotBlank() }
                        .joinToString(" - ")
                    val announcement = listOf(station, track).filter { it.isNotBlank() }.joinToString(" — ")
                    if (announcement.isNotBlank()) {
                        @Suppress("DEPRECATION")
                        window?.decorView?.announceForAccessibility(announcement)
                    }
                    return true
                }
                HardwareShortcutAction.TOGGLE_RECORDING -> {
                    val current = container?.playerController?.playbackState?.value?.currentStation
                    if (current != null) {
                        val recState = com.dareworldradio.android.recording.RadioRecorderService.state.value
                        if (recState.isSessionActive) {
                            com.dareworldradio.android.recording.RadioRecorderService.stopRecording(this)
                        } else {
                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                val settings = container.settingsRepository.settingsFlow.first()
                                com.dareworldradio.android.recording.RadioRecorderService.startRecording(
                                    context = this@MainActivity,
                                    stationUuid = current.stationUuid,
                                    stationName = current.name,
                                    streamUrl = current.effectiveStreamUrl,
                                    mode = settings.recordingMode,
                                    folderUri = settings.recordingFolderUri,
                                    format = settings.recordingFormat,
                                    quality = settings.recordingQuality,
                                )
                            }
                        }
                    }
                    return true
                }
                HardwareShortcutAction.RECORD_SINGLE_SONG -> {
                    val current = container?.playerController?.playbackState?.value?.currentStation
                    if (current != null) {
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            val settings = container.settingsRepository.settingsFlow.first()
                            com.dareworldradio.android.recording.RadioRecorderService.startRecording(
                                context = this@MainActivity,
                                stationUuid = current.stationUuid,
                                stationName = current.name,
                                streamUrl = current.effectiveStreamUrl,
                                mode = com.dareworldradio.android.domain.model.RecordingMode.SPLIT_BY_TRACK,
                                folderUri = settings.recordingFolderUri,
                                format = settings.recordingFormat,
                                quality = settings.recordingQuality,
                            )
                        }
                    }
                    return true
                }
                HardwareShortcutAction.QUICK_ADD_FAVORITE -> {
                    val current = container?.playerController?.playbackState?.value?.currentStation
                    if (current != null) {
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            runCatching { container.userDataRepository.toggleFavorite(current) }
                        }
                    }
                    return true
                }
                HardwareShortcutAction.PLAY_RANDOM_STATION -> {
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        val randomStation = runCatching {
                            container?.catalogRepository?.getRandomStation()
                        }.getOrNull()
                        if (randomStation != null) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                container?.playerController?.playStation(randomStation)
                            }
                        }
                    }
                    return true
                }
                HardwareShortcutAction.COPY_STREAM_URL -> {
                    val current = container?.playerController?.playbackState?.value?.currentStation
                    val copied = StreamUrlCopyHelper.copyToClipboard(this, current)
                    val announcement = if (copied != null && current != null) {
                        getString(R.string.announce_url_copied_station, current.name)
                    } else {
                        getString(R.string.announce_url_unavailable)
                    }
                    @Suppress("DEPRECATION")
                    window?.decorView?.announceForAccessibility(announcement)
                    return true
                }
                HardwareShortcutAction.FOCUS_SEARCH -> {
                    // Handled by Compose root key handler; return false so Compose receives Ctrl+F
                    return false
                }
            }
        }
        return super.onKeyDown(keyCode, event)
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
