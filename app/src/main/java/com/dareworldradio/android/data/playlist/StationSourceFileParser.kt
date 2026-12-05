package com.dareworldradio.android.data.playlist

import com.dareworldradio.android.domain.search.TextNormalizer
import java.net.URI
import java.util.Locale

enum class StationSourceFormat {
    TXT,
    M3U,
    M3U8,
    PLS,
}

data class ParsedStationEntry(
    val name: String,
    val streamUrl: String,
    val sourceFormat: StationSourceFormat,
    val isHls: Boolean,
    val originalTitle: String = "",
    val sourceFileName: String = "",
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
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "pls" -> StationSourceFormat.PLS
            "m3u8" -> StationSourceFormat.M3U8
            "m3u" -> StationSourceFormat.M3U
            "txt" -> StationSourceFormat.TXT
            else -> {
                val trimmed = content.trimStart()
                when {
                    trimmed.startsWith("[playlist]", ignoreCase = true) -> StationSourceFormat.PLS
                    trimmed.contains("#EXT-X-STREAM-INF", ignoreCase = true) ||
                        trimmed.contains("#EXT-X-TARGETDURATION", ignoreCase = true) -> StationSourceFormat.M3U8
                    trimmed.startsWith("#EXTM3U", ignoreCase = true) ||
                        trimmed.contains("#EXTINF:", ignoreCase = true) -> StationSourceFormat.M3U
                    else -> StationSourceFormat.TXT
                }
            }
        }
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
            StationSourceFormat.TXT -> parseTxt(cleaned, fallbackBaseName, fileName)
        }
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

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#") || line.startsWith("//")) continue

            val urlMatch = inlineUrlRegex.find(line)
            if (urlMatch != null) {
                val url = urlMatch.groupValues[1].trim().trimEnd(',', '"', '\'')
                if (!isValidStreamUrl(url)) continue

                val prefixBeforeUrl = line.substring(0, urlMatch.range.first)
                    .trim()
                    .trimEnd(':', '-', '|', '–', '—')
                    .trim()

                val chosenName = when {
                    prefixBeforeUrl.isNotBlank() -> prefixBeforeUrl
                    pendingLabel.isNotBlank() -> pendingLabel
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
                    )
                )
                pendingLabel = ""
            } else {
                // Non-URL text line acts as label for the upcoming URL line (e.g. "Moj radio", "Kalman radio:")
                pendingLabel = line.trimEnd(':', '-', '|').trim()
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
        if (lower.startsWith("linkovi") || lower.startsWith("playlist") || lower.startsWith("stations")) {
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
