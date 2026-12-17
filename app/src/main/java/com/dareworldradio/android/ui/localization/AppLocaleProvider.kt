// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.localization

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.dareworldradio.android.domain.model.AppLanguage
import java.util.Locale

/**
 * Provides an immediately localized [Context] and [Configuration] to the entire Compose tree
 * so switching between all 15 UI languages (or Automatic = phone language, English fallback)
 * takes effect immediately across Android 8.0–15 without restarting — while keeping the hosting [android.app.Activity]
 * intact in the [ContextWrapper] chain so ActivityResult launchers, back dispatchers, dialogs,
 * and system services never lose their Activity owner.
 */
@Composable
fun ProvideAppLocale(
    language: AppLanguage,
    content: @Composable () -> Unit,
) {
    val currentContext = LocalContext.current
    val baseContext = remember(currentContext) {
        if (currentContext is LocalizedContextWrapper) currentContext.baseContext else currentContext
    }
    val baseConfig = LocalConfiguration.current
    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
    val onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current

    val localizedResourcesContext = remember(baseContext, baseConfig, language) {
        // Automatic resolves to the phone language (or English when unsupported) — never Serbian by default.
        createLocalizedResourcesContext(baseContext, baseConfig, AppLocaleResolver.resolve(language))
    }
    val wrappedContext = remember(baseContext, localizedResourcesContext) {
        LocalizedContextWrapper(
            base = baseContext,
            localizedResourcesContext = localizedResourcesContext,
        )
    }

    val providedValues = buildList<ProvidedValue<*>> {
        add(LocalContext provides wrappedContext)
        add(LocalConfiguration provides localizedResourcesContext.resources.configuration)
        if (activityResultRegistryOwner != null) {
            add(LocalActivityResultRegistryOwner provides activityResultRegistryOwner)
        }
        if (onBackPressedDispatcherOwner != null) {
            add(LocalOnBackPressedDispatcherOwner provides onBackPressedDispatcherOwner)
        }
    }

    CompositionLocalProvider(
        values = providedValues.toTypedArray(),
        content = content,
    )
}

internal fun createLocalizedResourcesContext(
    baseContext: Context,
    baseConfig: Configuration,
    language: AppLanguage,
): Context {
    val locale = Locale.forLanguageTag(AppLocaleResolver.resolve(language).tag)
    Locale.setDefault(locale)
    val newConfig = Configuration(baseConfig).apply {
        setLocales(LocaleList(locale))
        setLayoutDirection(locale)
    }
    return baseContext.createConfigurationContext(newConfig)
}

private class LocalizedContextWrapper(
    base: Context,
    private val localizedResourcesContext: Context,
) : ContextWrapper(base) {

    override fun getResources(): Resources = localizedResourcesContext.resources

    override fun getAssets(): AssetManager = localizedResourcesContext.assets

    override fun createConfigurationContext(overrideConfiguration: Configuration): Context =
        localizedResourcesContext.createConfigurationContext(overrideConfiguration)
}
