// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.R
import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.history.VersionPlatformFilter
import com.dareworldradio.android.data.update.ApkVerificationFailureReason
import com.dareworldradio.android.data.update.ApkVerificationResult
import com.dareworldradio.android.data.update.AppReleaseInfo
import com.dareworldradio.android.data.update.AppUpdateUiState
import com.dareworldradio.android.data.update.GitHubReleaseChecker
import com.dareworldradio.android.data.update.UpdateCheckException
import com.dareworldradio.android.data.update.UpdateDownloadPhase
import com.dareworldradio.android.data.update.UpdateErrorKind
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.assertiveLiveRegion
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AppUpdateDialog(
    updateState: AppUpdateUiState,
    release: AppReleaseInfo,
    onUpdateNow: () -> Unit,
    onOpenPlayStore: () -> Unit = {},
    onCancelDownload: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onInstallVerifiedApk: () -> Unit,
    onRemindLater: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val isNewer = updateState.hasNewerVersion
    val phase = updateState.downloadPhase
    val progress = updateState.downloadProgress
    val appName = stringResource(R.string.app_name)
    val formattedDate = formatUpdateDate(release.publishedAtUtc)
    val formattedSize = formatBytesHuman(release.apkSizeBytes)
    val androidDirectUrl = release.apkDownloadUrl.ifBlank { GitHubReleaseChecker.ANDROID_LATEST_DOWNLOAD_URL }
    val windowsDirectUrl = GitHubReleaseChecker.WINDOWS_LATEST_DOWNLOAD_URL
    val linuxDirectUrl = GitHubReleaseChecker.LINUX_LATEST_DOWNLOAD_URL
    val openExternalUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (phase != UpdateDownloadPhase.DOWNLOADING && phase != UpdateDownloadPhase.VERIFYING) {
                onClose()
            }
        },
        modifier = Modifier.testTag("app_update_dialog"),
        title = {
            Text(
                text = if (isNewer) {
                    stringResource(R.string.update_dialog_title)
                } else {
                    stringResource(R.string.update_dialog_title_info, release.versionName)
                },
                modifier = Modifier.accessibleHeading(),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.update_dialog_app_label, appName),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.update_dialog_current_ver, updateState.currentVersionName),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.update_dialog_new_ver, release.versionName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (formattedDate.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.update_dialog_release_date, formattedDate),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (release.apkSizeBytes > 0L) {
                    Text(
                        text = stringResource(R.string.update_dialog_apk_size, formattedSize),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                // Active download / verification / error state
                when (phase) {
                    UpdateDownloadPhase.DOWNLOADING -> {
                        val downloadedText = formatBytesHuman(progress.downloadedBytes)
                        val totalText = formatBytesHuman(
                            if (progress.totalBytes > 0L) progress.totalBytes else release.apkSizeBytes
                        )
                        val progressDesc = stringResource(
                            R.string.update_progress_downloading,
                            progress.percent,
                            downloadedText,
                            totalText,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = progressDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.politeLiveRegion(),
                        )
                        if (progress.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { progress.percent / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = progressDesc },
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = progressDesc },
                            )
                        }
                    }

                    UpdateDownloadPhase.VERIFYING -> {
                        val verifyingText = stringResource(R.string.update_progress_verifying)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = verifyingText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.politeLiveRegion(),
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = verifyingText },
                        )
                    }

                    UpdateDownloadPhase.READY_TO_INSTALL -> {
                        Text(
                            text = stringResource(R.string.update_progress_ready),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.politeLiveRegion(),
                        )
                    }

                    UpdateDownloadPhase.NEEDS_INSTALL_PERMISSION -> {
                        Text(
                            text = stringResource(R.string.update_progress_permission_needed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.assertiveLiveRegion(),
                        )
                    }

                    UpdateDownloadPhase.CANCELLED -> {
                        Text(
                            text = stringResource(R.string.update_progress_cancelled),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.politeLiveRegion(),
                        )
                    }

                    UpdateDownloadPhase.FAILED -> {
                        val errText = localizedVerificationOrErrorText(
                            verificationError = updateState.verificationError,
                            errorKind = updateState.errorKind,
                            fallbackError = updateState.errorDetail,
                        )
                        Text(
                            text = errText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.assertiveLiveRegion(),
                        )
                    }

                    UpdateDownloadPhase.IDLE -> Unit
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                val fallbackHistoryChangelog = androidx.compose.runtime.remember(release.versionName, release.changelog) {
                    if (release.changelog.isNotBlank()) {
                        ""
                    } else {
                        val matched = VersionHistoryRepository.loadFromAssets(context)
                            .firstOrNull { it.version.equals(release.versionName, ignoreCase = true) }
                        if (matched != null) {
                            val langTag = context.resources.configuration.locales[0]?.toLanguageTag().orEmpty()
                            val labels = VersionHistoryRepository.CopyLabels(
                                allVersionsHeading = context.getString(R.string.whats_new_all_versions_heading),
                                sectionNew = context.getString(R.string.whats_new_sec4_new),
                                sectionFixed = context.getString(R.string.whats_new_sec4_fixed),
                                sectionChanged = context.getString(R.string.whats_new_sec4_changed),
                                sectionRemoved = context.getString(R.string.whats_new_sec4_removed),
                                platformBoth = context.getString(R.string.whats_new_platform_both),
                                platformWindows = context.getString(R.string.whats_new_platform_windows_only),
                                platformAndroid = context.getString(R.string.whats_new_platform_android_only),
                            )
                            VersionHistoryRepository.formatSingleVersionForCopy(
                                release = matched,
                                filter = VersionPlatformFilter.ANDROID,
                                languageTag = langTag,
                                labels = labels,
                            )
                        } else ""
                    }
                }
                Text(
                    text = stringResource(R.string.update_dialog_changelog_heading),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.accessibleHeading(),
                )
                Text(
                    text = release.changelog.ifBlank {
                        fallbackHistoryChangelog.ifBlank {
                            stringResource(R.string.update_dialog_no_changelog)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = stringResource(R.string.update_direct_links_heading),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.accessibleHeading(),
                )
                OutlinedButton(
                    onClick = { openExternalUrl(androidDirectUrl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("update_direct_link_android_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.update_direct_download_android))
                }
                Text(
                    text = androidDirectUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { openExternalUrl(windowsDirectUrl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("update_direct_link_windows_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.update_direct_download_windows))
                }
                Text(
                    text = windowsDirectUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { openExternalUrl(linuxDirectUrl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("update_direct_link_linux_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.update_direct_download_linux))
                }
                Text(
                    text = linuxDirectUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.update_install_guides_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Accessible full-width action stack in logical reading order
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (updateState.isInstalledFromGooglePlay && isNewer) {
                        Text(
                            text = stringResource(R.string.update_play_store_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Button(
                            onClick = onOpenPlayStore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_play_store_btn")
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.update_action_open_play_store))
                        }
                    } else when {
                        phase == UpdateDownloadPhase.DOWNLOADING -> {
                            OutlinedButton(
                                onClick = onCancelDownload,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("update_cancel_download_btn")
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.update_action_cancel_download))
                            }
                        }

                        phase == UpdateDownloadPhase.NEEDS_INSTALL_PERMISSION -> {
                            Button(
                                onClick = onOpenInstallPermissionSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("update_allow_install_btn")
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.update_action_allow_install))
                            }
                        }

                        phase == UpdateDownloadPhase.READY_TO_INSTALL && updateState.verifiedApkFile != null -> {
                            Button(
                                onClick = onInstallVerifiedApk,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("update_install_now_btn")
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.update_action_install_now))
                            }
                        }

                        isNewer && phase != UpdateDownloadPhase.VERIFYING -> {
                            Button(
                                onClick = onUpdateNow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("update_now_btn")
                                    .accessibleFocusRing(),
                            ) {
                                Text(
                                    stringResource(
                                        if (updateState.canResumeDownload) {
                                            R.string.update_action_resume
                                        } else {
                                            R.string.update_action_now
                                        }
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isNewer && phase != UpdateDownloadPhase.DOWNLOADING && phase != UpdateDownloadPhase.VERIFYING) {
                            OutlinedButton(
                                onClick = onRemindLater,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_remind_later_btn")
                                    .accessibleFocusRing(),
                            ) {
                                Text(stringResource(R.string.update_action_remind_later))
                            }
                        }
                        TextButton(
                            onClick = onClose,
                            enabled = phase != UpdateDownloadPhase.VERIFYING,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("update_close_btn")
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.update_action_close))
                        }
                    }
                }
            }
        },
        confirmButton = {},
    )
}

fun formatLocalizedUpdateError(
    context: Context,
    errorKind: UpdateErrorKind,
    fallbackDetail: String? = null,
): String = when (errorKind) {
    UpdateErrorKind.NO_INTERNET -> context.getString(R.string.update_err_no_internet)
    UpdateErrorKind.GITHUB_RATE_LIMITED -> context.getString(R.string.update_err_github_rate_limit)
    UpdateErrorKind.SERVER_UNAVAILABLE -> context.getString(R.string.update_err_server_unavailable)
    UpdateErrorKind.TIMEOUT -> context.getString(R.string.update_err_timeout)
    UpdateErrorKind.TLS_ERROR -> context.getString(R.string.update_err_tls)
    UpdateErrorKind.MANIFEST_INVALID -> context.getString(R.string.update_err_manifest_invalid)
    UpdateErrorKind.NONE, UpdateErrorKind.UNKNOWN ->
        if (!fallbackDetail.isNullOrBlank()) {
            context.getString(R.string.update_status_error_detail, fallbackDetail)
        } else {
            context.getString(R.string.update_status_error)
        }
}

fun formatLocalizedUpdateThrowable(context: Context, err: Throwable): String {
    val classified = err as? UpdateCheckException ?: GitHubReleaseChecker.classifyFailure(err)
    return formatLocalizedUpdateError(context, classified.kind, classified.localizedMessage)
}

@Composable
private fun localizedVerificationOrErrorText(
    verificationError: ApkVerificationResult.Invalid?,
    errorKind: UpdateErrorKind = UpdateErrorKind.NONE,
    fallbackError: String?,
): String {
    if (verificationError != null) {
        val resId = when (verificationError.reason) {
            ApkVerificationFailureReason.SHA256_MISSING -> R.string.update_verify_err_sha_missing
            ApkVerificationFailureReason.SHA256_MISMATCH -> R.string.update_verify_err_sha_mismatch
            ApkVerificationFailureReason.FILE_MISSING_OR_EMPTY,
            ApkVerificationFailureReason.APK_PARSE_FAILED -> R.string.update_verify_err_parse
            ApkVerificationFailureReason.APPLICATION_ID_MISMATCH -> R.string.update_verify_err_appid
            ApkVerificationFailureReason.VERSION_NOT_NEWER,
            ApkVerificationFailureReason.VERSION_NAME_MISMATCH -> R.string.update_verify_err_version
            ApkVerificationFailureReason.MIN_SDK_UNSUPPORTED -> R.string.update_verify_err_min_sdk
            ApkVerificationFailureReason.ABI_INCOMPATIBLE -> R.string.update_verify_err_abi
            ApkVerificationFailureReason.SIGNATURE_MISSING,
            ApkVerificationFailureReason.SIGNATURE_MISMATCH -> R.string.update_verify_err_signature
        }
        return stringResource(resId)
    }
    if (errorKind != UpdateErrorKind.NONE && errorKind != UpdateErrorKind.UNKNOWN) {
        val ctx = LocalContext.current
        return formatLocalizedUpdateError(ctx, errorKind, fallbackError)
    }
    return stringResource(R.string.announce_update_failed, fallbackError ?: "Unknown")
}

fun formatBytesHuman(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.getDefault(), "%.0f KB", kb)
        else -> "$bytes B"
    }
}

fun formatUpdateDate(utcIso: String): String {
    if (utcIso.isBlank()) return ""
    return runCatching {
        val instant = Instant.parse(utcIso)
        val local = instant.atZone(ZoneId.systemDefault())
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.getDefault()).format(local)
    }.getOrElse { utcIso.take(16).replace('T', ' ') }
}
