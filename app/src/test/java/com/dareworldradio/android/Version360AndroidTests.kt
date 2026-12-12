// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.playlist.WebsiteStreamExtractor
import com.dareworldradio.android.data.update.GitHubReleaseChecker
import com.dareworldradio.android.data.update.UpdateCheckException
import com.dareworldradio.android.data.update.UpdateErrorKind
import com.dareworldradio.android.domain.metadata.NowPlayingMetadataParser
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.player.RadioAudioDspProcessor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class Version360AndroidTests {

    private val sampleSha = "b".repeat(64)

    @Test
    fun updaterDetects360FromDirectManifestWhenGitHubApiIsRateLimited403() = runTest {
        val manifestJson = """
            {
              "schema_version": 1,
              "application_id": "com.dareworldradio.android",
              "version_name": "3.6.0",
              "version_code": 30600,
              "min_sdk": 26,
              "target_sdk": 35,
              "apk_name": "Dare-World-Radio-3.6.0-Android.apk",
              "apk_size_bytes": 19500000,
              "apk_sha256": "$sampleSha",
              "published_at_utc": "2026-12-11T15:00:00Z",
              "prerelease": false
            }
        """.trimIndent()

        val checker = GitHubReleaseChecker(
            latestRedirectResolver = null,
            textFetcher = { url ->
                when {
                    url.contains("update-manifest.json") -> manifestJson
                    else -> throw IOException("HTTP 403 API rate limit exceeded")
                }
            },
        )

        // Upgrade from 3.5.0 (30500) -> 3.6.0 (30600) MUST trigger update
        val from350 = checker.checkForStableUpdate("3.5.0", 30500).getOrThrow()
        assertTrue(from350.isUpdateAvailable)
        assertNotNull(from350.latestStableRelease)
        assertEquals("3.6.0", from350.latestStableRelease!!.versionName)
        assertEquals(30600, from350.latestStableRelease!!.versionCode)
        assertEquals(sampleSha, from350.latestStableRelease!!.expectedSha256)

        // Short version "3.5" -> "3.6.0" MUST also trigger update
        val from35 = checker.checkForStableUpdate("3.5", 30500).getOrThrow()
        assertTrue(from35.isUpdateAvailable)

        // Already on 3.6.0 (30600) MUST NOT show update notification
        val on360 = checker.checkForStableUpdate("3.6.0", 30600).getOrThrow()
        assertFalse(on360.isUpdateAvailable)
    }

    @Test
    fun updaterNeverFalselyReportsUpToDateWhenAndroidSourcesFailAndUnifiedHasOnlyWindowsExe() = runTest {
        val windowsOnlyUnifiedJson = """
            [
              {
                "tag_name": "v3.6.0",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "Dare.World.Radio.3.6.0.Setup.exe",
                    "size": 195000000,
                    "browser_download_url": "https://example.test/Setup.exe"
                  }
                ]
              }
            ]
        """.trimIndent()

        val checker = GitHubReleaseChecker(
            latestRedirectResolver = null,
            textFetcher = { url ->
                when {
                    url == GitHubReleaseChecker.FALLBACK_UNIFIED_RELEASES_API_URL -> windowsOnlyUnifiedJson
                    else -> throw IOException("HTTP 403 rate limited")
                }
            },
        )

        val result = checker.checkForStableUpdate("3.5.0", 30500)
        assertTrue("Must return failure instead of false UP_TO_DATE", result.isFailure)
    }

    @Test
    fun updaterSeparatesTrueOfflineFromGitHubRateLimitServerDownTimeoutAndTls() = runTest {
        // 1. Internet OK, GitHub returns HTTP 403 -> GITHUB_RATE_LIMITED (never NO_INTERNET)
        val rateLimited = GitHubReleaseChecker(
            latestRedirectResolver = null,
            internetReachabilityChecker = { true },
            textFetcher = { throw IOException("HTTP 403 rate limit exceeded") },
        ).checkForStableUpdate("3.5.0", 30500)
        assertTrue(rateLimited.isFailure)
        assertEquals(UpdateErrorKind.GITHUB_RATE_LIMITED, (rateLimited.exceptionOrNull() as UpdateCheckException).kind)

        // 2. Internet OK, GitHub unreachable (DNS/socket error) -> SERVER_UNAVAILABLE (never NO_INTERNET)
        val serverDown = GitHubReleaseChecker(
            latestRedirectResolver = null,
            internetReachabilityChecker = { true },
            textFetcher = { throw UnknownHostException("github.com") },
        ).checkForStableUpdate("3.5.0", 30500)
        assertTrue(serverDown.isFailure)
        assertEquals(UpdateErrorKind.SERVER_UNAVAILABLE, (serverDown.exceptionOrNull() as UpdateCheckException).kind)

        // 3. Device truly offline -> NO_INTERNET
        val trulyOffline = GitHubReleaseChecker(
            latestRedirectResolver = null,
            internetReachabilityChecker = { false },
            textFetcher = { throw UnknownHostException("github.com") },
        ).checkForStableUpdate("3.5.0", 30500)
        assertTrue(trulyOffline.isFailure)
        assertEquals(UpdateErrorKind.NO_INTERNET, (trulyOffline.exceptionOrNull() as UpdateCheckException).kind)

        // 4. Internet OK, timeout -> TIMEOUT (never NO_INTERNET)
        val timedOut = GitHubReleaseChecker(
            latestRedirectResolver = null,
            internetReachabilityChecker = { true },
            textFetcher = { throw SocketTimeoutException("Read timed out") },
        ).checkForStableUpdate("3.5.0", 30500)
        assertTrue(timedOut.isFailure)
        assertEquals(UpdateErrorKind.TIMEOUT, (timedOut.exceptionOrNull() as UpdateCheckException).kind)

        // 5. Internet OK, TLS handshake error -> TLS_ERROR (never NO_INTERNET)
        val tlsFailed = GitHubReleaseChecker(
            latestRedirectResolver = null,
            internetReachabilityChecker = { true },
            textFetcher = { throw SSLHandshakeException("Certificate chain error") },
        ).checkForStableUpdate("3.5.0", 30500)
        assertTrue(tlsFailed.isFailure)
        assertEquals(UpdateErrorKind.TLS_ERROR, (tlsFailed.exceptionOrNull() as UpdateCheckException).kind)

        // 6. Skipping multiple versions (e.g. 2.6.5 / 3.0.0 -> 3.6.0) MUST detect update
        assertTrue(GitHubReleaseChecker.isReleaseNewer("3.6.0", 30600, "2.6.5", 20605))
        assertTrue(GitHubReleaseChecker.isReleaseNewer("3.6.0", 30600, "3.0.0", 30000))
        assertTrue(GitHubReleaseChecker.isReleaseNewer("3.6.0", 30600, "3.5.0", 30500))
        assertFalse(GitHubReleaseChecker.isReleaseNewer("3.6.0", 30600, "3.6.0", 30600))
    }

    @Test
    fun nowPlayingParserExtractsArtistAndTitleAndFiltersStationName() {
        val parsed = NowPlayingMetadataParser.parse(
            rawNowPlaying = "Bijelo Dugme - Đurđevdan",
            stationName = "Radio S",
        )
        assertTrue(parsed.hasTrackInfo)
        assertEquals("Bijelo Dugme", parsed.artist)
        assertEquals("Đurđevdan", parsed.title)
        assertEquals("Bijelo Dugme - Đurđevdan", parsed.displayText)

        val noise = NowPlayingMetadataParser.parse(rawNowPlaying = "Radio S", stationName = "Radio S")
        assertFalse(noise.hasTrackInfo)
    }

    @Test
    fun websiteStreamExtractorFindsMultiplePublicAudioStreams() {
        val html = """
            <html>
              <head><title>Radio Balkan | Uživo</title></head>
              <body>
                <audio src="https://stream.radiobalkan.rs/live.mp3"></audio>
                <script>
                  var hls = "https://hls.radiobalkan.rs/stream.m3u8";
                  var yt = "https://youtube.com/watch?v=abc";
                </script>
              </body>
            </html>
        """.trimIndent()
        val found = WebsiteStreamExtractor.extractStreamsFromHtml(html, URI("https://radiobalkan.rs/"))
        assertEquals(2, found.size)
        assertTrue(found.any { it.url == "https://stream.radiobalkan.rs/live.mp3" && it.formatLabel == "MP3" })
        assertTrue(found.any { it.url == "https://hls.radiobalkan.rs/stream.m3u8" && it.formatLabel == "HLS" })
        assertEquals("Radio Balkan", WebsiteStreamExtractor.extractSuggestedTitle(html))
    }

    @Test
    fun pcmDspProcessorComputesEffectiveBandsAndSoftLimitsCleanly() {
        val settings = AppSettings(
            equalizerEnabled = true,
            equalizerPreset = com.dareworldradio.android.domain.model.EqualizerPreset.CUSTOM,
            equalizerCustomBandsDb = listOf(6f, 4f, 2f, 0f, 0f, 3f, 0f, 0f, 2f, 4f),
            equalizerBassDb = 2f,
            bassBoostEnabled = true,
            bassBoostStrength = 50,
        )
        val effective = RadioAudioDspProcessor.computeEffective10BandsDb(settings)
        assertEquals(10, effective.size)
        // 6 + 2 (bass) + 8*0.5 (bassBoost) = 12 dB
        assertEquals(12.0f, effective[0], 0.01f)
        // Soft limiter leaves clean signals untouched and caps peaks below 1.0f
        assertEquals(0.5f, RadioAudioDspProcessor.softLimit(0.5f), 0.0001f)
        assertTrue(RadioAudioDspProcessor.softLimit(2.5f) < 1.0f)
    }
}
