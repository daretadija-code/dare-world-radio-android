// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import com.dareworldradio.android.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads verified APK updates from GitHub Releases into a secure app-private cache directory
 * with progress reporting, cooperative cancellation, automatic retries, and HTTP Range resume support.
 */
class ApkUpdateDownloader(
    private val updatesDir: File,
    private val internetReachabilityChecker: (() -> Boolean)? = null,
) {

    fun targetApkFile(release: AppReleaseInfo): File {
        updatesDir.mkdirs()
        val safeName = release.apkName
            .ifBlank { "Dare-World-Radio-${release.versionName}-Android.apk" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(updatesDir, safeName)
    }

    fun partialApkFile(release: AppReleaseInfo): File =
        File(updatesDir, "${targetApkFile(release).name}.part")

    fun hasResumablePartial(release: AppReleaseInfo): Boolean {
        val part = partialApkFile(release)
        return part.exists() && part.length() > 0L
    }

    fun cleanupOldFiles(keepFileName: String? = null) {
        if (!updatesDir.exists()) return
        updatesDir.listFiles()?.forEach { file ->
            if (keepFileName == null ||
                (file.name != keepFileName && file.name != "$keepFileName.part")
            ) {
                file.delete()
            }
        }
    }

    suspend fun downloadApk(
        release: AppReleaseInfo,
        onProgress: (DownloadProgress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val targetFile = targetApkFile(release)
        val partFile = partialApkFile(release)
        cleanupOldFiles(keepFileName = targetFile.name)

        // Reuse already downloaded complete file if size matches (still verified by ApkSecurityVerifier!)
        if (targetFile.exists() && targetFile.length() > 0L &&
            (release.apkSizeBytes <= 0L || targetFile.length() == release.apkSizeBytes)
        ) {
            onProgress(
                DownloadProgress(
                    downloadedBytes = targetFile.length(),
                    totalBytes = targetFile.length(),
                    resumedFromBytes = targetFile.length(),
                )
            )
            return@withContext Result.success(targetFile)
        }

        val maxAttempts = 3
        var lastError: Throwable? = null

        for (attempt in 1..maxAttempts) {
            currentCoroutineContext().ensureActive()
            var conn: HttpURLConnection? = null
            try {
                val existingBytes = if (partFile.exists() && partFile.length() > 0L) partFile.length() else 0L
                conn = openFollowingRedirects(release.apkDownloadUrl, resumeFromBytes = existingBytes)
                val responseCode = conn.responseCode

                val appendMode: Boolean
                val startBytes: Long
                val totalBytes: Long

                when {
                    responseCode == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L -> {
                        appendMode = true
                        startBytes = existingBytes
                        val remaining = conn.contentLengthLong
                        totalBytes = when {
                            remaining > 0L -> existingBytes + remaining
                            release.apkSizeBytes > 0L -> release.apkSizeBytes
                            else -> 0L
                        }
                    }
                    responseCode == 416 && existingBytes > 0L -> {
                        // Range not satisfiable -> restart cleanly from byte 0
                        conn.disconnect()
                        partFile.delete()
                        conn = openFollowingRedirects(release.apkDownloadUrl, resumeFromBytes = 0L)
                        val retryCode = conn.responseCode
                        if (retryCode !in 200..299) {
                            throw IOException("HTTP $retryCode downloading APK")
                        }
                        appendMode = false
                        startBytes = 0L
                        totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                    }
                    responseCode in 200..299 -> {
                        appendMode = false
                        startBytes = 0L
                        totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                    }
                    else -> throw IOException("HTTP $responseCode downloading APK")
                }

                onProgress(
                    DownloadProgress(
                        downloadedBytes = startBytes,
                        totalBytes = totalBytes,
                        resumedFromBytes = startBytes,
                    )
                )

                var downloaded = startBytes
                var lastReportedBytes = startBytes
                val buffer = ByteArray(32_768)

                conn.inputStream.use { input ->
                    FileOutputStream(partFile, appendMode).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (read > 0) {
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (downloaded - lastReportedBytes >= 65_536L ||
                                    (totalBytes > 0L && downloaded >= totalBytes)
                                ) {
                                    lastReportedBytes = downloaded
                                    onProgress(
                                        DownloadProgress(
                                            downloadedBytes = downloaded,
                                            totalBytes = maxOf(totalBytes, downloaded),
                                            resumedFromBytes = startBytes,
                                        )
                                    )
                                }
                            }
                        }
                        output.flush()
                    }
                }

                currentCoroutineContext().ensureActive()
                if (partFile.length() <= 0L) {
                    partFile.delete()
                    throw IOException("Downloaded APK file is empty")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    throw IOException("Could not finalize downloaded APK file")
                }

                onProgress(
                    DownloadProgress(
                        downloadedBytes = targetFile.length(),
                        totalBytes = targetFile.length(),
                        resumedFromBytes = startBytes,
                    )
                )
                return@withContext Result.success(targetFile)
            } catch (ce: CancellationException) {
                // Preserve .part file on cancellation so the user can resume download later
                conn?.disconnect()
                throw ce
            } catch (err: Throwable) {
                lastError = err
                val classified = GitHubReleaseChecker.classifyFailure(err, internetReachabilityChecker)
                if (classified.kind == UpdateErrorKind.NO_INTERNET ||
                    classified.kind == UpdateErrorKind.TLS_ERROR ||
                    classified.kind == UpdateErrorKind.GITHUB_RATE_LIMITED
                ) {
                    return@withContext Result.failure(classified)
                }
                if (attempt < maxAttempts) {
                    delay(800L * attempt)
                }
            } finally {
                conn?.disconnect()
            }
        }

        Result.failure(GitHubReleaseChecker.classifyFailure(lastError, internetReachabilityChecker))
    }

    private fun openFollowingRedirects(
        initialUrl: String,
        resumeFromBytes: Long,
        maxRedirects: Int = 8,
    ): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0 until maxRedirects) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream")
                if (resumeFromBytes > 0L) {
                    setRequestProperty("Range", "bytes=$resumeFromBytes-")
                }
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect without Location header (HTTP $code)")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects while downloading APK")
    }

    companion object {
        private val USER_AGENT: String
            get() = "DareWorldRadioAndroid/${BuildConfig.VERSION_NAME}"
    }
}
