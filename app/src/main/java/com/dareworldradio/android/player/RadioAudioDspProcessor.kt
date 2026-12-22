// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AudioOutputMode
import com.dareworldradio.android.domain.model.CustomEqualizerProfile
import com.dareworldradio.android.domain.model.EqualizerPreset
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Studio-grade real-time ExoPlayer PCM DSP processor (internal 32-bit float precision).
 * Runs directly inside ExoPlayer's audio pipeline on ALL Android 8–15 devices (including Samsung
 * One UI / Galaxy A55, speakers, wired headphones, and Bluetooth) without OEM DynamicsProcessing
 * conflicts:
 * - Bit-transparent passthrough when EQ is disabled, balance is 0, and output is Stereo.
 * - True 10-band RBJ peaking biquad EQ (31 Hz .. 16 kHz) + Preamp + Bass/Mid/Treble + Bass Boost
 *   low-shelf + Loudness contour + vocal-safe Mid/Side Virtual Surround + smooth soft-clip limiter.
 * - True Left / Right Balance (-100..+100) and Mono downmix.
 * - Supports 16-bit PCM & 32-bit float PCM, both Mono (1ch) and Stereo (2ch).
 */
@UnstableApi
class RadioAudioDspProcessor : BaseAudioProcessor() {

    data class DspSnapshot(
        val equalizerEnabled: Boolean = false,
        val alcEnabled: Boolean = false,
        val effectiveBandsDb: FloatArray = FloatArray(EqualizerPreset.BAND_COUNT),
        val preampLinear: Float = 1.0f,
        val virtualSurroundStrength: Float = 0f,
        val balance: Int = 0,
        val monoOutput: Boolean = false,
        val generation: Long = 0L,
    )

    private class BiquadCoeffs(
        val active: Boolean,
        val b0: Float = 1f,
        val b1: Float = 0f,
        val b2: Float = 0f,
        val a1: Float = 0f,
        val a2: Float = 0f,
    )

    @Volatile
    private var snapshot: DspSnapshot = DspSnapshot()

    private var appliedGeneration: Long = -1L
    private var configuredSampleRate: Int = 44_100
    private var coeffs: Array<BiquadCoeffs> = Array(EqualizerPreset.BAND_COUNT) { BiquadCoeffs(false) }

    // Direct Form II Transposed filter states per band [0..9] for Left and Right channels
    private val z1L = FloatArray(EqualizerPreset.BAND_COUNT)
    private val z2L = FloatArray(EqualizerPreset.BAND_COUNT)
    private val z1R = FloatArray(EqualizerPreset.BAND_COUNT)
    private val z2R = FloatArray(EqualizerPreset.BAND_COUNT)

    // Smooth RMS envelope + gain state for gentle, clip-free Volume Normalization (ALC)
    private var alcEnergy: Float = 0.02f
    private var alcGain: Float = 1.0f

    fun updateSettings(settings: AppSettings) {
        val nextGen = snapshot.generation + 1L
        val effectiveBands = computeEffective10BandsDb(settings)
        val effectivePreampDb = computeEffectivePreampDb(settings)
        val preampLin = 10.0.pow(effectivePreampDb / 20.0).toFloat()
        val surround = if (settings.equalizerEnabled &&
            settings.virtualSurroundEnabled &&
            settings.audioOutputMode == AudioOutputMode.STEREO
        ) {
            (settings.virtualSurroundStrength.coerceIn(0, 100) / 100f)
        } else {
            0f
        }
        snapshot = DspSnapshot(
            equalizerEnabled = settings.equalizerEnabled,
            alcEnabled = settings.alcEnabled,
            effectiveBandsDb = effectiveBands,
            preampLinear = preampLin,
            virtualSurroundStrength = surround,
            balance = settings.audioBalance.coerceIn(-100, 100),
            monoOutput = (settings.audioOutputMode == AudioOutputMode.MONO),
            generation = nextGen,
        )
    }

    fun updateSettings(
        equalizerEnabled: Boolean,
        balance: Int,
        outputMode: AudioOutputMode,
    ) {
        val current = snapshot
        snapshot = current.copy(
            equalizerEnabled = equalizerEnabled,
            balance = balance.coerceIn(-100, 100),
            monoOutput = (outputMode == AudioOutputMode.MONO),
            generation = current.generation + 1L,
        )
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supportedEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val supportedChannels = inputAudioFormat.channelCount == 1 || inputAudioFormat.channelCount == 2
        if (supportedEncoding && supportedChannels && inputAudioFormat.sampleRate > 0) {
            configuredSampleRate = inputAudioFormat.sampleRate
            appliedGeneration = -1L
            resetFilterStates()
            return inputAudioFormat
        }
        return AudioProcessor.AudioFormat.NOT_SET
    }

    override fun onFlush() {
        resetFilterStates()
    }

    override fun onReset() {
        resetFilterStates()
        appliedGeneration = -1L
    }

    private fun resetFilterStates() {
        z1L.fill(0f)
        z2L.fill(0f)
        z1R.fill(0f)
        z2R.fill(0f)
        alcEnergy = 0.02f
        alcGain = 1.0f
    }

    /**
     * Gentle, clip-safe RMS auto-leveler (Volume Normalization) reducing loudness differences between
     * quiet and loud stations without pumping or boosting background noise during silence.
     */
    private fun stepAlcGain(power: Float, envCoeff: Float, attackCoeff: Float, releaseCoeff: Float): Float {
        alcEnergy += envCoeff * (power - alcEnergy)
        val rms = sqrt(alcEnergy.coerceAtLeast(1e-9f))
        val desiredGain = if (rms < ALC_NOISE_GATE_RMS) {
            // Do not boost silence or pauses between songs
            1.0f
        } else {
            (ALC_TARGET_RMS / rms).coerceIn(ALC_MIN_GAIN, ALC_MAX_GAIN)
        }
        val coeff = if (desiredGain < alcGain) attackCoeff else releaseCoeff
        alcGain += coeff * (desiredGain - alcGain)
        return alcGain
    }

    private fun ensureCoeffsUpToDate(snap: DspSnapshot) {
        if (appliedGeneration == snap.generation) return
        val sr = configuredSampleRate.coerceAtLeast(8_000)
        val nextCoeffs = Array(EqualizerPreset.BAND_COUNT) { idx ->
            val gainDb = snap.effectiveBandsDb.getOrElse(idx) { 0f }
            if (!snap.equalizerEnabled || abs(gainDb) < 0.05f) {
                BiquadCoeffs(active = false)
            } else {
                designPeakingBiquad(
                    freqHz = BAND_FREQUENCIES_HZ[idx],
                    sampleRate = sr,
                    gainDb = gainDb.toDouble(),
                    q = 1.41421356,
                )
            }
        }
        coeffs = nextCoeffs
        appliedGeneration = snap.generation
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val snap = snapshot
        val out = replaceOutputBuffer(remaining)

        val applyEq = snap.equalizerEnabled
        val applyAlc = snap.alcEnabled
        val applyBalance = snap.balance != 0
        val applyMono = snap.monoOutput
        if (!applyEq && !applyAlc && !applyBalance && !applyMono) {
            // Bit-transparent passthrough — zero audio processing when flat/disabled
            out.put(inputBuffer)
            out.flip()
            return
        }

        ensureCoeffsUpToDate(snap)

        val sr = configuredSampleRate.coerceAtLeast(8_000).toFloat()
        val alcEnvCoeff = (1.0f / (sr * 0.35f)).coerceIn(1e-6f, 0.05f)
        val alcAttackCoeff = (1.0f / (sr * 0.12f)).coerceIn(1e-6f, 0.08f)
        val alcReleaseCoeff = (1.0f / (sr * 1.20f)).coerceIn(1e-6f, 0.02f)

        val channels = inputAudioFormat.channelCount
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bal = snap.balance.coerceIn(-100, 100)
        val leftGain = if (bal > 0) (100 - bal) / 100f else 1.0f
        val rightGain = if (bal < 0) (100 + bal) / 100f else 1.0f
        val preamp = if (applyEq) snap.preampLinear else 1.0f
        val surroundWidth = if (applyEq && !applyMono && channels == 2) snap.virtualSurroundStrength else 0f
        val activeCoeffs = coeffs

        var pos = inputBuffer.position()
        val limit = inputBuffer.limit()

        if (!isFloat && channels == 2) {
            while (pos + 3 < limit) {
                var l = inputBuffer.getShort(pos) * INV_SHORT_SCALE
                var r = inputBuffer.getShort(pos + 2) * INV_SHORT_SCALE

                if (applyEq) {
                    l *= preamp
                    r *= preamp
                    for (b in 0 until EqualizerPreset.BAND_COUNT) {
                        val c = activeCoeffs[b]
                        if (!c.active) continue
                        val yL = c.b0 * l + z1L[b]
                        z1L[b] = c.b1 * l - c.a1 * yL + z2L[b]
                        z2L[b] = c.b2 * l - c.a2 * yL
                        l = yL

                        val yR = c.b0 * r + z1R[b]
                        z1R[b] = c.b1 * r - c.a1 * yR + z2R[b]
                        z2R[b] = c.b2 * r - c.a2 * yR
                        r = yR
                    }
                    if (surroundWidth > 0.01f) {
                        // Vocal-safe Mid/Side widening: keeps center vocals (mid) intact while widening ambience (side)
                        val mid = (l + r) * 0.5f
                        val side = (l - r) * 0.5f * (1.0f + surroundWidth * 0.65f)
                        l = mid + side
                        r = mid - side
                    }
                }

                if (applyAlc) {
                    val g = stepAlcGain((l * l + r * r) * 0.5f, alcEnvCoeff, alcAttackCoeff, alcReleaseCoeff)
                    l *= g
                    r *= g
                }

                if (applyMono) {
                    val mono = (l + r) * 0.5f
                    l = mono
                    r = mono
                }

                l = softLimit(l * leftGain)
                r = softLimit(r * rightGain)

                out.putShort((l * SHORT_SCALE).roundToInt().coerceIn(-32768, 32767).toShort())
                out.putShort((r * SHORT_SCALE).roundToInt().coerceIn(-32768, 32767).toShort())
                pos += 4
            }
        } else if (isFloat && channels == 2) {
            while (pos + 7 < limit) {
                var l = inputBuffer.getFloat(pos)
                var r = inputBuffer.getFloat(pos + 4)

                if (applyEq) {
                    l *= preamp
                    r *= preamp
                    for (b in 0 until EqualizerPreset.BAND_COUNT) {
                        val c = activeCoeffs[b]
                        if (!c.active) continue
                        val yL = c.b0 * l + z1L[b]
                        z1L[b] = c.b1 * l - c.a1 * yL + z2L[b]
                        z2L[b] = c.b2 * l - c.a2 * yL
                        l = yL

                        val yR = c.b0 * r + z1R[b]
                        z1R[b] = c.b1 * r - c.a1 * yR + z2R[b]
                        z2R[b] = c.b2 * r - c.a2 * yR
                        r = yR
                    }
                    if (surroundWidth > 0.01f) {
                        val mid = (l + r) * 0.5f
                        val side = (l - r) * 0.5f * (1.0f + surroundWidth * 0.65f)
                        l = mid + side
                        r = mid - side
                    }
                }

                if (applyAlc) {
                    val g = stepAlcGain((l * l + r * r) * 0.5f, alcEnvCoeff, alcAttackCoeff, alcReleaseCoeff)
                    l *= g
                    r *= g
                }

                if (applyMono) {
                    val mono = (l + r) * 0.5f
                    l = mono
                    r = mono
                }

                out.putFloat(softLimit(l * leftGain))
                out.putFloat(softLimit(r * rightGain))
                pos += 8
            }
        } else if (!isFloat && channels == 1) {
            while (pos + 1 < limit) {
                var s = inputBuffer.getShort(pos) * INV_SHORT_SCALE
                if (applyEq) {
                    s *= preamp
                    for (b in 0 until EqualizerPreset.BAND_COUNT) {
                        val c = activeCoeffs[b]
                        if (!c.active) continue
                        val y = c.b0 * s + z1L[b]
                        z1L[b] = c.b1 * s - c.a1 * y + z2L[b]
                        z2L[b] = c.b2 * s - c.a2 * y
                        s = y
                    }
                }
                if (applyAlc) {
                    s *= stepAlcGain(s * s, alcEnvCoeff, alcAttackCoeff, alcReleaseCoeff)
                }
                out.putShort((softLimit(s) * SHORT_SCALE).roundToInt().coerceIn(-32768, 32767).toShort())
                pos += 2
            }
        } else if (isFloat && channels == 1) {
            while (pos + 3 < limit) {
                var s = inputBuffer.getFloat(pos)
                if (applyEq) {
                    s *= preamp
                    for (b in 0 until EqualizerPreset.BAND_COUNT) {
                        val c = activeCoeffs[b]
                        if (!c.active) continue
                        val y = c.b0 * s + z1L[b]
                        z1L[b] = c.b1 * s - c.a1 * y + z2L[b]
                        z2L[b] = c.b2 * s - c.a2 * y
                        s = y
                    }
                }
                if (applyAlc) {
                    s *= stepAlcGain(s * s, alcEnvCoeff, alcAttackCoeff, alcReleaseCoeff)
                }
                out.putFloat(softLimit(s))
                pos += 4
            }
        }

        while (pos < limit) {
            out.put(inputBuffer.get(pos))
            pos++
        }

        inputBuffer.position(limit)
        out.flip()
    }

    companion object {
        private const val SHORT_SCALE = 32767.0f
        private const val INV_SHORT_SCALE = 1.0f / 32768.0f
        private const val ALC_TARGET_RMS = 0.14f
        private const val ALC_NOISE_GATE_RMS = 0.008f
        private const val ALC_MIN_GAIN = 0.35f
        private const val ALC_MAX_GAIN = 1.85f

        val BAND_FREQUENCIES_HZ = doubleArrayOf(
            31.0, 62.0, 125.0, 250.0, 500.0,
            1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
        )

        private val BASS_BOOST_CURVE_DB = floatArrayOf(8.0f, 6.5f, 4.0f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f)
        private val LOUDNESS_CURVE_DB = floatArrayOf(5.0f, 4.0f, 2.0f, 0.5f, 0f, 0.5f, 1.5f, 3.0f, 4.5f, 3.5f)

        fun computeEffective10BandsDb(settings: AppSettings): FloatArray {
            val baseBands = if (settings.equalizerPreset == EqualizerPreset.CUSTOM) {
                CustomEqualizerProfile.ensureTenBands(settings.equalizerCustomBandsDb)
            } else {
                settings.equalizerPreset.bandsDb
            }
            val bbScale = if (settings.bassBoostEnabled) settings.bassBoostStrength.coerceIn(0, 100) / 100f else 0f
            val loudScale = if (settings.loudnessEnabled) settings.loudnessStrength.coerceIn(0, 100) / 100f else 0f

            return FloatArray(EqualizerPreset.BAND_COUNT) { idx ->
                val toneOffset = when (idx) {
                    0, 1, 2 -> settings.equalizerBassDb
                    3, 4, 5, 6 -> settings.equalizerMidDb
                    else -> settings.equalizerTrebleDb
                }
                val combined = baseBands[idx] +
                    toneOffset +
                    (BASS_BOOST_CURVE_DB[idx] * bbScale) +
                    (LOUDNESS_CURVE_DB[idx] * loudScale)
                combined.coerceIn(-18f, 18f)
            }
        }

        fun computeEffectivePreampDb(settings: AppSettings): Float {
            val loudMakeup = if (settings.loudnessEnabled) (settings.loudnessStrength.coerceIn(0, 100) / 100f) * 2.5f else 0f
            return (settings.equalizerPreampDb + loudMakeup).coerceIn(-15f, 15f)
        }

        fun softLimit(sample: Float): Float {
            if (!sample.isFinite()) return 0f
            val absVal = abs(sample)
            if (absVal <= 0.92f) return sample
            val excess = (absVal - 0.92f) / 0.08f
            val limited = 0.92f + 0.075f * tanh(excess.toDouble()).toFloat()
            return if (sample >= 0f) limited else -limited
        }

        private fun designPeakingBiquad(
            freqHz: Double,
            sampleRate: Int,
            gainDb: Double,
            q: Double,
        ): BiquadCoeffs {
            val nyquistSafe = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * nyquistSafe / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)

            val b0 = 1.0 + alpha * a
            val b1 = -2.0 * cosW0
            val b2 = 1.0 - alpha * a
            val a0 = 1.0 + alpha / a
            val a1 = -2.0 * cosW0
            val a2 = 1.0 - alpha / a

            return BiquadCoeffs(
                active = true,
                b0 = (b0 / a0).toFloat(),
                b1 = (b1 / a0).toFloat(),
                b2 = (b2 / a0).toFloat(),
                a1 = (a1 / a0).toFloat(),
                a2 = (a2 / a0).toFloat(),
            )
        }
    }
}
