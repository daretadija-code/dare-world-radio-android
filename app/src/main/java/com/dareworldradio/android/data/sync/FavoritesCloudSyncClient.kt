// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.sync

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class CloudSyncProvider(val wireName: String) {
    GITHUB_GIST("github_gist"),
    CUSTOM_SERVER("custom_server");

    companion object {
        fun fromWireName(value: String?): CloudSyncProvider =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: GITHUB_GIST
    }
}

data class CloudSyncSession(
    val provider: CloudSyncProvider = CloudSyncProvider.GITHUB_GIST,
    val serverUrl: String = FavoritesCloudSyncClient.GITHUB_API_BASE_URL,
    val email: String = "",
    val accountName: String = "",
    val token: String = "",
    val gistId: String = "",
    val lastSyncedUtc: String = "",
) {
    val displayAccount: String
        get() = email.ifBlank { accountName.ifBlank { "Dare World Radio" } }
}

data class CloudSyncResult(
    val success: Boolean,
    val message: String,
    val remoteJson: String? = null,
)

/**
 * Unified Cross-Device Favorites Cloud Sync client (Android <-> Windows).
 * Shares the EXACT same account & storage protocol as Dare World Radio for Windows:
 * 1. Built-in default GitHub Cloud Account (Private Gist `dare-world-radio-favorites.json`).
 * 2. Optional self-hosted Cloudflare Sync Relay (salted PBKDF2-SHA256 auth + bearer token).
 *
 * Passwords are NEVER stored locally; only the bearer session token is persisted in private app storage.
 */
class FavoritesCloudSyncClient(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentSession(): CloudSyncSession? {
        val token = prefs.getString(KEY_TOKEN, null).orEmpty()
        if (token.isBlank()) return null
        return CloudSyncSession(
            provider = CloudSyncProvider.fromWireName(prefs.getString(KEY_PROVIDER, CloudSyncProvider.GITHUB_GIST.wireName)),
            serverUrl = prefs.getString(KEY_SERVER, GITHUB_API_BASE_URL).orEmpty().ifBlank { GITHUB_API_BASE_URL },
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            accountName = prefs.getString(KEY_ACCOUNT_NAME, "").orEmpty(),
            token = token,
            gistId = prefs.getString(KEY_GIST_ID, "").orEmpty(),
            lastSyncedUtc = prefs.getString(KEY_LAST_SYNC, "").orEmpty(),
        )
    }

    fun savedCustomServerUrl(): String = prefs.getString(KEY_CUSTOM_SERVER, "").orEmpty()

    fun saveCustomServerUrl(url: String) {
        prefs.edit().putString(KEY_CUSTOM_SERVER, url.trim()).apply()
    }

    fun isSignedIn(): Boolean = currentSession() != null

    fun signOut() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_EMAIL)
            .remove(KEY_ACCOUNT_NAME)
            .remove(KEY_GIST_ID)
            .remove(KEY_LAST_SYNC)
            .apply()
    }

    suspend fun signInWithGitHubToken(token: String): CloudSyncResult = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.length < 10) {
            return@withContext CloudSyncResult(false, "Access token is required.")
        }

        runCatching {
            val conn = (URL("$GITHUB_API_BASE_URL/user").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                applyGitHubHeaders(this, cleanToken)
            }
            val code = conn.responseCode
            val scopesHeader = conn.getHeaderField("X-OAuth-Scopes").orEmpty()
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                val err = runCatching { JSONObject(body).optString("message") }.getOrDefault("").ifBlank { "HTTP $code" }
                return@withContext CloudSyncResult(false, "Authentication failed ($code): $err")
            }

            if (scopesHeader.isNotBlank()) {
                val scopes = scopesHeader.split(',').map { it.trim().lowercase() }
                if (scopes.none { it == "gist" }) {
                    return@withContext CloudSyncResult(false, "Token is missing required 'gist' permission.")
                }
            }

            val obj = JSONObject(body)
            val login = obj.optString("login", "").trim()
            val email = obj.optString("email", "").takeUnless { it == "null" }.orEmpty().trim()
            val display = email.ifBlank { login }
            if (display.isBlank()) {
                return@withContext CloudSyncResult(false, "Could not read GitHub account profile.")
            }

            val existingGistId = findExistingSyncGistId(cleanToken).orEmpty()
            prefs.edit()
                .putString(KEY_PROVIDER, CloudSyncProvider.GITHUB_GIST.wireName)
                .putString(KEY_SERVER, GITHUB_API_BASE_URL)
                .putString(KEY_ACCOUNT_NAME, login)
                .putString(KEY_EMAIL, display)
                .putString(KEY_TOKEN, cleanToken)
                .putString(KEY_GIST_ID, existingGistId)
                .apply()

            CloudSyncResult(true, "Signed in as $display")
        }.getOrElse { err ->
            CloudSyncResult(false, err.localizedMessage ?: "Authentication failed")
        }
    }

    suspend fun register(serverUrl: String, email: String, password: String): CloudSyncResult =
        authenticateCustomServer(serverUrl, "/auth/register", email, password)

    suspend fun signIn(serverUrl: String, email: String, password: String): CloudSyncResult =
        authenticateCustomServer(serverUrl, "/auth/login", email, password)

    private suspend fun authenticateCustomServer(
        serverUrl: String,
        endpoint: String,
        email: String,
        password: String,
    ): CloudSyncResult = withContext(Dispatchers.IO) {
        val base = serverUrl.trim().trimEnd('/')
        val cleanEmail = email.trim().lowercase()
        if (!base.startsWith("https://") && !base.startsWith("http://")) {
            return@withContext CloudSyncResult(false, "Valid sync server URL is required.")
        }
        if (!cleanEmail.contains("@") || password.length < 8) {
            return@withContext CloudSyncResult(false, "Valid email and password (min. 8 characters) required.")
        }

        runCatching {
            val conn = (URL("$base$endpoint").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            val payload = JSONObject().put("email", cleanEmail).put("password", password).toString()
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                val err = runCatching { JSONObject(body).optString("error") }.getOrDefault("").ifBlank { "HTTP $code" }
                return@withContext CloudSyncResult(false, err)
            }
            val token = JSONObject(body).optString("token", "")
            if (token.isBlank()) {
                return@withContext CloudSyncResult(false, "Server did not return a session token.")
            }
            prefs.edit()
                .putString(KEY_PROVIDER, CloudSyncProvider.CUSTOM_SERVER.wireName)
                .putString(KEY_SERVER, base)
                .putString(KEY_CUSTOM_SERVER, base)
                .putString(KEY_ACCOUNT_NAME, cleanEmail)
                .putString(KEY_EMAIL, cleanEmail)
                .putString(KEY_TOKEN, token)
                .remove(KEY_GIST_ID)
                .apply()
            CloudSyncResult(true, "Signed in as $cleanEmail")
        }.getOrElse { err ->
            CloudSyncResult(false, err.localizedMessage ?: "Authentication failed")
        }
    }

    suspend fun pullFavoritesJson(): CloudSyncResult = withContext(Dispatchers.IO) {
        val session = currentSession() ?: return@withContext CloudSyncResult(false, "Not signed in.")
        if (session.provider == CloudSyncProvider.GITHUB_GIST) {
            return@withContext pullFromGitHubGist(session)
        }
        runCatching {
            val conn = (URL("${session.serverUrl}/sync/favorites").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer ${session.token}")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                CloudSyncResult(false, "Pull failed (HTTP $code)")
            } else {
                CloudSyncResult(true, "Pulled remote favorites", remoteJson = body)
            }
        }.getOrElse { err ->
            CloudSyncResult(false, err.localizedMessage ?: "Pull failed")
        }
    }

    suspend fun pushFavoritesJson(jsonPayload: String): CloudSyncResult = withContext(Dispatchers.IO) {
        val session = currentSession() ?: return@withContext CloudSyncResult(false, "Not signed in.")
        if (session.provider == CloudSyncProvider.GITHUB_GIST) {
            return@withContext pushToGitHubGist(session, jsonPayload)
        }
        runCatching {
            val conn = (URL("${session.serverUrl}/sync/favorites").openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                connectTimeout = 15_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer ${session.token}")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.use { it.write(jsonPayload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) {
                CloudSyncResult(false, "Upload failed (HTTP $code)")
            } else {
                val nowIso = java.time.Instant.now().toString()
                prefs.edit().putString(KEY_LAST_SYNC, nowIso).apply()
                CloudSyncResult(true, "Favorites synchronized.")
            }
        }.getOrElse { err ->
            CloudSyncResult(false, err.localizedMessage ?: "Upload failed")
        }
    }

    private fun findExistingSyncGistId(token: String): String? {
        return runCatching {
            val conn = (URL("$GITHUB_API_BASE_URL/gists?per_page=100").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                applyGitHubHeaders(this, token)
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) return@runCatching null
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val gist = arr.optJSONObject(i) ?: continue
                val files = gist.optJSONObject("files") ?: continue
                if (files.has(SYNC_GIST_FILENAME)) {
                    val id = gist.optString("id", "").trim()
                    if (id.isNotEmpty()) return@runCatching id
                }
            }
            null
        }.getOrNull()
    }

    private fun pullFromGitHubGist(session: CloudSyncSession): CloudSyncResult {
        return runCatching {
            var gistId = session.gistId.ifBlank { findExistingSyncGistId(session.token).orEmpty() }
            if (gistId.isNotBlank() && gistId != session.gistId) {
                prefs.edit().putString(KEY_GIST_ID, gistId).apply()
            }
            if (gistId.isBlank()) {
                return@runCatching CloudSyncResult(true, "No remote favorites yet", remoteJson = null)
            }

            val conn = (URL("$GITHUB_API_BASE_URL/gists/$gistId").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                applyGitHubHeaders(this, session.token)
            }
            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                prefs.edit().remove(KEY_GIST_ID).apply()
                return@runCatching CloudSyncResult(true, "Remote gist recreated", remoteJson = null)
            }
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@runCatching CloudSyncResult(false, "GitHub Gist pull failed (HTTP $code)")
            }
            val files = JSONObject(body).optJSONObject("files")
            val fileObj = files?.optJSONObject(SYNC_GIST_FILENAME)
            if (fileObj == null) {
                return@runCatching CloudSyncResult(true, "No sync file yet", remoteJson = null)
            }
            val content = if (fileObj.optBoolean("truncated", false) && fileObj.optString("raw_url").isNotBlank()) {
                val rawConn = (URL(fileObj.optString("raw_url")).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    applyGitHubHeaders(this, session.token)
                }
                val rawText = rawConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                rawConn.disconnect()
                rawText
            } else {
                fileObj.optString("content", "")
            }
            CloudSyncResult(true, "Pulled remote favorites", remoteJson = content)
        }.getOrElse { err ->
            CloudSyncResult(false, err.localizedMessage ?: "GitHub Gist pull failed")
        }
    }

    private fun pushToGitHubGist(session: CloudSyncSession, jsonPayload: String): CloudSyncResult {
        return runCatching {
            val gistId = session.gistId.ifBlank { findExistingSyncGistId(session.token).orEmpty() }
            val filesObj = JSONObject().put(
                SYNC_GIST_FILENAME,
                JSONObject().put("content", jsonPayload),
            )
            val bodyJson = JSONObject().apply {
                put("description", SYNC_GIST_DESCRIPTION)
                if (gistId.isBlank()) put("public", false)
                put("files", filesObj)
            }.toString()

            val targetUrl = if (gistId.isBlank()) "$GITHUB_API_BASE_URL/gists" else "$GITHUB_API_BASE_URL/gists/$gistId"
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = if (gistId.isBlank()) "POST" else "PATCH"
                connectTimeout = 15_000
                readTimeout = 20_000
                doOutput = true
                applyGitHubHeaders(this, session.token)
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val respBody = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@runCatching CloudSyncResult(false, "GitHub Gist upload failed (HTTP $code)")
            }
            val savedId = runCatching { JSONObject(respBody).optString("id", gistId) }.getOrDefault(gistId)
            val nowIso = java.time.Instant.now().toString()
            prefs.edit()
                .putString(KEY_GIST_ID, savedId)
                .putString(KEY_LAST_SYNC, nowIso)
                .apply()
            CloudSyncResult(true, "Favorites synchronized.")
        }.getOrElse { err ->
            CloudSyncResult(false, err.localizedMessage ?: "GitHub Gist upload failed")
        }
    }

    private fun applyGitHubHeaders(conn: HttpURLConnection, token: String) {
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "DareWorldRadio-Android/4.6.4")
    }

    companion object {
        const val GITHUB_API_BASE_URL = "https://api.github.com"
        const val GITHUB_SIGN_IN_TOKEN_URL = "https://github.com/settings/tokens/new?scopes=gist&description=Dare+World+Radio+Sync"
        const val GITHUB_CREATE_ACCOUNT_URL = "https://github.com/signup"
        const val SYNC_GIST_FILENAME = "dare-world-radio-favorites.json"
        const val SYNC_GIST_DESCRIPTION = "Dare World Radio Favorites Sync (Windows & Android)"

        fun buildSignInPageUrl(provider: CloudSyncProvider, customServerUrl: String = ""): String {
            if (provider == CloudSyncProvider.CUSTOM_SERVER) {
                val base = customServerUrl.trim().trimEnd('/')
                if (base.startsWith("https://") || base.startsWith("http://")) return "$base/login"
            }
            return GITHUB_SIGN_IN_TOKEN_URL
        }

        fun buildCreateAccountPageUrl(provider: CloudSyncProvider, customServerUrl: String = ""): String {
            if (provider == CloudSyncProvider.CUSTOM_SERVER) {
                val base = customServerUrl.trim().trimEnd('/')
                if (base.startsWith("https://") || base.startsWith("http://")) return "$base/register"
            }
            return GITHUB_CREATE_ACCOUNT_URL
        }

        private const val PREFS_NAME = "dwr_cloud_sync"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_SERVER = "server_url"
        private const val KEY_CUSTOM_SERVER = "custom_server_url"
        private const val KEY_EMAIL = "email"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_TOKEN = "token"
        private const val KEY_GIST_ID = "gist_id"
        private const val KEY_LAST_SYNC = "last_sync_utc"
    }
}
