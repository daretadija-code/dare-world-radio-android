// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.playlist.StationSourceFileParser
import com.dareworldradio.android.data.playlist.StationSourceFormat
import com.dareworldradio.android.data.stats.GitHubDownloadStatsRepository
import com.dareworldradio.android.data.stats.ReleaseAssetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset

class Version380AndroidTests {

    @Test
    fun plsInsideTxtAndWithoutExtension_isParsedAsPlsPreservingTitles() {
        val plsBody = """
            [playlist]
            NumberOfEntries=2
            File1=https://radio.dukahosting.com:7046/stream
            Title1=Radio Klik FM Kula
            File2=https://rtsradio-live.morescreens.com/RTS_2_001/playlist.m3u8
            Title2=Radio Beograd 1
        """.trimIndent()

        val entries = StationSourceFileParser.parse(plsBody, "stanice.txt")
        assertEquals(2, entries.size)
        assertEquals(StationSourceFormat.PLS, entries[0].sourceFormat)
        assertEquals("Radio Klik FM Kula", entries[0].name)
        assertEquals("https://radio.dukahosting.com:7046/stream", entries[0].streamUrl)
        assertEquals("Radio Beograd 1", entries[1].name)
    }

    @Test
    fun txtFormatsAndCp1250Encoding_areParsedCleanly() {
        val txt = """
            # Komentar
            Radio Čačak
            https://example.com/cacak.mp3

            Radio Niš | https://example.com/nis.mp3 | Serbia | Niš | pop
            Radio Podgorica - https://example.com/podgorica.aac
            Name: Radio Kula
            Country: Serbia
            City: Kula
            URL: https://example.com/kula.mp3
        """.trimIndent()

        val entries = StationSourceFileParser.parse(txt, "radio.txt")
        assertEquals(4, entries.size)
        assertEquals(StationSourceFormat.TXT, entries[0].sourceFormat)
        assertTrue(entries.any { it.name == "Radio Čačak" })
        assertTrue(entries.any { it.name == "Radio Niš" && it.city == "Niš" && it.country == "Serbia" })
        assertTrue(entries.any { it.name == "Radio Podgorica" })
        assertTrue(entries.any { it.name == "Radio Kula" && it.city == "Kula" })

        val cp1250 = Charset.forName("windows-1250")
        val rawBytes = "Radio Čačak Šabac\r\nhttps://example.com/cp1250.mp3\r\n".toByteArray(cp1250)
        val decoded = StationSourceFileParser.decodeBytes(rawBytes)
        assertTrue(decoded.contains("Čačak"))
        assertTrue(decoded.contains("Šabac"))
    }

    @Test
    fun gitHubDownloadStats_parsesAggregatesExcludesAuxiliaryAndRoundTripsCache() {
        val winJson = """
            [
              {
                "tag_name": "v3.8.0",
                "published_at": "2026-12-13T19:00:00Z",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "Dare.World.Radio.3.8.0.Setup.exe", "download_count": 120, "size": 50000000 },
                  { "name": "Dare.World.Radio.3.8.0.Portable.zip", "download_count": 45, "size": 52000000 },
                  { "name": "Dare.World.Radio.3.8.0.Update.zip", "download_count": 80, "size": 48000000 },
                  { "name": "update-manifest.json", "download_count": 9999, "size": 1024 }
                ]
              },
              {
                "tag_name": "v2.0.0",
                "published_at": "2026-10-01T12:00:00Z",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "DareWorldRadioSetup2.0.0.exe", "download_count": 300, "size": 40000000 }
                ]
              }
            ]
        """.trimIndent()

        val andJson = """
            [
              {
                "tag_name": "v3.8.0",
                "published_at": "2026-12-13T19:05:00Z",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "Dare-World-Radio-3.8.0-Android.apk", "download_count": 210, "size": 25000000 },
                  { "name": "SHA256SUMS.txt", "download_count": 1200, "size": 500 }
                ]
              },
              {
                "tag_name": "v2.7.0",
                "published_at": "2026-11-01T10:00:00Z",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "Dare-World-Radio-2.7.0-Android.apk", "download_count": 150, "size": 22000000 }
                ]
              }
            ]
        """.trimIndent()

        assertEquals(ReleaseAssetKind.AUXILIARY, GitHubDownloadStatsRepository.classifyAsset("update-manifest.json", "Windows"))
        assertEquals(ReleaseAssetKind.SETUP_EXE, GitHubDownloadStatsRepository.classifyAsset("Dare.World.Radio.3.8.0.Setup.exe", "Windows"))
        assertEquals(ReleaseAssetKind.PORTABLE_ZIP, GitHubDownloadStatsRepository.classifyAsset("Dare.World.Radio.3.8.0.Portable.zip", "Windows"))
        assertEquals(ReleaseAssetKind.UPDATE_ZIP, GitHubDownloadStatsRepository.classifyAsset("Dare.World.Radio.3.8.0.Update.zip", "Windows"))
        assertEquals(ReleaseAssetKind.ANDROID_APK, GitHubDownloadStatsRepository.classifyAsset("Dare-World-Radio-3.8.0-Android.apk", "Android"))

        val winRel = GitHubDownloadStatsRepository.parseReleasesPageJson(winJson, "Windows")
        val andRel = GitHubDownloadStatsRepository.parseReleasesPageJson(andJson, "Android")
        val snap = GitHubDownloadStatsRepository.buildSnapshot(winRel, andRel, 1_765_650_000_000L)

        assertEquals(545L, snap.totalWindowsDownloads)
        assertEquals(420L, snap.windowsSetupDownloads)
        assertEquals(45L, snap.windowsPortableDownloads)
        assertEquals(80L, snap.windowsUpdateZipDownloads)
        assertEquals(245L, snap.windowsUpdateReleasesDownloads)
        assertEquals(360L, snap.totalAndroidDownloads)
        assertEquals(360L, snap.androidApkDownloads)
        assertEquals(210L, snap.androidUpdateReleasesDownloads)
        assertEquals(905L, snap.totalCombinedDownloads)
        assertEquals("3.8.0", snap.latestWindowsVersion)
        assertEquals("3.8.0", snap.latestAndroidVersion)
        assertEquals(4, snap.allReleasesHistory.size)
        assertTrue(snap.versionComparisons.any { it.version == "3.8.0" && it.combinedDownloads == 455L })

        val serialized = GitHubDownloadStatsRepository.serializeSnapshot(snap)
        val restored = GitHubDownloadStatsRepository.deserializeSnapshot(serialized)
        assertEquals(snap.totalCombinedDownloads, restored.totalCombinedDownloads)
        assertEquals(snap.allReleasesHistory.size, restored.allReleasesHistory.size)
        assertEquals(snap.fetchedAtEpochMs, restored.fetchedAtEpochMs)
    }

    @Test
    fun versionJson_isUnified380WithVersionCode30800() {
        val candidates = listOf(File("version.json"), File("../version.json"))
        val file = candidates.firstOrNull { it.exists() }
        assertTrue("version.json must exist", file != null)
        val text = file!!.readText(Charsets.UTF_8)
        assertTrue(text.contains("\"version\": \"4.3.5\""))
        assertTrue(text.contains("\"androidVersionCode\": 40305"))
        assertFalse(text.contains("\"version\": \"3.7.3\""))
    }
}
