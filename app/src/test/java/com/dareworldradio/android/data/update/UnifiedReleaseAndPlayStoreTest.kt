// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedReleaseAndPlayStoreTest {

    @Test
    fun unifiedReleaseSelectsOnlyAndroidApkAndIgnoresWindowsSetupAndPortableZip() = runBlocking {
        val apkSha = "a".repeat(64)
        val exeSha = "b".repeat(64)
        val zipSha = "c".repeat(64)

        val unifiedJson = """
            [
              {
                "tag_name": "v2.7.0",
                "name": "Dare World Radio v2.7.0",
                "draft": false,
                "prerelease": false,
                "published_at": "2026-12-06T02:00:00Z",
                "html_url": "https://github.com/daretadija-code/dare-world-radio/releases/tag/v2.7.0",
                "body": "Unified Windows + Android release 2.7.0",
                "assets": [
                  {
                    "name": "Dare.World.Radio.2.7.0.Setup.exe",
                    "size": 195000000,
                    "browser_download_url": "https://github.com/daretadija-code/dare-world-radio/releases/download/v2.7.0/Dare.World.Radio.2.7.0.Setup.exe",
                    "digest": "sha256:$exeSha"
                  },
                  {
                    "name": "Dare.World.Radio.2.7.0.Portable.zip",
                    "size": 250000000,
                    "browser_download_url": "https://github.com/daretadija-code/dare-world-radio/releases/download/v2.7.0/Dare.World.Radio.2.7.0.Portable.zip",
                    "digest": "sha256:$zipSha"
                  },
                  {
                    "name": "Dare-World-Radio-2.7.0-Android.apk",
                    "size": 31000000,
                    "browser_download_url": "https://github.com/daretadija-code/dare-world-radio/releases/download/v2.7.0/Dare-World-Radio-2.7.0-Android.apk",
                    "digest": "sha256:$apkSha"
                  }
                ]
              }
            ]
        """.trimIndent()

        val checker = GitHubReleaseChecker(
            releasesApiUrl = GitHubReleaseChecker.OFFICIAL_RELEASES_API_URL,
            fallbackReleasesApiUrl = null,
            textFetcher = { unifiedJson },
        )

        val outcome = checker.checkForStableUpdate("2.6.5", 20605).getOrThrow()
        assertTrue(outcome.isUpdateAvailable)
        assertNotNull(outcome.latestStableRelease)
        assertEquals("2.7.0", outcome.latestStableRelease!!.versionName)
        assertEquals("Dare-World-Radio-2.7.0-Android.apk", outcome.latestStableRelease!!.apkName)
        assertTrue(outcome.latestStableRelease!!.apkDownloadUrl.endsWith(".apk"))
        assertEquals(apkSha, outcome.latestStableRelease!!.expectedSha256)
    }

    @Test
    fun windowsOnlyReleaseWithoutApkIsIgnoredByAndroidUpdater() = runBlocking {
        val windowsOnlyJson = """
            [
              {
                "tag_name": "v2.8.0",
                "name": "Dare World Radio v2.8.0",
                "draft": false,
                "prerelease": false,
                "published_at": "2026-12-07T00:00:00Z",
                "assets": [
                  {
                    "name": "Dare.World.Radio.2.8.0.Setup.exe",
                    "size": 195000000,
                    "browser_download_url": "https://github.com/daretadija-code/dare-world-radio/releases/download/v2.8.0/Dare.World.Radio.2.8.0.Setup.exe"
                  },
                  {
                    "name": "Dare.World.Radio.2.8.0.Portable.zip",
                    "size": 250000000,
                    "browser_download_url": "https://github.com/daretadija-code/dare-world-radio/releases/download/v2.8.0/Dare.World.Radio.2.8.0.Portable.zip"
                  }
                ]
              }
            ]
        """.trimIndent()

        val checker = GitHubReleaseChecker(
            releasesApiUrl = GitHubReleaseChecker.OFFICIAL_RELEASES_API_URL,
            fallbackReleasesApiUrl = null,
            textFetcher = { windowsOnlyJson },
        )

        val outcome = checker.checkForStableUpdate("2.7.0", 20700).getOrThrow()
        assertFalse(outcome.isUpdateAvailable)
        assertNull(outcome.latestStableRelease)
    }

    @Test
    fun detectsGooglePlayInstallerAccurately() {
        assertTrue(InstallSourceDetector.isGooglePlayInstaller("com.android.vending"))
        assertTrue(InstallSourceDetector.isGooglePlayInstaller("COM.ANDROID.VENDING"))
        assertFalse(InstallSourceDetector.isGooglePlayInstaller("com.google.android.packageinstaller"))
        assertFalse(InstallSourceDetector.isGooglePlayInstaller(null))
        assertFalse(InstallSourceDetector.isGooglePlayInstaller(""))
    }

    @Test
    fun isAndroidApkAssetRejectsNonApkExtensions() {
        assertTrue(GitHubReleaseChecker.isAndroidApkAsset("Dare-World-Radio-2.7.0-Android.apk"))
        assertFalse(GitHubReleaseChecker.isAndroidApkAsset("Dare.World.Radio.2.7.0.Setup.exe"))
        assertFalse(GitHubReleaseChecker.isAndroidApkAsset("Dare.World.Radio.2.7.0.Portable.zip"))
        assertFalse(GitHubReleaseChecker.isAndroidApkAsset("Dare.World.Radio.2.7.0.Update.zip"))
    }
}
