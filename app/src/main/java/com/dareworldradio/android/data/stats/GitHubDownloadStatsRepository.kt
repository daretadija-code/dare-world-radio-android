// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.stats

import android.content.Context
import com.dareworldradio.android.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ReleaseAssetKind {
    SETUP_EXE,
    PORTABLE_ZIP,
    UPDATE_ZIP,
    ANDROID_APK,
    LINUX_DEB,
    LINUX_RPM,
    LINUX_APPIMAGE,
    LINUX_PORTABLE_TAR_GZ,
    AUXILIARY,
}

data class ReleaseAssetDownloadInfo(
    val fileName: String,
    val kind: ReleaseAssetKind,
    val downloadCount: Long,
    val sizeBytes: Long,
) {
    fun fileTypeLabel(): String = when (kind) {
        ReleaseAssetKind.SETUP_EXE -> "Setup EXE"
        ReleaseAssetKind.PORTABLE_ZIP -> "Portable ZIP"
        ReleaseAssetKind.UPDATE_ZIP -> "Update ZIP"
        ReleaseAssetKind.ANDROID_APK -> "Android APK"
        ReleaseAssetKind.LINUX_DEB -> "Linux DEB (amd64)"
        ReleaseAssetKind.LINUX_RPM -> "Linux RPM (x86_64)"
        ReleaseAssetKind.LINUX_APPIMAGE -> "Linux AppImage (x86_64)"
        ReleaseAssetKind.LINUX_PORTABLE_TAR_GZ -> "Linux Portable tar.gz"
        ReleaseAssetKind.AUXILIARY -> "Ostalo"
    }
}

data class ReleaseDownloadInfo(
    val version: String,
    val tagName: String,
    val platform: String,
    val publishedAtUtc: String,
    val isPrerelease: Boolean,
    val setupDownloads: Long,
    val portableDownloads: Long,
    val updateZipDownloads: Long,
    val apkDownloads: Long,
    val totalPackageDownloads: Long,
    val assets: List<ReleaseAssetDownloadInfo>,
    val linuxDebDownloads: Long = 0L,
    val linuxRpmDownloads: Long = 0L,
    val linuxAppImageDownloads: Long = 0L,
    val linuxPortableDownloads: Long = 0L,
) {
    fun publishedDateDisplay(): String = runCatching {
        if (publishedAtUtc.isBlank()) return "—"
        val instant = Instant.parse(publishedAtUtc)
        DATE_FMT.format(instant.atZone(ZoneId.systemDefault()))
    }.getOrDefault(publishedAtUtc.take(10).ifBlank { "—" })

    fun fileTypesSummary(): String {
        val parts = assets
            .filter { it.kind != ReleaseAssetKind.AUXILIARY }
            .map { "${it.fileTypeLabel()}: ${it.downloadCount}" }
        return if (parts.isEmpty()) "—" else parts.joinToString(" | ")
    }

    companion object {
        private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy.", Locale.ROOT)
    }
}

data class VersionPlatformComparisonRow(
    val version: String,
    val windowsDownloads: Long,
    val androidDownloads: Long,
    val windowsDate: String,
    val androidDate: String,
    val linuxDownloads: Long = 0L,
    val linuxDate: String = "—",
) {
    val combinedDownloads: Long get() = windowsDownloads + androidDownloads + linuxDownloads
}

data class DownloadStatisticsSnapshot(
    val fetchedAtEpochMs: Long,
    val totalWindowsDownloads: Long,
    val windowsSetupDownloads: Long,
    val windowsPortableDownloads: Long,
    val windowsUpdateZipDownloads: Long,
    val windowsUpdateReleasesDownloads: Long,
    val latestWindowsVersion: String,
    val latestWindowsDownloads: Long,
    val totalAndroidDownloads: Long,
    val androidApkDownloads: Long,
    val androidUpdateReleasesDownloads: Long,
    val latestAndroidVersion: String,
    val latestAndroidDownloads: Long,
    val totalCombinedDownloads: Long,
    val windowsReleases: List<ReleaseDownloadInfo>,
    val androidReleases: List<ReleaseDownloadInfo>,
    val allReleasesHistory: List<ReleaseDownloadInfo>,
    val versionComparisons: List<VersionPlatformComparisonRow>,
    val schemaVersion: Int = 2,
    val latestWindowsDate: String = "—",
    val latestAndroidDate: String = "—",
    val totalLinuxDownloads: Long = 0L,
    val linuxDebDownloads: Long = 0L,
    val linuxRpmDownloads: Long = 0L,
    val linuxAppImageDownloads: Long = 0L,
    val linuxPortableDownloads: Long = 0L,
    val linuxUpdateReleasesDownloads: Long = 0L,
    val latestLinuxVersion: String = BuildConfig.VERSION_NAME,
    val latestLinuxDate: String = "—",
    val latestLinuxDownloads: Long = 0L,
    val linuxReleases: List<ReleaseDownloadInfo> = emptyList(),
)

data class DownloadStatsLoadResult(
    val snapshot: DownloadStatisticsSnapshot?,
    val fromCache: Boolean,
    val gitHubUnavailableFallback: Boolean,
    val warningMessage: String? = null,
)

/**
 * Fetches, aggregates, and caches complete GitHub release download statistics across BOTH
 * Dare World Radio Windows and Dare World Radio Android repositories (all releases from v1.0 onward).
 * Counts ONLY actual application package assets (.exe, Portable/Update .zip, .apk) — excluding
 * update-manifest.json / SHA256SUMS.txt / catalog.db.gz so automatic update checks never inflate counts.
 */
class GitHubDownloadStatsRepository(
    context: Context,
) {
    private val cacheFile = File(context.filesDir, "download_stats_cache.json")

    fun loadCachedSnapshot(): DownloadStatisticsSnapshot? = runCatching {
        if (!cacheFile.exists()) return null
        val raw = cacheFile.readText(Charsets.UTF_8)
        val snap = deserializeSnapshot(raw)
        if (snap.schemaVersion >= 2) snap else null
    }.getOrNull()

    suspend fun loadStatistics(
        forceRefresh: Boolean = false,
        includePrereleases: Boolean = false,
    ): DownloadStatsLoadResult =
        withContext(Dispatchers.IO) {
            val cached = loadCachedSnapshot()
            val nowMs = System.currentTimeMillis()
            if (!forceRefresh && cached != null && (nowMs - cached.fetchedAtEpochMs) < CACHE_TTL_MS) {
                return@withContext DownloadStatsLoadResult(
                    snapshot = cached,
                    fromCache = true,
                    gitHubUnavailableFallback = false,
                )
            }

            runCatching {
                val winReleases = fetchAllPlatformReleases(WINDOWS_API_TEMPLATE, "Windows", includePrereleases)
                val andReleases = fetchAllPlatformReleases(ANDROID_API_TEMPLATE, "Android", includePrereleases)
                val linReleases = fetchAllPlatformReleases(LINUX_API_TEMPLATE, "Linux", includePrereleases)
                val snapshot = buildSnapshot(winReleases, andReleases, linReleases, nowMs)
                runCatching { cacheFile.writeText(serializeSnapshot(snapshot), Charsets.UTF_8) }
                DownloadStatsLoadResult(
                    snapshot = snapshot,
                    fromCache = false,
                    gitHubUnavailableFallback = false,
                )
            }.getOrElse { err ->
                DownloadStatsLoadResult(
                    snapshot = cached,
                    fromCache = cached != null,
                    gitHubUnavailableFallback = true,
                    warningMessage = err.localizedMessage ?: "GitHub unavailable",
                )
            }
        }

    private fun fetchAllPlatformReleases(
        urlTemplate: String,
        platform: String,
        includePrereleases: Boolean,
    ): List<ReleaseDownloadInfo> {
        val all = mutableListOf<ReleaseDownloadInfo>()
        for (page in 1..15) {
            val url = String.format(Locale.ROOT, urlTemplate, page)
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 16_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DareWorldRadioAndroid/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("GitHub API HTTP $code ($platform)")
                }
                val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val rawArr = JSONArray(json)
                all.addAll(parseReleasesPageJson(json, platform, includePrereleases))
                if (rawArr.length() < 100) break
            } finally {
                conn.disconnect()
            }
        }
        return all
    }

    companion object {
        const val WINDOWS_API_TEMPLATE =
            "https://api.github.com/repos/daretadija-code/dare-world-radio/releases?per_page=100&page=%d"
        const val ANDROID_API_TEMPLATE =
            "https://api.github.com/repos/daretadija-code/dare-world-radio-android/releases?per_page=100&page=%d"
        const val LINUX_API_TEMPLATE =
            "https://api.github.com/repos/daretadija-code/dare-world-radio-linux/releases?per_page=100&page=%d"
        const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L

        fun normalizeVersionTag(tag: String): String {
            val s = tag.trim()
            return if (s.startsWith("v", ignoreCase = true)) s.substring(1).trim() else s
        }

        fun parseVersionTuple(version: String): Triple<Int, Int, Int> {
            val clean = normalizeVersionTag(version).substringBefore('-')
            val parts = clean.split('.')
            val p0 = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val p1 = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val p2 = parts.getOrNull(2)?.toIntOrNull() ?: 0
            return Triple(p0, p1, p2)
        }

        fun classifyAsset(fileName: String, platform: String): ReleaseAssetKind {
            val lower = fileName.trim().lowercase(Locale.ROOT)
            if (lower.isEmpty()) return ReleaseAssetKind.AUXILIARY
            if (lower.endsWith(".json") || lower.endsWith(".txt") || lower.contains("sha256") ||
                lower.contains("catalog") || lower.endsWith(".sig") || lower.endsWith(".asc")
            ) {
                return ReleaseAssetKind.AUXILIARY
            }
            if (platform.equals("Android", ignoreCase = true) && lower.endsWith(".apk")) {
                return ReleaseAssetKind.ANDROID_APK
            }
            if (platform.equals("Linux", ignoreCase = true)) {
                if (lower.endsWith(".deb")) return ReleaseAssetKind.LINUX_DEB
                if (lower.endsWith(".rpm")) return ReleaseAssetKind.LINUX_RPM
                if (lower.endsWith(".appimage")) return ReleaseAssetKind.LINUX_APPIMAGE
                if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) {
                    return ReleaseAssetKind.LINUX_PORTABLE_TAR_GZ
                }
                return ReleaseAssetKind.AUXILIARY
            }
            if (platform.equals("Windows", ignoreCase = true)) {
                if (lower.endsWith(".exe")) return ReleaseAssetKind.SETUP_EXE
                if (lower.endsWith(".zip")) {
                    return if (lower.contains("update")) {
                        ReleaseAssetKind.UPDATE_ZIP
                    } else {
                        ReleaseAssetKind.PORTABLE_ZIP
                    }
                }
            }
            return ReleaseAssetKind.AUXILIARY
        }

        fun parseReleasesPageJson(
            json: String,
            platform: String,
            includePrereleases: Boolean = true,
        ): List<ReleaseDownloadInfo> {
            val arr = JSONArray(json)
            val result = mutableListOf<ReleaseDownloadInfo>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue
                val isPrerelease = obj.optBoolean("prerelease", false)
                if (isPrerelease && !includePrereleases) continue
                val tag = obj.optString("tag_name", "").trim()
                val version = normalizeVersionTag(tag)
                if (version.isEmpty()) continue

                val publishedAt = obj.optString("published_at", "").trim()
                val assetsArr = obj.optJSONArray("assets") ?: JSONArray()

                var setupDl = 0L
                var portableDl = 0L
                var updateZipDl = 0L
                var apkDl = 0L
                var linDebDl = 0L
                var linRpmDl = 0L
                var linAppImgDl = 0L
                var linPortDl = 0L
                var totalPkgDl = 0L
                val assets = mutableListOf<ReleaseAssetDownloadInfo>()

                for (j in 0 until assetsArr.length()) {
                    val a = assetsArr.optJSONObject(j) ?: continue
                    val name = a.optString("name", "").trim()
                    val count = a.optLong("download_count", 0L)
                    val size = a.optLong("size", 0L)
                    val kind = classifyAsset(name, platform)
                    assets.add(ReleaseAssetDownloadInfo(name, kind, count, size))
                    when (kind) {
                        ReleaseAssetKind.SETUP_EXE -> { setupDl += count; totalPkgDl += count }
                        ReleaseAssetKind.PORTABLE_ZIP -> { portableDl += count; totalPkgDl += count }
                        ReleaseAssetKind.UPDATE_ZIP -> { updateZipDl += count; totalPkgDl += count }
                        ReleaseAssetKind.ANDROID_APK -> { apkDl += count; totalPkgDl += count }
                        ReleaseAssetKind.LINUX_DEB -> { linDebDl += count; totalPkgDl += count }
                        ReleaseAssetKind.LINUX_RPM -> { linRpmDl += count; totalPkgDl += count }
                        ReleaseAssetKind.LINUX_APPIMAGE -> { linAppImgDl += count; totalPkgDl += count }
                        ReleaseAssetKind.LINUX_PORTABLE_TAR_GZ -> { linPortDl += count; totalPkgDl += count }
                        ReleaseAssetKind.AUXILIARY -> Unit
                    }
                }

                result.add(
                    ReleaseDownloadInfo(
                        version = version,
                        tagName = tag,
                        platform = platform,
                        publishedAtUtc = publishedAt,
                        isPrerelease = isPrerelease,
                        setupDownloads = setupDl,
                        portableDownloads = portableDl,
                        updateZipDownloads = updateZipDl,
                        apkDownloads = apkDl,
                        totalPackageDownloads = totalPkgDl,
                        assets = assets,
                        linuxDebDownloads = linDebDl,
                        linuxRpmDownloads = linRpmDl,
                        linuxAppImageDownloads = linAppImgDl,
                        linuxPortableDownloads = linPortDl,
                    )
                )
            }
            return result
        }

        fun buildSnapshot(
            windowsReleases: List<ReleaseDownloadInfo>,
            androidReleases: List<ReleaseDownloadInfo>,
            fetchedAtEpochMs: Long,
        ): DownloadStatisticsSnapshot =
            buildSnapshot(windowsReleases, androidReleases, emptyList(), fetchedAtEpochMs)

        fun buildSnapshot(
            windowsReleases: List<ReleaseDownloadInfo>,
            androidReleases: List<ReleaseDownloadInfo>,
            linuxReleases: List<ReleaseDownloadInfo>,
            fetchedAtEpochMs: Long,
        ): DownloadStatisticsSnapshot {
            val versionComparator = compareByDescending<ReleaseDownloadInfo> {
                val t = parseVersionTuple(it.version)
                t.first * 1_000_000L + t.second * 1_000L + t.third
            }.thenByDescending { it.publishedAtUtc }

            val winSorted = windowsReleases.sortedWith(versionComparator)
            val andSorted = androidReleases.sortedWith(versionComparator)
            val linSorted = linuxReleases.sortedWith(versionComparator)

            val winTotal = winSorted.sumOf { it.totalPackageDownloads }
            val winSetup = winSorted.sumOf { it.setupDownloads }
            val winPortable = winSorted.sumOf { it.portableDownloads }
            val winUpdateZip = winSorted.sumOf { it.updateZipDownloads }
            val winUpdateReleases = if (winSorted.size > 1) {
                winSorted.dropLast(1).sumOf { it.totalPackageDownloads }
            } else 0L

            val andTotal = andSorted.sumOf { it.totalPackageDownloads }
            val andApk = andSorted.sumOf { it.apkDownloads }
            val andUpdateReleases = if (andSorted.size > 1) {
                andSorted.dropLast(1).sumOf { it.totalPackageDownloads }
            } else 0L

            val linTotal = linSorted.sumOf { it.totalPackageDownloads }
            val linDeb = linSorted.sumOf { it.linuxDebDownloads }
            val linRpm = linSorted.sumOf { it.linuxRpmDownloads }
            val linAppImg = linSorted.sumOf { it.linuxAppImageDownloads }
            val linPort = linSorted.sumOf { it.linuxPortableDownloads }
            val linUpdateReleases = if (linSorted.size > 1) {
                linSorted.dropLast(1).sumOf { it.totalPackageDownloads }
            } else 0L

            val latestWin = winSorted.firstOrNull()
            val latestAnd = andSorted.firstOrNull()
            val latestLin = linSorted.firstOrNull()

            val allHistory = (winSorted + andSorted + linSorted).sortedWith(
                versionComparator.thenBy { it.platform }
            )

            val winByVer = winSorted.associateBy { it.version.lowercase(Locale.ROOT) }
            val andByVer = andSorted.associateBy { it.version.lowercase(Locale.ROOT) }
            val linByVer = linSorted.associateBy { it.version.lowercase(Locale.ROOT) }
            val allVersionKeys = (winByVer.keys + andByVer.keys + linByVer.keys).distinct().sortedByDescending { ver ->
                val t = parseVersionTuple(ver)
                t.first * 1_000_000L + t.second * 1_000L + t.third
            }
            val comparisons = allVersionKeys.map { vk ->
                val wr = winByVer[vk]
                val ar = andByVer[vk]
                val lr = linByVer[vk]
                VersionPlatformComparisonRow(
                    version = wr?.version ?: ar?.version ?: lr?.version ?: vk,
                    windowsDownloads = wr?.totalPackageDownloads ?: 0L,
                    androidDownloads = ar?.totalPackageDownloads ?: 0L,
                    windowsDate = wr?.publishedDateDisplay() ?: "—",
                    androidDate = ar?.publishedDateDisplay() ?: "—",
                    linuxDownloads = lr?.totalPackageDownloads ?: 0L,
                    linuxDate = lr?.publishedDateDisplay() ?: "—",
                )
            }

            return DownloadStatisticsSnapshot(
                fetchedAtEpochMs = fetchedAtEpochMs,
                totalWindowsDownloads = winTotal,
                windowsSetupDownloads = winSetup,
                windowsPortableDownloads = winPortable,
                windowsUpdateZipDownloads = winUpdateZip,
                windowsUpdateReleasesDownloads = winUpdateReleases,
                latestWindowsVersion = latestWin?.version ?: BuildConfig.VERSION_NAME,
                latestWindowsDownloads = latestWin?.totalPackageDownloads ?: 0L,
                totalAndroidDownloads = andTotal,
                androidApkDownloads = andApk,
                androidUpdateReleasesDownloads = andUpdateReleases,
                latestAndroidVersion = latestAnd?.version ?: BuildConfig.VERSION_NAME,
                latestAndroidDownloads = latestAnd?.totalPackageDownloads ?: 0L,
                totalCombinedDownloads = winTotal + andTotal + linTotal,
                windowsReleases = winSorted,
                androidReleases = andSorted,
                allReleasesHistory = allHistory,
                versionComparisons = comparisons,
                schemaVersion = 2,
                latestWindowsDate = latestWin?.publishedDateDisplay() ?: "—",
                latestAndroidDate = latestAnd?.publishedDateDisplay() ?: "—",
                totalLinuxDownloads = linTotal,
                linuxDebDownloads = linDeb,
                linuxRpmDownloads = linRpm,
                linuxAppImageDownloads = linAppImg,
                linuxPortableDownloads = linPort,
                linuxUpdateReleasesDownloads = linUpdateReleases,
                latestLinuxVersion = latestLin?.version ?: BuildConfig.VERSION_NAME,
                latestLinuxDate = latestLin?.publishedDateDisplay() ?: "—",
                latestLinuxDownloads = latestLin?.totalPackageDownloads ?: 0L,
                linuxReleases = linSorted,
            )
        }

        fun serializeSnapshot(s: DownloadStatisticsSnapshot): String {
            fun relToJson(r: ReleaseDownloadInfo): JSONObject = JSONObject().apply {
                put("version", r.version)
                put("tagName", r.tagName)
                put("platform", r.platform)
                put("publishedAtUtc", r.publishedAtUtc)
                put("isPrerelease", r.isPrerelease)
                put("setupDownloads", r.setupDownloads)
                put("portableDownloads", r.portableDownloads)
                put("updateZipDownloads", r.updateZipDownloads)
                put("apkDownloads", r.apkDownloads)
                put("linuxDebDownloads", r.linuxDebDownloads)
                put("linuxAppImageDownloads", r.linuxAppImageDownloads)
                put("linuxPortableDownloads", r.linuxPortableDownloads)
                put("totalPackageDownloads", r.totalPackageDownloads)
                put("assets", JSONArray().apply {
                    r.assets.forEach { a ->
                        put(JSONObject().apply {
                            put("fileName", a.fileName)
                            put("kind", a.kind.name)
                            put("downloadCount", a.downloadCount)
                            put("sizeBytes", a.sizeBytes)
                        })
                    }
                })
            }

            return JSONObject().apply {
                put("schemaVersion", s.schemaVersion)
                put("fetchedAtEpochMs", s.fetchedAtEpochMs)
                put("windowsReleases", JSONArray().apply { s.windowsReleases.forEach { put(relToJson(it)) } })
                put("androidReleases", JSONArray().apply { s.androidReleases.forEach { put(relToJson(it)) } })
                put("linuxReleases", JSONArray().apply { s.linuxReleases.forEach { put(relToJson(it)) } })
            }.toString()
        }

        fun deserializeSnapshot(json: String): DownloadStatisticsSnapshot {
            fun parseArr(arr: JSONArray): List<ReleaseDownloadInfo> = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val assetsArr = o.optJSONArray("assets") ?: JSONArray()
                    val assets = buildList {
                        for (j in 0 until assetsArr.length()) {
                            val a = assetsArr.optJSONObject(j) ?: continue
                            add(
                                ReleaseAssetDownloadInfo(
                                    fileName = a.optString("fileName", ""),
                                    kind = runCatching { ReleaseAssetKind.valueOf(a.optString("kind", "AUXILIARY")) }
                                        .getOrDefault(ReleaseAssetKind.AUXILIARY),
                                    downloadCount = a.optLong("downloadCount", 0L),
                                    sizeBytes = a.optLong("sizeBytes", 0L),
                                )
                            )
                        }
                    }
                    add(
                        ReleaseDownloadInfo(
                            version = o.optString("version", ""),
                            tagName = o.optString("tagName", ""),
                            platform = o.optString("platform", ""),
                            publishedAtUtc = o.optString("publishedAtUtc", ""),
                            isPrerelease = o.optBoolean("isPrerelease", false),
                            setupDownloads = o.optLong("setupDownloads", 0L),
                            portableDownloads = o.optLong("portableDownloads", 0L),
                            updateZipDownloads = o.optLong("updateZipDownloads", 0L),
                            apkDownloads = o.optLong("apkDownloads", 0L),
                            totalPackageDownloads = o.optLong("totalPackageDownloads", 0L),
                            assets = assets,
                            linuxDebDownloads = o.optLong("linuxDebDownloads", 0L),
                            linuxAppImageDownloads = o.optLong("linuxAppImageDownloads", 0L),
                            linuxPortableDownloads = o.optLong("linuxPortableDownloads", 0L),
                        )
                    )
                }
            }

            val root = JSONObject(json)
            val schemaVer = root.optInt("schemaVersion", 1)
            val fetchedAt = root.optLong("fetchedAtEpochMs", 0L)
            val win = parseArr(root.optJSONArray("windowsReleases") ?: JSONArray())
            val and = parseArr(root.optJSONArray("androidReleases") ?: JSONArray())
            val lin = parseArr(root.optJSONArray("linuxReleases") ?: JSONArray())
            return buildSnapshot(win, and, lin, fetchedAt).copy(schemaVersion = schemaVer)
        }
    }
}
