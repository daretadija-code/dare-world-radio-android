// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.dareworldradio.android.data.catalog.CatalogIntegrityVerifier
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Pure JVM-testable security & compatibility validation policy for APK updates.
 */
object ApkValidationPolicy {

    data class InspectedApkMetadata(
        val actualSha256: String,
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val minSdkVersion: Int,
        val nativeAbis: Set<String>,
        val signerFingerprints: Set<String>,
    )

    data class InstalledAppEnvironment(
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val deviceSdkInt: Int,
        val deviceSupportedAbis: Set<String>,
        val installedSignerFingerprints: Set<String>,
    )

    fun validate(
        apk: InspectedApkMetadata,
        release: AppReleaseInfo,
        env: InstalledAppEnvironment,
    ): ApkVerificationResult {
        // 1. Expected SHA-256 must be present and match downloaded APK byte-for-byte
        if (release.expectedSha256.isBlank()) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.SHA256_MISSING,
                detail = "Release does not provide a SHA-256 checksum.",
            )
        }
        if (!CatalogIntegrityVerifier.matchesSha256(apk.actualSha256, release.expectedSha256)) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.SHA256_MISMATCH,
                detail = "SHA-256 mismatch: expected ${release.expectedSha256}, got ${apk.actualSha256}.",
            )
        }

        // 2. applicationId / packageName must match both installed app and expected release package
        if (apk.packageName != env.packageName || apk.packageName != release.expectedApplicationId) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.APPLICATION_ID_MISMATCH,
                detail = "APK package '${apk.packageName}' does not match '${env.packageName}'.",
            )
        }

        // 3. versionCode must be strictly greater than installed versionCode
        if (apk.versionCode <= env.versionCode) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.VERSION_NOT_NEWER,
                detail = "APK versionCode ${apk.versionCode} is not newer than installed ${env.versionCode}.",
            )
        }

        // 4. versionName must match expected release versionName and be newer or equal when versionCode increased
        val apkNormVersion = GitHubReleaseChecker.normalizeVersionName(apk.versionName)
        val relNormVersion = GitHubReleaseChecker.normalizeVersionName(release.versionName)
        if (relNormVersion.isNotEmpty() && apkNormVersion != relNormVersion) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.VERSION_NAME_MISMATCH,
                detail = "APK versionName '${apk.versionName}' does not match release '${release.versionName}'.",
            )
        }

        // 5. Minimum Android SDK compatibility
        val effectiveMinSdk = maxOf(apk.minSdkVersion, release.minSdk)
        if (effectiveMinSdk > env.deviceSdkInt) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.MIN_SDK_UNSUPPORTED,
                detail = "APK requires Android API $effectiveMinSdk, device is API ${env.deviceSdkInt}.",
            )
        }

        // 6. Device ABI compatibility (universal/pure-Kotlin APKs have empty nativeAbis and always pass)
        val requiredAbis = when {
            apk.nativeAbis.isNotEmpty() -> apk.nativeAbis
            release.supportedAbis.isNotEmpty() -> release.supportedAbis.toSet()
            else -> emptySet()
        }
        if (requiredAbis.isNotEmpty() && env.deviceSupportedAbis.isNotEmpty() &&
            requiredAbis.intersect(env.deviceSupportedAbis).isEmpty()
        ) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.ABI_INCOMPATIBLE,
                detail = "APK ABIs $requiredAbis incompatible with device ABIs ${env.deviceSupportedAbis}.",
            )
        }

        // 7. Signing certificate presence and exact match with installed app certificate
        if (apk.signerFingerprints.isEmpty()) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.SIGNATURE_MISSING,
                detail = "APK is unsigned or signing certificates could not be extracted.",
            )
        }
        if (env.installedSignerFingerprints.isEmpty() ||
            apk.signerFingerprints != env.installedSignerFingerprints
        ) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.SIGNATURE_MISMATCH,
                detail = "APK signing certificate does not match the installed application signature.",
            )
        }

        return ApkVerificationResult.Valid(
            sha256Hex = apk.actualSha256,
            packageName = apk.packageName,
            versionCode = apk.versionCode,
            versionName = apk.versionName,
            minSdkVersion = effectiveMinSdk,
            signerFingerprints = apk.signerFingerprints,
        )
    }
}

/**
 * Performs comprehensive pre-installation security, signature, integrity, and compatibility
 * verification on a downloaded APK file before invoking the Android package installer.
 */
class ApkSecurityVerifier(
    private val context: Context,
) {

    fun verifyDownloadedApk(apkFile: File, release: AppReleaseInfo): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.FILE_MISSING_OR_EMPTY,
                detail = "Downloaded APK file is missing or empty.",
            )
        }

        // 1. Compute SHA-256 checksum
        val actualSha256 = runCatching { CatalogIntegrityVerifier.sha256Hex(apkFile) }
            .getOrElse { err ->
                return ApkVerificationResult.Invalid(
                    reason = ApkVerificationFailureReason.APK_PARSE_FAILED,
                    detail = "Could not hash APK: ${err.message}",
                )
            }

        // 2. Verify ZIP/APK container integrity and inspect native ABIs (lib/<abi>/*.so)
        val nativeAbis = runCatching { inspectNativeAbisAndIntegrity(apkFile) }
            .getOrElse { err ->
                return ApkVerificationResult.Invalid(
                    reason = ApkVerificationFailureReason.APK_PARSE_FAILED,
                    detail = "Corrupted APK archive: ${err.message}",
                )
            }

        // 3. Parse APK package info and signing certificates via Android PackageManager
        val pm = context.packageManager
        val archiveInfo = getPackageArchiveInfoCompat(pm, apkFile.absolutePath)
            ?: return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.APK_PARSE_FAILED,
                detail = "Android PackageManager could not parse APK archive.",
            )
        archiveInfo.applicationInfo?.apply {
            sourceDir = apkFile.absolutePath
            publicSourceDir = apkFile.absolutePath
        }

        val installedInfo = getInstalledPackageInfoCompat(pm, context.packageName)
            ?: return ApkVerificationResult.Invalid(
                reason = ApkVerificationFailureReason.APK_PARSE_FAILED,
                detail = "Could not inspect currently installed package metadata.",
            )

        val apkMetadata = ApkValidationPolicy.InspectedApkMetadata(
            actualSha256 = actualSha256,
            packageName = archiveInfo.packageName.orEmpty(),
            versionCode = PackageInfoCompat.getLongVersionCode(archiveInfo),
            versionName = archiveInfo.versionName.orEmpty(),
            minSdkVersion = archiveInfo.applicationInfo?.minSdkVersion ?: AppReleaseInfo.DEFAULT_MIN_SDK,
            nativeAbis = nativeAbis,
            signerFingerprints = extractSignerSha256Set(archiveInfo),
        )

        val env = ApkValidationPolicy.InstalledAppEnvironment(
            packageName = context.packageName,
            versionCode = PackageInfoCompat.getLongVersionCode(installedInfo),
            versionName = installedInfo.versionName.orEmpty(),
            deviceSdkInt = Build.VERSION.SDK_INT,
            deviceSupportedAbis = Build.SUPPORTED_ABIS.toSet(),
            installedSignerFingerprints = extractSignerSha256Set(installedInfo),
        )

        return ApkValidationPolicy.validate(apkMetadata, release, env)
    }

    private fun inspectNativeAbisAndIntegrity(apkFile: File): Set<String> {
        val abis = mutableSetOf<String>()
        ZipFile(apkFile).use { zip ->
            val manifestEntry = zip.getEntry("AndroidManifest.xml")
            require(manifestEntry != null) { "Missing AndroidManifest.xml inside APK" }
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                if (name.startsWith("lib/") && name.endsWith(".so")) {
                    val parts = name.split('/')
                    if (parts.size >= 3 && parts[1].isNotBlank()) {
                        abis.add(parts[1])
                    }
                }
            }
        }
        return abis
    }

    @Suppress("DEPRECATION")
    private fun getPackageArchiveInfoCompat(pm: PackageManager, apkPath: String): PackageInfo? {
        // Request BOTH GET_SIGNING_CERTIFICATES and legacy GET_SIGNATURES on API 28+ so older OEM ROMs
        // (Android 9–11) that return null signingInfo still populate legacy signatures cleanly.
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkPath, flags)
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfoCompat(pm: PackageManager, packageName: String): PackageInfo? =
        runCatching {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
            } else {
                PackageManager.GET_SIGNATURES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageInfo(packageName, flags)
            }
        }.getOrNull()

    @Suppress("DEPRECATION")
    private fun extractSignerSha256Set(packageInfo: PackageInfo): Set<String> {
        val rawSignatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = packageInfo.signingInfo
            val modern = when {
                signingInfo == null -> emptyArray()
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners.orEmpty()
                else -> signingInfo.apkContentsSigners?.takeIf { it.isNotEmpty() }
                    ?: signingInfo.signingCertificateHistory.orEmpty()
            }
            if (modern.isNotEmpty()) modern else packageInfo.signatures.orEmpty()
        } else {
            packageInfo.signatures.orEmpty()
        }

        val digest = MessageDigest.getInstance("SHA-256")
        return rawSignatures.map { sig ->
            digest.reset()
            digest.digest(sig.toByteArray())
                .joinToString("") { "%02x".format(Locale.ROOT, it) }
        }.toSet()
    }
}
