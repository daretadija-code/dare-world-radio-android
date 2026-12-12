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

    fun installedCuratedToken(): String =
        prefs.getString(KEY_CURATED_TOKEN, "") ?: ""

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
     * gzip and uncompressed SQLite SHA-256 checksums.
     */
    fun installFromVerifiedGzipStream(
        dbHelper: CatalogDatabaseHelper,
        gzipStream: InputStream,
        manifest: CatalogManifest,
    ): Result<CatalogManifest> = runCatching {
        val dbFile = context.getDatabasePath(CatalogDatabaseHelper.DATABASE_NAME)
        dbFile.parentFile?.mkdirs()
        val tempDb = File(dbFile.parentFile, "${CatalogDatabaseHelper.DATABASE_NAME}.ota.tmp")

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

            dbHelper.close()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
            if (dbFile.exists()) dbFile.delete()
            check(tempDb.renameTo(dbFile)) { "Failed to replace catalog.db" }

            prefs.edit()
                .putString(KEY_INSTALLED_VERSION, manifest.catalogVersion)
                .putString(KEY_INSTALLED_DB_SHA256, manifest.dbSha256)
                .apply()

            manifest
        } finally {
            if (tempDb.exists()) tempDb.delete()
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
        private const val KEY_CURATED_TOKEN = "installed_curated_token"
    }
}
