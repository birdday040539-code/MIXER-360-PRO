package com.example.audio.models

import com.squareup.moshi.JsonClass

enum class FxType(
    val displayName: String,
    val category: String,
    val description: String
) {
    HALL_REVERB("Hall Reverb", "Space", "Large studio concert hall reverberation"),
    ROOM_REVERB("Room Reverb", "Space", "Natural acoustic room reflections"),
    STEREO_DELAY("Stereo Delay", "Time", "Dual-channel feedback delay & ping-pong"),
    CHORUS("Chorus", "Modulation", "Multi-voice stereo pitch ensemble"),
    FLANGER_PHASER("Flanger / Phaser", "Modulation", "Sweeping phase & comb filter modulation"),
    COMPRESSOR("Compressor", "Dynamics", "Precision studio dynamic range control"),
    EXCITER_SATURATION("Exciter / Saturation", "Harmonic", "Analog harmonic saturation & high air"),
    MULTIBAND_DYNAMICS("Multiband Dynamics", "Dynamics", "3-band crossover dynamics processor")
}

enum class FxRoutingMode(val label: String) {
    INSERT("INSERT"),
    SEND_RETURN("SEND / RET")
}

data class FxParameterDef(
    val key: String,
    val label: String,
    val unit: String,
    val min: Float,
    val max: Float,
    val defaultValue: Float,
    val isToggle: Boolean = false
)

data class FxPresetSpec(
    val name: String,
    val values: Map<String, Float>
)

data class FxAlgorithmSpec(
    val type: FxType,
    val dspModuleId: String,
    val parameters: List<FxParameterDef>,
    val presets: List<FxPresetSpec>
)

@JsonClass(generateAdapter = true)
data class FxSlotParameters(
    val slotIndex: Int,
    val fxType: FxType,
    val customName: String = fxType.displayName,
    val enabled: Boolean = true,
    val routingMode: FxRoutingMode = if (slotIndex < 4) FxRoutingMode.SEND_RETURN else FxRoutingMode.INSERT,
    val inputLevelDb: Float = 0f,
    val outputLevelDb: Float = 0f,
    val wetDryPercent: Float = if (slotIndex < 4) 35f else 65f,
    val sendLevelDb: Float = -6f,
    val returnLevelDb: Float = 0f,
    val mixPercent: Float = 50f,
    val activePresetName: String = "Studio Default",
    val paramsA: Map<String, Float> = emptyMap(),
    val paramsB: Map<String, Float> = emptyMap(),
    val activeBank: String = "A"
) {
    fun currentParams(): Map<String, Float> = if (activeBank == "B") paramsB else paramsA
}
