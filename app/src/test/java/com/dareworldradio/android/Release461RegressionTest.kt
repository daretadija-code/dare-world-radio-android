// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only

package com.dareworldradio.android

import com.dareworldradio.android.data.remote.RadioBrowserApiClient
import com.dareworldradio.android.ui.screens.SettingsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Release461RegressionTest {

    @Test
    fun allThirtySettingsCategoriesExist() {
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
    fun radioBrowserJsonParserDeduplicatesAndFiltersInvalidStreams() {
        val sample = """
            [
              {"stationuuid":"u1","name":"Radio One","url":"https://stream1.example/live","url_resolved":"https://stream1.example/live","country":"Serbia","countrycode":"RS","state":"Belgrade","tags":"pop,rock","language":"serbian","codec":"MP3","bitrate":128,"votes":50,"clickcount":100,"hls":0},
              {"stationuuid":"u2","name":"Duplicate Stream","url":"https://stream1.example/live","url_resolved":"https://stream1.example/live","country":"Serbia","countrycode":"RS"},
              {"stationuuid":"u3","name":"Invalid Scheme","url":"ftp://bad.example/live","url_resolved":"ftp://bad.example/live"}
            ]
        """.trimIndent()
        val parsed = RadioBrowserApiClient.parseStationsJson(sample)
        assertEquals(1, parsed.size)
        assertEquals("u1", parsed[0].stationUuid)
        assertEquals("Radio One", parsed[0].name)
        assertEquals("RS", parsed[0].countryCode)
    }
}
