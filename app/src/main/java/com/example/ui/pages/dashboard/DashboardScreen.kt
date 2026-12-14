package com.example.ui.pages.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.engine.GlobalEqState
import com.example.audio.models.BassEnhancerParams
import com.example.audio.models.BassProfile
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.EqBandId
import com.example.audio.models.PlayerSourceMode
import com.example.audio.models.SignalGeneratorMode
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioLevelMeterBar
import com.example.ui.components.StudioModuleCard
import com.example.ui.components.X32ChannelStrip
import com.example.ui.navigation.MixerPage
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: MixerUiState,
    onNavigate: (MixerPage) -> Unit,
    onProbeEngine: () -> Unit,
    onSelectSignalGenerator: (SignalGeneratorMode) -> Unit,
    onToggleGlobalEq: (Boolean) -> Unit,
    onInputGainChange: (Float) -> Unit,
    onPeqLowGainChange: (Float) -> Unit,
    onTogglePeqBypass: () -> Unit,
    onFx1SendChange: (Float) -> Unit,
    onToggleFx1Enabled: () -> Unit,
    onMasterCompThreshChange: (Float) -> Unit,
    onToggleMasterComp: () -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onToggleMasterMute: () -> Unit,
    onUpdateBassEnhancer: ((BassEnhancerParams) -> BassEnhancerParams) -> Unit,
    onApplyBassProfile: (BassProfile) -> Unit,
    onSelectStereoFocus: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connState = uiState.engineStatus.connectionState
    val isConnected = connState == EngineConnectionState.CONNECTED
    val statusColor = when (connState) {
        EngineConnectionState.CONNECTED -> SignalEmerald
        EngineConnectionState.ERROR -> SignalCoral
        else -> SignalAmber
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("page_01_dashboard"),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. X32 CONSOLE BAY — LIVE 6-STRIP MIXING SURFACE & METER BUS
            item {
                X32MixingBayCard(
                    uiState = uiState,
                    isWide = isWide,
                    onNavigate = onNavigate,
                    onProbeEngine = onProbeEngine,
                    onInputGainChange = onInputGainChange,
                    onUpdateBassEnhancer = onUpdateBassEnhancer,
                    onPeqLowGainChange = onPeqLowGainChange,
                    onTogglePeqBypass = onTogglePeqBypass,
                    onFx1SendChange = onFx1SendChange,
                    onToggleFx1Enabled = onToggleFx1Enabled,
                    onMasterCompThreshChange = onMasterCompThreshChange,
                    onToggleMasterComp = onToggleMasterComp,
                    onMasterVolumeChange = onMasterVolumeChange,
                    onToggleMasterMute = onToggleMasterMute,
                    onSelectStereoFocus = onSelectStereoFocus
                )
            }

            // 2. X32 ENGINE CORE, TELEMETRY & TEST OSCILLATOR DECK
            item {
                StudioModuleCard(
                    title = "ระบบเสียง DSP และสัญญาณทดสอบ",
                    subtitle = "Float32 DSP Core • ${uiState.routing.outputBus.label} • ${uiState.routing.selectedOutputDeviceName}",
                    accentColor = statusColor,
                    headerAction = {
                        OutlinedButton(
                            onClick = onProbeEngine,
                            modifier = Modifier.testTag("probe_engine_button"),
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Toggle Audio Engine",
                                modifier = Modifier.size(15.dp),
                                tint = SignalCyan
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isConnected) "Standby" else "Connect", fontSize = 11.sp, color = SignalCyan)
                        }
                    }
                ) {
                    Surface(
                        color = StudioInsetWell,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cable,
                                contentDescription = "Audio engine status",
                                tint = statusColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ENGINE: ${uiState.engineStatus.connectionState.badgeText}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = statusColor
                                )
                                Text(
                                    text = uiState.engineStatus.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Estimated DSP Telemetry Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isSignalLive = uiState.analyzerSnapshot.hasAudioSignal
                        TelemetryReadoutBox(
                            label = "EST. DSP LOAD",
                            value = uiState.engineStatus.cpuLoadPercent?.let {
                                String.format(Locale.US, "%.1f%%", it)
                            } ?: "-- %",
                            sub = when {
                                connState == EngineConnectionState.ERROR -> "Engine Error"
                                !isConnected -> "Not Connected"
                                isSignalLive -> "~Thread Budget"
                                else -> "Armed Idle"
                            },
                            accent = if (isConnected) SignalEmerald else if (connState == EngineConnectionState.ERROR) SignalCoral else TextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryReadoutBox(
                            label = "EST. LATENCY",
                            value = uiState.engineStatus.latencyMs?.let {
                                String.format(Locale.US, "~%.1f ms", it)
                            } ?: "-- ms",
                            sub = "Est. (${uiState.dspConfig.bufferSizeFrames} fr)",
                            accent = if (isConnected) SignalCyan else TextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryReadoutBox(
                            label = "SAMPLE RATE",
                            value = "${uiState.dspConfig.sampleRateHz / 1000.0}k",
                            sub = "Float32 DSP",
                            accent = SignalAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "เครื่องกำเนิดสัญญาณทดสอบ (TEST SIGNAL)",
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
                                onClick = { onSelectSignalGenerator(mode) }
                            )
                        }
                    }
                }
            }

            // 3. EXTERNAL AUDIO SESSION 0 EQ (Strictly separated from Local Float32 DSP)
            item {
                val gEq = uiState.globalEqSnapshot
                val gColor = when (gEq.state) {
                    GlobalEqState.CONTROL_ACTIVE -> SignalEmerald
                    GlobalEqState.NO_CONTROL -> SignalAmber
                    GlobalEqState.UNSUPPORTED -> SignalCoral
                    GlobalEqState.OFF -> TextSecondary
                }
                StudioModuleCard(
                    title = "ระบบเสียงภายนอก (SESSION 0 EQ)",
                    subtitle = "Android AudioEffect • Separate from Local Float32 DSP (Device-Dependent)",
                    accentColor = gColor,
                    headerAction = {
                        LedStatusPill(
                            label = if (gEq.hasControl && gEq.effectEnabled) "CONTROL OK" else gEq.state.name,
                            ledColor = gColor,
                            isActive = gEq.requestedEnabled
                        )
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = gEq.state.label,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = gColor
                            )
                            Text(
                                text = gEq.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = gEq.requestedEnabled,
                            onCheckedChange = onToggleGlobalEq,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = StudioInsetWell,
                                checkedTrackColor = gColor
                            ),
                            modifier = Modifier.testTag("global_eq_switch")
                        )
                    }
                }
            }

            // 4. SUB-BASS & PUNCH QUICK PRESET STRIP
            item {
                val bass = uiState.masterMixer.bassEnhancer
                StudioModuleCard(
                    title = "แร็กซับเบสและพั้นช์เบส (SUB-BASS)",
                    subtitle = "${bass.profileName} • ${bass.centerFreqHz.toInt()} Hz • Drive ${bass.harmonicDrivePercent.toInt()}% • Punch ${bass.punchPercent.toInt()}%",
                    accentColor = if (bass.enabled) SignalCoral else TextMuted,
                    headerAction = {
                        LedStatusPill(
                            label = if (bass.enabled) "BASS ON" else "BYPASS",
                            ledColor = if (bass.enabled) SignalCoral else SignalAmber,
                            isActive = bass.enabled,
                            onClick = { onUpdateBassEnhancer { it.copy(enabled = !it.enabled) } },
                            modifier = Modifier.testTag("dashboard_bass_toggle")
                        )
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BassProfile.entries.forEach { profile ->
                            val selected = bass.enabled && bass.profileName == profile.displayName
                            ConsoleToggleChip(
                                label = profile.displayName,
                                checked = selected,
                                activeColor = SignalCoral,
                                testTag = "dashboard_bass_profile_${profile.name}",
                                onClick = { onApplyBassProfile(profile) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SUB BOOST: +${String.format(Locale.US, "%.1f", bass.subBoostDb)} dB @ ${bass.centerFreqHz.toInt()} Hz",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = if (bass.enabled) SignalCoral else TextSecondary
                        )
                        OutlinedButton(
                            onClick = { onNavigate(MixerPage.MASTER_MIXER) },
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Master Rack", fontSize = 11.sp, color = SignalCyan)
                        }
                    }
                    Slider(
                        value = bass.subBoostDb,
                        onValueChange = { db ->
                            onUpdateBassEnhancer {
                                it.copy(enabled = true, subBoostDb = db, profileName = "Custom")
                            }
                        },
                        valueRange = 0f..15f,
                        colors = SliderDefaults.colors(
                            thumbColor = SignalCoral,
                            activeTrackColor = SignalCoral,
                            inactiveTrackColor = StudioInsetWell
                        ),
                        modifier = Modifier.testTag("dashboard_bass_boost_slider")
                    )
                }
            }

            // 5. CURRENT MUSIC & EQ STATUS
            item {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CurrentMusicCard(
                            uiState = uiState,
                            onTogglePlayPause = onTogglePlayPause,
                            onOpenPlayer = { onNavigate(MixerPage.AUDIO_EFFECTS) },
                            modifier = Modifier.weight(1f)
                        )
                        EqStatusCard(
                            uiState = uiState,
                            onOpenPeq = { onNavigate(MixerPage.PARAMETRIC_EQ) },
                            onOpenGeq = { onNavigate(MixerPage.GRAPHIC_EQ) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CurrentMusicCard(
                            uiState = uiState,
                            onTogglePlayPause = onTogglePlayPause,
                            onOpenPlayer = { onNavigate(MixerPage.AUDIO_EFFECTS) }
                        )
                        EqStatusCard(
                            uiState = uiState,
                            onOpenPeq = { onNavigate(MixerPage.PARAMETRIC_EQ) },
                            onOpenGeq = { onNavigate(MixerPage.GRAPHIC_EQ) }
                        )
                    }
                }
            }

            // 6. FX RACK MATRIX
            item {
                val activeFxCount = uiState.fxSlots.count { it.enabled }
                StudioModuleCard(
                    title = "FX RACK BUS ($activeFxCount/${uiState.fxSlots.size} ACTIVE)",
                    subtitle = "Hybrid Insert / Send-Return Effects Processing",
                    accentColor = SignalViolet,
                    headerAction = {
                        OutlinedButton(
                            onClick = { onNavigate(MixerPage.FX_RACK) },
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Open Rack", fontSize = 11.sp, color = SignalViolet)
                        }
                    }
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.fxSlots.forEach { slot ->
                            Surface(
                                onClick = { onNavigate(MixerPage.FX_RACK) },
                                color = if (slot.enabled) StudioChannelStrip else StudioInsetWell,
                                border = BorderStroke(
                                    1.dp,
                                    if (slot.enabled) SignalViolet.copy(alpha = 0.65f) else StudioBorder
                                ),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "FX${slot.slotIndex + 1}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (slot.enabled) SignalViolet else TextMuted
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = slot.fxType.displayName,
                                        fontSize = 11.sp,
                                        color = if (slot.enabled) TextPrimary else TextMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 7. QUICK ACCESS TO ALL CONSOLE PAGES
            item {
                StudioModuleCard(
                    title = "CONSOLE MODULE MATRIX",
                    subtitle = "Direct jump to all X32 processing racks",
                    accentColor = SignalAmber
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MixerPage.entries.filter { it != MixerPage.DASHBOARD }.forEach { page ->
                            Surface(
                                onClick = { onNavigate(page) },
                                color = StudioChannelStrip,
                                border = BorderStroke(1.dp, StudioBorder),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .width(156.dp)
                                    .testTag("quick_access_${page.routeId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = page.icon,
                                        contentDescription = page.fullTitle,
                                        tint = SignalAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "P0${page.pageNumber}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp,
                                            color = SignalCyan
                                        )
                                        Text(
                                            text = page.shortLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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
}

@Composable
private fun X32MixingBayCard(
    uiState: MixerUiState,
    isWide: Boolean,
    onNavigate: (MixerPage) -> Unit,
    onProbeEngine: () -> Unit,
    onInputGainChange: (Float) -> Unit,
    onUpdateBassEnhancer: ((BassEnhancerParams) -> BassEnhancerParams) -> Unit,
    onPeqLowGainChange: (Float) -> Unit,
    onTogglePeqBypass: () -> Unit,
    onFx1SendChange: (Float) -> Unit,
    onToggleFx1Enabled: () -> Unit,
    onMasterCompThreshChange: (Float) -> Unit,
    onToggleMasterComp: () -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onToggleMasterMute: () -> Unit,
    onSelectStereoFocus: (String) -> Unit
) {
    val showDb = uiState.uiSettings.showDbReadouts
    val faderHeight = if (uiState.uiSettings.compactFaders) 118.dp else 148.dp
    val dsp = uiState.dspConfig
    val bass = uiState.masterMixer.bassEnhancer
    val peqLow = uiState.parametricEq.bands.firstOrNull { it.id == EqBandId.LOW }
    val fx1 = uiState.fxSlots.firstOrNull()
    val comp = uiState.masterMixer.compressor
    val master = uiState.masterMixer
    val snap = uiState.analyzerSnapshot

    StudioModuleCard(
        title = "X32 MIXING CONSOLE BAY",
        subtitle = "Drag Faders • Double-Tap 0 dB • Tap SEL / Scribble Strip to Edit Rack",
        accentColor = SignalAmber,
        headerAction = {
            LedStatusPill(
                label = if (master.muted) "MAIN MUTED" else "MAIN ON AIR",
                ledColor = if (master.muted) SignalCoral else SignalEmerald,
                isActive = true,
                onClick = onToggleMasterMute,
                modifier = Modifier.testTag("dashboard_main_mute_pill")
            )
        }
    ) {
        val stripScroll = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isWide) Modifier else Modifier.horizontalScroll(stripScroll)),
            horizontalArrangement = if (isWide) Arrangement.SpaceEvenly else Arrangement.spacedBy(8.dp)
        ) {
            // CH01: INPUT TRIM / ENGINE LIVE
            X32ChannelStrip(
                channelCode = "CH01",
                title = "IN TRIM",
                subtitle = "GAIN",
                scribbleColor = SignalCyan,
                value = dsp.inputGainDb,
                valueRange = -18f..12f,
                defaultValue = 0f,
                valueText = String.format(Locale.US, "%+.1f dB", dsp.inputGainDb),
                isChannelActive = uiState.engineStatus.connectionState == EngineConnectionState.CONNECTED,
                activeButtonLabel = "ENG ON",
                inactiveButtonLabel = "STBY",
                activeButtonColor = SignalEmerald,
                onToggleActive = onProbeEngine,
                onValueChange = onInputGainChange,
                onSelectChannel = { onNavigate(MixerPage.PRESETS_SETTINGS) },
                faderHeight = faderHeight,
                showDbReadout = showDb,
                testTagPrefix = "x32_ch01_trim"
            )

            // CH02: SUB-BASS ENGINE
            X32ChannelStrip(
                channelCode = "CH02",
                title = "SUB BASS",
                subtitle = "${bass.centerFreqHz.toInt()}Hz",
                scribbleColor = SignalCoral,
                value = bass.subBoostDb,
                valueRange = 0f..15f,
                defaultValue = 6f,
                valueText = String.format(Locale.US, "+%.1f dB", bass.subBoostDb),
                isChannelActive = bass.enabled,
                activeButtonLabel = "BASS ON",
                inactiveButtonLabel = "BYPASS",
                activeButtonColor = SignalCoral,
                onToggleActive = { onUpdateBassEnhancer { it.copy(enabled = !it.enabled) } },
                onValueChange = { db ->
                    onUpdateBassEnhancer { it.copy(enabled = true, subBoostDb = db, profileName = "Custom") }
                },
                onSelectChannel = { onNavigate(MixerPage.MASTER_MIXER) },
                faderHeight = faderHeight,
                showDbReadout = showDb,
                testTagPrefix = "x32_ch02_bass"
            )

            // CH03: PEQ LOW BAND
            X32ChannelStrip(
                channelCode = "CH03",
                title = "PEQ LOW",
                subtitle = "${(peqLow?.frequencyHz ?: 80f).toInt()}Hz",
                scribbleColor = SignalAmber,
                value = peqLow?.gainDb ?: 0f,
                valueRange = -18f..18f,
                defaultValue = 0f,
                valueText = String.format(Locale.US, "%+.1f dB", peqLow?.gainDb ?: 0f),
                isChannelActive = !uiState.parametricEq.bypassed,
                activeButtonLabel = "PEQ ON",
                inactiveButtonLabel = "BYPASS",
                activeButtonColor = SignalAmber,
                onToggleActive = onTogglePeqBypass,
                onValueChange = onPeqLowGainChange,
                onSelectChannel = { onNavigate(MixerPage.PARAMETRIC_EQ) },
                faderHeight = faderHeight,
                showDbReadout = showDb,
                testTagPrefix = "x32_ch03_peq"
            )

            // CH04: FX1 SEND BUS
            X32ChannelStrip(
                channelCode = "CH04",
                title = "FX1 SEND",
                subtitle = fx1?.fxType?.displayName?.take(7) ?: "FX1",
                scribbleColor = SignalViolet,
                value = fx1?.sendLevelDb ?: -12f,
                valueRange = -60f..6f,
                defaultValue = -12f,
                valueText = String.format(Locale.US, "%+.1f dB", fx1?.sendLevelDb ?: -12f),
                isChannelActive = fx1?.enabled == true,
                activeButtonLabel = "FX1 ON",
                inactiveButtonLabel = "OFF",
                activeButtonColor = SignalViolet,
                onToggleActive = onToggleFx1Enabled,
                onValueChange = onFx1SendChange,
                onSelectChannel = { onNavigate(MixerPage.FX_RACK) },
                faderHeight = faderHeight,
                showDbReadout = showDb,
                testTagPrefix = "x32_ch04_fx1"
            )

            // CH05: BUS COMPRESSOR THRESHOLD
            X32ChannelStrip(
                channelCode = "CH05",
                title = "BUS COMP",
                subtitle = "THRESH",
                scribbleColor = SignalBlue,
                value = comp.thresholdDb,
                valueRange = -40f..0f,
                defaultValue = -16f,
                valueText = String.format(Locale.US, "%+.1f dB", comp.thresholdDb),
                isChannelActive = comp.enabled,
                activeButtonLabel = "COMP ON",
                inactiveButtonLabel = "BYPASS",
                activeButtonColor = SignalBlue,
                onToggleActive = onToggleMasterComp,
                onValueChange = onMasterCompThreshChange,
                onSelectChannel = { onNavigate(MixerPage.MASTER_MIXER) },
                faderHeight = faderHeight,
                showDbReadout = showDb,
                testTagPrefix = "x32_ch05_comp"
            )

            // MAIN L/R MASTER FADER
            X32ChannelStrip(
                channelCode = "MAIN",
                title = "MAIN L/R",
                subtitle = "MASTER",
                scribbleColor = SignalEmerald,
                value = master.masterVolumeDb,
                valueRange = -60f..10f,
                defaultValue = 0f,
                valueText = if (master.muted) "MUTED" else String.format(Locale.US, "%+.1f dB", master.masterVolumeDb),
                isChannelActive = !master.muted,
                activeButtonLabel = "ON AIR",
                inactiveButtonLabel = "MUTED",
                activeButtonColor = SignalCoral,
                invertToggleColor = true,
                onToggleActive = onToggleMasterMute,
                onValueChange = onMasterVolumeChange,
                onSelectChannel = { onNavigate(MixerPage.MASTER_MIXER) },
                faderHeight = faderHeight,
                showDbReadout = showDb,
                testTagPrefix = "x32_ch_main"
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = StudioBorder)
        Spacer(modifier = Modifier.height(10.dp))

        // X32 Stereo L/R Isolation Routing Bar
        val sep = master.stereoSeparation
        val isLeftOnly = !sep.leftMuted && sep.rightMuted
        val isRightOnly = sep.leftMuted && !sep.rightMuted
        val isStereo = !sep.leftMuted && !sep.rightMuted && kotlin.math.abs(master.balance) < 0.05f

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "STEREO MONITOR BUS",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = TextSecondary
            )
            OutlinedButton(
                onClick = { onNavigate(MixerPage.ANALYZER) },
                border = BorderStroke(1.dp, StudioBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text("RTA Analyzer", fontSize = 11.sp, color = SignalCyan)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConsoleToggleChip(
                label = "L ONLY",
                checked = isLeftOnly,
                activeColor = SignalCyan,
                testTag = "dashboard_lr_left",
                onClick = { onSelectStereoFocus("LEFT") }
            )
            ConsoleToggleChip(
                label = "STEREO",
                checked = isStereo,
                activeColor = SignalEmerald,
                testTag = "dashboard_lr_stereo",
                onClick = { onSelectStereoFocus("CENTER") }
            )
            ConsoleToggleChip(
                label = "R ONLY",
                checked = isRightOnly,
                activeColor = SignalViolet,
                testTag = "dashboard_lr_right",
                onClick = { onSelectStereoFocus("RIGHT") }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Live L/R Meter Bridge Strip
        StudioLevelMeterBar(channelLabel = "IN L", levelDb = snap.peakLeftDb, clipped = snap.clippedLeft)
        Spacer(modifier = Modifier.height(4.dp))
        StudioLevelMeterBar(channelLabel = "IN R", levelDb = snap.peakRightDb, clipped = snap.clippedRight)
        Spacer(modifier = Modifier.height(4.dp))
        StudioLevelMeterBar(channelLabel = "OUT L", levelDb = snap.rmsLeftDb, clipped = snap.clippedLeft)
        Spacer(modifier = Modifier.height(4.dp))
        StudioLevelMeterBar(channelLabel = "OUT R", levelDb = snap.rmsRightDb, clipped = snap.clippedRight)
    }
}

@Composable
private fun TelemetryReadoutBox(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = StudioInsetWell,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Column(modifier = Modifier.padding(9.dp)) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = accent
            )
            Text(
                text = sub,
                fontSize = 10.sp,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CurrentMusicCard(
    uiState: MixerUiState,
    onTogglePlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val player = uiState.musicPlayer
    val track = player.currentTrack
    StudioModuleCard(
        title = "CURRENT MUSIC",
        subtitle = player.playerSourceMode.label,
        accentColor = SignalCyan,
        modifier = modifier,
        headerAction = {
            OutlinedButton(
                onClick = onOpenPlayer,
                border = BorderStroke(1.dp, StudioBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Player", fontSize = 11.sp, color = SignalCyan)
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        player.playerSourceMode == PlayerSourceMode.YOUTUBE_EMBED &&
                            !player.youtubeLoadedVideoId.isNullOrBlank() ->
                            "YouTube ID: ${player.youtubeLoadedVideoId}"
                        track != null -> track.title
                        else -> "No Track Selected"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        player.playerSourceMode == PlayerSourceMode.YOUTUBE_EMBED ->
                            "Official YouTube Embed (No internal DSP)"
                        track != null -> "${track.artist} • Queue: ${player.queue.size} track(s)"
                        else -> "Open Music Player to add local audio files"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = if (track == null && player.playerSourceMode == PlayerSourceMode.LOCAL_LIBRARY) {
                    onOpenPlayer
                } else {
                    onTogglePlayPause
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalCyan.copy(alpha = 0.18f),
                    contentColor = SignalCyan
                ),
                border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.6f))
            ) {
                Icon(
                    imageVector = if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (player.isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (track == null) "Load" else if (player.isPlaying) "Pause" else "Play", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun EqStatusCard(
    uiState: MixerUiState,
    onOpenPeq: () -> Unit,
    onOpenGeq: () -> Unit,
    modifier: Modifier = Modifier
) {
    val peq = uiState.parametricEq
    val geq = uiState.graphicEq
    val activePeqBands = peq.bands.count { it.enabled }

    StudioModuleCard(
        title = "EQ STATUS",
        subtitle = "Parametric 4-Band & Graphic 31-Band",
        accentColor = SignalCyan,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onOpenPeq,
                modifier = Modifier.weight(1f),
                color = StudioChannelStrip,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (!peq.bypassed) SignalCyan.copy(alpha = 0.5f) else StudioBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("PEQ 4-BAND", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                        Text(
                            text = if (peq.bypassed) "BYPASS" else "ACTIVE",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (peq.bypassed) SignalAmber else SignalEmerald
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(peq.activePresetName, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
                    Text("$activePeqBands/4 bands • HPF ${if (peq.hpf.enabled) "ON" else "OFF"}", fontSize = 11.sp, color = TextMuted)
                }
            }

            Surface(
                onClick = onOpenGeq,
                modifier = Modifier.weight(1f),
                color = StudioChannelStrip,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (!geq.bypassed) SignalCyan.copy(alpha = 0.5f) else StudioBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("GEQ 31-BAND", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                        Text(
                            text = if (geq.bypassed) "BYPASS" else "ACTIVE",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (geq.bypassed) SignalAmber else SignalEmerald
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(geq.activePresetName, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
                    val nonZero = geq.bandGainsDb.count { kotlin.math.abs(it) > 0.1f }
                    Text("$nonZero/31 bands adjusted", fontSize = 11.sp, color = TextMuted)
                }
            }
        }
    }
}
