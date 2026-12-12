// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.playlist

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistStreamResolverTest {

    @Test
    fun extractsStreamFromPls() {
        val pls = """
            [playlist]
            NumberOfEntries=1
            File1=https://stream.example.org/live.mp3
            Title1=Example Radio
        """.trimIndent()

        val resolved = PlaylistStreamResolver.extractDirectUrlFromContent(
            originalUrl = "https://stream.example.org/listen.pls",
            content = pls,
        )
        assertEquals("https://stream.example.org/live.mp3", resolved)
    }

    @Test
    fun extractsStreamFromM3u() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1,Example FM
            http://radio.example.org:8000/stream
        """.trimIndent()

        val resolved = PlaylistStreamResolver.extractDirectUrlFromContent(
            originalUrl = "http://radio.example.org/listen.m3u",
            content = m3u,
        )
        assertEquals("http://radio.example.org:8000/stream", resolved)
    }

    @Test
    fun keepsHlsMasterPlaylistUnchangedForExoPlayer() {
        val hls = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=128000
            chunklist.m3u8
        """.trimIndent()

        val original = "https://rtsradio-live.morescreens.com/RTS_1_001/playlist.m3u8"
        val resolved = PlaylistStreamResolver.extractDirectUrlFromContent(original, hls)
        assertEquals(original, resolved)
    }

    @Test
    fun extractsStreamFromAsxAndXspf() {
        val asx = """<asx version="3.0"><entry><ref href="https://asx.example.org/live.aac"/></entry></asx>"""
        val xspf = """<playlist><trackList><track><location>https://xspf.example.org/live.ogg</location></track></trackList></playlist>"""

        assertEquals(
            "https://asx.example.org/live.aac",
            PlaylistStreamResolver.extractDirectUrlFromContent("https://asx.example.org/play.asx", asx),
        )
        assertEquals(
            "https://xspf.example.org/live.ogg",
            PlaylistStreamResolver.extractDirectUrlFromContent("https://xspf.example.org/play.xspf", xspf),
        )
    }

    @Test
    fun extractsSignedMrtPlayHlsUrlFromOfficialPageHtml() {
        val html = """
            <script>
            var source = "https:\/\/vod-c57.interspace.com:443\/channel_abr\/50\/playlist.m3u8?wmsAuthSign=abc123&amp;validminutes=30";
            </script>
        """.trimIndent()

        assertEquals(
            true,
            PlaylistStreamResolver.isMrtPlayLiveUrl("https://play.mrt.com.mk/live/50"),
        )
        assertEquals(
            "https://vod-c57.interspace.com:443/channel_abr/50/playlist.m3u8?wmsAuthSign=abc123&validminutes=30",
            PlaylistStreamResolver.extractMrtPlayStreamUrl("https://play.mrt.com.mk/live/50", html),
        )
    }
}
