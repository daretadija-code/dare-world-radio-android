// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.history

import android.content.Context
import org.json.JSONObject

enum class VersionPlatformFilter {
    ALL,
    WINDOWS,
    ANDROID,
    SHARED,
}

data class VersionChangeEntry(
    val category: String,
    val platform: String,
    val sr: String,
    val en: String,
)

data class VersionReleaseRecord(
    val version: String,
    val releaseDate: String,
    val platforms: List<String>,
    val titleSr: String,
    val titleEn: String,
    val summarySr: String,
    val summaryEn: String,
    val entries: List<VersionChangeEntry>,
)

/**
 * Reads the centralized Windows + Android version history registry
 * (`assets/catalog/version-history.json`) with zero guesswork and full offline support.
 */
object VersionHistoryRepository {

    const val ASSET_PATH = "catalog/version-history.json"

    val CATEGORY_ORDER = listOf(
        "added",
        "improved",
        "fixed",
        "changed",
        "removed",
        "optimizations",
    )

    fun loadFromAssets(context: Context): List<VersionReleaseRecord> = runCatching {
        context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { reader ->
            parseJson(reader.readText())
        }
    }.getOrDefault(emptyList())

    fun parseJson(json: String): List<VersionReleaseRecord> {
        if (json.isBlank()) return emptyList()
        val root = JSONObject(json)
        val arr = root.optJSONArray("releases") ?: return emptyList()
        val list = ArrayList<VersionReleaseRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val version = obj.optString("version", "").trim()
            if (version.isEmpty()) continue
            val releaseDate = obj.optString("releaseDate", "").trim()
            val platformsArr = obj.optJSONArray("platforms")
            val platforms = ArrayList<String>()
            if (platformsArr != null) {
                for (p in 0 until platformsArr.length()) {
                    val v = platformsArr.optString(p, "").trim().lowercase()
                    if (v.isNotEmpty()) platforms.add(v)
                }
            }
            val titleObj = obj.optJSONObject("title")
            val summaryObj = obj.optJSONObject("summary")
            val entriesArr = obj.optJSONArray("entries")
            val entries = ArrayList<VersionChangeEntry>()
            if (entriesArr != null) {
                for (e in 0 until entriesArr.length()) {
                    val eObj = entriesArr.optJSONObject(e) ?: continue
                    val sr = eObj.optString("sr", "").trim()
                    val en = eObj.optString("en", "").trim()
                    if (sr.isEmpty() && en.isEmpty()) continue
                    entries.add(
                        VersionChangeEntry(
                            category = eObj.optString("category", "added").trim().lowercase(),
                            platform = eObj.optString("platform", "both").trim().lowercase(),
                            sr = sr,
                            en = en,
                        )
                    )
                }
            }
            list.add(
                VersionReleaseRecord(
                    version = version,
                    releaseDate = releaseDate,
                    platforms = platforms,
                    titleSr = titleObj?.optString("sr", "")?.trim().orEmpty(),
                    titleEn = titleObj?.optString("en", "")?.trim().orEmpty(),
                    summarySr = summaryObj?.optString("sr", "")?.trim().orEmpty(),
                    summaryEn = summaryObj?.optString("en", "")?.trim().orEmpty(),
                    entries = entries,
                )
            )
        }
        return list
    }

    fun filterReleases(
        releases: List<VersionReleaseRecord>,
        filter: VersionPlatformFilter,
    ): List<Pair<VersionReleaseRecord, List<VersionChangeEntry>>> {
        val result = ArrayList<Pair<VersionReleaseRecord, List<VersionChangeEntry>>>(releases.size)
        for (rel in releases) {
            val filteredEntries = when (filter) {
                VersionPlatformFilter.ALL -> rel.entries
                VersionPlatformFilter.WINDOWS -> rel.entries.filter { it.platform == "both" || it.platform == "windows" }
                VersionPlatformFilter.ANDROID -> rel.entries.filter { it.platform == "both" || it.platform == "android" }
                VersionPlatformFilter.SHARED -> rel.entries.filter { it.platform == "both" }
            }
            if (filteredEntries.isNotEmpty() || matchesPlatform(rel, filter)) {
                result.add(rel to filteredEntries)
            }
        }
        return result
    }

    private fun matchesPlatform(rel: VersionReleaseRecord, filter: VersionPlatformFilter): Boolean = when (filter) {
        VersionPlatformFilter.ALL -> true
        VersionPlatformFilter.WINDOWS -> rel.platforms.any { it.equals("windows", ignoreCase = true) }
        VersionPlatformFilter.ANDROID -> rel.platforms.any { it.equals("android", ignoreCase = true) }
        VersionPlatformFilter.SHARED -> rel.platforms.any { it.equals("windows", ignoreCase = true) } &&
            rel.platforms.any { it.equals("android", ignoreCase = true) }
    }

    fun localizedText(sr: String, en: String, languageTag: String): String {
        val tag = languageTag.lowercase()
        val useSerbian = tag.startsWith("sr") || tag.startsWith("sl") || tag.startsWith("hr") || tag.startsWith("bs")
        val raw = if (useSerbian && sr.isNotBlank()) sr else en.ifBlank { sr }
        return if (tag.contains("cyrl")) latinToCyrillic(raw) else raw
    }

    data class CopyLabels(
        val allVersionsHeading: String,
        val sectionNew: String,
        val sectionFixed: String,
        val sectionChanged: String,
        val sectionRemoved: String,
        val platformBoth: String,
        val platformWindows: String,
        val platformAndroid: String,
    )

    fun normalizeToFourSectionBucket(category: String): String = when (category.trim().lowercase()) {
        "added" -> "added"
        "fixed" -> "fixed"
        "removed" -> "removed"
        else -> "changed"
    }

    private fun bucketHeading(bucket: String, labels: CopyLabels): String = when (bucket) {
        "added" -> labels.sectionNew
        "fixed" -> labels.sectionFixed
        "removed" -> labels.sectionRemoved
        else -> labels.sectionChanged
    }

    private fun platformBadge(platform: String, labels: CopyLabels): String = when (platform.trim().lowercase()) {
        "windows" -> labels.platformWindows
        "android" -> labels.platformAndroid
        else -> labels.platformBoth
    }

    fun formatSingleVersionForCopy(
        release: VersionReleaseRecord,
        filter: VersionPlatformFilter,
        languageTag: String,
        labels: CopyLabels,
    ): String {
        val entries = filterReleases(listOf(release), filter).firstOrNull()?.second ?: emptyList()
        val title = localizedText(release.titleSr, release.titleEn, languageTag)
        val summary = localizedText(release.summarySr, release.summaryEn, languageTag)
        val sb = StringBuilder()
        sb.appendLine("Dare World Radio ${release.version} (${release.releaseDate})")
        if (title.isNotBlank()) sb.appendLine(title)
        if (summary.isNotBlank()) {
            sb.appendLine()
            sb.appendLine(summary)
        }
        for (bucket in listOf("added", "fixed", "changed", "removed")) {
            val items = entries.filter { normalizeToFourSectionBucket(it.category) == bucket }
            if (items.isEmpty()) continue
            sb.appendLine()
            sb.appendLine("${bucketHeading(bucket, labels)}:")
            items.forEach { item ->
                val text = localizedText(item.sr, item.en, languageTag)
                sb.appendLine("- [${platformBadge(item.platform, labels)}] $text")
            }
        }
        return sb.toString().trim()
    }

    fun formatSectionForCopy(
        release: VersionReleaseRecord,
        sectionBucket: String,
        filter: VersionPlatformFilter,
        languageTag: String,
        labels: CopyLabels,
    ): String {
        val bucket = normalizeToFourSectionBucket(sectionBucket)
        val entries = filterReleases(listOf(release), filter).firstOrNull()?.second
            ?.filter { normalizeToFourSectionBucket(it.category) == bucket }
            .orEmpty()
        if (entries.isEmpty()) return ""
        val sb = StringBuilder()
        sb.appendLine("Dare World Radio ${release.version} (${release.releaseDate}) — ${bucketHeading(bucket, labels)}:")
        entries.forEach { item ->
            val text = localizedText(item.sr, item.en, languageTag)
            sb.appendLine("- [${platformBadge(item.platform, labels)}] $text")
        }
        return sb.toString().trim()
    }

    fun formatAllVersionsForCopy(
        releases: List<VersionReleaseRecord>,
        filter: VersionPlatformFilter,
        languageTag: String,
        labels: CopyLabels,
    ): String {
        val filtered = filterReleases(releases, filter)
        val sb = StringBuilder()
        sb.appendLine("Dare World Radio — ${labels.allVersionsHeading}")
        sb.appendLine("================================================")
        filtered.forEach { (rel, _) ->
            sb.appendLine()
            sb.appendLine(formatSingleVersionForCopy(rel, filter, languageTag, labels))
            sb.appendLine()
            sb.appendLine("----------------------------------------")
        }
        return sb.toString().trim()
    }

    fun latinToCyrillic(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            if (i + 1 < input.length) {
                val pair = input.substring(i, i + 2)
                val mappedPair = when (pair) {
                    "LJ", "Lj" -> "Љ"
                    "lj" -> "љ"
                    "NJ", "Nj" -> "Њ"
                    "nj" -> "њ"
                    "DŽ", "Dž" -> "Џ"
                    "dž" -> "џ"
                    else -> null
                }
                if (mappedPair != null) {
                    sb.append(mappedPair)
                    i += 2
                    continue
                }
            }
            sb.append(
                when (input[i]) {
                    'A' -> 'А'; 'B' -> 'Б'; 'V' -> 'В'; 'G' -> 'Г'; 'D' -> 'Д'; 'Đ' -> 'Ђ'
                    'E' -> 'Е'; 'Ž' -> 'Ж'; 'Z' -> 'З'; 'I' -> 'И'; 'J' -> 'Ј'; 'K' -> 'К'
                    'L' -> 'Л'; 'M' -> 'М'; 'N' -> 'Н'; 'O' -> 'О'; 'P' -> 'П'; 'R' -> 'Р'
                    'S' -> 'С'; 'T' -> 'Т'; 'Ć' -> 'Ћ'; 'U' -> 'У'; 'F' -> 'Ф'; 'H' -> 'Х'
                    'C' -> 'Ц'; 'Č' -> 'Ч'; 'Š' -> 'Ш'
                    'a' -> 'а'; 'b' -> 'б'; 'v' -> 'в'; 'g' -> 'г'; 'd' -> 'д'; 'đ' -> 'ђ'
                    'e' -> 'е'; 'ž' -> 'ж'; 'z' -> 'з'; 'i' -> 'и'; 'j' -> 'ј'; 'k' -> 'к'
                    'l' -> 'л'; 'm' -> 'м'; 'n' -> 'н'; 'o' -> 'о'; 'p' -> 'п'; 'r' -> 'р'
                    's' -> 'с'; 't' -> 'т'; 'ć' -> 'ћ'; 'u' -> 'у'; 'f' -> 'ф'; 'h' -> 'х'
                    'c' -> 'ц'; 'č' -> 'ч'; 'š' -> 'ш'
                    else -> input[i]
                }
            )
            i++
        }
        return sb.toString()
    }
}
