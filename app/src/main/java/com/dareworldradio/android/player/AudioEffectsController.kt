package com.dareworldradio.android.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.dareworldradio.android.domain.model.EqualizerPreset

/**
 * Battery-friendly Android audio effects controller attached strictly to ExoPlayer's audio session:
 * - Equalizer: 8 presets (Normal, Bass Boost, Treble Boost, Pop, Rock, Jazz, Classical, Custom)
 *   plus manual 5-band dB control. Released immediately when disabled to avoid unnecessary battery drain.
 * - Automatic Level Control (ALC): gentle multi-band leveling + 0 dB safety limiter via
 *   [DynamicsProcessing] on Android 9+ (API 28+), or capped [LoudnessEnhancer] on Android 8.0–8.1,
 *   preventing clipping, distortion, and unpleasant background noise pumping.
 */
class AudioEffectsController {

    private var audioSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var eqEnabled: Boolean = false
    private var eqPreset: EqualizerPreset = EqualizerPreset.NORMAL
    private var customBandsDb: List<Int> = listOf(0, 0, 0, 0, 0)
    private var alcEnabled: Boolean = false

    fun attachToAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == audioSessionId) return
        releaseEffectsOnly()
        audioSessionId = sessionId
        applyAll()
    }

    fun updateSettings(
        equalizerEnabled: Boolean,
        preset: EqualizerPreset,
        customBandsDb: List<Int>,
        alcEnabled: Boolean,
    ) {
        this.eqEnabled = equalizerEnabled
        this.eqPreset = preset
        this.customBandsDb = customBandsDb
        this.alcEnabled = alcEnabled
        applyAll()
    }

    private fun applyAll() {
        if (audioSessionId <= 0) return
        applyEqualizer()
        applyAlc()
    }

    private fun applyEqualizer() {
        if (!eqEnabled) {
            releaseEqualizer()
            return
        }
        runCatching {
            val eq = equalizer ?: Equalizer(0, audioSessionId).also { equalizer = it }
            eq.enabled = true

            val bandsCount = eq.numberOfBands.toInt().coerceAtLeast(1)
            val range = eq.bandLevelRange
            val minMb = range.getOrElse(0) { (-1200).toShort() }.toInt()
            val maxMb = range.getOrElse(1) { 1200.toShort() }.toInt()

            val targetDb = if (eqPreset == EqualizerPreset.CUSTOM) customBandsDb else eqPreset.bandsDb
            for (bandIdx in 0 until bandsCount) {
                val mappedIdx = if (bandsCount == 1) 0 else (bandIdx * (targetDb.size - 1)) / (bandsCount - 1)
                val db = targetDb.getOrElse(mappedIdx) { 0 }.coerceIn(-12, 12)
                val mb = (db * 100).coerceIn(minMb, maxMb).toShort()
                eq.setBandLevel(bandIdx.toShort(), mb)
            }
        }.onFailure { err ->
            Log.w(TAG, "Equalizer unavailable on this device", err)
            releaseEqualizer()
        }
    }

    private fun applyAlc() {
        if (!alcEnabled) {
            releaseAlc()
            return
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val dp = dynamicsProcessing ?: createGentleAlcDynamicsProcessing(audioSessionId).also {
                    dynamicsProcessing = it
                }
                dp.enabled = true
            } else {
                // Android 8.0–8.1 gentle gain cap (+250 mB = +2.5 dB) to avoid distortion/clipping
                val le = loudnessEnhancer ?: LoudnessEnhancer(audioSessionId).also { loudnessEnhancer = it }
                le.setTargetGain(250)
                le.enabled = true
            }
        }.onFailure { err ->
            Log.w(TAG, "ALC audio effect unavailable on this device", err)
            releaseAlc()
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createGentleAlcDynamicsProcessing(sessionId: Int): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            /* channelCount = */ 2,
            /* preEqInUse = */ false,
            /* preEqBandCount = */ 0,
            /* mbcInUse = */ true,
            /* mbcBandCount = */ 1,
            /* postEqInUse = */ false,
            /* postEqBandCount = */ 0,
            /* limiterInUse = */ true,
        ).build()

        return DynamicsProcessing(0, sessionId, config).apply {
            // Single-band gentle Automatic Level Control:
            // - Noise gate at -55 dB so quiet background hiss is NEVER amplified
            // - Gentle 2.2:1 compression above -24 dB with +3 dB makeup gain
            val mbcBand = DynamicsProcessing.MbcBand(
                /* enabled = */ true,
                /* cutoffFrequency = */ 20_000f,
                /* attackTime = */ 25f,
                /* releaseTime = */ 300f,
                /* ratio = */ 2.2f,
                /* threshold = */ -24f,
                /* kneeWidth = */ 6f,
                /* noiseGateThreshold = */ -55f,
                /* expanderRatio = */ 1.5f,
                /* preGain = */ 0f,
                /* postGain = */ 3f,
            )
            setMbcBandAllChannelsTo(0, mbcBand)

            // Soft safety limiter at -1.0 dB ceiling to prevent clipping/distortion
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
            setLimiterAllChannelsTo(limiter)
        }
    }

    private fun releaseEqualizer() {
        runCatching { equalizer?.enabled = false }
        runCatching { equalizer?.release() }
        equalizer = null
    }

    private fun releaseAlc() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.enabled = false }
            runCatching { dynamicsProcessing?.release() }
        }
        dynamicsProcessing = null
        runCatching { loudnessEnhancer?.enabled = false }
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    private fun releaseEffectsOnly() {
        releaseEqualizer()
        releaseAlc()
    }

    fun release() {
        releaseEffectsOnly()
        audioSessionId = 0
    }

    companion object {
        private const val TAG = "AudioEffectsController"
    }
}
