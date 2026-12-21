// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.sync

import com.dareworldradio.android.data.playlist.StationSourceFileParser
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.FavoriteStation
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale

data class FavoritesImportPreview(
    val sourceFormat: String,
    val categories: List<FavoriteCategory>,
    val newFavorites: List<FavoriteStation>,
    val duplicateCount: Int,
    val invalidUrlCount: Int,
)

/**
 * Multi-format favorites exporter & importer supporting:
 * - Dare World Radio JSON (Windows & Android cross-platform sync)
 * - Standard CSV (with flexible aliases for ExYu Radio, RadioBox, and user spreadsheets)
 * - M3U / M3U8 / PLS / TXT playlists
 *
 * Validates http/https stream URLs, deduplicates by station_uuid and normalized URL,
 * preserves all existing user favorites, and returns a preview for explicit user confirmation.
 */
object FavoritesUniversalImporter {

    fun normalizeStreamUrlKey(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .lowercase(Locale.ROOT)
            .removePrefix("https://")
            .removePrefix("http://")
            .replace(":80/", "/")
            .replace(":443/", "/")
            .trimEnd('/')
    }

    fun isValidHttpUrl(url: String): Boolean {
        val t = url.trim()
        return (t.startsWith("http://", ignoreCase = true) ||
            t.startsWith("https://", ignoreCase = true)) &&
            t.length > 10 &&
            !t.any { it.isWhitespace() }
    }

    fun exportToCsv(favorites: List<FavoriteStation>): String {
        val sb = StringBuilder()
        sb.appendLine("name,url,country,city,tags,language,codec,bitrate,category_id,station_uuid")
        for (f in favorites) {
            sb.append(csvEscape(f.snapshotName)).append(',')
                .append(csvEscape(f.snapshotUrl)).append(',')
                .append(csvEscape(f.snapshotCountry)).append(',')
                .append(csvEscape(f.snapshotCity)).append(',')
                .append(csvEscape(f.snapshotTags)).append(',')
                .append(csvEscape(f.snapshotLanguage)).append(',')
                .append(csvEscape(f.snapshotCodec)).append(',')
                .append(f.snapshotBitrate).append(',')
                .append(csvEscape(f.categoryId)).append(',')
                .append(csvEscape(f.stationUuid))
                .appendLine()
        }
        return sb.toString()
    }

    fun exportToTxt(favorites: List<FavoriteStation>): String {
        val sb = StringBuilder()
        for (f in favorites) {
            if (f.snapshotUrl.isBlank()) continue
            val cleanName = f.snapshotName.replace('\r', ' ').replace('\n', ' ').trim()
            sb.append(cleanName).append(" | ").appendLine(f.snapshotUrl.trim())
        }
        return sb.toString()
    }

    fun exportToM3u(favorites: List<FavoriteStation>): String {
        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        for (f in favorites) {
            if (f.snapshotUrl.isBlank()) continue
            val cleanName = f.snapshotName.replace('\r', ' ').replace('\n', ' ').trim()
            sb.append("#EXTINF:-1,").appendLine(cleanName)
            sb.appendLine(f.snapshotUrl.trim())
        }
        return sb.toString()
    }

    fun exportToPls(favorites: List<FavoriteStation>): String {
        val sb = StringBuilder()
        sb.appendLine("[playlist]")
        var idx = 0
        for (f in favorites) {
            if (f.snapshotUrl.isBlank()) continue
            idx++
            val cleanName = f.snapshotName.replace('\r', ' ').replace('\n', ' ').trim()
            sb.append("File").append(idx).append('=').appendLine(f.snapshotUrl.trim())
            sb.append("Title").append(idx).append('=').appendLine(cleanName)
            sb.append("Length").append(idx).appendLine("=-1")
        }
        sb.append("NumberOfEntries=").appendLine(idx)
        sb.appendLine("Version=2")
        return sb.toString()
    }

    fun exportToXml(categories: List<FavoriteCategory>, favorites: List<FavoriteStation>): String {
        val catNames = categories.associate { it.id.lowercase(Locale.ROOT) to it.name }
        val grouped = favorites.filter { it.snapshotUrl.isNotBlank() }
            .groupBy { it.categoryId.ifBlank { FavoriteStation.DEFAULT_CATEGORY_ID }.lowercase(Locale.ROOT) }
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        sb.appendLine("""<Favorites generator="Dare World Radio" version="4.0.1">""")
        for ((catId, items) in grouped) {
            val title = xmlEscape(catNames[catId]?.ifBlank { "Favorites" } ?: "Favorites")
            sb.appendLine("""  <Group Title="$title">""")
            for (f in items) {
                sb.append("""    <Station Name="${xmlEscape(f.snapshotName)}" URL="${xmlEscape(f.snapshotUrl)}" """)
                sb.append("""Country="${xmlEscape(f.snapshotCountry)}" City="${xmlEscape(f.snapshotCity)}" """)
                sb.append("""Genre="${xmlEscape(f.snapshotTags)}" Codec="${xmlEscape(f.snapshotCodec)}" """)
                sb.appendLine("""Bitrate="${f.snapshotBitrate}" />""")
            }
            sb.appendLine("  </Group>")
        }
        sb.appendLine("</Favorites>")
        return sb.toString()
    }

    fun parseMultipleFiles(
        files: List<Pair<String, String>>,
        existingFavorites: List<FavoriteStation>,
        nowUtc: String = Instant.now().toString(),
    ): FavoritesImportPreview {
        val allCats = mutableListOf<FavoriteCategory>()
        val allNew = mutableListOf<FavoriteStation>()
        val runningExisting = existingFavorites.toMutableList()
        val formats = linkedSetOf<String>()
        var totalDups = 0
        var totalInvalid = 0
        for ((fileName, content) in files) {
            val single = parseForPreview(content, fileName, runningExisting, nowUtc)
            if (single.sourceFormat.isNotBlank()) formats.add(single.sourceFormat)
            allCats.addAll(single.categories)
            allNew.addAll(single.newFavorites)
            runningExisting.addAll(single.newFavorites)
            totalDups += single.duplicateCount
            totalInvalid += single.invalidUrlCount
        }
        return FavoritesImportPreview(
            sourceFormat = formats.joinToString(" / ").ifBlank { "TXT" },
            categories = allCats.distinctBy { it.id.lowercase(Locale.ROOT) },
            newFavorites = allNew,
            duplicateCount = totalDups,
            invalidUrlCount = totalInvalid,
        )
    }

    private fun xmlEscape(v: String): String = v
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun parseForPreview(
        content: String,
        fileName: String,
        existingFavorites: List<FavoriteStation>,
        nowUtc: String = Instant.now().toString(),
    ): FavoritesImportPreview {
        val trimmed = content.trim().removePrefix("\uFEFF")
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)

        val categories = mutableListOf<FavoriteCategory>()
        val candidates = mutableListOf<FavoriteStation>()
        var invalidCount = 0
        val format: String

        when {
            ext == "xml" ||
                trimmed.startsWith("<?xml", ignoreCase = true) ||
                trimmed.startsWith("<Favorites", ignoreCase = true) ||
                trimmed.startsWith("<Stations", ignoreCase = true) ||
                trimmed.startsWith("<playlist", ignoreCase = true) -> {
                format = "XML"
                invalidCount += parseXml(trimmed, categories, candidates, nowUtc)
            }
            ext == "json" || trimmed.startsWith("{") || trimmed.startsWith("[") -> {
                format = "JSON"
                invalidCount += parseJson(trimmed, categories, candidates, nowUtc)
            }
            ext in setOf("m3u", "m3u8", "pls", "txt") ||
                trimmed.startsWith("#EXTM3U", ignoreCase = true) ||
                trimmed.startsWith("[playlist]", ignoreCase = true) -> {
                format = ext.uppercase(Locale.ROOT).ifBlank { "PLAYLIST" }
                val parsed = StationSourceFileParser.parse(trimmed, fileName)
                parsed.forEachIndexed { idx, entry ->
                    if (!isValidHttpUrl(entry.streamUrl)) {
                        invalidCount++
                    } else {
                        val stationTitle = entry.originalTitle.ifBlank { entry.name }
                        candidates.add(
                            FavoriteStation(
                                stationUuid = deterministicUuid(normalizeStreamUrlKey(entry.streamUrl), stationTitle),
                                categoryId = FavoriteStation.DEFAULT_CATEGORY_ID,
                                sortOrder = idx,
                                addedAtUtc = nowUtc,
                                updatedAtUtc = nowUtc,
                                snapshotName = stationTitle,
                                snapshotUrl = entry.streamUrl,
                            )
                        )
                    }
                }
            }
            else -> {
                format = "CSV"
                invalidCount += parseCsv(trimmed, candidates, nowUtc)
            }
        }

        val existingUuids = existingFavorites.map { it.stationUuid.lowercase(Locale.ROOT) }.toMutableSet()
        val existingUrls = existingFavorites
            .map { normalizeStreamUrlKey(it.snapshotUrl) }
            .filter { it.isNotEmpty() }
            .toMutableSet()

        val accepted = mutableListOf<FavoriteStation>()
        var dupCount = 0

        for (candidate in candidates) {
            if (!isValidHttpUrl(candidate.snapshotUrl)) {
                invalidCount++
                continue
            }
            val uuidKey = candidate.stationUuid.lowercase(Locale.ROOT)
            val urlKey = normalizeStreamUrlKey(candidate.snapshotUrl)
            if (uuidKey in existingUuids || (urlKey.isNotEmpty() && urlKey in existingUrls)) {
                dupCount++
                continue
            }
            existingUuids.add(uuidKey)
            if (urlKey.isNotEmpty()) existingUrls.add(urlKey)
            accepted.add(candidate)
        }

        return FavoritesImportPreview(
            sourceFormat = format,
            categories = categories,
            newFavorites = accepted,
            duplicateCount = dupCount,
            invalidUrlCount = invalidCount,
        )
    }

    private fun parseJson(
        json: String,
        categories: MutableList<FavoriteCategory>,
        out: MutableList<FavoriteStation>,
        nowUtc: String,
    ): Int {
        var invalid = 0
        if (json.startsWith("[")) {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = parseJsonStation(obj, i, nowUtc)
                if (parsed != null) out.add(parsed) else invalid++
            }
            return invalid
        }

        val root = JSONObject(json)
        val catArr = root.optJSONArray("categories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val c = catArr.optJSONObject(i) ?: continue
                val id = c.optString("id", "").trim()
                val name = c.optString("name", "").trim()
                if (id.isNotEmpty() && name.isNotEmpty()) {
                    categories.add(FavoriteCategory(id = id, name = name, sortOrder = c.optInt("sort_order", i)))
                }
            }
        }

        val arr = root.optJSONArray("favorites")
            ?: root.optJSONArray("stations")
            ?: root.optJSONArray("items")
            ?: JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val parsed = parseJsonStation(obj, i, nowUtc)
            if (parsed != null) out.add(parsed) else invalid++
        }
        return invalid
    }

    private fun parseJsonStation(obj: JSONObject, index: Int, nowUtc: String): FavoriteStation? {
        val url = firstNonBlank(obj, "snapshot_url", "url_resolved", "url", "stream_url", "streamUrl", "stream", "link")
        if (!isValidHttpUrl(url)) return null

        val name = firstNonBlank(obj, "snapshot_name", "name", "title", "station", "station_name")
            .ifBlank { url }
        val uuid = firstNonBlank(obj, "station_uuid", "stationuuid", "uuid", "id")
            .ifBlank { deterministicUuid(normalizeStreamUrlKey(url), name) }
        val addedAt = firstNonBlank(obj, "added_at_utc").ifBlank { nowUtc }
        val updatedAt = firstNonBlank(obj, "updated_at_utc").ifBlank { addedAt }

        return FavoriteStation(
            stationUuid = uuid,
            categoryId = firstNonBlank(obj, "category_id").ifBlank { FavoriteStation.DEFAULT_CATEGORY_ID },
            sortOrder = obj.optInt("sort_order", index),
            addedAtUtc = addedAt,
            updatedAtUtc = updatedAt,
            snapshotName = name,
            snapshotUrl = url,
            snapshotCountry = firstNonBlank(obj, "snapshot_country", "country"),
            snapshotCity = firstNonBlank(obj, "snapshot_city", "city", "location"),
            snapshotTags = firstNonBlank(obj, "snapshot_tags", "tags", "genre", "genres"),
            snapshotLanguage = firstNonBlank(obj, "snapshot_language", "language"),
            snapshotCodec = firstNonBlank(obj, "snapshot_codec", "codec"),
            snapshotBitrate = obj.optInt("snapshot_bitrate", obj.optInt("bitrate", 0)).coerceAtLeast(0),
            snapshotFavicon = firstNonBlank(obj, "snapshot_favicon", "favicon", "logo"),
        )
    }

    private fun parseCsv(
        content: String,
        out: MutableList<FavoriteStation>,
        nowUtc: String,
    ): Int {
        var invalid = 0
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
        if (lines.isEmpty()) return 0

        val delimiter = detectDelimiter(lines.first())
        val firstCols = splitCsvLine(lines.first(), delimiter)
        val headerNames = firstCols.map { it.trim().removePrefix("\uFEFF").lowercase(Locale.ROOT) }
        val hasHeader = headerNames.any {
            it in setOf("name", "url", "stream", "stream_url", "title", "station", "snapshot_name", "snapshot_url")
        }

        val colMap = HashMap<String, Int>()
        val startIdx = if (hasHeader) {
            headerNames.forEachIndexed { idx, key -> colMap.putIfAbsent(key, idx) }
            1
        } else {
            0
        }

        for (i in startIdx until lines.size) {
            val cols = splitCsvLine(lines[i], delimiter)
            fun col(vararg keys: String): String {
                for (k in keys) {
                    val idx = colMap[k]
                    if (idx != null && idx < cols.size) {
                        val v = cols[idx].trim()
                        if (v.isNotEmpty()) return v
                    }
                }
                return ""
            }

            val name: String
            val url: String
            if (hasHeader) {
                name = col("name", "station", "station_name", "title", "snapshot_name")
                url = col("url", "stream_url", "stream", "url_resolved", "snapshot_url", "link")
            } else if (cols.size >= 2 && isValidHttpUrl(cols[1])) {
                name = cols[0].trim()
                url = cols[1].trim()
            } else if (cols.isNotEmpty() && isValidHttpUrl(cols[0])) {
                url = cols[0].trim()
                name = cols.getOrNull(1)?.trim().orEmpty()
            } else {
                invalid++
                continue
            }

            if (!isValidHttpUrl(url)) {
                invalid++
                continue
            }
            val cleanName = name.ifBlank { url }
            val uuid = (if (hasHeader) col("station_uuid", "uuid", "id") else "")
                .ifBlank { deterministicUuid(normalizeStreamUrlKey(url), cleanName) }

            out.add(
                FavoriteStation(
                    stationUuid = uuid,
                    categoryId = (if (hasHeader) col("category_id") else "").ifBlank { FavoriteStation.DEFAULT_CATEGORY_ID },
                    sortOrder = i,
                    addedAtUtc = nowUtc,
                    updatedAtUtc = nowUtc,
                    snapshotName = cleanName,
                    snapshotUrl = url,
                    snapshotCountry = if (hasHeader) col("country", "snapshot_country") else "",
                    snapshotCity = if (hasHeader) col("city", "location", "snapshot_city") else "",
                    snapshotTags = if (hasHeader) col("tags", "genre", "genres", "snapshot_tags") else "",
                    snapshotLanguage = if (hasHeader) col("language", "snapshot_language") else "",
                    snapshotCodec = if (hasHeader) col("codec", "snapshot_codec") else "",
                    snapshotBitrate = (if (hasHeader) col("bitrate", "snapshot_bitrate").toIntOrNull() else null) ?: 0,
                )
            )
        }
        return invalid
    }

    private fun detectDelimiter(line: String): Char {
        val commas = line.count { it == ',' }
        val semis = line.count { it == ';' }
        val tabs = line.count { it == '\t' }
        return when {
            tabs > commas && tabs > semis -> '\t'
            semis > commas -> ';'
            else -> ','
        }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(sb.toString())
                    sb.setLength(0)
                }
                else -> sb.append(ch)
            }
            i++
        }
        result.add(sb.toString())
        return result
    }

    private fun csvEscape(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    private fun firstNonBlank(obj: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val v = obj.optString(k, "").trim()
                if (v.isNotEmpty()) return v
            }
        }
        return ""
    }

    fun deterministicUuid(normalizedUrl: String, name: String): String {
        val seed = "dwr-fav:" + normalizedUrl.ifBlank { name }.trim().lowercase(Locale.ROOT)
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(20)
        return "imp-$hex"
    }

    private fun parseXml(
        xml: String,
        categories: MutableList<FavoriteCategory>,
        candidates: MutableList<FavoriteStation>,
        nowUtc: String,
    ): Int {
        var invalidCount = 0
        try {
            val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                try { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) } catch (_: Exception) {}
            }
            val doc = factory.newDocumentBuilder().parse(xml.byteInputStream(Charsets.UTF_8))
            val root = doc.documentElement ?: return 0
            val seenCats = mutableMapOf<String, String>()

            fun getAttrOrChild(el: org.w3c.dom.Element, vararg names: String): String {
                val attrs = el.attributes
                for (n in names) {
                    for (i in 0 until attrs.length) {
                        val a = attrs.item(i)
                        if (a.nodeName.equals(n, ignoreCase = true) && !a.nodeValue.isNullOrBlank()) {
                            return a.nodeValue.trim()
                        }
                    }
                    val children = el.childNodes
                    for (i in 0 until children.length) {
                        val c = children.item(i)
                        if (c is org.w3c.dom.Element && c.tagName.equals(n, ignoreCase = true)) {
                            val txt = c.textContent?.trim().orEmpty()
                            if (txt.isNotEmpty()) return txt
                        }
                    }
                }
                return ""
            }

            fun walk(el: org.w3c.dom.Element, currentCatId: String) {
                var catId = currentCatId
                val tag = el.tagName
                if (tag.equals("Group", ignoreCase = true) ||
                    tag.equals("Folder", ignoreCase = true) ||
                    tag.equals("Category", ignoreCase = true)
                ) {
                    val title = getAttrOrChild(el, "Title", "Name")
                    if (title.isNotEmpty() &&
                        !title.equals("Favorites", ignoreCase = true) &&
                        !title.equals("Default", ignoreCase = true)
                    ) {
                        catId = seenCats.getOrPut(title.lowercase(Locale.ROOT)) {
                            val newId = "xml-" + deterministicUuid("", title).removePrefix("imp-").take(10)
                            categories.add(FavoriteCategory(id = newId, name = title, sortOrder = categories.size + 1))
                            newId
                        }
                    }
                } else if (tag.equals("Station", ignoreCase = true) ||
                    tag.equals("track", ignoreCase = true) ||
                    tag.equals("Item", ignoreCase = true) ||
                    tag.equals("Entry", ignoreCase = true)
                ) {
                    var url = getAttrOrChild(el, "URL", "Url", "StreamUrl", "Stream", "location", "href", "Address")
                    if (url.isEmpty()) {
                        val streamNodes = el.getElementsByTagName("Stream")
                        if (streamNodes.length > 0) {
                            val stEl = streamNodes.item(0) as? org.w3c.dom.Element
                            if (stEl != null) {
                                url = getAttrOrChild(stEl, "URL", "Url", "Address").ifBlank { stEl.textContent?.trim().orEmpty() }
                            }
                        }
                    }
                    if (!isValidHttpUrl(url)) {
                        if (url.isNotEmpty()) invalidCount++
                    } else {
                        val name = getAttrOrChild(el, "Name", "Title", "Caption", "StationName").ifBlank { url }
                        val bitrate = getAttrOrChild(el, "Bitrate").toIntOrNull() ?: 0
                        candidates.add(
                            FavoriteStation(
                                stationUuid = deterministicUuid(normalizeStreamUrlKey(url), name),
                                categoryId = catId,
                                sortOrder = candidates.size,
                                addedAtUtc = nowUtc,
                                updatedAtUtc = nowUtc,
                                snapshotName = name,
                                snapshotUrl = url,
                                snapshotCountry = getAttrOrChild(el, "Country"),
                                snapshotCity = getAttrOrChild(el, "City"),
                                snapshotTags = getAttrOrChild(el, "Genre", "Tags"),
                                snapshotCodec = getAttrOrChild(el, "Codec"),
                                snapshotBitrate = bitrate,
                            )
                        )
                    }
                    return
                }

                val children = el.childNodes
                for (i in 0 until children.length) {
                    val child = children.item(i)
                    if (child is org.w3c.dom.Element) {
                        walk(child, catId)
                    }
                }
            }

            walk(root, FavoriteStation.DEFAULT_CATEGORY_ID)
        } catch (_: Exception) {
            invalidCount++
        }
        return invalidCount
    }
}
