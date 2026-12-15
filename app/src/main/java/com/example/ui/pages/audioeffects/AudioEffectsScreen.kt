package com.example.ui.pages.audioeffects

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.example.audio.models.SignalGeneratorMode
import com.example.audio.models.StereoSeparationParams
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
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun AudioEffectsScreen(
    uiState: MixerUiState,
    onUpdateBassEnhancer: ((BassEnhancerParams) -> BassEnhancerParams) -> Unit,
    onApplyBassProfile: (BassProfile) -> Unit,
    onUpdateStereoSeparation: ((StereoSeparationParams) -> StereoSeparationParams) -> Unit,
    onUpdateCompressor: ((MasterCompressorParams) -> MasterCompressorParams) -> Unit,
    onUpdateLimiter: ((MasterLimiterParams) -> MasterLimiterParams) -> Unit,
    onUpdateMaster: ((MasterMixerParameters) -> MasterMixerParameters) -> Unit,
    onSelectSignalGenerator: (SignalGeneratorMode) -> Unit,
    onNavigate: (MixerPage) -> Unit,
    modifier: Modifier = Modifier
) {
    val master = uiState.masterMixer
    val bass = master.bassEnhancer
    val stereo = master.stereoSeparation
    val comp = master.compressor
    val limiter = master.limiter

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("page_02_audio_effects"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. SUB-BASS & PUNCH ENHANCER ENGINE (Bass Booster feature)
        item {
            StudioModuleCard(
                title = "02 SUB-BASS & PUNCH ENGINE",
                subtitle = "${bass.profileName} • ${bass.centerFreqHz.toInt()} Hz • Harmonics ${bass.harmonicDrivePercent.toInt()}%",
                accentColor = SignalCoral,
                headerAction = {
                    LedStatusPill(
                        label = if (bass.enabled) "BASS ACTIVE" else "BYPASSED",
                        ledColor = if (bass.enabled) SignalCoral else SignalAmber,
                        isActive = bass.enabled,
                        onClick = { onUpdateBassEnhancer { it.copy(enabled = !it.enabled) } },
                        modifier = Modifier.testTag("sfx_bass_toggle")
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
                            testTag = "sfx_bass_profile_${profile.name}",
                            onClick = { onApplyBassProfile(profile) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SUB CENTER: ${bass.centerFreqHz.toInt()} Hz",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
                Slider(
                    value = bass.centerFreqHz,
                    onValueChange = { hz ->
                        onUpdateBassEnhancer { it.copy(enabled = true, centerFreqHz = hz, profileName = "Custom") }
                    },
                    valueRange = 35f..110f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalCoral,
                        activeTrackColor = SignalCoral,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_bass_freq_slider")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SUB BOOST: +${String.format(Locale.US, "%.1f", bass.subBoostDb)} dB",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (bass.enabled) SignalCoral else TextSecondary
                    )
                    Text(
                        text = "${bass.centerFreqHz.toInt()} Hz Center",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                }
                Slider(
                    value = bass.subBoostDb,
                    onValueChange = { db ->
                        onUpdateBassEnhancer { it.copy(enabled = true, subBoostDb = db, profileName = "Custom") }
                    },
                    valueRange = 0f..15f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalCoral,
                        activeTrackColor = SignalCoral,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_bass_boost_slider")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "HARMONICS DRIVE: ${bass.harmonicDrivePercent.toInt()}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
                Slider(
                    value = bass.harmonicDrivePercent,
                    onValueChange = { dr ->
                        onUpdateBassEnhancer { it.copy(enabled = true, harmonicDrivePercent = dr, profileName = "Custom") }
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalAmber,
                        activeTrackColor = SignalAmber,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_bass_drive_slider")
                )

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "TRANSIENT PUNCH: ${bass.punchPercent.toInt()}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
                Slider(
                    value = bass.punchPercent,
                    onValueChange = { punch ->
                        onUpdateBassEnhancer { it.copy(enabled = true, punchPercent = punch, profileName = "Custom") }
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalEmerald,
                        activeTrackColor = SignalEmerald,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_bass_punch_slider")
                )
                ConsoleToggleChip(
                    label = if (bass.subMonoFocus) "SUB-MONO LOCK: ON" else "SUB-MONO LOCK: OFF",
                    checked = bass.subMonoFocus,
                    activeColor = SignalCyan,
                    testTag = "sfx_bass_mono_focus",
                    onClick = { onUpdateBassEnhancer { it.copy(subMonoFocus = !it.subMonoFocus) } }
                )
            }
        }

        // 1.5 LIVE VOCAL & TONE ENHANCEMENT (Sweet Vocal, Warm Sound, Crystal Clear, Smooth Treble)
        item {
            val bass = master.bassEnhancer
            StudioModuleCard(
                title = "LIVE VOCAL & TONE ENHANCEMENT",
                subtitle = "Sweet Vocal • Warm Sound • Crystal Clear • Smooth Treble",
                accentColor = SignalEmerald,
                headerAction = {
                    LedStatusPill(
                        label = "LIVE DSP ACTIVE",
                        ledColor = SignalEmerald,
                        isActive = true
                    )
                }
            ) {
                // Sweet Vocal toggle/slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SWEET VOCAL (Mellow Mid-High Air)",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = SignalEmerald
                    )
                }
                Text(
                    text = "Enhances vocal presence and warmth for YouTube/Spotify music & voice",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ConsoleToggleChip(
                            label = "SWEET OFF",
                            checked = !bass.subMonoFocus,
                            activeColor = SignalAmber,
                            onClick = { onUpdateBassEnhancer { it.copy(subMonoFocus = false) } }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ConsoleToggleChip(
                            label = "SWEET VOCAL ON",
                            checked = bass.subMonoFocus,
                            activeColor = SignalEmerald,
                            onClick = { onUpdateBassEnhancer { it.copy(subMonoFocus = true) } }
                        )
                    }
                }
            }
        }

        // 2. 3D SURROUND VIRTUALIZER & LOUDNESS BOOSTER
        item {
            StudioModuleCard(
                title = "3D SURROUND VIRTUALIZER & LOUDNESS",
                subtitle = "Spatial 3D Audio Widening & Loudness Volume Booster",
                accentColor = SignalAmber,
                headerAction = {
                    LedStatusPill(
                        label = if (master.virtualizerStrengthPercent > 0f || master.loudnessBoostDb > 0f) "SFX ACTIVE" else "FLAT",
                        ledColor = SignalAmber,
                        isActive = master.virtualizerStrengthPercent > 0f || master.loudnessBoostDb > 0f
                    )
                }
            ) {
                // 3D Virtualizer Strength
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "3D SURROUND VIRTUALIZER: ${master.virtualizerStrengthPercent.toInt()}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = SignalAmber
                    )
                }
                Slider(
                    value = master.virtualizerStrengthPercent,
                    onValueChange = { v -> onUpdateMaster { it.copy(virtualizerStrengthPercent = v) } },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalAmber,
                        activeTrackColor = SignalAmber,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_virtualizer_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Loudness Booster dB
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LOUDNESS BOOSTER: +${String.format(Locale.US, "%.1f", master.loudnessBoostDb)} dB",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = SignalEmerald
                    )
                }
                Slider(
                    value = master.loudnessBoostDb,
                    onValueChange = { ld -> onUpdateMaster { it.copy(loudnessBoostDb = ld) } },
                    valueRange = 0f..12f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalEmerald,
                        activeTrackColor = SignalEmerald,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_loudness_slider")
                )
            }
        }

        // 3. STEREO L/R SEPARATION & WIDTH MATRIX
        item {
            StudioModuleCard(
                title = "STEREO L/R SEPARATION & WIDTH",
                subtitle = "Mid/Side Matrix • Left/Right Gain Trim & Width %",
                accentColor = SignalCyan,
                headerAction = {
                    LedStatusPill(
                        label = if (stereo.swapLeftRight) "SWAPPED L/R" else "NORMAL L/R",
                        ledColor = if (stereo.swapLeftRight) SignalAmber else SignalEmerald,
                        isActive = stereo.swapLeftRight,
                        onClick = { onUpdateStereoSeparation { it.copy(swapLeftRight = !it.swapLeftRight) } }
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STEREO WIDTH: ${stereo.stereoWidthPercent.toInt()}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = SignalCyan
                    )
                    OutlinedButton(
                        onClick = { onUpdateStereoSeparation { it.copy(stereoWidthPercent = 100f, leftGainDb = 0f, rightGainDb = 0f) } },
                        border = BorderStroke(1.dp, StudioBorder),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Reset 100%", fontSize = 10.sp, color = TextPrimary)
                    }
                }
                Slider(
                    value = stereo.stereoWidthPercent,
                    onValueChange = { w -> onUpdateStereoSeparation { it.copy(stereoWidthPercent = w) } },
                    valueRange = 0f..200f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalCyan,
                        activeTrackColor = SignalCyan,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_stereo_width_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LEFT CHANNEL TRIM: ${String.format(Locale.US, "%+.1f", stereo.leftGainDb)} dB",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
                Slider(
                    value = stereo.leftGainDb,
                    onValueChange = { g -> onUpdateStereoSeparation { it.copy(leftGainDb = g) } },
                    valueRange = -12f..12f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalCyan,
                        activeTrackColor = SignalCyan,
                        inactiveTrackColor = StudioInsetWell
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RIGHT CHANNEL TRIM: ${String.format(Locale.US, "%+.1f", stereo.rightGainDb)} dB",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
                Slider(
                    value = stereo.rightGainDb,
                    onValueChange = { g -> onUpdateStereoSeparation { it.copy(rightGainDb = g) } },
                    valueRange = -12f..12f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalViolet,
                        activeTrackColor = SignalViolet,
                        inactiveTrackColor = StudioInsetWell
                    )
                )
            }
        }

        // 4. MASTER DYNAMICS (COMPRESSOR & LIMITER)
        item {
            StudioModuleCard(
                title = "MASTER DYNAMICS (COMP & LIMITER)",
                subtitle = "Threshold ${comp.thresholdDb.toInt()} dB • Ratio ${comp.ratio.toInt()}:1 • Ceiling ${limiter.ceilingDb.toInt()} dB",
                accentColor = SignalViolet,
                headerAction = {
                    LedStatusPill(
                        label = if (comp.enabled) "COMP ACTIVE" else "BYPASSED",
                        ledColor = if (comp.enabled) SignalViolet else TextMuted,
                        isActive = comp.enabled,
                        onClick = { onUpdateCompressor { it.copy(enabled = !it.enabled) } },
                        modifier = Modifier.testTag("sfx_comp_toggle")
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "COMP THRESHOLD: ${String.format(Locale.US, "%+.1f", comp.thresholdDb)} dB",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (comp.enabled) SignalViolet else TextSecondary
                    )
                }
                Slider(
                    value = comp.thresholdDb,
                    onValueChange = { t -> onUpdateCompressor { it.copy(enabled = true, thresholdDb = t) } },
                    valueRange = -40f..0f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalViolet,
                        activeTrackColor = SignalViolet,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_comp_thresh_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LIMITER CEILING: ${String.format(Locale.US, "%+.1f", limiter.ceilingDb)} dB",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (limiter.enabled) SignalAmber else TextSecondary
                    )
                    LedStatusPill(
                        label = if (limiter.enabled) "LIMITER ON" else "OFF",
                        ledColor = SignalAmber,
                        isActive = limiter.enabled,
                        onClick = { onUpdateLimiter { it.copy(enabled = !it.enabled) } }
                    )
                }
                Slider(
                    value = limiter.ceilingDb,
                    onValueChange = { c -> onUpdateLimiter { it.copy(enabled = true, ceilingDb = c) } },
                    valueRange = -12f..0f,
                    colors = SliderDefaults.colors(
                        thumbColor = SignalAmber,
                        activeTrackColor = SignalAmber,
                        inactiveTrackColor = StudioInsetWell
                    ),
                    modifier = Modifier.testTag("sfx_limiter_ceiling_slider")
                )
            }
        }

        // 5. TEST SIGNAL GENERATOR
        item {
            StudioModuleCard(
                title = "TEST SIGNAL GENERATOR",
                subtitle = "Sine Wave & Noise Calibration Tones for DSP",
                accentColor = SignalAmber
            ) {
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
    }
}
