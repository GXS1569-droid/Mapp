package com.auralis.audio.visualization

import android.opengl.GLES30
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MilkDropTextureManagerTest {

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
        private val fail3dUpload: Boolean = false,
        private val rejectDecodeBytes: Set<String> = emptySet()
    ) : GlTextureBackend {
        var nextTexId = 100
        var nextSamplerId = 500
        var uploadImageCalls = 0
        var upload2dCalls = 0
        var upload3dCalls = 0
        val deletedTextureIds = mutableListOf<Int>()
        val deletedSamplerIds = mutableListOf<Int>()
        val boundHistory = mutableListOf<BoundCall>()
        val unboundSamplerUnits = mutableListOf<Int>()
        var lastActiveUnit = -1

        data class BoundCall(
            val unit: Int,
            val glTarget: Int,
            val textureId: Int,
            val samplerId: Int
        )

        override fun uploadEncodedImage2d(bytes: ByteArray, maxSize: Int): UploadedTextureSpec? {
            uploadImageCalls++
            val tag = runCatching { bytes.toString(Charsets.UTF_8) }.getOrDefault("")
            if (bytes.isEmpty() || tag in rejectDecodeBytes) return null
            return UploadedTextureSpec(textureId = nextTexId++, width = 128, height = 128)
        }

        override fun uploadRgba2d(width: Int, height: Int, rgba: ByteArray): Int {
            upload2dCalls++
            return nextTexId++
        }

        override fun uploadRgba3d(width: Int, height: Int, depth: Int, rgba: ByteArray): Int {
            upload3dCalls++
            if (fail3dUpload) return 0
            return nextTexId++
        }

        override fun createSampler(filter: MilkDropTextureFilter, wrap: MilkDropTextureWrap): Int {
            return nextSamplerId++
        }

        override fun bindTextureUnit(unit: Int, glTarget: Int, textureId: Int, samplerId: Int) {
            boundHistory.add(BoundCall(unit, glTarget, textureId, samplerId))
        }

        override fun unbindSamplerUnit(unit: Int) {
            unboundSamplerUnits.add(unit)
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
    fun samplerPrefixParsingRecognizesAllPrefixesAndPreservesFilterAndWrap() {
        val pwNoise = MilkDropPresetParser.parseSamplerReference("sampler_pw_noise_lq")
        assertEquals("pw", pwNoise.prefix)
        assertEquals("noise_lq", pwNoise.resolvedName)
        assertEquals(MilkDropTextureFilter.POINT, pwNoise.filter)
        assertEquals(MilkDropTextureWrap.WRAP, pwNoise.wrap)
        assertEquals(MilkDropSamplerCategory.NOISE_2D, pwNoise.category)

        val pcMain = MilkDropPresetParser.parseSamplerReference("sampler_PC_main")
        assertEquals("pc", pcMain.prefix)
        assertEquals("main", pcMain.resolvedName)
        assertEquals(MilkDropTextureFilter.POINT, pcMain.filter)
        assertEquals(MilkDropTextureWrap.CLAMP, pcMain.wrap)
        assertEquals(MilkDropSamplerCategory.MAIN_FEEDBACK, pcMain.category)

        val fwNoise = MilkDropPresetParser.parseSamplerReference("sampler_fw_noise_hq")
        assertEquals("fw", fwNoise.prefix)
        assertEquals("noise_hq", fwNoise.resolvedName)
        assertEquals(MilkDropTextureFilter.LINEAR, fwNoise.filter)
        assertEquals(MilkDropTextureWrap.WRAP, fwNoise.wrap)
        assertEquals(MilkDropSamplerCategory.NOISE_2D, fwNoise.category)

        val fcBlur = MilkDropPresetParser.parseSamplerReference("sampler_fc_blur1")
        assertEquals("fc", fcBlur.prefix)
        assertEquals("blur1", fcBlur.resolvedName)
        assertEquals(MilkDropTextureFilter.LINEAR, fcBlur.filter)
        assertEquals(MilkDropTextureWrap.CLAMP, fcBlur.wrap)
        assertEquals(MilkDropSamplerCategory.BLUR_PYRAMID, fcBlur.category)

        val fwNoiseVol = MilkDropPresetParser.parseSamplerReference("sampler_fw_noisevol_hq")
        assertEquals("fw", fwNoiseVol.prefix)
        assertEquals("noisevol_hq", fwNoiseVol.resolvedName)
        assertEquals(MilkDropTextureFilter.LINEAR, fwNoiseVol.filter)
        assertEquals(MilkDropTextureWrap.WRAP, fwNoiseVol.wrap)
        assertEquals(MilkDropSamplerCategory.NOISE_3D_VOLUME, fwNoiseVol.category)

        val pwNoiseVol = MilkDropPresetParser.parseSamplerReference("sampler_pw_noisevol_hq")
        assertEquals("pw", pwNoiseVol.prefix)
        assertEquals("noisevol_hq", pwNoiseVol.resolvedName)
        assertEquals(MilkDropTextureFilter.POINT, pwNoiseVol.filter)
        assertEquals(MilkDropTextureWrap.WRAP, pwNoiseVol.wrap)
        assertEquals(MilkDropSamplerCategory.NOISE_3D_VOLUME, pwNoiseVol.category)
    }

    @Test
    fun parserDoesNotClassifyBuiltInNoiseMainOrBlurAsMissingExternalImages() {
        val raw = """
            [preset00]
            name=BuiltIn Samplers Classification
            fDecay=0.98
            warp_1=shader_body {
            warp_2=  float3 a = tex2D(sampler_pw_noise_lq, uv).rgb;
            warp_3=  float3 b = tex2D(sampler_fw_noise_hq, uv).rgb;
            warp_4=  float3 c = tex2D(sampler_noise_mq, uv).rgb;
            warp_5=  float3 d = tex2D(sampler_noise_lq_lite, uv).rgb;
            warp_6=  float3 e = tex2D(sampler_pc_main, uv).rgb;
            warp_7=  float3 f = tex2D(sampler_fw_main, uv).rgb;
            warp_8=  float3 g = tex3D(sampler_pw_noisevol_hq, float3(uv, time)).rgb;
            warp_9=  float3 h = tex3D(sampler_noisevol_lq, float3(uv, time)).rgb;
            warp_10= float3 k = tex2D(sampler_fw_clouds, uv).rgb;
            warp_11= float3 m = tex2D(sampler_cells, uv).rgb;
            warp_12= float3 miss = tex2D(sampler_worms, uv).rgb;
            warp_13=}
            comp_1=shader_body { ret = tex2D(sampler_fc_blur1, uv).rgb + tex2D(sampler_blur2, uv).rgb; }
        """.trimIndent()

        val parsed = MilkDropPresetParser.parse(raw)!!
        assertEquals(listOf("clouds", "cells", "worms"), parsed.externalTextureRefs)
        assertEquals(listOf("worms"), parsed.missingTextureRefs)
        assertFalse(parsed.missingTextureRefs.any { it.contains("noise") })
        assertFalse(parsed.missingTextureRefs.any { it.contains("main") })
        assertFalse(parsed.missingTextureRefs.any { it.contains("blur") })
        assertFalse(parsed.missingTextureRefs.contains("clouds"))
        assertFalse(parsed.missingTextureRefs.contains("cells"))
        assertTrue(parsed.unsupportedFeatures.any { it.contains("blur", ignoreCase = true) })
        assertTrue(parsed.unsupportedFeatures.any { it.contains("worms") })
    }

    @Test
    fun caseInsensitiveAndRecursiveAssetResolutionWorksWithMilkTextures() {
        val fakeSource = FakeTextureAssetSource(
            mapOf(
                "milk_textures/cells.jpg" to "img-cells".toByteArray(),
                "milk_textures/Clouds.JPG" to "img-clouds".toByteArray(),
                "milk_textures/pack/PlasmaRing.PNG" to "img-plasma".toByteArray(),
                "milk_textures/notes.txt" to "ignore-me".toByteArray()
            )
        )
        val manager = MilkDropTextureManager(assetSource = fakeSource, glBackend = FakeGlTextureBackend())
        val discovered = manager.discoverExternalAssets()

        assertEquals(3, discovered.size)
        assertNotNull(manager.findExternalAsset("CELLS"))
        assertNotNull(manager.findExternalAsset("cells.jpg"))
        assertNotNull(manager.findExternalAsset("sampler_fw_clouds"))
        assertNotNull(manager.findExternalAsset("pack/plasmaring"))
        assertNotNull(manager.findExternalAsset("PLASMARING"))
        assertNotNull(manager.findExternalAsset("sampler_pw_pack_plasmaring"))
        assertNull(manager.findExternalAsset("notes"))
        assertNull(manager.findExternalAsset("nonexistent_tex"))
    }

    @Test
    fun assetPathValidationRejectsTraversalAndHiddenPaths() {
        val manager = MilkDropTextureManager(assetSource = null, glBackend = FakeGlTextureBackend())

        assertEquals("milk_textures/cells.jpg", manager.resolveTextureAssetPath("cells.jpg"))
        assertEquals("milk_textures/sub/waves.png", manager.resolveTextureAssetPath("milk_textures/sub/waves.png"))

        assertNull(manager.resolveTextureAssetPath(""))
        assertNull(manager.resolveTextureAssetPath("   "))
        assertNull(manager.resolveTextureAssetPath("milk_textures"))
        assertNull(manager.resolveTextureAssetPath("../secrets/key.png"))
        assertNull(manager.resolveTextureAssetPath("sub\\waves.png"))
        assertNull(manager.resolveTextureAssetPath(".hidden.png"))
    }

    @Test
    fun missingCorruptTexturesAndReservedBlurUseNeutralFallbackWithDiagnosticsAndCaching() {
        val fakeSource = FakeTextureAssetSource(
            mapOf(
                "milk_textures/cells.jpg" to "valid-cells".toByteArray(),
                "milk_textures/corrupt.png" to "bad-image-bytes".toByteArray()
            )
        )
        val backend = FakeGlTextureBackend(rejectDecodeBytes = setOf("bad-image-bytes"))
        val manager = MilkDropTextureManager(assetSource = fakeSource, glBackend = backend)

        manager.onGlContextReady(TextureCapabilityInfo(glEsMajorVersion = 3, max3dTextureSize = 128))
        val uploadsAfterPreload = backend.uploadImageCalls
        assertEquals(2, uploadsAfterPreload) // cells + corrupt decode attempted once

        val preset = MilkDropPresetParser.parse(
            """
            [preset00]
            name=Missing & Corrupt Test
            fDecay=0.98
            warp_1=shader_body {
            warp_2=  float3 a = tex2D(sampler_cells, uv).rgb;
            warp_3=  float3 b = tex2D(sampler_missing_tex, uv).rgb;
            warp_4=  float3 c = tex2D(sampler_corrupt, uv).rgb;
            warp_5=  float3 d = tex2D(sampler_fc_blur1, uv).rgb;
            warp_6=  float3 e = tex2D(sampler_pc_main, uv).rgb;
            warp_7=}
            """.trimIndent(),
            availableTextureNames = manager.availableExternalTextureNames()
        )!!

        val bindings = manager.preparePresetTextures(preset)
        // Re-preparing same preset or calling bindPreparedTextures must NOT re-decode or allocate
        manager.preparePresetTextures(preset)
        assertEquals(uploadsAfterPreload, backend.uploadImageCalls)

        val cellsBinding = bindings.first { it.resolvedName == "cells" }
        assertEquals(TextureAssetOrigin.EXTERNAL_ASSET, cellsBinding.origin)
        assertFalse(cellsBinding.isFallback)

        val missingBinding = bindings.first { it.resolvedName == "missing_tex" }
        assertEquals(TextureAssetOrigin.MISSING_FALLBACK, missingBinding.origin)
        assertTrue(missingBinding.isFallback)
        assertTrue(missingBinding.staticTextureId > 0)

        val corruptBinding = bindings.first { it.resolvedName == "corrupt" }
        assertEquals(TextureAssetOrigin.MISSING_FALLBACK, corruptBinding.origin)
        assertTrue(corruptBinding.isFallback)

        val blurBinding = bindings.first { it.resolvedName == "blur1" }
        assertEquals(TextureAssetOrigin.RESERVED_BLUR, blurBinding.origin)
        assertTrue(blurBinding.isFallback)

        val mainBinding = bindings.first { it.resolvedName == "main" }
        assertEquals(TextureAssetOrigin.MAIN_FEEDBACK, mainBinding.origin)
        assertEquals(MilkDropTextureFilter.POINT, mainBinding.filter)
        assertEquals(MilkDropTextureWrap.CLAMP, mainBinding.wrap)

        backend.boundHistory.clear()
        manager.bindPreparedTextures(mainFeedbackTexId = 777)
        val boundMain = backend.boundHistory.first { it.unit == mainBinding.textureUnit }
        assertEquals(777, boundMain.textureId)
        assertEquals(GLES30.GL_TEXTURE_2D, boundMain.glTarget)
        assertEquals(manager.getSamplerId(MilkDropTextureFilter.POINT, MilkDropTextureWrap.CLAMP), boundMain.samplerId)
        assertTrue(backend.unboundSamplerUnits.contains(0))
        assertEquals(0, backend.lastActiveUnit)

        assertTrue(manager.getDiagnostics().any { it.contains("missing_tex") })
        assertTrue(manager.getDiagnostics().any { it.contains("blur1") })
    }

    @Test
    fun unsupported3dTextureCapabilityEnforcesTypeSafeFallbackAndNeverBinds2dToSampler3d() {
        val backend = FakeGlTextureBackend()
        val manager = MilkDropTextureManager(assetSource = FakeTextureAssetSource(), glBackend = backend)
        val no3dCaps = TextureCapabilityInfo(
            glEsMajorVersion = 2,
            max2dTextureSize = 2048,
            max3dTextureSize = 0,
            hasOesTexture3d = false
        )
        assertFalse(no3dCaps.supports3dTextures)

        manager.onGlContextReady(capabilities = no3dCaps)
        val preset = MilkDropPresetParser.parse(
            """
            [preset00]
            name=Volume Noise Fallback
            fDecay=0.98
            warp_1=shader_body {
            warp_2=  float3 v1 = tex3D(sampler_fw_noisevol_hq, float3(uv, time)).rgb;
            warp_3=  float3 v2 = tex3D(sampler_pw_noisevol_hq, float3(uv, time)).rgb;
            warp_4=  float3 v3 = tex3D(sampler_noisevol_lq, float3(uv, time)).rgb;
            warp_5=}
            """.trimIndent()
        )!!

        // Mode 1: STRICT_SAMPLER_3D must NEVER bind GL_TEXTURE_2D to a sampler3D slot
        val strictBindings = manager.preparePresetTextures(preset, Shader3dFallbackPolicy.STRICT_SAMPLER_3D)
        assertEquals(0, backend.upload3dCalls)
        assertTrue(strictBindings.all { it.expectedShaderSamplerType == ShaderSamplerType.SAMPLER_3D })
        assertTrue(strictBindings.all { !it.isBoundOnGpu && it.glTarget == 0 && it.staticTextureId == 0 && it.isFallback })
        backend.boundHistory.clear()
        manager.bindPreparedTextures(mainFeedbackTexId = 555)
        assertTrue("2D textures must never be bound to strict sampler3D slots", backend.boundHistory.isEmpty())
        assertTrue(manager.getDiagnostics().any { it.contains("withheld GL_TEXTURE_2D bind") })

        // Mode 2: SHADER_ADAPTED_TO_2D_WHEN_UNSUPPORTED aligns shader sampler type to SAMPLER_2D + GL_TEXTURE_2D
        val adaptedBindings = manager.preparePresetTextures(
            preset,
            Shader3dFallbackPolicy.SHADER_ADAPTED_TO_2D_WHEN_UNSUPPORTED
        )
        assertEquals(0, backend.upload3dCalls)
        assertTrue(adaptedBindings.all { it.expectedShaderSamplerType == ShaderSamplerType.SAMPLER_2D })
        assertTrue(adaptedBindings.all { it.isBoundOnGpu && it.glTarget == GLES30.GL_TEXTURE_2D && it.isFallback })
        backend.boundHistory.clear()
        manager.bindPreparedTextures(mainFeedbackTexId = 555)
        assertEquals(3, backend.boundHistory.size)
        assertTrue(backend.boundHistory.all { it.glTarget == GLES30.GL_TEXTURE_2D })

        // Verify when 3D textures ARE supported, GL_TEXTURE_3D is used cleanly and cached
        val es3Caps = TextureCapabilityInfo(glEsMajorVersion = 3, max3dTextureSize = 256)
        assertTrue(es3Caps.supports3dTextures)
        manager.releaseGlResources()
        assertTrue(backend.deletedTextureIds.isNotEmpty())
        assertTrue(backend.deletedSamplerIds.isNotEmpty())

        manager.onGlContextReady(capabilities = es3Caps)
        val es3Bindings = manager.preparePresetTextures(preset)
        assertEquals(2, backend.upload3dCalls) // noisevol_hq cached once for fw_ & pw_, plus noisevol_lq
        assertTrue(es3Bindings.all {
            it.isBoundOnGpu &&
                it.expectedShaderSamplerType == ShaderSamplerType.SAMPLER_3D &&
                it.glTarget == GLES30.GL_TEXTURE_3D &&
                !it.isFallback
        })

        // Verify GL 3D upload failure never falls back to GL_TEXTURE_2D for a sampler3D slot
        val failingBackend = FakeGlTextureBackend(fail3dUpload = true)
        val failManager = MilkDropTextureManager(assetSource = FakeTextureAssetSource(), glBackend = failingBackend)
        failManager.onGlContextReady(capabilities = es3Caps)
        val failBindings = failManager.preparePresetTextures(preset)
        assertTrue(failBindings.all {
            !it.isBoundOnGpu &&
                it.expectedShaderSamplerType == ShaderSamplerType.SAMPLER_3D &&
                it.glTarget == 0 &&
                it.isFallback
        })
        failingBackend.boundHistory.clear()
        failManager.bindPreparedTextures(mainFeedbackTexId = 555)
        assertTrue("GL_TEXTURE_2D must never be bound when 3D upload fails", failingBackend.boundHistory.isEmpty())
        assertTrue(failManager.getDiagnostics().any { it.contains("GL 3D texture upload failed") })
    }

    @Test
    fun contextLossRecreationAndPresetSwitchCleanupWorkSafely() {
        val fakeSource = FakeTextureAssetSource(
            mapOf("milk_textures/cells.jpg" to "valid-cells".toByteArray())
        )
        val backend = FakeGlTextureBackend()
        val manager = MilkDropTextureManager(assetSource = fakeSource, glBackend = backend)

        manager.onGlContextReady(TextureCapabilityInfo(glEsMajorVersion = 3, max3dTextureSize = 256))
        val firstCellsTexId = manager.getCachedTextureEntry("ext:cells")?.textureId
        assertNotNull(firstCellsTexId)

        // Switching from a multi-sampler preset to a zero-sampler preset unbinds stale auxiliary units
        val texPreset = MilkDropPresetParser.parse(
            """
            [preset00]
            fDecay=0.98
            warp_1=shader_body { ret = tex2D(sampler_cells, uv) + tex2D(sampler_pw_noise_lq, uv); }
            """.trimIndent(),
            availableTextureNames = manager.availableExternalTextureNames()
        )!!
        val emptyPreset = MilkDropPresetParser.parse(
            """
            [preset00]
            fDecay=0.98
            zoom=1.01
            """.trimIndent()
        )!!
        manager.preparePresetTextures(texPreset)
        manager.bindPreparedTextures(mainFeedbackTexId = 901)
        backend.unboundSamplerUnits.clear()
        manager.preparePresetTextures(emptyPreset)
        manager.bindPreparedTextures(mainFeedbackTexId = 901)
        assertTrue(backend.unboundSamplerUnits.contains(1))
        assertTrue(backend.unboundSamplerUnits.contains(2))

        // Simulate lost EGL context: stale handles cleared WITHOUT calling glDeleteTextures on dead context
        val deletedBeforeLoss = backend.deletedTextureIds.size
        manager.onGlContextLost()
        assertEquals(deletedBeforeLoss, backend.deletedTextureIds.size)
        assertEquals(0, manager.getCachedTextureCount())

        // Recreate EGL context: textures re-uploaded with brand new IDs
        manager.onGlContextReady(TextureCapabilityInfo(glEsMajorVersion = 3, max3dTextureSize = 256))
        val recreatedCellsTexId = manager.getCachedTextureEntry("ext:cells")?.textureId
        assertNotNull(recreatedCellsTexId)
        assertNotEquals(firstCellsTexId, recreatedCellsTexId)
    }

    @Test
    fun deterministicProceduralNoiseHasIndependentRgbaChannelsAndRichDynamicRange() {
        for (type in ProceduralNoiseType.entries) {
            val expectedSize = type.width * type.height * type.depth * 4
            val first = DeterministicNoiseGenerator.generateRgbaBytes(type)
            val second = DeterministicNoiseGenerator.generateRgbaBytes(type)

            assertEquals("Wrong byte length for ${type.normalizedName}", expectedSize, first.size)
            assertArrayEquals("Noise ${type.normalizedName} must be deterministic", first, second)

            // Verify independent RGBA channels (not monochrome/grayscale correlation) and full contrast
            var minVal = 255
            var maxVal = 0
            var rgDiffSum = 0L
            var gbDiffSum = 0L
            val pixelCount = type.width * type.height * type.depth
            val step = maxOf(1, pixelCount / 1024)
            var sampled = 0
            var idx = 0
            while (idx + 3 < first.size) {
                val r = first[idx].toInt() and 0xFF
                val g = first[idx + 1].toInt() and 0xFF
                val b = first[idx + 2].toInt() and 0xFF
                val a = first[idx + 3].toInt() and 0xFF
                minVal = minOf(minVal, r, g, b, a)
                maxVal = maxOf(maxVal, r, g, b, a)
                rgDiffSum += kotlin.math.abs(r - g)
                gbDiffSum += kotlin.math.abs(g - b)
                sampled++
                idx += step * 4
            }

            assertTrue("Noise ${type.normalizedName} min=$minVal should reach shadows", minVal < 40)
            assertTrue("Noise ${type.normalizedName} max=$maxVal should reach highlights", maxVal > 215)
            assertTrue(
                "Noise ${type.normalizedName} R and G channels should be independent",
                rgDiffSum / sampled > 35
            )
            assertTrue(
                "Noise ${type.normalizedName} G and B channels should be independent",
                gbDiffSum / sampled > 35
            )
        }
    }

    @Test
    fun realMilkTexturesDirectoryContainsExpectedAssetsAndDiscoversCleanly() {
        val assetsRoot = listOf(
            File("src/main/assets"),
            File("app/src/main/assets"),
            File("android/app/src/main/assets")
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main/assets directory from ${File("").absolutePath}")

        val diskSource = object : TextureAssetSource {
            override fun list(path: String): List<String> {
                val target = File(assetsRoot, path)
                if (!target.isDirectory) return emptyList()
                return target.listFiles()
                    ?.filter { !it.name.startsWith(".") }
                    ?.map { it.name }
                    ?.sorted()
                    .orEmpty()
            }

            override fun openBytes(path: String): ByteArray? {
                val target = File(assetsRoot, path)
                return if (target.isFile) target.readBytes() else null
            }
        }

        val manager = MilkDropTextureManager(assetSource = diskSource, glBackend = FakeGlTextureBackend())
        val entries = manager.discoverExternalAssets()
        val keys = entries.map { it.normalizedKey }.toSet()

        assertTrue("Expected bundled cells.jpg", "cells" in keys)
        assertTrue("Expected bundled clouds.jpg", "clouds" in keys)
        for (entry in entries) {
            val bytes = diskSource.openBytes(entry.assetPath)
            assertNotNull(bytes)
            assertTrue("${entry.assetPath} should not be empty", bytes!!.isNotEmpty())
        }
    }
}
