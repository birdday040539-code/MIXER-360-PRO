package com.example.ui.pages.mastermixer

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.models.BassEnhancerParams
import com.example.audio.models.BassProfile
import com.example.audio.models.MasterCompressorParams
import com.example.audio.models.MasterLimiterParams
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.OutputBus
import com.example.audio.models.StereoSeparationParams
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioLevelMeterBar
import com.example.ui.components.StudioModuleCard
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.components.VerticalStudioFader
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MasterMixerScreen(
    uiState: MixerUiState,
    onUpdateMaster: ((MasterMixerParameters) -> MasterMixerParameters) -> Unit,
    onUpdateCompressor: ((MasterCompressorParams) -> MasterCompressorParams) -> Unit,
    onUpdateLimiter: ((MasterLimiterParams) -> MasterLimiterParams) -> Unit,
    onUpdateBassEnhancer: ((BassEnhancerParams) -> BassEnhancerParams) -> Unit,
    onApplyBassProfile: (BassProfile) -> Unit,
    onUpdateStereoSeparation: ((StereoSeparationParams) -> StereoSeparationParams) -> Unit,
    onSelectStereoFocus: (String) -> Unit,
    onSelectOutputBus: (OutputBus) -> Unit,
    onSelectOutputDevice: (Int?) -> Unit,
    onNavigate: (MixerPage) -> Unit,
    modifier: Modifier = Modifier
) {
    val master = uiState.masterMixer
    val snap = uiState.analyzerSnapshot

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("page_08_master_mixer"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Master Fader, Mute, Dim, Balance & L/R Meter
        item {
            StudioModuleCard(
                title = "08 MASTER MIXER",
                subtitle = "${uiState.routing.outputBus.label} • ${uiState.routing.selectedOutputDeviceName}",
                accentColor = if (master.masterBypass) SignalAmber else SignalCyan,
                headerAction = {
                    LedStatusPill(
                        label = if (master.masterBypass) "DSP BYPASSED" else "DSP ARMED",
                        ledColor = if (master.masterBypass) SignalAmber else SignalEmerald,
                        onClick = { onUpdateMaster { it.copy(masterBypass = !it.masterBypass) } },
                        modifier = Modifier.testTag("master_bypass_btn")
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Master Fader
                    VerticalStudioFader(
                        label = "MAIN L/R",
                        value = master.masterVolumeDb,
                        valueRange = -60f..10f,
                        defaultValue = 0f,
                        valueText = if (master.muted) "MUTE" else String.format(java.util.Locale.US, "%+.1f", master.masterVolumeDb),
                        onValueChange = { v -> onUpdateMaster { it.copy(masterVolumeDb = v) } },
                        faderHeight = if (uiState.uiSettings.compactFaders) 156.dp else 200.dp,
                        accentColor = if (master.muted) SignalCoral else SignalCyan,
                        enabled = !master.muted,
                        showValueText = uiState.uiSettings.showDbReadouts,
                        testTag = "master_volume_fader"
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // L/R Output Meter
                        Surface(
                            color = StudioChannelStrip,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = if (snap.hasAudioSignal) "MASTER OUTPUT METER" else "MASTER L/R METER (NO SIGNAL)",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                StudioLevelMeterBar("L", snap.peakLeftDb, snap.clippedLeft)
                                Spacer(modifier = Modifier.height(4.dp))
                                StudioLevelMeterBar("R", snap.peakRightDb, snap.clippedRight)
                            }
                        }

                        // Mute & Dim
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ConsoleToggleChip(
                                label = if (master.muted) "MUTED" else "MUTE",
                                checked = master.muted,
                                activeColor = SignalCoral,
                                testTag = "master_mute_btn",
                                onClick = { onUpdateMaster { it.copy(muted = !it.muted) } }
                            )
                            ConsoleToggleChip(
                                label = "DIM -20dB",
                                checked = master.dimEnabled,
                                activeColor = SignalAmber,
                                testTag = "master_dim_btn",
                                onClick = { onUpdateMaster { it.copy(dimEnabled = !it.dimEnabled) } }
                            )
                        }

                        // Balance Control
                        Column {
                            val balText = when {
                                kotlin.math.abs(master.balance) < 0.03f -> "CENTER"
                                master.balance < 0f -> "L ${(-master.balance * 100).toInt()}"
                                else -> "R ${(master.balance * 100).toInt()}"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("STEREO BALANCE", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(balText, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalCyan)
                                    if (kotlin.math.abs(master.balance) >= 0.03f) {
                                        OutlinedButton(
                                            onClick = { onUpdateMaster { it.copy(balance = 0f) } },
                                            border = BorderStroke(1.dp, StudioBorder),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(24.dp)
                                        ) {
                                            Text("C", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalAmber)
                                        }
                                    }
                                }
                            }
                            Slider(
                                value = master.balance,
                                onValueChange = { b -> onUpdateMaster { it.copy(balance = b) } },
                                valueRange = -1f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = SignalCyan,
                                    activeTrackColor = SignalCyan,
                                    inactiveTrackColor = StudioInsetWell
                                ),
                                modifier = Modifier.testTag("master_balance_slider")
                            )
                            val sep = master.stereoSeparation
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ConsoleToggleChip(
                                    label = "L ONLY",
                                    checked = !sep.leftMuted && sep.rightMuted,
                                    activeColor = SignalCyan,
                                    testTag = "master_lr_left_only",
                                    onClick = { onSelectStereoFocus("LEFT") }
                                )
                                ConsoleToggleChip(
                                    label = "STEREO",
                                    checked = !sep.leftMuted && !sep.rightMuted && kotlin.math.abs(master.balance) < 0.05f,
                                    activeColor = SignalEmerald,
                                    testTag = "master_lr_center",
                                    onClick = { onSelectStereoFocus("CENTER") }
                                )
                                ConsoleToggleChip(
                                    label = "R ONLY",
                                    checked = sep.leftMuted && !sep.rightMuted,
                                    activeColor = SignalViolet,
                                    testTag = "master_lr_right_only",
                                    onClick = { onSelectStereoFocus("RIGHT") }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Stereo L/R Separation Matrix
        item {
            val sep = master.stereoSeparation
            val sepBadge = when {
                sep.leftMuted && sep.rightMuted -> "BOTH L+R MUTED"
                sep.leftMuted -> "R ONLY (L MUTED)"
                sep.rightMuted -> "L ONLY (R MUTED)"
                sep.swapLeftRight -> "SWAP L↔R"
                else -> "WIDTH ${sep.stereoWidthPercent.toInt()}%"
            }
            StudioModuleCard(
                title = "STEREO L / R SEPARATION",
                subtitle = "Independent Left/Right Mute, Trim, Swap & Mid/Side Width",
                accentColor = if (sep.leftMuted || sep.rightMuted || sep.swapLeftRight) SignalAmber else SignalCyan,
                headerAction = {
                    LedStatusPill(
                        label = sepBadge,
                        ledColor = if (sep.leftMuted || sep.rightMuted) SignalCoral else SignalCyan,
                        onClick = {
                            onUpdateStereoSeparation { StereoSeparationParams() }
                            onUpdateMaster { it.copy(balance = 0f) }
                        },
                        modifier = Modifier.testTag("master_sep_reset_pill")
                    )
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConsoleToggleChip(
                        label = if (sep.leftMuted) "MUTE L: ON" else "MUTE L",
                        checked = sep.leftMuted,
                        activeColor = SignalCoral,
                        testTag = "master_sep_mute_l",
                        onClick = { onUpdateStereoSeparation { it.copy(leftMuted = !it.leftMuted) } }
                    )
                    ConsoleToggleChip(
                        label = if (sep.rightMuted) "MUTE R: ON" else "MUTE R",
                        checked = sep.rightMuted,
                        activeColor = SignalCoral,
                        testTag = "master_sep_mute_r",
                        onClick = { onUpdateStereoSeparation { it.copy(rightMuted = !it.rightMuted) } }
                    )
                    ConsoleToggleChip(
                        label = if (sep.swapLeftRight) "SWAP L↔R: ON" else "SWAP L↔R",
                        checked = sep.swapLeftRight,
                        activeColor = SignalAmber,
                        testTag = "master_sep_swap_lr",
                        onClick = { onUpdateStereoSeparation { it.copy(swapLeftRight = !it.swapLeftRight) } }
                    )
                    ConsoleToggleChip(
                        label = if (sep.stereoWidthPercent < 5f) "MONO (0%)" else "WIDE 150%",
                        checked = sep.stereoWidthPercent < 5f || sep.stereoWidthPercent >= 145f,
                        activeColor = SignalViolet,
                        testTag = "master_sep_width_preset",
                        onClick = {
                            onUpdateStereoSeparation {
                                val nextW = when {
                                    it.stereoWidthPercent < 120f -> 150f
                                    it.stereoWidthPercent >= 145f -> 0f
                                    else -> 100f
                                }
                                it.copy(stereoWidthPercent = nextW)
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StudioRotaryKnob(
                        label = "LEFT L",
                        value = sep.leftGainDb,
                        valueRange = -24f..6f,
                        defaultValue = 0f,
                        valueFormatter = { if (sep.leftMuted) "MUTE" else String.format(java.util.Locale.US, "%+.1f dB", it) },
                        onValueChange = { g -> onUpdateStereoSeparation { it.copy(leftGainDb = g, leftMuted = false) } },
                        accentColor = SignalCyan,
                        enabled = !sep.leftMuted,
                        testTag = "master_sep_left_trim"
                    )
                    StudioRotaryKnob(
                        label = "WIDTH",
                        value = sep.stereoWidthPercent,
                        valueRange = 0f..200f,
                        defaultValue = 100f,
                        valueFormatter = {
                            when {
                                it < 5f -> "MONO"
                                else -> "${it.toInt()}%"
                            }
                        },
                        onValueChange = { w -> onUpdateStereoSeparation { it.copy(stereoWidthPercent = w) } },
                        accentColor = SignalViolet,
                        testTag = "master_sep_width_knob"
                    )
                    StudioRotaryKnob(
                        label = "RIGHT R",
                        value = sep.rightGainDb,
                        valueRange = -24f..6f,
                        defaultValue = 0f,
                        valueFormatter = { if (sep.rightMuted) "MUTE" else String.format(java.util.Locale.US, "%+.1f dB", it) },
                        onValueChange = { g -> onUpdateStereoSeparation { it.copy(rightGainDb = g, rightMuted = false) } },
                        accentColor = SignalEmerald,
                        enabled = !sep.rightMuted,
                        testTag = "master_sep_right_trim"
                    )
                }
            }
        }

        // Master EQ Status Summary
        item {
            StudioModuleCard(
                title = "MASTER EQ STATUS",
                subtitle = "Parametric 4-Band + Graphic 31-Band Chain",
                accentColor = SignalCyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onNavigate(MixerPage.PARAMETRIC_EQ) },
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "PEQ: ${if (uiState.parametricEq.bypassed) "BYPASSED" else uiState.parametricEq.activePresetName}",
                            fontSize = 11.sp,
                            color = if (uiState.parametricEq.bypassed) SignalAmber else SignalEmerald
                        )
                    }
                    OutlinedButton(
                        onClick = { onNavigate(MixerPage.GRAPHIC_EQ) },
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "GEQ: ${if (uiState.graphicEq.bypassed) "BYPASSED" else uiState.graphicEq.activePresetName}",
                            fontSize = 11.sp,
                            color = if (uiState.graphicEq.bypassed) SignalAmber else SignalEmerald
                        )
                    }
                }
            }
        }

        // Sub-Bass & Punch Engine
        item {
            val bass = master.bassEnhancer
            StudioModuleCard(
                title = "SUB-BASS & PUNCH ENGINE",
                subtitle = "Sub Filter + Harmonic Saturation + Transient Punch (${bass.profileName})",
                accentColor = if (bass.enabled) SignalCoral else TextMuted,
                headerAction = {
                    LedStatusPill(
                        label = if (bass.enabled) "ON" else "BYPASS",
                        ledColor = if (bass.enabled) SignalCoral else SignalAmber,
                        onClick = { onUpdateBassEnhancer { it.copy(enabled = !it.enabled) } },
                        modifier = Modifier.testTag("master_bass_toggle")
                    )
                }
            ) {
                Text("BASS PROFILES", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BassProfile.entries.forEach { profile ->
                        ConsoleToggleChip(
                            label = profile.displayName,
                            checked = bass.enabled && bass.profileName == profile.displayName,
                            activeColor = SignalCoral,
                            testTag = "master_bass_profile_${profile.name}",
                            onClick = { onApplyBassProfile(profile) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StudioRotaryKnob(
                        label = "SUB FREQ",
                        value = bass.centerFreqHz,
                        valueRange = 35f..110f,
                        defaultValue = 55f,
                        valueFormatter = { "${it.toInt()} Hz" },
                        onValueChange = { f -> onUpdateBassEnhancer { it.copy(enabled = true, centerFreqHz = f, profileName = "Custom") } },
                        accentColor = SignalCoral,
                        enabled = bass.enabled,
                        testTag = "master_bass_freq_knob"
                    )
                    StudioRotaryKnob(
                        label = "SUB BOOST",
                        value = bass.subBoostDb,
                        valueRange = 0f..15f,
                        defaultValue = 8.5f,
                        valueFormatter = { String.format(java.util.Locale.US, "+%.1f dB", it) },
                        onValueChange = { db -> onUpdateBassEnhancer { it.copy(enabled = true, subBoostDb = db, profileName = "Custom") } },
                        accentColor = SignalCoral,
                        enabled = bass.enabled,
                        testTag = "master_bass_boost_knob"
                    )
                    StudioRotaryKnob(
                        label = "HARMONICS",
                        value = bass.harmonicDrivePercent,
                        valueRange = 0f..100f,
                        defaultValue = 50f,
                        valueFormatter = { "${it.toInt()}%" },
                        onValueChange = { h -> onUpdateBassEnhancer { it.copy(enabled = true, harmonicDrivePercent = h, profileName = "Custom") } },
                        accentColor = SignalAmber,
                        enabled = bass.enabled,
                        testTag = "master_bass_harmonics_knob"
                    )
                    StudioRotaryKnob(
                        label = "PUNCH",
                        value = bass.punchPercent,
                        valueRange = 0f..100f,
                        defaultValue = 60f,
                        valueFormatter = { "${it.toInt()}%" },
                        onValueChange = { p -> onUpdateBassEnhancer { it.copy(enabled = true, punchPercent = p, profileName = "Custom") } },
                        accentColor = SignalEmerald,
                        enabled = bass.enabled,
                        testTag = "master_bass_punch_knob"
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConsoleToggleChip(
                        label = if (bass.subMonoFocus) "SUB-MONO LOCK: ON" else "SUB-MONO LOCK: OFF",
                        checked = bass.subMonoFocus,
                        activeColor = SignalCyan,
                        testTag = "master_bass_mono_focus",
                        onClick = { onUpdateBassEnhancer { it.copy(subMonoFocus = !it.subMonoFocus) } }
                    )
                }
            }
        }

        // Master Compressor
        item {
            val comp = master.compressor
            StudioModuleCard(
                title = "MASTER BUS COMPRESSOR",
                subtitle = "VCA Glue Dynamics Stage",
                accentColor = if (comp.enabled) SignalViolet else TextMuted,
                headerAction = {
                    LedStatusPill(
                        label = if (comp.enabled) "ON" else "BYPASS",
                        ledColor = if (comp.enabled) SignalEmerald else SignalAmber,
                        onClick = { onUpdateCompressor { it.copy(enabled = !it.enabled) } },
                        modifier = Modifier.testTag("master_comp_toggle")
                    )
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioRotaryKnob(
                        label = "THRESH",
                        value = comp.thresholdDb,
                        valueRange = -40f..0f,
                        defaultValue = -12f,
                        valueFormatter = { String.format(java.util.Locale.US, "%.1f dB", it) },
                        onValueChange = { v -> onUpdateCompressor { it.copy(thresholdDb = v) } },
                        accentColor = SignalViolet,
                        enabled = comp.enabled
                    )
                    StudioRotaryKnob(
                        label = "RATIO",
                        value = comp.ratio,
                        valueRange = 1f..12f,
                        defaultValue = 3f,
                        valueFormatter = { String.format(java.util.Locale.US, "%.1f:1", it) },
                        onValueChange = { v -> onUpdateCompressor { it.copy(ratio = v) } },
                        accentColor = SignalViolet,
                        enabled = comp.enabled
                    )
                    StudioRotaryKnob(
                        label = "ATTACK",
                        value = comp.attackMs,
                        valueRange = 0.5f..80f,
                        defaultValue = 10f,
                        valueFormatter = { String.format(java.util.Locale.US, "%.1f ms", it) },
                        onValueChange = { v -> onUpdateCompressor { it.copy(attackMs = v) } },
                        accentColor = SignalViolet,
                        enabled = comp.enabled
                    )
                    StudioRotaryKnob(
                        label = "RELEASE",
                        value = comp.releaseMs,
                        valueRange = 10f..500f,
                        defaultValue = 120f,
                        valueFormatter = { "${it.toInt()} ms" },
                        onValueChange = { v -> onUpdateCompressor { it.copy(releaseMs = v) } },
                        accentColor = SignalViolet,
                        enabled = comp.enabled
                    )
                    StudioRotaryKnob(
                        label = "MAKEUP",
                        value = comp.makeupDb,
                        valueRange = 0f..12f,
                        defaultValue = 2f,
                        valueFormatter = { String.format(java.util.Locale.US, "+%.1f dB", it) },
                        onValueChange = { v -> onUpdateCompressor { it.copy(makeupDb = v) } },
                        accentColor = SignalViolet,
                        enabled = comp.enabled
                    )
                }
            }
        }

        // Master Brickwall Limiter
        item {
            val lim = master.limiter
            StudioModuleCard(
                title = "MASTER BRICKWALL LIMITER",
                subtitle = "Sample-Peak Safety Ceiling",
                accentColor = if (lim.enabled) SignalCoral else TextMuted,
                headerAction = {
                    LedStatusPill(
                        label = if (lim.enabled) "ACTIVE" else "BYPASS",
                        ledColor = if (lim.enabled) SignalCoral else SignalAmber,
                        onClick = { onUpdateLimiter { it.copy(enabled = !it.enabled) } },
                        modifier = Modifier.testTag("master_limiter_toggle")
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StudioRotaryKnob(
                        label = "CEILING",
                        value = lim.ceilingDb,
                        valueRange = -12f..0f,
                        defaultValue = -0.3f,
                        valueFormatter = { String.format(java.util.Locale.US, "%.1f dB", it) },
                        onValueChange = { v -> onUpdateLimiter { it.copy(ceilingDb = v) } },
                        accentColor = SignalCoral,
                        enabled = lim.enabled
                    )
                    StudioRotaryKnob(
                        label = "RELEASE",
                        value = lim.releaseMs,
                        valueRange = 10f..500f,
                        defaultValue = 50f,
                        valueFormatter = { "${it.toInt()} ms" },
                        onValueChange = { v -> onUpdateLimiter { it.copy(releaseMs = v) } },
                        accentColor = SignalCoral,
                        enabled = lim.enabled
                    )
                }
            }
        }

        // Output Routing & Physical Output Device
        item {
            StudioModuleCard(
                title = "OUTPUT ROUTING & DEVICE",
                subtitle = "Assign Master Bus & Hardware Output Endpoint",
                accentColor = SignalCyan
            ) {
                Text("OUTPUT BUS", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutputBus.entries.forEach { bus ->
                        ConsoleToggleChip(
                            label = bus.label,
                            checked = uiState.routing.outputBus == bus,
                            activeColor = SignalCyan,
                            onClick = { onSelectOutputBus(bus) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("OUTPUT DEVICE", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.availableOutputDevices.forEach { dev ->
                        val isSel = (dev.isDefault && uiState.routing.selectedOutputDeviceId == null) ||
                            dev.id == uiState.routing.selectedOutputDeviceId
                        ConsoleToggleChip(
                            label = dev.name,
                            checked = isSel,
                            activeColor = SignalEmerald,
                            onClick = { onSelectOutputDevice(if (dev.isDefault) null else dev.id) }
                        )
                    }
                }
            }
        }
    }
}
