package com.auralis.audio.visualization.shader

import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.IsfGlslAdapter
import com.auralis.audio.domain.model.IsfInputType
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.IsfInputValueCodec
import com.auralis.audio.domain.model.IsfMetadataParser
import com.auralis.audio.domain.model.IsfPassSizeEvaluator
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderPassGraphBuilder
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.visualization.AuralisVisualizerEngine
import com.auralis.audio.visualization.FoundationVisualizerEngine
import com.auralis.audio.visualization.VisualizerEngineErrorCoordinator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IsfEngineTest {

    @Test
    fun parsesAllSevenInputTypesDefaultsRangesAndEnumeratedLabels() {
        val src = """
            /*{
                "ISF_VERSION": "2",
                "ISFVSN": "2",
                "DESCRIPTION": "Full input showcase",
                "CATEGORIES": ["Generator", "Audio Reactive"],
                "CREDIT": "Auralis Test Suite",
                "CUSTOM_TAG": "preserved",
                "INPUTS": [
                    {
                        "NAME": "intensity",
                        "TYPE": "float",
                        "LABEL": "Glow Intensity",
                        "DEFAULT": 1.25,
                        "MIN": 0.1,
                        "MAX": 2.0,
                        "IDENTITY": 1.0,
                        "CLAMP": true,
                        "EXTRA_ATTR": 42
                    },
                    {
                        "NAME": "blendMode",
                        "TYPE": "long",
                        "LABEL": "Blend Mode",
                        "VALUES": [0, 1, 2],
                        "LABELS": ["Add", "Screen", "Multiply"],
                        "DEFAULT": 1
                    },
                    {
                        "NAME": "harmonicStep",
                        "TYPE": "long",
                        "MIN": 2,
                        "MAX": 16,
                        "DEFAULT": 8
                    },
                    {
                        "NAME": "invertMask",
                        "TYPE": "bool",
                        "LABEL": "Invert",
                        "DEFAULT": true
                    },
                    {
                        "NAME": "center",
                        "TYPE": "point2D",
                        "LABEL": "Center",
                        "DEFAULT": [0.25, 0.75],
                        "MIN": [-1.0, -1.0],
                        "MAX": [1.0, 1.0]
                    },
                    {
                        "NAME": "tintColor",
                        "TYPE": "color",
                        "LABEL": "Tint",
                        "DEFAULT": [0.2, 0.4, 0.8, 0.9]
                    },
                    {
                        "NAME": "inputImage",
                        "TYPE": "image",
                        "LABEL": "Source Image"
                    },
                    {
                        "NAME": "flashEvent",
                        "TYPE": "event",
                        "LABEL": "Flash Pulse"
                    }
                ]
            }*/
            void main() {
                vec4 c = IMG_NORM_PIXEL(inputImage, isf_FragNormCoord);
                gl_FragColor = flashEvent ? vec4(1.0) : mix(c, tintColor, intensity * 0.1);
            }
        """.trimIndent()

        val doc = IsfMetadataParser.parse(src)
        assertTrue(doc.isValidMetadata)
        assertEquals("2", doc.metadata.isfVersion)
        assertEquals("2", doc.metadata.isfvsn)
        assertEquals("Full input showcase", doc.metadata.description)
        assertEquals(listOf("Generator", "Audio Reactive"), doc.metadata.categories)
        assertEquals("Auralis Test Suite", doc.metadata.credit)
        assertEquals("preserved", doc.metadata.unsupportedTopLevelKeys["CUSTOM_TAG"])
        assertEquals(8, doc.metadata.inputs.size)

        val floatIn = doc.metadata.inputs[0]
        assertEquals(IsfInputType.FLOAT, floatIn.type)
        assertEquals("Glow Intensity", floatIn.label)
        assertEquals(1.25f, floatIn.defaultFloat, 0.0001f)
        assertEquals(0.1f, floatIn.minFloat, 0.0001f)
        assertEquals(2.0f, floatIn.maxFloat, 0.0001f)
        val identityFloat = floatIn.identityFloat
            ?: throw AssertionError("Expected identityFloat to be parsed for float input '${floatIn.name}'")
        assertEquals(1.0f, identityFloat, 0.0001f)
        assertTrue(floatIn.clampFloat)
        assertEquals("42", floatIn.unsupportedAttributes["EXTRA_ATTR"])

        val enumLong = doc.metadata.inputs[1]
        assertEquals(IsfInputType.LONG, enumLong.type)
        assertEquals(listOf(0, 1, 2), enumLong.values)
        assertEquals(listOf("Add", "Screen", "Multiply"), enumLong.labels)
        assertEquals(1, enumLong.defaultLong)

        val rangeLong = doc.metadata.inputs[2]
        assertEquals(IsfInputType.LONG, rangeLong.type)
        assertEquals(2, rangeLong.minLong)
        assertEquals(16, rangeLong.maxLong)
        assertEquals(8, rangeLong.defaultLong)

        val boolIn = doc.metadata.inputs[3]
        assertEquals(IsfInputType.BOOL, boolIn.type)
        assertTrue(boolIn.defaultBool)

        val ptIn = doc.metadata.inputs[4]
        assertEquals(IsfInputType.POINT_2D, ptIn.type)
        assertEquals(0.25f, ptIn.defaultPointX, 0.0001f)
        assertEquals(0.75f, ptIn.defaultPointY, 0.0001f)
        assertEquals(-1.0f, ptIn.minPointX, 0.0001f)
        assertEquals(1.0f, ptIn.maxPointY, 0.0001f)

        val colorIn = doc.metadata.inputs[5]
        assertEquals(IsfInputType.COLOR, colorIn.type)
        assertEquals(0.2f, colorIn.defaultColorR, 0.0001f)
        assertEquals(0.4f, colorIn.defaultColorG, 0.0001f)
        assertEquals(0.8f, colorIn.defaultColorB, 0.0001f)
        assertEquals(0.9f, colorIn.defaultColorA, 0.0001f)

        assertEquals(IsfInputType.IMAGE, doc.metadata.inputs[6].type)
        assertEquals(IsfInputType.EVENT, doc.metadata.inputs[7].type)

        // Unknown top-level key and extra attribute are surfaced as diagnostics, never silently dropped
        assertTrue(doc.diagnostics.any { it.message.contains("CUSTOM_TAG") })
        assertTrue(doc.diagnostics.any { it.message.contains("EXTRA_ATTR") })
    }

    @Test
    fun parsesMultipassTargetsPersistentFlagsAndSizeExpressions() {
        val src = """
            /*{
                "ISF_VERSION": "2",
                "DESCRIPTION": "Multipass feedback test",
                "PASSES": [
                    {
                        "TARGET": "trailBuf",
                        "PERSISTENT": true,
                        "WIDTH": "${'$'}WIDTH * 0.5",
                        "HEIGHT": "floor(${'$'}HEIGHT / 2.0)",
                        "FLOAT": true,
                        "FILTER": "NEAREST",
                        "WRAP": "REPEAT"
                    },
                    {}
                ]
            }*/
            void main() {
                if (PASSINDEX == 0) {
                    vec4 prev = IMG_NORM_PIXEL(trailBuf, vv_FragNormCoord);
                    gl_FragColor = prev * 0.9;
                } else {
                    gl_FragColor = IMG_THIS_NORM_PIXEL(trailBuf);
                }
            }
        """.trimIndent()

        val doc = IsfMetadataParser.parse(src)
        assertTrue(doc.isValidMetadata)
        assertEquals(2, doc.metadata.passes.size)

        val p0 = doc.metadata.passes[0]
        assertEquals("trailBuf", p0.target)
        assertTrue(p0.persistent)
        assertTrue(p0.floatTarget)
        assertEquals(ShaderTextureFilter.NEAREST, p0.filter)
        assertEquals(ShaderTextureWrap.REPEAT, p0.wrap)
        assertEquals(960, IsfPassSizeEvaluator.evaluate(p0.widthExpr, 1920, 1080, 1920))
        assertEquals(540, IsfPassSizeEvaluator.evaluate(p0.heightExpr, 1920, 1080, 1080))

        val p1 = doc.metadata.passes[1]
        assertNull(p1.target)
        assertFalse(p1.persistent)

        val def = BuiltInIsfShaders.fromParsedIsfDocument("test_mp", "Test MP", doc)
        val plan = ShaderPassGraphBuilder.build(def)
        assertTrue(plan.isValid)
        assertEquals(2, plan.executionOrder.size)
        assertTrue(plan.hasMultipassBuffers)
        assertEquals(setOf("ISF:trailBuf"), plan.feedbackSlotKeys)
        assertEquals(setOf("ISF:trailBuf"), plan.referencedSlotKeys)
        assertNull(plan.finalTargetSlotKey)
    }

    @Test
    fun detectsNonPersistentFeedbackAndDuplicateTargets() {
        val nonPersistentFeedback = """
            /*{
                "ISF_VERSION": "2",
                "PASSES": [
                    { "TARGET": "bufA", "PERSISTENT": false },
                    {}
                ]
            }*/
            void main() {
                if (PASSINDEX == 0) {
                    gl_FragColor = IMG_NORM_PIXEL(bufA, isf_FragNormCoord);
                } else {
                    gl_FragColor = IMG_NORM_PIXEL(bufA, isf_FragNormCoord);
                }
            }
        """.trimIndent()

        val def1 = BuiltInIsfShaders.fromParsedIsfDocument(
            "warn_fb",
            "Warn Feedback",
            IsfMetadataParser.parse(nonPersistentFeedback)
        )
        val plan1 = ShaderPassGraphBuilder.build(def1)
        assertTrue(plan1.isValid)
        assertTrue(plan1.diagnostics.any { !it.isError && it.message.contains("PERSISTENT=true") })

        val duplicateTarget = """
            /*{
                "ISF_VERSION": "2",
                "PASSES": [
                    { "TARGET": "dupBuf", "PERSISTENT": true },
                    { "TARGET": "dupBuf" }
                ]
            }*/
            void main() {
                gl_FragColor = vec4(1.0);
            }
        """.trimIndent()

        val doc2 = IsfMetadataParser.parse(duplicateTarget)
        assertFalse(doc2.isValidMetadata)
        assertEquals(IsfCompatibilityStatus.UNSUPPORTED, doc2.compatibilityStatus)
        assertTrue(doc2.diagnostics.any { it.isError && it.message.contains("Duplicate ISF PASSES TARGET") })
    }

    @Test
    fun adaptsIsfGlslToGles300WithStandardAndAudioUniforms() {
        val doc = BuiltInIsfShaders.feedbackTrailsIsfShader().resolvedIsfDocument()
            ?: throw AssertionError("Expected resolved ISF document for feedbackTrailsIsfShader")
        val adapted = IsfGlslAdapter.adaptFragmentShader(doc, passIndex = 1)
        assertTrue(adapted.source.startsWith("#version 300 es"))
        assertTrue(adapted.source.contains("uniform int PASSINDEX;"))
        assertTrue(adapted.source.contains("uniform vec2 RENDERSIZE;"))
        assertTrue(adapted.source.contains("uniform float TIME;"))
        assertTrue(adapted.source.contains("uniform float TIMEDELTA;"))
        assertTrue(adapted.source.contains("uniform int FRAMEINDEX;"))
        assertTrue(adapted.source.contains("uniform sampler2D uAuralisAudio;"))
        assertTrue(adapted.source.contains("uniform float uBass;"))
        assertTrue(adapted.source.contains("uniform sampler2D trailBuffer;"))
        assertTrue(adapted.source.contains("#define IMG_NORM_PIXEL"))
        assertTrue(adapted.source.contains("#define IMG_THIS_PIXEL"))
        assertTrue(adapted.source.contains("#define isf_FragNormCoord vUv"))
        assertTrue(adapted.source.contains("#define vv_FragNormCoord vUv"))
        assertTrue(adapted.source.contains("#define gl_FragColor auralisFragColor"))
    }

    @Test
    fun detectsUnsupportedDesktopGlslAndMalformedMetadata() {
        val desktopRectShader = """
            /*{
                "ISF_VERSION": "2",
                "IMPORTED": {
                    "noiseAsset": { "PATH": "noise.png" }
                },
                "INPUTS": [
                    { "NAME": "img", "TYPE": "image" }
                ]
            }*/
            uniform sampler2DRect rectTex;
            varying vec2 legacyVar;
            void main() {
                double d = 1.0;
                gl_FragDepthEXT = 0.5;
                gl_FragColor = texture2DRect(rectTex, isf_FragCoord) * float(d);
            }
        """.trimIndent()

        val doc = IsfMetadataParser.parse(desktopRectShader)
        assertEquals(IsfCompatibilityStatus.UNSUPPORTED, doc.compatibilityStatus)
        assertTrue(doc.metadata.importedAssets.containsKey("noiseAsset"))
        assertTrue(doc.diagnostics.any { it.isError && it.message.contains("sampler2DRect") })
        assertTrue(doc.diagnostics.any { it.isError && it.message.contains("gl_FragDepthEXT") })
        assertTrue(doc.diagnostics.any { it.isError && it.message.contains("double") })
        assertTrue(doc.diagnostics.any { it.isError && it.message.contains("varying") })
        assertTrue(doc.diagnostics.any { !it.isError && it.message.contains("IMPORTED") })

        val missingHeader = IsfMetadataParser.parse("void main() { gl_FragColor = vec4(1.0); }")
        assertFalse(missingHeader.isValidMetadata)
        assertEquals(IsfCompatibilityStatus.UNSUPPORTED, missingHeader.compatibilityStatus)
        assertTrue(missingHeader.diagnostics.any { it.isError })

        val badJson = IsfMetadataParser.parse("/*{ \"ISF_VERSION\": \"2\", \"INPUTS\": [ }*/ void main() {}")
        assertFalse(badJson.isValidMetadata)
        assertEquals(IsfCompatibilityStatus.UNSUPPORTED, badJson.compatibilityStatus)
        assertTrue(badJson.diagnostics.any { it.isError && it.stage == "ISF_META" })

        val badInputRange = """
            /*{
                "ISF_VERSION": "2",
                "INPUTS": [
                    { "NAME": "badFloat", "TYPE": "float", "MIN": 5.0, "MAX": 1.0, "DEFAULT": 3.0 },
                    { "NAME": "missingName", "TYPE": "invalidType" }
                ]
            }*/
            void main() { gl_FragColor = vec4(1.0); }
        """.trimIndent()
        val badRangeDoc = IsfMetadataParser.parse(badInputRange)
        assertFalse(badRangeDoc.isValidMetadata)
        assertTrue(badRangeDoc.diagnostics.any { it.isError && it.message.contains("MIN (5.0) > MAX (1.0)") })
    }

    @Test
    fun builtInIsfShadersAreValidAndRoundTripInputCodec() {
        val allIsf = BuiltInIsfShaders.allBuiltInShaders()
        assertEquals(3, allIsf.size)
        for (shader in allIsf) {
            assertEquals(ShaderFormat.ISF_GLSL, shader.metadata.format)
            assertEquals(IsfCompatibilityStatus.COMPATIBLE, shader.metadata.compatibilityStatus)
            val plan = ShaderPassGraphBuilder.build(shader)
            assertTrue("Plan failed for ${shader.metadata.name}: ${plan.diagnostics}", plan.isValid)
        }

        val imageWarp = BuiltInIsfShaders.imageWarpIsfShader()
        val imageWarpDoc = imageWarp.resolvedIsfDocument()
            ?: throw AssertionError("Expected resolved ISF document for imageWarpIsfShader")
        val imageWarpInputs = imageWarpDoc.metadata.inputs
        val modifiedImageWarp = mapOf(
            "warpAmount" to IsfInputValue.FloatValue(0.85f),
            "chromaShift" to IsfInputValue.FloatValue(0.04f),
            "blendMode" to IsfInputValue.LongValue(2),
            "audioOverlay" to IsfInputValue.BoolValue(false),
            "centerOrigin" to IsfInputValue.Point2DValue(0.2f, 0.8f),
            "inputImage" to IsfInputValue.ImageValue(IsfInputValue.AUDIO_TEXTURE_URI, "Audio FFT")
        )
        val encodedImageWarp = IsfInputValueCodec.serialize(modifiedImageWarp)
        val decodedImageWarp = IsfInputValueCodec.deserialize(encodedImageWarp, imageWarpInputs)

        assertEquals(imageWarpInputs.size, decodedImageWarp.size)
        assertEquals(0.85f, decodedImageWarp.requireValue<IsfInputValue.FloatValue>("warpAmount").value, 0.0001f)
        assertEquals(0.04f, decodedImageWarp.requireValue<IsfInputValue.FloatValue>("chromaShift").value, 0.0001f)
        assertEquals(2, decodedImageWarp.requireValue<IsfInputValue.LongValue>("blendMode").value)
        assertFalse(decodedImageWarp.requireValue<IsfInputValue.BoolValue>("audioOverlay").value)
        val decodedOrigin = decodedImageWarp.requireValue<IsfInputValue.Point2DValue>("centerOrigin")
        assertEquals(0.2f, decodedOrigin.x, 0.0001f)
        assertEquals(0.8f, decodedOrigin.y, 0.0001f)
        val decodedImage = decodedImageWarp.requireValue<IsfInputValue.ImageValue>("inputImage")
        assertEquals(IsfInputValue.AUDIO_TEXTURE_URI, decodedImage.uriString)
        assertEquals("Audio FFT", decodedImage.displayName)

        // Verify remaining built-in ISF types (including color & event) round-trip cleanly on pulseGridIsfShader
        val pulseGrid = BuiltInIsfShaders.pulseGridIsfShader()
        val pulseGridDoc = pulseGrid.resolvedIsfDocument()
            ?: throw AssertionError("Expected resolved ISF document for pulseGridIsfShader")
        val pulseInputs = pulseGridDoc.metadata.inputs
        val modifiedPulse = mapOf(
            "gridDensity" to IsfInputValue.FloatValue(28.5f),
            "paletteMode" to IsfInputValue.LongValue(1),
            "mirrorWave" to IsfInputValue.BoolValue(false),
            "focusPoint" to IsfInputValue.Point2DValue(0.3f, 0.7f),
            "accentColor" to IsfInputValue.ColorValue(0.1f, 0.2f, 0.3f, 0.4f),
            "shockwaveBurst" to IsfInputValue.EventValue(triggerCount = 3L)
        )
        val encodedPulse = IsfInputValueCodec.serialize(modifiedPulse)
        val decodedPulse = IsfInputValueCodec.deserialize(encodedPulse, pulseInputs)

        assertEquals(pulseInputs.size, decodedPulse.size)
        assertEquals(28.5f, decodedPulse.requireValue<IsfInputValue.FloatValue>("gridDensity").value, 0.0001f)
        assertEquals(1, decodedPulse.requireValue<IsfInputValue.LongValue>("paletteMode").value)
        assertFalse(decodedPulse.requireValue<IsfInputValue.BoolValue>("mirrorWave").value)
        val decodedFocus = decodedPulse.requireValue<IsfInputValue.Point2DValue>("focusPoint")
        assertEquals(0.3f, decodedFocus.x, 0.0001f)
        assertEquals(0.7f, decodedFocus.y, 0.0001f)
        val decodedColor = decodedPulse.requireValue<IsfInputValue.ColorValue>("accentColor")
        assertEquals(0.1f, decodedColor.r, 0.0001f)
        assertEquals(0.2f, decodedColor.g, 0.0001f)
        assertEquals(0.3f, decodedColor.b, 0.0001f)
        assertEquals(0.4f, decodedColor.a, 0.0001f)
        assertEquals(0L, decodedPulse.requireValue<IsfInputValue.EventValue>("shockwaveBurst").triggerCount)
    }

    @Test
    fun preservesUnquotedExtraMetadataStringsAndClampsCodecEdgeCases() {
        val longCustomValue = "custom-metadata-string-that-exceeds-sixty-characters-without-truncation"
        val src = """
            /*{
                "ISF_VERSION": "2",
                "CUSTOM_TAG": "preserved",
                "LONG_CUSTOM_TAG": "$longCustomValue",
                "CUSTOM_BOOL": true,
                "PASSES": [
                    {
                        "TARGET": "fxBuf",
                        "PASS_NOTE": "pass-extra-note"
                    },
                    {}
                ],
                "INPUTS": [
                    {
                        "NAME": "gain",
                        "TYPE": "float",
                        "MIN": 0.2,
                        "MAX": 1.5,
                        "DEFAULT": 0.8,
                        "EXTRA_STR": "unquoted-attr",
                        "EXTRA_NUM": 7
                    },
                    {
                        "NAME": "mode",
                        "TYPE": "long",
                        "VALUES": [10, 20, 30],
                        "LABELS": ["Low", "Mid", "High"],
                        "DEFAULT": 20
                    },
                    {
                        "NAME": "enabled",
                        "TYPE": "bool",
                        "DEFAULT": true
                    },
                    {
                        "NAME": "anchor",
                        "TYPE": "point2D",
                        "MIN": [-1.0, 0.0],
                        "MAX": [1.0, 2.0],
                        "DEFAULT": [0.0, 1.0]
                    },
                    {
                        "NAME": "tint",
                        "TYPE": "color",
                        "DEFAULT": [0.25, 0.5, 0.75, 1.0]
                    },
                    {
                        "NAME": "tex",
                        "TYPE": "image"
                    },
                    {
                        "NAME": "pulse",
                        "TYPE": "event"
                    }
                ]
            }*/
            void main() {
                gl_FragColor = IMG_THIS_NORM_PIXEL(fxBuf);
            }
        """.trimIndent()

        val doc = IsfMetadataParser.parse(src)
        assertTrue(doc.isValidMetadata)
        assertEquals("preserved", doc.metadata.unsupportedTopLevelKeys["CUSTOM_TAG"])
        assertEquals(longCustomValue, doc.metadata.unsupportedTopLevelKeys["LONG_CUSTOM_TAG"])
        assertEquals("true", doc.metadata.unsupportedTopLevelKeys["CUSTOM_BOOL"])
        assertEquals("pass-extra-note", doc.metadata.passes[0].extraAttributes["PASS_NOTE"])
        assertEquals("unquoted-attr", doc.metadata.inputs[0].unsupportedAttributes["EXTRA_STR"])
        assertEquals("7", doc.metadata.inputs[0].unsupportedAttributes["EXTRA_NUM"])

        val inputs = doc.metadata.inputs
        // Null and blank payloads fall back cleanly to declared defaults for all 7 types
        val nullDecoded = IsfInputValueCodec.deserialize(null, inputs)
        assertEquals(0.8f, nullDecoded.requireValue<IsfInputValue.FloatValue>("gain").value, 0.0001f)
        assertEquals(20, nullDecoded.requireValue<IsfInputValue.LongValue>("mode").value)
        assertTrue(nullDecoded.requireValue<IsfInputValue.BoolValue>("enabled").value)
        assertEquals(1.0f, nullDecoded.requireValue<IsfInputValue.Point2DValue>("anchor").y, 0.0001f)
        assertEquals(0.75f, nullDecoded.requireValue<IsfInputValue.ColorValue>("tint").b, 0.0001f)
        assertNull(nullDecoded.requireValue<IsfInputValue.ImageValue>("tex").uriString)
        assertEquals(0L, nullDecoded.requireValue<IsfInputValue.EventValue>("pulse").triggerCount)

        // Unknown keys, out-of-range values, invalid enum entries, and pipe-escaped image URIs
        val dirtyPayload = listOf(
            "F:unknownKey:9.0",
            "F:gain:99.0",
            "L:mode:999",
            "B:enabled:notABool",
            "P:anchor:-5.0,9.0",
            "C:tint:-0.5,0.5,2.0,0.8",
            "I:tex:content://media/img%7C1|My Photo"
        ).joinToString("\n")
        val sanitized = IsfInputValueCodec.deserialize(dirtyPayload, inputs)
        assertFalse(sanitized.containsKey("unknownKey"))
        assertEquals(1.5f, sanitized.requireValue<IsfInputValue.FloatValue>("gain").value, 0.0001f)
        assertEquals(20, sanitized.requireValue<IsfInputValue.LongValue>("mode").value)
        assertTrue(sanitized.requireValue<IsfInputValue.BoolValue>("enabled").value)
        val clampedPt = sanitized.requireValue<IsfInputValue.Point2DValue>("anchor")
        assertEquals(-1.0f, clampedPt.x, 0.0001f)
        assertEquals(2.0f, clampedPt.y, 0.0001f)
        val clampedCol = sanitized.requireValue<IsfInputValue.ColorValue>("tint")
        assertEquals(0.0f, clampedCol.r, 0.0001f)
        assertEquals(1.0f, clampedCol.b, 0.0001f)
        val decodedTex = sanitized.requireValue<IsfInputValue.ImageValue>("tex")
        assertEquals("content://media/img|1", decodedTex.uriString)
        assertEquals("My Photo", decodedTex.displayName)
    }

    private inline fun <reified T : IsfInputValue> Map<String, IsfInputValue>.requireValue(name: String): T {
        val raw = this[name]
            ?: throw AssertionError("Missing ISF input value for '$name' (available: $keys)")
        return raw as? T
            ?: throw AssertionError("Expected ${T::class.simpleName} for '$name', but got ${raw::class.simpleName}")
    }

    @Test
    fun errorCoordinatorAndFoundationEngineIsolateIsfFromShadertoyAndOscilloscopes() = runBlocking {
        val coordinator = VisualizerEngineErrorCoordinator()
        var state = VisualizerState(
            enabled = true,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.ISF_ENGINE),
            visualizationMode = VisualizationEngineMode.ISF_ENGINE
        )

        coordinator.onIsfEngineError("ISF compile failed: undefined symbol")
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("ISF compile failed: undefined symbol", state.lastErrorMessage)

        // Switching to Shadertoy preserves healthy Shadertoy state without clearing ISF error
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.SHADER_ENGINE)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)

        // Switching to Classic Oscilloscope preserves healthy Oscilloscope state
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)

        // Switching back to ISF_ENGINE restores the ISF error
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.ISF_ENGINE)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("ISF compile failed: undefined symbol", state.lastErrorMessage)

        // Clearing ISF error restores READY
        coordinator.onIsfEngineError(null)
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)

        // FoundationVisualizerEngine preserves separate Shadertoy and ISF selections across switches
        val engine = FoundationVisualizerEngine()
        engine.setActiveShader(BuiltInTestShaders.multipassAuroraEchoShader())
        engine.setVisualizationMode(VisualizationEngineMode.ISF_ENGINE)
        assertEquals(BuiltInIsfShaders.DEFAULT_ISF_SHADER_ID, engine.visualizerState.value.activeShaderId)
        engine.setActiveShader(BuiltInIsfShaders.feedbackTrailsIsfShader())
        assertEquals(BuiltInIsfShaders.MULTIPASS_ISF_SHADER_ID, engine.visualizerState.value.activeIsfShaderId)
        assertTrue(engine.visualizerState.value.activeShaderUsesFeedback)

        engine.setVisualizationMode(VisualizationEngineMode.SHADER_ENGINE)
        assertEquals(BuiltInTestShaders.DEFAULT_MULTIPASS_SHADER_ID, engine.visualizerState.value.activeShaderId)

        engine.setVisualizationMode(VisualizationEngineMode.ISF_ENGINE)
        assertEquals(BuiltInIsfShaders.MULTIPASS_ISF_SHADER_ID, engine.visualizerState.value.activeShaderId)
        assertEquals(ShaderFormat.ISF_GLSL, engine.visualizerState.value.activeShaderFormat)
    }
}
