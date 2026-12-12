// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import android.content.Context
import android.content.Intent
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.data.preferences.AppSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

/**
 * Coordinates automatic startup checks, periodic WorkManager checks, manual update checks,
 * resumable & cancellable APK downloads, cryptographic + signature verification, and
 * standard Android PackageInstaller invocation.
 */
class AppUpdateManager(
    private val context: Context,
    private val settingsRepository: AppSettingsRepository,
    private val releaseChecker: GitHubReleaseChecker = GitHubReleaseChecker(
        internetReachabilityChecker = GitHubReleaseChecker.createAndroidConnectivityChecker(context),
    ),
    private val downloader: ApkUpdateDownloader = ApkUpdateDownloader(
        updatesDir = File(context.cacheDir, "updates"),
        internetReachabilityChecker = GitHubReleaseChecker.createAndroidConnectivityChecker(context),
    ),
    private val securityVerifier: ApkSecurityVerifier = ApkSecurityVerifier(context),
    private val apkInstaller: ApkInstaller = ApkInstaller(context),
    private val installedVersionName: String = BuildConfig.VERSION_NAME,
    private val installedVersionCode: Int = BuildConfig.VERSION_CODE,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(
        AppUpdateUiState(
            currentVersionName = installedVersionName,
            currentVersionCode = installedVersionCode,
            isInstalledFromGooglePlay = InstallSourceDetector.isInstalledFromGooglePlay(context),
        )
    )
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var startupCheckSucceeded = false
    private var startupCheckInFlight = false
    private var pendingOpenUpdateDialog = false
    private val pendingCheckCallbacks = mutableListOf<(ReleaseCheckOutcome?, Throwable?) -> Unit>()

    fun initializePeriodicScheduleAndHydrate() {
        scope.launch {
            val saved = runCatching { settingsRepository.settingsFlow.first() }.getOrNull() ?: return@launch
            UpdateCheckWorker.schedulePeriodicChecks(context, saved.autoUpdateCheckEnabled)
            val cachedRelease = AppReleaseInfo.fromJson(saved.lastAvailableReleaseJson)
            val isCachedNewer = cachedRelease != null && GitHubReleaseChecker.isReleaseNewer(
                candidateVersionName = cachedRelease.versionName,
                candidateVersionCode = cachedRelease.versionCode,
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
            )
            val isSnoozed = cachedRelease != null &&
                saved.snoozedUpdateVersion == cachedRelease.versionName &&
                saved.snoozedUntilEpochMs > System.currentTimeMillis()
            val shouldOpenNow = isCachedNewer && (pendingOpenUpdateDialog || (saved.autoUpdateCheckEnabled && !isSnoozed))
            if (shouldOpenNow) {
                pendingOpenUpdateDialog = false
            }
            _state.update { current ->
                current.copy(
                    availableRelease = if (isCachedNewer) cachedRelease else current.availableRelease ?: cachedRelease,
                    checkStatus = when {
                        isCachedNewer -> UpdateCheckStatus.UPDATE_AVAILABLE
                        saved.lastUpdateStatus == UpdateCheckWorker.STATUS_UP_TO_DATE -> UpdateCheckStatus.UP_TO_DATE
                        else -> current.checkStatus
                    },
                    showUpdateDialog = current.showUpdateDialog || shouldOpenNow,
                    canResumeDownload = cachedRelease != null && downloader.hasResumablePartial(cachedRelease),
                    lastCheckUtc = saved.lastUpdateCheckUtc,
                    lastStatusCode = saved.lastUpdateStatus,
                )
            }
        }
    }

    fun updatePeriodicSchedule(enabled: Boolean) {
        UpdateCheckWorker.schedulePeriodicChecks(context, enabled)
    }

    fun checkOnStartupIfEnabled(onUpdateFound: (AppReleaseInfo) -> Unit) {
        if (startupCheckSucceeded || startupCheckInFlight) return
        startupCheckInFlight = true
        scope.launch {
            val settings = runCatching { settingsRepository.settingsFlow.first() }.getOrNull()
            if (settings == null || !settings.autoUpdateCheckEnabled) {
                startupCheckInFlight = false
                return@launch
            }
            performCheck(manual = false, onResult = { outcome, error ->
                startupCheckInFlight = false
                if (error == null && outcome != null) {
                    startupCheckSucceeded = true
                }
                val release = outcome?.latestStableRelease
                if (outcome != null && outcome.isUpdateAvailable && release != null) {
                    val isSnoozed = settings.snoozedUpdateVersion == release.versionName &&
                        settings.snoozedUntilEpochMs > System.currentTimeMillis()
                    if (!isSnoozed || pendingOpenUpdateDialog) {
                        pendingOpenUpdateDialog = false
                        _state.update { it.copy(showUpdateDialog = true) }
                        onUpdateFound(release)
                    }
                }
            })
        }
    }

    fun checkManually(onFinished: (Result<ReleaseCheckOutcome>) -> Unit) {
        performCheck(manual = true) { outcome, error ->
            if (outcome != null) {
                if (outcome.isUpdateAvailable && outcome.latestStableRelease != null) {
                    pendingOpenUpdateDialog = false
                    _state.update { it.copy(showUpdateDialog = true) }
                }
                onFinished(Result.success(outcome))
            } else {
                onFinished(Result.failure(error ?: IllegalStateException("Update check failed")))
            }
        }
    }

    private fun performCheck(
        manual: Boolean,
        onResult: (ReleaseCheckOutcome?, Throwable?) -> Unit,
    ) {
        if (_state.value.checkStatus == UpdateCheckStatus.CHECKING) {
            // Never silently drop a manual check while a startup check is in-flight — attach to its result!
            pendingCheckCallbacks.add(onResult)
            return
        }
        pendingCheckCallbacks.add(onResult)
        checkJob?.cancel()
        checkJob = scope.launch {
            _state.update {
                it.copy(
                    checkStatus = UpdateCheckStatus.CHECKING,
                    errorKind = UpdateErrorKind.NONE,
                    errorDetail = null,
                )
            }
            val result = releaseChecker.checkForStableUpdate(
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
            )
            val nowUtc = Instant.now().toString()
            val callbacks = pendingCheckCallbacks.toList()
            pendingCheckCallbacks.clear()

            result.onSuccess { outcome ->
                val release = outcome.latestStableRelease
                val statusCode = if (outcome.isUpdateAvailable && release != null) {
                    UpdateCheckWorker.STATUS_UPDATE_AVAILABLE
                } else {
                    UpdateCheckWorker.STATUS_UP_TO_DATE
                }
                settingsRepository.recordUpdateCheckResult(
                    checkedAtUtc = nowUtc,
                    statusCode = statusCode,
                    availableVersion = release?.versionName ?: installedVersionName,
                    releaseJson = release?.toJson().orEmpty(),
                )
                _state.update { current ->
                    current.copy(
                        checkStatus = if (outcome.isUpdateAvailable && release != null) {
                            UpdateCheckStatus.UPDATE_AVAILABLE
                        } else {
                            UpdateCheckStatus.UP_TO_DATE
                        },
                        errorKind = UpdateErrorKind.NONE,
                        availableRelease = release,
                        canResumeDownload = release != null && downloader.hasResumablePartial(release),
                        lastCheckUtc = nowUtc,
                        lastStatusCode = statusCode,
                        errorDetail = null,
                    )
                }
                callbacks.forEach { it(outcome, null) }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val classified = err as? UpdateCheckException
                    ?: GitHubReleaseChecker.classifyFailure(err)
                val previous = runCatching { settingsRepository.settingsFlow.first() }.getOrNull()
                val cachedRelease = AppReleaseInfo.fromJson(previous?.lastAvailableReleaseJson.orEmpty())
                val hasKnownNewer = cachedRelease != null && GitHubReleaseChecker.isReleaseNewer(
                    candidateVersionName = cachedRelease.versionName,
                    candidateVersionCode = cachedRelease.versionCode,
                    installedVersionName = installedVersionName,
                    installedVersionCode = installedVersionCode,
                )
                settingsRepository.recordUpdateCheckResult(
                    checkedAtUtc = nowUtc,
                    statusCode = UpdateCheckWorker.STATUS_ERROR,
                    availableVersion = previous?.lastAvailableVersion.orEmpty(),
                    releaseJson = previous?.lastAvailableReleaseJson.orEmpty(),
                )
                _state.update { current ->
                    current.copy(
                        checkStatus = if (!manual && hasKnownNewer) {
                            UpdateCheckStatus.UPDATE_AVAILABLE
                        } else {
                            UpdateCheckStatus.OFFLINE_OR_ERROR
                        },
                        errorKind = classified.kind,
                        availableRelease = if (hasKnownNewer) cachedRelease else current.availableRelease,
                        lastCheckUtc = nowUtc,
                        lastStatusCode = UpdateCheckWorker.STATUS_ERROR,
                        errorDetail = classified.localizedMessage ?: "Update check failed",
                    )
                }
                callbacks.forEach { it(null, classified) }
            }
        }
    }

    fun openUpdateDialog() {
        val currentRelease = _state.value.availableRelease
        if (currentRelease != null && GitHubReleaseChecker.isReleaseNewer(
                candidateVersionName = currentRelease.versionName,
                candidateVersionCode = currentRelease.versionCode,
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
            )
        ) {
            pendingOpenUpdateDialog = false
            _state.update { it.copy(showUpdateDialog = true) }
        } else {
            // Cold-start notification tap before DataStore hydration finishes: remember intent and trigger hydrate/check
            pendingOpenUpdateDialog = true
            initializePeriodicScheduleAndHydrate()
        }
    }

    fun dismissUpdateDialog() {
        _state.update { it.copy(showUpdateDialog = false) }
    }

    fun remindMeLater(snoozeHours: Long = DEFAULT_SNOOZE_HOURS) {
        val version = _state.value.availableRelease?.versionName.orEmpty()
        _state.update { it.copy(showUpdateDialog = false) }
        if (version.isNotBlank()) {
            scope.launch {
                val until = System.currentTimeMillis() + snoozeHours * 3_600_000L
                settingsRepository.snoozeUpdateVersion(version, until)
            }
        }
    }

    fun openGooglePlayStore(): Boolean {
        return runCatching {
            context.startActivity(InstallSourceDetector.createPlayStoreIntent(context.packageName))
            true
        }.getOrElse {
            runCatching {
                context.startActivity(InstallSourceDetector.createPlayStoreWebIntent(context.packageName))
                true
            }.getOrDefault(false)
        }
    }

    fun startOrResumeDownload(
        onStarted: () -> Unit,
        onMilestonePercent: (Int) -> Unit,
        onDownloadCompleted: () -> Unit,
        onVerifiedReady: () -> Unit,
        onVerificationFailed: (ApkVerificationResult.Invalid) -> Unit,
        onInstallPermissionRequired: () -> Unit,
        onInstallerLaunched: () -> Unit,
        onFailed: (String) -> Unit,
    ) {
        val release = _state.value.availableRelease ?: return
        if (_state.value.downloadPhase == UpdateDownloadPhase.DOWNLOADING ||
            _state.value.downloadPhase == UpdateDownloadPhase.VERIFYING
        ) {
            return
        }

        downloadJob?.cancel()
        downloadJob = scope.launch {
            var lastMilestone = -1
            _state.update {
                it.copy(
                    downloadPhase = UpdateDownloadPhase.DOWNLOADING,
                    downloadProgress = DownloadProgress(0L, release.apkSizeBytes),
                    verificationError = null,
                    errorDetail = null,
                )
            }
            onStarted()

            val downloadResult = downloader.downloadApk(release) { progress ->
                _state.update { current ->
                    current.copy(downloadProgress = progress)
                }
                val milestone = when {
                    progress.percent >= 100 -> 100
                    progress.percent >= 75 -> 75
                    progress.percent >= 50 -> 50
                    progress.percent >= 25 -> 25
                    else -> -1
                }
                if (milestone > lastMilestone && milestone in setOf(25, 50, 75)) {
                    lastMilestone = milestone
                    onMilestonePercent(milestone)
                }
            }

            val downloadedFile = downloadResult.getOrElse { err ->
                if (err is CancellationException) throw err
                val classified = err as? UpdateCheckException
                    ?: GitHubReleaseChecker.classifyFailure(err)
                val msg = classified.localizedMessage ?: "Download failed"
                _state.update {
                    it.copy(
                        downloadPhase = UpdateDownloadPhase.FAILED,
                        errorKind = classified.kind,
                        canResumeDownload = downloader.hasResumablePartial(release),
                        errorDetail = msg,
                    )
                }
                onFailed(msg)
                return@launch
            }

            onDownloadCompleted()
            _state.update {
                it.copy(
                    downloadPhase = UpdateDownloadPhase.VERIFYING,
                    canResumeDownload = false,
                )
            }

            val verification = withContext(Dispatchers.IO) {
                securityVerifier.verifyDownloadedApk(downloadedFile, release)
            }

            when (verification) {
                is ApkVerificationResult.Invalid -> {
                    // Never keep or allow installing an unverified/corrupted/tampered APK!
                    withContext(Dispatchers.IO) { downloadedFile.delete() }
                    _state.update {
                        it.copy(
                            downloadPhase = UpdateDownloadPhase.FAILED,
                            verifiedApkFile = null,
                            verificationError = verification,
                            errorDetail = verification.detail,
                        )
                    }
                    onVerificationFailed(verification)
                }

                is ApkVerificationResult.Valid -> {
                    _state.update {
                        it.copy(
                            downloadPhase = UpdateDownloadPhase.READY_TO_INSTALL,
                            verifiedApkFile = downloadedFile,
                            verificationError = null,
                            errorDetail = null,
                        )
                    }
                    onVerifiedReady()

                    when (val installOutcome = apkInstaller.launchInstall(downloadedFile)) {
                        InstallLaunchResult.LaunchedInstaller -> onInstallerLaunched()
                        InstallLaunchResult.NeedsUnknownSourcesPermission -> {
                            _state.update {
                                it.copy(downloadPhase = UpdateDownloadPhase.NEEDS_INSTALL_PERMISSION)
                            }
                            onInstallPermissionRequired()
                        }
                        is InstallLaunchResult.Failed -> {
                            _state.update {
                                it.copy(
                                    downloadPhase = UpdateDownloadPhase.FAILED,
                                    errorDetail = installOutcome.message,
                                )
                            }
                            onFailed(installOutcome.message)
                        }
                    }
                }
            }
        }
    }

    fun cancelDownload(onCancelled: () -> Unit) {
        downloadJob?.cancel()
        downloadJob = null
        val release = _state.value.availableRelease
        _state.update {
            it.copy(
                downloadPhase = UpdateDownloadPhase.CANCELLED,
                canResumeDownload = release != null && downloader.hasResumablePartial(release),
            )
        }
        onCancelled()
    }

    fun retryInstallVerifiedApk(
        onInstallPermissionRequired: () -> Unit,
        onInstallerLaunched: () -> Unit,
        onFailed: (String) -> Unit,
    ) {
        val apkFile = _state.value.verifiedApkFile ?: return
        val release = _state.value.availableRelease ?: return
        scope.launch {
            // Re-verify before launching installer in case cache file changed
            val verification = withContext(Dispatchers.IO) {
                securityVerifier.verifyDownloadedApk(apkFile, release)
            }
            if (verification !is ApkVerificationResult.Valid) {
                val invalid = verification as ApkVerificationResult.Invalid
                _state.update {
                    it.copy(
                        downloadPhase = UpdateDownloadPhase.FAILED,
                        verificationError = invalid,
                        errorDetail = invalid.detail,
                    )
                }
                onFailed(invalid.detail)
                return@launch
            }
            when (val outcome = apkInstaller.launchInstall(apkFile)) {
                InstallLaunchResult.LaunchedInstaller -> {
                    _state.update { it.copy(downloadPhase = UpdateDownloadPhase.READY_TO_INSTALL) }
                    onInstallerLaunched()
                }
                InstallLaunchResult.NeedsUnknownSourcesPermission -> {
                    _state.update { it.copy(downloadPhase = UpdateDownloadPhase.NEEDS_INSTALL_PERMISSION) }
                    onInstallPermissionRequired()
                }
                is InstallLaunchResult.Failed -> {
                    _state.update {
                        it.copy(
                            downloadPhase = UpdateDownloadPhase.FAILED,
                            errorDetail = outcome.message,
                        )
                    }
                    onFailed(outcome.message)
                }
            }
        }
    }

    fun createUnknownSourcesSettingsIntent(): Intent =
        apkInstaller.createUnknownSourcesSettingsIntent()

    companion object {
        const val DEFAULT_SNOOZE_HOURS = 24L
    }
}
