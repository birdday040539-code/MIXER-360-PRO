package com.example

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioTrack as AndroidAudioTrack
import android.media.audiofx.AudioEffect
import androidx.test.core.app.ApplicationProvider
import com.example.audio.engine.AndroidAudioDspEngine
import com.example.audio.engine.AudioOutputSink
import com.example.audio.engine.AudioOutputSinkFactory
import com.example.audio.engine.FxLibrary
import com.example.audio.engine.GlobalAudioEffectController
import com.example.audio.engine.GlobalEqState
import com.example.audio.engine.SessionAudioEffectFactory
import com.example.audio.engine.SessionAudioEffectHandle
import com.example.audio.engine.SessionEqualizerFactory
import com.example.audio.engine.SessionEqualizerHandle
import com.example.audio.engine.convertFloatToPcm16
import com.example.audio.models.AudioTrack
import com.example.audio.models.DspConfiguration
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.ParametricEqParameters
import com.example.audio.models.SignalGeneratorMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioEngineStabilityTest {

    private class FakeOutputSink(
        override val actualBufferSizeFrames: Int = 512,
        private val writeBehavior: (offset: Int, count: Int) -> Int = { _, count ->
            Thread.sleep(5L)
            count
        }
    ) : AudioOutputSink {
        val played = AtomicBoolean(false)
        val released = AtomicBoolean(false)
        val totalFloatsWritten = AtomicInteger(0)

        override fun setPreferredDevice(device: AudioDeviceInfo?) {}
        override fun play() { played.set(true) }
        override fun writeFloat(buffer: FloatArray, offset: Int, count: Int): Int {
            val res = writeBehavior(offset, count)
            if (res > 0) totalFloatsWritten.addAndGet(res)
            return res
        }
        override fun stopAndRelease() { released.set(true) }
    }

    private class FakeSessionEqualizer(
        var initialControl: Boolean = true,
        var enableReturnCode: Int = AudioEffect.SUCCESS
    ) : SessionEqualizerHandle {
        override val numberOfBands: Short = 5
        override val minLevelMb: Short = -1500
        override val maxLevelMb: Short = 1500

        var controlState = initialControl
        var enabledState = false
        var released = false
        val bandLevels = ShortArray(5)
        private var controlListener: ((Boolean) -> Unit)? = null
        private var enableListener: ((Boolean) -> Unit)? = null

        override fun hasControl(): Boolean = controlState
        override fun getEnabled(): Boolean = enabledState
        override fun setEnabled(enabled: Boolean): Int {
            if (enableReturnCode == AudioEffect.SUCCESS) {
                enabledState = enabled
            }
            return enableReturnCode
        }
        override fun getCenterFreqHz(band: Short): Float = when (band.toInt()) {
            0 -> 60f
            1 -> 230f
            2 -> 910f
            3 -> 3600f
            else -> 14000f
        }
        override fun setBandLevel(band: Short, levelMb: Short) {
            bandLevels[band.toInt()] = levelMb
        }
        override fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit) {
            controlListener = listener
        }
        override fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit) {
            enableListener = listener
        }
        override fun release() { released = true }

        fun simulateControlChanged(granted: Boolean) {
            controlState = granted
            controlListener?.invoke(granted)
        }
    }

    private class FakeSessionAudioEffect(
        initialControl: Boolean = false
    ) : SessionAudioEffectHandle {
        override val backendLabel: String = "Fake external session EQ"
        override val bandCount: Int = 5
        var controlState = initialControl
        var enabledState = false
        var released = false
        var applyCount = 0
        private var controlListener: ((Boolean) -> Unit)? = null
        private var enableListener: ((Boolean) -> Unit)? = null

        override fun hasControl(): Boolean = controlState
        override fun getEnabled(): Boolean = enabledState
        override fun setEnabled(enabled: Boolean): Int {
            enabledState = enabled
            enableListener?.invoke(enabled)
            return AudioEffect.SUCCESS
        }
        override fun applyConsoleState(
            peq: ParametricEqParameters,
            geq: GraphicEqParameters,
            fxSlots: List<FxSlotParameters>,
            master: MasterMixerParameters,
            dspConfig: DspConfiguration
        ) {
            applyCount++
        }
        override fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit) {
            controlListener = listener
        }
        override fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit) {
            enableListener = listener
        }
        override fun release() {
            released = true
            enabledState = false
        }
        fun simulateControlChanged(granted: Boolean) {
            controlState = granted
            controlListener?.invoke(granted)
        }
    }

    @Test
    fun pauseResumeAndSeek_preserveExactPositionWithoutRestartingAtZero() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sink = FakeOutputSink()
        val engine = AndroidAudioDspEngine(context, { null }, AudioOutputSinkFactory { _, _, _ -> sink })
        val trackA = AudioTrack(id = "a", title = "Track A", artist = "Artist", durationMs = 180_000L, uriString = "content://test/a", mimeType = "audio/mpeg")
        val trackB = AudioTrack(id = "b", title = "Track B", artist = "Artist", durationMs = 120_000L, uriString = "content://test/b", mimeType = "audio/mpeg")

        // Prepare track A (error callback fires in JVM because content:// doesn't exist, which is expected here;
        // verify position seek / pause / resume contract directly)
        engine.seekTo(42_500L)
        assertEquals(42_500L, engine.getCurrentPositionMs())
        assertEquals(42_500L, engine.getPendingSeekMsForTest())

        // Simulate track loaded & active then seek + pause + resume
        engine.prepareAndPlayTrack(trackA, {}, {}, {})
        Thread.sleep(30L)
        engine.seekTo(65_000L)
        engine.pauseFilePlayback()
        assertEquals(65_000L, engine.getPausedPositionMsForTest())

        // Resume MUST restore pendingSeekMs to pausedPositionMs (65_000L), NOT 0L
        assertTrue(engine.resumeFilePlayback())
        assertEquals(65_000L, engine.getPendingSeekMsForTest())

        // Seeking while paused also updates resume target
        engine.pauseFilePlayback()
        engine.seekTo(91_200L)
        assertTrue(engine.resumeFilePlayback())
        assertEquals(91_200L, engine.getPendingSeekMsForTest())

        // Switching to Track B resets position cleanly to 0L
        engine.prepareAndPlayTrack(trackB, {}, {}, {})
        assertEquals(0L, engine.getPausedPositionMsForTest())
        assertEquals(0L, engine.getCurrentPositionMs())
        assertEquals(-1L, engine.getPendingSeekMsForTest())

        // Stopping resets track and emits WAITING FOR AUDIO INPUT
        engine.stopFilePlayback()
        assertFalse(engine.hasActiveTrack(trackB.uriString))
        assertEquals(0L, engine.getCurrentPositionMs())
        assertFalse(engine.analyzerSnapshot.value.hasAudioSignal)
        assertEquals("WAITING FOR AUDIO INPUT", engine.analyzerSnapshot.value.statusText)

        engine.release()
    }

    @Test
    fun rapidEngineRestarts_neverAllowConcurrentAudioWorkerThreads() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activeSinks = AtomicInteger(0)
        val maxConcurrentSinks = AtomicInteger(0)
        val releasedCount = AtomicInteger(0)

        val engine = AndroidAudioDspEngine(
            context = context,
            deviceLookup = { null },
            sinkFactory = AudioOutputSinkFactory { _, _, _ ->
                val cur = activeSinks.incrementAndGet()
                maxConcurrentSinks.accumulateAndGet(cur, ::maxOf)
                object : AudioOutputSink {
                    override val actualBufferSizeFrames: Int = 256
                    override fun setPreferredDevice(device: AudioDeviceInfo?) {}
                    override fun play() {}
                    override fun writeFloat(buffer: FloatArray, offset: Int, count: Int): Int {
                        Thread.sleep(4L)
                        return count
                    }
                    override fun stopAndRelease() {
                        activeSinks.decrementAndGet()
                        releasedCount.incrementAndGet()
                    }
                }
            }
        )

        engine.setSignalGeneratorMode(SignalGeneratorMode.SINE_440)
        Thread.sleep(25L)
        engine.applyDspConfiguration(DspConfiguration(sampleRateHz = 44100, bufferSizeFrames = 512))
        Thread.sleep(20L)
        engine.setSignalGeneratorMode(SignalGeneratorMode.SINE_1K)
        Thread.sleep(20L)
        engine.applyDspConfiguration(DspConfiguration(sampleRateHz = 48000, bufferSizeFrames = 256))
        Thread.sleep(25L)
        engine.shutdownEngine()

        assertTrue("Expected only 1 active worker sink at any time, saw ${maxConcurrentSinks.get()}", maxConcurrentSinks.get() <= 1)
        assertEquals(0, engine.getActiveWorkerCountForTest())
        assertTrue("Expected sinks to be released on shutdown", releasedCount.get() >= 1)
    }

    @Test
    fun audioTrackDeadObjectAndCreationFailure_reportErrorAndCleanUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Case 1: write() returns ERROR_DEAD_OBJECT (-6) -> EngineConnectionState.ERROR & sink released
        val deadSink = FakeOutputSink(
            writeBehavior = { _, _ -> AndroidAudioTrack.ERROR_DEAD_OBJECT }
        )
        val engineDead = AndroidAudioDspEngine(context, { null }, AudioOutputSinkFactory { _, _, _ -> deadSink })
        engineDead.setSignalGeneratorMode(SignalGeneratorMode.SINE_440)
        Thread.sleep(80L)

        assertEquals(EngineConnectionState.ERROR, engineDead.engineStatus.value.connectionState)
        assertTrue(engineDead.engineStatus.value.statusMessage.contains("ERROR_DEAD_OBJECT"))
        assertTrue("AudioOutputSink must be released on ERROR_DEAD_OBJECT", deadSink.released.get())
        assertFalse(engineDead.analyzerSnapshot.value.hasAudioSignal)
        engineDead.release()

        // Case 2: AudioTrack creation throws UnsupportedOperationException -> ERROR state, no crash
        val engineCreateFail = AndroidAudioDspEngine(
            context = context,
            deviceLookup = { null },
            sinkFactory = AudioOutputSinkFactory { _, _, _ ->
                throw UnsupportedOperationException("Simulated 96kHz AudioTrack failure")
            }
        )
        engineCreateFail.setSignalGeneratorMode(SignalGeneratorMode.PINK_NOISE)
        Thread.sleep(60L)

        assertEquals(EngineConnectionState.ERROR, engineCreateFail.engineStatus.value.connectionState)
        assertTrue(engineCreateFail.engineStatus.value.statusMessage.contains("96kHz"))
        assertEquals(0, engineCreateFail.getActiveWorkerCountForTest())
        engineCreateFail.release()
    }

    @Test
    fun audioTrackPartialWrite_completesRemainingSamplesCleanly() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val writeCalls = AtomicInteger(0)
        val partialSink = FakeOutputSink(
            actualBufferSizeFrames = 256,
            writeBehavior = { _, count ->
                writeCalls.incrementAndGet()
                // Return at most half of requested floats per write to exercise partial-write loop
                (count / 2).coerceAtLeast(1)
            }
        )
        val engine = AndroidAudioDspEngine(context, { null }, AudioOutputSinkFactory { _, _, _ -> partialSink })
        engine.setSignalGeneratorMode(SignalGeneratorMode.SINE_1K)
        Thread.sleep(50L)
        engine.shutdownEngine()

        assertTrue("Expected partial writes to loop multiple times", writeCalls.get() >= 2)
        assertTrue("Expected non-zero samples written", partialSink.totalFloatsWritten.get() > 0)
        assertTrue(partialSink.released.get())
    }

    @Test
    fun globalAudioEffectController_verifiesHasControlAndHandlesControlLossSafely() {
        val fakeEq = FakeSessionEqualizer(initialControl = false, enableReturnCode = AudioEffect.SUCCESS)
        val controller = GlobalAudioEffectController(SessionEqualizerFactory { fakeEq })

        // Initially disabled
        assertEquals(GlobalEqState.OFF, controller.snapshot.value.state)

        // Enable while OS / another app owns Session 0 (hasControl == false)
        controller.setGlobalEqEnabled(true, ParametricEqParameters(), GraphicEqParameters())
        assertEquals(GlobalEqState.NO_CONTROL, controller.snapshot.value.state)
        assertFalse(controller.snapshot.value.hasControl)

        // OS grants control later via OnControlStatusChangeListener
        fakeEq.simulateControlChanged(true)
        assertEquals(GlobalEqState.CONTROL_ACTIVE, controller.snapshot.value.state)
        assertTrue(controller.snapshot.value.hasControl)

        // Disable releases hardware effect cleanly
        controller.setGlobalEqEnabled(false)
        assertEquals(GlobalEqState.OFF, controller.snapshot.value.state)
        assertTrue(fakeEq.released)

        // Unsupported / error code handling
        val failingController = GlobalAudioEffectController(SessionEqualizerFactory {
            throw IllegalStateException("Session 0 disabled by OEM")
        })
        failingController.setGlobalEqEnabled(true)
        assertEquals(GlobalEqState.UNSUPPORTED, failingController.snapshot.value.state)
        assertFalse(failingController.snapshot.value.hasControl)
    }

    @Test
    fun globalAudioEffectController_tracksExternalSessionsAndPreservesThemAcrossToggle() {
        val handlesBySession = mutableMapOf<Int, MutableList<FakeSessionAudioEffect>>()
        val controller = GlobalAudioEffectController(SessionAudioEffectFactory { sessionId ->
            FakeSessionAudioEffect(initialControl = false).also { fake ->
                handlesBySession.getOrPut(sessionId) { mutableListOf() }.add(fake)
            }
        })

        controller.onAudioSessionOpened(42)
        controller.onAudioSessionOpened(42) // duplicate OPEN must not duplicate the tracked session
        assertEquals(1, controller.snapshot.value.activeSessionCount)

        controller.setGlobalEqEnabled(true)
        val firstExternalHandle = handlesBySession.getValue(42).single()
        assertFalse(firstExternalHandle.released)
        assertEquals(GlobalEqState.NO_CONTROL, controller.snapshot.value.state)

        firstExternalHandle.simulateControlChanged(true)
        assertEquals(GlobalEqState.CONTROL_ACTIVE, controller.snapshot.value.state)
        assertTrue(firstExternalHandle.applyCount > 0)

        // Disabling releases effect objects but must not forget the still-open player session.
        controller.setGlobalEqEnabled(false)
        assertTrue(firstExternalHandle.released)
        assertEquals(1, controller.snapshot.value.activeSessionCount)

        // Re-enabling recreates an effect for the still-open session without waiting for another OPEN.
        controller.setGlobalEqEnabled(true)
        assertEquals(2, handlesBySession.getValue(42).size)
        val recreatedHandle = handlesBySession.getValue(42).last()
        assertFalse(recreatedHandle.released)
        assertEquals(1, controller.snapshot.value.activeSessionCount)

        controller.onAudioSessionClosed(42)
        assertTrue(recreatedHandle.released)
        assertEquals(0, controller.snapshot.value.activeSessionCount)
        controller.release()
    }

    @Test
    fun convertFloatToPcm16_clampsAndScalesCleanlyFor16BitFallbackDevices() {
        val input = floatArrayOf(0f, -1.5f, 0f, 1.5f, 0.5f, -0.5f)
        val out = ShortArray(4)
        convertFloatToPcm16(src = input, srcOffset = 1, dst = out, count = 4)

        assertEquals((-32767).toShort(), out[0])
        assertEquals(0.toShort(), out[1])
        assertEquals(32767.toShort(), out[2])
        assertEquals(16383.toShort(), out[3])
    }

    @Test
    fun engineRecoversFromErrorToConnectedWhenSinkOpensSuccessfully() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val failNext = AtomicBoolean(true)
        val engine = AndroidAudioDspEngine(
            context = context,
            deviceLookup = { null },
            sinkFactory = AudioOutputSinkFactory { sr, _, _ ->
                if (failNext.get()) {
                    throw UnsupportedOperationException("Simulated temporary device failure")
                }
                FakeOutputSink(actualBufferSizeFrames = 256)
            }
        )

        engine.setSignalGeneratorMode(SignalGeneratorMode.SINE_440)
        Thread.sleep(60L)
        assertEquals(EngineConnectionState.ERROR, engine.engineStatus.value.connectionState)

        // Subsequent start succeeds and must clear prior ERROR state back to CONNECTED
        failNext.set(false)
        engine.setSignalGeneratorMode(SignalGeneratorMode.SINE_1K)
        Thread.sleep(60L)
        assertEquals(EngineConnectionState.CONNECTED, engine.engineStatus.value.connectionState)

        engine.release()
    }

    @Test
    fun globalAudioEffectController_syncConsoleStateAppliesMasterGainDynamicsInputGainAndEq() {
        var controlGranted = false
        var effectEnabled = false
        var syncCalls = 0
        var lastMasterVolDb = 0f
        var lastInputGainDb = 0f
        var lastFxSlotsCount = 0
        var controlListener: ((Boolean) -> Unit)? = null

        val fakeDynamicsHandle = object : SessionAudioEffectHandle {
            override val backendLabel: String = "31-Band EQ + Comp + Limiter + Gain"
            override val bandCount: Int = 31
            override fun hasControl(): Boolean = controlGranted
            override fun getEnabled(): Boolean = effectEnabled
            override fun setEnabled(enabled: Boolean): Int {
                effectEnabled = enabled
                return AudioEffect.SUCCESS
            }

            override fun applyConsoleState(
                peq: ParametricEqParameters,
                geq: GraphicEqParameters,
                fxSlots: List<FxSlotParameters>,
                master: MasterMixerParameters,
                dspConfig: DspConfiguration
            ) {
                syncCalls++
                lastMasterVolDb = master.masterVolumeDb
                lastInputGainDb = dspConfig.inputGainDb
                lastFxSlotsCount = fxSlots.size
            }

            override fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit) {
                controlListener = listener
            }

            override fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit) {}
            override fun release() {
                effectEnabled = false
            }
        }

        val controller = GlobalAudioEffectController(SessionAudioEffectFactory { fakeDynamicsHandle })
        val slots = FxLibrary.createDefault8Slots()
        controller.setGlobalEqEnabled(
            enabled = true,
            peq = ParametricEqParameters(),
            geq = GraphicEqParameters(),
            fxSlots = slots,
            master = MasterMixerParameters(masterVolumeDb = -6f),
            dspConfig = DspConfiguration(inputGainDb = 3f)
        )

        // While hasControl() == false, applyConsoleState must NOT be called and state must be NO_CONTROL
        assertEquals(GlobalEqState.NO_CONTROL, controller.snapshot.value.state)
        assertEquals(0, syncCalls)

        // Once control is granted, full console state applies automatically and subsequent syncs propagate
        controlGranted = true
        controlListener?.invoke(true)
        assertEquals(GlobalEqState.CONTROL_ACTIVE, controller.snapshot.value.state)
        assertEquals(31, controller.snapshot.value.bandCount)
        assertEquals(1, syncCalls)
        assertEquals(-6f, lastMasterVolDb, 0.01f)
        assertEquals(3f, lastInputGainDb, 0.01f)
        assertEquals(8, lastFxSlotsCount)

        controller.syncConsoleState(
            master = MasterMixerParameters(masterVolumeDb = -12f, muted = true),
            dspConfig = DspConfiguration(inputGainDb = -4.5f)
        )
        assertEquals(2, syncCalls)
        assertEquals(-12f, lastMasterVolDb, 0.01f)
        assertEquals(-4.5f, lastInputGainDb, 0.01f)

        controller.release()
    }
}
