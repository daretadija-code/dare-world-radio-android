package com.dareworldradio.android.data.catalog

import com.dareworldradio.android.domain.model.CatalogManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads and verifies standalone catalog updates (`catalog-manifest.json` + `catalog.db.gz`)
 * from official GitHub Releases without requiring a full APK reinstall.
 */
class RemoteCatalogUpdater(
    private val installer: BundledCatalogInstaller,
    private val manifestUrl: String = OFFICIAL_MANIFEST_URL,
    private val defaultCatalogGzUrl: String = OFFICIAL_CATALOG_GZ_URL,
) {

    suspend fun updateCatalogFromGitHub(dbHelper: CatalogDatabaseHelper): Result<CatalogManifest> =
        withContext(Dispatchers.IO) {
            runCatching {
                val manifestJson = downloadText(manifestUrl)
                val manifest = CatalogIntegrityVerifier.parseManifest(manifestJson)
                val downloadUrl = manifest.downloadUrl.ifBlank { defaultCatalogGzUrl }

                val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 60_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    val code = conn.responseCode
                    check(code in 200..299) { "HTTP $code downloading catalog" }
                    conn.inputStream.use { stream ->
                        installer.installFromVerifiedGzipStream(dbHelper, stream, manifest).getOrThrow()
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

    private fun downloadText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            check(code in 200..299) { "HTTP $code checking catalog manifest" }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val OFFICIAL_MANIFEST_URL =
            "https://github.com/daretadija-code/dare-world-radio-android/releases/latest/download/catalog-manifest.json"
        const val OFFICIAL_CATALOG_GZ_URL =
            "https://github.com/daretadija-code/dare-world-radio-android/releases/latest/download/catalog.db.gz"
        private const val USER_AGENT = "DareWorldRadioAndroid/2.6.1"
    }
}
