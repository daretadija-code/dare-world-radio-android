// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.dareworldradio.android.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

data class ReleaseCheckOutcome(
    val latestStableRelease: AppReleaseInfo?,
    val isUpdateAvailable: Boolean,
)

/**
 * Checks GitHub Releases for stable versions of Dare World Radio Android:
 * https://github.com/daretadija-code/dare-world-radio-android
 *
 * Guarantees:
 * - Primary check uses the rate-limit-free direct `update-manifest.json` release asset so users on
 *   mobile networks / CGNAT are never blocked by GitHub REST API's 60 req/hr IP quota.
 * - Cross-checks GitHub Releases API (Android repo + unified repo) and `/releases/latest` redirect
 *   with manual cross-host redirect handling and automatic transient retries.
 * - Never offers draft or prerelease versions as stable updates.
 * - Separates true offline state from GitHub unavailability, rate-limiting (HTTP 403/429), timeout,
 *   TLS/SSL errors, and invalid manifests so users never get a false "no internet connection" message.
 * - Never falsely reports "up to date" when primary Android release sources fail.
 */
class GitHubReleaseChecker(
    private val releasesApiUrl: String = OFFICIAL_RELEASES_API_URL,
    private val fallbackReleasesApiUrl: String? = FALLBACK_UNIFIED_RELEASES_API_URL,
    private val directManifestFallbackUrl: String? = DIRECT_MANIFEST_FALLBACK_URL,
    private val latestRedirectResolver: ((String) -> String?)? = ::defaultResolveRedirectLocation,
    private val internetReachabilityChecker: (() -> Boolean)? = null,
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

            // Resolve SHA-256 and compatibility manifest when not already hydrated from direct manifest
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
        var primaryAndroidSourceSucceeded = false
        var lastError: Throwable? = null

        // 1. Primary rate-limit-free source: direct update-manifest.json from Android repo latest release
        val manifestUrl = directManifestFallbackUrl?.takeIf { it.isNotBlank() }
        if (manifestUrl != null) {
            runCatching { textFetcher(manifestUrl) }
                .onSuccess { raw ->
                    parseUpdateManifest(raw)?.let { m ->
                        if (m.versionName.isNotBlank() && m.apkName.isNotBlank() && !m.isPrerelease) {
                            primaryAndroidSourceSucceeded = true
                            val tag = "v${m.versionName}"
                            merged.add(
                                ParsedGitHubRelease(
                                    tagName = tag,
                                    versionName = m.versionName,
                                    publishedAtUtc = m.publishedAtUtc,
                                    changelog = m.changelog,
                                    apkName = m.apkName,
                                    apkDownloadUrl = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/download/$tag/${m.apkName}",
                                    apkSizeBytes = m.apkSizeBytes,
                                    assetDigestSha256 = m.apkSha256,
                                    sha256SumsDownloadUrl = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/download/$tag/SHA256SUMS.txt",
                                    manifestDownloadUrl = null, // Already hydrated from direct manifest
                                    isPrerelease = false,
                                    isDraft = false,
                                    htmlUrl = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/tag/$tag",
                                    preloadedManifest = m,
                                )
                            )
                        }
                    }
                }
                .onFailure { lastError = it }
        }

        // 2. Official Android repo GitHub Releases API (gives full changelog + verifies latest tag)
        runCatching { parseReleasesJson(textFetcher(releasesApiUrl)) }
            .onSuccess { releases ->
                primaryAndroidSourceSucceeded = true
                merged.addAll(releases)
            }
            .onFailure { if (lastError == null) lastError = it }

        // 3. Cross-check fallback unified repo API (only counts when it contains real Android APK releases)
        val fallbackUrl = fallbackReleasesApiUrl?.takeIf { it.isNotBlank() && it != releasesApiUrl }
        if (fallbackUrl != null) {
            runCatching { parseReleasesJson(textFetcher(fallbackUrl)) }
                .onSuccess { releases ->
                    // Only count unified repo as authoritative if it actually contained Android APK releases;
                    // a Windows-only JSON response must NEVER mask a failed Android repo API check!
                    if (releases.isNotEmpty()) {
                        merged.addAll(releases)
                    }
                }
                .onFailure { if (lastError == null) lastError = it }
        }

        // 4. Secondary rate-limit-free fallback: follow /releases/latest 302 redirect -> /releases/tag/vX.Y.Z
        val redirectResolver = latestRedirectResolver
        if (merged.isEmpty() && !primaryAndroidSourceSucceeded && redirectResolver != null) {
            runCatching {
                val redirected = redirectResolver.invoke(ANDROID_LATEST_DOWNLOAD_URL)
                val tag = redirected?.substringAfter("/releases/tag/", "")?.substringBefore('?')?.trim().orEmpty()
                val version = normalizeVersionName(tag)
                if (tag.isNotBlank() && version.isNotBlank() && !prereleaseTagSuffixRegex.containsMatchIn(tag)) {
                    val apkName = "Dare-World-Radio-$version-Android.apk"
                    val baseDownload = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/download/$tag"
                    primaryAndroidSourceSucceeded = true
                    merged.add(
                        ParsedGitHubRelease(
                            tagName = tag,
                            versionName = version,
                            publishedAtUtc = "",
                            changelog = "",
                            apkName = apkName,
                            apkDownloadUrl = "$baseDownload/$apkName",
                            apkSizeBytes = 0L,
                            assetDigestSha256 = "",
                            sha256SumsDownloadUrl = "$baseDownload/SHA256SUMS.txt",
                            manifestDownloadUrl = "$baseDownload/update-manifest.json",
                            isPrerelease = false,
                            isDraft = false,
                            htmlUrl = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/tag/$tag",
                        )
                    )
                }
            }.onFailure { if (lastError == null) lastError = it }
        }

        if (merged.isEmpty() && !primaryAndroidSourceSucceeded) {
            throw classifyFailure(lastError, internetReachabilityChecker)
        }

        // Merge duplicate entries for the same version (e.g. direct manifest + GitHub API), keeping richest metadata
        val deduped = merged
            .groupBy { it.versionName }
            .values
            .map { group ->
                if (group.size == 1) {
                    group.first()
                } else {
                    val withChangelog = group.firstOrNull { it.changelog.isNotBlank() } ?: group.first()
                    val withManifest = group.firstOrNull { it.preloadedManifest != null }
                    val withSha = group.firstOrNull { it.assetDigestSha256.isNotBlank() }
                    withChangelog.copy(
                        publishedAtUtc = withChangelog.publishedAtUtc.ifBlank { withManifest?.publishedAtUtc.orEmpty() },
                        apkSizeBytes = withChangelog.apkSizeBytes.takeIf { it > 0L } ?: (withManifest?.apkSizeBytes ?: 0L),
                        assetDigestSha256 = withChangelog.assetDigestSha256.ifBlank { withSha?.assetDigestSha256.orEmpty() },
                        preloadedManifest = withChangelog.preloadedManifest ?: withManifest?.preloadedManifest,
                    )
                }
            }

        return deduped.sortedWith { a, b ->
            val semver = compareSemanticVersions(b.versionName, a.versionName)
            if (semver != 0) semver
            else {
                val bCode = b.preloadedManifest?.versionCode ?: AppReleaseInfo.computeVersionCode(b.versionName)
                val aCode = a.preloadedManifest?.versionCode ?: AppReleaseInfo.computeVersionCode(a.versionName)
                bCode.compareTo(aCode)
            }
        }
    }

    private fun enrichReleaseMetadata(candidate: ParsedGitHubRelease): AppReleaseInfo {
        var sha256 = candidate.assetDigestSha256
        var versionCode = AppReleaseInfo.computeVersionCode(candidate.versionName)
        var minSdk = AppReleaseInfo.DEFAULT_MIN_SDK
        var appId = AppReleaseInfo.DEFAULT_APPLICATION_ID
        var supportedAbis = emptyList<String>()
        var apkSize = candidate.apkSizeBytes
        var publishedAt = candidate.publishedAtUtc
        var changelog = candidate.changelog

        fun applyManifest(manifest: UpdateManifestMetadata) {
            if (manifest.apkSha256.isNotBlank()) sha256 = manifest.apkSha256
            if (manifest.versionCode > 0) versionCode = manifest.versionCode
            if (manifest.minSdk > 0) minSdk = manifest.minSdk
            if (manifest.applicationId.isNotBlank()) appId = manifest.applicationId
            if (manifest.supportedAbis.isNotEmpty()) supportedAbis = manifest.supportedAbis
            if (manifest.apkSizeBytes > 0L) apkSize = manifest.apkSizeBytes
            if (publishedAt.isBlank() && manifest.publishedAtUtc.isNotBlank()) publishedAt = manifest.publishedAtUtc
            if (changelog.isBlank() && manifest.changelog.isNotBlank()) changelog = manifest.changelog
        }

        // 0. Apply preloaded manifest if already fetched from direct manifest endpoint
        candidate.preloadedManifest?.let(::applyManifest)

        // 1. Otherwise prefer structured update-manifest.json if attached to the release
        if (candidate.preloadedManifest == null && !candidate.manifestDownloadUrl.isNullOrBlank()) {
            runCatching { textFetcher(candidate.manifestDownloadUrl) }
                .getOrNull()
                ?.let { parseUpdateManifest(it) }
                ?.let(::applyManifest)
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
            publishedAtUtc = publishedAt,
            changelog = changelog,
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
        val preloadedManifest: UpdateManifestMetadata? = null,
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
        val publishedAtUtc: String = "",
        val isPrerelease: Boolean = false,
        val changelog: String = "",
    )

    companion object {
        const val REPOSITORY_OWNER = "daretadija-code"
        const val UNIFIED_REPOSITORY_NAME = "dare-world-radio"
        const val REPOSITORY_NAME = "dare-world-radio-android"
        const val LINUX_REPOSITORY_NAME = "dare-world-radio-linux"
        const val ANDROID_LATEST_DOWNLOAD_URL =
            "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/latest"
        const val WINDOWS_LATEST_DOWNLOAD_URL =
            "https://github.com/$REPOSITORY_OWNER/$UNIFIED_REPOSITORY_NAME/releases/latest"
        const val LINUX_LATEST_DOWNLOAD_URL =
            "https://github.com/$REPOSITORY_OWNER/$LINUX_REPOSITORY_NAME/releases/latest"
        const val OFFICIAL_RELEASES_API_URL =
            "https://api.github.com/repos/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases?per_page=15"
        const val FALLBACK_UNIFIED_RELEASES_API_URL =
            "https://api.github.com/repos/$REPOSITORY_OWNER/$UNIFIED_REPOSITORY_NAME/releases?per_page=15"
        const val FALLBACK_ANDROID_RELEASES_API_URL = OFFICIAL_RELEASES_API_URL
        const val DIRECT_MANIFEST_FALLBACK_URL =
            "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/latest/download/update-manifest.json"
        private val USER_AGENT: String
            get() = "DareWorldRadioAndroid/${BuildConfig.VERSION_NAME}"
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
                publishedAtUtc = obj.optString("published_at_utc", obj.optString("publishedAtUtc", "")).trim(),
                isPrerelease = obj.optBoolean("prerelease", false),
                changelog = obj.optString("changelog", obj.optString("release_notes", "")).trim(),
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
            if (candidateVersionCode > 0 && installedVersionCode > 0 && candidateVersionCode != installedVersionCode) {
                val semverCmp = compareSemanticVersions(candidateVersionName, installedVersionName)
                if (semverCmp != 0) return semverCmp > 0
                return candidateVersionCode > installedVersionCode
            }
            val semverCmp = compareSemanticVersions(candidateVersionName, installedVersionName)
            if (semverCmp != 0) return semverCmp > 0
            return candidateVersionCode > installedVersionCode
        }

        fun createAndroidConnectivityChecker(context: Context): () -> Boolean = {
            val appCtx = context.applicationContext
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val activeNetwork = cm?.activeNetwork
            val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
            val hasNetworkInterface = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasNetworkInterface) {
                false
            } else if (caps!!.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                true
            } else {
                // Network reports INTERNET but not yet VALIDATED -> run quick neutral 204 probe
                probeGeneralInternetReachable()
            }
        }

        internal fun probeGeneralInternetReachable(): Boolean {
            var conn: HttpURLConnection? = null
            return try {
                conn = (URL("https://connectivitycheck.gstatic.com/generate_204").openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 4_000
                    readTimeout = 4_000
                    instanceFollowRedirects = false
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val code = conn.responseCode
                code in 200..399
            } catch (_: Throwable) {
                false
            } finally {
                conn?.disconnect()
            }
        }

        fun classifyFailure(
            err: Throwable?,
            internetReachabilityChecker: (() -> Boolean)? = null,
        ): UpdateCheckException {
            if (err is UpdateCheckException) {
                // Re-verify NO_INTERNET if needed; otherwise preserve exact failure kind
                return err
            }
            val msg = err?.localizedMessage ?: err?.message ?: "Update check failed"
            val lower = msg.lowercase(Locale.ROOT)

            // 1. Check explicit HTTP status codes first (internet works if GitHub returned an HTTP status!)
            if (lower.contains("http 403") || lower.contains("http 429") || lower.contains("rate limit")) {
                return UpdateCheckException(UpdateErrorKind.GITHUB_RATE_LIMITED, msg, err)
            }
            if (lower.contains("http 5") || lower.contains("http 404") || lower.contains("http 408") || lower.contains("http 4")) {
                return UpdateCheckException(UpdateErrorKind.SERVER_UNAVAILABLE, msg, err)
            }

            // 2. TLS / SSL / Certificate errors (never claim "no internet")
            if (isTlsError(err)) {
                return UpdateCheckException(UpdateErrorKind.TLS_ERROR, msg, err)
            }

            // 3. Timeouts (never claim "no internet" when device has internet)
            if (err is SocketTimeoutException || lower.contains("timed out") || lower.contains("timeout")) {
                val hasNet = runCatching { internetReachabilityChecker?.invoke() }.getOrNull()
                if (hasNet == false) {
                    return UpdateCheckException(UpdateErrorKind.NO_INTERNET, msg, err)
                }
                return UpdateCheckException(UpdateErrorKind.TIMEOUT, msg, err)
            }

            // 4. Corrupt or invalid JSON / manifest
            if (err is JSONException) {
                return UpdateCheckException(UpdateErrorKind.MANIFEST_INVALID, msg, err)
            }

            // 5. DNS / Socket / IO failures: check REAL device connectivity before saying NO_INTERNET!
            if (err is UnknownHostException || err is IOException) {
                val hasNet = runCatching { internetReachabilityChecker?.invoke() }.getOrNull()
                return if (hasNet == false) {
                    UpdateCheckException(UpdateErrorKind.NO_INTERNET, msg, err)
                } else {
                    // Device has working internet (or checker unavailable) -> GitHub endpoint unreachable!
                    UpdateCheckException(UpdateErrorKind.SERVER_UNAVAILABLE, msg, err)
                }
            }

            return UpdateCheckException(UpdateErrorKind.UNKNOWN, msg, err)
        }

        private fun isTlsError(err: Throwable?): Boolean {
            var cur = err
            while (cur != null) {
                if (cur is SSLException) return true
                val m = cur.message?.lowercase(Locale.ROOT).orEmpty()
                if (m.contains("ssl") || m.contains("tls") || m.contains("certificate") || m.contains("certpath")) {
                    return true
                }
                cur = cur.cause
            }
            return false
        }

        private fun defaultResolveRedirectLocation(urlString: String): String? {
            var lastErr: Throwable? = null
            for (attempt in 1..2) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = 8_000
                        readTimeout = 10_000
                        instanceFollowRedirects = false
                        setRequestProperty("Cache-Control", "no-cache")
                        setRequestProperty("User-Agent", USER_AGENT)
                    }
                    val code = conn.responseCode
                    return if (code in 301..308) {
                        conn.getHeaderField("Location")
                    } else {
                        null
                    }
                } catch (e: Throwable) {
                    lastErr = e
                    if (isTlsError(e)) break
                    if (attempt < 2) {
                        runCatching { Thread.sleep(500L) }
                    }
                } finally {
                    conn?.disconnect()
                }
            }
            if (lastErr != null) throw lastErr
            return null
        }

        private fun defaultHttpGetText(urlString: String): String {
            var lastErr: Throwable? = null
            for (attempt in 1..2) {
                try {
                    return httpGetFollowingRedirects(urlString)
                } catch (e: UpdateCheckException) {
                    // Do not retry deterministic 403/404/TLS errors
                    if (e.kind == UpdateErrorKind.GITHUB_RATE_LIMITED || e.kind == UpdateErrorKind.TLS_ERROR) {
                        throw e
                    }
                    if (e.message?.contains("HTTP 404") == true) {
                        throw e
                    }
                    lastErr = e
                } catch (e: Throwable) {
                    if (isTlsError(e)) {
                        throw UpdateCheckException(UpdateErrorKind.TLS_ERROR, e.localizedMessage ?: "TLS error", e)
                    }
                    lastErr = e
                }
                if (attempt < 2) {
                    runCatching { Thread.sleep(600L) }
                }
            }
            throw (lastErr ?: IOException("Unable to fetch $urlString"))
        }

        private fun httpGetFollowingRedirects(initialUrl: String, maxRedirects: Int = 8): String {
            var currentUrl = initialUrl
            for (hop in 0 until maxRedirects) {
                val urlObj = URL(currentUrl)
                val isGitHubApiHost = urlObj.host.equals("api.github.com", ignoreCase = true)
                val conn = (urlObj.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    instanceFollowRedirects = false
                    setRequestProperty(
                        "Accept",
                        if (isGitHubApiHost) "application/vnd.github+json" else "application/json, text/plain, */*"
                    )
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    val code = conn.responseCode
                    if (code in 301..308) {
                        val location = conn.getHeaderField("Location")
                        if (location.isNullOrBlank()) {
                            throw UpdateCheckException(UpdateErrorKind.SERVER_UNAVAILABLE, "Redirect without Location (HTTP $code)")
                        }
                        currentUrl = URL(urlObj, location).toString()
                        continue
                    }
                    if (code == 403 || code == 429) {
                        throw UpdateCheckException(UpdateErrorKind.GITHUB_RATE_LIMITED, "HTTP $code")
                    }
                    if (code !in 200..299) {
                        throw UpdateCheckException(UpdateErrorKind.SERVER_UNAVAILABLE, "HTTP $code")
                    }
                    return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }
            throw UpdateCheckException(UpdateErrorKind.SERVER_UNAVAILABLE, "Too many redirects")
        }
    }
}
