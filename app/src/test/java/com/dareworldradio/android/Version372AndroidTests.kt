// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.remote.ArchivedStationEntry
import com.dareworldradio.android.data.remote.GitHubStationSubmission
import com.dareworldradio.android.data.remote.GitHubSubmissionClient
import com.dareworldradio.android.data.remote.HttpSimpleResponse
import com.dareworldradio.android.data.remote.StationProblemReportClient
import com.dareworldradio.android.data.remote.StationSubmissionDraft
import com.dareworldradio.android.data.remote.SubmissionStatus
import com.dareworldradio.android.domain.model.RadioStation
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class Version372AndroidTests {

    private fun resolveRepoFile(vararg relativeCandidates: String): File {
        for (rel in relativeCandidates) {
            val f = File(rel)
            if (f.exists()) return f
        }
        error("File not found in any candidate path: ${relativeCandidates.joinToString()}")
    }

    @Test
    fun version372Metadata_catalogManifest_andHistoryAreAligned() {
        val versionJson = resolveRepoFile("../version.json", "version.json").readText(Charsets.UTF_8)
        assertTrue(versionJson.contains("\"version\": \"4.7.1\""))
        assertTrue(versionJson.contains("\"androidVersionCode\": 40701"))
        assertTrue(versionJson.contains("\"releaseTag\": \"v4.7.1\""))

        val manifestFile = resolveRepoFile(
            "src/main/assets/catalog/catalog-manifest.json",
            "app/src/main/assets/catalog/catalog-manifest.json",
        )
        val manifest = JSONObject(manifestFile.readText(Charsets.UTF_8))
        assertEquals("4.6.3", manifest.getString("catalog_version"))
        assertEquals(85002, manifest.getInt("station_count"))

        val binFile = resolveRepoFile(
            "src/main/assets/catalog/catalog.db.bin",
            "app/src/main/assets/catalog/catalog.db.bin",
        )
        val actualSha = MessageDigest.getInstance("SHA-256")
            .digest(binFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        assertEquals(manifest.getString("gzip_sha256"), actualSha)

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
    }

    @Test
    fun simplifiedSubmission_parsesQuality_andDeliversWithoutGitHub() = runBlocking {
        assertEquals("MP3" to 128, GitHubSubmissionClient.parseQualityString("MP3 128 kbps"))
        assertEquals("AAC+" to 64, GitHubSubmissionClient.parseQualityString("HE-AAC 64"))
        assertEquals("OPUS" to 96, GitHubSubmissionClient.parseQualityString("OPUS 96 kbps"))

        val draft = StationSubmissionDraft(
            name = "Klik FM Kula",
            country = "Srbija",
            city = "Kula",
            genre = "pop, hits",
            streamUrl = "https://radio.dukahosting.com:7046/",
            streamQuality = "MP3 128 kbps",
        )
        assertTrue(GitHubSubmissionClient.validateDraft(draft).isValid)

        // Zero-GitHub email link goes directly to dare.tadija@gmail.com
        val mailto = GitHubSubmissionClient.buildZeroGitHubMailtoUrl(draft, platform = "Android")
        assertTrue(mailto.startsWith("mailto:dare.tadija@gmail.com?"))
        assertFalse(mailto.contains("github.com"))

        // Direct relay delivery without GitHub account
        val relayRes = GitHubSubmissionClient.submitProposalDirect(
            draft = draft,
            relayBaseUrl = "https://relay.example.com/report",
            httpExecutor = { method, url, _, _ ->
                assertEquals("POST", method)
                assertTrue(url.endsWith("/submit-station"))
                HttpSimpleResponse(201, """{"ok":true,"submission_id":"DWR-SUB-77"}""")
            },
        )
        assertTrue(relayRes.success)
        assertTrue(relayRes.sentDirectly)
        assertEquals("DWR-SUB-77", relayRes.trackingId)

        // Zero-GitHub email fallback when no relay/token
        val emailRes = GitHubSubmissionClient.submitProposalDirect(draft = draft)
        assertTrue(emailRes.success)
        assertTrue(emailRes.openedEmailClient)
        assertTrue(emailRes.mailtoOrTrackingUrl.startsWith("mailto:dare.tadija@gmail.com?"))
    }

    @Test
    fun adminArchiveDeleteRestoreAndSubmissionApproval_enforcesOwnerAuth() = runBlocking {
        val sample = RadioStation(
            stationUuid = "dwr-test-android-001",
            name = "Test Radio Kula",
            streamUrl = "https://stream.example.rs/live.mp3",
            resolvedUrl = "https://stream.example.rs/live.mp3",
            country = "Serbia",
            countryCode = "RS",
            city = "Kula",
            tags = "pop",
            codec = "MP3",
            bitrate = 128,
        )

        // 1. Regular user / non-owner strictly denied without network calls
        var calls = 0
        val denied = StationProblemReportClient.archiveDeleteStationFromSharedCatalog(
            station = sample,
            verifiedAdminToken = "",
            verifiedAdminLogin = "regular-user",
            httpExecutor = { _, _, _, _ -> calls++; HttpSimpleResponse(200, "{}") },
        )
        assertFalse(denied.success)
        assertEquals("Unauthorized", denied.errorDetail)
        assertEquals(0, calls)

        // 2. Owner archives station -> commits remove_uuids + archived_stations -> then restores it
        var catalogJson = """{"catalog_version":"3.7.2","upsert_stations":[],"remove_uuids":[],"archived_stations":[]}"""
        var auditJson = """{"schema_version":1,"entries":[]}"""

        val fakeExec: (String, String, String?, String?) -> HttpSimpleResponse = { method, url, _, body ->
            when {
                url.contains("curated_stations.json") && method == "GET" -> {
                    val b64 = StationProblemReportClient.base64Encode(catalogJson.toByteArray(Charsets.UTF_8))
                    HttpSimpleResponse(200, JSONObject().put("sha", "sha1").put("content", b64).toString())
                }
                url.contains("curated_stations.json") && method == "PUT" -> {
                    val b64 = JSONObject(body!!).getString("content")
                    catalogJson = String(StationProblemReportClient.base64Decode(b64), Charsets.UTF_8)
                    HttpSimpleResponse(200, "{}")
                }
                url.contains("problem-reports-audit.json") && method == "GET" -> {
                    val b64 = StationProblemReportClient.base64Encode(auditJson.toByteArray(Charsets.UTF_8))
                    HttpSimpleResponse(200, JSONObject().put("sha", "sha2").put("content", b64).toString())
                }
                url.contains("problem-reports-audit.json") && method == "PUT" -> {
                    val b64 = JSONObject(body!!).getString("content")
                    auditJson = String(StationProblemReportClient.base64Decode(b64), Charsets.UTF_8)
                    HttpSimpleResponse(200, "{}")
                }
                url.contains("/issues/") && method == "PATCH" -> HttpSimpleResponse(200, "{}")
                else -> HttpSimpleResponse(404, "{}")
            }
        }

        val archiveRes = StationProblemReportClient.archiveDeleteStationFromSharedCatalog(
            station = sample,
            verifiedAdminToken = "ghp_owner_token_123456",
            verifiedAdminLogin = StationProblemReportClient.REPO_OWNER,
            reason = "Duplikat",
            httpExecutor = fakeExec,
        )
        assertTrue(archiveRes.success)
        val archivedList = StationProblemReportClient.parseArchivedStationsJson(catalogJson)
        assertEquals(1, archivedList.size)
        assertEquals(sample.stationUuid, archivedList[0].stationUuid)
        assertEquals(StationProblemReportClient.REPO_OWNER, archivedList[0].deletedBy)

        val restoreRes = StationProblemReportClient.restoreArchivedStationToSharedCatalog(
            archived = archivedList[0],
            verifiedAdminToken = "ghp_owner_token_123456",
            verifiedAdminLogin = StationProblemReportClient.REPO_OWNER,
            httpExecutor = fakeExec,
        )
        assertTrue(restoreRes.success)
        assertTrue(StationProblemReportClient.parseArchivedStationsJson(catalogJson).isEmpty())
        assertTrue(catalogJson.contains(sample.stationUuid))

        // 3. Approve new station proposal
        val sub = GitHubStationSubmission(
            issueNumber = 99,
            title = "[Station] Radio Test",
            htmlUrl = "https://github.com/daretadija-code/dare-world-radio/issues/99",
            state = "open",
            labels = listOf("station-submission", "pending"),
            createdAtUtc = "2026-12-12T12:00:00Z",
            updatedAtUtc = "2026-12-12T12:00:00Z",
            stationName = "Radio Test",
            country = "Serbia",
            city = "Belgrade",
            streamUrl = "https://stream.example.rs/radio-test.mp3",
            genre = "pop",
            streamQuality = "MP3 128 kbps",
            website = "",
            notes = "",
            platform = "Android",
            status = SubmissionStatus.PENDING,
        )
        val approveRes = StationProblemReportClient.processStationSubmissionDecision(
            submission = sub,
            action = "approve",
            verifiedAdminToken = "ghp_owner_token_123456",
            verifiedAdminLogin = StationProblemReportClient.REPO_OWNER,
            httpExecutor = fakeExec,
        )
        assertTrue(approveRes.success)
        assertTrue(catalogJson.contains("Radio Test"))
    }

    @Test
    fun allFourAndroidStringLocales_containAll372Keys() {
        val locales = listOf("values", "values-b+sr+Latn", "values-b+sr+Cyrl", "values-sl")
        val required = listOf(
            "submit_field_quality", "submit_btn_check_stream", "submit_btn_preview_audio",
            "submit_btn_stop_preview", "submit_msg_checking_stream", "submit_msg_no_duplicate",
            "submit_msg_sending", "submit_msg_email_success", "submit_msg_direct_success",
            "submit_msg_preview_playing", "submit_msg_preview_stopped", "submit_msg_quality_detected",
            "submit_warn_duplicate_found", "admin_menu_delete_shared_catalog",
            "admin_confirm_delete_station", "admin_tab_submissions", "admin_tab_archived",
            "admin_btn_approve_station", "admin_btn_delete_duplicate", "admin_btn_restore_station",
        )
        for (loc in locales) {
            val xml = resolveRepoFile("src/main/res/$loc/strings.xml", "app/src/main/res/$loc/strings.xml")
                .readText(Charsets.UTF_8)
            for (k in required) {
                assertTrue("Missing $k in $loc/strings.xml", xml.contains("name=\"$k\""))
            }
        }
    }
}
