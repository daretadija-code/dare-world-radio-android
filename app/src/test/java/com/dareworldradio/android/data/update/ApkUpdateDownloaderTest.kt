// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import com.dareworldradio.android.data.catalog.CatalogIntegrityVerifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.Executors

class ApkUpdateDownloaderTest {

    private lateinit var tempDir: File
    private lateinit var serverSocket: ServerSocket
    private val executor = Executors.newCachedThreadPool()
    private lateinit var payload: ByteArray
    private lateinit var payloadSha: String
    @Volatile
    private var running = true

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("dwr-apk-dl-test").toFile()
        payload = ByteArray(256 * 1024) { idx -> (idx % 251).toByte() }
        payloadSha = CatalogIntegrityVerifier.sha256Hex(payload)

        serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        running = true
        executor.execute {
            while (running && !serverSocket.isClosed) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                executor.execute { handleClient(client) }
            }
        }
    }

    @After
    fun tearDown() {
        running = false
        runCatching { serverSocket.close() }
        executor.shutdownNow()
        tempDir.deleteRecursively()
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.ISO_8859_1))
            val requestLine = reader.readLine() ?: return
            val path = requestLine.split(' ').getOrNull(1).orEmpty()
            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(':').trim()
                }
            }

            val out = client.getOutputStream()
            when (path) {
                "/app.apk" -> {
                    if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                        val start = rangeHeader.removePrefix("bytes=").substringBefore('-').toIntOrNull() ?: 0
                        val clamped = start.coerceIn(0, payload.size)
                        val len = payload.size - clamped
                        val headers = buildString {
                            append("HTTP/1.1 206 Partial Content\r\n")
                            append("Content-Type: application/vnd.android.package-archive\r\n")
                            append("Content-Range: bytes $clamped-${payload.size - 1}/${payload.size}\r\n")
                            append("Content-Length: $len\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.ISO_8859_1))
                        out.write(payload, clamped, len)
                        out.flush()
                    } else {
                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: application/vnd.android.package-archive\r\n")
                            append("Content-Length: ${payload.size}\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.ISO_8859_1))
                        out.write(payload)
                        out.flush()
                    }
                }

                "/slow.apk" -> {
                    val headers = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: application/vnd.android.package-archive\r\n")
                        append("Content-Length: ${payload.size}\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.ISO_8859_1))
                    out.flush()
                    var offset = 0
                    val chunk = 16 * 1024
                    while (offset < payload.size && running) {
                        val len = minOf(chunk, payload.size - offset)
                        runCatching {
                            out.write(payload, offset, len)
                            out.flush()
                        }.onFailure { return }
                        offset += len
                        try {
                            Thread.sleep(25)
                        } catch (_: InterruptedException) {
                            return
                        }
                    }
                }

                else -> {
                    val headers = "HTTP/1.1 503 Service Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    out.write(headers.toByteArray(Charsets.ISO_8859_1))
                    out.flush()
                }
            }
        }
    }

    private fun releaseFor(path: String): AppReleaseInfo = AppReleaseInfo(
        tagName = "v2.6.6",
        versionName = "2.6.6",
        versionCode = 20606,
        publishedAtUtc = "2026-12-08T12:00:00Z",
        changelog = "Test",
        apkName = "Dare-World-Radio-2.6.6-Android.apk",
        apkDownloadUrl = "http://127.0.0.1:${serverSocket.localPort}$path",
        apkSizeBytes = payload.size.toLong(),
        expectedSha256 = payloadSha,
    )

    @Test
    fun downloadsFullApkWithProgressAndExactSha256() = runBlocking {
        val downloader = ApkUpdateDownloader(tempDir)
        val percentages = mutableListOf<Int>()

        val result = downloader.downloadApk(releaseFor("/app.apk")) { progress ->
            percentages.add(progress.percent)
        }

        assertTrue(result.isSuccess)
        val file = result.getOrThrow()
        assertEquals(payload.size.toLong(), file.length())
        assertEquals(payloadSha, CatalogIntegrityVerifier.sha256Hex(file))
        assertEquals(100, percentages.last())
    }

    @Test
    fun resumesDownloadFromExistingPartialFileUsingHttpRange() = runBlocking {
        val downloader = ApkUpdateDownloader(tempDir)
        val release = releaseFor("/app.apk")

        // Pre-write first 64 KB as a simulated previously cancelled download
        val partialFile = downloader.partialApkFile(release)
        partialFile.parentFile?.mkdirs()
        partialFile.writeBytes(payload.copyOfRange(0, 65_536))
        assertTrue(downloader.hasResumablePartial(release))

        var resumedFrom = 0L
        val result = downloader.downloadApk(release) { progress ->
            resumedFrom = progress.resumedFromBytes
        }

        assertTrue(result.isSuccess)
        val file = result.getOrThrow()
        assertEquals(65_536L, resumedFrom)
        assertEquals(payload.size.toLong(), file.length())
        assertEquals(payloadSha, CatalogIntegrityVerifier.sha256Hex(file))
    }

    @Test
    fun cancellationPreservesPartialFileForResumeAndHttpErrorFailsCleanly() = runBlocking {
        val downloader = ApkUpdateDownloader(tempDir)
        val slowRelease = releaseFor("/slow.apk")

        val job = async {
            try {
                downloader.downloadApk(slowRelease) {}
            } catch (_: CancellationException) {
                // Expected on cancellation
            }
        }
        delay(150)
        job.cancelAndJoin()
        assertTrue(downloader.hasResumablePartial(slowRelease))

        val errorDownloader = ApkUpdateDownloader(File(tempDir, "err"))
        val errorResult = errorDownloader.downloadApk(releaseFor("/error.apk")) {}
        assertTrue(errorResult.isFailure)
    }
}
