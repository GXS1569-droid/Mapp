package com.auralis.audio.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricEqBand
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.dsp.AuralisEffectsAudioProcessor
import com.auralis.audio.dsp.AuralisEqAudioProcessor
import com.auralis.audio.dsp.FoundationDspEngine
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import com.auralis.audio.visualization.AudioSpectrumSink
import com.auralis.audio.visualization.AuralisVisualizerEngine
import com.auralis.audio.visualization.AuralisVisualizerTapAudioProcessor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class ScreenOffPlaybackReliabilityTest {

    private class FakeWakeLockHandle : WakeLockHandle {
        override var isHeld: Boolean = false
            private set
        var acquireCount: Int = 0
            private set
        var releaseCount: Int = 0
            private set

        override fun acquire() {
            if (!isHeld) {
                isHeld = true
                acquireCount++
            }
        }

        override fun release() {
            if (isHeld) {
                isHeld = false
                releaseCount++
            }
        }
    }

    private class CountingSpectrumSink(
        private val delegate: AudioSpectrumAnalyzer
    ) : AudioSpectrumSink {
        var submittedChunks: Int = 0
            private set

        override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
            submitPcmFrames(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
        }

        override fun submitPcmFrames(
            interleavedSamples: ShortArray,
            length: Int,
            sampleRateHz: Int,
            channelCount: Int
        ) {
            submittedChunks++
            delegate.submitShortPcm(interleavedSamples, length.coerceAtMost(interleavedSamples.size), sampleRateHz, channelCount)
        }

        override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
            submitPcmFloatFrames(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
        }

        override fun submitPcmFloatFrames(
            interleavedSamples: FloatArray,
            length: Int,
            sampleRateHz: Int,
            channelCount: Int
        ) {
            submittedChunks++
            delegate.submitFloatPcm(interleavedSamples, length.coerceAtMost(interleavedSamples.size), sampleRateHz, channelCount)
        }

        override fun onStreamDiscontinuity() {
            delegate.onStreamDiscontinuity()
        }
    }

    private fun makeStereoFloatBuffer(frames: Int, sampleRateHz: Int, freqHz: Double, amplitude: Double): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (amplitude * sin(2.0 * PI * freqHz * i / sampleRateHz)).toFloat()
            buf.putFloat(s)
            buf.putFloat(s)
        }
        buf.flip()
        return buf
    }

    private fun makeStereoPcm16Buffer(frames: Int, sampleRateHz: Int, freqHz: Double, amplitude: Double): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (amplitude * 32767.0 * sin(2.0 * PI * freqHz * i / sampleRateHz)).toInt()
                .coerceIn(-32768, 32767)
                .toShort()
            buf.putShort(s)
            buf.putShort(s)
        }
        buf.flip()
        return buf
    }

    @Test
    fun lookaheadLimiterAndMonotonicDequeEnforceCeilingAcrossWindowBoundaries() {
        val sampleRate = 48_000
        val fx = AuralisEffectsAudioProcessor()
        fx.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT))
        val ceilingDb = -1.0f
        val ceilingLin = 10.0.pow(ceilingDb / 20.0).toFloat()
        fx.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                limiterEnabled = true,
                limiterCeilingDb = ceilingDb,
                limiterReleaseMs = 40f
            )
        )
        fx.flush()

        // Create alternating bursts, equal-amplitude plateaus, and quiet tails spanning > 4x lookahead windows (laLen ~= 64)
        val totalFrames = 1024
        val buf = ByteBuffer.allocateDirect(totalFrames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalFrames) {
            val amp = when {
                i in 70 until 90 -> 1.8f   // burst crossing window 1 boundary
                i in 180 until 210 -> 1.4f // equal plateau across lookahead
                i in 400 until 405 -> 2.5f // sharp impulse spike
                i in 650 until 670 -> 1.2f // trailing burst
                else -> 0.25f
            }
            val sign = if (i % 2 == 0) 1f else -1f
            buf.putFloat(amp * sign)
            buf.putFloat(amp * sign * 0.8f)
        }
        buf.flip()

        fx.queueInput(buf)
        val out = fx.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(totalFrames * 2 * 4, out.remaining())

        var maxObserved = 0f
        while (out.remaining() >= 4) {
            val s = out.float
            assertTrue("Limited sample must be finite", s.isFinite())
            maxObserved = maxOf(maxObserved, abs(s))
        }
        assertTrue(
            "O(1) monotonic-deque lookahead limiter must strictly honor ceiling $ceilingLin, got $maxObserved",
            maxObserved <= ceilingLin + 1e-4f
        )
        assertTrue("Limiter must report positive gain reduction during hot bursts", fx.getDiagnostics().limiterGainReductionDb > 1.0f)

        // Verify EOS drains lookahead tail cleanly without exceeding ceiling
        fx.queueEndOfStream()
        val eosOut = fx.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        assertTrue("EOS lookahead drain must emit tail frames", eosOut.remaining() > 0)
        while (eosOut.remaining() >= 4) {
            val s = eosOut.float
            assertTrue(s.isFinite() && abs(s) <= ceilingLin + 1e-4f)
        }
    }

    @Test
    fun eqActiveFilterListAndStateContinuityRemainClickFreeAcrossLiveBandTransitions() {
        val sampleRate = 48_000
        val eq = AuralisEqAudioProcessor()
        eq.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT))
        eq.flush()

        // Start with 1 active 1 kHz graphic boost
        val bands1 = EqualizerState.defaultTenBandGraphicEq().map {
            if (it.centerFrequencyHz == 1000f) it.copy(gainDb = 6.0f, enabled = true) else it
        }
        eq.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC, graphicBands = bands1))

        val chunkFrames = 512
        eq.queueInput(makeStereoFloatBuffer(chunkFrames, sampleRate, 1000.0, 0.35))
        val out1 = eq.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        var lastLeft = 0f
        while (out1.remaining() >= 8) {
            lastLeft = out1.float
            out1.float
        }
        assertEquals(1, eq.getDiagnostics().activeLeftFilterCount)

        // Toggle 1 kHz OFF live without flush -> must ramp smoothly to unity without clicks
        val bandsOff = bands1.map { it.copy(enabled = false) }
        eq.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC, graphicBands = bandsOff))

        val phaseCont = ByteBuffer.allocateDirect(chunkFrames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until chunkFrames) {
            val s = (0.35 * sin(2.0 * PI * 1000.0 * (i + chunkFrames) / sampleRate)).toFloat()
            phaseCont.putFloat(s)
            phaseCont.putFloat(s)
        }
        phaseCont.flip()
        eq.queueInput(phaseCont)
        val out2 = eq.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        var maxJump = 0f
        while (out2.remaining() >= 8) {
            val l = out2.float
            out2.float
            maxJump = maxOf(maxJump, abs(l - lastLeft))
            lastLeft = l
        }
        assertTrue("Live band disable transition must remain click-free (maxJump=$maxJump)", maxJump < 0.25f)

        // After settling at unity, signal passes cleanly with zero attenuation
        eq.queueInput(makeStereoFloatBuffer(2048, sampleRate, 1000.0, 0.35))
        val out3 = eq.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        var sq = 0.0
        var count = 0
        while (out3.remaining() >= 8) {
            val l = out3.float
            out3.float
            if (count >= 1024) sq += l * l
            count++
        }
        val rms = sqrt(sq / 1024)
        val expectedRms = 0.35 / sqrt(2.0)
        assertEquals("Settled unity EQ output RMS should match input", expectedRms, rms, 0.01)
    }

    @Test
    fun sampleRateChangesAndExtremeInputsRemainStableWithoutClippingOrNanInf() {
        val eq = AuralisEqAudioProcessor()
        val fx = AuralisEffectsAudioProcessor()

        val rates = intArrayOf(44_100, 96_000, 48_000)
        val eqState = EqualizerState(
            enabled = true,
            topology = EqualizerTopology.GRAPHIC,
            preampDb = 6.0f,
            graphicBands = EqualizerState.defaultTenBandGraphicEq().map {
                it.copy(gainDb = 12.0f, enabled = true)
            }
        )
        val fxState = AudioEffectsState(
            effectsMasterEnabled = true,
            compressorEnabled = true,
            reverbEnabled = true,
            reverbPreset = ReverbPreset.STUDIO,
            outputGainDb = 6.0f,
            limiterEnabled = true,
            limiterCeilingDb = -0.5f
        )
        eq.updateState(eqState)
        fx.updateState(fxState)

        rates.forEach { sr ->
            val floatFmt = AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT)
            eq.configure(floatFmt)
            fx.configure(floatFmt)
            eq.flush()
            fx.flush()

            val frames = 1024
            val dirty = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val s = when (i) {
                    15 -> Float.NaN
                    31 -> Float.POSITIVE_INFINITY
                    47 -> Float.NEGATIVE_INFINITY
                    else -> (0.8 * sin(2.0 * PI * 440.0 * i / sr)).toFloat()
                }
                dirty.putFloat(s)
                dirty.putFloat(s)
            }
            dirty.flip()

            eq.queueInput(dirty)
            fx.queueInput(eq.getOutput())
            val out = fx.getOutput().order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(frames * 2 * 4, out.remaining())
            while (out.remaining() >= 4) {
                val v = out.float
                assertTrue("Output at ${sr}Hz must be finite", v.isFinite())
                assertTrue("Output at ${sr}Hz must not clip above ceiling (got $v)", abs(v) <= 0.95f)
            }

            // Also verify 16-bit PCM processing at each sample rate
            val pcm16Fmt = AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_16BIT)
            eq.configure(pcm16Fmt)
            fx.configure(pcm16Fmt)
            eq.flush()
            fx.flush()

            eq.queueInput(makeStereoPcm16Buffer(frames, sr, 1000.0, 0.85))
            fx.queueInput(eq.getOutput())
            val out16 = fx.getOutput().order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(frames * 2 * 2, out16.remaining())
            var max16 = 0
            while (out16.remaining() >= 2) {
                max16 = maxOf(max16, abs(out16.short.toInt()))
            }
            assertTrue("16-bit PCM output at ${sr}Hz must not hard-clip (max=$max16)", max16 < 32760)
        }
    }

    @Test
    fun wakeLockIsAcquiredStrictlyDuringPlaybackIncludingBufferingAndReleasedOnPauseEndedErrorAndDestroy() {
        val handle = FakeWakeLockHandle()
        val controller = PlaybackWakeLockController(handle)

        assertFalse(controller.isWakeLockHeld)
        assertFalse(handle.isHeld)

        // Start playback -> acquires partial CPU WakeLock once
        controller.onPlaybackStateChanged(isPlaying = true, playbackState = Player.STATE_READY, playWhenReady = true)
        assertTrue(controller.isWakeLockHeld)
        assertTrue(handle.isHeld)
        assertEquals(1, handle.acquireCount)

        // Screen off while playing or transitioning/buffering next track with playWhenReady=true -> WakeLock stays held
        controller.onPlaybackStateChanged(isPlaying = true, playbackState = Player.STATE_READY, playWhenReady = true)
        controller.onPlaybackStateChanged(isPlaying = false, playbackState = Player.STATE_BUFFERING, playWhenReady = true)
        assertTrue(controller.isWakeLockHeld)
        assertEquals(1, handle.acquireCount)

        // Pause -> releases immediately
        controller.onPlaybackStateChanged(isPlaying = false, playbackState = Player.STATE_READY, playWhenReady = false)
        assertFalse(controller.isWakeLockHeld)
        assertFalse(handle.isHeld)
        assertEquals(1, handle.releaseCount)

        // Buffering with playWhenReady=false must NOT hold WakeLock
        controller.onPlaybackStateChanged(isPlaying = false, playbackState = Player.STATE_BUFFERING, playWhenReady = false)
        assertFalse(controller.isWakeLockHeld)

        // Resume on screen-on -> re-acquires cleanly
        controller.onPlaybackStateChanged(isPlaying = true, playbackState = Player.STATE_READY, playWhenReady = true)
        assertTrue(controller.isWakeLockHeld)
        assertEquals(2, handle.acquireCount)

        // Playback ended or idle -> releases immediately
        controller.onPlaybackStateChanged(isPlaying = true, playbackState = Player.STATE_ENDED, playWhenReady = true)
        assertFalse(controller.isWakeLockHeld)
        assertEquals(2, handle.releaseCount)
        controller.onPlaybackStateChanged(isPlaying = false, playbackState = Player.STATE_IDLE, playWhenReady = true)
        assertFalse(controller.isWakeLockHeld)

        // Re-acquire then fail with error -> releases immediately
        controller.onPlaybackStateChanged(isPlaying = true, playbackState = Player.STATE_READY, playWhenReady = true)
        assertTrue(controller.isWakeLockHeld)
        controller.onPlayerError()
        assertFalse(controller.isWakeLockHeld)

        // Service teardown release is idempotent
        controller.onPlaybackStateChanged(isPlaying = true, playbackState = Player.STATE_READY, playWhenReady = true)
        controller.release()
        controller.release()
        assertFalse(controller.isWakeLockHeld)
        assertFalse(handle.isHeld)
    }

    @Test
    fun playbackSpeedEqSettingsAndDspProcessingRemainIntactAcrossScreenOffAndScreenOn() = runBlocking {
        val analyzer = AudioSpectrumAnalyzer()
        val sink = CountingSpectrumSink(analyzer)
        val dspEngine = FoundationDspEngine(
            spectrumAnalyzer = analyzer,
            spectrumSink = sink
        )
        val playbackController = FoundationPlaybackController()
        val sampleRate = 48_000
        val format = AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT)
        dspEngine.getAudioProcessors().forEach {
            it.configure(format)
            it.flush()
        }

        val track = AudioTrack(
            id = "track_screen_off",
            title = "Screen Off Reference",
            artist = "Auralis",
            album = "Suite",
            durationMs = 180_000L,
            contentUri = "file:///music/ref.flac",
            sampleRateHz = sampleRate,
            channelCount = 2
        )
        playbackController.loadTrack(track)
        playbackController.setPlaybackParameters(speed = 1.25f, pitch = 0.95f)

        val eqState = EqualizerState(
            enabled = true,
            topology = EqualizerTopology.PARAMETRIC,
            preampDb = -2.0f,
            bassDb = 3.0f,
            parametricBands = listOf(
                ParametricEqBand(
                    id = "cut_1k",
                    enabled = true,
                    frequencyHz = 1000f,
                    gainDb = -6.0f,
                    qFactor = 2.0f,
                    filterType = ParametricFilterType.PEAKING,
                    channel = EqChannelAssignment.STEREO_LINKED
                )
            )
        )
        val fxState = AudioEffectsState(
            effectsMasterEnabled = true,
            outputGainDb = 1.0f,
            limiterEnabled = true,
            limiterCeilingDb = -0.5f
        )
        dspEngine.restoreEqualizerState(eqState)
        dspEngine.restoreEffectsState(fxState)

        // 1. Screen ON: visualizer tap active
        dspEngine.visualizerTapAudioProcessor.tapEnabled = true
        val frames = 2048
        dspEngine.eqAudioProcessor.queueInput(makeStereoFloatBuffer(frames, sampleRate, 1000.0, 0.5))
        dspEngine.effectsAudioProcessor.queueInput(dspEngine.eqAudioProcessor.getOutput())
        dspEngine.visualizerTapAudioProcessor.queueInput(dspEngine.effectsAudioProcessor.getOutput())
        val onOut = dspEngine.visualizerTapAudioProcessor.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(frames * 2 * 4, onOut.remaining())
        assertTrue("Expected spectrum submissions while screen is ON", sink.submittedChunks > 0)

        // 2. Screen OFF: UI pauses visualizer tap, playback & DSP continue unaffected
        dspEngine.visualizerTapAudioProcessor.tapEnabled = false
        val chunksAtScreenOff = sink.submittedChunks
        var bgRmsSq = 0.0
        var bgCount = 0
        repeat(4) {
            dspEngine.eqAudioProcessor.queueInput(makeStereoFloatBuffer(frames, sampleRate, 1000.0, 0.5))
            dspEngine.effectsAudioProcessor.queueInput(dspEngine.eqAudioProcessor.getOutput())
            dspEngine.visualizerTapAudioProcessor.queueInput(dspEngine.effectsAudioProcessor.getOutput())
            val out = dspEngine.visualizerTapAudioProcessor.getOutput().order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(frames * 2 * 4, out.remaining())
            while (out.remaining() >= 4) {
                val sample = out.float
                assertTrue("Audio sample must remain finite during screen-off", sample.isFinite())
                if (bgCount >= frames) {
                    bgRmsSq += sample * sample
                }
                bgCount++
            }
        }
        assertEquals(
            "No background visualizer FFT forwarding should occur while tap is disabled",
            chunksAtScreenOff,
            sink.submittedChunks
        )
        val bgRms = sqrt(bgRmsSq / (bgCount - frames))
        assertTrue("EQ and Effects DSP must remain active during screen-off (measured RMS=$bgRms)", bgRms < 0.22)
        assertEquals(1.25f, playbackController.playbackState.value.playbackSpeed, 1e-6f)
        assertEquals(0.95f, playbackController.playbackState.value.playbackPitch, 1e-6f)
        assertEquals(eqState.copy(isDspEngineActive = dspEngine.isNativeDspAttached), dspEngine.equalizerState.value)

        // 3. Screen ON again: visualizer tap resumes seamlessly without changing speed/EQ
        dspEngine.visualizerTapAudioProcessor.tapEnabled = true
        dspEngine.eqAudioProcessor.queueInput(makeStereoFloatBuffer(frames, sampleRate, 440.0, 0.5))
        dspEngine.effectsAudioProcessor.queueInput(dspEngine.eqAudioProcessor.getOutput())
        dspEngine.visualizerTapAudioProcessor.queueInput(dspEngine.effectsAudioProcessor.getOutput())
        val resumedOut = dspEngine.visualizerTapAudioProcessor.getOutput()
        assertEquals(frames * 2 * 4, resumedOut.remaining())
        assertTrue("Visualizer tap must resume cleanly after screen-on", sink.submittedChunks > chunksAtScreenOff)
        assertEquals(1.25f, playbackController.playbackState.value.playbackSpeed, 1e-6f)
        assertEquals(0.95f, playbackController.playbackState.value.playbackPitch, 1e-6f)
        assertEquals(eqState.copy(isDspEngineActive = dspEngine.isNativeDspAttached), dspEngine.equalizerState.value)
    }

    @Test
    fun visualizerEngineSkipsBackgroundPcmAnalysisWhenDisabledAndNoSpectrumConsumerActive() = runBlocking {
        val engine = AuralisVisualizerEngine()
        engine.setEnabled(false)
        engine.spectrumConsumerActive = false

        val samples = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE * 2) { idx ->
            (0.6 * sin(2.0 * PI * 440.0 * (idx / 2) / 48000.0)).toFloat()
        }
        engine.submitPcmFloatFrames(samples, samples.size, 48_000, 2)
        val outBands = FloatArray(32)
        val hasEnergy = engine.sampleLogSpectrumBars(outBands)
        assertFalse("Background visualizer submissions must be ignored when disabled and consumer inactive", hasEnergy)

        // Re-activating foreground spectrum consumer allows FFT analysis again
        engine.spectrumConsumerActive = true
        repeat(4) {
            engine.submitPcmFloatFrames(samples, samples.size, 48_000, 2)
        }
        assertTrue("Spectrum analysis must resume when foreground consumer reactivates", engine.sampleLogSpectrumBars(outBands))
    }

    @Test
    fun visualizerEngineSpectrumConsumerAndEnableDisableLifecycleTransitions() = runBlocking {
        val engine = AuralisVisualizerEngine()
        val floatSamples = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE * 2) { idx ->
            (0.6 * sin(2.0 * PI * 440.0 * (idx / 2) / 48000.0)).toFloat()
        }
        val shortSamples = ShortArray(AudioSpectrumAnalyzer.FFT_SIZE * 2) { idx ->
            (0.6 * 32767.0 * sin(2.0 * PI * 880.0 * (idx / 2) / 48000.0)).toInt().toShort()
        }
        val outBands = FloatArray(32)
        val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)

        // 1. Visualization enabled + active consumer
        engine.setEnabled(true)
        engine.spectrumConsumerActive = true
        repeat(4) {
            engine.submitPcmFloatFrames(floatSamples, floatSamples.size, 48_000, 2)
        }
        assertTrue("Active visualizer + consumer must analyze spectrum bars", engine.sampleLogSpectrumBars(outBands))
        assertTrue(
            "Active visualizer must produce valid frame analysis",
            engine.spectrumAnalyzer.analyzeFrame(1.0f, 1.0f, waveL, waveR).isActiveSignal
        )

        // 2. Visualization disabled + active consumer keeps consumer-driven spectrum analysis active
        engine.setEnabled(false)
        repeat(4) {
            engine.submitPcmFloatFrames(floatSamples, floatSamples.size, 48_000, 2)
        }
        assertTrue(
            "Active spectrum consumer must continue receiving analysis when visualizer is disabled",
            engine.sampleLogSpectrumBars(outBands)
        )
        assertTrue(outBands.any { it > 0.05f })

        // 3. Final consumer unregistering while disabled stops analysis and ignores further PCM
        engine.spectrumConsumerActive = false
        engine.submitPcmFloatFrames(floatSamples, floatSamples.size, 48_000, 2)
        assertFalse(
            "Spectrum analysis must stop once final consumer unregisters while disabled",
            engine.sampleLogSpectrumBars(outBands)
        )
        assertTrue(outBands.all { it == 0f })

        // 4. Consumer registration after analysis has stopped cleanly resumes FFT analysis
        engine.spectrumConsumerActive = true
        repeat(4) {
            engine.submitPcmFrames(shortSamples, shortSamples.size, 48_000, 2)
        }
        assertTrue(
            "Registering consumer after analysis stopped must resume spectrum analysis",
            engine.sampleLogSpectrumBars(outBands)
        )
        engine.spectrumConsumerActive = false

        // 5. Repeated enable/disable transitions leave no stale flags or missed resets
        repeat(3) { cycle ->
            engine.setEnabled(true)
            repeat(4) {
                if (cycle % 2 == 0) {
                    engine.submitPcmFloatFrames(floatSamples, floatSamples.size, 48_000, 2)
                } else {
                    engine.submitPcmFrames(shortSamples, shortSamples.size, 48_000, 2)
                }
            }
            assertTrue("Cycle $cycle enabled state should produce spectrum energy", engine.sampleLogSpectrumBars(outBands))

            engine.setEnabled(false)
            engine.submitPcmFloatFrames(floatSamples, floatSamples.size, 48_000, 2)
            assertFalse(
                "Cycle $cycle disabled state with no consumer must skip background PCM analysis",
                engine.sampleLogSpectrumBars(outBands)
            )
            assertFalse(
                "Cycle $cycle disabled frame analysis must be inactive",
                engine.spectrumAnalyzer.analyzeFrame(1.0f, 1.0f, waveL, waveR).isActiveSignal
            )
        }
    }

    @Test
    fun visualizerTapAndEngineCoordinateForegroundBackgroundAndFinalConsumerTransitions() = runBlocking {
        val engine = AuralisVisualizerEngine()
        val dspEngine = FoundationDspEngine(
            spectrumAnalyzer = engine.spectrumAnalyzer,
            spectrumSink = engine
        )
        val sampleRate = 48_000
        val format = AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT)
        dspEngine.getAudioProcessors().forEach {
            it.configure(format)
            it.flush()
        }
        dspEngine.restoreEqualizerState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.GRAPHIC,
                preampDb = -1.0f
            )
        )
        dspEngine.restoreEffectsState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                limiterEnabled = true,
                limiterCeilingDb = -0.5f
            )
        )

        val frames = AudioSpectrumAnalyzer.FFT_SIZE
        val outBands = FloatArray(32)

        fun pumpAudioThroughDspChain(): Int {
            dspEngine.eqAudioProcessor.queueInput(makeStereoFloatBuffer(frames, sampleRate, 440.0, 0.5))
            dspEngine.effectsAudioProcessor.queueInput(dspEngine.eqAudioProcessor.getOutput())
            dspEngine.visualizerTapAudioProcessor.queueInput(dspEngine.effectsAudioProcessor.getOutput())
            val out = dspEngine.visualizerTapAudioProcessor.getOutput()
            return out.remaining()
        }

        // Foreground + visualizer disabled + active consumer -> tap active, DSP & consumer work
        engine.setEnabled(false)
        engine.spectrumConsumerActive = true
        dspEngine.visualizerTapAudioProcessor.tapEnabled = true
        repeat(4) {
            assertEquals(frames * 2 * 4, pumpAudioThroughDspChain())
        }
        assertTrue("Active foreground consumer should receive spectrum through DSP chain", engine.sampleLogSpectrumBars(outBands))

        // Transition to background -> tap disabled, consumer inactive, DSP continues uninterrupted
        engine.spectrumConsumerActive = false
        dspEngine.visualizerTapAudioProcessor.tapEnabled = false
        repeat(4) {
            assertEquals(frames * 2 * 4, pumpAudioThroughDspChain())
        }
        assertFalse("Background state with disabled visualizer must skip analysis", engine.sampleLogSpectrumBars(outBands))

        // Return to foreground with active consumer -> tap re-enabled, spectrum resumes cleanly
        engine.spectrumConsumerActive = true
        dspEngine.visualizerTapAudioProcessor.tapEnabled = true
        repeat(4) {
            assertEquals(frames * 2 * 4, pumpAudioThroughDspChain())
        }
        assertTrue("Returning to foreground with consumer must resume analysis", engine.sampleLogSpectrumBars(outBands))

        // Final consumer unregisters while visualizer remains disabled -> tap disabled, analysis stops
        engine.spectrumConsumerActive = false
        dspEngine.visualizerTapAudioProcessor.tapEnabled = false
        assertEquals(frames * 2 * 4, pumpAudioThroughDspChain())
        assertFalse("Final consumer unregistering must stop background analysis", engine.sampleLogSpectrumBars(outBands))
    }

    @Test
    fun optimizedEffectsAndEqMaintainRealtimeThroughputInBothPcm16AndFloat() {
        val sampleRate = 48_000
        val eq = AuralisEqAudioProcessor()
        val fx = AuralisEffectsAudioProcessor()
        val tap = AuralisVisualizerTapAudioProcessor(object : AudioSpectrumSink {
            override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) = Unit
            override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) = Unit
        })

        // Verify 16-bit adaptive headroom O(1) monotonic deque behavior
        val fmt16 = AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT)
        eq.configure(fmt16)
        fx.configure(fmt16)
        tap.configure(fmt16)
        tap.tapEnabled = false

        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.GRAPHIC,
                preampDb = 6.0f,
                graphicBands = EqualizerState.defaultTenBandGraphicEq().map {
                    it.copy(gainDb = 12.0f, enabled = true)
                }
            )
        )
        fx.updateState(AudioEffectsState(effectsMasterEnabled = false, limiterEnabled = true))
        eq.flush()
        fx.flush()
        tap.flush()

        eq.queueInput(makeStereoPcm16Buffer(4096, sampleRate, 1000.0, 0.85))
        fx.queueInput(eq.getOutput())
        tap.queueInput(fx.getOutput())
        val out16 = tap.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        var maxSample16 = 0
        while (out16.remaining() >= 2) {
            maxSample16 = maxOf(maxSample16, abs(out16.short.toInt()))
        }
        assertTrue("16-bit EQ+Effects O(1) limiter must prevent hard-clipping", maxSample16 < 32760)
        assertTrue("16-bit adaptive headroom must engage under heavy boost", eq.getDiagnostics().headroomGainReductionDb > 1.0f)

        // Verify 32-bit float sustained streaming throughput (2 seconds = 96,000 stereo frames)
        val fmtFloat = AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT)
        eq.configure(fmtFloat)
        fx.configure(fmtFloat)
        tap.configure(fmtFloat)
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.GRAPHIC,
                graphicBands = EqualizerState.defaultTenBandGraphicEq().mapIndexed { idx, band ->
                    band.copy(gainDb = if (idx == 2 || idx == 6) 4.0f else 0f, enabled = true)
                }
            )
        )
        fx.updateState(AudioEffectsState(effectsMasterEnabled = false, limiterEnabled = true))
        eq.flush()
        fx.flush()
        tap.flush()

        val chunkFrames = 1024
        val iterations = 96
        val template = makeStereoFloatBuffer(chunkFrames, sampleRate, 440.0, 0.75)

        val startNs = System.nanoTime()
        repeat(iterations) {
            template.rewind()
            eq.queueInput(template)
            fx.queueInput(eq.getOutput())
            tap.queueInput(fx.getOutput())
            val out = tap.getOutput()
            assertEquals(chunkFrames * 2 * 4, out.remaining())
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        assertTrue("2s audio DSP throughput took too long: $elapsedMs ms", elapsedMs < 1000.0)
    }
}
