package com.example.ui.pages.presetsettings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.audio.models.AudioBackendTarget
import com.example.audio.models.DspConfiguration
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.PipelineStage
import com.example.audio.models.UiSettings
import com.example.data.local.PresetEntity
import com.example.data.local.SceneEntity
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioModuleCard
import com.example.ui.navigation.MixerPage
import com.example.ui.state.MixerUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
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
fun PresetSettingsScreen(
    uiState: MixerUiState,
    onSavePreset: (String) -> Unit,
    onLoadPreset: (PresetEntity) -> Unit,
    onRenamePreset: (Long, String) -> Unit,
    onDeletePreset: (Long) -> Unit,
    onSaveScene: (String) -> Unit,
    onLoadScene: (SceneEntity) -> Unit,
    onRenameScene: (Long, String) -> Unit,
    onDeleteScene: (Long) -> Unit,
    onUpdateDspConfig: ((DspConfiguration) -> DspConfiguration) -> Unit,
    onUpdateUiSettings: ((UiSettings) -> UiSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var newPresetName by remember { mutableStateOf("") }
    var newSceneName by remember { mutableStateOf("") }
    var renamePresetTarget by remember { mutableStateOf<PresetEntity?>(null) }
    var renameSceneTarget by remember { mutableStateOf<SceneEntity?>(null) }
    var renameInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("page_09_presets_settings"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Presets Manager (Room SQLite Persisted)
        item {
            StudioModuleCard(
                title = "09 CONSOLE PRESETS (${uiState.presets.size})",
                subtitle = "Persisted locally in Room SQLite • Captures EQ, GEQ, FX & Master",
                accentColor = SignalCyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newPresetName,
                        onValueChange = { newPresetName = it },
                        label = { Text("New Preset Name", fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalCyan,
                            unfocusedBorderColor = StudioBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preset_name_input")
                    )
                    Button(
                        onClick = {
                            if (newPresetName.isNotBlank()) {
                                onSavePreset(newPresetName)
                                newPresetName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalCyan.copy(alpha = 0.2f),
                            contentColor = SignalCyan
                        ),
                        border = BorderStroke(1.dp, SignalCyan),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("save_preset_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.presets.forEach { preset ->
                        Surface(
                            color = StudioChannelStrip,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = preset.category,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = TextSecondary
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onLoadPreset(preset) },
                                    border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("load_preset_${preset.id}")
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp), tint = SignalEmerald)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Load", fontSize = 11.sp, color = SignalEmerald)
                                }
                                IconButton(
                                    onClick = {
                                        renameInput = preset.name
                                        renamePresetTarget = preset
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Rename Preset", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDeletePreset(preset.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Preset", tint = SignalCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scenes Manager (Room SQLite Persisted)
        item {
            StudioModuleCard(
                title = "SHOW SCENES (${uiState.scenes.size})",
                subtitle = "Full Console Routing + DSP Show Cue Recall",
                accentColor = SignalAmber
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newSceneName,
                        onValueChange = { newSceneName = it },
                        label = { Text("New Scene Name", fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalAmber,
                            unfocusedBorderColor = StudioBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scene_name_input")
                    )
                    Button(
                        onClick = {
                            if (newSceneName.isNotBlank()) {
                                onSaveScene(newSceneName)
                                newSceneName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalAmber.copy(alpha = 0.2f),
                            contentColor = SignalAmber
                        ),
                        border = BorderStroke(1.dp, SignalAmber),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("save_scene_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.scenes.forEach { scene ->
                        Surface(
                            color = StudioChannelStrip,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = StudioInsetWell,
                                    shape = RoundedCornerShape(4.dp),
                                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = "#${scene.sceneNumber.toString().padStart(2, '0')}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = SignalAmber,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = scene.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { onLoadScene(scene) },
                                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Recall", fontSize = 11.sp, color = SignalAmber)
                                }
                                IconButton(
                                    onClick = {
                                        renameInput = scene.name
                                        renameSceneTarget = scene
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Rename Scene", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDeleteScene(scene.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Scene", tint = SignalCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Audio Settings (DataStore Persisted)
        item {
            val dsp = uiState.dspConfig
            StudioModuleCard(
                title = "AUDIO ENGINE SETTINGS",
                subtitle = "Persisted via DataStore • Active in Float32 DSP Engine & Oboe-Ready",
                accentColor = SignalViolet
            ) {
                Text("SAMPLE RATE", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(44100, 48000, 96000).forEach { sr ->
                        ConsoleToggleChip(
                            label = "${sr / 1000.0} kHz",
                            checked = dsp.sampleRateHz == sr,
                            activeColor = SignalViolet,
                            onClick = { onUpdateDspConfig { it.copy(sampleRateHz = sr) } }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("BUFFER SIZE (FRAMES)", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(64, 128, 256, 512, 1024).forEach { buf ->
                        ConsoleToggleChip(
                            label = "$buf",
                            checked = dsp.bufferSizeFrames == buf,
                            activeColor = SignalCyan,
                            onClick = { onUpdateDspConfig { it.copy(bufferSizeFrames = buf) } }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("BACKEND TARGET", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudioBackendTarget.entries.forEach { target ->
                        ConsoleToggleChip(
                            label = target.label,
                            checked = dsp.backendTarget == target,
                            activeColor = SignalEmerald,
                            onClick = { onUpdateDspConfig { it.copy(backendTarget = target) } }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    label = "Low-Latency Performance Mode",
                    checked = dsp.lowLatencyMode,
                    onCheckedChange = { c -> onUpdateDspConfig { it.copy(lowLatencyMode = c) } }
                )
                SettingSwitchRow(
                    label = "Float32 Internal DSP Precision",
                    checked = dsp.float32Processing,
                    onCheckedChange = { c -> onUpdateDspConfig { it.copy(float32Processing = c) } }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "INPUT GAIN TRIM (STAGE 2)",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = TextSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = String.format(java.util.Locale.US, "%+.1f dB", dsp.inputGainDb),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = SignalCyan
                        )
                        if (kotlin.math.abs(dsp.inputGainDb) >= 0.1f) {
                            OutlinedButton(
                                onClick = { onUpdateDspConfig { it.copy(inputGainDb = 0f) } },
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("0 dB", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalAmber)
                            }
                        }
                    }
                }
                Slider(
                    value = dsp.inputGainDb,
                    onValueChange = { g -> onUpdateDspConfig { it.copy(inputGainDb = g) } },
                    valueRange = -18f..12f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalCyan,
                        activeTrackColor = SignalCyan,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("settings_input_gain_slider")
                )
            }
        }

        // UI Settings (DataStore Persisted)
        item {
            val ui = uiState.uiSettings
            StudioModuleCard(
                title = "UI SETTINGS",
                subtitle = "Persisted Console Interface Preferences",
                accentColor = SignalCyan
            ) {
                SettingSwitchRow(
                    label = "Show Numeric dB Readouts",
                    checked = ui.showDbReadouts,
                    onCheckedChange = { c -> onUpdateUiSettings { it.copy(showDbReadouts = c) } }
                )
                SettingSwitchRow(
                    label = "Meter Peak Hold Latch",
                    checked = ui.meterPeakHold,
                    onCheckedChange = { c -> onUpdateUiSettings { it.copy(meterPeakHold = c) } }
                )
                SettingSwitchRow(
                    label = "Compact Fader Density",
                    checked = ui.compactFaders,
                    onCheckedChange = { c -> onUpdateUiSettings { it.copy(compactFaders = c) } }
                )
                SettingSwitchRow(
                    label = "Keep Screen On in Studio View",
                    checked = ui.keepScreenOn,
                    onCheckedChange = { c -> onUpdateUiSettings { it.copy(keepScreenOn = c) } }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("DEFAULT LANDING PAGE", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MixerPage.entries.forEachIndexed { idx, page ->
                        ConsoleToggleChip(
                            label = page.shortLabel,
                            checked = ui.defaultPageIndex == idx,
                            activeColor = SignalCyan,
                            onClick = { onUpdateUiSettings { it.copy(defaultPageIndex = idx) } }
                        )
                    }
                }
            }
        }

        // About MIXER 360 PRO & DSP Pipeline Architecture
        item {
            val isEngineReady = uiState.engineStatus.connectionState == EngineConnectionState.CONNECTED
            StudioModuleCard(
                title = "ABOUT MIXER 360 PRO",
                subtitle = "Mobile Digital Audio Studio • Kotlin Float32 DSP Engine",
                accentColor = SignalEmerald,
                headerAction = {
                    LedStatusPill(
                        label = uiState.engineStatus.connectionState.badgeText,
                        ledColor = if (isEngineReady) SignalEmerald else SignalAmber
                    )
                }
            ) {
                Text(
                    text = "MIXER 360 PRO combines all 9 interactive console screens, real-time Kotlin Float32 AudioTrack DSP (4-Band PEQ + HPF/LPF, 31-Band GEQ, 8-Slot Insert/Send FX, Master Compressor/Limiter, Radix-2 FFT Analyzer, and Console Oscillator) with Room/DataStore persistence and an Oboe C++ JNI upgrade contract.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("DSP-READY SIGNAL PIPELINE", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalCyan)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PipelineStage.entries.forEachIndexed { idx, stage ->
                        Surface(
                            color = StudioInsetWell,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                Text(
                                    text = "${stage.stageNumber}. ${stage.title}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    color = TextPrimary
                                )
                                Text(
                                    text = stage.subtitle,
                                    fontSize = 9.sp,
                                    color = TextMuted
                                )
                            }
                        }
                        if (idx < PipelineStage.entries.lastIndex) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = SignalCyan,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    renamePresetTarget?.let { target ->
        RenameDialog(
            title = "Rename Preset",
            value = renameInput,
            onValueChange = { renameInput = it },
            onConfirm = {
                onRenamePreset(target.id, renameInput)
                renamePresetTarget = null
            },
            onDismiss = { renamePresetTarget = null }
        )
    }

    renameSceneTarget?.let { target ->
        RenameDialog(
            title = "Rename Scene",
            value = renameInput,
            onValueChange = { renameInput = it },
            onConfirm = {
                onRenameScene(target.id, renameInput)
                renameSceneTarget = null
            },
            onDismiss = { renameSceneTarget = null }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioInsetWell,
                checkedTrackColor = SignalCyan
            )
        )
    }
}

@Composable
private fun RenameDialog(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioRackSurface,
        title = { Text(title, color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SignalCyan,
                    unfocusedBorderColor = StudioBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Save", color = SignalCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
