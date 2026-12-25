// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import android.view.KeyEvent
import com.dareworldradio.android.recording.AndroidRecordingAutomationMode
import com.dareworldradio.android.recording.RecordingAutomationEngine
import com.dareworldradio.android.recording.TrackRecordingDecision
import com.dareworldradio.android.ui.accessibility.HardwareShortcutAction
import com.dareworldradio.android.ui.accessibility.KeyboardShortcutMapper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version400AndroidTests {

    private fun resolveRepoFile(vararg relativePaths: String): File {
        for (rel in relativePaths) {
            val f = File(rel)
            if (f.exists()) return f
        }
        error("Could not locate any of: ${relativePaths.joinToString()}")
    }

    @Test
    fun version400_metadataAndHistoryAreAligned() {
        val versionJson = JSONObject(resolveRepoFile("../version.json", "version.json").readText(Charsets.UTF_8))
        assertEquals("4.6.0", versionJson.getString("version"))
        assertEquals("4.3.5.0", versionJson.getString("assemblyVersion"))
        assertEquals(40600, versionJson.getInt("androidVersionCode"))
        assertEquals("v4.6.0", versionJson.getString("releaseTag"))

        val history = JSONObject(
            resolveRepoFile(
                "src/main/assets/catalog/version-history.json",
                "app/src/main/assets/catalog/version-history.json",
            ).readText(Charsets.UTF_8)
        )
        assertEquals("4.6.0", history.getString("latestVersion"))
        assertEquals("4.6.0", history.getJSONArray("releases").getJSONObject(0).getString("version"))
    }

    @Test
    fun recordingAutomationEngine_handlesWishlistExcludeSingleSongAndM3u() {
        val wishlist = listOf("Toma Zdravković", "Halid")
        val exclude = listOf("Reklame", "Commercial", "Jingle")

        assertEquals(
            TrackRecordingDecision.START_WISHLIST_RECORDING,
            RecordingAutomationEngine.evaluateTrackChange(
                newTrackTitle = "Toma Zdravkovic - Dotak'o sam dno zivota",
                previousTrackTitle = "",
                isRecording = false,
                activeMode = AndroidRecordingAutomationMode.SINGLE_FILE,
                startedByWishlist = false,
                wishlistEnabled = true,
                wishlistKeywords = wishlist,
                excludeKeywords = exclude,
            )
        )

        assertEquals(
            TrackRecordingDecision.NONE,
            RecordingAutomationEngine.evaluateTrackChange(
                newTrackTitle = "Reklame - Halid koncert",
                previousTrackTitle = "",
                isRecording = false,
                activeMode = AndroidRecordingAutomationMode.SINGLE_FILE,
                startedByWishlist = false,
                wishlistEnabled = true,
                wishlistKeywords = wishlist,
                excludeKeywords = exclude,
            )
        )

        assertEquals(
            TrackRecordingDecision.STOP_SINGLE_SONG_RECORDING,
            RecordingAutomationEngine.evaluateTrackChange(
                newTrackTitle = "Next Song",
                previousTrackTitle = "First Song",
                isRecording = true,
                activeMode = AndroidRecordingAutomationMode.SINGLE_SONG,
                startedByWishlist = false,
                wishlistEnabled = false,
                wishlistKeywords = wishlist,
                excludeKeywords = exclude,
            )
        )

        val m3u = RecordingAutomationEngine.buildM3uPlaylistContent(listOf("Pesma 1" to "pesma1.mp3"))
        assertTrue(m3u.contains("#EXTM3U"))
        assertTrue(m3u.contains("pesma1.mp3"))
    }

    @Test
    fun hardwareKeyboardShortcuts_mapTapinRadioKeysAccurately() {
        assertEquals(HardwareShortcutAction.PLAY_STOP, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F2))
        assertEquals(HardwareShortcutAction.PLAY_RANDOM_STATION, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F2, isCtrlPressed = true))
        assertEquals(HardwareShortcutAction.TOGGLE_RECORDING, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F3))
        assertEquals(HardwareShortcutAction.RECORD_SINGLE_SONG, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F4))
        assertEquals(HardwareShortcutAction.QUICK_ADD_FAVORITE, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F5))
        assertEquals(HardwareShortcutAction.TOGGLE_MUTE, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F7))
        assertEquals(HardwareShortcutAction.VOLUME_DOWN, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F8))
        assertEquals(HardwareShortcutAction.VOLUME_UP, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F9))
        assertEquals(HardwareShortcutAction.ANNOUNCE_NOW_PLAYING, KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_F11))
    }
}
