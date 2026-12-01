package com.auralis.audio.playback

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.auralis.audio.domain.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Resolves SAF audio file URIs into [AudioTrack] metadata safely off the main thread,
 * including embedded artwork detection and duration/sample-rate metadata.
 */
object AudioTrackResolver {

    suspend fun resolveTracks(context: Context, uris: List<Uri>): List<AudioTrack> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            uris.mapNotNull { uri ->
                runCatching {
                    runCatching {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    val displayName = queryDisplayName(appContext, uri)
                        ?.substringBeforeLast('.')
                        ?.ifBlank { null }
                        ?: "Audio Track"

                    var title = displayName
                    var artist = "Local File"
                    var album = "Device Storage"
                    var genre = "Unknown Genre"
                    var durationMs = 0L
                    var sampleRateHz: Int? = null
                    var hasEmbeddedArt = false

                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(appContext, uri)
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { title = it }
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { artist = it }
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { album = it }
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { genre = it }
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull()
                            ?.let { durationMs = it }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                                ?.toIntOrNull()
                                ?.let { sampleRateHz = it }
                        }
                        hasEmbeddedArt = retriever.embeddedPicture != null
                    } catch (_: Throwable) {
                        // Fall back cleanly to display name if metadata tags are unavailable
                    } finally {
                        runCatching { retriever.release() }
                    }

                    AudioTrack(
                        id = "saf_${uri.toString().hashCode().toUInt().toString(16)}",
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        genre = genre,
                        contentUri = uri.toString(),
                        sampleRateHz = sampleRateHz,
                        folderName = "SAF Selection",
                        dateAddedSec = System.currentTimeMillis() / 1000L,
                        hasEmbeddedArtwork = hasEmbeddedArt
                    )
                }.getOrNull()
            }
        }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }
}
