// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.history.VersionPlatformFilter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version470AndroidTests {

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

    @Test
    fun version470_buildSectionsProducesDedicatedCopyTextForEveryReleaseSection() {
        val root = findRepoRoot()
        val raw = File(root, "app/src/main/assets/catalog/version-history.json").readText(Charsets.UTF_8)
        val releases = VersionHistoryRepository.parseJson(raw)
        assertTrue(releases.isNotEmpty())
        assertEquals("4.7.1", releases.first().version)

        val labels = VersionHistoryRepository.CopyLabels(
            allVersionsHeading = "Istorija svih verzija",
            sectionNew = "Šta je novo",
            sectionFixed = "Šta je popravljeno",
            sectionChanged = "Šta je izmenjeno",
            sectionRemoved = "Šta je uklonjeno",
            platformBoth = "Windows i Android",
            platformWindows = "Samo Windows",
            platformAndroid = "Samo Android",
            platformLinux = "Samo Linux",
            platformAll3 = "Windows, Android i Linux",
        )

        val latest = releases.first { it.version == "4.7.0" }
        val sections = VersionHistoryRepository.buildSections(latest, VersionPlatformFilter.ALL, "sr-Latn", labels)
        assertTrue(sections.isNotEmpty())

        val addedSec = sections.first { it.sectionKey == "added" }
        assertEquals("Šta je novo", addedSec.heading)
        assertTrue(addedSec.copyText.contains("Dare World Radio 4.7.0"))
        assertTrue(addedSec.copyText.contains("Šta je novo"))
        assertEquals(
            VersionHistoryRepository.formatSectionForCopy(latest, "added", VersionPlatformFilter.ALL, "sr-Latn", labels),
            addedSec.copyText,
        )

        // Release with removed items also produces a removed section
        val v230 = releases.first { it.version == "2.3.0" }
        val v230Sections = VersionHistoryRepository.buildSections(v230, VersionPlatformFilter.ALL, "sr-Latn", labels)
        val removedSec = v230Sections.first { it.sectionKey == "removed" }
        assertEquals("Šta je uklonjeno", removedSec.heading)
        assertTrue(removedSec.copyText.contains("Dare World Radio 2.3.0"))

        // Every release with entries builds at least one non-empty section
        releases.forEach { rel ->
            val secs = VersionHistoryRepository.buildSections(rel, VersionPlatformFilter.ALL, "sr-Latn", labels)
            assertTrue("Release ${rel.version} should have sections", secs.isNotEmpty())
            secs.forEach { sec ->
                assertTrue(sec.heading.isNotBlank())
                assertTrue(sec.bodyText.isNotBlank())
                assertTrue(sec.copyText.isNotBlank())
            }
        }
    }

    @Test
    fun version470_metadataAndAll27LocalesIncludePerSectionCopyStrings() {
        val root = findRepoRoot()
        val vJson = JSONObject(File(root, "version.json").readText(Charsets.UTF_8))
        assertEquals("4.7.1", vJson.getString("version"))
        assertEquals("4.7.1.0", vJson.getString("assemblyVersion"))
        assertEquals(40701, vJson.getInt("androidVersionCode"))
        assertEquals("v4.7.1", vJson.getString("releaseTag"))

        val resDir = File(root, "app/src/main/res")
        val valueDirs = resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }?.toList().orEmpty()
        assertEquals(27, valueDirs.size)

        val requiredKeys = listOf(
            "whats_new_btn_copy",
            "whats_new_btn_copy_sec_removed",
            "whats_new_msg_section_copied",
        )
        valueDirs.forEach { dir ->
            val xml = File(dir, "strings.xml").readText(Charsets.UTF_8)
            requiredKeys.forEach { key ->
                assertTrue("Missing '$key' in ${dir.name}/strings.xml", xml.contains("name=\"$key\""))
            }
        }

        val srLatn = File(resDir, "values-b+sr+Latn/strings.xml").readText(Charsets.UTF_8)
        assertTrue(srLatn.contains("<string name=\"whats_new_btn_copy\">Kopiraj</string>"))
        val srCyrl = File(resDir, "values-b+sr+Cyrl/strings.xml").readText(Charsets.UTF_8)
        assertTrue(srCyrl.contains("<string name=\"whats_new_btn_copy\">Копирај</string>"))
    }
}
