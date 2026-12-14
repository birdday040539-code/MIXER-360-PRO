package com.example.ui.pages.analyzer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.models.วิเคราะห์เสียงConfig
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
fun วิเคราะห์เสียงScreen(
    uiState: MixerUiState,
    onUpdateConfig: (วิเคราะห์เสียงConfig) -> Unit,
    onรีเซ็ตClips: () -> Unit,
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
        // Signal Status Banner (Honest Build 001 Waiting State)
        item {
            StudioModuleCard(
                title = "07 REAL-TIME AUDIO วิเคราะห์",
                subtitle = "สเปกตรัม • RTA 31 แบนด์ • Peak/RMS • สเตอริโอและเฟส",
                accentColor = if (snap.hasAudioSignal) SignalEmerald else SignalAmber,
                headerAction = {
                    LedStatusPill(
                        label = if (snap.hasAudioSignal) "ล็อกสัญญาณแล้ว" else "กำลังรอสัญญาณเข้า",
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
                            imageVector = Icons.Default.SensorsOff,
                            contentDescription = "สถานะสัญญาณเสียงเข้า",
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
                                text = "FFT ${cfg.fftSize} pts • Floor ${cfg.dbRangeFloor.toInt()} dBFS • No synthetic signal is fabricated when DSP Engine is disconnected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Spectrum วิเคราะห์เสียง & RTA Grid
        item {
            StudioModuleCard(
                title = "SPECTRUM วิเคราะห์ & 1/3 OCTAVE RTA",
                subtitle = "20 Hz – 20 kHz • 0 to ${cfg.dbRangeFloor.toInt()} dBFS",
                accentColor = SignalCyan
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioInsetWell)
                        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        // Frequency grid lines
                        for (i in 1..7) {
                            val x = w * i / 8f
                            drawLine(StudioBorder.copy(alpha = 0.4f), Offset(x, 0f), Offset(x, h), 1.dp.toPx())
                        }
                        // dB horizontal grid lines
                        for (i in 1..4) {
                            val y = h * i / 5f
                            drawLine(StudioBorder.copy(alpha = 0.4f), Offset(0f, y), Offset(w, y), 1.dp.toPx())
                        }

                        // RTA 31-band baseline or active bars
                        if (cfg.showRtaOverlay) {
                            val barSlotW = w / 31f
                            snap.rtaBandsDb.take(31).forEachIndexed { idx, db ->
                                val norm = ((db - cfg.dbRangeFloor) / (0f - cfg.dbRangeFloor)).coerceIn(0f, 1f)
                                val barH = (norm * h).coerceAtLeast(2.dp.toPx())
                                drawRoundRect(
                                    color = if (snap.hasAudioSignal) SignalCyan.copy(alpha = 0.6f) else StudioBorder,
                                    topLeft = Offset(idx * barSlotW + 1.5.dp.toPx(), h - barH),
                                    size = Size((barSlotW - 3.dp.toPx()).coerceAtLeast(2f), barH),
                                    cornerRadius = CornerRadius(1.dp.toPx())
                                )
                            }
                        }
                    }

                    if (!snap.hasAudioSignal) {
                        Text(
                            text = "กำลังรอสัญญาณเสียงเข้า\nเชื่อมต่อระบบ DSP C++ / Oboe (รุ่น 002)",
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
                title = "มิเตอร์ Peak / RMS และสัญญาณแตก",
                subtitle = "Peak Hold: ${if (cfg.peakHoldEnabled) "ON" else "OFF"}",
                accentColor = SignalEmerald,
                headerAction = {
                    OutlinedButton(
                        onClick = onรีเซ็ตClips,
                        border = BorderStroke(1.dp, StudioBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("รีเซ็ต Clip", fontSize = 11.sp, color = SignalCoral)
                    }
                }
            ) {
                Text("มิเตอร์ Peak", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                StudioLevelMeterBar(channelLabel = "PK L", levelDb = snap.peakLeftDb, clipped = snap.clippedLeft)
                Spacer(modifier = Modifier.height(6.dp))
                StudioLevelMeterBar(channelLabel = "PK R", levelDb = snap.peakRightDb, clipped = snap.clippedRight)

                Spacer(modifier = Modifier.height(10.dp))
                Text("มิเตอร์ RMS", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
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
                title = "มิเตอร์สเตอริโอและการแสดงเฟส",
                subtitle = "ความสัมพันธ์เฟส (-1 กลับเฟส ... +1 โมโน) และกราฟ Lissajous",
                accentColor = SignalCyan
            ) {
                // Stereo correlation bar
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
                                color = TextSecondary
                            )
                            Text("+1", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalEmerald)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioBorder.copy(alpha = 0.4f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(10.dp)
                                    .align(Alignment.Center)
                                    .background(TextMuted)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Phase Scope Reticle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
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
                    }
                    Text(
                        text = if (snap.hasAudioSignal) "เฟสซ้าย / ขวา" else "ระบบแสดงเฟสรอการเชื่อมต่อ",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = TextMuted,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                    )
                }
            }
        }

        // วิเคราะห์เสียง Configuration Controls
        item {
            StudioModuleCard(
                title = "วิเคราะห์ DSP CONFIGUอัตราส่วนN",
                subtitle = "ความละเอียด FFT, Peak Hold และช่วงการแสดงผล",
                accentColor = SignalCyan
            ) {
                Text("ขนาด FFT", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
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
                        label = "ค้างค่าสูงสุด",
                        checked = cfg.peakHoldEnabled,
                        activeColor = SignalEmerald,
                        onClick = { onUpdateConfig(cfg.copy(peakHoldEnabled = !cfg.peakHoldEnabled)) }
                    )
                    ConsoleToggleChip(
                        label = "แสดง RTA ซ้อน",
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
