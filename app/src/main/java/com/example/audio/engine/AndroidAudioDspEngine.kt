package com.example.audio.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Process
import com.example.audio.interfaces.AnalyzerDataInterface
import com.example.audio.interfaces.AudioEngineInterface
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.AnalyzerSnapshot
import com.example.audio.models.AudioEngineStatus
import com.example.audio.models.AudioRouting
import com.example.audio.models.AudioTrack as MixerAudioTrack
import com.example.audio.models.DspConfiguration
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.ParametricEqParameters
import com.example.audio.models.SignalGeneratorMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time Kotlin Float32 Audio DSP Engine backed by MediaExtractor + MediaCodec + AudioTrack.
 * Processes all 10 console pipeline stages (Input Gain -> Parametric EQ -> 31-Band GEQ ->
 * 8-Slot FX Rack -> Main Mixer -> Master Comp/Limiter -> AudioTrack Output) and computes
 * live FFT/RTA/Peak/RMS/Stereo/Phase analyzer telemetry from processed PCM frames.
 */
class AndroidAudioDspEngine(
    private val context: Context,
    private val deviceLookup: (Int?) -> AudioDeviceInfo?
) : AudioEngineInterface, AnalyzerDataInterface {

    private val dspProcessor = RealTimeDspProcessor(48000)
    private val fftAnalyzer = FftAnalyzer()

    private val _engineStatus = MutableStateFlow(
        AudioEngineStatus(
            connectionState = EngineConnectionState.CONNECTED,
            backendName = "Kotlin Float32 AudioTrack DSP (Oboe C++ Upgrade Ready)",
            cpuLoadPercent = 0f,
            latencyMs = null,
            sampleRateHz = 48000,
            bufferSizeFrames = 256,
            statusMessage = "DSP Engine Connected & Armed (Idle)"
        )
    )
    override val engineStatus: StateFlow<AudioEngineStatus> = _engineStatus.asStateFlow()

    private val _analyzerSnapshot = MutableStateFlow(
        AnalyzerSnapshot(
            hasAudioSignal = false,
            statusText = "WAITING FOR AUDIO INPUT"
        )
    )
    override val analyzerSnapshot: StateFlow<AnalyzerSnapshot> = _analyzerSnapshot.asStateFlow()

    @Volatile private var dspConfig = DspConfiguration()
    @Volatile private var analyzerConfig = AnalyzerConfig()
    @Volatile private var fxSlotsState: List<FxSlotParameters> = FxLibrary.createDefault8Slots()
    @Volatile private var selectedDeviceId: Int? = null

    @Volatile private var signalGenMode = SignalGeneratorMode.OFF
    @Volatile private var isFilePlaying = false
    @Volatile private var isEngineArmed = true

    @Volatile private var pendingSeekMs: Long = -1L
    @Volatile private var currentPositionMs: Long = 0L
    @Volatile private var currentDurationMs: Long = 0L

    private var activeTrack: MixerAudioTrack? = null
    private var onTrackDurationResolved: ((Long) -> Unit)? = null
    private var onTrackCompleted: (() -> Unit)? = null
    private var onPlaybackError: ((String) -> Unit)? = null

    private var workerThread: Thread? = null
    @Volatile private var threadRunning = false

    private val stateLock = Any()

    override suspend fun initializeEngine(config: DspConfiguration) {
        dspConfig = config
        dspProcessor.updateDspConfig(config)
        isEngineArmed = true
        val estLatencyMs = (config.bufferSizeFrames * 2f / config.sampleRateHz.coerceAtLeast(1)) * 1000f
        _engineStatus.update {
            it.copy(
                connectionState = EngineConnectionState.CONNECTED,
                backendName = "Kotlin Float32 AudioTrack DSP (Oboe C++ Upgrade Ready)",
                sampleRateHz = config.sampleRateHz,
                bufferSizeFrames = config.bufferSizeFrames,
                latencyMs = estLatencyMs,
                cpuLoadPercent = if (isAudioActive()) it.cpuLoadPercent ?: 0f else 0f,
                statusMessage = if (isAudioActive()) {
                    "DSP Engine Active • ${config.sampleRateHz / 1000.0} kHz"
                } else {
                    "DSP Engine Connected & Armed (Idle — Play Audio or Enable Oscillator)"
                }
            )
        }
    }

    override suspend fun shutdownEngine() {
        stopPlaybackAndThread()
        signalGenMode = SignalGeneratorMode.OFF
        isEngineArmed = false
        _engineStatus.update {
            it.copy(
                connectionState = EngineConnectionState.NOT_CONNECTED,
                cpuLoadPercent = null,
                latencyMs = null,
                statusMessage = "DSP Engine Disconnected"
            )
        }
        emitIdleAnalyzer()
    }

    override suspend fun applyDspConfiguration(config: DspConfiguration) {
        val sampleRateChanged = dspConfig.sampleRateHz != config.sampleRateHz ||
            dspConfig.bufferSizeFrames != config.bufferSizeFrames
        dspConfig = config
        dspProcessor.updateDspConfig(config)
        if (isEngineArmed) {
            val estLatencyMs = (config.bufferSizeFrames * 2f / config.sampleRateHz.coerceAtLeast(1)) * 1000f
            _engineStatus.update {
                it.copy(
                    sampleRateHz = config.sampleRateHz,
                    bufferSizeFrames = config.bufferSizeFrames,
                    latencyMs = estLatencyMs
                )
            }
        }
        if (sampleRateChanged && isAudioActive()) {
            // Restart audio thread cleanly at new sample rate / buffer size
            restartWorkerIfActive()
        }
    }

    override suspend fun applyParametricEq(params: ParametricEqParameters) {
        dspProcessor.updateParametricEq(params)
    }

    override suspend fun applyGraphicEq(params: GraphicEqParameters) {
        dspProcessor.updateGraphicEq(params)
    }

    override suspend fun applyFxSlot(slot: FxSlotParameters) {
        val updated = fxSlotsState.toMutableList()
        if (slot.slotIndex in updated.indices) {
            updated[slot.slotIndex] = slot
            fxSlotsState = updated
            dspProcessor.updateFxSlots(updated)
        }
    }

    fun applyAllFxSlots(slots: List<FxSlotParameters>) {
        fxSlotsState = slots
        dspProcessor.updateFxSlots(slots)
    }

    override suspend fun applyMasterMixer(params: MasterMixerParameters) {
        dspProcessor.updateMasterMixer(params)
    }

    override suspend fun applyAudioRouting(routing: AudioRouting) {
        selectedDeviceId = routing.selectedOutputDeviceId
        currentAudioTrack?.let { track ->
            val info = deviceLookup(selectedDeviceId)
            track.preferredDevice = info
        }
    }

    override suspend fun resetClipIndicators() {
        fftAnalyzer.resetClips()
        _analyzerSnapshot.update {
            it.copy(clippedLeft = false, clippedRight = false)
        }
    }

    override suspend fun updateAnalyzerConfig(config: AnalyzerConfig) {
        analyzerConfig = config
        if (!isAudioActive()) {
            _analyzerSnapshot.update {
                it.copy(rtaBandsDb = List(31) { config.dbRangeFloor })
            }
        }
    }

    // --- Transport & Signal Generator Control ---

    fun setSignalGeneratorMode(mode: SignalGeneratorMode) {
        signalGenMode = mode
        if (mode != SignalGeneratorMode.OFF) {
            isEngineArmed = true
            ensureWorkerRunning()
        } else if (!isFilePlaying) {
            stopWorkerThread()
            emitIdleAnalyzer()
        }
    }

    fun prepareAndPlayTrack(
        track: MixerAudioTrack,
        onDurationResolved: (Long) -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        synchronized(stateLock) {
            stopWorkerThread()
            activeTrack = track
            onTrackDurationResolved = onDurationResolved
            onTrackCompleted = onCompleted
            onPlaybackError = onError
            currentPositionMs = 0L
            currentDurationMs = track.durationMs
            pendingSeekMs = -1L
            isFilePlaying = true
            isEngineArmed = true
            dspProcessor.resetAllStates()
            startWorkerThread()
        }
    }

    fun pauseFilePlayback() {
        isFilePlaying = false
        if (signalGenMode == SignalGeneratorMode.OFF) {
            stopWorkerThread()
            emitIdleAnalyzer()
        }
    }

    fun resumeFilePlayback(): Boolean {
        if (activeTrack == null) return false
        isFilePlaying = true
        isEngineArmed = true
        ensureWorkerRunning()
        return true
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        currentPositionMs = safePos
        pendingSeekMs = safePos
    }

    fun stopFilePlayback() {
        synchronized(stateLock) {
            isFilePlaying = false
            activeTrack = null
            currentPositionMs = 0L
            if (signalGenMode == SignalGeneratorMode.OFF) {
                stopWorkerThread()
                emitIdleAnalyzer()
            }
        }
    }

    fun getCurrentPositionMs(): Long = currentPositionMs
    fun hasActiveTrack(uriString: String): Boolean = activeTrack?.uriString == uriString
    fun release() {
        stopPlaybackAndThread()
    }

    private fun isAudioActive(): Boolean = isFilePlaying || signalGenMode != SignalGeneratorMode.OFF

    private fun stopPlaybackAndThread() {
        isFilePlaying = false
        activeTrack = null
        stopWorkerThread()
    }

    private fun restartWorkerIfActive() {
        synchronized(stateLock) {
            if (isAudioActive()) {
                val resumePos = currentPositionMs
                stopWorkerThread()
                if (isFilePlaying && resumePos > 0L) {
                    pendingSeekMs = resumePos
                }
                startWorkerThread()
            }
        }
    }

    private fun ensureWorkerRunning() {
        synchronized(stateLock) {
            if (!threadRunning) {
                startWorkerThread()
            }
        }
    }

    private fun startWorkerThread() {
        threadRunning = true
        val t = Thread({ runAudioLoop() }, "Mixer360-DSP-Thread")
        workerThread = t
        t.start()
    }

    private fun stopWorkerThread() {
        threadRunning = false
        val t = workerThread
        workerThread = null
        if (t != null && t !== Thread.currentThread()) {
            try {
                t.join(600L)
            } catch (_: InterruptedException) {
            }
        }
    }

    @Volatile private var currentAudioTrack: AudioTrack? = null

    private fun runAudioLoop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }

        val sr = dspConfig.sampleRateHz.coerceIn(44100, 96000)
        dspProcessor.setSampleRate(sr)
        val blockFrames = dspConfig.bufferSizeFrames.coerceIn(128, 2048)

        val minBufBytes = AudioTrack.getMinBufferSize(
            sr,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(blockFrames * 8)
        val trackBufBytes = maxOf(minBufBytes, blockFrames * 4 * 2 * 4)

        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sr)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(trackBufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        deviceLookup(selectedDeviceId)?.let { audioTrack.preferredDevice = it }
        currentAudioTrack = audioTrack
        audioTrack.play()

        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var codecSampleRate = sr
        var codecChannels = 2
        var codecIsFloat = false
        var sawInputEos = false
        var sawOutputEos = false
        val codecInfo = MediaCodec.BufferInfo()
        val decodedFifo = FloatArray(131072) // Interleaved stereo ring
        var fifoRead = 0
        var fifoWrite = 0
        var fifoCount = 0

        fun openDecoder(track: MixerAudioTrack): Boolean {
            return try {
                val ex = MediaExtractor()
                ex.setDataSource(context, Uri.parse(track.uriString), null)
                var audioTrackIdx = -1
                var format: MediaFormat? = null
                for (i in 0 until ex.trackCount) {
                    val fmt = ex.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrackIdx = i
                        format = fmt
                        break
                    }
                }
                if (audioTrackIdx < 0 || format == null) {
                    ex.release()
                    onPlaybackError?.invoke("No audio track found in file")
                    return false
                }
                ex.selectTrack(audioTrackIdx)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/*"
                codecSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                codecChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    val durMs = (format.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
                    currentDurationMs = durMs
                    onTrackDurationResolved?.invoke(durMs)
                }
                val mc = MediaCodec.createDecoderByType(mime)
                mc.configure(format, null, null, 0)
                mc.start()
                extractor = ex
                codec = mc
                sawInputEos = false
                sawOutputEos = false
                if (pendingSeekMs >= 0L) {
                    ex.seekTo(pendingSeekMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    pendingSeekMs = -1L
                }
                true
            } catch (e: Exception) {
                onPlaybackError?.invoke(e.message ?: "Failed to decode audio file")
                false
            }
        }

        fun closeDecoder() {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
            codec = null
            extractor = null
        }

        val trackToDecode = if (isFilePlaying) activeTrack else null
        if (trackToDecode != null) {
            if (!openDecoder(trackToDecode)) {
                isFilePlaying = false
            }
        }

        val leftBuf = FloatArray(blockFrames)
        val rightBuf = FloatArray(blockFrames)
        val interleavedOut = FloatArray(blockFrames * 2)

        var oscPhase = 0.0
        var pinkB0 = 0f; var pinkB1 = 0f; var pinkB2 = 0f
        var lastAnalyzerEmitNs = 0L
        var resamplePos = 0.0
        var lastSrcL = 0f; var lastSrcR = 0f
        var curSrcL = 0f; var curSrcR = 0f

        try {
            while (threadRunning && isAudioActive()) {
                val frameStartNs = System.nanoTime()

                leftBuf.fill(0f)
                rightBuf.fill(0f)

                // Handle File Decoding when active
                if (isFilePlaying && activeTrack != null) {
                    if (codec == null && !sawOutputEos) {
                        openDecoder(activeTrack!!)
                    }

                    val seekTarget = pendingSeekMs
                    if (seekTarget >= 0L && extractor != null && codec != null) {
                        pendingSeekMs = -1L
                        extractor?.seekTo(seekTarget * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        codec?.flush()
                        fifoRead = 0; fifoWrite = 0; fifoCount = 0
                        sawInputEos = false; sawOutputEos = false
                        currentPositionMs = seekTarget
                    }

                    // Pump MediaCodec until we have enough decoded stereo samples
                    val ratio = codecSampleRate.toDouble() / sr.toDouble()
                    val neededStereoFloats = ((blockFrames * ratio).toInt() + 16) * 2
                    val mc = codec
                    val ex = extractor

                    var pumpGuard = 0
                    while (mc != null && ex != null && fifoCount < neededStereoFloats && !sawOutputEos && pumpGuard < 16) {
                        pumpGuard++
                        if (!sawInputEos) {
                            val inIdx = mc.dequeueInputBuffer(2000L)
                            if (inIdx >= 0) {
                                val buf = mc.getInputBuffer(inIdx)
                                val sampleSize = if (buf != null) ex.readSampleData(buf, 0) else -1
                                if (sampleSize < 0) {
                                    mc.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    val pts = ex.sampleTime
                                    mc.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                    ex.advance()
                                }
                            }
                        }

                        val outIdx = mc.dequeueOutputBuffer(codecInfo, 2000L)
                        when {
                            outIdx >= 0 -> {
                                val outBuf = mc.getOutputBuffer(outIdx)
                                if (outBuf != null && codecInfo.size > 0) {
                                    outBuf.position(codecInfo.offset)
                                    outBuf.limit(codecInfo.offset + codecInfo.size)
                                    currentPositionMs = (codecInfo.presentationTimeUs / 1000L).coerceAtLeast(0L)

                                    if (codecIsFloat) {
                                        val fb = outBuf.order(ByteOrder.nativeOrder()).asFloatBuffer()
                                        val count = fb.remaining()
                                        var idx = 0
                                        while (idx < count && fifoCount < decodedFifo.size - 2) {
                                            val l = fb.get(idx++)
                                            val r = if (codecChannels == 2 && idx < count) fb.get(idx++) else l
                                            decodedFifo[fifoWrite] = l
                                            fifoWrite = (fifoWrite + 1) % decodedFifo.size
                                            decodedFifo[fifoWrite] = r
                                            fifoWrite = (fifoWrite + 1) % decodedFifo.size
                                            fifoCount += 2
                                        }
                                    } else {
                                        val sb = outBuf.order(ByteOrder.nativeOrder()).asShortBuffer()
                                        val count = sb.remaining()
                                        var idx = 0
                                        val inv32768 = 1f / 32768f
                                        while (idx < count && fifoCount < decodedFifo.size - 2) {
                                            val l = sb.get(idx++) * inv32768
                                            val r = if (codecChannels == 2 && idx < count) sb.get(idx++) * inv32768 else l
                                            decodedFifo[fifoWrite] = l
                                            fifoWrite = (fifoWrite + 1) % decodedFifo.size
                                            decodedFifo[fifoWrite] = r
                                            fifoWrite = (fifoWrite + 1) % decodedFifo.size
                                            fifoCount += 2
                                        }
                                    }
                                }
                                mc.releaseOutputBuffer(outIdx, false)
                                if ((codecInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    sawOutputEos = true
                                }
                            }
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val newFmt = mc.outputFormat
                                if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    codecSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                }
                                if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    codecChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && newFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                    codecIsFloat = newFmt.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                                }
                            }
                        }
                    }

                    // Pull & linearly resample from FIFO into leftBuf / rightBuf
                    val step = codecSampleRate.toDouble() / sr.toDouble()
                    for (i in 0 until blockFrames) {
                        while (resamplePos >= 1.0 && fifoCount >= 2) {
                            lastSrcL = curSrcL
                            lastSrcR = curSrcR
                            curSrcL = decodedFifo[fifoRead]
                            fifoRead = (fifoRead + 1) % decodedFifo.size
                            curSrcR = decodedFifo[fifoRead]
                            fifoRead = (fifoRead + 1) % decodedFifo.size
                            fifoCount -= 2
                            resamplePos -= 1.0
                        }
                        if (fifoCount >= 2 || resamplePos < 1.0) {
                            val frac = resamplePos.toFloat().coerceIn(0f, 1f)
                            leftBuf[i] += lastSrcL + (curSrcL - lastSrcL) * frac
                            rightBuf[i] += lastSrcR + (curSrcR - lastSrcR) * frac
                        }
                        resamplePos += step
                    }

                    if (sawOutputEos && fifoCount < 2) {
                        closeDecoder()
                        isFilePlaying = false
                        onTrackCompleted?.invoke()
                        if (signalGenMode == SignalGeneratorMode.OFF) break
                    }
                }

                // Mix Built-In Console Signal Generator when active
                val gen = signalGenMode
                if (gen != SignalGeneratorMode.OFF) {
                    val amp = 0.22f // ~ -13 dBFS clean studio reference headroom
                    when (gen) {
                        SignalGeneratorMode.SINE_440 -> {
                            val inc = 2.0 * PI * 440.0 / sr
                            for (i in 0 until blockFrames) {
                                val s = (sin(oscPhase) * amp).toFloat()
                                leftBuf[i] += s; rightBuf[i] += s
                                oscPhase += inc
                                if (oscPhase > 2.0 * PI) oscPhase -= 2.0 * PI
                            }
                        }
                        SignalGeneratorMode.SINE_1K -> {
                            val inc = 2.0 * PI * 1000.0 / sr
                            for (i in 0 until blockFrames) {
                                val s = (sin(oscPhase) * amp).toFloat()
                                leftBuf[i] += s; rightBuf[i] += s
                                oscPhase += inc
                                if (oscPhase > 2.0 * PI) oscPhase -= 2.0 * PI
                            }
                        }
                        SignalGeneratorMode.PINK_NOISE -> {
                            for (i in 0 until blockFrames) {
                                val white = (Random.nextFloat() * 2f - 1f)
                                pinkB0 = 0.99765f * pinkB0 + white * 0.0990460f
                                pinkB1 = 0.96300f * pinkB1 + white * 0.2965164f
                                pinkB2 = 0.57000f * pinkB2 + white * 1.0526913f
                                val pink = (pinkB0 + pinkB1 + pinkB2 + white * 0.1848f) * 0.11f
                                leftBuf[i] += pink; rightBuf[i] += pink
                            }
                        }
                        SignalGeneratorMode.CHORD_PAD -> {
                            // Warm A-minor 9 stereo studio reference chord (110, 220, 261.63, 329.63, 493.88 Hz)
                            val incBase = 2.0 * PI * 110.0 / sr
                            for (i in 0 until blockFrames) {
                                val p1 = sin(oscPhase)
                                val p2 = sin(oscPhase * 2.0) * 0.6
                                val p3 = sin(oscPhase * 2.3784) * 0.45
                                val p4 = sin(oscPhase * 2.9966) * 0.40
                                val p5 = sin(oscPhase * 4.4898) * 0.25
                                val sL = ((p1 + p2 + p3 * 0.8 + p4 * 1.1 + p5 * 0.7) * amp * 0.35).toFloat()
                                val sR = ((p1 + p2 + p3 * 1.1 + p4 * 0.8 + p5 * 1.0) * amp * 0.35).toFloat()
                                leftBuf[i] += sL; rightBuf[i] += sR
                                oscPhase += incBase
                                if (oscPhase > 200.0 * PI) oscPhase -= 200.0 * PI
                            }
                        }
                        SignalGeneratorMode.OFF -> Unit
                    }
                }

                // Process all 10 DSP Console Stages!
                dspProcessor.processBlock(leftBuf, rightBuf, blockFrames)

                // Interleave to AudioTrack Float32 stereo output
                var outIdx = 0
                for (i in 0 until blockFrames) {
                    interleavedOut[outIdx++] = leftBuf[i]
                    interleavedOut[outIdx++] = rightBuf[i]
                }

                val processNanos = System.nanoTime() - frameStartNs
                val budgetNanos = (blockFrames.toDouble() / sr.toDouble() * 1_000_000_000.0).coerceAtLeast(1.0)
                val cpuPct = ((processNanos / budgetNanos) * 100.0).toFloat().coerceIn(0.1f, 99.9f)

                val nowNs = System.nanoTime()
                if (nowNs - lastAnalyzerEmitNs >= 33_000_000L) { // ~30 Hz UI meter/FFT refresh
                    lastAnalyzerEmitNs = nowNs
                    val snap = fftAnalyzer.analyzeBlock(leftBuf, rightBuf, blockFrames, sr, analyzerConfig)
                    _analyzerSnapshot.value = snap
                    val latencyMs = (blockFrames * 2f / sr.toFloat()) * 1000f
                    _engineStatus.update {
                        it.copy(
                            connectionState = EngineConnectionState.CONNECTED,
                            cpuLoadPercent = cpuPct,
                            latencyMs = latencyMs,
                            sampleRateHz = sr,
                            bufferSizeFrames = blockFrames,
                            statusMessage = "DSP Engine Active • ${sr / 1000.0} kHz • $blockFrames frames"
                        )
                    }
                }

                audioTrack.write(interleavedOut, 0, blockFrames * 2, AudioTrack.WRITE_BLOCKING)
            }
        } finally {
            closeDecoder()
            currentAudioTrack = null
            runCatching { audioTrack.pause() }
            runCatching { audioTrack.flush() }
            runCatching { audioTrack.stop() }
            runCatching { audioTrack.release() }
        }
    }

    private fun emitIdleAnalyzer() {
        val floor = analyzerConfig.dbRangeFloor
        fftAnalyzer.resetMeters(floor)
        _analyzerSnapshot.value = AnalyzerSnapshot(
            hasAudioSignal = false,
            statusText = "WAITING FOR AUDIO INPUT",
            rtaBandsDb = List(31) { floor },
            clippedLeft = _analyzerSnapshot.value.clippedLeft,
            clippedRight = _analyzerSnapshot.value.clippedRight
        )
        if (isEngineArmed) {
            val sr = dspConfig.sampleRateHz
            val frames = dspConfig.bufferSizeFrames
            _engineStatus.update {
                it.copy(
                    connectionState = EngineConnectionState.CONNECTED,
                    cpuLoadPercent = 0f,
                    latencyMs = (frames * 2f / sr.coerceAtLeast(1)) * 1000f,
                    statusMessage = "DSP Engine Connected & Armed (Idle)"
                )
            }
        }
    }
}
