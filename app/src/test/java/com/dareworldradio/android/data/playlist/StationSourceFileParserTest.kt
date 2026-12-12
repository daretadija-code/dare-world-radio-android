// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StationSourceFileParserTest {

    @Test
    fun parsesBelamiRadioNisM3u() {
        val m3u = """
            #EXTM3U
            #EXTINF:0,Belami FOLK
            http://89.216.116.178:8000/;
        """.trimIndent()

        val parsed = StationSourceFileParser.parse(m3u, "Belami Radio Niš.m3u")
        assertEquals(1, parsed.size)
        assertEquals("Belami Radio Niš", parsed[0].name)
        assertEquals("Belami FOLK", parsed[0].originalTitle)
        assertEquals("http://89.216.116.178:8000/;", parsed[0].streamUrl)
        assertEquals(StationSourceFormat.M3U, parsed[0].sourceFormat)
        assertFalse(parsed[0].isHls)
    }

    @Test
    fun parsesDelfinRadioProkupljePls() {
        val pls = """
            [playlist]
            NumberOfEntries=1
            File1=http://s3.voscast.com:9210/
            Title1=Radio Delfin JS
            Length1=-1
            Version=2
        """.trimIndent()

        val parsed = StationSourceFileParser.parse(pls, "Delfin Radio Prokuplje.pls")
        assertEquals(1, parsed.size)
        assertEquals("Delfin Radio Prokuplje", parsed[0].name)
        assertEquals("Radio Delfin JS", parsed[0].originalTitle)
        assertEquals("http://s3.voscast.com:9210/", parsed[0].streamUrl)
        assertEquals(StationSourceFormat.PLS, parsed[0].sourceFormat)
        assertFalse(parsed[0].isHls)
    }

    @Test
    fun parsesMultiEntryPlsInOrder() {
        val pls = """
            [playlist]
            NumberOfEntries=2
            File2=https://stream.example.org/second.mp3
            Title2=Second Station
            File1=https://stream.example.org/first.m3u8
            Title1=First Station
        """.trimIndent()

        val parsed = StationSourceFileParser.parse(pls, "playlist.pls")
        assertEquals(2, parsed.size)
        assertEquals("First Station", parsed[0].name)
        assertTrue(parsed[0].isHls)
        assertEquals("Second Station", parsed[1].name)
        assertFalse(parsed[1].isHls)
    }

    @Test
    fun parsesMultiStationTxtFilesCompletely() {
        val txt1 = """
            http://webtvstream.bhtelecom.ba/radio_hit_fm.m3u8

            Moj radio 
            http://webtvstream.bhtelecom.ba/moj_radio.m3u8
            Kalman radio:

            http://webtvstream.bhtelecom.ba/kalman_radio.m3u8
        """.trimIndent()

        val parsed1 = StationSourceFileParser.parse(txt1, "Linkovi radia od moja web tv server.txt")
        assertEquals(3, parsed1.size)
        assertEquals("http://webtvstream.bhtelecom.ba/radio_hit_fm.m3u8", parsed1[0].streamUrl)
        assertEquals("Moj radio", parsed1[1].name)
        assertEquals("http://webtvstream.bhtelecom.ba/moj_radio.m3u8", parsed1[1].streamUrl)
        assertEquals("Kalman radio", parsed1[2].name)
        assertEquals("http://webtvstream.bhtelecom.ba/kalman_radio.m3u8", parsed1[2].streamUrl)
        assertTrue(parsed1.all { it.isHls })

        val txt2 = """
            Ask radio:
            http://webtvstream.bhtelecom.ba/radio_ask.m3u8
            Hit fm:
            http://webtvstream.bhtelecom.ba/radio_hit_fm.m3u8
        """.trimIndent()

        val parsed2 = StationSourceFileParser.parse(txt2, "Linkovi za hit fm i radio ask bh telecom server.txt")
        assertEquals(2, parsed2.size)
        assertEquals("Ask radio", parsed2[0].name)
        assertEquals("Hit fm", parsed2[1].name)
    }

    @Test
    fun parsesSingleStationTxtUsingFileNameAndDeduplicatesCanonicalUrls() {
        val txt = "http://webtvstream.bhtelecom.ba/radio_valentino.m3u8"
        val parsed = StationSourceFileParser.parse(txt, "Radio valentino.txt")
        assertEquals(1, parsed.size)
        assertEquals("Radio valentino", parsed[0].name)
        assertTrue(parsed[0].isHls)

        val candidates = parsed + StationSourceFileParser.parse(
            "#EXTM3U\n#EXTINF:0,Belami FOLK\nhttp://89.216.116.178:8000/;",
            "Belami Radio Niš.m3u",
        )
        val dedup = StationSourceFileParser.filterDuplicates(
            candidates = candidates,
            existingUrls = listOf("http://195.222.59.146/radio_valentino.m3u8"),
        )
        assertEquals(1, dedup.duplicateStations.size)
        assertEquals("Radio valentino", dedup.duplicateStations[0].name)
        assertEquals(1, dedup.newStations.size)
        assertEquals("Belami Radio Niš", dedup.newStations[0].name)
    }
}
