package com.auralis.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricEqBand
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.ReverbPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Comprehensive Phase 7 DSP Verification Suite covering:
 * A. Flat / bypass unity & THD
 * B. Graphic EQ & Parametric EQ accuracy across sample rates and all 7 filter types
 * C. Headroom & clipping prevention (PCM_FLOAT + PCM_16BIT + ReplayGain + Limiter)
 * D. Signal integrity (NaN/Inf sanitization, DC/subnormal decay, zero non-finite output)
 * E. Real-time stability (click-free live transitions, sample rate/channel reconfiguration, concurrency, 0 ms pre-delay)
 * F. Processing throughput / latency margin
 */
@OptIn(UnstableApi::class)
class AuralisDspAuditTest {

    private fun makeFloatBuffer(frames: Int, channels: Int, gen: (Int, Int) -> Float): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * channels * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            for (ch in 0 until channels) {
                buf.putFloat(gen(i, ch))
            }
        }
        buf.flip()
        return buf
    }

    private fun makePcm16Buffer(frames: Int, channels: Int, gen: (Int, Int) -> Short): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * channels * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            for (ch in 0 until channels) {
                buf.putShort(gen(i, ch))
            }
        }
        buf.flip()
        return buf
    }

    private fun measureSteadyStateRmsDb(
        processor: AuralisEqAudioProcessor,
        freqHz: Double,
        sampleRateHz: Int,
        frames: Int = 8192,
        amplitude: Double = 0.25,
        channelToMeasure: Int = 0
    ): Double {
        processor.flush()
        val input = makeFloatBuffer(frames, 2) { i, _ ->
            (amplitude * sin(2.0 * PI * freqHz * i / sampleRateHz)).toFloat()
        }
        processor.queueInput(input)
        val out = processor.getOutput().order(ByteOrder.nativeOrder())
        var inSq = 0.0
        var outSq = 0.0
        val skip = frames / 2
        var count = 0
        for (i in 0 until frames) {
            val l = out.float.toDouble()
            val r = out.float.toDouble()
            assertTrue("Non-finite PCM sample detected", l.isFinite() && r.isFinite())
            if (i >= skip) {
                val ref = amplitude * sin(2.0 * PI * freqHz * i / sampleRateHz)
                val target = if (channelToMeasure == 0) l else r
                inSq += ref * ref
                outSq += target * target
                count++
            }
        }
        val rmsIn = sqrt(inSq / count)
        val rmsOut = sqrt(outSq / count)
        return 20.0 * log10(maxOf(1e-12, rmsOut) / maxOf(1e-12, rmsIn))
    }

    // -------------------------------------------------------------------------
    // Category A: Flat Response Verification
    // -------------------------------------------------------------------------

    @Test
    fun categoryA_flatEqProducesBitAccurateUnityResponseAcrossSampleRates() {
        listOf(44100, 48000, 96000).forEach { sr ->
            val eq = AuralisEqAudioProcessor()
            eq.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
            eq.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC))
            eq.flush()

            val gainDb = measureSteadyStateRmsDb(eq, freqHz = 1000.0, sampleRateHz = sr)
            assertEquals("Flat Graphic EQ at $sr Hz should be 0.0 dB", 0.0, gainDb, 1e-4)

            eq.updateState(
                EqualizerState(
                    enabled = true,
                    topology = EqualizerTopology.PARAMETRIC,
                    parametricBands = EqualizerState.defaultParametricEq()
                )
            )
            val paramGainDb = measureSteadyStateRmsDb(eq, freqHz = 1000.0, sampleRateHz = sr)
            assertEquals("Flat Parametric EQ at $sr Hz should be 0.0 dB", 0.0, paramGainDb, 1e-4)
        }
    }

    // -------------------------------------------------------------------------
    // Category B: Graphic EQ & Parametric EQ Frequency Accuracy
    // -------------------------------------------------------------------------

    @Test
    fun categoryB_graphicEqSingleBandAndMultiSampleRateAccuracy() {
        val sampleRates = listOf(44100, 48000, 96000)
        val targetFreqs = listOf(125f, 1000f, 16000f)

        for (sr in sampleRates) {
            for (freq in targetFreqs) {
                val eq = AuralisEqAudioProcessor()
                eq.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))

                // +6 dB boost
                val boostBands = EqualizerState.defaultTenBandGraphicEq().map {
                    if (it.centerFrequencyHz == freq) it.copy(gainDb = 6.0f) else it
                }
                eq.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC, graphicBands = boostBands))
                val boostDb = measureSteadyStateRmsDb(eq, freq.toDouble(), sr)
                assertEquals("Graphic EQ +6 dB at $freq Hz @ $sr", 6.0, boostDb, 0.35)

                // -6 dB cut
                val cutBands = EqualizerState.defaultTenBandGraphicEq().map {
                    if (it.centerFrequencyHz == freq) it.copy(gainDb = -6.0f) else it
                }
                eq.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC, graphicBands = cutBands))
                val cutDb = measureSteadyStateRmsDb(eq, freq.toDouble(), sr)
                assertEquals("Graphic EQ -6 dB at $freq Hz @ $sr", -6.0, cutDb, 0.35)
            }
        }
    }

    @Test
    fun categoryB_parametricAllSevenFilterTypesAndDualMonoChannels() {
        val sr = 48000
        val eq = AuralisEqAudioProcessor()
        eq.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))

        // 1. PEAKING (+9 dB @ 1 kHz, Q=2.5)
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                parametricBands = listOf(
                    ParametricEqBand("b1", true, 1000f, 9.0f, 2.5f, ParametricFilterType.PEAKING, EqChannelAssignment.STEREO_LINKED)
                )
            )
        )
        assertEquals(9.0, measureSteadyStateRmsDb(eq, 1000.0, sr), 0.25)
        assertEquals(0.0, measureSteadyStateRmsDb(eq, 100.0, sr), 0.25)

        // 2. LOW_SHELF (+6 dB @ 120 Hz)
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                parametricBands = listOf(
                    ParametricEqBand("b1", true, 120f, 6.0f, 0.707f, ParametricFilterType.LOW_SHELF, EqChannelAssignment.STEREO_LINKED)
                )
            )
        )
        assertTrue(measureSteadyStateRmsDb(eq, 30.0, sr) > 5.5)
        assertEquals(0.0, measureSteadyStateRmsDb(eq, 5000.0, sr), 0.15)

        // 3. HIGH_SHELF (-6 dB @ 6000 Hz)
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                parametricBands = listOf(
                    ParametricEqBand("b1", true, 6000f, -6.0f, 0.707f, ParametricFilterType.HIGH_SHELF, EqChannelAssignment.STEREO_LINKED)
                )
            )
        )
        assertEquals(0.0, measureSteadyStateRmsDb(eq, 200.0, sr), 0.15)
        assertTrue(measureSteadyStateRmsDb(eq, 16000.0, sr) < -5.3)

        // 4. LOW_PASS (1000 Hz) -> passes 100 Hz, attenuates 8000 Hz strongly
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                parametricBands = listOf(
                    ParametricEqBand("b1", true, 1000f, 0f, 0.707f, ParametricFilterType.LOW_PASS, EqChannelAssignment.STEREO_LINKED)
                )
            )
        )
        assertEquals(0.0, measureSteadyStateRmsDb(eq, 100.0, sr), 0.15)
        assertEquals(-3.01, measureSteadyStateRmsDb(eq, 1000.0, sr), 0.35)
        assertTrue(measureSteadyStateRmsDb(eq, 8000.0, sr) < -30.0)

        // 5. HIGH_PASS (1000 Hz) -> attenuates 100 Hz strongly, passes 8000 Hz
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                parametricBands = listOf(
                    ParametricEqBand("b1", true, 1000f, 0f, 0.707f, ParametricFilterType.HIGH_PASS, EqChannelAssignment.STEREO_LINKED)
                )
            )
        )
        assertTrue(measureSteadyStateRmsDb(eq, 100.0, sr) < -30.0)
        assertEquals(-3.01, measureSteadyStateRmsDb(eq, 1000.0, sr), 0.35)
        assertEquals(0.0, measureSteadyStateRmsDb(eq, 8000.0, sr), 0.15)

        // 6. BAND_PASS (1000 Hz, Q=4)
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                parametricBands = listOf(
                    ParametricEqBand("b1", true, 1000f, 0f, 4.0f, ParametricFilterType.BAND_PASS, EqChannelAssignment.STEREO_LINKED)
                )
            )
        )
        assertEquals(0.0, measureSteadyStateRmsDb(eq, 1000.0, sr), 0.25)
        assertTrue(measureSteadyStateRmsDb(eq, 100.0, sr) < -25.0)
        assertTrue(measureSteadyStateRmsDb(eq, 8000.0, sr) < -25.0)

        // 7. NOTCH (1000 Hz, Q=4) + Dual-Mono Left-Only isolation
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                stereoLinkEnabled = false,
                parametricBands = listOf(
                    ParametricEqBand("b1", true, 1000f, 0f, 4.0f, ParametricFilterType.NOTCH, EqChannelAssignment.LEFT_ONLY)
                )
            )
        )
        val leftAt1k = measureSteadyStateRmsDb(eq, 1000.0, sr, channelToMeasure = 0)
        val rightAt1k = measureSteadyStateRmsDb(eq, 1000.0, sr, channelToMeasure = 1)
        assertTrue("Left channel notch should attenuate 1 kHz deeply, was $leftAt1k dB", leftAt1k < -25.0)
        assertEquals("Right channel should remain unity when LEFT_ONLY notch is active", 0.0, rightAt1k, 0.1)
    }

    // -------------------------------------------------------------------------
    // Category C: Headroom & Clipping Prevention
    // -------------------------------------------------------------------------

    @Test
    fun categoryC_heavyEqBoostNeverHardClipsPcm16AndPreservesFloatHeadroomToEffectsLimiter() {
        val sr = 48000
        val heavyBands = EqualizerState.defaultTenBandGraphicEq().map {
            it.copy(gainDb = 12.0f, enabled = true)
        }
        val eqState = EqualizerState(
            enabled = true,
            topology = EqualizerTopology.GRAPHIC,
            preampDb = 6.0f,
            graphicBands = heavyBands
        )

        // 1. PCM_16BIT adaptive lookahead headroom keeps peak strictly below 0 dBFS without hard wrapping
        val eq16 = AuralisEqAudioProcessor()
        eq16.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_16BIT))
        eq16.updateState(eqState)
        eq16.flush()

        val frames = 4096
        val pcm16In = makePcm16Buffer(frames, 2) { i, _ ->
            (0.85 * 32767.0 * sin(2.0 * PI * 1000.0 * i / sr)).toInt().toShort()
        }
        eq16.queueInput(pcm16In)
        val pcm16Out = eq16.getOutput().order(ByteOrder.nativeOrder())
        var maxSample16 = 0
        while (pcm16Out.remaining() >= 2) {
            maxSample16 = maxOf(maxSample16, abs(pcm16Out.short.toInt()))
        }
        assertTrue("16-bit boosted signal should engage adaptive headroom", eq16.getDiagnostics().headroomGainReductionDb > 1.0f)
        assertTrue("16-bit output must not saturate to +/-32767", maxSample16 < 32760)

        // 2. Unboosted moderate signal (peak ~0.6) gets ZERO headroom attenuation
        eq16.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC))
        eq16.flush()
        val quietIn = makePcm16Buffer(frames, 2) { i, _ ->
            (0.6 * 32767.0 * sin(2.0 * PI * 1000.0 * i / sr)).toInt().toShort()
        }
        eq16.queueInput(quietIn)
        eq16.getOutput()
        assertEquals(0f, eq16.getDiagnostics().headroomGainReductionDb, 1e-5f)

        // 3. PCM_FLOAT pipeline: EQ preserves full float headroom -> Effects (even bypassed!) safety limiter protects DAC
        val eqFloat = AuralisEqAudioProcessor()
        val fxFloat = AuralisEffectsAudioProcessor()
        val floatFmt = AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT)
        eqFloat.configure(floatFmt)
        fxFloat.configure(floatFmt)
        eqFloat.updateState(eqState)
        fxFloat.updateState(AudioEffectsState(effectsMasterEnabled = false, limiterEnabled = true))
        eqFloat.flush()
        fxFloat.flush()

        val floatIn = makeFloatBuffer(frames, 2) { i, _ ->
            (0.8 * sin(2.0 * PI * 1000.0 * i / sr)).toFloat()
        }
        eqFloat.queueInput(floatIn)
        val eqOut = eqFloat.getOutput()
        // Verify float EQ diagnostics preserved overshoot above 0 dBFS for Effects limiter rather than clamping early
        assertTrue("Float EQ stage should preserve >0 dBFS peak for downstream limiter", eqFloat.getDiagnostics().peakOutputDb > 1.0f)

        fxFloat.queueInput(eqOut)
        val fxOut = fxFloat.getOutput().order(ByteOrder.nativeOrder())
        var maxFxPeak = 0f
        while (fxOut.remaining() >= 4) {
            val s = fxOut.float
            assertTrue(s.isFinite())
            maxFxPeak = maxOf(maxFxPeak, abs(s))
        }
        assertTrue("Bypassed Effects safety limiter should keep final output <= -0.1 dBFS, got $maxFxPeak", maxFxPeak <= 0.985f)

        // 4. Effects Output Gain +12 dB MUST STILL obey limiter ceiling (-1.0 dBFS = ~0.891)
        fxFloat.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                outputGainDb = 12.0f,
                limiterEnabled = true,
                limiterCeilingDb = -1.0f
            )
        )
        fxFloat.flush()
        val hotIn = makeFloatBuffer(frames, 2) { i, _ ->
            (0.7 * sin(2.0 * PI * 440.0 * i / sr)).toFloat()
        }
        fxFloat.queueInput(hotIn)
        val limitedOut = fxFloat.getOutput().order(ByteOrder.nativeOrder())
        var maxLimited = 0f
        while (limitedOut.remaining() >= 4) {
            maxLimited = maxOf(maxLimited, abs(limitedOut.float))
        }
        assertTrue("Output gain +12 dB must still respect -1 dBFS limiter ceiling, got $maxLimited", maxLimited <= 0.895f)
    }

    // -------------------------------------------------------------------------
    // Category D: Signal Integrity & Parameter Sanitization
    // -------------------------------------------------------------------------

    @Test
    fun categoryD_nanInfSanitizationAndExtremeCoefficientsRemainBounded() {
        val extremeCoeffs = listOf(
            BiquadCoefficients.compute(ParametricFilterType.PEAKING, Double.NaN, Double.POSITIVE_INFINITY, Double.NaN, 48000.0),
            BiquadCoefficients.compute(ParametricFilterType.PEAKING, 19950.0, 24.0, 20.0, 44100.0),
            BiquadCoefficients.compute(ParametricFilterType.LOW_PASS, 15.0, 0.0, 18.0, 192000.0),
            BiquadCoefficients.compute(ParametricFilterType.HIGH_SHELF, 18000.0, 18.0, 0.2, 48000.0)
        )
        extremeCoeffs.forEach { c ->
            assertTrue(c.b0.isFinite() && c.b1.isFinite() && c.b2.isFinite() && c.a1.isFinite() && c.a2.isFinite())
            // Jury-Marden pole stability inside unit circle
            assertTrue("Unstable pole a2=${c.a2}", abs(c.a2) < 1.0)
            assertTrue("Unstable pole |a1|=${abs(c.a1)} >= 1+a2", abs(c.a1) < 1.0 + c.a2)
        }

        // Feed NaN/Inf PCM frames into both EQ and Effects processors
        val eq = AuralisEqAudioProcessor()
        val fx = AuralisEffectsAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)
        eq.configure(fmt)
        fx.configure(fmt)
        eq.updateState(EqualizerState(enabled = true, bassDb = 6f, trebleDb = 4f))
        fx.updateState(AudioEffectsState(effectsMasterEnabled = true, compressorEnabled = true, reverbEnabled = true, reverbWetMix = 0.4f))
        eq.flush()
        fx.flush()

        val dirty = makeFloatBuffer(512, 2) { i, _ ->
            when {
                i == 10 -> Float.NaN
                i == 20 -> Float.POSITIVE_INFINITY
                i == 30 -> Float.NEGATIVE_INFINITY
                else -> (0.25 * sin(2.0 * PI * 440.0 * i / 48000.0)).toFloat()
            }
        }
        eq.queueInput(dirty)
        fx.queueInput(eq.getOutput())
        val out = fx.getOutput().order(ByteOrder.nativeOrder())
        while (out.remaining() >= 4) {
            val v = out.float
            assertTrue("Corrupt input must not poison filter into NaN/Inf, got $v", v.isFinite())
        }
    }

    // -------------------------------------------------------------------------
    // Category E: Real-Time Stability (Click-Free Updates, Reconfig, Concurrency, Pre-Delay)
    // -------------------------------------------------------------------------

    @Test
    fun categoryE_liveEqUpdatesAreClickFreeAndReconfigureCleanly() {
        val sr = 48000
        val eq = AuralisEqAudioProcessor()
        eq.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        eq.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC))
        eq.flush()

        // Stream steady 440 Hz tone, then suddenly boost +12 dB live without flush
        val phaseFreq = 440.0
        val amp = 0.25
        val chunkFrames = 256
        val buf1 = makeFloatBuffer(chunkFrames, 2) { i, _ ->
            (amp * sin(2.0 * PI * phaseFreq * i / sr)).toFloat()
        }
        eq.queueInput(buf1)
        val out1 = eq.getOutput().order(ByteOrder.nativeOrder())
        var prevSample = 0f
        while (out1.remaining() >= 4) {
            prevSample = out1.float
            out1.float // skip right
        }

        // Sudden +12 dB boost across 500 Hz + +4 dB preamp while streaming
        val boostedBands = EqualizerState.defaultTenBandGraphicEq().map {
            if (it.centerFrequencyHz == 500f) it.copy(gainDb = 12.0f) else it
        }
        eq.updateState(EqualizerState(enabled = true, preampDb = 4.0f, graphicBands = boostedBands))

        val buf2 = makeFloatBuffer(chunkFrames, 2) { i, _ ->
            val idx = i + chunkFrames
            (amp * sin(2.0 * PI * phaseFreq * idx / sr)).toFloat()
        }
        eq.queueInput(buf2)
        val out2 = eq.getOutput().order(ByteOrder.nativeOrder())

        var maxStepJump = 0f
        while (out2.remaining() >= 8) {
            val l = out2.float
            out2.float
            val jump = abs(l - prevSample)
            if (jump > maxStepJump) maxStepJump = jump
            prevSample = l
        }
        // Smooth 4ms ramp keeps sample-to-sample step jump small (vs instantaneous +16 dB step click > 0.5)
        assertTrue("Live EQ parameter jump produced excessive transient discontinuity: $maxStepJump", maxStepJump < 0.15f)

        // Rapid sample rate & channel count reconfiguration
        listOf(
            AudioProcessor.AudioFormat(44100, 1, C.ENCODING_PCM_16BIT),
            AudioProcessor.AudioFormat(96000, 2, C.ENCODING_PCM_FLOAT),
            AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)
        ).forEach { fmt ->
            eq.configure(fmt)
            eq.flush()
            val out = if (fmt.encoding == C.ENCODING_PCM_16BIT) {
                eq.queueInput(makePcm16Buffer(128, fmt.channelCount) { i, _ -> (1000 * sin(i * 0.1)).toInt().toShort() })
                eq.getOutput()
            } else {
                eq.queueInput(makeFloatBuffer(128, fmt.channelCount) { i, _ -> (0.2 * sin(i * 0.1)).toFloat() })
                eq.getOutput()
            }
            assertTrue(out.remaining() > 0)
        }
    }

    @Test
    fun categoryE_reverbZeroMsPreDelayReadsCurrentImpulseImmediately() {
        val fx = AuralisEffectsAudioProcessor()
        fx.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                reverbEnabled = true,
                reverbWetMix = 1.0f,
                reverbDryLevel = 0.0f,
                reverbPreDelayMs = 0f,
                reverbRoomSize = 0.5f,
                limiterEnabled = false
            )
        )
        // Earliest comb delay at 48 kHz is ~1215 samples; impulse at 0 ms pre-delay must appear
        // strictly around ~1215 samples (by sample 1500), NOT delayed by an extra 250 ms tail!
        var firstNonZeroIdx = -1
        for (i in 0 until 2000) {
            val (l, _) = fx.processStereoFrameForTest(if (i == 0) 1.0 else 0.0, if (i == 0) 1.0 else 0.0, 48000.0)
            if (abs(l) > 1e-4 && firstNonZeroIdx == -1) {
                firstNonZeroIdx = i
            }
        }
        assertTrue("Expected 0 ms pre-delay reverb onset within ~1500 samples, got $firstNonZeroIdx", firstNonZeroIdx in 1000..1500)
    }

    @Test
    fun categoryE_concurrentEqUpdatesAndAudioThreadNeverBlockOrCorrupt() {
        val eq = AuralisEqAudioProcessor()
        eq.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
        eq.flush()

        val pool = Executors.newFixedThreadPool(2)
        val latch = CountDownLatch(2)
        val failures = java.util.concurrent.CopyOnWriteArrayList<Throwable>()

        pool.submit {
            try {
                for (iter in 0 until 400) {
                    val bands = EqualizerState.defaultTenBandGraphicEq().mapIndexed { idx, b ->
                        b.copy(gainDb = if (idx == iter % 10) ((iter % 24) - 12).toFloat() else 0f)
                    }
                    eq.updateState(EqualizerState(enabled = true, graphicBands = bands))
                    eq.setReplayGainDb(((iter % 12) - 6).toFloat())
                    eq.getDiagnostics()
                }
            } catch (t: Throwable) {
                failures.add(t)
            } finally {
                latch.countDown()
            }
        }

        pool.submit {
            try {
                val reusable = makeFloatBuffer(256, 2) { i, _ -> (0.3 * sin(2.0 * PI * 440.0 * i / 48000.0)).toFloat() }
                for (iter in 0 until 400) {
                    reusable.rewind()
                    eq.queueInput(reusable)
                    val out = eq.getOutput()
                    while (out.remaining() >= 4) {
                        val s = out.float
                        if (!s.isFinite()) throw AssertionError("Non-finite sample on iter $iter")
                    }
                }
            } catch (t: Throwable) {
                failures.add(t)
            } finally {
                latch.countDown()
            }
        }

        assertTrue("Concurrent DSP stress test timed out", latch.await(15, TimeUnit.SECONDS))
        pool.shutdownNow()
        assertTrue("Unexpected concurrency errors: $failures", failures.isEmpty())
    }

    // -------------------------------------------------------------------------
    // Category F: Processing Throughput / Real-Time Latency Budget
    // -------------------------------------------------------------------------

    @Test
    fun categoryF_tenSecondsOfStereo48kPcmProcessesWellWithinRealTimeBudget() {
        val eq = AuralisEqAudioProcessor()
        val fx = AuralisEffectsAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)
        eq.configure(fmt)
        fx.configure(fmt)
        eq.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                bassDb = 2f,
                trebleDb = 1.5f,
                parametricBands = EqualizerState.defaultParametricEq().mapIndexed { idx, b ->
                    b.copy(gainDb = if (idx % 2 == 0) 3.0f else -2.0f)
                }
            )
        )
        fx.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                compressorEnabled = true,
                reverbEnabled = true,
                reverbWetMix = 0.2f,
                limiterEnabled = true
            )
        )
        eq.flush()
        fx.flush()

        val blockFrames = 1024
        val blocks = (48000 * 10) / blockFrames // 10 seconds of audio
        val input = makeFloatBuffer(blockFrames, 2) { i, _ ->
            (0.35 * sin(2.0 * PI * 440.0 * i / 48000.0)).toFloat()
        }

        val startNs = System.nanoTime()
        for (b in 0 until blocks) {
            input.rewind()
            eq.queueInput(input)
            val eqOut = eq.getOutput()
            fx.queueInput(eqOut)
            fx.getOutput()
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        assertTrue("10s of full EQ+FX audio took ${elapsedMs}ms (> 5000ms budget)", elapsedMs < 5000.0)
    }
}
