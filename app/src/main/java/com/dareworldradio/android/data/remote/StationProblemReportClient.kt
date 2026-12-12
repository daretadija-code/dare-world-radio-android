// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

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
    val message: String,
    val errorDetail: String = "",
)

data class HttpSimpleResponse(
    val statusCode: Int,
    val body: String,
)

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
            return@withContext AdminActionResult(false, "Unauthorized", "Admin authentication required")
        }
        val baseUrl = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/issues/${report.issueNumber}"
        runCatching {
            if (editedProposal != null) {
                val patchBody = JSONObject().put("body", buildIssueMarkdownBody(editedProposal)).toString()
                val patchResp = httpExecutor("PATCH", baseUrl, verifiedAdminToken, patchBody)
                if (patchResp.statusCode !in 200..299) {
                    return@runCatching AdminActionResult(false, "Edit failed", "HTTP ${patchResp.statusCode}")
                }
            }
            if (action.equals("edit", ignoreCase = true)) {
                return@runCatching AdminActionResult(true, "${report.reportId}: proposal updated.")
            }
            if (adminNote.isNotBlank()) {
                val noteBody = JSONObject()
                    .put("body", "**Administratorska beleška ($verifiedAdminLogin):** ${adminNote.trim()}")
                    .toString()
                val noteResp = httpExecutor("POST", "$baseUrl/comments", verifiedAdminToken, noteBody)
                if (noteResp.statusCode !in 200..299) {
                    return@runCatching AdminActionResult(false, "Comment failed", "HTTP ${noteResp.statusCode}")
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
                return@runCatching AdminActionResult(false, "Status update failed", "HTTP ${updResp.statusCode}")
            }
            AdminActionResult(true, "${report.reportId}: status -> $action")
        }.getOrElse { ex ->
            AdminActionResult(false, "Error", ex.message.orEmpty())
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

    private fun defaultHttpRequest(method: String, url: String, token: String?, jsonBody: String?): HttpSimpleResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") setRequestProperty("X-HTTP-Method-Override", "PATCH")
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "DareWorldRadioAndroid/3.7.0")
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
