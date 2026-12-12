// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.data.playlist.StationSourceFileParser
import com.dareworldradio.android.data.playlist.StationSourceFormat
import com.dareworldradio.android.data.remote.GitHubSubmissionClient
import com.dareworldradio.android.data.remote.StationSubmissionDraft
import com.dareworldradio.android.data.remote.SubmissionStatus
import com.dareworldradio.android.domain.catalog.XyuCountryOrganizer
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.BrowseFilter
import com.dareworldradio.android.domain.model.DeletedFavoriteEntry
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.domain.model.StationSortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version300AndroidTests {

    @Test
    fun gitHubSubmissionClientValidatesDraftsAndBuildsPreFilledIssueUrl() {
        val invalidName = GitHubSubmissionClient.validateDraft(
            StationSubmissionDraft(name = "test", country = "Slovenija", streamUrl = "https://live.radio.si/Kranj")
        )
        assertFalse(invalidName.isValid)
        assertEquals("name", invalidName.errorKey)

        val invalidUrl = GitHubSubmissionClient.validateDraft(
            StationSubmissionDraft(name = "Radio Kranj", country = "Slovenija", streamUrl = "ftp://bad.example/stream")
        )
        assertFalse(invalidUrl.isValid)
        assertEquals("stream_url", invalidUrl.errorKey)

        val validDraft = StationSubmissionDraft(
            name = "Radio Kranj",
            country = "Slovenija",
            city = "Kranj",
            streamUrl = "https://live.radio.si/Kranj",
            genre = "Pop, Local",
            website = "https://radio-kranj.si/",
            notes = "Gorenjska lokalna stanica",
        )
        assertTrue(GitHubSubmissionClient.validateDraft(validDraft).isValid)

        val url = GitHubSubmissionClient.buildPreFilledIssueFormUrl(validDraft, platform = "Android")
        assertTrue(url.startsWith("https://github.com/daretadija-code/dare-world-radio/issues/new?"))
        assertTrue(url.contains("template=station-submission.yml"))
        assertTrue(url.contains("station_name=Radio+Kranj"))
        assertTrue(url.contains("platform=Android"))
    }

    @Test
    fun gitHubSubmissionClientParsesPublicIssuesJsonAndStatuses() {
        val sampleJson = """
            [
              {
                "number": 42,
                "title": "[Station] Radio Kranj (Slovenija)",
                "html_url": "https://github.com/daretadija-code/dare-world-radio/issues/42",
                "state": "open",
                "created_at": "2026-12-07T10:00:00Z",
                "updated_at": "2026-12-07T10:05:00Z",
                "labels": [
                  {"name": "station-submission"},
                  {"name": "pending"}
                ],
                "body": "### Naziv radio-stanice\nRadio Kranj\n\n### Država\nSlovenija\n\n### Grad\nKranj\n\n### Stream URL\nhttps://live.radio.si/Kranj\n\n### Žanr / kategorija\nPop\n\n### Zvanični sajt\nhttps://radio-kranj.si/\n\n### Napomena / opis\nTest\n\n### Platforma\nAndroid"
              },
              {
                "number": 43,
                "title": "[Station] Val 202 (Slovenija)",
                "html_url": "https://github.com/daretadija-code/dare-world-radio/issues/43",
                "state": "closed",
                "created_at": "2026-12-07T11:00:00Z",
                "updated_at": "2026-12-07T11:10:00Z",
                "labels": [
                  {"name": "station-submission"},
                  {"name": "approved"}
                ],
                "body": "### Naziv radio-stanice\nVal 202\n\n### Država\nSlovenija\n\n### Stream URL\nhttps://mp3.rtvslo.si/val202"
              }
            ]
        """.trimIndent()

        val parsed = GitHubSubmissionClient.parseIssuesJson(sampleJson)
        assertEquals(2, parsed.size)
        assertEquals(SubmissionStatus.PENDING, parsed[0].status)
        assertEquals("Radio Kranj", parsed[0].stationName)
        assertEquals("Slovenija", parsed[0].country)
        assertEquals("Kranj", parsed[0].city)
        assertEquals("https://live.radio.si/Kranj", parsed[0].streamUrl)
        assertEquals("Android", parsed[0].platform)

        assertEquals(SubmissionStatus.APPROVED, parsed[1].status)
        assertEquals("Val 202", parsed[1].stationName)
    }

    @Test
    fun stationSourceFileParserSupportsJsonAndCsvWithDeduplication() {
        val json = """
            [
              {"name": "Radio Kranj", "url": "https://live.radio.si/Kranj", "country": "Slovenia", "city": "Kranj", "genre": "Pop"},
              {"name": "Val 202", "url": "https://mp3.rtvslo.si/val202", "country": "Slovenia", "city": "Ljubljana"}
            ]
        """.trimIndent()
        val jsonParsed = StationSourceFileParser.parse(json, "slovenia.json")
        assertEquals(2, jsonParsed.size)
        assertEquals(StationSourceFormat.JSON, jsonParsed[0].sourceFormat)
        assertEquals("Kranj", jsonParsed[0].city)

        val csv = """
            name,stream_url,country,city,genre
            Radio Celje,https://live.radio.si/Celje,Slovenia,Celje,Pop
            Radio Ptuj,https://live.radio.si/Ptuj,Slovenia,Ptuj,Folk
        """.trimIndent()
        val csvParsed = StationSourceFileParser.parse(csv, "stations.csv")
        assertEquals(2, csvParsed.size)
        assertEquals(StationSourceFormat.CSV, csvParsed[0].sourceFormat)
        assertEquals("Radio Celje", csvParsed[0].name)

        val dedup = StationSourceFileParser.filterDuplicates(
            candidates = csvParsed,
            existingUrls = listOf("http://live.radio.si/Celje/"),
        )
        assertEquals(1, dedup.newStations.size)
        assertEquals("Radio Ptuj", dedup.newStations.first().name)
        assertEquals(1, dedup.duplicateStations.size)
    }

    @Test
    fun xyuCountryOrganizerLocalizesMontenegroAsCrnaGoraWithoutLosingSqlKey() {
        val raw = listOf(
            FacetItem(key = "Montenegro", label = "Montenegro", count = 91, countryCode = "ME"),
            FacetItem(key = "Serbia", label = "Serbia", count = 707, countryCode = "RS"),
            FacetItem(key = "Slovenia", label = "Slovenia", count = 180, countryCode = "SI"),
        )
        val latn = XyuCountryOrganizer.buildXyuSubCountries(raw, "sr-Latn")
        val meLatn = latn.first { it.countryCode == "ME" }
        assertEquals("Montenegro", meLatn.key)
        assertEquals("Crna Gora", meLatn.label)

        val cyrl = XyuCountryOrganizer.buildXyuSubCountries(raw, "sr-Cyrl")
        val meCyrl = cyrl.first { it.countryCode == "ME" }
        assertEquals("Црна Гора", meCyrl.label)
    }

    @Test
    fun deletedFavoriteEntryRestoresToTopAndSettingsExposeSeparateUpdateToggles() {
        val deleted = DeletedFavoriteEntry(
            id = 7L,
            stationUuid = "dwr-v27-b9ffc1d2681ea781",
            snapshotName = "Radio Kranj",
            snapshotUrl = "https://live.radio.si/Kranj",
            snapshotCountry = "Slovenia",
            snapshotCity = "Kranj",
            deletedAtUtc = "2026-12-07T12:00:00Z",
        )
        val restored = deleted.toFavoriteStation("2026-12-07T13:00:00Z")
        assertEquals(0, restored.sortOrder)
        assertEquals("Radio Kranj", restored.snapshotName)

        val defaults = AppSettings()
        assertTrue(defaults.autoUpdateCheckEnabled)
        assertTrue(defaults.autoCatalogUpdateEnabled)
        assertTrue(defaults.showSongMetadata)

        val alphaFilter = BrowseFilter(country = "Slovenia", sortOrder = StationSortOrder.NAME_ASC)
        assertEquals(StationSortOrder.NAME_ASC, alphaFilter.sortOrder)
    }
}
