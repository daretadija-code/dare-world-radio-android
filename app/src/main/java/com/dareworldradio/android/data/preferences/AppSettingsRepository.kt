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
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val SAVE_HISTORY = booleanPreferencesKey("save_listening_history")
        val TALKBACK_VERBOSE = booleanPreferencesKey("talkback_verbose")
        val EXIT_BEHAVIOR = stringPreferencesKey("exit_behavior")
        val STOP_ON_BLUETOOTH_DISCONNECT = booleanPreferencesKey("stop_on_bluetooth_disconnect")
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check_enabled")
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
        AppSettings(
            language = AppLanguage.fromTag(prefs[Keys.LANGUAGE]),
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { name -> AppThemeMode.entries.firstOrNull { it.name == name } }
                ?: AppThemeMode.SYSTEM,
            textScale = TextScaleOption.fromName(prefs[Keys.TEXT_SCALE]),
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            saveListeningHistory = prefs[Keys.SAVE_HISTORY] ?: true,
            talkBackVerbose = prefs[Keys.TALKBACK_VERBOSE] ?: true,
            exitBehavior = exitBehavior,
            stopOnBluetoothDisconnect = prefs[Keys.STOP_ON_BLUETOOTH_DISCONNECT] ?: false,
            autoUpdateCheckEnabled = prefs[Keys.AUTO_UPDATE_CHECK] ?: true,
            lastUpdateCheckUtc = prefs[Keys.LAST_UPDATE_CHECK_UTC] ?: "",
            lastUpdateStatus = prefs[Keys.LAST_UPDATE_STATUS] ?: "",
            lastAvailableVersion = prefs[Keys.LAST_AVAILABLE_VERSION] ?: "",
            lastAvailableReleaseJson = prefs[Keys.LAST_AVAILABLE_RELEASE_JSON] ?: "",
            snoozedUpdateVersion = prefs[Keys.SNOOZED_UPDATE_VERSION] ?: "",
            snoozedUntilEpochMs = prefs[Keys.SNOOZED_UNTIL_EPOCH_MS] ?: 0L,
        )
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
