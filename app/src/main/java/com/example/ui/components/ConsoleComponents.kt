package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderBright
import com.example.ui.theme.StudioChannelElevated
import com.example.ui.theme.StudioChannelStrip
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.StudioRackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun StudioModuleCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accentColor: Color = SignalCyan,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        color = StudioRackSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, StudioBorderBright.copy(alpha = 0.65f)),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accentColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (headerAction != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    headerAction()
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun LedStatusPill(
    label: String,
    ledColor: Color,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val bgColor = if (isActive) ledColor.copy(alpha = 0.14f) else StudioInsetWell
    val borderColor = if (isActive) ledColor.copy(alpha = 0.5f) else StudioBorder
    val baseModifier = modifier
        .clip(RoundedCornerShape(50))
        .background(bgColor)
        .border(1.dp, borderColor, RoundedCornerShape(50))
        .let { m ->
            if (onClick != null) m.clickable(onClick = onClick) else m
        }
        .padding(horizontal = 10.dp, vertical = 5.dp)

    Row(
        modifier = baseModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (isActive) ledColor else TextMuted)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            color = if (isActive) ledColor else TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun ConsoleToggleChip(
    label: String,
    checked: Boolean,
    activeColor: Color = SignalCyan,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .height(38.dp)
            .let { if (testTag != null) it.testTag(testTag) else it },
        shape = RoundedCornerShape(8.dp),
        color = if (checked) activeColor.copy(alpha = 0.18f) else StudioChannelStrip,
        border = BorderStroke(1.dp, if (checked) activeColor else StudioBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (checked) activeColor else TextMuted)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = if (checked) activeColor else TextSecondary
            )
        }
    }
}

@Composable
fun StudioRotaryKnob(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    valueFormatter: (Float) -> String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = SignalCyan,
    knobSize: Dp = 60.dp,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val currentVal by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    var dragNormalized by remember(valueRange) { mutableFloatStateOf(0f) }

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val normalized = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .let { if (testTag != null) it.testTag(testTag) else it }
            .semantics { contentDescription = "$label ${valueFormatter(value)}" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(knobSize)
                .pointerInput(enabled, valueRange, defaultValue) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { currentOnChange(defaultValue) }
                    )
                }
                .pointerInput(enabled, valueRange) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = {
                            dragNormalized = ((currentVal - valueRange.start) / span).coerceIn(0f, 1f)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val delta = (-dragAmount.y + dragAmount.x * 0.5f) / 140f
                            dragNormalized = (dragNormalized + delta).coerceIn(0f, 1f)
                            val newVal = valueRange.start + dragNormalized * span
                            currentOnChange(newVal)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokeW = 4.dp.toPx()
                val pad = strokeW / 2f + 2.dp.toPx()
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                val topLeft = Offset(pad, pad)
                val startAngle = 135f
                val totalSweep = 270f

                // Track arc
                drawArc(
                    color = StudioBorder,
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                // Active arc
                drawArc(
                    color = if (enabled) accentColor else TextMuted,
                    startAngle = startAngle,
                    sweepAngle = totalSweep * normalized,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // Hardware cap circle
                val center = Offset(size.width / 2f, size.height / 2f)
                val capRadius = (size.minDimension / 2f) - 8.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(StudioChannelElevated, StudioInsetWell),
                        center = center,
                        radius = capRadius.coerceAtLeast(1f)
                    ),
                    radius = capRadius.coerceAtLeast(1f),
                    center = center
                )
                drawCircle(
                    color = StudioBorderBright,
                    radius = capRadius.coerceAtLeast(1f),
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )

                // Pointer line
                val angleRad = ((startAngle + totalSweep * normalized) * PI / 180.0).toFloat()
                val lineStart = Offset(
                    center.x + cos(angleRad) * (capRadius * 0.25f),
                    center.y + sin(angleRad) * (capRadius * 0.25f)
                )
                val lineEnd = Offset(
                    center.x + cos(angleRad) * (capRadius * 0.86f),
                    center.y + sin(angleRad) * (capRadius * 0.86f)
                )
                drawLine(
                    color = if (enabled) accentColor else TextMuted,
                    start = lineStart,
                    end = lineEnd,
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = valueFormatter(value),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            color = if (enabled) TextPrimary else TextMuted,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun VerticalStudioFader(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    valueText: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    faderHeight: Dp = 170.dp,
    accentColor: Color = SignalCyan,
    enabled: Boolean = true,
    showUnityMarker: Boolean = true,
    showValueText: Boolean = true,
    testTag: String? = null
) {
    val currentVal by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val normalized = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val unityNormalized = ((0f - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .let { if (testTag != null) it.testTag(testTag) else it }
            .semantics { contentDescription = "$label $valueText" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showValueText) {
            Text(
                text = valueText,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                color = if (enabled) accentColor else TextMuted,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(faderHeight)
                .clip(RoundedCornerShape(8.dp))
                .background(StudioInsetWell)
                .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                .pointerInput(enabled, valueRange, defaultValue) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { currentOnChange(defaultValue) },
                        onTap = { offset ->
                            val usableH = (size.height - 28.dp.toPx()).coerceAtLeast(1f)
                            val topPad = 14.dp.toPx()
                            val n = (1f - ((offset.y - topPad) / usableH)).coerceIn(0f, 1f)
                            currentOnChange(valueRange.start + n * span)
                        }
                    )
                }
                .pointerInput(enabled, valueRange) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val usableH = (size.height - 28.dp.toPx()).coerceAtLeast(1f)
                        val curNorm = ((currentVal - valueRange.start) / span).coerceIn(0f, 1f)
                        val nextNorm = (curNorm - (dragAmount / usableH)).coerceIn(0f, 1f)
                        currentOnChange(valueRange.start + nextNorm * span)
                    }
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val trackX = size.width / 2f
                val topPad = 14.dp.toPx()
                val bottomPad = size.height - 14.dp.toPx()
                val usableH = (bottomPad - topPad).coerceAtLeast(1f)

                // Tick marks
                for (i in 0..8) {
                    val y = topPad + (usableH * i / 8f)
                    drawLine(
                        color = StudioBorder,
                        start = Offset(6.dp.toPx(), y),
                        end = Offset(13.dp.toPx(), y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = StudioBorder,
                        start = Offset(size.width - 13.dp.toPx(), y),
                        end = Offset(size.width - 6.dp.toPx(), y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // 0 dB unity marker
                if (showUnityMarker && 0f in valueRange) {
                    val unityY = bottomPad - unityNormalized * usableH
                    drawLine(
                        color = SignalAmber.copy(alpha = 0.6f),
                        start = Offset(4.dp.toPx(), unityY),
                        end = Offset(size.width - 4.dp.toPx(), unityY),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }

                // Recessed fader slot
                drawRoundRect(
                    color = Color(0xFF040609),
                    topLeft = Offset(trackX - 2.5.dp.toPx(), topPad),
                    size = Size(5.dp.toPx(), usableH),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )

                // Active glow fill from bottom or unity
                val capCenterY = bottomPad - normalized * usableH
                val activeFillColor = if (enabled) accentColor.copy(alpha = 0.45f) else TextMuted.copy(alpha = 0.25f)
                if (showUnityMarker && 0f in valueRange) {
                    val unityY = bottomPad - unityNormalized * usableH
                    val fillTop = minOf(capCenterY, unityY)
                    val fillH = kotlin.math.abs(capCenterY - unityY)
                    drawRect(
                        color = activeFillColor,
                        topLeft = Offset(trackX - 1.8.dp.toPx(), fillTop),
                        size = Size(3.6.dp.toPx(), fillH)
                    )
                } else {
                    drawRect(
                        color = activeFillColor,
                        topLeft = Offset(trackX - 1.8.dp.toPx(), capCenterY),
                        size = Size(3.6.dp.toPx(), (bottomPad - capCenterY).coerceAtLeast(0f))
                    )
                }

                // Hardware fader cap
                val capW = 28.dp.toPx()
                val capH = 16.dp.toPx()
                val capLeft = trackX - capW / 2f
                val capTop = capCenterY - capH / 2f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(StudioChannelElevated, StudioChannelStrip, StudioInsetWell),
                        startY = capTop,
                        endY = capTop + capH
                    ),
                    topLeft = Offset(capLeft, capTop),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
                drawRoundRect(
                    color = if (enabled) accentColor else StudioBorderBright,
                    topLeft = Offset(capLeft, capTop),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                // Center cap line
                drawLine(
                    color = if (enabled) accentColor else TextMuted,
                    start = Offset(capLeft + 4.dp.toPx(), capCenterY),
                    end = Offset(capLeft + capW - 4.dp.toPx(), capCenterY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            color = TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun StudioLevelMeterBar(
    channelLabel: String,
    levelDb: Float?,
    clipped: Boolean,
    modifier: Modifier = Modifier,
    segmentCount: Int = 18
) {
    val activeSegments = if (levelDb == null) {
        0
    } else {
        val norm = ((levelDb + 60f) / 60f).coerceIn(0f, 1f)
        (norm * segmentCount).roundToInt()
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = channelLabel,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = TextSecondary,
            modifier = Modifier.width(16.dp)
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .height(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioInsetWell)
                .border(1.dp, StudioBorder, RoundedCornerShape(4.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (i in 0 until segmentCount) {
                val ratio = i.toFloat() / segmentCount
                val segColor = when {
                    ratio >= 0.85f -> SignalCoral
                    ratio >= 0.65f -> SignalAmber
                    else -> SignalEmerald
                }
                val isLit = i < activeSegments
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(if (isLit) segColor else segColor.copy(alpha = 0.12f))
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(width = 18.dp, height = 12.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (clipped) SignalCoral else StudioInsetWell)
                .border(1.dp, if (clipped) SignalCoral else StudioBorder, RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "PK",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 7.sp,
                color = if (clipped) StudioInsetWell else TextMuted
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (levelDb == null) "-∞ dB" else String.format(java.util.Locale.US, "%+.1f", levelDb),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = if (levelDb == null) TextMuted else TextPrimary,
            modifier = Modifier.width(46.dp),
            textAlign = TextAlign.End
        )
    }
}

/**
 * Compact Behringer X32-style stereo LED bar meter for the console meter bridge.
 */
@Composable
fun X32CompactMeterBridge(
    leftDb: Float?,
    rightDb: Float?,
    clippedLeft: Boolean,
    clippedRight: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(StudioInsetWell)
            .border(1.dp, StudioBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        X32TinyMeterRow("L", leftDb, clippedLeft)
        X32TinyMeterRow("R", rightDb, clippedRight)
    }
}

@Composable
private fun X32TinyMeterRow(
    label: String,
    levelDb: Float?,
    clipped: Boolean
) {
    val segments = 10
    val litCount = if (levelDb == null) 0 else (((levelDb + 54f) / 54f).coerceIn(0f, 1f) * segments).roundToInt()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = if (clipped) SignalCoral else TextMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
            for (i in 0 until segments) {
                val frac = i.toFloat() / segments
                val segColor = when {
                    frac >= 0.8f -> SignalCoral
                    frac >= 0.6f -> SignalAmber
                    else -> SignalEmerald
                }
                Box(
                    modifier = Modifier
                        .size(width = 5.dp, height = 5.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (i < litCount) segColor else segColor.copy(alpha = 0.14f))
                )
            }
        }
    }
}

/**
 * Tactile backlit hardware button modeled after Behringer X32 SEL / MUTE / ON keys.
 */
@Composable
fun X32BacklitButton(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inactiveColor: Color = StudioChannelStrip
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(5.dp),
        color = if (active) activeColor.copy(alpha = 0.24f) else inactiveColor,
        border = BorderStroke(
            width = if (active) 1.4.dp else 1.dp,
            color = if (active) activeColor else StudioBorderBright.copy(alpha = 0.6f)
        ),
        modifier = modifier.height(32.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = if (active) activeColor else TextSecondary,
                maxLines = 1
            )
        }
    }
}

/**
 * Authentic Behringer X32-inspired vertical Channel Strip with backlit ON/MUTE key,
 * motorized-style fader track, and color-coded LCD Scribble Strip.
 */
@Composable
fun X32ChannelStrip(
    channelCode: String,
    title: String,
    subtitle: String,
    scribbleColor: Color,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    valueText: String,
    isChannelActive: Boolean,
    activeButtonLabel: String,
    inactiveButtonLabel: String,
    activeButtonColor: Color,
    onToggleActive: () -> Unit,
    onValueChange: (Float) -> Unit,
    onSelectChannel: () -> Unit,
    modifier: Modifier = Modifier,
    faderHeight: Dp = 148.dp,
    showDbReadout: Boolean = true,
    invertToggleColor: Boolean = false,
    testTagPrefix: String? = null
) {
    val toggleLit = if (invertToggleColor) !isChannelActive else isChannelActive
    val toggleLabel = if (isChannelActive) activeButtonLabel else inactiveButtonLabel

    Surface(
        modifier = modifier.width(86.dp),
        shape = RoundedCornerShape(8.dp),
        color = StudioChannelStrip,
        border = BorderStroke(1.dp, StudioBorderBright.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Channel Header + SEL / EDIT badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioInsetWell)
                    .clickable(onClick = onSelectChannel)
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = channelCode,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = scribbleColor
                )
                Text(
                    text = "SEL",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 8.sp,
                    color = TextSecondary
                )
            }

            // Backlit Hardware ON / MUTE Button
            X32BacklitButton(
                label = toggleLabel,
                active = toggleLit,
                activeColor = activeButtonColor,
                onClick = onToggleActive,
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (testTagPrefix != null) it.testTag("${testTagPrefix}_toggle") else it }
            )

            // Recessed Fader Well
            VerticalStudioFader(
                label = subtitle,
                value = value,
                valueRange = valueRange,
                defaultValue = defaultValue,
                valueText = valueText,
                onValueChange = onValueChange,
                faderHeight = faderHeight,
                accentColor = if (isChannelActive) scribbleColor else TextMuted,
                enabled = true,
                showValueText = showDbReadout,
                testTag = testTagPrefix?.let { "${it}_fader" }
            )

            // X32 Color-Coded LCD Scribble Strip
            Surface(
                onClick = onSelectChannel,
                shape = RoundedCornerShape(5.dp),
                color = scribbleColor.copy(alpha = if (isChannelActive) 0.22f else 0.08f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isChannelActive) scribbleColor else StudioBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (testTagPrefix != null) it.testTag("${testTagPrefix}_scribble") else it }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (isChannelActive) TextPrimary else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

