// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkValidationPolicyTest {

    private val validSha = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
    private val validCert = "99887766554433221100aabbccddeeff99887766554433221100aabbccddeeff"

    private val baseRelease = AppReleaseInfo(
        tagName = "v2.6.6",
        versionName = "2.6.6",
        versionCode = 20606,
        publishedAtUtc = "2026-12-08T12:00:00Z",
        changelog = "Release 2.6.6",
        apkName = "Dare-World-Radio-2.6.6-Android.apk",
        apkDownloadUrl = "https://example.test/Dare-World-Radio-2.6.6-Android.apk",
        apkSizeBytes = 30_500_000L,
        expectedSha256 = validSha,
        minSdk = 26,
        expectedApplicationId = "com.dareworldradio.android",
    )

    private val baseApk = ApkValidationPolicy.InspectedApkMetadata(
        actualSha256 = validSha,
        packageName = "com.dareworldradio.android",
        versionCode = 20606L,
        versionName = "2.6.6",
        minSdkVersion = 26,
        nativeAbis = emptySet(),
        signerFingerprints = setOf(validCert),
    )

    private val baseEnv = ApkValidationPolicy.InstalledAppEnvironment(
        packageName = "com.dareworldradio.android",
        versionCode = 20605L,
        versionName = "2.6.5",
        deviceSdkInt = 34,
        deviceSupportedAbis = setOf("arm64-v8a", "armeabi-v7a"),
        installedSignerFingerprints = setOf(validCert),
    )

    @Test
    fun acceptsFullyVerifiedMatchingApk() {
        val result = ApkValidationPolicy.validate(baseApk, baseRelease, baseEnv)
        assertTrue(result is ApkVerificationResult.Valid)
        val valid = result as ApkVerificationResult.Valid
        assertEquals(validSha, valid.sha256Hex)
        assertEquals(20606L, valid.versionCode)
    }

    @Test
    fun blocksMissingOrMismatchedSha256() {
        val missing = ApkValidationPolicy.validate(baseApk, baseRelease.copy(expectedSha256 = ""), baseEnv)
        assertEquals(ApkVerificationFailureReason.SHA256_MISSING, (missing as ApkVerificationResult.Invalid).reason)

        val mismatch = ApkValidationPolicy.validate(baseApk.copy(actualSha256 = "0".repeat(64)), baseRelease, baseEnv)
        assertEquals(ApkVerificationFailureReason.SHA256_MISMATCH, (mismatch as ApkVerificationResult.Invalid).reason)
    }

    @Test
    fun blocksWrongApplicationIdAndVersionDowngrade() {
        val wrongPkg = ApkValidationPolicy.validate(
            baseApk.copy(packageName = "com.other.fakeapp"),
            baseRelease,
            baseEnv,
        )
        assertEquals(ApkVerificationFailureReason.APPLICATION_ID_MISMATCH, (wrongPkg as ApkVerificationResult.Invalid).reason)

        val sameVersionCode = ApkValidationPolicy.validate(
            baseApk.copy(versionCode = 20605L),
            baseRelease,
            baseEnv,
        )
        assertEquals(ApkVerificationFailureReason.VERSION_NOT_NEWER, (sameVersionCode as ApkVerificationResult.Invalid).reason)

        val wrongVersionName = ApkValidationPolicy.validate(
            baseApk.copy(versionName = "2.6.9"),
            baseRelease,
            baseEnv,
        )
        assertEquals(ApkVerificationFailureReason.VERSION_NAME_MISMATCH, (wrongVersionName as ApkVerificationResult.Invalid).reason)
    }

    @Test
    fun blocksIncompatibleMinSdkAndDeviceAbi() {
        val highMinSdk = ApkValidationPolicy.validate(
            baseApk.copy(minSdkVersion = 35),
            baseRelease,
            baseEnv.copy(deviceSdkInt = 33),
        )
        assertEquals(ApkVerificationFailureReason.MIN_SDK_UNSUPPORTED, (highMinSdk as ApkVerificationResult.Invalid).reason)

        val badAbi = ApkValidationPolicy.validate(
            baseApk.copy(nativeAbis = setOf("x86_64")),
            baseRelease,
            baseEnv.copy(deviceSupportedAbis = setOf("arm64-v8a")),
        )
        assertEquals(ApkVerificationFailureReason.ABI_INCOMPATIBLE, (badAbi as ApkVerificationResult.Invalid).reason)
    }

    @Test
    fun blocksUnsignedOrDifferentlySignedApk() {
        val unsigned = ApkValidationPolicy.validate(
            baseApk.copy(signerFingerprints = emptySet()),
            baseRelease,
            baseEnv,
        )
        assertEquals(ApkVerificationFailureReason.SIGNATURE_MISSING, (unsigned as ApkVerificationResult.Invalid).reason)

        val wrongCert = ApkValidationPolicy.validate(
            baseApk.copy(signerFingerprints = setOf("f".repeat(64))),
            baseRelease,
            baseEnv,
        )
        assertEquals(ApkVerificationFailureReason.SIGNATURE_MISMATCH, (wrongCert as ApkVerificationResult.Invalid).reason)
    }
}
