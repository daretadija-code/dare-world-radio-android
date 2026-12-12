// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

enum class SubmissionStatus {
    PENDING,
    REVIEWING,
    APPROVED,
    REJECTED,
}

data class StationSubmissionDraft(
    val name: String = "",
    val country: String = "",
    val city: String = "",
    val streamUrl: String = "",
    val genre: String = "",
    val website: String = "",
    val notes: String = "",
)

data class SubmissionValidationResult(
    val isValid: Boolean,
    val errorKey: String = "",
)

data class GitHubStationSubmission(
    val issueNumber: Int,
    val title: String,
    val htmlUrl: String,
    val state: String,
    val labels: List<String>,
    val createdAtUtc: String,
    val updatedAtUtc: String,
    val stationName: String,
    val country: String,
    val city: String,
    val streamUrl: String,
    val genre: String,
    val website: String,
    val notes: String,
    val platform: String,
    val status: SubmissionStatus,
)

data class StreamProbeResult(
    val reachable: Boolean,
    val statusCode: Int,
    val contentType: String,
    val errorMessage: String = "",
)

/**
 * Serverless GitHub Issues intake & public proposal reader shared with Dare World Radio for Windows.
 * - ZERO embedded tokens, ZERO passwords, ZERO custom servers.
 * - Submitting a station opens the official pre-filled GitHub Issue Form in the user's browser.
 * - Admin proposal list reads public GitHub Issues (`station-submission` label); privileged actions
 *   (reviewing/approve/reject) open the GitHub issue in the browser so GitHub authenticates the owner.
 */
object GitHubSubmissionClient {

    const val REPO_OWNER = "daretadija-code"
    const val REPO_NAME = "dare-world-radio"
    const val ISSUES_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/issues?labels=station-submission&state=all&per_page=100"
    const val NEW_ISSUE_FORM_BASE_URL =
        "https://github.com/$REPO_OWNER/$REPO_NAME/issues/new"
    const val SUBMISSION_TEMPLATE = "station-submission.yml"

    private val PLACEHOLDER_VALUES = setOf(
        "test", "asdf", "qwerty", "xxx", "aaa", "123", "1234", "none", "n/a", "null", "unknown"
    )

    fun validateDraft(draft: StationSubmissionDraft): SubmissionValidationResult {
        val name = draft.name.trim()
        val country = draft.country.trim()
        val streamUrl = draft.streamUrl.trim()
        val website = draft.website.trim()

        if (name.length < 2 || name.lowercase(Locale.ROOT) in PLACEHOLDER_VALUES) {
            return SubmissionValidationResult(false, "name")
        }
        if (country.length < 2 || country.lowercase(Locale.ROOT) in PLACEHOLDER_VALUES) {
            return SubmissionValidationResult(false, "country")
        }
        if (!isValidHttpUrl(streamUrl)) {
            return SubmissionValidationResult(false, "stream_url")
        }
        if (website.isNotEmpty() && !isValidHttpUrl(website)) {
            return SubmissionValidationResult(false, "website")
        }
        return SubmissionValidationResult(true)
    }

    fun isValidHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        return runCatching {
            val uri = URI(trimmed)
            val host = uri.host.orEmpty()
            host.isNotBlank() && (host.contains('.') || host.equals("localhost", ignoreCase = true).not() && host.any { it.isDigit() })
        }.getOrDefault(false)
    }

    fun normalizeStreamUrl(raw: String): String {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        return trimmed.trimEnd('/')
    }

    fun buildPreFilledIssueFormUrl(
        draft: StationSubmissionDraft,
        platform: String = "Android",
    ): String {
        fun enc(v: String): String = URLEncoder.encode(v.trim(), "UTF-8")
        val title = "[Station] ${draft.name.trim()}" +
            if (draft.country.isNotBlank()) " (${draft.country.trim()})" else ""

        val params = linkedMapOf(
            "template" to SUBMISSION_TEMPLATE,
            "title" to title,
            "station_name" to draft.name.trim(),
            "country" to draft.country.trim(),
            "city" to draft.city.trim(),
            "stream_url" to draft.streamUrl.trim(),
            "genre" to draft.genre.trim(),
            "website" to draft.website.trim(),
            "notes" to draft.notes.trim(),
            "platform" to platform,
        )
        val query = params.entries
            .filter { it.value.isNotEmpty() }
            .joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return "$NEW_ISSUE_FORM_BASE_URL?$query"
    }

    suspend fun fetchSubmissions(): Result<List<GitHubStationSubmission>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(ISSUES_API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DareWorldRadioAndroid/3.0.0")
            }
            try {
                val code = conn.responseCode
                check(code in 200..299) { "HTTP $code loading station proposals" }
                val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseIssuesJson(json)
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun probeStreamUrl(url: String): StreamProbeResult = withContext(Dispatchers.IO) {
        if (!isValidHttpUrl(url)) {
            return@withContext StreamProbeResult(false, 0, "", "Invalid URL")
        }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url.trim()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DareWorldRadioAndroid/3.0.0")
                setRequestProperty("Icy-MetaData", "1")
            }
            val code = conn.responseCode
            val contentType = conn.contentType.orEmpty()
            StreamProbeResult(
                reachable = code in 200..399,
                statusCode = code,
                contentType = contentType,
            )
        } catch (err: Throwable) {
            StreamProbeResult(
                reachable = false,
                statusCode = 0,
                contentType = "",
                errorMessage = err.localizedMessage ?: err.javaClass.simpleName,
            )
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun parseIssuesJson(json: String): List<GitHubStationSubmission> {
        val arr = JSONArray(json)
        val result = ArrayList<GitHubStationSubmission>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            // Skip pull requests returned by /issues endpoint
            if (obj.has("pull_request")) continue

            val number = obj.optInt("number", 0)
            if (number <= 0) continue
            val title = obj.optString("title", "").trim()
            val htmlUrl = obj.optString("html_url", "").trim()
            val state = obj.optString("state", "open").trim().lowercase(Locale.ROOT)
            val createdAt = obj.optString("created_at", "").trim()
            val updatedAt = obj.optString("updated_at", "").trim()
            val body = obj.optString("body", "")

            val labels = mutableListOf<String>()
            val labelsArr = obj.optJSONArray("labels")
            if (labelsArr != null) {
                for (j in 0 until labelsArr.length()) {
                    val lblObj = labelsArr.optJSONObject(j) ?: continue
                    val name = lblObj.optString("name", "").trim().lowercase(Locale.ROOT)
                    if (name.isNotEmpty()) labels.add(name)
                }
            }

            val sections = parseIssueFormBody(body)
            val stationName = findField(sections, "naziv", "station name", "name")
                .ifBlank { title.removePrefix("[Station]").trim() }
            val country = findField(sections, "država", "drzava", "country")
            val city = findField(sections, "grad", "city")
            val streamUrl = findField(sections, "stream", "url strima", "url")
            val genre = findField(sections, "žanr", "zanr", "genre", "kategorija")
            val website = findField(sections, "zvanični sajt", "zvanicni sajt", "website", "sajt")
            val notes = findField(sections, "napomena", "opis", "notes", "description")
            val platform = findField(sections, "platform", "verzija").ifBlank { "Web" }

            val status = resolveStatus(labels, state)
            result.add(
                GitHubStationSubmission(
                    issueNumber = number,
                    title = title,
                    htmlUrl = htmlUrl,
                    state = state,
                    labels = labels,
                    createdAtUtc = createdAt,
                    updatedAtUtc = updatedAt,
                    stationName = stationName,
                    country = country,
                    city = city,
                    streamUrl = streamUrl,
                    genre = genre,
                    website = website,
                    notes = notes,
                    platform = platform,
                    status = status,
                )
            )
        }
        return result
    }

    private fun resolveStatus(labels: List<String>, state: String): SubmissionStatus = when {
        "approved" in labels -> SubmissionStatus.APPROVED
        "rejected" in labels -> SubmissionStatus.REJECTED
        "reviewing" in labels -> SubmissionStatus.REVIEWING
        state == "closed" -> SubmissionStatus.REJECTED
        else -> SubmissionStatus.PENDING
    }

    private fun parseIssueFormBody(body: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        var currentHeader: String? = null
        val buffer = StringBuilder()

        fun flush() {
            val h = currentHeader ?: return
            val value = buffer.toString().trim()
            if (value.isNotEmpty() && !value.equals("_No response_", ignoreCase = true)) {
                map[h.lowercase(Locale.ROOT)] = value
            }
            buffer.clear()
        }

        for (rawLine in body.lineSequence()) {
            val line = rawLine.trimEnd('\r')
            if (line.startsWith("### ")) {
                flush()
                currentHeader = line.removePrefix("### ").trim()
            } else if (currentHeader != null) {
                if (buffer.isNotEmpty()) buffer.append('\n')
                buffer.append(line)
            }
        }
        flush()
        return map
    }

    private fun findField(sections: Map<String, String>, vararg needles: String): String {
        for (needle in needles) {
            val match = sections.entries.firstOrNull { (k, _) -> k.contains(needle, ignoreCase = true) }
            if (match != null && match.value.isNotBlank()) {
                return match.value.trim()
            }
        }
        return ""
    }
}
