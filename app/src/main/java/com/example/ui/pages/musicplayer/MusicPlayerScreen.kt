package com.example.ui.pages.musicplayer

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ล้างคิว
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.หยุดชั่วคราว
import androidx.compose.material.icons.filled.เล่นArrow
import androidx.compose.material.icons.filled.เล่นlistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Skipถัดไป
import androidx.compose.material.icons.filled.Skipก่อนหน้า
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.audio.models.AudioTrack
import com.example.audio.models.เพลงSourceMode
import com.example.audio.models.RepeatMode
import com.example.ui.components.ConsoleToggleChip
import com.example.ui.components.LedStatusPill
import com.example.ui.components.StudioModuleCard
import com.example.ui.components.formatTimeMs
import com.example.ui.state.MixerUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioChannelStrip
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MusicเพลงScreen(
    uiState: MixerUiState,
    onSourceModeChange: (เพลงSourceMode) -> Unit,
    onAddLocalAudioUris: (List<Uri>) -> Unit,
    onเล่นTrackFromLibrary: (AudioTrack) -> Unit,
    onAddToQueue: (AudioTrack) -> Unit,
    onเล่นQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onล้างคิวQueue: () -> Unit,
    onToggleเล่นหยุดชั่วคราว: () -> Unit,
    onก่อนหน้า: () -> Unit,
    onถัดไป: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleเล่นซ้ำ: () -> Unit,
    onToggleShuffle: () -> Unit,
    onYoutubeInputChange: (String) -> Unit,
    onโหลดYoutubeVideo: (String) -> Unit,
    onSelectOutputDevice: (Int?) -> Unit,
    onRefreshDevices: () -> Unit,
    modifier: Modifier = Modifier
) {
    val player = uiState.musicเพลง
    val context = LocalContext.current
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddLocalAudioUris(uris)
        }
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("page_02_music_player"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Source Switcher & DSP Hook Status
        item {
            StudioModuleCard(
                title = "02 MUSIC เครื่องเล่น",
                subtitle = "Local Audio Library + Policy-Compliant YouTube เพลง",
                accentColor = SignalCyan,
                headerAction = {
                    LedStatusPill(
                        label = "เตรียมจุดเชื่อมต่อ DSP",
                        ledColor = SignalAmber
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    เพลงSourceMode.entries.forEach { mode ->
                        val selected = player.playerSourceMode == mode
                        Surface(
                            onClick = { onSourceModeChange(mode) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("player_mode_${mode.name}"),
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) SignalCyan.copy(alpha = 0.16f) else StudioChannelStrip,
                            border = BorderStroke(1.dp, if (selected) SignalCyan else StudioBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = if (selected) SignalCyan else TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (player.playerSourceMode == เพลงSourceMode.LOCAL_LIBRARY) {
            // Active Transport Deck
            item {
                val track = player.currentTrack
                val duration = player.durationMs.coerceAtLeast(1L)
                val currentFraction = if (isScrubbing) {
                    scrubFraction
                } else if (player.durationMs > 0L) {
                    (player.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                } else 0f

                StudioModuleCard(
                    title = "ควบคุมการเล่นไฟล์เสียงในเครื่อง",
                    subtitle = "Preview via Android Mediaเพลง • DSP Pipeline binds in Build 002",
                    accentColor = SignalEmerald
                ) {
                    Text(
                        text = track?.title ?: "ยังไม่ได้เลือกเพลงจากเครื่อง",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track?.let { "${it.artist} • ${it.mimeType}" }
                            ?: "แตะ '+ เพิ่มไฟล์เสียง' เพื่อเลือกไฟล์ MP3, WAV, FLAC หรือ M4A",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Slider(
                        value = currentFraction,
                        onValueChange = {
                            isScrubbing = true
                            scrubFraction = it
                        },
                        onValueChangeFinished = {
                            isScrubbing = false
                            if (player.durationMs > 0L) {
                                onSeekTo((scrubFraction * player.durationMs).toLong())
                            }
                        },
                        enabled = track != null && player.durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = SignalCyan,
                            activeTrackColor = SignalCyan,
                            inactiveTrackColor = StudioInsetWell
                        ),
                        modifier = Modifier.testTag("player_seek_bar")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatTimeMs(
                                if (isScrubbing) (scrubFraction * player.durationMs).toLong()
                                else player.positionMs
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                        Text(
                            text = formatTimeMs(player.durationMs),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Transport buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleShuffle,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_shuffle_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "สลับเพลงแบบสุ่ม",
                                tint = if (player.shuffleEnabled) SignalCyan else TextMuted
                            )
                        }
                        IconButton(
                            onClick = onก่อนหน้า,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_prev_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Skipก่อนหน้า,
                                contentDescription = "ก่อนหน้า",
                                tint = TextPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Surface(
                            onClick = onToggleเล่นหยุดชั่วคราว,
                            shape = CircleShape,
                            color = SignalCyan.copy(alpha = 0.2f),
                            border = BorderStroke(1.5.dp, SignalCyan),
                            modifier = Modifier
                                .size(56.dp)
                                .testTag("player_play_pause_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (player.isเล่นing) Icons.Default.หยุดชั่วคราว else Icons.Default.เล่นArrow,
                                    contentDescription = if (player.isเล่นing) "หยุดชั่วคราว" else "เล่น",
                                    tint = SignalCyan,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onถัดไป,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_next_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Skipถัดไป,
                                contentDescription = "ถัดไป",
                                tint = TextPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(
                            onClick = onCycleRepeat,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_repeat_btn")
                        ) {
                            Icon(
                                imageVector = if (player.repeatMode == RepeatMode.ONE) {
                                    Icons.Default.RepeatOne
                                } else {
                                    Icons.Default.Repeat
                                },
                                contentDescription = "เล่นซ้ำ: ${player.repeatMode.label}",
                                tint = if (player.repeatMode == RepeatMode.OFF) TextMuted else SignalCyan
                            )
                        }
                    }
                }
            }

            // Local Music Library
            item {
                StudioModuleCard(
                    title = "คลังเพลงในเครื่อง (${player.libraryTracks.size})",
                    subtitle = "เลือกรายการผ่านระบบ Android โดยไม่ขอสิทธิ์เข้าถึงไฟล์ทั้งหมด",
                    accentColor = SignalCyan,
                    headerAction = {
                        Button(
                            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalCyan.copy(alpha = 0.18f),
                                contentColor = SignalCyan
                            ),
                            border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("add_local_audio_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("เพิ่มไฟล์เสียง", fontSize = 12.sp)
                        }
                    }
                ) {
                    if (player.libraryTracks.isEmpty()) {
                        Surface(
                            color = StudioInsetWell,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AudioFile,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "ยังไม่มีไฟล์เสียง",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Tap 'เพิ่มไฟล์เสียง' to pick local WAV, FLAC, MP3, or AAC files from your device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(player.libraryTracks, key = { _, t -> t.id }) { _, track ->
                val isCurrent = player.currentTrack?.id == track.id
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onเล่นTrackFromLibrary(track) },
                    color = if (isCurrent) StudioChannelStrip else StudioInsetWell,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isCurrent) SignalCyan else StudioBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AudioFile,
                            contentDescription = null,
                            tint = if (isCurrent) SignalCyan else TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isCurrent) SignalCyan else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${track.artist} • ${formatTimeMs(track.durationMs)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                        IconButton(
                            onClick = { onAddToQueue(track) },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.เล่นlistAdd,
                                contentDescription = "เพิ่มเข้าคิว",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }

            // เล่นback Queue
            item {
                StudioModuleCard(
                    title = "คิวเล่นเพลง (${player.queue.size})",
                    subtitle = "แตะเพลงเพื่อเล่นทันที",
                    accentColor = SignalAmber,
                    headerAction = {
                        if (player.queue.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onล้างคิวQueue,
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("ล้างคิว", fontSize = 11.sp, color = TextSecondary)
                            }
                        }
                    }
                ) {
                    if (player.queue.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.QueueMusic, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ยังไม่มีเพลงในคิว", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            player.queue.forEachIndexed { idx, track ->
                                val active = idx == player.currentTrackIndex
                                Surface(
                                    onClick = { onเล่นQueueIndex(idx) },
                                    color = if (active) SignalAmber.copy(alpha = 0.12f) else StudioInsetWell,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (active) SignalAmber else StudioBorder)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${idx + 1}".padStart(2, '0'),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = if (active) SignalAmber else TextMuted
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (active) SignalAmber else TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onRemoveFromQueue(idx) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ล้างคิว,
                                                contentDescription = "นำออกจากคิว",
                                                tint = TextMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Policy-Compliant YouTube เพลง Mode
            item {
                StudioModuleCard(
                    title = "YOUTUBE เครื่องเล่น (POLICY COMPLIANT)",
                    subtitle = "Official Embedded เพลง — No Stream Extraction",
                    accentColor = SignalAmber
                ) {
                    Surface(
                        color = SignalAmber.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "ข้อกำหนดการใช้งาน YouTube",
                                tint = SignalAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "In compliance with YouTube Terms of Service, MIXER 360 PRO never rips, downloads, or intercepts audio from YouTube. เล่นback occurs inside the official YouTube embed and does NOT route through internal app DSP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = player.youtubeUrlOrId,
                            onValueChange = onYoutubeInputChange,
                            label = { Text("ลิงก์ YouTube หรือรหัสวิดีโอ", fontSize = 12.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SignalAmber,
                                unfocusedBorderColor = StudioBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("youtube_input_field")
                        )
                        Button(
                            onClick = { onโหลดYoutubeVideo(player.youtubeUrlOrId) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalAmber.copy(alpha = 0.2f),
                                contentColor = SignalAmber
                            ),
                            border = BorderStroke(1.dp, SignalAmber),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("youtube_load_button")
                        ) {
                            Text("โหลด")
                        }
                    }

                    if (!player.youtubeโหลดedVideoId.isNullOrBlank()) {
                        val videoId = player.youtubeโหลดedVideoId
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioInsetWell)
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mediaเล่นbackRequiresUserGesture = false
                                        webChromeClient = WebChromeClient()
                                        webViewClient = WebViewClient()
                                    }
                                },
                                update = { webView ->
                                    val embedUrl = "https://www.youtube.com/embed/$videoId?playsinline=1"
                                    if (webView.url != embedUrl) {
                                        webView.loadUrl(embedUrl)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://www.youtube.com/watch?v=$videoId")
                                )
                                context.startActivity(intent)
                            },
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalAmber)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("เปิดในแอป YouTube / เบราว์เซอร์", color = SignalAmber, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Output Device Selection
        item {
            StudioModuleCard(
                title = "เลือกอุปกรณ์และเส้นทางเสียง",
                subtitle = "อุปกรณ์ที่ใช้งาน: ${uiState.routing.selectedOutputDeviceName}",
                accentColor = SignalCyan,
                headerAction = {
                    IconButton(onClick = onRefreshDevices, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "ค้นหาอุปกรณ์เสียงอีกครั้ง", tint = SignalCyan)
                    }
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.availableOutputDevices.forEach { dev ->
                        val isSelected = (dev.isDefault && uiState.routing.selectedOutputDeviceId == null) ||
                            dev.id == uiState.routing.selectedOutputDeviceId
                        ConsoleToggleChip(
                            label = "${dev.name} [${dev.typeLabel}]",
                            checked = isSelected,
                            activeColor = SignalCyan,
                            onClick = { onSelectOutputDevice(if (dev.isDefault) null else dev.id) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Headphones, contentDescription = null, tint = TextMuted, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "เตรียมจุดเชื่อมต่อไฟล์เสียงในเครื่องกับ DSP C++/Oboe สำหรับรุ่น 002 แล้ว",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
