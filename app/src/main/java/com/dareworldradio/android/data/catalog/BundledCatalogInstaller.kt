// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import android.content.Context
import android.util.Log
import com.dareworldradio.android.domain.model.CatalogManifest
import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Extracts and SHA-256 verifies the bundled compressed catalog (`assets/catalog/catalog.db.gz`)
 * or a downloaded OTA catalog update into Android's local `databases/catalog.db`.
 * User favorites, custom stations, and history stay completely isolated in `user_data.db`.
 */
class BundledCatalogInstaller(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val installLock = Any()

    @Volatile
    var isInstalling: Boolean = false
        private set

    fun readBundledManifest(): CatalogManifest? = runCatching {
        context.assets.open(ASSET_MANIFEST_PATH).bufferedReader(Charsets.UTF_8).use { reader ->
            CatalogIntegrityVerifier.parseManifest(reader.readText())
        }
    }.getOrNull()

    fun installedCatalogVersion(): String =
        prefs.getString(KEY_INSTALLED_VERSION, null) ?: readBundledManifest()?.catalogVersion ?: com.dareworldradio.android.BuildConfig.VERSION_NAME

    fun installedDbSha256(): String =
        prefs.getString(KEY_INSTALLED_DB_SHA256, "") ?: ""

    fun installedJsonSha256(): String =
        prefs.getString(KEY_INSTALLED_JSON_SHA256, null)
            ?: readBundledManifest()?.takeIf { installedDbSha256().equals(it.dbSha256, ignoreCase = true) }?.jsonSha256
            ?: ""

    fun installedCuratedToken(): String =
        prefs.getString(KEY_CURATED_TOKEN, "") ?: ""

    fun cacheDir(): File = context.cacheDir

    fun markUnifiedJsonCatalogApplied(version: String, jsonSha256: String) {
        prefs.edit()
            .apply {
                if (version.isNotBlank()) putString(KEY_INSTALLED_VERSION, version)
                if (jsonSha256.isNotBlank()) putString(KEY_INSTALLED_JSON_SHA256, jsonSha256.lowercase())
            }
            .apply()
    }

    fun markCuratedCatalogApplied(version: String, token: String) {
        prefs.edit()
            .apply {
                if (version.isNotBlank()) putString(KEY_INSTALLED_VERSION, version)
                putString(KEY_CURATED_TOKEN, token)
            }
            .apply()
    }

    fun ensureBundledCatalogInstalled(dbHelper: CatalogDatabaseHelper): Boolean = synchronized(installLock) {
        val dbFile = context.getDatabasePath(CatalogDatabaseHelper.DATABASE_NAME)
        val manifest = readBundledManifest() ?: return false
        val installedSha = prefs.getString(KEY_INSTALLED_DB_SHA256, null)
        val installedVer = prefs.getString(KEY_INSTALLED_VERSION, null)

        if (dbFile.exists() && dbFile.length() > 1_000_000L) {
            if (installedSha == manifest.dbSha256) {
                return true
            }
            // Never overwrite a newer locally saved OTA catalog when starting offline or restarting
            if (!installedVer.isNullOrBlank() &&
                CatalogIntegrityVerifier.isVersionNewer(installedVer, manifest.catalogVersion)
            ) {
                return true
            }
        }

        isInstalling = true
        // Close any open SQLite handles before replacing the catalog file atomically
        dbHelper.close()
        dbFile.parentFile?.mkdirs()

        val tempDb = File(dbFile.parentFile, "${CatalogDatabaseHelper.DATABASE_NAME}.tmp")
        return try {
            runCatching {
                val gzDigest = MessageDigest.getInstance("SHA-256")
                val dbDigest = MessageDigest.getInstance("SHA-256")

                context.assets.open(ASSET_CATALOG_GZ_PATH).use { rawStream ->
                    DigestInputStream(rawStream, gzDigest).use { gzChecked ->
                        val buffer = ByteArray(32_768)
                        GZIPInputStream(gzChecked, 32_768).use { gunzip ->
                            tempDb.outputStream().buffered(32_768).use { out ->
                                var n = gunzip.read(buffer)
                                while (n != -1) {
                                    if (n > 0) {
                                        dbDigest.update(buffer, 0, n)
                                        out.write(buffer, 0, n)
                                    }
                                    n = gunzip.read(buffer)
                                }
                            }
                            // Drain any trailing bytes before GZIPInputStream closes the underlying stream
                            while (gzChecked.read(buffer) != -1) {
                                // Keep gzDigest covering 100% of raw gzip bytes
                            }
                        }
                    }
                }

                val actualGzSha = gzDigest.digest().joinToString("") { "%02x".format(it) }
                val actualDbSha = dbDigest.digest().joinToString("") { "%02x".format(it) }

                check(CatalogIntegrityVerifier.matchesSha256(actualGzSha, manifest.gzipSha256)) {
                    "Bundled catalog.db.gz SHA-256 mismatch"
                }
                check(CatalogIntegrityVerifier.matchesSha256(actualDbSha, manifest.dbSha256)) {
                    "Extracted catalog.db SHA-256 mismatch"
                }

                // Close again right before atomic swap in case any reader touched dbHelper during extraction
                dbHelper.close()
                // Clean any stale WAL/SHM sidecar files before atomic move
                File("${dbFile.absolutePath}-wal").delete()
                File("${dbFile.absolutePath}-shm").delete()
                if (dbFile.exists()) dbFile.delete()
                check(tempDb.renameTo(dbFile)) { "Failed to move verified catalog.db into place" }
                dbHelper.resetCachedFlags()

                prefs.edit()
                    .putString(KEY_INSTALLED_VERSION, manifest.catalogVersion)
                    .putString(KEY_INSTALLED_DB_SHA256, manifest.dbSha256)
                    .apply {
                        if (manifest.jsonSha256.isNotBlank()) {
                            putString(KEY_INSTALLED_JSON_SHA256, manifest.jsonSha256.lowercase())
                        }
                    }
                    .apply()
                true
            }.onFailure { err ->
                Log.e(TAG, "Failed to install bundled catalog", err)
                tempDb.delete()
            }.getOrDefault(false)
        } finally {
            isInstalling = false
        }
    }

    /**
     * Installs an over-the-air compressed catalog stream after verifying both
     * gzip and uncompressed SQLite SHA-256 checksums, checking SQLite integrity + station count,
     * creating a local `.bak` copy of the active catalog, and rolling back automatically on any error.
     */
    fun installFromVerifiedGzipStream(
        dbHelper: CatalogDatabaseHelper,
        gzipStream: InputStream,
        manifest: CatalogManifest,
    ): Result<CatalogManifest> = synchronized(installLock) {
        isInstalling = true
        try {
            runCatching {
                val dbFile = context.getDatabasePath(CatalogDatabaseHelper.DATABASE_NAME)
                dbFile.parentFile?.mkdirs()
                val tempDb = File(dbFile.parentFile, "${CatalogDatabaseHelper.DATABASE_NAME}.ota.tmp")
                val backupDb = File(dbFile.parentFile, "${CatalogDatabaseHelper.DATABASE_NAME}.bak")

                try {
                    val gzDigest = MessageDigest.getInstance("SHA-256")
                    val dbDigest = MessageDigest.getInstance("SHA-256")

                    DigestInputStream(gzipStream, gzDigest).use { gzChecked ->
                        val buffer = ByteArray(32_768)
                        GZIPInputStream(gzChecked, 32_768).use { gunzip ->
                            tempDb.outputStream().buffered(32_768).use { out ->
                                var n = gunzip.read(buffer)
                                while (n != -1) {
                                    if (n > 0) {
                                        dbDigest.update(buffer, 0, n)
                                        out.write(buffer, 0, n)
                                    }
                                    n = gunzip.read(buffer)
                                }
                            }
                            while (gzChecked.read(buffer) != -1) {
                                // Keep gzDigest covering 100% of raw gzip bytes
                            }
                        }
                    }

                    val actualGzSha = gzDigest.digest().joinToString("") { "%02x".format(it) }
                    val actualDbSha = dbDigest.digest().joinToString("") { "%02x".format(it) }

                    check(CatalogIntegrityVerifier.matchesSha256(actualGzSha, manifest.gzipSha256)) {
                        "Downloaded catalog.db.gz SHA-256 verification failed"
                    }
                    check(CatalogIntegrityVerifier.matchesSha256(actualDbSha, manifest.dbSha256)) {
                        "Extracted catalog.db SHA-256 verification failed"
                    }

                    // Pre-swap SQLite structural verification before touching the active catalog
                    verifyExtractedSqliteDatabase(tempDb)

                    dbHelper.close()
                    File("${dbFile.absolutePath}-wal").delete()
                    File("${dbFile.absolutePath}-shm").delete()

                    // O(1) atomic rename backup (zero extra disk space required on Android 11)
                    val hadPrevious = dbFile.exists() && dbFile.length() > 0L
                    if (hadPrevious) {
                        if (backupDb.exists()) backupDb.delete()
                        if (!dbFile.renameTo(backupDb)) {
                            dbFile.copyTo(backupDb, overwrite = true)
                            dbFile.delete()
                        }
                    }

                    try {
                        check(tempDb.renameTo(dbFile)) { "Failed to replace catalog.db" }
                        dbHelper.resetCachedFlags()
                        // Post-swap sanity open via helper
                        check(dbHelper.getStationCount() >= MIN_VALID_STATION_COUNT) {
                            "Post-swap catalog station count check failed"
                        }
                        if (backupDb.exists()) backupDb.delete()
                    } catch (swapError: Throwable) {
                        // Atomic rollback to previous working catalog
                        dbHelper.close()
                        File("${dbFile.absolutePath}-wal").delete()
                        File("${dbFile.absolutePath}-shm").delete()
                        if (hadPrevious && backupDb.exists()) {
                            if (dbFile.exists()) dbFile.delete()
                            if (!backupDb.renameTo(dbFile)) {
                                backupDb.copyTo(dbFile, overwrite = true)
                                backupDb.delete()
                            }
                            dbHelper.resetCachedFlags()
                        }
                        throw swapError
                    }

                    prefs.edit()
                        .putString(KEY_INSTALLED_VERSION, manifest.catalogVersion)
                        .putString(KEY_INSTALLED_DB_SHA256, manifest.dbSha256)
                        .apply {
                            if (manifest.jsonSha256.isNotBlank()) {
                                putString(KEY_INSTALLED_JSON_SHA256, manifest.jsonSha256.lowercase())
                            }
                        }
                        .apply()

                    manifest
                } finally {
                    if (tempDb.exists()) tempDb.delete()
                }
            }
        } finally {
            isInstalling = false
        }
    }

    private fun verifyExtractedSqliteDatabase(file: File) {
        check(file.exists() && file.length() > 4096L) {
            "Extracted catalog.db is empty or truncated"
        }
        val db = android.database.sqlite.SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
        )
        try {
            val checkOk = db.rawQuery("PRAGMA quick_check", null).use { c ->
                c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true)
            }
            check(checkOk) { "Extracted catalog.db failed SQLite integrity check" }
            val count = db.rawQuery("SELECT COUNT(*) FROM stations", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            check(count >= MIN_VALID_STATION_COUNT) {
                "Extracted catalog.db contains too few stations ($count)"
            }
        } finally {
            db.close()
        }
    }

    companion object {
        private const val TAG = "BundledCatalogInstaller"
        // Stored with .bin extension so Android's AAPT2/AssetManager never strips or auto-gunzips .gz assets
        const val ASSET_CATALOG_GZ_PATH = "catalog/catalog.db.bin"
        const val ASSET_MANIFEST_PATH = "catalog/catalog-manifest.json"
        private const val PREFS_NAME = "dare_catalog_installer"
        private const val KEY_INSTALLED_VERSION = "installed_catalog_version"
        private const val KEY_INSTALLED_DB_SHA256 = "installed_db_sha256"
        private const val KEY_INSTALLED_JSON_SHA256 = "installed_json_sha256"
        private const val KEY_CURATED_TOKEN = "installed_curated_token"
        private const val MIN_VALID_STATION_COUNT = 100
    }
}
