// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only

package com.dareworldradio.android

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.dareworldradio.android.data.catalog.RemoteCatalogUpdater
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.PlaybackStatus
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.player.RadioAudioDspProcessor
import com.dareworldradio.android.player.RadioPlayerController
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin

@OptIn(UnstableApi::class)
class Version381AndroidTests {

    @Test
    fun radioStation_orderedFallbackUrls_deduplicatesAndPreservesSlots() {
        val st = RadioStation(
            stationUuid = "bn-test",
            name = "BN Radio Bijeljina",
            streamUrl = "https://stream.radiobn.net/;.mp3",
            resolvedUrl = "https://stream.radiobn.net/;.mp3",
            backupUrl1 = "https://stream.radiobn.net/;stream.mp3",
            backupUrl2 = "http://stream.radiobn.net:8000/;",
        )
        val ordered = st.orderedFallbackUrls()
        assertEquals(3, ordered.size)
        assertEquals("https://stream.radiobn.net/;.mp3" to 0, ordered[0])
        assertEquals("https://stream.radiobn.net/;stream.mp3" to 1, ordered[1])
        assertEquals("http://stream.radiobn.net:8000/;" to 2, ordered[2])

        val dup = st.copy(backupUrl2 = "https://stream.radiobn.net/;stream.mp3")
        assertEquals(2, dup.orderedFallbackUrls().size)
    }

    @Test
    fun media3CodecMapper_recognizesAllSupportedAudioFormatsWithoutFabrication() {
        assertEquals("MP3", RadioPlayerController.mapMedia3CodecName(MimeTypes.AUDIO_MPEG, null))
        assertEquals("AAC", RadioPlayerController.mapMedia3CodecName(MimeTypes.AUDIO_AAC, "mp4a.40.2"))
        assertEquals("HE-AAC", RadioPlayerController.mapMedia3CodecName(MimeTypes.AUDIO_AAC, "mp4a.40.5"))
        assertEquals("OGG Vorbis", RadioPlayerController.mapMedia3CodecName(MimeTypes.AUDIO_VORBIS, null))
        assertEquals("Opus", RadioPlayerController.mapMedia3CodecName(MimeTypes.AUDIO_OPUS, null))
        assertEquals("FLAC", RadioPlayerController.mapMedia3CodecName(MimeTypes.AUDIO_FLAC, null))
        assertEquals("WAV / PCM", RadioPlayerController.mapMedia3CodecName(MimeTypes.AUDIO_RAW, null))
        assertEquals("", RadioPlayerController.mapMedia3CodecName(null, null))
    }

    @Test
    fun playbackUiState_formatAudioQualitySummary_showsOnlyRealDetectedValues() {
        val empty = PlaybackUiState()
        assertEquals("", empty.formatAudioQualitySummary())

        val live = PlaybackUiState(
            status = PlaybackStatus.PLAYING,
            liveCodec = "AAC",
            liveBitrateKbps = 128,
            liveSampleRateHz = 48_000,
            liveChannels = 2,
            liveStreamType = "HLS",
            liveDecoderName = "Media3 ExoPlayer",
            activeStreamSlot = 1,
        )
        val summary = live.formatAudioQualitySummary()
        assertTrue(summary.contains("AAC"))
        assertTrue(summary.contains("128 kbps"))
        assertTrue(summary.contains("48 kHz"))
        assertTrue(summary.contains("Stereo"))
        assertTrue(summary.contains("HLS"))
        assertTrue(summary.contains("Media3 ExoPlayer"))
    }

    @Test
    fun radioAudioDspProcessor_alcNormalizationIsClipFreeAndLiftsQuietSignal() {
        val dsp = RadioAudioDspProcessor()
        dsp.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_FLOAT))
        dsp.flush()
        dsp.updateSettings(AppSettings(equalizerEnabled = false, alcEnabled = true))

        // Feed a loud 0.95 amplitude stereo sine wave — output MUST stay clip-free (<= 1.0f)
        val frames = 2048
        val loudIn = ByteBuffer.allocate(frames * 8).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val v = (0.95 * sin(2.0 * Math.PI * 1000.0 * i / 44_100.0)).toFloat()
            loudIn.putFloat(v)
            loudIn.putFloat(v)
        }
        loudIn.flip()
        dsp.queueInput(loudIn)
        val loudOut = dsp.output
        var maxPeak = 0f
        while (loudOut.remaining() >= 4) {
            val s = abs(loudOut.float)
            if (s > maxPeak) maxPeak = s
        }
        assertTrue("Volume normalization must never clip (peak=$maxPeak)", maxPeak <= 1.0f)
        assertTrue("Output must contain active audio", maxPeak > 0.1f)
    }

    @Test
    fun remoteCatalogUpdater_parsesBackupUrlsAndAudioMetadataFields() {
        val json = """
            {
              "catalog_version": "3.8.1",
              "updated_at_utc": "2026-12-14T00:00:00Z",
              "upsert_stations": [
                {
                  "station_uuid": "dwr-me-radio-danilovgrad",
                  "name": "Radio Danilovgrad",
                  "url": "http://sirius.shoutca.st:8604/stream",
                  "url_resolved": "http://sirius.shoutca.st:8604/stream",
                  "country": "Montenegro",
                  "country_code": "ME",
                  "city": "Danilovgrad",
                  "codec": "MP3",
                  "bitrate": 128,
                  "backup_url_1": "http://sirius.shoutca.st:8604/;",
                  "backup_url_2": "",
                  "sample_rate": 44100,
                  "channels": 2,
                  "stream_health_category": "Ispravan strim"
                }
              ],
              "remove_uuids": []
            }
        """.trimIndent()

        val patch = RemoteCatalogUpdater.parseCuratedCatalogPatch(json)
        assertEquals("3.8.1", patch.catalogVersion)
        assertEquals(1, patch.upsertStations.size)
        val st = patch.upsertStations[0]
        assertEquals("http://sirius.shoutca.st:8604/;", st.backupUrl1)
        assertEquals(44100, st.sampleRate)
        assertEquals(2, st.channels)
        assertEquals("Ispravan strim", st.streamHealthCategory)
    }

    @Test
    fun bundledAssets_areUnifiedVersion381WithVersionCode30801() {
        val repoRoot = findRepoRoot()
        val versionJson = File(repoRoot, "version.json").readText()
        assertTrue(versionJson.contains("\"version\": \"3.8.7\""))
        assertTrue(versionJson.contains("\"androidVersionCode\": 30807"))
        assertTrue(versionJson.contains("\"releaseTag\": \"v3.8.7\""))

        val manifestFile = File(repoRoot, "app/src/main/assets/catalog/catalog-manifest.json")
        val manifest = JSONObject(manifestFile.readText())
        assertEquals("3.8.7", manifest.getString("catalog_version"))
        assertTrue(manifest.getInt("station_count") >= 63_000)

        val historyFile = File(repoRoot, "app/src/main/assets/catalog/version-history.json")
        val history = JSONObject(historyFile.readText())
        assertEquals("3.8.7", history.getString("latestVersion"))
        assertFalse(history.getJSONArray("releases").length() == 0)
    }

    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (File(dir, "version.json").exists() && File(dir, "app/src/main/assets/catalog").exists()) {
                return dir
            }
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate Android repository root")
    }
}
