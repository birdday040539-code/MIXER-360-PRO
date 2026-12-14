package com.example.audio.models

import com.squareup.moshi.JsonClass

enum class EqBandId(val displayName: String, val shortLabel: String, val defaultFreqHz: Float) {
    LOW("LOW", "L", 80f),
    LOW_MID("LOW MID", "LM", 320f),
    HIGH_MID("HIGH MID", "HM", 2200f),
    HIGH("HIGH", "H", 9500f)
}

@JsonClass(generateAdapter = true)
data class ParametricBand(
    val id: EqBandId,
    val frequencyHz: Float = id.defaultFreqHz,
    val gainDb: Float = 0f,
    val q: Float = 1.0f,
    val enabled: Boolean = true
)

@JsonClass(generateAdapter = true)
data class FilterPassConfig(
    val enabled: Boolean = false,
    val frequencyHz: Float = 80f,
    val slopeDbPerOct: Int = 12
)

@JsonClass(generateAdapter = true)
data class ParametricEqParameters(
    val bypassed: Boolean = false,
    val hpf: FilterPassConfig = FilterPassConfig(enabled = false, frequencyHz = 45f),
    val lpf: FilterPassConfig = FilterPassConfig(enabled = false, frequencyHz = 16000f),
    val bands: List<ParametricBand> = defaultBands(),
    val activePresetName: String = "Flat"
) {
    companion object {
        fun defaultBands(): List<ParametricBand> = listOf(
            ParametricBand(EqBandId.LOW, frequencyHz = 80f, gainDb = 0f, q = 0.8f, enabled = true),
            ParametricBand(EqBandId.LOW_MID, frequencyHz = 320f, gainDb = 0f, q = 1.2f, enabled = true),
            ParametricBand(EqBandId.HIGH_MID, frequencyHz = 2200f, gainDb = 0f, q = 1.4f, enabled = true),
            ParametricBand(EqBandId.HIGH, frequencyHz = 9500f, gainDb = 0f, q = 0.9f, enabled = true)
        )
    }
}

@JsonClass(generateAdapter = true)
data class GraphicEqParameters(
    val bypassed: Boolean = false,
    val bandGainsDb: List<Float> = List(31) { 0f },
    val activePresetName: String = "Flat"
) {
    companion object {
        val ISO_31_FREQUENCIES_HZ: List<Float> = listOf(
            20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f,
            125f, 160f, 200f, 250f, 315f, 400f, 500f, 630f,
            800f, 1000f, 1250f, 1600f, 2000f, 2500f, 3150f, 4000f,
            5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
        )

        val ISO_31_LABELS: List<String> = listOf(
            "20", "25", "31.5", "40", "50", "63", "80", "100",
            "125", "160", "200", "250", "315", "400", "500", "630",
            "800", "1k", "1.25k", "1.6k", "2k", "2.5k", "3.15k", "4k",
            "5k", "6.3k", "8k", "10k", "12.5k", "16k", "20k"
        )
    }
}
