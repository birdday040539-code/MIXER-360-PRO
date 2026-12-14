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
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Abstraction over [android.media.AudioTrack] so audio output error handling
 * (including ERROR_DEAD_OBJECT, partial writes, and guaranteed release) can be
 * verified deterministically in JVM / Robolectric tests as well as on real hardware.
 */
interface AudioOutputSink {
    val actualBufferSizeFrames: Int
    val actualSampleRateHz: Int get() = 48000
    val outputEncodingLabel: String get() = "Float32"
    fun setPreferredDevice(device: AudioDeviceInfo?)
    fun play()
    fun writeFloat(buffer: FloatArray, offset: Int, count: Int): Int
    fun stopAndRelease()
}

fun interface AudioOutputSinkFactory {
    fun create(sampleRateHz: Int, minBlockFrames: Int, preferredDevice: AudioDeviceInfo?): AudioOutputSink
}

internal fun convertFloatToPcm16(
    src: FloatArray,
    srcOffset: Int,
    dst: ShortArray,
    count: Int
) {
    for (i in 0 until count) {
        val sample = src[srcOffset + i].coerceIn(-1f, 1f)
        val scaled = (sample * 32767f).toInt().coerceIn(-32768, 32767)
        dst[i] = scaled.toShort()
    }
}

private class AndroidAudioTrackSink(
    requestedSampleRateHz: Int,
    minBlockFrames: Int,
    preferredDevice: AudioDeviceInfo?
) : AudioOutputSink {
    private val track: AudioTrack
    private val usePcm16: Boolean
    private var pcm16Scratch = ShortArray(minBlockFrames * 2)
    override val actualBufferSizeFrames: Int
    override val actualSampleRateHz: Int
    override val outputEncodingLabel: String

    init {
        val candidates = buildList {
            add(requestedSampleRateHz to AudioFormat.ENCODING_PCM_FLOAT)
            add(requestedSampleRateHz to AudioFormat.ENCODING_PCM_16BIT)
            if (requestedSampleRateHz != 48000) add(48000 to AudioFormat.ENCODING_PCM_16BIT)
            if (requestedSampleRateHz != 44100) add(44100 to AudioFormat.ENCODING_PCM_16BIT)
        }

        var selectedTrack: AudioTrack? = null
        var selectedSr = requestedSampleRateHz
        var selectedPcm16 = false
        var lastFailure: Throwable? = null

        for ((sr, encoding) in candidates) {
            val isPcm16 = encoding == AudioFormat.ENCODING_PCM_16BIT
            val bytesPerFrame = if (isPcm16) 4 else 8
            val minBuf = AudioTrack.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_OUT_STEREO,
                encoding
            )
            if (minBuf <= 0) {
                lastFailure = IllegalStateException("Unsupported AudioTrack format ($sr Hz, enc=$encoding, minBuf=$minBuf)")
                continue
            }
            val desiredBuf = minBlockFrames * 4 * bytesPerFrame
            val rawBuf = maxOf(minBuf, desiredBuf)
            val alignedBuf = ((rawBuf + bytesPerFrame - 1) / bytesPerFrame) * bytesPerFrame

            val attempt = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(encoding)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(alignedBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }

            val built = attempt.getOrNull()
            if (built != null && built.state == AudioTrack.STATE_INITIALIZED) {
                selectedTrack = built
                selectedSr = sr
                selectedPcm16 = isPcm16
                break
            } else {
                runCatching { built?.release() }
                lastFailure = attempt.exceptionOrNull()
                    ?: IllegalStateException("AudioTrack not initialized ($sr Hz, enc=$encoding)")
            }
        }

        val finalTrack = selectedTrack
            ?: throw (lastFailure ?: IllegalStateException("Unable to open AudioTrack on device"))

        if (preferredDevice != null) {
            runCatching { finalTrack.preferredDevice = preferredDevice }
        }
        track = finalTrack
        usePcm16 = selectedPcm16
        actualSampleRateHz = selectedSr
        outputEncodingLabel = if (selectedPcm16) "PCM-16" else "Float32"
        actualBufferSizeFrames = track.bufferSizeInFrames.coerceAtLeast(minBlockFrames)
    }

    override fun setPreferredDevice(device: AudioDeviceInfo?) {
        runCatching { track.preferredDevice = device }
    }

    override fun play() {
        track.play()
    }

    override fun writeFloat(buffer: FloatArray, offset: Int, count: Int): Int {
        return if (!usePcm16) {
            track.write(buffer, offset, count, AudioTrack.WRITE_BLOCKING)
        } else {
            if (pcm16Scratch.size < count) {
                pcm16Scratch = ShortArray(count)
            }
            convertFloatToPcm16(buffer, offset, pcm16Scratch, count)
            track.write(pcm16Scratch, 0, count, AudioTrack.WRITE_BLOCKING)
        }
    }

    override fun stopAndRelease() {
        runCatching { track.pause() }
        runCatching { track.flush() }
        runCatching { track.stop() }
        runCatching { track.release() }
    }
}

/**
 * Real-time Kotlin Float32 Audio DSP Engine backed by MediaExtractor + MediaCodec + AudioTrack.
 * Processes all 10 console pipeline stages (Input Gain -> Parametric EQ -> 31-Band GEQ ->
 * 8-Slot FX Rack -> Main Mixer -> Master Comp/Limiter -> AudioTrack Output) and offloads
 * FFT/RTA/Peak/RMS/Stereo/Phase computation to a background analyzer thread.
 */
class AndroidAudioDspEngine(
    private val context: Context,
    private val deviceLookup: (Int?) -> AudioDeviceInfo?,
    private val sinkFactory: AudioOutputSinkFactory = AudioOutputSinkFactory { sr, frames, dev ->
        AndroidAudioTrackSink(sr, frames, dev)
    }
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
    @Volatile private var pausedPositionMs: Long = 0L
    @Volatile private var currentPositionMs: Long = 0L
    @Volatile private var currentDurationMs: Long = 0L

    @Volatile private var latestEstCpuPercent: Float = 0f
    @Volatile private var latestEstLatencyMs: Float = 0f

    private var activeTrack: MixerAudioTrack? = null
    private var onTrackDurationResolved: ((Long) -> Unit)? = null
    private var onTrackCompleted: (() -> Unit)? = null
    private var onPlaybackError: ((String) -> Unit)? = null

    private var workerThread: Thread? = null
    private var analyzerThread: Thread? = null
    @Volatile private var threadRunning = false
    private val workerGeneration = AtomicLong(0L)
    private val activeWorkerCount = AtomicInteger(0)

    @Volatile private var currentSink: AudioOutputSink? = null
    private val stateLock = Any()

    override suspend fun initializeEngine(config: DspConfiguration) {
        synchronized(stateLock) {
            dspConfig = config
            dspProcessor.updateDspConfig(config)
            isEngineArmed = true
            val estLatencyMs = estimateBufferLatencyMs(config.bufferSizeFrames, config.sampleRateHz)
            latestEstLatencyMs = estLatencyMs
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
    }

    override suspend fun shutdownEngine() {
        synchronized(stateLock) {
            stopPlaybackAndThreadLocked()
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
            emitIdleAnalyzerLocked()
        }
    }

    override suspend fun applyDspConfiguration(config: DspConfiguration) {
        synchronized(stateLock) {
            val sampleRateChanged = dspConfig.sampleRateHz != config.sampleRateHz ||
                dspConfig.bufferSizeFrames != config.bufferSizeFrames
            dspConfig = config
            dspProcessor.updateDspConfig(config)
            if (isEngineArmed) {
                val estLatencyMs = estimateBufferLatencyMs(config.bufferSizeFrames, config.sampleRateHz)
                latestEstLatencyMs = estLatencyMs
                _engineStatus.update {
                    it.copy(
                        sampleRateHz = config.sampleRateHz,
                        bufferSizeFrames = config.bufferSizeFrames,
                        latencyMs = estLatencyMs
                    )
                }
            }
            if (sampleRateChanged && isAudioActive()) {
                restartWorkerIfActiveLocked()
            }
        }
    }

    override suspend fun applyParametricEq(params: ParametricEqParameters) {
        dspProcessor.updateParametricEq(params)
    }

    override suspend fun applyGraphicEq(params: GraphicEqParameters) {
        dspProcessor.updateGraphicEq(params)
    }

    override suspend fun applyFxSlot(slot: FxSlotParameters) {
        synchronized(stateLock) {
            val updated = fxSlotsState.toMutableList()
            if (slot.slotIndex in updated.indices) {
                updated[slot.slotIndex] = slot
                fxSlotsState = updated
                dspProcessor.updateFxSlots(updated)
            }
        }
    }

    fun applyAllFxSlots(slots: List<FxSlotParameters>) {
        synchronized(stateLock) {
            fxSlotsState = ArrayList(slots)
            dspProcessor.updateFxSlots(fxSlotsState)
        }
    }

    override suspend fun applyMasterMixer(params: MasterMixerParameters) {
        dspProcessor.updateMasterMixer(params)
    }

    override suspend fun applyAudioRouting(routing: AudioRouting) {
        selectedDeviceId = routing.selectedOutputDeviceId
        dspProcessor.updateOutputBus(routing.outputBus)
        currentSink?.setPreferredDevice(deviceLookup(selectedDeviceId))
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
        synchronized(stateLock) {
            signalGenMode = mode
            if (mode != SignalGeneratorMode.OFF) {
                isEngineArmed = true
                ensureWorkerRunningLocked()
            } else if (!isFilePlaying) {
                stopWorkerThreadLocked()
                emitIdleAnalyzerLocked()
            }
        }
    }

    fun prepareAndPlayTrack(
        track: MixerAudioTrack,
        onDurationResolved: (Long) -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        synchronized(stateLock) {
            stopWorkerThreadLocked()
            activeTrack = track
            onTrackDurationResolved = onDurationResolved
            onTrackCompleted = onCompleted
            onPlaybackError = onError
            pausedPositionMs = 0L
            currentPositionMs = 0L
            currentDurationMs = track.durationMs
            pendingSeekMs = -1L
            isFilePlaying = true
            isEngineArmed = true
            dspProcessor.resetAllStates()
            startWorkerThreadLocked()
        }
    }

    fun pauseFilePlayback() {
        synchronized(stateLock) {
            if (isFilePlaying) {
                pausedPositionMs = currentPositionMs
            }
            isFilePlaying = false
            if (signalGenMode == SignalGeneratorMode.OFF) {
                stopWorkerThreadLocked()
                emitIdleAnalyzerLocked()
            }
        }
    }

    fun resumeFilePlayback(): Boolean {
        synchronized(stateLock) {
            if (activeTrack == null) return false
            // If worker thread stopped while paused, restore extractor position via pendingSeekMs
            if (!threadRunning && pendingSeekMs < 0L && pausedPositionMs > 0L) {
                pendingSeekMs = pausedPositionMs
            }
            isFilePlaying = true
            isEngineArmed = true
            ensureWorkerRunningLocked()
            return true
        }
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        synchronized(stateLock) {
            currentPositionMs = safePos
            pausedPositionMs = safePos
            pendingSeekMs = safePos
        }
    }

    fun stopFilePlayback() {
        synchronized(stateLock) {
            isFilePlaying = false
            activeTrack = null
            pausedPositionMs = 0L
            currentPositionMs = 0L
            pendingSeekMs = -1L
            if (signalGenMode == SignalGeneratorMode.OFF) {
                stopWorkerThreadLocked()
                emitIdleAnalyzerLocked()
            }
        }
    }

    fun getCurrentPositionMs(): Long = currentPositionMs
    fun hasActiveTrack(uriString: String): Boolean = activeTrack?.uriString == uriString

    internal fun getPausedPositionMsForTest(): Long = pausedPositionMs
    internal fun getPendingSeekMsForTest(): Long = pendingSeekMs
    internal fun getActiveWorkerCountForTest(): Int = activeWorkerCount.get()

    fun release() {
        synchronized(stateLock) {
            stopPlaybackAndThreadLocked()
        }
    }

    private fun isAudioActive(): Boolean = isFilePlaying || signalGenMode != SignalGeneratorMode.OFF

    private fun stopPlaybackAndThreadLocked() {
        isFilePlaying = false
        activeTrack = null
        pausedPositionMs = 0L
        currentPositionMs = 0L
        pendingSeekMs = -1L
        stopWorkerThreadLocked()
    }

    private fun restartWorkerIfActiveLocked() {
        if (isAudioActive()) {
            val resumePos = currentPositionMs
            stopWorkerThreadLocked()
            if (isFilePlaying && resumePos > 0L) {
                pausedPositionMs = resumePos
                pendingSeekMs = resumePos
            }
            startWorkerThreadLocked()
        }
    }

    private fun ensureWorkerRunningLocked() {
        val alive = workerThread?.isAlive == true
        if (!threadRunning || !alive) {
            startWorkerThreadLocked()
        }
    }

    private fun startWorkerThreadLocked() {
        // Guarantee old worker is completely stopped before starting a new thread
        stopWorkerThreadLocked()
        val generation = workerGeneration.incrementAndGet()
        threadRunning = true

        val analyzer = Thread({ runAnalyzerLoop(generation) }, "Mixer360-Analyzer-Thread").apply {
            isDaemon = true
        }
        analyzerThread = analyzer
        analyzer.start()

        val worker = Thread({ runAudioLoop(generation) }, "Mixer360-DSP-Thread")
        workerThread = worker
        worker.start()
    }

    private fun stopWorkerThreadLocked() {
        threadRunning = false
        workerGeneration.incrementAndGet()

        // Unblock any blocking AudioTrack.write before joining
        val sinkToUnblock = currentSink
        sinkToUnblock?.stopAndRelease()
        currentSink = null

        val oldWorker = workerThread
        workerThread = null
        if (oldWorker != null && oldWorker !== Thread.currentThread()) {
            oldWorker.interrupt()
            try {
                oldWorker.join(1500L)
                if (oldWorker.isAlive) {
                    oldWorker.interrupt()
                    oldWorker.join(1000L)
                }
            } catch (_: InterruptedException) {
            }
        }

        val oldAnalyzer = analyzerThread
        analyzerThread = null
        if (oldAnalyzer != null && oldAnalyzer !== Thread.currentThread()) {
            oldAnalyzer.interrupt()
            try {
                oldAnalyzer.join(500L)
            } catch (_: InterruptedException) {
            }
        }
    }

    private fun runAnalyzerLoop(generation: Long) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
        while (threadRunning && workerGeneration.get() == generation) {
            try {
                val snap = fftAnalyzer.analyzePendingIfReady(analyzerConfig)
                if (snap != null && threadRunning && workerGeneration.get() == generation) {
                    _analyzerSnapshot.value = snap
                    val sr = dspConfig.sampleRateHz
                    val frames = dspConfig.bufferSizeFrames
                    _engineStatus.update { status ->
                        if (status.connectionState == EngineConnectionState.ERROR) {
                            status
                        } else {
                            status.copy(
                                connectionState = EngineConnectionState.CONNECTED,
                                cpuLoadPercent = latestEstCpuPercent,
                                latencyMs = latestEstLatencyMs,
                                sampleRateHz = sr,
                                bufferSizeFrames = frames,
                                statusMessage = "DSP Engine Active • ${sr / 1000.0} kHz • $frames frames"
                            )
                        }
                    }
                }
                Thread.sleep(33L)
            } catch (_: InterruptedException) {
                break
            } catch (_: Throwable) {
                // Keep analyzer resilient without crashing audio
            }
        }
    }

    private fun runAudioLoop(generation: Long) {
        activeWorkerCount.incrementAndGet()
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }

        var sr = dspConfig.sampleRateHz.coerceIn(44100, 96000)
        val blockFrames = dspConfig.bufferSizeFrames.coerceIn(128, 2048)

        var sink: AudioOutputSink? = null
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var codecSampleRate = sr
        var rawCodecChannels = 2
        var codecIsFloat = false
        var sawInputEos = false
        var sawOutputEos = false
        val codecInfo = MediaCodec.BufferInfo()
        val decodedFifo = FloatArray(131072) // Interleaved stereo ring
        var fifoRead = 0
        var fifoWrite = 0
        var fifoCount = 0
        var resamplePos = 0.0
        var lastSrcL = 0f
        var lastSrcR = 0f
        var curSrcL = 0f
        var curSrcR = 0f

        fun closeDecoder() {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
            codec = null
            extractor = null
        }

        fun resetDecoderBuffers(targetRate: Int, channels: Int, isFloat: Boolean) {
            codecSampleRate = targetRate.coerceIn(8000, 192000)
            rawCodecChannels = channels.coerceAtLeast(1)
            codecIsFloat = isFloat
            fifoRead = 0
            fifoWrite = 0
            fifoCount = 0
            resamplePos = 0.0
            lastSrcL = 0f
            lastSrcR = 0f
            curSrcL = 0f
            curSrcR = 0f
        }

        fun openDecoder(track: MixerAudioTrack): Boolean {
            closeDecoder()
            var localEx: MediaExtractor? = null
            var localMc: MediaCodec? = null
            return try {
                val ex = MediaExtractor()
                localEx = ex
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
                val initialSr = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                } else sr
                val initialCh = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else 2
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    val durMs = (format.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
                    currentDurationMs = durMs
                    onTrackDurationResolved?.invoke(durMs)
                }
                val mc = MediaCodec.createDecoderByType(mime)
                localMc = mc
                mc.configure(format, null, null, 0)
                mc.start()

                val outFmt = runCatching { mc.outputFormat }.getOrNull()
                val outSr = if (outFmt?.containsKey(MediaFormat.KEY_SAMPLE_RATE) == true) {
                    outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                } else initialSr
                val outCh = if (outFmt?.containsKey(MediaFormat.KEY_CHANNEL_COUNT) == true) {
                    outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else initialCh
                val outIsFloat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    outFmt?.containsKey(MediaFormat.KEY_PCM_ENCODING) == true &&
                    outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT

                resetDecoderBuffers(outSr, outCh, outIsFloat)
                extractor = ex
                codec = mc
                sawInputEos = false
                sawOutputEos = false
                val seekMs = pendingSeekMs
                if (seekMs >= 0L) {
                    ex.seekTo(seekMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    currentPositionMs = seekMs
                    pendingSeekMs = -1L
                }
                true
            } catch (e: Exception) {
                runCatching { localMc?.stop() }
                runCatching { localMc?.release() }
                runCatching { localEx?.release() }
                onPlaybackError?.invoke(e.message ?: "Failed to decode audio file")
                false
            }
        }

        try {
            val preferredDev = deviceLookup(selectedDeviceId)
            sink = sinkFactory.create(sr, blockFrames, preferredDev)
            if (workerGeneration.get() != generation || !threadRunning) {
                sink.stopAndRelease()
                return
            }
            sr = sink.actualSampleRateHz.coerceIn(44100, 96000)
            dspProcessor.setSampleRate(sr)
            currentSink = sink
            latestEstLatencyMs = ((sink.actualBufferSizeFrames + blockFrames).toFloat() / sr.toFloat()) * 1000f
            sink.play()

            // Clear any prior ERROR state once hardware sink opens & plays cleanly
            _engineStatus.update {
                it.copy(
                    connectionState = EngineConnectionState.CONNECTED,
                    sampleRateHz = sr,
                    bufferSizeFrames = blockFrames,
                    latencyMs = latestEstLatencyMs,
                    statusMessage = "DSP Engine Active • ${sr / 1000.0} kHz (${sink.outputEncodingLabel})"
                )
            }

            val trackToDecode = if (isFilePlaying) activeTrack else null
            if (trackToDecode != null) {
                if (!openDecoder(trackToDecode)) {
                    isFilePlaying = false
                    if (signalGenMode == SignalGeneratorMode.OFF) {
                        return
                    }
                }
            }

            val leftBuf = FloatArray(blockFrames)
            val rightBuf = FloatArray(blockFrames)
            val interleavedOut = FloatArray(blockFrames * 2)

            var oscPhase = 0.0
            var pinkB0 = 0f; var pinkB1 = 0f; var pinkB2 = 0f
            var lastTelemetryTimeNs = 0L

            while (threadRunning && workerGeneration.get() == generation && isAudioActive()) {
                val frameStartNs = System.nanoTime()

                leftBuf.fill(0f)
                rightBuf.fill(0f)

                if (isFilePlaying && activeTrack != null) {
                    val activeT = activeTrack
                    if (codec == null && !sawOutputEos && activeT != null) {
                        if (!openDecoder(activeT)) {
                            isFilePlaying = false
                            if (signalGenMode == SignalGeneratorMode.OFF) break
                        }
                    }

                    val seekTarget = pendingSeekMs
                    if (seekTarget >= 0L && extractor != null && codec != null) {
                        pendingSeekMs = -1L
                        extractor?.seekTo(seekTarget * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        codec?.flush()
                        fifoRead = 0; fifoWrite = 0; fifoCount = 0
                        resamplePos = 0.0; lastSrcL = 0f; lastSrcR = 0f; curSrcL = 0f; curSrcR = 0f
                        sawInputEos = false; sawOutputEos = false
                        currentPositionMs = seekTarget
                        pausedPositionMs = seekTarget
                    }

                    val ratio = codecSampleRate.toDouble() / sr.toDouble()
                    val neededStereoFloats = ((blockFrames * ratio).toInt() + 16) * 2
                    val mc = codec
                    val ex = extractor

                    var pumpGuard = 0
                    while (mc != null && ex != null && fifoCount < neededStereoFloats && !sawOutputEos && pumpGuard < 64) {
                        pumpGuard++
                        val ioTimeoutUs = if (fifoCount == 0) 1500L else 0L
                        if (!sawInputEos) {
                            val inIdx = mc.dequeueInputBuffer(ioTimeoutUs)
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

                        val outIdx = mc.dequeueOutputBuffer(codecInfo, ioTimeoutUs)
                        when {
                            outIdx >= 0 -> {
                                val outBuf = mc.getOutputBuffer(outIdx)
                                if (outBuf != null && codecInfo.size > 0) {
                                    outBuf.position(codecInfo.offset)
                                    outBuf.limit(codecInfo.offset + codecInfo.size)
                                    currentPositionMs = (codecInfo.presentationTimeUs / 1000L).coerceAtLeast(0L)
                                    val chCount = rawCodecChannels.coerceAtLeast(1)

                                    if (codecIsFloat) {
                                        val fb = outBuf.order(ByteOrder.nativeOrder()).asFloatBuffer()
                                        val count = fb.remaining()
                                        var idx = 0
                                        while (idx + chCount <= count && fifoCount < decodedFifo.size - 2) {
                                            val l = fb.get(idx)
                                            val r = if (chCount >= 2) fb.get(idx + 1) else l
                                            idx += chCount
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
                                        while (idx + chCount <= count && fifoCount < decodedFifo.size - 2) {
                                            val l = sb.get(idx) * inv32768
                                            val r = if (chCount >= 2) sb.get(idx + 1) * inv32768 else l
                                            idx += chCount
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
                                    codecSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                                }
                                if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    rawCodecChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && newFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                    codecIsFloat = newFmt.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                                }
                            }
                        }
                    }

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
                        pausedPositionMs = 0L
                        onTrackCompleted?.invoke()
                        if (signalGenMode == SignalGeneratorMode.OFF) break
                    }
                }

                // Mix Built-In Console Signal Generator when active
                val gen = signalGenMode
                if (gen != SignalGeneratorMode.OFF) {
                    val amp = 0.22f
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

                // Process all 10 DSP Console Stages (zero heap allocations)
                dspProcessor.processBlock(leftBuf, rightBuf, blockFrames)

                // Interleave to Float32 output buffer
                var outIdx = 0
                for (i in 0 until blockFrames) {
                    interleavedOut[outIdx++] = leftBuf[i]
                    interleavedOut[outIdx++] = rightBuf[i]
                }

                // Estimated DSP loop budget % (does not block AudioTrack)
                val nowNs = System.nanoTime()
                if (frameStartNs - lastTelemetryTimeNs >= 30_000_000L) {
                    lastTelemetryTimeNs = frameStartNs
                    val processNanos = nowNs - frameStartNs
                    val budgetNanos = (blockFrames.toDouble() / sr.toDouble() * 1_000_000_000.0).coerceAtLeast(1.0)
                    latestEstCpuPercent = ((processNanos / budgetNanos) * 100.0).toFloat().coerceIn(0.1f, 99.9f)
                }

                // Lock-free zero-allocation handoff to background Analyzer Thread
                fftAnalyzer.offerAudioFrames(leftBuf, rightBuf, blockFrames, sr)

                // Write full interleaved buffer to AudioTrack with complete error & partial-write handling
                var writeOffset = 0
                val totalFloats = blockFrames * 2
                var writeFailed = false
                while (writeOffset < totalFloats && threadRunning && workerGeneration.get() == generation && isAudioActive()) {
                    val written = sink.writeFloat(interleavedOut, writeOffset, totalFloats - writeOffset)
                    if (written < 0) {
                        val errMsg = when (written) {
                            AudioTrack.ERROR_DEAD_OBJECT ->
                                "Audio output error: ERROR_DEAD_OBJECT ($written) — Audio device disconnected"
                            AudioTrack.ERROR_INVALID_OPERATION ->
                                "Audio output error: ERROR_INVALID_OPERATION ($written)"
                            AudioTrack.ERROR_BAD_VALUE ->
                                "Audio output error: ERROR_BAD_VALUE ($written)"
                            else ->
                                "AudioTrack write failure ($written)"
                        }
                        handleAudioOutputError(errMsg)
                        writeFailed = true
                        break
                    } else if (written == 0) {
                        Thread.sleep(2L)
                    } else {
                        writeOffset += written
                    }
                }
                if (writeFailed) break
            }
        } catch (_: InterruptedException) {
            // Expected during clean stop
        } catch (t: Throwable) {
            // Only report unexpected failure if not caused by an explicit stop
            if (threadRunning && workerGeneration.get() == generation) {
                handleAudioOutputError(t.message ?: "AudioTrack initialization / playback failed")
            }
        } finally {
            closeDecoder()
            if (currentSink === sink) {
                currentSink = null
            }
            runCatching { sink?.stopAndRelease() }
            activeWorkerCount.decrementAndGet()
        }
    }

    private fun handleAudioOutputError(message: String) {
        threadRunning = false
        isFilePlaying = false
        signalGenMode = SignalGeneratorMode.OFF
        val floor = analyzerConfig.dbRangeFloor
        fftAnalyzer.resetMeters(floor)
        _analyzerSnapshot.value = AnalyzerSnapshot(
            hasAudioSignal = false,
            statusText = "AUDIO ENGINE ERROR",
            rtaBandsDb = List(31) { floor },
            clippedLeft = _analyzerSnapshot.value.clippedLeft,
            clippedRight = _analyzerSnapshot.value.clippedRight
        )
        _engineStatus.update {
            it.copy(
                connectionState = EngineConnectionState.ERROR,
                cpuLoadPercent = null,
                latencyMs = null,
                statusMessage = message
            )
        }
        onPlaybackError?.invoke(message)
    }

    private fun emitIdleAnalyzerLocked() {
        val floor = analyzerConfig.dbRangeFloor
        fftAnalyzer.resetMeters(floor)
        _analyzerSnapshot.value = AnalyzerSnapshot(
            hasAudioSignal = false,
            statusText = "WAITING FOR AUDIO INPUT",
            rtaBandsDb = List(31) { floor },
            clippedLeft = _analyzerSnapshot.value.clippedLeft,
            clippedRight = _analyzerSnapshot.value.clippedRight
        )
        if (isEngineArmed && _engineStatus.value.connectionState != EngineConnectionState.ERROR) {
            val sr = dspConfig.sampleRateHz
            val frames = dspConfig.bufferSizeFrames
            _engineStatus.update {
                it.copy(
                    connectionState = EngineConnectionState.CONNECTED,
                    cpuLoadPercent = 0f,
                    latencyMs = estimateBufferLatencyMs(frames, sr),
                    statusMessage = "DSP Engine Connected & Armed (Idle)"
                )
            }
        }
    }

    private fun estimateBufferLatencyMs(frames: Int, sampleRateHz: Int): Float {
        return (frames * 2f / sampleRateHz.coerceAtLeast(1)) * 1000f
    }
}
