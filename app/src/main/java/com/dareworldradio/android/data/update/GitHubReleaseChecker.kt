package com.dareworldradio.android.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class ReleaseCheckOutcome(
    val latestStableRelease: AppReleaseInfo?,
    val isUpdateAvailable: Boolean,
)

/**
 * Checks GitHub Releases for stable versions of Dare World Radio Android:
 * https://github.com/daretadija-code/dare-world-radio-android
 *
 * Guarantees:
 * - Never offers draft or prerelease versions as stable updates.
 * - Compares installed versionName & versionCode strictly against latest stable release.
 * - Reads expected SHA-256 from `update-manifest.json`, `SHA256SUMS.txt`, or GitHub's asset digest.
 * - Fails gracefully when offline or when GitHub API is unreachable/rate-limited.
 */
class GitHubReleaseChecker(
    private val releasesApiUrl: String = OFFICIAL_RELEASES_API_URL,
    private val fallbackReleasesApiUrl: String? = FALLBACK_UNIFIED_RELEASES_API_URL,
    private val directManifestFallbackUrl: String? = DIRECT_MANIFEST_FALLBACK_URL,
    private val textFetcher: (String) -> String = ::defaultHttpGetText,
) {

    suspend fun checkForStableUpdate(
        installedVersionName: String,
        installedVersionCode: Int,
    ): Result<ReleaseCheckOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val parsedCandidates = fetchLatestCandidates()
            val latest = parsedCandidates.firstOrNull()
                ?: return@runCatching ReleaseCheckOutcome(
                    latestStableRelease = null,
                    isUpdateAvailable = false,
                )

            // Resolve SHA-256 and compatibility manifest when available
            val enriched = enrichReleaseMetadata(latest)
            val isNewer = isReleaseNewer(
                candidateVersionName = enriched.versionName,
                candidateVersionCode = enriched.versionCode,
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
            )

            ReleaseCheckOutcome(
                latestStableRelease = enriched,
                isUpdateAvailable = isNewer,
            )
        }
    }

    private fun fetchLatestCandidates(): List<ParsedGitHubRelease> {
        val merged = mutableListOf<ParsedGitHubRelease>()
        var anySourceSucceeded = false
        var lastError: Throwable? = null

        runCatching { parseReleasesJson(textFetcher(releasesApiUrl)) }
            .onSuccess {
                anySourceSucceeded = true
                merged.addAll(it)
            }
            .onFailure { lastError = it }

        val fallbackUrl = fallbackReleasesApiUrl?.takeIf { it.isNotBlank() && it != releasesApiUrl }
        if (fallbackUrl != null) {
            runCatching { parseReleasesJson(textFetcher(fallbackUrl)) }
                .onSuccess {
                    anySourceSucceeded = true
                    merged.addAll(it)
                }
                .onFailure { if (lastError == null) lastError = it }
        }

        if (merged.isEmpty()) {
            val manifestUrl = directManifestFallbackUrl?.takeIf { it.isNotBlank() }
            if (manifestUrl != null) {
                runCatching { textFetcher(manifestUrl) }
                    .onSuccess { raw ->
                        parseUpdateManifest(raw)?.let { m ->
                            if (m.versionName.isNotBlank() && m.apkName.isNotBlank()) {
                                anySourceSucceeded = true
                                val tag = "v${m.versionName}"
                                merged.add(
                                    ParsedGitHubRelease(
                                        tagName = tag,
                                        versionName = m.versionName,
                                        publishedAtUtc = "",
                                        changelog = "",
                                        apkName = m.apkName,
                                        apkDownloadUrl = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/download/$tag/${m.apkName}",
                                        apkSizeBytes = m.apkSizeBytes,
                                        assetDigestSha256 = m.apkSha256,
                                        sha256SumsDownloadUrl = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/download/$tag/SHA256SUMS.txt",
                                        manifestDownloadUrl = manifestUrl,
                                        isPrerelease = false,
                                        isDraft = false,
                                        htmlUrl = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/tag/$tag",
                                    )
                                )
                            }
                        }
                    }
                    .onFailure { if (lastError == null) lastError = it }
            }
        }

        if (merged.isEmpty() && !anySourceSucceeded) {
            throw (lastError ?: IOException("Unable to check for updates."))
        }

        return merged
            .distinctBy { it.versionName to it.apkDownloadUrl }
            .sortedWith { a, b -> compareSemanticVersions(b.versionName, a.versionName) }
    }

    private fun enrichReleaseMetadata(candidate: ParsedGitHubRelease): AppReleaseInfo {
        var sha256 = candidate.assetDigestSha256
        var versionCode = AppReleaseInfo.computeVersionCode(candidate.versionName)
        var minSdk = AppReleaseInfo.DEFAULT_MIN_SDK
        var appId = AppReleaseInfo.DEFAULT_APPLICATION_ID
        var supportedAbis = emptyList<String>()
        var apkSize = candidate.apkSizeBytes

        // 1. Prefer structured update-manifest.json if attached to the release
        if (!candidate.manifestDownloadUrl.isNullOrBlank()) {
            runCatching { textFetcher(candidate.manifestDownloadUrl) }
                .getOrNull()
                ?.let { parseUpdateManifest(it) }
                ?.let { manifest ->
                    if (manifest.apkSha256.isNotBlank()) sha256 = manifest.apkSha256
                    if (manifest.versionCode > 0) versionCode = manifest.versionCode
                    if (manifest.minSdk > 0) minSdk = manifest.minSdk
                    if (manifest.applicationId.isNotBlank()) appId = manifest.applicationId
                    if (manifest.supportedAbis.isNotEmpty()) supportedAbis = manifest.supportedAbis
                    if (manifest.apkSizeBytes > 0L) apkSize = manifest.apkSizeBytes
                }
        }

        // 2. Parse SHA256SUMS.txt if SHA-256 still needed (or to cross-check)
        if (sha256.isBlank() && !candidate.sha256SumsDownloadUrl.isNullOrBlank()) {
            runCatching { textFetcher(candidate.sha256SumsDownloadUrl) }
                .getOrNull()
                ?.let { sumsText ->
                    val parsedSha = parseSha256ForAsset(sumsText, candidate.apkName)
                    if (parsedSha.isNotBlank()) sha256 = parsedSha
                }
        }

        // 3. Fallback: extract SHA-256 from release body if formatted as "<64-hex>  <apkName>"
        if (sha256.isBlank() && candidate.changelog.isNotBlank()) {
            val fromBody = parseSha256ForAsset(candidate.changelog, candidate.apkName)
            if (fromBody.isNotBlank()) sha256 = fromBody
        }

        return AppReleaseInfo(
            tagName = candidate.tagName,
            versionName = candidate.versionName,
            versionCode = versionCode,
            publishedAtUtc = candidate.publishedAtUtc,
            changelog = candidate.changelog,
            apkName = candidate.apkName,
            apkDownloadUrl = candidate.apkDownloadUrl,
            apkSizeBytes = apkSize,
            expectedSha256 = sha256.lowercase(Locale.ROOT),
            minSdk = minSdk,
            expectedApplicationId = appId,
            supportedAbis = supportedAbis,
            isPrerelease = candidate.isPrerelease,
            isDraft = candidate.isDraft,
            htmlUrl = candidate.htmlUrl,
        )
    }

    internal data class ParsedGitHubRelease(
        val tagName: String,
        val versionName: String,
        val publishedAtUtc: String,
        val changelog: String,
        val apkName: String,
        val apkDownloadUrl: String,
        val apkSizeBytes: Long,
        val assetDigestSha256: String,
        val sha256SumsDownloadUrl: String?,
        val manifestDownloadUrl: String?,
        val isPrerelease: Boolean,
        val isDraft: Boolean,
        val htmlUrl: String,
    )

    data class UpdateManifestMetadata(
        val versionName: String,
        val versionCode: Int,
        val minSdk: Int,
        val applicationId: String,
        val apkName: String,
        val apkSizeBytes: Long,
        val apkSha256: String,
        val supportedAbis: List<String>,
    )

    companion object {
        const val REPOSITORY_OWNER = "daretadija-code"
        const val UNIFIED_REPOSITORY_NAME = "dare-world-radio"
        const val REPOSITORY_NAME = "dare-world-radio-android"
        const val ANDROID_LATEST_DOWNLOAD_URL =
            "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/latest"
        const val WINDOWS_LATEST_DOWNLOAD_URL =
            "https://github.com/$REPOSITORY_OWNER/$UNIFIED_REPOSITORY_NAME/releases/latest"
        const val OFFICIAL_RELEASES_API_URL =
            "https://api.github.com/repos/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases?per_page=15"
        const val FALLBACK_UNIFIED_RELEASES_API_URL =
            "https://api.github.com/repos/$REPOSITORY_OWNER/$UNIFIED_REPOSITORY_NAME/releases?per_page=15"
        const val FALLBACK_ANDROID_RELEASES_API_URL = OFFICIAL_RELEASES_API_URL
        const val DIRECT_MANIFEST_FALLBACK_URL =
            "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/latest/download/update-manifest.json"
        private const val USER_AGENT = "DareWorldRadioAndroid/3.5.0"
        private val sha256HexRegex = Regex("^[0-9a-fA-F]{64}$")
        private val prereleaseTagSuffixRegex = Regex("-(alpha|beta|rc|dev|preview|snapshot)", RegexOption.IGNORE_CASE)
        private val nonAndroidExtensions = listOf(".exe", ".zip", ".msi", ".msix", ".dmg", ".deb", ".rpm", ".tar.gz")

        fun isAndroidApkAsset(assetName: String): Boolean {
            val lower = assetName.trim().lowercase(Locale.ROOT)
            if (nonAndroidExtensions.any { lower.endsWith(it) }) return false
            return lower.endsWith(".apk")
        }

        /**
         * Parses GitHub Releases JSON array, filtering out drafts, prereleases,
         * prerelease-tagged versions (e.g. `v2.7.0-beta.1`), and releases without a valid APK asset.
         * Sorted descending by semantic version so the highest stable release is first.
         */
        internal fun parseReleasesJson(json: String): List<ParsedGitHubRelease> {
            val array = JSONArray(json)
            val stableReleases = mutableListOf<ParsedGitHubRelease>()

            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val isDraft = obj.optBoolean("draft", false)
                val isPrerelease = obj.optBoolean("prerelease", false)
                if (isDraft || isPrerelease) continue

                val tagName = obj.optString("tag_name", "").trim()
                if (tagName.isEmpty() || prereleaseTagSuffixRegex.containsMatchIn(tagName)) continue

                val versionName = normalizeVersionName(tagName)
                if (versionName.isEmpty()) continue

                val assets = obj.optJSONArray("assets") ?: continue
                var apkName = ""
                var apkUrl = ""
                var apkSize = 0L
                var apkDigest = ""
                var shaSumsUrl: String? = null
                var manifestUrl: String? = null

                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val name = asset.optString("name", "").trim()
                    val downloadUrl = asset.optString("browser_download_url", "").trim()
                    if (name.isEmpty() || downloadUrl.isEmpty()) continue

                    when {
                        isAndroidApkAsset(name) && apkUrl.isEmpty() -> {
                            apkName = name
                            apkUrl = downloadUrl
                            apkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                            val rawDigest = asset.optString("digest", "").trim()
                            if (rawDigest.startsWith("sha256:", ignoreCase = true)) {
                                val candidateHex = rawDigest.substringAfter(':').trim()
                                if (sha256HexRegex.matches(candidateHex)) {
                                    apkDigest = candidateHex.lowercase(Locale.ROOT)
                                }
                            }
                        }
                        name.equals("SHA256SUMS.txt", ignoreCase = true) -> {
                            shaSumsUrl = downloadUrl
                        }
                        name.equals("update-manifest.json", ignoreCase = true) -> {
                            manifestUrl = downloadUrl
                        }
                    }
                }

                if (apkUrl.isEmpty()) continue

                stableReleases.add(
                    ParsedGitHubRelease(
                        tagName = tagName,
                        versionName = versionName,
                        publishedAtUtc = obj.optString("published_at", "").trim(),
                        changelog = obj.optString("body", "").trim(),
                        apkName = apkName,
                        apkDownloadUrl = apkUrl,
                        apkSizeBytes = apkSize,
                        assetDigestSha256 = apkDigest,
                        sha256SumsDownloadUrl = shaSumsUrl,
                        manifestDownloadUrl = manifestUrl,
                        isPrerelease = false,
                        isDraft = false,
                        htmlUrl = obj.optString("html_url", "").trim(),
                    )
                )
            }

            return stableReleases.sortedWith { a, b ->
                compareSemanticVersions(b.versionName, a.versionName)
            }
        }

        fun parseSha256ForAsset(text: String, assetFileName: String): String {
            if (text.isBlank()) return ""
            val targetName = assetFileName.trim()
            var firstApkHash = ""
            for (rawLine in text.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                val parts = line.split(Regex("\\s+"))
                if (parts.size < 2) continue
                val hash = parts[0].trim()
                val file = parts[1].trim().removePrefix("*")
                if (!sha256HexRegex.matches(hash)) continue

                if (targetName.isNotEmpty() && file.equals(targetName, ignoreCase = true)) {
                    return hash.lowercase(Locale.ROOT)
                }
                if (firstApkHash.isEmpty() && file.endsWith(".apk", ignoreCase = true)) {
                    firstApkHash = hash.lowercase(Locale.ROOT)
                }
            }
            return if (targetName.isEmpty()) firstApkHash else ""
        }

        fun parseUpdateManifest(json: String): UpdateManifestMetadata? = runCatching {
            val obj = JSONObject(json)
            val versionName = normalizeVersionName(
                obj.optString("version_name", obj.optString("versionName", ""))
            )
            val sha = obj.optString("apk_sha256", obj.optString("apkSha256", "")).trim()
            val validSha = if (sha256HexRegex.matches(sha)) sha.lowercase(Locale.ROOT) else ""
            val abisArr = obj.optJSONArray("supported_abis") ?: obj.optJSONArray("supportedAbis")
            val abis = mutableListOf<String>()
            if (abisArr != null) {
                for (i in 0 until abisArr.length()) {
                    val abi = abisArr.optString(i, "").trim()
                    if (abi.isNotEmpty()) abis.add(abi)
                }
            }
            UpdateManifestMetadata(
                versionName = versionName,
                versionCode = obj.optInt("version_code", obj.optInt("versionCode", 0)),
                minSdk = obj.optInt("min_sdk", obj.optInt("minSdk", AppReleaseInfo.DEFAULT_MIN_SDK)),
                applicationId = obj.optString("application_id", obj.optString("applicationId", "")).trim(),
                apkName = obj.optString("apk_name", obj.optString("apkName", "")).trim(),
                apkSizeBytes = obj.optLong("apk_size_bytes", obj.optLong("apkSizeBytes", 0L)),
                apkSha256 = validSha,
                supportedAbis = abis,
            )
        }.getOrNull()

        fun normalizeVersionName(raw: String): String {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
            return if (cleaned.matches(Regex("^\\d+(\\.\\d+){1,3}$"))) cleaned else ""
        }

        fun compareSemanticVersions(a: String, b: String): Int {
            val aParts = normalizeVersionName(a).split('.').mapNotNull { it.toIntOrNull() }
            val bParts = normalizeVersionName(b).split('.').mapNotNull { it.toIntOrNull() }
            val maxLen = maxOf(aParts.size, bParts.size)
            for (i in 0 until maxLen) {
                val av = aParts.getOrElse(i) { 0 }
                val bv = bParts.getOrElse(i) { 0 }
                if (av != bv) return av.compareTo(bv)
            }
            return 0
        }

        fun isReleaseNewer(
            candidateVersionName: String,
            candidateVersionCode: Int,
            installedVersionName: String,
            installedVersionCode: Int,
        ): Boolean {
            val semverCmp = compareSemanticVersions(candidateVersionName, installedVersionName)
            if (semverCmp != 0) return semverCmp > 0
            return candidateVersionCode > installedVersionCode
        }

        private fun defaultHttpGetText(urlString: String): String {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json, text/plain, application/json")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            return try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IOException("HTTP $code")
                }
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
    }
}
