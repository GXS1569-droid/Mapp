package com.auralis.audio.playback

import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.RepeatMode
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstraction for the media playback backend (backed by [AndroidMedia3PlaybackController]
 * and [AuralisPlaybackService]).
 */
interface PlaybackController {
    val playbackState: StateFlow<PlaybackState>
    val isEngineConnected: Boolean

    suspend fun loadTrack(track: AudioTrack)
    suspend fun loadQueue(tracks: List<AudioTrack>, startIndex: Int = 0, autoPlay: Boolean = true)
    suspend fun restoreQueueState(
        tracks: List<AudioTrack>,
        startIndex: Int,
        positionMs: Long,
        repeatMode: RepeatMode,
        shuffleEnabled: Boolean
    )
    suspend fun addToQueue(track: AudioTrack)
    suspend fun removeFromQueue(index: Int)
    suspend fun moveQueueItem(fromIndex: Int, toIndex: Int)
    suspend fun clearQueue()
    suspend fun playTrackAt(index: Int)
    suspend fun play()
    suspend fun pause()
    suspend fun stop()
    suspend fun seekTo(positionMs: Long)
    suspend fun skipToNext()
    suspend fun skipToPrevious()
    suspend fun setRepeatMode(mode: RepeatMode)
    suspend fun setShuffleEnabled(enabled: Boolean)
    suspend fun setPlaybackParameters(speed: Float, pitch: Float)
    suspend fun setVolume(volume: Float)
    suspend fun setMuted(muted: Boolean)
    suspend fun setGaplessPlayback(enabled: Boolean)
    suspend fun setReplayGainEnabled(enabled: Boolean)
    suspend fun release()
}
