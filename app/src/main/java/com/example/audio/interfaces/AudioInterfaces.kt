package com.example.audio.interfaces

import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.AnalyzerSnapshot
import com.example.audio.models.AudioDeviceDescriptor
import com.example.audio.models.AudioEngineStatus
import com.example.audio.models.AudioRouting
import com.example.audio.models.DspConfiguration
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.ParametricEqParameters
import kotlinx.coroutines.flow.StateFlow

/**
 * Primary boundary between the Jetpack Compose UI layer and the future C++ / Oboe DSP Engine.
 * Build 001 provides [com.example.audio.engine.StandbyAudioEngine] which maintains parameter
 * contracts without fabricating audio processing or fake telemetry.
 */
interface AudioEngineInterface {
    val engineStatus: StateFlow<AudioEngineStatus>

    suspend fun initializeEngine(config: DspConfiguration)
    suspend fun shutdownEngine()

    suspend fun applyDspConfiguration(config: DspConfiguration)
    suspend fun applyParametricEq(params: ParametricEqParameters)
    suspend fun applyGraphicEq(params: GraphicEqParameters)
    suspend fun applyFxSlot(slot: FxSlotParameters)
    suspend fun applyMasterMixer(params: MasterMixerParameters)
    suspend fun applyAudioRouting(routing: AudioRouting)
    suspend fun resetClipIndicators()
}

interface AnalyzerDataInterface {
    val analyzerSnapshot: StateFlow<AnalyzerSnapshot>
    suspend fun updateAnalyzerConfig(config: AnalyzerConfig)
}

interface AudioDeviceInterface {
    fun getAvailableOutputDevices(): List<AudioDeviceDescriptor>
    suspend fun selectOutputDevice(deviceId: Int?): AudioDeviceDescriptor
}
