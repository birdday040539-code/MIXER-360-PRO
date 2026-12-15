package com.example.audio.engine

import com.example.audio.models.EqBandId
import com.example.audio.models.FilterPassConfig
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.ParametricBand
import com.example.audio.models.ParametricEqParameters
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time mathematical biquad frequency response calculator for Parametric EQ visualization.
 * Computes exact magnitude transfer function |H(e^jw)| in dB across 20 Hz – 20 kHz.
 */
object EqMath {
    private const val SAMPLE_RATE = 48000.0

    fun computeCombinedMagnitudeDb(
        freqHz: Float,
        params: ParametricEqParameters
    ): Float {
        if (params.bypassed) return 0f
        var totalDb = 0.0

        if (params.hpf.enabled) {
            totalDb += computeHpfDb(freqHz.toDouble(), params.hpf)
        }
        if (params.lpf.enabled) {
            totalDb += computeLpfDb(freqHz.toDouble(), params.lpf)
        }
        for (band in params.bands) {
            if (band.enabled && kotlin.math.abs(band.gainDb) > 0.01f) {
                totalDb += computePeakingDb(freqHz.toDouble(), band)
            }
        }
        return totalDb.toFloat().coerceIn(-24f, 24f)
    }

    fun computeBandMagnitudeDb(freqHz: Float, band: ParametricBand): Float {
        if (!band.enabled) return 0f
        return computePeakingDb(freqHz.toDouble(), band).toFloat().coerceIn(-24f, 24f)
    }

    private fun computePeakingDb(freq: Double, band: ParametricBand): Double {
        val f0 = band.frequencyHz.toDouble().coerceIn(20.0, 20000.0)
        val q = band.q.toDouble().coerceIn(0.2, 18.0)
        val gainDb = band.gainDb.toDouble()
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / SAMPLE_RATE
        val alpha = sin(w0) / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cos(w0)
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cos(w0)
        val a2 = 1.0 - alpha / a

        return evalBiquadDb(freq, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun computeHpfDb(freq: Double, hpf: FilterPassConfig): Double {
        val f0 = hpf.frequencyHz.toDouble().coerceIn(20.0, 1000.0)
        val w0 = 2.0 * PI * f0 / SAMPLE_RATE
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)

        val b0 = (1.0 + cosW0) / 2.0
        val b1 = -(1.0 + cosW0)
        val b2 = (1.0 + cosW0) / 2.0
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha

        return evalBiquadDb(freq, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun computeLpfDb(freq: Double, lpf: FilterPassConfig): Double {
        val f0 = lpf.frequencyHz.toDouble().coerceIn(1000.0, 20000.0)
        val w0 = 2.0 * PI * f0 / SAMPLE_RATE
        val cosW0 = cos(w0)
        val alpha = sin(w0) / sqrt(2.0)

        val b0 = (1.0 - cosW0) / 2.0
        val b1 = 1.0 - cosW0
        val b2 = (1.0 - cosW0) / 2.0
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha

        return evalBiquadDb(freq, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun evalBiquadDb(
        freq: Double,
        b0: Double,
        b1: Double,
        b2: Double,
        a1: Double,
        a2: Double
    ): Double {
        val w = 2.0 * PI * freq / SAMPLE_RATE
        val cosW = cos(w)
        val cos2W = cos(2.0 * w)
        val sinW = sin(w)
        val sin2W = sin(2.0 * w)

        val numReal = b0 + b1 * cosW + b2 * cos2W
        val numImag = -(b1 * sinW + b2 * sin2W)
        val denReal = 1.0 + a1 * cosW + a2 * cos2W
        val denImag = -(a1 * sinW + a2 * sin2W)

        val magSq = (numReal * numReal + numImag * numImag) /
            (denReal * denReal + denImag * denImag).coerceAtLeast(1e-12)
        return 10.0 * log10(magSq.coerceAtLeast(1e-12))
    }

    fun freqToNormalizedX(freqHz: Float, minFreq: Float = 20f, maxFreq: Float = 20000f): Float {
        val clamped = freqHz.coerceIn(minFreq, maxFreq)
        val logMin = log10(minFreq)
        val logMax = log10(maxFreq)
        return ((log10(clamped) - logMin) / (logMax - logMin)).coerceIn(0f, 1f)
    }

    fun normalizedXToFreq(normX: Float, minFreq: Float = 20f, maxFreq: Float = 20000f): Float {
        val clamped = normX.coerceIn(0f, 1f)
        val logMin = log10(minFreq)
        val logMax = log10(maxFreq)
        return 10.0.pow((logMin + clamped * (logMax - logMin)).toDouble()).toFloat()
    }

    val parametricPresets: Map<String, ParametricEqParameters> = mapOf(
        "Flat" to ParametricEqParameters(),
        "Vocal Presence" to ParametricEqParameters(
            hpf = FilterPassConfig(enabled = true, frequencyHz = 90f),
            lpf = FilterPassConfig(enabled = false, frequencyHz = 18000f),
            bands = listOf(
                ParametricBand(EqBandId.LOW, 95f, -2.5f, 0.9f, true),
                ParametricBand(EqBandId.LOW_MID, 280f, -3.0f, 1.4f, true),
                ParametricBand(EqBandId.HIGH_MID, 3200f, 4.0f, 1.3f, true),
                ParametricBand(EqBandId.HIGH, 11000f, 2.5f, 0.8f, true)
            ),
            activePresetName = "Vocal Presence"
        ),
        "Warm Studio" to ParametricEqParameters(
            hpf = FilterPassConfig(enabled = true, frequencyHz = 35f),
            bands = listOf(
                ParametricBand(EqBandId.LOW, 75f, 3.0f, 0.7f, true),
                ParametricBand(EqBandId.LOW_MID, 240f, 2.0f, 1.0f, true),
                ParametricBand(EqBandId.HIGH_MID, 2500f, -1.5f, 1.5f, true),
                ParametricBand(EqBandId.HIGH, 12000f, 1.5f, 0.7f, true)
            ),
            activePresetName = "Warm Studio"
        ),
        "Acoustic Air" to ParametricEqParameters(
            hpf = FilterPassConfig(enabled = true, frequencyHz = 65f),
            bands = listOf(
                ParametricBand(EqBandId.LOW, 100f, -1.5f, 1.0f, true),
                ParametricBand(EqBandId.LOW_MID, 420f, -2.0f, 1.6f, true),
                ParametricBand(EqBandId.HIGH_MID, 4500f, 2.5f, 1.2f, true),
                ParametricBand(EqBandId.HIGH, 13500f, 4.5f, 0.7f, true)
            ),
            activePresetName = "Acoustic Air"
        ),
        "Live Punch" to ParametricEqParameters(
            hpf = FilterPassConfig(enabled = true, frequencyHz = 40f),
            lpf = FilterPassConfig(enabled = true, frequencyHz = 17500f),
            bands = listOf(
                ParametricBand(EqBandId.LOW, 65f, 4.5f, 0.9f, true),
                ParametricBand(EqBandId.LOW_MID, 350f, -3.5f, 1.5f, true),
                ParametricBand(EqBandId.HIGH_MID, 2800f, 3.5f, 1.3f, true),
                ParametricBand(EqBandId.HIGH, 10000f, 3.0f, 0.8f, true)
            ),
            activePresetName = "Live Punch"
        ),
        "Deep Sub Bass" to ParametricEqParameters(
            hpf = FilterPassConfig(enabled = true, frequencyHz = 28f),
            lpf = FilterPassConfig(enabled = false, frequencyHz = 18000f),
            bands = listOf(
                ParametricBand(EqBandId.LOW, 52f, 8.5f, 0.75f, true),
                ParametricBand(EqBandId.LOW_MID, 140f, 3.0f, 1.0f, true),
                ParametricBand(EqBandId.HIGH_MID, 2600f, 1.5f, 1.2f, true),
                ParametricBand(EqBandId.HIGH, 11500f, 2.0f, 0.8f, true)
            ),
            activePresetName = "Deep Sub Bass"
        ),
        "EDM Festival" to ParametricEqParameters(
            hpf = FilterPassConfig(enabled = true, frequencyHz = 30f),
            bands = listOf(
                ParametricBand(EqBandId.LOW, 55f, 7.0f, 0.8f, true),
                ParametricBand(EqBandId.LOW_MID, 300f, -2.5f, 1.2f, true),
                ParametricBand(EqBandId.HIGH_MID, 4000f, 4.0f, 1.0f, true),
                ParametricBand(EqBandId.HIGH, 12000f, 5.0f, 0.7f, true)
            ),
            activePresetName = "EDM Festival"
        ),
        "Rock Stadium" to ParametricEqParameters(
            hpf = FilterPassConfig(enabled = true, frequencyHz = 45f),
            bands = listOf(
                ParametricBand(EqBandId.LOW, 90f, 4.0f, 0.9f, true),
                ParametricBand(EqBandId.LOW_MID, 500f, -3.0f, 1.5f, true),
                ParametricBand(EqBandId.HIGH_MID, 2200f, 4.5f, 1.1f, true),
                ParametricBand(EqBandId.HIGH, 8500f, 3.5f, 0.9f, true)
            ),
            activePresetName = "Rock Stadium"
        )
    )

    val graphicPresets: Map<String, List<Float>> = mapOf(
        "Flat" to List(31) { 0f },
        "Live PA" to listOf(
            -3f, 0f, 2f, 3.5f, 4f, 3f, 1.5f, 0f,
            -1.5f, -2.5f, -3f, -2f, -1f, 0f, 0.5f, 1f,
            1.5f, 2f, 2.5f, 3f, 3.5f, 3f, 2.5f, 2f,
            2.5f, 3f, 2.5f, 2f, 1f, 0f, -1f
        ),
        "Acoustic Studio" to listOf(
            -4f, -2f, 0f, 1f, 1.5f, 1f, 0f, -0.5f,
            -1f, -1.5f, -1f, -0.5f, 0f, 0.5f, 1f, 1.5f,
            2f, 2f, 2.5f, 3f, 3f, 2.5f, 2f, 2.5f,
            3f, 3.5f, 3.5f, 3f, 2f, 1f, 0f
        ),
        "Vocal Clarity" to listOf(
            -10f, -8f, -6f, -4f, -2f, -1f, 0f, 0f,
            -1f, -2f, -2.5f, -2f, -1f, 0f, 0.5f, 1f,
            1.5f, 2.5f, 3.5f, 4.5f, 4.5f, 4f, 3f, 2f,
            1.5f, 1f, 0.5f, 0f, -0.5f, -1f, -2f
        ),
        "Loudness Contour" to listOf(
            3f, 4.5f, 5.5f, 5f, 4f, 3f, 2f, 1f,
            0f, -1f, -1.5f, -2f, -2f, -1.5f, -1f, -0.5f,
            0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3.5f,
            4f, 4.5f, 5f, 4.5f, 3.5f, 2.5f, 1.5f
        ),
        "Sub Bass Boost" to listOf(
            4f, 6.5f, 8.5f, 9.5f, 9.0f, 7.5f, 5.5f, 3.5f,
            1.5f, 0f, -1f, -1.5f, -1f, 0f, 0f, 0.5f,
            0.5f, 0.5f, 1f, 1.5f, 2f, 2f, 2.5f, 2.5f,
            2f, 2f, 1.5f, 1.5f, 1f, 0.5f, 0f
        ),
        "Club & EDM" to listOf(
            5f, 7.5f, 9f, 8.5f, 7f, 5.5f, 4f, 2.5f,
            1f, -1f, -2f, -2.5f, -2f, -1f, 0f, 0.5f,
            1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4f, 4f,
            3.5f, 3f, 2.5f, 2f, 1.5f, 1f, 0.5f
        ),
        "Hip-Hop Heavy" to listOf(
            6f, 8.5f, 10f, 9.5f, 8f, 5f, 2f, 0f,
            -1.5f, -2f, -1.5f, 0f, 1f, 2f, 2.5f, 2f,
            1.5f, 2f, 2.5f, 3.5f, 4f, 3.5f, 3f, 2.5f,
            2f, 2f, 1.5f, 1f, 0.5f, 0f, -0.5f
        ),
        "Rock & Metal" to listOf(
            -2f, 1f, 3.5f, 4f, 3f, 1.5f, 0f, -1f,
            -2f, -1.5f, 0f, 1.5f, 3f, 4f, 4.5f, 3.5f,
            2f, 2.5f, 3.5f, 4.5f, 5f, 4.5f, 4f, 3.5f,
            3f, 2.5f, 2f, 1.5f, 1f, 0.5f, 0f
        ),
        "Jazz & Acoustic" to listOf(
            2f, 3f, 2f, 1f, 0.5f, 0f, -0.5f, -1f,
            -0.5f, 0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f,
            3.5f, 3.5f, 3f, 2.5f, 2f, 2.5f, 3f, 3.5f,
            4f, 4f, 3.5f, 2.5f, 1.5f, 1f, 0.5f
        )
    )

    fun formatFreq(freqHz: Float): String = when {
        freqHz >= 1000f -> {
            val khz = freqHz / 1000f
            if (khz >= 10f) "${khz.toInt()}k" else String.format(java.util.Locale.US, "%.1fk", khz)
        }
        else -> "${freqHz.toInt()}"
    }

    fun formatGain(gainDb: Float): String =
        String.format(java.util.Locale.US, "%+.1f dB", gainDb)
}
