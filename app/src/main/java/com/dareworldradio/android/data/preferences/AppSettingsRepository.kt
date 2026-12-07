package com.dareworldradio.android.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AppThemeMode
import com.dareworldradio.android.domain.model.CatalogScope
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.TextScaleOption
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
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val AUTO_RESUME_AFTER_CALL = booleanPreferencesKey("auto_resume_after_call")
        val SAVE_HISTORY = booleanPreferencesKey("save_listening_history")
        val TALKBACK_VERBOSE = booleanPreferencesKey("talkback_verbose")
        val EXIT_BEHAVIOR = stringPreferencesKey("exit_behavior")
        val STOP_ON_BLUETOOTH_DISCONNECT = booleanPreferencesKey("stop_on_bluetooth_disconnect")
        val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
        val EQUALIZER_PRESET = stringPreferencesKey("equalizer_preset")
        val EQUALIZER_CUSTOM_BANDS = stringPreferencesKey("equalizer_custom_bands_db")
        val ALC_ENABLED = booleanPreferencesKey("alc_enabled")
        val RECORDING_MODE = stringPreferencesKey("recording_mode")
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
        val customBands = prefs[Keys.EQUALIZER_CUSTOM_BANDS]
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull()?.coerceIn(-12, 12) }
            ?.takeIf { it.size == 5 }
            ?: listOf(0, 0, 0, 0, 0)
        AppSettings(
            language = AppLanguage.fromTag(prefs[Keys.LANGUAGE]),
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { name -> AppThemeMode.entries.firstOrNull { it.name == name } }
                ?: AppThemeMode.SYSTEM,
            textScale = TextScaleOption.fromName(prefs[Keys.TEXT_SCALE]),
            catalogScope = CatalogScope.fromName(prefs[Keys.CATALOG_SCOPE]),
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            autoResumeAfterCall = prefs[Keys.AUTO_RESUME_AFTER_CALL] ?: true,
            saveListeningHistory = prefs[Keys.SAVE_HISTORY] ?: true,
            talkBackVerbose = prefs[Keys.TALKBACK_VERBOSE] ?: true,
            exitBehavior = exitBehavior,
            stopOnBluetoothDisconnect = prefs[Keys.STOP_ON_BLUETOOTH_DISCONNECT] ?: false,
            equalizerEnabled = prefs[Keys.EQUALIZER_ENABLED] ?: false,
            equalizerPreset = EqualizerPreset.fromName(prefs[Keys.EQUALIZER_PRESET]),
            equalizerCustomBandsDb = customBands,
            alcEnabled = prefs[Keys.ALC_ENABLED] ?: false,
            recordingMode = RecordingMode.fromName(prefs[Keys.RECORDING_MODE]),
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
        )
    }

    suspend fun setCatalogScope(scope: CatalogScope) {
        context.settingsDataStore.edit { it[Keys.CATALOG_SCOPE] = scope.name }
    }

    suspend fun setAutoResumeAfterCall(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_RESUME_AFTER_CALL] = enabled }
    }

    suspend fun setEqualizerEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.EQUALIZER_ENABLED] = enabled }
    }

    suspend fun setEqualizerPreset(preset: EqualizerPreset) {
        context.settingsDataStore.edit { it[Keys.EQUALIZER_PRESET] = preset.name }
    }

    suspend fun setEqualizerCustomBandsDb(bandsDb: List<Int>) {
        val clean = List(5) { idx -> (bandsDb.getOrNull(idx) ?: 0).coerceIn(-12, 12) }
        context.settingsDataStore.edit {
            it[Keys.EQUALIZER_CUSTOM_BANDS] = clean.joinToString(",")
            it[Keys.EQUALIZER_PRESET] = EqualizerPreset.CUSTOM.name
        }
    }

    suspend fun setAlcEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ALC_ENABLED] = enabled }
    }

    suspend fun setRecordingMode(mode: RecordingMode) {
        context.settingsDataStore.edit { it[Keys.RECORDING_MODE] = mode.name }
    }

    suspend fun setRecordingFolderUri(uri: String) {
        context.settingsDataStore.edit { it[Keys.RECORDING_FOLDER_URI] = uri }
    }

    suspend fun setLanguage(language: AppLanguage) {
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
}
