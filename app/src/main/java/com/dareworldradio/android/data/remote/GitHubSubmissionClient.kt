// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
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
    val streamQuality: String = "",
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
    val streamQuality: String = "",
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

data class StreamProbeAnalysis(
    val isReachable: Boolean,
    val looksPlayable: Boolean,
    val detectedCodec: String,
    val detectedBitrate: Int,
    val detectedQualityDisplay: String,
    val detail: String,
    /** 3.8.5: language-neutral result kind, localized in the UI (see SubmitStationDialog). */
    val kind: StreamProbeKind = StreamProbeKind.UNREACHABLE,
    val httpCode: Int = 0,
    val contentType: String = "",
    val errorText: String = "",
)

enum class StreamProbeKind { INVALID_URL, HTTP_ERROR, PLAYABLE, NOT_AUDIO, UNREACHABLE }

data class ProposalSubmitResult(
    val success: Boolean,
    val sentDirectly: Boolean = false,
    val openedEmailClient: Boolean = false,
    val trackingId: String = "",
    val mailtoOrTrackingUrl: String = "",
    val messageKey: String = "",
    val errorDetail: String = "",
)

/**
 * Station proposal intake & stream analyzer shared with Dare World Radio for Windows (3.7.2).
 * - ZERO embedded tokens, ZERO passwords, ZERO GitHub account requirement for regular users.
 * - Regular users submit proposals directly via relay or pre-filled email to dare.tadija@gmail.com.
 * - Administrator reviews, plays, edits, approves, rejects, or deletes proposals in Admin Panel.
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

    private val BLOCKED_HOSTS = setOf(
        "youtube.com", "youtu.be", "facebook.com", "instagram.com",
        "tiktok.com", "twitter.com", "x.com", "google.com", "wikipedia.org",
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
        val host = runCatching { URI(streamUrl).host.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
        if (BLOCKED_HOSTS.any { host == it || host.endsWith(".$it") }) {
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

    fun parseQualityString(quality: String?): Pair<String, Int> {
        val q = quality.orEmpty().trim()
        val upper = q.uppercase(Locale.ROOT)
        val codec = when {
            "AAC+" in upper || "HE-AAC" in upper -> "AAC+"
            "AAC" in upper -> "AAC"
            "OPUS" in upper -> "OPUS"
            "OGG" in upper -> "OGG"
            "FLAC" in upper -> "FLAC"
            "HLS" in upper || "M3U8" in upper -> "HLS"
            else -> "MP3"
        }
        val br = Regex("\\b(\\d{2,4})\\b").find(q)?.groupValues?.get(1)?.toIntOrNull()
        val bitrate = if (br != null && br in 16..2000) br else 128
        return codec to bitrate
    }

    fun buildIssueMarkdownBody(
        draft: StationSubmissionDraft,
        platform: String = "Android",
    ): String {
        fun orNone(v: String): String = v.trim().ifEmpty { "_No response_" }
        return listOf(
            "### Naziv radio-stanice",
            orNone(draft.name),
            "",
            "### Država",
            orNone(draft.country),
            "",
            "### Grad",
            orNone(draft.city),
            "",
            "### Muzički žanr ili vrsta programa",
            orNone(draft.genre),
            "",
            "### Direktna stream adresa (URL)",
            orNone(draft.streamUrl),
            "",
            "### Kvalitet strima (opciono)",
            orNone(draft.streamQuality),
            "",
            "### Platforma",
            platform.trim().ifEmpty { "Android" },
        ).joinToString("\n")
    }

    /**
     * Zero-GitHub email proposal link directly to dare.tadija@gmail.com.
     */
    fun buildZeroGitHubMailtoUrl(
        draft: StationSubmissionDraft,
        platform: String = "Android",
    ): String {
        fun enc(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")
        val subject = "[Dare World Radio] Predlog nove radio-stanice: ${draft.name.trim()}"
        val body = listOf(
            "Predlog nove radio-stanice za zajednički katalog Dare World Radio:",
            "",
            "Naziv radio-stanice: ${draft.name.trim()}",
            "Država: ${draft.country.trim()}",
            "Grad: ${draft.city.trim()}",
            "Žanrovi: ${draft.genre.trim()}",
            "Link radio-strima: ${draft.streamUrl.trim()}",
            "Kvalitet strima: ${draft.streamQuality.trim().ifEmpty { "Nepoznato" }}",
            "Platforma: ${platform.trim().ifEmpty { "Android" }}",
        ).joinToString("\r\n")
        return "mailto:${StationProblemReportClient.ADMIN_EMAIL}?subject=${enc(subject)}&body=${enc(body)}"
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
                setRequestProperty("User-Agent", "DareWorldRadioAndroid/${com.dareworldradio.android.BuildConfig.VERSION_NAME}")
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
                setRequestProperty("User-Agent", "DareWorldRadioAndroid/${com.dareworldradio.android.BuildConfig.VERSION_NAME}")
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

    suspend fun probeStreamDetailed(url: String): StreamProbeAnalysis = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (!isValidHttpUrl(clean)) {
            return@withContext StreamProbeAnalysis(
                isReachable = false,
                looksPlayable = false,
                detectedCodec = "",
                detectedBitrate = 0,
                detectedQualityDisplay = "",
                detail = "Invalid stream address (it must start with http:// or https://).",
                kind = StreamProbeKind.INVALID_URL,
            )
        }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(clean).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DareWorldRadioAndroid/${com.dareworldradio.android.BuildConfig.VERSION_NAME}")
                setRequestProperty("Icy-MetaData", "1")
            }
            val code = conn.responseCode
            if (code !in 200..399) {
                return@withContext StreamProbeAnalysis(
                    isReachable = false,
                    looksPlayable = false,
                    detectedCodec = "",
                    detectedBitrate = 0,
                    detectedQualityDisplay = "",
                    detail = "The server returned HTTP $code.",
                    kind = StreamProbeKind.HTTP_ERROR,
                    httpCode = code,
                )
            }
            val contentType = conn.contentType.orEmpty().lowercase(Locale.ROOT)
            val icyBr = conn.getHeaderField("icy-br").orEmpty()
            val icyName = conn.getHeaderField("icy-name").orEmpty()
            val bitrate = Regex("\\d+").find(icyBr)?.value?.toIntOrNull() ?: 0
            val codec = when {
                "mpeg" in contentType || "mp3" in contentType -> "MP3"
                "aacp" in contentType -> "AAC+"
                "aac" in contentType -> "AAC"
                "ogg" in contentType -> "OGG"
                "opus" in contentType -> "OPUS"
                "flac" in contentType -> "FLAC"
                "mpegurl" in contentType || ".m3u8" in clean.lowercase(Locale.ROOT) -> "HLS"
                ".aac" in clean.lowercase(Locale.ROOT) -> "AAC"
                ".ogg" in clean.lowercase(Locale.ROOT) -> "OGG"
                else -> "MP3"
            }
            val looksPlayable =
                contentType.startsWith("audio/") ||
                    "ogg" in contentType ||
                    "mpegurl" in contentType ||
                    "octet-stream" in contentType ||
                    icyName.isNotBlank() ||
                    icyBr.isNotBlank() ||
                    ".m3u8" in clean.lowercase(Locale.ROOT)

            val qualityDisplay = if (bitrate > 0) "$codec $bitrate kbps" else codec
            val detail = if (looksPlayable) {
                "The stream is available and ready to play ($qualityDisplay)."
            } else {
                "The server responds (HTTP $code), but the content type ($contentType) may not be a direct audio stream."
            }
            StreamProbeAnalysis(
                isReachable = true,
                looksPlayable = looksPlayable,
                detectedCodec = codec,
                detectedBitrate = bitrate,
                detectedQualityDisplay = qualityDisplay,
                detail = detail,
                kind = if (looksPlayable) StreamProbeKind.PLAYABLE else StreamProbeKind.NOT_AUDIO,
                httpCode = code,
                contentType = contentType,
            )
        } catch (err: Throwable) {
            StreamProbeAnalysis(
                isReachable = false,
                looksPlayable = false,
                detectedCodec = "",
                detectedBitrate = 0,
                detectedQualityDisplay = "",
                detail = "The stream is currently unavailable (${err.localizedMessage ?: err.javaClass.simpleName}).",
                kind = StreamProbeKind.UNREACHABLE,
                errorText = err.localizedMessage ?: err.javaClass.simpleName,
            )
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    suspend fun submitProposalDirect(
        draft: StationSubmissionDraft,
        relayBaseUrl: String = "",
        adminToken: String = "",
        platform: String = "Android",
        httpExecutor: (method: String, url: String, token: String?, jsonBody: String?) -> HttpSimpleResponse = StationProblemReportClient::defaultHttpRequest,
    ): ProposalSubmitResult = withContext(Dispatchers.IO) {
        val validation = validateDraft(draft)
        if (!validation.isValid) {
            return@withContext ProposalSubmitResult(success = false, messageKey = validation.errorKey)
        }

        // 1. Direct serverless relay (zero GitHub account required)
        val cleanRelay = relayBaseUrl.trim().trimEnd('/')
        if (cleanRelay.startsWith("https://", ignoreCase = true) ||
            cleanRelay.startsWith("http://127.0.0.1", ignoreCase = true)
        ) {
            val submitUrl = when {
                cleanRelay.endsWith("/submit-station", ignoreCase = true) -> cleanRelay
                cleanRelay.endsWith("/report", ignoreCase = true) ->
                    cleanRelay.dropLast("/report".length) + "/submit-station"
                else -> "$cleanRelay/submit-station"
            }
            return@withContext runCatching {
                val payload = JSONObject().apply {
                    put("type", "station_submission")
                    put("station_name", draft.name.trim())
                    put("country", draft.country.trim())
                    put("city", draft.city.trim())
                    put("genre", draft.genre.trim())
                    put("stream_url", draft.streamUrl.trim())
                    put("stream_quality", draft.streamQuality.trim())
                    put("platform", platform)
                }
                val resp = httpExecutor("POST", submitUrl, null, payload.toString())
                if (resp.statusCode !in 200..299) {
                    ProposalSubmitResult(false, messageKey = "send_failed", errorDetail = "HTTP ${resp.statusCode}")
                } else {
                    val id = runCatching { JSONObject(resp.body).optString("submission_id", "DWR-SUB") }
                        .getOrDefault("DWR-SUB")
                    ProposalSubmitResult(
                        success = true,
                        sentDirectly = true,
                        trackingId = id,
                        messageKey = "sent_direct",
                    )
                }
            }.getOrElse { ex ->
                ProposalSubmitResult(false, messageKey = "send_failed", errorDetail = ex.message.orEmpty())
            }
        }

        // 2. Direct GitHub API when authenticated admin is signed in
        val cleanToken = adminToken.trim()
        if (cleanToken.length >= 12) {
            return@withContext runCatching {
                val payload = JSONObject().apply {
                    put("title", "[Station] ${draft.name.trim()}")
                    put("body", buildIssueMarkdownBody(draft, platform))
                    put("labels", JSONArray(listOf("station-submission", "pending")))
                }
                val resp = httpExecutor(
                    "POST",
                    "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/issues",
                    cleanToken,
                    payload.toString(),
                )
                if (resp.statusCode !in 200..299) {
                    ProposalSubmitResult(false, messageKey = "send_failed", errorDetail = "HTTP ${resp.statusCode}")
                } else {
                    val num = runCatching { JSONObject(resp.body).optInt("number", 0) }.getOrDefault(0)
                    ProposalSubmitResult(
                        success = true,
                        sentDirectly = true,
                        trackingId = if (num > 0) "DWR-SUB-$num" else "DWR-SUB",
                        messageKey = "sent_direct",
                    )
                }
            }.getOrElse { ex ->
                ProposalSubmitResult(false, messageKey = "send_failed", errorDetail = ex.message.orEmpty())
            }
        }

        // 3. Zero-GitHub direct email to dare.tadija@gmail.com
        ProposalSubmitResult(
            success = true,
            openedEmailClient = true,
            mailtoOrTrackingUrl = buildZeroGitHubMailtoUrl(draft, platform),
            messageKey = "email_prepared",
        )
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
            val streamUrl = findField(sections, "stream", "url strima", "link radio-strima", "url")
            val genre = findField(sections, "žanr", "zanr", "genre", "kategorija")
            val quality = findField(sections, "kvalitet", "quality")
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
                    streamQuality = quality,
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
        "rejected" in labels || "duplicate" in labels -> SubmissionStatus.REJECTED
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
