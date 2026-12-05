package com.auralis.audio.visualization

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.VisualizationDelayConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.analysis.AuralisAudioAnalyzer
import com.auralis.audio.visualization.lasershow.LaserShowAudioAnalyzer
import com.auralis.audio.visualization.lasershow.LaserShowAudioFrame
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@OptIn(UnstableApi::class)
class UniversalVisualizationDelayTest {

    private companion object {
        const val MS_TO_NS = 1_000_000L
    }

    private fun makeStereoSinePcm(
        frames: Int,
        sampleRateHz: Int,
        freqHz: Double,
        amplitude: Float
    ): FloatArray {
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val sample = (amplitude * sin(2.0 * PI * freqHz * i / sampleRateHz.toDouble())).toFloat()
            pcm[i * 2] = sample
            pcm[i * 2 + 1] = sample
        }
        return pcm
    }

    @Test
    fun defaultDelayIsZeroAndSanitizationClampsAndStepsTo5Ms() {
        assertEquals(0, VisualizationDelayConfig.MIN_DELAY_MS)
        assertEquals(1000, VisualizationDelayConfig.MAX_DELAY_MS)
        assertEquals(5, VisualizationDelayConfig.STEP_MS)
        assertEquals(0, VisualizationDelayConfig.DEFAULT_DELAY_MS)

        assertEquals(0, VisualizationDelayConfig.sanitizeDelayMs(-250))
        assertEquals(0, VisualizationDelayConfig.sanitizeDelayMs(0))
        assertEquals(0, VisualizationDelayConfig.sanitizeDelayMs(2))
        assertEquals(5, VisualizationDelayConfig.sanitizeDelayMs(3))
        assertEquals(15, VisualizationDelayConfig.sanitizeDelayMs(17))
        assertEquals(20, VisualizationDelayConfig.sanitizeDelayMs(18))
        assertEquals(250, VisualizationDelayConfig.sanitizeDelayMs(250))
        assertEquals(1000, VisualizationDelayConfig.sanitizeDelayMs(998))
        assertEquals(1000, VisualizationDelayConfig.sanitizeDelayMs(1500))
    }

    @Test
    fun delaySettingUpdatesSharedEnginesRestoresAndPreservesAcrossModes() = runBlocking {
        val engine = AuralisVisualizerEngine()
        assertEquals(0, engine.visualizerState.value.visualizationDelayMs)
        assertEquals(0, engine.spectrumAnalyzer.visualizationDelayMs)

        engine.updateDelayMs(238)
        assertEquals(240, engine.visualizerState.value.visualizationDelayMs)
        assertEquals(240, engine.spectrumAnalyzer.visualizationDelayMs)

        // Switching across visualization modes & presets preserves global delay
        engine.setVisualizationMode(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(240, engine.visualizerState.value.visualizationDelayMs)
        engine.setVisualizationMode(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE)
        assertEquals(240, engine.visualizerState.value.visualizationDelayMs)
        engine.setVisualizationMode(VisualizationEngineMode.LASER_SHOW)
        assertEquals(240, engine.visualizerState.value.visualizationDelayMs)
        engine.selectVisualization("aurora_bloom")
        assertEquals(240, engine.visualizerState.value.visualizationDelayMs)
        assertEquals(240, engine.spectrumAnalyzer.visualizationDelayMs)

        // Simulate restart / persisted settings restore
        val restoredEngine = AuralisVisualizerEngine()
        restoredEngine.restoreVisualizerSettings(
            enabled = true,
            targetFps = 60,
            quality = VisualizerQuality.HIGH,
            brightness = 1.0f,
            audioSensitivity = 1.0f,
            beatSensitivity = 1.0f,
            delayMs = 373
        )
        assertEquals(375, restoredEngine.visualizerState.value.visualizationDelayMs)
        assertEquals(375, restoredEngine.spectrumAnalyzer.visualizationDelayMs)

        // Reset restores immediate 0 ms delivery
        restoredEngine.updateDelayMs(0)
        assertEquals(0, restoredEngine.visualizerState.value.visualizationDelayMs)
        assertEquals(0, restoredEngine.spectrumAnalyzer.visualizationDelayMs)

        // FoundationVisualizerEngine also honors delay contract
        val foundation = FoundationVisualizerEngine()
        assertEquals(0, foundation.visualizerState.value.visualizationDelayMs)
        foundation.updateDelayMs(1111)
        assertEquals(1000, foundation.visualizerState.value.visualizationDelayMs)
        foundation.restoreVisualizerSettings(
            enabled = true,
            targetFps = 60,
            quality = VisualizerQuality.MEDIUM,
            brightness = 1.0f,
            audioSensitivity = 1.0f,
            beatSensitivity = 1.0f,
            delayMs = 83
        )
        assertEquals(85, foundation.visualizerState.value.visualizationDelayMs)
    }

    @Test
    fun delayedDeliveryAppliesConsistentlyAcrossAllSharedAnalyzersAndEngine() = runBlocking {
        var fakeNs = 10_000_000_000L
        val engine = AuralisVisualizerEngine(nanoTimeProvider = { fakeNs })
        val spectrum = engine.spectrumAnalyzer
        val auralisAnalyzer = AuralisAudioAnalyzer(spectrum)
        val laserAnalyzer = LaserShowAudioAnalyzer(spectrum)
        val laserSettings = LaserShowSettings(reactionSmoothness = 0.2f)

        val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val oscLeft = FloatArray(2048)
        val oscRight = FloatArray(2048)
        val oscMeta = StereoSnapshotMeta()
        val auralisSnap = AuralisAudioAnalysisSnapshot()
        val laserFrame = LaserShowAudioFrame()
        val uiBands = FloatArray(32)

        // 0 ms default delivers immediately
        val immediateTone = makeStereoSinePcm(frames = 2048, sampleRateHz = 48000, freqHz = 120.0, amplitude = 0.75f)
        engine.submitPcmFloatFrames(immediateTone, 48000, 2)
        val immediateFrame = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertTrue("Default 0 ms delay must deliver active signal immediately", immediateFrame.isActiveSignal)
        assertTrue(immediateFrame.rms > 0.2f)

        // Reset stream & enable 200 ms universal visualization delay
        spectrum.onStreamDiscontinuity()
        engine.updateDelayMs(200)

        fakeNs += 500L * MS_TO_NS
        val submitTimeNs = fakeNs
        val delayedTone = makeStereoSinePcm(frames = 2048, sampleRateHz = 48000, freqHz = 100.0, amplitude = 0.80f)
        engine.submitPcmFloatFrames(delayedTone, 48000, 2)

        // At +0 ms and +195 ms after submission, frames must NOT be released yet
        for (elapsedMs in longArrayOf(0L, 195L)) {
            fakeNs = submitTimeNs + elapsedMs * MS_TO_NS
            val f = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR)
            assertFalse("analyzeFrame must hold back signal before 200 ms elapsed ($elapsedMs ms)", f.isActiveSignal)

            val oscCount = spectrum.readLatestStereoWindow(2048, oscLeft, oscRight, oscMeta)
            assertEquals("Oscilloscope must wait until 200 ms elapsed ($elapsedMs ms)", 0, oscCount)
            assertFalse(oscMeta.isActiveSignal)

            auralisAnalyzer.analyze(auralisSnap, requestedFftSize = 1024, nowMs = elapsedMs)
            assertFalse("AuralisAudioAnalyzer must wait until 200 ms elapsed", auralisSnap.isAudioActive)

            laserAnalyzer.analyze(0.016f, laserSettings, laserFrame)
            assertFalse("LaserShowAudioAnalyzer must wait until 200 ms elapsed", laserFrame.isAudioActive)

            val barsActive = engine.sampleLogSpectrumBars(uiBands)
            assertFalse("UI spectrum bars must wait until 200 ms elapsed", barsActive)
        }

        // At +200 ms, ALL shared analyzers and engine consumers receive the delayed audio consistently
        fakeNs = submitTimeNs + 200L * MS_TO_NS
        val released = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertTrue("analyzeFrame must release signal once 200 ms elapsed", released.isActiveSignal)
        assertTrue(released.bass > 0.2f)

        val oscCount = spectrum.readLatestStereoWindow(1024, oscLeft, oscRight, oscMeta)
        assertEquals(1024, oscCount)
        assertTrue(oscMeta.isActiveSignal)

        auralisAnalyzer.analyze(auralisSnap, requestedFftSize = 1024, nowMs = 200L)
        assertTrue("AuralisAudioAnalyzer must become active at 200 ms", auralisSnap.isAudioActive)
        assertTrue(auralisSnap.bass > auralisSnap.treble)

        laserAnalyzer.analyze(0.016f, laserSettings, laserFrame)
        assertTrue("LaserShowAudioAnalyzer must become active at 200 ms", laserFrame.isAudioActive)
        assertTrue(laserFrame.bass > 0.1f)

        val barsActive = engine.sampleLogSpectrumBars(uiBands)
        assertTrue("UI spectrum bars must become active at 200 ms", barsActive)
        assertTrue(uiBands.any { it > 0.1f })
    }

    @Test
    fun chronologicalOrderPreservedAndAudioPlaybackTapIsNeverDelayed() = runBlocking {
        var fakeNs = 5_000_000_000L
        val engine = AuralisVisualizerEngine(nanoTimeProvider = { fakeNs })
        val spectrum = engine.spectrumAnalyzer
        engine.updateDelayMs(200)

        val tap = AuralisVisualizerTapAudioProcessor(engine)
        tap.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
        tap.flush()

        // Submit Chunk A (100 Hz bass) at t = 0 ms through the Media3 AudioProcessor tap
        // and verify ExoPlayer audio output passes synchronously and bit-identically!
        val chunkA = makeStereoSinePcm(frames = 2048, sampleRateHz = 48000, freqHz = 100.0, amplitude = 0.70f)
        val inputBuf = ByteBuffer.allocateDirect(chunkA.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (s in chunkA) inputBuf.putFloat(s)
        inputBuf.flip()

        tap.queueInput(inputBuf)
        val outputBuf = tap.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("Audio playback PCM length must be completely unaffected by vis delay", chunkA.size * 4, outputBuf.remaining())
        for (idx in chunkA.indices) {
            assertEquals("Audio playback PCM must be bit-identical immediately", chunkA[idx], outputBuf.float, 0f)
        }

        // Submit Chunk B (7500 Hz treble) at t = 100 ms
        fakeNs += 100L * MS_TO_NS
        val chunkB = makeStereoSinePcm(frames = 2048, sampleRateHz = 48000, freqHz = 7500.0, amplitude = 0.75f)
        engine.submitPcmFloatFrames(chunkB, 48000, 2)

        // Submit Chunk C (120 Hz bass) at t = 200 ms
        fakeNs += 100L * MS_TO_NS
        val chunkC = makeStereoSinePcm(frames = 2048, sampleRateHz = 48000, freqHz = 120.0, amplitude = 0.65f)
        engine.submitPcmFloatFrames(chunkC, 48000, 2)

        val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val meta = StereoSnapshotMeta()
        val deltaL = FloatArray(4096)
        val deltaR = FloatArray(4096)

        // At t = 200 ms, delayed target sees Chunk A (endFrame == 2048, bass-heavy)
        val frameAt200 = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertTrue(frameAt200.isActiveSignal)
        assertTrue("t=200ms should present Chunk A (bass=${frameAt200.bass}, treb=${frameAt200.treb})", frameAt200.bass > frameAt200.treb)

        val d1 = spectrum.readStereoDeltaWindow(-1L, -1, 4096, 1024, deltaL, deltaR, meta)
        assertEquals(1024, d1)
        assertEquals(2048L, meta.endFrameIndex)
        val lastEnd1 = meta.endFrameIndex
        val lastEpoch1 = meta.streamEpoch

        // At t = 300 ms, delayed target advances monotonically to Chunk B (endFrame == 4096, treble-heavy)
        fakeNs += 100L * MS_TO_NS
        val frameAt300 = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertTrue(frameAt300.isActiveSignal)
        // Frequency-band outputs are intentionally smoothed and may lag a sudden tone change.
        // Verify the actual delayed PCM window instead: it must be the tail of Chunk B, not A or C.
        for (i in waveL.indices) {
            val expectedChunkBIndex = (chunkB.size / 2 - waveL.size + i) * 2
            assertEquals(
                "t=300ms must expose Chunk B PCM in chronological order at sample $i",
                chunkB[expectedChunkBIndex],
                waveL[i],
                0.00001f
            )
        }

        val d2 = spectrum.readStereoDeltaWindow(lastEnd1, lastEpoch1, 4096, 1024, deltaL, deltaR, meta)
        assertEquals("Delta window must include 2048 new frames + 1 overlap sample", 2049, d2)
        assertTrue(meta.hasContinuityOverlap)
        assertEquals(4096L, meta.endFrameIndex)

        // Rapidly jump delay down (200 -> 50 -> 400 -> 0 ms): remains safe, finite, never skips backwards into crash
        engine.updateDelayMs(50)
        val dJumpDown = spectrum.readStereoDeltaWindow(meta.endFrameIndex, meta.streamEpoch, 4096, 1024, deltaL, deltaR, meta)
        assertTrue(dJumpDown >= 0)

        engine.updateDelayMs(400)
        val dJumpUp = spectrum.readStereoDeltaWindow(meta.endFrameIndex, meta.streamEpoch, 4096, 1024, deltaL, deltaR, meta)
        assertTrue(dJumpUp >= 0)

        engine.updateDelayMs(0)
        val latestImmediate = spectrum.readLatestStereoWindow(1024, deltaL, deltaR, meta)
        assertEquals(1024, latestImmediate)
        assertEquals(6144L, meta.endFrameIndex)
    }

    @Test
    fun pauseResumeSeekAndSustained192kHzStreamingAtMaxDelayRemainReliable() = runBlocking {
        var fakeNs = 1_000_000_000L
        val spectrum = AudioSpectrumAnalyzer(nanoTimeProvider = { fakeNs })
        spectrum.updateDelayMs(200)

        val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val chunk = makeStereoSinePcm(frames = 2048, sampleRateHz = 48000, freqHz = 220.0, amplitude = 0.7f)

        // Stream at t = 0 ms and t = 50 ms, then pause (stop submitting)
        spectrum.submitFloatPcm(chunk, chunk.size, 48000, 2)
        fakeNs += 50L * MS_TO_NS
        spectrum.submitFloatPcm(chunk, chunk.size, 48000, 2)

        // At t = 250 ms (200 ms after last submission), delayed audio is still draining smoothly
        fakeNs = 1_000_000_000L + 250L * MS_TO_NS
        val duringDrain = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR, staleTimeoutMs = 220L)
        assertTrue("Buffered delayed frames must finish rendering up to +delayMs after pause", duringDrain.isActiveSignal)

        // Past +delayMs + staleTimeoutMs (t = 250 + 260 = 510 ms), signal becomes inactive & decays cleanly
        fakeNs = 1_000_000_000L + 510L * MS_TO_NS
        val afterDrain = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR, staleTimeoutMs = 220L)
        assertFalse("Delayed output must transition to silent decay after buffered tail drains", afterDrain.isActiveSignal)

        // Discontinuity (seek / track switch) quarantines pre-seek frames cleanly
        spectrum.onStreamDiscontinuity()
        fakeNs += 100L * MS_TO_NS
        val seekSubmitNs = fakeNs
        val postSeekChunk = makeStereoSinePcm(frames = 2048, sampleRateHz = 48000, freqHz = 4000.0, amplitude = 0.8f)
        spectrum.submitFloatPcm(postSeekChunk, postSeekChunk.size, 48000, 2)

        val preDelaySeek = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertFalse("Post-seek chunk must wait for full 200 ms visualization delay", preDelaySeek.isActiveSignal)

        fakeNs = seekSubmitNs + 200L * MS_TO_NS
        val postDelaySeek = spectrum.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertTrue(postDelaySeek.isActiveSignal)
        assertTrue(postDelaySeek.treb > postDelaySeek.bass)

        // Sustained 192 kHz streaming at maximum 1000 ms delay (1.2 seconds total -> 230,400 frames)
        spectrum.onStreamDiscontinuity()
        spectrum.updateDelayMs(1000)
        val sr192 = 192_000
        val framesPer20Ms = 3840 // 192000 * 0.02
        val chunk192 = makeStereoSinePcm(frames = framesPer20Ms, sampleRateHz = sr192, freqHz = 440.0, amplitude = 0.6f)
        val base192Ns = fakeNs + 1000L * MS_TO_NS
        for (step in 0 until 60) {
            fakeNs = base192Ns + step * 20L * MS_TO_NS
            spectrum.submitFloatPcm(chunk192, chunk192.size, sr192, 2)
        }
        // At 60th step (t = +1180 ms), target time is +180 ms -> chunk #9 was submitted at +180 ms
        val maxDelayOutL = FloatArray(2048)
        val maxDelayOutR = FloatArray(2048)
        val meta192 = StereoSnapshotMeta()
        val count192 = spectrum.readLatestStereoWindow(2048, maxDelayOutL, maxDelayOutR, meta192)
        assertEquals(2048, count192)
        assertEquals(sr192, meta192.sampleRateHz)
        assertTrue(meta192.isActiveSignal)
        assertTrue(abs(maxDelayOutL.maxOf { abs(it) }) > 0.3f)
    }
}
