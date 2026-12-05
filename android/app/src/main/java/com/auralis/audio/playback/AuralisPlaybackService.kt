package com.auralis.audio.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.auralis.audio.AuralisApplication
import com.auralis.audio.MainActivity
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground Media3 [MediaSessionService] providing:
 * - Background playback across screen navigation, screen rotation, and screen-off
 * - System media notification & lock-screen transport + artwork controls
 * - Audio-focus handling (`USAGE_MEDIA`, `AUDIO_CONTENT_TYPE_MUSIC`, duck/pause on call)
 * - Automatic pause on headphone/Bluetooth disconnect (`setHandleAudioBecomingNoisy(true)`)
 * - Single-decode PCM routing through Auralis's shared EQ, Effects, and Visualizer FFT tap
 */
@OptIn(UnstableApi::class)
class AuralisPlaybackService : MediaSessionService() {

    companion object {
        private const val TAG = "AuralisPlaybackService"
        private const val MIN_PCM_BUFFER_DURATION_US = 600_000
        private const val MAX_PCM_BUFFER_DURATION_US = 1_500_000
        private const val PCM_BUFFER_MULTIPLICATION_FACTOR = 4
    }

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var playerListener: Player.Listener? = null
    private var wakeLockController: PlaybackWakeLockController? = null
    private val serviceExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled coroutine error in playback service", throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + serviceExceptionHandler)

    override fun onCreate() {
        super.onCreate()
        val container = (application as AuralisApplication).container
        val dspEngine = container.dspEngine
        val wakeController = PlaybackWakeLockController(this)
        wakeLockController = wakeController

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val bufferSizeProvider = DefaultAudioTrackBufferSizeProvider.Builder()
                    .setMinPcmBufferDurationUs(MIN_PCM_BUFFER_DURATION_US)
                    .setMaxPcmBufferDurationUs(MAX_PCM_BUFFER_DURATION_US)
                    .setPcmBufferMultiplicationFactor(PCM_BUFFER_MULTIPLICATION_FACTOR)
                    .build()

                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(dspEngine.getAudioProcessors().toTypedArray())
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioTrackBufferSizeProvider(bufferSizeProvider)
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                    serviceScope.launch {
                        runCatching { dspEngine.attachToAudioSession(audioSessionId) }
                            .onFailure { Log.e(TAG, "Failed to attach DSP to audio session $audioSessionId", it) }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                wakeController.onPlaybackStateChanged(
                    isPlaying = isPlaying,
                    playbackState = player.playbackState,
                    playWhenReady = player.playWhenReady
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                wakeController.onPlaybackStateChanged(
                    isPlaying = player.isPlaying,
                    playbackState = playbackState,
                    playWhenReady = player.playWhenReady
                )
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                wakeController.onPlaybackStateChanged(
                    isPlaying = player.isPlaying,
                    playbackState = player.playbackState,
                    playWhenReady = playWhenReady
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                wakeController.onPlayerError()
                Log.e(TAG, "ExoPlayer error [${error.errorCodeName} (${error.errorCode})]: ${error.message}", error)
            }
        }
        player.addListener(listener)
        playerListener = listener
        exoPlayer = player
        wakeController.onPlaybackStateChanged(
            isPlaying = player.isPlaying,
            playbackState = player.playbackState,
            playWhenReady = player.playWhenReady
        )

        val initialSessionId = player.audioSessionId
        if (initialSessionId != C.AUDIO_SESSION_ID_UNSET && initialSessionId != 0) {
            serviceScope.launch {
                runCatching { dspEngine.attachToAudioSession(initialSessionId) }
                    .onFailure { Log.e(TAG, "Failed initial DSP audio session attach ($initialSessionId)", it) }
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
        runCatching {
            setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build())
        }.onFailure { err ->
            Log.e(TAG, "Failed to configure DefaultMediaNotificationProvider", err)
        }

        // Sync gapless playback preference directly to ExoPlayer
        serviceScope.launch {
            container.settingsRepository.settings
                .map { it.gaplessPlayback }
                .distinctUntilChanged()
                .catch { err ->
                    Log.e(TAG, "Error observing gapless playback setting", err)
                }
                .collect { gapless ->
                    player.pauseAtEndOfMediaItems = !gapless
                }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        wakeLockController?.release()
        wakeLockController = null
        serviceScope.cancel()
        playerListener?.let { listener ->
            runCatching { exoPlayer?.removeListener(listener) }
        }
        playerListener = null
        mediaSession?.run {
            runCatching { player.release() }
            runCatching { release() }
        }
        mediaSession = null
        exoPlayer = null
        val appContainer = (application as? AuralisApplication)?.container
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            runCatching { appContainer?.dspEngine?.detach() }
                .onFailure { Log.w(TAG, "Failed to detach DSP on service destroy", it) }
        }
        super.onDestroy()
    }
}
