// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

/**
 * Detects whether the app was installed through Google Play Store (`com.android.vending`).
 *
 * When installed via Google Play, updates MUST respect Play Store policies and route
 * the user to Google Play rather than bypassing store rules via direct APK sideloading.
 */
object InstallSourceDetector {
    const val GOOGLE_PLAY_PACKAGE = "com.android.vending"

    fun getInstallerPackageName(context: Context): String? = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(pkg)
        }
    }.getOrNull()

    fun isGooglePlayInstaller(installerPackageName: String?): Boolean =
        installerPackageName?.trim()?.equals(GOOGLE_PLAY_PACKAGE, ignoreCase = true) == true

    fun isInstalledFromGooglePlay(context: Context): Boolean =
        isGooglePlayInstaller(getInstallerPackageName(context))

    fun createPlayStoreIntent(packageName: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun createPlayStoreWebIntent(packageName: String): Intent =
        Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
