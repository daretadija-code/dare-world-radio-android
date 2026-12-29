// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.dareworldradio.android.domain.model.RadioStation

/**
 * Unified cross-platform helper (v4.6.7) for resolving and copying a radio station's
 * direct streaming URL to the clipboard with full validation and fallback support.
 */
object StreamUrlCopyHelper {

    fun isValidStreamUrl(url: String?): Boolean {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        return trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
    }

    fun resolveCopyableStreamUrl(station: RadioStation?): String? {
        if (station == null) return null
        if (station.stationUuid.startsWith("recording-", ignoreCase = true)) return null
        val candidates = listOf(
            station.resolvedUrl,
            station.streamUrl,
            station.backupUrl1,
            station.backupUrl2,
        )
        for (candidate in candidates) {
            if (isValidStreamUrl(candidate)) {
                return candidate.trim()
            }
        }
        return null
    }

    fun copyToClipboard(context: Context, station: RadioStation?): String? {
        val url = resolveCopyableStreamUrl(station) ?: return null
        val label = station?.name?.takeIf { it.isNotBlank() } ?: "Dare World Radio"
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return null
            clipboard.setPrimaryClip(ClipData.newPlainText(label, url))
            url
        }.getOrNull()
    }
}
