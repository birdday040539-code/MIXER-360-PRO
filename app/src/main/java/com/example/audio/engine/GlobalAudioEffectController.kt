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
    WAITING_FOR_SESSION("รอเซสชันเสียงจากแอปเพลงภายนอก"),
    CONTROL_ACTIVE("กำลังปรับ EQ ในเซสชันเสียงที่เชื่อมต่อ"),
    NO_CONTROL("ไม่มีสิทธิ์ควบคุมเซสชันเสียง"),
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
    fun createSessionEffect(sessionId: Int): SessionAudioEffectHandle = createSessionZeroEffect()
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
 * Uses the connected audio session when the Android/OEM audio stack grants control.
 * Third-party playback is not guaranteed to expose a controllable session on every device.
 */
class AndroidComprehensiveAudioEffectHandle(
    val sessionId: Int = 0,
    val priority: Int = 1000
) : SessionAudioEffectHandle {

    private val hardwareEq: Equalizer? = runCatching { Equalizer(priority, sessionId) }.getOrNull()
    private val bassBoost: BassBoost? = null
    // Virtualizer is a separate Android effect; unlike bass/loudness (already mapped
    // into DynamicsProcessing), it is not duplicated by the 31-band DSP path.
    private val virtualizer: Virtualizer? = runCatching { Virtualizer(priority, sessionId) }.getOrNull()
    private val loudness: LoudnessEnhancer? = null
    // Prefer Android's 31-band DynamicsProcessing when the platform supports it.
    // Fall back to the device hardware Equalizer on older/unsupported devices.
    private val dynamics: DynamicsProcessing? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { createDynamicsProcessingSafely(priority, sessionId) }.getOrNull()
        } else null

    override val backendLabel: String
        get() = buildString {
            if (dynamics != null) append("Android DynamicsProcessing (31 แบนด์)")
            else append("HW EQ (${hardwareEq?.numberOfBands ?: 0} แบนด์)")
            if (bassBoost != null) append(" + เบสบูสต์")
            if (virtualizer != null) append(" + 3D เซอร์ราวด์")
            if (loudness != null) append(" + เพิ่มความดัง")
            if (dynamics == null && hardwareEq == null) append(" (ไม่รองรับ)")
        }

    override val bandCount: Int
        get() = if (dynamics != null) GraphicEqParameters.ISO_31_FREQUENCIES_HZ.size
        else hardwareEq?.numberOfBands?.toInt() ?: 0

    override fun hasControl(): Boolean {
        val dpControl = dynamics?.let { runCatching { it.hasControl() }.getOrDefault(false) } ?: false
        val eqControl = hardwareEq?.let { runCatching { it.hasControl() }.getOrDefault(false) } ?: false
        return dpControl || eqControl
    }

    override fun getEnabled(): Boolean {
        val dpEnabled = dynamics?.let { runCatching { it.enabled }.getOrDefault(false) } ?: false
        val eqEnabled = hardwareEq?.let { runCatching { it.enabled }.getOrDefault(false) } ?: false
        return dpEnabled || eqEnabled
    }

    override fun setEnabled(enabled: Boolean): Int {
        val dp = dynamics
        if (dp != null) {
            val dpResult = runCatching { dp.setEnabled(enabled) }.getOrDefault(AudioEffect.ERROR)
            if (dpResult == AudioEffect.SUCCESS) {
                // Avoid cascading the same EQ curve through two hardware effects.
                runCatching { hardwareEq?.setEnabled(false) }
                return dpResult
            }
        }
        val eq = hardwareEq ?: return AudioEffect.ERROR
        return runCatching { eq.setEnabled(enabled) }.getOrDefault(AudioEffect.ERROR)
    }

    override fun applyConsoleState(
        peq: ParametricEqParameters,
        geq: GraphicEqParameters,
        fxSlots: List<FxSlotParameters>,
        master: MasterMixerParameters,
        dspConfig: DspConfiguration
    ) {
        // Prefer a true 31-band platform DSP. The hardware EQ is used only as fallback.
        val dp = dynamics
        if (dp != null && runCatching { dp.hasControl() }.getOrDefault(false)) {
            runCatching { applyDynamicsProcessingInternal(dp, peq, geq, fxSlots, master, dspConfig) }
            runCatching { hardwareEq?.setEnabled(false) }
        } else {
            hardwareEq?.let { eq ->
                if (runCatching { eq.hasControl() }.getOrDefault(false)) {
                    val bands = eq.numberOfBands.toInt()
                    val range = eq.bandLevelRange
                    val minMb = range.getOrElse(0) { -1500 }.toInt()
                    val maxMb = range.getOrElse(1) { 1500 }.toInt()
                    for (b in 0 until bands) {
                        val bandIdx = b.toShort()
                        val centerFreqHz = eq.getCenterFreq(bandIdx) / 1000f
                        val totalDb = if (master.masterBypass) 0f else {
                            val peqDb = if (peq.bypassed) 0f else EqMath.computeCombinedMagnitudeDb(centerFreqHz, peq)
                            val geqDb = if (geq.bypassed) 0f else interpolateGeqDb(centerFreqHz, geq.bandGainsDb)
                            val bassDb = if (master.bassEnhancer.enabled) computeBassCurveDb(centerFreqHz, master.bassEnhancer) else 0f
                            peqDb + geqDb + bassDb
                        }
                        val levelMb = (totalDb * 100f).roundToInt().coerceIn(minMb, maxMb).toShort()
                        runCatching { eq.setBandLevel(bandIdx, levelMb) }
                    }
                }
            }
        }

        // 2. Hardware BassBoost
        bassBoost?.let { bb ->
            if (runCatching { bb.hasControl() }.getOrDefault(false)) {
                val bass = master.bassEnhancer
                if (master.masterBypass || !bass.enabled) {
                    runCatching { bb.enabled = false }
                } else {
                    val strength = ((bass.subBoostDb / 15f) * 1000f).roundToInt().coerceIn(0, 1000).toShort()
                    runCatching { bb.setStrength(strength) }
                    runCatching { bb.enabled = strength > 0 }
                }
            }
        }

        // 3. Hardware 3D Virtualizer
        virtualizer?.let { virt ->
            if (runCatching { virt.hasControl() }.getOrDefault(false)) {
                if (master.masterBypass || master.virtualizerStrengthPercent <= 0f) {
                    runCatching { virt.enabled = false }
                } else {
                    val strength = (master.virtualizerStrengthPercent * 10f).roundToInt().coerceIn(0, 1000).toShort()
                    runCatching { virt.setStrength(strength) }
                    runCatching { virt.enabled = strength > 0 }
                }
            }
        }

        // 4. Hardware Loudness Enhancer
        loudness?.let { ld ->
            if (runCatching { ld.hasControl() }.getOrDefault(false)) {
                if (master.masterBypass) {
                    runCatching { ld.enabled = false }
                } else {
                    val extraGainDb = master.loudnessBoostDb + (if (master.masterVolumeDb > 0f) master.masterVolumeDb else 0f)
                    val targetmB = (extraGainDb * 100f).roundToInt().coerceIn(0, 2000)
                    runCatching { ld.setTargetGain(targetmB) }
                    runCatching { ld.enabled = targetmB > 0 }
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
        val bassFreqs = floatArrayOf(32f, 48f, 64f, 85f, 110f, 150f)
        val cfg = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,
            true,
            isoFreqs.size,
            true,
            3,
            true,
            bassFreqs.size,
            true
        )
            .setPreferredFrameDuration(10f)
            .build()

        for (i in isoFreqs.indices) {
            cfg.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, isoFreqs[i], 0f))
        }
        for (i in bassFreqs.indices) {
            cfg.setPostEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bassFreqs[i], 0f))
        }
        // Keep the MBC bands available; their live parameters are updated below
        // from the Master Compressor controls for each connected audio session.
        cfg.setMbcBandAllChannelsTo(0, DynamicsProcessing.MbcBand(true, 180f, 10f, 120f, 3f, -12f, 3f, -80f, 1f, 0f, 0f))
        cfg.setMbcBandAllChannelsTo(1, DynamicsProcessing.MbcBand(true, 3200f, 10f, 120f, 3f, -12f, 3f, -80f, 1f, 0f, 0f))
        cfg.setMbcBandAllChannelsTo(2, DynamicsProcessing.MbcBand(true, 20000f, 8f, 100f, 3f, -12f, 3f, -80f, 1f, 0f, 0f))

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
        val bassPostFreqs = floatArrayOf(32f, 48f, 64f, 85f, 110f, 150f)

        // Per-Channel Input Gain
        val sep = master.stereoSeparation
        val baseInputGainDb = if (master.masterBypass) 0f else {
            dspConfig.inputGainDb + master.masterVolumeDb +
                master.loudnessBoostDb.coerceIn(0f, 12f) +
                if (master.dimEnabled) -20f else 0f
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

        // 31-Band Pre-EQ
        for (i in isoFreqs.indices) {
            val freqHz = isoFreqs[i]
            val totalDb = if (master.masterBypass) 0f else {
                val peqDb = if (peq.bypassed) 0f else EqMath.computeCombinedMagnitudeDb(freqHz, peq)
                val geqDb = if (geq.bypassed) 0f else geq.bandGainsDb.getOrElse(i) { 0f }
                (peqDb + geqDb).coerceIn(-24f, 24f)
            }
            dp.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, freqHz, totalDb))
        }

        // Master compressor: Android's external-session DSP exposes a three-band
        // MBC stage. Map the app's master compressor controls to all bands.
        val compressor = master.compressor
        val compEnabled = !master.masterBypass && compressor.enabled
        val compThreshold = compressor.thresholdDb.coerceIn(-60f, 0f)
        val compRatio = compressor.ratio.coerceIn(1f, 20f)
        val compAttack = compressor.attackMs.coerceIn(1f, 200f)
        val compRelease = compressor.releaseMs.coerceIn(5f, 1000f)
        val compMakeup = compressor.makeupDb.coerceIn(-12f, 12f)
        dp.setMbcBandAllChannelsTo(
            0,
            DynamicsProcessing.MbcBand(compEnabled, 180f, compAttack, compRelease, compRatio, compThreshold, 3f, -80f, 1f, 0f, compMakeup)
        )
        dp.setMbcBandAllChannelsTo(
            1,
            DynamicsProcessing.MbcBand(compEnabled, 3200f, compAttack, compRelease, compRatio, compThreshold, 3f, -80f, 1f, 0f, compMakeup)
        )
        dp.setMbcBandAllChannelsTo(
            2,
            DynamicsProcessing.MbcBand(compEnabled, 20000f, compAttack, compRelease, compRatio, compThreshold, 3f, -80f, 1f, 0f, compMakeup)
        )

        // Post-EQ Sub-Bass
        val bass = master.bassEnhancer
        val bassActive = !master.masterBypass && bass.enabled
        for (i in bassPostFreqs.indices) {
            val f = bassPostFreqs[i]
            val gainDb = if (bassActive) computeBassCurveDb(f, bass).coerceIn(0f, 16f) else 0f
            dp.setPostEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, f, gainDb))
        }
    }
}

/**
 * Manages system-wide external audio effects for Session 0 (Global Mix) and
 * active media player sessions (Spotify, YouTube Music, etc.).
 */
class GlobalAudioEffectController(
    private val effectFactory: SessionAudioEffectFactory = object : SessionAudioEffectFactory {
        override fun createSessionZeroEffect(): SessionAudioEffectHandle =
            AndroidComprehensiveAudioEffectHandle(sessionId = 0, priority = 1000)

        override fun createSessionEffect(sessionId: Int): SessionAudioEffectHandle =
            AndroidComprehensiveAudioEffectHandle(sessionId = sessionId, priority = 1000)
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

    // Android effects must be attached to the actual player session. Session 0 is not
    // a reliable system-wide route and must never be reported as controlling YouTube.
    fun onAudioSessionOpened(sessionId: Int) {
        if (sessionId <= 0) return
        synchronized(lock) {
            if (!requestedEnabled || extraSessionHandles.containsKey(sessionId)) return
            val effect = runCatching { effectFactory.createSessionEffect(sessionId) }.getOrNull()
                ?: return
            extraSessionHandles[sessionId] = effect
            runCatching {
                effect.setControlStatusListener { granted ->
                    synchronized(lock) {
                        if (!requestedEnabled || extraSessionHandles[sessionId] !== effect) return@synchronized
                        if (granted && effect.getEnabled()) {
                            runCatching { effect.applyConsoleState(lastPeq, lastGeq, lastFxSlots, lastMaster, lastDspConfig) }
                        }
                        refreshActiveSessionsLocked()
                    }
                }
                effect.setEnableStatusListener {
                    synchronized(lock) {
                        if (!requestedEnabled || extraSessionHandles[sessionId] !== effect) return@synchronized
                        refreshActiveSessionsLocked()
                    }
                }
                val code = effect.setEnabled(true)
                if (code == AudioEffect.SUCCESS && effect.hasControl() && effect.getEnabled()) {
                    effect.applyConsoleState(lastPeq, lastGeq, lastFxSlots, lastMaster, lastDspConfig)
                }
                // Prefer a real player session when one is announced. Keep Session 0
                // only as a fallback when no external player session is available.
                handle?.let { fallback ->
                    handle = null
                    runCatching { fallback.release() }
                }
            }.onFailure {
                extraSessionHandles.remove(sessionId)
                runCatching { effect.release() }
            }
            refreshActiveSessionsLocked()
        }
    }

    fun onAudioSessionClosed(sessionId: Int) {
        synchronized(lock) {
            extraSessionHandles.remove(sessionId)?.let { runCatching { it.release() } }
            if (requestedEnabled && extraSessionHandles.isEmpty() && handle == null) {
                startSessionZeroFallbackLocked()
            }
            refreshActiveSessionsLocked()
        }
    }

    /**
     * Compatibility fallback for Android/OEM audio stacks that expose the global
     * output mix through AudioEffect session 0. This is device-dependent; it is
     * never presented as a confirmed per-app session.
     */
    private fun startSessionZeroFallbackLocked() {
        if (!requestedEnabled || handle != null || extraSessionHandles.isNotEmpty()) return
        val effect = runCatching { effectFactory.createSessionZeroEffect() }.getOrNull()
        if (effect == null) {
            refreshActiveSessionsLocked()
            return
        }
        handle = effect
        try {
            effect.setControlStatusListener { granted ->
                synchronized(lock) {
                    if (!requestedEnabled || handle !== effect) return@synchronized
                    if (granted && effect.getEnabled()) {
                        runCatching { effect.applyConsoleState(lastPeq, lastGeq, lastFxSlots, lastMaster, lastDspConfig) }
                    }
                    refreshActiveSessionsLocked()
                }
            }
            effect.setEnableStatusListener {
                synchronized(lock) {
                    if (!requestedEnabled || handle !== effect) return@synchronized
                    refreshActiveSessionsLocked()
                }
            }
            val code = effect.setEnabled(true)
            if (code == AudioEffect.SUCCESS && effect.hasControl() && effect.getEnabled()) {
                effect.applyConsoleState(lastPeq, lastGeq, lastFxSlots, lastMaster, lastDspConfig)
            }
        } catch (_: Throwable) {
            handle = null
            runCatching { effect.release() }
        }
        refreshActiveSessionsLocked()
    }

    private fun refreshActiveSessionsLocked() {
        if (!requestedEnabled) return
        val active = extraSessionHandles.values.firstOrNull() ?: handle
        if (active == null) {
            _snapshot.value = GlobalEqSnapshot(
                requestedEnabled = true,
                state = GlobalEqState.WAITING_FOR_SESSION,
                hasControl = false,
                effectEnabled = false,
                bandCount = 0,
                activeSessionCount = 0,
                statusMessage = "เปิดโหมดเสียงภายนอกแล้ว — ไม่พบช่องทาง AudioEffect ที่อุปกรณ์อนุญาต"
            )
        } else {
            refreshSnapshotLocked(active, errorOverride = null)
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

            // Restore the legacy global-output Session 0 route as a compatibility
            // fallback. If a player announces a real session, that session takes priority.
            releaseHandleLocked()
            startSessionZeroFallbackLocked()
            refreshActiveSessionsLocked()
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
            if (!requestedEnabled) return
            try {
                if (handle?.hasControl() == true && handle?.getEnabled() == true) {
                    runCatching { handle?.applyConsoleState(peq, geq, fxSlots, master, dspConfig) }
                }
                for (extra in extraSessionHandles.values) {
                    if (extra.hasControl() && extra.getEnabled()) {
                        runCatching { extra.applyConsoleState(peq, geq, fxSlots, master, dspConfig) }
                    }
                }
                refreshActiveSessionsLocked()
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
        val totalSessions = extraSessionHandles.size + if (effect === handle) 1 else 0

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
                msg = if (effect === handle) {
                    "ระบบเสียงหลักของเครื่องทำงานผ่าน Session 0 ($totalSessions ช่องทาง) — รองรับตามความสามารถของอุปกรณ์"
                } else {
                    "EQ ทำงานในเซสชันแอปที่เชื่อมต่อแล้ว ($totalSessions เซสชัน: ${effect.backendLabel}) — ต้องได้รับสิทธิ์ควบคุมจากระบบ"
                }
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
