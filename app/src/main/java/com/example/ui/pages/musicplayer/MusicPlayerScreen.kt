package com.example.ui.pages.musicplayer

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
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
import com.example.audio.models.PlayerSourceMode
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
fun MusicPlayerScreen(
    uiState: MixerUiState,
    onSourceModeChange: (PlayerSourceMode) -> Unit,
    onAddLocalAudioUris: (List<Uri>) -> Unit,
    onPlayTrackFromLibrary: (AudioTrack) -> Unit,
    onAddToQueue: (AudioTrack) -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onYoutubeInputChange: (String) -> Unit,
    onLoadYoutubeVideo: (String) -> Unit,
    onSelectOutputDevice: (Int?) -> Unit,
    onRefreshDevices: () -> Unit,
    modifier: Modifier = Modifier
) {
    val player = uiState.musicPlayer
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
                title = "02 MUSIC PLAYER",
                subtitle = "Local Audio Library + Policy-Compliant YouTube Player",
                accentColor = SignalCyan,
                headerAction = {
                    val engineConnected = uiState.engineStatus.connectionState == com.example.audio.models.EngineConnectionState.CONNECTED
                    val pillLabel = when {
                        player.playerSourceMode == PlayerSourceMode.YOUTUBE_EMBED -> "POLICY EMBED"
                        engineConnected -> "DSP LIVE"
                        else -> "DSP STANDBY"
                    }
                    val pillColor = when {
                        player.playerSourceMode == PlayerSourceMode.YOUTUBE_EMBED -> SignalAmber
                        engineConnected -> SignalEmerald
                        else -> TextSecondary
                    }
                    LedStatusPill(
                        label = pillLabel,
                        ledColor = pillColor
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerSourceMode.entries.forEach { mode ->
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

        if (player.playerSourceMode == PlayerSourceMode.LOCAL_LIBRARY) {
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
                    title = "LOCAL AUDIO TRANSPORT",
                    subtitle = "MediaCodec PCM → Real-Time 10-Stage Float32 DSP Pipeline",
                    accentColor = SignalEmerald
                ) {
                    Text(
                        text = track?.title ?: "No Local Audio Track Selected",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track?.let { "${it.artist} • ${it.mimeType}" }
                            ?: "Tap '+ Add Local Audio' below to select MP3, WAV, FLAC, or M4A files",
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
                                contentDescription = "Toggle Shuffle",
                                tint = if (player.shuffleEnabled) SignalCyan else TextMuted
                            )
                        }
                        IconButton(
                            onClick = onPrevious,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_prev_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Previous",
                                tint = TextPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Surface(
                            onClick = onTogglePlayPause,
                            shape = CircleShape,
                            color = SignalCyan.copy(alpha = 0.2f),
                            border = BorderStroke(1.5.dp, SignalCyan),
                            modifier = Modifier
                                .size(56.dp)
                                .testTag("player_play_pause_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (player.isPlaying) "Pause" else "Play",
                                    tint = SignalCyan,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_next_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next",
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
                                contentDescription = "Repeat: ${player.repeatMode.label}",
                                tint = if (player.repeatMode == RepeatMode.OFF) TextMuted else SignalCyan
                            )
                        }
                    }
                }
            }

            // Local Music Library
            item {
                StudioModuleCard(
                    title = "LOCAL MUSIC LIBRARY (${player.libraryTracks.size})",
                    subtitle = "Storage Access Framework (Zero Broad Permissions)",
                    accentColor = SignalCyan,
                    headerAction = {
                        Button(
                            onClick = {
                                audioPickerLauncher.launch(
                                    arrayOf("audio/*", "application/ogg", "application/x-flac")
                                )
                            },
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
                            Text("Add Audio", fontSize = 12.sp)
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
                                    text = "No local audio files loaded",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Tap 'Add Audio' to pick local WAV, FLAC, MP3, or AAC files from your device.",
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
                        .clickable { onPlayTrackFromLibrary(track) },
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
                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Add to Queue",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }

            // Playback Queue
            item {
                StudioModuleCard(
                    title = "PLAYBACK QUEUE (${player.queue.size})",
                    subtitle = "Tap track to play immediately",
                    accentColor = SignalAmber,
                    headerAction = {
                        if (player.queue.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onClearQueue,
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Clear", fontSize = 11.sp, color = TextSecondary)
                            }
                        }
                    }
                ) {
                    if (player.queue.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Queue is empty", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            player.queue.forEachIndexed { idx, track ->
                                val active = idx == player.currentTrackIndex
                                Surface(
                                    onClick = { onPlayQueueIndex(idx) },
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
                                                imageVector = Icons.Default.Clear,
                                                contentDescription = "Remove from queue",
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
            // Policy-Compliant YouTube Player Mode
            item {
                StudioModuleCard(
                    title = "YOUTUBE PLAYER (POLICY COMPLIANT)",
                    subtitle = "Official Embedded Player — No Stream Extraction",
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
                                contentDescription = "YouTube Policy Notice",
                                tint = SignalAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "In compliance with YouTube Terms of Service, MIXER 360 PRO never rips, downloads, or intercepts audio from YouTube. Playback occurs inside the official YouTube embed and does NOT route through internal app DSP.",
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
                            label = { Text("YouTube URL or Video ID", fontSize = 12.sp) },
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
                            onClick = { onLoadYoutubeVideo(player.youtubeUrlOrId) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalAmber.copy(alpha = 0.2f),
                                contentColor = SignalAmber
                            ),
                            border = BorderStroke(1.dp, SignalAmber),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("youtube_load_button")
                        ) {
                            Text("Load")
                        }
                    }

                    if (!player.youtubeLoadedVideoId.isNullOrBlank()) {
                        val videoId = player.youtubeLoadedVideoId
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
                                        CookieManager.getInstance().setAcceptCookie(true)
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.loadWithOverviewMode = true
                                        settings.useWideViewPort = true
                                        settings.javaScriptCanOpenWindowsAutomatically = false
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        webChromeClient = WebChromeClient()
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val url = request?.url?.toString() ?: return false
                                                val isEmbed = url.contains("youtube.com/embed/") ||
                                                    url.contains("youtube-nocookie.com/embed/")
                                                if (isEmbed) return false
                                                runCatching {
                                                    val extIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                    ctx.startActivity(extIntent)
                                                }
                                                return true
                                            }
                                        }
                                    }
                                },
                                update = { webView ->
                                    if (webView.tag != videoId) {
                                        webView.tag = videoId
                                        val html = """
                                            <!DOCTYPE html>
                                            <html>
                                            <head>
                                              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
                                            </head>
                                            <body style="margin:0;padding:0;background:#070A0F;overflow:hidden;">
                                            <iframe width="100%" height="100%"
                                              style="position:fixed;top:0;left:0;width:100%;height:100%;border:0;"
                                              src="https://www.youtube.com/embed/$videoId?playsinline=1&rel=0&enablejsapi=1&origin=https://www.youtube.com"
                                              referrerpolicy="strict-origin-when-cross-origin"
                                              allow="autoplay; encrypted-media; picture-in-picture"
                                              allowfullscreen>
                                            </iframe>
                                            </body>
                                            </html>
                                        """.trimIndent()
                                        webView.loadDataWithBaseURL(
                                            "https://www.youtube.com",
                                            html,
                                            "text/html",
                                            "utf-8",
                                            null
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://www.youtube.com/watch?v=$videoId")
                                    )
                                    context.startActivity(intent)
                                }
                            },
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalAmber)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open in YouTube App / Browser", color = SignalAmber, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Output Device Selection
        item {
            StudioModuleCard(
                title = "OUTPUT SELECTION & ROUTING",
                subtitle = "Active Device: ${uiState.routing.selectedOutputDeviceName}",
                accentColor = SignalCyan,
                headerAction = {
                    IconButton(onClick = onRefreshDevices, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Audio Devices", tint = SignalCyan)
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
                        text = "Local Audio routes directly into AudioTrack preferred device & 10-stage DSP pipeline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
