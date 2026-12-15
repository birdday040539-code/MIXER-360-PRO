package com.example.audio.engine

import com.example.audio.models.BassEnhancerParams
import com.example.audio.models.DspConfiguration
import com.example.audio.models.FxRoutingMode
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.FxType
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterCompressorParams
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.OutputBus
import com.example.audio.models.ParametricEqParameters
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time Float32 Stereo DSP Pipeline implementing all 10 console stages:
 * Input Gain -> 4-Band Parametric EQ + HPF/LPF -> 31-Band Graphic EQ ->
 * 8-Slot Hybrid FX Rack -> Master Compressor -> Sub-Bass/Punch -> Peak Limiter -> Main Mixer.
 */
class RealTimeDspProcessor(private var sampleRateHz: Int = 48000) {

    private class StereoBiquad {
        var b0 = 1f; var b1 = 0f; var b2 = 0f; var a1 = 0f; var a2 = 0f
        private var z1L = 0f; private var z2L = 0f
        private var z1R = 0f; private var z2R = 0f

        fun resetState() {
            z1L = 0f; z2L = 0f; z1R = 0f; z2R = 0f
        }

        fun setPassthrough() {
            b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
        }

        fun setPeaking(freqHz: Float, gainDb: Float, q: Float, sr: Int) {
            val f0 = freqHz.toDouble().coerceIn(20.0, sr * 0.45)
            val safeQ = q.toDouble().coerceIn(0.2, 18.0)
            val a = 10.0.pow(gainDb.toDouble() / 40.0)
            val w0 = 2.0 * PI * f0 / sr
            val alpha = sin(w0) / (2.0 * safeQ)
            val cosW0 = cos(w0)
            val a0 = 1.0 + alpha / a
            b0 = ((1.0 + alpha * a) / a0).toFloat()
            b1 = ((-2.0 * cosW0) / a0).toFloat()
            b2 = ((1.0 - alpha * a) / a0).toFloat()
            a1 = ((-2.0 * cosW0) / a0).toFloat()
            a2 = ((1.0 - alpha / a) / a0).toFloat()
        }

        fun setHpf(freqHz: Float, sr: Int) {
            val f0 = freqHz.toDouble().coerceIn(20.0, sr * 0.45)
            val w0 = 2.0 * PI * f0 / sr
            val cosW0 = cos(w0)
            val alpha = sin(w0) / sqrt(2.0)
            val a0 = 1.0 + alpha
            b0 = (((1.0 + cosW0) / 2.0) / a0).toFloat()
            b1 = (-(1.0 + cosW0) / a0).toFloat()
            b2 = (((1.0 + cosW0) / 2.0) / a0).toFloat()
            a1 = ((-2.0 * cosW0) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun setLpf(freqHz: Float, sr: Int) {
            val f0 = freqHz.toDouble().coerceIn(40.0, sr * 0.45)
            val w0 = 2.0 * PI * f0 / sr
            val cosW0 = cos(w0)
            val alpha = sin(w0) / sqrt(2.0)
            val a0 = 1.0 + alpha
            b0 = (((1.0 - cosW0) / 2.0) / a0).toFloat()
            b1 = ((1.0 - cosW0) / a0).toFloat()
            b2 = (((1.0 - cosW0) / 2.0) / a0).toFloat()
            a1 = ((-2.0 * cosW0) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun processSampleL(x: Float): Float {
            val y = b0 * x + z1L
            z1L = b1 * x - a1 * y + z2L
            z2L = b2 * x - a2 * y
            return y
        }

        fun processSampleR(x: Float): Float {
            val y = b0 * x + z1R
            z1R = b1 * x - a1 * y + z2R
            z2R = b2 * x - a2 * y
            return y
        }
    }

    private class FxSlotRuntime(val maxDelaySamples: Int = 96000) {
        val delayBufL = FloatArray(maxDelaySamples)
        val delayBufR = FloatArray(maxDelaySamples)
        var writeIdx = 0
        var lfoPhase = 0f
        var envGain = 1f
        var envLow = 1f
        var envMid = 1f
        var envHigh = 1f
        var lpStateL = 0f
        var lpStateR = 0f
        val mbLow = StereoBiquad()
        val mbHigh = StereoBiquad()
        val exciterHp = StereoBiquad()
        var lastExciterToneHz = -1f
        var lastExciterSr = -1
        var lastMbLowX = -1f
        var lastMbHighX = -1f
        var lastMbSr = -1

        fun reset() {
            delayBufL.fill(0f)
            delayBufR.fill(0f)
            writeIdx = 0
            lfoPhase = 0f
            envGain = 1f
            envLow = 1f
            envMid = 1f
            envHigh = 1f
            lpStateL = 0f
            lpStateR = 0f
            mbLow.resetState()
            mbHigh.resetState()
            exciterHp.resetState()
            lastExciterToneHz = -1f
            lastExciterSr = -1
            lastMbLowX = -1f
            lastMbHighX = -1f
            lastMbSr = -1
        }
    }

    // Pre-allocated scratch buffers reused on every audio callback (zero GC churn in real-time loop)
    private var scratchSendSumL = FloatArray(2048)
    private var scratchSendSumR = FloatArray(2048)
    private var scratchFxL = FloatArray(2048)
    private var scratchFxR = FloatArray(2048)

    private fun ensureScratchCapacity(frames: Int) {
        if (scratchSendSumL.size < frames) {
            scratchSendSumL = FloatArray(frames)
            scratchSendSumR = FloatArray(frames)
            scratchFxL = FloatArray(frames)
            scratchFxR = FloatArray(frames)
        }
    }

    // Volatile parameter snapshots updated from ViewModel thread
    @Volatile private var dspConfig = DspConfiguration()
    @Volatile private var peqParams = ParametricEqParameters()
    @Volatile private var geqParams = GraphicEqParameters()
    @Volatile private var fxSlots: List<FxSlotParameters> = FxLibrary.createDefault8Slots()
    @Volatile private var masterParams = MasterMixerParameters()
    @Volatile private var outputBus = OutputBus.MAIN_LR

    @Volatile private var peqDirty = true
    @Volatile private var geqDirty = true

    private val peqHpf = StereoBiquad()
    private val peqLpf = StereoBiquad()
    private val peqBands = Array(4) { StereoBiquad() }
    private val geqBands = Array(31) { StereoBiquad() }
    private val geqActiveFlags = BooleanArray(31)
    private val subOutLpf = StereoBiquad()
    private var subOutLastSr = -1

    private val bassRumbleHpf = StereoBiquad()
    private val bassBoostBiquad = StereoBiquad()
    private val bassIsolatorLpf = StereoBiquad()
    private var bassLastCenterHz = -1f
    private var bassLastBoostDb = -1f
    private var bassLastSr = -1
    private var bassFastEnv = 0f
    private var bassSlowEnv = 0f

    private val fxRuntimes = Array(8) { FxSlotRuntime() }

    private var masterCompEnv = 1f
    private var masterLimGain = 1f

    fun setSampleRate(sr: Int) {
        if (sr != sampleRateHz && sr > 0) {
            sampleRateHz = sr
            peqDirty = true
            geqDirty = true
        }
    }

    fun updateDspConfig(config: DspConfiguration) {
        dspConfig = config
        if (config.sampleRateHz != sampleRateHz) {
            setSampleRate(config.sampleRateHz)
        }
    }

    fun updateParametricEq(params: ParametricEqParameters) {
        peqParams = params
        peqDirty = true
    }

    fun updateGraphicEq(params: GraphicEqParameters) {
        geqParams = params
        geqDirty = true
    }

    fun updateFxSlots(slots: List<FxSlotParameters>) {
        fxSlots = ArrayList(slots)
    }

    fun updateMasterMixer(params: MasterMixerParameters) {
        masterParams = params
    }

    fun updateOutputBus(bus: OutputBus) {
        outputBus = bus
    }

    fun resetAllStates() {
        peqHpf.resetState()
        peqLpf.resetState()
        peqBands.forEach { it.resetState() }
        geqBands.forEach { it.resetState() }
        subOutLpf.resetState()
        subOutLastSr = -1
        bassRumbleHpf.resetState()
        bassBoostBiquad.resetState()
        bassIsolatorLpf.resetState()
        bassLastCenterHz = -1f
        bassLastBoostDb = -1f
        bassLastSr = -1
        bassFastEnv = 0f
        bassSlowEnv = 0f
        fxRuntimes.forEach { it.reset() }
        masterCompEnv = 1f
        masterLimGain = 1f
    }

    fun processBlock(left: FloatArray, right: FloatArray, frames: Int) {
        if (frames <= 0) return
        val sr = sampleRateHz
        val cfg = dspConfig
        val master = masterParams

        if (peqDirty) {
            recomputePeqFilters(peqParams, sr)
            peqDirty = false
        }
        if (geqDirty) {
            recomputeGeqFilters(geqParams, sr)
            geqDirty = false
        }

        // Stage 2: Input Gain
        val inputGain = dbToLinear(cfg.inputGainDb)
        if (abs(inputGain - 1f) > 0.001f) {
            for (i in 0 until frames) {
                left[i] *= inputGain
                right[i] *= inputGain
            }
        }

        if (!master.masterBypass) {
            // Stage 3: Parametric EQ (4-Band + HPF/LPF)
            val peq = peqParams
            if (!peq.bypassed) {
                for (i in 0 until frames) {
                    var l = left[i]
                    var r = right[i]
                    if (peq.hpf.enabled) {
                        l = peqHpf.processSampleL(l)
                        r = peqHpf.processSampleR(r)
                    }
                    if (peq.lpf.enabled) {
                        l = peqLpf.processSampleL(l)
                        r = peqLpf.processSampleR(r)
                    }
                    for (b in 0 until 4) {
                        val band = peq.bands.getOrNull(b)
                        if (band != null && band.enabled && abs(band.gainDb) > 0.05f) {
                            l = peqBands[b].processSampleL(l)
                            r = peqBands[b].processSampleR(r)
                        }
                    }
                    left[i] = l
                    right[i] = r
                }
            }

            // Stage 4: 31-Band Graphic EQ
            val geq = geqParams
            if (!geq.bypassed) {
                for (b in 0 until 31) {
                    if (geqActiveFlags[b]) {
                        val filter = geqBands[b]
                        for (i in 0 until frames) {
                            left[i] = filter.processSampleL(left[i])
                            right[i] = filter.processSampleR(right[i])
                        }
                    }
                }
            }

            // Stage 5-7: 8-Slot Hybrid FX Rack (Insert & Send/Return) using pre-allocated scratch buffers
            val slots = fxSlots
            ensureScratchCapacity(frames)
            val sendSumL = scratchSendSumL
            val sendSumR = scratchSendSumR
            val fxL = scratchFxL
            val fxR = scratchFxR
            var hasSendReturn = false

            for (slotIdx in 0 until min(8, slots.size)) {
                val slot = slots[slotIdx]
                if (!slot.enabled) continue
                val runtime = fxRuntimes[slotIdx]

                if (slot.routingMode == FxRoutingMode.INSERT) {
                    processFxSlotInPlace(slot, runtime, left, right, frames, sr, wetOnly = false)
                } else {
                    if (!hasSendReturn) {
                        sendSumL.fill(0f, 0, frames)
                        sendSumR.fill(0f, 0, frames)
                        hasSendReturn = true
                    }
                    val sendGain = dbToLinear(slot.sendLevelDb)
                    val retGain = dbToLinear(slot.returnLevelDb)
                    for (i in 0 until frames) {
                        fxL[i] = left[i] * sendGain
                        fxR[i] = right[i] * sendGain
                    }
                    processFxSlotInPlace(slot, runtime, fxL, fxR, frames, sr, wetOnly = true)
                    for (i in 0 until frames) {
                        sendSumL[i] += fxL[i] * retGain
                        sendSumR[i] += fxR[i] * retGain
                    }
                }
            }
            if (hasSendReturn) {
                for (i in 0 until frames) {
                    left[i] += sendSumL[i]
                    right[i] += sendSumR[i]
                }
            }

            // Stage 9A: Master Bus Compressor.
            // Detect the original mix BEFORE bass enhancement so sub-bass peaks do not
            // trigger broadband gain reduction that makes vocals/mids sound quieter.
            if (master.compressor.enabled) {
                applyMasterCompressor(master.compressor, left, right, frames, sr)
            }

            // Stage 9B: Sub-Bass & Punch after broadband compression.
            // The final limiter remains after this stage to protect against clipping.
            if (master.bassEnhancer.enabled) {
                applyBassEnhancer(master.bassEnhancer, left, right, frames, sr)
            }

            // Stage 9C: Brickwall Limiter (final peak protection)
            if (master.limiter.enabled) {
                val ceiling = dbToLinear(master.limiter.ceilingDb).coerceIn(0.05f, 1f)
                val relCoeff = exp(-1.0 / (master.limiter.releaseMs.coerceAtLeast(5f) * 0.001 * sr)).toFloat()
                for (i in 0 until frames) {
                    val peak = max(abs(left[i]), abs(right[i]))
                    val targetGain = if (peak > ceiling) ceiling / peak else 1f
                    masterLimGain = if (targetGain < masterLimGain) {
                        targetGain
                    } else {
                        masterLimGain * relCoeff + targetGain * (1f - relCoeff)
                    }
                    left[i] = (left[i] * masterLimGain).coerceIn(-ceiling, ceiling)
                    right[i] = (right[i] * masterLimGain).coerceIn(-ceiling, ceiling)
                }
            }
        }

        // Stage 10: Main Mixer (Volume, Dim, Mute, Balance, L/R Separation & Stereo Width)
        val sep = master.stereoSeparation
        val leftMuted = master.muted || sep.leftMuted
        val rightMuted = master.muted || sep.rightMuted
        if (leftMuted && rightMuted) {
            left.fill(0f, 0, frames)
            right.fill(0f, 0, frames)
        } else {
            val dimDb = if (master.dimEnabled) -20f else 0f
            val masterGain = dbToLinear(master.masterVolumeDb + dimDb)
            val bal = master.balance.coerceIn(-1f, 1f)
            val panL = if (bal > 0f) (1f - bal) else 1f
            val panR = if (bal < 0f) (1f + bal) else 1f
            val trimL = dbToLinear(sep.leftGainDb.coerceIn(-24f, 6f))
            val trimR = dbToLinear(sep.rightGainDb.coerceIn(-24f, 6f))
            val gainL = if (leftMuted) 0f else masterGain * panL * trimL
            val gainR = if (rightMuted) 0f else masterGain * panR * trimR
            val widthScale = (sep.stereoWidthPercent / 100f).coerceIn(0f, 2.0f)
            val applyWidth = !master.masterBypass && abs(widthScale - 1f) > 0.01f
            val swapLr = !master.masterBypass && sep.swapLeftRight
            val loudnessGain = dbToLinear(master.loudnessBoostDb.coerceIn(0f, 12f))
            val virtFactor = (master.virtualizerStrengthPercent / 100f).coerceIn(0f, 1f) * 0.35f

            for (i in 0 until frames) {
                var l = if (swapLr) right[i] else left[i]
                var r = if (swapLr) left[i] else right[i]
                if (applyWidth) {
                    val mid = 0.5f * (l + r)
                    val side = 0.5f * (l - r) * widthScale
                    l = mid + side
                    r = mid - side
                }
                if (virtFactor > 0.01f && !master.masterBypass) {
                    val surroundL = l - r * virtFactor
                    val surroundR = r - l * virtFactor
                    l = surroundL
                    r = surroundR
                }
                left[i] = (l * gainL * loudnessGain).coerceIn(-1f, 1f)
                right[i] = (r * gainR * loudnessGain).coerceIn(-1f, 1f)
            }

            if (outputBus == OutputBus.SUB_OUT) {
                if (subOutLastSr != sr) {
                    subOutLpf.setLpf(120f, sr)
                    subOutLastSr = sr
                }
                for (i in 0 until frames) {
                    val monoSub = 0.5f * (left[i] + right[i])
                    val filtered = subOutLpf.processSampleL(monoSub).coerceIn(-1f, 1f)
                    left[i] = filtered
                    right[i] = filtered
                }
            }
        }
    }

    private fun processFxSlotInPlace(
        slot: FxSlotParameters,
        rt: FxSlotRuntime,
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        sr: Int,
        wetOnly: Boolean
    ) {
        val params = slot.currentParams()
        val inGain = dbToLinear(slot.inputLevelDb)
        val outGain = dbToLinear(slot.outputLevelDb)
        val wet = (slot.wetDryPercent / 100f).coerceIn(0f, 1f)
        val mixScale = (slot.mixPercent / 100f).coerceIn(0f, 1f)
        val effectiveWet = wet * (0.5f + mixScale * 0.5f)
        val dry = if (wetOnly) 0f else (1f - effectiveWet)

        when (slot.fxType) {
            FxType.HALL_REVERB, FxType.ROOM_REVERB -> {
                val preDelayMs = (params["preDelayMs"] ?: 20f).coerceIn(0f, 160f)
                val decaySec = (params["decaySec"] ?: if (slot.fxType == FxType.HALL_REVERB) 2.5f else 0.9f).coerceIn(0.15f, 8f)
                val dampHz = (params["dampingHz"] ?: 6500f).coerceIn(800f, 18000f)
                val sizeNorm = ((params["roomSize"] ?: 65f) / 100f).coerceIn(0.1f, 1f)
                val tapBase = ((preDelayMs * 0.001f) * sr).toInt().coerceIn(1, rt.maxDelaySamples / 2)
                val tap1 = (tapBase + (0.0297f * sizeNorm * sr).toInt()).coerceIn(1, rt.maxDelaySamples - 1)
                val tap2 = (tapBase + (0.0431f * sizeNorm * sr).toInt()).coerceIn(1, rt.maxDelaySamples - 1)
                val tap3 = (tapBase + (0.0673f * sizeNorm * sr).toInt()).coerceIn(1, rt.maxDelaySamples - 1)
                val fb = (0.35f + (decaySec / 8f) * 0.52f).coerceIn(0.2f, 0.88f)
                val lpAlpha = (dampHz / (dampHz + sr / (2.0 * PI))).toFloat().coerceIn(0.05f, 0.95f)

                for (i in 0 until frames) {
                    val dryL = left[i]
                    val dryR = right[i]
                    val inL = dryL * inGain
                    val inR = dryR * inGain

                    val w = rt.writeIdx
                    val r1 = rt.delayBufL[(w - tap1 + rt.maxDelaySamples) % rt.maxDelaySamples]
                    val r2 = rt.delayBufR[(w - tap2 + rt.maxDelaySamples) % rt.maxDelaySamples]
                    val r3L = rt.delayBufL[(w - tap3 + rt.maxDelaySamples) % rt.maxDelaySamples]
                    val r3R = rt.delayBufR[(w - tap3 + rt.maxDelaySamples) % rt.maxDelaySamples]

                    val wetRawL = 0.45f * r1 + 0.35f * r2 + 0.25f * r3L
                    val wetRawR = 0.45f * r2 + 0.35f * r1 + 0.25f * r3R

                    rt.lpStateL += lpAlpha * (wetRawL - rt.lpStateL)
                    rt.lpStateR += lpAlpha * (wetRawR - rt.lpStateR)

                    rt.delayBufL[w] = (inL + rt.lpStateR * fb).coerceIn(-2f, 2f)
                    rt.delayBufR[w] = (inR + rt.lpStateL * fb).coerceIn(-2f, 2f)
                    rt.writeIdx = (w + 1) % rt.maxDelaySamples

                    left[i] = (dryL * dry + rt.lpStateL * effectiveWet * outGain).coerceIn(-2f, 2f)
                    right[i] = (dryR * dry + rt.lpStateR * effectiveWet * outGain).coerceIn(-2f, 2f)
                }
            }

            FxType.STEREO_DELAY -> {
                val dLMs = (params["delayLeftMs"] ?: 280f).coerceIn(10f, 1500f)
                val dRMs = (params["delayRightMs"] ?: 420f).coerceIn(10f, 1500f)
                val fb = ((params["feedback"] ?: 38f) / 100f).coerceIn(0f, 0.92f)
                val pingPong = (params["pingPong"] ?: 1f) >= 0.5f
                val hcHz = (params["highCutHz"] ?: 7200f).coerceIn(800f, 18000f)
                val lpAlpha = (hcHz / (hcHz + sr / (2.0 * PI))).toFloat().coerceIn(0.05f, 0.95f)
                val dLSamp = ((dLMs * 0.001f) * sr).toInt().coerceIn(1, rt.maxDelaySamples - 1)
                val dRSamp = ((dRMs * 0.001f) * sr).toInt().coerceIn(1, rt.maxDelaySamples - 1)

                for (i in 0 until frames) {
                    val dryL = left[i]
                    val dryR = right[i]
                    val inL = dryL * inGain
                    val inR = dryR * inGain

                    val w = rt.writeIdx
                    val tapL = rt.delayBufL[(w - dLSamp + rt.maxDelaySamples) % rt.maxDelaySamples]
                    val tapR = rt.delayBufR[(w - dRSamp + rt.maxDelaySamples) % rt.maxDelaySamples]

                    rt.lpStateL += lpAlpha * (tapL - rt.lpStateL)
                    rt.lpStateR += lpAlpha * (tapR - rt.lpStateR)

                    if (pingPong) {
                        rt.delayBufL[w] = (inL + rt.lpStateR * fb).coerceIn(-2f, 2f)
                        rt.delayBufR[w] = (inR + rt.lpStateL * fb).coerceIn(-2f, 2f)
                    } else {
                        rt.delayBufL[w] = (inL + rt.lpStateL * fb).coerceIn(-2f, 2f)
                        rt.delayBufR[w] = (inR + rt.lpStateR * fb).coerceIn(-2f, 2f)
                    }
                    rt.writeIdx = (w + 1) % rt.maxDelaySamples

                    left[i] = (dryL * dry + rt.lpStateL * effectiveWet * outGain).coerceIn(-2f, 2f)
                    right[i] = (dryR * dry + rt.lpStateR * effectiveWet * outGain).coerceIn(-2f, 2f)
                }
            }

            FxType.CHORUS, FxType.FLANGER_PHASER -> {
                val isFlanger = slot.fxType == FxType.FLANGER_PHASER
                val rateHz = (params["rateHz"] ?: 0.6f).coerceIn(0.05f, 6f)
                val depth = ((params["depth"] ?: 50f) / 100f).coerceIn(0f, 1f)
                val baseMs = if (isFlanger) (params["manualMs"] ?: 3.2f) else (params["delayMs"] ?: 12f)
                val fb = if (isFlanger) ((params["feedback"] ?: 40f) / 100f).coerceIn(-0.88f, 0.88f) else 0.12f
                val invert = isFlanger && ((params["phaseInvert"] ?: 0f) >= 0.5f)
                val phaseInc = (2.0 * PI * rateHz / sr).toFloat()
                val baseSamp = (baseMs * 0.001f * sr).coerceIn(4f, 2400f)
                val modRange = if (isFlanger) baseSamp * 0.8f * depth else (0.006f * sr * depth)

                for (i in 0 until frames) {
                    val dryL = left[i]
                    val dryR = right[i]
                    val lfoL = sin(rt.lfoPhase)
                    val lfoR = sin(rt.lfoPhase + (PI * 0.5).toFloat())
                    rt.lfoPhase += phaseInc
                    if (rt.lfoPhase > (2.0 * PI).toFloat()) rt.lfoPhase -= (2.0 * PI).toFloat()

                    val dL = (baseSamp + modRange * (0.5f + 0.5f * lfoL)).toInt().coerceIn(1, rt.maxDelaySamples - 1)
                    val dR = (baseSamp + modRange * (0.5f + 0.5f * lfoR)).toInt().coerceIn(1, rt.maxDelaySamples - 1)

                    val w = rt.writeIdx
                    val modL = rt.delayBufL[(w - dL + rt.maxDelaySamples) % rt.maxDelaySamples]
                    val modR = rt.delayBufR[(w - dR + rt.maxDelaySamples) % rt.maxDelaySamples]

                    rt.delayBufL[w] = (dryL * inGain + modL * fb).coerceIn(-2f, 2f)
                    rt.delayBufR[w] = (dryR * inGain + modR * fb).coerceIn(-2f, 2f)
                    rt.writeIdx = (w + 1) % rt.maxDelaySamples

                    val wetSign = if (invert) -1f else 1f
                    left[i] = (dryL * dry + modL * wetSign * effectiveWet * outGain).coerceIn(-2f, 2f)
                    right[i] = (dryR * dry + modR * wetSign * effectiveWet * outGain).coerceIn(-2f, 2f)
                }
            }

            FxType.COMPRESSOR -> {
                val threshDb = params["thresholdDb"] ?: -16f
                val ratio = (params["ratio"] ?: 4f).coerceAtLeast(1f)
                val atkMs = (params["attackMs"] ?: 12f).coerceAtLeast(0.5f)
                val relMs = (params["releaseMs"] ?: 140f).coerceAtLeast(10f)
                val makeup = dbToLinear(params["makeupDb"] ?: 3f)
                val atkCoeff = exp(-1.0 / (atkMs * 0.001 * sr)).toFloat()
                val relCoeff = exp(-1.0 / (relMs * 0.001 * sr)).toFloat()

                for (i in 0 until frames) {
                    val dryL = left[i]
                    val dryR = right[i]
                    val inL = dryL * inGain
                    val inR = dryR * inGain
                    val peak = max(abs(inL), abs(inR)).coerceAtLeast(1e-7f)
                    val levelDb = (20.0 * kotlin.math.log10(peak.toDouble())).toFloat()
                    val overDb = (levelDb - threshDb).coerceAtLeast(0f)
                    val targetGainDb = -overDb * (1f - 1f / ratio)
                    val targetGain = dbToLinear(targetGainDb)
                    val coeff = if (targetGain < rt.envGain) atkCoeff else relCoeff
                    rt.envGain = rt.envGain * coeff + targetGain * (1f - coeff)

                    val wetL = inL * rt.envGain * makeup * outGain
                    val wetR = inR * rt.envGain * makeup * outGain
                    left[i] = dryL * dry + wetL * effectiveWet
                    right[i] = dryR * dry + wetR * effectiveWet
                }
            }

            FxType.EXCITER_SATURATION -> {
                val drive = 1f + ((params["drive"] ?: 32f) / 100f) * 4.5f
                val toneHz = (params["toneHz"] ?: 3800f).coerceIn(800f, 12000f)
                val warmth = ((params["warmth"] ?: 40f) / 100f).coerceIn(0f, 1f)
                val ceiling = dbToLinear(params["ceilingDb"] ?: -1f)
                if (rt.lastExciterToneHz != toneHz || rt.lastExciterSr != sr) {
                    rt.exciterHp.setHpf(toneHz, sr)
                    rt.lastExciterToneHz = toneHz
                    rt.lastExciterSr = sr
                }

                for (i in 0 until frames) {
                    val dryL = left[i]
                    val dryR = right[i]
                    val hpL = rt.exciterHp.processSampleL(dryL * inGain)
                    val hpR = rt.exciterHp.processSampleR(dryR * inGain)
                    val satL = tanh(hpL * drive) + warmth * 0.25f * tanh(dryL * drive * 0.6f)
                    val satR = tanh(hpR * drive) + warmth * 0.25f * tanh(dryR * drive * 0.6f)
                    left[i] = (dryL * dry + satL * effectiveWet * outGain).coerceIn(-ceiling, ceiling)
                    right[i] = (dryR * dry + satR * effectiveWet * outGain).coerceIn(-ceiling, ceiling)
                }
            }

            FxType.MULTIBAND_DYNAMICS -> {
                val lowX = (params["lowXoverHz"] ?: 180f).coerceIn(60f, 500f)
                val highX = (params["highXoverHz"] ?: 3200f).coerceIn(1000f, 8000f)
                val lowThresh = params["lowCompDb"] ?: -14f
                val midThresh = params["midCompDb"] ?: -16f
                val highThresh = params["highCompDb"] ?: -18f
                val ceiling = dbToLinear(params["ceilingDb"] ?: -0.5f)
                if (rt.lastMbLowX != lowX || rt.lastMbSr != sr) {
                    rt.mbLow.setLpf(lowX, sr)
                    rt.lastMbLowX = lowX
                }
                if (rt.lastMbHighX != highX || rt.lastMbSr != sr) {
                    rt.mbHigh.setHpf(highX, sr)
                    rt.lastMbHighX = highX
                }
                rt.lastMbSr = sr

                for (i in 0 until frames) {
                    val dryL = left[i]
                    val dryR = right[i]
                    val inL = dryL * inGain
                    val inR = dryR * inGain
                    val lowL = rt.mbLow.processSampleL(inL)
                    val lowR = rt.mbLow.processSampleR(inR)
                    val highL = rt.mbHigh.processSampleL(inL)
                    val highR = rt.mbHigh.processSampleR(inR)
                    val midL = inL - lowL - highL
                    val midR = inR - lowR - highR

                    rt.envLow = rt.envLow * 0.995f + compressBandGain(lowL, lowR, lowThresh, 3.5f) * 0.005f
                    rt.envMid = rt.envMid * 0.995f + compressBandGain(midL, midR, midThresh, 3.0f) * 0.005f
                    rt.envHigh = rt.envHigh * 0.995f + compressBandGain(highL, highR, highThresh, 4.0f) * 0.005f

                    val sumL = (lowL * rt.envLow + midL * rt.envMid + highL * rt.envHigh) * outGain
                    val sumR = (lowR * rt.envLow + midR * rt.envMid + highR * rt.envHigh) * outGain

                    left[i] = (dryL * dry + sumL * effectiveWet).coerceIn(-ceiling, ceiling)
                    right[i] = (dryR * dry + sumR * effectiveWet).coerceIn(-ceiling, ceiling)
                }
            }
        }
    }

    private fun applyBassEnhancer(
        bass: BassEnhancerParams,
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        sr: Int
    ) {
        val centerHz = bass.centerFreqHz.coerceIn(35f, 110f)
        val boostDb = bass.subBoostDb.coerceIn(0f, 15f)
        if (bassLastSr != sr || abs(bassLastCenterHz - centerHz) > 0.25f || abs(bassLastBoostDb - boostDb) > 0.05f) {
            if (bassLastSr != sr) {
                bassRumbleHpf.setHpf(26f, sr)
            }
            if (boostDb > 0.05f) {
                bassBoostBiquad.setPeaking(centerHz, boostDb, 0.85f, sr)
            } else {
                bassBoostBiquad.setPassthrough()
            }
            bassIsolatorLpf.setLpf((centerHz * 2.1f).coerceIn(85f, 220f), sr)
            bassLastCenterHz = centerHz
            bassLastBoostDb = boostDb
            bassLastSr = sr
        }

        val harmonicAmt = (bass.harmonicDrivePercent / 100f).coerceIn(0f, 1f)
        val punchAmt = (bass.punchPercent / 100f).coerceIn(0f, 1f)
        val drive = 1f + harmonicAmt * 4.2f
        val monoFocus = bass.subMonoFocus

        val fastAtk = exp(-1.0 / (0.002 * sr)).toFloat()
        val fastRel = exp(-1.0 / (0.045 * sr)).toFloat()
        val slowAtk = exp(-1.0 / (0.035 * sr)).toFloat()
        val slowRel = exp(-1.0 / (0.220 * sr)).toFloat()

        for (i in 0 until frames) {
            var l = bassRumbleHpf.processSampleL(left[i])
            var r = bassRumbleHpf.processSampleR(right[i])

            if (boostDb > 0.05f) {
                l = bassBoostBiquad.processSampleL(l)
                r = bassBoostBiquad.processSampleR(r)
            }

            // Isolate sub-bass band for transient punch, sub-mono focus, and harmonic warmth
            val lowL = bassIsolatorLpf.processSampleL(l)
            val lowR = bassIsolatorLpf.processSampleR(r)
            val highMidL = l - lowL
            val highMidR = r - lowR

            val lowLevel = max(abs(lowL), abs(lowR))
            bassFastEnv = if (lowLevel > bassFastEnv) {
                bassFastEnv * fastAtk + lowLevel * (1f - fastAtk)
            } else {
                bassFastEnv * fastRel + lowLevel * (1f - fastRel)
            }
            bassSlowEnv = if (lowLevel > bassSlowEnv) {
                bassSlowEnv * slowAtk + lowLevel * (1f - slowAtk)
            } else {
                bassSlowEnv * slowRel + lowLevel * (1f - slowRel)
            }

            val transientDelta = (bassFastEnv - bassSlowEnv).coerceAtLeast(0f)
            val punchScale = 1f + (transientDelta * 2.4f).coerceIn(0f, 1.35f) * punchAmt

            val focusedLowL: Float
            val focusedLowR: Float
            if (monoFocus) {
                val mid = 0.5f * (lowL + lowR)
                val side = 0.5f * (lowL - lowR) * 0.15f
                focusedLowL = (mid + side) * punchScale
                focusedLowR = (mid - side) * punchScale
            } else {
                focusedLowL = lowL * punchScale
                focusedLowR = lowR * punchScale
            }

            var outL = highMidL + focusedLowL
            var outR = highMidR + focusedLowR

            if (harmonicAmt > 0.01f) {
                val shapedL = tanh((focusedLowL * drive) + 0.12f * drive * focusedLowL * focusedLowL)
                val shapedR = tanh((focusedLowR * drive) + 0.12f * drive * focusedLowR * focusedLowR)
                val harmL = (shapedL - focusedLowL * 0.85f) * harmonicAmt * 0.50f
                val harmR = (shapedR - focusedLowR * 0.85f) * harmonicAmt * 0.50f
                outL += harmL
                outR += harmR
            }

            left[i] = outL.coerceIn(-2.5f, 2.5f)
            right[i] = outR.coerceIn(-2.5f, 2.5f)
        }
    }

    private fun compressBandGain(l: Float, r: Float, threshDb: Float, ratio: Float): Float {
        val peak = max(abs(l), abs(r)).coerceAtLeast(1e-7f)
        val db = (20.0 * kotlin.math.log10(peak.toDouble())).toFloat()
        val over = (db - threshDb).coerceAtLeast(0f)
        return dbToLinear(-over * (1f - 1f / ratio))
    }

    private fun applyMasterCompressor(
        comp: MasterCompressorParams,
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        sr: Int
    ) {
        val atkCoeff = exp(-1.0 / (comp.attackMs.coerceAtLeast(0.5f) * 0.001 * sr)).toFloat()
        val relCoeff = exp(-1.0 / (comp.releaseMs.coerceAtLeast(10f) * 0.001 * sr)).toFloat()
        val makeup = dbToLinear(comp.makeupDb)
        val ratio = comp.ratio.coerceAtLeast(1f)

        for (i in 0 until frames) {
            val peak = max(abs(left[i]), abs(right[i])).coerceAtLeast(1e-7f)
            val db = (20.0 * kotlin.math.log10(peak.toDouble())).toFloat()
            val over = (db - comp.thresholdDb).coerceAtLeast(0f)
            val targetGain = dbToLinear(-over * (1f - 1f / ratio))
            val coeff = if (targetGain < masterCompEnv) atkCoeff else relCoeff
            masterCompEnv = masterCompEnv * coeff + targetGain * (1f - coeff)
            val total = masterCompEnv * makeup
            left[i] *= total
            right[i] *= total
        }
    }

    private fun recomputePeqFilters(params: ParametricEqParameters, sr: Int) {
        if (params.hpf.enabled) peqHpf.setHpf(params.hpf.frequencyHz, sr) else peqHpf.setPassthrough()
        if (params.lpf.enabled) peqLpf.setLpf(params.lpf.frequencyHz, sr) else peqLpf.setPassthrough()
        for (i in 0 until 4) {
            val band = params.bands.getOrNull(i)
            if (band != null && band.enabled && abs(band.gainDb) > 0.05f) {
                peqBands[i].setPeaking(band.frequencyHz, band.gainDb, band.q, sr)
            } else {
                peqBands[i].setPassthrough()
            }
        }
    }

    private fun recomputeGeqFilters(params: GraphicEqParameters, sr: Int) {
        val freqs = GraphicEqParameters.ISO_31_FREQUENCIES_HZ
        for (i in 0 until 31) {
            val gain = params.bandGainsDb.getOrElse(i) { 0f }
            if (abs(gain) > 0.05f) {
                geqActiveFlags[i] = true
                geqBands[i].setPeaking(freqs[i], gain, 4.318f, sr)
            } else {
                geqActiveFlags[i] = false
                geqBands[i].setPassthrough()
            }
        }
    }

    private fun dbToLinear(db: Float): Float = 10.0.pow(db.toDouble() / 20.0).toFloat()
}
