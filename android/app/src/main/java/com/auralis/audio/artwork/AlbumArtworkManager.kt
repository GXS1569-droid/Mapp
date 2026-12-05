package com.auralis.audio.artwork

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.auralis.audio.data.local.db.AlbumArtworkEntity
import com.auralis.audio.data.local.db.LibraryDao
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.ArtworkSourceType
import com.auralis.audio.domain.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class ResolvedArtworkResult(
    val bitmap: Bitmap?,
    val sourceType: ArtworkSourceType,
    val localFileUri: String? = null,
    val attribution: String? = null
)

/**
 * Memory-bounded local & offline album artwork manager for Auralis.
 *
 * Resolution priority:
 * 1. User-assigned song artwork (persisted locally in filesDir/artwork/songs + Room)
 * 2. User-assigned album artwork (persisted locally in filesDir/artwork/albums + Room)
 * 3. Embedded audio metadata artwork (MediaMetadataRetriever.embeddedPicture)
 * 4. Device MediaStore album art / local folder cover images (cover.jpg, folder.jpg, album.jpg)
 * 5. null -> UI renders clean deterministic vector fallback artwork
 */
class AlbumArtworkManager(
    context: Context,
    private val libraryDao: LibraryDao
) {
    private val appContext = context.applicationContext
    private val songArtDir = File(appContext.filesDir, "artwork/songs").apply { mkdirs() }
    private val albumArtDir = File(appContext.filesDir, "artwork/albums").apply { mkdirs() }
    private val cacheDir = File(appContext.cacheDir, "artwork_cache").apply { mkdirs() }

    private val _artworkRevision = MutableStateFlow(0L)
    val artworkRevision: StateFlow<Long> = _artworkRevision.asStateFlow()

    private data class CachedArtworkEntry(
        val bitmap: Bitmap,
        val sourceType: ArtworkSourceType,
        val localFileUri: String?,
        val attribution: String?
    )

    // Bounded 16 MiB bitmap LRU cache to prevent memory leaks or OOM during scrolling
    private val memoryCache = object : LruCache<String, CachedArtworkEntry>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: CachedArtworkEntry): Int = value.bitmap.byteCount
    }

    private fun songTargetKey(trackId: String): String = "song::$trackId"
    private fun albumTargetKey(albumKey: String): String = "album::$albumKey"

    private fun sanitizeFileKey(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(96)

    fun resolveFastNotificationArtworkUri(track: AudioTrack): Uri? {
        if (!track.customArtworkPath.isNullOrBlank()) {
            val f = File(track.customArtworkPath)
            if (f.exists()) return Uri.fromFile(f)
        }
        val songFile = File(songArtDir, "${sanitizeFileKey(track.id)}.jpg")
        if (songFile.exists()) return Uri.fromFile(songFile)

        val albumFile = File(albumArtDir, "${sanitizeFileKey(track.albumKey)}.jpg")
        if (albumFile.exists()) return Uri.fromFile(albumFile)

        val embeddedCacheFile = File(cacheDir, "emb_${sanitizeFileKey(track.id)}.jpg")
        if (embeddedCacheFile.exists()) return Uri.fromFile(embeddedCacheFile)

        return track.albumId?.let { albumId ->
            ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId
            )
        }
    }

    suspend fun resolveArtwork(
        track: AudioTrack,
        maxDimensionPx: Int = 720
    ): ResolvedArtworkResult = withContext(Dispatchers.IO) {
        val cacheKey = "${track.id}_${track.albumKey}_$maxDimensionPx"
        memoryCache.get(cacheKey)?.let { cached ->
            if (!cached.bitmap.isRecycled) {
                return@withContext ResolvedArtworkResult(
                    bitmap = cached.bitmap,
                    sourceType = cached.sourceType,
                    localFileUri = cached.localFileUri,
                    attribution = cached.attribution
                )
            }
        }

        // 1. User-assigned song artwork
        val songEntity = libraryDao.getArtworkAssignment(songTargetKey(track.id))
        if (songEntity != null) {
            val file = File(songEntity.localFilePath)
            if (file.exists()) {
                decodeSampledFile(file, maxDimensionPx)?.let { bmp ->
                    val uriStr = Uri.fromFile(file).toString()
                    memoryCache.put(
                        cacheKey,
                        CachedArtworkEntry(bmp, ArtworkSourceType.USER_SONG, uriStr, songEntity.attributionNote)
                    )
                    return@withContext ResolvedArtworkResult(
                        bitmap = bmp,
                        sourceType = ArtworkSourceType.USER_SONG,
                        localFileUri = uriStr,
                        attribution = songEntity.attributionNote
                    )
                }
            }
        }

        // 2. User-assigned album artwork
        val albumEntity = libraryDao.getArtworkAssignment(albumTargetKey(track.albumKey))
        if (albumEntity != null) {
            val file = File(albumEntity.localFilePath)
            if (file.exists()) {
                decodeSampledFile(file, maxDimensionPx)?.let { bmp ->
                    val uriStr = Uri.fromFile(file).toString()
                    memoryCache.put(
                        cacheKey,
                        CachedArtworkEntry(bmp, ArtworkSourceType.USER_ALBUM, uriStr, albumEntity.attributionNote)
                    )
                    return@withContext ResolvedArtworkResult(
                        bitmap = bmp,
                        sourceType = ArtworkSourceType.USER_ALBUM,
                        localFileUri = uriStr,
                        attribution = albumEntity.attributionNote
                    )
                }
            }
        }

        // 3. Embedded audio file artwork (cached to disk to avoid repeated MediaMetadataRetriever calls)
        val embeddedCacheFile = File(cacheDir, "emb_${sanitizeFileKey(track.id)}.jpg")
        if (embeddedCacheFile.exists()) {
            decodeSampledFile(embeddedCacheFile, maxDimensionPx)?.let { bmp ->
                val uriStr = Uri.fromFile(embeddedCacheFile).toString()
                memoryCache.put(cacheKey, CachedArtworkEntry(bmp, ArtworkSourceType.EMBEDDED, uriStr, null))
                return@withContext ResolvedArtworkResult(
                    bitmap = bmp,
                    sourceType = ArtworkSourceType.EMBEDDED,
                    localFileUri = uriStr
                )
            }
        }

        val embeddedBytes = extractEmbeddedArtworkBytes(track.contentUri)
        if (embeddedBytes != null && embeddedBytes.isNotEmpty()) {
            runCatching {
                FileOutputStream(embeddedCacheFile).use { it.write(embeddedBytes) }
                pruneEmbeddedCacheIfNeeded()
            }
            decodeSampledBytes(embeddedBytes, maxDimensionPx)?.let { bmp ->
                val uriStr = Uri.fromFile(embeddedCacheFile).toString()
                memoryCache.put(cacheKey, CachedArtworkEntry(bmp, ArtworkSourceType.EMBEDDED, uriStr, null))
                return@withContext ResolvedArtworkResult(
                    bitmap = bmp,
                    sourceType = ArtworkSourceType.EMBEDDED,
                    localFileUri = uriStr
                )
            }
        }

        // 4. Device MediaStore Album Art (with API 29+ track thumbnail fallback)
        loadMediaStoreAlbumArt(track.albumId, track.contentUri, maxDimensionPx)?.let { bmp ->
            val albumArtUri = track.albumId?.let { albumId ->
                ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    albumId
                ).toString()
            } ?: track.contentUri
            memoryCache.put(cacheKey, CachedArtworkEntry(bmp, ArtworkSourceType.MEDIA_STORE, albumArtUri, null))
            return@withContext ResolvedArtworkResult(
                bitmap = bmp,
                sourceType = ArtworkSourceType.MEDIA_STORE,
                localFileUri = albumArtUri
            )
        }

        // 5. Local folder cover image (cover.jpg, folder.jpg, album.jpg, front.jpg)
        if (track.folderPath.isNotBlank()) {
            val folderDir = File(track.folderPath)
            val candidates = listOf("cover.jpg", "cover.png", "folder.jpg", "folder.png", "album.jpg", "front.jpg")
            for (name in candidates) {
                val imgFile = File(folderDir, name)
                if (imgFile.exists() && imgFile.canRead()) {
                    decodeSampledFile(imgFile, maxDimensionPx)?.let { bmp ->
                        val uriStr = Uri.fromFile(imgFile).toString()
                        memoryCache.put(cacheKey, CachedArtworkEntry(bmp, ArtworkSourceType.FOLDER_IMAGE, uriStr, null))
                        return@withContext ResolvedArtworkResult(
                            bitmap = bmp,
                            sourceType = ArtworkSourceType.FOLDER_IMAGE,
                            localFileUri = uriStr
                        )
                    }
                }
            }
        }

        // 6. Clean fallback
        ResolvedArtworkResult(bitmap = null, sourceType = ArtworkSourceType.FALLBACK)
    }

    suspend fun assignArtworkBytes(
        track: AudioTrack,
        rawBytes: ByteArray,
        scope: ArtworkAssignmentScope,
        sourceName: String,
        attributionNote: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = decodeSampledBytes(rawBytes, 1200)
                ?: throw IllegalArgumentException("Downloaded data is not a valid image.")
            val normalizedBytes = ByteArrayOutputStream().use { baos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 92, baos)
                baos.toByteArray()
            }
            if (!decoded.isRecycled) decoded.recycle()

            val targetKey = when (scope) {
                ArtworkAssignmentScope.SONG_ONLY -> songTargetKey(track.id)
                ArtworkAssignmentScope.ENTIRE_ALBUM -> albumTargetKey(track.albumKey)
            }
            val destFile = when (scope) {
                ArtworkAssignmentScope.SONG_ONLY -> File(songArtDir, "${sanitizeFileKey(track.id)}.jpg")
                ArtworkAssignmentScope.ENTIRE_ALBUM -> File(albumArtDir, "${sanitizeFileKey(track.albumKey)}.jpg")
            }

            FileOutputStream(destFile).use { it.write(normalizedBytes) }

            libraryDao.upsertArtworkAssignment(
                AlbumArtworkEntity(
                    targetKey = targetKey,
                    scope = scope.name,
                    localFilePath = destFile.absolutePath,
                    sourceName = sourceName,
                    attributionNote = attributionNote,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
            memoryCache.evictAll()
            _artworkRevision.update { it + 1L }
            destFile.absolutePath
        }
    }

    suspend fun removeAssignedArtwork(
        track: AudioTrack,
        scope: ArtworkAssignmentScope
    ) = withContext(Dispatchers.IO) {
        val targetKey = when (scope) {
            ArtworkAssignmentScope.SONG_ONLY -> songTargetKey(track.id)
            ArtworkAssignmentScope.ENTIRE_ALBUM -> albumTargetKey(track.albumKey)
        }
        libraryDao.getArtworkAssignment(targetKey)?.let { entity ->
            runCatching { File(entity.localFilePath).delete() }
        }
        libraryDao.deleteArtworkAssignment(targetKey)
        memoryCache.evictAll()
        _artworkRevision.update { it + 1L }
    }

    private fun extractEmbeddedArtworkBytes(contentUriStr: String?): ByteArray? {
        if (contentUriStr.isNullOrBlank()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, Uri.parse(contentUriStr))
            retriever.embeddedPicture
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun loadMediaStoreAlbumArt(
        albumId: Long?,
        contentUriStr: String?,
        maxDimensionPx: Int
    ): Bitmap? {
        if (albumId != null) {
            val albumUri = ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId
            )
            val fromAlbum = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appContext.contentResolver.loadThumbnail(
                        albumUri,
                        Size(maxDimensionPx, maxDimensionPx),
                        null
                    )
                } else {
                    appContext.contentResolver.openInputStream(albumUri)?.use { stream ->
                        val bytes = stream.readBytes()
                        decodeSampledBytes(bytes, maxDimensionPx)
                    }
                }
            }.getOrNull()
            if (fromAlbum != null) return fromAlbum
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !contentUriStr.isNullOrBlank()) {
            return runCatching {
                appContext.contentResolver.loadThumbnail(
                    Uri.parse(contentUriStr),
                    Size(maxDimensionPx, maxDimensionPx),
                    null
                )
            }.getOrNull()
        }
        return null
    }

    private fun pruneEmbeddedCacheIfNeeded(maxBytes: Long = 64L * 1024L * 1024L) {
        val files = cacheDir.listFiles()?.toList().orEmpty()
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        val sortedByOldest = files.sortedBy { it.lastModified() }
        for (file in sortedByOldest) {
            if (total <= maxBytes) break
            val len = file.length()
            if (file.delete()) {
                total -= len
            }
        }
    }

    private fun decodeSampledFile(file: File, maxDimensionPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx, maxDimensionPx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun decodeSampledBytes(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx, maxDimensionPx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
