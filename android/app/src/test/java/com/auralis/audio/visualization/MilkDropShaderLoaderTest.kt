package com.auralis.audio.visualization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MilkDropShaderLoaderTest {

    private class FakeShaderAssetSource(
        private val files: Map<String, String?> = emptyMap(),
        private val listedOverride: List<String>? = null,
        private val throwOnOpen: Set<String> = emptySet()
    ) : ShaderAssetSource {
        override fun list(path: String): List<String> {
            listedOverride?.let { return it }
            val prefix = if (path.isEmpty()) "" else "${path.trimEnd('/')}/"
            return files.keys
                .filter { it.startsWith(prefix) }
                .map { it.removePrefix(prefix).substringBefore('/') }
                .distinct()
                .sorted()
        }

        override fun openText(path: String): String? {
            if (path in throwOnOpen) {
                throw IllegalStateException("Simulated AssetManager read failure for $path")
            }
            return files[path]
        }
    }

    @Test
    fun resolveAssetPathResolvesCleanMilkShaderPathsAndRejectsUnsafeInputs() {
        val loader = MilkDropShaderLoader()

        assertEquals("milk/shaders/blur_vs.glsl", loader.resolveAssetPath("blur_vs.glsl"))
        assertEquals("milk/shaders/comp_vs_300.glsl", loader.resolveAssetPath("/comp_vs_300.glsl"))
        assertEquals("milk/shaders/warp_vs_300.glsl", loader.resolveAssetPath("milk/shaders/warp_vs_300.glsl"))

        assertNull(loader.resolveAssetPath(""))
        assertNull(loader.resolveAssetPath("   "))
        assertNull(loader.resolveAssetPath("../secret.glsl"))
        assertNull(loader.resolveAssetPath("nested/blur_vs.glsl"))
    }

    @Test
    fun missingShadersFallbackSafelyToInlineWithoutCrashing() {
        val loader = MilkDropShaderLoader(FakeShaderAssetSource(emptyMap()))
        val bundle = loader.loadBundle(targetGlEsMajorVersion = 3)

        assertFalse(bundle.warpVertex.isUsable)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.warpVertex.disposition)
        assertNull(bundle.warpVertex.source)

        assertFalse(bundle.warpFragment.isUsable)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.warpFragment.disposition)

        assertFalse(bundle.compositeVertex.isUsable)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.compositeVertex.disposition)

        assertFalse(bundle.compositeFragment.isUsable)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.compositeFragment.disposition)

        assertFalse(bundle.blurVertex.isUsable)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.blurVertex.disposition)

        assertFalse(bundle.blurFragment.isUsable)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.blurFragment.disposition)

        assertFalse(bundle.blurAaFragment.isUsable)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.blurAaFragment.disposition)

        // Null asset source (e.g. unit test without Context) also resolves cleanly
        val nullBundle = MilkDropShaderLoader(assetSource = null).loadBundle()
        assertEquals(MilkDropShaderBundle.EMPTY_INLINE_ONLY, nullBundle)
    }

    @Test
    fun emptyAndUnreadableShaderAssetsFallBackSafely() {
        val source = FakeShaderAssetSource(
            files = mapOf(
                "milk/shaders/blur_vs.glsl" to "",
                "milk/shaders/blur_fs.glsl" to "   \n\t  ",
                "milk/shaders/blur_aa_fs.glsl" to null,
                "milk/shaders/warp_vs_300.glsl" to "// only comments\n"
            ),
            listedOverride = listOf(
                "blur_vs.glsl",
                "blur_fs.glsl",
                "blur_aa_fs.glsl",
                "warp_vs_300.glsl",
                "comp_vs_300.glsl"
            ),
            throwOnOpen = setOf("milk/shaders/comp_vs_300.glsl")
        )

        val bundle = MilkDropShaderLoader(source).loadBundle(targetGlEsMajorVersion = 3)

        assertEquals(ShaderAssetDisposition.EMPTY_OR_UNREADABLE, bundle.blurVertex.disposition)
        assertNull(bundle.blurVertex.source)

        assertEquals(ShaderAssetDisposition.EMPTY_OR_UNREADABLE, bundle.blurFragment.disposition)
        assertNull(bundle.blurFragment.source)

        assertEquals(ShaderAssetDisposition.EMPTY_OR_UNREADABLE, bundle.blurAaFragment.disposition)
        assertNull(bundle.blurAaFragment.source)

        assertEquals(ShaderAssetDisposition.EMPTY_OR_UNREADABLE, bundle.compositeVertex.disposition)
        assertNull(bundle.compositeVertex.source)

        assertEquals(ShaderAssetDisposition.SKIPPED_NON_GLSL_OR_HELPER, bundle.warpVertex.disposition)
        assertNull(bundle.warpVertex.source)
    }

    @Test
    fun fxAndConversionHelperAssetsAreSkippedAndNeverSelectedForCompilation() {
        val source = FakeShaderAssetSource(
            files = mapOf(
                "milk/shaders/hlsl_include.fx" to "#define q1 _qa.x\nuniform float4 _qa;",
                "milk/shaders/hlsl_to_glsl.glsl" to """
                    #define sampler sampler2D
                    #define xlv_TEXCOORD0 v_texCoord
                    layout(location = 0) out lowp vec4 _out_color;
                """.trimIndent(),
                "milk/shaders/warp_vs_300.glsl" to """
                    #version 300 es
                    // helper without main()
                    uniform mat4 mvp_matrix;
                """.trimIndent()
            )
        )

        val bundle = MilkDropShaderLoader(source).loadBundle(targetGlEsMajorVersion = 3)

        assertTrue(bundle.skippedAssets.containsKey("milk/shaders/hlsl_include.fx"))
        assertTrue(bundle.skippedAssets.containsKey("milk/shaders/hlsl_to_glsl.glsl"))
        assertEquals(ShaderAssetDisposition.SKIPPED_NON_GLSL_OR_HELPER, bundle.warpVertex.disposition)
        assertNull(bundle.warpVertex.source)
    }

    @Test
    fun versionSelectionPrefers300EsOnGles3AndSelects100OnGles2() {
        val customWarp300 = """
            #version 300 es
            precision mediump float;
            in vec4 a_position;
            in vec4 a_texCoord;
            in vec4 a_texCoord_orig;
            uniform lowp mat4 mvp_matrix;
            out vec4 v_texCoord;
            out vec4 v_texCoord_orig;
            void main() {
                gl_Position = mvp_matrix * a_position;
                v_texCoord = a_texCoord;
                v_texCoord_orig = a_texCoord_orig;
            }
        """.trimIndent()
        val customWarp100 = """
            precision mediump float;
            attribute vec4 a_position;
            attribute vec4 a_texCoord;
            uniform lowp mat4 mvp_matrix;
            varying vec4 v_texCoord;
            void main() {
                gl_Position = mvp_matrix * a_position;
                v_texCoord = a_texCoord;
            }
        """.trimIndent()

        val compatibleBlurVs = """
            precision mediump float;
            attribute vec4 a_position;
            attribute vec4 a_texCoord;
            uniform float u_pixelSize;
            varying vec2 blurCoordinates[5];
            void main() {
                gl_Position = a_position;
                blurCoordinates[0] = a_texCoord.xy;
            }
        """.trimIndent()

        val source = FakeShaderAssetSource(
            files = mapOf(
                "milk/shaders/warp_vs_300.glsl" to customWarp300,
                "milk/shaders/warp_vs.glsl" to customWarp100,
                "milk/shaders/blur_vs.glsl" to compatibleBlurVs
            )
        )

        val es3Bundle = MilkDropShaderLoader(source).loadBundle(targetGlEsMajorVersion = 3)
        assertEquals("milk/shaders/warp_vs_300.glsl", es3Bundle.warpVertex.assetPath)
        assertEquals(ShaderGlslVersion.GLES_300, es3Bundle.warpVertex.glslVersion)
        assertEquals(ShaderAssetDisposition.FALLBACK_INCOMPATIBLE, es3Bundle.warpVertex.disposition)

        assertTrue(es3Bundle.blurVertex.isUsable)
        assertEquals(ShaderGlslVersion.GLES_100, es3Bundle.blurVertex.glslVersion)

        val es2Bundle = MilkDropShaderLoader(source).loadBundle(targetGlEsMajorVersion = 2)
        assertEquals("milk/shaders/warp_vs.glsl", es2Bundle.warpVertex.assetPath)
        assertEquals(ShaderGlslVersion.GLES_100, es2Bundle.warpVertex.glslVersion)
    }

    @Test
    fun compatibleEs300ShaderOverrideIsSelectedWhileEs100IsRejectedForEs300Pipeline() {
        val compatibleWarpVs = """
            #version 300 es
            in vec2 aPos;
            in vec2 aUv;
            out vec2 vUv;
            out vec2 vScreenUv;
            void main() {
                vUv = aUv;
                vScreenUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """.trimIndent()
        val incompatibleEs100CompVs = """
            attribute vec2 aPos;
            attribute vec2 aUv;
            varying vec2 vUv;
            varying vec2 vScreenUv;
            void main() {
                vUv = aUv;
                vScreenUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """.trimIndent()

        val source = FakeShaderAssetSource(
            files = mapOf(
                "milk/shaders/warp_vs_300.glsl" to compatibleWarpVs,
                "milk/shaders/comp_vs.glsl" to incompatibleEs100CompVs
            )
        )

        val bundle = MilkDropShaderLoader(source).loadBundle(targetGlEsMajorVersion = 3)

        assertTrue(bundle.warpVertex.isUsable)
        assertEquals(ShaderAssetDisposition.SELECTED_COMPATIBLE, bundle.warpVertex.disposition)
        assertEquals(ShaderGlslVersion.GLES_300, bundle.warpVertex.glslVersion)
        assertEquals(compatibleWarpVs, bundle.warpVertex.source)

        // ES 1.00 vertex shader cannot link against ES 3.00 COMPOSITE_FRAGMENT_SHADER
        assertFalse(bundle.compositeVertex.isUsable)
        assertEquals(ShaderAssetDisposition.FALLBACK_INCOMPATIBLE, bundle.compositeVertex.disposition)
        assertEquals(ShaderGlslVersion.GLES_100, bundle.compositeVertex.glslVersion)
        assertNull(bundle.compositeVertex.source)
    }

    @Test
    fun realMilkShadersDirectoryAssetsAreClassifiedAndValidatedAccurately() {
        val assetsRoot = listOf(
            File("src/main/assets"),
            File("app/src/main/assets"),
            File("android/app/src/main/assets")
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main/assets directory from ${File("").absolutePath}")

        val diskSource = object : ShaderAssetSource {
            override fun list(path: String): List<String> {
                val target = File(assetsRoot, path)
                if (!target.isDirectory) return emptyList()
                return target.listFiles()
                    ?.filter { it.isFile && !it.name.startsWith(".") }
                    ?.map { it.name }
                    ?.sorted()
                    .orEmpty()
            }

            override fun openText(path: String): String? {
                val target = File(assetsRoot, path)
                return if (target.isFile) target.readText(Charsets.UTF_8).removePrefix("\uFEFF") else null
            }
        }

        val bundle = MilkDropShaderLoader(diskSource).loadBundle(targetGlEsMajorVersion = 3)

        // Non-GLSL / conversion helper assets are explicitly skipped and never compiled
        assertTrue(bundle.skippedAssets.containsKey("milk/shaders/hlsl_include.fx"))
        assertTrue(bundle.skippedAssets.containsKey("milk/shaders/hlsl_to_glsl.glsl"))

        // GLES 1.00 blur pass shaders in milk/shaders/ are valid and selected
        assertTrue(bundle.blurVertex.isUsable)
        assertEquals("milk/shaders/blur_vs.glsl", bundle.blurVertex.assetPath)
        assertEquals(ShaderGlslVersion.GLES_100, bundle.blurVertex.glslVersion)

        assertTrue(bundle.blurFragment.isUsable)
        assertEquals("milk/shaders/blur_fs.glsl", bundle.blurFragment.assetPath)
        assertEquals(ShaderGlslVersion.GLES_100, bundle.blurFragment.glslVersion)

        assertTrue(bundle.blurAaFragment.isUsable)
        assertEquals("milk/shaders/blur_aa_fs.glsl", bundle.blurAaFragment.assetPath)
        assertEquals(ShaderGlslVersion.GLES_100, bundle.blurAaFragment.glslVersion)

        // warp_vs_300.glsl & comp_vs_300.glsl are loaded as ES 3.00 custom-shader VS,
        // detected as incompatible with inline Auralis fragment shaders, and fall back safely
        assertEquals("milk/shaders/warp_vs_300.glsl", bundle.warpVertex.assetPath)
        assertEquals(ShaderGlslVersion.GLES_300, bundle.warpVertex.glslVersion)
        assertEquals(ShaderAssetDisposition.FALLBACK_INCOMPATIBLE, bundle.warpVertex.disposition)
        assertNull(bundle.warpVertex.source)

        assertEquals("milk/shaders/comp_vs_300.glsl", bundle.compositeVertex.assetPath)
        assertEquals(ShaderGlslVersion.GLES_300, bundle.compositeVertex.glslVersion)
        assertEquals(ShaderAssetDisposition.FALLBACK_INCOMPATIBLE, bundle.compositeVertex.disposition)
        assertNull(bundle.compositeVertex.source)

        // No standalone fragment/line shader assets exist for warp/comp/line -> inline fallback
        assertEquals(ShaderAssetDisposition.MISSING, bundle.warpFragment.disposition)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.compositeFragment.disposition)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.lineVertex.disposition)
        assertEquals(ShaderAssetDisposition.MISSING, bundle.lineFragment.disposition)
        assertNotNull(bundle.warpVertex.reason)
    }
}
