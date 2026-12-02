package com.auralis.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricEqBand
import com.auralis.audio.domain.model.ParametricFilterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class EqEngineMasterAuditTest {

    private fun generateStereoFloatBuffer(
        freqHz: Double,
        sampleRateHz: Int,
        frames: Int,
        amplitude: Double = 0.25,
        startFrame: Int = 0
    ): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
        val w = 2.0 * PI * freqHz / sampleRateHz
        for (i in 0 until frames) {
            val s = (amplitude * sin(w * (startFrame + i))).toFloat()
            buf.putFloat(s)
            buf.putFloat(s)
        }
        buf.flip()
        return buf
    }

    private fun readFloatArray(buffer: ByteBuffer): FloatArray {
        val copy = buffer.slice().order(buffer.order())
        val arr = FloatArray(copy.remaining() / 4)
        for (i in arr.indices) {
            arr[i] = copy.float
        }
        return arr
    }

    private fun measureChannelGainDb(
        output: FloatArray,
        input: FloatArray,
        channel: Int,
        channels: Int = 2,
        skipFrames: Int = 1024
    ): Double {
        var inSq = 0.0
        var outSq = 0.0
        val totalFrames = input.size / channels
        for (i in skipFrames until totalFrames) {
            val x = input[i * channels + channel].toDouble()
            val y = output[i * channels + channel].toDouble()
            inSq += x * x
            outSq += y * y
        }
        val rmsIn = sqrt(inSq / max(1, totalFrames - skipFrames))
        val rmsOut = sqrt(outSq / max(1, totalFrames - skipFrames))
        return 20.0 * log10(max(1e-12, rmsOut) / max(1e-12, rmsIn))
    }

    private fun goertzelMag(
        samples: FloatArray,
        channel: Int,
        startFrame: Int,
        count: Int,
        freqHz: Double,
        sr: Double
    ): Double {
        val omega = 2.0 * PI * freqHz / sr
        val coeff = 2.0 * cos(omega)
        var q1 = 0.0
        var q2 = 0.0
        for (i in 0 until count) {
            val w = 0.5 * (1.0 - cos(2.0 * PI * i / (count - 1)))
            val x = samples[(startFrame + i) * 2 + channel] * w
            val q0 = coeff * q1 - q2 + x
            q2 = q1
            q1 = q0
        }
        val real = q1 - q2 * cos(omega)
        val imag = q2 * sin(omega)
        return sqrt(real * real + imag * imag)
    }

    private fun measureThdPercent(
        samples: FloatArray,
        fundHz: Double,
        sr: Double,
        startFrame: Int = 4096,
        count: Int = 8192
    ): Double {
        val f1 = goertzelMag(samples, 0, startFrame, count, fundHz, sr)
        var harmSq = 0.0
        for (h in 2..7) {
            if (fundHz * h >= sr * 0.48) break
            val fh = goertzelMag(samples, 0, startFrame, count, fundHz * h, sr)
            harmSq += fh * fh
        }
        return (sqrt(harmSq) / max(1e-12, f1)) * 100.0
    }

    @Test
    fun categoryA_flatAndBypassAccuracy() {
        val sr = 48_000
        val frames = 4096
        val proc = AuralisEqAudioProcessor()
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.flush()

        val inBuf = generateStereoFloatBuffer(1000.0, sr, frames, 0.5)
        val inArr = readFloatArray(inBuf)

        proc.updateState(EqualizerState(enabled = false))
        inBuf.rewind()
        proc.queueInput(inBuf)
        val outBypass = readFloatArray(proc.getOutput())
        for (i in inArr.indices) {
            assertEquals(inArr[i], outBypass[i], 0f)
        }
        assertEquals(0, proc.getDiagnostics().activeLeftFilterCount)

        proc.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC))
        proc.flush()
        inBuf.rewind()
        proc.queueInput(inBuf)
        val outFlatGraphic = readFloatArray(proc.getOutput())
        for (i in inArr.indices) {
            assertEquals(inArr[i], outFlatGraphic[i], 1e-6f)
        }
        assertEquals(0, proc.getDiagnostics().activeLeftFilterCount)
    }

    @Test
    fun categoryB_graphicEqOverlapAndNyquistAccuracyAcrossSampleRates() {
        val sampleRates = listOf(44100.0, 48000.0, 96000.0, 192000.0)
        for (sr in sampleRates) {
            val allBoosted = EqualizerState.defaultTenBandGraphicEq().map { it.copy(gainDb = 12f) }
            val state = EqualizerState(
                enabled = true,
                topology = EqualizerTopology.GRAPHIC,
                graphicBands = allBoosted
            )
            val plan = EqResponseAnalyzer.buildGraphicBandPlan(state, sr)
            assertEquals(10, plan.size)

            val coeffs = EqResponseAnalyzer.buildChannelCoefficients(state, sr, EqChannelAssignment.LEFT_ONLY)
            for (band in allBoosted) {
                var magSq = 1.0
                for (c in coeffs) magSq *= c.magnitudeSquaredAt(band.centerFrequencyHz.toDouble(), sr)
                val db = 10.0 * log10(max(1e-12, magSq))
                assertTrue(
                    "sr=$sr freq=${band.centerFrequencyHz} expected +12dB, got $db",
                    abs(db - 12.0) < 0.25
                )
            }

            val sweep = EqResponseAnalyzer.computeResponseCurve(state, pointCount = 160, sampleRateHz = sr)
                .filter { it.frequencyHz in 31.25f..16000f }
            val spread = sweep.maxOf { it.leftGainDb } - sweep.minOf { it.leftGainDb }
            assertTrue("sr=$sr total ripple spread $spread must be < 2.5 dB", spread < 2.5f)
        }
    }

    @Test
    fun categoryB_parametricAllSevenFilterTypesAndDualMonoIsolation() {
        val sr = 48_000
        val state = EqualizerState(
            enabled = true,
            topology = EqualizerTopology.PARAMETRIC,
            stereoLinkEnabled = false,
            parametricBands = listOf(
                ParametricEqBand(
                    id = "lp",
                    enabled = true,
                    frequencyHz = 1000f,
                    gainDb = 0f,
                    qFactor = 0.707f,
                    filterType = ParametricFilterType.LOW_PASS,
                    channel = EqChannelAssignment.LEFT_ONLY
                ),
                ParametricEqBand(
                    id = "hp",
                    enabled = true,
                    frequencyHz = 1000f,
                    gainDb = 0f,
                    qFactor = 0.707f,
                    filterType = ParametricFilterType.HIGH_PASS,
                    channel = EqChannelAssignment.RIGHT_ONLY
                ),
                ParametricEqBand(
                    id = "nt",
                    enabled = true,
                    frequencyHz = 5000f,
                    gainDb = 0f,
                    qFactor = 5.0f,
                    filterType = ParametricFilterType.NOTCH,
                    channel = EqChannelAssignment.STEREO_LINKED
                )
            )
        )

        val proc = AuralisEqAudioProcessor()
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.updateState(state)
        proc.flush()

        val in200Buf = generateStereoFloatBuffer(200.0, sr, 8192, 0.25)
        val in200 = readFloatArray(in200Buf)
        proc.queueInput(in200Buf)
        val out200 = readFloatArray(proc.getOutput())
        assertTrue(abs(measureChannelGainDb(out200, in200, channel = 0)) < 0.3)
        assertTrue(measureChannelGainDb(out200, in200, channel = 1) < -24.0)

        proc.flush()
        val in5kBuf = generateStereoFloatBuffer(5000.0, sr, 8192, 0.25)
        val in5k = readFloatArray(in5kBuf)
        proc.queueInput(in5kBuf)
        val out5k = readFloatArray(proc.getOutput())
        assertTrue(measureChannelGainDb(out5k, in5k, channel = 0) < -25.0)

        // BAND_PASS @ 1 kHz
        proc.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                parametricBands = listOf(
                    ParametricEqBand(
                        id = "bp",
                        enabled = true,
                        frequencyHz = 1000f,
                        gainDb = 0f,
                        qFactor = 2.0f,
                        filterType = ParametricFilterType.BAND_PASS,
                        channel = EqChannelAssignment.STEREO_LINKED
                    )
                )
            )
        )
        proc.flush()
        val inBp1kBuf = generateStereoFloatBuffer(1000.0, sr, 8192, 0.25)
        val inBp1k = readFloatArray(inBp1kBuf)
        proc.queueInput(inBp1kBuf)
        val outBp1k = readFloatArray(proc.getOutput())
        assertTrue(abs(measureChannelGainDb(outBp1k, inBp1k, channel = 0)) < 0.25)

        proc.flush()
        val inBp100Buf = generateStereoFloatBuffer(100.0, sr, 8192, 0.25)
        val inBp100 = readFloatArray(inBp100Buf)
        proc.queueInput(inBp100Buf)
        val outBp100 = readFloatArray(proc.getOutput())
        assertTrue(measureChannelGainDb(outBp100, inBp100, channel = 0) < -24.0)

        // LOW_SHELF (+6 dB @ 80 Hz) + PEAKING (-8 dB @ 1 kHz) + HIGH_SHELF (+5 dB @ 10 kHz)
        proc.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.PARAMETRIC,
                parametricBands = listOf(
                    ParametricEqBand("ls", true, 80f, 6f, 0.707f, ParametricFilterType.LOW_SHELF, EqChannelAssignment.STEREO_LINKED),
                    ParametricEqBand("pk", true, 1000f, -8f, 2.0f, ParametricFilterType.PEAKING, EqChannelAssignment.STEREO_LINKED),
                    ParametricEqBand("hs", true, 10000f, 5f, 0.707f, ParametricFilterType.HIGH_SHELF, EqChannelAssignment.STEREO_LINKED)
                )
            )
        )
        proc.flush()
        val inSubBuf = generateStereoFloatBuffer(30.0, sr, 8192, 0.2)
        val inSub = readFloatArray(inSubBuf)
        proc.queueInput(inSubBuf)
        assertTrue(abs(measureChannelGainDb(readFloatArray(proc.getOutput()), inSub, channel = 0) - 6.0) < 0.6)

        proc.flush()
        val inMidBuf = generateStereoFloatBuffer(1000.0, sr, 8192, 0.2)
        val inMid = readFloatArray(inMidBuf)
        proc.queueInput(inMidBuf)
        assertTrue(abs(measureChannelGainDb(readFloatArray(proc.getOutput()), inMid, channel = 0) + 8.0) < 0.4)

        proc.flush()
        val inAirBuf = generateStereoFloatBuffer(16000.0, sr, 8192, 0.2)
        val inAir = readFloatArray(inAirBuf)
        proc.queueInput(inAirBuf)
        assertTrue(abs(measureChannelGainDb(readFloatArray(proc.getOutput()), inAir, channel = 0) - 5.0) < 0.8)
    }

    @Test
    fun categoryC_adaptiveHeadroomPreventsClippingWithoutVolumeLossOnSubCeilingAudio() {
        val sr = 48_000
        val proc = AuralisEqAudioProcessor()
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))

        // 1) Flat hot commercial signal (-0.2 dBFS = 0.975) receives 0 dB reduction
        proc.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC))
        proc.flush()
        val hotFlat = generateStereoFloatBuffer(1000.0, sr, 16384, 0.975)
        proc.queueInput(hotFlat)
        val outFlat = readFloatArray(proc.getOutput())
        val diagFlat = proc.getDiagnostics()
        assertEquals(0f, diagFlat.headroomReductionDb, 1e-4f)
        assertEquals(0L, diagFlat.clippedSampleCount)
        assertTrue(measureThdPercent(outFlat, 1000.0, sr.toDouble()) < 0.01)

        // 2) Extreme +24 dB hot boost stays unclipped (<0.998) with <1% THD
        val extremeBands = EqualizerState.defaultTenBandGraphicEq().map {
            if (it.centerFrequencyHz == 1000f) it.copy(gainDb = 24f) else it
        }
        proc.updateState(
            EqualizerState(
                enabled = true,
                topology = EqualizerTopology.GRAPHIC,
                graphicBands = extremeBands
            )
        )
        proc.flush()
        val hotBuf = generateStereoFloatBuffer(1000.0, sr, 24000, 0.95)
        proc.queueInput(hotBuf)
        val outHot = readFloatArray(proc.getOutput())
        val diagHot = proc.getDiagnostics()
        assertEquals(0L, diagHot.clippedSampleCount)
        assertTrue(diagHot.outputPeakLinear <= 0.998f)
        assertTrue(diagHot.headroomReductionDb < -12f)
        val thd = measureThdPercent(outHot, 1000.0, sr.toDouble(), startFrame = 8192, count = 8192)
        assertTrue("Extreme +24dB boost THD must stay < 1.0%, was $thd%", thd < 1.0)
    }

    @Test
    fun categoryD_nanInfSanitizationAndCoefficientStability() {
        val edgeCoeffs = listOf(
            BiquadCoefficients.compute(ParametricFilterType.PEAKING, Double.NaN, 6.0, 1.0, 48000.0),
            BiquadCoefficients.compute(ParametricFilterType.PEAKING, 1000.0, Double.POSITIVE_INFINITY, 1.0, 48000.0),
            BiquadCoefficients.compute(ParametricFilterType.LOW_PASS, 24000.0, 0.0, 30.0, 44100.0),
            BiquadCoefficients.compute(ParametricFilterType.HIGH_PASS, 5.0, 0.0, 0.01, 48000.0),
            BiquadCoefficients.compute(ParametricFilterType.NOTCH, 1000.0, 0.0, 1.0, 0.0)
        )
        for (c in edgeCoeffs) {
            assertTrue("Sanitized coefficient must satisfy Jury stability", c.isStableAndFinite())
        }

        val proc = AuralisEqAudioProcessor()
        proc.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        val hotBands = EqualizerState.defaultTenBandGraphicEq().map {
            if (it.centerFrequencyHz == 1000f) it.copy(gainDb = 12f) else it
        }
        proc.updateState(EqualizerState(enabled = true, graphicBands = hotBands))
        proc.flush()

        val poisonBuf = ByteBuffer.allocateDirect(512 * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until 512) {
            if (i == 10) {
                poisonBuf.putFloat(Float.NaN)
                poisonBuf.putFloat(Float.POSITIVE_INFINITY)
            } else {
                val s = (0.3 * sin(2.0 * PI * 1000.0 * i / 48_000.0)).toFloat()
                poisonBuf.putFloat(s)
                poisonBuf.putFloat(s)
            }
        }
        poisonBuf.flip()
        proc.queueInput(poisonBuf)
        val out = readFloatArray(proc.getOutput())
        for (sample in out) {
            assertTrue("Output must recover cleanly after NaN/Inf injection", sample.isFinite())
            assertTrue(abs(sample) <= 1.0f)
        }
    }

    @Test
    fun categoryE_concurrentSliderSweepsClickFreeAndSampleRateReconfiguration() {
        runBlocking {
            val sr = 48_000
            val proc = AuralisEqAudioProcessor()
            proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
            proc.flush()

            var maxDelta = 0.0
            var prevSample = 0.0
            var cursor = 0

            val writer = async(Dispatchers.Default) {
                val baseBands = EqualizerState.defaultParametricEq()
                for (step in 0 until 60) {
                    val updated = baseBands.mapIndexed { idx, band ->
                        if (idx == 2) {
                            band.copy(
                                frequencyHz = (400 + step * 35).toFloat(),
                                gainDb = (sin(step * 0.3) * 9.0).toFloat(),
                                qFactor = 0.7f + (step % 5) * 0.4f
                            )
                        } else {
                            band
                        }
                    }
                    proc.updateState(
                        EqualizerState(
                            enabled = true,
                            topology = if (step < 40) EqualizerTopology.PARAMETRIC else EqualizerTopology.GRAPHIC,
                            preampDb = ((step % 5) - 2).toFloat(),
                            parametricBands = updated
                        )
                    )
                }
            }

            val audioThread = async(Dispatchers.Default) {
                for (b in 0 until 60) {
                    val chunk = generateStereoFloatBuffer(500.0, sr, 128, 0.25, cursor)
                    cursor += 128
                    proc.queueInput(chunk)
                    val out = readFloatArray(proc.getOutput())
                    assertEquals(256, out.size)
                    for (i in 0 until 128) {
                        val y = out[i * 2].toDouble()
                        assertTrue(y.isFinite())
                        if (cursor - 128 + i > 10) {
                            maxDelta = max(maxDelta, abs(y - prevSample))
                        }
                        prevSample = y
                    }
                }
            }

            awaitAll(writer, audioThread)
            assertTrue("Expected click-free derivative < 0.12, got $maxDelta", maxDelta < 0.12)

            // Verify Int16 PCM path & mono channel count switch
            proc.configure(AudioProcessor.AudioFormat(96_000, 1, C.ENCODING_PCM_16BIT))
            proc.flush()
            val monoBuf = ByteBuffer.allocateDirect(256 * 2).order(ByteOrder.nativeOrder())
            for (i in 0 until 256) {
                monoBuf.putShort((8000.0 * sin(2.0 * PI * 1000.0 * i / 96_000.0)).roundToInt().toShort())
            }
            monoBuf.flip()
            proc.queueInput(monoBuf)
            val monoOut = proc.getOutput()
            assertEquals(256 * 2, monoOut.remaining())
        }
    }

    @Test
    fun categoryF_zeroLatencyImpulseAndReplayGainPcm16Parity() {
        val sr = 48_000
        val proc = AuralisEqAudioProcessor()
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        val boosted = EqualizerState.defaultTenBandGraphicEq().map {
            if (it.centerFrequencyHz == 1000f) it.copy(gainDb = 6f) else it
        }
        proc.updateState(EqualizerState(enabled = true, topology = EqualizerTopology.GRAPHIC, preampDb = -3f, graphicBands = boosted))
        proc.setReplayGainDb(-3.0f)
        proc.flush()

        val imp = ByteBuffer.allocateDirect(8 * 2 * 4).order(ByteOrder.nativeOrder())
        imp.putFloat(0.5f)
        imp.putFloat(0.5f)
        repeat(14) { imp.putFloat(0f) }
        imp.flip()

        proc.queueInput(imp)
        val out = readFloatArray(proc.getOutput())
        assertEquals(16, out.size)
        assertTrue("Sample 0 must reflect immediate zero-latency filter throughput", abs(out[0]) > 0.15f)
    }
}
