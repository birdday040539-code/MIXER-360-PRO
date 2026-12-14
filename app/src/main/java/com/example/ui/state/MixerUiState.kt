package com.example.ui.state

import com.example.audio.engine.FxLibrary
import com.example.audio.engine.GlobalEqSnapshot
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.AnalyzerSnapshot
import com.example.audio.models.AudioDeviceDescriptor
import com.example.audio.models.AudioEngineStatus
import com.example.audio.models.AudioRouting
import com.example.audio.models.DspConfiguration
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.MusicPlayerState
import com.example.audio.models.ParametricEqParameters
import com.example.audio.models.SignalGeneratorMode
import com.example.audio.models.UiSettings
import com.example.data.local.PresetEntity
import com.example.data.local.SceneEntity
import com.example.ui.navigation.MixerPage

data class MixerUiState(
    val currentPage: MixerPage = MixerPage.DASHBOARD,
    val selectedParametricBandIndex: Int = 0,
    val selectedFxSlotIndex: Int = 0,
    val signalGeneratorMode: SignalGeneratorMode = SignalGeneratorMode.OFF,
    val engineStatus: AudioEngineStatus = AudioEngineStatus(),
    val globalEqSnapshot: GlobalEqSnapshot = GlobalEqSnapshot(),
    val dspConfig: DspConfiguration = DspConfiguration(),
    val routing: AudioRouting = AudioRouting(),
    val availableOutputDevices: List<AudioDeviceDescriptor> = emptyList(),
    val parametricEq: ParametricEqParameters = ParametricEqParameters(),
    val graphicEq: GraphicEqParameters = GraphicEqParameters(),
    val fxSlots: List<FxSlotParameters> = FxLibrary.createDefault8Slots(),
    val masterMixer: MasterMixerParameters = MasterMixerParameters(),
    val analyzerConfig: AnalyzerConfig = AnalyzerConfig(),
    val analyzerSnapshot: AnalyzerSnapshot = AnalyzerSnapshot(),
    val uiSettings: UiSettings = UiSettings(),
    val musicPlayer: MusicPlayerState = MusicPlayerState(),
    val presets: List<PresetEntity> = emptyList(),
    val scenes: List<SceneEntity> = emptyList(),
    val statusBannerMessage: String? = null
)
