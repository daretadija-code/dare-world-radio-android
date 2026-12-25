// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only

package com.dareworldradio.android

import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AppThemeMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version384AndroidTests {

    @Test
    fun version384_metadataAndHistoryAreAligned() {
        val repoRoot = findRepoRoot()
        val versionJson = JSONObject(File(repoRoot, "version.json").readText())
        assertEquals("4.6.0", versionJson.getString("version"))
        assertEquals("4.6.0.0", versionJson.getString("assemblyVersion"))
        assertEquals(40600, versionJson.getInt("androidVersionCode"))
        assertEquals("v4.6.0", versionJson.getString("releaseTag"))
        assertEquals("com.dareworldradio.android", versionJson.getString("androidApplicationId"))

        val history = JSONObject(File(repoRoot, "app/src/main/assets/catalog/version-history.json").readText())
        assertEquals("4.6.0", history.getString("latestVersion"))
        assertEquals("4.6.0", history.getJSONArray("releases").getJSONObject(0).getString("version"))
    }

    @Test
    fun version384_visualAnimationPreferenceAndThemesExist() {
        val defaults = AppSettings()
        assertTrue(defaults.enableVisualAnimations)
        val reduced = defaults.copy(enableVisualAnimations = false, themeMode = AppThemeMode.DARK)
        assertFalse(reduced.enableVisualAnimations)
        assertEquals(AppThemeMode.DARK, reduced.themeMode)
        assertTrue(AppThemeMode.entries.containsAll(listOf(AppThemeMode.SYSTEM, AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.HIGH_CONTRAST)))
    }

    @Test
    fun version384_allFourAndroidLocalesDefineVisualAnimationsStrings() {
        val repoRoot = findRepoRoot()
        val locales = listOf("values", "values-b+sr+Latn", "values-b+sr+Cyrl", "values-sl")
        for (loc in locales) {
            val f = File(repoRoot, "app/src/main/res/$loc/strings.xml")
            assertTrue("Missing $loc/strings.xml", f.exists())
            val xml = f.readText(Charsets.UTF_8)
            assertTrue("Missing setting_visual_animations in $loc", xml.contains("name=\"setting_visual_animations\""))
            assertTrue("Missing setting_visual_animations_desc in $loc", xml.contains("name=\"setting_visual_animations_desc\""))
        }
    }

    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (File(dir, "version.json").exists() && File(dir, "app/src/main/res").exists()) {
                return dir
            }
            dir = dir.parentFile ?: return dir
        }
        return File(".")
    }
}
