package com.example.audio.engine

import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.ParametricEqParameters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

enum class GlobalEqState(val label: String) {
    OFF("DISABLED (LOCAL DSP ONLY)"),
    CONTROL_ACTIVE("SESSION 0 CONTROL ACTIVE"),
    NO_CONTROL("NO CONTROL (OS / OTHER APP)"),
    UNSUPPORTED("UNSUPPORTED / ERROR")
}

data class GlobalEqSnapshot(
    val requestedEnabled: Boolean = false,
    val state: GlobalEqState = GlobalEqState.OFF,
    val hasControl: Boolean = false,
    val effectEnabled: Boolean = false,
    val bandCount: Int = 0,
    val statusMessage: String = "External Audio EQ disabled — Local Float32 DSP unaffected"
)

/**
 * Wrapper around Android [Equalizer] so Session 0 control checks (`hasControl()`,
 * `OnControlStatusChangeListener`, `OnEnableStatusChangeListener`, error codes, and cleanup)
 * are cleanly testable without hardware audio drivers.
 */
interface SessionEqualizerHandle {
    val numberOfBands: Short
    val minLevelMb: Short
    val maxLevelMb: Short
    fun hasControl(): Boolean
    fun getEnabled(): Boolean
    fun setEnabled(enabled: Boolean): Int
    fun getCenterFreqHz(band: Short): Float
    fun setBandLevel(band: Short, levelMb: Short)
    fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit)
    fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit)
    fun release()
}

fun interface SessionEqualizerFactory {
    fun createSessionZeroEqualizer(): SessionEqualizerHandle
}

private class AndroidSessionEqualizerHandle : SessionEqualizerHandle {
    private val eq = Equalizer(0, 0)
    private val range: ShortArray = eq.bandLevelRange

    override val numberOfBands: Short get() = eq.numberOfBands
    override val minLevelMb: Short get() = range.getOrElse(0) { -1500 }
    override val maxLevelMb: Short get() = range.getOrElse(1) { 1500 }

    override fun hasControl(): Boolean = runCatching { eq.hasControl() }.getOrDefault(false)
    override fun getEnabled(): Boolean = runCatching { eq.enabled }.getOrDefault(false)
    override fun setEnabled(enabled: Boolean): Int = eq.setEnabled(enabled)
    override fun getCenterFreqHz(band: Short): Float = eq.getCenterFreq(band) / 1000f
    override fun setBandLevel(band: Short, levelMb: Short) = eq.setBandLevel(band, levelMb)

    override fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit) {
        eq.setControlStatusListener(AudioEffect.OnControlStatusChangeListener { _, controlGranted ->
            listener(controlGranted)
        })
    }

    override fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit) {
        eq.setEnableStatusListener(AudioEffect.OnEnableStatusChangeListener { _, enabled ->
            listener(enabled)
        })
    }

    override fun release() {
        runCatching { eq.setControlStatusListener(null as AudioEffect.OnControlStatusChangeListener?) }
        runCatching { eq.setEnableStatusListener(null as AudioEffect.OnEnableStatusChangeListener?) }
        runCatching { eq.enabled = false }
        runCatching { eq.release() }
    }
}

/**
 * Manages optional Android AudioEffect Session 0 (Global Output Mix) EQ separately from
 * the app's Local Float32 DSP Engine.
 *
 * Strictly checks `hasControl()`, `OnControlStatusChangeListener`, and enable status before
 * reporting active control, and never claims guaranteed system-wide DSP if Android/OEM blocks
 * Session 0 or another app owns audio effect control.
 */
class GlobalAudioEffectController(
    private val factory: SessionEqualizerFactory = SessionEqualizerFactory { AndroidSessionEqualizerHandle() }
) {
    private val lock = Any()
    private var handle: SessionEqualizerHandle? = null
    private var requestedEnabled = false
    private var lastPeq = ParametricEqParameters()
    private var lastGeq = GraphicEqParameters()

    private val _snapshot = MutableStateFlow(GlobalEqSnapshot())
    val snapshot: StateFlow<GlobalEqSnapshot> = _snapshot.asStateFlow()

    fun setGlobalEqEnabled(
        enabled: Boolean,
        peq: ParametricEqParameters = lastPeq,
        geq: GraphicEqParameters = lastGeq
    ) {
        synchronized(lock) {
            lastPeq = peq
            lastGeq = geq
            requestedEnabled = enabled

            if (!enabled) {
                releaseHandleLocked()
                _snapshot.value = GlobalEqSnapshot(
                    requestedEnabled = false,
                    state = GlobalEqState.OFF,
                    hasControl = false,
                    effectEnabled = false,
                    bandCount = 0,
                    statusMessage = "External Audio EQ disabled — Local Float32 DSP unaffected"
                )
                return
            }

            try {
                releaseHandleLocked()
                val eq = factory.createSessionZeroEqualizer()
                handle = eq

                eq.setControlStatusListener { controlGranted ->
                    synchronized(lock) {
                        if (!requestedEnabled || handle !== eq) return@synchronized
                        if (controlGranted) {
                            runCatching { applyEqCurveLocked(eq, lastPeq, lastGeq) }
                        }
                        refreshSnapshotLocked(eq, errorOverride = null)
                    }
                }

                eq.setEnableStatusListener { isEnabled ->
                    synchronized(lock) {
                        if (!requestedEnabled || handle !== eq) return@synchronized
                        refreshSnapshotLocked(
                            eq,
                            errorOverride = if (!isEnabled && requestedEnabled) {
                                "External AudioEffect disabled by Android OS or device"
                            } else null
                        )
                    }
                }

                val controlBeforeEnable = eq.hasControl()
                val enableCode = eq.setEnabled(true)
                if (enableCode != AudioEffect.SUCCESS) {
                    val codeLabel = when (enableCode) {
                        AudioEffect.ERROR_INVALID_OPERATION -> "ERROR_INVALID_OPERATION"
                        AudioEffect.ERROR_BAD_VALUE -> "ERROR_BAD_VALUE"
                        AudioEffect.ERROR_DEAD_OBJECT -> "ERROR_DEAD_OBJECT"
                        else -> "code=$enableCode"
                    }
                    releaseHandleLocked()
                    _snapshot.value = GlobalEqSnapshot(
                        requestedEnabled = true,
                        state = if (!controlBeforeEnable) GlobalEqState.NO_CONTROL else GlobalEqState.UNSUPPORTED,
                        hasControl = false,
                        effectEnabled = false,
                        bandCount = 0,
                        statusMessage = if (!controlBeforeEnable) {
                            "No Global Control ($codeLabel) — Blocked by OS or another EQ app"
                        } else {
                            "Android Session 0 Equalizer failed ($codeLabel)"
                        }
                    )
                    return
                }

                if (eq.hasControl() && eq.getEnabled()) {
                    applyEqCurveLocked(eq, peq, geq)
                }
                refreshSnapshotLocked(eq, errorOverride = null)
            } catch (t: Throwable) {
                releaseHandleLocked()
                _snapshot.value = GlobalEqSnapshot(
                    requestedEnabled = true,
                    state = GlobalEqState.UNSUPPORTED,
                    hasControl = false,
                    effectEnabled = false,
                    bandCount = 0,
                    statusMessage = "Global AudioEffect unavailable: ${t.message ?: t::class.simpleName}"
                )
            }
        }
    }

    fun syncConsoleEq(peq: ParametricEqParameters, geq: GraphicEqParameters) {
        synchronized(lock) {
            lastPeq = peq
            lastGeq = geq
            val eq = handle ?: return
            if (!requestedEnabled) return
            try {
                if (eq.hasControl() && eq.getEnabled()) {
                    applyEqCurveLocked(eq, peq, geq)
                }
                refreshSnapshotLocked(eq, errorOverride = null)
            } catch (t: Throwable) {
                releaseHandleLocked()
                _snapshot.value = GlobalEqSnapshot(
                    requestedEnabled = requestedEnabled,
                    state = GlobalEqState.UNSUPPORTED,
                    hasControl = false,
                    effectEnabled = false,
                    bandCount = 0,
                    statusMessage = "External EQ lost session: ${t.message ?: "Error"}"
                )
            }
        }
    }

    fun release() {
        synchronized(lock) {
            requestedEnabled = false
            releaseHandleLocked()
            _snapshot.value = GlobalEqSnapshot()
        }
    }

    private fun releaseHandleLocked() {
        handle?.let { runCatching { it.release() } }
        handle = null
    }

    private fun applyEqCurveLocked(
        eq: SessionEqualizerHandle,
        peq: ParametricEqParameters,
        geq: GraphicEqParameters
    ) {
        val bands = eq.numberOfBands.toInt()
        val minMb = eq.minLevelMb.toInt()
        val maxMb = eq.maxLevelMb.toInt()
        for (b in 0 until bands) {
            val bandIdx = b.toShort()
            val freqHz = eq.getCenterFreqHz(bandIdx)
            val peqDb = if (peq.bypassed) 0f else EqMath.computeCombinedMagnitudeDb(freqHz, peq)
            val geqDb = if (geq.bypassed) 0f else interpolateGeqDb(freqHz, geq.bandGainsDb)
            val totalMb = ((peqDb + geqDb) * 100f).roundToInt().coerceIn(minMb, maxMb)
            eq.setBandLevel(bandIdx, totalMb.toShort())
        }
    }

    private fun interpolateGeqDb(freqHz: Float, gains: List<Float>): Float {
        val freqs = GraphicEqParameters.ISO_31_FREQUENCIES_HZ
        if (gains.size < freqs.size) return 0f
        if (freqHz <= freqs.first()) return gains.first()
        if (freqHz >= freqs.last()) return gains.last()
        for (i in 0 until freqs.lastIndex) {
            val f0 = freqs[i]
            val f1 = freqs[i + 1]
            if (freqHz in f0..f1) {
                val frac = (freqHz - f0) / (f1 - f0).coerceAtLeast(1f)
                return gains[i] * (1f - frac) + gains[i + 1] * frac
            }
        }
        return 0f
    }

    private fun refreshSnapshotLocked(eq: SessionEqualizerHandle, errorOverride: String?) {
        val hasControl = eq.hasControl()
        val enabled = eq.getEnabled()
        val bands = eq.numberOfBands.toInt()

        val state: GlobalEqState
        val msg: String
        when {
            !hasControl -> {
                state = GlobalEqState.NO_CONTROL
                msg = "Attached (Session 0), but hasControl() is FALSE — OS/OEM or another app owns EQ control"
            }
            !enabled -> {
                state = GlobalEqState.UNSUPPORTED
                msg = errorOverride ?: "Session 0 control present, but AudioEffect reports disabled"
            }
            else -> {
                state = GlobalEqState.CONTROL_ACTIVE
                msg = "Experimental Session 0 (${bands}-Band Hardware EQ) active • Test with external apps on real device"
            }
        }

        _snapshot.value = GlobalEqSnapshot(
            requestedEnabled = requestedEnabled,
            state = state,
            hasControl = hasControl,
            effectEnabled = enabled,
            bandCount = bands,
            statusMessage = msg
        )
    }
}
