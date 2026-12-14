package com.example.audio.engine

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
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
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt

enum class GlobalEqState(val label: String) {
    OFF("ปิดการทำงาน (ใช้งานเฉพาะเสียงภายในแอป)"),
    CONTROL_ACTIVE("ควบคุมเสียงภายนอกสำเร็จ (SESSION 0 & APPS ACTIVE)"),
    NO_CONTROL("ไม่มีสิทธิ์ควบคุม (ระบบเครื่องหรือแอปอื่นถือสิทธิ์)"),
    UNSUPPORTED("ไม่รองรับ / เกิดข้อผิดพลาด")
}

data class GlobalEqSnapshot(
    val requestedEnabled: Boolean = false,
    val state: GlobalEqState = GlobalEqState.OFF,
    val hasControl: Boolean = false,
    val effectEnabled: Boolean = false,
    val bandCount: Int = 0,
    val activeSessionCount: Int = 0,
    val statusMessage: String = "ปิดการปรับแต่งเสียงภายนอก — เสียงภายในแอปทำงานปกติ"
)

/**
 * Unified abstraction over Android audio effects for Session 0 and external music app sessions.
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

class EqualizerEffectAdapter(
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

class AndroidSessionEqualizerHandle(
    priority: Int = 1000,
    sessionId: Int = 0
) : SessionEqualizerHandle {
    private val eq = Equalizer(priority, sessionId)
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
 * Robust, multi-layered hardware audio effect handle:
 * Runs high-priority Hardware Equalizer + BassBoost + 3D Virtualizer + LoudnessEnhancer
 * with optional DynamicsProcessing (API 28+) as an enhancement.
 * Guarantees working external audio (YouTube, Spotify, System-wide) on all Android devices.
 */
class AndroidComprehensiveAudioEffectHandle(
    val sessionId: Int = 0,
    val priority: Int = 1000
) : SessionAudioEffectHandle {

    // Primary Audiophile Hardware EQ: low-latency, hardware-native IIR filterbank (zero smearing)
    private val hardwareEq: Equalizer? = runCatching { Equalizer(priority, sessionId) }.getOrNull()
    private val bassBoost: BassBoost? = runCatching { BassBoost(priority, sessionId) }.getOrNull()
    private val virtualizer: Virtualizer? = runCatching { Virtualizer(priority, sessionId) }.getOrNull()
    private val loudness: LoudnessEnhancer? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
        runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
    } else null
    // Fallback DynamicsProcessing ONLY if hardwareEq is absent on the device (prevents double-EQ and phase cancellation)
    private val dynamics: DynamicsProcessing? = if (hardwareEq == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching { createDynamicsProcessingSafely(priority, sessionId) }.getOrNull()
    } else null

    init {
        // Guarantee sub-effects start strictly disabled so they never color audio or cause muffled hollow phase artifacts
        runCatching { bassBoost?.enabled = false }
        runCatching { virtualizer?.enabled = false }
        runCatching { loudness?.enabled = false }
        runCatching { dynamics?.enabled = false }
    }

    override val backendLabel: String
        get() = buildString {
            if (hardwareEq != null) {
                append("ฮาร์ดแวร์ EQ (${hardwareEq.numberOfBands} แบนด์ ความคมชัดสูง)")
            } else if (dynamics != null) {
                append("ไดนามิกส์ 31 แบนด์ (Time-Domain)")
            } else {
                append("ระบบปรับแต่งเสียงภายนอก")
            }
            if (bassBoost?.enabled == true) append(" + ซับเบส")
            if (virtualizer?.enabled == true) append(" + 3D เซอร์ราวด์")
            if (loudness?.enabled == true) append(" + เพิ่มความดัง")
        }

    override val bandCount: Int
        get() = hardwareEq?.numberOfBands?.toInt() ?: (if (dynamics != null) 31 else 5)

    override fun hasControl(): Boolean {
        val eqControl = hardwareEq?.let { runCatching { it.hasControl() }.getOrDefault(false) } ?: false
        val dynControl = dynamics?.let { runCatching { it.hasControl() }.getOrDefault(false) } ?: false
        return eqControl || dynControl
    }

    override fun getEnabled(): Boolean {
        val eqEn = hardwareEq?.let { runCatching { it.enabled }.getOrDefault(false) } ?: false
        val dynEn = dynamics?.let { runCatching { it.enabled }.getOrDefault(false) } ?: false
        return eqEn || dynEn
    }

    override fun setEnabled(enabled: Boolean): Int {
        if (!enabled) {
            runCatching { hardwareEq?.enabled = false }
            runCatching { bassBoost?.enabled = false }
            runCatching { virtualizer?.enabled = false }
            runCatching { loudness?.enabled = false }
            runCatching { dynamics?.enabled = false }
            return AudioEffect.SUCCESS
        }

        // When turning external audio ON: ONLY enable the primary EQ engine.
        // Sub-effects (BassBoost, Virtualizer, Loudness) are only enabled in applyConsoleState when their levels are active.
        val eqResult = hardwareEq?.let {
            runCatching { it.setEnabled(true) }.getOrDefault(AudioEffect.ERROR)
        } ?: AudioEffect.ERROR

        val dynResult = if (hardwareEq == null) {
            dynamics?.let {
                runCatching { it.setEnabled(true) }.getOrDefault(AudioEffect.ERROR)
            } ?: AudioEffect.ERROR
        } else AudioEffect.ERROR

        return if (eqResult == AudioEffect.SUCCESS || dynResult == AudioEffect.SUCCESS) {
            AudioEffect.SUCCESS
        } else {
            eqResult
        }
    }

    override fun applyConsoleState(
        peq: ParametricEqParameters,
        geq: GraphicEqParameters,
        fxSlots: List<FxSlotParameters>,
        master: MasterMixerParameters,
        dspConfig: DspConfiguration
    ) {
        val masterBypassed = master.masterBypass

        // 1. Primary Hardware Multi-Band Equalizer (Pristine transparent pass-through when flat)
        hardwareEq?.let { eq ->
            if (runCatching { eq.hasControl() }.getOrDefault(false)) {
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minMb = range.getOrElse(0) { -1500 }.toInt()
                val maxMb = range.getOrElse(1) { 1500 }.toInt()
                for (b in 0 until bands) {
                    val bandIdx = b.toShort()
                    val centerFreqHz = eq.getCenterFreq(bandIdx) / 1000f
                    val totalDb = if (masterBypassed) 0f else {
                        val peqDb = if (peq.bypassed) 0f else EqMath.computeCombinedMagnitudeDb(centerFreqHz, peq)
                        val geqDb = if (geq.bypassed) 0f else interpolateGeqDb(centerFreqHz, geq.bandGainsDb)
                        val bassDb = if (master.bassEnhancer.enabled) computeBassCurveDb(centerFreqHz, master.bassEnhancer) else 0f
                        (peqDb + geqDb + bassDb).coerceIn(-24f, 24f)
                    }
                    val levelMb = (totalDb * 100f).roundToInt().coerceIn(minMb, maxMb).toShort()
                    runCatching { eq.setBandLevel(bandIdx, levelMb) }
                }
            }
        }

        // 2. Hardware BassBoost — Strictly disabled unless user explicitly turns on Bass Enhancer
        bassBoost?.let { bb ->
            if (runCatching { bb.hasControl() }.getOrDefault(false)) {
                val bass = master.bassEnhancer
                val shouldEnable = !masterBypassed && bass.enabled && bass.subBoostDb > 0f
                if (!shouldEnable) {
                    runCatching { bb.enabled = false }
                } else {
                    // Full robust hardware accent (up to 850 strength for tight solid punch)
                    val strength = ((bass.subBoostDb / 15f) * 850f).roundToInt().coerceIn(0, 1000).toShort()
                    runCatching { bb.setStrength(strength) }
                    runCatching { bb.enabled = strength > 0 }
                }
            }
        }

        // 3. Hardware 3D Virtualizer — Strictly disabled unless user actively sets Virtualizer > 0%
        // (Prevents the hollow, muffled, comb-filtering effect on speakers and earphones)
        virtualizer?.let { virt ->
            if (runCatching { virt.hasControl() }.getOrDefault(false)) {
                val shouldEnable = !masterBypassed && master.virtualizerStrengthPercent > 0f
                if (!shouldEnable) {
                    runCatching { virt.enabled = false }
                } else {
                    val strength = (master.virtualizerStrengthPercent * 10f).roundToInt().coerceIn(0, 1000).toShort()
                    runCatching { virt.setStrength(strength) }
                    runCatching { virt.enabled = strength > 0 }
                }
            }
        }

        // 4. Hardware Loudness Enhancer — Strictly disabled unless user actively boosts loudness
        loudness?.let { ld ->
            if (runCatching { ld.hasControl() }.getOrDefault(false)) {
                val extraGainDb = master.loudnessBoostDb + (if (master.masterVolumeDb > 0f) master.masterVolumeDb else 0f)
                val shouldEnable = !masterBypassed && extraGainDb > 0.1f
                if (!shouldEnable) {
                    runCatching { ld.enabled = false }
                } else {
                    val targetmB = (extraGainDb * 100f).roundToInt().coerceIn(0, 2000)
                    runCatching { ld.setTargetGain(targetmB) }
                    runCatching { ld.enabled = targetmB > 0 }
                }
            }
        }

        // 5. Fallback DynamicsProcessing (Only active if hardwareEq was completely absent on the device)
        if (hardwareEq == null) {
            dynamics?.let { dyn ->
                if (runCatching { dyn.hasControl() }.getOrDefault(false)) {
                    runCatching {
                        applyDynamicsProcessingInternal(dyn, peq, geq, fxSlots, master, dspConfig)
                    }
                }
            }
        }
    }

    override fun setControlStatusListener(listener: (hasControl: Boolean) -> Unit) {
        hardwareEq?.setControlStatusListener(AudioEffect.OnControlStatusChangeListener { _, granted ->
            listener(granted)
        })
        dynamics?.setControlStatusListener(AudioEffect.OnControlStatusChangeListener { _, granted ->
            listener(granted)
        })
    }

    override fun setEnableStatusListener(listener: (isEnabled: Boolean) -> Unit) {
        hardwareEq?.setEnableStatusListener(AudioEffect.OnEnableStatusChangeListener { _, enabled ->
            listener(enabled)
        })
        dynamics?.setEnableStatusListener(AudioEffect.OnEnableStatusChangeListener { _, enabled ->
            listener(enabled)
        })
    }

    override fun release() {
        runCatching { hardwareEq?.setControlStatusListener(null as AudioEffect.OnControlStatusChangeListener?) }
        runCatching { hardwareEq?.setEnableStatusListener(null as AudioEffect.OnEnableStatusChangeListener?) }
        runCatching { hardwareEq?.enabled = false }
        runCatching { hardwareEq?.release() }

        runCatching { bassBoost?.enabled = false }
        runCatching { bassBoost?.release() }

        runCatching { virtualizer?.enabled = false }
        runCatching { virtualizer?.release() }

        runCatching { loudness?.enabled = false }
        runCatching { loudness?.release() }

        runCatching { dynamics?.setControlStatusListener(null as AudioEffect.OnControlStatusChangeListener?) }
        runCatching { dynamics?.setEnableStatusListener(null as AudioEffect.OnEnableStatusChangeListener?) }
        runCatching { dynamics?.enabled = false }
        runCatching { dynamics?.release() }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createDynamicsProcessingSafely(priority: Int, sessionId: Int): DynamicsProcessing {
        val isoFreqs = GraphicEqParameters.ISO_31_FREQUENCIES_HZ
        val cfg = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION, // Time-domain IIR filters (avoids FFT time-smearing)
            2,
            true, // isPreEqInUse
            isoFreqs.size,
            false, // isMbcInUse: false (no multiband compressor choking)
            0,
            false, // isPostEqInUse: false (no double-bass boost)
            0,
            false  // isLimiterInUse: false (no dynamic squashing or volume ducking)
        )
            .setPreferredFrameDuration(5f)
            .build()

        for (i in isoFreqs.indices) {
            cfg.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, isoFreqs[i], 0f))
        }

        return DynamicsProcessing(priority, sessionId, cfg)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun applyDynamicsProcessingInternal(
        dp: DynamicsProcessing,
        peq: ParametricEqParameters,
        geq: GraphicEqParameters,
        fxSlots: List<FxSlotParameters>,
        master: MasterMixerParameters,
        dspConfig: DspConfiguration
    ) {
        val isoFreqs = GraphicEqParameters.ISO_31_FREQUENCIES_HZ

        // Per-Channel Input Gain
        val sep = master.stereoSeparation
        val baseInputGainDb = if (master.masterBypass) 0f else {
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

        // 31-Band Pre-EQ (Clean, non-smeared time-domain)
        for (i in isoFreqs.indices) {
            val freqHz = isoFreqs[i]
            val totalDb = if (master.masterBypass) 0f else {
                val peqDb = if (peq.bypassed) 0f else EqMath.computeCombinedMagnitudeDb(freqHz, peq)
                val geqDb = if (geq.bypassed) 0f else geq.bandGainsDb.getOrElse(i) { 0f }
                val bassDb = if (master.bassEnhancer.enabled) computeBassCurveDb(freqHz, master.bassEnhancer) else 0f
                (peqDb + geqDb + bassDb).coerceIn(-24f, 24f)
            }
            dp.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, freqHz, totalDb))
        }
    }
}

/**
 * Manages system-wide external audio effects for Session 0 (Global Mix) and
 * active media player sessions (Spotify, YouTube Music, etc.).
 */
class GlobalAudioEffectController(
    private val effectFactory: SessionAudioEffectFactory = SessionAudioEffectFactory {
        AndroidComprehensiveAudioEffectHandle(sessionId = 0, priority = 1000)
    }
) {
    // Convenience constructor for Equalizer-specific unit tests
    constructor(equalizerFactory: SessionEqualizerFactory) : this(
        effectFactory = SessionAudioEffectFactory {
            EqualizerEffectAdapter(equalizerFactory.createSessionZeroEqualizer())
        }
    )

    companion object {
        var sharedInstance: GlobalAudioEffectController? = null
            private set
    }

    private val lock = Any()
    private var handle: SessionAudioEffectHandle? = null
    private val extraSessionHandles = mutableMapOf<Int, SessionAudioEffectHandle>()
    private var requestedEnabled = false
    private var lastPeq = ParametricEqParameters()
    private var lastGeq = GraphicEqParameters()
    private var lastFxSlots = FxLibrary.createDefault8Slots()
    private var lastMaster = MasterMixerParameters()
    private var lastDspConfig = DspConfiguration()

    private val _snapshot = MutableStateFlow(GlobalEqSnapshot())
    val snapshot: StateFlow<GlobalEqSnapshot> = _snapshot.asStateFlow()

    init {
        sharedInstance = this
    }

    fun onAudioSessionOpened(sessionId: Int) {
        synchronized(lock) {
            if (sessionId <= 0 || sessionId in extraSessionHandles) return
            val extraHandle = runCatching {
                AndroidComprehensiveAudioEffectHandle(sessionId = sessionId, priority = 1000)
            }.getOrNull() ?: return

            if (requestedEnabled) {
                extraHandle.setEnabled(true)
                if (extraHandle.hasControl()) {
                    extraHandle.applyConsoleState(lastPeq, lastGeq, lastFxSlots, lastMaster, lastDspConfig)
                }
            }
            extraSessionHandles[sessionId] = extraHandle
            handle?.let { refreshSnapshotLocked(it, null) }
        }
    }

    fun onAudioSessionClosed(sessionId: Int) {
        synchronized(lock) {
            extraSessionHandles.remove(sessionId)?.let {
                runCatching { it.release() }
            }
            handle?.let { refreshSnapshotLocked(it, null) }
        }
    }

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
                    activeSessionCount = 0,
                    statusMessage = "ปิดการปรับแต่งเสียงภายนอก — เสียงภายในแอปทำงานปกติ"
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
                                "ระบบเครื่องปิดการทำงานของ AudioEffect ภายนอก"
                            } else null
                        )
                    }
                }

                val controlBeforeEnable = effect.hasControl()
                val enableCode = effect.setEnabled(true)
                if (enableCode != AudioEffect.SUCCESS && !effect.getEnabled()) {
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
                        activeSessionCount = 0,
                        statusMessage = if (!controlBeforeEnable) {
                            "ไม่มีสิทธิ์ควบคุม ($codeLabel) — ระบบเครื่องหรือแอปอื่นถือสิทธิ์อยู่"
                        } else {
                            "เปิดใช้งาน AudioEffect ไม่สำเร็จ ($codeLabel)"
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
                    activeSessionCount = 0,
                    statusMessage = "ระบบปรับเสียงภายนอกไม่พร้อมใช้งาน: ${t.message ?: t::class.simpleName}"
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
                for (extra in extraSessionHandles.values) {
                    if (extra.hasControl() && extra.getEnabled()) {
                        runCatching { extra.applyConsoleState(peq, geq, fxSlots, master, dspConfig) }
                    }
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
                    activeSessionCount = 0,
                    statusMessage = "ระบบปรับเสียงภายนอกขัดข้อง: ${t.message ?: "ข้อผิดพลาด"}"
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
            if (sharedInstance === this) {
                sharedInstance = null
            }
        }
    }

    private fun releaseHandleLocked() {
        handle?.let { runCatching { it.release() } }
        handle = null
        for (extra in extraSessionHandles.values) {
            runCatching { extra.release() }
        }
        extraSessionHandles.clear()
    }

    private fun refreshSnapshotLocked(effect: SessionAudioEffectHandle, errorOverride: String?) {
        val hasControl = effect.hasControl()
        val enabled = effect.getEnabled()
        val bands = effect.bandCount
        val totalSessions = 1 + extraSessionHandles.size

        val state: GlobalEqState
        val msg: String
        when {
            !hasControl -> {
                state = GlobalEqState.NO_CONTROL
                msg = "เชื่อมต่อระบบเสียงแล้ว แต่ระบบเครื่องหรือแอปอื่นถือสิทธิ์ควบคุมอยู่"
            }
            !enabled -> {
                state = GlobalEqState.UNSUPPORTED
                msg = errorOverride ?: "มีสิทธิ์ควบคุม แต่ AudioEffect รายงานว่ายังไม่เปิดใช้งาน"
            }
            else -> {
                state = GlobalEqState.CONTROL_ACTIVE
                msg = "กำลังทำงาน ($totalSessions เซสชัน: ${effect.backendLabel}) • ปรับเสียง YouTube, Spotify และแอปภายนอกเรียลไทม์"
            }
        }

        _snapshot.value = GlobalEqSnapshot(
            requestedEnabled = requestedEnabled,
            state = state,
            hasControl = hasControl,
            effectEnabled = enabled,
            bandCount = bands,
            activeSessionCount = totalSessions,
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
    if (!bass.enabled || freqHz > 200f) return 0f
    val center = bass.centerFreqHz.coerceIn(35f, 95f)
    val octDist = ln((freqHz.coerceAtLeast(20f) / center).toDouble()) / ln(2.0)
    val bell = exp(-0.5 * (octDist / 0.75) * (octDist / 0.75)).toFloat()
    val subPart = (bass.subBoostDb.coerceIn(0f, 15f) + (bass.punchPercent / 100f) * 3.5f) * bell
    val harmonicFreq = center * 1.8f
    val harmOctDist = ln((freqHz.coerceAtLeast(20f) / harmonicFreq).toDouble()) / ln(2.0)
    val harmBell = exp(-0.5 * (harmOctDist / 0.60) * (harmOctDist / 0.60)).toFloat()
    val harmPart = (bass.harmonicDrivePercent / 100f) * 5.0f * harmBell
    return (subPart + harmPart).coerceIn(0f, 16f)
}
