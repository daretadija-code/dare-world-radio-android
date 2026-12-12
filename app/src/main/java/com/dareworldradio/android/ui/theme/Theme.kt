// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.dareworldradio.android.domain.model.AppThemeMode
import com.dareworldradio.android.domain.model.TextScaleOption

val LocalIsHighContrast = compositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Color(0xFF0D47A1),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF001B3D),
    secondary = Color(0xFF1565C0),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFBF360C),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAFAFC),
    onBackground = Color(0xFF121316),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121316),
    surfaceVariant = Color(0xFFE8ECF4),
    onSurfaceVariant = Color(0xFF2E3542),
    outline = Color(0xFF5A6373),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF90CAF9),
    onPrimary = Color(0xFF002F6C),
    primaryContainer = Color(0xFF0D47A1),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFF81D4FA),
    onSecondary = Color(0xFF003547),
    tertiary = Color(0xFFFFB74D),
    onTertiary = Color(0xFF3E2723),
    background = Color(0xFF101216),
    onBackground = Color(0xFFF2F4F8),
    surface = Color(0xFF181C22),
    onSurface = Color(0xFFF2F4F8),
    surfaceVariant = Color(0xFF262C36),
    onSurfaceVariant = Color(0xFFD5DCE8),
    outline = Color(0xFF8E99AB),
)

private val HighContrastColors = darkColorScheme(
    primary = Color(0xFFFFFF00),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF000000),
    onPrimaryContainer = Color(0xFFFFFF00),
    secondary = Color(0xFF00FFFF),
    onSecondary = Color(0xFF000000),
    tertiary = Color(0xFFFFFF00),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF111111),
    onSurfaceVariant = Color(0xFFFFFFFF),
    outline = Color(0xFFFFFFFF),
    error = Color(0xFFFF6E6E),
    onError = Color(0xFF000000),
)

@Composable
fun DareWorldRadioTheme(
    themeMode: AppThemeMode,
    textScale: TextScaleOption = TextScaleOption.NORMAL,
    content: @Composable () -> Unit,
) {
    val isHighContrast = themeMode == AppThemeMode.HIGH_CONTRAST
    val colorScheme = when (themeMode) {
        AppThemeMode.SYSTEM -> if (isSystemInDarkTheme()) DarkColors else LightColors
        AppThemeMode.LIGHT -> LightColors
        AppThemeMode.DARK -> DarkColors
        AppThemeMode.HIGH_CONTRAST -> HighContrastColors
    }

    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = (currentDensity.fontScale * textScale.factor).coerceIn(0.85f, 2.5f),
    )

    CompositionLocalProvider(
        LocalIsHighContrast provides isHighContrast,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
