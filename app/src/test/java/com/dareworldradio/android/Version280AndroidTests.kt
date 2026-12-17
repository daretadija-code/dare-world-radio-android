// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.CatalogScope
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.sync.FavoritesUniversalImporter
import com.dareworldradio.android.recording.IcyStreamTrackSplitter
import com.dareworldradio.android.recording.RecordingTimerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Version280AndroidTests {

    @Test
    fun icyStreamTrackSplitterParsesAndSanitizesTrackFileName() {
        val raw = "StreamTitle='Zdravko Čolić - Ti možeš sve';StreamUrl='';"
        val parsed = IcyStreamTrackSplitter.parseStreamTitle(raw)
        assertEquals("Zdravko Čolić - Ti možeš sve", parsed)

        val clean = IcyStreamTrackSplitter.normalizeTrackTitle(parsed, "BN Radio Bijeljina")
        assertEquals("Zdravko Čolić - Ti možeš sve", clean)

        val fileName = IcyStreamTrackSplitter.buildFileName(
            stationName = "BN Radio Bijeljina",
            trackTitle = clean,
            extension = ".mp3",
            nowMillis = 1765000000000L,
        )
        assertEquals("Zdravko_Colic_Ti_mozes_sve.mp3", fileName)
        assertEquals(
            IcyStreamTrackSplitter.trackDedupKey("Zdravko Čolić - Ti možeš sve"),
            IcyStreamTrackSplitter.trackDedupKey("zdravko colic   ti mozes sve"),
        )
    }

    @Test
    fun icyStreamTrackSplitterIgnoresStationEchoAndFormatsHelpers() {
        assertEquals("", IcyStreamTrackSplitter.normalizeTrackTitle("BN Radio Bijeljina", "BN Radio Bijeljina"))
        assertEquals("", IcyStreamTrackSplitter.normalizeTrackTitle("   -  ", "Radio"))
        assertEquals("00:01:05", IcyStreamTrackSplitter.formatDuration(65L))
        assertEquals("01:00:05", IcyStreamTrackSplitter.formatDuration(3605L))
        assertEquals(".mp3", IcyStreamTrackSplitter.extensionForContentType("audio/mpeg", "https://stream.radiobn.net/;.mp3"))
        assertEquals(".aac", IcyStreamTrackSplitter.extensionForContentType("audio/aacp", "https://example.com/live"))
    }

    @Test
    fun favoritesUniversalImporterSupportsCsvJsonM3uAndDeduplicates() {
        val existing = listOf(
            FavoriteStation(
                stationUuid = "961d91a2-0601-11e8-ae97-52543be04c81",
                addedAtUtc = "2026-12-06T00:00:00Z",
                snapshotName = "BN Radio Bijeljina",
                snapshotUrl = "https://stream.radiobn.net/;.mp3",
                snapshotCountry = "Bosnia and Herzegovina",
                snapshotCity = "Bijeljina",
            )
        )

        // CSV with ExYu Radio / RadioBox alias headers
        val csv = """
            station,stream_url,country,city,genre
            BN Radio Bijeljina,http://stream.radiobn.net/;.mp3/,BA,Bijeljina,Folk
            Radio Beograd 1,https://rtsradio-live.morescreens.com/RTS_2_001/playlist.m3u8,RS,Beograd,News
            Bad Station,ftp://invalid.example/live.mp3,RS,Nis,Pop
        """.trimIndent()

        val preview = FavoritesUniversalImporter.parseForPreview(csv, "exyu_export.csv", existing)
        assertEquals("CSV", preview.sourceFormat)
        assertEquals(1, preview.newFavorites.size)
        assertEquals("Radio Beograd 1", preview.newFavorites.first().snapshotName)
        assertEquals(1, preview.duplicateCount)
        assertEquals(1, preview.invalidUrlCount)

        // Export CSV round-trip
        val exportedCsv = FavoritesUniversalImporter.exportToCsv(existing)
        assertTrue(exportedCsv.contains("BN Radio Bijeljina"))
        assertTrue(exportedCsv.contains("https://stream.radiobn.net/;.mp3"))
    }

    @Test
    fun favoritesUniversalImporterParsesM3uAndValidatesUrls() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1,BN Radio Bijeljina
            https://stream.radiobn.net/;.mp3
            #EXTINF:-1,Invalid Link
            javascript:alert(1)
        """.trimIndent()

        val preview = FavoritesUniversalImporter.parseForPreview(m3u, "favorites.m3u", emptyList())
        assertEquals("M3U", preview.sourceFormat)
        assertEquals(1, preview.newFavorites.size)
        assertEquals("BN Radio Bijeljina", preview.newFavorites.first().snapshotName)
        assertTrue(FavoritesUniversalImporter.isValidHttpUrl("https://stream.radiobn.net/;.mp3"))
        assertFalse(FavoritesUniversalImporter.isValidHttpUrl("file:///etc/passwd"))
    }

    @Test
    fun recordingTimerComputesFutureTriggerAndRollsToNextDayWhenPassed() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 6, 21, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val laterToday = RecordingTimerManager.computeNextTriggerMillis(22, 0, now)
        assertTrue(laterToday > now)
        assertEquals(30 * 60_000L, laterToday - now)

        val tomorrow = RecordingTimerManager.computeNextTriggerMillis(21, 0, now)
        assertTrue(tomorrow > now)
        assertEquals(23 * 3600_000L + 30 * 60_000L, tomorrow - now)
    }

    @Test
    fun slovenianLanguageCatalogScopeAndEqualizerPresetsResolveCleanly() {
        assertEquals(AppLanguage.SL, AppLanguage.fromTag("sl"))
        // 3.8.5: unknown/missing preference means Automatic (phone language), never forced Serbian
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("unknown"))
        assertEquals(CatalogScope.DOMESTIC_ONLY, CatalogScope.fromName("DOMESTIC_ONLY"))
        assertEquals(CatalogScope.WORLD_ONLY, CatalogScope.fromName("world_only"))
        assertEquals(RecordingMode.SPLIT_BY_TRACK, RecordingMode.fromName("SPLIT_BY_TRACK"))

        assertEquals(19, EqualizerPreset.entries.size)
        EqualizerPreset.entries.forEach { preset ->
            assertEquals("Preset ${preset.name} must have 10 bands", 10, preset.bandsDb.size)
        }
    }
}
