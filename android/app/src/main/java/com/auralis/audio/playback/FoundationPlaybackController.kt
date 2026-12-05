package com.auralis.audio.playback

import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.RepeatMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Lightweight fallback [PlaybackController] for unit tests that do not construct ExoPlayer.
 */
class FoundationPlaybackController : PlaybackController {
    override val isEngineConnected: Boolean = false

    private val _playbackState = MutableStateFlow(
        PlaybackState(
            currentTrack = null,
            queue = emptyList(),
            isPlaying = false,
            positionMs = 0L,
            repeatMode = RepeatMode.OFF,
            shuffleEnabled = false,
            isMediaEngineConnected = false,
            engineStatusNote = "Test playback controller"
        )
    )
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    override suspend fun loadTrack(track: AudioTrack) {
        loadQueue(listOf(track), startIndex = 0, autoPlay = true)
    }

    override suspend fun loadQueue(tracks: List<AudioTrack>, startIndex: Int, autoPlay: Boolean) {
        val valid = tracks.filter { !it.contentUri.isNullOrBlank() }
        if (valid.isEmpty()) {
            _playbackState.update { state ->
                state.copy(
                    isPlaying = false,
                    errorMessage = "No valid audio URI found to play.",
                    engineStatusNote = "Playback error: Empty or invalid track URI"
                )
            }
            return
        }
        val clampedIndex = startIndex.coerceIn(0, valid.lastIndex)
        val target = valid[clampedIndex]
        _playbackState.update { state ->
            state.copy(
                queue = valid,
                currentTrack = target,
                currentIndex = clampedIndex,
                positionMs = 0L,
                isPlaying = autoPlay,
                errorMessage = null,
                engineStatusNote = "Test playback controller"
            )
        }
    }

    override suspend fun restoreQueueState(
        tracks: List<AudioTrack>,
        startIndex: Int,
        positionMs: Long,
        repeatMode: RepeatMode,
        shuffleEnabled: Boolean
    ) {
        if (tracks.isEmpty() || _playbackState.value.queue.isNotEmpty()) return
        val valid = tracks.filter { !it.contentUri.isNullOrBlank() }
        if (valid.isEmpty()) return
        val clampedIndex = startIndex.coerceIn(0, valid.lastIndex)
        _playbackState.update { state ->
            state.copy(
                queue = valid,
                currentTrack = valid[clampedIndex],
                currentIndex = clampedIndex,
                positionMs = positionMs.coerceAtLeast(0L),
                repeatMode = repeatMode,
                shuffleEnabled = shuffleEnabled,
                isPlaying = false,
                errorMessage = null
            )
        }
    }

    override suspend fun addToQueue(track: AudioTrack) {
        if (track.contentUri.isNullOrBlank()) return
        _playbackState.update { it.copy(queue = it.queue + track) }
    }

    override suspend fun removeFromQueue(index: Int) {
        _playbackState.update { state ->
            if (index !in state.queue.indices) return@update state
            val updated = state.queue.toMutableList().apply { removeAt(index) }
            val nextIdx = if (updated.isEmpty()) -1 else state.currentIndex.coerceIn(0, updated.lastIndex)
            state.copy(
                queue = updated,
                currentIndex = nextIdx,
                currentTrack = updated.getOrNull(nextIdx),
                isPlaying = if (updated.isEmpty()) false else state.isPlaying
            )
        }
    }

    override suspend fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _playbackState.update { state ->
            if (fromIndex !in state.queue.indices || toIndex !in state.queue.indices) return@update state
            val updated = state.queue.toMutableList()
            val item = updated.removeAt(fromIndex)
            updated.add(toIndex, item)
            state.copy(queue = updated)
        }
    }

    override suspend fun clearQueue() {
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

    override suspend fun playTrackAt(index: Int) {
        _playbackState.update { state ->
            val track = state.queue.getOrNull(index) ?: return@update state
            state.copy(
                currentTrack = track,
                currentIndex = index,
                positionMs = 0L,
                isPlaying = true,
                errorMessage = null
            )
        }
    }

    override suspend fun play() {
        _playbackState.update { state ->
            val target = state.currentTrack ?: state.queue.getOrNull(state.currentIndex.coerceAtLeast(0))
            if (target == null || target.contentUri.isNullOrBlank()) {
                state.copy(
                    isPlaying = false,
                    errorMessage = "No track loaded to play."
                )
            } else {
                state.copy(
                    currentTrack = target,
                    isPlaying = true,
                    errorMessage = null
                )
            }
        }
    }

    override suspend fun pause() {
        _playbackState.update { it.copy(isPlaying = false) }
    }

    override suspend fun stop() {
        _playbackState.update { it.copy(isPlaying = false, positionMs = 0L, errorMessage = null) }
    }

    override suspend fun seekTo(positionMs: Long) {
        _playbackState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    override suspend fun skipToNext() = Unit
    override suspend fun skipToPrevious() = Unit

    override suspend fun setRepeatMode(mode: RepeatMode) {
        _playbackState.update { it.copy(repeatMode = mode) }
    }

    override suspend fun setShuffleEnabled(enabled: Boolean) {
        _playbackState.update { it.copy(shuffleEnabled = enabled) }
    }

    override suspend fun setPlaybackParameters(speed: Float, pitch: Float) {
        val clampedSpeed = speed.coerceIn(0.5f, 2.0f)
        val clampedPitch = pitch.coerceIn(0.5f, 2.0f)
        _playbackState.update {
            it.copy(
                playbackSpeed = clampedSpeed,
                playbackPitch = clampedPitch
            )
        }
    }

    override suspend fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _playbackState.update { state ->
            val keepMuted = clamped <= 0.001f && state.isMuted
            state.copy(volume = clamped, isMuted = keepMuted)
        }
    }

    override suspend fun setMuted(muted: Boolean) {
        _playbackState.update { it.copy(isMuted = muted) }
    }

    override suspend fun setGaplessPlayback(enabled: Boolean) = Unit
    override suspend fun setReplayGainEnabled(enabled: Boolean) = Unit

    override suspend fun release() = Unit
}
