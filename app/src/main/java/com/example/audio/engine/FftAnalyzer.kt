package com.example.audio.engine

import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.AnalyzerSnapshot
import com.example.audio.models.GraphicEqParameters
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time Radix-2 Cooley-Tukey FFT, 31-band ISO 1/3-octave RTA,
 * Peak/RMS dBFS, Stereo Correlation, and Phase Goniometer analyzer.
 *
 * Uses pre-allocated primitive buffers and supports lock-free audio frame handoff
 * so the real-time AudioTrack thread never executes FFT math or allocates heap objects.
 */
class FftAnalyzer {
    private val ringCapacity = 8192
    private val ringMono = FloatArray(ringCapacity)
    private var ringWritePos = 0

    // Pre-allocated off-thread handoff buffers (audio thread writes only when analyzer isn't consuming)
    private val maxHandoffFrames = 4096
    private val handoffLeft = FloatArray(maxHandoffFrames)
    private val handoffRight = FloatArray(maxHandoffFrames)
    @Volatile private var handoffFrames = 0
    @Volatile private var handoffSampleRateHz = 48000
    private val handoffReady = AtomicBoolean(false)
    private val handoffBusy = AtomicBoolean(false)

    private val peakHoldRta = FloatArray(31) { -90f }
    @Volatile private var clippedL = false
    @Volatile private var clippedR = false

    // Pre-allocated FFT & spectrum computation buffers (reused across frames)
    private var cachedWindowSize = 0
    private var hannWindow = FloatArray(0)
    private var fftReal = FloatArray(0)
    private var fftImag = FloatArray(0)
    private var magDb = FloatArray(0)

    private val spectrumPointCount = 96
    private val spectrumFreqs = FloatArray(spectrumPointCount) { idx ->
        EqMath.normalizedXToFreq(idx.toFloat() / (spectrumPointCount - 1))
    }
    private val spectrumScratch = FloatArray(spectrumPointCount)
    private val rtaScratch = FloatArray(31)
    private val phaseSideScratch = FloatArray(64)
    private val phaseMidScratch = FloatArray(64)

    private val isoFrequencies = GraphicEqParameters.ISO_31_FREQUENCIES_HZ.toFloatArray()

    fun resetClips() {
        clippedL = false
        clippedR = false
    }

    fun resetMeters(floorDb: Float) {
        for (i in peakHoldRta.indices) {
            peakHoldRta[i] = floorDb
        }
        handoffReady.set(false)
        handoffFrames = 0
    }

    /**
     * Called directly on the real-time Audio Thread:
     * Performs a zero-allocation copy into the pre-allocated handoff buffer and tracks clip latches
     * without blocking or running FFT on the audio thread.
     */
    fun offerAudioFrames(left: FloatArray, right: FloatArray, frames: Int, sampleRateHz: Int) {
        if (frames <= 0) return
        val copyCount = frames.coerceAtMost(maxHandoffFrames)
        if (!handoffBusy.compareAndSet(false, true)) {
            return // Analyzer thread is reading; drop this UI visualization frame rather than blocking audio
        }
        try {
            System.arraycopy(left, 0, handoffLeft, 0, copyCount)
            System.arraycopy(right, 0, handoffRight, 0, copyCount)
            handoffFrames = copyCount
            handoffSampleRateHz = sampleRateHz
            handoffReady.set(true)
        } finally {
            handoffBusy.set(false)
        }
    }

    /**
     * Called on the background Analyzer Thread (~30 Hz):
     * Consumes the pending handoff buffer (if available) and computes the full FFT & RTA snapshot.
     */
    fun analyzePendingIfReady(config: AnalyzerConfig): AnalyzerSnapshot? {
        if (!handoffReady.get()) return null
        if (!handoffBusy.compareAndSet(false, true)) return null
        val frames: Int
        val sr: Int
        try {
            if (!handoffReady.getAndSet(false)) return null
            frames = handoffFrames
            sr = handoffSampleRateHz
            if (frames <= 0) return null
            return analyzeBlock(handoffLeft, handoffRight, frames, sr, config)
        } finally {
            handoffBusy.set(false)
        }
    }

    fun analyzeBlock(
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        sampleRateHz: Int,
        config: AnalyzerConfig
    ): AnalyzerSnapshot {
        if (frames <= 0) {
            val idleRta = ArrayList<Float>(31).apply {
                for (i in 0 until 31) add(config.dbRangeFloor)
            }
            return AnalyzerSnapshot(
                hasAudioSignal = false,
                statusText = "WAITING FOR AUDIO INPUT",
                rtaBandsDb = idleRta,
                clippedLeft = clippedL,
                clippedRight = clippedR
            )
        }

        var peakL = 0f
        var peakR = 0f
        var sumSqL = 0.0
        var sumSqR = 0.0
        var sumLR = 0.0

        var phaseCount = 0
        val phaseStep = max(1, frames / 64)

        for (i in 0 until frames) {
            val l = left[i]
            val r = right[i]
            val absL = abs(l)
            val absR = abs(r)
            if (absL > peakL) peakL = absL
            if (absR > peakR) peakR = absR
            if (absL >= 0.999f) clippedL = true
            if (absR >= 0.999f) clippedR = true

            sumSqL += l * l
            sumSqR += r * r
            sumLR += l * r

            if (i % phaseStep == 0 && phaseCount < 64) {
                val mid = ((l + r) * 0.7071f).coerceIn(-1f, 1f)
                val side = ((l - r) * 0.7071f).coerceIn(-1f, 1f)
                phaseSideScratch[phaseCount] = side
                phaseMidScratch[phaseCount] = mid
                phaseCount++
            }

            ringMono[ringWritePos] = 0.5f * (l + r)
            ringWritePos = (ringWritePos + 1) % ringCapacity
        }

        val rmsL = sqrt(sumSqL / frames).toFloat()
        val rmsR = sqrt(sumSqR / frames).toFloat()
        val floor = config.dbRangeFloor

        val peakLeftDb = linearToDb(peakL, floor)
        val peakRightDb = linearToDb(peakR, floor)
        val rmsLeftDb = linearToDb(rmsL, floor)
        val rmsRightDb = linearToDb(rmsR, floor)

        val denom = sqrt(sumSqL * sumSqR)
        val correlation = if (denom > 1e-9) (sumLR / denom).toFloat().coerceIn(-1f, 1f) else 1f

        val fftSize = config.fftSize.coerceIn(1024, 8192)
        ensureFftBuffers(fftSize)

        val startPos = (ringWritePos - fftSize + ringCapacity) % ringCapacity
        for (i in 0 until fftSize) {
            val idx = (startPos + i) % ringCapacity
            fftReal[i] = ringMono[idx] * hannWindow[i]
            fftImag[i] = 0f
        }

        fftRadix2(fftReal, fftImag, fftSize)

        val halfBins = fftSize / 2
        val normFactor = 2.0f / (fftSize * 0.5f)
        for (k in 0 until halfBins) {
            val re = fftReal[k]
            val im = fftImag[k]
            val mag = sqrt(re * re + im * im) * normFactor
            magDb[k] = linearToDb(mag, floor)
        }

        val binScale = fftSize / sampleRateHz.toFloat()
        val maxBinFloat = (halfBins - 1).toFloat()
        for (idx in 0 until spectrumPointCount) {
            val binFloat = (spectrumFreqs[idx] * binScale).coerceIn(1f, maxBinFloat)
            val b0 = binFloat.toInt()
            val b1 = (b0 + 1).coerceAtMost(halfBins - 1)
            val frac = binFloat - b0
            spectrumScratch[idx] = magDb[b0] * (1f - frac) + magDb[b1] * frac
        }

        val blockSec = frames.toFloat() / sampleRateHz.coerceAtLeast(1)
        val decayStep = config.decayDbPerSec * blockSec
        val octaveFactor = 1.122462f // 2^(1/6)
        for (bandIdx in 0 until 31) {
            val centerHz = isoFrequencies[bandIdx]
            val fLow = centerHz / octaveFactor
            val fHigh = centerHz * octaveFactor
            val binLow = max(1, (fLow * fftSize / sampleRateHz).toInt())
            val binHigh = max(binLow, (fHigh * fftSize / sampleRateHz).toInt().coerceAtMost(halfBins - 1))

            var bandMaxDb = floor
            for (b in binLow..binHigh) {
                if (magDb[b] > bandMaxDb) bandMaxDb = magDb[b]
            }
            if (config.peakHoldEnabled) {
                val decayed = (peakHoldRta[bandIdx] - decayStep).coerceAtLeast(floor)
                val nextVal = max(bandMaxDb, decayed)
                peakHoldRta[bandIdx] = nextVal
                rtaScratch[bandIdx] = nextVal
            } else {
                peakHoldRta[bandIdx] = bandMaxDb
                rtaScratch[bandIdx] = bandMaxDb
            }
        }

        // Snapshot immutable lists once per ~30 Hz UI emission
        val spectrumOut = ArrayList<Float>(spectrumPointCount).apply {
            for (i in 0 until spectrumPointCount) add(spectrumScratch[i])
        }
        val rtaOut = ArrayList<Float>(31).apply {
            for (i in 0 until 31) add(rtaScratch[i])
        }
        val phaseOut = ArrayList<Pair<Float, Float>>(phaseCount).apply {
            for (i in 0 until phaseCount) add(phaseSideScratch[i] to phaseMidScratch[i])
        }

        return AnalyzerSnapshot(
            hasAudioSignal = true,
            statusText = "LIVE SIGNAL ANALYSIS (${sampleRateHz / 1000.0} kHz • FFT $fftSize)",
            spectrumDb = spectrumOut,
            rtaBandsDb = rtaOut,
            peakLeftDb = peakLeftDb,
            peakRightDb = peakRightDb,
            rmsLeftDb = rmsLeftDb,
            rmsRightDb = rmsRightDb,
            stereoCorrelation = correlation,
            phasePoints = phaseOut,
            clippedLeft = clippedL,
            clippedRight = clippedR
        )
    }

    private fun ensureFftBuffers(fftSize: Int) {
        if (cachedWindowSize != fftSize) {
            cachedWindowSize = fftSize
            hannWindow = FloatArray(fftSize) { n ->
                (0.5 * (1.0 - cos(2.0 * PI * n / (fftSize - 1)))).toFloat()
            }
            fftReal = FloatArray(fftSize)
            fftImag = FloatArray(fftSize)
            magDb = FloatArray(fftSize / 2)
        }
    }

    private fun fftRadix2(real: FloatArray, imag: FloatArray, n: Int) {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val half = len shr 1
            val angle = -2.0 * PI / len
            val wLenR = cos(angle).toFloat()
            val wLenI = sin(angle).toFloat()
            var i = 0
            while (i < n) {
                var wR = 1f
                var wI = 0f
                for (k in 0 until half) {
                    val idx1 = i + k
                    val idx2 = idx1 + half
                    val uR = real[idx1]
                    val uI = imag[idx1]
                    val vR = real[idx2] * wR - imag[idx2] * wI
                    val vI = real[idx2] * wI + imag[idx2] * wR
                    real[idx1] = uR + vR
                    imag[idx1] = uI + vI
                    real[idx2] = uR - vR
                    imag[idx2] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun linearToDb(amp: Float, floor: Float): Float {
        if (amp <= 1e-7f) return floor
        val db = (20.0 * log10(amp.toDouble())).toFloat()
        return db.coerceIn(floor, 0f)
    }
}
