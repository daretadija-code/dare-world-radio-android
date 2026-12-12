// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.share

import android.content.Context
import android.content.Intent
import com.dareworldradio.android.R
import com.dareworldradio.android.data.update.GitHubReleaseChecker
import com.dareworldradio.android.domain.model.RadioStation
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Formats and dispatches cross-platform radio station share messages and
 * encodes/decodes `dareworldradio://station?...` deep links.
 */
object StationShareHelper {

    const val DEEP_LINK_SCHEME = "dareworldradio"
    const val DEEP_LINK_HOST = "station"

    fun buildDeepLink(station: RadioStation): String {
        val streamUrl = station.effectiveStreamUrl.trim()
        val params = mutableListOf<String>()
        if (station.name.isNotBlank()) params.add("name=${encode(station.name.trim())}")
        if (streamUrl.isNotBlank()) params.add("url=${encode(streamUrl)}")
        if (station.country.isNotBlank()) params.add("country=${encode(station.country.trim())}")
        if (station.city.isNotBlank()) params.add("city=${encode(station.city.trim())}")
        if (station.stationUuid.isNotBlank()) params.add("uuid=${encode(station.stationUuid.trim())}")
        return "$DEEP_LINK_SCHEME://$DEEP_LINK_HOST?${params.joinToString("&")}"
    }

    fun parseDeepLink(rawUri: String?): RadioStation? {
        if (rawUri.isNullOrBlank()) return null
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        if (!DEEP_LINK_SCHEME.equals(uri.scheme, ignoreCase = true)) return null
        if (!DEEP_LINK_HOST.equals(uri.host, ignoreCase = true)) return null

        val query = uri.rawQuery.orEmpty()
        if (query.isBlank()) return null
        val map = mutableMapOf<String, String>()
        query.split('&').forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = decode(pair.substring(0, idx)).lowercase()
                val value = decode(pair.substring(idx + 1))
                map[key] = value
            }
        }

        val streamUrl = map["url"]?.trim().orEmpty()
        if (!streamUrl.startsWith("http://", ignoreCase = true) &&
            !streamUrl.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }

        val name = map["name"]?.trim().orEmpty().ifBlank { streamUrl }
        val country = map["country"]?.trim().orEmpty()
        val city = map["city"]?.trim().orEmpty()
        val uuid = map["uuid"]?.trim().orEmpty().ifBlank { "shared-${streamUrl.hashCode()}" }

        return RadioStation(
            stationUuid = uuid,
            name = name,
            streamUrl = streamUrl,
            resolvedUrl = streamUrl,
            country = country,
            city = city,
        )
    }

    fun buildShareMessage(
        station: RadioStation,
        openInAppLabel: String,
        downloadAndroidLabel: String,
        downloadWindowsLabel: String,
    ): String {
        val streamUrl = station.effectiveStreamUrl.trim()
        val location = listOf(station.country.trim(), station.city.trim())
            .filter { it.isNotBlank() }
            .joinToString(", ")
        val deepLink = buildDeepLink(station)

        return buildString {
            appendLine("📻 ${station.name.trim()}")
            if (location.isNotBlank()) {
                appendLine("🌍 $location")
            }
            if (streamUrl.isNotBlank()) {
                appendLine("🔗 $streamUrl")
            }
            appendLine("▶ $openInAppLabel: $deepLink")
            appendLine("📲 $downloadAndroidLabel: ${GitHubReleaseChecker.ANDROID_LATEST_DOWNLOAD_URL}")
            appendLine("💻 $downloadWindowsLabel: ${GitHubReleaseChecker.WINDOWS_LATEST_DOWNLOAD_URL}")
            append("— Dare World Radio")
        }
    }

    fun shareStation(context: Context, station: RadioStation): Boolean {
        val message = buildShareMessage(
            station = station,
            openInAppLabel = context.getString(R.string.share_open_in_app_label),
            downloadAndroidLabel = context.getString(R.string.update_direct_download_android),
            downloadWindowsLabel = context.getString(R.string.update_direct_download_windows),
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${station.name} — Dare World Radio")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.action_share_station_title),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)
}
