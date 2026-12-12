// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class GitHubReleaseCheckerTest {

    private val sampleApkSha = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"

    private val sampleReleasesJson = """
        [
          {
            "tag_name": "v2.7.0-beta.1",
            "draft": false,
            "prerelease": true,
            "published_at": "2026-12-10T10:00:00Z",
            "body": "Beta build",
            "html_url": "https://github.com/daretadija-code/dare-world-radio-android/releases/tag/v2.7.0-beta.1",
            "assets": [
              {
                "name": "Dare-World-Radio-2.7.0-beta.1-Android.apk",
                "size": 31000000,
                "browser_download_url": "https://example.test/beta.apk"
              }
            ]
          },
          {
            "tag_name": "v2.6.6",
            "draft": true,
            "prerelease": false,
            "published_at": "2026-12-09T10:00:00Z",
            "body": "Draft release",
            "assets": [
              {
                "name": "Dare-World-Radio-2.6.6-Android.apk",
                "size": 31000000,
                "browser_download_url": "https://example.test/draft.apk"
              }
            ]
          },
          {
            "tag_name": "v2.6.6",
            "draft": false,
            "prerelease": false,
            "published_at": "2026-12-08T12:00:00Z",
            "body": "Stable release 2.6.6 with improvements.",
            "html_url": "https://github.com/daretadija-code/dare-world-radio-android/releases/tag/v2.6.6",
            "assets": [
              {
                "name": "Dare-World-Radio-2.6.6-Android.apk",
                "size": 30800123,
                "browser_download_url": "https://example.test/Dare-World-Radio-2.6.6-Android.apk"
              },
              {
                "name": "SHA256SUMS.txt",
                "size": 250,
                "browser_download_url": "https://example.test/SHA256SUMS.txt"
              },
              {
                "name": "update-manifest.json",
                "size": 400,
                "browser_download_url": "https://example.test/update-manifest.json"
              }
            ]
          },
          {
            "tag_name": "v2.6.5",
            "draft": false,
            "prerelease": false,
            "published_at": "2026-12-06T12:00:00Z",
            "body": "Current release.",
            "assets": [
              {
                "name": "Dare-World-Radio-2.6.5-Android.apk",
                "size": 30700000,
                "browser_download_url": "https://example.test/Dare-World-Radio-2.6.5-Android.apk"
              }
            ]
          }
        ]
    """.trimIndent()

    @Test
    fun ignoresPrereleasesAndDraftsAndSelectsHighestStableRelease() = runTest {
        val checker = GitHubReleaseChecker(
            releasesApiUrl = "https://example.test/releases",
            textFetcher = { url ->
                when (url) {
                    "https://example.test/releases" -> sampleReleasesJson
                    "https://example.test/SHA256SUMS.txt" -> "$sampleApkSha  Dare-World-Radio-2.6.6-Android.apk\n"
                    "https://example.test/update-manifest.json" -> """
                        {
                          "version_name": "2.6.6",
                          "version_code": 20606,
                          "min_sdk": 26,
                          "application_id": "com.dareworldradio.android",
                          "apk_name": "Dare-World-Radio-2.6.6-Android.apk",
                          "apk_size_bytes": 30800123,
                          "apk_sha256": "$sampleApkSha"
                        }
                    """.trimIndent()
                    else -> throw IOException("Unexpected URL: $url")
                }
            },
        )

        val result = checker.checkForStableUpdate("2.6.5", 20605)
        assertTrue(result.isSuccess)
        val outcome = result.getOrThrow()
        assertTrue(outcome.isUpdateAvailable)
        val release = outcome.latestStableRelease
        assertNotNull(release)
        assertEquals("2.6.6", release!!.versionName)
        assertEquals(20606, release.versionCode)
        assertEquals(sampleApkSha, release.expectedSha256)
        assertEquals(26, release.minSdk)
        assertFalse(release.isPrerelease)
        assertFalse(release.isDraft)
    }

    @Test
    fun reportsUpToDateWhenInstalledMatchesOrExceedsLatestStable() = runTest {
        val checker = GitHubReleaseChecker(
            releasesApiUrl = "https://example.test/releases",
            textFetcher = { url ->
                when (url) {
                    "https://example.test/releases" -> sampleReleasesJson
                    "https://example.test/SHA256SUMS.txt" -> "$sampleApkSha  Dare-World-Radio-2.6.6-Android.apk\n"
                    "https://example.test/update-manifest.json" -> "{}"
                    else -> ""
                }
            },
        )

        val same = checker.checkForStableUpdate("2.6.6", 20606).getOrThrow()
        assertFalse(same.isUpdateAvailable)

        val newerInstalled = checker.checkForStableUpdate("2.7.0", 20700).getOrThrow()
        assertFalse(newerInstalled.isUpdateAvailable)
    }

    @Test
    fun handlesOfflineAndGitHubUnreachableGracefully() = runTest {
        val checker = GitHubReleaseChecker(
            releasesApiUrl = "https://example.test/releases",
            latestRedirectResolver = null,
            textFetcher = { throw IOException("Unable to resolve host api.github.com") },
        )

        val result = checker.checkForStableUpdate("2.6.5", 20605)
        assertTrue(result.isFailure)
    }

    @Test
    fun parsesSha256SumsAndReleaseJsonRoundTrip() {
        val sums = """
            $sampleApkSha  Dare-World-Radio-2.6.6-Android.apk
            1111111111111111111111111111111111111111111111111111111111111111  catalog.db.gz
        """.trimIndent()
        assertEquals(
            sampleApkSha,
            GitHubReleaseChecker.parseSha256ForAsset(sums, "Dare-World-Radio-2.6.6-Android.apk"),
        )
        assertEquals("", GitHubReleaseChecker.parseSha256ForAsset(sums, "other.apk"))

        val info = AppReleaseInfo(
            tagName = "v2.6.6",
            versionName = "2.6.6",
            versionCode = 20606,
            publishedAtUtc = "2026-12-08T12:00:00Z",
            changelog = "Changelog line",
            apkName = "Dare-World-Radio-2.6.6-Android.apk",
            apkDownloadUrl = "https://example.test/app.apk",
            apkSizeBytes = 30_000_000L,
            expectedSha256 = sampleApkSha,
        )
        val decoded = AppReleaseInfo.fromJson(info.toJson())
        assertEquals(info, decoded)
        assertNull(AppReleaseInfo.fromJson(""))
    }
}
