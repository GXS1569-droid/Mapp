package com.auralis.audio.playback

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.TransactionTooLargeException
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.dsp.DspEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Production Media3 playback controller backed by [AuralisPlaybackService] ([MediaSessionService])
 * via [MediaController]. Survives navigation, screen rotation, and backgrounding while providing
 * lock-screen & notification controls and routing PCM through [DspEngine.getAudioProcessors].
 */
@OptIn(UnstableApi::class)
class AndroidMedia3PlaybackController(
    context: Context,
    private val dspEngine: DspEngine,
    private val artworkManager: AlbumArtworkManager? = null
) : PlaybackController {

    companion object {
        private const val TAG = "AuralisMedia3Controller"
        private const val CONNECT_TIMEOUT_MS = 10_000L
        private const val MAX_BINDER_QUEUE_WINDOW = 200
        private const val READY_STATUS_NOTE =
            "Media3 ExoPlayer & MediaSessionService · Background & Lock-Screen Ready"
        private val ALLOWED_SCHEMES = setOf("content", "file", "android.resource", "http", "https")
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val connectionMutex = Mutex()
    private var positionJob: Job? = null
    private var controller: MediaController? = null
    private var attachedListener: Player.Listener? = null
    private var replayGainEnabled: Boolean = false
    private var pendingRestorePositionMs: Long = 0L
    private var pendingRestoreRepeatMode: RepeatMode? = null
    private var pendingRestoreShuffleEnabled: Boolean? = null

    private val _playbackState = MutableStateFlow(
        PlaybackState(
            isMediaEngineConnected = true,
            isBackgroundServiceActive = false,
            engineStatusNote = READY_STATUS_NOTE
        )
    )
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    override val isEngineConnected: Boolean = true

    private suspend fun getOrConnectController(): MediaController =
        withContext(Dispatchers.Main.immediate) {
            connectionMutex.withLock {
                controller?.takeIf { it.isConnected }?.let { return@withLock it }

                // Clean up any stale disconnected instance before reconnecting
                controller?.let { stale ->
                    attachedListener?.let { listener -> runCatching { stale.removeListener(listener) } }
                    runCatching { stale.release() }
                }
                controller = null
                attachedListener = null

                val sessionToken = SessionToken(
                    appContext,
                    ComponentName(appContext, AuralisPlaybackService::class.java)
                )
                val future = MediaController.Builder(appContext, sessionToken).buildAsync()
                val connected = try {
                    withTimeout(CONNECT_TIMEOUT_MS) {
                        suspendCancellableCoroutine<MediaController> { cont ->
                            future.addListener(
                                {
                                    try {
                                        cont.resume(future.get())
                                    } catch (t: Throwable) {
                                        cont.resumeWithException(t)
                                    }
                                },
                                ContextCompat.getMainExecutor(appContext)
                            )
                            cont.invokeOnCancellation { future.cancel(true) }
                        }
                    }
                } catch (timeout: TimeoutCancellationException) {
                    future.cancel(true)
                    throw IllegalStateException("Timed out connecting to playback service", timeout)
                } catch (t: Throwable) {
                    future.cancel(true)
                    throw t
                }

                attachListener(connected)
                controller = connected
                val currentParams = _playbackState.value
                runCatching {
                    connected.setPlaybackParameters(
                        PlaybackParameters(currentParams.playbackSpeed, currentParams.playbackPitch)
                    )
                    connected.volume = if (currentParams.isMuted) 0f else currentParams.volume.coerceIn(0f, 1f)
                }.onFailure { err ->
                    Log.w(TAG, "Failed to restore playback parameters or volume on controller connect", err)
                }
                val pendingRepeat = pendingRestoreRepeatMode
                val pendingShuffle = pendingRestoreShuffleEnabled
                if (connected.mediaItemCount == 0 && (pendingRepeat != null || pendingShuffle != null)) {
                    pendingRepeat?.let { mode ->
                        runCatching {
                            connected.repeatMode = when (mode) {
                                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                            }
                        }
                    }
                    pendingShuffle?.let { enabled ->
                        runCatching { connected.shuffleModeEnabled = enabled }
                    }
                }
                _playbackState.update {
                    it.copy(
                        isBackgroundServiceActive = true,
                        isPlaying = connected.isPlaying,
                        shuffleEnabled = if (connected.mediaItemCount == 0 && pendingShuffle != null) {
                            pendingShuffle
                        } else {
                            connected.shuffleModeEnabled
                        },
                        repeatMode = if (connected.mediaItemCount == 0 && pendingRepeat != null) {
                            pendingRepeat
                        } else {
                            mapExoRepeatMode(connected.repeatMode)
                        },
                        errorMessage = null,
                        engineStatusNote = READY_STATUS_NOTE
                    )
                }
                if (connected.isPlaying) {
                    startPositionUpdates()
                }
                connected
            }
        }

    private suspend fun connectControllerOrNull(actionName: String): MediaController? {
        return try {
            getOrConnectController()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to connect MediaController for $actionName", t)
            reportPlaybackError(
                message = "Could not start playback service: ${t.message ?: t.javaClass.simpleName}",
                statusNote = "Playback service unavailable",
                serviceActive = false
            )
            null
        }
    }

    private fun reportPlaybackError(
        message: String,
        statusNote: String = message,
        serviceActive: Boolean = _playbackState.value.isBackgroundServiceActive
    ) {
        stopPositionUpdates()
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isBackgroundServiceActive = serviceActive,
                engineStatusNote = statusNote,
                errorMessage = message
            )
        }
    }

    private fun mapExoRepeatMode(mode: Int): RepeatMode = when (mode) {
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        else -> RepeatMode.OFF
    }

    private fun attachListener(player: Player) {
        attachedListener?.let { prev -> runCatching { player.removeListener(prev) } }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playbackState.update { state ->
                    state.copy(
                        isPlaying = isPlaying,
                        errorMessage = if (isPlaying) null else state.errorMessage,
                        engineStatusNote = if (isPlaying) READY_STATUS_NOTE else state.engineStatusNote
                    )
                }
                if (isPlaying) {
                    startPositionUpdates()
                } else {
                    stopPositionUpdates()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncCurrentTrackFromPlayer(player)
            }

            override fun onPlaybackStateChanged(playbackStateCode: Int) {
                if (playbackStateCode == Player.STATE_ENDED) {
                    stopPositionUpdates()
                }
                syncCurrentTrackFromPlayer(player)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _playbackState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _playbackState.update { it.copy(repeatMode = mapExoRepeatMode(repeatMode)) }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(
                    TAG,
                    "ExoPlayer error [${error.errorCodeName} (${error.errorCode})]: ${error.message}",
                    error
                )
                val detail = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                        "Audio file could not be found."
                    PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                        "Storage permission was denied for this audio file."
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                        "This audio format or codec is not supported on this device."
                    else ->
                        error.cause?.message ?: error.message ?: error.errorCodeName
                }
                reportPlaybackError(
                    message = "Playback failed: $detail",
                    statusNote = "Playback error: ${error.errorCodeName}"
                )
            }
        }
        attachedListener = listener
        player.addListener(listener)
    }

    private fun syncCurrentTrackFromPlayer(player: Player) {
        val index = player.currentMediaItemIndex
        val duration = player.duration.takeIf { it > 0L }
        var activeTrack: AudioTrack? = null
        _playbackState.update { state ->
            val trackFromQueue = state.queue.getOrNull(index)
            val resolvedTrack = if (trackFromQueue != null && duration != null && trackFromQueue.durationMs <= 0L) {
                trackFromQueue.copy(durationMs = duration)
            } else {
                trackFromQueue ?: state.currentTrack
            }
            activeTrack = resolvedTrack
            state.copy(
                currentTrack = resolvedTrack,
                currentIndex = if (index in state.queue.indices) index else state.currentIndex,
                positionMs = player.currentPosition.coerceAtLeast(0L)
            )
        }
        applyReplayGainForTrack(activeTrack)
    }

    private fun applyReplayGainForTrack(track: AudioTrack?) {
        val rgDb = if (replayGainEnabled) {
            track?.replayGainTrackDb ?: -2.0f
        } else {
            0f
        }
        dspEngine.applyReplayGainDb(rgDb)
    }

    private fun startPositionUpdates() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive) {
                val player = controller ?: break
                if (!player.isConnected || !player.isPlaying) break
                _playbackState.update { state ->
                    val dur = player.duration.takeIf { it > 0L }
                    val updatedTrack = if (dur != null && state.currentTrack != null && state.currentTrack.durationMs != dur) {
                        state.currentTrack.copy(durationMs = dur)
                    } else {
                        state.currentTrack
                    }
                    state.copy(
                        currentTrack = updatedTrack,
                        positionMs = player.currentPosition.coerceAtLeast(0L)
                    )
                }
                delay(200L)
            }
        }
    }

    private fun stopPositionUpdates() {
        positionJob?.cancel()
        positionJob = null
    }

    private fun parsePlayableUri(track: AudioTrack): Uri? {
        val raw = track.contentUri?.trim().takeIf { !it.isNullOrEmpty() } ?: return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme !in ALLOWED_SCHEMES) return null
        if (scheme == "file" && uri.path.isNullOrBlank()) return null
        return uri
    }

    private fun toMediaItem(track: AudioTrack, uri: Uri): MediaItem {
        val artworkUri: Uri? = artworkManager?.resolveFastNotificationArtworkUri(track) ?: when {
            !track.customArtworkPath.isNullOrBlank() -> {
                val artFile = File(track.customArtworkPath)
                if (artFile.exists()) Uri.fromFile(artFile) else null
            }
            track.albumId != null -> ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                track.albumId
            )
            else -> null
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .apply {
                if (artworkUri != null) setArtworkUri(artworkUri)
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun sliceWindowAround(
        tracks: List<AudioTrack>,
        items: List<MediaItem>,
        targetIndex: Int,
        maxSize: Int = MAX_BINDER_QUEUE_WINDOW
    ): Triple<List<AudioTrack>, List<MediaItem>, Int> {
        if (tracks.size <= maxSize) return Triple(tracks, items, targetIndex)
        val half = maxSize / 2
        val start = (targetIndex - half).coerceIn(0, (tracks.size - maxSize).coerceAtLeast(0))
        val endExclusive = (start + maxSize).coerceAtMost(tracks.size)
        return Triple(
            tracks.subList(start, endExclusive),
            items.subList(start, endExclusive),
            (targetIndex - start).coerceIn(0, endExclusive - start - 1)
        )
    }

    override suspend fun loadTrack(track: AudioTrack) {
        loadQueue(listOf(track), startIndex = 0, autoPlay = true)
    }

    override suspend fun loadQueue(tracks: List<AudioTrack>, startIndex: Int, autoPlay: Boolean) {
        pendingRestorePositionMs = 0L
        pendingRestoreRepeatMode = null
        pendingRestoreShuffleEnabled = null
        loadQueueInternal(
            tracks = tracks,
            startIndex = startIndex,
            initialPositionMs = 0L,
            autoPlay = autoPlay
        )
    }

    override suspend fun restoreQueueState(
        tracks: List<AudioTrack>,
        startIndex: Int,
        positionMs: Long,
        repeatMode: RepeatMode,
        shuffleEnabled: Boolean
    ) {
        withContext(Dispatchers.Main.immediate) {
            if (_playbackState.value.queue.isNotEmpty() || controller?.isConnected == true) return@withContext
            val validTracks = tracks.filter { parsePlayableUri(it) != null }
            if (validTracks.isEmpty()) {
                pendingRestoreRepeatMode = repeatMode
                pendingRestoreShuffleEnabled = shuffleEnabled
                _playbackState.update {
                    it.copy(repeatMode = repeatMode, shuffleEnabled = shuffleEnabled)
                }
                return@withContext
            }
            val clampedIndex = startIndex.coerceIn(0, validTracks.lastIndex)
            val targetTrack = validTracks[clampedIndex]
            val clampedPos = positionMs.coerceAtLeast(0L)
            pendingRestorePositionMs = clampedPos
            pendingRestoreRepeatMode = repeatMode
            pendingRestoreShuffleEnabled = shuffleEnabled
            applyReplayGainForTrack(targetTrack)
            _playbackState.update {
                it.copy(
                    queue = validTracks,
                    currentTrack = targetTrack,
                    currentIndex = clampedIndex,
                    positionMs = clampedPos,
                    repeatMode = repeatMode,
                    shuffleEnabled = shuffleEnabled,
                    isPlaying = false,
                    errorMessage = null
                )
            }
        }
    }

    private suspend fun loadQueueInternal(
        tracks: List<AudioTrack>,
        startIndex: Int,
        initialPositionMs: Long,
        autoPlay: Boolean
    ) {
        val prepared = withContext(Dispatchers.IO) {
            val paired = tracks.mapNotNull { track ->
                val uri = parsePlayableUri(track)
                if (uri == null) {
                    Log.w(TAG, "Skipping track '${track.title}' with invalid URI: ${track.contentUri}")
                    null
                } else {
                    track to uri
                }
            }
            if (paired.isEmpty()) return@withContext null

            val clampedIndex = startIndex.coerceIn(0, paired.lastIndex)
            val (targetTrack, targetUri) = paired[clampedIndex]
            if (!AudioTrackResolver.isUriReadable(appContext, targetUri)) {
                Log.w(TAG, "Target track URI is unreadable or permission revoked: $targetUri")
                return@withContext Result.failure<Triple<List<AudioTrack>, List<MediaItem>, Int>>(
                    IllegalStateException("Track unavailable or permission revoked: ${targetTrack.title}")
                )
            }

            val validTracks = paired.map { it.first }
            val mediaItems = paired.map { (track, uri) -> toMediaItem(track, uri) }
            Result.success(Triple(validTracks, mediaItems, clampedIndex))
        }

        if (prepared == null) {
            reportPlaybackError("No tracks with valid audio URIs were found to play.")
            return
        }

        val (validTracks, mediaItems, clampedIndex) = prepared.getOrElse { err ->
            reportPlaybackError(err.message ?: "Unable to read selected audio file.")
            return
        }

        val safeInitialPositionMs = initialPositionMs.coerceAtLeast(0L)

        withContext(Dispatchers.Main.immediate) {
            val player = connectControllerOrNull("loadQueue") ?: return@withContext
            val (effectiveTracks, effectiveItems, effectiveIndex) = if (mediaItems.size > MAX_BINDER_QUEUE_WINDOW) {
                sliceWindowAround(validTracks, mediaItems, clampedIndex, MAX_BINDER_QUEUE_WINDOW)
            } else {
                Triple(validTracks, mediaItems, clampedIndex)
            }

            try {
                applyReplayGainForTrack(effectiveTracks[effectiveIndex])
                val currentParams = _playbackState.value
                player.setPlaybackParameters(
                    PlaybackParameters(currentParams.playbackSpeed, currentParams.playbackPitch)
                )
                try {
                    player.setMediaItems(effectiveItems, effectiveIndex, safeInitialPositionMs)
                } catch (binderErr: RuntimeException) {
                    if (binderErr is TransactionTooLargeException || binderErr.cause is TransactionTooLargeException) {
                        Log.w(TAG, "Queue too large for single Binder transaction; retrying with smaller window", binderErr)
                        val (smallerTracks, smallerItems, smallerIdx) = sliceWindowAround(
                            effectiveTracks,
                            effectiveItems,
                            effectiveIndex,
                            maxSize = 50
                        )
                        player.setMediaItems(smallerItems, smallerIdx, safeInitialPositionMs)
                        _playbackState.update {
                            it.copy(
                                queue = smallerTracks,
                                currentTrack = smallerTracks[smallerIdx],
                                currentIndex = smallerIdx,
                                positionMs = safeInitialPositionMs,
                                errorMessage = null,
                                engineStatusNote = READY_STATUS_NOTE
                            )
                        }
                        player.prepare()
                        if (autoPlay) player.play() else player.playWhenReady = false
                        return@withContext
                    }
                    throw binderErr
                }
                _playbackState.update {
                    it.copy(
                        queue = effectiveTracks,
                        currentTrack = effectiveTracks[effectiveIndex],
                        currentIndex = effectiveIndex,
                        positionMs = safeInitialPositionMs,
                        errorMessage = null,
                        engineStatusNote = READY_STATUS_NOTE
                    )
                }
                player.prepare()
                if (autoPlay) {
                    player.play()
                } else {
                    player.playWhenReady = false
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to prepare/start playback queue", t)
                reportPlaybackError("Failed to start playback: ${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    override suspend fun addToQueue(track: AudioTrack) {
        val prepared = withContext(Dispatchers.IO) {
            val uri = parsePlayableUri(track) ?: return@withContext null
            if (!AudioTrackResolver.isUriReadable(appContext, uri)) return@withContext null
            toMediaItem(track, uri)
        }
        if (prepared == null) {
            Log.w(TAG, "Ignoring addToQueue for invalid/unreadable URI: ${track.contentUri}")
            reportPlaybackError("Cannot queue unavailable audio file: ${track.title}")
            return
        }
        withContext(Dispatchers.Main.immediate) {
            val player = connectControllerOrNull("addToQueue") ?: return@withContext
            try {
                if (_playbackState.value.queue.isEmpty() || player.mediaItemCount == 0) {
                    loadQueue(listOf(track), startIndex = 0, autoPlay = false)
                    return@withContext
                }
                player.addMediaItem(prepared)
                _playbackState.update { it.copy(queue = it.queue + track, errorMessage = null) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to add track to queue", t)
                reportPlaybackError("Unable to add track to queue: ${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    override suspend fun removeFromQueue(index: Int) {
        withContext(Dispatchers.Main.immediate) {
            val player = controller?.takeIf { it.isConnected } ?: return@withContext
            val queue = _playbackState.value.queue
            if (index !in queue.indices) return@withContext
            try {
                if (index < player.mediaItemCount) {
                    player.removeMediaItem(index)
                }
                val updated = queue.toMutableList().apply { removeAt(index) }
                val newIdx = player.currentMediaItemIndex.takeIf { it in updated.indices }
                    ?: if (updated.isEmpty()) -1 else index.coerceIn(0, updated.lastIndex)
                _playbackState.update {
                    it.copy(
                        queue = updated,
                        currentIndex = newIdx,
                        currentTrack = updated.getOrNull(newIdx),
                        isPlaying = if (updated.isEmpty()) false else it.isPlaying
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to remove item from queue at $index", t)
            }
        }
    }

    override suspend fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        withContext(Dispatchers.Main.immediate) {
            val player = controller?.takeIf { it.isConnected } ?: return@withContext
            val queue = _playbackState.value.queue
            if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) {
                return@withContext
            }
            try {
                if (fromIndex < player.mediaItemCount && toIndex < player.mediaItemCount) {
                    player.moveMediaItem(fromIndex, toIndex)
                }
                val updated = queue.toMutableList()
                val moved = updated.removeAt(fromIndex)
                updated.add(toIndex, moved)
                val newIdx = player.currentMediaItemIndex.takeIf { it in updated.indices } ?: -1
                _playbackState.update {
                    it.copy(
                        queue = updated,
                        currentIndex = newIdx,
                        currentTrack = updated.getOrNull(newIdx) ?: it.currentTrack
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to move queue item $fromIndex -> $toIndex", t)
            }
        }
    }

    override suspend fun clearQueue() {
        withContext(Dispatchers.Main.immediate) {
            pendingRestorePositionMs = 0L
            runCatching { controller?.takeIf { it.isConnected }?.clearMediaItems() }
                .onFailure { Log.w(TAG, "Error clearing MediaItems", it) }
            stopPositionUpdates()
            _playbackState.update {
                it.copy(
                    queue = emptyList(),
                    currentTrack = null,
                    currentIndex = -1,
                    isPlaying = false,
                    positionMs = 0L,
                    errorMessage = null
                )
            }
        }
    }

    override suspend fun playTrackAt(index: Int) {
        withContext(Dispatchers.Main.immediate) {
            val queue = _playbackState.value.queue
            if (index !in queue.indices) return@withContext
            pendingRestorePositionMs = 0L
            val player = connectControllerOrNull("playTrackAt") ?: return@withContext
            try {
                if (player.mediaItemCount == 0 || index >= player.mediaItemCount) {
                    loadQueueInternal(queue, startIndex = index, initialPositionMs = 0L, autoPlay = true)
                    return@withContext
                }
                if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
                player.seekToDefaultPosition(index)
                player.play()
                applyReplayGainForTrack(queue[index])
                _playbackState.update {
                    it.copy(
                        currentTrack = queue[index],
                        currentIndex = index,
                        positionMs = 0L,
                        errorMessage = null,
                        engineStatusNote = READY_STATUS_NOTE
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to play track at index $index", t)
                reportPlaybackError("Failed to play selected track: ${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    override suspend fun play() {
        withContext(Dispatchers.Main.immediate) {
            val player = connectControllerOrNull("play") ?: return@withContext
            try {
                if (player.mediaItemCount == 0) {
                    val savedQueue = _playbackState.value.queue
                    if (savedQueue.isNotEmpty()) {
                        val resumeIdx = _playbackState.value.currentIndex.coerceIn(0, savedQueue.lastIndex)
                        val resumePos = pendingRestorePositionMs.coerceAtLeast(0L)
                        pendingRestorePositionMs = 0L
                        pendingRestoreRepeatMode = null
                        pendingRestoreShuffleEnabled = null
                        loadQueueInternal(
                            tracks = savedQueue,
                            startIndex = resumeIdx,
                            initialPositionMs = resumePos,
                            autoPlay = true
                        )
                    } else {
                        Log.w(TAG, "Play requested with empty queue")
                        reportPlaybackError("No track loaded to play. Select a song from the Library.")
                    }
                    return@withContext
                }

                when (player.playbackState) {
                    Player.STATE_IDLE -> player.prepare()
                    Player.STATE_ENDED -> player.seekToDefaultPosition()
                }
                _playbackState.update { it.copy(errorMessage = null, engineStatusNote = READY_STATUS_NOTE) }
                player.play()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start/resume playback", t)
                reportPlaybackError("Unable to start playback: ${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    override suspend fun pause() {
        withContext(Dispatchers.Main.immediate) {
            runCatching {
                controller?.takeIf { it.isConnected }?.pause()
            }.onFailure { err ->
                Log.w(TAG, "Error pausing playback", err)
            }
            stopPositionUpdates()
            _playbackState.update { it.copy(isPlaying = false) }
        }
    }

    override suspend fun stop() {
        withContext(Dispatchers.Main.immediate) {
            pendingRestorePositionMs = 0L
            runCatching {
                controller?.takeIf { it.isConnected }?.let { player ->
                    player.stop()
                    player.seekTo(0L)
                }
            }.onFailure { err ->
                Log.w(TAG, "Error stopping playback", err)
            }
            stopPositionUpdates()
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    positionMs = 0L,
                    errorMessage = null,
                    engineStatusNote = READY_STATUS_NOTE
                )
            }
        }
    }

    override suspend fun seekTo(positionMs: Long) {
        withContext(Dispatchers.Main.immediate) {
            val clamped = positionMs.coerceAtLeast(0L)
            val player = controller?.takeIf { it.isConnected }
            if (player == null) {
                if (_playbackState.value.queue.isNotEmpty()) {
                    pendingRestorePositionMs = clamped
                    _playbackState.update { it.copy(positionMs = clamped) }
                }
                return@withContext
            }
            pendingRestorePositionMs = 0L
            runCatching {
                player.seekTo(clamped)
                _playbackState.update { it.copy(positionMs = clamped) }
            }.onFailure { err ->
                Log.w(TAG, "Error seeking to $clamped ms", err)
            }
        }
    }

    override suspend fun skipToNext() {
        withContext(Dispatchers.Main.immediate) {
            val player = controller?.takeIf { it.isConnected } ?: return@withContext
            runCatching {
                if (player.hasNextMediaItem()) {
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                    }
                    player.seekToNextMediaItem()
                    player.play()
                }
            }.onFailure { err ->
                Log.e(TAG, "Error skipping to next track", err)
                reportPlaybackError("Unable to skip to next track: ${err.message ?: err.javaClass.simpleName}")
            }
        }
    }

    override suspend fun skipToPrevious() {
        withContext(Dispatchers.Main.immediate) {
            val player = controller?.takeIf { it.isConnected } ?: return@withContext
            runCatching {
                if (player.currentPosition > 3_000L || !player.hasPreviousMediaItem()) {
                    player.seekTo(0L)
                } else {
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                    }
                    player.seekToPreviousMediaItem()
                    player.play()
                }
            }.onFailure { err ->
                Log.e(TAG, "Error skipping to previous track", err)
                reportPlaybackError("Unable to skip to previous track: ${err.message ?: err.javaClass.simpleName}")
            }
        }
    }

    override suspend fun setRepeatMode(mode: RepeatMode) {
        withContext(Dispatchers.Main.immediate) {
            pendingRestoreRepeatMode = mode
            val exoMode = when (mode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            }
            val player = connectControllerOrNull("setRepeatMode")
            runCatching { player?.repeatMode = exoMode }
                .onFailure { Log.w(TAG, "Failed to update repeat mode", it) }
            if (player != null) {
                pendingRestoreRepeatMode = null
            }
            _playbackState.update { it.copy(repeatMode = mode) }
        }
    }

    override suspend fun setShuffleEnabled(enabled: Boolean) {
        withContext(Dispatchers.Main.immediate) {
            pendingRestoreShuffleEnabled = enabled
            val player = connectControllerOrNull("setShuffleEnabled")
            runCatching { player?.shuffleModeEnabled = enabled }
                .onFailure { Log.w(TAG, "Failed to update shuffle mode", it) }
            if (player != null) {
                pendingRestoreShuffleEnabled = null
            }
            _playbackState.update { it.copy(shuffleEnabled = enabled) }
        }
    }

    override suspend fun setPlaybackParameters(speed: Float, pitch: Float) {
        val clampedSpeed = speed.coerceIn(0.5f, 2.0f)
        val clampedPitch = pitch.coerceIn(0.5f, 2.0f)
        withContext(Dispatchers.Main.immediate) {
            runCatching {
                controller?.takeIf { it.isConnected }?.setPlaybackParameters(
                    PlaybackParameters(clampedSpeed, clampedPitch)
                )
            }.onFailure { Log.w(TAG, "Failed to set playback parameters", it) }
            _playbackState.update {
                it.copy(
                    playbackSpeed = clampedSpeed,
                    playbackPitch = clampedPitch
                )
            }
        }
    }

    override suspend fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        withContext(Dispatchers.Main.immediate) {
            val shouldMute = clamped <= 0.001f && _playbackState.value.isMuted
            val effectiveVolume = if (shouldMute) 0f else clamped
            runCatching {
                controller?.takeIf { it.isConnected }?.volume = effectiveVolume
            }.onFailure { Log.w(TAG, "Failed to update player volume", it) }
            _playbackState.update {
                it.copy(
                    volume = clamped,
                    isMuted = shouldMute
                )
            }
        }
    }

    override suspend fun setMuted(muted: Boolean) {
        withContext(Dispatchers.Main.immediate) {
            val target = if (muted) 0f else _playbackState.value.volume.coerceIn(0f, 1f)
            runCatching {
                controller?.takeIf { it.isConnected }?.volume = target
            }.onFailure { Log.w(TAG, "Failed to update player mute state", it) }
            _playbackState.update { it.copy(isMuted = muted) }
        }
    }

    override suspend fun setGaplessPlayback(enabled: Boolean) {
        // Handled reactively inside AuralisPlaybackService via SettingsRepository
    }

    override suspend fun setReplayGainEnabled(enabled: Boolean) {
        replayGainEnabled = enabled
        applyReplayGainForTrack(_playbackState.value.currentTrack)
    }

    override suspend fun release() {
        stopPositionUpdates()
        withContext(Dispatchers.Main.immediate) {
            controller?.let { active ->
                attachedListener?.let { listener -> runCatching { active.removeListener(listener) } }
                runCatching { active.release() }
            }
            attachedListener = null
            controller = null
        }
        runCatching { dspEngine.detach() }
    }
}
