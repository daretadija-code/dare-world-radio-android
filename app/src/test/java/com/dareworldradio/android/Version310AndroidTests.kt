// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AudioOutputMode
import com.dareworldradio.android.domain.model.CustomEqualizerProfile
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.domain.model.FavoriteSortMode
import com.dareworldradio.android.domain.model.FavoriteStation
import com.dareworldradio.android.domain.search.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Version310AndroidTests {

    @Test
    fun equalizerPresetsHasAll18BuiltInWith10BandsEach() {
        assertEquals(18, EqualizerPreset.BUILT_IN.size)
        assertEquals(10, EqualizerPreset.BAND_COUNT)
        assertEquals("31 Hz", EqualizerPreset.BAND_LABELS.first())
        assertEquals("16 kHz", EqualizerPreset.BAND_LABELS.last())
        EqualizerPreset.BUILT_IN.forEach { preset ->
            assertEquals("Preset ${preset.name} must have 10 bands", 10, preset.bandsDb.size)
        }
    }

    @Test
    fun equalizerEffective10BandsCombinesToneAndEffectsSafely() {
        val settings = AppSettings(
            equalizerEnabled = true,
            equalizerPreset = EqualizerPreset.ROCK,
            equalizerPreampDb = 2f,
            equalizerBassDb = 3f,
            bassBoostEnabled = true,
            bassBoostStrength = 80,
            loudnessEnabled = true,
            loudnessStrength = 50,
        )
        val effective = settings.computeEffective10Bands()
        assertEquals(10, effective.size)
        effective.forEach { db -> assertTrue("Gain $db out of safe bounds", db in -15f..15f) }
        assertTrue("31 Hz band should reflect Rock + Bass + BassBoost", effective[0] > 6f)
        assertTrue("Effective preamp should include loudness makeup", settings.computeEffectivePreampDb() > 2f)
    }

    @Test
    fun customEqualizerProfilesJsonRoundTripPreservesMultipleNamedProfiles() {
        val p1 = CustomEqualizerProfile(
            name = "Moj radio",
            bandsDb = listOf(4f, 3f, 2f, 0f, -1f, 0f, 1f, 2f, 3f, 2f),
            preampDb = 1.5f,
            bassBoostEnabled = true,
            bassBoostStrength = 75,
            balance = -30,
            outputMode = AudioOutputMode.MONO,
        )
        val p2 = CustomEqualizerProfile(
            name = "Čist govor",
            bandsDb = EqualizerPreset.SPEECH.bandsDb,
            preampDb = 2f,
        )

        val encoded = CustomEqualizerProfile.encodeListToJson(listOf(p1, p2))
        val decoded = CustomEqualizerProfile.decodeListFromJson(encoded)
        assertEquals(2, decoded.size)
        assertEquals("Moj radio", decoded[0].name)
        assertEquals(-30, decoded[0].balance)
        assertEquals(AudioOutputMode.MONO, decoded[0].outputMode)
        assertEquals("Čist govor", decoded[1].name)
        assertEquals(5f, decoded[1].bandsDb[4], 0.01f)
    }

    @Test
    fun favoritesSortSupportsAll5ModesIncludingTrueSerbianAlphabetical() {
        val f1 = FavoriteStation(
            stationUuid = "u1",
            sortOrder = 2,
            addedAtUtc = "2026-12-01T10:00:00Z",
            snapshotName = "Čačak Radio",
            snapshotUrl = "https://example.com/1.mp3",
        )
        val f2 = FavoriteStation(
            stationUuid = "u2",
            sortOrder = 0,
            addedAtUtc = "2026-12-02T10:00:00Z",
            snapshotName = "Beograd 202",
            snapshotUrl = "https://example.com/2.mp3",
        )
        val f3 = FavoriteStation(
            stationUuid = "u3",
            sortOrder = 1,
            addedAtUtc = "2026-12-03T10:00:00Z",
            snapshotName = "Šabac FM",
            snapshotUrl = "https://example.com/3.mp3",
        )
        val all = listOf(f1, f2, f3)

        assertEquals(
            listOf("Beograd 202", "Čačak Radio", "Šabac FM"),
            TextNormalizer.sortFavorites(all, FavoriteSortMode.NAME_ASC).map { it.snapshotName },
        )
        assertEquals(
            listOf("Šabac FM", "Čačak Radio", "Beograd 202"),
            TextNormalizer.sortFavorites(all, FavoriteSortMode.NAME_DESC).map { it.snapshotName },
        )
        assertEquals(
            listOf("Čačak Radio", "Beograd 202", "Šabac FM"),
            TextNormalizer.sortFavorites(all, FavoriteSortMode.ADDED_OLDEST_FIRST).map { it.snapshotName },
        )
        assertEquals(
            listOf("Šabac FM", "Beograd 202", "Čačak Radio"),
            TextNormalizer.sortFavorites(all, FavoriteSortMode.ADDED_NEWEST_FIRST).map { it.snapshotName },
        )
        assertEquals(
            listOf("Beograd 202", "Šabac FM", "Čačak Radio"),
            TextNormalizer.sortFavorites(all, FavoriteSortMode.MANUAL).map { it.snapshotName },
        )
    }

    @Test
    fun textNormalizerExpandsDiacriticVariantsForSerbianDAndDj() {
        val variantsDorde = TextNormalizer.expandDiacriticVariants(TextNormalizer.normalize("dorde"))
        assertTrue("dorde must expand to djordje", "djordje" in variantsDorde)

        val variantsDjordje = TextNormalizer.expandDiacriticVariants(TextNormalizer.normalize("Đorđe"))
        assertTrue("Đorđe must include djordje", "djordje" in variantsDjordje)
        assertTrue("Đorđe must include dorde", "dorde" in variantsDjordje)
    }
}
