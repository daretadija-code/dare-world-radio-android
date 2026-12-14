// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.history.VersionPlatformFilter
import com.dareworldradio.android.data.update.GitHubReleaseChecker
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AudioOutputMode
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.model.RecordingFormat
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.RecordingQuality
import com.dareworldradio.android.player.StationQueueNavigator
import com.dareworldradio.android.recording.IcyStreamTrackSplitter
import com.dareworldradio.android.recording.RecordingTimerManager
import com.dareworldradio.android.recording.SavedRecordingsRepository
import com.dareworldradio.android.recording.ScheduledRecordingConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class RecordingAndFullCatalogNavigationTests {

    private fun resolveRepoFile(vararg relativeCandidates: String): File {
        for (rel in relativeCandidates) {
            val f = File(rel)
            if (f.exists()) return f
        }
        error("File not found in any candidate path: ${relativeCandidates.joinToString()}")
    }

    private fun syntheticStations(count: Int, country: String = "Serbia", code: String = "RS"): List<RadioStation> =
        (1..count).map { i ->
            RadioStation(
                stationUuid = "st-%s-%05d".format(code.lowercase(), i),
                name = "$country Radio %04d".format(i),
                streamUrl = "https://stream.example.invalid/$code/$i.mp3",
                resolvedUrl = "https://stream.example.invalid/$code/$i.mp3",
                country = country,
                countryCode = code,
            )
        }

    @Test
    fun fullCatalogNavigation_crossesStation50To51And1050To1WithoutSkippingOrRepeating() {
        val all1050 = syntheticStations(1050, country = "World", code = "WD")
        val nav = StationQueueNavigator(pageSize = 50, maxCachedPages = 6)

        // Seed ONLY the initial UI page (first 50 stations) while reporting true totalCount = 1050
        nav.setPagedCatalog(
            totalCount = all1050.size,
            activeStation = all1050[0],
            activeIndex = 0,
            seedOffset = 0,
            seedStations = all1050.take(50),
            fetcher = { offset, limit ->
                if (offset >= all1050.size) emptyList()
                else all1050.subList(offset, (offset + limit).coerceAtMost(all1050.size))
            },
        )

        assertEquals(1050, nav.size())
        assertTrue(nav.hasMultiple())
        assertEquals(all1050[0].stationUuid, nav.currentStation()?.stationUuid)

        // Walk forward through EVERY SINGLE station 1 -> 2 -> ... -> 49 -> 50 -> 51 -> ... -> 1050
        val visited = ArrayList<String>(1050)
        visited.add(nav.currentStation()!!.stationUuid)
        for (expectedIdx in 1 until all1050.size) {
            val next = nav.next()
            assertNotNull("Next station must not be null at index $expectedIdx", next)
            assertEquals("Mismatch at station #${expectedIdx + 1}", all1050[expectedIdx].stationUuid, next!!.stationUuid)
            visited.add(next.stationUuid)
        }

        // Verify zero skips & zero duplicates across all 1,050 stations
        assertEquals(1050, visited.size)
        assertEquals(1050, visited.toSet().size)

        // Specifically verify wrap-around from last (#1050) -> first (#1)
        val wrappedFirst = nav.next()
        assertEquals(all1050[0].stationUuid, wrappedFirst?.stationUuid)

        // Specifically verify Previous from first (#1) -> wraps to last (#1050)
        val wrappedLast = nav.previous()
        assertEquals(all1050[1049].stationUuid, wrappedLast?.stationUuid)

        // Walk backward across the 51 -> 50 -> 49 boundary
        // Jump to station #52 (index 51) via a fresh paged setup and verify backward transitions
        nav.setPagedCatalog(
            totalCount = all1050.size,
            activeStation = all1050[51],
            activeIndex = 51,
            seedOffset = 0,
            seedStations = all1050.take(50),
            fetcher = { offset, limit ->
                if (offset >= all1050.size) emptyList()
                else all1050.subList(offset, (offset + limit).coerceAtMost(all1050.size))
            },
        )
        assertEquals(all1050[50].stationUuid, nav.previous()?.stationUuid) // #51
        assertEquals(all1050[49].stationUuid, nav.previous()?.stationUuid) // #50
        assertEquals(all1050[48].stationUuid, nav.previous()?.stationUuid) // #49
        assertEquals(all1050[49].stationUuid, nav.next()?.stationUuid)     // #50
        assertEquals(all1050[50].stationUuid, nav.next()?.stationUuid)     // #51
    }

    @Test
    fun countryAndFavoritesNavigation_respectsSelectedScopeWithFullWrapAround() {
        val serbia120 = syntheticStations(120, country = "Serbia", code = "RS")
        val nav = StationQueueNavigator(pageSize = 50, maxCachedPages = 4)

        // Serbia country filter (120 stations) seeded with 50 stations
        nav.setPagedCatalog(
            totalCount = serbia120.size,
            activeStation = serbia120[48], // #49
            activeIndex = 48,
            seedOffset = 0,
            seedStations = serbia120.take(50),
            fetcher = { offset, limit ->
                if (offset >= serbia120.size) emptyList()
                else serbia120.subList(offset, (offset + limit).coerceAtMost(serbia120.size))
            },
        )
        assertEquals(serbia120[49].stationUuid, nav.next()?.stationUuid) // #50
        assertEquals(serbia120[50].stationUuid, nav.next()?.stationUuid) // #51 (MUST NOT wrap to #1!)

        // Favorites static queue (75 stations)
        val favs75 = syntheticStations(75, country = "Favorites", code = "FV")
        nav.setStaticList(favs75, activeStation = favs75[49]) // #50
        assertEquals(75, nav.size())
        assertEquals(favs75[50].stationUuid, nav.next()?.stationUuid) // #51
        nav.setStaticList(favs75, activeStation = favs75[74]) // #75
        assertEquals(favs75[0].stationUuid, nav.next()?.stationUuid)  // wraps #75 -> #1
        assertEquals(favs75[74].stationUuid, nav.previous()?.stationUuid) // wraps #1 -> #75
    }

    @Test
    fun recordingHelpers_handleCustomNameTrackSplitDedupSyncAndFormatResolution() {
        // Custom name in SingleFile mode
        val custom = IcyStreamTrackSplitter.buildRecordingFileName(
            stationName = "Radio Beograd 1",
            customName = "Jutarnji program 07h",
            trackTitle = null,
            extension = ".mp3",
        )
        assertEquals("Jutarnji_program_07h.mp3", custom)

        // Duplicate prevention
        val existing = setOf("jutarnji_program_07h.mp3", "jutarnji_program_07h_2.mp3")
        assertEquals(
            "Jutarnji_program_07h_3.mp3",
            IcyStreamTrackSplitter.ensureUniqueFileName("Jutarnji_program_07h.mp3", existing),
        )

        // Format resolution never mislabels explicit stream codec
        assertEquals(".aac", IcyStreamTrackSplitter.resolveExtension(RecordingFormat.MP3, "audio/aacp", "https://ex/live"))
        assertEquals(".mp3", IcyStreamTrackSplitter.resolveExtension(RecordingFormat.MP3, "audio/mpeg", "https://ex/live"))
        assertEquals(".ogg", IcyStreamTrackSplitter.resolveExtension(RecordingFormat.OGG, "application/octet-stream", "https://ex/live"))
        assertEquals(".aac", IcyStreamTrackSplitter.resolveExtension(RecordingFormat.AUTO, "audio/aac", "https://ex/live"))

        // Audio frame sync offset for clean Pause -> Resume join
        val buf = byteArrayOf(0x12, 0x34, 0x00, 0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64)
        assertEquals(3, IcyStreamTrackSplitter.findAudioFrameSyncOffset(buf, buf.size, ".mp3"))
        assertEquals(0, IcyStreamTrackSplitter.findAudioFrameSyncOffset(buf, buf.size, ".ogg"))

        // Time formatting for seekbar
        assertEquals("00:00", IcyStreamTrackSplitter.formatTimeMs(0L))
        assertEquals("02:05", IcyStreamTrackSplitter.formatTimeMs(125_000L))
        assertEquals("01:05:09", IcyStreamTrackSplitter.formatTimeMs(3_909_000L))

        // Saved recordings file filter
        assertTrue(SavedRecordingsRepository.isAudioFileName("Zdravko_Colic_Ti_mozes_sve.mp3"))
        assertTrue(SavedRecordingsRepository.isAudioFileName("Show.aac"))
        assertFalse(SavedRecordingsRepository.isAudioFileName("notes.txt"))
    }

    @Test
    fun scheduledRecording_supports0700DateUnlimitedEndTimeAndMultipleJsonRoundTrip() {
        // Test 07:00 scheduling before and after 07:00
        val before7 = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.DECEMBER, 14, 6, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val trigSameDay = RecordingTimerManager.computeNextTriggerMillis(7, 0, before7)
        val calSame = Calendar.getInstance().apply { timeInMillis = trigSameDay }
        assertEquals(14, calSame.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, calSame.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, calSame.get(Calendar.MINUTE))

        val after7 = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.DECEMBER, 14, 8, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val trigNextDay = RecordingTimerManager.computeNextTriggerMillis(7, 0, after7)
        val calNext = Calendar.getInstance().apply { timeInMillis = trigNextDay }
        assertEquals(15, calNext.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, calNext.get(Calendar.HOUR_OF_DAY))

        // Duration calculation between start & end time (same day + midnight crossing)
        assertEquals(90, RecordingTimerManager.computeDurationMinutesBetween(7, 0, 8, 30))
        assertEquals(90, RecordingTimerManager.computeDurationMinutesBetween(23, 30, 1, 0))

        // Multiple schedules JSON round-trip (one unlimited, one split-by-track with end time)
        val s1 = ScheduledRecordingConfig(
            id = "sched-0700",
            enabled = true,
            stationUuid = "uuid-1",
            stationName = "Radio Beograd 1",
            streamUrl = "https://rts.example/rb1.mp3",
            year = 2026,
            month = 12,
            dayOfMonth = 15,
            startHour = 7,
            startMinute = 0,
            durationMinutes = 0, // unlimited!
            mode = RecordingMode.SINGLE_FILE,
            format = RecordingFormat.MP3,
            quality = RecordingQuality.HIGH_192,
            triggerAtMillis = trigNextDay,
        )
        val s2 = ScheduledRecordingConfig(
            id = "sched-2100",
            enabled = true,
            stationUuid = "uuid-2",
            stationName = "BN Radio",
            streamUrl = "https://bn.example/live.mp3",
            year = 2026,
            month = 12,
            dayOfMonth = 15,
            startHour = 21,
            startMinute = 0,
            durationMinutes = 120,
            endHour = 23,
            endMinute = 0,
            mode = RecordingMode.SPLIT_BY_TRACK,
            format = RecordingFormat.AUTO,
            quality = RecordingQuality.ORIGINAL,
            triggerAtMillis = trigNextDay + 14 * 3600_000L,
        )
        assertTrue(s1.isUnlimitedDuration)
        assertFalse(s2.isUnlimitedDuration)

        val encoded = RecordingTimerManager.encodeSchedulesJson(listOf(s2, s1))
        val decoded = RecordingTimerManager.decodeSchedulesJson(encoded)
        assertEquals(2, decoded.size)
        // Sorted chronologically by triggerAtMillis -> 07:00 first!
        assertEquals("sched-0700", decoded[0].id)
        assertEquals("07:00", decoded[0].formattedStartTime)
        assertTrue(decoded[0].isUnlimitedDuration)
        assertEquals(RecordingFormat.MP3, decoded[0].format)
        assertEquals(RecordingQuality.HIGH_192, decoded[0].quality)

        assertEquals("sched-2100", decoded[1].id)
        assertEquals(RecordingMode.SPLIT_BY_TRACK, decoded[1].mode)
        assertEquals("23:00", decoded[1].formattedEndTime)
        assertEquals(120, decoded[1].durationMinutes)
    }

    @Test
    fun equalizerFactoryDefaultsAndAllFourLocalesStringsAreComplete() {
        val defaults = AppSettings()
        assertFalse(defaults.equalizerEnabled)
        assertEquals(EqualizerPreset.NORMAL, defaults.equalizerPreset)
        assertEquals(List(EqualizerPreset.BAND_COUNT) { 0f }, defaults.equalizerCustomBandsDb)
        assertEquals(0f, defaults.equalizerPreampDb, 0.001f)
        assertEquals(0f, defaults.equalizerBassDb, 0.001f)
        assertEquals(0f, defaults.equalizerMidDb, 0.001f)
        assertEquals(0f, defaults.equalizerTrebleDb, 0.001f)
        assertFalse(defaults.bassBoostEnabled)
        assertFalse(defaults.virtualSurroundEnabled)
        assertFalse(defaults.loudnessEnabled)
        assertEquals(0, defaults.audioBalance)
        assertEquals(AudioOutputMode.STEREO, defaults.audioOutputMode)

        val locales = listOf("values", "values-b+sr+Latn", "values-b+sr+Cyrl", "values-sl")
        val requiredKeys = listOf(
            "action_cancel", "action_save", "action_delete",
            "eq_reset_defaults", "eq_reset_defaults_a11y",
            "settings_cat_recording", "settings_cat_recording_sub",
            "rec_open_full_hub_btn", "rec_hub_live_heading",
            "recording_status_idle", "recording_pause", "recording_resume",
            "recording_paused_title", "recording_paused_label",
            "recording_paused_announce", "recording_resumed_announce",
            "recording_low_storage_error", "recording_unlimited_note",
            "recording_custom_name_label", "recording_custom_name_hint",
            "recording_mode_single_full", "recording_format_label",
            "recording_format_auto", "recording_format_mp3",
            "recording_format_aac", "recording_format_ogg",
            "recording_quality_pref_label", "recording_quality_original",
            "recording_quality_128", "recording_quality_192", "recording_quality_320",
            "rec_schedule_section_heading", "rec_schedule_new_btn",
            "rec_schedule_end_unlimited", "rec_schedule_save_btn",
            "rec_saved_list_heading", "rec_player_heading",
            "rec_player_seek_desc", "rec_player_rewind_desc", "rec_player_forward_desc",
            "rec_rename_dialog_title", "rec_delete_dialog_title",
        )
        for (loc in locales) {
            val xml = resolveRepoFile("src/main/res/$loc/strings.xml", "app/src/main/res/$loc/strings.xml")
                .readText(Charsets.UTF_8)
            for (k in requiredKeys) {
                assertTrue("Missing $k in $loc/strings.xml", xml.contains("name=\"$k\""))
            }
        }
    }

    @Test
    fun versionHistory373AndroidDescriptionAndUpdateManifestChangelogWork() {
        val historyFile = resolveRepoFile(
            "src/main/assets/catalog/version-history.json",
            "app/src/main/assets/catalog/version-history.json",
        )
        val releases = VersionHistoryRepository.parseJson(historyFile.readText(Charsets.UTF_8))
        assertEquals("3.8.4", releases.first().version)
        val v373 = releases.first { it.version == "3.7.3" }
        val v372 = releases.first { it.version == "3.7.2" }
        assertEquals("3.7.3", v373.version)
        assertEquals("3.7.2", v372.version)
        assertTrue(v373.summarySr.isNotBlank())
        assertTrue(v373.summarySr != v372.summarySr)
        assertTrue(v373.platforms.contains("android"))

        val androidEntries = VersionHistoryRepository.filterReleases(listOf(v373), VersionPlatformFilter.ANDROID)
            .first().second
        assertTrue("Expected >= 5 Android 3.7.3 changelog entries", androidEntries.size >= 5)
        val combinedSr = androidEntries.joinToString("\n") { it.sr }
        assertTrue(combinedSr.contains("snimanja", ignoreCase = true))
        assertTrue(combinedSr.contains("07:00"))
        assertTrue(combinedSr.contains("50"))
        assertTrue(combinedSr.contains("Resetuj podešavanja"))
        assertTrue(combinedSr.contains("TalkBack"))

        // Verify update-manifest.json changelog field parses cleanly for rate-limit-free update dialog
        val manifestJson = """
            {
              "version_name": "3.7.3",
              "version_code": 30703,
              "min_sdk": 26,
              "application_id": "com.dareworldradio.android",
              "apk_name": "Dare-World-Radio-3.7.3-Android.apk",
              "apk_size_bytes": 19527775,
              "apk_sha256": "7c2b0e3d9fc03f1aa42c84ce710f7f8b99787edb65dbe6a1755806857aee803f",
              "changelog": "Kompletan sistem snimanja za Android 3.7.3"
            }
        """.trimIndent()
        val parsed = GitHubReleaseChecker.parseUpdateManifest(manifestJson)
        assertNotNull(parsed)
        assertEquals("Kompletan sistem snimanja za Android 3.7.3", parsed!!.changelog)
    }
}
