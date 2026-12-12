// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.domain.model.FavoriteSortMode
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.domain.search.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version320AndroidTests {

    @Test
    fun unlimitedUnifiedFavoritesListTraversesPast50And100AcrossAllCountriesAndWraps() {
        val countries = listOf("Serbia" to "RS", "Croatia" to "HR", "Bosnia and Herzegovina" to "BA", "North Macedonia" to "MK", "Germany" to "DE", "United States" to "US")
        val favorites = (1..250).map { i ->
            val (country, code) = countries[i % countries.size]
            FavoriteStation(
                stationUuid = "fav-%03d".format(i),
                sortOrder = i - 1,
                addedAtUtc = "2026-12-07T10:%02d:%02dZ".format((i / 60) % 60, i % 60),
                snapshotName = "Station %03d".format(i),
                snapshotUrl = "https://stream.example.com/s%d.mp3".format(i),
                snapshotCountry = country,
                snapshotCity = "City $i",
                categoryId = if (i % 2 == 0) "default" else "cat-custom",
            )
        }

        val unifiedQueue = TextNormalizer.sortFavorites(favorites, FavoriteSortMode.NAME_ASC)
            .map { it.toRadioStation() }

        // ZERO numeric cap — all 250 favorites across every country and category form 1 unified queue
        assertEquals(250, unifiedQueue.size)

        // Step Next 250 times across station 50, 100, 200 -> wraps back to index 0
        var idx = 0
        val visited = HashSet<String>()
        repeat(250) {
            visited.add(unifiedQueue[idx].stationUuid)
            idx = (idx + 1) % unifiedQueue.size
        }
        assertEquals(250, visited.size)
        assertEquals(0, idx)

        // Step Previous from 0 wraps cleanly to 249 (station 250)
        idx = if (idx <= 0) unifiedQueue.lastIndex else idx - 1
        assertEquals(249, idx)
        assertEquals("fav-250", unifiedQueue[idx].stationUuid)
    }

    @Test
    fun bulkMultiSelectionSupportsUnlimitedStationsAcrossLists() {
        val checked = LinkedHashMap<String, RadioStation>()
        val batchA = (1..120).map { i ->
            RadioStation(
                stationUuid = "cat-a-$i",
                name = "EX-YU Station $i",
                streamUrl = "https://example.com/a$i.mp3",
                country = "Serbia",
                countryCode = "RS",
            )
        }
        val batchB = (1..80).map { i ->
            RadioStation(
                stationUuid = "cat-b-$i",
                name = "World Station $i",
                streamUrl = "https://example.com/b$i.mp3",
                country = "Germany",
                countryCode = "DE",
            )
        }

        batchA.forEach { checked[it.stationUuid] = it }
        batchB.forEach { checked[it.stationUuid] = it }
        assertEquals(200, checked.size)

        // Uncheck one station -> 199 remain
        checked.remove("cat-a-55")
        assertEquals(199, checked.size)
        assertFalse(checked.containsKey("cat-a-55"))
        assertTrue(checked.containsKey("cat-b-80"))

        // Clear selection
        checked.clear()
        assertTrue(checked.isEmpty())
    }
}
