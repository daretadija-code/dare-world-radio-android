package com.dareworldradio.android

import com.dareworldradio.android.domain.metadata.NowPlayingMetadataParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class Version404AndroidTests {
    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(dir, "version.json").exists()) return dir
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate Android repository root.")
    }

    @Test
    fun version404_metadata_and_68555_catalog_integrity_match() {
        val root = findRepoRoot()
        val vJson = JSONObject(File(root, "version.json").readText())
        assertEquals("4.1.5", vJson.getString("version"))
        assertEquals("4.1.5.0", vJson.getString("assemblyVersion"))
        assertEquals(40105, vJson.getInt("androidVersionCode"))
        assertEquals("v4.1.5", vJson.getString("releaseTag"))

        val catDir = File(root, "app/src/main/assets/catalog")
        val manifest = JSONObject(File(catDir, "catalog-manifest.json").readText())
        assertEquals("4.1.5", manifest.getString("catalog_version"))
        assertEquals(84516, manifest.getInt("station_count"))
        assertEquals(243, manifest.getInt("country_count"))
        assertEquals(4061, manifest.getInt("city_count"))

        val binBytes = File(catDir, "catalog.db.bin").readBytes()
        val sha = MessageDigest.getInstance("SHA-256").digest(binBytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals(manifest.getString("gzip_sha256"), sha)

        val history = JSONObject(File(catDir, "version-history.json").readText())
        assertEquals("4.1.5", history.getString("latestVersion"))
        assertEquals("4.1.5", history.getJSONArray("releases").getJSONObject(0).getString("version"))
    }

    @Test
    fun nowPlaying_parser_extracts_artist_and_song_and_ignores_station_only() {
        val parsed = NowPlayingMetadataParser.parse(
            rawNowPlaying = "Zdravko Čolić - Ti si mi u krvi",
            stationName = "Radio Primer",
        )
        assertTrue(parsed.hasTrackInfo)
        assertEquals("Zdravko Čolić", parsed.artist)
        assertEquals("Ti si mi u krvi", parsed.title)

        val stationOnly = NowPlayingMetadataParser.parse(
            rawNowPlaying = "Radio Primer",
            stationName = "Radio Primer",
        )
        assertTrue(!stationOnly.hasTrackInfo)
    }

    @Test
    fun playback_service_and_controller_preserve_icy_metadata() {
        val root = findRepoRoot()
        val svc = File(root, "app/src/main/java/com/dareworldradio/android/player/RadioPlaybackService.kt").readText()
        val ctrl = File(root, "app/src/main/java/com/dareworldradio/android/player/RadioPlayerController.kt").readText()
        assertTrue(svc.contains("if (parsed.hasTrackInfo || !liveParsedMetadata.hasTrackInfo)"))
        assertTrue(ctrl.contains("if (parsed.hasTrackInfo)"))
    }
}
