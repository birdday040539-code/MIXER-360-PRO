package com.example.audio.engine

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import androidx.annotation.RequiresApi
import com.example.audio.models.BassEnhancerParams
import com.example.audio.models.DspConfiguration
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.FxType
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.ParametricEqParameters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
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
    val statusMessage: String = "External Audio DSP disabled — Local Float32 DSP unaffected"
)

/**
 * Unified abstraction over Android Session 0 audio effects:
 * - API 28+ [DynamicsProcessing] (31-Band EQ + Multi-Band Compressor + Master Gain + Limiter)
 * - Fallback [Equalizer] (5-band hardware EQ) for older devices or restricted HALs
 */
interface SessionAudioEffectHandle {
    val backendLabel: String
    val bandCount: Int
    fun hasControl(): Boolean
    fun getEnabled(): Boolean
    fun setEnabled(enabled: Boolean): Int
    fun applyConsoleState(
        peq: ParametricEqParameters,
        geq: GraphicEqParameters,
        fxSlots: List<FxSlotParameters>,
        master: MasterMixerParameters,
        dspConfig: DspConfiguration
    )
    fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit)
    fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit)
    fun release()
}

// Backwards-compatible test handle for 5-band Equalizer unit tests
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

fun interface SessionAudioEffectFactory {
    fun createSessionZeroEffect(): SessionAudioEffectHandle
}

private class EqualizerEffectAdapter(
    private val eq: SessionEqualizerHandle
) : SessionAudioEffectHandle {
    override val backendLabel: String = "${eq.numberOfBands}-Band Hardware EQ"
    override val bandCount: Int get() = eq.numberOfBands.toInt()
    override fun hasControl(): Boolean = eq.hasControl()
    override fun getEnabled(): Boolean = eq.getEnabled()
    override fun setEnabled(enabled: Boolean): Int = eq.setEnabled(enabled)
    override fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit) =
        eq.setControlStatusListener(listener)
    override fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit) =
        eq.setEnableStatusListener(listener)
    override fun release() = eq.release()

    override fun applyConsoleState(
        peq: ParametricEqParameters,
        geq: GraphicEqParameters,
        fxSlots: List<FxSlotParameters>,
        master: MasterMixerParameters,
        dspConfig: DspConfiguration
    ) {
        val bands = eq.numberOfBands.toInt()
        val minMb = eq.minLevelMb.toInt()
        val maxMb = eq.maxLevelMb.toInt()
        for (b in 0 until bands) {
            val bandIdx = b.toShort()
            val freqHz = eq.getCenterFreqHz(bandIdx)
            val eqDb = if (master.masterBypass) 0f else {
                val peqDb = if (peq.bypassed) 0f else EqMath.computeCombinedMagnitudeDb(freqHz, peq)
                val geqDb = if (geq.bypassed) 0f else interpolateGeqDb(freqHz, geq.bandGainsDb)
                val bassDb = if (master.bassEnhancer.enabled) computeBassCurveDb(freqHz, master.bassEnhancer) else 0f
                peqDb + geqDb + bassDb
            }
            val totalMb = (eqDb * 100f).roundToInt().coerceIn(minMb, maxMb)
            eq.setBandLevel(bandIdx, totalMb.toShort())
        }
    }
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

@RequiresApi(Build.VERSION_CODES.P)
private class AndroidSessionDynamicsHandle : SessionAudioEffectHandle {
    private val isoFreqs = GraphicEqParameters.ISO_31_FREQUENCIES_HZ
    private val bassPostFreqs = floatArrayOf(32f, 48f, 64f, 85f, 110f, 150f)
    private val dp: DynamicsProcessing

    init {
        val cfg = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,
            true,
            isoFreqs.size,
            true,
            3,
            true,
            bassPostFreqs.size,
            true
        )
            .setPreferredFrameDuration(10f)
            .build()

        // Configure 31-band Pre-EQ center cutoffs
        for (i in isoFreqs.indices) {
            cfg.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, isoFreqs[i], 0f))
        }
        // Configure 6-band Post-EQ dedicated to Sub-Bass & Harmonic Punch
        for (i in bassPostFreqs.indices) {
            cfg.setPostEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bassPostFreqs[i], 0f))
        }
        // Configure 3-band MBC (Low / Mid / High)
        cfg.setMbcBandAllChannelsTo(
            0,
            DynamicsProcessing.MbcBand(false, 180f, 10f, 120f, 3f, -14f, 3f, -80f, 1f, 0f, 0f)
        )
        cfg.setMbcBandAllChannelsTo(
            1,
            DynamicsProcessing.MbcBand(false, 3200f, 10f, 120f, 3f, -16f, 3f, -80f, 1f, 0f, 0f)
        )
        cfg.setMbcBandAllChannelsTo(
            2,
            DynamicsProcessing.MbcBand(false, 20000f, 8f, 100f, 3.5f, -18f, 3f, -80f, 1f, 0f, 0f)
        )
        dp = DynamicsProcessing(0, 0, cfg)
    }

    override val backendLabel: String = "31-Band EQ + Bass Engine + Comp + Limiter"
    override val bandCount: Int = isoFreqs.size

    override fun hasControl(): Boolean = runCatching { dp.hasControl() }.getOrDefault(false)
    override fun getEnabled(): Boolean = runCatching { dp.enabled }.getOrDefault(false)
    override fun setEnabled(enabled: Boolean): Int = dp.setEnabled(enabled)

    override fun applyConsoleState(
        peq: ParametricEqParameters,
        geq: GraphicEqParameters,
        fxSlots: List<FxSlotParameters>,
        master: MasterMixerParameters,
        dspConfig: DspConfiguration
    ) {
        // 1. Per-Channel Input Gain + Master Fader + Dim + Mute + L/R Balance & Separation
        val sep = master.stereoSeparation
        val baseInputGainDb = if (master.masterBypass) {
            0f
        } else {
            dspConfig.inputGainDb + master.masterVolumeDb + if (master.dimEnabled) -20f else 0f
        }
        val bal = master.balance.coerceIn(-1f, 1f)
        val panL = if (bal > 0f) (1f - bal) else 1f
        val panR = if (bal < 0f) (1f + bal) else 1f
        val panLDb = if (panL <= 0.0001f) -80f else (20.0 * log10(panL.toDouble())).toFloat()
        val panRDb = if (panR <= 0.0001f) -80f else (20.0 * log10(panR.toDouble())).toFloat()

        val leftGainDb = when {
            master.muted || sep.leftMuted -> -80f
            master.masterBypass -> 0f
            else -> (baseInputGainDb + panLDb + sep.leftGainDb.coerceIn(-24f, 6f)).coerceIn(-80f, 18f)
        }
        val rightGainDb = when {
            master.muted || sep.rightMuted -> -80f
            master.masterBypass -> 0f
            else -> (baseInputGainDb + panRDb + sep.rightGainDb.coerceIn(-24f, 6f)).coerceIn(-80f, 18f)
        }
        val chCount = runCatching { dp.channelCount }.getOrDefault(2)
        if (chCount >= 2) {
            dp.setInputGainbyChannel(0, leftGainDb)
            dp.setInputGainbyChannel(1, rightGainDb)
        } else {
            dp.setInputGainAllChannelsTo(max(leftGainDb, rightGainDb))
        }

        // 2. 31-Band Pre-EQ (combines 4-Band PEQ + HPF/LPF + 31-Band GEQ)
        for (i in isoFreqs.indices) {
            val freqHz = isoFreqs[i]
            val totalDb = if (master.masterBypass) 0f else {
                val peqDb = if (peq.bypassed) 0f else EqMath.computeCombinedMagnitudeDb(freqHz, peq)
                val geqDb = if (geq.bypassed) 0f else geq.bandGainsDb.getOrElse(i) { 0f }
                (peqDb + geqDb).coerceIn(-24f, 24f)
            }
            dp.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, freqHz, totalDb))
        }

        // 3. 3-Band Multi-Band Compressor (combines FX Multiband / FX Comp + Master Bus Comp + Bass Punch)
        val mbSlot = fxSlots.firstOrNull { it.enabled && it.fxType == FxType.MULTIBAND_DYNAMICS }
        val fxCompSlot = fxSlots.firstOrNull { it.enabled && it.fxType == FxType.COMPRESSOR }
        val masterComp = master.compressor
        val bass = master.bassEnhancer
        val bassActive = !master.masterBypass && bass.enabled
        val mbcActive = !master.masterBypass && (masterComp.enabled || mbSlot != null || fxCompSlot != null || bassActive)

        val mbParams = mbSlot?.currentParams().orEmpty()
        val fxCompParams = fxCompSlot?.currentParams().orEmpty()
        val lowX = (mbParams["lowXoverHz"] ?: 180f).coerceIn(60f, 500f)
        val highX = (mbParams["highXoverHz"] ?: 3200f).coerceIn(1000f, 8000f)

        val baseThresh = if (fxCompSlot != null) (fxCompParams["thresholdDb"] ?: -16f) else masterComp.thresholdDb
        val baseRatio = if (fxCompSlot != null) (fxCompParams["ratio"] ?: 4f) else masterComp.ratio
        val baseAttack = if (fxCompSlot != null) (fxCompParams["attackMs"] ?: 12f) else masterComp.attackMs
        val baseRelease = if (fxCompSlot != null) (fxCompParams["releaseMs"] ?: 140f) else masterComp.releaseMs
        val baseMakeup = if (masterComp.enabled) masterComp.makeupDb else 0f

        val lowThresh = if (mbSlot != null) (mbParams["lowCompDb"] ?: baseThresh) else baseThresh
        val midThresh = if (mbSlot != null) (mbParams["midCompDb"] ?: baseThresh) else baseThresh
        val highThresh = if (mbSlot != null) (mbParams["highCompDb"] ?: baseThresh) else baseThresh
        val bassLowPostGain = if (bassActive) (bass.punchPercent / 100f) * 3.5f else 0f
        val bassLowRatio = if (bassActive) (baseRatio + (bass.punchPercent / 100f) * 2.0f).coerceIn(1f, 20f) else baseRatio.coerceIn(1f, 20f)

        dp.setMbcBandAllChannelsTo(
            0,
            DynamicsProcessing.MbcBand(
                mbcActive, lowX, baseAttack.coerceIn(1f, 200f), baseRelease.coerceIn(10f, 1000f),
                bassLowRatio, lowThresh.coerceIn(-60f, 0f), 3f, -80f, 1f, 0f, (baseMakeup + bassLowPostGain).coerceIn(-12f, 12f)
            )
        )
        dp.setMbcBandAllChannelsTo(
            1,
            DynamicsProcessing.MbcBand(
                mbcActive, highX, baseAttack.coerceIn(1f, 200f), baseRelease.coerceIn(10f, 1000f),
                baseRatio.coerceIn(1f, 20f), midThresh.coerceIn(-60f, 0f), 3f, -80f, 1f, 0f, baseMakeup
            )
        )
        dp.setMbcBandAllChannelsTo(
            2,
            DynamicsProcessing.MbcBand(
                mbcActive, 20000f, baseAttack.coerceIn(1f, 200f), baseRelease.coerceIn(10f, 1000f),
                baseRatio.coerceIn(1f, 200f).coerceAtMost(20f), highThresh.coerceIn(-60f, 0f), 3f, -80f, 1f, 0f, baseMakeup
            )
        )

        // 4. 6-Band Sub-Bass & Harmonic Punch Post-EQ
        for (i in bassPostFreqs.indices) {
            val f = bassPostFreqs[i]
            val gainDb = if (bassActive) computeBassCurveDb(f, bass).coerceIn(0f, 16f) else 0f
            dp.setPostEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, f, gainDb))
        }

        // 5. Master Brickwall Limiter
        val lim = master.limiter
        val limEnabled = !master.masterBypass && (lim.enabled || bassActive)
        dp.setLimiterAllChannelsTo(
            DynamicsProcessing.Limiter(
                true,
                limEnabled,
                0,
                1f,
                lim.releaseMs.coerceIn(10f, 500f),
                10f,
                lim.ceilingDb.coerceIn(-24f, 0f),
                0f
            )
        )
    }

    override fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit) {
        dp.setControlStatusListener(AudioEffect.OnControlStatusChangeListener { _, granted ->
            listener(granted)
        })
    }

    override fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit) {
        dp.setEnableStatusListener(AudioEffect.OnEnableStatusChangeListener { _, enabled ->
            listener(enabled)
        })
    }

    override fun release() {
        runCatching { dp.setControlStatusListener(null as AudioEffect.OnControlStatusChangeListener?) }
        runCatching { dp.setEnableStatusListener(null as AudioEffect.OnEnableStatusChangeListener?) }
        runCatching { dp.enabled = false }
        runCatching { dp.release() }
    }
}

/**
 * Manages optional Android AudioEffect Session 0 (Global Output Mix) separately from
 * the app's Local Float32 DSP Engine.
 *
 * Uses Android 9+ [DynamicsProcessing] (31-Band EQ + 3-Band Comp + Master Gain + Limiter)
 * when available, falling back to 5-band [Equalizer] on older OS versions or restricted HALs.
 * Strictly checks `hasControl()` and enable status before reporting active control.
 */
class GlobalAudioEffectController(
    private val effectFactory: SessionAudioEffectFactory = SessionAudioEffectFactory {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching<SessionAudioEffectHandle> { AndroidSessionDynamicsHandle() }
                .getOrElse { EqualizerEffectAdapter(AndroidSessionEqualizerHandle()) }
        } else {
            EqualizerEffectAdapter(AndroidSessionEqualizerHandle())
        }
    }
) {
    // Convenience constructor for Equalizer-specific unit tests
    constructor(equalizerFactory: SessionEqualizerFactory) : this(
        effectFactory = SessionAudioEffectFactory {
            EqualizerEffectAdapter(equalizerFactory.createSessionZeroEqualizer())
        }
    )

    private val lock = Any()
    private var handle: SessionAudioEffectHandle? = null
    private var requestedEnabled = false
    private var lastPeq = ParametricEqParameters()
    private var lastGeq = GraphicEqParameters()
    private var lastFxSlots = FxLibrary.createDefault8Slots()
    private var lastMaster = MasterMixerParameters()
    private var lastDspConfig = DspConfiguration()

    private val _snapshot = MutableStateFlow(GlobalEqSnapshot())
    val snapshot: StateFlow<GlobalEqSnapshot> = _snapshot.asStateFlow()

    fun setGlobalEqEnabled(
        enabled: Boolean,
        peq: ParametricEqParameters = lastPeq,
        geq: GraphicEqParameters = lastGeq,
        fxSlots: List<FxSlotParameters> = lastFxSlots,
        master: MasterMixerParameters = lastMaster,
        dspConfig: DspConfiguration = lastDspConfig
    ) {
        synchronized(lock) {
            lastPeq = peq
            lastGeq = geq
            lastFxSlots = fxSlots
            lastMaster = master
            lastDspConfig = dspConfig
            requestedEnabled = enabled

            if (!enabled) {
                releaseHandleLocked()
                _snapshot.value = GlobalEqSnapshot(
                    requestedEnabled = false,
                    state = GlobalEqState.OFF,
                    hasControl = false,
                    effectEnabled = false,
                    bandCount = 0,
                    statusMessage = "External Audio DSP disabled — Local Float32 DSP unaffected"
                )
                return
            }

            try {
                releaseHandleLocked()
                val effect = effectFactory.createSessionZeroEffect()
                handle = effect

                effect.setControlStatusListener { controlGranted ->
                    synchronized(lock) {
                        if (!requestedEnabled || handle !== effect) return@synchronized
                        if (controlGranted) {
                            runCatching {
                                effect.applyConsoleState(lastPeq, lastGeq, lastFxSlots, lastMaster, lastDspConfig)
                            }
                        }
                        refreshSnapshotLocked(effect, errorOverride = null)
                    }
                }

                effect.setEnableStatusListener { isEnabled ->
                    synchronized(lock) {
                        if (!requestedEnabled || handle !== effect) return@synchronized
                        refreshSnapshotLocked(
                            effect,
                            errorOverride = if (!isEnabled && requestedEnabled) {
                                "External AudioEffect disabled by Android OS or device"
                            } else null
                        )
                    }
                }

                val controlBeforeEnable = effect.hasControl()
                val enableCode = effect.setEnabled(true)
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
                            "Android Session 0 Effect failed ($codeLabel)"
                        }
                    )
                    return
                }

                if (effect.hasControl() && effect.getEnabled()) {
                    effect.applyConsoleState(peq, geq, fxSlots, master, dspConfig)
                }
                refreshSnapshotLocked(effect, errorOverride = null)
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

    fun syncConsoleState(
        peq: ParametricEqParameters = lastPeq,
        geq: GraphicEqParameters = lastGeq,
        fxSlots: List<FxSlotParameters> = lastFxSlots,
        master: MasterMixerParameters = lastMaster,
        dspConfig: DspConfiguration = lastDspConfig
    ) {
        synchronized(lock) {
            lastPeq = peq
            lastGeq = geq
            lastFxSlots = fxSlots
            lastMaster = master
            lastDspConfig = dspConfig
            val effect = handle ?: return
            if (!requestedEnabled) return
            try {
                if (effect.hasControl() && effect.getEnabled()) {
                    effect.applyConsoleState(peq, geq, fxSlots, master, dspConfig)
                }
                refreshSnapshotLocked(effect, errorOverride = null)
            } catch (t: Throwable) {
                releaseHandleLocked()
                _snapshot.value = GlobalEqSnapshot(
                    requestedEnabled = requestedEnabled,
                    state = GlobalEqState.UNSUPPORTED,
                    hasControl = false,
                    effectEnabled = false,
                    bandCount = 0,
                    statusMessage = "External DSP lost session: ${t.message ?: "Error"}"
                )
            }
        }
    }

    fun syncConsoleEq(peq: ParametricEqParameters, geq: GraphicEqParameters) {
        syncConsoleState(peq = peq, geq = geq)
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

    private fun refreshSnapshotLocked(effect: SessionAudioEffectHandle, errorOverride: String?) {
        val hasControl = effect.hasControl()
        val enabled = effect.getEnabled()
        val bands = effect.bandCount

        val state: GlobalEqState
        val msg: String
        when {
            !hasControl -> {
                state = GlobalEqState.NO_CONTROL
                msg = "Attached (Session 0), but hasControl() is FALSE — OS/OEM or another app owns control"
            }
            !enabled -> {
                state = GlobalEqState.UNSUPPORTED
                msg = errorOverride ?: "Session 0 control present, but AudioEffect reports disabled"
            }
            else -> {
                state = GlobalEqState.CONTROL_ACTIVE
                msg = "Session 0 Active (${effect.backendLabel}) • Note: Time FX (Reverb/Delay) require Local Audio"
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

private fun computeBassCurveDb(freqHz: Float, bass: BassEnhancerParams): Float {
    if (!bass.enabled || freqHz > 260f) return 0f
    val center = bass.centerFreqHz.coerceIn(35f, 110f)
    val octDist = ln((freqHz.coerceAtLeast(20f) / center).toDouble()) / ln(2.0)
    val bell = exp(-0.5 * (octDist / 0.85) * (octDist / 0.85)).toFloat()
    val subPart = (bass.subBoostDb.coerceIn(0f, 15f) + (bass.punchPercent / 100f) * 2.5f) * bell
    val harmonicFreq = center * 1.9f
    val harmOctDist = ln((freqHz.coerceAtLeast(20f) / harmonicFreq).toDouble()) / ln(2.0)
    val harmBell = exp(-0.5 * (harmOctDist / 0.70) * (harmOctDist / 0.70)).toFloat()
    val harmPart = (bass.harmonicDrivePercent / 100f) * 4.5f * harmBell
    return (subPart + harmPart).coerceIn(0f, 16f)
}
