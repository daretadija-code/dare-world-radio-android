// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

sealed class InstallLaunchResult {
    data object LaunchedInstaller : InstallLaunchResult()
    data object NeedsUnknownSourcesPermission : InstallLaunchResult()
    data class Failed(val message: String) : InstallLaunchResult()
}

/**
 * Launches the standard Android PackageInstaller flow using a least-privilege FileProvider URI
 * after verifying that the app is permitted to request package installations on Android 8+.
 * Preserves all existing user data (`user_data.db`, DataStore settings) during in-place upgrades.
 */
class ApkInstaller(private val context: Context) {

    fun canRequestPackageInstalls(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun createUnknownSourcesSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun launchInstall(verifiedApkFile: File): InstallLaunchResult {
        if (!verifiedApkFile.exists() || !verifiedApkFile.isFile) {
            return InstallLaunchResult.Failed("Verified APK file is missing.")
        }
        if (!canRequestPackageInstalls()) {
            return InstallLaunchResult.NeedsUnknownSourcesPermission
        }
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val apkUri = FileProvider.getUriForFile(context, authority, verifiedApkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallLaunchResult.LaunchedInstaller
        }.getOrElse { err ->
            InstallLaunchResult.Failed(err.localizedMessage ?: "Cannot start Android installer")
        }
    }

    companion object {
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}
