package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.audiofx.Equalizer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.audio.models.AudioTrack
import com.example.audio.models.ParametricEqParameters
import com.example.audio.models.GraphicEqParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Handles real local audio file metadata extraction via SAF URIs and standard Android
 * [MediaPlayer] preview playback. Does not claim internal C++/Oboe DSP processing in Build 001.
 */
class LocalAudioPlayerController(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var currentUri: Uri? = null
    private var equalizer: Equalizer? = null
    private var parametricEq = ParametricEqParameters()
    private var graphicEq = GraphicEqParameters()

    /** True only while a platform Equalizer is attached to the active MediaPlayer session. */
    fun isDspConnected(): Boolean = equalizer?.let { runCatching { it.enabled }.getOrDefault(false) } == true

    fun applyParametricEq(params: ParametricEqParameters) {
        parametricEq = params
        applyEqualizerBands()
    }

    fun applyGraphicEq(params: GraphicEqParameters) {
        graphicEq = params
        applyEqualizerBands()
    }

    private fun applyEqualizerBands() {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val count = eq.numberOfBands.toInt()
            for (i in 0 until count) {
                val centerHz = eq.getCenterFreq(i.toShort()).toFloat() / 1000f
                var gainDb = 0f
                if (!parametricEq.bypassed) {
                    parametricEq.bands.filter { it.enabled }.forEach { band ->
                        val widthOctaves = (1.4f / band.q.coerceAtLeast(0.3f)).coerceIn(0.12f, 3f)
                        val distance = kotlin.math.ln(centerHz / band.frequencyHz.coerceAtLeast(20f)) /
                            (kotlin.math.ln(2f) * widthOctaves)
                        gainDb += band.gainDb * kotlin.math.exp(-0.5f * distance * distance)
                    }
                }
                if (!graphicEq.bypassed && graphicEq.bandGainsDb.size == 31) {
                    gainDb += interpolateGraphicGain(centerHz, graphicEq.bandGainsDb)
                }
                val millibels = (gainDb * 100f).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                eq.setBandLevel(i.toShort(), millibels.toShort())
            }
            eq.enabled = true
        }
    }

    private fun interpolateGraphicGain(frequencyHz: Float, gains: List<Float>): Float {
        val frequencies = GraphicEqParameters.ISO_31_FREQUENCIES_HZ
        val f = frequencyHz.coerceIn(frequencies.first(), frequencies.last())
        val logF = kotlin.math.ln(f)
        for (i in 0 until frequencies.lastIndex) {
            val a = kotlin.math.ln(frequencies[i])
            val b = kotlin.math.ln(frequencies[i + 1])
            if (logF in a..b) {
                val t = ((logF - a) / (b - a)).coerceIn(0f, 1f)
                return gains[i] + (gains[i + 1] - gains[i]) * t
            }
        }
        return gains.last()
    }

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
        onError: (String) -> Unit,
        onAudioEffectState: (Boolean, String) -> Unit
    ) {
        val uri = Uri.parse(track.uriString)
        releasePlayer()
        currentUri = uri
        val player = MediaPlayer()
        mediaPlayer = player
        try {
            player.setDataSource(context, uri)
            player.setOnPreparedListener { mp ->
                runCatching {
                    equalizer?.release()
                    equalizer = Equalizer(0, mp.audioSessionId).also { effect ->
                        effect.enabled = true
                    }
                    applyEqualizerBands()
                }.onSuccess {
                    onAudioEffectState(true, "Android Equalizer attached to local playback")
                }.onFailure { error ->
                    runCatching { equalizer?.release() }
                    equalizer = null
                    onAudioEffectState(false, error.message ?: "Android Equalizer unavailable on this device")
                }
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
        runCatching { equalizer?.release() }
        equalizer = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        currentUri = null
    }
}
