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

// Dare World Radio 3.8.3 Unified Daylight Broadcast Light Palette (aligned with Windows LightTheme)
private val LightColors = lightColorScheme(
    primary = Color(0xFF1251B5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF0C2256),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = Color(0xFFD97706),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF3F6FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE9F0FA),
    onSurfaceVariant = Color(0xFF3B4A63),
    outline = Color(0xFF64748B),
)

// Dare World Radio 3.8.3 Unified Midnight Broadcast Dark Palette (aligned with Windows DarkTheme)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF061733),
    primaryContainer = Color(0xFF1D3B72),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF042538),
    secondaryContainer = Color(0xFF163354),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF3B2200),
    background = Color(0xFF0A1222),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0E1930),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF15233E),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF3B5580),
)

// Strict AAA High-Contrast Accessibility Palette (preserved untouched for low-vision users)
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
