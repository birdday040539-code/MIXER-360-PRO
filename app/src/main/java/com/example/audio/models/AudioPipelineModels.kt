package com.example.audio.models

import com.squareup.moshi.JsonClass

enum class EngineConnectionState(val badgeText: String) {
    NOT_CONNECTED("NOT CONNECTED"),
    INITIALIZING("INITIALIZING"),
    CONNECTED("CONNECTED"),
    ERROR("ENGINE ERROR")
}

enum class PipelineStage(val stageNumber: Int, val title: String, val subtitle: String) {
    AUDIO_INPUT(1, "Audio Input", "Local / USB Source Hook"),
    INPUT_GAIN(2, "Input Gain", "Pre-DSP Trim Stage"),
    PARAMETRIC_EQ(3, "Parametric EQ", "4-Band + HPF/LPF"),
    GRAPHIC_EQ(4, "Graphic EQ", "31-Band ISO 1/3 Oct"),
    FX_SEND_INSERT(5, "FX Send / Insert", "Hybrid Bus Matrix"),
    FX_RACK(6, "FX Rack 1–8", "8-Slot Multi-FX"),
    FX_RETURN(7, "FX Return", "Wet/Dry Sum Bus"),
    MAIN_MIXER(8, "Main Mixer", "Stereo Bal & Fader"),
    MASTER_DYNAMICS(9, "Master Comp / Limiter", "Dynamics & Protection"),
    AUDIO_OUTPUT(10, "Audio Output", "AAudio / Device Out")
}

enum class AudioBackendTarget(val label: String) {
    OBOE_AAUDIO("Oboe (AAudio) — Build 002"),
    OBOE_OPENSL_ES("Oboe (OpenSL ES) — Build 002")
}

enum class OutputBus(val label: String) {
    MAIN_LR("Main L/R"),
    AUX_SEND_1_2("Aux Send 1–2"),
    MONITOR_PHONES("Monitor Phones"),
    SUB_OUT("Subwoofer Out")
}

enum class SignalGeneratorMode(val label: String) {
    OFF("Off"),
    SINE_440("440 Hz"),
    SINE_1K("1 kHz"),
    PINK_NOISE("Pink Noise"),
    CHORD_PAD("Studio Pad")
}

@JsonClass(generateAdapter = true)
data class AudioEngineStatus(
    val connectionState: EngineConnectionState = EngineConnectionState.NOT_CONNECTED,
    val backendName: String = "Native C++ / Oboe DSP (Pending Build 002)",
    val cpuLoadPercent: Float? = null,
    val latencyMs: Float? = null,
    val sampleRateHz: Int = 48000,
    val bufferSizeFrames: Int = 256,
    val statusMessage: String = "DSP Engine Not Connected — UI & Parameter Framework Ready"
)

@JsonClass(generateAdapter = true)
data class DspConfiguration(
    val sampleRateHz: Int = 48000,
    val bufferSizeFrames: Int = 256,
    val backendTarget: AudioBackendTarget = AudioBackendTarget.OBOE_AAUDIO,
    val lowLatencyMode: Boolean = true,
    val float32Processing: Boolean = true,
    val inputGainDb: Float = 0f
)

data class AudioDeviceDescriptor(
    val id: Int,
    val name: String,
    val typeLabel: String,
    val isDefault: Boolean = false,
    val channelCounts: List<Int> = listOf(2),
    val sampleRates: List<Int> = listOf(44100, 48000)
)

@JsonClass(generateAdapter = true)
data class AudioRouting(
    val inputSourceLabel: String = "Local Audio Engine Hook (Standby)",
    val outputBus: OutputBus = OutputBus.MAIN_LR,
    val selectedOutputDeviceId: Int? = null,
    val selectedOutputDeviceName: String = "System Default Output"
)
