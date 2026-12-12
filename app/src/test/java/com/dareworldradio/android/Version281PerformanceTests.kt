// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.catalog.StationPageResult
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.CountryViewMode
import com.dareworldradio.android.ui.RadioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class Version281PerformanceTests {

    @Test
    fun radioStationCachesSubtitleAndAccessibleDescriptionsAcrossReads() {
        val station = RadioStation(
            stationUuid = "961d91a2-0601-11e8-ae97-52543be04c81",
            name = "BN Radio Bijeljina",
            streamUrl = "https://stream.radiobn.net/;.mp3",
            country = "Bosnia and Herzegovina",
            countryCode = "BA",
            city = "Bijeljina",
            tags = "folk, pop, balkan",
            language = "serbian",
            codec = "mp3",
            bitrate = 192,
        )

        val sub1 = station.subtitle
        val sub2 = station.subtitle
        assertSame("subtitle should be lazily cached without re-allocating on scroll", sub1, sub2)
        assertTrue(sub1.contains("Bijeljina"))
        assertTrue(sub1.contains("MP3 192kbps"))

        val descVerbose1 = station.accessibleDescription(verbose = true)
        val descVerbose2 = station.accessibleDescription(verbose = true)
        assertSame("verbose accessibleDescription should be cached", descVerbose1, descVerbose2)

        val descConcise1 = station.accessibleDescription(verbose = false)
        val descConcise2 = station.accessibleDescription(verbose = false)
        assertSame("concise accessibleDescription should be cached", descConcise1, descConcise2)
        assertEquals("BN Radio Bijeljina, Bosnia and Herzegovina", descConcise1)
    }

    @Test
    fun paginationConstantsSupportSmoothLargeCatalogScrolling() {
        assertTrue("Initial page should load fast (<= 60 stations)", RadioViewModel.INITIAL_PAGE_SIZE in 30..60)
        assertTrue("Incremental page should be moderate (<= 100 stations)", RadioViewModel.NEXT_PAGE_SIZE in 40..100)
        assertTrue("Max loaded stations must support 500+ stations seamlessly", RadioViewModel.MAX_LOADED_STATIONS >= 1000)

        val page = StationPageResult(
            stations = List(50) { idx ->
                RadioStation(
                    stationUuid = "st-$idx",
                    name = "Station $idx",
                    streamUrl = "https://example.com/$idx.mp3",
                )
            },
            totalCount = 503,
            hasMore = true,
        )
        assertEquals(50, page.stations.size)
        assertTrue(page.hasMore)
        assertEquals(503, page.totalCount)
        assertEquals(2, CountryViewMode.entries.size)
    }
}
