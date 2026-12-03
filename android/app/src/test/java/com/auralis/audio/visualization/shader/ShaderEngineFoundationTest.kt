package com.auralis.audio.visualization.shader

import com.auralis.audio.domain.model.ShaderChannelBinding
import com.auralis.audio.domain.model.ShaderChannelInputKind
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderDiagnosticsParser
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderSourceValidator
import com.auralis.audio.domain.model.ShaderUniformSnapshot
import com.auralis.audio.domain.model.ShadertoyGlslAdapter
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class ShaderEngineFoundationTest {

    @Test
    fun shaderDefinitionEffectivePassesAndCacheKeyAreDeterministic() {
        val meta = ShaderMetadata(id = "test_shader", name = "Test Shader")
        val defA = ShaderDefinition(
            metadata = meta,
            primaryFragmentSource = "void mainImage(out vec4 c, in vec2 u) { c = vec4(1.0); }"
        )
        val defB = ShaderDefinition(
            metadata = meta,
            primaryFragmentSource = "void mainImage(out vec4 c, in vec2 u) { c = vec4(0.5); }"
        )

        val passes = defA.effectivePasses()
        assertEquals(1, passes.size)
        assertEquals(ShaderPassKind.IMAGE, passes.first().kind)
        assertEquals(listOf(ShaderChannelBinding(0, ShaderChannelInputKind.AUDIO_FFT_WAVE)), passes.first().channels)

        assertEquals(defA.programCacheKey(), defA.copy().programCacheKey())
        assertNotEquals(defA.programCacheKey(), defB.programCacheKey())
    }

    @Test
    fun shaderSourceValidatorChecksEntryPointsAndBalancedBracketsIgnoringCommentsAndStrings() {
        val blankRes = ShaderSourceValidator.validate("   \n  ")
        assertFalse(blankRes.isValid)
        assertNull(blankRes.detectedEntryPoint)

        val missingEntry = ShaderSourceValidator.validate("vec3 helper() { return vec3(1.0); }")
        assertFalse(missingEntry.isValid)
        assertNull(missingEntry.detectedEntryPoint)

        val unbalancedBrace = ShaderSourceValidator.validate(
            """
            void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                fragColor = vec4(1.0);
            """.trimIndent()
        )
        assertFalse(unbalancedBrace.isValid)

        val validWithCommentBrackets = ShaderSourceValidator.validate(
            """
            // Unclosed { ( in single-line comment should be ignored
            /* Also ignored: } ) "string" */
            void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                fragColor = vec4(uvOrCoord(fragCoord), 0.0, 1.0);
            }
            vec2 uvOrCoord(vec2 p) { return p / iResolution.xy; }
            """.trimIndent(),
            format = ShaderFormat.SHADERTOY_GLSL
        )
        assertTrue(validWithCommentBrackets.isValid)
        assertEquals("mainImage", validWithCommentBrackets.detectedEntryPoint)

        val validDirectMain = ShaderSourceValidator.validate(
            """
            void main() {
                auralisFragColor = vec4(0.0, 1.0, 0.5, 1.0);
            }
            """.trimIndent()
        )
        assertTrue(validDirectMain.isValid)
        assertEquals("main", validDirectMain.detectedEntryPoint)
    }

    @Test
    fun glslAdapterTranslatesBuiltInSpectralHorizonToEs300WithWrapper() {
        val shader = BuiltInTestShaders.defaultTestShader()
        val validation = ShaderSourceValidator.validate(shader.primaryFragmentSource, shader.metadata.format)
        assertTrue(validation.isValid)
        assertEquals("mainImage", validation.detectedEntryPoint)

        val adapted = ShadertoyGlslAdapter.adaptFragmentShader(shader.primaryFragmentSource)
        assertTrue(adapted.usesMainImageWrapper)
        assertTrue(adapted.userCodeStartLine > 20)
        assertTrue(adapted.source.startsWith("#version 300 es"))
        assertTrue(adapted.source.contains("uniform vec3 iResolution;"))
        assertTrue(adapted.source.contains("uniform sampler2D iChannel0;"))
        assertTrue(adapted.source.contains("uniform float uBass;"))
        assertTrue(adapted.source.contains("uniform float uBrightness;"))
        assertTrue(adapted.source.contains("out vec4 auralisFragColor;"))
        assertTrue(adapted.source.contains("mainImage(color, gl_FragCoord.xy);"))

        // Explicit #version / precision / void main() should strip old directives and omit duplicate wrapper
        val rawWithHeader = "#version 300 es\r\nprecision mediump float;\r\nvoid main() {\r\n    auralisFragColor = vec4(1.0);\r\n}\r\n"
        val adaptedDirect = ShadertoyGlslAdapter.adaptFragmentShader(rawWithHeader)
        assertFalse(adaptedDirect.usesMainImageWrapper)
        assertEquals(1, Regex("#version\\s+300\\s+es").findAll(adaptedDirect.source).count())
        assertEquals(1, Regex("void\\s+main\\s*\\(").findAll(adaptedDirect.source).count())
    }

    @Test
    fun diagnosticsParserMapsDriverLineNumbersRelativeToUserCode() {
        val log = """
            ERROR: 0:54: 'undefinedVar' : undeclared identifier
            0:56: error: syntax error
            0(57) : error C0000: unexpected token
            WARNING: 0:55: implicit conversion
        """.trimIndent()

        val diags = ShaderDiagnosticsParser.parseInfoLog(
            stage = "FRAGMENT",
            infoLog = log,
            userCodeStartLine = 50
        )
        assertEquals(4, diags.size)
        assertEquals(5, diags[0].lineNumber)
        assertTrue(diags[0].isError)
        assertEquals(7, diags[1].lineNumber)
        assertTrue(diags[1].isError)
        assertEquals(8, diags[2].lineNumber)
        assertTrue(diags[2].isError)
        assertEquals(6, diags[3].lineNumber)
        assertFalse(diags[3].isError)
    }

    @Test
    fun shaderUniformSnapshotComputesBottomLeftShadertoyMouseCoords() {
        // Press at (0.25, 0.25) from top-left on 800x400 -> (200, 300) bottom-left
        val pressed = ShaderUniformSnapshot.computeShadertoyMouse(
            normalizedX = 0.25f,
            normalizedY = 0.25f,
            isPressed = true,
            wasPressed = false,
            lastClickX = 0f,
            lastClickY = 0f,
            viewportWidth = 800f,
            viewportHeight = 400f
        )
        assertEquals(200f, pressed[0], 0.01f)
        assertEquals(300f, pressed[1], 0.01f)
        assertEquals(200f, pressed[2], 0.01f)
        assertEquals(300f, pressed[3], 0.01f)

        // Drag to (0.50, 0.75) keeps initial click anchor (200, 300) positive
        val dragged = ShaderUniformSnapshot.computeShadertoyMouse(
            normalizedX = 0.50f,
            normalizedY = 0.75f,
            isPressed = true,
            wasPressed = true,
            lastClickX = pressed[2],
            lastClickY = pressed[3],
            viewportWidth = 800f,
            viewportHeight = 400f
        )
        assertEquals(400f, dragged[0], 0.01f)
        assertEquals(100f, dragged[1], 0.01f)
        assertEquals(200f, dragged[2], 0.01f)
        assertEquals(300f, dragged[3], 0.01f)

        // Release negates click anchor coordinates per Shadertoy convention
        val released = ShaderUniformSnapshot.computeShadertoyMouse(
            normalizedX = 0.50f,
            normalizedY = 0.75f,
            isPressed = false,
            wasPressed = true,
            lastClickX = dragged[2],
            lastClickY = dragged[3],
            viewportWidth = 800f,
            viewportHeight = 400f
        )
        assertEquals(-200f, released[2], 0.01f)
        assertEquals(-300f, released[3], 0.01f)
    }

    @Test
    fun clockStateFreezesTimeAndFrameCountWhenPausedAndMeasuresFps() {
        val clock = ShaderRendererClockState()
        val nsPerFrame = 16_666_667L // ~60 FPS
        clock.resetTiming(1_000_000_000L)

        // Step 60 active frames (~1s)
        var now = 1_000_000_000L
        for (i in 1..60) {
            now += nsPerFrame
            clock.stepFrame(now, active = true)
        }
        assertEquals(60, clock.frameCount)
        assertTrue(clock.elapsedTimeSec > 0.95f && clock.elapsedTimeSec < 1.05f)
        assertEquals(60, clock.measuredFps)

        val timeAtPause = clock.elapsedTimeSec
        val framesAtPause = clock.frameCount

        // Step paused frames -> elapsedTimeSec and frameCount remain frozen
        clock.stepFrame(now + nsPerFrame, active = false)
        clock.stepFrame(now + 2 * nsPerFrame, active = false)
        assertEquals(timeAtPause, clock.elapsedTimeSec, 1e-6f)
        assertEquals(framesAtPause, clock.frameCount)

        // Huge gap after resume is clamped cleanly to <= 0.10s
        val clampedDt = clock.stepFrame(now + 5_000_000_000L, active = true)
        assertEquals(0.10f, clampedDt, 1e-5f)
        assertEquals(framesAtPause + 1, clock.frameCount)
    }

    @Test
    fun audioAnalysisSourceReusesAnalyzerForFftBandsRmsAndStereoCorrelation() {
        val analyzer = AudioSpectrumAnalyzer()
        val source = AudioAnalysisSource(analyzer)
        val snapshot = AudioAnalysisSnapshot()

        val frames = 1024
        val sr = 48000
        val inPhase = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (0.65 * sin(2.0 * PI * 120.0 * i / sr) + 0.30 * sin(2.0 * PI * 1500.0 * i / sr)).toFloat()
            inPhase[i * 2] = s
            inPhase[i * 2 + 1] = s
        }
        analyzer.submitFloatPcm(inPhase, inPhase.size, sr, 2)

        source.sampleFrame(audioSensitivity = 1.0f, beatSensitivity = 1.0f, outSnapshot = snapshot)
        assertTrue(snapshot.isActiveSignal)
        assertTrue(snapshot.bass > 0.05f)
        assertTrue(snapshot.mid > 0.01f)
        assertTrue(snapshot.rms > 0.10f)
        assertTrue(snapshot.peakLeft > 0.40f)
        assertTrue(snapshot.peakRight > 0.40f)
        assertEquals(1.0f, snapshot.stereoCorrelation, 0.01f)
        assertTrue(snapshot.spectrum512.any { it > 0.05f })
        assertTrue(snapshot.spectrum512.all { it in 0f..1f })

        // Out-of-phase stereo (R = -L) should produce negative stereo correlation near -1.0
        val outOfPhase = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (0.60 * sin(2.0 * PI * 220.0 * i / sr)).toFloat()
            outOfPhase[i * 2] = s
            outOfPhase[i * 2 + 1] = -s
        }
        analyzer.submitFloatPcm(outOfPhase, outOfPhase.size, sr, 2)
        source.sampleFrame(audioSensitivity = 1.0f, beatSensitivity = 1.0f, outSnapshot = snapshot)
        assertEquals(-1.0f, snapshot.stereoCorrelation, 0.02f)

        // Logical reset clears active signal
        analyzer.reset()
        source.sampleFrame(audioSensitivity = 1.0f, beatSensitivity = 1.0f, outSnapshot = snapshot)
        assertFalse(snapshot.isActiveSignal)
        assertEquals(0f, snapshot.rms, 1e-6f)
    }

    @Test
    fun audioTexturePackerPacks512x2Rgba8LayoutSafely() {
        val snapshot = AudioAnalysisSnapshot()
        snapshot.spectrum512[0] = 0f
        snapshot.spectrum512[1] = 1f
        snapshot.spectrum512[2] = Float.NaN

        snapshot.waveformMono512[0] = -1f
        snapshot.waveformLeft512[0] = 0f
        snapshot.waveformRight512[0] = 1f
        snapshot.waveformMono512[1] = Float.POSITIVE_INFINITY
        snapshot.waveformLeft512[1] = Float.NaN
        snapshot.waveformRight512[1] = -2f

        val bytes = ByteArray(AudioTexturePacker.BYTE_COUNT)
        AudioTexturePacker.packRgba8(snapshot, bytes)

        // Row 0 pixel 0: FFT 0 -> (0, 0, 0, 255)
        assertEquals(0, bytes[0].toInt() and 0xFF)
        assertEquals(0, bytes[1].toInt() and 0xFF)
        assertEquals(0, bytes[2].toInt() and 0xFF)
        assertEquals(255, bytes[3].toInt() and 0xFF)

        // Row 0 pixel 1: FFT 1.0 -> (255, 255, 255, 255)
        assertEquals(255, bytes[4].toInt() and 0xFF)
        assertEquals(255, bytes[5].toInt() and 0xFF)
        assertEquals(255, bytes[6].toInt() and 0xFF)
        assertEquals(255, bytes[7].toInt() and 0xFF)

        // Row 0 pixel 2: NaN FFT -> sanitized to 0
        assertEquals(0, bytes[8].toInt() and 0xFF)

        // Row 1 pixel 0: mono=-1->0, left=0->128, right=+1->255, alpha=255
        val row1 = AudioTexturePacker.WIDTH * AudioTexturePacker.CHANNELS
        assertEquals(0, bytes[row1].toInt() and 0xFF)
        assertEquals(128, bytes[row1 + 1].toInt() and 0xFF)
        assertEquals(255, bytes[row1 + 2].toInt() and 0xFF)
        assertEquals(255, bytes[row1 + 3].toInt() and 0xFF)

        // Row 1 pixel 1: non-finite values sanitize to center 128, out-of-range -2 clamps to 0
        assertEquals(128, bytes[row1 + 4].toInt() and 0xFF)
        assertEquals(128, bytes[row1 + 5].toInt() and 0xFF)
        assertEquals(0, bytes[row1 + 6].toInt() and 0xFF)
        assertEquals(255, bytes[row1 + 7].toInt() and 0xFF)
    }
}
