package com.example.ui.pages.analyzer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.SensorsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.SignalGeneratorMode
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioLevelMeterBar
import com.example.ui.components.StudioModuleCard
import com.example.ui.state.MixerUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AnalyzerScreen(
    uiState: MixerUiState,
    onUpdateConfig: (AnalyzerConfig) -> Unit,
    onResetClips: () -> Unit,
    onSelectSignalGenerator: (SignalGeneratorMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.analyzerSnapshot
    val cfg = uiState.analyzerConfig

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("page_07_analyzer"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Signal Status Banner + Built-in Console Oscillator
        item {
            StudioModuleCard(
                title = "07 REAL-TIME AUDIO ANALYZER",
                subtitle = "FFT Spectrum • 31-Band RTA • Peak/RMS • Stereo & Phase Scope",
                accentColor = if (snap.hasAudioSignal) SignalEmerald else SignalAmber,
                headerAction = {
                    LedStatusPill(
                        label = if (snap.hasAudioSignal) "SIGNAL LOCKED" else "WAITING FOR INPUT",
                        ledColor = if (snap.hasAudioSignal) SignalEmerald else SignalAmber
                    )
                }
            ) {
                Surface(
                    color = StudioInsetWell,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (snap.hasAudioSignal) SignalEmerald.copy(alpha = 0.4f) else SignalAmber.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (snap.hasAudioSignal) Icons.Default.GraphicEq else Icons.Default.SensorsOff,
                            contentDescription = "Audio input status",
                            tint = if (snap.hasAudioSignal) SignalEmerald else SignalAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = snap.statusText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (snap.hasAudioSignal) SignalEmerald else SignalAmber
                            )
                            Text(
                                text = "FFT ${cfg.fftSize} pts • Floor ${cfg.dbRangeFloor.toInt()} dBFS • Real-time post-DSP analysis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "CONSOLE OSCILLATOR (REAL TEST SIGNAL THROUGH DSP)",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SignalGeneratorMode.entries.forEach { mode ->
                        ConsoleToggleChip(
                            label = mode.label,
                            checked = uiState.signalGeneratorMode == mode,
                            activeColor = if (mode == SignalGeneratorMode.OFF) SignalAmber else SignalEmerald,
                            testTag = "osc_mode_${mode.name}",
                            onClick = { onSelectSignalGenerator(mode) }
                        )
                    }
                }
            }
        }

        // Spectrum Analyzer & 31-Band RTA
        item {
            StudioModuleCard(
                title = "SPECTRUM ANALYZER & 1/3 OCTAVE RTA",
                subtitle = "20 Hz – 20 kHz • 0 to ${cfg.dbRangeFloor.toInt()} dBFS",
                accentColor = SignalCyan
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioInsetWell)
                        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        for (i in 1..7) {
                            val x = w * i / 8f
                            drawLine(StudioBorder.copy(alpha = 0.4f), Offset(x, 0f), Offset(x, h), 1.dp.toPx())
                        }
                        for (i in 1..4) {
                            val y = h * i / 5f
                            drawLine(StudioBorder.copy(alpha = 0.4f), Offset(0f, y), Offset(w, y), 1.dp.toPx())
                        }

                        // 31-Band RTA bars
                        if (cfg.showRtaOverlay) {
                            val barSlotW = w / 31f
                            snap.rtaBandsDb.take(31).forEachIndexed { idx, db ->
                                val norm = ((db - cfg.dbRangeFloor) / (0f - cfg.dbRangeFloor)).coerceIn(0f, 1f)
                                val barH = (norm * h).coerceAtLeast(2.dp.toPx())
                                val barColor = when {
                                    !snap.hasAudioSignal -> StudioBorder
                                    norm > 0.85f -> SignalCoral.copy(alpha = 0.65f)
                                    norm > 0.65f -> SignalAmber.copy(alpha = 0.55f)
                                    else -> SignalCyan.copy(alpha = 0.42f)
                                }
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(idx * barSlotW + 1.5.dp.toPx(), h - barH),
                                    size = Size((barSlotW - 3.dp.toPx()).coerceAtLeast(2f), barH),
                                    cornerRadius = CornerRadius(1.dp.toPx())
                                )
                            }
                        }

                        // Real-time FFT Spectrum curve
                        if (snap.hasAudioSignal && snap.spectrumDb.size >= 2) {
                            val curvePath = Path()
                            val fillPath = Path()
                            val n = snap.spectrumDb.size
                            snap.spectrumDb.forEachIndexed { idx, db ->
                                val x = (idx.toFloat() / (n - 1)) * w
                                val norm = ((db - cfg.dbRangeFloor) / (0f - cfg.dbRangeFloor)).coerceIn(0f, 1f)
                                val y = h - norm * h
                                if (idx == 0) {
                                    curvePath.moveTo(x, y)
                                    fillPath.moveTo(x, h)
                                    fillPath.lineTo(x, y)
                                } else {
                                    curvePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            fillPath.lineTo(w, h)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(SignalEmerald.copy(alpha = 0.25f), Color.Transparent)
                                )
                            )
                            drawPath(
                                path = curvePath,
                                color = SignalEmerald,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    if (!snap.hasAudioSignal) {
                        Text(
                            text = "WAITING FOR AUDIO INPUT\nPlay Local Audio or Turn On Oscillator",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }

        // Peak, RMS & Clipping Indicator
        item {
            StudioModuleCard(
                title = "PEAK / RMS METERS & CLIPPING",
                subtitle = "Peak Hold: ${if (cfg.peakHoldEnabled) "ON" else "OFF"}",
                accentColor = SignalEmerald,
                headerAction = {
                    OutlinedButton(
                        onClick = onResetClips,
                        border = BorderStroke(1.dp, StudioBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Reset Clip", fontSize = 11.sp, color = SignalCoral)
                    }
                }
            ) {
                Text("PEAK METER", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                StudioLevelMeterBar(channelLabel = "PK L", levelDb = snap.peakLeftDb, clipped = snap.clippedLeft)
                Spacer(modifier = Modifier.height(6.dp))
                StudioLevelMeterBar(channelLabel = "PK R", levelDb = snap.peakRightDb, clipped = snap.clippedRight)

                Spacer(modifier = Modifier.height(10.dp))
                Text("RMS METER", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                StudioLevelMeterBar(channelLabel = "RM L", levelDb = snap.rmsLeftDb, clipped = false)
                Spacer(modifier = Modifier.height(6.dp))
                StudioLevelMeterBar(channelLabel = "RM R", levelDb = snap.rmsRightDb, clipped = false)

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClipBox("CLIP L", snap.clippedLeft, Modifier.weight(1f))
                    ClipBox("CLIP R", snap.clippedRight, Modifier.weight(1f))
                }
            }
        }

        // Stereo Correlation & Phase Goniometer Display
        item {
            StudioModuleCard(
                title = "STEREO METER & PHASE DISPLAY",
                subtitle = "Correlation (-1 Out of Phase ... +1 Mono) & Lissajous Scope",
                accentColor = SignalCyan
            ) {
                Surface(
                    color = StudioInsetWell,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("-1", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalCoral)
                            Text("0", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalAmber)
                            Text(
                                text = snap.stereoCorrelation?.let {
                                    String.format(java.util.Locale.US, "CORR: %+.2f", it)
                                } ?: "CORR: --",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = if (snap.hasAudioSignal) SignalCyan else TextSecondary
                            )
                            Text("+1", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalEmerald)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(StudioBorder.copy(alpha = 0.4f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(12.dp)
                                    .align(Alignment.Center)
                                    .background(TextMuted)
                            )
                            val corr = snap.stereoCorrelation
                            if (corr != null) {
                                val norm = ((corr + 1f) / 2f).coerceIn(0f, 1f)
                                val dotColor = when {
                                    corr < 0f -> SignalCoral
                                    corr < 0.3f -> SignalAmber
                                    else -> SignalEmerald
                                }
                                val travel = (maxWidth - 12.dp).coerceAtLeast(0.dp)
                                Box(
                                    modifier = Modifier
                                        .offset(x = travel * norm)
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Phase Scope Reticle + Live Lissajous points
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(165.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioInsetWell)
                        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = (size.minDimension / 2f) - 12.dp.toPx()
                        drawCircle(StudioBorder, radius = r, center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
                        drawLine(StudioBorder.copy(alpha = 0.6f), Offset(cx - r, cy), Offset(cx + r, cy), 1.dp.toPx())
                        drawLine(StudioBorder.copy(alpha = 0.6f), Offset(cx, cy - r), Offset(cx, cy + r), 1.dp.toPx())
                        drawLine(StudioBorder.copy(alpha = 0.35f), Offset(cx - r * 0.7f, cy - r * 0.7f), Offset(cx + r * 0.7f, cy + r * 0.7f), 1.dp.toPx())
                        drawLine(StudioBorder.copy(alpha = 0.35f), Offset(cx - r * 0.7f, cy + r * 0.7f), Offset(cx + r * 0.7f, cy - r * 0.7f), 1.dp.toPx())

                        if (snap.hasAudioSignal && snap.phasePoints.isNotEmpty()) {
                            snap.phasePoints.forEach { (side, mid) ->
                                val px = cx + side * r
                                val py = cy - mid * r
                                drawCircle(
                                    color = SignalCyan.copy(alpha = 0.85f),
                                    radius = 2.2.dp.toPx(),
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }
                    Text(
                        text = if (snap.hasAudioSignal) "LIVE L / R PHASE SCOPE" else "PHASE SCOPE STANDBY",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = if (snap.hasAudioSignal) SignalCyan else TextMuted,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(6.dp)
                    )
                }
            }
        }

        // Analyzer Configuration Controls
        item {
            StudioModuleCard(
                title = "ANALYZER DSP CONFIGURATION",
                subtitle = "FFT Resolution, Peak Hold & Display Range",
                accentColor = SignalCyan
            ) {
                Text("FFT SIZE", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1024, 2048, 4096, 8192).forEach { fft ->
                        ConsoleToggleChip(
                            label = "$fft",
                            checked = cfg.fftSize == fft,
                            activeColor = SignalCyan,
                            onClick = { onUpdateConfig(cfg.copy(fftSize = fft)) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConsoleToggleChip(
                        label = "PEAK HOLD",
                        checked = cfg.peakHoldEnabled,
                        activeColor = SignalEmerald,
                        onClick = { onUpdateConfig(cfg.copy(peakHoldEnabled = !cfg.peakHoldEnabled)) }
                    )
                    ConsoleToggleChip(
                        label = "RTA OVERLAY",
                        checked = cfg.showRtaOverlay,
                        activeColor = SignalCyan,
                        onClick = { onUpdateConfig(cfg.copy(showRtaOverlay = !cfg.showRtaOverlay)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipBox(label: String, clipped: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = if (clipped) SignalCoral.copy(alpha = 0.2f) else StudioInsetWell,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (clipped) SignalCoral else StudioBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (clipped) SignalCoral else TextMuted)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (clipped) "$label: CLIPPED!" else "$label: OK (0 dBFS)",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = if (clipped) SignalCoral else TextSecondary
            )
        }
    }
}
