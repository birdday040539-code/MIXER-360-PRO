package com.example.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.engine.AndroidAudioDspEngine
import com.example.audio.engine.EqMath
import com.example.audio.engine.FxLibrary
import com.example.audio.engine.GlobalAudioEffectController
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.AudioRouting
import com.example.audio.models.AudioTrack
import com.example.audio.models.BassEnhancerParams
import com.example.audio.models.BassProfile
import com.example.audio.models.ConsoleSnapshotPayload
import com.example.audio.models.DspConfiguration
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.EqBandId
import com.example.audio.models.FxRoutingMode
import com.example.audio.models.FxType
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterCompressorParams
import com.example.audio.models.MasterLimiterParams
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.OutputBus
import com.example.audio.models.ParametricEqParameters
import com.example.audio.models.PlayerSourceMode
import com.example.audio.models.RepeatMode
import com.example.audio.models.SignalGeneratorMode
import com.example.audio.models.StereoSeparationParams
import com.example.audio.models.UiSettings
import com.example.data.local.MixerDatabase
import com.example.data.local.PresetEntity
import com.example.data.local.SceneEntity
import com.example.data.local.SettingsDataStore
import com.example.data.repository.AudioDeviceRepository
import com.example.data.repository.LocalAudioPlayerController
import com.example.data.repository.MixerRepository
import com.example.ui.navigation.MixerPage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MixerViewModel(application: Application) : AndroidViewModel(application) {

    private val deviceRepository = AudioDeviceRepository(application)
    private val audioEngine = AndroidAudioDspEngine(
        context = application,
        deviceLookup = { id -> deviceRepository.findAudioDeviceInfo(id) }
    )
    private val globalAudioController = GlobalAudioEffectController()
    private val localMetadataHelper = LocalAudioPlayerController(application)
    private val database = MixerDatabase.getInstance(application)
    private val dataStore = SettingsDataStore(application)
    private val repository = MixerRepository(database.mixerDao(), dataStore)

    private val _uiState = MutableStateFlow(MixerUiState())
    val uiState: StateFlow<MixerUiState> = _uiState.asStateFlow()

    private var persistJob: Job? = null
    private var progressTickerJob: Job? = null
    private var initialLandingApplied = false

    init {
        refreshOutputDevices()
        observeFlows()
        loadInitialPersistedState()
        // External audio processing is opt-in; never alter system playback on app launch.
    }

    private fun observeFlows() {
        viewModelScope.launch {
            audioEngine.engineStatus.collect { status ->
                _uiState.update { it.copy(engineStatus = status) }
            }
        }
        viewModelScope.launch {
            audioEngine.analyzerSnapshot.collect { snapshot ->
                _uiState.update { it.copy(analyzerSnapshot = snapshot) }
            }
        }
        viewModelScope.launch {
            globalAudioController.snapshot.collect { snap ->
                _uiState.update { it.copy(globalEqSnapshot = snap) }
            }
        }
        viewModelScope.launch {
            repository.presets.collect { presets ->
                _uiState.update { it.copy(presets = presets) }
            }
        }
        viewModelScope.launch {
            repository.scenes.collect { scenes ->
                _uiState.update { it.copy(scenes = scenes) }
            }
        }
        viewModelScope.launch {
            repository.dspConfiguration.collect { config ->
                _uiState.update { it.copy(dspConfig = config) }
                audioEngine.applyDspConfiguration(config)
            }
        }
        viewModelScope.launch {
            repository.uiSettings.collect { settings ->
                _uiState.update { state ->
                    val targetPage = if (!initialLandingApplied) {
                        initialLandingApplied = true
                        MixerPage.fromIndex(settings.defaultPageIndex)
                    } else {
                        state.currentPage
                    }
                    state.copy(uiSettings = settings, currentPage = targetPage)
                }
            }
        }
        viewModelScope.launch {
            repository.analyzerConfig.collect { config ->
                _uiState.update { it.copy(analyzerConfig = config) }
                audioEngine.updateAnalyzerConfig(config)
            }
        }
    }

    private fun loadInitialPersistedState() {
        viewModelScope.launch {
            repository.seedInitialPresetsAndScenesIfEmpty()
            val savedSnapshot = repository.loadActiveConsoleSnapshot()
            if (savedSnapshot != null) {
                applySnapshotToState(savedSnapshot, persist = false)
            } else {
                val cfg = repository.dspConfiguration.first()
                audioEngine.initializeEngine(cfg)
            }

            val savedUris = repository.loadSavedTrackUris()
            if (savedUris.isNotEmpty()) {
                val tracks = savedUris.mapNotNull { uriStr ->
                    localMetadataHelper.resolveAudioTrack(Uri.parse(uriStr))
                }
                if (tracks.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            musicPlayer = it.musicPlayer.copy(
                                libraryTracks = tracks,
                                queue = tracks,
                                currentTrackIndex = 0,
                                durationMs = tracks.first().durationMs
                            )
                        )
                    }
                }
            }
        }
    }

    fun navigateTo(page: MixerPage) {
        _uiState.update { it.copy(currentPage = page) }
    }

    fun clearBannerMessage() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    private fun showMessage(message: String) {
        _uiState.update { it.copy(statusBannerMessage = message) }
    }

    fun refreshOutputDevices() {
        val devices = deviceRepository.getAvailableOutputDevices()
        _uiState.update { it.copy(availableOutputDevices = devices) }
    }

    fun toggleEngineConnection() {
        viewModelScope.launch {
            val isConnected = _uiState.value.engineStatus.connectionState == EngineConnectionState.CONNECTED
            if (isConnected) {
                stopProgressTicker()
                _uiState.update {
                    it.copy(
                        signalGeneratorMode = SignalGeneratorMode.OFF,
                        musicPlayer = it.musicPlayer.copy(isPlaying = false)
                    )
                }
                audioEngine.shutdownEngine()
                showMessage("Audio DSP Engine disconnected")
            } else {
                audioEngine.initializeEngine(_uiState.value.dspConfig)
                showMessage("Audio DSP Engine connected & armed")
            }
        }
    }

    fun setSignalGeneratorMode(mode: SignalGeneratorMode) {
        _uiState.update { it.copy(signalGeneratorMode = mode) }
        audioEngine.setSignalGeneratorMode(mode)
        if (mode != SignalGeneratorMode.OFF) {
            showMessage("Oscillator active: ${mode.label} → 10-Stage DSP")
        }
    }

    fun toggleGlobalAudioEffect(enabled: Boolean) {
        val state = _uiState.value
        globalAudioController.setGlobalEqEnabled(
            enabled = enabled,
            peq = state.parametricEq,
            geq = state.graphicEq,
            fxSlots = state.fxSlots,
            master = state.masterMixer,
            dspConfig = state.dspConfig
        )
    }

    // --- PAGE 02: MUSIC PLAYER ---

    fun setPlayerSourceMode(mode: PlayerSourceMode) {
        if (mode == PlayerSourceMode.YOUTUBE_EMBED && _uiState.value.musicPlayer.isPlaying) {
            audioEngine.pauseFilePlayback()
            stopProgressTicker()
        }
        _uiState.update {
            it.copy(
                musicPlayer = it.musicPlayer.copy(
                    playerSourceMode = mode,
                    isPlaying = if (mode == PlayerSourceMode.YOUTUBE_EMBED) false else it.musicPlayer.isPlaying
                )
            )
        }
    }

    fun addLocalAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val resolved = uris.mapNotNull { localMetadataHelper.resolveAudioTrack(it) }
            if (resolved.isEmpty()) {
                showMessage("Could not read selected audio file(s).")
                return@launch
            }
            val currentLib = _uiState.value.musicPlayer.libraryTracks
            val mergedLib = (currentLib + resolved).distinctBy { it.uriString }
            val currentQueue = _uiState.value.musicPlayer.queue
            val mergedQueue = (currentQueue + resolved).distinctBy { it.uriString }
            val newIndex = if (_uiState.value.musicPlayer.currentTrackIndex < 0 && mergedQueue.isNotEmpty()) {
                0
            } else {
                _uiState.value.musicPlayer.currentTrackIndex
            }
            val activeDuration = mergedQueue.getOrNull(newIndex)?.durationMs ?: 0L
            _uiState.update {
                it.copy(
                    musicPlayer = it.musicPlayer.copy(
                        libraryTracks = mergedLib,
                        queue = mergedQueue,
                        currentTrackIndex = newIndex,
                        durationMs = if (it.musicPlayer.durationMs == 0L) activeDuration else it.musicPlayer.durationMs
                    )
                )
            }
            repository.persistTrackUris(mergedLib.map { it.uriString })
            showMessage("Added ${resolved.size} local track(s) to library")
        }
    }

    fun playTrackFromLibrary(track: AudioTrack) {
        val state = _uiState.value.musicPlayer
        val existingIdx = state.queue.indexOfFirst { it.id == track.id }
        val updatedQueue = if (existingIdx >= 0) state.queue else state.queue + track
        val targetIdx = if (existingIdx >= 0) existingIdx else updatedQueue.lastIndex
        startTrackAtIndex(updatedQueue, targetIdx)
    }

    fun addTrackToQueue(track: AudioTrack) {
        val state = _uiState.value.musicPlayer
        if (state.queue.any { it.id == track.id }) {
            showMessage("${track.title} is already in queue")
            return
        }
        val updatedQueue = state.queue + track
        val idx = if (state.currentTrackIndex < 0) 0 else state.currentTrackIndex
        _uiState.update {
            it.copy(
                musicPlayer = it.musicPlayer.copy(
                    queue = updatedQueue,
                    currentTrackIndex = idx
                )
            )
        }
        showMessage("Added to queue: ${track.title}")
    }

    fun removeTrackFromQueue(index: Int) {
        val state = _uiState.value.musicPlayer
        if (index !in state.queue.indices) return
        val updatedQueue = state.queue.toMutableList().apply { removeAt(index) }
        val wasPlayingCurrent = index == state.currentTrackIndex
        if (wasPlayingCurrent) {
            audioEngine.stopFilePlayback()
            stopProgressTicker()
        }
        val nextIndex = when {
            updatedQueue.isEmpty() -> -1
            index < state.currentTrackIndex -> state.currentTrackIndex - 1
            index == state.currentTrackIndex -> index.coerceAtMost(updatedQueue.lastIndex)
            else -> state.currentTrackIndex
        }
        _uiState.update {
            it.copy(
                musicPlayer = it.musicPlayer.copy(
                    queue = updatedQueue,
                    currentTrackIndex = nextIndex,
                    isPlaying = if (wasPlayingCurrent) false else it.musicPlayer.isPlaying,
                    positionMs = if (wasPlayingCurrent) 0L else it.musicPlayer.positionMs,
                    durationMs = updatedQueue.getOrNull(nextIndex)?.durationMs ?: 0L
                )
            )
        }
    }

    fun clearQueue() {
        audioEngine.stopFilePlayback()
        stopProgressTicker()
        _uiState.update {
            it.copy(
                musicPlayer = it.musicPlayer.copy(
                    queue = emptyList(),
                    currentTrackIndex = -1,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L
                )
            )
        }
    }

    fun playQueueIndex(index: Int) {
        val queue = _uiState.value.musicPlayer.queue
        if (index in queue.indices) {
            startTrackAtIndex(queue, index)
        }
    }

    private fun startTrackAtIndex(queue: List<AudioTrack>, index: Int) {
        val track = queue.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                musicPlayer = it.musicPlayer.copy(
                    playerSourceMode = PlayerSourceMode.LOCAL_LIBRARY,
                    queue = queue,
                    currentTrackIndex = index,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = track.durationMs
                )
            )
        }
        audioEngine.prepareAndPlayTrack(
            track = track,
            onDurationResolved = { dur ->
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(musicPlayer = it.musicPlayer.copy(durationMs = dur, isPlaying = true))
                    }
                    startProgressTicker()
                }
            },
            onCompleted = {
                viewModelScope.launch { handleTrackCompletion() }
            },
            onError = { err ->
                viewModelScope.launch {
                    stopProgressTicker()
                    _uiState.update {
                        it.copy(musicPlayer = it.musicPlayer.copy(isPlaying = false))
                    }
                    showMessage("Audio decode/playback error: $err")
                }
            }
        )
        startProgressTicker()
    }

    private fun handleTrackCompletion() {
        val state = _uiState.value.musicPlayer
        if (state.repeatMode == RepeatMode.ONE && state.currentTrackIndex in state.queue.indices) {
            startTrackAtIndex(state.queue, state.currentTrackIndex)
        } else {
            skipNext()
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value.musicPlayer
        if (state.playerSourceMode == PlayerSourceMode.YOUTUBE_EMBED) {
            showMessage("Use YouTube player controls directly (YouTube Policy Mode)")
            return
        }
        val track = state.currentTrack
        if (track == null) {
            showMessage("Load a local audio file in Page 02 or use Console Oscillator")
            return
        }
        if (state.isPlaying) {
            audioEngine.pauseFilePlayback()
            stopProgressTicker()
            _uiState.update { it.copy(musicPlayer = it.musicPlayer.copy(isPlaying = false)) }
        } else {
            if (audioEngine.hasActiveTrack(track.uriString) && audioEngine.resumeFilePlayback()) {
                _uiState.update { it.copy(musicPlayer = it.musicPlayer.copy(isPlaying = true)) }
                startProgressTicker()
            } else {
                startTrackAtIndex(state.queue, state.currentTrackIndex)
            }
        }
    }

    fun skipNext() {
        val state = _uiState.value.musicPlayer
        if (state.queue.isEmpty()) return
        val nextIdx = if (state.shuffleEnabled && state.queue.size > 1) {
            val candidates = state.queue.indices.filter { it != state.currentTrackIndex }
            candidates.random()
        } else {
            val candidate = state.currentTrackIndex + 1
            if (candidate < state.queue.size) {
                candidate
            } else if (state.repeatMode == RepeatMode.ALL) {
                0
            } else {
                audioEngine.stopFilePlayback()
                stopProgressTicker()
                _uiState.update {
                    it.copy(musicPlayer = it.musicPlayer.copy(isPlaying = false, positionMs = 0L))
                }
                return
            }
        }
        startTrackAtIndex(state.queue, nextIdx)
    }

    fun skipPrevious() {
        val state = _uiState.value.musicPlayer
        if (state.queue.isEmpty()) return
        if (state.positionMs > 3000L) {
            seekTo(0L)
            return
        }
        val prevIdx = if (state.currentTrackIndex - 1 >= 0) {
            state.currentTrackIndex - 1
        } else if (state.repeatMode == RepeatMode.ALL) {
            state.queue.lastIndex
        } else {
            0
        }
        startTrackAtIndex(state.queue, prevIdx)
    }

    fun seekTo(positionMs: Long) {
        audioEngine.seekTo(positionMs)
        _uiState.update {
            it.copy(musicPlayer = it.musicPlayer.copy(positionMs = positionMs))
        }
    }

    fun cycleRepeatMode() {
        _uiState.update {
            val next = when (it.musicPlayer.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            it.copy(musicPlayer = it.musicPlayer.copy(repeatMode = next))
        }
    }

    fun toggleShuffle() {
        _uiState.update {
            it.copy(musicPlayer = it.musicPlayer.copy(shuffleEnabled = !it.musicPlayer.shuffleEnabled))
        }
    }

    fun updateYoutubeInput(input: String) {
        _uiState.update {
            it.copy(musicPlayer = it.musicPlayer.copy(youtubeUrlOrId = input))
        }
    }

    fun loadYoutubeVideo(rawInput: String) {
        val videoId = extractYoutubeVideoId(rawInput)
        if (videoId == null) {
            showMessage("Enter a valid YouTube URL or 11-character Video ID")
            return
        }
        if (_uiState.value.musicPlayer.isPlaying) {
            audioEngine.pauseFilePlayback()
            stopProgressTicker()
        }
        _uiState.update {
            it.copy(
                musicPlayer = it.musicPlayer.copy(
                    playerSourceMode = PlayerSourceMode.YOUTUBE_EMBED,
                    youtubeLoadedVideoId = videoId,
                    isPlaying = false
                )
            )
        }
    }

    private fun extractYoutubeVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) return trimmed
        val regex = Regex("(?:v=|/embed/|youtu\\.be/|/shorts/|/live/)([a-zA-Z0-9_-]{11})")
        return regex.find(trimmed)?.groupValues?.get(1)
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(200L)
                if (_uiState.value.musicPlayer.isPlaying) {
                    val pos = audioEngine.getCurrentPositionMs()
                    _uiState.update {
                        it.copy(musicPlayer = it.musicPlayer.copy(positionMs = pos))
                    }
                }
            }
        }
    }

    private fun stopProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = null
    }

    // --- PAGE 03: PARAMETRIC EQ ---

    fun selectParametricBand(index: Int) {
        _uiState.update { it.copy(selectedParametricBandIndex = index.coerceIn(0, 3)) }
    }

    fun updateParametricBand(
        bandId: EqBandId,
        frequencyHz: Float? = null,
        gainDb: Float? = null,
        q: Float? = null,
        enabled: Boolean? = null
    ) {
        val current = _uiState.value.parametricEq
        val updatedBands = current.bands.map { band ->
            if (band.id == bandId) {
                band.copy(
                    frequencyHz = (frequencyHz ?: band.frequencyHz).coerceIn(20f, 20000f),
                    gainDb = (gainDb ?: band.gainDb).coerceIn(-18f, 18f),
                    q = (q ?: band.q).coerceIn(0.3f, 16f),
                    enabled = enabled ?: band.enabled
                )
            } else band
        }
        updateParametricEqState(current.copy(bands = updatedBands, activePresetName = "Custom"))
    }

    fun updateParametricHpf(enabled: Boolean? = null, frequencyHz: Float? = null) {
        val current = _uiState.value.parametricEq
        val updated = current.hpf.copy(
            enabled = enabled ?: current.hpf.enabled,
            frequencyHz = (frequencyHz ?: current.hpf.frequencyHz).coerceIn(20f, 400f)
        )
        updateParametricEqState(current.copy(hpf = updated, activePresetName = "Custom"))
    }

    fun updateParametricLpf(enabled: Boolean? = null, frequencyHz: Float? = null) {
        val current = _uiState.value.parametricEq
        val updated = current.lpf.copy(
            enabled = enabled ?: current.lpf.enabled,
            frequencyHz = (frequencyHz ?: current.lpf.frequencyHz).coerceIn(2000f, 20000f)
        )
        updateParametricEqState(current.copy(lpf = updated, activePresetName = "Custom"))
    }

    fun toggleParametricEqBypass() {
        val current = _uiState.value.parametricEq
        updateParametricEqState(current.copy(bypassed = !current.bypassed))
    }

    fun resetParametricEq() {
        updateParametricEqState(ParametricEqParameters())
    }

    fun applyParametricPreset(name: String) {
        val preset = EqMath.parametricPresets[name] ?: return
        updateParametricEqState(preset.copy(bypassed = false))
    }

    private fun updateParametricEqState(params: ParametricEqParameters) {
        _uiState.update { it.copy(parametricEq = params) }
        viewModelScope.launch { audioEngine.applyParametricEq(params) }
        val s = _uiState.value
        globalAudioController.syncConsoleState(
            peq = params,
            geq = s.graphicEq,
            fxSlots = s.fxSlots,
            master = s.masterMixer,
            dspConfig = s.dspConfig
        )
        scheduleConsolePersist()
    }

    // --- PAGE 04: GRAPHIC EQ 31-BAND ---

    private fun normalizeGraphicEq(params: GraphicEqParameters): GraphicEqParameters {
        val normalized = List(GraphicEqParameters.ISO_31_FREQUENCIES_HZ.size) { index ->
            params.bandGainsDb.getOrNull(index)?.takeIf { it.isFinite() }?.coerceIn(-15f, 15f) ?: 0f
        }
        return params.copy(bandGainsDb = normalized)
    }

    fun updateGraphicEqBand(index: Int, gainDb: Float) {
        if (index !in GraphicEqParameters.ISO_31_FREQUENCIES_HZ.indices || !gainDb.isFinite()) return
        val current = normalizeGraphicEq(_uiState.value.graphicEq)
        val updatedGains = current.bandGainsDb.toMutableList().apply {
            this[index] = gainDb.coerceIn(-15f, 15f)
        }
        updateGraphicEqState(current.copy(bandGainsDb = updatedGains, activePresetName = "Custom"))
    }

    fun flattenGraphicEq() {
        updateGraphicEqState(
            _uiState.value.graphicEq.copy(
                bandGainsDb = List(31) { 0f },
                activePresetName = "Flat"
            )
        )
    }

    fun resetGraphicEq() {
        updateGraphicEqState(GraphicEqParameters())
    }

    fun toggleGraphicEqBypass() {
        val current = _uiState.value.graphicEq
        updateGraphicEqState(current.copy(bypassed = !current.bypassed))
    }

    fun applyGraphicEqPreset(name: String) {
        val gains = EqMath.graphicPresets[name] ?: return
        updateGraphicEqState(
            GraphicEqParameters(
                bypassed = false,
                bandGainsDb = gains,
                activePresetName = name
            )
        )
    }

    private fun updateGraphicEqState(params: GraphicEqParameters) {
        val normalized = normalizeGraphicEq(params)
        _uiState.update { it.copy(graphicEq = normalized) }
        viewModelScope.launch { audioEngine.applyGraphicEq(normalized) }
        val s = _uiState.value
        globalAudioController.syncConsoleState(
            peq = s.parametricEq,
            geq = normalized,
            fxSlots = s.fxSlots,
            master = s.masterMixer,
            dspConfig = s.dspConfig
        )
        scheduleConsolePersist()
    }

    // --- PAGE 05 & 06: FX RACK & FX EDITOR ---

    fun openFxEditorForSlot(slotIndex: Int) {
        _uiState.update {
            it.copy(
                selectedFxSlotIndex = slotIndex.coerceIn(0, 7),
                currentPage = MixerPage.FX_EDITOR
            )
        }
    }

    fun selectFxEditorSlot(slotIndex: Int) {
        _uiState.update { it.copy(selectedFxSlotIndex = slotIndex.coerceIn(0, 7)) }
    }

    fun toggleFxSlotEnabled(slotIndex: Int) {
        updateFxSlot(slotIndex) { it.copy(enabled = !it.enabled) }
    }

    fun toggleFxSlotRoutingMode(slotIndex: Int) {
        updateFxSlot(slotIndex) { slot ->
            val nextMode = if (slot.routingMode == FxRoutingMode.INSERT) {
                FxRoutingMode.SEND_RETURN
            } else {
                FxRoutingMode.INSERT
            }
            slot.copy(routingMode = nextMode)
        }
    }

    fun changeFxSlotType(slotIndex: Int, newType: FxType) {
        val defaults = FxLibrary.getDefaultParams(newType)
        updateFxSlot(slotIndex) { slot ->
            slot.copy(
                fxType = newType,
                customName = newType.displayName,
                activePresetName = "Studio Default",
                paramsA = defaults,
                paramsB = defaults,
                activeBank = "A"
            )
        }
    }

    fun updateFxSlotLevels(
        slotIndex: Int,
        inputLevelDb: Float? = null,
        outputLevelDb: Float? = null,
        wetDryPercent: Float? = null,
        sendLevelDb: Float? = null,
        returnLevelDb: Float? = null,
        mixPercent: Float? = null
    ) {
        updateFxSlot(slotIndex) { slot ->
            slot.copy(
                inputLevelDb = (inputLevelDb ?: slot.inputLevelDb).coerceIn(-24f, 12f),
                outputLevelDb = (outputLevelDb ?: slot.outputLevelDb).coerceIn(-24f, 12f),
                wetDryPercent = (wetDryPercent ?: slot.wetDryPercent).coerceIn(0f, 100f),
                sendLevelDb = (sendLevelDb ?: slot.sendLevelDb).coerceIn(-60f, 6f),
                returnLevelDb = (returnLevelDb ?: slot.returnLevelDb).coerceIn(-60f, 6f),
                mixPercent = (mixPercent ?: slot.mixPercent).coerceIn(0f, 100f)
            )
        }
    }

    fun updateFxParameter(slotIndex: Int, paramKey: String, value: Float) {
        updateFxSlot(slotIndex) { slot ->
            val spec = FxLibrary.getSpec(slot.fxType).parameters.firstOrNull { it.key == paramKey }
            val clamped = if (spec != null) value.coerceIn(spec.min, spec.max) else value
            if (slot.activeBank == "B") {
                slot.copy(
                    paramsB = slot.paramsB.toMutableMap().apply { put(paramKey, clamped) },
                    activePresetName = "Custom (B)"
                )
            } else {
                slot.copy(
                    paramsA = slot.paramsA.toMutableMap().apply { put(paramKey, clamped) },
                    activePresetName = "Custom (A)"
                )
            }
        }
    }

    fun switchFxCompareBank(slotIndex: Int, bank: String) {
        val targetBank = if (bank == "B") "B" else "A"
        updateFxSlot(slotIndex) { slot -> slot.copy(activeBank = targetBank) }
    }

    fun copyActiveBankToOther(slotIndex: Int) {
        updateFxSlot(slotIndex) { slot ->
            if (slot.activeBank == "A") {
                slot.copy(paramsB = slot.paramsA.toMap())
            } else {
                slot.copy(paramsA = slot.paramsB.toMap())
            }
        }
        showMessage("Copied active parameters to compare bank")
    }

    fun applyFxSlotPreset(slotIndex: Int, presetName: String) {
        updateFxSlot(slotIndex) { slot ->
            val preset = FxLibrary.getSpec(slot.fxType).presets.firstOrNull { it.name == presetName }
                ?: return@updateFxSlot slot
            if (slot.activeBank == "B") {
                slot.copy(paramsB = preset.values, activePresetName = presetName)
            } else {
                slot.copy(paramsA = preset.values, activePresetName = presetName)
            }
        }
    }

    fun resetFxSlot(slotIndex: Int) {
        updateFxSlot(slotIndex) { slot ->
            val defaults = FxLibrary.getDefaultParams(slot.fxType)
            slot.copy(
                inputLevelDb = 0f,
                outputLevelDb = 0f,
                wetDryPercent = if (slot.slotIndex < 4) 35f else 65f,
                sendLevelDb = -6f,
                returnLevelDb = 0f,
                mixPercent = 50f,
                activePresetName = "Studio Default",
                paramsA = defaults,
                paramsB = defaults,
                activeBank = "A"
            )
        }
    }

    private fun updateFxSlot(slotIndex: Int, transform: (com.example.audio.models.FxSlotParameters) -> com.example.audio.models.FxSlotParameters) {
        val slots = _uiState.value.fxSlots
        if (slotIndex !in slots.indices) return
        val updatedSlot = transform(slots[slotIndex])
        val updatedList = slots.toMutableList().apply { this[slotIndex] = updatedSlot }
        _uiState.update { it.copy(fxSlots = updatedList) }
        viewModelScope.launch { audioEngine.applyFxSlot(updatedSlot) }
        val s = _uiState.value
        globalAudioController.syncConsoleState(
            peq = s.parametricEq,
            geq = s.graphicEq,
            fxSlots = updatedList,
            master = s.masterMixer,
            dspConfig = s.dspConfig
        )
        scheduleConsolePersist()
    }

    // --- PAGE 07: ANALYZER ---

    fun updateAnalyzerConfig(config: AnalyzerConfig) {
        _uiState.update { it.copy(analyzerConfig = config) }
        viewModelScope.launch {
            audioEngine.updateAnalyzerConfig(config)
            repository.saveAnalyzerConfig(config)
        }
    }

    fun resetAnalyzerClips() {
        viewModelScope.launch { audioEngine.resetClipIndicators() }
    }

    // --- PAGE 08: MASTER MIXER ---

    fun updateMasterMixer(transform: (MasterMixerParameters) -> MasterMixerParameters) {
        val updated = transform(_uiState.value.masterMixer)
        _uiState.update { it.copy(masterMixer = updated) }
        viewModelScope.launch { audioEngine.applyMasterMixer(updated) }
        val s = _uiState.value
        globalAudioController.syncConsoleState(
            peq = s.parametricEq,
            geq = s.graphicEq,
            fxSlots = s.fxSlots,
            master = updated,
            dspConfig = s.dspConfig
        )
        scheduleConsolePersist()
    }

    fun updateMasterCompressor(transform: (MasterCompressorParams) -> MasterCompressorParams) {
        updateMasterMixer { it.copy(compressor = transform(it.compressor)) }
    }

    fun updateMasterLimiter(transform: (MasterLimiterParams) -> MasterLimiterParams) {
        updateMasterMixer { it.copy(limiter = transform(it.limiter)) }
    }

    fun updateBassEnhancer(transform: (BassEnhancerParams) -> BassEnhancerParams) {
        updateMasterMixer { it.copy(bassEnhancer = transform(it.bassEnhancer)) }
    }

    fun applyBassProfile(profile: BassProfile) {
        updateMasterMixer {
            it.copy(
                bassEnhancer = BassEnhancerParams(
                    enabled = true,
                    profileName = profile.displayName,
                    centerFreqHz = profile.centerFreqHz,
                    subBoostDb = profile.subBoostDb,
                    harmonicDrivePercent = profile.harmonicDrivePercent,
                    punchPercent = profile.punchPercent,
                    subMonoFocus = profile.subMonoFocus
                )
            )
        }
        showMessage("Bass Engine: ${profile.displayName} active")
    }

    fun updateStereoSeparation(transform: (StereoSeparationParams) -> StereoSeparationParams) {
        updateMasterMixer { it.copy(stereoSeparation = transform(it.stereoSeparation)) }
    }

    fun selectStereoChannelFocus(focus: String) {
        when (focus) {
            "LEFT" -> updateMasterMixer {
                it.copy(
                    balance = 0f,
                    stereoSeparation = it.stereoSeparation.copy(leftMuted = false, rightMuted = true)
                )
            }
            "RIGHT" -> updateMasterMixer {
                it.copy(
                    balance = 0f,
                    stereoSeparation = it.stereoSeparation.copy(leftMuted = true, rightMuted = false)
                )
            }
            else -> updateMasterMixer {
                it.copy(
                    balance = 0f,
                    stereoSeparation = it.stereoSeparation.copy(leftMuted = false, rightMuted = false)
                )
            }
        }
    }

    fun selectOutputBus(bus: OutputBus) {
        val updated = _uiState.value.routing.copy(outputBus = bus)
        _uiState.update { it.copy(routing = updated) }
        viewModelScope.launch { audioEngine.applyAudioRouting(updated) }
        scheduleConsolePersist()
    }

    fun selectOutputDevice(deviceId: Int?) {
        viewModelScope.launch {
            val descriptor = deviceRepository.selectOutputDevice(deviceId)
            val updated = _uiState.value.routing.copy(
                selectedOutputDeviceId = if (descriptor.id == -1) null else descriptor.id,
                selectedOutputDeviceName = descriptor.name
            )
            _uiState.update { it.copy(routing = updated) }
            audioEngine.applyAudioRouting(updated)
            scheduleConsolePersist()
            showMessage("Output routed to: ${descriptor.name}")
        }
    }

    // --- PAGE 09: PRESETS, SCENES & SETTINGS ---

    fun savePreset(name: String, category: String = "User") {
        if (name.isBlank()) {
            showMessage("Preset name cannot be empty")
            return
        }
        val payload = buildCurrentPayload()
        viewModelScope.launch {
            repository.savePreset(name, category, payload)
            showMessage("Saved preset: ${name.trim()}")
        }
    }

    fun loadPreset(preset: PresetEntity) {
        val payload = repository.decodePayload(preset.payloadJson)
        if (payload == null) {
            showMessage("Could not decode preset ${preset.name}")
            return
        }
        viewModelScope.launch {
            applySnapshotToState(payload, persist = true)
            showMessage("Loaded preset: ${preset.name}")
        }
    }

    fun renamePreset(id: Long, newName: String) {
        viewModelScope.launch {
            repository.renamePreset(id, newName)
            showMessage("Preset renamed")
        }
    }

    fun deletePreset(id: Long) {
        viewModelScope.launch {
            repository.deletePreset(id)
            showMessage("Preset deleted")
        }
    }

    fun saveScene(name: String) {
        if (name.isBlank()) {
            showMessage("Scene name cannot be empty")
            return
        }
        val nextNum = (_uiState.value.scenes.maxOfOrNull { it.sceneNumber } ?: 0) + 1
        val payload = buildCurrentPayload()
        viewModelScope.launch {
            repository.saveScene(nextNum, name, payload)
            showMessage("Saved Scene #${nextNum.toString().padStart(2, '0')}: ${name.trim()}")
        }
    }

    fun loadScene(scene: SceneEntity) {
        val payload = repository.decodePayload(scene.payloadJson)
        if (payload == null) {
            showMessage("Could not decode scene ${scene.name}")
            return
        }
        viewModelScope.launch {
            applySnapshotToState(payload, persist = true)
            showMessage("Loaded Scene #${scene.sceneNumber.toString().padStart(2, '0')}: ${scene.name}")
        }
    }

    fun renameScene(id: Long, newName: String) {
        viewModelScope.launch {
            repository.renameScene(id, newName)
            showMessage("Scene renamed")
        }
    }

    fun deleteScene(id: Long) {
        viewModelScope.launch {
            repository.deleteScene(id)
            showMessage("Scene deleted")
        }
    }

    fun updateDspConfiguration(transform: (DspConfiguration) -> DspConfiguration) {
        val updated = transform(_uiState.value.dspConfig)
        _uiState.update { it.copy(dspConfig = updated) }
        viewModelScope.launch {
            repository.saveDspConfiguration(updated)
            audioEngine.applyDspConfiguration(updated)
        }
        val s = _uiState.value
        globalAudioController.syncConsoleState(
            peq = s.parametricEq,
            geq = s.graphicEq,
            fxSlots = s.fxSlots,
            master = s.masterMixer,
            dspConfig = updated
        )
        scheduleConsolePersist()
    }

    fun updateUiSettings(transform: (UiSettings) -> UiSettings) {
        val previous = _uiState.value.uiSettings
        val updated = transform(previous)
        _uiState.update { it.copy(uiSettings = updated) }
        viewModelScope.launch {
            repository.saveUiSettings(updated)
        }
        if (updated.meterPeakHold != previous.meterPeakHold) {
            updateAnalyzerConfig(_uiState.value.analyzerConfig.copy(peakHoldEnabled = updated.meterPeakHold))
        }
    }

    private fun buildCurrentPayload(): ConsoleSnapshotPayload {
        val s = _uiState.value
        return ConsoleSnapshotPayload(
            dspConfig = s.dspConfig,
            routing = s.routing,
            parametricEq = s.parametricEq,
            graphicEq = s.graphicEq,
            fxSlots = s.fxSlots,
            masterMixer = s.masterMixer
        )
    }

    private suspend fun applySnapshotToState(payload: ConsoleSnapshotPayload, persist: Boolean) {
        val slots = payload.fxSlots.ifEmpty { FxLibrary.createDefault8Slots() }
        val normalizedGeq = normalizeGraphicEq(payload.graphicEq)
        val normalizedPayload = payload.copy(graphicEq = normalizedGeq)
        _uiState.update {
            it.copy(
                dspConfig = payload.dspConfig,
                routing = payload.routing,
                parametricEq = payload.parametricEq,
                graphicEq = normalizedGeq,
                fxSlots = slots,
                masterMixer = payload.masterMixer
            )
        }
        audioEngine.applyDspConfiguration(payload.dspConfig)
        audioEngine.applyAudioRouting(payload.routing)
        audioEngine.applyParametricEq(payload.parametricEq)
        audioEngine.applyGraphicEq(normalizedGeq)
        audioEngine.applyAllFxSlots(slots)
        audioEngine.applyMasterMixer(payload.masterMixer)
        globalAudioController.syncConsoleState(
            peq = payload.parametricEq,
            geq = normalizedGeq,
            fxSlots = slots,
            master = payload.masterMixer,
            dspConfig = payload.dspConfig
        )
        if (persist) {
            repository.saveDspConfiguration(payload.dspConfig)
            repository.persistActiveConsoleSnapshot(normalizedPayload)
        }
    }

    private fun scheduleConsolePersist() {
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(350L)
            repository.persistActiveConsoleSnapshot(buildCurrentPayload())
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopProgressTicker()
        globalAudioController.release()
        audioEngine.release()
    }
}
