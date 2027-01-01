// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.history.VersionPlatformFilter
import com.dareworldradio.android.data.stats.GitHubDownloadStatsRepository
import com.dareworldradio.android.data.stats.ReleaseAssetKind
import com.dareworldradio.android.data.update.GitHubReleaseChecker
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version466AndroidTests {

    private fun repoRoot(): File {
        var cur = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            if (File(cur, "version.json").exists()) return cur
            cur = cur.parentFile ?: return@repeat
        }
        return File(".")
    }

    @Test
    fun versionJson_isSynchronizedTo466WithLinuxRepo() {
        val vJson = JSONObject(File(repoRoot(), "version.json").readText(Charsets.UTF_8))
        assertEquals("4.7.1", vJson.getString("version"))
        assertEquals("4.7.1.0", vJson.getString("assemblyVersion"))
        assertEquals(40701, vJson.getInt("androidVersionCode"))
        assertEquals("v4.7.1", vJson.getString("releaseTag"))
        assertEquals("daretadija-code/dare-world-radio-linux", vJson.getString("linuxRepo"))
        assertEquals(
            "https://github.com/daretadija-code/dare-world-radio-linux/releases/latest",
            GitHubReleaseChecker.LINUX_LATEST_DOWNLOAD_URL,
        )
    }

    @Test
    fun downloadStats_aggregatesWindowsAndroidAndLinuxAndSerializesV2() {
        assertEquals(
            ReleaseAssetKind.LINUX_DEB,
            GitHubDownloadStatsRepository.classifyAsset("Dare-World-Radio-Linux-4.7.1-amd64.deb", "Linux"),
        )
        assertEquals(
            ReleaseAssetKind.LINUX_APPIMAGE,
            GitHubDownloadStatsRepository.classifyAsset("Dare-World-Radio-Linux-4.7.1-x86_64.AppImage", "Linux"),
        )
        assertEquals(
            ReleaseAssetKind.LINUX_PORTABLE_TAR_GZ,
            GitHubDownloadStatsRepository.classifyAsset("Dare-World-Radio-Linux-4.7.1-Portable-linux-x64.tar.gz", "Linux"),
        )
        assertEquals(
            ReleaseAssetKind.AUXILIARY,
            GitHubDownloadStatsRepository.classifyAsset("SHA256SUMS.txt", "Linux"),
        )

        val winJson = """
            [
              {
                "tag_name": "v4.7.1",
                "published_at": "2026-12-29T12:00:00Z",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "Dare.World.Radio.4.7.1.Setup.exe", "download_count": 100, "size": 50000000 },
                  { "name": "Dare.World.Radio.4.7.1.Portable.zip", "download_count": 40, "size": 52000000 }
                ]
              }
            ]
        """.trimIndent()

        val andJson = """
            [
              {
                "tag_name": "v4.7.1",
                "published_at": "2026-12-29T12:05:00Z",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "Dare-World-Radio-4.7.1-Android.apk", "download_count": 210, "size": 26000000 }
                ]
              }
            ]
        """.trimIndent()

        val linJson = """
            [
              {
                "tag_name": "v4.7.1",
                "published_at": "2026-12-29T12:10:00Z",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "Dare-World-Radio-Linux-4.7.1-amd64.deb", "download_count": 30, "size": 55000000 },
                  { "name": "Dare-World-Radio-Linux-4.7.1-x86_64.AppImage", "download_count": 15, "size": 60000000 },
                  { "name": "Dare-World-Radio-Linux-4.7.1-Portable-linux-x64.tar.gz", "download_count": 10, "size": 63000000 },
                  { "name": "update-manifest.json", "download_count": 999, "size": 1500 }
                ]
              }
            ]
        """.trimIndent()

        val winRel = GitHubDownloadStatsRepository.parseReleasesPageJson(winJson, "Windows")
        val andRel = GitHubDownloadStatsRepository.parseReleasesPageJson(andJson, "Android")
        val linRel = GitHubDownloadStatsRepository.parseReleasesPageJson(linJson, "Linux")

        val snap = GitHubDownloadStatsRepository.buildSnapshot(winRel, andRel, linRel, 1_767_000_000_000L)
        assertEquals(2, snap.schemaVersion)
        assertEquals(140L, snap.totalWindowsDownloads)
        assertEquals(210L, snap.totalAndroidDownloads)
        assertEquals(55L, snap.totalLinuxDownloads)
        assertEquals(30L, snap.linuxDebDownloads)
        assertEquals(15L, snap.linuxAppImageDownloads)
        assertEquals(10L, snap.linuxPortableDownloads)
        assertEquals(405L, snap.totalCombinedDownloads)

        val row466 = snap.versionComparisons.first { it.version == "4.7.1" }
        assertEquals(140L, row466.windowsDownloads)
        assertEquals(210L, row466.androidDownloads)
        assertEquals(55L, row466.linuxDownloads)
        assertEquals(405L, row466.combinedDownloads)

        val roundTrip = GitHubDownloadStatsRepository.deserializeSnapshot(
            GitHubDownloadStatsRepository.serializeSnapshot(snap)
        )
        assertEquals(2, roundTrip.schemaVersion)
        assertEquals(55L, roundTrip.totalLinuxDownloads)
        assertEquals(405L, roundTrip.totalCombinedDownloads)
    }

    @Test
    fun versionHistory_loads466ForAllThreePlatformsAndFiltersLinux() {
        val raw = File(repoRoot(), "app/src/main/assets/catalog/version-history.json").readText(Charsets.UTF_8)
        val releases = VersionHistoryRepository.parseJson(raw)
        assertTrue("Expected complete history >= 50 releases", releases.size >= 50)
        assertEquals("4.7.1", releases.first().version)
        assertTrue(releases.first().platforms.containsAll(listOf("windows", "android", "linux")))

        val linuxFiltered = VersionHistoryRepository.filterReleases(releases, VersionPlatformFilter.LINUX)
        assertTrue("Expected Linux releases (4.7.1 and 4.6.5)", linuxFiltered.size >= 2)
        assertEquals("4.7.1", linuxFiltered.first().first.version)
    }
}
