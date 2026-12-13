// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.playlist

import com.dareworldradio.android.domain.search.TextNormalizer
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale

enum class StationSourceFormat {
    TXT,
    M3U,
    M3U8,
    PLS,
    JSON,
    CSV,
}

data class ParsedStationEntry(
    val name: String,
    val streamUrl: String,
    val sourceFormat: StationSourceFormat,
    val isHls: Boolean,
    val originalTitle: String = "",
    val sourceFileName: String = "",
    val country: String = "",
    val city: String = "",
    val genre: String = "",
)

data class StationDeduplicationResult(
    val newStations: List<ParsedStationEntry>,
    val duplicateStations: List<ParsedStationEntry>,
)

/**
 * Multi-format radio station source parser supporting TXT (single and multi-station),
 * M3U, M3U8, and PLS files. Preserves original station names, extracts all valid
 * http/https stream URLs (not just the first entry), and supports duplicate detection
 * without discarding stations that may be temporarily offline.
 */
object StationSourceFileParser {

    private val plsFileRegex = Regex("^File(\\d+)\\s*=\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val plsTitleRegex = Regex("^Title(\\d+)\\s*=\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val extInfRegex = Regex("^#EXTINF\\s*:[^,]*,(.*)$", RegexOption.IGNORE_CASE)
    private val inlineUrlRegex = Regex("(https?://\\S+)", RegexOption.IGNORE_CASE)

    fun detectFormat(fileName: String, content: String): StationSourceFormat {
        val trimmed = content.removePrefix("\uFEFF").trimStart()
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        // Always detect PLS / M3U / JSON by actual content signature first when ambiguous (e.g. PLS saved as .txt or extensionless)
        if (trimmed.startsWith("[playlist]", ignoreCase = true) ||
            (trimmed.contains("File1=", ignoreCase = true) && trimmed.contains("NumberOfEntries=", ignoreCase = true))
        ) {
            return StationSourceFormat.PLS
        }
        if (trimmed.contains("#EXT-X-STREAM-INF", ignoreCase = true) ||
            trimmed.contains("#EXT-X-TARGETDURATION", ignoreCase = true)
        ) {
            return StationSourceFormat.M3U8
        }
        if (trimmed.startsWith("#EXTM3U", ignoreCase = true) ||
            trimmed.contains("#EXTINF:", ignoreCase = true)
        ) {
            return StationSourceFormat.M3U
        }
        return when (ext) {
            "pls" -> StationSourceFormat.PLS
            "m3u8" -> StationSourceFormat.M3U8
            "m3u" -> StationSourceFormat.M3U
            "json" -> StationSourceFormat.JSON
            "csv" -> StationSourceFormat.CSV
            "txt" -> if (looksLikeCsv(trimmed)) StationSourceFormat.CSV else StationSourceFormat.TXT
            else -> {
                when {
                    trimmed.startsWith("[") || trimmed.startsWith("{") -> StationSourceFormat.JSON
                    looksLikeCsv(trimmed) -> StationSourceFormat.CSV
                    else -> StationSourceFormat.TXT
                }
            }
        }
    }

    private fun looksLikeCsv(trimmed: String): Boolean {
        val firstLine = trimmed.lineSequence().firstOrNull()?.lowercase(Locale.ROOT) ?: return false
        return (firstLine.contains(',') || firstLine.contains(';')) &&
            (firstLine.contains("url") || firstLine.contains("stream")) &&
            (firstLine.contains("name") || firstLine.contains("naziv") || firstLine.contains("station"))
    }

    fun parse(content: String, fileName: String = ""): List<ParsedStationEntry> {
        val cleaned = content.removePrefix("\uFEFF")
        if (cleaned.isBlank()) return emptyList()

        val format = detectFormat(fileName, cleaned)
        val fallbackBaseName = deriveFallbackNameFromFileName(fileName)

        return when (format) {
            StationSourceFormat.PLS -> parsePls(cleaned, fallbackBaseName, fileName)
            StationSourceFormat.M3U,
            StationSourceFormat.M3U8 -> parseM3u(cleaned, format, fallbackBaseName, fileName)
            StationSourceFormat.JSON -> parseJson(cleaned, fileName)
            StationSourceFormat.CSV -> parseCsv(cleaned, fileName)
            StationSourceFormat.TXT -> parseTxt(cleaned, fallbackBaseName, fileName)
        }
    }

    private fun parseJson(content: String, fileName: String): List<ParsedStationEntry> {
        val trimmed = content.trim()
        val arr: JSONArray = runCatching {
            if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("stations")
                    ?: root.optJSONArray("favorites")
                    ?: root.optJSONArray("upsert_stations")
                    ?: root.optJSONArray("items")
                    ?: JSONArray().apply { put(root) }
            }
        }.getOrElse { return emptyList() }

        val entries = mutableListOf<ParsedStationEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = listOf("url_resolved", "streamUrl", "stream_url", "snapshotUrl", "snapshot_url", "url")
                .firstNotNullOfOrNull { key -> obj.optString(key, "").trim().takeIf { it.isNotEmpty() } }
                ?: continue
            if (!isValidStreamUrl(url)) continue
            val name = listOf("name", "snapshotName", "snapshot_name", "stationName", "title")
                .firstNotNullOfOrNull { key -> obj.optString(key, "").trim().takeIf { it.isNotEmpty() } }
                ?: deriveNameFromUrl(url)
            val country = listOf("country", "snapshotCountry", "snapshot_country")
                .firstNotNullOfOrNull { key -> obj.optString(key, "").trim().takeIf { it.isNotEmpty() } }
                .orEmpty()
            val city = listOf("city", "snapshotCity", "snapshot_city")
                .firstNotNullOfOrNull { key -> obj.optString(key, "").trim().takeIf { it.isNotEmpty() } }
                .orEmpty()
            val genre = listOf("genre", "tags", "snapshotTags", "snapshot_tags")
                .firstNotNullOfOrNull { key -> obj.optString(key, "").trim().takeIf { it.isNotEmpty() } }
                .orEmpty()
            entries.add(
                ParsedStationEntry(
                    name = name,
                    streamUrl = url,
                    sourceFormat = StationSourceFormat.JSON,
                    isHls = isHlsUrl(url),
                    originalTitle = name,
                    sourceFileName = fileName,
                    country = country,
                    city = city,
                    genre = genre,
                )
            )
        }
        return deduplicateWithinBatch(entries)
    }

    private fun parseCsv(content: String, fileName: String): List<ParsedStationEntry> {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return emptyList()
        val delimiter = if (lines.first().count { it == ';' } > lines.first().count { it == ',' }) ';' else ','
        val firstCells = splitCsvRow(lines.first(), delimiter).map { it.lowercase(Locale.ROOT) }
        val hasHeader = firstCells.any { it.contains("url") || it.contains("stream") || it.contains("name") || it.contains("naziv") }
        val nameCol = firstCells.indexOfFirst { it.contains("name") || it.contains("naziv") || it.contains("station") }
        val urlCol = firstCells.indexOfFirst { it.contains("url") || it.contains("stream") }
        val countryCol = firstCells.indexOfFirst { it.contains("country") || it.contains("drzav") || it.contains("držav") }
        val cityCol = firstCells.indexOfFirst { it.contains("city") || it.contains("grad") }
        val genreCol = firstCells.indexOfFirst { it.contains("genre") || it.contains("tag") || it.contains("zanr") || it.contains("žanr") }

        val dataLines = if (hasHeader) lines.drop(1) else lines
        val entries = mutableListOf<ParsedStationEntry>()
        for (line in dataLines) {
            val cells = splitCsvRow(line, delimiter)
            if (cells.isEmpty()) continue
            val url = if (urlCol in cells.indices) {
                cells[urlCol].trim()
            } else {
                cells.firstOrNull { isValidStreamUrl(it) }?.trim().orEmpty()
            }
            if (!isValidStreamUrl(url)) continue
            val name = if (nameCol in cells.indices && cells[nameCol].isNotBlank()) {
                cells[nameCol].trim()
            } else {
                cells.firstOrNull { !isValidStreamUrl(it) && it.isNotBlank() }?.trim() ?: deriveNameFromUrl(url)
            }
            val country = if (countryCol in cells.indices) cells[countryCol].trim() else ""
            val city = if (cityCol in cells.indices) cells[cityCol].trim() else ""
            val genre = if (genreCol in cells.indices) cells[genreCol].trim() else ""
            entries.add(
                ParsedStationEntry(
                    name = name,
                    streamUrl = url,
                    sourceFormat = StationSourceFormat.CSV,
                    isHls = isHlsUrl(url),
                    originalTitle = name,
                    sourceFileName = fileName,
                    country = country,
                    city = city,
                    genre = genre,
                )
            )
        }
        return deduplicateWithinBatch(entries)
    }

    private fun splitCsvRow(line: String, delimiter: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    out.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString().trim())
        return out
    }

    private fun parsePls(
        content: String,
        fallbackBaseName: String,
        fileName: String,
    ): List<ParsedStationEntry> {
        val files = linkedMapOf<Int, String>()
        val titles = hashMapOf<Int, String>()

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            plsFileRegex.matchEntire(line)?.let { m ->
                val idx = m.groupValues[1].toIntOrNull() ?: return@let
                val url = m.groupValues[2].trim()
                if (isValidStreamUrl(url)) {
                    files[idx] = url
                }
            }
            plsTitleRegex.matchEntire(line)?.let { m ->
                val idx = m.groupValues[1].toIntOrNull() ?: return@let
                val title = m.groupValues[2].trim()
                if (title.isNotEmpty()) {
                    titles[idx] = title
                }
            }
        }

        val entries = mutableListOf<ParsedStationEntry>()
        val sortedKeys = files.keys.sorted()
        for (idx in sortedKeys) {
            val url = files[idx] ?: continue
            val rawTitle = titles[idx].orEmpty()
            val resolvedName = when {
                fallbackBaseName.isNotBlank() && sortedKeys.size == 1 -> fallbackBaseName
                rawTitle.isNotBlank() -> rawTitle
                fallbackBaseName.isNotBlank() -> "$fallbackBaseName #$idx"
                else -> deriveNameFromUrl(url)
            }
            entries.add(
                ParsedStationEntry(
                    name = resolvedName,
                    streamUrl = url,
                    sourceFormat = StationSourceFormat.PLS,
                    isHls = isHlsUrl(url),
                    originalTitle = rawTitle,
                    sourceFileName = fileName,
                )
            )
        }
        return deduplicateWithinBatch(entries)
    }

    private fun parseM3u(
        content: String,
        format: StationSourceFormat,
        fallbackBaseName: String,
        fileName: String,
    ): List<ParsedStationEntry> {
        val entries = mutableListOf<ParsedStationEntry>()
        var pendingTitle = ""

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#")) {
                extInfRegex.matchEntire(line)?.let { m ->
                    pendingTitle = m.groupValues[1].trim()
                }
                continue
            }

            if (isValidStreamUrl(line)) {
                val url = line
                entries.add(
                    ParsedStationEntry(
                        name = pendingTitle.ifBlank { deriveNameFromUrl(url) },
                        streamUrl = url,
                        sourceFormat = if (isHlsUrl(url)) StationSourceFormat.M3U8 else format,
                        isHls = isHlsUrl(url),
                        originalTitle = pendingTitle,
                        sourceFileName = fileName,
                    )
                )
                pendingTitle = ""
            }
        }

        // If a single-entry M3U file has a meaningful filename (e.g. "Belami Radio Niš.m3u"),
        // preserve that friendly name while retaining the #EXTINF title in originalTitle.
        val normalizedEntries = if (entries.size == 1 && fallbackBaseName.isNotBlank()) {
            val only = entries[0]
            listOf(only.copy(name = fallbackBaseName))
        } else {
            entries
        }
        return deduplicateWithinBatch(normalizedEntries)
    }

    private fun parseTxt(
        content: String,
        fallbackBaseName: String,
        fileName: String,
    ): List<ParsedStationEntry> {
        val entries = mutableListOf<ParsedStationEntry>()
        var pendingLabel = ""
        var pendingCountry = ""
        var pendingCity = ""
        var pendingGenre = ""
        var blankLinesSinceLabel = 0

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                blankLinesSinceLabel++
                // Allow 1 blank line between label and URL (e.g. "Kalman radio:\n\nhttp://..."),
                // but reset stale headers after multiple blank lines.
                if (blankLinesSinceLabel >= 2) {
                    pendingLabel = ""
                    pendingCountry = ""
                    pendingCity = ""
                    pendingGenre = ""
                }
                continue
            }
            if (line.startsWith("#") || line.startsWith("//") || line.startsWith(";")) continue

            val matches = inlineUrlRegex.findAll(line).toList()
            if (matches.isNotEmpty()) {
                for (urlMatch in matches) {
                    val url = urlMatch.groupValues[1].trim().trimEnd(',', '"', '\'', ')', ']', '>', ';')
                    if (!isValidStreamUrl(url)) continue

                    var prefixBeforeUrl = line.substring(0, urlMatch.range.first)
                        .trim()
                        .trimEnd(':', '-', '|', '–', '—', '=', '\t', ',')
                        .trim()
                    val suffixAfterUrl = line.substring(urlMatch.range.last + 1)
                        .trim()
                        .trimStart(':', '-', '|', '–', '—', '=', '\t', ',')
                        .trim()

                    // Handle key-value labels like "URL: http://..." or "Stream: http://..."
                    if (isGenericUrlKey(prefixBeforeUrl)) {
                        prefixBeforeUrl = ""
                    }

                    // Parse optional structured pipe/tab metadata: "Name | URL | Country | City | Genre"
                    var entryCountry = pendingCountry
                    var entryCity = pendingCity
                    var entryGenre = pendingGenre
                    var trailingName = ""
                    if (suffixAfterUrl.isNotBlank() && matches.size == 1) {
                        val extraParts = suffixAfterUrl.split('|', '\t').map { it.trim() }.filter { it.isNotEmpty() }
                        if (prefixBeforeUrl.isBlank() && pendingLabel.isBlank() && extraParts.isNotEmpty()) {
                            // Pattern: "http://... - Station Name" or "http://... | Station Name | Country | City"
                            trailingName = extraParts[0]
                            if (extraParts.size >= 2) entryCountry = extraParts[1]
                            if (extraParts.size >= 3) entryCity = extraParts[2]
                            if (extraParts.size >= 4) entryGenre = extraParts[3]
                        } else if (extraParts.isNotEmpty()) {
                            if (entryCountry.isBlank()) entryCountry = extraParts[0]
                            if (extraParts.size >= 2 && entryCity.isBlank()) entryCity = extraParts[1]
                            if (extraParts.size >= 3 && entryGenre.isBlank()) entryGenre = extraParts[2]
                        }
                    }

                    val chosenName = when {
                        prefixBeforeUrl.isNotBlank() && matches.size == 1 -> prefixBeforeUrl
                        pendingLabel.isNotBlank() && matches.size == 1 -> pendingLabel
                        trailingName.isNotBlank() -> trailingName
                        else -> ""
                    }

                    entries.add(
                        ParsedStationEntry(
                            name = chosenName,
                            streamUrl = url,
                            sourceFormat = if (isHlsUrl(url)) StationSourceFormat.M3U8 else StationSourceFormat.TXT,
                            isHls = isHlsUrl(url),
                            originalTitle = chosenName,
                            sourceFileName = fileName,
                            country = entryCountry,
                            city = entryCity,
                            genre = entryGenre,
                        )
                    )
                }
                pendingLabel = ""
                pendingCountry = ""
                pendingCity = ""
                pendingGenre = ""
                blankLinesSinceLabel = 0
            } else {
                // Handle structured key-value lines (Name: ..., Country: ..., City: ..., Genre: ...)
                val colonIdx = line.indexOf(':')
                val eqIdx = line.indexOf('=')
                val sepIdx = when {
                    colonIdx > 0 && (eqIdx < 0 || colonIdx < eqIdx) -> colonIdx
                    eqIdx > 0 -> eqIdx
                    else -> -1
                }
                if (sepIdx in 1..20) {
                    val key = line.substring(0, sepIdx).trim().lowercase(Locale.ROOT)
                    val value = line.substring(sepIdx + 1).trim()
                    when (key) {
                        "name", "naziv", "station", "stanica", "title", "radio" -> {
                            if (value.isNotBlank()) pendingLabel = value
                            blankLinesSinceLabel = 0
                            continue
                        }
                        "country", "drzava", "država" -> {
                            pendingCountry = value
                            blankLinesSinceLabel = 0
                            continue
                        }
                        "city", "grad" -> {
                            pendingCity = value
                            blankLinesSinceLabel = 0
                            continue
                        }
                        "genre", "zanr", "žanr", "tags", "category", "kategorija" -> {
                            pendingGenre = value
                            blankLinesSinceLabel = 0
                            continue
                        }
                    }
                }
                // Non-URL text line acts as label for the upcoming URL line (e.g. "Moj radio", "Kalman radio:")
                pendingLabel = line.trimEnd(':', '-', '|', '=').trim()
                blankLinesSinceLabel = 0
            }
        }

        val finalized = entries.map { entry ->
            val resolvedName = when {
                entry.name.isNotBlank() -> entry.name
                entries.size == 1 && fallbackBaseName.isNotBlank() -> fallbackBaseName
                else -> deriveNameFromUrl(entry.streamUrl)
            }
            entry.copy(name = resolvedName)
        }
        return deduplicateWithinBatch(finalized)
    }

    private fun isGenericUrlKey(text: String): Boolean {
        val lower = text.trim().lowercase(Locale.ROOT)
        return lower in setOf("url", "stream", "strim", "link", "stream_url", "stream url", "adresa", "address", "file", "file1")
    }

    /**
     * Decodes raw file bytes with BOM / UTF-8 / Windows-1250 fallback so Serbian/Croatian/Bosnian
     * diacritics in legacy .pls and .txt files are never garbled.
     */
    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
        }
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        return runCatching {
            utf8Decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        }.getOrElse {
            runCatching { String(bytes, java.nio.charset.Charset.forName("windows-1250")) }
                .getOrElse { String(bytes, Charsets.ISO_8859_1) }
        }
    }

    /**
     * Filters out stations that already exist in [existingUrls] or match [existingNormalizedNames]
     * (using normalized URL and normalized station name comparisons) while preserving all new entries.
     */
    fun filterDuplicates(
        candidates: List<ParsedStationEntry>,
        existingUrls: Collection<String>,
        existingNames: Collection<String> = emptyList(),
    ): StationDeduplicationResult {
        val seenUrls = existingUrls.map { normalizeStreamUrl(it) }.filter { it.isNotEmpty() }.toMutableSet()
        val seenNames = existingNames.map { TextNormalizer.normalize(it) }.filter { it.isNotEmpty() }.toMutableSet()

        val added = mutableListOf<ParsedStationEntry>()
        val duplicates = mutableListOf<ParsedStationEntry>()

        for (entry in candidates) {
            val normUrl = normalizeStreamUrl(entry.streamUrl)
            val normName = TextNormalizer.normalize(entry.name)
            val isDupUrl = normUrl.isNotEmpty() && seenUrls.contains(normUrl)
            val isDupName = normName.isNotEmpty() && seenNames.contains(normName)

            if (isDupUrl || isDupName) {
                duplicates.add(entry)
            } else {
                if (normUrl.isNotEmpty()) seenUrls.add(normUrl)
                if (normName.isNotEmpty()) seenNames.add(normName)
                added.add(entry)
            }
        }
        return StationDeduplicationResult(newStations = added, duplicateStations = duplicates)
    }

    fun isValidStreamUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.length < 10) return false
        val lower = clean.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        return runCatching {
            val uri = URI(clean)
            !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun isHlsUrl(url: String): Boolean =
        url.substringBefore('?').lowercase(Locale.ROOT).endsWith(".m3u8")

    /**
     * Normalizes stream URLs for duplicate comparison (ignores http vs https scheme differences
     * and trailing slash differences, and maps BH Telecom alias host to its canonical stream path).
     */
    fun normalizeStreamUrl(url: String): String {
        val clean = url.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return ""
        val withoutScheme = clean.removePrefix("https://").removePrefix("http://")
        val canonicalHost = withoutScheme.replace("webtvstream.bhtelecom.ba/", "195.222.59.146/")
        return canonicalHost.trimEnd('/')
    }

    private fun deduplicateWithinBatch(entries: List<ParsedStationEntry>): List<ParsedStationEntry> {
        val seen = HashSet<String>()
        val out = ArrayList<ParsedStationEntry>(entries.size)
        for (entry in entries) {
            val key = normalizeStreamUrl(entry.streamUrl)
            if (key.isNotEmpty() && seen.add(key)) {
                out.add(entry)
            }
        }
        return out
    }

    private fun deriveFallbackNameFromFileName(fileName: String): String {
        if (fileName.isBlank()) return ""
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.')
            .trim()
        if (base.isEmpty()) return ""
        val lower = base.lowercase(Locale.ROOT)
        // Generic container file names shouldn't overwrite parsed individual names
        if (lower.startsWith("linkovi") ||
            lower.startsWith("playlist") ||
            lower.startsWith("stations") ||
            lower == "listen" ||
            lower == "stream" ||
            lower == "radio" ||
            lower == "favorites" ||
            lower == "omiljene" ||
            lower == "export" ||
            lower == "import"
        ) {
            return ""
        }
        return base
    }

    private fun deriveNameFromUrl(url: String): String {
        val pathSegment = url.substringBefore('?').trimEnd('/').substringAfterLast('/')
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
        return if (pathSegment.length >= 3 && !pathSegment.all { it.isDigit() || it == ';' }) {
            pathSegment.split(' ').filter { it.isNotBlank() }
                .joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }
        } else {
            runCatching { URI(url).host.orEmpty() }.getOrDefault(url)
        }
    }
}
