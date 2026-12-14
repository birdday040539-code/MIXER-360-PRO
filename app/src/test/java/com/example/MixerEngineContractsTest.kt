package com.example

import com.example.audio.engine.EqMath
import com.example.audio.engine.FxLibrary
import com.example.audio.engine.StandbyAudioEngine
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.EqBandId
import com.example.audio.models.FxType
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.ParametricBand
import com.example.audio.models.ParametricEqParameters
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MixerEngineContractsTest {

    @Test
    fun standbyAudioEngine_reportsNotConnectedAndNoFakeTelemetry() = runTest {
        val engine = StandbyAudioEngine()
        val status = engine.engineStatus.value
        assertEquals(EngineConnectionState.NOT_CONNECTED, status.connectionState)
        assertNull(status.cpuLoadPercent)
        assertNull(status.latencyMs)

        val snap = engine.analyzerSnapshot.value
        assertFalse(snap.hasAudioSignal)
        assertNull(snap.peakLeftDb)
        assertNull(snap.peakRightDb)
    }

    @Test
    fun eqMath_computesAccurateBiquadResponse() {
        val flat = ParametricEqParameters()
        assertEquals(0f, EqMath.computeCombinedMagnitudeDb(1000f, flat), 0.01f)

        val boosted = ParametricEqParameters(
            bands = listOf(
                ParametricBand(EqBandId.LOW, 80f, 0f, 1f, true),
                ParametricBand(EqBandId.LOW_MID, 1000f, 6.0f, 1.4f, true),
                ParametricBand(EqBandId.HIGH_MID, 2500f, 0f, 1f, true),
                ParametricBand(EqBandId.HIGH, 10000f, 0f, 1f, true)
            )
        )
        val gainAt1k = EqMath.computeCombinedMagnitudeDb(1000f, boosted)
        assertTrue("Expected ~+6 dB at 1kHz, got $gainAt1k", gainAt1k in 5.5f..6.5f)
    }

    @Test
    fun fxLibrary_provides8InitialSlotsAndAllSchemas() {
        val slots = FxLibrary.createDefault8Slots()
        assertEquals(8, slots.size)
        FxType.entries.forEach { type ->
            val spec = FxLibrary.getSpec(type)
            assertTrue(spec.parameters.isNotEmpty())
            assertTrue(spec.presets.isNotEmpty())
        }
        assertEquals(31, GraphicEqParameters.ISO_31_FREQUENCIES_HZ.size)
    }
}
