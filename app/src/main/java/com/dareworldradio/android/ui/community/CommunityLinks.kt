// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.community

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Official Dare World Radio community group links and resilient launcher.
 * Tries opening the invite in the native Telegram / WhatsApp app first,
 * and seamlessly falls back to the default web browser if the app is not installed.
 */
object CommunityLinks {
    const val OFFICIAL_TELEGRAM_GROUP_URL: String = "https://t.me/+ytDHHPW48pRjMThk"
    const val OFFICIAL_WHATSAPP_GROUP_URL: String = "https://chat.whatsapp.com/FrdnigqhG9f3KFZfP42CTi"

    val TELEGRAM_PACKAGES: List<String> = listOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
    )

    val WHATSAPP_PACKAGES: List<String> = listOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
    )

    /**
     * Pure-JVM dispatch helper for reliable fallback and unit testing:
     * invokes [launchAttempt] for each preferred native package first, then with `null` (default browser).
     */
    fun dispatchWithFallback(
        url: String,
        preferredPackages: List<String>,
        launchAttempt: (url: String, packageName: String?) -> Boolean,
    ): Boolean {
        if (url.isBlank()) return false
        for (pkg in preferredPackages) {
            if (launchAttempt(url, pkg)) {
                return true
            }
        }
        return launchAttempt(url, null)
    }

    fun openTelegramGroup(context: Context): Boolean =
        openCommunityGroup(context, OFFICIAL_TELEGRAM_GROUP_URL, TELEGRAM_PACKAGES)

    fun openWhatsAppGroup(context: Context): Boolean =
        openCommunityGroup(context, OFFICIAL_WHATSAPP_GROUP_URL, WHATSAPP_PACKAGES)

    fun openCommunityGroup(
        context: Context,
        url: String,
        preferredPackages: List<String>,
    ): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return dispatchWithFallback(url, preferredPackages) { _, packageName ->
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (!packageName.isNullOrBlank()) {
                        setPackage(packageName)
                    }
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }
}
