package com.auralis.audio.playback

import android.content.Context
import android.os.PowerManager
import androidx.media3.common.Player

/**
 * Abstraction around Android's [PowerManager.WakeLock] so playback wake-lock lifecycle can be
 * deterministically unit-tested without requiring a live Android framework [PowerManager].
 */
interface WakeLockHandle {
    val isHeld: Boolean
    fun acquire()
    fun release()
}

/**
 * Production [WakeLockHandle] wrapping a non-reference-counted [PowerManager.PARTIAL_WAKE_LOCK]
 * so CPU execution remains stable for audio decoding and DSP during screen-off without keeping the
 * display awake.
 */
class AndroidPartialWakeLockHandle(
    context: Context,
    tag: String = DEFAULT_WAKELOCK_TAG
) : WakeLockHandle {

    companion object {
        const val DEFAULT_WAKELOCK_TAG = "AuralisAudio:PlaybackWakeLock"
    }

    private val wakeLock: PowerManager.WakeLock? =
        (context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag)
            ?.apply {
                setReferenceCounted(false)
            }

    override val isHeld: Boolean
        get() = wakeLock?.isHeld == true

    override fun acquire() {
        val lock = wakeLock ?: return
        if (!lock.isHeld) {
            runCatching { lock.acquire() }
        }
    }

    override fun release() {
        val lock = wakeLock ?: return
        if (lock.isHeld) {
            runCatching { lock.release() }
        }
    }
}

/**
 * Playback-scoped partial CPU wake-lock coordinator.
 * Guarantees that a partial CPU wake lock is held strictly while audio playback is active and is
 * released immediately on pause, stop, completion, playback error, or service teardown.
 */
class PlaybackWakeLockController(
    private val wakeLockHandle: WakeLockHandle
) {
    constructor(
        context: Context,
        tag: String = AndroidPartialWakeLockHandle.DEFAULT_WAKELOCK_TAG
    ) : this(AndroidPartialWakeLockHandle(context, tag))

    private val lock = Any()

    @Volatile
    private var heldByController: Boolean = false

    val isWakeLockHeld: Boolean
        get() = synchronized(lock) { heldByController && wakeLockHandle.isHeld }

    fun onPlaybackStateChanged(
        isPlaying: Boolean,
        playbackState: Int,
        playWhenReady: Boolean = isPlaying
    ) {
        val shouldHold = (isPlaying || (playWhenReady && playbackState == Player.STATE_BUFFERING)) &&
            playbackState != Player.STATE_ENDED &&
            playbackState != Player.STATE_IDLE
        synchronized(lock) {
            if (shouldHold) {
                if (!heldByController || !wakeLockHandle.isHeld) {
                    wakeLockHandle.acquire()
                    heldByController = wakeLockHandle.isHeld
                }
            } else {
                releaseLocked()
            }
        }
    }

    fun onPlayerError() {
        release()
    }

    fun release() {
        synchronized(lock) {
            releaseLocked()
        }
    }

    private fun releaseLocked() {
        if (heldByController || wakeLockHandle.isHeld) {
            wakeLockHandle.release()
        }
        heldByController = false
    }
}
