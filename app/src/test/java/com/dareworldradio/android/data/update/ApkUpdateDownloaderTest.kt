package com.dareworldradio.android.data.update

import com.dareworldradio.android.data.catalog.CatalogIntegrityVerifier
import com.sun.net.httpserver.HttpServer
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
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files

class ApkUpdateDownloaderTest {

    private lateinit var tempDir: File
    private lateinit var server: HttpServer
    private lateinit var payload: ByteArray
    private lateinit var payloadSha: String

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("dwr-apk-dl-test").toFile()
        payload = ByteArray(256 * 1024) { idx -> (idx % 251).toByte() }
        payloadSha = CatalogIntegrityVerifier.sha256Hex(payload)

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/app.apk") { exchange ->
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                val start = rangeHeader.removePrefix("bytes=").substringBefore('-').toIntOrNull() ?: 0
                val slice = payload.copyOfRange(start.coerceIn(0, payload.size), payload.size)
                exchange.responseHeaders.add("Content-Type", "application/vnd.android.package-archive")
                exchange.sendResponseHeaders(206, slice.size.toLong())
                exchange.responseBody.use { it.write(slice) }
            } else {
                exchange.responseHeaders.add("Content-Type", "application/vnd.android.package-archive")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
        }
        server.createContext("/slow.apk") { exchange ->
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { out ->
                var offset = 0
                val chunk = 16 * 1024
                while (offset < payload.size) {
                    val len = minOf(chunk, payload.size - offset)
                    out.write(payload, offset, len)
                    out.flush()
                    offset += len
                    try {
                        Thread.sleep(25)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
        server.createContext("/error.apk") { exchange ->
            exchange.sendResponseHeaders(503, -1)
            exchange.close()
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
        tempDir.deleteRecursively()
    }

    private fun releaseFor(path: String): AppReleaseInfo = AppReleaseInfo(
        tagName = "v2.6.6",
        versionName = "2.6.6",
        versionCode = 20606,
        publishedAtUtc = "2026-12-08T12:00:00Z",
        changelog = "Test",
        apkName = "Dare-World-Radio-2.6.6-Android.apk",
        apkDownloadUrl = "http://127.0.0.1:${server.address.port}$path",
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
