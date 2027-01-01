// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.ui.community.CommunityLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version371AndroidTests {

    private fun resolveRepoFile(relativeFromApp: String, relativeFromRoot: String): File {
        val candidates = listOf(File(relativeFromApp), File(relativeFromRoot))
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate file ($relativeFromApp / $relativeFromRoot) from ${File(".").absolutePath}")
    }

    @Test
    fun officialCommunityLinksMatchWindowsAndAndroidSpecification() {
        assertEquals("https://t.me/+ytDHHPW48pRjMThk", CommunityLinks.OFFICIAL_TELEGRAM_GROUP_URL)
        assertEquals("https://chat.whatsapp.com/FrdnigqhG9f3KFZfP42CTi", CommunityLinks.OFFICIAL_WHATSAPP_GROUP_URL)
        assertTrue(CommunityLinks.TELEGRAM_PACKAGES.contains("org.telegram.messenger"))
        assertTrue(CommunityLinks.WHATSAPP_PACKAGES.contains("com.whatsapp"))
    }

    @Test
    fun communityDispatcherPrefersNativeAppAndFallsBackToBrowserGracefully() {
        // 1. Native Telegram app installed -> launches native package immediately without falling back
        val nativeAttempts = mutableListOf<Pair<String, String?>>()
        val nativeSuccess = CommunityLinks.dispatchWithFallback(
            url = CommunityLinks.OFFICIAL_TELEGRAM_GROUP_URL,
            preferredPackages = CommunityLinks.TELEGRAM_PACKAGES,
        ) { url, pkg ->
            nativeAttempts.add(url to pkg)
            pkg == "org.telegram.messenger"
        }
        assertTrue(nativeSuccess)
        assertEquals(1, nativeAttempts.size)
        assertEquals(CommunityLinks.OFFICIAL_TELEGRAM_GROUP_URL to "org.telegram.messenger", nativeAttempts.first())

        // 2. Native WhatsApp not installed -> tries WhatsApp packages, then falls back cleanly to browser (pkg == null)
        val browserAttempts = mutableListOf<Pair<String, String?>>()
        val browserFallbackSuccess = CommunityLinks.dispatchWithFallback(
            url = CommunityLinks.OFFICIAL_WHATSAPP_GROUP_URL,
            preferredPackages = CommunityLinks.WHATSAPP_PACKAGES,
        ) { url, pkg ->
            browserAttempts.add(url to pkg)
            pkg == null
        }
        assertTrue(browserFallbackSuccess)
        assertEquals(CommunityLinks.WHATSAPP_PACKAGES.size + 1, browserAttempts.size)
        assertEquals(CommunityLinks.OFFICIAL_WHATSAPP_GROUP_URL to null, browserAttempts.last())

        // 3. Neither app nor browser available -> returns false cleanly without throwing
        val allFailed = CommunityLinks.dispatchWithFallback(
            url = CommunityLinks.OFFICIAL_TELEGRAM_GROUP_URL,
            preferredPackages = CommunityLinks.TELEGRAM_PACKAGES,
        ) { _, _ -> false }
        assertFalse(allFailed)
    }

    @Test
    fun allAndroidLocalesManifestVersionAndHistoryContain371CommunitySupport() {
        val localePaths = listOf(
            "src/main/res/values/strings.xml" to "app/src/main/res/values/strings.xml",
            "src/main/res/values-b+sr+Latn/strings.xml" to "app/src/main/res/values-b+sr+Latn/strings.xml",
            "src/main/res/values-b+sr+Cyrl/strings.xml" to "app/src/main/res/values-b+sr+Cyrl/strings.xml",
            "src/main/res/values-sl/strings.xml" to "app/src/main/res/values-sl/strings.xml",
        )
        val requiredKeys = listOf(
            "settings_cat_community",
            "settings_cat_community_sub",
            "community_heading",
            "community_welcome_text",
            "community_groups_header",
            "community_btn_telegram",
            "community_btn_whatsapp",
            "community_a11y_telegram",
            "community_a11y_whatsapp",
            "community_open_hint",
            "community_msg_telegram_opened",
            "community_msg_whatsapp_opened",
            "community_err_open_failed",
        )
        localePaths.forEach { (fromApp, fromRoot) ->
            val xml = resolveRepoFile(fromApp, fromRoot).readText(Charsets.UTF_8)
            requiredKeys.forEach { key ->
                assertTrue("Missing '$key' in $fromRoot", xml.contains("name=\"$key\""))
            }
        }

        // Exact Serbian Latin strings requested by author
        val srLatn = resolveRepoFile(
            "src/main/res/values-b+sr+Latn/strings.xml",
            "app/src/main/res/values-b+sr+Latn/strings.xml",
        ).readText(Charsets.UTF_8)
        assertTrue(srLatn.contains("Naša zajednica"))
        assertTrue(srLatn.contains("Zvanična Telegram grupa – Dare World Radio"))
        assertTrue(srLatn.contains("Zvanična WhatsApp grupa – Dare World Radio"))
        assertTrue(srLatn.contains("Dobro došli u zvaničnu zajednicu Dare World Radio!"))
        assertTrue(srLatn.contains("Svi ste dobrodošli, bez obzira na to koju verziju programa koristite!"))

        // AndroidManifest declares <queries> for Telegram, WhatsApp, and HTTPS browser fallback
        val manifest = resolveRepoFile("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
            .readText(Charsets.UTF_8)
        assertTrue(manifest.contains("org.telegram.messenger"))
        assertTrue(manifest.contains("com.whatsapp"))
        assertTrue(manifest.contains("android:scheme=\"https\""))

        // Version 4.6.6 in version.json and version-history.json
        val versionJson = resolveRepoFile("../version.json", "version.json").readText(Charsets.UTF_8)
        assertTrue(versionJson.contains("\"version\": \"4.7.1\""))
        assertTrue(versionJson.contains("\"androidVersionCode\": 40701"))

        val historyFile = resolveRepoFile(
            "src/main/assets/catalog/version-history.json",
            "app/src/main/assets/catalog/version-history.json",
        )
        val releases = VersionHistoryRepository.parseJson(historyFile.readText(Charsets.UTF_8))
        assertEquals("4.7.1", releases[0].version)
        assertEquals("4.7.0", releases[1].version)
        assertEquals("4.6.9", releases[2].version)
        assertEquals("4.6.8", releases[3].version)
        assertEquals("4.6.7", releases[4].version)
        assertEquals("4.6.6", releases[5].version)
        assertEquals("4.6.5", releases[6].version)
        assertEquals("4.6.4", releases[7].version)
        assertEquals("4.6.3", releases[8].version)
        assertEquals("4.6.2", releases[9].version)
        assertEquals("4.6.1", releases[10].version)
        assertEquals("4.6.0", releases[11].version)
        assertEquals("4.3.5", releases[12].version)
        assertEquals("4.2.5", releases[13].version)
        assertEquals("4.1.5", releases[14].version)
        assertEquals("4.0.5", releases[15].version)
        assertEquals("4.0.4", releases[16].version)
        assertEquals("4.0.3", releases[17].version)
        assertEquals("4.0.2", releases[18].version)
        assertEquals("4.0.1", releases[19].version)
        assertEquals("4.0.0", releases[20].version)
    }
}
