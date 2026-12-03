package com.dareworldradio.android.ui.localization

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.dareworldradio.android.domain.model.AppLanguage
import java.util.Locale

/**
 * Provides an immediately localized [android.content.Context] and [Configuration]
 * to the entire Compose tree so switching between Serbian Latin, Serbian Cyrillic,
 * and English takes effect immediately across Android 8.0–15 without restarting.
 */
@Composable
fun ProvideAppLocale(
    language: AppLanguage,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current

    val localizedContext = remember(baseContext, baseConfig, language) {
        val locale = Locale.forLanguageTag(language.tag)
        val newConfig = Configuration(baseConfig).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        baseContext.createConfigurationContext(newConfig)
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
        content = content,
    )
}
