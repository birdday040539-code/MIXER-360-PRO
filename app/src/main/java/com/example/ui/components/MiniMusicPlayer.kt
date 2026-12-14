package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.หยุดชั่วคราว
import androidx.compose.material.icons.filled.เล่นArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.models.Musicเล่นerState
import com.example.audio.models.เล่นerSourceMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioChannelStrip
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.StudioRackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MiniMusicเล่นer(
    playerState: Musicเล่นerState,
    onToggleเล่นหยุดชั่วคราว: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onExpandเล่นer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playerState.currentTrack
    val progress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mini_music_player"),
        color = StudioRackSurface,
        border = BorderStroke(1.dp, StudioBorder),
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = if (playerState.playerSourceMode == เล่นerSourceMode.YOUTUBE_EMBED) SignalAmber else SignalCyan,
                trackColor = StudioInsetWell
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpandเล่นer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioChannelStrip),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "เพลงปัจจุบัน",
                            tint = if (track != null) SignalCyan else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                playerState.playerSourceMode == เล่นerSourceMode.YOUTUBE_EMBED &&
                                    !playerState.youtubeLoadedVideoId.isNullOrBlank() ->
                                    "YouTube Embed: ${playerState.youtubeLoadedVideoId}"
                                track != null -> track.title
                                else -> "ยังไม่มีเพลงจากเครื่อง"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when {
                                    playerState.playerSourceMode == เล่นerSourceMode.YOUTUBE_EMBED ->
                                        "โหมดตามข้อกำหนด • ยังไม่ผ่าน DSP ภายในแอป"
                                    track != null ->
                                        "${track.artist} • ${formatTimeMs(playerState.positionMs)} / ${formatTimeMs(playerState.durationMs)}"
                                    else -> "แตะเพื่อโหลดเพลงหรือเปิดเครื่องเล่น"
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_prev")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "เพลงก่อนหน้า",
                            tint = TextPrimary
                        )
                    }
                    Surface(
                        onClick = onToggleเล่นหยุดชั่วคราว,
                        shape = CircleShape,
                        color = SignalCyan.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("mini_player_play_pause")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playerState.isเล่นing) Icons.Default.หยุดชั่วคราว else Icons.Default.เล่นArrow,
                                contentDescription = if (playerState.isเล่นing) "หยุดชั่วคราว" else "เล่น",
                                tint = SignalCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "เพลงถัดไป",
                            tint = TextPrimary
                        )
                    }
                    IconButton(
                        onClick = onExpandเล่นer,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("mini_player_expand")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = "ขยายเครื่องเล่นเพลง",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(java.util.Locale.US, "%02d:%02d", min, sec)
}
