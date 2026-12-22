// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.domain.catalog.XyuCountryOrganizer
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.domain.model.RecordingFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Version405AndroidTests {

    @Test
    fun balkanCountries_containsAll10CountriesInOrder_andAllNewLocales() {
        val sample = listOf(
            FacetItem("Serbia", "Serbia", 400, "RS"),
            FacetItem("Montenegro", "Montenegro", 50, "ME"),
            FacetItem("Bosnia and Herzegovina", "Bosnia and Herzegovina", 150, "BA"),
            FacetItem("Slovenia", "Slovenia", 120, "SI"),
            FacetItem("North Macedonia", "North Macedonia", 90, "MK"),
            FacetItem("Croatia", "Croatia", 250, "HR"),
            FacetItem("Albania", "Albania", 60, "AL"),
            FacetItem("Bulgaria", "Bulgaria", 180, "BG"),
            FacetItem("Greece", "Greece", 500, "GR"),
            FacetItem("Romania", "Romania", 320, "RO"),
            FacetItem("Germany", "Germany", 3000, "DE"),
        )
        val balkan = XyuCountryOrganizer.buildBalkanSubCountries(sample, "sr-Latn")
        assertEquals(10, balkan.size)
        assertEquals(
            listOf("RS", "ME", "BA", "SI", "MK", "HR", "AL", "BG", "GR", "RO"),
            balkan.map { it.countryCode },
        )
        assertEquals("Srbija", balkan[0].label)
        assertEquals("Albanija", balkan[6].label)
        assertEquals("Bugarska", balkan[7].label)
        assertEquals("Grčka", balkan[8].label)
        assertEquals("Rumunija", balkan[9].label)

        // Verify v3.8.7 locales added in 4.0.5
        assertEquals("Serbien", XyuCountryOrganizer.localizedXyuDisplayName("RS", "sv"))
        assertEquals("Servië", XyuCountryOrganizer.localizedXyuDisplayName("RS", "nl"))
        assertEquals("Srbsko", XyuCountryOrganizer.localizedXyuDisplayName("RS", "cs"))
        assertEquals("Szerbia", XyuCountryOrganizer.localizedXyuDisplayName("RS", "hu"))
        assertEquals("Сербія", XyuCountryOrganizer.localizedXyuDisplayName("RS", "uk"))
    }

    @Test
    fun recordingFormats_includeFlacAndOpus_andPlaybackStateHasMetadataUnavailable() {
        assertTrue(RecordingFormat.entries.contains(RecordingFormat.FLAC))
        assertTrue(RecordingFormat.entries.contains(RecordingFormat.OPUS))
        assertEquals(".flac", RecordingFormat.FLAC.extension)
        assertEquals(".opus", RecordingFormat.OPUS.extension)

        val state = PlaybackUiState(isMetadataUnavailable = true)
        assertTrue(state.isMetadataUnavailable)
    }
}
