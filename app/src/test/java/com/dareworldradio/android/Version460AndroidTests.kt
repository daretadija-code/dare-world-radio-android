// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.player.RadioPlaybackService
import com.dareworldradio.android.ui.screens.SettingsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Version460AndroidTests {

    @Test
    fun settingsCategories_hasAll30FunctionalCategories() {
        assertEquals(30, SettingsCategory.entries.size)
        assertTrue(SettingsCategory.entries.contains(SettingsCategory.NETWORK_QUALITY))
        assertTrue(SettingsCategory.entries.contains(SettingsCategory.AUDIO_OUTPUT_ROUTING))
        assertTrue(SettingsCategory.entries.contains(SettingsCategory.BACKGROUND_POWER))
        assertTrue(SettingsCategory.entries.contains(SettingsCategory.STORAGE_CACHE))
        assertTrue(SettingsCategory.entries.contains(SettingsCategory.DATA_TRANSFER))
        assertTrue(SettingsCategory.entries.contains(SettingsCategory.PRIVACY_PERMISSIONS))
        assertTrue(SettingsCategory.entries.contains(SettingsCategory.DIAGNOSTICS_REPORTING))
    }

    @Test
    fun defaultPlayerVolume_is50Percent_withoutTouchingSystemVolume() {
        val defaults = AppSettings()
        assertEquals(50, defaults.playerVolumePercent)
        assertEquals(0.50f, RadioPlaybackService.DEFAULT_SAFE_PLAYBACK_VOLUME, 0.001f)
        assertEquals(15, defaults.streamConnectTimeoutSeconds)
    }
}
