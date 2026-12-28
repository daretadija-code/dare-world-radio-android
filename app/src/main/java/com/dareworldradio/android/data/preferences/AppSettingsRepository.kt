// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AppThemeMode
import com.dareworldradio.android.domain.model.AudioOutputMode
import com.dareworldradio.android.domain.model.CatalogScope
import com.dareworldradio.android.domain.model.CustomEqualizerProfile
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.FavoriteSortMode
import com.dareworldradio.android.domain.model.RecordingFormat
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.RecordingQuality
import com.dareworldradio.android.domain.model.TextScaleOption
import com.dareworldradio.android.ui.localization.AppLocaleResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dare_world_radio_settings"
)

class AppSettingsRepository(private val context: Context) {

    @Volatile
    var latestExitBehavior: AppExitBehavior = AppExitBehavior.CONTINUE_IN_BACKGROUND
        private set

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_tag")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TEXT_SCALE = stringPreferencesKey("text_scale")
        val CATALOG_SCOPE = stringPreferencesKey("catalog_scope")
        val FAVORITE_SORT_MODE = stringPreferencesKey("favorite_sort_mode")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val AUTO_RESUME_AFTER_CALL = booleanPreferencesKey("auto_resume_after_call")
        val AUTO_PLAY_LAST_STATION = booleanPreferencesKey("auto_play_last_station")
        val LAST_PLAYED_STATION_JSON = stringPreferencesKey("last_played_station_json")
        val LAST_PLAYED_FROM_FAVORITES = booleanPreferencesKey("last_played_from_favorites")
        val SAVE_HISTORY = booleanPreferencesKey("save_listening_history")
        val TALKBACK_VERBOSE = booleanPreferencesKey("talkback_verbose")
        val ENABLE_VISUAL_ANIMATIONS = booleanPreferencesKey("enable_visual_animations")
        val EXIT_BEHAVIOR = stringPreferencesKey("exit_behavior")
        val STOP_ON_BLUETOOTH_DISCONNECT = booleanPreferencesKey("stop_on_bluetooth_disconnect")
        val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
        val EQUALIZER_PRESET = stringPreferencesKey("equalizer_preset")
        val EQUALIZER_CUSTOM_BANDS = stringPreferencesKey("equalizer_custom_bands_db")
        val EQUALIZER_10_BANDS = stringPreferencesKey("equalizer_10_bands_db")
        val EQUALIZER_PREAMP_DB = floatPreferencesKey("equalizer_preamp_db")
        val EQUALIZER_BASS_DB = floatPreferencesKey("equalizer_bass_db")
        val EQUALIZER_MID_DB = floatPreferencesKey("equalizer_mid_db")
        val EQUALIZER_TREBLE_DB = floatPreferencesKey("equalizer_treble_db")
        val BASS_BOOST_ENABLED = booleanPreferencesKey("eq_bass_boost_enabled")
        val BASS_BOOST_STRENGTH = intPreferencesKey("eq_bass_boost_strength")
        val VIRTUAL_SURROUND_ENABLED = booleanPreferencesKey("eq_virtual_surround_enabled")
        val VIRTUAL_SURROUND_STRENGTH = intPreferencesKey("eq_virtual_surround_strength")
        val LOUDNESS_ENABLED = booleanPreferencesKey("eq_loudness_enabled")
        val LOUDNESS_STRENGTH = intPreferencesKey("eq_loudness_strength")
        val AUDIO_BALANCE = intPreferencesKey("eq_audio_balance")
        val AUDIO_OUTPUT_MODE = stringPreferencesKey("eq_audio_output_mode")
        val ACTIVE_CUSTOM_EQ_PROFILE_NAME = stringPreferencesKey("eq_active_custom_profile_name")
        val CUSTOM_EQ_PROFILES_JSON = stringPreferencesKey("eq_custom_profiles_json")
        val ALC_ENABLED = booleanPreferencesKey("alc_enabled")
        val RECORDING_MODE = stringPreferencesKey("recording_mode")
        val RECORDING_FORMAT = stringPreferencesKey("recording_format")
        val RECORDING_QUALITY = stringPreferencesKey("recording_quality")
        val RECORDING_FOLDER_URI = stringPreferencesKey("recording_folder_uri")
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check_enabled")
        val AUTO_CATALOG_UPDATE = booleanPreferencesKey("auto_catalog_update_enabled")
        val SHOW_SONG_METADATA = booleanPreferencesKey("show_song_metadata")
        val LAST_CATALOG_SYNC_UTC = stringPreferencesKey("last_catalog_sync_utc")
        val LAST_UPDATE_CHECK_UTC = stringPreferencesKey("last_update_check_utc")
        val LAST_UPDATE_STATUS = stringPreferencesKey("last_update_status")
        val LAST_AVAILABLE_VERSION = stringPreferencesKey("last_available_version")
        val LAST_AVAILABLE_RELEASE_JSON = stringPreferencesKey("last_available_release_json")
        val SNOOZED_UPDATE_VERSION = stringPreferencesKey("snoozed_update_version")
        val SNOOZED_UNTIL_EPOCH_MS = longPreferencesKey("snoozed_until_epoch_ms")
        val STARTUP_SCREEN = stringPreferencesKey("startup_screen")
        val PLAYBACK_BUFFER_SECONDS = intPreferencesKey("playback_buffer_seconds")
        val MAX_RECONNECT_ATTEMPTS = intPreferencesKey("max_reconnect_attempts")
        val AUTO_SKIP_BROKEN_STATION = booleanPreferencesKey("auto_skip_broken_station")
        val FADE_ON_PLAY_STOP = booleanPreferencesKey("fade_on_play_stop_enabled")
        val NOTIFY_ON_STREAM_ERROR = booleanPreferencesKey("notify_on_stream_error")
        val ANNOUNCE_SONG_CHANGES = booleanPreferencesKey("announce_song_changes")
        val MAX_HISTORY_ITEMS = intPreferencesKey("max_history_items")
        val PLAYER_VOLUME_PERCENT = intPreferencesKey("player_volume_percent")
        val STREAM_CONNECT_TIMEOUT_SECONDS = intPreferencesKey("stream_connect_timeout_seconds")
        val LOW_BANDWIDTH_MODE = booleanPreferencesKey("low_bandwidth_mode")
        val KEEP_SCREEN_AWAKE_WHILE_PLAYING = booleanPreferencesKey("keep_screen_awake_while_playing")
        val V464_PREFS_JSON = stringPreferencesKey("v464_prefs_json")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(emptyPreferences())
            } else {
                throw err
            }
        }
        .map { prefs ->
            val exitBehavior = AppExitBehavior.fromName(prefs[Keys.EXIT_BEHAVIOR])
            latestExitBehavior = exitBehavior
            val tenBands = parseTenBands(prefs[Keys.EQUALIZER_10_BANDS], prefs[Keys.EQUALIZER_CUSTOM_BANDS])
            val profiles = CustomEqualizerProfile.decodeListFromJson(prefs[Keys.CUSTOM_EQ_PROFILES_JSON])
            val language = AppLanguage.fromTag(prefs[Keys.LANGUAGE])
            val v464 = runCatching {
                org.json.JSONObject(prefs[Keys.V464_PREFS_JSON].orEmpty().ifBlank { "{}" })
            }.getOrDefault(org.json.JSONObject())
            fun b(key: String, def: Boolean): Boolean = v464.optBoolean(key, def)
            fun i(key: String, def: Int, min: Int, max: Int): Int = v464.optInt(key, def).coerceIn(min, max)
            fun s(key: String, def: String): String = v464.optString(key, def).ifBlank { def }
            // 4.1.5: Do NOT call LocaleManager.setApplicationLocales inside DataStore flow mapping
            // (which runs on every read from ViewModel + PlaybackService and can cause launch loops
            // or crashes on Android 13-15). LocaleManager is synced only in setLanguage().
            AppSettings(
                language = language,
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { name -> AppThemeMode.entries.firstOrNull { it.name == name } }
                    ?: AppThemeMode.SYSTEM,
                textScale = TextScaleOption.fromName(prefs[Keys.TEXT_SCALE]),
                catalogScope = CatalogScope.fromName(prefs[Keys.CATALOG_SCOPE]),
                favoriteSortMode = FavoriteSortMode.fromName(prefs[Keys.FAVORITE_SORT_MODE]),
                autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
                autoResumeAfterCall = prefs[Keys.AUTO_RESUME_AFTER_CALL] ?: true,
                autoPlayLastStation = prefs[Keys.AUTO_PLAY_LAST_STATION] ?: false,
                lastPlayedStationJson = prefs[Keys.LAST_PLAYED_STATION_JSON] ?: "",
                lastPlayedFromFavorites = prefs[Keys.LAST_PLAYED_FROM_FAVORITES] ?: false,
                saveListeningHistory = prefs[Keys.SAVE_HISTORY] ?: true,
                talkBackVerbose = prefs[Keys.TALKBACK_VERBOSE] ?: true,
                enableVisualAnimations = prefs[Keys.ENABLE_VISUAL_ANIMATIONS] ?: true,
                exitBehavior = exitBehavior,
                stopOnBluetoothDisconnect = prefs[Keys.STOP_ON_BLUETOOTH_DISCONNECT] ?: false,
                equalizerEnabled = prefs[Keys.EQUALIZER_ENABLED] ?: false,
                equalizerPreset = EqualizerPreset.fromName(prefs[Keys.EQUALIZER_PRESET]),
                equalizerCustomBandsDb = tenBands,
                equalizerPreampDb = (prefs[Keys.EQUALIZER_PREAMP_DB] ?: 0f).coerceIn(-12f, 12f),
                equalizerBassDb = (prefs[Keys.EQUALIZER_BASS_DB] ?: 0f).coerceIn(-12f, 12f),
                equalizerMidDb = (prefs[Keys.EQUALIZER_MID_DB] ?: 0f).coerceIn(-12f, 12f),
                equalizerTrebleDb = (prefs[Keys.EQUALIZER_TREBLE_DB] ?: 0f).coerceIn(-12f, 12f),
                bassBoostEnabled = prefs[Keys.BASS_BOOST_ENABLED] ?: false,
                bassBoostStrength = (prefs[Keys.BASS_BOOST_STRENGTH] ?: 40).coerceIn(0, 100),
                virtualSurroundEnabled = prefs[Keys.VIRTUAL_SURROUND_ENABLED] ?: false,
                virtualSurroundStrength = (prefs[Keys.VIRTUAL_SURROUND_STRENGTH] ?: 40).coerceIn(0, 100),
                loudnessEnabled = prefs[Keys.LOUDNESS_ENABLED] ?: false,
                loudnessStrength = (prefs[Keys.LOUDNESS_STRENGTH] ?: 35).coerceIn(0, 100),
                audioBalance = (prefs[Keys.AUDIO_BALANCE] ?: 0).coerceIn(-100, 100),
                audioOutputMode = AudioOutputMode.fromName(prefs[Keys.AUDIO_OUTPUT_MODE]),
                activeCustomEqProfileName = prefs[Keys.ACTIVE_CUSTOM_EQ_PROFILE_NAME] ?: "",
                customEqProfiles = profiles,
                alcEnabled = prefs[Keys.ALC_ENABLED] ?: false,
                recordingMode = RecordingMode.fromName(prefs[Keys.RECORDING_MODE]),
                recordingFormat = RecordingFormat.fromName(prefs[Keys.RECORDING_FORMAT]),
                recordingQuality = RecordingQuality.fromName(prefs[Keys.RECORDING_QUALITY]),
                recordingFolderUri = prefs[Keys.RECORDING_FOLDER_URI] ?: "",
                autoUpdateCheckEnabled = prefs[Keys.AUTO_UPDATE_CHECK] ?: true,
                autoCatalogUpdateEnabled = prefs[Keys.AUTO_CATALOG_UPDATE] ?: true,
                showSongMetadata = prefs[Keys.SHOW_SONG_METADATA] ?: true,
                lastCatalogSyncUtc = prefs[Keys.LAST_CATALOG_SYNC_UTC] ?: "",
                lastUpdateCheckUtc = prefs[Keys.LAST_UPDATE_CHECK_UTC] ?: "",
                lastUpdateStatus = prefs[Keys.LAST_UPDATE_STATUS] ?: "",
                lastAvailableVersion = prefs[Keys.LAST_AVAILABLE_VERSION] ?: "",
                lastAvailableReleaseJson = prefs[Keys.LAST_AVAILABLE_RELEASE_JSON] ?: "",
                snoozedUpdateVersion = prefs[Keys.SNOOZED_UPDATE_VERSION] ?: "",
                snoozedUntilEpochMs = prefs[Keys.SNOOZED_UNTIL_EPOCH_MS] ?: 0L,
                startupScreen = prefs[Keys.STARTUP_SCREEN]?.takeIf { it.isNotBlank() } ?: "HOME",
                playbackBufferSeconds = (prefs[Keys.PLAYBACK_BUFFER_SECONDS] ?: 15).coerceIn(5, 30),
                maxReconnectAttempts = (prefs[Keys.MAX_RECONNECT_ATTEMPTS] ?: 5).coerceIn(1, 10),
                autoSkipBrokenStation = prefs[Keys.AUTO_SKIP_BROKEN_STATION] ?: false,
                fadeOnPlayStopEnabled = prefs[Keys.FADE_ON_PLAY_STOP] ?: true,
                notifyOnStreamError = prefs[Keys.NOTIFY_ON_STREAM_ERROR] ?: true,
                announceSongChanges = prefs[Keys.ANNOUNCE_SONG_CHANGES] ?: true,
                maxHistoryItems = (prefs[Keys.MAX_HISTORY_ITEMS] ?: 250).coerceIn(50, 500),
                playerVolumePercent = (prefs[Keys.PLAYER_VOLUME_PERCENT] ?: 50).coerceIn(5, 100),
                streamConnectTimeoutSeconds = (prefs[Keys.STREAM_CONNECT_TIMEOUT_SECONDS] ?: 15).coerceIn(5, 30),
                lowBandwidthMode = prefs[Keys.LOW_BANDWIDTH_MODE] ?: false,
                keepScreenAwakeWhilePlaying = prefs[Keys.KEEP_SCREEN_AWAKE_WHILE_PLAYING] ?: false,
                autoSyncFavoritesOnChange = b("autoSyncFavoritesOnChange", true),
                autoSyncFavoritesOnStartup = b("autoSyncFavoritesOnStartup", true),
                syncIncludeCategoriesAndCustom = b("syncIncludeCategoriesAndCustom", true),
                syncDeletionsAcrossDevices = b("syncDeletionsAcrossDevices", true),
                singleClickPlayStation = b("singleClickPlayStation", false),
                pauseOnSystemLock = b("pauseOnSystemLock", false),
                showStationCountryCode = b("showStationCountryCode", true),
                autoFocusSearchOnStartup = b("autoFocusSearchOnStartup", false),
                confirmBeforeResetSettings = b("confirmBeforeResetSettings", true),
                useLocalizedCountryNames = b("useLocalizedCountryNames", true),
                use24HourClockFormat = b("use24HourClockFormat", true),
                showNativeLanguageNames = b("showNativeLanguageNames", true),
                crossfadeDurationSeconds = i("crossfadeDurationSeconds", 0, 0, 5),
                preferHttpsStreams = b("preferHttpsStreams", true),
                autoSkipOnSilence = b("autoSkipOnSilence", false),
                rememberFavoritesQueueIndex = b("rememberFavoritesQueueIndex", true),
                embedMetadataInRecordings = b("embedMetadataInRecordings", true),
                autoStopRecordingOnDisconnect = b("autoStopRecordingOnDisconnect", false),
                minFreeDiskSpaceMb = i("minFreeDiskSpaceMb", 500, 100, 2000),
                skipShortTrackRecordings = b("skipShortTrackRecordings", true),
                autoEnableEqOnPresetChange = b("autoEnableEqOnPresetChange", true),
                eqAutoLimiterEnabled = b("eqAutoLimiterEnabled", true),
                eqRememberPerGenre = b("eqRememberPerGenre", false),
                alarmSnoozeMinutes = i("alarmSnoozeMinutes", 10, 5, 30),
                alarmVibrateEnabled = b("alarmVibrateEnabled", true),
                alarmFallbackToneEnabled = b("alarmFallbackToneEnabled", true),
                alarmAutoStopMinutes = i("alarmAutoStopMinutes", 60, 15, 180),
                fadeOutBeforeSleepTimer = b("fadeOutBeforeSleepTimer", true),
                stopRecordingOnSleepTimer = b("stopRecordingOnSleepTimer", true),
                notifyOnCloudSyncComplete = b("notifyOnCloudSyncComplete", true),
                notifyOnScheduledRecording = b("notifyOnScheduledRecording", true),
                notifyOnCatalogUpdate = b("notifyOnCatalogUpdate", true),
                silentNotificationsMode = b("silentNotificationsMode", false),
                announceVolumeChanges = b("announceVolumeChanges", true),
                announceFavoriteChanges = b("announceFavoriteChanges", true),
                announceBufferingStatus = b("announceBufferingStatus", true),
                keepFocusOnPlaybackToggle = b("keepFocusOnPlaybackToggle", true),
                playAudioCueOnRecording = b("playAudioCueOnRecording", true),
                preferHighBitrateInSearch = b("preferHighBitrateInSearch", false),
                hideDuplicateStationNames = b("hideDuplicateStationNames", false),
                rememberLastBrowseFilter = b("rememberLastBrowseFilter", true),
                updateCheckInterval = s("updateCheckInterval", "Startup"),
                autoFillCurrentStationInProposal = b("autoFillCurrentStationInProposal", true),
                validateStreamBeforeSubmit = b("validateStreamBeforeSubmit", true),
                autoRefreshProposalsOnOpen = b("autoRefreshProposalsOnOpen", true),
                filterPendingProposalsByDefault = b("filterPendingProposalsByDefault", false),
                autoCheckDuplicateProposals = b("autoCheckDuplicateProposals", true),
                showWhatsNewAfterUpdate = b("showWhatsNewAfterUpdate", true),
                showUnifiedChangelogByDefault = b("showUnifiedChangelogByDefault", true),
                autoExpandLatestRelease = b("autoExpandLatestRelease", true),
                autoLoadDownloadStats = b("autoLoadDownloadStats", true),
                includePrereleasesInStats = b("includePrereleasesInStats", false),
                showCombinedPlatformStatsFirst = b("showCombinedPlatformStatsFirst", true),
                autoClearHistoryOnExit = b("autoClearHistoryOnExit", false),
                anonymizeDiagnosticLogs = b("anonymizeDiagnosticLogs", true),
                disableSearchHistoryMemory = b("disableSearchHistoryMemory", false),
                maskSyncAccountInUi = b("maskSyncAccountInUi", false),
                enableMediaKeys = b("enableMediaKeys", true),
                enableQuickFunctionKeys = b("enableQuickFunctionKeys", true),
                confirmShortcutReset = b("confirmShortcutReset", true),
                importSkipDuplicates = b("importSkipDuplicates", true),
                exportIncludeCategories = b("exportIncludeCategories", true),
                exportIncludeExtendedMetadata = b("exportIncludeExtendedMetadata", true),
                backupBeforeSettingsImport = b("backupBeforeSettingsImport", true),
                keepDeletedFavorites30Days = b("keepDeletedFavorites30Days", true),
                followSystemDefaultAudioDevice = b("followSystemDefaultAudioDevice", true),
                audioDuckingEnabled = b("audioDuckingEnabled", true),
                highVolumeSoftLimiter = b("highVolumeSoftLimiter", true),
                showRecentOnHome = b("showRecentOnHome", true),
                showFavoritesOnHome = b("showFavoritesOnHome", true),
                showRadioNetworksOnHome = b("showRadioNetworksOnHome", true),
                showCatalogStatsOnHome = b("showCatalogStatsOnHome", true),
                confirmBeforeClearHistory = b("confirmBeforeClearHistory", true),
                reconnectDelaySeconds = i("reconnectDelaySeconds", 3, 1, 15),
                autoResolvePlaylistRedirects = b("autoResolvePlaylistRedirects", true),
                trackSessionDataUsage = b("trackSessionDataUsage", true),
                volumeStepPercent = i("volumeStepPercent", 5, 1, 10),
                safeStartupVolumeCapEnabled = b("safeStartupVolumeCapEnabled", false),
                smoothMuteFadeEnabled = b("smoothMuteFadeEnabled", true),
                preventSleepWhileRecording = b("preventSleepWhileRecording", true),
                autoResumeAfterWake = b("autoResumeAfterWake", false),
                lowCpuBackgroundMode = b("lowCpuBackgroundMode", true),
                pauseOnLowBattery = b("pauseOnLowBattery", false),
                autoCleanTempFiles = b("autoCleanTempFiles", true),
                cacheStationFavicons = b("cacheStationFavicons", true),
                logRetentionDays = i("logRetentionDays", 7, 3, 30),
                confirmBeforeExternalLinks = b("confirmBeforeExternalLinks", false),
                strictEncryptedTokenStorage = b("strictEncryptedTokenStorage", true),
                restrictDiagnosticMetadata = b("restrictDiagnosticMetadata", false),
                verboseDiagnosticLogging = b("verboseDiagnosticLogging", false),
                includeSyncStatusInDiagnostics = b("includeSyncStatusInDiagnostics", true),
            )
        }

    private fun parseTenBands(tenBandRaw: String?, legacyFiveBandRaw: String?): List<Float> {
        val ten = tenBandRaw
            ?.split(',')
            ?.mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-12f, 12f) }
            ?.takeIf { it.size == EqualizerPreset.BAND_COUNT }
        if (ten != null) return ten

        // Migrate legacy 5-band values cleanly to 10 bands
        val five = legacyFiveBandRaw
            ?.split(',')
            ?.mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-12f, 12f) }
            ?.takeIf { it.size == 5 }
        if (five != null) {
            return List(EqualizerPreset.BAND_COUNT) { idx -> five[idx / 2] }
        }
        return List(EqualizerPreset.BAND_COUNT) { 0f }
    }

    suspend fun setCatalogScope(scope: CatalogScope) {
        context.settingsDataStore.edit { it[Keys.CATALOG_SCOPE] = scope.name }
    }

    suspend fun setFavoriteSortMode(mode: FavoriteSortMode) {
        context.settingsDataStore.edit { it[Keys.FAVORITE_SORT_MODE] = mode.name }
    }

    suspend fun setAutoResumeAfterCall(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_RESUME_AFTER_CALL] = enabled }
    }

    suspend fun setAutoPlayLastStation(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_PLAY_LAST_STATION] = enabled }
    }

    suspend fun saveLastPlayedStationSnapshot(stationJson: String, fromFavorites: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_PLAYED_STATION_JSON] = stationJson
            prefs[Keys.LAST_PLAYED_FROM_FAVORITES] = fromFavorites
        }
    }

    suspend fun setEqualizerEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.EQUALIZER_ENABLED] = enabled }
    }

    suspend fun setEnableVisualAnimations(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ENABLE_VISUAL_ANIMATIONS] = enabled }
    }

    suspend fun setEqualizerPreset(preset: EqualizerPreset) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_ENABLED] = true
            prefs[Keys.EQUALIZER_PRESET] = preset.name
            if (preset != EqualizerPreset.CUSTOM) {
                prefs[Keys.EQUALIZER_10_BANDS] = preset.bandsDb.joinToString(",")
                prefs[Keys.EQUALIZER_PREAMP_DB] = 0f
                prefs[Keys.EQUALIZER_BASS_DB] = 0f
                prefs[Keys.EQUALIZER_MID_DB] = 0f
                prefs[Keys.EQUALIZER_TREBLE_DB] = 0f
                prefs[Keys.ACTIVE_CUSTOM_EQ_PROFILE_NAME] = ""
            }
        }
    }

    suspend fun setEqualizerTenBandsDb(bandsDb: List<Float>) {
        val clean = CustomEqualizerProfile.ensureTenBands(bandsDb)
        context.settingsDataStore.edit {
            it[Keys.EQUALIZER_ENABLED] = true
            it[Keys.EQUALIZER_10_BANDS] = clean.joinToString(",")
            it[Keys.EQUALIZER_PRESET] = EqualizerPreset.CUSTOM.name
            it[Keys.ACTIVE_CUSTOM_EQ_PROFILE_NAME] = ""
        }
    }

    suspend fun setEqualizerTone(
        preampDb: Float? = null,
        bassDb: Float? = null,
        midDb: Float? = null,
        trebleDb: Float? = null,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_ENABLED] = true
            preampDb?.let { prefs[Keys.EQUALIZER_PREAMP_DB] = it.coerceIn(-12f, 12f) }
            bassDb?.let { prefs[Keys.EQUALIZER_BASS_DB] = it.coerceIn(-12f, 12f) }
            midDb?.let { prefs[Keys.EQUALIZER_MID_DB] = it.coerceIn(-12f, 12f) }
            trebleDb?.let { prefs[Keys.EQUALIZER_TREBLE_DB] = it.coerceIn(-12f, 12f) }
        }
    }

    suspend fun setBassBoost(enabled: Boolean? = null, strength: Int? = null) {
        context.settingsDataStore.edit { prefs ->
            if (enabled == true || strength != null) {
                prefs[Keys.EQUALIZER_ENABLED] = true
            }
            enabled?.let { prefs[Keys.BASS_BOOST_ENABLED] = it }
            strength?.let { prefs[Keys.BASS_BOOST_STRENGTH] = it.coerceIn(0, 100) }
        }
    }

    suspend fun setVirtualSurround(enabled: Boolean? = null, strength: Int? = null) {
        context.settingsDataStore.edit { prefs ->
            if (enabled == true || strength != null) {
                prefs[Keys.EQUALIZER_ENABLED] = true
            }
            enabled?.let { prefs[Keys.VIRTUAL_SURROUND_ENABLED] = it }
            strength?.let { prefs[Keys.VIRTUAL_SURROUND_STRENGTH] = it.coerceIn(0, 100) }
        }
    }

    suspend fun setLoudness(enabled: Boolean? = null, strength: Int? = null) {
        context.settingsDataStore.edit { prefs ->
            if (enabled == true || strength != null) {
                prefs[Keys.EQUALIZER_ENABLED] = true
            }
            enabled?.let { prefs[Keys.LOUDNESS_ENABLED] = it }
            strength?.let { prefs[Keys.LOUDNESS_STRENGTH] = it.coerceIn(0, 100) }
        }
    }

    suspend fun setAudioBalance(balance: Int) {
        context.settingsDataStore.edit { it[Keys.AUDIO_BALANCE] = balance.coerceIn(-100, 100) }
    }

    suspend fun setAudioOutputMode(mode: AudioOutputMode) {
        context.settingsDataStore.edit { it[Keys.AUDIO_OUTPUT_MODE] = mode.name }
    }

    suspend fun saveCustomEqProfile(profile: CustomEqualizerProfile) {
        val cleanName = profile.name.trim()
        if (cleanName.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val existing = CustomEqualizerProfile.decodeListFromJson(prefs[Keys.CUSTOM_EQ_PROFILES_JSON])
                .filterNot { it.name.equals(cleanName, ignoreCase = true) }
            val updated = existing + profile.copy(
                name = cleanName,
                bandsDb = CustomEqualizerProfile.ensureTenBands(profile.bandsDb),
            )
            prefs[Keys.CUSTOM_EQ_PROFILES_JSON] = CustomEqualizerProfile.encodeListToJson(updated)
            prefs[Keys.ACTIVE_CUSTOM_EQ_PROFILE_NAME] = cleanName
            prefs[Keys.EQUALIZER_PRESET] = EqualizerPreset.CUSTOM.name
            prefs[Keys.EQUALIZER_10_BANDS] = CustomEqualizerProfile.ensureTenBands(profile.bandsDb).joinToString(",")
        }
    }

    suspend fun applyCustomEqProfile(profile: CustomEqualizerProfile) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_ENABLED] = true
            prefs[Keys.EQUALIZER_PRESET] = EqualizerPreset.CUSTOM.name
            prefs[Keys.ACTIVE_CUSTOM_EQ_PROFILE_NAME] = profile.name
            prefs[Keys.EQUALIZER_10_BANDS] = CustomEqualizerProfile.ensureTenBands(profile.bandsDb).joinToString(",")
            prefs[Keys.EQUALIZER_PREAMP_DB] = profile.preampDb.coerceIn(-12f, 12f)
            prefs[Keys.EQUALIZER_BASS_DB] = profile.bassDb.coerceIn(-12f, 12f)
            prefs[Keys.EQUALIZER_MID_DB] = profile.midDb.coerceIn(-12f, 12f)
            prefs[Keys.EQUALIZER_TREBLE_DB] = profile.trebleDb.coerceIn(-12f, 12f)
            prefs[Keys.BASS_BOOST_ENABLED] = profile.bassBoostEnabled
            prefs[Keys.BASS_BOOST_STRENGTH] = profile.bassBoostStrength.coerceIn(0, 100)
            prefs[Keys.VIRTUAL_SURROUND_ENABLED] = profile.virtualSurroundEnabled
            prefs[Keys.VIRTUAL_SURROUND_STRENGTH] = profile.virtualSurroundStrength.coerceIn(0, 100)
            prefs[Keys.LOUDNESS_ENABLED] = profile.loudnessEnabled
            prefs[Keys.LOUDNESS_STRENGTH] = profile.loudnessStrength.coerceIn(0, 100)
            prefs[Keys.AUDIO_BALANCE] = profile.balance.coerceIn(-100, 100)
            prefs[Keys.AUDIO_OUTPUT_MODE] = profile.outputMode.name
        }
    }

    suspend fun deleteCustomEqProfile(profileName: String) {
        context.settingsDataStore.edit { prefs ->
            val updated = CustomEqualizerProfile.decodeListFromJson(prefs[Keys.CUSTOM_EQ_PROFILES_JSON])
                .filterNot { it.name.equals(profileName, ignoreCase = true) }
            prefs[Keys.CUSTOM_EQ_PROFILES_JSON] = CustomEqualizerProfile.encodeListToJson(updated)
            if (prefs[Keys.ACTIVE_CUSTOM_EQ_PROFILE_NAME].equals(profileName, ignoreCase = true)) {
                prefs[Keys.ACTIVE_CUSTOM_EQ_PROFILE_NAME] = ""
            }
        }
    }

    suspend fun resetEqualizerDefaults() {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_ENABLED] = false
            prefs[Keys.EQUALIZER_PRESET] = EqualizerPreset.NORMAL.name
            prefs[Keys.EQUALIZER_10_BANDS] = List(EqualizerPreset.BAND_COUNT) { 0f }.joinToString(",")
            prefs[Keys.EQUALIZER_PREAMP_DB] = 0f
            prefs[Keys.EQUALIZER_BASS_DB] = 0f
            prefs[Keys.EQUALIZER_MID_DB] = 0f
            prefs[Keys.EQUALIZER_TREBLE_DB] = 0f
            prefs[Keys.BASS_BOOST_ENABLED] = false
            prefs[Keys.BASS_BOOST_STRENGTH] = 40
            prefs[Keys.VIRTUAL_SURROUND_ENABLED] = false
            prefs[Keys.VIRTUAL_SURROUND_STRENGTH] = 40
            prefs[Keys.LOUDNESS_ENABLED] = false
            prefs[Keys.LOUDNESS_STRENGTH] = 35
            prefs[Keys.AUDIO_BALANCE] = 0
            prefs[Keys.AUDIO_OUTPUT_MODE] = AudioOutputMode.STEREO.name
            prefs[Keys.ACTIVE_CUSTOM_EQ_PROFILE_NAME] = ""
        }
    }

    suspend fun setAlcEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ALC_ENABLED] = enabled }
    }

    suspend fun setRecordingMode(mode: RecordingMode) {
        context.settingsDataStore.edit { it[Keys.RECORDING_MODE] = mode.name }
    }

    suspend fun setRecordingFormat(format: RecordingFormat) {
        context.settingsDataStore.edit { it[Keys.RECORDING_FORMAT] = format.name }
    }

    suspend fun setRecordingQuality(quality: RecordingQuality) {
        context.settingsDataStore.edit { it[Keys.RECORDING_QUALITY] = quality.name }
    }

    suspend fun setRecordingFolderUri(uri: String) {
        context.settingsDataStore.edit { it[Keys.RECORDING_FOLDER_URI] = uri }
    }

    suspend fun setLanguage(language: AppLanguage) {
        AppLocaleResolver.rememberSelection(context, language)
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.tag }
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setTextScale(textScale: TextScaleOption) {
        context.settingsDataStore.edit { it[Keys.TEXT_SCALE] = textScale.name }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setSaveListeningHistory(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SAVE_HISTORY] = enabled }
    }

    suspend fun setTalkBackVerbose(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.TALKBACK_VERBOSE] = enabled }
    }

    suspend fun setExitBehavior(behavior: AppExitBehavior) {
        latestExitBehavior = behavior
        context.settingsDataStore.edit { it[Keys.EXIT_BEHAVIOR] = behavior.name }
    }

    suspend fun setStopOnBluetoothDisconnect(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.STOP_ON_BLUETOOTH_DISCONNECT] = enabled }
    }

    suspend fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_UPDATE_CHECK] = enabled }
    }

    suspend fun setAutoCatalogUpdateEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_CATALOG_UPDATE] = enabled }
    }

    suspend fun setShowSongMetadata(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_SONG_METADATA] = enabled }
    }

    suspend fun recordCatalogSyncUtc(utc: String) {
        context.settingsDataStore.edit { it[Keys.LAST_CATALOG_SYNC_UTC] = utc }
    }

    suspend fun recordUpdateCheckResult(
        checkedAtUtc: String,
        statusCode: String,
        availableVersion: String,
        releaseJson: String,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_UTC] = checkedAtUtc
            prefs[Keys.LAST_UPDATE_STATUS] = statusCode
            prefs[Keys.LAST_AVAILABLE_VERSION] = availableVersion
            prefs[Keys.LAST_AVAILABLE_RELEASE_JSON] = releaseJson
        }
    }

    suspend fun snoozeUpdateVersion(version: String, untilEpochMs: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SNOOZED_UPDATE_VERSION] = version
            prefs[Keys.SNOOZED_UNTIL_EPOCH_MS] = untilEpochMs
        }
    }

    suspend fun setStartupScreen(screen: String) {
        val clean = screen.trim().uppercase().ifBlank { "HOME" }
        context.settingsDataStore.edit { it[Keys.STARTUP_SCREEN] = clean }
    }

    suspend fun setPlaybackBufferSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.PLAYBACK_BUFFER_SECONDS] = seconds.coerceIn(5, 30) }
    }

    suspend fun setMaxReconnectAttempts(attempts: Int) {
        context.settingsDataStore.edit { it[Keys.MAX_RECONNECT_ATTEMPTS] = attempts.coerceIn(1, 10) }
    }

    suspend fun setAutoSkipBrokenStation(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_SKIP_BROKEN_STATION] = enabled }
    }

    suspend fun setFadeOnPlayStopEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.FADE_ON_PLAY_STOP] = enabled }
    }

    suspend fun setNotifyOnStreamError(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOTIFY_ON_STREAM_ERROR] = enabled }
    }

    suspend fun setAnnounceSongChanges(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ANNOUNCE_SONG_CHANGES] = enabled }
    }

    suspend fun setMaxHistoryItems(maxItems: Int) {
        context.settingsDataStore.edit { it[Keys.MAX_HISTORY_ITEMS] = maxItems.coerceIn(50, 500) }
    }

    suspend fun setPlayerVolumePercent(percent: Int) {
        context.settingsDataStore.edit { it[Keys.PLAYER_VOLUME_PERCENT] = percent.coerceIn(5, 100) }
    }

    suspend fun setStreamConnectTimeoutSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.STREAM_CONNECT_TIMEOUT_SECONDS] = seconds.coerceIn(5, 30) }
    }

    suspend fun setLowBandwidthMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LOW_BANDWIDTH_MODE] = enabled }
    }

    suspend fun setKeepScreenAwakeWhilePlaying(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_SCREEN_AWAKE_WHILE_PLAYING] = enabled }
    }

    suspend fun setV464Boolean(key: String, value: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val obj = runCatching {
                org.json.JSONObject(prefs[Keys.V464_PREFS_JSON].orEmpty().ifBlank { "{}" })
            }.getOrDefault(org.json.JSONObject())
            obj.put(key, value)
            prefs[Keys.V464_PREFS_JSON] = obj.toString()
        }
    }

    suspend fun setV464Int(key: String, value: Int) {
        context.settingsDataStore.edit { prefs ->
            val obj = runCatching {
                org.json.JSONObject(prefs[Keys.V464_PREFS_JSON].orEmpty().ifBlank { "{}" })
            }.getOrDefault(org.json.JSONObject())
            obj.put(key, value)
            prefs[Keys.V464_PREFS_JSON] = obj.toString()
        }
    }

    suspend fun setV464String(key: String, value: String) {
        context.settingsDataStore.edit { prefs ->
            val obj = runCatching {
                org.json.JSONObject(prefs[Keys.V464_PREFS_JSON].orEmpty().ifBlank { "{}" })
            }.getOrDefault(org.json.JSONObject())
            obj.put(key, value)
            prefs[Keys.V464_PREFS_JSON] = obj.toString()
        }
    }
}
