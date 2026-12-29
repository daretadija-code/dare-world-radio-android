// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import android.view.KeyEvent
import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.accessibility.HardwareShortcutAction
import com.dareworldradio.android.ui.accessibility.KeyboardShortcutMapper
import com.dareworldradio.android.ui.share.StreamUrlCopyHelper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version467AndroidTests {

    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(dir, "version.json").exists()) return dir
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate Android repository root.")
    }

    @Test
    fun streamUrlCopyHelper_resolvesExactUrlWithFallbacks_andRejectsInvalid() {
        val withResolved = RadioStation(
            stationUuid = "st-1",
            name = "Radio Beograd 1",
            streamUrl = "http://primary.example.rs/rb1.pls",
            resolvedUrl = "  https://stream.rts.rs/rb1.mp3  ",
        )
        assertEquals("https://stream.rts.rs/rb1.mp3", StreamUrlCopyHelper.resolveCopyableStreamUrl(withResolved))

        val primaryOnly = RadioStation(
            stationUuid = "st-2",
            name = "Naxi Radio",
            streamUrl = "https://naxi128.streaming.rs:9152/;",
        )
        assertEquals("https://naxi128.streaming.rs:9152/;", StreamUrlCopyHelper.resolveCopyableStreamUrl(primaryOnly))

        val backupFallback = RadioStation(
            stationUuid = "st-3",
            name = "Backup FM",
            streamUrl = "",
            resolvedUrl = "",
            backupUrl1 = "https://backup1.example.com/live.aac",
        )
        assertEquals("https://backup1.example.com/live.aac", StreamUrlCopyHelper.resolveCopyableStreamUrl(backupFallback))

        val recordingEntry = RadioStation(
            stationUuid = "recording-123",
            name = "Local Recording",
            streamUrl = "https://example.com/rec.mp3",
        )
        assertNull(StreamUrlCopyHelper.resolveCopyableStreamUrl(recordingEntry))

        val invalidUrl = RadioStation(
            stationUuid = "st-bad",
            name = "Invalid",
            streamUrl = "ftp://invalid.example.com/stream",
        )
        assertNull(StreamUrlCopyHelper.resolveCopyableStreamUrl(invalidUrl))
        assertFalse(StreamUrlCopyHelper.isValidStreamUrl(""))
        assertTrue(StreamUrlCopyHelper.isValidStreamUrl("http://stream.example.com:8000/live"))
    }

    @Test
    fun hardwareKeyboardShortcut_ctrlShiftC_mapsToCopyStreamUrl() {
        val action = KeyboardShortcutMapper.mapKeyEvent(
            keyCode = KeyEvent.KEYCODE_C,
            isCtrlPressed = true,
            isShiftPressed = true,
        )
        assertEquals(HardwareShortcutAction.COPY_STREAM_URL, action)
        assertNull(KeyboardShortcutMapper.mapKeyEvent(KeyEvent.KEYCODE_C, isCtrlPressed = true, isShiftPressed = false))
    }

    @Test
    fun version467_all27Locales_versionMetadata_andUnifiedHistoryAreSynced() {
        val root = findRepoRoot()

        val vJson = JSONObject(File(root, "version.json").readText(Charsets.UTF_8))
        assertEquals("4.6.7", vJson.getString("version"))
        assertEquals("4.6.7.0", vJson.getString("assemblyVersion"))
        assertEquals(40607, vJson.getInt("androidVersionCode"))
        assertEquals("v4.6.7", vJson.getString("releaseTag"))

        val historyRaw = File(root, "app/src/main/assets/catalog/version-history.json").readText(Charsets.UTF_8)
        val releases = VersionHistoryRepository.parseJson(historyRaw)
        assertEquals("4.6.7", releases.first().version)
        assertTrue(releases.first().platforms.contains("windows"))
        assertTrue(releases.first().platforms.contains("android"))
        assertTrue(releases.first().platforms.contains("linux"))

        val resDir = File(root, "app/src/main/res")
        val valueDirs = resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }?.toList().orEmpty()
        assertEquals(27, valueDirs.size)

        val requiredKeys = listOf(
            "action_copy_url",
            "action_copy_url_station",
            "announce_url_copied",
            "announce_url_copied_station",
            "announce_url_unavailable",
        )
        valueDirs.forEach { dir ->
            val xml = File(dir, "strings.xml").readText(Charsets.UTF_8)
            requiredKeys.forEach { key ->
                assertTrue("Missing '$key' in ${dir.name}/strings.xml", xml.contains("name=\"$key\""))
            }
        }

        val srLatn = File(resDir, "values-b+sr+Latn/strings.xml").readText(Charsets.UTF_8)
        assertTrue(srLatn.contains("<string name=\"action_copy_url\">Kopiraj URL adresu</string>"))

        val srCyrl = File(resDir, "values-b+sr+Cyrl/strings.xml").readText(Charsets.UTF_8)
        assertTrue(srCyrl.contains("<string name=\"action_copy_url\">Копирај URL адресу</string>"))
    }
}
