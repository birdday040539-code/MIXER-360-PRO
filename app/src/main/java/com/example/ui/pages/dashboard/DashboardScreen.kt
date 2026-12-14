package com.example.ui.pages.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.PlayerSourceMode
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioLevelMeterBar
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: MixerUiState,
    onNavigate: (MixerPage) -> Unit,
    onProbeEngine: () -> Unit,
    onProbeGlobalEffect: () -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onToggleMasterMute: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = uiState.engineStatus.connectionState == EngineConnectionState.CONNECTED
    val statusColor = if (isConnected) SignalEmerald else SignalAmber

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("page_01_dashboard"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Console Branding & Audio Engine Status Banner
            item {
                StudioModuleCard(
                    title = "MIXER 360 PRO",
                    subtitle = "สตูดิโอเสียงดิจิทัลบนมือถือ • รุ่นทดลอง 001",
                    accentColor = statusColor,
                    headerAction = {
                        LedStatusPill(
                            label = uiState.engineStatus.connectionState.badgeText,
                            ledColor = statusColor,
                            isActive = true,
                            onClick = onProbeEngine
                        )
                    }
                ) {
                    Surface(
                        color = StudioInsetWell,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cable,
                                    contentDescription = "สถานะระบบประมวลผลเสียง",
                                    tint = statusColor,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "AUDIO ENGINE: ${uiState.engineStatus.connectionState.badgeText}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = statusColor
                                    )
                                    Text(
                                        text = uiState.engineStatus.statusMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = onProbeEngine,
                                modifier = Modifier.testTag("probe_engine_button"),
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "ตรวจสอบระบบเสียง",
                                    modifier = Modifier.size(16.dp),
                                    tint = SignalCyan
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ตรวจสอบ", fontSize = 11.sp, color = SignalCyan)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onProbeGlobalEffect,
                        modifier = Modifier.fillMaxWidth().testTag("probe_global_audio_effect_button"),
                        border = BorderStroke(1.dp, SignalViolet),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("ทดสอบปรับเสียงจากแอปภายนอก", fontSize = 12.sp, color = SignalViolet)
                    }
                    Text(
                        text = uiState.globalAudioEffectStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    // CPU / Latency / Target DSP telemetry
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryReadoutBox(
                            label = "การใช้ CPU",
                            value = uiState.engineStatus.cpuLoadPercent?.let {
                                String.format(java.util.Locale.US, "%.1f%%", it)
                            } ?: "-- %",
                            sub = if (isConnected) "DSP ทำงาน" else "ยังไม่เชื่อมต่อ",
                            accent = if (isConnected) SignalEmerald else TextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryReadoutBox(
                            label = "ความหน่วง",
                            value = uiState.engineStatus.latencyMs?.let {
                                String.format(java.util.Locale.US, "%.1f ms", it)
                            } ?: "-- ms",
                            sub = "${uiState.dspConfig.bufferSizeFrames} frames",
                            accent = if (isConnected) SignalCyan else TextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryReadoutBox(
                            label = "อัตราสุ่มเป้าหมาย",
                            value = "${uiState.dspConfig.sampleRateHz / 1000.0}k",
                            sub = "เตรียมระบบ Float32 แล้ว",
                            accent = SignalCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Input / Output Meters & Master Level
            item {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InputOutputMeterCard(
                            uiState = uiState,
                            onOpenAnalyzer = { onNavigate(MixerPage.ANALYZER) },
                            modifier = Modifier.weight(1f)
                        )
                        MasterLevelQuickCard(
                            uiState = uiState,
                            onMasterVolumeChange = onMasterVolumeChange,
                            onToggleMute = onToggleMasterMute,
                            onOpenMaster = { onNavigate(MixerPage.MASTER_MIXER) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        InputOutputMeterCard(
                            uiState = uiState,
                            onOpenAnalyzer = { onNavigate(MixerPage.ANALYZER) }
                        )
                        MasterLevelQuickCard(
                            uiState = uiState,
                            onMasterVolumeChange = onMasterVolumeChange,
                            onToggleMute = onToggleMasterMute,
                            onOpenMaster = { onNavigate(MixerPage.MASTER_MIXER) }
                        )
                    }
                }
            }

            // Current Music & EQ Status
            item {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CurrentMusicCard(
                            uiState = uiState,
                            onTogglePlayPause = onTogglePlayPause,
                            onOpenPlayer = { onNavigate(MixerPage.MUSIC_PLAYER) },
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
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CurrentMusicCard(
                            uiState = uiState,
                            onTogglePlayPause = onTogglePlayPause,
                            onOpenPlayer = { onNavigate(MixerPage.MUSIC_PLAYER) }
                        )
                        EqStatusCard(
                            uiState = uiState,
                            onOpenPeq = { onNavigate(MixerPage.PARAMETRIC_EQ) },
                            onOpenGeq = { onNavigate(MixerPage.GRAPHIC_EQ) }
                        )
                    }
                }
            }

            // FX Rack Status
            item {
                val activeFxCount = uiState.fxSlots.count { it.enabled }
                StudioModuleCard(
                    title = "สถานะแร็กเอฟเฟกต์",
                    subtitle = "$activeFxCount / ${uiState.fxSlots.size} Slots Enabled • Hybrid Insert / Send",
                    accentColor = SignalViolet,
                    headerAction = {
                        OutlinedButton(
                            onClick = { onNavigate(MixerPage.FX_RACK) },
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("เปิดแร็ก", fontSize = 11.sp, color = SignalViolet)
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
                                    if (slot.enabled) SignalViolet.copy(alpha = 0.6f) else StudioBorder
                                ),
                                shape = RoundedCornerShape(8.dp)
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

            // Quick Access to all 9 pages
            item {
                StudioModuleCard(
                    title = "เมนูควบคุมสตูดิโอ",
                    subtitle = "เข้าถึงเมนูทั้ง 9 ส่วนของ MIXER 360 PRO",
                    accentColor = SignalCyan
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
                                shape = RoundedCornerShape(10.dp),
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
                                        tint = SignalCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "P0${page.pageNumber}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp,
                                            color = SignalAmber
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
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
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
                fontSize = 15.sp,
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
private fun InputOutputMeterCard(
    uiState: MixerUiState,
    onOpenAnalyzer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.analyzerSnapshot
    StudioModuleCard(
        title = "มิเตอร์ระดับสัญญาณเข้า / ออก",
        subtitle = if (snap.hasAudioSignal) "ข้อมูลสัญญาณเสียง" else "รอเชื่อมต่อ — ยังไม่มีระบบประมวลผลเสียง",
        accentColor = SignalEmerald,
        modifier = modifier,
        headerAction = {
            OutlinedButton(
                onClick = onOpenAnalyzer,
                border = BorderStroke(1.dp, StudioBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("วิเคราะห์เสียง", fontSize = 11.sp, color = SignalCyan)
            }
        }
    ) {
        StudioLevelMeterBar(channelLabel = "IN L", levelDb = snap.peakLeftDb, clipped = snap.clippedLeft)
        Spacer(modifier = Modifier.height(6.dp))
        StudioLevelMeterBar(channelLabel = "IN R", levelDb = snap.peakRightDb, clipped = snap.clippedRight)
        Spacer(modifier = Modifier.height(8.dp))
        StudioLevelMeterBar(channelLabel = "OUT L", levelDb = snap.rmsLeftDb, clipped = snap.clippedLeft)
        Spacer(modifier = Modifier.height(6.dp))
        StudioLevelMeterBar(channelLabel = "OUT R", levelDb = snap.rmsRightDb, clipped = snap.clippedRight)
    }
}

@Composable
private fun MasterLevelQuickCard(
    uiState: MixerUiState,
    onMasterVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onOpenMaster: () -> Unit,
    modifier: Modifier = Modifier
) {
    val master = uiState.masterMixer
    val dbText = if (master.muted) "ปิดเสียงD" else String.format(java.util.Locale.US, "%+.1f dB", master.masterVolumeDb)
    StudioModuleCard(
        title = "ระดับเสียงหลัก",
        subtitle = "${uiState.routing.outputBus.label} • ${uiState.routing.selectedOutputDeviceName}",
        accentColor = if (master.muted) SignalCoral else SignalCyan,
        modifier = modifier,
        headerAction = {
            LedStatusPill(
                label = if (master.muted) "ปิดเสียงD" else "ปิดเสียง",
                ledColor = SignalCoral,
                isActive = master.muted,
                onClick = onToggleMute
            )
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = dbText,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = if (master.muted) SignalCoral else SignalCyan
            )
            OutlinedButton(
                onClick = onOpenMaster,
                border = BorderStroke(1.dp, StudioBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("มิกเซอร์หลัก", fontSize = 11.sp, color = TextPrimary)
            }
        }
        Slider(
            value = master.masterVolumeDb,
            onValueChange = onMasterVolumeChange,
            valueRange = -60f..10f,
            colors = SliderDefaults.colors(
                thumbColor = SignalCyan,
                activeTrackColor = SignalCyan,
                inactiveTrackColor = StudioInsetWell
            ),
            modifier = Modifier.testTag("dashboard_master_slider")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("-60 dB", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextMuted)
            Text("0 dB UNITY", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SignalAmber)
            Text("+10 dB", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextMuted)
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
        title = "เพลงปัจจุบัน",
        subtitle = player.playerSourceMode.label,
        accentColor = SignalCyan,
        modifier = modifier,
        headerAction = {
            OutlinedButton(
                onClick = onOpenPlayer,
                border = BorderStroke(1.dp, StudioBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("เล่นer", fontSize = 11.sp, color = SignalCyan)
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
                        else -> "ยังไม่ได้เลือกเพลง"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        player.playerSourceMode == PlayerSourceMode.YOUTUBE_EMBED ->
                            "เครื่องเล่น YouTube อย่างเป็นทางการ (ยังไม่ผ่าน DSP ภายในแอป)"
                        track != null -> "${track.artist} • Queue: ${player.queue.size} track(s)"
                        else -> "เปิดเครื่องเล่นเพลงเพื่อเพิ่มไฟล์เสียงจากเครื่อง"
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
                    contentDescription = if (player.isPlaying) "หยุดชั่วคราว" else "เล่น",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (track == null) "โหลด" else if (player.isPlaying) "หยุดชั่วคราว" else "เล่น", fontSize = 12.sp)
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
        title = "สถานะอีควอไลเซอร์",
        subtitle = "พาราเมตริก 4 แบนด์ และกราฟิก 31 แบนด์",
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
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (!peq.bypassed) SignalCyan.copy(alpha = 0.5f) else StudioBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("พารา EQ 4 แบนด์", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = TextSecondary)
                        Text(
                            text = if (peq.bypassed) "ข้ามเอฟเฟกต์" else "เปิดใช้งาน",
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
                shape = RoundedCornerShape(8.dp),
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
                            text = if (geq.bypassed) "ข้ามเอฟเฟกต์" else "เปิดใช้งาน",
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
