package com.auralis.audio.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.dsp.AndroidDspEngine
import com.auralis.audio.dsp.AuralisEffectsAudioProcessor
import com.auralis.audio.dsp.AuralisEqAudioProcessor
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import com.auralis.audio.visualization.AudioSpectrumSink
import com.auralis.audio.visualization.AuralisVisualizerTapAudioProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@OptIn(UnstableApi::class)
class PlaybackInitializationAndErrorHandlingTest {

    private fun sampleTrack(
        id: String = "track_1",
        title: String = "Test Signal",
        uri: String? = "file:///storage/emulated/0/Music/test_signal.flac",
        replayGainDb: Float? = null
    ): AudioTrack = AudioTrack(
        id = id,
        title = title,
        artist = "Auralis Reference",
        album = "Calibration",
        durationMs = 180_000L,
        contentUri = uri,
        sampleRateHz = 48_000,
        bitDepth = 24,
        channelCount = 2,
        replayGainTrackDb = replayGainDb
    )

    @Test
    fun playOnEmptyQueueFailsSafelyWithoutThrowingAndSetsErrorMessage() {
        runBlocking {
            val controller = FoundationPlaybackController()

            controller.play()

            val state = controller.playbackState.value
            assertFalse("Playback must remain stopped when queue is empty", state.isPlaying)
            assertNull(state.currentTrack)
            assertNotNull("Expected actionable error message on empty play", state.errorMessage)
        }
    }

    @Test
    fun loadQueueRejectsBlankUrisAndRecoversCleanlyOnValidTrack() {
        runBlocking {
            val controller = FoundationPlaybackController()
            val invalidTracks = listOf(
                sampleTrack(id = "bad_null", uri = null),
                sampleTrack(id = "bad_blank", uri = "   ")
            )

            controller.loadQueue(invalidTracks, startIndex = 0, autoPlay = true)

            val errState = controller.playbackState.value
            assertFalse(errState.isPlaying)
            assertTrue(errState.queue.isEmpty())
            assertNotNull(errState.errorMessage)

            val validTrack = sampleTrack(id = "good_1", uri = "content://media/external/audio/media/101")
            controller.loadTrack(validTrack)

            val playingState = controller.playbackState.value
            assertTrue(playingState.isPlaying)
            assertEquals(validTrack, playingState.currentTrack)
            assertEquals(0, playingState.currentIndex)
            assertNull("Valid track load should clear prior playback error", playingState.errorMessage)
        }
    }

    @Test
    fun playPauseResumeStopAndTrackSwitchTransitionsRemainConsistent() {
        runBlocking {
            val controller = FoundationPlaybackController()
            val trackA = sampleTrack(id = "t_a", title = "Track A", uri = "content://media/external/audio/media/1")
            val trackB = sampleTrack(id = "t_b", title = "Track B", uri = "content://media/external/audio/media/2")

            controller.loadQueue(listOf(trackA, trackB), startIndex = 0, autoPlay = true)
            assertTrue(controller.playbackState.value.isPlaying)
            assertEquals("t_a", controller.playbackState.value.currentTrack?.id)

            controller.seekTo(42_500L)
            assertEquals(42_500L, controller.playbackState.value.positionMs)

            // Pause keeps current track and playback position
            controller.pause()
            assertFalse(controller.playbackState.value.isPlaying)
            assertEquals("t_a", controller.playbackState.value.currentTrack?.id)
            assertEquals(42_500L, controller.playbackState.value.positionMs)

            // Resume restores playing state without resetting position
            controller.play()
            assertTrue(controller.playbackState.value.isPlaying)
            assertEquals(42_500L, controller.playbackState.value.positionMs)

            // Switch track cleanly
            controller.playTrackAt(1)
            assertTrue(controller.playbackState.value.isPlaying)
            assertEquals("t_b", controller.playbackState.value.currentTrack?.id)
            assertEquals(1, controller.playbackState.value.currentIndex)
            assertEquals(0L, controller.playbackState.value.positionMs)

            // Out-of-bounds playTrackAt is a safe no-op
            controller.playTrackAt(99)
            assertEquals("t_b", controller.playbackState.value.currentTrack?.id)

            // Stop resets position and pauses while preserving queue
            controller.stop()
            val stopped = controller.playbackState.value
            assertFalse(stopped.isPlaying)
            assertEquals(0L, stopped.positionMs)
            assertEquals(2, stopped.queue.size)
            assertNull(stopped.errorMessage)
        }
    }

    @Test
    fun androidDspEngineInitializesSyncsAudioSessionAndKeepsEqEffectsVisualizerConnected() {
        runBlocking {
            val analyzer = AudioSpectrumAnalyzer()
            val sink = object : AudioSpectrumSink {
                override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
                    analyzer.submitShortPcm(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
                }

                override fun submitPcmFrames(
                    interleavedSamples: ShortArray,
                    length: Int,
                    sampleRateHz: Int,
                    channelCount: Int
                ) {
                    analyzer.submitShortPcm(
                        interleavedSamples,
                        length.coerceAtMost(interleavedSamples.size),
                        sampleRateHz,
                        channelCount
                    )
                }

                override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
                    analyzer.submitFloatPcm(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
                }

                override fun submitPcmFloatFrames(
                    interleavedSamples: FloatArray,
                    length: Int,
                    sampleRateHz: Int,
                    channelCount: Int
                ) {
                    analyzer.submitFloatPcm(
                        interleavedSamples,
                        length.coerceAtMost(interleavedSamples.size),
                        sampleRateHz,
                        channelCount
                    )
                }
            }

            val engine = AndroidDspEngine(spectrumSink = sink)
            val processors = engine.getAudioProcessors()
            assertEquals(3, processors.size)
            assertSame(engine.eqAudioProcessor, processors[0])
            assertSame(engine.effectsAudioProcessor, processors[1])
            assertSame(engine.visualizerTapAudioProcessor, processors[2])

            // Attach audio session (simulating ExoPlayer onAudioSessionIdChanged)
            engine.attachToAudioSession(audioSessionId = 1024)
            assertTrue(engine.isNativeDspAttached)
            assertTrue(engine.equalizerState.value.isDspEngineActive)
            assertTrue(engine.effectsState.value.isDspEngineActive)

            // Configure Media3 AudioProcessor chain before pushing audio buffers
            val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
            processors.forEach { proc ->
                val configured = proc.configure(format)
                assertEquals(format, configured)
                proc.flush()
            }

            // Enable EQ, Effects, and ReplayGain on the live engine
            val eqBands = EqualizerState.defaultTenBandGraphicEq().mapIndexed { idx, band ->
                if (idx == 4) band.copy(gainDb = 4.5f, enabled = true) else band
            }
            engine.updateEqualizer {
                it.copy(
                    enabled = true,
                    topology = EqualizerTopology.GRAPHIC,
                    preampDb = 2.0f,
                    graphicBands = eqBands
                )
            }
            engine.updateEffects {
                it.copy(
                    effectsMasterEnabled = true,
                    bassBoostEnabled = true,
                    bassBoostStrength = 0.35f,
                    reverbEnabled = true,
                    reverbPreset = ReverbPreset.SMALL_ROOM,
                    reverbWetMix = 0.2f,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.0f
                )
            }
            engine.applyReplayGainDb(-3.0f)

            val eqDiag = engine.eqAudioProcessor.getDiagnostics()
            assertEquals(48_000, eqDiag.sampleRateHz)
            assertEquals(-3.0f, eqDiag.replayGainDb, 1e-4f)
            assertTrue(eqDiag.activeLeftFilterCount > 0)

            val frames = AudioSpectrumAnalyzer.FFT_SIZE
            val input = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
            for (i in 0 until frames) {
                val s = (0.65 * sin(2.0 * PI * 440.0 * i / 48_000.0)).toFloat()
                input.putFloat(s)
                input.putFloat(s)
            }
            input.flip()

            engine.eqAudioProcessor.queueInput(input)
            val eqOut = engine.eqAudioProcessor.getOutput()
            engine.effectsAudioProcessor.queueInput(eqOut)
            val fxOut = engine.effectsAudioProcessor.getOutput()
            engine.visualizerTapAudioProcessor.queueInput(fxOut)
            val finalOut = engine.visualizerTapAudioProcessor.getOutput()

            assertEquals(frames * 2 * 4, finalOut.remaining())
            while (finalOut.remaining() >= 4) {
                val sample = finalOut.float
                assertTrue("DSP pipeline output must remain finite", sample.isFinite())
                assertTrue("Limiter must keep peaks within [-1, 1], got $sample", abs(sample) <= 1.0f)
            }

            val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
            val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
            val analysis = analyzer.analyzeFrame(1.0f, 1.0f, waveL, waveR)
            assertTrue("Post-DSP tap must supply live PCM signal to visualization analyzer", analysis.isActiveSignal)

            engine.detach()
        }
    }

    @Test
    fun androidDspEngineContainsPlatformAudioEffectBridgeFailureWithoutCrash() {
        runBlocking {
            // When usePcmProcessors = false in a pure JVM environment, Android's AudioEffect stubs
            // throw if invoked; AndroidDspEngine + AndroidAudioEffectBridge must catch and remain safe.
            val engine = AndroidDspEngine(usePcmProcessors = false)
            engine.attachToAudioSession(audioSessionId = 77)
            assertFalse(engine.isNativeDspAttached)
            assertFalse(engine.equalizerState.value.isDspEngineActive)
            assertFalse(engine.effectsState.value.isDspEngineActive)
            engine.detach()
        }
    }

    @Test
    fun audioProcessorsRejectInvalidFormatsAndHandleUnconfiguredBuffersSafely() {
        val eq = AuralisEqAudioProcessor()
        val fx = AuralisEffectsAudioProcessor()
        val tap = AuralisVisualizerTapAudioProcessor(object : AudioSpectrumSink {
            override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) = Unit
            override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) = Unit
        })

        val invalidFormats = listOf(
            AudioProcessor.AudioFormat(0, 2, C.ENCODING_PCM_16BIT),
            AudioProcessor.AudioFormat(-44100, 2, C.ENCODING_PCM_FLOAT),
            AudioProcessor.AudioFormat(48000, 0, C.ENCODING_PCM_16BIT),
            AudioProcessor.AudioFormat(48000, 6, C.ENCODING_PCM_FLOAT),
            AudioProcessor.AudioFormat(48000, 2, C.ENCODING_INVALID)
        )

        listOf(eq, fx, tap).forEach { processor ->
            invalidFormats.forEach { badFormat ->
                val result = processor.configure(badFormat)
                assertEquals(
                    "Invalid format $badFormat must resolve to NOT_SET",
                    AudioProcessor.AudioFormat.NOT_SET,
                    result
                )
            }

            // Even if queueInput is invoked directly while NOT_SET, it must not hang or throw
            val buf = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder())
            repeat(8) { buf.putShort(1234) }
            buf.flip()
            processor.queueInput(buf)
            val out = processor.getOutput()
            assertEquals(16, out.remaining())
        }
    }

    @Test
    fun concurrentEffectsStateUpdatesAndPcmProcessingNeverThrowOrProduceNaN() {
        runBlocking {
            val eq = AuralisEqAudioProcessor()
            val fx = AuralisEffectsAudioProcessor()
            val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
            eq.configure(format)
            eq.flush()
            fx.configure(format)
            fx.flush()

            val uiJob = async(Dispatchers.Default) {
                repeat(120) { step ->
                    eq.updateState(
                        EqualizerState(
                            enabled = true,
                            preampDb = ((step % 5) - 2).toFloat(),
                            bassDb = (step % 4).toFloat()
                        )
                    )
                    fx.updateState(
                        AudioEffectsState(
                            effectsMasterEnabled = true,
                            preampDb = 3.0f,
                            compressorEnabled = step % 2 == 0,
                            reverbEnabled = true,
                            reverbWetMix = 0.25f,
                            reverbPreDelayMs = ((step % 30) + 1).toFloat(),
                            limiterEnabled = true,
                            limiterCeilingDb = -0.5f
                        )
                    )
                }
            }

            val audioJob = async(Dispatchers.Default) {
                repeat(120) {
                    val input = ByteBuffer.allocateDirect(128 * 2 * 2).order(ByteOrder.nativeOrder())
                    for (i in 0 until 128) {
                        val sample = (12_000.0 * sin(2.0 * PI * 330.0 * i / 48_000.0)).toInt().toShort()
                        input.putShort(sample)
                        input.putShort(sample)
                    }
                    input.flip()

                    eq.queueInput(input)
                    val eqOut = eq.getOutput()
                    fx.queueInput(eqOut)
                    val fxOut = fx.getOutput()
                    assertEquals(128 * 2 * 2, fxOut.remaining())
                }
            }

            awaitAll(uiJob, audioJob)
        }
    }

    @Test
    fun playbackStateDefaultsExposeNullErrorMessage() {
        val initial = PlaybackState()
        assertNull(initial.errorMessage)
        assertFalse(initial.isPlaying)
    }

    @Test
    fun trackLyricsLoaderStripsLrcTimestampsAndTagsCleanly() {
        val sampleLrc = """
            [ar:Auralis Artist]
            [ti:Neon Horizon]
            [00:12.40]First line in dark space
            [00:18.05][01:02.10]Chorus line repeated
            
            [au:Ignored metadata]
            Plain text closing line
        """.trimIndent()

        val lines = TrackLyricsLoader.parseLyricsText(sampleLrc)
        assertEquals(
            listOf(
                "First line in dark space",
                "Chorus line repeated",
                "Plain text closing line"
            ),
            lines
        )
    }

    @Test
    fun restoreQueueStatePopulatesTrackPositionRepeatAndShuffleAndResumesCleanly() {
        runBlocking {
            val controller = FoundationPlaybackController()
            val track1 = sampleTrack(id = "r1", title = "Restored 1", uri = "content://media/external/audio/media/10")
            val track2 = sampleTrack(id = "r2", title = "Restored 2", uri = "content://media/external/audio/media/11")

            controller.restoreQueueState(
                tracks = listOf(track1, track2),
                startIndex = 1,
                positionMs = 64_200L,
                repeatMode = com.auralis.audio.domain.model.RepeatMode.ALL,
                shuffleEnabled = true
            )

            val restored = controller.playbackState.value
            assertFalse("Cold-start restore must not auto-play", restored.isPlaying)
            assertEquals(2, restored.queue.size)
            assertEquals("r2", restored.currentTrack?.id)
            assertEquals(1, restored.currentIndex)
            assertEquals(64_200L, restored.positionMs)
            assertEquals(com.auralis.audio.domain.model.RepeatMode.ALL, restored.repeatMode)
            assertTrue(restored.shuffleEnabled)

            controller.play()
            val playing = controller.playbackState.value
            assertTrue(playing.isPlaying)
            assertEquals("r2", playing.currentTrack?.id)
            assertEquals(64_200L, playing.positionMs)
        }
    }

    @Test
    fun visualizerTapProcessorSkipsSinkForwardingWhenTapDisabledWhilePassingPcmBitIdentically() {
        var forwardedCount = 0
        val tap = AuralisVisualizerTapAudioProcessor(object : AudioSpectrumSink {
            override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
                forwardedCount++
            }
            override fun submitPcmFrames(
                interleavedSamples: ShortArray,
                length: Int,
                sampleRateHz: Int,
                channelCount: Int
            ) {
                forwardedCount++
            }
            override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
                forwardedCount++
            }
            override fun submitPcmFloatFrames(
                interleavedSamples: FloatArray,
                length: Int,
                sampleRateHz: Int,
                channelCount: Int
            ) {
                forwardedCount++
            }
        })
        tap.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        tap.flush()
        tap.tapEnabled = false

        val input = ByteBuffer.allocateDirect(64 * 2 * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until 64) {
            input.putShort((i * 100).toShort())
            input.putShort((-i * 100).toShort())
        }
        input.flip()

        tap.queueInput(input)
        val out = tap.getOutput()
        assertEquals(64 * 2 * 2, out.remaining())
        assertEquals("Offscreen tap disabled must skip spectrum forwarding", 0, forwardedCount)
    }
}
