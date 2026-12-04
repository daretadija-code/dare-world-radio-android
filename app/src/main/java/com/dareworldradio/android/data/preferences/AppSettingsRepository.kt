package com.dareworldradio.android.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_tag")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TEXT_SCALE = stringPreferencesKey("text_scale")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val SAVE_HISTORY = booleanPreferencesKey("save_listening_history")
        val TALKBACK_VERBOSE = booleanPreferencesKey("talkback_verbose")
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
        AppSettings(
            language = AppLanguage.fromTag(prefs[Keys.LANGUAGE]),
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { name -> AppThemeMode.entries.firstOrNull { it.name == name } }
                ?: AppThemeMode.SYSTEM,
            textScale = TextScaleOption.fromName(prefs[Keys.TEXT_SCALE]),
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            saveListeningHistory = prefs[Keys.SAVE_HISTORY] ?: true,
            talkBackVerbose = prefs[Keys.TALKBACK_VERBOSE] ?: true,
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
}
