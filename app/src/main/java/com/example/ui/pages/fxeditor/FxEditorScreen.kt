package com.example.ui.pages.fxeditor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.engine.FxLibrary
import com.example.audio.models.FxType
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioModuleCard
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.state.MixerUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioChannelStrip
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Fxแก้ไขorScreen(
    uiState: MixerUiState,
    onSelectSlot: (Int) -> Unit,
    onChangeFxชนิด: (Int, FxType) -> Unit,
    onToggleEnabled: (Int) -> Unit,
    onUpdateParam: (Int, String, Float) -> Unit,
    onUpdateLevels: (Int, Float?, Float?, Float?, Float?) -> Unit,
    onSwitchBank: (Int, String) -> Unit,
    onCopyActiveBank: (Int) -> Unit,
    onApplyพรีเซ็ต: (Int, String) -> Unit,
    onรีเซ็ตSlot: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val slotIdx = uiState.selectedFxSlotIndex.coerceIn(0, uiState.fxSlots.lastIndex)
    val slot = uiState.fxSlots[slotIdx]
    val spec = FxLibrary.getSpec(slot.fxType)
    val activeParams = slot.currentParams()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
            .testTag("page_06_fx_editor"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Slot selector strip (เอฟเฟกต์ 1..8)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            uiState.fxSlots.forEach { s ->
                val sel = s.slotIndex == slotIdx
                Surface(
                    onClick = { onSelectSlot(s.slotIndex) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (sel) SignalViolet.copy(alpha = 0.2f) else StudioChannelStrip,
                    border = BorderStroke(1.dp, if (sel) SignalViolet else StudioBorder),
                    modifier = Modifier.testTag("fx_editor_slot_tab_${s.slotIndex}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "เอฟเฟกต์ ${s.slotIndex + 1}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = if (sel) SignalViolet else TextPrimary
                        )
                        Text(
                            text = s.fxType.displayName.substringBefore(' '),
                            fontSize = 9.sp,
                            color = if (s.enabled) TextSecondary else TextMuted
                        )
                    }
                }
            }
        }

        // เอฟเฟกต์ Title, Bypass, รีเซ็ต, A/B Compare
        StudioModuleCard(
            title = "06 ตั้งค่า เอฟเฟกต์OR • SLOT ${slotIdx + 1}: ${slot.fxType.displayName}",
            subtitle = "${spec.dspModuleId} • ${slot.routingMode.label} • พรีเซ็ต: ${slot.activePresetName}",
            accentColor = if (slot.enabled) SignalViolet else SignalAmber,
            headerAction = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LedStatusPill(
                        label = if (slot.enabled) "เปิดใช้งาน" else "ข้ามเอฟเฟกต์ED",
                        ledColor = if (slot.enabled) SignalEmerald else SignalAmber,
                        onClick = { onToggleEnabled(slotIdx) },
                        modifier = Modifier.testTag("fx_editor_bypass_btn")
                    )
                    OutlinedButton(
                        onClick = { onรีเซ็ตSlot(slotIdx) },
                        border = BorderStroke(1.dp, StudioBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("fx_editor_reset_btn")
                    ) {
                        Text("รีเซ็ต", fontSize = 11.sp, color = TextPrimary)
                    }
                }
            }
        ) {
            // A / B Compare Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConsoleToggleChip(
                        label = "ชุด A",
                        checked = slot.activeBank == "A",
                        activeColor = SignalCyan,
                        testTag = "fx_editor_bank_a",
                        onClick = { onSwitchBank(slotIdx, "A") }
                    )
                    ConsoleToggleChip(
                        label = "ชุด B",
                        checked = slot.activeBank == "B",
                        activeColor = SignalAmber,
                        testTag = "fx_editor_bank_b",
                        onClick = { onSwitchBank(slotIdx, "B") }
                    )
                }
                OutlinedButton(
                    onClick = { onCopyActiveBank(slotIdx) },
                    border = BorderStroke(1.dp, StudioBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (slot.activeBank == "A") "Copy A → B" else "Copy B → A",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // เอฟเฟกต์ Type Switcher (swaps parameter controls dynamically)
            Text(
                text = "เอฟเฟกต์ ALGORITHM TYPE",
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
                FxType.entries.forEach { type ->
                    ConsoleToggleChip(
                        label = type.displayName,
                        checked = slot.fxType == type,
                        activeColor = SignalViolet,
                        testTag = "fx_type_chip_${type.name}",
                        onClick = { onChangeFxType(slotIdx, type) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // เอฟเฟกต์ Type Presets
            Text(
                text = "ALGORITHM ตั้งค่า",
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
                spec.presets.forEach { preset ->
                    ConsoleToggleChip(
                        label = preset.name,
                        checked = slot.activePresetName == preset.name,
                        activeColor = SignalCyan,
                        onClick = { onApplyPreset(slotIdx, preset.name) }
                    )
                }
            }
        }

        // Dynamic Algorithm Parameter Controls
        StudioModuleCard(
            title = "${slot.fxType.displayName.uppercase()} พารามิเตอร์",
            subtitle = "แตะปุ่มหมุนสองครั้งเพื่อตั้งค่าพารามิเตอร์นั้นใหม่",
            accentColor = SignalCyan
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                spec.parameters.forEach { pDef ->
                    val currentValue = activeParams[pDef.key] ?: pDef.defaultValue
                    if (pDef.isToggle) {
                        Surface(
                            color = StudioChannelStrip,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(pDef.label, color = TextPrimary, fontSize = 13.sp)
                                Switch(
                                    checked = currentValue >= 0.5f,
                                    onตรวจสอบedChange = { checked ->
                                        onUpdateParam(slotIdx, pDef.key, if (checked) 1f else 0f)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = StudioInsetWell,
                                        checkedTrackColor = SignalCyan
                                    )
                                )
                            }
                        }
                    } else {
                        Box(modifier = Modifier.width(96.dp), contentAlignment = Alignment.Center) {
                            StudioRotaryKnob(
                                label = pDef.label.uppercase(),
                                value = currentValue,
                                valueRange = pDef.min..pDef.max,
                                defaultValue = pDef.defaultValue,
                                valueFormatter = { v -> formatFxParam(v, pDef.unit) },
                                onValueChange = { v -> onUpdateParam(slotIdx, pDef.key, v) },
                                accentColor = SignalCyan,
                                enabled = slot.enabled,
                                testTag = "fx_param_${pDef.key}"
                            )
                        }
                    }
                }
            }
        }

        // มิกเซอร์ I/O, Wet/Dry, Mix Stage
        StudioModuleCard(
            title = "INPUT / OUTPUT & เอฟเฟกต์ / เสียงต้นฉบับ MIX",
            subtitle = "ระดับเกนและการผสมสัญญาณแบบขนาน",
            accentColor = SignalEmerald
        ) {
            แก้ไขorLevelSlider(
                label = "เอฟเฟกต์ / เสียงต้นฉบับ",
                valueText = "${slot.wetDryPercent.toInt()}%",
                value = slot.wetDryPercent,
                range = 0f..100f,
                onValueChange = { onUpdateLevels(slotIdx, null, null, it, null) }
            )
            แก้ไขorLevelSlider(
                label = "ระดับมิกซ์",
                valueText = "${slot.mixPercent.toInt()}%",
                value = slot.mixPercent,
                range = 0f..100f,
                onValueChange = { onUpdateLevels(slotIdx, null, null, null, it) }
            )
            แก้ไขorLevelSlider(
                label = "INPUT เกน",
                valueText = String.format(java.util.Locale.US, "%+.1f dB", slot.inputLevelDb),
                value = slot.inputLevelDb,
                range = -24f..12f,
                onValueChange = { onUpdateLevels(slotIdx, it, null, null, null) }
            )
            แก้ไขorLevelSlider(
                label = "OUTPUT เกน",
                valueText = String.format(java.util.Locale.US, "%+.1f dB", slot.outputLevelDb),
                value = slot.outputLevelDb,
                range = -24f..12f,
                onValueChange = { onUpdateLevels(slotIdx, null, it, null, null) }
            )
        }
    }
}

@Composable
private fun แก้ไขorLevelSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ปิดdFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = TextSecondary)
            Text(valueText, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = SignalCyan)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = SignalEmerald,
                activeTrackColor = SignalEmerald,
                inactiveTrackColor = StudioInsetWell
            )
        )
    }
}

private fun formatFxParam(value: Float, unit: String): String {
    return when {
        unit == "Hz" && value >= 1000f -> String.format(java.util.Locale.US, "%.1fk Hz", value / 1000f)
        unit == "Hz" -> "${value.toInt()} Hz"
        unit == "%" -> "${value.toInt()}%"
        unit == "s" -> String.format(java.util.Locale.US, "%.2f s", value)
        unit == ":1" -> String.format(java.util.Locale.US, "%.1f:1", value)
        unit == "v" || unit == "stg" -> "${value.toInt()} $unit"
        else -> String.format(java.util.Locale.US, "%.1f %s", value, unit)
    }
}
