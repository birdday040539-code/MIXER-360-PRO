package com.example.audio.models

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class MasterCompressorParams(
    val enabled: Boolean = true,
    val thresholdDb: Float = -12f,
    val ratio: Float = 3.0f,
    val attackMs: Float = 10f,
    val releaseMs: Float = 120f,
    val makeupDb: Float = 2.0f
)

@JsonClass(generateAdapter = true)
data class MasterLimiterParams(
    val enabled: Boolean = true,
    val ceilingDb: Float = -0.3f,
    val releaseMs: Float = 50f
)

enum class BassProfile(
    val displayName: String,
    val centerFreqHz: Float,
    val subBoostDb: Float,
    val harmonicDrivePercent: Float,
    val punchPercent: Float,
    val subMonoFocus: Boolean
) {
    DEEP_SUB("Deep Sub", 48f, 8.5f, 45f, 55f, true),
    CLUB_PUNCH("Club Punch", 65f, 10.5f, 60f, 80f, true),
    SPEAKER_BOOM("Car / Speaker", 82f, 9.5f, 78f, 65f, true),
    BASSHEAD_MAX("Basshead Max", 55f, 14.0f, 88f, 90f, true)
}

@JsonClass(generateAdapter = true)
data class BassEnhancerParams(
    val enabled: Boolean = false,
    val profileName: String = "Deep Sub",
    val centerFreqHz: Float = 55f,
    val subBoostDb: Float = 8.5f,
    val harmonicDrivePercent: Float = 50f,
    val punchPercent: Float = 60f,
    val subMonoFocus: Boolean = true
)

@JsonClass(generateAdapter = true)
data class StereoSeparationParams(
    val leftGainDb: Float = 0f,
    val rightGainDb: Float = 0f,
    val leftMuted: Boolean = false,
    val rightMuted: Boolean = false,
    val swapLeftRight: Boolean = false,
    val stereoWidthPercent: Float = 100f
)

@JsonClass(generateAdapter = true)
data class MasterMixerParameters(
    val masterVolumeDb: Float = 0f,
    val balance: Float = 0f, // -1.0 (L100) to +1.0 (R100)
    val dimEnabled: Boolean = false,
    val muted: Boolean = false,
    val masterBypass: Boolean = false,
    val compressor: MasterCompressorParams = MasterCompressorParams(),
    val limiter: MasterLimiterParams = MasterLimiterParams(),
    val bassEnhancer: BassEnhancerParams = BassEnhancerParams(),
    val stereoSeparation: StereoSeparationParams = StereoSeparationParams(),
    val virtualizerStrengthPercent: Float = 0f, // 0..100% 3D Surround Virtualizer
    val loudnessBoostDb: Float = 0f // 0..12 dB Loudness / Volume Booster
)

@JsonClass(generateAdapter = true)
data class AnalyzerConfig(
    val fftSize: Int = 2048,
    val peakHoldEnabled: Boolean = true,
    val decayDbPerSec: Float = 20f,
    val dbRangeFloor: Float = -90f,
    val showRtaOverlay: Boolean = true
)

data class AnalyzerSnapshot(
    val hasAudioSignal: Boolean = false,
    val statusText: String = "WAITING FOR AUDIO INPUT",
    val spectrumDb: List<Float> = emptyList(),
    val rtaBandsDb: List<Float> = List(31) { -90f },
    val peakLeftDb: Float? = null,
    val peakRightDb: Float? = null,
    val rmsLeftDb: Float? = null,
    val rmsRightDb: Float? = null,
    val stereoCorrelation: Float? = null,
    val phasePoints: List<Pair<Float, Float>> = emptyList(),
    val clippedLeft: Boolean = false,
    val clippedRight: Boolean = false
)

@JsonClass(generateAdapter = true)
data class UiSettings(
    val meterPeakHold: Boolean = true,
    val showDbReadouts: Boolean = true,
    val compactFaders: Boolean = false,
    val keepScreenOn: Boolean = false,
    val defaultPageIndex: Int = 0
)

@JsonClass(generateAdapter = true)
data class ConsoleSnapshotPayload(
    val dspConfig: DspConfiguration,
    val routing: AudioRouting,
    val parametricEq: ParametricEqParameters,
    val graphicEq: GraphicEqParameters,
    val fxSlots: List<FxSlotParameters>,
    val masterMixer: MasterMixerParameters
)
