package com.example.audio.engine

import com.example.audio.interfaces.AnalyzerDataInterface
import com.example.audio.interfaces.AudioEngineInterface
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.AnalyzerSnapshot
import com.example.audio.models.AudioEngineStatus
import com.example.audio.models.AudioRouting
import com.example.audio.models.DspConfiguration
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.ParametricEqParameters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Build 001 Standby Audio Engine implementation.
 * Stores and validates all DSP parameter state changes cleanly without fabricating
 * audio signal, CPU load, latency, or fake spectrum meter output.
 * In Build 002, swap or delegate this implementation to JNI + C++ / Oboe DSP.
 */
class StandbyAudioEngine : AudioEngineInterface, AnalyzerDataInterface {

    private val _engineStatus = MutableStateFlow(
        AudioEngineStatus(
            connectionState = EngineConnectionState.NOT_CONNECTED,
            backendName = "Native C++ / Oboe DSP (Pending Build 002)",
            cpuLoadPercent = null,
            latencyMs = null,
            sampleRateHz = 48000,
            bufferSizeFrames = 256,
            statusMessage = "NOT CONNECTED — Build 001 UI & DSP Contract Standby"
        )
    )
    override val engineStatus: StateFlow<AudioEngineStatus> = _engineStatus.asStateFlow()

    private val _analyzerSnapshot = MutableStateFlow(
        AnalyzerSnapshot(
            hasAudioSignal = false,
            statusText = "WAITING FOR AUDIO INPUT — DSP ENGINE NOT CONNECTED"
        )
    )
    override val analyzerSnapshot: StateFlow<AnalyzerSnapshot> = _analyzerSnapshot.asStateFlow()

    // Cached DSP state contracts ready to push to native Oboe engine on Build 002 connect
    var stagedDspConfig: DspConfiguration = DspConfiguration()
        private set
    var stagedParametricEq: ParametricEqParameters = ParametricEqParameters()
        private set
    var stagedGraphicEq: GraphicEqParameters = GraphicEqParameters()
        private set
    val stagedFxSlots: MutableMap<Int, FxSlotParameters> = mutableMapOf()
    var stagedMasterMixer: MasterMixerParameters = MasterMixerParameters()
        private set
    var stagedRouting: AudioRouting = AudioRouting()
        private set
    var stagedAnalyzerConfig: AnalyzerConfig = AnalyzerConfig()
        private set

    override suspend fun initializeEngine(config: DspConfiguration) {
        stagedDspConfig = config
        _engineStatus.update {
            it.copy(
                connectionState = EngineConnectionState.NOT_CONNECTED,
                sampleRateHz = config.sampleRateHz,
                bufferSizeFrames = config.bufferSizeFrames,
                cpuLoadPercent = null,
                latencyMs = null,
                statusMessage = "NOT CONNECTED — Native Oboe DSP library links in Build 002"
            )
        }
    }

    override suspend fun shutdownEngine() {
        _engineStatus.update {
            it.copy(
                connectionState = EngineConnectionState.NOT_CONNECTED,
                cpuLoadPercent = null,
                latencyMs = null,
                statusMessage = "NOT CONNECTED — Engine Standby"
            )
        }
    }

    override suspend fun applyDspConfiguration(config: DspConfiguration) {
        stagedDspConfig = config
        _engineStatus.update {
            it.copy(
                sampleRateHz = config.sampleRateHz,
                bufferSizeFrames = config.bufferSizeFrames
            )
        }
    }

    override suspend fun applyParametricEq(params: ParametricEqParameters) {
        stagedParametricEq = params
    }

    override suspend fun applyGraphicEq(params: GraphicEqParameters) {
        stagedGraphicEq = params
    }

    override suspend fun applyFxSlot(slot: FxSlotParameters) {
        stagedFxSlots[slot.slotIndex] = slot
    }

    override suspend fun applyMasterMixer(params: MasterMixerParameters) {
        stagedMasterMixer = params
    }

    override suspend fun applyAudioRouting(routing: AudioRouting) {
        stagedRouting = routing
    }

    override suspend fun resetClipIndicators() {
        _analyzerSnapshot.update {
            it.copy(clippedLeft = false, clippedRight = false)
        }
    }

    override suspend fun updateAnalyzerConfig(config: AnalyzerConfig) {
        stagedAnalyzerConfig = config
        _analyzerSnapshot.update {
            it.copy(
                rtaBandsDb = List(31) { config.dbRangeFloor }
            )
        }
    }
}
