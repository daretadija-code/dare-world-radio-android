// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.history.VersionPlatformFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version330AndroidTests {

    private fun readBundledHistoryJson(): String {
        val candidates = listOf(
            File("src/main/assets/catalog/version-history.json"),
            File("app/src/main/assets/catalog/version-history.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate bundled version-history.json from ${File(".").absolutePath}")
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun bundledVersionHistoryParsesAllRealReleasesChronologicallyNewestFirst() {
        val releases = VersionHistoryRepository.parseJson(readBundledHistoryJson())
        assertTrue("Expected at least 23 real releases", releases.size >= 23)
        assertEquals("3.7.2", releases.first().version)
        assertEquals("2.0.0", releases.last().version)
        releases.forEach { rel ->
            assertTrue("Release ${rel.version} must have date", rel.releaseDate.isNotBlank())
            assertTrue("Release ${rel.version} must have platforms", rel.platforms.isNotEmpty())
            assertTrue("Release ${rel.version} must have entries", rel.entries.isNotEmpty())
        }
    }

    @Test
    fun platformFiltersSeparateWindowsAndroidAndSharedCleanly() {
        val releases = VersionHistoryRepository.parseJson(readBundledHistoryJson())

        val win = VersionHistoryRepository.filterReleases(releases, VersionPlatformFilter.WINDOWS)
        val and = VersionHistoryRepository.filterReleases(releases, VersionPlatformFilter.ANDROID)
        val shared = VersionHistoryRepository.filterReleases(releases, VersionPlatformFilter.SHARED)

        assertTrue(win.any { it.first.version == "2.0.0" })
        assertFalse(win.any { it.first.version == "2.8.1" })

        assertTrue(and.any { it.first.version == "2.8.1" })
        assertFalse(and.any { it.first.version == "2.0.0" })

        assertTrue(shared.any { it.first.version == "3.3.0" })
        assertTrue(shared.any { it.first.version == "3.2.0" })
        assertFalse(shared.any { it.first.version == "2.0.0" })
        assertFalse(shared.any { it.first.version == "2.8.1" })
    }

    @Test
    fun localizedTextSupportsSerbianLatinCyrillicAndEnglish() {
        val sr = "Šta je novo u verziji 3.3.0"
        val en = "What's new in version 3.3.0"

        assertEquals(sr, VersionHistoryRepository.localizedText(sr, en, "sr-Latn"))
        assertEquals(en, VersionHistoryRepository.localizedText(sr, en, "en"))
        val cyrl = VersionHistoryRepository.localizedText(sr, en, "sr-Cyrl")
        assertTrue("Cyrillic output expected, got: $cyrl", cyrl.contains("Шта је ново"))
    }
}
