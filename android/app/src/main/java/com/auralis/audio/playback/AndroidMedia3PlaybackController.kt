package com.auralis.audio.playback

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.net.Uri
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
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

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var positionJob: Job? = null
    private var controller: MediaController? = null
    private var replayGainEnabled: Boolean = false

    private val _playbackState = MutableStateFlow(
        PlaybackState(
            isMediaEngineConnected = true,
            isBackgroundServiceActive = false,
            engineStatusNote = "Media3 ExoPlayer & MediaSessionService · Background & Lock-Screen Ready"
        )
    )
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    override val isEngineConnected: Boolean = true

    private suspend fun getOrConnectController(): MediaController =
        withContext(Dispatchers.Main.immediate) {
            controller?.takeIf { it.isConnected }?.let { return@withContext it }

            val sessionToken = SessionToken(
                appContext,
                ComponentName(appContext, AuralisPlaybackService::class.java)
            )
            val future = MediaController.Builder(appContext, sessionToken).buildAsync()
            val connected = suspendCancellableCoroutine<MediaController> { cont ->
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

            attachListener(connected)
            controller = connected
            val currentParams = _playbackState.value
            connected.setPlaybackParameters(
                PlaybackParameters(currentParams.playbackSpeed, currentParams.playbackPitch)
            )
            _playbackState.update {
                it.copy(
                    isBackgroundServiceActive = true,
                    isPlaying = connected.isPlaying,
                    shuffleEnabled = connected.shuffleModeEnabled,
                    repeatMode = mapExoRepeatMode(connected.repeatMode)
                )
            }
            if (connected.isPlaying) {
                startPositionUpdates()
            }
            connected
        }

    private fun mapExoRepeatMode(mode: Int): RepeatMode = when (mode) {
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        else -> RepeatMode.OFF
    }

    private fun attachListener(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playbackState.update { it.copy(isPlaying = isPlaying) }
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
                syncCurrentTrackFromPlayer(player)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _playbackState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _playbackState.update { it.copy(repeatMode = mapExoRepeatMode(repeatMode)) }
            }

            override fun onPlayerError(error: PlaybackException) {
                _playbackState.update {
                    it.copy(
                        isPlaying = false,
                        engineStatusNote = "Playback error: ${error.errorCodeName}"
                    )
                }
            }
        })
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
                if (!player.isPlaying) break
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

    private fun toMediaItem(track: AudioTrack): MediaItem {
        val artworkUri: Uri? = artworkManager?.resolveFastNotificationArtworkUri(track) ?: when {
            !track.customArtworkPath.isNullOrBlank() -> Uri.fromFile(File(track.customArtworkPath))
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
            .setUri(Uri.parse(track.contentUri))
            .setMediaMetadata(metadata)
            .build()
    }

    override suspend fun loadTrack(track: AudioTrack) {
        loadQueue(listOf(track), startIndex = 0, autoPlay = true)
    }

    override suspend fun loadQueue(tracks: List<AudioTrack>, startIndex: Int, autoPlay: Boolean) {
        val valid = tracks.filter { !it.contentUri.isNullOrBlank() }
        if (valid.isEmpty()) return
        val clampedIndex = startIndex.coerceIn(0, valid.lastIndex)

        withContext(Dispatchers.Main.immediate) {
            val player = getOrConnectController()
            val mediaItems = valid.map(::toMediaItem)
            _playbackState.update {
                it.copy(
                    queue = valid,
                    currentTrack = valid[clampedIndex],
                    currentIndex = clampedIndex,
                    positionMs = 0L
                )
            }
            applyReplayGainForTrack(valid[clampedIndex])
            val currentParams = _playbackState.value
            player.setPlaybackParameters(
                PlaybackParameters(currentParams.playbackSpeed, currentParams.playbackPitch)
            )
            player.setMediaItems(mediaItems, clampedIndex, 0L)
            player.prepare()
            player.playWhenReady = autoPlay
        }
    }

    override suspend fun addToQueue(track: AudioTrack) {
        if (track.contentUri.isNullOrBlank()) return
        withContext(Dispatchers.Main.immediate) {
            val player = getOrConnectController()
            if (_playbackState.value.queue.isEmpty()) {
                loadQueue(listOf(track), startIndex = 0, autoPlay = false)
                return@withContext
            }
            player.addMediaItem(toMediaItem(track))
            _playbackState.update { it.copy(queue = it.queue + track) }
        }
    }

    override suspend fun removeFromQueue(index: Int) {
        withContext(Dispatchers.Main.immediate) {
            val player = controller ?: return@withContext
            val queue = _playbackState.value.queue
            if (index !in queue.indices) return@withContext
            player.removeMediaItem(index)
            val updated = queue.toMutableList().apply { removeAt(index) }
            val newIdx = player.currentMediaItemIndex.takeIf { it in updated.indices } ?: -1
            _playbackState.update {
                it.copy(
                    queue = updated,
                    currentIndex = newIdx,
                    currentTrack = updated.getOrNull(newIdx)
                )
            }
        }
    }

    override suspend fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        withContext(Dispatchers.Main.immediate) {
            val player = controller ?: return@withContext
            val queue = _playbackState.value.queue
            if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) {
                return@withContext
            }
            player.moveMediaItem(fromIndex, toIndex)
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
        }
    }

    override suspend fun clearQueue() {
        withContext(Dispatchers.Main.immediate) {
            controller?.clearMediaItems()
            _playbackState.update {
                it.copy(
                    queue = emptyList(),
                    currentTrack = null,
                    currentIndex = -1,
                    isPlaying = false,
                    positionMs = 0L
                )
            }
        }
    }

    override suspend fun playTrackAt(index: Int) {
        withContext(Dispatchers.Main.immediate) {
            val player = getOrConnectController()
            val queue = _playbackState.value.queue
            if (index !in queue.indices) return@withContext
            player.seekToDefaultPosition(index)
            player.playWhenReady = true
            applyReplayGainForTrack(queue[index])
            _playbackState.update {
                it.copy(currentTrack = queue[index], currentIndex = index, positionMs = 0L)
            }
        }
    }

    override suspend fun play() {
        withContext(Dispatchers.Main.immediate) {
            val player = getOrConnectController()
            if (player.mediaItemCount > 0) {
                player.play()
            }
        }
    }

    override suspend fun pause() {
        withContext(Dispatchers.Main.immediate) {
            controller?.pause()
        }
    }

    override suspend fun seekTo(positionMs: Long) {
        withContext(Dispatchers.Main.immediate) {
            val player = controller ?: return@withContext
            val clamped = positionMs.coerceAtLeast(0L)
            player.seekTo(clamped)
            _playbackState.update { it.copy(positionMs = clamped) }
        }
    }

    override suspend fun skipToNext() {
        withContext(Dispatchers.Main.immediate) {
            val player = controller ?: return@withContext
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.playWhenReady = true
            }
        }
    }

    override suspend fun skipToPrevious() {
        withContext(Dispatchers.Main.immediate) {
            val player = controller ?: return@withContext
            if (player.currentPosition > 3_000L || !player.hasPreviousMediaItem()) {
                player.seekTo(0L)
            } else {
                player.seekToPreviousMediaItem()
                player.playWhenReady = true
            }
        }
    }

    override suspend fun setRepeatMode(mode: RepeatMode) {
        withContext(Dispatchers.Main.immediate) {
            val exoMode = when (mode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            }
            getOrConnectController().repeatMode = exoMode
            _playbackState.update { it.copy(repeatMode = mode) }
        }
    }

    override suspend fun setShuffleEnabled(enabled: Boolean) {
        withContext(Dispatchers.Main.immediate) {
            getOrConnectController().shuffleModeEnabled = enabled
            _playbackState.update { it.copy(shuffleEnabled = enabled) }
        }
    }

    override suspend fun setPlaybackParameters(speed: Float, pitch: Float) {
        val clampedSpeed = speed.coerceIn(0.5f, 2.0f)
        val clampedPitch = pitch.coerceIn(0.5f, 2.0f)
        withContext(Dispatchers.Main.immediate) {
            controller?.takeIf { it.isConnected }?.setPlaybackParameters(
                PlaybackParameters(clampedSpeed, clampedPitch)
            )
            _playbackState.update {
                it.copy(
                    playbackSpeed = clampedSpeed,
                    playbackPitch = clampedPitch
                )
            }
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
            controller?.release()
            controller = null
        }
        dspEngine.detach()
    }
}
