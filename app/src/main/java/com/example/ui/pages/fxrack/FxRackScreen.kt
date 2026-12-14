package com.example.ui.pages.fxrack

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.engine.FxLibrary
import com.example.audio.models.FxRoutingMode
import com.example.audio.models.FxSlotParameters
import com.example.audio.models.FxType
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioModuleCard
import com.example.ui.state.MixerUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioChannelStrip
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.StudioRackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun FxRackScreen(
    uiState: MixerUiState,
    onToggleSlotEnabled: (Int) -> Unit,
    onToggleRoutingMode: (Int) -> Unit,
    onChangeSlotType: (Int, FxType) -> Unit,
    onUpdateSlotLevels: (Int, Float?, Float?, Float?, Float?, Float?) -> Unit,
    onEditSlot: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var libraryDialogSlotIndex by remember { mutableStateOf<Int?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("page_05_fx_rack")
    ) {
        val isWide = maxWidth >= 760.dp
        val activeCount = uiState.fxSlots.count { it.enabled }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StudioModuleCard(
                    title = "05 HYBRID FX RACK (8 SLOTS)",
                    subtitle = "$activeCount / 8 Slots Active • Insert & Send/Return Matrix",
                    accentColor = SignalViolet,
                    headerAction = {
                        LedStatusPill(
                            label = "FX LIBRARY: ${FxLibrary.algorithms.size} ALGOS",
                            ledColor = SignalCyan
                        )
                    }
                ) {
                    Text(
                        text = "Each slot supports independent Input/Output trim, Wet/Dry, Send/Return bus levels, Insert vs Send/Return mode, and full parameter editing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            if (isWide) {
                val pairs = uiState.fxSlots.chunked(2)
                items(pairs) { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowPair.forEach { slot ->
                            FxSlotCard(
                                slot = slot,
                                onToggleEnabled = { onToggleSlotEnabled(slot.slotIndex) },
                                onToggleRouting = { onToggleRoutingMode(slot.slotIndex) },
                                onOpenLibrary = { libraryDialogSlotIndex = slot.slotIndex },
                                onUpdateLevels = { inp, out, wet, snd, ret ->
                                    onUpdateSlotLevels(slot.slotIndex, inp, out, wet, snd, ret)
                                },
                                onEdit = { onEditSlot(slot.slotIndex) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowPair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(uiState.fxSlots, key = { it.slotIndex }) { slot ->
                    FxSlotCard(
                        slot = slot,
                        onToggleEnabled = { onToggleSlotEnabled(slot.slotIndex) },
                        onToggleRouting = { onToggleRoutingMode(slot.slotIndex) },
                        onOpenLibrary = { libraryDialogSlotIndex = slot.slotIndex },
                        onUpdateLevels = { inp, out, wet, snd, ret ->
                            onUpdateSlotLevels(slot.slotIndex, inp, out, wet, snd, ret)
                        },
                        onEdit = { onEditSlot(slot.slotIndex) }
                    )
                }
            }
        }
    }

    libraryDialogSlotIndex?.let { slotIdx ->
        val currentSlot = uiState.fxSlots.getOrNull(slotIdx)
        if (currentSlot != null) {
            AlertDialog(
                onDismissRequest = { libraryDialogSlotIndex = null },
                containerColor = StudioRackSurface,
                title = {
                    Text(
                        text = "FX Library • Slot ${slotIdx + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Select DSP effect algorithm (${FxLibrary.algorithms.size} Build-002 ready modules):",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FxType.entries.forEach { type ->
                            val spec = FxLibrary.getSpec(type)
                            val selected = currentSlot.fxType == type
                            Surface(
                                onClick = {
                                    onChangeSlotType(slotIdx, type)
                                    libraryDialogSlotIndex = null
                                },
                                color = if (selected) SignalViolet.copy(alpha = 0.16f) else StudioInsetWell,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) SignalViolet else StudioBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = type.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) SignalViolet else TextPrimary
                                        )
                                        Text(
                                            text = spec.dspModuleId,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp,
                                            color = TextMuted
                                        )
                                    }
                                    Text(
                                        text = type.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { libraryDialogSlotIndex = null }) {
                        Text("Close", color = SignalCyan)
                    }
                }
            )
        }
    }
}

@Composable
private fun FxSlotCard(
    slot: FxSlotParameters,
    onToggleEnabled: () -> Unit,
    onToggleRouting: () -> Unit,
    onOpenLibrary: () -> Unit,
    onUpdateLevels: (Float?, Float?, Float?, Float?, Float?) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (slot.enabled) SignalViolet else TextMuted

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fx_rack_slot_${slot.slotIndex}"),
        color = StudioRackSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (slot.enabled) SignalViolet.copy(alpha = 0.45f) else StudioBorder)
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
                    Surface(
                        color = StudioInsetWell,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "FX ${slot.slotIndex + 1}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = slot.customName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${slot.fxType.category} • ${slot.activePresetName}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LedStatusPill(
                        label = if (slot.enabled) "ON" else "BYPASS",
                        ledColor = if (slot.enabled) SignalEmerald else SignalAmber,
                        isActive = true,
                        onClick = onToggleEnabled,
                        modifier = Modifier.testTag("fx_slot_enable_${slot.slotIndex}")
                    )
                    Button(
                        onClick = onEdit,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalCyan.copy(alpha = 0.16f),
                            contentColor = SignalCyan
                        ),
                        border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("fx_slot_edit_${slot.slotIndex}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit FX", modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit", fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Mode & Type Selection Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConsoleToggleChip(
                    label = slot.routingMode.label,
                    checked = slot.routingMode == FxRoutingMode.SEND_RETURN,
                    activeColor = SignalAmber,
                    testTag = "fx_slot_mode_${slot.slotIndex}",
                    onClick = onToggleRouting
                )
                OutlinedButton(
                    onClick = onOpenLibrary,
                    border = BorderStroke(1.dp, StudioBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .weight(1f)
                        .testTag("fx_slot_type_btn_${slot.slotIndex}")
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(15.dp), tint = SignalViolet)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Type: ${slot.fxType.displayName}",
                        fontSize = 11.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Wet/Dry + Input/Output + Send/Return compact studio strips
            Surface(
                color = StudioChannelStrip,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    RackParamSliderRow(
                        label = "WET / DRY",
                        valueText = "${slot.wetDryPercent.toInt()}%",
                        value = slot.wetDryPercent,
                        range = 0f..100f,
                        enabled = slot.enabled,
                        onValueChange = { onUpdateLevels(null, null, it, null, null) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            RackParamSliderRow(
                                label = "IN",
                                valueText = String.format(java.util.Locale.US, "%+.1f dB", slot.inputLevelDb),
                                value = slot.inputLevelDb,
                                range = -24f..12f,
                                enabled = slot.enabled,
                                onValueChange = { onUpdateLevels(it, null, null, null, null) }
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            RackParamSliderRow(
                                label = "OUT",
                                valueText = String.format(java.util.Locale.US, "%+.1f dB", slot.outputLevelDb),
                                value = slot.outputLevelDb,
                                range = -24f..12f,
                                enabled = slot.enabled,
                                onValueChange = { onUpdateLevels(null, it, null, null, null) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            RackParamSliderRow(
                                label = "SEND",
                                valueText = String.format(java.util.Locale.US, "%+.1f dB", slot.sendLevelDb),
                                value = slot.sendLevelDb,
                                range = -60f..6f,
                                enabled = slot.enabled,
                                onValueChange = { onUpdateLevels(null, null, null, it, null) }
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            RackParamSliderRow(
                                label = "RET",
                                valueText = String.format(java.util.Locale.US, "%+.1f dB", slot.returnLevelDb),
                                value = slot.returnLevelDb,
                                range = -60f..6f,
                                enabled = slot.enabled,
                                onValueChange = { onUpdateLevels(null, null, null, null, it) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RackParamSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = TextSecondary)
            Text(
                valueText,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = if (enabled) SignalCyan else TextMuted
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = SignalViolet,
                activeTrackColor = SignalViolet,
                inactiveTrackColor = StudioInsetWell
            ),
            modifier = Modifier.height(36.dp)
        )
    }
}
