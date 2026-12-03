package com.auralis.audio.visualization

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.MilkDropCompatibilityStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@OptIn(UnstableApi::class)
class MilkDropEngineAndParserTest {

    @Test
    fun allBuiltInPresetsParseCleanlyAsFullCore() {
        assertEquals(6, BuiltInMilkDropPresets.entries.size)
        for (entry in BuiltInMilkDropPresets.entries) {
            val parsed = MilkDropPresetParser.parse(entry.rawMilk)
            assertNotNull("Built-in preset ${entry.id} failed to parse", parsed)
            assertEquals(MilkDropCompatibilityStatus.FULL_MILKDROP_CORE, parsed!!.compatibility)
            assertTrue(parsed.perFrameEquations.isNotEmpty())
        }
    }

    @Test
    fun externalMilkPresetWithHlslAndMissingTextureFlagsPartialFallback() {
        val raw = """
            [preset00]
            name=Geiss Test Shader
            author=Community
            fDecay=0.985
            zoom=1.02
            rot=0.01
            per_frame_init_1=q1 = 0.5;
            per_frame_1=zoom = zoom + 0.03 * bass;
            per_pixel_1=rad = rad + 0.01 * sin(ang * 4);
            warp_1=shader_body { ret = tex2D(sampler_main, uv).xyz; }
            warp_2=float3 extra = tex2D(sampler_aurora_noise, uv).xyz;
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw)
        assertNotNull(parsed)
        assertEquals("Geiss Test Shader", parsed!!.name)
        assertEquals(MilkDropCompatibilityStatus.PARTIAL_SHADER_FALLBACK, parsed.compatibility)
        assertTrue(parsed.hasHlslShaders)
        assertTrue(parsed.hasPerPixelEquations)
        assertTrue(parsed.missingTextureRefs.contains("aurora_noise"))
        assertTrue(parsed.compatibilityNote.contains("HLSL"))
    }

    @Test
    fun invalidOrEmptyPresetReturnsNullGracefully() {
        assertNull(MilkDropPresetParser.parse(""))
        assertNull(MilkDropPresetParser.parse("not a milkdrop file at all\nhello=world"))
    }

    @Test
    fun expressionEvaluatorPersistsQVarsAndGuardsDivByZero() {
        val parsed = MilkDropPresetParser.parse(
            """
            [preset00]
            name=Eval Test
            fDecay=0.97
            zoom=1.0
            per_frame_init_1=q1 = 2.5;
            per_frame_1=q2 = q1 * 2 + if(above(bass, 0.5), 1.0, 0.0);
            per_frame_2=zoom = 1.0 + 0.05 * bass + 10 / 0;
            """.trimIndent()
        )!!

        val evaluator = MilkDropExpressionEvaluator()
        evaluator.reset(parsed)
        assertEquals(2.5, evaluator.getDouble("q1", 0.0), 1e-6)

        evaluator.evaluateFrame(
            preset = parsed,
            timeSec = 1.25,
            frameCount = 42,
            fps = 60.0,
            bass = 0.8,
            mid = 0.2,
            treb = 0.1,
            bassAtt = 0.6,
            midAtt = 0.2,
            trebAtt = 0.1
        )
        assertEquals(6.0, evaluator.getDouble("q2", 0.0), 1e-6)
        assertEquals(1.04, evaluator.getDouble("zoom", 0.0), 1e-6)
    }

    @Test
    fun spectrumAnalyzerSeparates60HzBassFrom8kHzTreble() {
        val analyzer = AudioSpectrumAnalyzer()
        val sampleRate = 48000
        val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)

        // 60 Hz stereo sine wave
        val bassBuf = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE * 2)
        for (i in 0 until AudioSpectrumAnalyzer.FFT_SIZE) {
            val v = (0.8 * sin(2.0 * PI * 60.0 * i / sampleRate)).toFloat()
            bassBuf[i * 2] = v
            bassBuf[i * 2 + 1] = v
        }
        analyzer.submitFloatPcm(bassBuf, bassBuf.size, sampleRate, 2)
        val bassFrame = analyzer.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertTrue(bassFrame.isActiveSignal)
        assertTrue("Expected bass > treb for 60Hz tone", bassFrame.bass > bassFrame.treb * 2.5f)

        // 8000 Hz stereo sine wave
        analyzer.reset()
        val trebBuf = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE * 2)
        for (i in 0 until AudioSpectrumAnalyzer.FFT_SIZE) {
            val v = (0.8 * sin(2.0 * PI * 8000.0 * i / sampleRate)).toFloat()
            trebBuf[i * 2] = v
            trebBuf[i * 2 + 1] = v
        }
        analyzer.submitFloatPcm(trebBuf, trebBuf.size, sampleRate, 2)
        val trebFrame = analyzer.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertTrue("Expected treb > bass for 8kHz tone", trebFrame.treb > trebFrame.bass * 2.5f)

        // Stale timeout drops active signal cleanly
        val idleFrame = analyzer.analyzeFrame(1.0f, 1.0f, waveL, waveR, staleTimeoutMs = -1L)
        assertFalse(idleFrame.isActiveSignal)
    }

    @Test
    fun visualizerTapAudioProcessorPassesPcmBitIdenticallyAndForwardsToSink() {
        val analyzer = AudioSpectrumAnalyzer()
        val sink = object : AudioSpectrumSink {
            var submittedSamples = 0
            override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
                submittedSamples += interleavedSamples.size
                analyzer.submitShortPcm(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
            }
            override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
                submittedSamples += interleavedSamples.size
                analyzer.submitFloatPcm(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
            }
        }

        val processor = AuralisVisualizerTapAudioProcessor(sink)
        processor.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val inputShorts = ShortArray(256) { ((it * 137) % 16000 - 8000).toShort() }
        val inBuffer = ByteBuffer.allocateDirect(inputShorts.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        inBuffer.asShortBuffer().put(inputShorts)
        inBuffer.limit(inputShorts.size * 2)

        processor.queueInput(inBuffer)
        val outBuffer = processor.output.order(ByteOrder.LITTLE_ENDIAN)

        assertEquals(inputShorts.size * 2, outBuffer.remaining())
        for (expected in inputShorts) {
            assertEquals(expected, outBuffer.short)
        }
        assertTrue(sink.submittedSamples >= inputShorts.size)
    }

    @Test
    fun collectionSplitterExtractsPresetsSeparatelyWithoutModifyingDefinitions() {
        val container = """
            ===== BEGIN PRESET: Alpha.milk =====
            [preset00]
            fDecay=0.98
            per_frame_1=zoom=zoom+0.02*bass;
            ===== END PRESET: Alpha.milk =====

            ===== BEGIN PRESET: Beta.milk =====
            MILKDROP_PRESET_VERSION=201
            [preset00]
            fDecay=0.97
            nWaveMode=5
            bWaveDots=1
            bAdditiveWaves=1
            warp_1=`shader_body { ret = GetBlur1(uv); }
            ===== END PRESET: Beta.milk =====
        """.trimIndent()

        val entries = MilkDropCollectionSplitter.split(container, "Sample.txt")
        assertEquals(2, entries.size)
        assertEquals("Alpha.milk", entries[0].fileName)
        assertEquals("Beta.milk", entries[1].fileName)
        assertTrue(entries[0].fromContainer)
        assertTrue(entries[1].rawMilk.contains("GetBlur1(uv)"))

        val alpha = MilkDropPresetParser.parse(entries[0].rawMilk, entries[0].fallbackName)!!
        val beta = MilkDropPresetParser.parse(entries[1].rawMilk, entries[1].fallbackName)!!
        assertEquals(MilkDropCompatibilityStatus.FULL_MILKDROP_CORE, alpha.compatibility)
        assertEquals(MilkDropCompatibilityStatus.PARTIAL_SHADER_FALLBACK, beta.compatibility)
        assertTrue(beta.waveDots)
        assertTrue(beta.additiveWaves)
        assertEquals(5, beta.waveMode)
        assertTrue(beta.unsupportedFeatures.any { it.contains("GetBlur") })
    }

    @Test
    fun customWavePerPointAndShapePerFrameEvaluateFinitePoints() {
        val raw = """
            [preset00]
            fDecay=0.96
            fWaveAlpha=0.001
            wavecode_0_enabled=1
            wavecode_0_samples=64
            wavecode_0_r=0.1
            wavecode_0_g=1.0
            wavecode_0_b=0.7
            wavecode_0_a=1.0
            wave_0_init1=t7=1;
            wave_0_init2=flip=0;
            wave_0_per_frame1=t4=sin(time+1.1)*0.5+0.5;
            wave_0_per_point1=flip=flip+0.5*t7;
            wave_0_per_point2=t7=if(equal(flip,1)+equal(flip,0),-t7,t7);
            wave_0_per_point3=x=0.5+0.2*sin(sample*6.283+q1);
            wave_0_per_point4=y=0.5+0.2*cos(sample*6.283+q1);
            wave_0_per_point5=a=sample;
            shapecode_0_enabled=1
            shapecode_0_sides=100
            shapecode_0_textured=1
            shape_0_per_frame1=x=0.5+0.1*sin(time);
            shape_0_per_frame2=r=0.5+0.4*sin(time);
            per_frame_1=q1=0.5*bass;
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw, "04")!!
        val evaluator = MilkDropExpressionEvaluator()
        evaluator.reset(parsed)
        evaluator.evaluateFrame(parsed, 1.0, 10, 60.0, 0.9, 0.4, 0.2, 0.7, 0.3, 0.2)

        val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE) { 0.25f }
        val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE) { 0.25f }
        val pts = evaluator.evaluateCustomWavePoints(0, waveL, waveR, maxPoints = 64)
        assertNotNull(pts)
        assertEquals(64, pts!!.size)
        assertTrue(pts.all { it.x.isFinite() && it.y.isFinite() && it.a in 0f..1f })

        val shape = evaluator.evaluateCustomShape(0)
        assertNotNull(shape)
        assertTrue(shape!!.x.isFinite() && shape.r in 0f..1f)
        assertTrue(parsed.supportedFeatures.any { it.contains("Textured custom shapes") })
    }

    @Test
    fun parserHandlesUtf8BomCommentsAndFloatFormattedIntegersAndBooleans() {
        val raw = "\uFEFF" + """
            ; Leading MilkDrop comment
            [preset00]
            name=Simple External Preset
            fGammaAdj=2.000000
            fDecay=0.980000
            bWaveDots=1.000000
            bInvert=0.000000
            nWaveMode=3.000000
            nMotionVectorsX=12.000000
            nMotionVectorsY=9.000000
            mv_a=0.500000
            per_frame_1=zoom = 1.02 + 1e-5 * frame;
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw)
        assertNotNull(parsed)
        assertEquals("Simple External Preset", parsed!!.name)
        assertEquals(2.0f, parsed.gammaAdj, 1e-4f)
        assertTrue(parsed.waveDots)
        assertFalse(parsed.invert)
        assertEquals(3, parsed.waveMode)
        assertEquals(12.0f, parsed.motionVectorsX, 1e-4f)
        assertEquals(9.0f, parsed.motionVectorsY, 1e-4f)
        assertEquals(0.5f, parsed.motionVectorsAlpha, 1e-4f)
        assertEquals(MilkDropCompatibilityStatus.FULL_MILKDROP_CORE, parsed.compatibility)
    }

    @Test
    fun eelEvaluatorSupportsComplexConstructsPerPixelAndMegabufPersistence() {
        val raw = """
            [preset00]
            name=Extensive EEL2 Test
            fDecay=0.97
            per_frame_init_1=/* block comment */ assign(q1, 3.0); megabuf(4) = 10.5;
            per_frame_1=gmegabuf(2) = exec3(t1 = 1e-2, t2 = t1 * 100, megabuf(4) + t2);
            per_frame_2=q2 = if(below(bass, 0.5), assign(q9, 99), gmegabuf(2));
            per_frame_3=q3 = sigmoid(2.0, 1.0);
            per_pixel_1=zoom = zoom + 0.05 * rad;
            per_pixel_2=rot = 0.02 * sin(ang);
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw)!!
        assertTrue(parsed.hasPerPixelEquations)

        val evaluator = MilkDropExpressionEvaluator()
        evaluator.reset(parsed)
        evaluator.evaluateFrame(parsed, 0.5, 1, 60.0, 0.9, 0.3, 0.2, 0.8, 0.3, 0.2)

        assertEquals(3.0, evaluator.getDouble("q1", 0.0), 1e-6)
        // bass = 0.9 is NOT below 0.5, so short-circuit if() must NOT assign q9=99!
        assertEquals(0.0, evaluator.getDouble("q9", 0.0), 1e-6)
        assertEquals(11.5, evaluator.getDouble("q2", 0.0), 1e-6)
        assertTrue(evaluator.getDouble("q3", 0.0) in 0.87..0.89)

        evaluator.beginPerPixelPass()
        val scratch = FloatArray(10)
        evaluator.evaluatePerPixel(0.8, 0.5, 0.6, 0.785398, scratch)
        assertTrue(scratch[0] > 1.02f)
        assertTrue(scratch[2] > 0.01f)
    }

    @Test
    fun spectrumCustomWaveSepAndInstancedShapesEvaluateCorrectly() {
        val raw = """
            [preset00]
            name=Complex Wave & Instanced Shape
            fDecay=0.98
            wavecode_0_enabled=1
            wavecode_0_samples=32
            wavecode_0_sep=4
            wavecode_0_bSpectrum=1
            wavecode_0_smoothing=0.0
            wave_0_per_point1=x=sample; y=value1; a=above(value1, 0.1);
            shapecode_0_enabled=1
            shapecode_0_num_inst=4
            shapecode_0_sides=6
            shapecode_0_r=1.0
            shapecode_0_r2=0.2
            shapecode_0_a2=0.5
            shapecode_0_border_a=0.8
            shape_0_init1=t1=0.1;
            shape_0_per_frame1=x=0.2 + instance * 0.2 + t1;
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw)!!
        val evaluator = MilkDropExpressionEvaluator()
        evaluator.reset(parsed)
        evaluator.evaluateFrame(parsed, 1.0, 5, 60.0, 0.7, 0.5, 0.3, 0.6, 0.4, 0.3)

        val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE) { 0.1f }
        val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE) { 0.2f }
        val spec = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE / 2) { idx ->
            if (idx > 64) 0.8f else 0.0f
        }
        val pts = evaluator.evaluateCustomWavePoints(0, waveL, waveR, maxPoints = 32, spectrumBins = spec)!!
        assertEquals(32, pts.size)
        assertEquals(0f, pts.first().a, 1e-4f)
        assertEquals(1f, pts.last().a, 1e-4f)

        val inst2 = evaluator.evaluateCustomShape(0, instance = 2)!!
        assertEquals(0.7f, inst2.x, 1e-4f)
        assertEquals(0.5f, inst2.a2, 1e-4f)
        assertEquals(0.8f, inst2.borderA, 1e-4f)

        val shapeBuf = FloatArray(20)
        assertTrue(evaluator.evaluateCustomShapeInto(0, instance = 2, shapeBuf))
        assertEquals(inst2.x, shapeBuf[0], 1e-5f)
        assertEquals(inst2.a2, shapeBuf[12], 1e-5f)
        assertEquals(inst2.borderA, shapeBuf[16], 1e-5f)
    }

    @Test
    fun malformedPresetEquationsDoNotCrashEvaluator() {
        val raw = """
            [preset00]
            name=Malformed Equations
            fDecay=not_a_number
            per_frame_1=zoom = (((broken + ;
            per_frame_2=rot = sqrt(-5) + log(0) + asin(99);
            per_pixel_1=x = 1 / 0;
        """.trimIndent()
        val parsed = MilkDropPresetParser.parse(raw)
        assertNotNull(parsed)
        assertEquals(0.98f, parsed!!.decay, 1e-5f)
        val evaluator = MilkDropExpressionEvaluator()
        evaluator.reset(parsed)
        evaluator.evaluateFrame(parsed, 1.0, 1, 60.0, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5)
        assertTrue(evaluator.getDouble("rot", 0.0).isFinite())
    }
}


