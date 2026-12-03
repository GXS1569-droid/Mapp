package com.auralis.audio.visualization

import android.opengl.GLES30
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class MilkDropCustomShapeTexturingTest {

    private class FakeTextureAssetSource(
        private val files: Map<String, ByteArray?> = emptyMap()
    ) : TextureAssetSource {
        override fun list(path: String): List<String> {
            val prefix = if (path.isEmpty()) "" else "${path.trimEnd('/')}/"
            return files.keys
                .filter { it.startsWith(prefix) }
                .map { it.removePrefix(prefix).substringBefore('/') }
                .distinct()
                .sorted()
        }

        override fun openBytes(path: String): ByteArray? = files[path]
    }

    private class FakeGlTextureBackend(
        private val rejectDecodeBytes: Set<String> = emptySet()
    ) : GlTextureBackend {
        var nextTexId = 200
        var nextSamplerId = 700
        val deletedTextureIds = mutableListOf<Int>()
        val deletedSamplerIds = mutableListOf<Int>()
        val boundCalls = mutableListOf<BoundCall>()
        val unboundUnits = mutableListOf<Int>()
        var lastActiveUnit = -1

        data class BoundCall(
            val unit: Int,
            val glTarget: Int,
            val textureId: Int,
            val samplerId: Int
        )

        override fun uploadEncodedImage2d(bytes: ByteArray, maxSize: Int): UploadedTextureSpec? {
            val tag = runCatching { bytes.toString(Charsets.UTF_8) }.getOrDefault("")
            if (bytes.isEmpty() || tag in rejectDecodeBytes) return null
            return UploadedTextureSpec(textureId = nextTexId++, width = 128, height = 128)
        }

        override fun uploadRgba2d(width: Int, height: Int, rgba: ByteArray): Int = nextTexId++

        override fun uploadRgba3d(width: Int, height: Int, depth: Int, rgba: ByteArray): Int = nextTexId++

        override fun createSampler(filter: MilkDropTextureFilter, wrap: MilkDropTextureWrap): Int = nextSamplerId++

        override fun bindTextureUnit(unit: Int, glTarget: Int, textureId: Int, samplerId: Int) {
            boundCalls.add(BoundCall(unit, glTarget, textureId, samplerId))
        }

        override fun unbindSamplerUnit(unit: Int) {
            unboundUnits.add(unit)
        }

        override fun setActiveTextureUnit(unit: Int) {
            lastActiveUnit = unit
        }

        override fun deleteTextures(ids: IntArray) {
            deletedTextureIds.addAll(ids.toList())
        }

        override fun deleteSamplers(ids: IntArray) {
            deletedSamplerIds.addAll(ids.toList())
        }
    }

    @Test
    fun parserPreservesTexAngTexZoomAndOptionalTextureRef() {
        val raw = """
            [preset00]
            name=Textured Custom Shape Parse Test
            fDecay=0.98
            shapecode_0_enabled=1
            shapecode_0_sides=12
            shapecode_0_textured=1
            shapecode_0_tex_ang=1.570796
            shapecode_0_tex_zoom=0.250000
            shapecode_0_r=0.800
            shapecode_0_a=0.900
            shapecode_1_enabled=1
            shapecode_1_sides=6
            shapecode_1_textured=1
            shapecode_1_tex_ang=-0.500
            shapecode_1_tex_zoom=2.400
            shapecode_1_image=sampler_pw_cells
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw, availableTextureNames = setOf("cells"))
        assertNotNull(parsed)
        assertEquals(2, parsed!!.customShapes.size)

        val shape0 = parsed.customShapes[0]
        assertTrue(shape0.textured)
        assertEquals(1.570796f, shape0.texAng, 1e-5f)
        assertEquals(0.25f, shape0.texZoom, 1e-5f)
        assertNull(shape0.textureRef)

        val shape1 = parsed.customShapes[1]
        assertTrue(shape1.textured)
        assertEquals(-0.5f, shape1.texAng, 1e-5f)
        assertEquals(2.4f, shape1.texZoom, 1e-5f)
        assertEquals("sampler_pw_cells", shape1.textureRef)

        assertTrue(parsed.supportedFeatures.any { it.contains("Textured custom shapes") })
        assertTrue(parsed.externalTextureRefs.contains("cells"))
        assertTrue(parsed.missingTextureRefs.isEmpty())
    }

    @Test
    fun parserAppliesMilkDropDefaultsWhenTexFieldsAreMissing() {
        val raw = """
            [preset00]
            name=Default Shape Tex Fields
            fDecay=0.98
            shapecode_0_enabled=1
            shapecode_0_sides=8
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw)!!
        assertEquals(1, parsed.customShapes.size)
        val shape = parsed.customShapes[0]
        assertFalse(shape.textured)
        assertEquals(0f, shape.texAng, 1e-6f)
        assertEquals(1.0f, shape.texZoom, 1e-6f)
        assertNull(shape.textureRef)
    }

    @Test
    fun evaluatorSupportsDynamicTexAngTexZoomAndSanitizesZeroTexZoom() {
        val raw = """
            [preset00]
            name=EEL Textured Shape Test
            fDecay=0.98
            shapecode_0_enabled=1
            shapecode_0_sides=6
            shapecode_0_textured=0
            shapecode_0_tex_ang=0.25
            shapecode_0_tex_zoom=1.25
            shapecode_0_r=0.9
            shapecode_0_g=0.5
            shapecode_0_b=0.2
            shapecode_0_a=0.8
            shape_0_per_frame1=textured = above(bass, 0.4);
            shape_0_per_frame2=tex_ang = tex_ang + 0.75 * time;
            shape_0_per_frame3=tex_zoom = if(above(mid, 0.5), 2.0, 0.0);
            shape_0_per_frame4=x = 0.6;
            shape_0_per_frame5=rad = 0.35;
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw)!!
        val evaluator = MilkDropExpressionEvaluator()
        evaluator.reset(parsed)

        // Frame 1: bass=0.8 -> textured=true, mid=0.9 -> tex_zoom=2.0, time=2.0 -> tex_ang=1.75
        evaluator.evaluateFrame(parsed, 2.0, 10, 60.0, 0.8, 0.9, 0.2, 0.8, 0.9, 0.2)
        val scratch22 = FloatArray(22)
        assertTrue(evaluator.evaluateCustomShapeInto(0, instance = 0, scratch22))
        assertEquals(0.6f, scratch22[0], 1e-5f)
        assertEquals(0.35f, scratch22[2], 1e-5f)
        assertEquals(0.9f, scratch22[4], 1e-5f)
        assertEquals(0.8f, scratch22[7], 1e-5f)
        assertEquals(1f, scratch22[19], 1e-5f)
        assertEquals(1.75f, scratch22[20], 1e-5f)
        assertEquals(2.0f, scratch22[21], 1e-5f)

        val evaluated = evaluator.evaluateCustomShape(0)!!
        assertTrue(evaluated.textured)
        assertEquals(1.75f, evaluated.texAng, 1e-5f)
        assertEquals(2.0f, evaluated.texZoom, 1e-5f)

        // Frame 2: bass=0.1 -> textured=false, mid=0.1 -> raw tex_zoom=0.0 -> clamped to MIN_TEX_ZOOM
        evaluator.evaluateFrame(parsed, 1.0, 11, 60.0, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1)
        assertTrue(evaluator.evaluateCustomShapeInto(0, instance = 0, scratch22))
        assertEquals(0f, scratch22[19], 1e-5f)
        assertEquals(MilkDropCustomShapeGeometry.MIN_TEX_ZOOM, scratch22[21], 1e-6f)
    }

    @Test
    fun textureUvRotationAndZoomCalculateCorrectCoordinatesAndFanVertices() {
        // Unrotated, tex_zoom = 1.0 on 4-sided shape -> vertex 0 at (1.0, 0.5), vertex 1 at (0.5, 1.0)
        val uv0 = MilkDropCustomShapeGeometry.computeRimUv(0, sides = 4, texAng = 0f, texZoom = 1.0f)
        assertEquals(1.0f, uv0.first, 1e-5f)
        assertEquals(0.5f, uv0.second, 1e-5f)

        val uv1 = MilkDropCustomShapeGeometry.computeRimUv(1, sides = 4, texAng = 0f, texZoom = 1.0f)
        assertEquals(0.5f, uv1.first, 1e-5f)
        assertEquals(1.0f, uv1.second, 1e-5f)

        // Larger tex_zoom (2.0) zooms IN on texture (half UV radius = 0.25 around center 0.5)
        val zoomedIn = MilkDropCustomShapeGeometry.computeRimUv(0, sides = 4, texAng = 0f, texZoom = 2.0f)
        assertEquals(0.75f, zoomedIn.first, 1e-5f)
        assertEquals(0.5f, zoomedIn.second, 1e-5f)

        // Smaller tex_zoom (0.5) tiles / zooms OUT (UV radius = 1.0 around center 0.5 -> wraps past 0..1)
        val zoomedOut = MilkDropCustomShapeGeometry.computeRimUv(0, sides = 4, texAng = 0f, texZoom = 0.5f)
        assertEquals(1.5f, zoomedOut.first, 1e-5f)
        assertEquals(0.5f, zoomedOut.second, 1e-5f)

        // Zero, negative, NaN, and infinite tex_zoom values sanitize safely without division by zero
        assertEquals(MilkDropCustomShapeGeometry.MIN_TEX_ZOOM, MilkDropCustomShapeGeometry.sanitizeTexZoom(0f), 1e-6f)
        assertEquals(-MilkDropCustomShapeGeometry.MIN_TEX_ZOOM, MilkDropCustomShapeGeometry.sanitizeTexZoom(-0.001f), 1e-6f)
        assertEquals(-2.0f, MilkDropCustomShapeGeometry.sanitizeTexZoom(-2.0f), 1e-6f)
        assertEquals(1.0f, MilkDropCustomShapeGeometry.sanitizeTexZoom(Float.NaN), 1e-6f)
        assertEquals(1.0f, MilkDropCustomShapeGeometry.sanitizeTexZoom(Float.POSITIVE_INFINITY), 1e-6f)
        assertEquals(1.0f, MilkDropCustomShapeGeometry.sanitizeTexZoom(Float.NEGATIVE_INFINITY), 1e-6f)
        assertEquals(MilkDropCustomShapeGeometry.MAX_TEX_ZOOM, MilkDropCustomShapeGeometry.sanitizeTexZoom(500f), 1e-6f)

        // Rotate UVs by +90 deg (PI/2) independently of geometric shape rotation
        val rotated = MilkDropCustomShapeGeometry.computeRimUv(
            vertexIndex = 0,
            sides = 4,
            texAng = (PI / 2.0).toFloat(),
            texZoom = 1.0f
        )
        assertEquals(0.5f, rotated.first, 1e-5f)
        assertEquals(1.0f, rotated.second, 1e-5f)

        // Full triangle-fan vertex generation preserves position ang, tex_ang/tex_zoom, and RGBA gradient
        val out = FloatArray(128 * MilkDropCustomShapeGeometry.FLOATS_PER_VERTEX)
        val vertexCount = MilkDropCustomShapeGeometry.writeTexturedFanVertices(
            out = out,
            cxNdc = 0.2f,
            cyNdc = -0.3f,
            rx = 0.4f,
            ry = 0.5f,
            sides = 4,
            ang = 0f,
            texAng = (PI / 2.0).toFloat(),
            texZoom = 2.0f,
            r = 1.0f,
            g = 0.8f,
            b = 0.6f,
            a = 0.9f,
            r2 = 0.2f,
            g2 = 0.3f,
            b2 = 0.4f,
            a2 = 0.5f
        )
        assertEquals(6, vertexCount)
        // Center vertex
        assertEquals(0.2f, out[0], 1e-5f)
        assertEquals(-0.3f, out[1], 1e-5f)
        assertEquals(0.5f, out[2], 1e-5f)
        assertEquals(0.5f, out[3], 1e-5f)
        assertEquals(1.0f, out[4], 1e-5f)
        assertEquals(0.9f, out[7], 1e-5f)
        // First rim vertex (vertexIndex = 0): geometric pos at angle 0 -> (cx + rx, cy), UV rotated by +PI/2 & zoom 2 -> (0.5, 0.75)
        val v1 = MilkDropCustomShapeGeometry.FLOATS_PER_VERTEX
        assertEquals(0.6f, out[v1 + 0], 1e-5f)
        assertEquals(-0.3f, out[v1 + 1], 1e-5f)
        assertEquals(0.5f, out[v1 + 2], 1e-5f)
        assertEquals(0.75f, out[v1 + 3], 1e-5f)
        assertEquals(0.2f, out[v1 + 4], 1e-5f)
        assertEquals(0.5f, out[v1 + 7], 1e-5f)
    }

    @Test
    fun textureManagerResolvesMainFeedbackExternalAndSafeFallbackForShapesWithoutLeaks() {
        val fakeSource = FakeTextureAssetSource(
            mapOf(
                "milk_textures/cells.jpg" to "cells-data".toByteArray(),
                "milk_textures/broken.png" to "corrupt-data".toByteArray()
            )
        )
        val backend = FakeGlTextureBackend(rejectDecodeBytes = setOf("corrupt-data"))
        val manager = MilkDropTextureManager(assetSource = fakeSource, glBackend = backend)
        manager.onGlContextReady(TextureCapabilityInfo(glEsMajorVersion = 3, max3dTextureSize = 64))

        // 1. Standard MilkDrop shape (null textureRef) binds main feedback FBO texture
        val mainBinding = manager.resolveCustomShapeTexture(
            textureRef = null,
            mainFeedbackTexId = 42,
            defaultWrap = MilkDropTextureWrap.WRAP
        )
        assertEquals(GLES30.GL_TEXTURE_2D, mainBinding.glTarget)
        assertEquals(42, mainBinding.textureId)
        assertEquals(TextureAssetOrigin.MAIN_FEEDBACK, mainBinding.origin)
        assertFalse(mainBinding.isFallback)

        // 2. Explicit valid external texture binds uploaded external texture
        val cellsBinding = manager.resolveCustomShapeTexture(
            textureRef = "sampler_pw_cells",
            mainFeedbackTexId = 42
        )
        assertEquals(GLES30.GL_TEXTURE_2D, cellsBinding.glTarget)
        assertEquals(TextureAssetOrigin.EXTERNAL_ASSET, cellsBinding.origin)
        assertFalse(cellsBinding.isFallback)
        assertTrue(cellsBinding.textureId > 0)

        // 3. Explicit built-in 2D noise texture resolves safely
        val noiseBinding = manager.resolveCustomShapeTexture(
            textureRef = "sampler_fw_noise_lq",
            mainFeedbackTexId = 42
        )
        assertEquals(GLES30.GL_TEXTURE_2D, noiseBinding.glTarget)
        assertEquals(TextureAssetOrigin.PROCEDURAL_NOISE_2D, noiseBinding.origin)
        assertFalse(noiseBinding.isFallback)

        // 4. Missing, corrupt, traversal, reserved blur, and 3D volume refs all use 2D neutral fallback safely
        val missingBinding = manager.resolveCustomShapeTexture("sampler_missing_tex", mainFeedbackTexId = 42)
        val corruptBinding = manager.resolveCustomShapeTexture("sampler_broken", mainFeedbackTexId = 42)
        val invalidPathBinding = manager.resolveCustomShapeTexture("../secret.png", mainFeedbackTexId = 42)
        val reservedBlurBinding = manager.resolveCustomShapeTexture("sampler_fc_blur1", mainFeedbackTexId = 42)
        val unsupported3dBinding = manager.resolveCustomShapeTexture("sampler_fw_noisevol_hq", mainFeedbackTexId = 42)

        for (fb in listOf(missingBinding, corruptBinding, invalidPathBinding, reservedBlurBinding, unsupported3dBinding)) {
            assertEquals(GLES30.GL_TEXTURE_2D, fb.glTarget)
            assertTrue(fb.isFallback)
            assertTrue(fb.textureId > 0)
        }
        assertEquals(TextureAssetOrigin.RESERVED_BLUR, reservedBlurBinding.origin)

        // Repeated calls do not duplicate diagnostic entries
        val diagCountAfterFirstPass = manager.getDiagnostics().size
        manager.resolveCustomShapeTexture("sampler_missing_tex", mainFeedbackTexId = 42)
        manager.resolveCustomShapeTexture("sampler_fc_blur1", mainFeedbackTexId = 42)
        manager.resolveCustomShapeTexture("sampler_fw_noisevol_hq", mainFeedbackTexId = 42)
        manager.resolveCustomShapeTexture("../secret.png", mainFeedbackTexId = 42)
        assertEquals(diagCountAfterFirstPass, manager.getDiagnostics().size)

        // Binding & unbinding cleans up sampler unit 0
        manager.bindCustomShapeTexture(cellsBinding, unit = 0)
        assertEquals(GLES30.GL_TEXTURE_2D, backend.boundCalls.last().glTarget)
        assertEquals(cellsBinding.textureId, backend.boundCalls.last().textureId)
        manager.unbindCustomShapeTexture(unit = 0)
        assertTrue(backend.unboundUnits.contains(0))

        // Diagnostics recorded without uncaught exceptions, and GL release frees all textures & samplers
        assertTrue(manager.getDiagnostics().any { it.contains("blur1") })
        assertTrue(manager.getDiagnostics().any { it.contains("3D volume") })
        manager.releaseGlResources()
        assertTrue(backend.deletedTextureIds.isNotEmpty())
        assertTrue(backend.deletedSamplerIds.isNotEmpty())
        assertEquals(0, manager.getCachedTextureCount())
    }

    @Test
    fun untexturedCustomShapesAndBuiltInPresetsPreserveExistingBehavior() {
        val raw = """
            [preset00]
            name=Untextured Shape Compatibility
            fDecay=0.97
            shapecode_0_enabled=1
            shapecode_0_sides=5
            shapecode_0_textured=0
            shapecode_0_x=0.35
            shapecode_0_y=0.72
            shapecode_0_rad=0.22
            shapecode_0_r=0.95
            shapecode_0_g=0.45
            shapecode_0_b=0.15
            shapecode_0_a=0.85
            shapecode_0_r2=0.15
            shapecode_0_g2=0.25
            shapecode_0_b2=0.95
            shapecode_0_a2=0.10
            shapecode_0_border_a=0.60
            shape_0_per_frame1=ang = ang + 0.5;
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw)!!
        val evaluator = MilkDropExpressionEvaluator()
        evaluator.reset(parsed)
        evaluator.evaluateFrame(parsed, 1.0, 1, 60.0, 0.5, 0.3, 0.2, 0.5, 0.3, 0.2)

        // Legacy 20-element scratch array callers continue to work cleanly
        val legacyScratch = FloatArray(20)
        assertTrue(evaluator.evaluateCustomShapeInto(0, instance = 0, legacyScratch))
        assertEquals(0.35f, legacyScratch[0], 1e-5f)
        assertEquals(0.72f, legacyScratch[1], 1e-5f)
        assertEquals(0.22f, legacyScratch[2], 1e-5f)
        assertEquals(0.5f, legacyScratch[3], 1e-5f)
        assertEquals(0.85f, legacyScratch[7], 1e-5f)
        assertEquals(0.10f, legacyScratch[12], 1e-5f)
        assertEquals(0.60f, legacyScratch[16], 1e-5f)
        assertEquals(0f, legacyScratch[19], 1e-5f)

        // Built-in presets still parse, remain untextured, and evaluate cleanly
        for (entry in BuiltInMilkDropPresets.entries) {
            val builtInParsed = MilkDropPresetParser.parse(entry.rawMilk, entry.id)
            assertNotNull("Built-in preset failed to parse: ${entry.id}", builtInParsed)
            val preset = builtInParsed!!
            assertTrue(
                "Built-in preset custom shapes must remain untextured: ${entry.id}",
                preset.customShapes.all { !it.textured && it.textureRef == null }
            )
            evaluator.reset(preset)
            evaluator.evaluateFrame(preset, 1.0, 1, 60.0, 0.5, 0.3, 0.2, 0.5, 0.3, 0.2)
            for (shape in preset.customShapes) {
                assertTrue(evaluator.evaluateCustomShapeInto(shape.index, instance = 0, legacyScratch))
                assertEquals(0f, legacyScratch[19], 1e-5f)
            }
        }
    }
}
