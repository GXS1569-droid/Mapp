package com.auralis.audio.visualization.shader

import com.auralis.audio.domain.model.ShaderBufferFormat
import com.auralis.audio.domain.model.ShaderChannelBinding
import com.auralis.audio.domain.model.ShaderChannelInputKind
import com.auralis.audio.domain.model.ShaderCompatibilityAnalyzer
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderDiagnosticsParser
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderFramebufferBudget
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.ShaderPassGraphBuilder
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderPassSource
import com.auralis.audio.domain.model.ShaderSourceValidator
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap
import com.auralis.audio.domain.model.ShaderUniformSnapshot
import com.auralis.audio.domain.model.ShadertoyGlslAdapter
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import org.junit.Assert.assertArrayEquals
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
    fun shaderDefinitionEffectivePassesAndCacheKeyAreDeterministicAcrossMultipass() {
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

        val mpBase = BuiltInTestShaders.multipassAuroraEchoShader()
        val mpDifferentFilter = mpBase.copy(
            passes = mpBase.passes.map { pass ->
                if (pass.kind == ShaderPassKind.IMAGE) {
                    pass.copy(
                        channels = pass.channels.map { ch ->
                            if (ch.index == 1) ch.copy(filter = ShaderTextureFilter.NEAREST) else ch
                        }
                    )
                } else pass
            }
        )
        assertNotEquals(mpBase.programCacheKey(), mpDifferentFilter.programCacheKey())
        assertNotEquals(
            mpBase.passCacheKey(mpBase.passes[0]),
            mpBase.passCacheKey(mpBase.passes[1])
        )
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
    fun passGraphBuilderSortsOutOfOrderDependenciesAndAllowsSelfFeedback() {
        val dummyFrag = "void mainImage(out vec4 c, in vec2 u) { c = vec4(1.0); }"
        val def = ShaderDefinition(
            metadata = ShaderMetadata(id = "mp_order", name = "Order Test"),
            primaryFragmentSource = dummyFrag,
            passes = listOf(
                ShaderPassSource(
                    kind = ShaderPassKind.IMAGE,
                    fragmentSource = dummyFrag,
                    channels = listOf(
                        ShaderChannelBinding(0, ShaderChannelInputKind.BUFFER_B)
                    )
                ),
                ShaderPassSource(
                    kind = ShaderPassKind.BUFFER_B,
                    fragmentSource = dummyFrag,
                    channels = listOf(
                        ShaderChannelBinding(0, ShaderChannelInputKind.BUFFER_A),
                        ShaderChannelBinding(1, ShaderChannelInputKind.BUFFER_B)
                    )
                ),
                ShaderPassSource(
                    kind = ShaderPassKind.BUFFER_A,
                    fragmentSource = dummyFrag,
                    channels = listOf(
                        ShaderChannelBinding(0, ShaderChannelInputKind.AUDIO_FFT_WAVE),
                        ShaderChannelBinding(1, ShaderChannelInputKind.BUFFER_A)
                    )
                )
            )
        )

        val plan = ShaderPassGraphBuilder.build(def)
        assertTrue(plan.isValid)
        assertEquals(
            listOf(ShaderPassKind.BUFFER_A, ShaderPassKind.BUFFER_B, ShaderPassKind.IMAGE),
            plan.executionOrder.map { it.kind }
        )
        assertEquals(setOf(ShaderPassKind.BUFFER_A, ShaderPassKind.BUFFER_B), plan.feedbackPasses)
        assertEquals(setOf(ShaderPassKind.BUFFER_A, ShaderPassKind.BUFFER_B), plan.referencedBuffers)
        assertTrue(plan.hasMultipassBuffers)
    }

    @Test
    fun passGraphBuilderDetectsCyclesMissingBuffersDuplicateChannelsAndMissingImage() {
        val dummyFrag = "void mainImage(out vec4 c, in vec2 u) { c = vec4(1.0); }"

        // 1. Cross-pass circular dependency: A -> B -> A
        val cyclicDef = ShaderDefinition(
            metadata = ShaderMetadata(id = "cycle", name = "Cycle"),
            primaryFragmentSource = dummyFrag,
            passes = listOf(
                ShaderPassSource(
                    kind = ShaderPassKind.BUFFER_A,
                    fragmentSource = dummyFrag,
                    channels = listOf(ShaderChannelBinding(0, ShaderChannelInputKind.BUFFER_B))
                ),
                ShaderPassSource(
                    kind = ShaderPassKind.BUFFER_B,
                    fragmentSource = dummyFrag,
                    channels = listOf(ShaderChannelBinding(0, ShaderChannelInputKind.BUFFER_A))
                ),
                ShaderPassSource(
                    kind = ShaderPassKind.IMAGE,
                    fragmentSource = dummyFrag,
                    channels = listOf(ShaderChannelBinding(0, ShaderChannelInputKind.BUFFER_B))
                )
            )
        )
        val cyclicPlan = ShaderPassGraphBuilder.build(cyclicDef)
        assertFalse(cyclicPlan.isValid)
        assertTrue(cyclicPlan.executionOrder.isEmpty())
        assertTrue(cyclicPlan.diagnostics.any { it.message.contains("Circular pass dependency", ignoreCase = true) })

        // 2. Undefined buffer, duplicate channel, out-of-range channel, missing Image
        val invalidChannelsDef = ShaderDefinition(
            metadata = ShaderMetadata(id = "bad_ch", name = "Bad Channels"),
            primaryFragmentSource = dummyFrag,
            passes = listOf(
                ShaderPassSource(
                    kind = ShaderPassKind.BUFFER_A,
                    fragmentSource = dummyFrag,
                    channels = listOf(
                        ShaderChannelBinding(0, ShaderChannelInputKind.BUFFER_C),
                        ShaderChannelBinding(0, ShaderChannelInputKind.AUDIO_FFT_WAVE),
                        ShaderChannelBinding(4, ShaderChannelInputKind.TEXTURE_2D)
                    )
                )
            )
        )
        val invalidPlan = ShaderPassGraphBuilder.build(invalidChannelsDef)
        assertFalse(invalidPlan.isValid)
        assertTrue(invalidPlan.diagnostics.any { it.message.contains("must declare an Image pass") })
        assertTrue(invalidPlan.diagnostics.any { it.message.contains("invalid iChannel index 4") })
        assertTrue(invalidPlan.diagnostics.any { it.message.contains("binds iChannel0 more than once") })
        assertTrue(invalidPlan.diagnostics.any { it.message.contains("Buffer C, which is not defined") })
    }

    @Test
    fun compatibilityAnalyzerRejectsUnsupportedConstructsAndMismatchedUniformTypes() {
        val badShader = """
            uniform vec2 iResolution;
            uniform samplerCube envMap;
            void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                vec4 c = textureCube(envMap, vec3(0.0, 1.0, 0.0));
                gl_FragData[0] = c;
            }
        """.trimIndent()

        val diags = ShaderCompatibilityAnalyzer.analyze(
            rawSource = badShader,
            passKind = ShaderPassKind.BUFFER_B
        )
        assertTrue(diags.any { it.stage == "UNIFORM" && it.lineNumber == 1 && it.passKind == ShaderPassKind.BUFFER_B })
        assertTrue(diags.any { it.stage == "COMPAT" && it.message.contains("Cubemap") && it.lineNumber == 2 })
        assertTrue(diags.any { it.stage == "COMPAT" && it.message.contains("gl_FragData") && it.lineNumber == 5 })
    }

    @Test
    fun glslAdapterTranslatesSingleAndBufferPassesSafely() {
        val shader = BuiltInTestShaders.defaultTestShader()
        val validation = ShaderSourceValidator.validate(shader.primaryFragmentSource, shader.metadata.format)
        assertTrue(validation.isValid)
        assertEquals("mainImage", validation.detectedEntryPoint)

        val adapted = ShadertoyGlslAdapter.adaptFragmentShader(shader.primaryFragmentSource, ShaderPassKind.IMAGE)
        assertTrue(adapted.usesMainImageWrapper)
        assertTrue(adapted.userCodeStartLine > 20)
        assertTrue(adapted.source.startsWith("#version 300 es"))
        assertTrue(adapted.source.contains("uniform vec3 iResolution;"))
        assertTrue(adapted.source.contains("uniform sampler2D iChannel0;"))
        assertTrue(adapted.source.contains("uniform float uBass;"))
        assertTrue(adapted.source.contains("uniform float uBrightness;"))
        assertTrue(adapted.source.contains("out vec4 auralisFragColor;"))
        assertTrue(adapted.source.contains("mainImage(color, gl_FragCoord.xy);"))
        assertTrue(adapted.source.contains("clamp(color.rgb, 0.0, 1.0), 1.0"))

        // Offscreen buffer pass must NOT clamp HDR/alpha state
        val bufferAdapted = ShadertoyGlslAdapter.adaptFragmentShader(
            rawFragmentSource = """
                uniform float iTime;
                void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                    fragColor = texture2D(iChannel0, fragCoord / iResolution.xy);
                }
            """.trimIndent(),
            passKind = ShaderPassKind.BUFFER_A
        )
        assertTrue(bufferAdapted.source.contains("auralisFragColor = color;"))
        assertFalse(bufferAdapted.source.contains("clamp(color.rgb"))
        assertTrue(bufferAdapted.source.contains("texture(iChannel0"))
        assertEquals(1, Regex("""uniform\s+float\s+iTime\s*;""").findAll(bufferAdapted.source).count())
        assertTrue(bufferAdapted.notices.any { it.stage == "ADAPT" && !it.isError && it.passKind == ShaderPassKind.BUFFER_A })

        // Legacy void main() + gl_FragColor should map safely
        val rawWithLegacyMain = "#version 300 es\r\nprecision mediump float;\r\nvoid main() {\r\n    gl_FragColor = vec4(1.0);\r\n}\r\n"
        val adaptedDirect = ShadertoyGlslAdapter.adaptFragmentShader(rawWithLegacyMain)
        assertFalse(adaptedDirect.usesMainImageWrapper)
        assertEquals(1, Regex("#version\\s+300\\s+es").findAll(adaptedDirect.source).count())
        assertEquals(1, Regex("void\\s+main\\s*\\(").findAll(adaptedDirect.source).count())
        assertTrue(adaptedDirect.source.contains("#define gl_FragColor auralisFragColor"))
        assertTrue(adaptedDirect.notices.any { it.stage == "ADAPT" && it.message.contains("gl_FragColor") })
    }

    @Test
    fun framebufferBudgetClampsVramAndSelectsFloatFormatOnlyWhenSupported() {
        // 4K screen * 4 ping-pong float buffers exceeds 64 MiB -> must downscale within budget
        val scaled = ShaderFramebufferBudget.computeDimensions(
            surfaceWidth = 3840,
            surfaceHeight = 2160,
            qualityScale = 1.0f,
            passScale = 1.0f,
            maxTextureSize = 4096,
            activeBufferCount = 4,
            pingPongBufferCount = 4,
            bytesPerPixel = ShaderBufferFormat.RGBA16F.bytesPerPixel
        )
        assertTrue(scaled.wasBudgetScaled)
        assertTrue(scaled.estimatedMemoryBytes <= ShaderFramebufferBudget.DEFAULT_MAX_BUDGET_BYTES)
        assertTrue(scaled.width < 3840 && scaled.height < 2160)

        // Clamps to GPU GL_MAX_TEXTURE_SIZE
        val gpuClamped = ShaderFramebufferBudget.computeDimensions(
            surfaceWidth = 2400,
            surfaceHeight = 1080,
            qualityScale = 1.0f,
            passScale = 1.0f,
            maxTextureSize = 1024,
            activeBufferCount = 1,
            pingPongBufferCount = 0,
            bytesPerPixel = 4
        )
        assertTrue(gpuClamped.width <= 1024 && gpuClamped.height <= 1024)

        assertEquals(
            ShaderBufferFormat.RGBA16F,
            ShaderFramebufferPolicy.chooseBufferFormat(
                ShaderBufferFormat.RGBA16F,
                "GL_OES_EGL_image GL_EXT_color_buffer_float"
            )
        )
        assertEquals(
            ShaderBufferFormat.RGBA8,
            ShaderFramebufferPolicy.chooseBufferFormat(
                ShaderBufferFormat.RGBA16F,
                "GL_OES_EGL_image"
            )
        )
    }

    @Test
    fun diagnosticsParserMapsDriverLineNumbersAndPassKindRelativeToUserCode() {
        val log = """
            ERROR: 0:54: 'undefinedVar' : undeclared identifier
            0:56: error: syntax error
            0(57) : error C0000: unexpected token
            WARNING: 0:55: implicit conversion
        """.trimIndent()

        val diags = ShaderDiagnosticsParser.parseInfoLog(
            stage = "FRAGMENT",
            infoLog = log,
            userCodeStartLine = 50,
            passKind = ShaderPassKind.BUFFER_A
        )
        assertEquals(4, diags.size)
        assertEquals(5, diags[0].lineNumber)
        assertTrue(diags[0].isError)
        assertEquals(ShaderPassKind.BUFFER_A, diags[0].passKind)
        assertEquals(7, diags[1].lineNumber)
        assertTrue(diags[1].isError)
        assertEquals(8, diags[2].lineNumber)
        assertTrue(diags[2].isError)
        assertEquals(6, diags[3].lineNumber)
        assertFalse(diags[3].isError)
    }

    @Test
    fun shaderUniformSnapshotComputesBottomLeftShadertoyMouseCoords() {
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
        val nsPerFrame = 16_666_667L
        clock.resetTiming(1_000_000_000L)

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

        clock.stepFrame(now + nsPerFrame, active = false)
        clock.stepFrame(now + 2 * nsPerFrame, active = false)
        assertEquals(timeAtPause, clock.elapsedTimeSec, 1e-6f)
        assertEquals(framesAtPause, clock.frameCount)

        val clampedDt = clock.stepFrame(now + 5_000_000_000L, active = true)
        assertEquals(0.10f, clampedDt, 1e-5f)
        assertEquals(framesAtPause + 1, clock.frameCount)
    }

    @Test
    fun audioAnalysisSourceTracksSmoothedSpectrumAndRevisionStability() {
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
        val revActive = snapshot.snapshotRevision
        assertTrue(revActive > 0L)
        assertTrue(snapshot.isActiveSignal)
        assertTrue(snapshot.bass > 0.05f)
        assertTrue(snapshot.mid > 0.01f)
        assertTrue(snapshot.rms > 0.10f)
        assertTrue(snapshot.peakLeft > 0.40f)
        assertTrue(snapshot.peakRight > 0.40f)
        assertEquals(1.0f, snapshot.stereoCorrelation, 0.01f)
        assertTrue(snapshot.spectrum512.any { it > 0.05f })
        assertTrue(snapshot.smoothedSpectrum512.any { it > 0.01f })
        assertTrue(snapshot.spectrum512.all { it in 0f..1f })

        val outOfPhase = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (0.60 * sin(2.0 * PI * 220.0 * i / sr)).toFloat()
            outOfPhase[i * 2] = s
            outOfPhase[i * 2 + 1] = -s
        }
        analyzer.submitFloatPcm(outOfPhase, outOfPhase.size, sr, 2)
        source.sampleFrame(audioSensitivity = 1.0f, beatSensitivity = 1.0f, outSnapshot = snapshot)
        assertEquals(-1.0f, snapshot.stereoCorrelation, 0.02f)

        analyzer.reset()
        // Decay envelope over enough silent frames until settled
        for (i in 0 until 80) {
            source.sampleFrame(audioSensitivity = 1.0f, beatSensitivity = 1.0f, outSnapshot = snapshot)
        }
        assertFalse(snapshot.isActiveSignal)
        assertEquals(0f, snapshot.rms, 1e-6f)
        val settledRev = snapshot.snapshotRevision
        source.sampleFrame(audioSensitivity = 1.0f, beatSensitivity = 1.0f, outSnapshot = snapshot)
        assertEquals(settledRev, snapshot.snapshotRevision)
    }

    @Test
    fun audioTexturePackerPacks512x2Rgba8LayoutAndProceduralNoiseDeterministically() {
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

        assertEquals(0, bytes[0].toInt() and 0xFF)
        assertEquals(0, bytes[1].toInt() and 0xFF)
        assertEquals(0, bytes[2].toInt() and 0xFF)
        assertEquals(255, bytes[3].toInt() and 0xFF)

        assertEquals(255, bytes[4].toInt() and 0xFF)
        assertEquals(255, bytes[5].toInt() and 0xFF)
        assertEquals(255, bytes[6].toInt() and 0xFF)
        assertEquals(255, bytes[7].toInt() and 0xFF)

        assertEquals(0, bytes[8].toInt() and 0xFF)

        val row1 = AudioTexturePacker.WIDTH * AudioTexturePacker.CHANNELS
        assertEquals(0, bytes[row1].toInt() and 0xFF)
        assertEquals(128, bytes[row1 + 1].toInt() and 0xFF)
        assertEquals(255, bytes[row1 + 2].toInt() and 0xFF)
        assertEquals(255, bytes[row1 + 3].toInt() and 0xFF)

        assertEquals(128, bytes[row1 + 4].toInt() and 0xFF)
        assertEquals(128, bytes[row1 + 5].toInt() and 0xFF)
        assertEquals(0, bytes[row1 + 6].toInt() and 0xFF)
        assertEquals(255, bytes[row1 + 7].toInt() and 0xFF)

        val noiseA = AudioTexturePacker.generateProceduralNoiseRgba8(64)
        val noiseB = AudioTexturePacker.generateProceduralNoiseRgba8(64)
        assertEquals(64 * 64 * 4, noiseA.size)
        assertArrayEquals(noiseA, noiseB)
    }
}
