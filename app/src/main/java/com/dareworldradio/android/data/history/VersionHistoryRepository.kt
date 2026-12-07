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
