// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.remote

import com.dareworldradio.android.domain.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class StationProblemType(val code: String) {
    DUPLICATE("duplicate"),
    BROKEN("broken"),
    OFFLINE("offline"),
    WRONG_NAME("wrong_name"),
    WRONG_CITY("wrong_city"),
    WRONG_COUNTRY("wrong_country"),
    WRONG_URL("wrong_url"),
    OTHER("other"),
}

enum class ProblemReportStatus {
    PENDING,
    REVIEWING,
    APPROVED,
    REJECTED,
    RESOLVED,
}

data class StationProblemReportDraft(
    val stationUuid: String = "",
    val stationName: String = "",
    val currentCountry: String = "",
    val currentCity: String = "",
    val currentStreamUrl: String = "",
    val problemType: StationProblemType = StationProblemType.BROKEN,
    val proposedName: String = "",
    val proposedCity: String = "",
    val proposedCountry: String = "",
    val proposedStreamUrl: String = "",
    val description: String = "",
    val platform: String = "Android",
)

data class ProblemReportValidationResult(
    val isValid: Boolean,
    val errorKey: String = "",
)

data class ProblemReportSubmitResult(
    val success: Boolean,
    val savedDirectlyToCentralDb: Boolean = false,
    val openedBrowserForm: Boolean = false,
    val reportId: String = "",
    val url: String = "",
    val messageKey: String = "",
    val errorDetail: String = "",
)

data class StationProblemReportItem(
    val issueNumber: Int,
    val title: String,
    val stationUuid: String,
    val stationName: String,
    val currentCountry: String,
    val currentCity: String,
    val currentStreamUrl: String,
    val problemType: StationProblemType,
    val proposedName: String,
    val proposedCity: String,
    val proposedCountry: String,
    val proposedStreamUrl: String,
    val description: String,
    val platform: String,
    val createdAtUtc: String,
    val updatedAtUtc: String,
    val htmlUrl: String,
    val issueState: String,
    val labels: List<String>,
    val status: ProblemReportStatus,
) {
    val reportId: String get() = "DWR-REP-$issueNumber"
}

data class ProblemReportAuditEntry(
    val reportId: String,
    val issueNumber: Int,
    val stationUuid: String,
    val stationName: String,
    val problemType: String,
    val action: String,
    val processedAtUtc: String,
    val processedBy: String,
    val summary: String,
)

data class AdminAuthResult(
    val isAuthenticated: Boolean,
    val adminLogin: String = "",
    val errorDetail: String = "",
)

data class AdminActionResult(
    val success: Boolean,
    /** English technical message (logs/tests). The UI shows [localizedMessage]. */
    val message: String,
    val errorDetail: String = "",
    /** 3.8.5: string resource shown to the user in the current app language (0 = use [message]). */
    val messageRes: Int = 0,
    val messageArgs: List<Any> = emptyList(),
) {
    fun localizedMessage(context: android.content.Context): String =
        if (messageRes != 0) {
            runCatching { context.getString(messageRes, *messageArgs.toTypedArray()) }.getOrDefault(message)
        } else {
            message
        }
}

data class HttpSimpleResponse(
    val statusCode: Int,
    val body: String,
)

data class ArchivedStationEntry(
    val stationUuid: String,
    val name: String,
    val url: String = "",
    val urlResolved: String = "",
    val homepage: String = "",
    val country: String = "",
    val countryCode: String = "",
    val continent: String = "Europe",
    val state: String = "",
    val city: String = "",
    val tags: String = "",
    val language: String = "",
    val codec: String = "MP3",
    val bitrate: Int = 128,
    val votes: Int = 50,
    val isHls: Boolean = false,
    val categories: String = "",
    val deletedBy: String = "",
    val deletedAtUtc: String = "",
    val reason: String = "",
) {
    fun toRadioStation(): RadioStation = RadioStation(
        stationUuid = stationUuid,
        name = name,
        streamUrl = url.ifBlank { urlResolved },
        resolvedUrl = urlResolved.ifBlank { url },
        homepage = homepage,
        country = country,
        countryCode = countryCode,
        continent = continent.ifBlank { "Europe" },
        state = state,
        city = city,
        tags = tags,
        language = language,
        codec = codec.ifBlank { "MP3" },
        bitrate = bitrate,
        votes = votes.coerceAtLeast(50),
        clickCount = votes.coerceAtLeast(50),
        isHls = isHls,
        isCustom = false,
        categories = categories,
        source = "dare-curated",
    )
}

/**
 * Central station problem reporting & authenticated administrator client shared with Windows
 * (Dare World Radio 3.7.0).
 *
 * Security:
 * - ZERO embedded tokens, passwords, or SMTP credentials.
 * - Regular users can NEVER edit or delete stations in the public catalog.
 * - Admin actions require live GitHub authentication verifying repository owner (`daretadija-code`) permissions.
 */
object StationProblemReportClient {

    const val REPO_OWNER = "daretadija-code"
    const val REPO_NAME = "dare-world-radio"
    const val ADMIN_EMAIL = "dare.tadija@gmail.com"
    const val ISSUE_TEMPLATE = "station-problem-report.yml"
    const val NEW_ISSUE_BASE_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/issues/new"
    const val REPORTS_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/issues?labels=station-problem-report&state=all&per_page=100"
    const val AUDIT_RAW_URL =
        "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/Catalog/problem-reports-audit.json"
    const val CURATED_CATALOG_RAW_URL =
        "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/Catalog/curated_stations.json"
    const val CURATED_CATALOG_CONTENTS_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/contents/Catalog/curated_stations.json"
    const val AUDIT_CONTENTS_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/contents/Catalog/problem-reports-audit.json"

    private val BLOCKED_HOSTS = setOf(
        "youtube.com", "youtu.be", "facebook.com", "instagram.com",
        "tiktok.com", "twitter.com", "x.com", "google.com", "wikipedia.org",
    )

    fun parseProblemType(raw: String): StationProblemType {
        val s = raw.trim().lowercase(Locale.ROOT)
        return when {
            "duplicate" in s || "dupliran" in s -> StationProblemType.DUPLICATE
            "broken" in s || "neispravn" in s -> StationProblemType.BROKEN
            "offline" in s || "ne emituje" in s -> StationProblemType.OFFLINE
            "wrong_name" in s || "pogrešan naziv" in s || "wrong name" in s -> StationProblemType.WRONG_NAME
            "wrong_city" in s || "pogrešan grad" in s || "wrong city" in s -> StationProblemType.WRONG_CITY
            "wrong_country" in s || "pogrešna država" in s || "wrong country" in s -> StationProblemType.WRONG_COUNTRY
            "wrong_url" in s || "pogrešan url" in s || "wrong url" in s -> StationProblemType.WRONG_URL
            else -> StationProblemType.OTHER
        }
    }

    fun validateDraft(draft: StationProblemReportDraft): ProblemReportValidationResult {
        if (draft.stationName.trim().length < 2) {
            return ProblemReportValidationResult(false, "station_required")
        }
        val pName = draft.proposedName.trim()
        val pCity = draft.proposedCity.trim()
        val pCountry = draft.proposedCountry.trim()
        val pUrl = draft.proposedStreamUrl.trim()
        val desc = draft.description.trim()

        if (pUrl.isNotEmpty()) {
            if (!GitHubSubmissionClient.isValidHttpUrl(pUrl)) {
                return ProblemReportValidationResult(false, "invalid_stream_url")
            }
            val host = runCatching { URI(pUrl).host.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
            if (BLOCKED_HOSTS.any { host == it || host.endsWith(".$it") }) {
                return ProblemReportValidationResult(false, "not_audio_stream")
            }
        }

        when (draft.problemType) {
            StationProblemType.WRONG_NAME ->
                if (pName.isEmpty() && desc.length < 4) return ProblemReportValidationResult(false, "proposed_or_desc_required")
            StationProblemType.WRONG_CITY ->
                if (pCity.isEmpty() && desc.length < 4) return ProblemReportValidationResult(false, "proposed_or_desc_required")
            StationProblemType.WRONG_COUNTRY ->
                if (pCountry.isEmpty() && desc.length < 4) return ProblemReportValidationResult(false, "proposed_or_desc_required")
            StationProblemType.WRONG_URL ->
                if (pUrl.isEmpty() && desc.length < 4) return ProblemReportValidationResult(false, "proposed_or_desc_required")
            StationProblemType.OTHER ->
                if (desc.length < 4) return ProblemReportValidationResult(false, "desc_required")
            else -> Unit
        }
        return ProblemReportValidationResult(true)
    }

    fun buildIssueMarkdownBody(draft: StationProblemReportDraft): String {
        fun orEmpty(v: String): String = v.trim().ifEmpty { "_No response_" }
        return listOf(
            "### Vrsta problema / Problem type",
            draft.problemType.code,
            "",
            "### ID radio-stanice (UUID)",
            orEmpty(draft.stationUuid),
            "",
            "### Naziv radio-stanice / Station name",
            orEmpty(draft.stationName),
            "",
            "### Trenutna država / Current country",
            orEmpty(draft.currentCountry),
            "",
            "### Trenutni grad / Current city",
            orEmpty(draft.currentCity),
            "",
            "### Trenutni URL strima / Current stream URL",
            orEmpty(draft.currentStreamUrl),
            "",
            "### Predloženi naziv stanice (opciono) / Proposed station name",
            orEmpty(draft.proposedName),
            "",
            "### Predloženi grad (opciono) / Proposed city",
            orEmpty(draft.proposedCity),
            "",
            "### Predložena država (opciono) / Proposed country",
            orEmpty(draft.proposedCountry),
            "",
            "### Predloženi URL strima (opciono) / Proposed stream URL",
            orEmpty(draft.proposedStreamUrl),
            "",
            "### Opis problema / Problem description",
            orEmpty(draft.description),
            "",
            "### Platforma / Platform",
            draft.platform.trim().ifEmpty { "Android" },
        ).joinToString("\n")
    }

    fun buildPreFilledIssueFormUrl(draft: StationProblemReportDraft): String {
        fun enc(v: String): String = URLEncoder.encode(v.trim(), "UTF-8")
        val title = "[Problem] ${draft.stationName.trim()} (${draft.problemType.code})"
        val params = linkedMapOf(
            "template" to ISSUE_TEMPLATE,
            "labels" to "station-problem-report,pending",
            "title" to title,
            "station_uuid" to draft.stationUuid.trim(),
            "station_name" to draft.stationName.trim(),
            "current_country" to draft.currentCountry.trim(),
            "current_city" to draft.currentCity.trim(),
            "current_url" to draft.currentStreamUrl.trim(),
            "proposed_name" to draft.proposedName.trim(),
            "proposed_city" to draft.proposedCity.trim(),
            "proposed_country" to draft.proposedCountry.trim(),
            "proposed_url" to draft.proposedStreamUrl.trim(),
            "description" to draft.description.trim(),
            "platform" to draft.platform.trim().ifEmpty { "Android" },
        )
        val query = params.entries
            .filter { it.value.isNotEmpty() }
            .joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return "$NEW_ISSUE_BASE_URL?$query"
    }

    suspend fun submitReport(
        draft: StationProblemReportDraft,
        relayEndpointUrl: String = "",
        authenticatedAdminToken: String = "",
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): ProblemReportSubmitResult = withContext(Dispatchers.IO) {
        val validation = validateDraft(draft)
        if (!validation.isValid) {
            return@withContext ProblemReportSubmitResult(
                success = false,
                messageKey = validation.errorKey,
            )
        }

        // 1. Direct serverless relay if configured
        val cleanRelay = relayEndpointUrl.trim()
        if (cleanRelay.startsWith("https://", ignoreCase = true) || cleanRelay.startsWith("http://127.0.0.1")) {
            return@withContext runCatching {
                val payload = JSONObject().apply {
                    put("problem_type", draft.problemType.code)
                    put("station_uuid", draft.stationUuid.trim())
                    put("station_name", draft.stationName.trim())
                    put("current_country", draft.currentCountry.trim())
                    put("current_city", draft.currentCity.trim())
                    put("current_url", draft.currentStreamUrl.trim())
                    put("proposed_name", draft.proposedName.trim())
                    put("proposed_city", draft.proposedCity.trim())
                    put("proposed_country", draft.proposedCountry.trim())
                    put("proposed_url", draft.proposedStreamUrl.trim())
                    put("description", draft.description.trim())
                    put("platform", draft.platform.trim().ifEmpty { "Android" })
                }
                val resp = httpExecutor("POST", cleanRelay, null, payload.toString())
                if (resp.statusCode !in 200..299) {
                    ProblemReportSubmitResult(
                        success = false,
                        messageKey = "submit_failed",
                        errorDetail = "HTTP ${resp.statusCode}",
                    )
                } else {
                    val obj = JSONObject(resp.body)
                    ProblemReportSubmitResult(
                        success = true,
                        savedDirectlyToCentralDb = true,
                        reportId = obj.optString("report_id", ""),
                        url = obj.optString("html_url", ""),
                        messageKey = "submitted_direct",
                    )
                }
            }.getOrElse { ex ->
                ProblemReportSubmitResult(
                    success = false,
                    messageKey = "no_internet_or_server",
                    errorDetail = ex.message.orEmpty(),
                )
            }
        }

        // 2. Direct authenticated GitHub API (when signed in)
        val cleanToken = authenticatedAdminToken.trim()
        if (cleanToken.length >= 12) {
            return@withContext runCatching {
                val payload = JSONObject().apply {
                    put("title", "[Problem] ${draft.stationName.trim()} (${draft.problemType.code})")
                    put("body", buildIssueMarkdownBody(draft))
                    put("labels", JSONArray(listOf("station-problem-report", "pending")))
                }
                val resp = httpExecutor(
                    "POST",
                    "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/issues",
                    cleanToken,
                    payload.toString(),
                )
                if (resp.statusCode !in 200..299) {
                    ProblemReportSubmitResult(
                        success = false,
                        messageKey = "submit_failed",
                        errorDetail = "HTTP ${resp.statusCode}",
                    )
                } else {
                    val obj = JSONObject(resp.body)
                    val num = obj.optInt("number", 0)
                    ProblemReportSubmitResult(
                        success = true,
                        savedDirectlyToCentralDb = true,
                        reportId = if (num > 0) "DWR-REP-$num" else "DWR-REP",
                        url = obj.optString("html_url", ""),
                        messageKey = "submitted_direct",
                    )
                }
            }.getOrElse { ex ->
                ProblemReportSubmitResult(
                    success = false,
                    messageKey = "no_internet_or_server",
                    errorDetail = ex.message.orEmpty(),
                )
            }
        }

        // 3. Serverless GitHub Issue Form — verify central server reachability first!
        val reachable = runCatching {
            val head = httpExecutor("HEAD", "https://github.com/$REPO_OWNER/$REPO_NAME", null, null)
            head.statusCode in 200..499
        }.getOrDefault(false)

        if (!reachable) {
            return@withContext ProblemReportSubmitResult(
                success = false,
                messageKey = "no_internet_or_server",
                errorDetail = "Central server unreachable",
            )
        }

        ProblemReportSubmitResult(
            success = true,
            openedBrowserForm = true,
            url = buildPreFilledIssueFormUrl(draft),
            messageKey = "form_opened",
        )
    }

    suspend fun authenticateAdmin(
        token: String,
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): AdminAuthResult = withContext(Dispatchers.IO) {
        val clean = token.trim()
        if (clean.length < 12) {
            return@withContext AdminAuthResult(false, errorDetail = "Token is empty or too short.")
        }
        runCatching {
            val userResp = httpExecutor("GET", "https://api.github.com/user", clean, null)
            if (userResp.statusCode !in 200..299) {
                return@runCatching AdminAuthResult(false, errorDetail = "HTTP ${userResp.statusCode}")
            }
            val login = JSONObject(userResp.body).optString("login", "").trim()

            val repoResp = httpExecutor("GET", "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME", clean, null)
            if (repoResp.statusCode !in 200..299) {
                return@runCatching AdminAuthResult(false, errorDetail = "HTTP ${repoResp.statusCode}")
            }
            val perms = JSONObject(repoResp.body).optJSONObject("permissions")
            val hasPerm = (perms?.optBoolean("admin", false) == true) || (perms?.optBoolean("push", false) == true)
            if (!login.equals(REPO_OWNER, ignoreCase = true) || !hasPerm) {
                AdminAuthResult(false, errorDetail = "Unauthorized: repository owner permissions required.")
            } else {
                AdminAuthResult(true, adminLogin = login)
            }
        }.getOrElse { ex ->
            AdminAuthResult(false, errorDetail = ex.message.orEmpty())
        }
    }

    suspend fun fetchReports(
        adminToken: String = "",
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): Result<List<StationProblemReportItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = httpExecutor("GET", REPORTS_API_URL, adminToken.trim().ifEmpty { null }, null)
            if (resp.statusCode !in 200..299) throw IOException("HTTP ${resp.statusCode}")
            parseIssuesJson(resp.body)
        }
    }

    suspend fun fetchAuditHistory(
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): Result<List<ProblemReportAuditEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = httpExecutor("GET", AUDIT_RAW_URL, null, null)
            if (resp.statusCode !in 200..299) throw IOException("HTTP ${resp.statusCode}")
            parseAuditHistoryJson(resp.body)
        }
    }

    suspend fun processAdminDecision(
        report: StationProblemReportItem,
        action: String, // "edit" | "approved" | "rejected" | "resolved"
        verifiedAdminToken: String,
        verifiedAdminLogin: String,
        editedProposal: StationProblemReportDraft? = null,
        adminNote: String = "",
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): AdminActionResult = withContext(Dispatchers.IO) {
        if (verifiedAdminToken.isBlank() || !verifiedAdminLogin.equals(REPO_OWNER, ignoreCase = true)) {
            return@withContext AdminActionResult(false, "Unauthorized", "Admin authentication required", messageRes = com.dareworldradio.android.R.string.admin_res_unauthorized)
        }
        val baseUrl = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/issues/${report.issueNumber}"
        runCatching {
            if (editedProposal != null) {
                val patchBody = JSONObject().put("body", buildIssueMarkdownBody(editedProposal)).toString()
                val patchResp = httpExecutor("PATCH", baseUrl, verifiedAdminToken, patchBody)
                if (patchResp.statusCode !in 200..299) {
                    return@runCatching AdminActionResult(false, "Edit failed", "HTTP ${patchResp.statusCode}", messageRes = com.dareworldradio.android.R.string.admin_res_edit_failed)
                }
            }
            if (action.equals("edit", ignoreCase = true)) {
                return@runCatching AdminActionResult(true, "${report.reportId}: proposal updated.", messageRes = com.dareworldradio.android.R.string.admin_res_report_updated, messageArgs = listOf(report.reportId))
            }
            if (adminNote.isNotBlank()) {
                val noteBody = JSONObject()
                    .put("body", "**Administratorska beleška ($verifiedAdminLogin):** ${adminNote.trim()}")
                    .toString()
                val noteResp = httpExecutor("POST", "$baseUrl/comments", verifiedAdminToken, noteBody)
                if (noteResp.statusCode !in 200..299) {
                    return@runCatching AdminActionResult(false, "Comment failed", "HTTP ${noteResp.statusCode}", messageRes = com.dareworldradio.android.R.string.admin_res_comment_failed)
                }
            }
            val nextLabels = report.labels
                .filterNot { it.lowercase(Locale.ROOT) in setOf("pending", "reviewing", "approved", "rejected", "resolved") }
                .toMutableList()
            if (nextLabels.none { it.equals("station-problem-report", ignoreCase = true) }) {
                nextLabels.add("station-problem-report")
            }
            nextLabels.add(action.lowercase(Locale.ROOT))
            val nextState = if (action.equals("reviewing", ignoreCase = true)) "open" else "closed"
            val updBody = JSONObject()
                .put("labels", JSONArray(nextLabels))
                .put("state", nextState)
                .toString()
            val updResp = httpExecutor("PATCH", baseUrl, verifiedAdminToken, updBody)
            if (updResp.statusCode !in 200..299) {
                return@runCatching AdminActionResult(false, "Status update failed", "HTTP ${updResp.statusCode}", messageRes = com.dareworldradio.android.R.string.admin_res_status_failed)
            }
            AdminActionResult(true, "${report.reportId}: status -> $action", messageRes = com.dareworldradio.android.R.string.admin_res_status_changed, messageArgs = listOf(report.reportId, action))
        }.getOrElse { ex ->
            AdminActionResult(false, "Error", ex.message.orEmpty(), messageRes = com.dareworldradio.android.R.string.admin_res_error)
        }
    }

    fun parseIssuesJson(json: String): List<StationProblemReportItem> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        val out = ArrayList<StationProblemReportItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.has("pull_request")) continue
            val number = obj.optInt("number", 0)
            val title = obj.optString("title", "")
            val body = obj.optString("body", "")
            val htmlUrl = obj.optString("html_url", "")
            val state = obj.optString("state", "open")
            val created = obj.optString("created_at", "")
            val updated = obj.optString("updated_at", created)

            val labelsArr = obj.optJSONArray("labels")
            val labels = ArrayList<String>()
            if (labelsArr != null) {
                for (l in 0 until labelsArr.length()) {
                    val name = labelsArr.optJSONObject(l)?.optString("name", "")?.trim().orEmpty()
                    if (name.isNotEmpty()) labels.add(name)
                }
            }
            val status = when {
                labels.any { it.equals("resolved", ignoreCase = true) } -> ProblemReportStatus.RESOLVED
                labels.any { it.equals("approved", ignoreCase = true) } -> ProblemReportStatus.APPROVED
                labels.any { it.equals("rejected", ignoreCase = true) } -> ProblemReportStatus.REJECTED
                labels.any { it.equals("reviewing", ignoreCase = true) } -> ProblemReportStatus.REVIEWING
                state.equals("closed", ignoreCase = true) -> ProblemReportStatus.RESOLVED
                else -> ProblemReportStatus.PENDING
            }

            val problemRaw = extractSection(body, "Vrsta problema / Problem type", "Vrsta problema", "Problem type")
            val stationName = extractSection(body, "Naziv radio-stanice / Station name", "Naziv radio-stanice", "Station name")
                .ifBlank { title.replace(Regex("^\\[Problem\\]\\s*", RegexOption.IGNORE_CASE), "").trim() }

            out.add(
                StationProblemReportItem(
                    issueNumber = number,
                    title = title,
                    stationUuid = extractSection(body, "ID radio-stanice (UUID)", "Station UUID"),
                    stationName = stationName,
                    currentCountry = extractSection(body, "Trenutna država / Current country", "Trenutna država"),
                    currentCity = extractSection(body, "Trenutni grad / Current city", "Trenutni grad"),
                    currentStreamUrl = extractSection(body, "Trenutni URL strima / Current stream URL", "Trenutni URL strima"),
                    problemType = parseProblemType(problemRaw),
                    proposedName = extractSection(body, "Predloženi naziv stanice (opciono) / Proposed station name", "Predloženi naziv stanice"),
                    proposedCity = extractSection(body, "Predloženi grad (opciono) / Proposed city", "Predloženi grad"),
                    proposedCountry = extractSection(body, "Predložena država (opciono) / Proposed country", "Predložena država"),
                    proposedStreamUrl = extractSection(body, "Predloženi URL strima (opciono) / Proposed stream URL", "Predloženi URL strima"),
                    description = extractSection(body, "Opis problema / Problem description", "Opis problema"),
                    platform = extractSection(body, "Platforma / Platform", "Platforma"),
                    createdAtUtc = created,
                    updatedAtUtc = updated,
                    htmlUrl = htmlUrl,
                    issueState = state,
                    labels = labels,
                    status = status,
                )
            )
        }
        return out
    }

    fun parseAuditHistoryJson(json: String): List<ProblemReportAuditEntry> {
        if (json.isBlank()) return emptyList()
        val arr = JSONObject(json).optJSONArray("entries") ?: return emptyList()
        val out = ArrayList<ProblemReportAuditEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                ProblemReportAuditEntry(
                    reportId = o.optString("report_id", ""),
                    issueNumber = o.optInt("issue_number", 0),
                    stationUuid = o.optString("station_uuid", ""),
                    stationName = o.optString("station_name", ""),
                    problemType = o.optString("problem_type", ""),
                    action = o.optString("action", ""),
                    processedAtUtc = o.optString("processed_at_utc", ""),
                    processedBy = o.optString("processed_by", ""),
                    summary = o.optString("summary", ""),
                )
            )
        }
        return out
    }

    private fun extractSection(body: String, vararg headings: String): String {
        for (h in headings) {
            val escaped = Regex.escape(h)
            val re = Regex("###\\s*$escaped\\s*\\r?\\n+([\\s\\S]*?)(?=\\r?\\n###\\s|$)", RegexOption.IGNORE_CASE)
            val m = re.find(body)
            if (m != null) {
                val v = m.groupValues[1].trim()
                if (v.isNotEmpty() && !v.equals("_No response_", ignoreCase = true)) return v
            }
        }
        return ""
    }

    suspend fun fetchArchivedStations(
        adminToken: String = "",
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): Result<List<ArchivedStationEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val rawJson = if (adminToken.isNotBlank()) {
                fetchGitHubFileContent(CURATED_CATALOG_CONTENTS_API_URL, adminToken, httpExecutor).first
            } else {
                null
            } ?: run {
                val resp = httpExecutor("GET", CURATED_CATALOG_RAW_URL, null, null)
                if (resp.statusCode !in 200..299) throw IOException("HTTP ${resp.statusCode}")
                resp.body
            }
            parseArchivedStationsJson(rawJson)
        }
    }

    fun parseArchivedStationsJson(json: String): List<ArchivedStationEntry> {
        if (json.isBlank()) return emptyList()
        val arr = JSONObject(json).optJSONArray("archived_stations") ?: return emptyList()
        val out = ArrayList<ArchivedStationEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val uuid = o.optString("station_uuid", "").trim()
            val name = o.optString("name", "").trim()
            if (uuid.isEmpty() || name.isEmpty()) continue
            out.add(
                ArchivedStationEntry(
                    stationUuid = uuid,
                    name = name,
                    url = o.optString("url", ""),
                    urlResolved = o.optString("url_resolved", ""),
                    homepage = o.optString("homepage", ""),
                    country = o.optString("country", ""),
                    countryCode = o.optString("country_code", ""),
                    continent = o.optString("continent", "Europe"),
                    state = o.optString("state", ""),
                    city = o.optString("city", ""),
                    tags = o.optString("tags", ""),
                    language = o.optString("language", ""),
                    codec = o.optString("codec", "MP3"),
                    bitrate = o.optInt("bitrate", 128),
                    votes = o.optInt("votes", 50),
                    isHls = o.optBoolean("is_hls", false),
                    categories = o.optString("categories", ""),
                    deletedBy = o.optString("deleted_by", ""),
                    deletedAtUtc = o.optString("deleted_at_utc", ""),
                    reason = o.optString("reason", ""),
                )
            )
        }
        return out
    }

    /**
     * Server-side authenticated soft-delete (archive) of a station from the shared Windows & Android catalog.
     * GitHub strictly enforces owner permissions; regular users cannot delete global stations.
     */
    suspend fun archiveDeleteStationFromSharedCatalog(
        station: RadioStation,
        verifiedAdminToken: String,
        verifiedAdminLogin: String,
        reason: String = "",
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): AdminActionResult = withContext(Dispatchers.IO) {
        if (verifiedAdminToken.isBlank() || !verifiedAdminLogin.equals(REPO_OWNER, ignoreCase = true)) {
            return@withContext AdminActionResult(
                false,
                "Only an authorized administrator can remove a station from the shared catalog.",
                "Unauthorized",
                messageRes = com.dareworldradio.android.R.string.admin_res_only_admin_remove,
            )
        }
        if (station.stationUuid.isBlank()) {
            return@withContext AdminActionResult(false, "The selected station does not have a valid ID.", "InvalidStation", messageRes = com.dareworldradio.android.R.string.admin_res_invalid_station)
        }

        runCatching {
            val (rawJson, sha) = fetchGitHubFileContent(CURATED_CATALOG_CONTENTS_API_URL, verifiedAdminToken, httpExecutor)
            if (rawJson.isNullOrBlank() || sha.isNullOrBlank()) {
                return@runCatching AdminActionResult(false, "Could not load the shared catalog from the server.", "FetchFailed", messageRes = com.dareworldradio.android.R.string.admin_res_catalog_fetch_failed)
            }

            val root = JSONObject(rawJson)
            val nowUtc = utcNowIso()
            root.put("catalog_version", com.dareworldradio.android.BuildConfig.VERSION_NAME)
            root.put("updated_at_utc", nowUtc)

            // Remove from upsert_stations if present
            val upserts = root.optJSONArray("upsert_stations") ?: JSONArray()
            val newUpserts = JSONArray()
            for (i in 0 until upserts.length()) {
                val obj = upserts.optJSONObject(i) ?: continue
                if (!obj.optString("station_uuid", "").equals(station.stationUuid, ignoreCase = true)) {
                    newUpserts.put(obj)
                }
            }
            root.put("upsert_stations", newUpserts)

            // Add UUID to remove_uuids
            val removes = root.optJSONArray("remove_uuids") ?: JSONArray()
            var alreadyRemoved = false
            for (i in 0 until removes.length()) {
                if (removes.optString(i, "").equals(station.stationUuid, ignoreCase = true)) {
                    alreadyRemoved = true
                    break
                }
            }
            if (!alreadyRemoved) removes.put(station.stationUuid)
            root.put("remove_uuids", removes)

            // Prepend to archived_stations for safe 1-click restore
            val archived = root.optJSONArray("archived_stations") ?: JSONArray()
            val newArchived = JSONArray()
            newArchived.put(
                JSONObject().apply {
                    put("station_uuid", station.stationUuid)
                    put("name", station.name)
                    put("url", station.streamUrl)
                    put("url_resolved", station.effectiveStreamUrl)
                    put("homepage", station.homepage)
                    put("country", station.country)
                    put("country_code", station.countryCode)
                    put("continent", station.continent.ifBlank { "Europe" })
                    put("state", station.state)
                    put("city", station.city)
                    put("tags", station.tags)
                    put("language", station.language)
                    put("codec", station.codec.ifBlank { "MP3" })
                    put("bitrate", station.bitrate)
                    put("votes", station.votes)
                    put("is_hls", station.isHls)
                    put("categories", station.categories)
                    put("deleted_by", verifiedAdminLogin)
                    put("deleted_at_utc", nowUtc)
                    put("reason", reason.trim().ifEmpty { "Uklonjeno od strane administratora iz zajedničkog kataloga" })
                }
            )
            for (i in 0 until archived.length()) {
                val obj = archived.optJSONObject(i) ?: continue
                if (!obj.optString("station_uuid", "").equals(station.stationUuid, ignoreCase = true)) {
                    newArchived.put(obj)
                }
            }
            root.put("archived_stations", newArchived)

            val commitRes = commitGitHubFileContent(
                CURATED_CATALOG_CONTENTS_API_URL,
                root.toString(2) + "\n",
                sha,
                "Admin archive-delete station: ${station.name} (${station.stationUuid})",
                verifiedAdminToken,
                httpExecutor,
            )
            if (!commitRes.success) return@runCatching commitRes

            appendAuditEntryBestEffort(
                ProblemReportAuditEntry(
                    reportId = "DWR-DEL-${utcCompactTimestamp()}",
                    issueNumber = 0,
                    stationUuid = station.stationUuid,
                    stationName = station.name,
                    problemType = "admin_delete",
                    action = "archived",
                    processedAtUtc = nowUtc,
                    processedBy = verifiedAdminLogin,
                    summary = "Administrator $verifiedAdminLogin arhivirao i uklonio stanicu '${station.name}' (${station.city}, ${station.country}) iz zajedničkog kataloga.",
                ),
                verifiedAdminToken,
                httpExecutor,
            )

            AdminActionResult(true, "Radio station \"${station.name}\" archived and removed from the shared catalog.", messageRes = com.dareworldradio.android.R.string.admin_res_station_archived, messageArgs = listOf(station.name))
        }.getOrElse { ex ->
            AdminActionResult(false, "Removing the station from the shared catalog failed.", ex.message.orEmpty(), messageRes = com.dareworldradio.android.R.string.admin_res_station_remove_failed)
        }
    }

    /**
     * Server-side authenticated restore of an accidentally archived station back into the shared catalog.
     */
    suspend fun restoreArchivedStationToSharedCatalog(
        archived: ArchivedStationEntry,
        verifiedAdminToken: String,
        verifiedAdminLogin: String,
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): AdminActionResult = withContext(Dispatchers.IO) {
        if (verifiedAdminToken.isBlank() || !verifiedAdminLogin.equals(REPO_OWNER, ignoreCase = true)) {
            return@withContext AdminActionResult(
                false,
                "Only an authorized administrator can restore an archived station.",
                "Unauthorized",
                messageRes = com.dareworldradio.android.R.string.admin_res_only_admin_restore,
            )
        }
        runCatching {
            val (rawJson, sha) = fetchGitHubFileContent(CURATED_CATALOG_CONTENTS_API_URL, verifiedAdminToken, httpExecutor)
            if (rawJson.isNullOrBlank() || sha.isNullOrBlank()) {
                return@runCatching AdminActionResult(false, "Could not load the shared catalog from the server.", "FetchFailed", messageRes = com.dareworldradio.android.R.string.admin_res_catalog_fetch_failed)
            }

            val root = JSONObject(rawJson)
            val nowUtc = utcNowIso()
            root.put("catalog_version", com.dareworldradio.android.BuildConfig.VERSION_NAME)
            root.put("updated_at_utc", nowUtc)

            // Remove from remove_uuids
            val removes = root.optJSONArray("remove_uuids") ?: JSONArray()
            val newRemoves = JSONArray()
            for (i in 0 until removes.length()) {
                val u = removes.optString(i, "")
                if (!u.equals(archived.stationUuid, ignoreCase = true)) newRemoves.put(u)
            }
            root.put("remove_uuids", newRemoves)

            // Remove from archived_stations
            val archArr = root.optJSONArray("archived_stations") ?: JSONArray()
            val newArch = JSONArray()
            for (i in 0 until archArr.length()) {
                val obj = archArr.optJSONObject(i) ?: continue
                if (!obj.optString("station_uuid", "").equals(archived.stationUuid, ignoreCase = true)) {
                    newArch.put(obj)
                }
            }
            root.put("archived_stations", newArch)

            // Upsert back into upsert_stations
            val upserts = root.optJSONArray("upsert_stations") ?: JSONArray()
            val newUpserts = JSONArray()
            for (i in 0 until upserts.length()) {
                val obj = upserts.optJSONObject(i) ?: continue
                if (!obj.optString("station_uuid", "").equals(archived.stationUuid, ignoreCase = true)) {
                    newUpserts.put(obj)
                }
            }
            newUpserts.put(
                JSONObject().apply {
                    put("station_uuid", archived.stationUuid)
                    put("name", archived.name)
                    put("url", archived.url.ifBlank { archived.urlResolved })
                    put("url_resolved", archived.urlResolved.ifBlank { archived.url })
                    put("homepage", archived.homepage)
                    put("country", archived.country)
                    put("country_code", archived.countryCode)
                    put("continent", archived.continent.ifBlank { "Europe" })
                    put("state", archived.state)
                    put("city", archived.city)
                    put("tags", archived.tags)
                    put("language", archived.language)
                    put("codec", archived.codec.ifBlank { "MP3" })
                    put("bitrate", archived.bitrate)
                    put("votes", archived.votes.coerceAtLeast(50))
                    put("is_hls", archived.isHls)
                    put("categories", archived.categories)
                    put("source", "dare-curated")
                }
            )
            root.put("upsert_stations", newUpserts)

            val commitRes = commitGitHubFileContent(
                CURATED_CATALOG_CONTENTS_API_URL,
                root.toString(2) + "\n",
                sha,
                "Admin restore archived station: ${archived.name} (${archived.stationUuid})",
                verifiedAdminToken,
                httpExecutor,
            )
            if (!commitRes.success) return@runCatching commitRes

            appendAuditEntryBestEffort(
                ProblemReportAuditEntry(
                    reportId = "DWR-RST-${utcCompactTimestamp()}",
                    issueNumber = 0,
                    stationUuid = archived.stationUuid,
                    stationName = archived.name,
                    problemType = "admin_restore",
                    action = "restored",
                    processedAtUtc = nowUtc,
                    processedBy = verifiedAdminLogin,
                    summary = "Administrator $verifiedAdminLogin vratio arhiviranu stanicu '${archived.name}' (${archived.city}, ${archived.country}) u zajednički katalog.",
                ),
                verifiedAdminToken,
                httpExecutor,
            )

            AdminActionResult(true, "Radio station \"${archived.name}\" restored to the shared catalog.", messageRes = com.dareworldradio.android.R.string.admin_res_station_restored, messageArgs = listOf(archived.name))
        }.getOrElse { ex ->
            AdminActionResult(false, "Restoring the station failed.", ex.message.orEmpty(), messageRes = com.dareworldradio.android.R.string.admin_res_station_restore_failed)
        }
    }

    /**
     * Server-side authenticated decision for incoming station proposals: edit, approve, reject, or delete duplicate.
     */
    suspend fun processStationSubmissionDecision(
        submission: GitHubStationSubmission,
        action: String, // "edit" | "approve" | "reject" | "delete"
        verifiedAdminToken: String,
        verifiedAdminLogin: String,
        editedDraft: StationSubmissionDraft? = null,
        adminNote: String = "",
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = ::defaultHttpRequest,
    ): AdminActionResult = withContext(Dispatchers.IO) {
        if (verifiedAdminToken.isBlank() || !verifiedAdminLogin.equals(REPO_OWNER, ignoreCase = true)) {
            return@withContext AdminActionResult(false, "Administrator access requires sign-in.", "Unauthorized", messageRes = com.dareworldradio.android.R.string.admin_res_unauthorized)
        }
        val issueUrl = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/issues/${submission.issueNumber}"
        val name = (editedDraft?.name ?: submission.stationName).trim()
        val country = (editedDraft?.country ?: submission.country).trim()
        val city = (editedDraft?.city ?: submission.city).trim()
        val genre = (editedDraft?.genre ?: submission.genre).trim()
        val streamUrl = (editedDraft?.streamUrl ?: submission.streamUrl).trim()
        val quality = (editedDraft?.streamQuality ?: submission.streamQuality).trim()

        runCatching {
            if (editedDraft != null) {
                val body = GitHubSubmissionClient.buildIssueMarkdownBody(editedDraft, submission.platform)
                val patchResp = httpExecutor("PATCH", issueUrl, verifiedAdminToken, JSONObject().put("body", body).toString())
                if (patchResp.statusCode !in 200..299) {
                    return@runCatching AdminActionResult(false, "Editing the proposal failed.", "HTTP ${patchResp.statusCode}", messageRes = com.dareworldradio.android.R.string.admin_res_proposal_edit_failed)
                }
            }
            if (action.equals("edit", ignoreCase = true)) {
                return@runCatching AdminActionResult(true, "Proposal #${submission.issueNumber} ($name) updated.", messageRes = com.dareworldradio.android.R.string.admin_res_proposal_edited, messageArgs = listOf(submission.issueNumber, name))
            }

            if (action.equals("approve", ignoreCase = true)) {
                val (rawJson, sha) = fetchGitHubFileContent(CURATED_CATALOG_CONTENTS_API_URL, verifiedAdminToken, httpExecutor)
                if (rawJson.isNullOrBlank() || sha.isNullOrBlank()) {
                    return@runCatching AdminActionResult(false, "Could not load the shared catalog from the server.", "FetchFailed", messageRes = com.dareworldradio.android.R.string.admin_res_catalog_fetch_failed)
                }
                val root = JSONObject(rawJson)
                val nowUtc = utcNowIso()
                val normUrl = GitHubSubmissionClient.normalizeStreamUrl(streamUrl)
                val hash = sha256Hex(normUrl).take(12)
                val uuid = "dwr-gh-${submission.issueNumber}-$hash"
                val (codec, bitrate) = GitHubSubmissionClient.parseQualityString(quality)

                root.put("catalog_version", com.dareworldradio.android.BuildConfig.VERSION_NAME)
                root.put("updated_at_utc", nowUtc)

                val upserts = root.optJSONArray("upsert_stations") ?: JSONArray()
                val newUpserts = JSONArray()
                for (i in 0 until upserts.length()) {
                    val obj = upserts.optJSONObject(i) ?: continue
                    val existingUuid = obj.optString("station_uuid", "")
                    val existingUrl = GitHubSubmissionClient.normalizeStreamUrl(obj.optString("url_resolved", ""))
                    if (!existingUuid.equals(uuid, ignoreCase = true) && existingUrl != normUrl) {
                        newUpserts.put(obj)
                    }
                }
                newUpserts.put(
                    JSONObject().apply {
                        put("station_uuid", uuid)
                        put("name", name)
                        put("url", streamUrl)
                        put("url_resolved", streamUrl)
                        put("homepage", editedDraft?.website ?: submission.website)
                        put("country", country)
                        put("country_code", "")
                        put("continent", "Europe")
                        put("city", city)
                        put("tags", genre)
                        put("codec", codec)
                        put("bitrate", bitrate)
                        put("votes", 150)
                        put("is_hls", streamUrl.contains(".m3u8", ignoreCase = true))
                        put("source", "github-issue-${submission.issueNumber}")
                    }
                )
                root.put("upsert_stations", newUpserts)

                val commitRes = commitGitHubFileContent(
                    CURATED_CATALOG_CONTENTS_API_URL,
                    root.toString(2) + "\n",
                    sha,
                    "Admin approve station #${submission.issueNumber}: $name",
                    verifiedAdminToken,
                    httpExecutor,
                )
                if (!commitRes.success) return@runCatching commitRes
            }

            if (adminNote.isNotBlank()) {
                val noteBody = JSONObject()
                    .put("body", "**Administrator ($verifiedAdminLogin):** ${adminNote.trim()}")
                    .toString()
                httpExecutor("POST", "$issueUrl/comments", verifiedAdminToken, noteBody)
            }

            val targetLabel = when (action.lowercase(Locale.ROOT)) {
                "approve" -> "approved"
                "delete" -> "duplicate"
                else -> "rejected"
            }
            val nextLabels = submission.labels
                .filterNot { it.lowercase(Locale.ROOT) in setOf("pending", "reviewing", "approved", "rejected", "duplicate") }
                .toMutableList()
            if (nextLabels.none { it.equals("station-submission", ignoreCase = true) }) {
                nextLabels.add("station-submission")
            }
            nextLabels.add(targetLabel)

            val updResp = httpExecutor(
                "PATCH",
                issueUrl,
                verifiedAdminToken,
                JSONObject().put("labels", JSONArray(nextLabels)).put("state", "closed").toString(),
            )
            if (updResp.statusCode !in 200..299) {
                return@runCatching AdminActionResult(false, "Updating the proposal status failed.", "HTTP ${updResp.statusCode}", messageRes = com.dareworldradio.android.R.string.admin_res_proposal_status_failed)
            }

            val okResult = when (action.lowercase(Locale.ROOT)) {
                "approve" -> AdminActionResult(true, "Station \"$name\" approved and added to the shared catalog.",
                    messageRes = com.dareworldradio.android.R.string.admin_res_proposal_approved, messageArgs = listOf(name))
                "delete" -> AdminActionResult(true, "Proposal #${submission.issueNumber} ($name) marked as duplicate/invalid and removed.",
                    messageRes = com.dareworldradio.android.R.string.admin_res_proposal_deleted, messageArgs = listOf(submission.issueNumber, name))
                else -> AdminActionResult(true, "Proposal #${submission.issueNumber} ($name) rejected.",
                    messageRes = com.dareworldradio.android.R.string.admin_res_proposal_rejected, messageArgs = listOf(submission.issueNumber, name))
            }
            okResult
        }.getOrElse { ex ->
            AdminActionResult(false, "Error while processing the station proposal.", ex.message.orEmpty(), messageRes = com.dareworldradio.android.R.string.admin_res_proposal_error)
        }
    }

    private fun fetchGitHubFileContent(
        apiUrl: String,
        token: String?,
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse,
    ): Pair<String?, String?> {
        val resp = httpExecutor("GET", apiUrl, token, null)
        if (resp.statusCode !in 200..299) return null to null
        val obj = JSONObject(resp.body)
        val sha = obj.optString("sha", "").ifBlank { null }
        val b64 = obj.optString("content", "").replace("\n", "").replace("\r", "")
        if (b64.isBlank()) return null to sha
        return String(base64Decode(b64), Charsets.UTF_8) to sha
    }

    private fun commitGitHubFileContent(
        apiUrl: String,
        utf8Content: String,
        sha: String,
        commitMessage: String,
        token: String,
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse,
    ): AdminActionResult {
        val payload = JSONObject().apply {
            put("message", commitMessage)
            put("content", base64Encode(utf8Content.toByteArray(Charsets.UTF_8)))
            put("sha", sha)
            put("branch", "main")
        }
        val resp = httpExecutor("PUT", apiUrl, token, payload.toString())
        if (resp.statusCode !in 200..299) {
            val denied = resp.statusCode == 401 || resp.statusCode == 403
            val msg = if (denied) {
                "The server rejected the change: project owner administrator rights are required."
            } else {
                "Saving the change to the shared catalog failed."
            }
            return AdminActionResult(
                false, msg, "HTTP ${resp.statusCode}",
                messageRes = if (denied) com.dareworldradio.android.R.string.admin_res_save_denied else com.dareworldradio.android.R.string.admin_res_save_failed,
            )
        }
        return AdminActionResult(true, "OK")
    }

    private fun appendAuditEntryBestEffort(
        entry: ProblemReportAuditEntry,
        token: String,
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse,
    ) {
        runCatching {
            val (raw, sha) = fetchGitHubFileContent(AUDIT_CONTENTS_API_URL, token, httpExecutor)
            if (sha.isNullOrBlank()) return
            val existing = if (raw.isNullOrBlank()) mutableListOf() else parseAuditHistoryJson(raw).toMutableList()
            existing.add(0, entry)
            val arr = JSONArray()
            existing.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("report_id", e.reportId)
                        put("issue_number", e.issueNumber)
                        put("station_uuid", e.stationUuid)
                        put("station_name", e.stationName)
                        put("problem_type", e.problemType)
                        put("action", e.action)
                        put("processed_at_utc", e.processedAtUtc)
                        put("processed_by", e.processedBy)
                        put("summary", e.summary)
                    }
                )
            }
            val outObj = JSONObject().apply {
                put("schema_version", 1)
                put("updated_at_utc", entry.processedAtUtc)
                put("entries", arr)
            }
            commitGitHubFileContent(
                AUDIT_CONTENTS_API_URL,
                outObj.toString(2) + "\n",
                sha,
                "Audit log: ${entry.action} ${entry.stationName}",
                token,
                httpExecutor,
            )
        }
    }

    private fun utcNowIso(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun utcCompactTimestamp(): String {
        val fmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    internal fun base64Encode(data: ByteArray): String {
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val sb = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val has1 = i + 1 < data.size
            val has2 = i + 2 < data.size
            val b1 = if (has1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (has2) data[i + 2].toInt() and 0xFF else 0
            sb.append(table[b0 ushr 2])
            sb.append(table[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            sb.append(if (has1) table[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
            sb.append(if (has2) table[b2 and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    internal fun base64Decode(b64: String): ByteArray {
        val clean = b64.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' || it == '=' }
        val inv = IntArray(128) { -1 }
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        for (i in table.indices) inv[table[i].code] = i
        val out = java.io.ByteArrayOutputStream((clean.length * 3) / 4)
        var i = 0
        while (i + 3 < clean.length) {
            val c0 = inv[clean[i].code]
            val c1 = inv[clean[i + 1].code]
            val c2 = if (clean[i + 2] == '=') -1 else inv[clean[i + 2].code]
            val c3 = if (clean[i + 3] == '=') -1 else inv[clean[i + 3].code]
            out.write((c0 shl 2) or (c1 ushr 4))
            if (c2 >= 0) out.write(((c1 and 0x0F) shl 4) or (c2 ushr 2))
            if (c3 >= 0) out.write(((c2 and 0x03) shl 6) or c3)
            i += 4
        }
        return out.toByteArray()
    }

    internal fun defaultHttpRequest(method: String, url: String, token: String?, jsonBody: String?): HttpSimpleResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") setRequestProperty("X-HTTP-Method-Override", "PATCH")
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "DareWorldRadioAndroid/${com.dareworldradio.android.BuildConfig.VERSION_NAME}")
            if (!token.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (jsonBody != null) {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return HttpSimpleResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }
}
