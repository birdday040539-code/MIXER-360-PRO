package com.example.ui.pages.graphiceq

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.engine.EqMath
import com.example.audio.models.GraphicEqParameters
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioModuleCard
import com.example.ui.components.VerticalStudioFader
import com.example.ui.state.MixerUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioChannelElevated
import com.example.ui.theme.StudioChannelStrip
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs

@Composable
fun GraphicEqScreen(
    uiState: MixerUiState,
    onBandGainChange: (Int, Float) -> Unit,
    onFlatten: () -> Unit,
    onReset: () -> Unit,
    onToggleBypass: () -> Unit,
    onApplyPreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val geq = uiState.graphicEq
    val labels = GraphicEqParameters.ISO_31_LABELS

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("page_04_graphic_eq")
    ) {
        val isLandscapeOrWide = maxWidth >= 600.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header & Controls
            StudioModuleCard(
                title = "04 GRAPHIC EQ (31-BAND ISO 1/3 OCT)",
                subtitle = "Preset: ${geq.activePresetName} • Range ±15 dB • Double-tap fader to zero",
                accentColor = if (geq.bypassed) SignalAmber else SignalCyan,
                headerAction = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LedStatusPill(
                            label = if (geq.bypassed) "BYPASSED" else "ACTIVE",
                            ledColor = if (geq.bypassed) SignalAmber else SignalEmerald,
                            onClick = onToggleBypass,
                            modifier = Modifier.testTag("geq_bypass_button")
                        )
                        OutlinedButton(
                            onClick = onFlatten,
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("geq_flat_button")
                        ) {
                            Text("Flat", fontSize = 11.sp, color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = onReset,
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("geq_reset_button")
                        ) {
                            Text("Reset", fontSize = 11.sp, color = TextPrimary)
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
                    EqMath.graphicPresets.keys.forEach { preset ->
                        ConsoleToggleChip(
                            label = preset,
                            checked = geq.activePresetName == preset && !geq.bypassed,
                            activeColor = SignalCyan,
                            onClick = { onApplyPreset(preset) }
                        )
                    }
                }

                // 31-Band Contour Overview Bar (visible in both orientations)
                if (!isLandscapeOrWide) {
                    Spacer(modifier = Modifier.height(8.dp))
                    GraphicEqMiniContourBar(
                        gains = geq.bandGainsDb,
                        bypassed = geq.bypassed
                    )
                }
            }

            // Fader Bank Surface
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                color = StudioChannelStrip,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                if (isLandscapeOrWide) {
                    // Landscape Mode: Show ALL 31 bands simultaneously across the full width!
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DbScaleColumn(modifier = Modifier.width(34.dp))
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            geq.bandGainsDb.forEachIndexed { idx, gain ->
                                CompactLandscapeBandSlider(
                                    label = labels[idx],
                                    gainDb = gain,
                                    enabled = !geq.bypassed,
                                    showDbReadout = uiState.uiSettings.showDbReadouts,
                                    onGainChange = { onBandGainChange(idx, it) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .testTag("geq_band_$idx")
                                )
                            }
                        }
                        DbScaleColumn(modifier = Modifier.width(34.dp))
                    }
                } else {
                    // Portrait Mode: Fixed dB scale + smooth scrollable bank of touch-friendly studio faders
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                    ) {
                        val baseFaderHeight = (maxHeight - 54.dp).coerceIn(110.dp, 220.dp)
                        val adaptiveFaderHeight = if (uiState.uiSettings.compactFaders) {
                            (baseFaderHeight * 0.78f).coerceAtLeast(96.dp)
                        } else {
                            baseFaderHeight
                        }
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DbScaleColumn(modifier = Modifier.width(36.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(if (uiState.uiSettings.compactFaders) 3.dp else 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                geq.bandGainsDb.forEachIndexed { idx, gain ->
                                    val bandColor = when {
                                        abs(gain) < 0.1f -> SignalCyan
                                        gain > 0f -> SignalEmerald
                                        else -> SignalAmber
                                    }
                                    VerticalStudioFader(
                                        label = labels[idx],
                                        value = gain,
                                        valueRange = -15f..15f,
                                        defaultValue = 0f,
                                        valueText = String.format(java.util.Locale.US, "%+.1f", gain),
                                        onValueChange = { onBandGainChange(idx, it) },
                                        faderHeight = adaptiveFaderHeight,
                                        accentColor = bandColor,
                                        enabled = !geq.bypassed,
                                        showValueText = uiState.uiSettings.showDbReadouts,
                                        testTag = "geq_band_$idx"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GraphicEqMiniContourBar(
    gains: List<Float>,
    bypassed: Boolean
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(StudioInsetWell)
            .border(1.dp, StudioBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        val midY = size.height / 2f
        drawLine(
            color = StudioBorder,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
        val step = size.width / gains.size.coerceAtLeast(1)
        gains.forEachIndexed { idx, g ->
            val norm = (g / 15f).coerceIn(-1f, 1f)
            val barH = abs(norm) * (size.height / 2f - 2.dp.toPx())
            val top = if (norm >= 0f) midY - barH else midY
            val color = when {
                bypassed -> TextMuted
                norm > 0f -> SignalCyan
                norm < 0f -> SignalAmber
                else -> StudioBorder
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(idx * step + 1.dp.toPx(), top),
                size = Size((step - 2.dp.toPx()).coerceAtLeast(2f), barH.coerceAtLeast(1.5.dp.toPx())),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
        }
    }
}

@Composable
private fun DbScaleColumn(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxHeight().padding(vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        listOf("+15", "+10", "+5", "0", "-5", "-10", "-15").forEach { mark ->
            Text(
                text = mark,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                fontWeight = if (mark == "0") FontWeight.Bold else FontWeight.Normal,
                color = if (mark == "0") SignalAmber else TextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CompactLandscapeBandSlider(
    label: String,
    gainDb: Float,
    enabled: Boolean,
    showDbReadout: Boolean = true,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentGain by rememberUpdatedState(gainDb)
    val currentOnChange by rememberUpdatedState(onGainChange)
    val norm = ((gainDb + 15f) / 30f).coerceIn(0f, 1f)
    val activeColor = when {
        !enabled -> TextMuted
        abs(gainDb) < 0.2f -> SignalCyan
        gainDb > 0f -> SignalEmerald
        else -> SignalAmber
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showDbReadout) {
            Text(
                text = String.format(java.util.Locale.US, "%+.0f", gainDb),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 8.sp,
                color = if (abs(gainDb) >= 0.5f) activeColor else TextMuted,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioInsetWell)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { currentOnChange(0f) },
                        onTap = { offset ->
                            val usable = size.height.toFloat().coerceAtLeast(1f)
                            val n = (1f - offset.y / usable).coerceIn(0f, 1f)
                            currentOnChange(-15f + n * 30f)
                        }
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val usable = size.height.toFloat().coerceAtLeast(1f)
                        val curNorm = ((currentGain + 15f) / 30f).coerceIn(0f, 1f)
                        val nextNorm = (curNorm - dragAmount / usable).coerceIn(0f, 1f)
                        currentOnChange(-15f + nextNorm * 30f)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val midY = size.height / 2f
                val cx = size.width / 2f
                drawLine(
                    color = SignalAmber.copy(alpha = 0.45f),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.dp.toPx()
                )
                val capY = size.height * (1f - norm)
                val fillTop = minOf(capY, midY)
                val fillH = abs(capY - midY)
                drawRect(
                    color = activeColor.copy(alpha = 0.45f),
                    topLeft = Offset(cx - 2.dp.toPx(), fillTop),
                    size = Size(4.dp.toPx(), fillH)
                )
                drawRoundRect(
                    color = if (enabled) StudioChannelElevated else Color(0xFF1A1F29),
                    topLeft = Offset(2.dp.toPx(), (capY - 5.dp.toPx()).coerceIn(0f, size.height - 10.dp.toPx())),
                    size = Size((size.width - 4.dp.toPx()).coerceAtLeast(4f), 10.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx())
                )
                drawLine(
                    color = activeColor,
                    start = Offset(3.dp.toPx(), capY.coerceIn(5.dp.toPx(), size.height - 5.dp.toPx())),
                    end = Offset((size.width - 3.dp.toPx()).coerceAtLeast(3.dp.toPx()), capY.coerceIn(5.dp.toPx(), size.height - 5.dp.toPx())),
                    strokeWidth = 1.6.dp.toPx()
                )
            }
        }
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 8.sp,
            color = TextSecondary,
            maxLines = 1
        )
    }
}
