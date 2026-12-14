package com.example.data.repository

import android.media.audiofx.Equalizer
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.ParametricEqParameters
import kotlin.math.exp
import kotlin.math.ln

/**
 * Experimental Android output-mix Equalizer.
 *
 * Session 0 is device/OEM dependent and deprecated for general use. A successful
 * attachment or parameter write does not prove that every app's audio is routed
 * through this effect; verify audible output with an external source on-device.
 */
class GlobalAudioEffectController {

    private var equalizer: Equalizer? = null

    fun isAttached(): Boolean = equalizer?.let {
        runCatching { it.enabled }.getOrDefault(false)
    } == true

    fun connect(
        parametricEq: ParametricEqParameters,
        graphicEq: GraphicEqParameters
    ): String {
        release()
        return try {
            val effect = Equalizer(0, 0)
            equalizer = effect
            effect.enabled = true

            val applyError = apply(parametricEq, graphicEq)
            if (applyError != null) {
                release()
                "GLOBAL EQ PARTIAL — ส่งค่าปรับ EQ ไม่สำเร็จ: $applyError"
            } else if (effect.enabled) {
                "SESSION 0 ACTIVE — ส่งค่า EQ สำเร็จแล้ว; ต้องตรวจฟังเสียงจากแอปภายนอก"
            } else {
                release()
                "อุปกรณ์ไม่อนุญาตให้เปิด Global Equalizer"
            }
        } catch (error: Throwable) {
            release()
            val detail = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            "GLOBAL EFFECT UNAVAILABLE — $detail"
        }
    }

    /** Returns a user-readable status; success means values were written, not audible proof. */
    fun applyParametric(params: ParametricEqParameters, graphic: GraphicEqParameters): String {
        if (equalizer == null) return "GLOBAL EQ NOT ATTACHED"
        val error = apply(params, graphic)
        return if (error == null) {
            "SESSION 0 ACTIVE — ค่า Parametric EQ ถูกส่งแล้ว"
        } else {
            "GLOBAL EQ APPLY FAILED — $error"
        }
    }

    /** Returns a user-readable status; success means values were written, not audible proof. */
    fun applyGraphic(params: GraphicEqParameters, parametric: ParametricEqParameters): String {
        if (equalizer == null) return "GLOBAL EQ NOT ATTACHED"
        val error = apply(parametric, params)
        return if (error == null) {
            "SESSION 0 ACTIVE — ค่า Graphic EQ ถูกส่งแล้ว"
        } else {
            "GLOBAL EQ APPLY FAILED — $error"
        }
    }

    /**
     * Applies the combined curve to the device Equalizer bands.
     * Returns null only when every band write and the final enable operation succeeds.
     */
    private fun apply(
        parametric: ParametricEqParameters,
        graphic: GraphicEqParameters
    ): String? {
        val effect = equalizer ?: return "Equalizer session is not attached"
        return try {
            val range = effect.bandLevelRange
            val count = effect.numberOfBands.toInt()
            if (count <= 0) return "อุปกรณ์ไม่พบ EQ bands"

            for (index in 0 until count) {
                val centerHz = effect.getCenterFreq(index.toShort()).toFloat() / 1000f
                var gainDb = 0f

                if (!parametric.bypassed) {
                    parametric.bands.filter { it.enabled }.forEach { band ->
                        val widthOctaves = (1.4f / band.q.coerceAtLeast(0.3f)).coerceIn(0.12f, 3f)
                        val distance = ln(centerHz / band.frequencyHz.coerceAtLeast(20f)) /
                            (ln(2f) * widthOctaves)
                        gainDb += band.gainDb * exp(-0.5f * distance * distance)
                    }
                }

                if (!graphic.bypassed && graphic.bandGainsDb.size == 31) {
                    gainDb += interpolateGraphicGain(centerHz, graphic.bandGainsDb)
                }

                val millibels = (gainDb * 100f).toInt().coerceIn(
                    range[0].toInt(),
                    range[1].toInt()
                )
                effect.setBandLevel(index.toShort(), millibels.toShort())
            }

            effect.enabled = true
            if (!effect.enabled) "อุปกรณ์ปิดการทำงานของ Equalizer หลังส่งค่า" else null
        } catch (error: Throwable) {
            error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        }
    }

    private fun interpolateGraphicGain(frequencyHz: Float, gains: List<Float>): Float {
        val frequencies = GraphicEqParameters.ISO_31_FREQUENCIES_HZ
        val frequency = frequencyHz.coerceIn(frequencies.first(), frequencies.last())
        val logFrequency = ln(frequency)
        for (index in 0 until frequencies.lastIndex) {
            val lower = ln(frequencies[index])
            val upper = ln(frequencies[index + 1])
            if (logFrequency in lower..upper) {
                val fraction = ((logFrequency - lower) / (upper - lower)).coerceIn(0f, 1f)
                return gains[index] + (gains[index + 1] - gains[index]) * fraction
            }
        }
        return gains.last()
    }

    fun release() {
        runCatching { equalizer?.enabled = false }
        runCatching { equalizer?.release() }
        equalizer = null
    }
}
