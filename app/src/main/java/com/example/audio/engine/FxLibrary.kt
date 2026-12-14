package com.example.audio.engine

import com.example.audio.models.FxAlgorithmSpec
import com.example.audio.models.FxParameterDef
import com.example.audio.models.FxPresetSpec
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.FxType

/**
 * Extensible FX Library defining the 8 initial studio algorithms and their parameter schemas.
 * Designed so Build 002 can bind each [dspModuleId] directly to its C++ / Oboe DSP node.
 */
object FxLibrary {

    val algorithms: Map<FxType, FxAlgorithmSpec> = mapOf(
        FxType.HALL_REVERB to FxAlgorithmSpec(
            type = FxType.HALL_REVERB,
            dspModuleId = "dsp_hall_reverb_v1",
            parameters = listOf(
                FxParameterDef("preDelayMs", "Pre-Delay", "ms", 0f, 150f, 24f),
                FxParameterDef("decaySec", "Decay Time", "s", 0.4f, 8.0f, 2.8f),
                FxParameterDef("dampingHz", "HF Damping", "Hz", 1000f, 16000f, 6500f),
                FxParameterDef("diffusion", "Diffusion", "%", 0f, 100f, 82f),
                FxParameterDef("roomSize", "Hall Size", "%", 20f, 100f, 78f),
                FxParameterDef("earlyRefDb", "Early Ref", "dB", -24f, 6f, -6f)
            ),
            presets = listOf(
                FxPresetSpec("Studio Default", mapOf("preDelayMs" to 24f, "decaySec" to 2.8f, "dampingHz" to 6500f, "diffusion" to 82f, "roomSize" to 78f, "earlyRefDb" to -6f)),
                FxPresetSpec("Cathedral Vocal", mapOf("preDelayMs" to 42f, "decaySec" to 4.6f, "dampingHz" to 5200f, "diffusion" to 92f, "roomSize" to 94f, "earlyRefDb" to -4f)),
                FxPresetSpec("Warm Plate Hall", mapOf("preDelayMs" to 15f, "decaySec" to 1.9f, "dampingHz" to 4800f, "diffusion" to 88f, "roomSize" to 65f, "earlyRefDb" to -8f))
            )
        ),
        FxType.ROOM_REVERB to FxAlgorithmSpec(
            type = FxType.ROOM_REVERB,
            dspModuleId = "dsp_room_reverb_v1",
            parameters = listOf(
                FxParameterDef("preDelayMs", "Pre-Delay", "ms", 0f, 60f, 8f),
                FxParameterDef("decaySec", "Decay Time", "s", 0.2f, 2.5f, 0.85f),
                FxParameterDef("dampingHz", "Damping", "Hz", 1500f, 18000f, 8200f),
                FxParameterDef("roomSize", "Room Size", "%", 10f, 100f, 42f),
                FxParameterDef("width", "Stereo Width", "%", 0f, 100f, 75f)
            ),
            presets = listOf(
                FxPresetSpec("Studio Default", mapOf("preDelayMs" to 8f, "decaySec" to 0.85f, "dampingHz" to 8200f, "roomSize" to 42f, "width" to 75f)),
                FxPresetSpec("Tight Drum Booth", mapOf("preDelayMs" to 4f, "decaySec" to 0.45f, "dampingHz" to 6800f, "roomSize" to 28f, "width" to 65f)),
                FxPresetSpec("Wood Studio", mapOf("preDelayMs" to 14f, "decaySec" to 1.25f, "dampingHz" to 7400f, "roomSize" to 58f, "width" to 85f))
            )
        ),
        FxType.STEREO_DELAY to FxAlgorithmSpec(
            type = FxType.STEREO_DELAY,
            dspModuleId = "dsp_stereo_delay_v1",
            parameters = listOf(
                FxParameterDef("delayLeftMs", "Delay L", "ms", 10f, 1500f, 280f),
                FxParameterDef("delayRightMs", "Delay R", "ms", 10f, 1500f, 420f),
                FxParameterDef("feedback", "Feedback", "%", 0f, 95f, 38f),
                FxParameterDef("highCutHz", "High Cut", "Hz", 1000f, 18000f, 7200f),
                FxParameterDef("lowCutHz", "Low Cut", "Hz", 40f, 1000f, 160f),
                FxParameterDef("pingPong", "Ping-Pong", "", 0f, 1f, 1f, isToggle = true)
            ),
            presets = listOf(
                FxPresetSpec("Studio Default", mapOf("delayLeftMs" to 280f, "delayRightMs" to 420f, "feedback" to 38f, "highCutHz" to 7200f, "lowCutHz" to 160f, "pingPong" to 1f)),
                FxPresetSpec("Slapback Echo", mapOf("delayLeftMs" to 95f, "delayRightMs" to 110f, "feedback" to 18f, "highCutHz" to 5600f, "lowCutHz" to 220f, "pingPong" to 0f)),
                FxPresetSpec("Wide Dotted 8th", mapOf("delayLeftMs" to 375f, "delayRightMs" to 500f, "feedback" to 48f, "highCutHz" to 6400f, "lowCutHz" to 180f, "pingPong" to 1f))
            )
        ),
        FxType.CHORUS to FxAlgorithmSpec(
            type = FxType.CHORUS,
            dspModuleId = "dsp_chorus_v1",
            parameters = listOf(
                FxParameterDef("rateHz", "LFO Rate", "Hz", 0.05f, 5.0f, 0.65f),
                FxParameterDef("depth", "Depth", "%", 0f, 100f, 48f),
                FxParameterDef("delayMs", "Base Delay", "ms", 2f, 30f, 12f),
                FxParameterDef("voices", "Voices", "v", 2f, 4f, 3f),
                FxParameterDef("spread", "Stereo Spread", "%", 0f, 100f, 85f)
            ),
            presets = listOf(
                FxPresetSpec("Studio Default", mapOf("rateHz" to 0.65f, "depth" to 48f, "delayMs" to 12f, "voices" to 3f, "spread" to 85f)),
                FxPresetSpec("Lush Ensemble", mapOf("rateHz" to 0.45f, "depth" to 68f, "delayMs" to 16f, "voices" to 4f, "spread" to 100f)),
                FxPresetSpec("Subtle Width", mapOf("rateHz" to 0.30f, "depth" to 26f, "delayMs" to 8f, "voices" to 2f, "spread" to 70f))
            )
        ),
        FxType.FLANGER_PHASER to FxAlgorithmSpec(
            type = FxType.FLANGER_PHASER,
            dspModuleId = "dsp_flanger_phaser_v1",
            parameters = listOf(
                FxParameterDef("rateHz", "Sweep Rate", "Hz", 0.05f, 6.0f, 0.42f),
                FxParameterDef("depth", "Depth", "%", 0f, 100f, 55f),
                FxParameterDef("feedback", "Resonance", "%", -90f, 90f, 42f),
                FxParameterDef("manualMs", "Manual Delay", "ms", 0.5f, 12f, 3.2f),
                FxParameterDef("stages", "Stages", "stg", 4f, 12f, 6f),
                FxParameterDef("phaseInvert", "Phase Invert", "", 0f, 1f, 0f, isToggle = true)
            ),
            presets = listOf(
                FxPresetSpec("Studio Default", mapOf("rateHz" to 0.42f, "depth" to 55f, "feedback" to 42f, "manualMs" to 3.2f, "stages" to 6f, "phaseInvert" to 0f)),
                FxPresetSpec("Jet Flanger", mapOf("rateHz" to 0.25f, "depth" to 82f, "feedback" to 72f, "manualMs" to 2.0f, "stages" to 4f, "phaseInvert" to 1f)),
                FxPresetSpec("12-Stage Phaser", mapOf("rateHz" to 0.55f, "depth" to 60f, "feedback" to 35f, "manualMs" to 5.0f, "stages" to 12f, "phaseInvert" to 0f))
            )
        ),
        FxType.COMPRESSOR to FxAlgorithmSpec(
            type = FxType.COMPRESSOR,
            dspModuleId = "dsp_channel_comp_v1",
            parameters = listOf(
                FxParameterDef("thresholdDb", "Threshold", "dB", -48f, 0f, -16f),
                FxParameterDef("ratio", "Ratio", ":1", 1f, 20f, 4.0f),
                FxParameterDef("attackMs", "Attack", "ms", 0.5f, 100f, 12f),
                FxParameterDef("releaseMs", "Release", "ms", 20f, 1000f, 140f),
                FxParameterDef("kneeDb", "Soft Knee", "dB", 0f, 12f, 3f),
                FxParameterDef("makeupDb", "Makeup", "dB", -6f, 24f, 3.0f)
            ),
            presets = listOf(
                FxPresetSpec("Studio Default", mapOf("thresholdDb" to -16f, "ratio" to 4.0f, "attackMs" to 12f, "releaseMs" to 140f, "kneeDb" to 3f, "makeupDb" to 3.0f)),
                FxPresetSpec("Vocal Leveler", mapOf("thresholdDb" to -20f, "ratio" to 3.2f, "attackMs" to 8f, "releaseMs" to 110f, "kneeDb" to 6f, "makeupDb" to 4.0f)),
                FxPresetSpec("Punchy Bus", mapOf("thresholdDb" to -14f, "ratio" to 6.0f, "attackMs" to 25f, "releaseMs" to 90f, "kneeDb" to 2f, "makeupDb" to 3.5f))
            )
        ),
        FxType.EXCITER_SATURATION to FxAlgorithmSpec(
            type = FxType.EXCITER_SATURATION,
            dspModuleId = "dsp_exciter_sat_v1",
            parameters = listOf(
                FxParameterDef("drive", "Drive", "%", 0f, 100f, 32f),
                FxParameterDef("harmonics", "Even / Odd", "%", 0f, 100f, 45f),
                FxParameterDef("toneHz", "Focus Freq", "Hz", 800f, 12000f, 3800f),
                FxParameterDef("warmth", "Tape Warmth", "%", 0f, 100f, 40f),
                FxParameterDef("ceilingDb", "Out Ceiling", "dB", -12f, 0f, -1.0f)
            ),
            presets = listOf(
                FxPresetSpec("Studio Default", mapOf("drive" to 32f, "harmonics" to 45f, "toneHz" to 3800f, "warmth" to 40f, "ceilingDb" to -1.0f)),
                FxPresetSpec("Console Tube", mapOf("drive" to 48f, "harmonics" to 25f, "toneHz" to 2400f, "warmth" to 68f, "ceilingDb" to -1.5f)),
                FxPresetSpec("Air Exciter", mapOf("drive" to 28f, "harmonics" to 72f, "toneHz" to 6800f, "warmth" to 20f, "ceilingDb" to -0.5f))
            )
        ),
        FxType.MULTIBAND_DYNAMICS to FxAlgorithmSpec(
            type = FxType.MULTIBAND_DYNAMICS,
            dspModuleId = "dsp_multiband_dyn_v1",
            parameters = listOf(
                FxParameterDef("lowXoverHz", "Low/Mid X-Over", "Hz", 60f, 500f, 180f),
                FxParameterDef("highXoverHz", "Mid/High X-Over", "Hz", 1000f, 8000f, 3200f),
                FxParameterDef("lowCompDb", "Low Thresh", "dB", -36f, 0f, -14f),
                FxParameterDef("midCompDb", "Mid Thresh", "dB", -36f, 0f, -16f),
                FxParameterDef("highCompDb", "High Thresh", "dB", -36f, 0f, -18f),
                FxParameterDef("ceilingDb", "Master Ceiling", "dB", -6f, 0f, -0.5f)
            ),
            presets = listOf(
                FxPresetSpec("Studio Default", mapOf("lowXoverHz" to 180f, "highXoverHz" to 3200f, "lowCompDb" to -14f, "midCompDb" to -16f, "highCompDb" to -18f, "ceilingDb" to -0.5f)),
                FxPresetSpec("Broadcast Tight", mapOf("lowXoverHz" to 150f, "highXoverHz" to 2800f, "lowCompDb" to -18f, "midCompDb" to -20f, "highCompDb" to -20f, "ceilingDb" to -0.3f)),
                FxPresetSpec("De-Harsh Mix", mapOf("lowXoverHz" to 200f, "highXoverHz" to 3800f, "lowCompDb" to -12f, "midCompDb" to -14f, "highCompDb" to -22f, "ceilingDb" to -0.8f))
            )
        )
    )

    fun getSpec(type: FxType): FxAlgorithmSpec = algorithms.getValue(type)

    fun getDefaultParams(type: FxType): Map<String, Float> =
        getSpec(type).parameters.associate { it.key to it.defaultValue }

    fun createDefault8Slots(): List<FxSlotParameters> {
        val initialOrder = listOf(
            FxType.HALL_REVERB,
            FxType.ROOM_REVERB,
            FxType.STEREO_DELAY,
            FxType.CHORUS,
            FxType.FLANGER_PHASER,
            FxType.COMPRESSOR,
            FxType.EXCITER_SATURATION,
            FxType.MULTIBAND_DYNAMICS
        )
        return initialOrder.mapIndexed { index, fxType ->
            val defaults = getDefaultParams(fxType)
            FxSlotParameters(
                slotIndex = index,
                fxType = fxType,
                customName = fxType.displayName,
                enabled = index in setOf(0, 2, 5, 7),
                paramsA = defaults,
                paramsB = defaults
            )
        }
    }
}
