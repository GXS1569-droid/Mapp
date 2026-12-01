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
        _playbackState.update { state ->
            state.copy(
                currentTrack = track,
                queue = listOf(track),
                positionMs = 0L,
                isPlaying = false
            )
        }
    }

    override suspend fun loadQueue(tracks: List<AudioTrack>, startIndex: Int, autoPlay: Boolean) {
        val target = tracks.getOrNull(startIndex) ?: tracks.firstOrNull()
        _playbackState.update { state ->
            state.copy(
                queue = tracks,
                currentTrack = target,
                positionMs = 0L,
                isPlaying = false
            )
        }
    }

    override suspend fun addToQueue(track: AudioTrack) {
        _playbackState.update { it.copy(queue = it.queue + track) }
    }

    override suspend fun removeFromQueue(index: Int) {
        _playbackState.update { state ->
            if (index !in state.queue.indices) return@update state
            val updated = state.queue.toMutableList().apply { removeAt(index) }
            state.copy(queue = updated, currentTrack = updated.firstOrNull())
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
        _playbackState.update { it.copy(queue = emptyList(), currentTrack = null, isPlaying = false, positionMs = 0L) }
    }

    override suspend fun playTrackAt(index: Int) {
        _playbackState.update { state ->
            val track = state.queue.getOrNull(index) ?: return@update state
            state.copy(currentTrack = track, currentIndex = index, positionMs = 0L)
        }
    }

    override suspend fun play() {
        _playbackState.update { it.copy(isPlaying = false) }
    }

    override suspend fun pause() {
        _playbackState.update { it.copy(isPlaying = false) }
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

    override suspend fun setGaplessPlayback(enabled: Boolean) = Unit
    override suspend fun setReplayGainEnabled(enabled: Boolean) = Unit

    override suspend fun release() = Unit
}
