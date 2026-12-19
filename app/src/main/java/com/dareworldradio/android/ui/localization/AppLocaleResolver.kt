// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.localization

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import com.dareworldradio.android.domain.model.AppLanguage
import java.util.Locale

/**
 * Single source of truth for the effective UI language (3.8.5).
 *
 * Rules:
 * 1. Automatic ([AppLanguage.SYSTEM]) is the default for new installations and follows the
 *    Android phone language list in order (first supported language wins).
 * 2. On Android 13+ a per-app language chosen in the Android system settings
 *    ("App languages") is honored while Automatic is active.
 * 3. English is the fallback when no phone language is supported — never Serbian.
 * 4. A language chosen manually inside the app always takes priority.
 *
 * The selected language is mirrored synchronously in SharedPreferences so that services,
 * notifications and background workers (which cannot wait for DataStore) use the same language.
 */
object AppLocaleResolver {
    private const val PREFS_NAME = "dwr_app_locale"
    private const val KEY_LANGUAGE = "language_tag"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var selectedLanguage: AppLanguage = AppLanguage.SYSTEM
        private set

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        val app = context.applicationContext ?: context
        appContext = app
        selectedLanguage = AppLanguage.fromTag(
            runCatching {
                app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null)
            }.getOrNull()
        )
        initialized = true
    }

    private fun ensureInit(context: Context) {
        if (!initialized) init(context)
    }

    /** Persists the in-app choice synchronously (mirror of the DataStore preference)
     *  and syncs Android 13–17 per-app LocaleManager (including Samsung One UI). */
    fun rememberSelection(context: Context, language: AppLanguage) {
        ensureInit(context)
        val changed = selectedLanguage != language
        selectedLanguage = language
        if (changed) {
            runCatching {
                (context.applicationContext ?: context)
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LANGUAGE, language.tag)
                    .apply()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val lm = (context.applicationContext ?: context).getSystemService(LocaleManager::class.java)
                val targetList = if (language.isSystem) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(language.tag)
                }
                if (lm != null && lm.applicationLocales != targetList) {
                    lm.applicationLocales = targetList
                }
            }
        }
    }

    /** Ordered phone language tags (per-app system language on Android 13–17 first). */
    fun systemLanguageTags(contextOverride: Context? = null): List<String> {
        val ctx = contextOverride ?: appContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ctx != null) {
            val appLocales = runCatching {
                ctx.getSystemService(LocaleManager::class.java)?.applicationLocales
            }.getOrNull()
            if (appLocales != null && !appLocales.isEmpty) return appLocales.toTagList()
        }
        val sysList = runCatching { Resources.getSystem().configuration.locales.toTagList() }.getOrDefault(emptyList())
        return sysList.ifEmpty { listOf(AppLanguage.FALLBACK.tag) }
    }

    /** Concrete language actually used for the UI. Never returns [AppLanguage.SYSTEM]. */
    fun resolve(language: AppLanguage): AppLanguage =
        if (language.isSystem) AppLanguage.resolveFromLanguageTags(systemLanguageTags()) else language

    fun effectiveTag(language: AppLanguage): String = resolve(language).tag

    fun localeFor(language: AppLanguage): Locale = Locale.forLanguageTag(resolve(language).tag)

    /**
     * Wraps a (service / worker / receiver) context so its resources use the effective app language.
     */
    fun wrap(base: Context): Context {
        ensureInit(base)
        val locale = localeFor(selectedLanguage)
        val config = Configuration(base.resources.configuration).apply {
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }

    private fun LocaleList.toTagList(): List<String> =
        (0 until size()).mapNotNull { idx -> get(idx)?.toLanguageTag() }
}

/** Effective BCP-47 tag for plural rules, version history and country names. */
fun AppLanguage.effectiveTag(): String = AppLocaleResolver.effectiveTag(this)

/** Effective concrete language (Automatic resolved to the phone language or English). */
fun AppLanguage.effective(): AppLanguage = AppLocaleResolver.resolve(this)
