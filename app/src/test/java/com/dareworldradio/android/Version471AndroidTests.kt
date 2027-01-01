// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import androidx.media3.common.PlaybackException
import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.stats.GitHubDownloadStatsRepository
import com.dareworldradio.android.data.stats.ReleaseAssetKind
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.player.AutoSkipDecision
import com.dareworldradio.android.player.StationAutoSkipCoordinator
import com.dareworldradio.android.player.StationQueueNavigator
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version471AndroidTests {

    private fun findRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val current = dir ?: return@repeat
            if (File(current, "version.json").exists() && File(current, "app").isDirectory) {
                return current
            }
            dir = current.parentFile
        }
        error("Could not locate dare-world-radio-android repository root.")
    }

    private fun station(uuid: String, name: String, url: String = "https://stream.example.com/$uuid") =
        RadioStation(
            stationUuid = uuid,
            name = name,
            streamUrl = url,
            resolvedUrl = url,
            country = "Bosnia and Herzegovina",
        )

    @Test
    fun singleFavoriteQueue_nextUntriedReturnsNullAllowingSeamlessCatalogFallback() {
        val avaz = station("fav-avaz", "AVAZ Radio", "https://stream.avaz.ba/live")
        val nav = StationQueueNavigator()
        nav.setStaticList(listOf(avaz, avaz), activeStation = avaz)

        // Duplicates are deduplicated so size is 1 and hasMultiple is false
        assertEquals(1, nav.size())
        assertFalse(nav.hasMultiple())

        val coord = StationAutoSkipCoordinator()
        coord.recordFailed(avaz)
        // Returns null when the only station in Favorites has already failed / been visited -> triggers catalog fallback
        assertNull(nav.nextUntried(isExcluded = { coord.isStationFailed(it) }, currentStationUuid = avaz.stationUuid))
    }

    @Test
    fun multiFavoriteQueue_deduplicatesAndWrapsCleanlyAcrossNextAndPrevious() {
        val s1 = station("f1", "AVAZ Radio")
        val s2 = station("f2", "Radio Beograd 1")
        val s3 = station("f3", "BN Radio")
        val nav = StationQueueNavigator()
        nav.setStaticList(listOf(s1, s1, s2, s3), activeStation = s1)

        assertEquals(3, nav.size())
        assertTrue(nav.hasMultiple())
        assertEquals("f2", nav.next("f1")?.stationUuid)
        assertEquals("f3", nav.next("f2")?.stationUuid)
        assertEquals("f1", nav.next("f3")?.stationUuid)
        assertEquals("f3", nav.previous("f1")?.stationUuid)
    }

    @Test
    fun autoSkipCoordinator_handlesFastFailOfflineLoopLimitAndUntriedSelection() {
        val broken1 = station("b1", "Dead Radio 1")
        val broken2 = station("b2", "Dead Radio 2")
        val working = station("ok1", "Working Radio")

        assertTrue(StationAutoSkipCoordinator.isPermanentStreamErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        assertTrue(StationAutoSkipCoordinator.isPermanentStreamErrorCode(PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE))
        assertTrue(
            StationAutoSkipCoordinator.shouldFastSkipWithoutRetries(
                autoSkipEnabled = true,
                autoReconnectEnabled = true,
                hasPlayedAudioInSession = false,
                isPermanentError = false,
            )
        )
        assertFalse(
            StationAutoSkipCoordinator.shouldFastSkipWithoutRetries(
                autoSkipEnabled = true,
                autoReconnectEnabled = true,
                hasPlayedAudioInSession = true,
                isPermanentError = false,
            )
        )

        val coord = StationAutoSkipCoordinator(maxConsecutiveSkips = 2)
        assertEquals(AutoSkipDecision.DISABLED, coord.tryBeginAutoSkip(false, true, broken1))
        assertEquals(AutoSkipDecision.OFFLINE, coord.tryBeginAutoSkip(true, false, broken1))
        assertEquals(AutoSkipDecision.PROCEED, coord.tryBeginAutoSkip(true, true, broken1))
        assertEquals(AutoSkipDecision.ALREADY_SKIPPING, coord.tryBeginAutoSkip(true, true, broken1))

        val next1 = coord.pickNextUntried(listOf(broken1, broken2, working), broken1)
        assertEquals("b2", next1?.stationUuid)
        coord.endSkipAttempt()

        assertEquals(AutoSkipDecision.PROCEED, coord.tryBeginAutoSkip(true, true, broken2))
        val next2 = coord.pickNextUntried(listOf(broken1, broken2, working), broken2)
        assertEquals("ok1", next2?.stationUuid)
        coord.endSkipAttempt()

        assertEquals(AutoSkipDecision.LIMIT_REACHED, coord.tryBeginAutoSkip(true, true, working))

        val prevGen = coord.currentGeneration()
        coord.reset()
        assertFalse(coord.isCurrentGeneration(prevGen))
        assertEquals(0, coord.consecutiveSkipCount())
    }

    @Test
    fun version471_metadataLocalesHistoryAndLinuxRpmClassificationAreSynchronized() {
        val root = findRepoRoot()
        val vJson = JSONObject(File(root, "version.json").readText(Charsets.UTF_8))
        assertEquals("4.7.1", vJson.getString("version"))
        assertEquals("4.7.1.0", vJson.getString("assemblyVersion"))
        assertEquals(40701, vJson.getInt("androidVersionCode"))
        assertEquals("v4.7.1", vJson.getString("releaseTag"))

        val rawHistory = File(root, "app/src/main/assets/catalog/version-history.json").readText(Charsets.UTF_8)
        val releases = VersionHistoryRepository.parseJson(rawHistory)
        assertTrue(releases.isNotEmpty())
        assertEquals("4.7.1", releases.first().version)

        assertEquals(
            ReleaseAssetKind.LINUX_RPM,
            GitHubDownloadStatsRepository.classifyAsset("Dare-World-Radio-Linux-4.7.1-1.x86_64.rpm", "Linux"),
        )

        val resDir = File(root, "app/src/main/res")
        val valueDirs = resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }?.toList().orEmpty()
        assertEquals(27, valueDirs.size)

        val requiredKeys = listOf(
            "msg_single_favorite_switched_to_catalog",
            "msg_auto_skipping_broken_station",
            "msg_auto_skip_stopped_limit",
            "msg_auto_skip_no_working_station",
        )
        valueDirs.forEach { dir ->
            val xml = File(dir, "strings.xml").readText(Charsets.UTF_8)
            requiredKeys.forEach { key ->
                assertTrue("Missing '$key' in ${dir.name}/strings.xml", xml.contains("name=\"$key\""))
            }
        }
    }
}
