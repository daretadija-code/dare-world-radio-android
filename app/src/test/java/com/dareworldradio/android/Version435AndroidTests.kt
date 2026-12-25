// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.domain.metadata.NowPlayingMetadataParser
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version435AndroidTests {

    @Test
    fun appLanguage_supportsAll27ManualLanguages() {
        assertEquals(27, AppLanguage.manualLanguages.size)
        assertEquals(AppLanguage.BG, AppLanguage.matchLocale("bg"))
        assertEquals(AppLanguage.RO, AppLanguage.matchLocale("ro"))
        assertEquals(AppLanguage.EL, AppLanguage.matchLocale("el"))
        assertEquals(AppLanguage.SQ, AppLanguage.matchLocale("sq"))
        assertEquals(AppLanguage.AR, AppLanguage.matchLocale("ar"))
        assertEquals(AppLanguage.JA, AppLanguage.matchLocale("ja"))
        assertEquals(AppLanguage.ZH_CN, AppLanguage.matchLocale("zh", region = "CN"))
    }

    @Test
    fun nowPlayingMetadataParser_handlesArtistSongMojibakeAndNoiseSafely() {
        val parsed = NowPlayingMetadataParser.parse(
            rawNowPlaying = "Zdravko Čolić - Ti si mi u krvi",
            stationName = "Radio S",
        )
        assertTrue(parsed.hasTrackInfo)
        assertEquals("Zdravko Čolić", parsed.artist)
        assertEquals("Ti si mi u krvi", parsed.title)

        val stationEcho = NowPlayingMetadataParser.parse(
            rawNowPlaying = "Radio S",
            stationName = "Radio S",
        )
        assertFalse(stationEcho.hasTrackInfo)

        val empty = NowPlayingMetadataParser.parse(null, null, null, "Radio S")
        assertFalse(empty.hasTrackInfo)
    }

    @Test
    fun appSettings_435DefaultsAreValid() {
        val defaults = AppSettings()
        assertEquals(15, defaults.playbackBufferSeconds)
        assertEquals(5, defaults.maxReconnectAttempts)
        assertFalse(defaults.autoSkipBrokenStation)
        assertTrue(defaults.fadeOnPlayStopEnabled)
        assertTrue(defaults.notifyOnStreamError)
        assertTrue(defaults.announceSongChanges)
        assertEquals(250, defaults.maxHistoryItems)
    }

    @Test
    fun radioPlaybackService_icyPollerDoesNotAccessExoPlayerOnBackgroundThread() {
        val serviceFile = listOf(
            File("src/main/java/com/dareworldradio/android/player/RadioPlaybackService.kt"),
            File("app/src/main/java/com/dareworldradio/android/player/RadioPlaybackService.kt"),
        ).first { it.exists() }
        val source = serviceFile.readText(Charsets.UTF_8)
        val pollerStart = source.indexOf("icyPollerJob = serviceScope.launch(Dispatchers.IO)")
        assertTrue("ICY poller coroutine must exist", pollerStart >= 0)
        val pollerEnd = source.indexOf("override fun onDestroy()", pollerStart)
        val pollerBlock = source.substring(pollerStart, pollerEnd)
        assertFalse(
            "ICY poller on Dispatchers.IO must NEVER call currentStationUuid() (touches ExoPlayer off Main thread)",
            pollerBlock.contains("currentStationUuid()"),
        )
        assertFalse(
            "ICY poller on Dispatchers.IO must NEVER access exoPlayer directly",
            pollerBlock.contains("exoPlayer"),
        )
        assertTrue(
            "ICY poller must check @Volatile activeStationUuid",
            pollerBlock.contains("activeStationUuid"),
        )
    }
}
