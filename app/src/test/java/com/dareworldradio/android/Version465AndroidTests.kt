// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.player.RadioPlaybackService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Version465AndroidTests {

    @Test
    fun exoPlayerVolumeMapping_isSmoothMonotonicAndClipFree() {
        assertEquals(0.00f, RadioPlaybackService.mapVolumePercentToExoPlayerGain(0), 0.0001f)
        assertEquals(0.30f, RadioPlaybackService.mapVolumePercentToExoPlayerGain(30), 0.0001f)
        assertEquals(0.50f, RadioPlaybackService.mapVolumePercentToExoPlayerGain(50), 0.0001f)
        assertEquals(0.70f, RadioPlaybackService.mapVolumePercentToExoPlayerGain(70), 0.0001f)
        assertEquals(1.00f, RadioPlaybackService.mapVolumePercentToExoPlayerGain(100), 0.0001f)
        // Clamped strictly to [0, 1] so digital clipping cannot occur
        assertEquals(1.00f, RadioPlaybackService.mapVolumePercentToExoPlayerGain(150), 0.0001f)
        assertEquals(0.00f, RadioPlaybackService.mapVolumePercentToExoPlayerGain(-10), 0.0001f)

        var prev = -1f
        for (p in 0..100) {
            val g = RadioPlaybackService.mapVolumePercentToExoPlayerGain(p)
            assertTrue("Gain must be in [0, 1] at $p%", g in 0f..1f)
            assertTrue("Gain must be monotonic at $p%", g >= prev)
            prev = g
        }
    }

    @Test
    fun defaultPlayerVolume_is70Percent_preservingAudioHeadroom() {
        val defaults = AppSettings()
        assertEquals(70, defaults.playerVolumePercent)
        assertEquals(70, RadioPlaybackService.DEFAULT_PLAYER_VOLUME_PERCENT)
        assertEquals(0.70f, RadioPlaybackService.DEFAULT_SAFE_PLAYBACK_VOLUME, 0.001f)
    }
}
