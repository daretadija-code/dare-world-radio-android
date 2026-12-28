// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.model

import androidx.compose.runtime.Immutable

/**
 * Core radio station model schema-compatible with Dare World Radio 2.8.x
 * (canonical [stationUuid] primary key shared across Windows & Android).
 */
@Immutable
data class RadioStation(
    val stationUuid: String,
    val name: String,
    val streamUrl: String,
    val resolvedUrl: String = "",
    val homepage: String = "",
    val favicon: String = "",
    val country: String = "",
    val countryCode: String = "",
    val continent: String = "",
    val state: String = "",
    val city: String = "",
    val tags: String = "",
    val language: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val votes: Int = 0,
    val clickCount: Int = 0,
    val isHls: Boolean = false,
    val isCustom: Boolean = false,
    val categories: String = "",
    val source: String = "radio-browser.info",
    val addedAtUtc: String = "",
    val description: String = "",
    val frequency: String = "",
    val sources: String = "",
    val lastCheckedUtc: String = "",
    val healthStatus: String = "unknown",
    val backupUrl1: String = "",
    val backupUrl2: String = "",
    val sampleRate: Int = 0,
    val channels: Int = 0,
    val streamHealthCategory: String = "",
) {
    val effectiveStreamUrl: String
        get() = resolvedUrl.ifBlank { streamUrl }

    /**
     * Ordered unique stream URLs with their slot index (0 = primary, 1 = backup 1, 2 = backup 2)
     * for controlled failover without infinite loops or duplicate retries.
     */
    fun orderedFallbackUrls(): List<Pair<String, Int>> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<Pair<String, Int>>(4)
        fun addCandidate(raw: String, slot: Int) {
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty() &&
                (trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)) &&
                seen.add(trimmed.lowercase())
            ) {
                result.add(trimmed to slot)
            }
        }
        addCandidate(resolvedUrl, 0)
        addCandidate(streamUrl, 0)
        addCandidate(backupUrl1, 1)
        addCandidate(backupUrl2, 2)
        return result
    }

    val subtitle: String by lazy(LazyThreadSafetyMode.NONE) {
        buildSubtitle()
    }

    private val verboseAccessibleDesc: String by lazy(LazyThreadSafetyMode.NONE) {
        listOfNotNull(
            name,
            city.takeIf { it.isNotBlank() },
            country.takeIf { it.isNotBlank() },
            tags.split(',').take(2).map { it.trim() }.filter { it.isNotBlank() }
                .takeIf { it.isNotEmpty() }?.joinToString(", "),
            language.split(',').firstOrNull()?.trim()?.takeIf { it.isNotBlank() },
            codec.takeIf { it.isNotBlank() }?.uppercase()?.let { c ->
                if (bitrate > 0) "$c $bitrate kbps" else c
            },
        ).joinToString(", ")
    }

    private val conciseAccessibleDesc: String by lazy(LazyThreadSafetyMode.NONE) {
        listOfNotNull(
            name,
            country.takeIf { it.isNotBlank() },
        ).joinToString(", ")
    }

    private fun buildSubtitle(): String = listOfNotNull(
        city.takeIf { it.isNotBlank() },
        country.takeIf { it.isNotBlank() },
        tags.split(',').firstOrNull()?.trim()?.takeIf { it.isNotBlank() },
        language.split(',').firstOrNull()?.trim()?.takeIf { it.isNotBlank() },
        codec.takeIf { it.isNotBlank() }?.uppercase()?.let { c ->
            if (bitrate > 0) "$c ${bitrate}kbps" else c
        },
    ).joinToString(" • ")

    fun accessibleDescription(verbose: Boolean): String =
        if (verbose) verboseAccessibleDesc else conciseAccessibleDesc
}

@Immutable
data class FacetItem(
    val key: String,
    val label: String,
    val count: Int,
    val countryCode: String = "",
)

@Immutable
data class CatalogStats(
    val totalStations: Int = 0,
    val continentCount: Int = 0,
    val countryCount: Int = 0,
    val cityCount: Int = 0,
    val catalogVersion: String = "3.0.0",
)

data class CatalogManifest(
    val catalogVersion: String,
    val generatedAtUtc: String,
    val stationCount: Int,
    val continentCount: Int,
    val countryCount: Int,
    val cityCount: Int,
    val dbSizeBytes: Long,
    val dbSha256: String,
    val gzipSizeBytes: Long,
    val gzipSha256: String,
    val downloadUrl: String = "",
    val jsonSizeBytes: Long = 0L,
    val jsonGzSizeBytes: Long = 0L,
    val jsonSha256: String = "",
    val jsonGzSha256: String = "",
    val jsonUrl: String = "",
    val jsonFallbackUrl: String = "",
)

enum class StationSortOrder {
    POPULARITY,
    NAME_ASC,
}

data class BrowseFilter(
    val continent: String? = null,
    val country: String? = null,
    val city: String? = null,
    val genre: String? = null,
    val category: String? = null,
    val exYuOnly: Boolean = false,
    val worldOnly: Boolean = false,
    val diasporaOnly: Boolean = false,
    val xyuGroupExpanded: Boolean = false,
    val recentlyAddedOnly: Boolean = false,
    val sortOrder: StationSortOrder = StationSortOrder.POPULARITY,
) {
    val isEmpty: Boolean
        get() = continent == null &&
            country == null &&
            city == null &&
            genre == null &&
            category == null &&
            !exYuOnly &&
            !worldOnly &&
            !diasporaOnly &&
            !xyuGroupExpanded &&
            !recentlyAddedOnly
}

enum class CatalogScope {
    ALL,
    DOMESTIC_ONLY,
    WORLD_ONLY;

    companion object {
        fun fromName(name: String?): CatalogScope =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ALL
    }
}

enum class RecordingMode {
    SINGLE_FILE,
    SPLIT_BY_TRACK;

    companion object {
        fun fromName(name: String?): RecordingMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SINGLE_FILE
    }
}

enum class RecordingFormat(val extension: String, val mimeType: String) {
    AUTO(".mp3", "audio/mpeg"),
    MP3(".mp3", "audio/mpeg"),
    AAC(".aac", "audio/aac"),
    OGG(".ogg", "audio/ogg"),
    OPUS(".opus", "audio/ogg"),
    FLAC(".flac", "audio/flac"),
    WAV(".wav", "audio/wav");

    companion object {
        fun fromName(name: String?): RecordingFormat =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MP3
    }
}

enum class RecordingQuality(val bitrateKbps: Int) {
    ORIGINAL(0),
    LOW_64(64),
    STANDARD_128(128),
    HIGH_192(192),
    ULTRA_320(320);

    companion object {
        fun fromName(name: String?): RecordingQuality =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: STANDARD_128
    }
}

enum class RecordingStatus {
    IDLE,
    CONNECTING,
    RECORDING,
    PAUSED,
    RECONNECTING,
    STOPPING,
    ERROR,
}

enum class FavoriteSortMode {
    ADDED_NEWEST_FIRST,
    ADDED_OLDEST_FIRST,
    NAME_ASC,
    NAME_DESC,
    MANUAL;

    companion object {
        fun fromName(name: String?): FavoriteSortMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ADDED_NEWEST_FIRST
    }
}

enum class AudioOutputMode {
    STEREO,
    MONO;

    companion object {
        fun fromName(name: String?): AudioOutputMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: STEREO
    }
}

/**
 * 18 built-in 10-band equalizer presets (31 Hz .. 16 kHz) matching Windows Dare World Radio 3.1.0,
 * plus [CUSTOM] for manual adjustments or user-named saved profiles.
 */
enum class EqualizerPreset(
    val bandsDb: List<Float>,
    val preampDb: Float = 0f,
) {
    NORMAL(listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 0f),
    POP(listOf(-1f, 1f, 3f, 4f, 3f, 0f, -1f, 1f, 2f, 3f), 0f),
    ROCK(listOf(4f, 3f, 2f, 0f, -1f, 0f, 2f, 3f, 4f, 4f), 0f),
    JAZZ(listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f), 0f),
    CLASSICAL(listOf(3f, 2f, 1f, 0f, 0f, 0f, 1f, 2f, 3f, 4f), 0f),
    DANCE(listOf(5f, 4f, 2f, 0f, 0f, 1f, 3f, 3f, 2f, 1f), 0f),
    ELECTRONIC(listOf(5f, 4f, 1f, 0f, -2f, 1f, 2f, 3f, 4f, 4f), 0f),
    HIP_HOP(listOf(6f, 5f, 3f, 1f, -1f, -1f, 1f, 1f, 2f, 3f), 0f),
    BASS_BOOST(listOf(7f, 6f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f), -1f),
    DEEP_BASS(listOf(9f, 7f, 5f, 2f, 0f, -1f, -1f, 0f, 0f, 1f), -2f),
    VOCAL(listOf(-2f, -2f, -1f, 2f, 4f, 4f, 3f, 1f, 0f, -1f), 1f),
    TREBLE_BOOST(listOf(0f, 0f, 0f, 0f, 0f, 1f, 3f, 5f, 7f, 8f), -1f),
    ACOUSTIC(listOf(3f, 2f, 1f, 1f, 2f, 1f, 2f, 3f, 2f, 1f), 0f),
    PODCAST(listOf(-3f, -2f, 0f, 2f, 4f, 4f, 3f, 2f, 0f, -2f), 1f),
    SPEECH(listOf(-4f, -3f, -1f, 2f, 5f, 5f, 4f, 2f, -1f, -3f), 2f),
    RADIO(listOf(-1f, 1f, 2f, 2f, 1f, 1f, 2f, 2f, 1f, 0f), 0f),
    SOFT(listOf(2f, 1f, 0f, -1f, 0f, 1f, 2f, 1f, 0f, -1f), 0f),
    LOUDNESS(listOf(5f, 4f, 1f, 0f, -1f, 0f, 1f, 3f, 5f, 4f), 1f),
    CUSTOM(listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 0f);

    companion object {
        const val BAND_COUNT: Int = 10
        val BAND_LABELS: List<String> = listOf(
            "31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz",
            "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz",
        )
        val BAND_FREQUENCIES_HZ: FloatArray = floatArrayOf(
            31f, 62f, 125f, 250f, 500f,
            1000f, 2000f, 4000f, 8000f, 16000f,
        )
        val BUILT_IN: List<EqualizerPreset> = entries.filter { it != CUSTOM }

        fun fromName(name: String?): EqualizerPreset =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

@Immutable
data class CustomEqualizerProfile(
    val name: String,
    val bandsDb: List<Float> = List(EqualizerPreset.BAND_COUNT) { 0f },
    val preampDb: Float = 0f,
    val bassDb: Float = 0f,
    val midDb: Float = 0f,
    val trebleDb: Float = 0f,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 40,
    val virtualSurroundEnabled: Boolean = false,
    val virtualSurroundStrength: Int = 40,
    val loudnessEnabled: Boolean = false,
    val loudnessStrength: Int = 35,
    val balance: Int = 0,
    val outputMode: AudioOutputMode = AudioOutputMode.STEREO,
) {
    companion object {
        fun ensureTenBands(source: List<Float>): List<Float> =
            List(EqualizerPreset.BAND_COUNT) { idx ->
                (source.getOrNull(idx) ?: 0f).coerceIn(-12f, 12f)
            }

        fun encodeListToJson(profiles: List<CustomEqualizerProfile>): String {
            val arr = org.json.JSONArray()
            profiles.forEach { p ->
                val obj = org.json.JSONObject()
                obj.put("name", p.name)
                val bandsArr = org.json.JSONArray()
                ensureTenBands(p.bandsDb).forEach { bandsArr.put(it.toDouble()) }
                obj.put("bandsDb", bandsArr)
                obj.put("preampDb", p.preampDb.toDouble())
                obj.put("bassDb", p.bassDb.toDouble())
                obj.put("midDb", p.midDb.toDouble())
                obj.put("trebleDb", p.trebleDb.toDouble())
                obj.put("bassBoostEnabled", p.bassBoostEnabled)
                obj.put("bassBoostStrength", p.bassBoostStrength)
                obj.put("virtualSurroundEnabled", p.virtualSurroundEnabled)
                obj.put("virtualSurroundStrength", p.virtualSurroundStrength)
                obj.put("loudnessEnabled", p.loudnessEnabled)
                obj.put("loudnessStrength", p.loudnessStrength)
                obj.put("balance", p.balance)
                obj.put("outputMode", p.outputMode.name)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeListFromJson(json: String?): List<CustomEqualizerProfile> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = org.json.JSONArray(json)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "").trim()
                        if (name.isEmpty()) continue
                        val bandsArr = obj.optJSONArray("bandsDb")
                        val bands = List(EqualizerPreset.BAND_COUNT) { idx ->
                            (bandsArr?.optDouble(idx, 0.0) ?: 0.0).toFloat().coerceIn(-12f, 12f)
                        }
                        add(
                            CustomEqualizerProfile(
                                name = name,
                                bandsDb = bands,
                                preampDb = obj.optDouble("preampDb", 0.0).toFloat().coerceIn(-12f, 12f),
                                bassDb = obj.optDouble("bassDb", 0.0).toFloat().coerceIn(-12f, 12f),
                                midDb = obj.optDouble("midDb", 0.0).toFloat().coerceIn(-12f, 12f),
                                trebleDb = obj.optDouble("trebleDb", 0.0).toFloat().coerceIn(-12f, 12f),
                                bassBoostEnabled = obj.optBoolean("bassBoostEnabled", false),
                                bassBoostStrength = obj.optInt("bassBoostStrength", 40).coerceIn(0, 100),
                                virtualSurroundEnabled = obj.optBoolean("virtualSurroundEnabled", false),
                                virtualSurroundStrength = obj.optInt("virtualSurroundStrength", 40).coerceIn(0, 100),
                                loudnessEnabled = obj.optBoolean("loudnessEnabled", false),
                                loudnessStrength = obj.optInt("loudnessStrength", 35).coerceIn(0, 100),
                                balance = obj.optInt("balance", 0).coerceIn(-100, 100),
                                outputMode = AudioOutputMode.fromName(obj.optString("outputMode", "STEREO")),
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

@Immutable
data class AudioEffectCapabilities(
    val supportsTenBandEq: Boolean = true,
    val supportsBassBoost: Boolean = true,
    val supportsVirtualSurround: Boolean = true,
    val supportsLoudness: Boolean = true,
    val backendName: String = "DynamicsProcessing",
)

enum class SearchScope {
    ALL,
    NAME,
    COUNTRY,
    CITY,
    GENRE,
}

/**
 * Favorite station persisted with snapshot fields so it stays playable and
 * sync-ready across Windows and Android via [stationUuid].
 */
@Immutable
data class FavoriteStation(
    val stationUuid: String,
    val categoryId: String = DEFAULT_CATEGORY_ID,
    val sortOrder: Int = 0,
    val addedAtUtc: String,
    val updatedAtUtc: String = addedAtUtc,
    val snapshotName: String,
    val snapshotUrl: String,
    val snapshotCountry: String = "",
    val snapshotCity: String = "",
    val snapshotTags: String = "",
    val snapshotLanguage: String = "",
    val snapshotCodec: String = "",
    val snapshotBitrate: Int = 0,
    val snapshotFavicon: String = "",
    val backupUrl1: String = "",
    val backupUrl2: String = "",
    val isMissingFromCatalog: Boolean = false,
) {
    fun toRadioStation(): RadioStation = RadioStation(
        stationUuid = stationUuid,
        name = snapshotName,
        streamUrl = snapshotUrl,
        favicon = snapshotFavicon,
        country = snapshotCountry,
        city = snapshotCity,
        tags = snapshotTags,
        language = snapshotLanguage,
        codec = snapshotCodec,
        bitrate = snapshotBitrate,
        backupUrl1 = backupUrl1,
        backupUrl2 = backupUrl2,
    )

    companion object {
        const val DEFAULT_CATEGORY_ID = "default"

        fun fromStation(
            station: RadioStation,
            addedAtUtc: String,
            categoryId: String = DEFAULT_CATEGORY_ID,
            sortOrder: Int = 0,
        ): FavoriteStation = FavoriteStation(
            stationUuid = station.stationUuid,
            categoryId = categoryId,
            sortOrder = sortOrder,
            addedAtUtc = addedAtUtc,
            updatedAtUtc = addedAtUtc,
            snapshotName = station.name,
            snapshotUrl = station.effectiveStreamUrl,
            snapshotCountry = station.country,
            snapshotCity = station.city,
            snapshotTags = station.tags,
            snapshotLanguage = station.language,
            snapshotCodec = station.codec,
            snapshotBitrate = station.bitrate,
            snapshotFavicon = station.favicon,
        )
    }
}

@Immutable
data class FavoriteCategory(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
)

@Immutable
data class DeletedFavoriteEntry(
    val id: Long = 0L,
    val stationUuid: String,
    val categoryId: String = FavoriteStation.DEFAULT_CATEGORY_ID,
    val snapshotName: String,
    val snapshotUrl: String,
    val snapshotCountry: String = "",
    val snapshotCity: String = "",
    val snapshotTags: String = "",
    val snapshotLanguage: String = "",
    val snapshotCodec: String = "",
    val snapshotBitrate: Int = 0,
    val snapshotFavicon: String = "",
    val deletedAtUtc: String,
) {
    fun toFavoriteStation(restoredAtUtc: String): FavoriteStation = FavoriteStation(
        stationUuid = stationUuid,
        categoryId = categoryId.ifBlank { FavoriteStation.DEFAULT_CATEGORY_ID },
        sortOrder = 0,
        addedAtUtc = restoredAtUtc,
        updatedAtUtc = restoredAtUtc,
        snapshotName = snapshotName,
        snapshotUrl = snapshotUrl,
        snapshotCountry = snapshotCountry,
        snapshotCity = snapshotCity,
        snapshotTags = snapshotTags,
        snapshotLanguage = snapshotLanguage,
        snapshotCodec = snapshotCodec,
        snapshotBitrate = snapshotBitrate,
        snapshotFavicon = snapshotFavicon,
    )
}

@Immutable
data class RecentStationEntry(
    val id: Long = 0L,
    val stationUuid: String,
    val stationName: String,
    val country: String = "",
    val city: String = "",
    val streamUrl: String,
    val tags: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val favicon: String = "",
    val playedAtUtc: String,
) {
    fun toRadioStation(): RadioStation = RadioStation(
        stationUuid = stationUuid,
        name = stationName,
        streamUrl = streamUrl,
        favicon = favicon,
        country = country,
        city = city,
        tags = tags,
        codec = codec,
        bitrate = bitrate,
    )
}

enum class PlaybackStatus {
    IDLE,
    CONNECTING,
    PLAYING,
    ERROR,
}

@Immutable
data class PlaybackUiState(
    val currentStation: RadioStation? = null,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val nowPlayingTitle: String = "",
    val nowPlayingArtist: String = "",
    val isMetadataUnavailable: Boolean = false,
    val errorMessage: String? = null,
    val sleepTimerSelectedMinutes: Int = 0,
    val sleepTimerRemainingSec: Int = 0,
    val liveCodec: String = "",
    val liveBitrateKbps: Int = 0,
    val liveSampleRateHz: Int = 0,
    val liveChannels: Int = 0,
    val liveStreamType: String = "",
    val liveDecoderName: String = "",
    val activeStreamSlot: Int = 0,
) {
    val isActive: Boolean
        get() = status == PlaybackStatus.PLAYING || status == PlaybackStatus.CONNECTING

    val nowPlayingDisplay: String
        get() = when {
            nowPlayingArtist.isNotBlank() && nowPlayingTitle.isNotBlank() &&
                !nowPlayingTitle.contains(nowPlayingArtist, ignoreCase = true) ->
                "$nowPlayingArtist — $nowPlayingTitle"
            nowPlayingTitle.isNotBlank() -> nowPlayingTitle
            nowPlayingArtist.isNotBlank() -> nowPlayingArtist
            else -> ""
        }

    /**
     * Builds a clean live audio quality line using ONLY genuinely detected or verified fields
     * (never fabricates codec, bitrate, sample rate, or channel layout).
     */
    fun formatAudioQualitySummary(): String {
        val parts = ArrayList<String>(6)
        val effCodec = liveCodec.ifBlank { currentStation?.codec?.uppercase().orEmpty() }
        val effBitrate = if (liveBitrateKbps > 0) liveBitrateKbps else (currentStation?.bitrate ?: 0)
        val effSampleRate = if (liveSampleRateHz > 0) liveSampleRateHz else (currentStation?.sampleRate ?: 0)
        val effChannels = if (liveChannels > 0) liveChannels else (currentStation?.channels ?: 0)

        if (effCodec.isNotBlank()) parts.add(effCodec)
        if (effBitrate > 0) parts.add("$effBitrate kbps")
        if (effSampleRate > 0) {
            val srLabel = if (effSampleRate % 1000 == 0) {
                "${effSampleRate / 1000} kHz"
            } else {
                String.format(java.util.Locale.US, "%.1f kHz", effSampleRate / 1000.0)
            }
            parts.add(srLabel)
        }
        when {
            effChannels == 1 -> parts.add("Mono")
            effChannels == 2 -> parts.add("Stereo")
            effChannels > 2 -> parts.add("${effChannels}ch")
        }
        if (liveStreamType.isNotBlank()) parts.add(liveStreamType)
        if (liveDecoderName.isNotBlank()) parts.add(liveDecoderName)
        return parts.joinToString(" • ")
    }
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    HIGH_CONTRAST,
}

/**
 * App UI languages (3.8.5).
 *
 * [SYSTEM] ("Automatic") is the default for new installations: the app follows the Android
 * phone language and falls back to English ([FALLBACK]) when the phone language is not supported.
 * A manually selected language always takes priority over the phone language.
 */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    EN("en"),
    SR_LATN("sr-Latn"),
    SR_CYRL("sr-Cyrl"),
    HR("hr"),
    BS("bs"),
    MK("mk"),
    SL("sl"),
    DE("de"),
    FR("fr"),
    ES("es"),
    IT("it"),
    PT("pt"),
    RU("ru"),
    PL("pl"),
    TR("tr"),
    SV("sv"),
    NL("nl"),
    CS("cs"),
    HU("hu"),
    UK("uk"),
    BG("bg"),
    RO("ro"),
    EL("el"),
    SQ("sq"),
    AR("ar"),
    JA("ja"),
    ZH_CN("zh-CN");

    val isSystem: Boolean get() = this == SYSTEM

    companion object {
        /** English is the default and fallback language (3.8.7). */
        val FALLBACK: AppLanguage = EN

        /** Every concrete (non-automatic) language. */
        val manualLanguages: List<AppLanguage> get() = entries.filter { it != SYSTEM }

        /**
         * Parses the persisted preference. A missing/blank/unknown value defaults to English ([EN])
         * on first launch, while Automatic ([SYSTEM]) and all 20 languages remain selectable in Settings.
         */
        fun fromTag(tag: String?): AppLanguage {
            if (tag == null) return EN
            val trimmed = tag.trim()
            if (trimmed.isEmpty() || trimmed.equals("system", ignoreCase = true) || trimmed.equals("auto", ignoreCase = true)) {
                return SYSTEM
            }
            return entries.firstOrNull { it != SYSTEM && it.tag.equals(trimmed, ignoreCase = true) } ?: EN
        }

        /**
         * Maps a single BCP-47 locale (language, optional script/region) to a supported language,
         * or null when it is not supported.
         */
        fun matchLocale(language: String?, script: String? = null, region: String? = null): AppLanguage? {
            val lang = language.orEmpty().trim().lowercase()
            val scr = script.orEmpty().trim().lowercase()
            val reg = region.orEmpty().trim().uppercase()
            return when (lang) {
                "en" -> EN
                "sr" -> when {
                    scr == "latn" -> SR_LATN
                    scr == "cyrl" -> SR_CYRL
                    // Montenegro uses Latin script by default; Serbia/BA default to Cyrillic per CLDR
                    reg == "ME" -> SR_LATN
                    else -> SR_CYRL
                }
                "sh", "cnr" -> SR_LATN
                "hr" -> HR
                "bs" -> BS
                "mk" -> MK
                "sl" -> SL
                "de" -> DE
                "fr" -> FR
                "es" -> ES
                "it" -> IT
                "pt" -> PT
                "ru" -> RU
                "pl" -> PL
                "tr" -> TR
                "sv" -> SV
                "nl" -> NL
                "cs" -> CS
                "hu" -> HU
                "uk" -> UK
                "bg" -> BG
                "ro", "mo" -> RO
                "el" -> EL
                "sq" -> SQ
                "ar" -> AR
                "ja" -> JA
                "zh" -> ZH_CN
                else -> null
            }
        }

        /**
         * Resolves the phone's ordered language list (e.g. "de-AT, en-US") to the first
         * supported language; English when none of them is supported.
         */
        fun resolveFromLanguageTags(tags: List<String>): AppLanguage {
            for (raw in tags) {
                val locale = java.util.Locale.forLanguageTag(raw.trim().replace('_', '-'))
                matchLocale(locale.language, locale.script, locale.country)?.let { return it }
            }
            return FALLBACK
        }
    }
}

enum class TextScaleOption(val factor: Float) {
    NORMAL(1.0f),
    LARGE(1.15f),
    EXTRA_LARGE(1.30f),
    HUGE(1.50f);

    companion object {
        fun fromName(name: String?): TextScaleOption =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

enum class AppExitBehavior {
    CONTINUE_IN_BACKGROUND,
    STOP_ON_EXIT;

    companion object {
        fun fromName(name: String?): AppExitBehavior =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: CONTINUE_IN_BACKGROUND
    }
}

@Immutable
data class AppSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val textScale: TextScaleOption = TextScaleOption.NORMAL,
    val catalogScope: CatalogScope = CatalogScope.ALL,
    val favoriteSortMode: FavoriteSortMode = FavoriteSortMode.ADDED_NEWEST_FIRST,
    val autoReconnect: Boolean = true,
    val autoResumeAfterCall: Boolean = true,
    val autoPlayLastStation: Boolean = false,
    val lastPlayedStationJson: String = "",
    val lastPlayedFromFavorites: Boolean = false,
    val saveListeningHistory: Boolean = true,
    val talkBackVerbose: Boolean = true,
    val enableVisualAnimations: Boolean = true,
    val exitBehavior: AppExitBehavior = AppExitBehavior.CONTINUE_IN_BACKGROUND,
    val stopOnBluetoothDisconnect: Boolean = false,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: EqualizerPreset = EqualizerPreset.NORMAL,
    val equalizerCustomBandsDb: List<Float> = List(EqualizerPreset.BAND_COUNT) { 0f },
    val equalizerPreampDb: Float = 0f,
    val equalizerBassDb: Float = 0f,
    val equalizerMidDb: Float = 0f,
    val equalizerTrebleDb: Float = 0f,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 40,
    val virtualSurroundEnabled: Boolean = false,
    val virtualSurroundStrength: Int = 40,
    val loudnessEnabled: Boolean = false,
    val loudnessStrength: Int = 35,
    val audioBalance: Int = 0,
    val audioOutputMode: AudioOutputMode = AudioOutputMode.STEREO,
    val activeCustomEqProfileName: String = "",
    val customEqProfiles: List<CustomEqualizerProfile> = emptyList(),
    val alcEnabled: Boolean = false,
    val recordingMode: RecordingMode = RecordingMode.SINGLE_FILE,
    val recordingFormat: RecordingFormat = RecordingFormat.AUTO,
    val recordingQuality: RecordingQuality = RecordingQuality.ORIGINAL,
    val recordingFolderUri: String = "",
    val recordingWishlistKeywords: String = "",
    val recordingExcludeKeywords: String = "Reklame, Commercial, Jingle, Promo",
    val recordingAutoGenerateM3u: Boolean = false,
    val autoUpdateCheckEnabled: Boolean = true,
    val autoCatalogUpdateEnabled: Boolean = true,
    val showSongMetadata: Boolean = true,
    val lastCatalogSyncUtc: String = "",
    val lastUpdateCheckUtc: String = "",
    val lastUpdateStatus: String = "",
    val lastAvailableVersion: String = "",
    val lastAvailableReleaseJson: String = "",
    val snoozedUpdateVersion: String = "",
    val snoozedUntilEpochMs: Long = 0L,
    val startupScreen: String = "HOME",
    // 4.3.5 Playback, Notifications & Privacy enhancements (Windows + Android parity)
    val playbackBufferSeconds: Int = 15,
    val maxReconnectAttempts: Int = 5,
    val autoSkipBrokenStation: Boolean = false,
    val fadeOnPlayStopEnabled: Boolean = true,
    val notifyOnStreamError: Boolean = true,
    val announceSongChanges: Boolean = true,
    val maxHistoryItems: Int = 250,
    // 4.6.5: Default player volume 70% (never alters system volume) + Network & Power controls
    val playerVolumePercent: Int = 70,
    val streamConnectTimeoutSeconds: Int = 15,
    val lowBandwidthMode: Boolean = false,
    val keepScreenAwakeWhilePlaying: Boolean = false,
    // 4.6.4: Unified Cloud Sync & All 30 Tabs Expansion (150 new options)
    val autoSyncFavoritesOnChange: Boolean = true,
    val autoSyncFavoritesOnStartup: Boolean = true,
    val syncIncludeCategoriesAndCustom: Boolean = true,
    val syncDeletionsAcrossDevices: Boolean = true,
    val singleClickPlayStation: Boolean = false,
    val pauseOnSystemLock: Boolean = false,
    val showStationCountryCode: Boolean = true,
    val autoFocusSearchOnStartup: Boolean = false,
    val confirmBeforeResetSettings: Boolean = true,
    val useLocalizedCountryNames: Boolean = true,
    val use24HourClockFormat: Boolean = true,
    val showNativeLanguageNames: Boolean = true,
    val crossfadeDurationSeconds: Int = 0,
    val preferHttpsStreams: Boolean = true,
    val autoSkipOnSilence: Boolean = false,
    val rememberFavoritesQueueIndex: Boolean = true,
    val embedMetadataInRecordings: Boolean = true,
    val autoStopRecordingOnDisconnect: Boolean = false,
    val minFreeDiskSpaceMb: Int = 500,
    val skipShortTrackRecordings: Boolean = true,
    val autoEnableEqOnPresetChange: Boolean = true,
    val eqAutoLimiterEnabled: Boolean = true,
    val eqRememberPerGenre: Boolean = false,
    val alarmSnoozeMinutes: Int = 10,
    val alarmVibrateEnabled: Boolean = true,
    val alarmFallbackToneEnabled: Boolean = true,
    val alarmAutoStopMinutes: Int = 60,
    val fadeOutBeforeSleepTimer: Boolean = true,
    val stopRecordingOnSleepTimer: Boolean = true,
    val notifyOnCloudSyncComplete: Boolean = true,
    val notifyOnScheduledRecording: Boolean = true,
    val notifyOnCatalogUpdate: Boolean = true,
    val silentNotificationsMode: Boolean = false,
    val announceVolumeChanges: Boolean = true,
    val announceFavoriteChanges: Boolean = true,
    val announceBufferingStatus: Boolean = true,
    val keepFocusOnPlaybackToggle: Boolean = true,
    val playAudioCueOnRecording: Boolean = true,
    val preferHighBitrateInSearch: Boolean = false,
    val hideDuplicateStationNames: Boolean = false,
    val rememberLastBrowseFilter: Boolean = true,
    val updateCheckInterval: String = "Startup",
    val autoFillCurrentStationInProposal: Boolean = true,
    val validateStreamBeforeSubmit: Boolean = true,
    val autoRefreshProposalsOnOpen: Boolean = true,
    val filterPendingProposalsByDefault: Boolean = false,
    val autoCheckDuplicateProposals: Boolean = true,
    val showWhatsNewAfterUpdate: Boolean = true,
    val showUnifiedChangelogByDefault: Boolean = true,
    val autoExpandLatestRelease: Boolean = true,
    val autoLoadDownloadStats: Boolean = true,
    val includePrereleasesInStats: Boolean = false,
    val showCombinedPlatformStatsFirst: Boolean = true,
    val autoClearHistoryOnExit: Boolean = false,
    val anonymizeDiagnosticLogs: Boolean = true,
    val disableSearchHistoryMemory: Boolean = false,
    val maskSyncAccountInUi: Boolean = false,
    val enableMediaKeys: Boolean = true,
    val enableQuickFunctionKeys: Boolean = true,
    val confirmShortcutReset: Boolean = true,
    val importSkipDuplicates: Boolean = true,
    val exportIncludeCategories: Boolean = true,
    val exportIncludeExtendedMetadata: Boolean = true,
    val backupBeforeSettingsImport: Boolean = true,
    val keepDeletedFavorites30Days: Boolean = true,
    val followSystemDefaultAudioDevice: Boolean = true,
    val audioDuckingEnabled: Boolean = true,
    val highVolumeSoftLimiter: Boolean = true,
    val showRecentOnHome: Boolean = true,
    val showFavoritesOnHome: Boolean = true,
    val showRadioNetworksOnHome: Boolean = true,
    val showCatalogStatsOnHome: Boolean = true,
    val confirmBeforeClearHistory: Boolean = true,
    val reconnectDelaySeconds: Int = 3,
    val autoResolvePlaylistRedirects: Boolean = true,
    val trackSessionDataUsage: Boolean = true,
    val volumeStepPercent: Int = 5,
    val safeStartupVolumeCapEnabled: Boolean = false,
    val smoothMuteFadeEnabled: Boolean = true,
    val preventSleepWhileRecording: Boolean = true,
    val autoResumeAfterWake: Boolean = false,
    val lowCpuBackgroundMode: Boolean = true,
    val pauseOnLowBattery: Boolean = false,
    val autoCleanTempFiles: Boolean = true,
    val cacheStationFavicons: Boolean = true,
    val logRetentionDays: Int = 7,
    val confirmBeforeExternalLinks: Boolean = false,
    val strictEncryptedTokenStorage: Boolean = true,
    val restrictDiagnosticMetadata: Boolean = false,
    val verboseDiagnosticLogging: Boolean = false,
    val includeSyncStatusInDiagnostics: Boolean = true,
) {
    /**
     * Effective 10-band EQ gains combining active preset/custom bands, Bass/Mid/Treble tone
     * controls, Bass Boost contour, and Loudness equal-loudness contour.
     */
    fun computeEffective10Bands(): FloatArray {
        val baseBands = if (equalizerPreset == EqualizerPreset.CUSTOM) {
            CustomEqualizerProfile.ensureTenBands(equalizerCustomBandsDb)
        } else {
            equalizerPreset.bandsDb
        }
        val bbScale = if (bassBoostEnabled) bassBoostStrength.coerceIn(0, 100) / 100f else 0f
        val bbCurve = floatArrayOf(6.0f, 5.0f, 3.0f, 1.0f, 0f, 0f, 0f, 0f, 0f, 0f)
        val loudScale = if (loudnessEnabled) loudnessStrength.coerceIn(0, 100) / 100f else 0f
        val loudCurve = floatArrayOf(4.5f, 3.5f, 2.0f, 0.5f, 0f, 0.5f, 1.5f, 3.0f, 4.0f, 3.0f)

        return FloatArray(EqualizerPreset.BAND_COUNT) { i ->
            val tone = when (i) {
                0, 1, 2 -> equalizerBassDb
                3, 4, 5, 6 -> equalizerMidDb
                else -> equalizerTrebleDb
            }
            (baseBands[i] + tone + (bbCurve[i] * bbScale) + (loudCurve[i] * loudScale))
                .coerceIn(-15f, 15f)
        }
    }

    fun computeEffectivePreampDb(): Float {
        val basePreamp = if (equalizerPreset == EqualizerPreset.CUSTOM) equalizerPreampDb else equalizerPreset.preampDb + equalizerPreampDb
        val loudMakeup = if (loudnessEnabled) (loudnessStrength.coerceIn(0, 100) / 100f) * 3.0f else 0f
        return (basePreamp + loudMakeup).coerceIn(-12f, 12f)
    }

    fun toCustomEqualizerProfile(profileName: String): CustomEqualizerProfile = CustomEqualizerProfile(
        name = profileName.trim(),
        bandsDb = CustomEqualizerProfile.ensureTenBands(
            if (equalizerPreset == EqualizerPreset.CUSTOM) equalizerCustomBandsDb else equalizerPreset.bandsDb
        ),
        preampDb = equalizerPreampDb,
        bassDb = equalizerBassDb,
        midDb = equalizerMidDb,
        trebleDb = equalizerTrebleDb,
        bassBoostEnabled = bassBoostEnabled,
        bassBoostStrength = bassBoostStrength,
        virtualSurroundEnabled = virtualSurroundEnabled,
        virtualSurroundStrength = virtualSurroundStrength,
        loudnessEnabled = loudnessEnabled,
        loudnessStrength = loudnessStrength,
        balance = audioBalance,
        outputMode = audioOutputMode,
    )
}
