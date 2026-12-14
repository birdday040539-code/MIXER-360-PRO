package com.example

import com.example.audio.engine.FftAnalyzer
import com.example.audio.engine.FxLibrary
import com.example.audio.engine.RealTimeDspProcessor
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.EqBandId
import com.example.audio.models.FilterPassConfig
import com.example.audio.models.FxRoutingMode
import com.example.audio.models.MasterCompressorParams
import com.example.audio.models.MasterLimiterParams
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.ParametricBand
import com.example.audio.models.ParametricEqParameters
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    @Test
    fun dspProcessor_parametricEqBoosts1kHzAndAttenuatesWithHpf() {
        val sr = 48000
        val frames = 4096
        val dsp = RealTimeDspProcessor(sr)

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
    }

    @Test
    fun dspProcessor_masterMuteBalanceAndLimiterWorkAsExpected() {
        val sr = 48000
        val frames = 1024
        val dsp = RealTimeDspProcessor(sr)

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
    fun dspProcessor_fxSendReturnModifiesSignalWithoutCrashing() {
        val sr = 48000
        val frames = 2048
        val dsp = RealTimeDspProcessor(sr)
        val slots = FxLibrary.createDefault8Slots().mapIndexed { idx, slot ->
            if (idx == 2) slot.copy(enabled = true, routingMode = FxRoutingMode.SEND_RETURN, sendLevelDb = 0f, returnLevelDb = 0f, wetDryPercent = 80f)
            else slot
        }
        dsp.updateFxSlots(slots)
        val l = generateSine(440f, sr, frames, 0.4f)
        val r = l.copyOf()
        dsp.processBlock(l, r, frames)
        assertTrue(l.all { it.isFinite() })
        assertTrue(r.all { it.isFinite() })
    }

    @Test
    fun fftAnalyzer_detects1kHzPeakCorrelationAndClipping() {
        val sr = 48000
        val frames = 2048
        val analyzer = FftAnalyzer()
        val config = AnalyzerConfig(fftSize = 2048, peakHoldEnabled = false, dbRangeFloor = -90f)

        val tone = generateSine(1000f, sr, frames, 0.5f)
        // Warm ring buffer with 2 blocks so 2048 samples are filled
        analyzer.analyzeBlock(tone, tone, frames, sr, config)
        val snap = analyzer.analyzeBlock(tone, tone, frames, sr, config)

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
}
