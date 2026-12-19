// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.sync

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CloudSyncSession(
    val serverUrl: String,
    val email: String,
    val token: String,
    val lastSyncedUtc: String = "",
)

data class CloudSyncResult(
    val success: Boolean,
    val message: String,
    val remoteJson: String? = null,
)

/**
 * Cross-device Favorites Cloud Sync client (Android <-> Windows) backed by the
 * Dare World Radio Cloudflare Sync Relay (salted PBKDF2-SHA256 auth, bearer token, JSON schema v1).
 * Passwords are NEVER stored locally; only the signed bearer session token is persisted in private app storage.
 */
class FavoritesCloudSyncClient(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentSession(): CloudSyncSession? {
        val token = prefs.getString(KEY_TOKEN, null).orEmpty()
        if (token.isBlank()) return null
        return CloudSyncSession(
            serverUrl = prefs.getString(KEY_SERVER, "").orEmpty(),
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            token = token,
            lastSyncedUtc = prefs.getString(KEY_LAST_SYNC, "").orEmpty(),
        )
    }

    fun isSignedIn(): Boolean = currentSession() != null

    fun signOut() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_EMAIL).remove(KEY_LAST_SYNC).apply()
    }

    suspend fun register(serverUrl: String, email: String, password: String): CloudSyncResult =
        authenticate(serverUrl, "/auth/register", email, password)

    suspend fun signIn(serverUrl: String, email: String, password: String): CloudSyncResult =
        authenticate(serverUrl, "/auth/login", email, password)

    private suspend fun authenticate(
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
                .putString(KEY_SERVER, base)
                .putString(KEY_EMAIL, cleanEmail)
                .putString(KEY_TOKEN, token)
                .apply()
            CloudSyncResult(true, "Signed in as $cleanEmail")
        }.getOrElse { err ->
            CloudSyncResult(false, err.localizedMessage ?: "Authentication failed")
        }
    }

    suspend fun pullFavoritesJson(): CloudSyncResult = withContext(Dispatchers.IO) {
        val session = currentSession() ?: return@withContext CloudSyncResult(false, "Not signed in.")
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

    companion object {
        private const val PREFS_NAME = "dwr_cloud_sync"
        private const val KEY_SERVER = "server_url"
        private const val KEY_EMAIL = "email"
        private const val KEY_TOKEN = "token"
        private const val KEY_LAST_SYNC = "last_sync_utc"
    }
}
