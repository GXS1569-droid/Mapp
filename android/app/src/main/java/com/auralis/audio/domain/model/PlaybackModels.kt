package com.auralis.audio.domain.model

/**
 * Represents an audio track in the local library or active playback queue.
 */
data class AudioTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val genre: String = "Unknown Genre",
    val contentUri: String? = null,
    val sampleRateHz: Int? = null,
    val bitDepth: Int? = null,
    val channelCount: Int = 2,
    val albumId: Long? = null,
    val folderName: String = "Device Storage",
    val folderPath: String = "",
    val dateAddedSec: Long = 0L,
    val replayGainTrackDb: Float? = null,
    val customArtworkPath: String? = null,
    val artworkAttribution: String? = null,
    val hasEmbeddedArtwork: Boolean = false
) {
    val albumKey: String
        get() = "${artist.trim().lowercase()}::${album.trim().lowercase()}"
}

enum class RepeatMode {
    OFF,
    ONE,
    ALL
}

enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    FOLDERS("Folders"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
    RECENT("Recent")
}

enum class LibrarySortOrder(val label: String) {
    TITLE("Title A–Z"),
    ARTIST("Artist"),
    ALBUM("Album"),
    DURATION("Duration"),
    RECENT("Recently Added")
}

data class AudioAlbum(
    val albumKey: String,
    val albumName: String,
    val artistName: String,
    val albumId: Long?,
    val trackCount: Int,
    val representativeTrack: AudioTrack
)

data class AudioArtist(
    val artistName: String,
    val trackCount: Int,
    val albumCount: Int,
    val representativeTrack: AudioTrack
)

data class AudioGenre(
    val genreName: String,
    val trackCount: Int,
    val representativeTrack: AudioTrack
)

data class AudioFolder(
    val folderPath: String,
    val folderName: String,
    val trackCount: Int,
    val representativeTrack: AudioTrack
)

data class UserPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<String>,
    val updatedAtEpochMs: Long
)

enum class ArtworkSourceType(val label: String) {
    USER_SONG("Custom Song Art (Offline)"),
    USER_ALBUM("Custom Album Art (Offline)"),
    EMBEDDED("Embedded Audio Metadata"),
    MEDIA_STORE("Device MediaStore Art"),
    FOLDER_IMAGE("Local Folder Cover"),
    FALLBACK("Generated Fallback")
}

enum class ArtworkAssignmentScope(val label: String) {
    SONG_ONLY("This Song Only"),
    ENTIRE_ALBUM("Entire Album")
}

enum class ArtworkMatchTier(val label: String) {
    STRONG("Strong match"),
    POSSIBLE("Possible match"),
    WEAK("Weak match"),
    REJECTED("Rejected")
}

data class OnlineArtworkCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val previewUrl: String,
    val downloadUrl: String,
    val resolutionLabel: String,
    val providerName: String,
    val licenseAndTermsNote: String,
    val releaseId: String? = null,
    val matchTier: ArtworkMatchTier = ArtworkMatchTier.POSSIBLE,
    val matchScore: Int = 0,
    val matchReason: String = "",
    val matchedProviders: List<String> = emptyList(),
    val releaseGroupId: String? = null,
    val isCompilation: Boolean = false
)

data class PlaybackState(
    val currentTrack: AudioTrack? = null,
    val queue: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val isMediaEngineConnected: Boolean = false,
    val isBackgroundServiceActive: Boolean = false,
    val engineStatusNote: String = "Media3 ExoPlayer & MediaSessionService ready",
    val errorMessage: String? = null
)
