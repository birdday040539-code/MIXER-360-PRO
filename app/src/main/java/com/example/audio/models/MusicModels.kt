package com.example.audio.models

enum class RepeatMode(val label: String) {
    OFF("Off"),
    ALL("All"),
    ONE("One")
}

data class AudioTrack(
    val id: String,
    val uriString: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val mimeType: String
)

data class MusicPlayerState(
    val libraryTracks: List<AudioTrack> = emptyList(),
    val queue: List<AudioTrack> = emptyList(),
    val currentTrackIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val youtubeUrlOrId: String = "",
    val youtubeLoadedVideoId: String? = null,
    val playerSourceMode: PlayerSourceMode = PlayerSourceMode.LOCAL_LIBRARY,
    val isPlayerSheetExpanded: Boolean = false
) {
    val currentTrack: AudioTrack?
        get() = queue.getOrNull(currentTrackIndex)
}

enum class PlayerSourceMode(val label: String) {
    LOCAL_LIBRARY("Local Audio"),
    YOUTUBE_EMBED("YouTube (Policy Mode)")
}
