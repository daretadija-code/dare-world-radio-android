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
) {
    val effectiveStreamUrl: String
        get() = resolvedUrl.ifBlank { streamUrl }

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

enum class EqualizerPreset(val bandsDb: List<Int>) {
    NORMAL(listOf(0, 0, 0, 0, 0)),
    BASS_BOOST(listOf(6, 4, 0, 0, 0)),
    TREBLE_BOOST(listOf(0, 0, 1, 4, 6)),
    POP(listOf(-1, 2, 4, 2, -1)),
    ROCK(listOf(4, 2, -1, 2, 4)),
    JAZZ(listOf(3, 1, -1, 2, 3)),
    CLASSICAL(listOf(3, 2, 0, 2, 3)),
    CUSTOM(listOf(0, 0, 0, 0, 0));

    companion object {
        fun fromName(name: String?): EqualizerPreset =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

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
    val errorMessage: String? = null,
    val sleepTimerSelectedMinutes: Int = 0,
    val sleepTimerRemainingSec: Int = 0,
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
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    HIGH_CONTRAST,
}

enum class AppLanguage(val tag: String) {
    SR_LATN("sr-Latn"),
    SR_CYRL("sr-Cyrl"),
    SL("sl"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: SR_LATN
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
    val language: AppLanguage = AppLanguage.SR_LATN,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val textScale: TextScaleOption = TextScaleOption.NORMAL,
    val catalogScope: CatalogScope = CatalogScope.ALL,
    val autoReconnect: Boolean = true,
    val autoResumeAfterCall: Boolean = true,
    val saveListeningHistory: Boolean = true,
    val talkBackVerbose: Boolean = true,
    val exitBehavior: AppExitBehavior = AppExitBehavior.CONTINUE_IN_BACKGROUND,
    val stopOnBluetoothDisconnect: Boolean = false,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: EqualizerPreset = EqualizerPreset.NORMAL,
    val equalizerCustomBandsDb: List<Int> = listOf(0, 0, 0, 0, 0),
    val alcEnabled: Boolean = false,
    val recordingMode: RecordingMode = RecordingMode.SINGLE_FILE,
    val recordingFolderUri: String = "",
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
)
