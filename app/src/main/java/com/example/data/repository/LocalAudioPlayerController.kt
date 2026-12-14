package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.audio.models.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Handles real local audio file metadata extraction via SAF URIs and standard Android
 * [MediaPlayer] preview playback. Does not claim internal C++/Oboe DSP processing in Build 001.
 */
class LocalAudioPlayerController(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var currentUri: Uri? = null

    suspend fun resolveAudioTrack(uri: Uri): AudioTrack? = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            var displayName = uri.lastPathSegment ?: "Audio Track"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx) ?: displayName
                    }
                }

            val retriever = MediaMetadataRetriever()
            var title = displayName.substringBeforeLast('.')
            var artist = "Local File"
            var durationMs = 0L
            runCatching {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.let { durationMs = it }
            }
            runCatching { retriever.release() }

            val mimeType = context.contentResolver.getType(uri) ?: "audio/*"
            AudioTrack(
                id = uri.toString(),
                uriString = uri.toString(),
                title = title,
                artist = artist,
                durationMs = durationMs,
                mimeType = mimeType
            )
        }.getOrNull()
    }

    fun prepareAndPlay(
        track: AudioTrack,
        onPreparedDuration: (Long) -> Unit,
        onCompletion: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uri = Uri.parse(track.uriString)
        releasePlayer()
        currentUri = uri
        val player = MediaPlayer()
        mediaPlayer = player
        try {
            player.setDataSource(context, uri)
            player.setOnPreparedListener { mp ->
                onPreparedDuration(mp.duration.toLong().coerceAtLeast(0L))
                mp.start()
            }
            player.setOnCompletionListener {
                onCompletion()
            }
            player.setOnErrorListener { _, what, extra ->
                onError("Playback error ($what/$extra)")
                true
            }
            player.prepareAsync()
        } catch (e: Exception) {
            releasePlayer()
            onError(e.message ?: "Unable to open local audio URI")
        }
    }

    fun play(): Boolean {
        val player = mediaPlayer ?: return false
        return runCatching {
            if (!player.isPlaying) player.start()
            true
        }.getOrDefault(false)
    }

    fun pause() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        runCatching {
            mediaPlayer?.seekTo(positionMs.toInt().coerceAtLeast(0))
        }
    }

    fun getCurrentPositionMs(): Long {
        return runCatching {
            mediaPlayer?.currentPosition?.toLong() ?: 0L
        }.getOrDefault(0L)
    }

    fun isCurrentlyPlaying(): Boolean {
        return runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)
    }

    fun hasActiveTrack(uriString: String): Boolean {
        return mediaPlayer != null && currentUri?.toString() == uriString
    }

    fun releasePlayer() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        currentUri = null
    }
}
