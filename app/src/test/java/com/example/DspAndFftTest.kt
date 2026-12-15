package com.example

import com.example.audio.engine.FftAnalyzer
import com.example.audio.engine.FxLibrary
import com.example.audio.engine.RealTimeDspProcessor
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.BassEnhancerParams
import com.example.audio.models.EqBandId
import com.example.audio.models.FilterPassConfig
import com.example.audio.models.FxRoutingMode
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterCompressorParams
import com.example.audio.models.MasterLimiterParams
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.OutputBus
import com.example.audio.models.ParametricBand
import com.example.audio.models.ParametricEqParameters
import com.example.audio.models.StereoSeparationParams
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DspAndFftTest {

    private fun generateSine(freqHz: Float, sampleRateHz: Int, frames: Int, amplitude: Float = 0.5f): FloatArray {
        return FloatArray(frames) { n ->
            (amplitude * sin(2.0 * PI * freqHz * n / sampleRateHz)).toFloat()
        }
    }

    private fun rms(samples: FloatArray): Float {
        var sum = 0.0
        for (s in samples) sum += s * s
        return sqrt(sum / samples.size).toFloat()
    }


    private fun projectedAmplitude(samples: FloatArray, freqHz: Float, sampleRateHz: Int, start: Int = 0): Float {
        var dot = 0.0
        var norm = 0.0
        for (n in start until samples.size) {
            val reference = sin(2.0 * PI * freqHz * n / sampleRateHz)
            dot += samples[n] * reference
            norm += reference * reference
        }
        return (dot / norm.coerceAtLeast(1e-9)).toFloat()
    }

    @Test
    fun dspProcessor_parametricEqBoosts1kHzAndAttenuatesWithHpfAndLpf() {
        val sr = 48000
        val frames = 4096
        val dsp = RealTimeDspProcessor(sr)
        dsp.updateFxSlots(emptyList())
        dsp.updateMasterMixer(
            MasterMixerParameters(
                compressor = MasterCompressorParams(enabled = false),
                limiter = MasterLimiterParams(enabled = false)
            )
        )

        val dry = generateSine(1000f, sr, frames, 0.25f)
        val dryRms = rms(dry)

        // +6 dB PEQ boost at 1000 Hz
        val left = dry.copyOf()
        val right = dry.copyOf()
        dsp.updateParametricEq(
            ParametricEqParameters(
                bands = listOf(
                    ParametricBand(EqBandId.LOW, 80f, 0f, 1f, true),
                    ParametricBand(EqBandId.LOW_MID, 1000f, 6.0f, 1.4f, true),
                    ParametricBand(EqBandId.HIGH_MID, 3000f, 0f, 1f, true),
                    ParametricBand(EqBandId.HIGH, 10000f, 0f, 1f, true)
                )
            )
        )
        dsp.processBlock(left, right, frames)
        val boostedRms = rms(left.copyOfRange(1024, frames))
        assertTrue("Expected PEQ +6dB boost to increase RMS from $dryRms to ~2x, got $boostedRms", boostedRms > dryRms * 1.75f)

        // HPF at 500 Hz should attenuate a 100 Hz sine wave strongly
        val dspHpf = RealTimeDspProcessor(sr)
        dspHpf.updateParametricEq(
            ParametricEqParameters(
                hpf = FilterPassConfig(enabled = true, frequencyHz = 500f)
            )
        )
        val lowSine = generateSine(100f, sr, frames, 0.5f)
        val lowRmsBefore = rms(lowSine)
        val lLow = lowSine.copyOf()
        val rLow = lowSine.copyOf()
        dspHpf.processBlock(lLow, rLow, frames)
        val lowRmsAfter = rms(lLow.copyOfRange(1024, frames))
        assertTrue("Expected 500Hz HPF to attenuate 100Hz tone, before=$lowRmsBefore after=$lowRmsAfter", lowRmsAfter < lowRmsBefore * 0.2f)

        // LPF at 2000 Hz should attenuate an 8000 Hz sine wave strongly
        val dspLpf = RealTimeDspProcessor(sr)
        dspLpf.updateParametricEq(
            ParametricEqParameters(
                lpf = FilterPassConfig(enabled = true, frequencyHz = 2000f)
            )
        )
        val highSine = generateSine(8000f, sr, frames, 0.5f)
        val highRmsBefore = rms(highSine)
        val lHigh = highSine.copyOf()
        val rHigh = highSine.copyOf()
        dspLpf.processBlock(lHigh, rHigh, frames)
        val highRmsAfter = rms(lHigh.copyOfRange(1024, frames))
        assertTrue("Expected 2kHz LPF to attenuate 8kHz tone, before=$highRmsBefore after=$highRmsAfter", highRmsAfter < highRmsBefore * 0.2f)
    }

    @Test
    fun dspProcessor_graphicEq31BandBoostsAndBypassWorks() {
        val sr = 48000
        val frames = 4096
        val dsp = RealTimeDspProcessor(sr)
        dsp.updateFxSlots(emptyList())
        dsp.updateMasterMixer(
            MasterMixerParameters(
                compressor = MasterCompressorParams(enabled = false),
                limiter = MasterLimiterParams(enabled = false)
            )
        )
        val gains = MutableList(31) { 0f }.apply {
            this[17] = 9.0f // +9 dB at 1000 Hz
        }
        dsp.updateGraphicEq(GraphicEqParameters(bypassed = false, bandGainsDb = gains))

        val dry = generateSine(1000f, sr, frames, 0.2f)
        val dryRms = rms(dry)
        val l = dry.copyOf()
        val r = dry.copyOf()
        dsp.processBlock(l, r, frames)
        val boostedRms = rms(l.copyOfRange(1024, frames))
        assertTrue("Expected GEQ 1kHz +9dB boost to raise RMS, dry=$dryRms boosted=$boostedRms", boostedRms > dryRms * 2.2f)

        // Bypassed GEQ leaves signal unity
        dsp.updateGraphicEq(GraphicEqParameters(bypassed = true, bandGainsDb = gains))
        val lBypass = dry.copyOf()
        val rBypass = dry.copyOf()
        dsp.processBlock(lBypass, rBypass, frames)
        assertEquals(dryRms, rms(lBypass), 0.01f)
    }

    @Test
    fun dspProcessor_masterCompressorLimiterMuteAndBalanceWork() {
        val sr = 48000
        val frames = 4096
        val dsp = RealTimeDspProcessor(sr)
        dsp.updateFxSlots(emptyList())

        // Master Compressor compresses loud -2dBFS signal when threshold is -24 dB, ratio 6:1, makeup 0 dB
        dsp.updateMasterMixer(
            MasterMixerParameters(
                compressor = MasterCompressorParams(enabled = true, thresholdDb = -24f, ratio = 6f, attackMs = 2f, releaseMs = 80f, makeupDb = 0f),
                limiter = MasterLimiterParams(enabled = false)
            )
        )
        val loud = generateSine(440f, sr, frames, 0.8f)
        val inRms = rms(loud)
        val lComp = loud.copyOf()
        val rComp = loud.copyOf()
        dsp.processBlock(lComp, rComp, frames)
        val outCompRms = rms(lComp.copyOfRange(2048, frames))
        assertTrue("Expected master compressor to reduce RMS: in=$inRms out=$outCompRms", outCompRms < inRms * 0.65f)

        // Mute silences output
        val lMute = generateSine(440f, sr, frames, 0.5f)
        val rMute = lMute.copyOf()
        dsp.updateMasterMixer(MasterMixerParameters(muted = true))
        dsp.processBlock(lMute, rMute, frames)
        assertEquals(0f, rms(lMute), 1e-6f)
        assertEquals(0f, rms(rMute), 1e-6f)

        // Hard right balance attenuates left channel
        val lBal = generateSine(440f, sr, frames, 0.5f)
        val rBal = lBal.copyOf()
        dsp.updateMasterMixer(MasterMixerParameters(muted = false, balance = 1.0f))
        dsp.processBlock(lBal, rBal, frames)
        assertTrue("Left channel should be attenuated on full right pan", rms(lBal) < 0.05f)
        assertTrue("Right channel should remain strong on full right pan", rms(rBal) > 0.25f)

        // Brickwall limiter caps peaks under ceiling
        val lLim = generateSine(440f, sr, frames, 2.0f)
        val rLim = lLim.copyOf()
        dsp.updateMasterMixer(
            MasterMixerParameters(
                muted = false,
                balance = 0f,
                limiter = MasterLimiterParams(enabled = true, ceilingDb = -3.0f),
                compressor = MasterCompressorParams(enabled = false)
            )
        )
        dsp.processBlock(lLim, rLim, frames)
        val maxPeak = lLim.maxOf { abs(it) }
        assertTrue("Expected limiter to cap peak near 0.708 (-3dBFS), got $maxPeak", maxPeak <= 0.75f)
    }

    @Test
    fun dspProcessor_fxSendReturnRepeatedBlocksUseReusedScratchBuffersCleanly() {
        val sr = 48000
        val frames = 1024
        val dsp = RealTimeDspProcessor(sr)
        val slots = FxLibrary.createDefault8Slots().mapIndexed { idx, slot ->
            when (idx) {
                0, 2 -> slot.copy(enabled = true, routingMode = FxRoutingMode.SEND_RETURN, sendLevelDb = -3f, returnLevelDb = 0f, wetDryPercent = 85f)
                5 -> slot.copy(enabled = true, routingMode = FxRoutingMode.INSERT)
                else -> slot.copy(enabled = false)
            }
        }
        dsp.updateFxSlots(slots)
        val dry = generateSine(440f, sr, frames, 0.4f)
        repeat(10) {
            val l = dry.copyOf()
            val r = dry.copyOf()
            dsp.processBlock(l, r, frames)
            assertTrue(l.all { it.isFinite() })
            assertTrue(r.all { it.isFinite() })
            assertTrue("Expected Send/Return signal to carry audio energy", rms(l) > 0.1f)
        }
    }

    @Test
    fun fftAnalyzer_detects1kHzPeakCorrelationClippingAndLockFreeHandoff() {
        val sr = 48000
        val frames = 2048
        val analyzer = FftAnalyzer()
        val config = AnalyzerConfig(fftSize = 2048, peakHoldEnabled = false, dbRangeFloor = -90f)

        // Initially nothing pending
        assertNull(analyzer.analyzePendingIfReady(config))

        val tone = generateSine(1000f, sr, frames, 0.5f)
        // Offer via off-thread handoff API
        analyzer.offerAudioFrames(tone, tone, frames, sr)
        assertNotNull(analyzer.analyzePendingIfReady(config))
        // Once drained, next poll is null until new frames arrive
        assertNull(analyzer.analyzePendingIfReady(config))

        analyzer.offerAudioFrames(tone, tone, frames, sr)
        val snap = analyzer.analyzePendingIfReady(config)!!

        assertTrue(snap.hasAudioSignal)
        assertNotNull(snap.peakLeftDb)
        assertNotNull(snap.stereoCorrelation)
        assertEquals(1.0f, snap.stereoCorrelation!!, 0.01f)
        assertFalse(snap.clippedLeft)

        // Peak RTA band should be right at 1000 Hz (index 17 in ISO 31-band)
        val maxBandIndex = snap.rtaBandsDb.indices.maxByOrNull { snap.rtaBandsDb[it] } ?: -1
        assertEquals("Expected peak RTA band at 1000 Hz (index 17)", 17, maxBandIndex)

        // Inverted right channel -> correlation ~ -1.0 and clipping at >= 1.0f
        val clippedL = generateSine(1000f, sr, frames, 1.0f)
        val clippedR = FloatArray(frames) { -clippedL[it] }
        val clipSnap = analyzer.analyzeBlock(clippedL, clippedR, frames, sr, config)
        assertEquals(-1.0f, clipSnap.stereoCorrelation!!, 0.02f)
        assertTrue(clipSnap.clippedLeft)
        assertTrue(clipSnap.clippedRight)
    }

    @Test
    fun dspProcessor_subOutBusApplies120HzMonoCrossover() {
        val sr = 48000
        val frames = 4096
        val dsp = RealTimeDspProcessor(sr)
        dsp.updateFxSlots(emptyList())
        dsp.updateMasterMixer(
            MasterMixerParameters(
                compressor = MasterCompressorParams(enabled = false),
                limiter = MasterLimiterParams(enabled = false)
            )
        )
        dsp.updateOutputBus(OutputBus.SUB_OUT)

        // 60 Hz sub-bass passes cleanly
        val subL = generateSine(60f, sr, frames, 0.4f)
        val subR = subL.copyOf()
        dsp.processBlock(subL, subR, frames)
        val subRms = rms(subL.copyOfRange(1024, frames))
        assertTrue("Expected 60 Hz to pass SUB_OUT 120 Hz LPF, got RMS=$subRms", subRms > 0.22f)

        // 1000 Hz midrange is strongly attenuated
        val midL = generateSine(1000f, sr, frames, 0.4f)
        val midR = midL.copyOf()
        dsp.processBlock(midL, midR, frames)
        val midRms = rms(midL.copyOfRange(1024, frames))
        assertTrue("Expected 1 kHz to be attenuated by SUB_OUT 120 Hz LPF, got RMS=$midRms", midRms < 0.02f)
    }

    @Test
    fun dspProcessor_bassEnhancerBoostsSubAndHarmonicsWithoutMuddyingHighs() {
        val sr = 48000
        val frames = 4096
        val dsp = RealTimeDspProcessor(sr)
        dsp.updateFxSlots(emptyList())
        dsp.updateMasterMixer(
            MasterMixerParameters(
                compressor = MasterCompressorParams(enabled = false),
                limiter = MasterLimiterParams(enabled = false),
                bassEnhancer = BassEnhancerParams(
                    enabled = true,
                    centerFreqHz = 60f,
                    subBoostDb = 10f,
                    harmonicDrivePercent = 70f,
                    punchPercent = 80f,
                    subMonoFocus = true
                )
            )
        )

        // 60 Hz sub signal should receive substantial boost + punch
        val drySub = generateSine(60f, sr, frames, 0.12f)
        val drySubRms = rms(drySub)
        val lSub = drySub.copyOf()
        val rSub = drySub.copyOf()
        dsp.processBlock(lSub, rSub, frames)
        val boostedSubRms = rms(lSub.copyOfRange(1024, frames))
        assertTrue(lSub.all { it.isFinite() })
        assertTrue("Expected Bass Enhancer to strongly boost 60 Hz RMS from $drySubRms, got $boostedSubRms", boostedSubRms > drySubRms * 2.2f)

        // 4000 Hz high/vocal tone should remain transparent (not attenuated or distorted)
        dsp.resetAllStates()
        val dryHigh = generateSine(4000f, sr, frames, 0.25f)
        val dryHighRms = rms(dryHigh)
        val lHigh = dryHigh.copyOf()
        val rHigh = dryHigh.copyOf()
        dsp.processBlock(lHigh, rHigh, frames)
        val outHighRms = rms(lHigh.copyOfRange(1024, frames))
        assertEquals("Expected 4 kHz highs to remain clean near $dryHighRms", dryHighRms, outHighRms, 0.03f)
    }

    @Test
    fun dspProcessor_bassEnhancerDoesNotDuckMidrangeThroughMasterCompressor() {
        val sr = 48000
        val frames = 8192
        val input = FloatArray(frames) { n ->
            (
                0.32 * sin(2.0 * PI * 60.0 * n / sr) +
                0.12 * sin(2.0 * PI * 1000.0 * n / sr)
            ).toFloat()
        }
        val compressor = MasterCompressorParams(
            enabled = true,
            thresholdDb = -24f,
            ratio = 6f,
            attackMs = 1f,
            releaseMs = 80f,
            makeupDb = 0f
        )
        val referenceDsp = RealTimeDspProcessor(sr).apply {
            updateFxSlots(emptyList())
            updateMasterMixer(
                MasterMixerParameters(
                    compressor = compressor,
                    limiter = MasterLimiterParams(enabled = false),
                    bassEnhancer = BassEnhancerParams(enabled = false)
                )
            )
        }
        val bassDsp = RealTimeDspProcessor(sr).apply {
            updateFxSlots(emptyList())
            updateMasterMixer(
                MasterMixerParameters(
                    compressor = compressor,
                    limiter = MasterLimiterParams(enabled = false),
                    bassEnhancer = BassEnhancerParams(
                        enabled = true,
                        centerFreqHz = 55f,
                        subBoostDb = 12f,
                        harmonicDrivePercent = 80f,
                        punchPercent = 90f,
                        subMonoFocus = true
                    )
                )
            )
        }

        val referenceL = input.copyOf()
        val referenceR = input.copyOf()
        val bassL = input.copyOf()
        val bassR = input.copyOf()
        referenceDsp.processBlock(referenceL, referenceR, frames)
        bassDsp.processBlock(bassL, bassR, frames)

        val referenceMid = projectedAmplitude(referenceL, 1000f, sr, 1024)
        val bassMid = projectedAmplitude(bassL, 1000f, sr, 1024)
        assertEquals(
            "SUB enhancement must not make the 1 kHz midrange quieter via broadband compression",
            referenceMid,
            bassMid,
            0.015f
        )
        assertTrue("Bass engine output must remain finite", bassL.all { it.isFinite() })
    }

    @Test
    fun dspProcessor_stereoSeparationControlsLeftRightAndWidth() {
        val sr = 48000
        val frames = 1024
        val dsp = RealTimeDspProcessor(sr)
        dsp.updateFxSlots(emptyList())

        // Case 1: L ONLY (rightMuted = true) -> Left audible, Right silent
        dsp.updateMasterMixer(
            MasterMixerParameters(
                compressor = MasterCompressorParams(enabled = false),
                limiter = MasterLimiterParams(enabled = false),
                stereoSeparation = StereoSeparationParams(leftMuted = false, rightMuted = true)
            )
        )
        val lOnly = generateSine(440f, sr, frames, 0.5f)
        val rOnly = lOnly.copyOf()
        dsp.processBlock(lOnly, rOnly, frames)
        assertTrue("Expected Left channel active when R muted", rms(lOnly) > 0.3f)
        assertEquals(0f, rms(rOnly), 1e-6f)

        // Case 2: Swap L <-> R with distinct frequencies/amplitudes
        dsp.updateMasterMixer(
            MasterMixerParameters(
                compressor = MasterCompressorParams(enabled = false),
                limiter = MasterLimiterParams(enabled = false),
                stereoSeparation = StereoSeparationParams(swapLeftRight = true)
            )
        )
        val lSwap = generateSine(440f, sr, frames, 0.6f)
        val rSwap = generateSine(880f, sr, frames, 0.1f)
        dsp.processBlock(lSwap, rSwap, frames)
        assertTrue("Expected swapped Right energy in Left", rms(lSwap) < 0.12f)
        assertTrue("Expected swapped Left energy in Right", rms(rSwap) > 0.35f)

        // Case 3: Mono sum (width = 0%) equalizes L & R channels
        dsp.updateMasterMixer(
            MasterMixerParameters(
                compressor = MasterCompressorParams(enabled = false),
                limiter = MasterLimiterParams(enabled = false),
                stereoSeparation = StereoSeparationParams(stereoWidthPercent = 0f)
            )
        )
        val lMono = generateSine(440f, sr, frames, 0.6f)
        val rMono = FloatArray(frames)
        dsp.processBlock(lMono, rMono, frames)
        assertEquals(rms(lMono), rms(rMono), 1e-4f)
    }
}
