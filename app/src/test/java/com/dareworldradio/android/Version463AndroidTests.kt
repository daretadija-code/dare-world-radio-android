// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.remote.StationSubmissionDraft
import com.dareworldradio.android.ui.share.ProposalEmailClientOption
import com.dareworldradio.android.ui.share.StationProposalEmailHelper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Version463AndroidTests {

    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(dir, "version.json").exists()) return dir
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate Android repository root.")
    }

    @Test
    fun version463_metadataAndHistory_areSynced() {
        val root = findRepoRoot()
        val vJson = JSONObject(File(root, "version.json").readText(Charsets.UTF_8))
        assertEquals("4.7.1", vJson.getString("version"))
        assertEquals("4.7.1.0", vJson.getString("assemblyVersion"))
        assertEquals(40701, vJson.getInt("androidVersionCode"))
        assertEquals("v4.7.1", vJson.getString("releaseTag"))

        val historyRaw = File(root, "app/src/main/assets/catalog/version-history.json").readText(Charsets.UTF_8)
        val releases = VersionHistoryRepository.parseJson(historyRaw)
        assertEquals("4.7.1", releases[0].version)
        assertEquals("4.7.0", releases[1].version)
        assertEquals("4.6.9", releases[2].version)
        assertEquals("4.6.8", releases[3].version)
        assertEquals("4.6.7", releases[4].version)
        assertEquals("4.6.6", releases[5].version)
        assertEquals("4.6.5", releases[6].version)
        assertEquals("4.6.4", releases[7].version)
        assertEquals("4.6.3", releases[8].version)
        assertTrue(historyRaw.contains("Radio Trista"))

        val manifest = JSONObject(File(root, "app/src/main/assets/catalog/catalog-manifest.json").readText(Charsets.UTF_8))
        assertEquals("4.6.3", manifest.getString("catalog_version"))
        assertEquals(85002, manifest.getInt("station_count"))
    }

    @Test
    fun proposalEmailClientOptions_roundTripAndTargetPackages() {
        assertEquals(
            ProposalEmailClientOption.SYSTEM_CHOOSER,
            ProposalEmailClientOption.fromPrefKey(null),
        )
        assertEquals(
            ProposalEmailClientOption.SYSTEM_CHOOSER,
            ProposalEmailClientOption.fromPrefKey("unknown_value"),
        )
        assertEquals(
            ProposalEmailClientOption.MICROSOFT_OUTLOOK,
            ProposalEmailClientOption.fromPrefKey("microsoft_outlook"),
        )
        assertEquals(
            ProposalEmailClientOption.MOZILLA_THUNDERBIRD,
            ProposalEmailClientOption.fromPrefKey("mozilla_thunderbird"),
        )

        assertTrue(StationProposalEmailHelper.candidatePackages(ProposalEmailClientOption.SYSTEM_CHOOSER).isEmpty())
        assertEquals(
            listOf("com.microsoft.office.outlook"),
            StationProposalEmailHelper.candidatePackages(ProposalEmailClientOption.MICROSOFT_OUTLOOK),
        )
        assertEquals(
            listOf("net.thunderbird.android", "com.fsck.k9"),
            StationProposalEmailHelper.candidatePackages(ProposalEmailClientOption.MOZILLA_THUNDERBIRD),
        )

        val draft = StationSubmissionDraft(
            name = "Radio Šumadija Čačak",
            country = "Srbija",
            city = "Čačak",
            genre = "narodna, pop",
            streamUrl = "https://stream.example.rs/sumadija.mp3",
            streamQuality = "MP3 128 kbps",
        )
        val subject = StationProposalEmailHelper.buildProposalSubject(draft)
        val body = StationProposalEmailHelper.buildProposalBody(draft, platform = "Android")
        assertTrue(subject.contains("Radio Šumadija Čačak"))
        assertTrue(body.contains("Čačak"))
        assertTrue(body.contains("https://stream.example.rs/sumadija.mp3"))
        assertTrue(body.contains("Platforma: Android"))
    }

    @Test
    fun androidManifest_declaresMailtoAndEmailClientQueries() {
        val root = findRepoRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifest.contains("com.microsoft.office.outlook"))
        assertTrue(manifest.contains("net.thunderbird.android"))
        assertTrue(manifest.contains("android.intent.action.SENDTO"))
        assertTrue(manifest.contains("android:scheme=\"mailto\""))
    }

    @Test
    fun all27AndroidLocales_contain463EmailClientStrings() {
        val root = findRepoRoot()
        val resDir = File(root, "app/src/main/res")
        val valueDirs = resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }?.toList().orEmpty()
        assertEquals(27, valueDirs.size)

        val required = listOf(
            "submit_field_email_client",
            "submit_email_client_default",
            "submit_email_client_outlook",
            "submit_email_client_thunderbird",
            "submit_email_chooser_title",
            "submit_msg_email_client_not_installed",
            "submit_msg_email_success_client",
            "submit_msg_email_copied_fallback",
        )

        for (dir in valueDirs) {
            val xml = File(dir, "strings.xml").readText(Charsets.UTF_8)
            for (key in required) {
                assertTrue("Missing $key in ${dir.name}/strings.xml", xml.contains("name=\"$key\""))
            }
        }
    }
}
