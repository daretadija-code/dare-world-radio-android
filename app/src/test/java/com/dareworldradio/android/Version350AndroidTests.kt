// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.update.GitHubReleaseChecker
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.accessibility.PluralFormatter
import com.dareworldradio.android.ui.share.StationShareHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class Version350AndroidTests {

    @Test
    fun slovenianDualGrammarHandlesAllCasesAccurately() {
        assertEquals("0 postaj", PluralFormatter.formatStationCount(0, "sl"))
        assertEquals("1 postaja", PluralFormatter.formatStationCount(1, "sl"))
        assertEquals("2 postaji", PluralFormatter.formatStationCount(2, "sl"))
        assertEquals("3 postaje", PluralFormatter.formatStationCount(3, "sl"))
        assertEquals("4 postaje", PluralFormatter.formatStationCount(4, "sl"))
        assertEquals("5 postaj", PluralFormatter.formatStationCount(5, "sl"))
        assertEquals("6 postaj", PluralFormatter.formatStationCount(6, "sl"))
        assertEquals("7 postaj", PluralFormatter.formatStationCount(7, "sl"))
        assertEquals("11 postaj", PluralFormatter.formatStationCount(11, "sl"))
        assertEquals("12 postaj", PluralFormatter.formatStationCount(12, "sl"))
        assertEquals("13 postaj", PluralFormatter.formatStationCount(13, "sl"))
        assertEquals("14 postaj", PluralFormatter.formatStationCount(14, "sl"))
        assertEquals("100 postaj", PluralFormatter.formatStationCount(100, "sl"))
        assertEquals("101 postaja", PluralFormatter.formatStationCount(101, "sl"))
        assertEquals("102 postaji", PluralFormatter.formatStationCount(102, "sl"))
        assertEquals("103 postaje", PluralFormatter.formatStationCount(103, "sl"))
        assertEquals("104 postaje", PluralFormatter.formatStationCount(104, "sl"))
        assertEquals("105 postaj", PluralFormatter.formatStationCount(105, "sl"))

        assertEquals("1 država", PluralFormatter.formatCountryCount(1, "sl"))
        assertEquals("2 državi", PluralFormatter.formatCountryCount(2, "sl"))
        assertEquals("3 države", PluralFormatter.formatCountryCount(3, "sl"))
        assertEquals("5 držav", PluralFormatter.formatCountryCount(5, "sl"))

        assertEquals("1 mesto", PluralFormatter.formatCityCount(1, "sl"))
        assertEquals("2 mesti", PluralFormatter.formatCityCount(2, "sl"))
        assertEquals("3 mesta", PluralFormatter.formatCityCount(3, "sl"))
        assertEquals("5 mest", PluralFormatter.formatCityCount(5, "sl"))

        assertEquals("1 priljubljena postaja", PluralFormatter.formatFavoritesCount(1, "sl"))
        assertEquals("2 priljubljeni postaji", PluralFormatter.formatFavoritesCount(2, "sl"))
        assertEquals("3 priljubljene postaje", PluralFormatter.formatFavoritesCount(3, "sl"))
        assertEquals("5 priljubljenih postaj", PluralFormatter.formatFavoritesCount(5, "sl"))

        assertEquals("1 različica", PluralFormatter.formatVersionsCount(1, "sl"))
        assertEquals("2 različici", PluralFormatter.formatVersionsCount(2, "sl"))
        assertEquals("3 različice", PluralFormatter.formatVersionsCount(3, "sl"))
        assertEquals("21 različic", PluralFormatter.formatVersionsCount(21, "sl"))
    }

    @Test
    fun updateCheckerFindsNewerAndroidReleaseOverOlderUnifiedRepo_AndNeverFalselyClaimsUpToDate() = runBlocking {
        val sha = "a".repeat(64)
        val androidRepoJson = """[
            {"tag_name":"v3.6.0","draft":false,"prerelease":false,"published_at":"2026-12-09T00:00:00Z","body":"Release 3.6.0","html_url":"https://github.com/daretadija-code/dare-world-radio-android/releases/tag/v3.6.0","assets":[
                {"name":"Dare-World-Radio-3.6.0-Android.apk","size":19000000,"browser_download_url":"https://github.com/daretadija-code/dare-world-radio-android/releases/download/v3.6.0/Dare-World-Radio-3.6.0-Android.apk","digest":"sha256:$sha"}
            ]}
        ]"""
        val unifiedRepoOldApkJson = """[
            {"tag_name":"v2.8.0","draft":false,"prerelease":false,"published_at":"2026-12-06T00:00:00Z","body":"Old 2.8.0","html_url":"https://github.com/daretadija-code/dare-world-radio/releases/tag/v2.8.0","assets":[
                {"name":"Dare-World-Radio-2.8.0-Android.apk","size":18000000,"browser_download_url":"https://github.com/daretadija-code/dare-world-radio/releases/download/v2.8.0/Dare-World-Radio-2.8.0-Android.apk","digest":"sha256:$sha"}
            ]}
        ]"""

        // Even if primary & fallback both return releases, highest semantic version (3.6.0) MUST win over 2.8.0
        val checker = GitHubReleaseChecker(
            releasesApiUrl = "https://primary.test/releases",
            fallbackReleasesApiUrl = "https://fallback.test/releases",
            directManifestFallbackUrl = null,
            latestRedirectResolver = null,
            textFetcher = { url ->
                if (url.contains("primary")) unifiedRepoOldApkJson else androidRepoJson
            },
        )
        val res = checker.checkForStableUpdate("3.5.0", 30500)
        assertTrue(res.isSuccess)
        val outcome = res.getOrThrow()
        assertTrue("Must detect 3.6.0 as newer than 3.5.0", outcome.isUpdateAvailable)
        assertEquals("3.6.0", outcome.latestStableRelease?.versionName)

        // When GitHub API hits 403 rate limit, direct manifest fallback resolves update cleanly
        val manifestJson = """{"version_name":"3.6.0","version_code":30600,"min_sdk":26,"application_id":"com.dareworldradio.android","apk_name":"Dare-World-Radio-3.6.0-Android.apk","apk_size_bytes":19000000,"apk_sha256":"$sha"}"""
        val fallbackChecker = GitHubReleaseChecker(
            releasesApiUrl = "https://api.fail/1",
            fallbackReleasesApiUrl = "https://api.fail/2",
            directManifestFallbackUrl = "https://direct.test/update-manifest.json",
            latestRedirectResolver = null,
            textFetcher = { url ->
                if (url.contains("update-manifest.json")) manifestJson else throw IOException("HTTP 403")
            },
        )
        val fbRes = fallbackChecker.checkForStableUpdate("3.5.0", 30500)
        assertTrue(fbRes.isSuccess)
        assertTrue(fbRes.getOrThrow().isUpdateAvailable)
        assertEquals("3.6.0", fbRes.getOrThrow().latestStableRelease?.versionName)

        // When ALL endpoints fail, MUST return Result.failure (NEVER Result.success / UP_TO_DATE)
        val failingChecker = GitHubReleaseChecker(
            releasesApiUrl = "https://api.fail/1",
            fallbackReleasesApiUrl = "https://api.fail/2",
            directManifestFallbackUrl = "https://api.fail/3",
            latestRedirectResolver = null,
            textFetcher = { throw IOException("Network offline") },
        )
        val errRes = failingChecker.checkForStableUpdate("3.5.0", 30500)
        assertTrue("Failed check must return failure, never UP_TO_DATE", errRes.isFailure)
    }

    @Test
    fun stationShareHelperRoundTripsDeepLinkAndIncludesAllRequiredFields() {
        val station = RadioStation(
            stationUuid = "dwr-share-test-1",
            name = "Radio Beograd 1",
            streamUrl = "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8",
            resolvedUrl = "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8",
            country = "Serbia",
            city = "Beograd",
        )
        val link = StationShareHelper.buildDeepLink(station)
        assertTrue(link.startsWith("dareworldradio://station?"))

        val parsed = StationShareHelper.parseDeepLink(link)
        assertNotNull(parsed)
        assertEquals(station.name, parsed!!.name)
        assertEquals(station.effectiveStreamUrl, parsed.effectiveStreamUrl)
        assertEquals(station.country, parsed.country)
        assertEquals(station.city, parsed.city)
        assertEquals(station.stationUuid, parsed.stationUuid)

        assertNull(StationShareHelper.parseDeepLink("dareworldradio://station?name=Bad&url=javascript:alert(1)"))

        val msg = StationShareHelper.buildShareMessage(
            station = station,
            openInAppLabel = "Otvori u Dare World Radio",
            downloadAndroidLabel = "Preuzmi za Android",
            downloadWindowsLabel = "Preuzmi za Windows",
        )
        assertTrue(msg.contains("Radio Beograd 1"))
        assertTrue(msg.contains("Serbia"))
        assertTrue(msg.contains("https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8"))
        assertTrue(msg.contains("dareworldradio://station?"))
        assertTrue(msg.contains("Dare World Radio"))
        assertTrue(msg.contains(GitHubReleaseChecker.ANDROID_LATEST_DOWNLOAD_URL))
        assertTrue(msg.contains(GitHubReleaseChecker.WINDOWS_LATEST_DOWNLOAD_URL))
    }
}
