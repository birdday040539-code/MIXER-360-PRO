package com.example.ui.pages.parametriceq

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.engine.EqMath
import com.example.audio.models.EqBandId
import com.example.audio.models.ParametricBand
import com.example.audio.models.ParametricEqParameters
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioModuleCard
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.state.MixerUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalBlue
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioChannelStrip
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.hypot

@Composable
fun ParametricEqScreen(
    uiState: MixerUiState,
    onSelectBand: (Int) -> Unit,
    onUpdateBand: (EqBandId, Float?, Float?, Float?, Boolean?) -> Unit,
    onUpdateHpf: (Boolean?, Float?) -> Unit,
    onUpdateLpf: (Boolean?, Float?) -> Unit,
    onToggleBypass: () -> Unit,
    onรีเซ็ต: () -> Unit,
    onApplyพรีเซ็ต: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val peq = uiState.parametricEq
    val selectedIndex = uiState.selectedParametricBandIndex.coerceIn(0, peq.bands.lastIndex)
    val selectedBand = peq.bands[selectedIndex]
    val bandColors = listOf(SignalCoral, SignalAmber, SignalCyan, SignalViolet)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("page_03_parametric_eq")
    ) {
        val isWide = maxWidth >= 700.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header & Presets
            StudioModuleCard(
                title = "03 PARAMETRIC อีควอไลเซอร์ (4-BAND + HPF/LPF)",
                subtitle = "พรีเซ็ต: ${peq.activePresetName} • แตะกราฟเพื่อปรับค่า",
                accentColor = if (peq.bypassed) SignalAmber else SignalCyan,
                headerAction = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LedStatusPill(
                            label = if (peq.bypassed) "ข้ามเอฟเฟกต์ED" else "เปิดใช้งาน",
                            ledColor = if (peq.bypassed) SignalAmber else SignalEmerald,
                            onClick = onToggleBypass,
                            modifier = Modifier.testTag("peq_bypass_button")
                        )
                        OutlinedButton(
                            onClick = onรีเซ็ต,
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("peq_reset_button")
                        ) {
                            Text("รีเซ็ต", fontSize = 11.sp, color = TextPrimary)
                        }
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EqMath.parametricPresets.keys.forEach { presetName ->
                        ConsoleToggleChip(
                            label = presetName,
                            checked = peq.activePresetName == presetName && !peq.bypassed,
                            activeColor = SignalCyan,
                            onClick = { onApplyPreset(presetName) }
                        )
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ParametricEqGraphCard(
                        peq = peq,
                        selectedIndex = selectedIndex,
                        bandColors = bandColors,
                        onSelectBand = onSelectBand,
                        onBandDrag = { idx, freq, gain ->
                            val band = peq.bands[idx]
                            onUpdateBand(band.id, freq, gain, null, null)
                        },
                        modifier = Modifier.weight(1.2f)
                    )
                    ParametricEqControlsCard(
                        peq = peq,
                        selectedIndex = selectedIndex,
                        selectedBand = selectedBand,
                        bandColors = bandColors,
                        onSelectBand = onSelectBand,
                        onUpdateBand = onUpdateBand,
                        onUpdateHpf = onUpdateHpf,
                        onUpdateLpf = onUpdateLpf,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                ParametricEqGraphCard(
                    peq = peq,
                    selectedIndex = selectedIndex,
                    bandColors = bandColors,
                    onSelectBand = onSelectBand,
                    onBandDrag = { idx, freq, gain ->
                        val band = peq.bands[idx]
                        onUpdateBand(band.id, freq, gain, null, null)
                    }
                )
                ParametricEqControlsCard(
                    peq = peq,
                    selectedIndex = selectedIndex,
                    selectedBand = selectedBand,
                    bandColors = bandColors,
                    onSelectBand = onSelectBand,
                    onUpdateBand = onUpdateBand,
                    onUpdateHpf = onUpdateHpf,
                    onUpdateLpf = onUpdateLpf
                )
            }
        }
    }
}

@Composable
private fun ParametricEqGraphCard(
    peq: ParametricEqParameters,
    selectedIndex: Int,
    bandColors: List<Color>,
    onSelectBand: (Int) -> Unit,
    onBandDrag: (Int, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPeq by rememberUpdatedState(peq)
    val currentOnSelect by rememberUpdatedState(onSelectBand)
    val currentOnDrag by rememberUpdatedState(onBandDrag)
    var draggingIndex by remember { mutableIntStateOf(-1) }

    StudioModuleCard(
        title = "FRอีควอไลเซอร์UENCY RESPONSE CURVE",
        subtitle = "20 Hz – 20 kHz • ±18 dB • ลากจุดบนกราฟเพื่อปรับ",
        accentColor = SignalCyan,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StudioInsetWell)
                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                .testTag("peq_interactive_graph")
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val nearest = findNearestBand(offset, w, h, currentPeq.bands)
                        if (nearest >= 0) {
                            currentOnSelect(nearest)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nearest = findNearestBand(startOffset, w, h, currentPeq.bands)
                            draggingIndex = nearest
                            if (nearest >= 0) currentOnSelect(nearest)
                        },
                        onDragEnd = { draggingIndex = -1 },
                        onDragยกเลิก = { draggingIndex = -1 },
                        onDrag = { change, _ ->
                            change.consume()
                            val idx = draggingIndex
                            if (idx in currentPeq.bands.indices) {
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val normX = (change.position.x / w).coerceIn(0f, 1f)
                                val freq = EqMath.normalizedXToFreq(normX)
                                val gain = (18f - (change.position.y / h) * 36f).coerceIn(-18f, 18f)
                                currentOnDrag(idx, freq, gain)
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                // Logarithmic frequency grid lines
                val gridFreqs = listOf(20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f, 20000f)
                gridFreqs.forEach { f ->
                    val x = EqMath.freqToNormalizedX(f) * w
                    drawLine(
                        color = StudioBorder.copy(alpha = 0.55f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // dB grid lines (-12, -6, 0, +6, +12)
                listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
                    val y = ((18f - db) / 36f) * h
                    drawLine(
                        color = if (db == 0f) StudioBorder.copy(alpha = 0.95f) else StudioBorder.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (db == 0f) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                }

                val samples = 140
                // Individual active band curves
                if (!peq.bypassed) {
                    peq.bands.forEachIndexed { idx, band ->
                        if (band.enabled && kotlin.math.abs(band.gainDb) > 0.05f) {
                            val bandPath = Path()
                            for (i in 0..samples) {
                                val nx = i.toFloat() / samples
                                val freq = EqMath.normalizedXToFreq(nx)
                                val db = EqMath.computeBandMagnitudeDb(freq, band)
                                val x = nx * w
                                val y = ((18f - db) / 36f) * h
                                if (i == 0) bandPath.moveTo(x, y) else bandPath.lineTo(x, y)
                            }
                            drawPath(
                                path = bandPath,
                                color = bandColors[idx].copy(alpha = 0.42f),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                }

                // Combined response curve + gradient fill
                val curvePath = Path()
                val fillPath = Path()
                for (i in 0..samples) {
                    val nx = i.toFloat() / samples
                    val freq = EqMath.normalizedXToFreq(nx)
                    val db = EqMath.computeCombinedMagnitudeDb(freq, peq)
                    val x = nx * w
                    val y = ((18f - db) / 36f) * h
                    if (i == 0) {
                        curvePath.moveTo(x, y)
                        fillPath.moveTo(x, midY)
                        fillPath.lineTo(x, y)
                    } else {
                        curvePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(w, midY)
                fillPath.close()

                val curveColor = if (peq.bypassed) TextMuted else SignalCyan
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            curveColor.copy(alpha = 0.22f),
                            Color.Transparent
                        )
                    )
                )
                drawPath(
                    path = curvePath,
                    color = curveColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )

                // Band Control Nodes
                peq.bands.forEachIndexed { idx, band ->
                    val cx = EqMath.freqToNormalizedX(band.frequencyHz) * w
                    val cy = ((18f - band.gainDb) / 36f) * h
                    val nodeColor = if (band.enabled && !peq.bypassed) bandColors[idx] else TextMuted
                    val isSelected = idx == selectedIndex

                    if (isSelected) {
                        drawCircle(
                            color = nodeColor.copy(alpha = 0.25f),
                            radius = 16.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                    drawCircle(
                        color = StudioInsetWell,
                        radius = 8.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = nodeColor,
                        radius = 8.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = if (isSelected) 2.5.dp.toPx() else 1.8.dp.toPx())
                    )
                }
            }

            // Axis frequency labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("20", "100", "500", "1k", "5k", "20k").forEach { lbl ->
                    Text(lbl, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = TextMuted)
                }
            }
        }
    }
}

private fun findNearestBand(
    offset: Offset,
    width: Float,
    height: Float,
    bands: List<ParametricBand>
): Int {
    var bestIdx = -1
    var bestDist = Float.MAX_VALUE
    bands.forEachIndexed { idx, band ->
        val cx = EqMath.freqToNormalizedX(band.frequencyHz) * width
        val cy = ((18f - band.gainDb) / 36f) * height
        val dist = hypot(offset.x - cx, offset.y - cy)
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = idx
        }
    }
    return if (bestDist <= 96f) bestIdx else -1
}

@Composable
private fun ParametricEqControlsCard(
    peq: ParametricEqParameters,
    selectedIndex: Int,
    selectedBand: ParametricBand,
    bandColors: List<Color>,
    onSelectBand: (Int) -> Unit,
    onUpdateBand: (EqBandId, Float?, Float?, Float?, Boolean?) -> Unit,
    onUpdateHpf: (Boolean?, Float?) -> Unit,
    onUpdateLpf: (Boolean?, Float?) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = bandColors[selectedIndex]

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 4-Band Selector + Selected Band Controls
        StudioModuleCard(
            title = "ควบคุมแบนด์ • ${selectedBand.id.displayName}",
            subtitle = "${EqMath.formatFreq(selectedBand.frequencyHz)} Hz • ${EqMath.formatGain(selectedBand.gainDb)} • Q ${String.format(java.util.Locale.US, "%.2f", selectedBand.q)}",
            accentColor = activeColor,
            headerAction = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (selectedBand.enabled) "ON" else "OFF",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (selectedBand.enabled) activeColor else TextMuted
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = selectedBand.enabled,
                        onตรวจสอบedChange = { enabled ->
                            onUpdateBand(selectedBand.id, null, null, null, enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = StudioInsetWell,
                            checkedTrackColor = activeColor
                        ),
                        modifier = Modifier.testTag("peq_band_enable_switch")
                    )
                }
            }
        ) {
            // 4 Band selector pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                peq.bands.forEachIndexed { idx, band ->
                    val sel = idx == selectedIndex
                    val bColor = bandColors[idx]
                    Surface(
                        onClick = { onSelectBand(idx) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("peq_band_tab_${band.id.name}"),
                        shape = RoundedCornerShape(8.dp),
                        color = if (sel) bColor.copy(alpha = 0.16f) else StudioChannelStrip,
                        border = BorderStroke(1.dp, if (sel) bColor else StudioBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (band.enabled) bColor else TextMuted)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = band.id.shortLabel,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (sel) bColor else TextPrimary
                                )
                            }
                            Text(
                                text = EqMath.formatGain(band.gainDb),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Knobs for Freq, Gain, Q
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                val normFreq = EqMath.freqToNormalizedX(selectedBand.frequencyHz)
                StudioRotaryKnob(
                    label = "FRอีควอไลเซอร์",
                    value = normFreq,
                    valueRange = 0f..1f,
                    defaultValue = EqMath.freqToNormalizedX(selectedBand.id.defaultFreqHz),
                    valueFormatter = { n -> "${EqMath.formatFreq(EqMath.normalizedXToFreq(n))} Hz" },
                    onValueChange = { n ->
                        onUpdateBand(selectedBand.id, EqMath.normalizedXToFreq(n), null, null, null)
                    },
                    accentColor = activeColor,
                    enabled = selectedBand.enabled,
                    testTag = "peq_knob_freq"
                )
                StudioRotaryKnob(
                    label = "เกน",
                    value = selectedBand.gainDb,
                    valueRange = -18f..18f,
                    defaultValue = 0f,
                    valueFormatter = { EqMath.formatGain(it) },
                    onValueChange = { g ->
                        onUpdateBand(selectedBand.id, null, g, null, null)
                    },
                    accentColor = activeColor,
                    enabled = selectedBand.enabled,
                    testTag = "peq_knob_gain"
                )
                StudioRotaryKnob(
                    label = "ความกว้าง Q",
                    value = selectedBand.q,
                    valueRange = 0.3f..16f,
                    defaultValue = 1.0f,
                    valueFormatter = { String.format(java.util.Locale.US, "%.2f", it) },
                    onValueChange = { q ->
                        onUpdateBand(selectedBand.id, null, null, q, null)
                    },
                    accentColor = activeColor,
                    enabled = selectedBand.enabled,
                    testTag = "peq_knob_q"
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Fine Sliders for mobile precision
            Text(
                text = "ปรับเกนละเอียด (${EqMath.formatGain(selectedBand.gainDb)})",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = TextSecondary
            )
            Slider(
                value = selectedBand.gainDb,
                onValueChange = { onUpdateBand(selectedBand.id, null, it, null, null) },
                valueRange = -18f..18f,
                enabled = selectedBand.enabled,
                colors = SliderDefaults.colors(
                    thumbColor = activeColor,
                    activeTrackColor = activeColor,
                    inactiveTrackColor = StudioInsetWell
                ),
                modifier = Modifier.testTag("peq_gain_slider")
            )
        }

        // HPF & LPF Pass Filters
        StudioModuleCard(
            title = "ฟิลเตอร์ High-Pass และ Low-Pass",
            subtitle = "ความชัน Butterworth 12 dB/oct",
            accentColor = SignalBlue
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ConsoleToggleChip(
                            label = "HPF",
                            checked = peq.hpf.enabled,
                            activeColor = SignalBlue,
                            testTag = "peq_hpf_toggle",
                            onClick = { onUpdateHpf(!peq.hpf.enabled, null) }
                        )
                        Text(
                            text = "${peq.hpf.frequencyHz.toInt()} Hz",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = if (peq.hpf.enabled) SignalBlue else TextMuted
                        )
                    }
                    Slider(
                        value = peq.hpf.frequencyHz,
                        onValueChange = { onUpdateHpf(null, it) },
                        valueRange = 20f..400f,
                        enabled = peq.hpf.enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = SignalBlue,
                            activeTrackColor = SignalBlue,
                            inactiveTrackColor = StudioInsetWell
                        )
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ConsoleToggleChip(
                            label = "LPF",
                            checked = peq.lpf.enabled,
                            activeColor = SignalBlue,
                            testTag = "peq_lpf_toggle",
                            onClick = { onUpdateLpf(!peq.lpf.enabled, null) }
                        )
                        Text(
                            text = "${EqMath.formatFreq(peq.lpf.frequencyHz)} Hz",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = if (peq.lpf.enabled) SignalBlue else TextMuted
                        )
                    }
                    Slider(
                        value = peq.lpf.frequencyHz,
                        onValueChange = { onUpdateLpf(null, it) },
                        valueRange = 2000f..20000f,
                        enabled = peq.lpf.enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = SignalBlue,
                            activeTrackColor = SignalBlue,
                            inactiveTrackColor = StudioInsetWell
                        )
                    )
                }
            }
        }
    }
}
