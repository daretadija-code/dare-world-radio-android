// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.player

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AudioEffectCapabilities
import com.dareworldradio.android.domain.model.EqualizerPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real-time Android audio effects engine attached strictly to ExoPlayer's audio session so it
 * keeps processing audio seamlessly over speakers, wired headphones, AND Bluetooth with screen locked:
 *
 * - Android 9+ (API 28+): Uses [DynamicsProcessing] with a true 10-band PreEq at
 *   31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000 Hz + inputGain (Preamp + Loudness)
 *   + gentle Mbc (ALC) + soft -1.0 dB Limiter to prevent clipping.
 * - Android 8.0–8.1 (API 26–27): Maps the 10 effective bands onto hardware [Equalizer] +
 *   [LoudnessEnhancer].
 * - Hardware [BassBoost] and [Virtualizer] (Virtual Surround) attached when enabled with honest
 *   capability reporting via [capabilities] if a specific OEM/device lacks hardware support.
 */
class AudioEffectsController {

    private var audioSessionId: Int = 0
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    private var currentSettings: AppSettings = AppSettings()

    fun attachToAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == audioSessionId) return
        releaseEffectsOnly()
        audioSessionId = sessionId
        applyAll()
    }

    fun updateSettings(settings: AppSettings) {
        currentSettings = settings
        applyAll()
    }

    private fun applyAll() {
        if (audioSessionId <= 0) return

        val eqActive = currentSettings.equalizerEnabled
        val alcActive = currentSettings.alcEnabled
        val needDynamics = eqActive || alcActive

        var tenBandSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        var backend = if (tenBandSupported) "DynamicsProcessing 10-band" else "Equalizer"

        if (!needDynamics) {
            releaseDynamicsAndLegacyEq()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val applied = applyDynamicsProcessingApi28(currentSettings)
            if (!applied) {
                tenBandSupported = false
                backend = "Equalizer (fallback)"
                releaseDynamicsOnly()
                applyLegacyEqualizerAndLoudness(currentSettings)
            } else {
                releaseLegacyEqAndLoudness()
            }
        } else {
            applyLegacyEqualizerAndLoudness(currentSettings)
        }

        val bassBoostOk = applyHardwareBassBoost(
            enabled = eqActive && currentSettings.bassBoostEnabled,
            strengthPercent = currentSettings.bassBoostStrength,
        )
        val virtualizerOk = applyHardwareVirtualizer(
            enabled = eqActive && currentSettings.virtualSurroundEnabled,
            strengthPercent = currentSettings.virtualSurroundStrength,
        )

        _capabilities.value = AudioEffectCapabilities(
            supportsTenBandEq = tenBandSupported,
            supportsBassBoost = bassBoostOk,
            supportsVirtualSurround = virtualizerOk,
            supportsLoudness = true,
            backendName = backend,
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun applyDynamicsProcessingApi28(settings: AppSettings): Boolean = runCatching {
        val dp = dynamicsProcessing ?: createTenBandDynamicsProcessing(audioSessionId).also {
            dynamicsProcessing = it
        }

        val eqEnabled = settings.equalizerEnabled
        val effectiveBands = if (eqEnabled) settings.computeEffective10Bands() else FloatArray(EqualizerPreset.BAND_COUNT) { 0f }
        val effectivePreamp = if (eqEnabled) settings.computeEffectivePreampDb() else 0f

        dp.setInputGainAllChannelsTo(effectivePreamp)

        // PreEq: exact 10-band graphic EQ (31 Hz .. 16 kHz)
        val preEq = DynamicsProcessing.Eq(
            /* inUse = */ true,
            /* enabled = */ eqEnabled,
            /* bandCount = */ EqualizerPreset.BAND_COUNT,
        )
        for (i in 0 until EqualizerPreset.BAND_COUNT) {
            val cutoffHz = PRE_EQ_CUTOFFS_HZ[i]
            preEq.setBand(
                i,
                DynamicsProcessing.EqBand(
                    /* enabled = */ eqEnabled,
                    /* cutoffFrequency = */ cutoffHz,
                    /* gain = */ effectiveBands[i],
                ),
            )
        }
        dp.setPreEqAllChannelsTo(preEq)

        // Single-band gentle ALC (Mbc)
        val mbcBand = DynamicsProcessing.MbcBand(
            /* enabled = */ settings.alcEnabled,
            /* cutoffFrequency = */ 20_000f,
            /* attackTime = */ 25f,
            /* releaseTime = */ 300f,
            /* ratio = */ 2.2f,
            /* threshold = */ -24f,
            /* kneeWidth = */ 6f,
            /* noiseGateThreshold = */ -55f,
            /* expanderRatio = */ 1.5f,
            /* preGain = */ 0f,
            /* postGain = */ if (settings.alcEnabled) 3f else 0f,
        )
        dp.setMbcBandAllChannelsTo(0, mbcBand)

        // Always keep soft -1.0 dB safety limiter active when DSP is running to avoid clipping
        val limiter = DynamicsProcessing.Limiter(
            /* inUse = */ true,
            /* enabled = */ true,
            /* linkGroup = */ 0,
            /* attackTime = */ 5f,
            /* releaseTime = */ 80f,
            /* ratio = */ 10f,
            /* threshold = */ -1.0f,
            /* postGain = */ 0f,
        )
        dp.setLimiterAllChannelsTo(limiter)
        dp.enabled = true
        true
    }.onFailure { err ->
        Log.w(TAG, "DynamicsProcessing 10-band DSP unavailable on this device", err)
    }.getOrDefault(false)

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createTenBandDynamicsProcessing(sessionId: Int): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            /* channelCount = */ 2,
            /* preEqInUse = */ true,
            /* preEqBandCount = */ EqualizerPreset.BAND_COUNT,
            /* mbcInUse = */ true,
            /* mbcBandCount = */ 1,
            /* postEqInUse = */ false,
            /* postEqBandCount = */ 0,
            /* limiterInUse = */ true,
        ).build()
        return DynamicsProcessing(0, sessionId, config)
    }

    private fun applyLegacyEqualizerAndLoudness(settings: AppSettings) {
        if (settings.equalizerEnabled) {
            runCatching {
                val eq = legacyEqualizer ?: Equalizer(0, audioSessionId).also { legacyEqualizer = it }
                eq.enabled = true
                val bandsCount = eq.numberOfBands.toInt().coerceAtLeast(1)
                val range = eq.bandLevelRange
                val minMb = range.getOrElse(0) { (-1200).toShort() }.toInt()
                val maxMb = range.getOrElse(1) { 1200.toShort() }.toInt()
                val targetDb = settings.computeEffective10Bands()
                for (bandIdx in 0 until bandsCount) {
                    val mappedIdx = if (bandsCount == 1) 0 else (bandIdx * (targetDb.size - 1)) / (bandsCount - 1)
                    val db = targetDb.getOrElse(mappedIdx) { 0f }.coerceIn(-12f, 12f)
                    val mb = (db * 100f).toInt().coerceIn(minMb, maxMb).toShort()
                    eq.setBandLevel(bandIdx.toShort(), mb)
                }
            }.onFailure { err ->
                Log.w(TAG, "Legacy Equalizer unavailable on this device", err)
                releaseLegacyEqOnly()
            }
        } else {
            releaseLegacyEqOnly()
        }

        val gainMb = buildLegacyLoudnessGainMb(settings)
        if (gainMb > 0) {
            runCatching {
                val le = loudnessEnhancer ?: LoudnessEnhancer(audioSessionId).also { loudnessEnhancer = it }
                le.setTargetGain(gainMb)
                le.enabled = true
            }.onFailure { err ->
                Log.w(TAG, "LoudnessEnhancer unavailable", err)
                releaseLoudnessEnhancerOnly()
            }
        } else {
            releaseLoudnessEnhancerOnly()
        }
    }

    private fun buildLegacyLoudnessGainMb(settings: AppSettings): Int {
        var totalDb = 0f
        if (settings.alcEnabled) totalDb += 2.5f
        if (settings.equalizerEnabled) {
            totalDb += settings.computeEffectivePreampDb().coerceAtLeast(0f)
        }
        return (totalDb * 100f).toInt().coerceIn(0, 600)
    }

    private fun applyHardwareBassBoost(enabled: Boolean, strengthPercent: Int): Boolean {
        if (!enabled || strengthPercent <= 0) {
            releaseBassBoost()
            return true
        }
        return runCatching {
            val bb = bassBoost ?: BassBoost(0, audioSessionId).also { bassBoost = it }
            if (!bb.strengthSupported) {
                releaseBassBoost()
                return false
            }
            val strength = (strengthPercent.coerceIn(0, 100) * 10).toShort()
            bb.setStrength(strength)
            bb.enabled = true
            true
        }.onFailure { err ->
            Log.w(TAG, "Hardware BassBoost unavailable on this device", err)
            releaseBassBoost()
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun applyHardwareVirtualizer(enabled: Boolean, strengthPercent: Int): Boolean {
        if (!enabled || strengthPercent <= 0) {
            releaseVirtualizer()
            return true
        }
        return runCatching {
            val v = virtualizer ?: Virtualizer(0, audioSessionId).also { virtualizer = it }
            if (!v.strengthSupported) {
                releaseVirtualizer()
                return false
            }
            val strength = (strengthPercent.coerceIn(0, 100) * 10).toShort()
            v.setStrength(strength)
            v.enabled = true
            true
        }.onFailure { err ->
            Log.w(TAG, "Hardware Virtualizer (Virtual Surround) unavailable on this device", err)
            releaseVirtualizer()
        }.getOrDefault(false)
    }

    private fun releaseDynamicsOnly() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.enabled = false }
            runCatching { dynamicsProcessing?.release() }
        }
        dynamicsProcessing = null
    }

    private fun releaseLegacyEqOnly() {
        runCatching { legacyEqualizer?.enabled = false }
        runCatching { legacyEqualizer?.release() }
        legacyEqualizer = null
    }

    private fun releaseLoudnessEnhancerOnly() {
        runCatching { loudnessEnhancer?.enabled = false }
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    private fun releaseLegacyEqAndLoudness() {
        releaseLegacyEqOnly()
        releaseLoudnessEnhancerOnly()
    }

    private fun releaseDynamicsAndLegacyEq() {
        releaseDynamicsOnly()
        releaseLegacyEqAndLoudness()
    }

    private fun releaseBassBoost() {
        runCatching { bassBoost?.enabled = false }
        runCatching { bassBoost?.release() }
        bassBoost = null
    }

    @Suppress("DEPRECATION")
    private fun releaseVirtualizer() {
        runCatching { virtualizer?.enabled = false }
        runCatching { virtualizer?.release() }
        virtualizer = null
    }

    private fun releaseEffectsOnly() {
        releaseDynamicsAndLegacyEq()
        releaseBassBoost()
        releaseVirtualizer()
    }

    fun release() {
        releaseEffectsOnly()
        audioSessionId = 0
    }

    companion object {
        private const val TAG = "AudioEffectsController"

        // Upper cutoff frequencies (Hz) for the 10-band PreEq covering 31 Hz .. 16 kHz
        private val PRE_EQ_CUTOFFS_HZ = floatArrayOf(
            45f, 90f, 180f, 360f, 720f,
            1450f, 2900f, 5800f, 11500f, 20000f,
        )

        private val _capabilities = MutableStateFlow(AudioEffectCapabilities())
        val capabilities: StateFlow<AudioEffectCapabilities> = _capabilities.asStateFlow()
    }
}
