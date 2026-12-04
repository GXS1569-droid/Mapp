package com.auralis.audio.visualization

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.OscilloscopeBackgroundTheme
import com.auralis.audio.domain.model.OscilloscopeChannelDisplay
import com.auralis.audio.domain.model.OscilloscopeColorPreset
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.OscilloscopeTriggerSlope
import com.auralis.audio.domain.model.OscilloscopeTriggerSource
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@OptIn(UnstableApi::class)
class OscilloscopeSystemTest {

    // -------------------------------------------------------------------------
    // Phase 1: Stereo Audio Signal Integration & Real-Time Ring Buffer Tests
    // -------------------------------------------------------------------------

    @Test
    fun stereoRingBufferPreservesExactLeftRightPhaseAndAmplitude() {
        val analyzer = AudioSpectrumAnalyzer()
        val frames = 1024
        val interleaved = FloatArray(frames * 2)
        for (i in 0 until frames) {
            interleaved[i * 2] = sin(2.0 * PI * i / 64.0).toFloat() * 0.8f
            interleaved[i * 2 + 1] = cos(2.0 * PI * i / 64.0).toFloat() * 0.4f
        }

        analyzer.submitFloatPcm(interleaved, interleaved.size, sampleRateHz = 48000, channelCount = 2)

        val outL = FloatArray(frames)
        val outR = FloatArray(frames)
        val meta = StereoSnapshotMeta()
        val read = analyzer.readLatestStereoWindow(frames, outL, outR, meta)

        assertEquals(frames, read)
        assertTrue(meta.isActiveSignal)
        assertEquals(48000, meta.sampleRateHz)
        for (i in 0 until frames) {
            assertEquals(interleaved[i * 2], outL[i], 1e-5f)
            assertEquals(interleaved[i * 2 + 1], outR[i], 1e-5f)
        }
    }

    @Test
    fun monoInputDuplicatesCleanlyAcrossLeftAndRightChannels() {
        val analyzer = AudioSpectrumAnalyzer()
        val mono = ShortArray(256) { i -> ((sin(2.0 * PI * i / 32.0) * 16384.0).toInt()).toShort() }
        analyzer.submitShortPcm(mono, mono.size, sampleRateHz = 44100, channelCount = 1)

        val outL = FloatArray(256)
        val outR = FloatArray(256)
        val meta = StereoSnapshotMeta()
        val read = analyzer.readLatestStereoWindow(256, outL, outR, meta)

        assertEquals(256, read)
        assertEquals(44100, meta.sampleRateHz)
        for (i in 0 until 256) {
            assertEquals(outL[i], outR[i], 1e-6f)
        }
    }

    @Test
    fun ringBufferWrapAroundAndNonFiniteSanitizationAreSafe() {
        val analyzer = AudioSpectrumAnalyzer()
        val chunk = FloatArray(4096 * 2)
        for (i in chunk.indices) {
            chunk[i] = if (i % 2 == 0) 0.25f else -0.50f
        }
        // Push more than RING_SIZE (131072) frames to force multiple wrap-arounds
        repeat(40) {
            analyzer.submitFloatPcm(chunk, chunk.size, 48000, 2)
        }

        val bad = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 0.75f)
        analyzer.submitFloatPcm(bad, bad.size, 48000, 2)

        val outL = FloatArray(4)
        val outR = FloatArray(4)
        val meta = StereoSnapshotMeta()
        val read = analyzer.readLatestStereoWindow(2, outL, outR, meta)
        assertEquals(2, read)
        assertEquals(0f, outL[0], 1e-6f)
        assertEquals(0f, outR[0], 1e-6f)
        assertEquals(0f, outL[1], 1e-6f)
        assertEquals(0.75f, outR[1], 1e-6f)
    }

    @Test
    fun deltaReaderProvidesOneSampleContinuityAndResetsOnDiscontinuity() {
        val analyzer = AudioSpectrumAnalyzer()
        val batch1 = FloatArray(100 * 2) { i -> (i / 2) * 0.005f }
        analyzer.submitFloatPcm(batch1, batch1.size, 48000, 2)

        val outL = FloatArray(512)
        val outR = FloatArray(512)
        val meta = StereoSnapshotMeta()

        val firstRead = analyzer.readStereoDeltaWindow(-1L, -1, 512, 100, outL, outR, meta)
        assertEquals(100, firstRead)
        assertFalse(meta.hasContinuityOverlap)
        val end1 = meta.endFrameIndex
        val epoch1 = meta.streamEpoch

        val batch2 = FloatArray(50 * 2) { i -> 0.5f + (i / 2) * 0.005f }
        analyzer.submitFloatPcm(batch2, batch2.size, 48000, 2)

        val deltaRead = analyzer.readStereoDeltaWindow(end1, epoch1, 512, 100, outL, outR, meta)
        assertEquals(51, deltaRead) // 50 new frames + 1 overlap sample
        assertTrue(meta.hasContinuityOverlap)
        assertEquals(99 * 0.005f, outL[0], 1e-5f) // Last sample from batch1
        assertEquals(0.5f, outL[1], 1e-5f)         // First sample from batch2

        // Simulate seek / track switch discontinuity
        analyzer.onStreamDiscontinuity()
        val batch3 = FloatArray(30 * 2) { -0.25f }
        analyzer.submitFloatPcm(batch3, batch3.size, 48000, 2)

        val postSeekRead = analyzer.readStereoDeltaWindow(meta.endFrameIndex, meta.streamEpoch, 512, 100, outL, outR, meta)
        assertNotEquals(epoch1, meta.streamEpoch)
        assertFalse(meta.hasContinuityOverlap)
        assertEquals(30, postSeekRead)
        assertEquals(-0.25f, outL[0], 1e-5f)
    }

    @Test
    fun visualizerTapProcessorPreservesOutputBitIdenticallyAndSignalsFlush() {
        var sawDiscontinuity = false
        var capturedFloats = 0
        val sink = object : AudioSpectrumSink {
            override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) = Unit
            override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
                capturedFloats += interleavedSamples.size
            }
            override fun onStreamDiscontinuity() {
                sawDiscontinuity = true
            }
        }
        val tap = AuralisVisualizerTapAudioProcessor(sink)
        tap.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
        tap.flush()
        assertTrue(sawDiscontinuity)

        val input = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until 16) {
            input.putFloat(if (i % 2 == 0) 0.42f else -0.37f)
        }
        input.flip()
        tap.queueInput(input)
        val out = tap.output.order(ByteOrder.nativeOrder())
        assertEquals(16 * 4, out.remaining())
        for (i in 0 until 16) {
            val expected = if (i % 2 == 0) 0.42f else -0.37f
            assertEquals(expected, out.getFloat(), 1e-6f)
        }
        assertTrue(capturedFloats >= 16)
    }

    // -------------------------------------------------------------------------
    // Phase 2: Classic Oscilloscope (X-T) Trigger & Waveform Math
    // -------------------------------------------------------------------------

    @Test
    fun classicRisingAndFallingTriggerLockOnPeriodicSineWithSubSampleStability() {
        val processor = ClassicOscilloscopeProcessor()
        val sr = 48000
        val freq = 500.0 // 96 samples per cycle
        val total = 4096

        fun buildShiftedSine(phaseOffsetSamples: Double): Pair<FloatArray, FloatArray> {
            val l = FloatArray(total)
            val r = FloatArray(total)
            for (i in 0 until total) {
                val angle = 2.0 * PI * freq * (i + phaseOffsetSamples) / sr
                l[i] = (sin(angle) * 0.7).toFloat()
                r[i] = (cos(angle) * 0.5).toFloat()
            }
            return l to r
        }

        val (l0, r0) = buildShiftedSine(0.0)
        val (l1, r1) = buildShiftedSine(13.37)

        val out0 = ClassicTraceOutput()
        val out1 = ClassicTraceOutput()
        val settingsRising = OscilloscopeSettings(
            timebaseMsPerDiv = 1.0f, // 10ms = 480 samples = 5 cycles
            amplitudeGain = 1.0f,
            triggerLevel = 0.0f,
            triggerSlope = OscilloscopeTriggerSlope.RISING,
            triggerSource = OscilloscopeTriggerSource.LEFT,
            channelDisplay = OscilloscopeChannelDisplay.DUAL_CHANNEL
        )

        processor.process(l0, r0, total, sr, settingsRising, out0)
        processor.process(l1, r1, total, sr, settingsRising, out1)

        assertTrue(out0.triggered)
        assertTrue(out1.triggered)
        assertTrue(out0.drawSecondary)
        assertTrue("Estimated freq should be ~500 Hz, was ${out0.metrics.estimatedFreqHz}", abs(out0.metrics.estimatedFreqHz - 500f) < 12f)

        // Pre-trigger ratio = 0.20 => X = -1 + 2 * 0.20 = -0.60
        // Because of sub-sample interpolation, both phase-shifted waves must stay tightly aligned!
        var maxDiff = 0f
        for (i in 0 until out0.pointCount) {
            val diff = abs(out0.primaryY[i] - out1.primaryY[i])
            if (diff > maxDiff) maxDiff = diff
        }
        assertTrue("Triggered waveforms should lock identically despite phase shift (maxDiff=$maxDiff)", maxDiff < 0.03f)

        // Verify falling edge trigger also locks
        val outFall = ClassicTraceOutput()
        val settingsFalling = settingsRising.copy(triggerSlope = OscilloscopeTriggerSlope.FALLING)
        processor.process(l0, r0, total, sr, settingsFalling, outFall)
        assertTrue(outFall.triggered)
        // Find sample nearest trigger X (-0.60) and check slope is negative
        val trigPt = ((ClassicOscilloscopeProcessor.PRE_TRIGGER_RATIO) * (outFall.pointCount - 1)).toInt()
        assertTrue(outFall.primaryY[trigPt + 2] < outFall.primaryY[trigPt - 2])
    }

    @Test
    fun classicTriggerHysteresisPreventsFalseTriggerOnTinyJitter() {
        val processor = ClassicOscilloscopeProcessor()
        val total = 2048
        val signal = FloatArray(total)
        val right = FloatArray(total)
        // Low-level DC + tiny 0.002 jitter hovering right around 0.0
        for (i in 0 until total) {
            signal[i] = if (i % 2 == 0) 0.002f else -0.002f
        }
        val out = ClassicTraceOutput()
        processor.process(
            left = signal,
            right = right,
            availableFrames = total,
            sampleRateHz = 48000,
            settings = OscilloscopeSettings(triggerLevel = 0f),
            out = out
        )
        assertFalse("Jitter below hysteresis must not falsely lock trigger", out.triggered)
    }

    @Test
    fun classicSlowTimebaseMinMaxDecimationPreservesTransientSpikes() {
        val processor = ClassicOscilloscopeProcessor()
        val sr = 48000
        val total = 24000 // 50 ms/div * 10 divs = 500 ms = 24000 samples
        val left = FloatArray(total)
        val right = FloatArray(total)
        // Single sharp full-scale impulse in the middle
        left[12000] = 0.95f
        left[12001] = -0.90f

        val out = ClassicTraceOutput()
        processor.process(
            left = left,
            right = right,
            availableFrames = total,
            sampleRateHz = sr,
            settings = OscilloscopeSettings(
                timebaseMsPerDiv = 50.0f,
                amplitudeGain = 1.0f,
                channelDisplay = OscilloscopeChannelDisplay.LEFT_ONLY
            ),
            out = out
        )

        var maxY = 0f
        var minY = 0f
        for (i in 0 until out.pointCount) {
            if (out.primaryY[i] > maxY) maxY = out.primaryY[i]
            if (out.primaryY[i] < minY) minY = out.primaryY[i]
        }
        val expectedPos = 0.95f * ClassicOscilloscopeProcessor.VERTICAL_NDC_SCALE
        val expectedNeg = -0.90f * ClassicOscilloscopeProcessor.VERTICAL_NDC_SCALE
        assertTrue("Min-max envelope must preserve positive transient ($maxY vs $expectedPos)", maxY >= expectedPos * 0.98f)
        assertTrue("Min-max envelope must preserve negative transient ($minY vs $expectedNeg)", minY <= expectedNeg * 0.98f)
    }

    @Test
    fun classicSilenceProducesZeroedTraceWithoutErrors() {
        val processor = ClassicOscilloscopeProcessor()
        val silence = FloatArray(1024)
        val out = ClassicTraceOutput()
        processor.process(silence, silence, 1024, 48000, OscilloscopeSettings(), out)

        assertFalse(out.triggered)
        assertTrue(out.pointCount >= 2)
        for (i in 0 until out.pointCount) {
            assertEquals(0f, out.primaryY[i], 1e-6f)
        }
    }

    // -------------------------------------------------------------------------
    // Phase 3: Stereo XY (Lissajous) Vectorscope Tests
    // -------------------------------------------------------------------------

    @Test
    fun stereoXyMapsMonoToExact45DegreeLineAndQuadratureToAspectCorrectedCircle() {
        val processor = StereoXyOscilloscopeProcessor()
        val n = 256
        val monoL = FloatArray(n) { i -> sin(2.0 * PI * i / 64.0).toFloat() * 0.8f }
        val monoR = monoL.copyOf()

        val wideW = 1920
        val wideH = 1080
        val outMono = StereoXyTraceOutput()
        processor.process(
            left = monoL,
            right = monoR,
            frameCount = n,
            sampleRateHz = 48000,
            viewportWidth = wideW,
            viewportHeight = wideH,
            settings = OscilloscopeSettings(xyGain = 1.0f, xyRotationDeg = 0f),
            out = outMono
        )

        assertEquals(1.0f, outMono.metrics.stereoCorrelation, 1e-4f)
        for (i in 0 until outMono.pointCount) {
            // In pixel space, dxPx == dyPx for mono (exact 45-degree diagonal regardless of 16:9 aspect!)
            val pxX = outMono.xNdc[i] * (wideW / 2f)
            val pxY = outMono.yNdc[i] * (wideH / 2f)
            assertEquals(pxX, pxY, 1e-2f)
        }

        // Quadrature (90-degree phase) must draw an exact pixel circle on portrait viewport too
        val portW = 1080
        val portH = 1920
        val quadL = FloatArray(n) { i -> sin(2.0 * PI * i / 64.0).toFloat() * 0.6f }
        val quadR = FloatArray(n) { i -> cos(2.0 * PI * i / 64.0).toFloat() * 0.6f }
        val outQuad = StereoXyTraceOutput()
        processor.process(
            left = quadL,
            right = quadR,
            frameCount = n,
            sampleRateHz = 48000,
            viewportWidth = portW,
            viewportHeight = portH,
            settings = OscilloscopeSettings(xyGain = 1.0f, xyRotationDeg = 0f),
            out = outQuad
        )

        assertEquals(0f, outQuad.metrics.stereoCorrelation, 1e-2f)
        val expectedRadiusPx = 0.6f * outQuad.scaleX * (portW / 2f)
        for (i in 0 until outQuad.pointCount) {
            val pxX = outQuad.xNdc[i] * (portW / 2f)
            val pxY = outQuad.yNdc[i] * (portH / 2f)
            val rPx = hypot(pxX, pxY)
            assertEquals(expectedRadiusPx, rPx, 0.25f)
        }
    }

    @Test
    fun stereoXyHandlesInversionRotationAndCorrelationWithoutMutatingAudio() {
        val processor = StereoXyOscilloscopeProcessor()
        val l = floatArrayOf(0.5f, -0.5f, 0.5f, -0.5f)
        val r = floatArrayOf(0.5f, -0.5f, 0.5f, -0.5f)
        val lCopy = l.copyOf()
        val rCopy = r.copyOf()

        val out = StereoXyTraceOutput()
        processor.process(
            left = l,
            right = r,
            frameCount = 4,
            sampleRateHz = 48000,
            viewportWidth = 1000,
            viewportHeight = 1000,
            settings = OscilloscopeSettings(
                invertRightChannel = true,
                xyRotationDeg = 0f,
                xyGain = 1.0f
            ),
            out = out
        )

        // Source PCM arrays untouched
        assertTrue(l.contentEquals(lCopy))
        assertTrue(r.contentEquals(rCopy))
        // Right inverted -> yNdc has opposite sign to xNdc
        assertEquals(-out.xNdc[0], out.yNdc[0], 1e-5f)

        // Rotate mono (0.5, 0.5) by -45° -> lies cleanly on +X axis (y ~ 0)
        val outRot = StereoXyTraceOutput()
        processor.process(
            left = l,
            right = r,
            frameCount = 4,
            sampleRateHz = 48000,
            viewportWidth = 1000,
            viewportHeight = 1000,
            settings = OscilloscopeSettings(xyRotationDeg = -45f, xyGain = 1.0f),
            out = outRot
        )
        assertEquals(0f, outRot.yNdc[0], 1e-4f)
        assertTrue(outRot.xNdc[0] > 0.5f)
    }

    // -------------------------------------------------------------------------
    // Phase 4 & 5 & 8: Rendering Geometry, Persistence, Settings, & Engine
    // -------------------------------------------------------------------------

    @Test
    fun persistenceDecayMathAndCapsuleBuilderStayFiniteAndWithinBounds() {
        val offDecay = OscilloscopePersistenceMath.computeDecayFactor(16.67f, 0f, 0.65f)
        assertEquals(0f, offDecay, 1e-6f)

        val shortDecay = OscilloscopePersistenceMath.computeDecayFactor(16.67f, 100f, 0.5f)
        val longDecay = OscilloscopePersistenceMath.computeDecayFactor(16.67f, 900f, 0.8f)
        assertTrue(shortDecay in 0.01f..0.985f)
        assertTrue(longDecay > shortDecay)

        val verts = FloatArray(OscilloscopeCapsuleBuilder.MAX_VERTICES * OscilloscopeCapsuleBuilder.FLOATS_PER_VERTEX)
        val idxs = ShortArray(OscilloscopeCapsuleBuilder.MAX_INDICES)

        // Single point dot (silence center dot)
        val dotIndices = OscilloscopeCapsuleBuilder.buildPolylineCapsules(
            xs = floatArrayOf(0f),
            ys = floatArrayOf(0f),
            pointCount = 1,
            viewportWidth = 1080,
            viewportHeight = 800,
            traceThicknessPx = 3.0f,
            outVertices = verts,
            outIndices = idxs
        )
        assertEquals(6, dotIndices)

        // Polyline with NaN skips bad segments cleanly
        val polyIndices = OscilloscopeCapsuleBuilder.buildPolylineCapsules(
            xs = floatArrayOf(-0.5f, 0f, Float.NaN, 0.5f),
            ys = floatArrayOf(-0.5f, 0f, 0.2f, 0.5f),
            pointCount = 4,
            viewportWidth = 1080,
            viewportHeight = 800,
            traceThicknessPx = 2.4f,
            outVertices = verts,
            outIndices = idxs
        )
        assertEquals(6, polyIndices) // Only segment 0 (-0.5 -> 0.0) is valid

        // Graticule builds valid vertex pairs
        val gratVerts = FloatArray(OscilloscopeGraticuleBuilder.MAX_VERTICES * OscilloscopeGraticuleBuilder.FLOATS_PER_VERTEX)
        val classicGratCount = OscilloscopeGraticuleBuilder.buildClassicGraticule(OscilloscopeSettings(), gratVerts)
        val xyGratCount = OscilloscopeGraticuleBuilder.buildStereoXyGraticule(1200, 900, OscilloscopeSettings(), gratVerts)
        assertTrue(classicGratCount > 10 && classicGratCount % 2 == 0)
        assertTrue(xyGratCount > 10 && xyGratCount % 2 == 0)
    }

    @Test
    fun oscilloscopeSettingsSerializeDeserializeRoundtripAndSanitizesOutOfRangeValues() {
        val original = OscilloscopeSettings(
            timebaseMsPerDiv = 12.5f,
            amplitudeGain = 3.2f,
            triggerLevel = -0.35f,
            triggerSlope = OscilloscopeTriggerSlope.FALLING,
            triggerSource = OscilloscopeTriggerSource.MONO_SUM,
            channelDisplay = OscilloscopeChannelDisplay.RIGHT_ONLY,
            showTriggerMarker = false,
            xyGain = 2.75f,
            xyRotationDeg = -45f,
            invertLeftChannel = true,
            invertRightChannel = false,
            colorPreset = OscilloscopeColorPreset.CUSTOM,
            customColorArgb = 0xFFFF55AAL,
            traceThicknessPx = 4.2f,
            traceBrightness = 1.35f,
            glowIntensity = 0.82f,
            persistenceDurationMs = 640f,
            decayStrength = 0.88f,
            gridVisible = false,
            gridBrightness = 0.72f,
            centerAxesVisible = true,
            showReadouts = false,
            backgroundTheme = OscilloscopeBackgroundTheme.PHOSPHOR_SLATE
        )

        val serialized = original.serialize()
        val restored = OscilloscopeSettings.deserialize(serialized)
        assertNotNull(restored)
        assertEquals(original.sanitized(), restored)

        // Verify NaN / extreme values sanitize cleanly without crashing
        val corrupted = OscilloscopeSettings(
            timebaseMsPerDiv = Float.NaN,
            amplitudeGain = 999f,
            triggerLevel = -5f,
            xyGain = Float.NEGATIVE_INFINITY,
            xyRotationDeg = 720f,
            traceThicknessPx = 0.01f
        ).sanitized()
        assertEquals(2.0f, corrupted.timebaseMsPerDiv, 1e-5f)
        assertEquals(OscilloscopeSettings.MAX_GAIN, corrupted.amplitudeGain, 1e-5f)
        assertEquals(-0.95f, corrupted.triggerLevel, 1e-5f)
        assertEquals(1.0f, corrupted.xyGain, 1e-5f)
        assertEquals(180f, corrupted.xyRotationDeg, 1e-5f)
        assertEquals(1.0f, corrupted.traceThicknessPx, 1e-5f)
    }

    @Test
    fun engineSwitchesModesAndRestoresOscilloscopeStateWithoutError() = runBlocking {
        val engine = FoundationVisualizerEngine()
        assertEquals(VisualizationEngineMode.AURALIS_VISUAL_ENGINE, engine.visualizerState.value.visualizationMode)

        engine.setVisualizationMode(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)

        engine.setVisualizationMode(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE)
        assertEquals(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)

        val custom = OscilloscopeSettings(
            timebaseMsPerDiv = 5.0f,
            colorPreset = OscilloscopeColorPreset.AMBER,
            xyRotationDeg = 45f
        )
        engine.restoreOscilloscopeState(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE, custom)
        assertEquals(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)
        assertEquals(5.0f, engine.visualizerState.value.oscilloscopeSettings.timebaseMsPerDiv, 1e-5f)
        assertEquals(OscilloscopeColorPreset.AMBER, engine.visualizerState.value.oscilloscopeSettings.colorPreset)
    }

    @Test
    fun concurrentWriterAndReadersNeverObserveTornStereoFrames() {
        val analyzer = AudioSpectrumAnalyzer()
        val failure = AtomicReference<Throwable?>(null)
        val stopLatch = CountDownLatch(1)

        val writer = Thread {
            try {
                val chunkFrames = 1024
                val buf = FloatArray(chunkFrames * 2)
                for (iter in 0 until 240) {
                    val sr = if (iter % 2 == 0) 48000 else 96000
                    for (i in 0 until chunkFrames) {
                        val v = (((iter * chunkFrames + i) % 1000) / 1000f) * 0.8f
                        buf[i * 2] = v
                        buf[i * 2 + 1] = -0.5f * v
                    }
                    analyzer.submitFloatPcm(buf, buf.size, sr, 2)
                    if (iter == 120) {
                        analyzer.onStreamDiscontinuity()
                    }
                }
            } catch (t: Throwable) {
                failure.compareAndSet(null, t)
            } finally {
                stopLatch.countDown()
            }
        }

        val reader = Thread {
            try {
                val outL = FloatArray(4096)
                val outR = FloatArray(4096)
                val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
                val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
                val meta = StereoSnapshotMeta()
                var lastIdx = -1L
                var lastEpoch = -1
                while (stopLatch.count > 0 && failure.get() == null) {
                    val count = analyzer.readLatestStereoWindow(2048, outL, outR, meta)
                    for (i in 0 until count) {
                        val expectedR = -0.5f * outL[i]
                        if (abs(outR[i] - expectedR) > 1e-4f) {
                            throw AssertionError("Torn stereo frame at $i: L=${outL[i]} R=${outR[i]}")
                        }
                    }
                    val deltaCount = analyzer.readStereoDeltaWindow(
                        lastFrameIndex = lastIdx,
                        lastEpoch = lastEpoch,
                        maxFrames = 2048,
                        defaultSeedFrames = 512,
                        outLeft = outL,
                        outRight = outR,
                        outMeta = meta
                    )
                    lastIdx = meta.endFrameIndex
                    lastEpoch = meta.streamEpoch
                    for (i in 0 until deltaCount) {
                        val expectedR = -0.5f * outL[i]
                        if (abs(outR[i] - expectedR) > 1e-4f) {
                            throw AssertionError("Torn delta frame at $i: L=${outL[i]} R=${outR[i]}")
                        }
                    }
                    analyzer.analyzeFrame(1.0f, 1.0f, waveL, waveR)
                }
            } catch (t: Throwable) {
                failure.compareAndSet(null, t)
            }
        }

        writer.start()
        reader.start()
        assertTrue(stopLatch.await(10, TimeUnit.SECONDS))
        reader.join(2000L)
        val err = failure.get()
        assertNull("Concurrent access threw: ${err?.message}", err)
    }

    @Test
    fun oversizedAudioBufferChunkingDeliversAllFramesWithoutChangingOutput() {
        val floatCount = 12000 * 2 // 12,000 stereo frames; exceeds internal 8192-float scratch buffer
        val expectedFloats = FloatArray(floatCount) { i -> ((i % 200) - 100) / 100f }

        val chunkedFloatAnalyzer = AudioSpectrumAnalyzer()
        val floatChunkSizes = mutableListOf<Int>()
        var totalFloatsSubmitted = 0

        val shortCount = 10000 * 2 // 10,000 stereo frames; exceeds internal 8192-short scratch buffer
        val expectedShorts = ShortArray(shortCount) { i -> (((i * 173) % 30000) - 15000).toShort() }
        val chunkedShortAnalyzer = AudioSpectrumAnalyzer()
        val shortChunkSizes = mutableListOf<Int>()
        var totalShortsSubmitted = 0

        val sink = object : AudioSpectrumSink {
            override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
                shortChunkSizes += interleavedSamples.size
                totalShortsSubmitted += interleavedSamples.size
                chunkedShortAnalyzer.submitShortPcm(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
            }
            override fun submitPcmFrames(
                interleavedSamples: ShortArray,
                length: Int,
                sampleRateHz: Int,
                channelCount: Int
            ) {
                shortChunkSizes += length
                totalShortsSubmitted += length
                chunkedShortAnalyzer.submitShortPcm(interleavedSamples, length, sampleRateHz, channelCount)
            }
            override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
                floatChunkSizes += interleavedSamples.size
                totalFloatsSubmitted += interleavedSamples.size
                chunkedFloatAnalyzer.submitFloatPcm(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
            }
            override fun submitPcmFloatFrames(
                interleavedSamples: FloatArray,
                length: Int,
                sampleRateHz: Int,
                channelCount: Int
            ) {
                floatChunkSizes += length
                totalFloatsSubmitted += length
                chunkedFloatAnalyzer.submitFloatPcm(interleavedSamples, length, sampleRateHz, channelCount)
            }
        }
        val tap = AuralisVisualizerTapAudioProcessor(sink)
        tap.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
        tap.flush()

        val inputFloat = ByteBuffer.allocateDirect(floatCount * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in expectedFloats) {
            inputFloat.putFloat(v)
        }
        inputFloat.flip()
        tap.queueInput(inputFloat)
        val outFloat = tap.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(floatCount * 4, outFloat.remaining())
        for (i in 0 until floatCount) {
            assertEquals("Float output mismatch at sample $i", expectedFloats[i], outFloat.getFloat(), 1e-6f)
        }
        assertEquals(floatCount, totalFloatsSubmitted)
        assertTrue("Expected multi-chunk delivery, got $floatChunkSizes", floatChunkSizes.size >= 3)
        assertTrue("Every float chunk must align on stereo pairs", floatChunkSizes.all { it % 2 == 0 })

        // Verify chunked PCM float ring contents match single uninterrupted submission bit-for-bit
        val singleFloatAnalyzer = AudioSpectrumAnalyzer()
        singleFloatAnalyzer.submitFloatPcm(expectedFloats, expectedFloats.size, 48000, 2)
        val chunkedL = FloatArray(12000)
        val chunkedR = FloatArray(12000)
        val singleL = FloatArray(12000)
        val singleR = FloatArray(12000)
        val chunkMeta = StereoSnapshotMeta()
        val singleMeta = StereoSnapshotMeta()
        assertEquals(12000, chunkedFloatAnalyzer.readLatestStereoWindow(12000, chunkedL, chunkedR, chunkMeta))
        assertEquals(12000, singleFloatAnalyzer.readLatestStereoWindow(12000, singleL, singleR, singleMeta))
        for (f in 0 until 12000) {
            assertEquals("Stereo L mismatch after float chunking at frame $f", singleL[f], chunkedL[f], 1e-6f)
            assertEquals("Stereo R mismatch after float chunking at frame $f", singleR[f], chunkedR[f], 1e-6f)
        }

        // Verify oversized 16-bit PCM chunking as well
        tap.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        tap.flush()
        val inputShort = ByteBuffer.allocateDirect(shortCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        inputShort.asShortBuffer().put(expectedShorts)
        inputShort.limit(shortCount * 2)
        tap.queueInput(inputShort)
        val outShort = tap.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(shortCount * 2, outShort.remaining())
        for (i in 0 until shortCount) {
            assertEquals("Short output mismatch at sample $i", expectedShorts[i], outShort.getShort())
        }
        assertEquals(shortCount, totalShortsSubmitted)
        assertTrue("Expected multi-chunk 16-bit delivery, got $shortChunkSizes", shortChunkSizes.size >= 3)
        assertTrue("Every short chunk must align on stereo pairs", shortChunkSizes.all { it % 2 == 0 })

        val singleShortAnalyzer = AudioSpectrumAnalyzer()
        singleShortAnalyzer.submitShortPcm(expectedShorts, expectedShorts.size, 48000, 2)
        assertEquals(10000, chunkedShortAnalyzer.readLatestStereoWindow(10000, chunkedL, chunkedR, chunkMeta))
        assertEquals(10000, singleShortAnalyzer.readLatestStereoWindow(10000, singleL, singleR, singleMeta))
        for (f in 0 until 10000) {
            assertEquals("Stereo L mismatch after short chunking at frame $f", singleL[f], chunkedL[f], 1e-6f)
            assertEquals("Stereo R mismatch after short chunking at frame $f", singleR[f], chunkedR[f], 1e-6f)
        }
    }

    @Test
    fun classicSupportsExtremeSampleRatesAndAdaptsEffectiveTimebaseWhenBufferShort() {
        val processor = ClassicOscilloscopeProcessor()
        val out = ClassicTraceOutput()

        // 192 kHz at 50 ms/div -> 10 * 50 ms = 500 ms = 96,000 samples (fits inside 131,072 ring!)
        val srHigh = 192000
        val fullAvail = 120_000
        val highL = FloatArray(fullAvail) { i -> sin(2.0 * PI * 100.0 * i / srHigh).toFloat() * 0.5f }
        val highR = FloatArray(fullAvail)
        processor.process(
            left = highL,
            right = highR,
            availableFrames = fullAvail,
            sampleRateHz = srHigh,
            settings = OscilloscopeSettings(timebaseMsPerDiv = 50.0f),
            out = out
        )
        assertEquals(96_000, out.displaySamples)
        assertEquals(50.0f, out.effectiveTimebaseMsPerDiv, 0.05f)
        assertTrue(out.triggered)

        // Partial startup buffer (only 19,200 frames = 100 ms at 192 kHz) adapts effectiveTimebaseMsPerDiv to 10 ms/div
        processor.process(
            left = highL,
            right = highR,
            availableFrames = 19_200,
            sampleRateHz = srHigh,
            settings = OscilloscopeSettings(timebaseMsPerDiv = 50.0f),
            out = out
        )
        assertEquals(19_200, out.displaySamples)
        assertEquals(10.0f, out.effectiveTimebaseMsPerDiv, 0.05f)

        // 8 kHz at 0.2 ms/div -> 2 ms = 16 samples
        val lowL = FloatArray(256) { i -> sin(2.0 * PI * 400.0 * i / 8000.0).toFloat() * 0.6f }
        processor.process(
            left = lowL,
            right = FloatArray(256),
            availableFrames = 256,
            sampleRateHz = 8000,
            settings = OscilloscopeSettings(timebaseMsPerDiv = 0.2f),
            out = out
        )
        assertEquals(16, out.displaySamples)
        assertEquals(0.2f, out.effectiveTimebaseMsPerDiv, 0.01f)
    }

    @Test
    fun classicTriggerSupportsLowFrequencyAt192kHzRightAndMonoSourcesAndRejectsNoisyReCrossings() {
        val processor = ClassicOscilloscopeProcessor()
        val out = ClassicTraceOutput()
        val sr = 192000
        val total = 16384
        // 50 Hz sine at 192 kHz = 3840 samples/cycle (requires > 96-sample arming lookback)
        val l = FloatArray(total)
        val r = FloatArray(total) { i -> sin(2.0 * PI * 50.0 * i / sr).toFloat() * 0.7f }

        processor.process(
            left = l,
            right = r,
            availableFrames = total,
            sampleRateHz = sr,
            settings = OscilloscopeSettings(
                timebaseMsPerDiv = 2.0f,
                triggerSource = OscilloscopeTriggerSource.RIGHT,
                triggerSlope = OscilloscopeTriggerSlope.RISING
            ),
            out = out
        )
        assertTrue("50 Hz wave at 192 kHz should arm and lock trigger", out.triggered)

        // Mono sum source with L + R
        val monoR = FloatArray(total) { i -> sin(2.0 * PI * 250.0 * i / 48000.0).toFloat() * 0.6f }
        processor.process(
            left = monoR,
            right = monoR,
            availableFrames = 4096,
            sampleRateHz = 48000,
            settings = OscilloscopeSettings(
                timebaseMsPerDiv = 1.0f,
                triggerSource = OscilloscopeTriggerSource.MONO_SUM,
                channelDisplay = OscilloscopeChannelDisplay.MONO_SUM
            ),
            out = out
        )
        assertTrue(out.triggered)
        assertFalse(out.drawSecondary)

        // Shallow threshold dip above hysteresis floor (0.8 -> -0.002 -> 0.8) must not trigger false crossing
        val noisy = FloatArray(4096) { i ->
            when (i) {
                3200 -> -0.002f
                else -> 0.65f
            }
        }
        processor.process(
            left = noisy,
            right = noisy,
            availableFrames = 4096,
            sampleRateHz = 48000,
            settings = OscilloscopeSettings(timebaseMsPerDiv = 1.0f, triggerLevel = 0.0f),
            out = out
        )
        assertFalse("Shallow bounce near threshold must be rejected by hysteresis", out.triggered)
    }

    @Test
    fun stereoXyHandlesAntiPhaseSingleChannelAndViewportAspectEdgeCases() {
        val processor = StereoXyOscilloscopeProcessor()
        val n = 64
        val left = FloatArray(n) { i -> sin(2.0 * PI * i / 32.0).toFloat() * 0.7f }
        val antiRight = FloatArray(n) { i -> -left[i] }
        val zero = FloatArray(n)
        val out = StereoXyTraceOutput()

        // Anti-phase -> correlation -1.0 and yNdc == -xNdc on square viewport
        processor.process(left, antiRight, n, 48000, 1000, 1000, OscilloscopeSettings(), out)
        assertEquals(-1.0f, out.metrics.stereoCorrelation, 1e-4f)
        for (i in 0 until out.pointCount) {
            assertEquals(-out.xNdc[i], out.yNdc[i], 1e-4f)
        }

        // Left-only -> purely horizontal trace (y == 0)
        processor.process(left, zero, n, 48000, 1920, 1080, OscilloscopeSettings(), out)
        for (i in 0 until out.pointCount) {
            assertEquals(0f, out.yNdc[i], 1e-6f)
        }

        // Right-only -> purely vertical trace (x == 0)
        processor.process(zero, left, n, 48000, 1920, 1080, OscilloscopeSettings(), out)
        for (i in 0 until out.pointCount) {
            assertEquals(0f, out.xNdc[i], 1e-6f)
        }

        // Ultrawide & 0x0 viewport edge cases remain finite & clamped
        processor.process(left, antiRight, n, 48000, 0, 0, OscilloscopeSettings(xyGain = 8.0f), out)
        for (i in 0 until out.pointCount) {
            assertTrue(out.xNdc[i].isFinite() && out.yNdc[i].isFinite())
            assertTrue(out.xNdc[i] in -1.35f..1.35f)
            assertTrue(out.yNdc[i] in -1.35f..1.35f)
        }
    }

    @Test
    fun malformedDeserializationAndNonFinitePersistenceMathAreSafelyHandled() {
        assertNull(OscilloscopeSettings.deserialize(null))
        assertNull(OscilloscopeSettings.deserialize("   "))
        assertNull(OscilloscopeSettings.deserialize("no_equals_or_empty=;"))

        val parsed = OscilloscopeSettings.deserialize(
            "tb=NaN;gain=Infinity;col=NOT_A_PRESET;customCol=-9999999999999;xyRot=abc;badpair"
        )
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals(2.0f, parsed.timebaseMsPerDiv, 1e-5f)
        assertEquals(1.0f, parsed.amplitudeGain, 1e-5f)
        assertEquals(OscilloscopeColorPreset.CLASSIC_GREEN, parsed.colorPreset)
        assertTrue((parsed.effectivePrimaryArgb() ushr 24) == 0xFFL)

        val nonFiniteDecay = OscilloscopePersistenceMath.computeDecayFactor(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN)
        assertTrue(nonFiniteDecay in 0f..0.985f)
    }

    @Test
    fun productionEnginePreservesIndependentErrorStateAcrossModes() = runBlocking {
        val coordinator = VisualizerEngineErrorCoordinator()
        val analyzer = AudioSpectrumAnalyzer()
        val oscilloscopeRenderer = AuralisOscilloscopeGlRenderer(
            spectrumAnalyzer = analyzer,
            onTelemetryUpdate = {},
            onEngineError = { err -> coordinator.onOscilloscopeError(err) }
        )

        var state = VisualizerState(
            enabled = true,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.AURALIS_VISUAL_ENGINE),
            visualizationMode = VisualizationEngineMode.AURALIS_VISUAL_ENGINE
        )

        // Visual Engine fails first, then sequential oscilloscope surface init reports null (no error):
        // Oscilloscope success must NOT clear Visual Engine's active error.
        coordinator.onVisualEngineError("Visual renderer compilation failed")
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("Visual renderer compilation failed", state.lastErrorMessage)

        coordinator.onOscilloscopeError(null)
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("Visual renderer compilation failed", state.lastErrorMessage)

        // Switching to Classic or Stereo XY Oscilloscope uses Oscilloscope's healthy error slot
        oscilloscopeRenderer.mode = VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)

        oscilloscopeRenderer.mode = VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)

        // Switching back to Visual Engine preserves its stored error until Visual Engine clears it
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.AURALIS_VISUAL_ENGINE)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("Visual renderer compilation failed", state.lastErrorMessage)

        // Visual Engine recovers while Oscilloscope enters an error state; each mode reflects only its own error
        coordinator.onVisualEngineError(null)
        coordinator.onOscilloscopeError("Oscilloscope trace shader error")
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)

        state = coordinator.applyModeTransition(state, VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("Oscilloscope trace shader error", state.lastErrorMessage)

        // Verify test-safe VisualizerEngine mode switching remains functional without Android dependencies
        val engine = FoundationVisualizerEngine()
        engine.setVisualizationMode(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)
        engine.setVisualizationMode(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE)
        assertEquals(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)
        engine.setEnabled(false)
        assertFalse(engine.visualizerState.value.enabled)
        oscilloscopeRenderer.enabled = false
        assertFalse(oscilloscopeRenderer.enabled)
    }
}
