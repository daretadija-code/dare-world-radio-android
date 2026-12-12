// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.history.VersionHistoryRepository
import com.dareworldradio.android.data.history.VersionPlatformFilter
import com.dareworldradio.android.data.remote.HttpSimpleResponse
import com.dareworldradio.android.data.remote.ProblemReportStatus
import com.dareworldradio.android.data.remote.StationProblemReportClient
import com.dareworldradio.android.data.remote.StationProblemReportDraft
import com.dareworldradio.android.data.remote.StationProblemReportItem
import com.dareworldradio.android.data.remote.StationProblemType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class Version370AndroidTests {

    @Test
    fun problemReportValidationRejectsIncompleteAndNonAudioReports() {
        // Missing station name
        assertFalse(
            StationProblemReportClient.validateDraft(
                StationProblemReportDraft(stationName = "", problemType = StationProblemType.BROKEN)
            ).isValid
        )
        // Wrong URL without proposed URL or description
        assertFalse(
            StationProblemReportClient.validateDraft(
                StationProblemReportDraft(stationName = "OK Radio", problemType = StationProblemType.WRONG_URL)
            ).isValid
        )
        // Non-audio YouTube URL
        assertFalse(
            StationProblemReportClient.validateDraft(
                StationProblemReportDraft(
                    stationName = "OK Radio",
                    problemType = StationProblemType.WRONG_URL,
                    proposedStreamUrl = "https://youtube.com/watch?v=123",
                )
            ).isValid
        )
        // Valid duplicate report
        assertTrue(
            StationProblemReportClient.validateDraft(
                StationProblemReportDraft(
                    stationUuid = "c97e2821-9f9e-4ee3-b043-25823e459832",
                    stationName = "OK Radio",
                    problemType = StationProblemType.DUPLICATE,
                    description = "Duplirana stanica u Srbiji.",
                )
            ).isValid
        )
    }

    @Test
    fun problemReportSubmitNeverClaimsSuccessWhenOfflineOrServerDownAndReturnsUniqueIdOnRelaySuccess() = runTest {
        val draft = StationProblemReportDraft(
            stationUuid = "ok-1",
            stationName = "OK Radio",
            currentCountry = "Serbia",
            currentCity = "Beograd",
            currentStreamUrl = "https://sslstream.okradio.net/;",
            problemType = StationProblemType.DUPLICATE,
            description = "Pojavljuje se dva puta.",
        )

        // 1. Offline -> failure
        val offlineRes = StationProblemReportClient.submitReport(
            draft = draft,
            httpExecutor = { _, _, _, _ -> throw IOException("No internet") },
        )
        assertFalse(offlineRes.success)
        assertFalse(offlineRes.savedDirectlyToCentralDb)

        // 2. Server returns 503 -> failure
        val serverDown = StationProblemReportClient.submitReport(
            draft = draft,
            relayEndpointUrl = "https://relay.example.test/report",
            httpExecutor = { _, _, _, _ -> HttpSimpleResponse(503, "Unavailable") },
        )
        assertFalse(serverDown.success)

        // 3. Direct relay returns 201 -> success with unique DWR-REP ID
        val okRelay = StationProblemReportClient.submitReport(
            draft = draft,
            relayEndpointUrl = "https://relay.example.test/report",
            httpExecutor = { _, _, _, _ ->
                HttpSimpleResponse(
                    201,
                    """{"ok":true,"report_id":"DWR-REP-77","html_url":"https://github.com/daretadija-code/dare-world-radio/issues/77"}""",
                )
            },
        )
        assertTrue(okRelay.success)
        assertTrue(okRelay.savedDirectlyToCentralDb)
        assertEquals("DWR-REP-77", okRelay.reportId)
    }

    @Test
    fun adminAuthBlocksRegularUsersAndAllowsOwnerApproveRejectEdit() = runTest {
        // 1. Regular user denied
        val denied = StationProblemReportClient.authenticateAdmin(
            token = "ghp_regular_user_token_1234",
            httpExecutor = { _, url, _, _ ->
                if (url.endsWith("/user")) HttpSimpleResponse(200, """{"login":"regular-user"}""")
                else HttpSimpleResponse(200, """{"permissions":{"admin":false,"push":false}}""")
            },
        )
        assertFalse(denied.isAuthenticated)

        val report = StationProblemReportItem(
            issueNumber = 77,
            title = "[Problem] OK Radio (duplicate)",
            stationUuid = "dup-uuid",
            stationName = "OK Radio",
            currentCountry = "Serbia",
            currentCity = "Beograd",
            currentStreamUrl = "https://stream.okradio.net:8054/;",
            problemType = StationProblemType.DUPLICATE,
            proposedName = "",
            proposedCity = "",
            proposedCountry = "",
            proposedStreamUrl = "",
            description = "Duplicate",
            platform = "Android",
            createdAtUtc = "2026-12-11T18:00:00Z",
            updatedAtUtc = "2026-12-11T18:00:00Z",
            htmlUrl = "https://github.com/daretadija-code/dare-world-radio/issues/77",
            issueState = "open",
            labels = listOf("station-problem-report", "pending"),
            status = ProblemReportStatus.PENDING,
        )

        // Unauthenticated decision MUST fail
        val blocked = StationProblemReportClient.processAdminDecision(
            report = report,
            action = "approved",
            verifiedAdminToken = "",
            verifiedAdminLogin = "",
        )
        assertFalse(blocked.success)

        // 2. Repository owner succeeds
        val ownerAuth = StationProblemReportClient.authenticateAdmin(
            token = "ghp_owner_token_verified_1234",
            httpExecutor = { _, url, _, _ ->
                if (url.endsWith("/user")) HttpSimpleResponse(200, """{"login":"daretadija-code"}""")
                else HttpSimpleResponse(200, """{"permissions":{"admin":true,"push":true}}""")
            },
        )
        assertTrue(ownerAuth.isAuthenticated)
        assertEquals("daretadija-code", ownerAuth.adminLogin)

        val approved = StationProblemReportClient.processAdminDecision(
            report = report,
            action = "approved",
            verifiedAdminToken = "ghp_owner_token_verified_1234",
            verifiedAdminLogin = ownerAuth.adminLogin,
            adminNote = "Confirmed duplicate",
            httpExecutor = { _, _, _, _ -> HttpSimpleResponse(200, "{}") },
        )
        assertTrue(approved.success)

        val rejected = StationProblemReportClient.processAdminDecision(
            report = report,
            action = "rejected",
            verifiedAdminToken = "ghp_owner_token_verified_1234",
            verifiedAdminLogin = ownerAuth.adminLogin,
            adminNote = "Not a duplicate",
            httpExecutor = { _, _, _, _ -> HttpSimpleResponse(200, "{}") },
        )
        assertTrue(rejected.success)
    }

    @Test
    fun versionHistory370Separates360AndFormatsCleanCopyTextForSingleAllAndSections() {
        val file = listOf(
            File("src/main/assets/catalog/version-history.json"),
            File("app/src/main/assets/catalog/version-history.json"),
        ).first { it.exists() }

        val releases = VersionHistoryRepository.parseJson(file.readText(Charsets.UTF_8))
        val rel370 = releases.first { it.version == "3.7.0" }
        val rel360 = releases.first { it.version == "3.6.0" }
        assertEquals("3.7.0", rel370.version)
        assertEquals("3.6.0", rel360.version)

        val labels = VersionHistoryRepository.CopyLabels(
            allVersionsHeading = "Sve verzije",
            sectionNew = "Šta je novo",
            sectionFixed = "Šta je popravljeno",
            sectionChanged = "Šta je izmenjeno",
            sectionRemoved = "Šta je uklonjeno",
            platformBoth = "Windows i Android",
            platformWindows = "Samo Windows",
            platformAndroid = "Samo Android",
        )

        val single = VersionHistoryRepository.formatSingleVersionForCopy(
            rel370,
            VersionPlatformFilter.ALL,
            "sr-Latn",
            labels,
        )
        assertTrue(single.contains("Dare World Radio 3.7.0"))
        assertTrue(single.contains("Šta je novo:"))
        assertTrue(single.contains("Šta je popravljeno:"))
        assertTrue(single.contains("Šta je izmenjeno:"))

        val all = VersionHistoryRepository.formatAllVersionsForCopy(
            releases,
            VersionPlatformFilter.ALL,
            "sr-Latn",
            labels,
        )
        assertTrue(all.contains("Dare World Radio 3.7.1"))
        assertTrue(all.contains("Dare World Radio 3.7.0"))
        assertTrue(all.contains("Dare World Radio 3.6.0"))
        assertTrue(all.contains("Dare World Radio 2.0.0"))

        val fixedOnly = VersionHistoryRepository.formatSectionForCopy(
            rel370,
            "fixed",
            VersionPlatformFilter.ALL,
            "sr-Latn",
            labels,
        )
        assertTrue(fixedOnly.contains("Šta je popravljeno"))
        assertTrue(fixedOnly.contains("OK Radija"))
    }
}
