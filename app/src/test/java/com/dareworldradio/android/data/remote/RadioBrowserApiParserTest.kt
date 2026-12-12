// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserApiParserTest {

    @Test
    fun parsesValidStationsDeduplicatesUrlsAndDetectsHls() {
        val sampleJson = """
            [
              {
                "stationuuid": "uuid-1",
                "name": "Radio Beograd 1",
                "url": "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8",
                "url_resolved": "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8",
                "country": "Serbia",
                "countrycode": "rs",
                "state": "Beograd",
                "tags": "news,public",
                "language": "serbian",
                "codec": "AAC",
                "bitrate": 128,
                "votes": 420,
                "clickcount": 1200,
                "hls": 1
              },
              {
                "stationuuid": "uuid-duplicate-url",
                "name": "Duplicate Stream",
                "url": "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8",
                "url_resolved": "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8"
              },
              {
                "stationuuid": "uuid-invalid-scheme",
                "name": "Bad Scheme",
                "url": "ftp://example.org/radio.mp3"
              }
            ]
        """.trimIndent()

        val parsed = RadioBrowserApiClient.parseStationsJson(sampleJson)

        assertEquals(1, parsed.size)
        val first = parsed.first()
        assertEquals("uuid-1", first.stationUuid)
        assertEquals("RS", first.countryCode)
        assertTrue(first.isHls)
        assertEquals("radio-browser.info", first.source)
    }

    @Test
    fun handlesNullJsonFieldsAndCleansWhitespaceInStationNames() {
        val sampleJson = """
            [
              {
                "stationuuid": "uuid-null-fields",
                "name": "  Radio\n\tBeograd   202 ",
                "url": "https://example.org/202.mp3",
                "url_resolved": null,
                "country": "Serbia",
                "countrycode": "RS",
                "state": null,
                "tags": null,
                "language": null,
                "codec": "MP3",
                "bitrate": 128
              }
            ]
        """.trimIndent()

        val parsed = RadioBrowserApiClient.parseStationsJson(sampleJson)
        assertEquals(1, parsed.size)
        val station = parsed.first()
        assertEquals("Radio Beograd 202", station.name)
        assertEquals("", station.city)
        assertEquals("", station.tags)
        assertEquals("", station.resolvedUrl)
    }
}
