package com.auralis.audio.playback

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.auralis.audio.domain.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Scans device local audio files via Android [MediaStore] across API 26–36.
 * Respects runtime storage permissions (`READ_MEDIA_AUDIO` on Android 13+,
 * `READ_EXTERNAL_STORAGE` on Android 8–12).
 */
object LocalMusicScanner {

    private const val TAG = "LocalMusicScanner"

    fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            requiredAudioPermission()
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun scanDeviceLibrary(context: Context): List<AudioTrack> = withContext(Dispatchers.IO) {
        if (!hasAudioPermission(context)) return@withContext emptyList()

        val tracks = mutableListOf<AudioTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val displayCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    if (durationMs in 1L..2_000L) continue // Skip ultra-short notification/UI chimes

                    val contentUri: Uri = ContentUris.withAppendedId(
                        collection,
                        mediaId
                    )
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val displayName = if (displayCol >= 0) cursor.getString(displayCol) else null
                    val title = rawTitle?.takeIf { it.isNotBlank() }
                        ?: displayName?.substringBeforeLast('.')
                        ?: "Audio Track"

                    val artist = if (artistCol >= 0) {
                        cursor.getString(artistCol)
                            ?.takeUnless { it.isBlank() || it == "<unknown>" }
                            ?: "Unknown Artist"
                    } else {
                        "Unknown Artist"
                    }
                    val album = if (albumCol >= 0) {
                        cursor.getString(albumCol)
                            ?.takeUnless { it.isBlank() || it == "<unknown>" }
                            ?: "Unknown Album"
                    } else {
                        "Unknown Album"
                    }
                    val genre = if (genreCol >= 0) {
                        cursor.getString(genreCol)
                            ?.takeUnless { it.isBlank() || it == "<unknown>" }
                            ?: "Unknown Genre"
                    } else {
                        "Unknown Genre"
                    }
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol).takeIf { it > 0L } else null
                    val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L

                    val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val folderPath = if (filePath.isNotBlank()) {
                        File(filePath).parent.orEmpty()
                    } else if (relPathCol >= 0) {
                        cursor.getString(relPathCol).orEmpty().trimEnd('/')
                    } else {
                        ""
                    }
                    val folderName = folderPath.substringAfterLast('/').ifBlank { "Device Music" }

                    tracks += AudioTrack(
                        id = "ms_$mediaId",
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        genre = genre,
                        contentUri = contentUri.toString(),
                        albumId = albumId,
                        folderName = folderName,
                        folderPath = folderPath,
                        dateAddedSec = dateAdded
                    )
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to scan MediaStore audio library", err)
        }
        tracks
    }
}
