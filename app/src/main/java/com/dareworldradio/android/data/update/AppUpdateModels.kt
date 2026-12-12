// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val versionCode: Int,
    val publishedAtUtc: String,
    val changelog: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String,
    val minSdk: Int = DEFAULT_MIN_SDK,
    val expectedApplicationId: String = DEFAULT_APPLICATION_ID,
    val supportedAbis: List<String> = emptyList(),
    val isPrerelease: Boolean = false,
    val isDraft: Boolean = false,
    val htmlUrl: String = "",
) {
    fun toJson(): String = JSONObject().apply {
        put("tag_name", tagName)
        put("version_name", versionName)
        put("version_code", versionCode)
        put("published_at_utc", publishedAtUtc)
        put("changelog", changelog)
        put("apk_name", apkName)
        put("apk_download_url", apkDownloadUrl)
        put("apk_size_bytes", apkSizeBytes)
        put("expected_sha256", expectedSha256)
        put("min_sdk", minSdk)
        put("expected_application_id", expectedApplicationId)
        put("supported_abis", JSONArray(supportedAbis))
        put("is_prerelease", isPrerelease)
        put("is_draft", isDraft)
        put("html_url", htmlUrl)
    }.toString()

    companion object {
        const val DEFAULT_MIN_SDK = 26
        const val DEFAULT_APPLICATION_ID = "com.dareworldradio.android"

        fun fromJson(json: String): AppReleaseInfo? = runCatching {
            if (json.isBlank()) return@runCatching null
            val obj = JSONObject(json)
            val versionName = obj.optString("version_name", "").trim()
            val apkUrl = obj.optString("apk_download_url", "").trim()
            if (versionName.isEmpty() || apkUrl.isEmpty()) return@runCatching null

            val abiArr = obj.optJSONArray("supported_abis")
            val abis = mutableListOf<String>()
            if (abiArr != null) {
                for (i in 0 until abiArr.length()) {
                    val v = abiArr.optString(i, "").trim()
                    if (v.isNotEmpty()) abis.add(v)
                }
            }
            AppReleaseInfo(
                tagName = obj.optString("tag_name", "v$versionName").trim(),
                versionName = versionName,
                versionCode = obj.optInt("version_code", computeVersionCode(versionName)),
                publishedAtUtc = obj.optString("published_at_utc", "").trim(),
                changelog = obj.optString("changelog", "").trim(),
                apkName = obj.optString("apk_name", "").trim(),
                apkDownloadUrl = apkUrl,
                apkSizeBytes = obj.optLong("apk_size_bytes", 0L).coerceAtLeast(0L),
                expectedSha256 = obj.optString("expected_sha256", "").trim().lowercase(),
                minSdk = obj.optInt("min_sdk", DEFAULT_MIN_SDK).coerceAtLeast(1),
                expectedApplicationId = obj.optString("expected_application_id", DEFAULT_APPLICATION_ID).trim()
                    .ifBlank { DEFAULT_APPLICATION_ID },
                supportedAbis = abis,
                isPrerelease = obj.optBoolean("is_prerelease", false),
                isDraft = obj.optBoolean("is_draft", false),
                htmlUrl = obj.optString("html_url", "").trim(),
            )
        }.getOrNull()

        /**
         * Matches app/build.gradle.kts versioning scheme: MAJOR*10000 + MINOR*100 + PATCH (e.g. 2.6.5 -> 20605).
         */
        fun computeVersionCode(versionName: String): Int {
            val parts = versionName.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .split('.')
            val major = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
            return major * 10_000 + minor * 100 + patch
        }
    }
}

enum class UpdateCheckStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    OFFLINE_OR_ERROR,
}

enum class UpdateErrorKind {
    NONE,
    NO_INTERNET,
    GITHUB_RATE_LIMITED,
    SERVER_UNAVAILABLE,
    TIMEOUT,
    TLS_ERROR,
    MANIFEST_INVALID,
    UNKNOWN,
}

class UpdateCheckException(
    val kind: UpdateErrorKind,
    message: String,
    cause: Throwable? = null,
) : java.io.IOException(message, cause)

enum class UpdateDownloadPhase {
    IDLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    NEEDS_INSTALL_PERMISSION,
    CANCELLED,
    FAILED,
}

enum class ApkVerificationFailureReason {
    FILE_MISSING_OR_EMPTY,
    SHA256_MISSING,
    SHA256_MISMATCH,
    APK_PARSE_FAILED,
    APPLICATION_ID_MISMATCH,
    VERSION_NOT_NEWER,
    VERSION_NAME_MISMATCH,
    MIN_SDK_UNSUPPORTED,
    ABI_INCOMPATIBLE,
    SIGNATURE_MISSING,
    SIGNATURE_MISMATCH,
}

sealed class ApkVerificationResult {
    data class Valid(
        val sha256Hex: String,
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val minSdkVersion: Int,
        val signerFingerprints: Set<String>,
    ) : ApkVerificationResult()

    data class Invalid(
        val reason: ApkVerificationFailureReason,
        val detail: String,
    ) : ApkVerificationResult()
}

data class DownloadProgress(
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val resumedFromBytes: Long = 0L,
) {
    val percent: Int
        get() = if (totalBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
}

data class AppUpdateUiState(
    val currentVersionName: String,
    val currentVersionCode: Int,
    val checkStatus: UpdateCheckStatus = UpdateCheckStatus.IDLE,
    val errorKind: UpdateErrorKind = UpdateErrorKind.NONE,
    val availableRelease: AppReleaseInfo? = null,
    val showUpdateDialog: Boolean = false,
    val downloadPhase: UpdateDownloadPhase = UpdateDownloadPhase.IDLE,
    val downloadProgress: DownloadProgress = DownloadProgress(),
    val canResumeDownload: Boolean = false,
    val verifiedApkFile: File? = null,
    val verificationError: ApkVerificationResult.Invalid? = null,
    val errorDetail: String? = null,
    val lastCheckUtc: String = "",
    val lastStatusCode: String = "",
    val isInstalledFromGooglePlay: Boolean = false,
) {
    val hasNewerVersion: Boolean
        get() = availableRelease != null && checkStatus == UpdateCheckStatus.UPDATE_AVAILABLE
}
