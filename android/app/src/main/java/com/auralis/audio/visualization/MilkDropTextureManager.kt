package com.auralis.audio.visualization

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * Abstraction over Android [AssetManager] for discovering and reading image assets
 * under `milk_textures/` without requiring an Android runtime in JVM unit tests.
 */
interface TextureAssetSource {
    fun list(path: String): List<String>
    fun openBytes(path: String): ByteArray?
}

internal class AndroidTextureAssetSource(
    private val assetManager: AssetManager,
    private val maxBytes: Int = DEFAULT_MAX_TEXTURE_BYTES
) : TextureAssetSource {

    override fun list(path: String): List<String> {
        return runCatching { assetManager.list(path)?.toList().orEmpty() }
            .getOrDefault(emptyList())
    }

    override fun openBytes(path: String): ByteArray? {
        return runCatching {
            assetManager.open(path).use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    companion object {
        const val DEFAULT_MAX_TEXTURE_BYTES = 16 * 1024 * 1024
    }
}

enum class TextureAssetOrigin {
    EXTERNAL_ASSET,
    PROCEDURAL_NOISE_2D,
    PROCEDURAL_NOISE_3D,
    MAIN_FEEDBACK,
    RESERVED_BLUR,
    MISSING_FALLBACK
}

enum class ProceduralNoiseType(
    val normalizedName: String,
    val width: Int,
    val height: Int,
    val depth: Int,
    val is3D: Boolean,
    val seed: Int
) {
    NOISE_LQ("noise_lq", 256, 256, 1, false, 0x4E4F4951),
    NOISE_LQ_LITE("noise_lq_lite", 32, 32, 1, false, 0x4C495445),
    NOISE_MQ("noise_mq", 256, 256, 1, false, 0x4D513235),
    NOISE_HQ("noise_hq", 256, 256, 1, false, 0x48513235),
    NOISEVOL_LQ("noisevol_lq", 32, 32, 32, true, 0x564F4C4C),
    NOISEVOL_HQ("noisevol_hq", 32, 32, 32, true, 0x564F4C48);

    companion object {
        private val byName = entries.associateBy { it.normalizedName }

        fun fromNormalizedName(name: String): ProceduralNoiseType? = byName[name.lowercase()]
    }
}

data class ExternalTextureAssetEntry(
    val normalizedKey: String,
    val relativePath: String,
    val assetPath: String,
    val extension: String
)

data class TextureCapabilityInfo(
    val glEsMajorVersion: Int = 3,
    val max2dTextureSize: Int = 2048,
    val max3dTextureSize: Int = 256,
    val maxTextureImageUnits: Int = 16,
    val hasOesTexture3d: Boolean = false
) {
    val supports3dTextures: Boolean
        get() = max3dTextureSize >= MIN_3D_NOISE_SIZE &&
            (glEsMajorVersion >= 3 || hasOesTexture3d)

    companion object {
        const val MIN_3D_NOISE_SIZE = 32
        private val GLES_VERSION_REGEX = Regex("""OpenGL\s+ES\s+(\d+)\.(\d+)""", RegexOption.IGNORE_CASE)

        fun parseGlEsMajorVersion(versionString: String?): Int {
            if (versionString.isNullOrBlank()) return 3
            val match = GLES_VERSION_REGEX.find(versionString) ?: return 3
            return match.groupValues[1].toIntOrNull()?.coerceIn(1, 5) ?: 3
        }

        fun detectFromCurrentGlContext(): TextureCapabilityInfo {
            while (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
                // Drain pre-existing GL errors before querying capabilities
            }
            val versionString = runCatching { GLES30.glGetString(GLES30.GL_VERSION) }.getOrNull()
            val extensions = runCatching { GLES30.glGetString(GLES30.GL_EXTENSIONS) }.getOrNull().orEmpty()
            val glEsMajor = parseGlEsMajorVersion(versionString)

            val buf = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, buf, 0)
            val max2d = if (GLES30.glGetError() == GLES30.GL_NO_ERROR) {
                buf[0].coerceIn(256, 8192)
            } else {
                2048
            }

            buf[0] = 0
            GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_IMAGE_UNITS, buf, 0)
            val maxUnits = if (GLES30.glGetError() == GLES30.GL_NO_ERROR && buf[0] > 0) {
                buf[0].coerceIn(8, 32)
            } else {
                16
            }

            buf[0] = 0
            var max3d = 0
            if (glEsMajor >= 3 || extensions.contains("GL_OES_texture_3D", ignoreCase = true)) {
                GLES30.glGetIntegerv(GLES30.GL_MAX_3D_TEXTURE_SIZE, buf, 0)
                max3d = if (GLES30.glGetError() == GLES30.GL_NO_ERROR) {
                    buf[0].coerceAtLeast(0)
                } else {
                    0
                }
            }

            return TextureCapabilityInfo(
                glEsMajorVersion = glEsMajor,
                max2dTextureSize = max2d,
                max3dTextureSize = max3d,
                maxTextureImageUnits = maxUnits,
                hasOesTexture3d = extensions.contains("GL_OES_texture_3D", ignoreCase = true)
            )
        }
    }
}

enum class ShaderSamplerType(val requiredGlTarget: Int) {
    SAMPLER_2D(GLES30.GL_TEXTURE_2D),
    SAMPLER_3D(GLES30.GL_TEXTURE_3D)
}

enum class Shader3dFallbackPolicy {
    /**
     * Future shader compilation adapts `sampler3D` -> `sampler2D` (matching `hlsl_to_glsl.glsl`)
     * when [TextureCapabilityInfo.supports3dTextures] is false, so 2D procedural noise
     * (`GL_TEXTURE_2D`) is type-matched to `sampler2D`.
     */
    SHADER_ADAPTED_TO_2D_WHEN_UNSUPPORTED,

    /**
     * Shader strictly requires `uniform sampler3D`. A `GL_TEXTURE_2D` fallback will never be bound
     * to a `sampler3D` slot; uses a minimal `GL_TEXTURE_3D` fallback if 3D textures are supported
     * or leaves the unit safely unbound when 3D textures are unsupported.
     */
    STRICT_SAMPLER_3D
}

data class GlTextureEntry(
    val key: String,
    val textureId: Int,
    val glTarget: Int,
    val width: Int,
    val height: Int,
    val depth: Int,
    val origin: TextureAssetOrigin,
    val isFallback: Boolean = false
)

data class PreparedTextureBinding(
    val samplerSymbol: String,
    val resolvedName: String,
    val textureUnit: Int,
    val filter: MilkDropTextureFilter,
    val wrap: MilkDropTextureWrap,
    val category: MilkDropSamplerCategory,
    val origin: TextureAssetOrigin,
    val expectedShaderSamplerType: ShaderSamplerType,
    val glTarget: Int,
    val staticTextureId: Int,
    val samplerId: Int,
    val isFallback: Boolean,
    val isBoundOnGpu: Boolean
)

data class ShapeTextureBinding(
    val glTarget: Int,
    val textureId: Int,
    val samplerId: Int,
    val origin: TextureAssetOrigin,
    val isFallback: Boolean
)

/**
 * Generates deterministic, seamlessly tileable 2D and 3D RGBA8 procedural noise buffers matching
 * MilkDrop's built-in noise samplers (`noise_lq`, `noise_lq_lite`, `noise_mq`, `noise_hq`,
 * `noisevol_lq`, `noisevol_hq`).
 */
object DeterministicNoiseGenerator {

    fun generateRgbaBytes(type: ProceduralNoiseType): ByteArray {
        val totalBytes = type.width * type.height * type.depth * 4
        val out = ByteArray(totalBytes)
        when (type) {
            ProceduralNoiseType.NOISE_LQ,
            ProceduralNoiseType.NOISE_LQ_LITE -> fillWhite2d(type.width, type.height, type.seed, out)
            ProceduralNoiseType.NOISE_MQ -> fillSmooth2d(
                width = type.width,
                height = type.height,
                seed = type.seed,
                octaveGrids = intArrayOf(64, 128),
                octaveWeights = floatArrayOf(0.65f, 0.35f),
                out = out
            )
            ProceduralNoiseType.NOISE_HQ -> fillSmooth2d(
                width = type.width,
                height = type.height,
                seed = type.seed,
                octaveGrids = intArrayOf(16, 32, 64),
                octaveWeights = floatArrayOf(0.50f, 0.32f, 0.18f),
                out = out
            )
            ProceduralNoiseType.NOISEVOL_LQ -> fillWhite3d(type.width, type.height, type.depth, type.seed, out)
            ProceduralNoiseType.NOISEVOL_HQ -> fillSmooth3d(
                width = type.width,
                height = type.height,
                depth = type.depth,
                seed = type.seed,
                octaveGrids = intArrayOf(8, 16),
                octaveWeights = floatArrayOf(0.65f, 0.35f),
                out = out
            )
        }
        return out
    }

    private fun fillWhite2d(width: Int, height: Int, seed: Int, out: ByteArray) {
        var idx = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                for (ch in 0 until 4) {
                    val v = (hashU32(seed, x, y, 0, ch) ushr 24) and 0xFF
                    out[idx++] = v.toByte()
                }
            }
        }
    }

    private fun fillWhite3d(width: Int, height: Int, depth: Int, seed: Int, out: ByteArray) {
        var idx = 0
        for (z in 0 until depth) {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    for (ch in 0 until 4) {
                        val v = (hashU32(seed, x, y, z, ch) ushr 24) and 0xFF
                        out[idx++] = v.toByte()
                    }
                }
            }
        }
    }

    private fun fillSmooth2d(
        width: Int,
        height: Int,
        seed: Int,
        octaveGrids: IntArray,
        octaveWeights: FloatArray,
        out: ByteArray
    ) {
        var idx = 0
        for (y in 0 until height) {
            val ny = y.toFloat() / height.toFloat()
            for (x in 0 until width) {
                val nx = x.toFloat() / width.toFloat()
                for (ch in 0 until 4) {
                    var accum = 0f
                    for (oct in octaveGrids.indices) {
                        val grid = octaveGrids[oct]
                        val gx = nx * grid
                        val gy = ny * grid
                        val x0 = gx.toInt() % grid
                        val y0 = gy.toInt() % grid
                        val x1 = (x0 + 1) % grid
                        val y1 = (y0 + 1) % grid
                        val tx = smoothstep(gx - gx.toInt())
                        val ty = smoothstep(gy - gy.toInt())

                        val octSeed = seed xor (oct * 0x517CC1B7)
                        val v00 = hashNorm(octSeed, x0, y0, 0, ch)
                        val v10 = hashNorm(octSeed, x1, y0, 0, ch)
                        val v01 = hashNorm(octSeed, x0, y1, 0, ch)
                        val v11 = hashNorm(octSeed, x1, y1, 0, ch)

                        val bx0 = v00 + (v10 - v00) * tx
                        val bx1 = v01 + (v11 - v01) * tx
                        accum += (bx0 + (bx1 - bx0) * ty) * octaveWeights[oct]
                    }
                    val contrasted = ((accum - 0.5f) * 1.8f + 0.5f).coerceIn(0f, 1f)
                    out[idx++] = (contrasted * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                }
            }
        }
    }

    private fun fillSmooth3d(
        width: Int,
        height: Int,
        depth: Int,
        seed: Int,
        octaveGrids: IntArray,
        octaveWeights: FloatArray,
        out: ByteArray
    ) {
        var idx = 0
        for (z in 0 until depth) {
            val nz = z.toFloat() / depth.toFloat()
            for (y in 0 until height) {
                val ny = y.toFloat() / height.toFloat()
                for (x in 0 until width) {
                    val nx = x.toFloat() / width.toFloat()
                    for (ch in 0 until 4) {
                        var accum = 0f
                        for (oct in octaveGrids.indices) {
                            val grid = octaveGrids[oct]
                            val gx = nx * grid
                            val gy = ny * grid
                            val gz = nz * grid
                            val x0 = gx.toInt() % grid
                            val y0 = gy.toInt() % grid
                            val z0 = gz.toInt() % grid
                            val x1 = (x0 + 1) % grid
                            val y1 = (y0 + 1) % grid
                            val z1 = (z0 + 1) % grid
                            val tx = smoothstep(gx - gx.toInt())
                            val ty = smoothstep(gy - gy.toInt())
                            val tz = smoothstep(gz - gz.toInt())

                            val octSeed = seed xor (oct * 0x517CC1B7)
                            val c000 = hashNorm(octSeed, x0, y0, z0, ch)
                            val c100 = hashNorm(octSeed, x1, y0, z0, ch)
                            val c010 = hashNorm(octSeed, x0, y1, z0, ch)
                            val c110 = hashNorm(octSeed, x1, y1, z0, ch)
                            val c001 = hashNorm(octSeed, x0, y0, z1, ch)
                            val c101 = hashNorm(octSeed, x1, y0, z1, ch)
                            val c011 = hashNorm(octSeed, x0, y1, z1, ch)
                            val c111 = hashNorm(octSeed, x1, y1, z1, ch)

                            val x00 = c000 + (c100 - c000) * tx
                            val x10 = c010 + (c110 - c010) * tx
                            val x01 = c001 + (c101 - c001) * tx
                            val x11 = c011 + (c111 - c011) * tx
                            val xy0 = x00 + (x10 - x00) * ty
                            val xy1 = x01 + (x11 - x01) * ty
                            accum += (xy0 + (xy1 - xy0) * tz) * octaveWeights[oct]
                        }
                        val contrasted = ((accum - 0.5f) * 2.1f + 0.5f).coerceIn(0f, 1f)
                        out[idx++] = (contrasted * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                    }
                }
            }
        }
    }

    private fun smoothstep(t: Float): Float = t * t * (3f - 2f * t)

    private fun hashNorm(seed: Int, x: Int, y: Int, z: Int, channel: Int): Float {
        val u = hashU32(seed, x, y, z, channel) ushr 8
        return u.toFloat() / 16777215f
    }

    private fun hashU32(seed: Int, x: Int, y: Int, z: Int, channel: Int): Int {
        var h = seed
        h = h xor (x * -0x61c8864f)
        h = (h xor (h ushr 16)) * -0x7a143595
        h = h xor (y * -0x3d4d51cb)
        h = (h xor (h ushr 15)) * 0x27d4eb2f
        h = h xor (z * 0x165667b1)
        h = h xor (channel * 0x45d9f3b)
        // Full finalizer avalanche so R, G, B, A channels are independent across (x, y, z)
        h = (h xor (h ushr 16)) * -0x7a143595
        h = (h xor (h ushr 13)) * -0x3d4d51cb
        h = h xor (h ushr 16)
        return h
    }
}

/**
 * Abstraction over OpenGL ES 3.0 texture/sampler allocation & bitmap decoding so all GPU lifecycle
 * behavior (caching, no duplicate uploads, context recreation, 3D upload fallback, cleanup) can
 * be deterministically verified on the JVM without requiring a hardware EGL surface.
 */
interface GlTextureBackend {
    fun uploadEncodedImage2d(bytes: ByteArray, maxSize: Int): UploadedTextureSpec?
    fun uploadRgba2d(width: Int, height: Int, rgba: ByteArray): Int
    fun uploadRgba3d(width: Int, height: Int, depth: Int, rgba: ByteArray): Int
    fun createSampler(filter: MilkDropTextureFilter, wrap: MilkDropTextureWrap): Int
    fun bindTextureUnit(unit: Int, glTarget: Int, textureId: Int, samplerId: Int)
    fun unbindSamplerUnit(unit: Int)
    fun setActiveTextureUnit(unit: Int)
    fun deleteTextures(ids: IntArray)
    fun deleteSamplers(ids: IntArray)
}

data class UploadedTextureSpec(
    val textureId: Int,
    val width: Int,
    val height: Int
)

internal class AndroidGlTextureBackend : GlTextureBackend {

    override fun uploadEncodedImage2d(bytes: ByteArray, maxSize: Int): UploadedTextureSpec? {
        if (bytes.isEmpty()) return null
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val decoded: Bitmap = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull() ?: return null

        var uploadBitmap: Bitmap = decoded
        try {
            if (decoded.width <= 0 || decoded.height <= 0 || decoded.isRecycled) {
                return null
            }
            if (decoded.config != Bitmap.Config.ARGB_8888) {
                val converted = runCatching {
                    decoded.copy(Bitmap.Config.ARGB_8888, false)
                }.getOrNull()
                if (converted != null) {
                    uploadBitmap = converted
                    decoded.recycle()
                }
            }
            if (uploadBitmap.width > maxSize || uploadBitmap.height > maxSize) {
                val scale = min(
                    maxSize.toFloat() / uploadBitmap.width.toFloat(),
                    maxSize.toFloat() / uploadBitmap.height.toFloat()
                )
                val targetW = (uploadBitmap.width * scale).toInt().coerceAtLeast(1)
                val targetH = (uploadBitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(uploadBitmap, targetW, targetH, true)
                if (scaled !== uploadBitmap) {
                    uploadBitmap.recycle()
                    uploadBitmap = scaled
                }
            }

            while (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
                // Drain prior errors
            }
            val texIds = IntArray(1)
            GLES30.glGenTextures(1, texIds, 0)
            val texId = texIds[0]
            if (texId == 0) return null

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, uploadBitmap, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

            if (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
                GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
                return null
            }
            return UploadedTextureSpec(texId, uploadBitmap.width, uploadBitmap.height)
        } finally {
            if (!uploadBitmap.isRecycled) {
                uploadBitmap.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    override fun uploadRgba2d(width: Int, height: Int, rgba: ByteArray): Int {
        if (width <= 0 || height <= 0 || rgba.size < width * height * 4) return 0
        while (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            // Drain prior errors
        }
        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        val texId = texIds[0]
        if (texId == 0) return 0

        val buf = ByteBuffer.allocateDirect(width * height * 4).apply {
            put(rgba, 0, width * height * 4)
            position(0)
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            width,
            height,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            buf
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        if (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
            return 0
        }
        return texId
    }

    override fun uploadRgba3d(width: Int, height: Int, depth: Int, rgba: ByteArray): Int {
        val byteCount = width * height * depth * 4
        if (width <= 0 || height <= 0 || depth <= 0 || rgba.size < byteCount) return 0
        while (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            // Drain prior errors
        }
        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        val texId = texIds[0]
        if (texId == 0) return 0

        val buf = ByteBuffer.allocateDirect(byteCount).apply {
            put(rgba, 0, byteCount)
            position(0)
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texId)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_REPEAT)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D,
            0,
            GLES30.GL_RGBA8,
            width,
            height,
            depth,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            buf
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)

        if (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
            return 0
        }
        return texId
    }

    override fun createSampler(filter: MilkDropTextureFilter, wrap: MilkDropTextureWrap): Int {
        while (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            // Drain prior errors
        }
        val ids = IntArray(1)
        GLES30.glGenSamplers(1, ids, 0)
        val samplerId = ids[0]
        if (samplerId == 0 || GLES30.glGetError() != GLES30.GL_NO_ERROR) return 0
        val glFilter = when (filter) {
            MilkDropTextureFilter.POINT -> GLES30.GL_NEAREST
            MilkDropTextureFilter.LINEAR -> GLES30.GL_LINEAR
        }
        val glWrap = when (wrap) {
            MilkDropTextureWrap.WRAP -> GLES30.GL_REPEAT
            MilkDropTextureWrap.CLAMP -> GLES30.GL_CLAMP_TO_EDGE
        }
        GLES30.glSamplerParameteri(samplerId, GLES30.GL_TEXTURE_MIN_FILTER, glFilter)
        GLES30.glSamplerParameteri(samplerId, GLES30.GL_TEXTURE_MAG_FILTER, glFilter)
        GLES30.glSamplerParameteri(samplerId, GLES30.GL_TEXTURE_WRAP_S, glWrap)
        GLES30.glSamplerParameteri(samplerId, GLES30.GL_TEXTURE_WRAP_T, glWrap)
        GLES30.glSamplerParameteri(samplerId, GLES30.GL_TEXTURE_WRAP_R, glWrap)
        if (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            GLES30.glDeleteSamplers(1, intArrayOf(samplerId), 0)
            return 0
        }
        return samplerId
    }

    override fun bindTextureUnit(unit: Int, glTarget: Int, textureId: Int, samplerId: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(glTarget, textureId)
        GLES30.glBindSampler(unit, samplerId)
    }

    override fun unbindSamplerUnit(unit: Int) {
        GLES30.glBindSampler(unit, 0)
    }

    override fun setActiveTextureUnit(unit: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
    }

    override fun deleteTextures(ids: IntArray) {
        if (ids.isNotEmpty()) {
            GLES30.glDeleteTextures(ids.size, ids, 0)
        }
    }

    override fun deleteSamplers(ids: IntArray) {
        if (ids.isNotEmpty()) {
            GLES30.glDeleteSamplers(ids.size, ids, 0)
        }
    }
}

/**
 * Manages MilkDrop texture discovery (`assets/milk_textures/`), deterministic procedural 2D & 3D
 * noise generation, GL texture/sampler caching, missing/unsupported fallbacks, and EGL context
 * recreation cleanly off the UI/audio threads.
 */
class MilkDropTextureManager internal constructor(
    private val assetSource: TextureAssetSource? = null,
    private val glBackend: GlTextureBackend = AndroidGlTextureBackend()
) {
    constructor(context: Context? = null) : this(
        assetSource = context?.applicationContext?.assets?.let { AndroidTextureAssetSource(it) },
        glBackend = AndroidGlTextureBackend()
    )

    private data class SamplerModeKey(
        val filter: MilkDropTextureFilter,
        val wrap: MilkDropTextureWrap
    )

    private var assetsIndexed = false
    private val externalAssetRegistry = LinkedHashMap<String, ExternalTextureAssetEntry>()
    private val discoveredAssetsList = mutableListOf<ExternalTextureAssetEntry>()

    private var capabilities = TextureCapabilityInfo()
    private var glReady = false
    private val glTextures = LinkedHashMap<String, GlTextureEntry>()
    private val samplerObjects = LinkedHashMap<SamplerModeKey, Int>()
    private var neutralFallbackEntry: GlTextureEntry? = null
    private var neutralFallback3dEntry: GlTextureEntry? = null
    private val diagnostics = LinkedHashMap<String, String>()

    private var preparedPresetRef: ParsedMilkDropPreset? = null
    private var preparedPolicy: Shader3dFallbackPolicy? = null
    private var preparedBindings: List<PreparedTextureBinding> = emptyList()
    private var lastBoundAuxUnitMax = 0

    /**
     * Validates and resolves a relative path inside `milk_textures/`, rejecting traversal or
     * out-of-root paths.
     */
    fun resolveTextureAssetPath(relativeOrFullPath: String): String? {
        val raw = relativeOrFullPath.trim()
        if (raw.isEmpty() || raw.contains("..") || raw.contains('\\')) return null
        val normalizedSlashes = raw.removePrefix("/").trimEnd('/')
        val withoutRoot = if (normalizedSlashes == TEXTURE_ASSET_ROOT) {
            return null
        } else if (normalizedSlashes.startsWith("$TEXTURE_ASSET_ROOT/")) {
            normalizedSlashes.removePrefix("$TEXTURE_ASSET_ROOT/")
        } else {
            normalizedSlashes
        }
        val segments = withoutRoot.split('/')
        if (segments.isEmpty() || segments.any { it.isEmpty() || it == "." || it == ".." || it.startsWith(".") }) {
            return null
        }
        return "$TEXTURE_ASSET_ROOT/${segments.joinToString("/")}"
    }

    /**
     * Normalizes a MilkDrop texture/sampler reference into a canonical lookup key by stripping
     * optional `sampler_` and `pw_`/`pc_`/`fw_`/`fc_` prefixes plus supported image extensions.
     */
    fun normalizeLookupKey(rawName: String): String {
        val trimmed = rawName.trim().replace('\\', '/').trimStart('/')
        if (trimmed.isEmpty()) return ""
        val withoutRoot = trimmed.removePrefix("$TEXTURE_ASSET_ROOT/")
        val strippedSampler = if (withoutRoot.startsWith("sampler_", ignoreCase = true)) {
            MilkDropPresetParser.parseSamplerReference(withoutRoot).resolvedName
        } else {
            val lower = withoutRoot.lowercase()
            when {
                lower.startsWith("pw_") && lower.length > 3 -> lower.substring(3)
                lower.startsWith("pc_") && lower.length > 3 -> lower.substring(3)
                lower.startsWith("fw_") && lower.length > 3 -> lower.substring(3)
                lower.startsWith("fc_") && lower.length > 3 -> lower.substring(3)
                else -> lower
            }
        }
        val ext = strippedSampler.substringAfterLast('.', "")
        return if (ext in SUPPORTED_IMAGE_EXTENSIONS && strippedSampler.contains('.')) {
            strippedSampler.substringBeforeLast('.')
        } else {
            strippedSampler
        }
    }

    fun discoverExternalAssets(): List<ExternalTextureAssetEntry> {
        if (assetsIndexed) return discoveredAssetsList
        assetsIndexed = true
        externalAssetRegistry.clear()
        discoveredAssetsList.clear()

        val source = assetSource ?: return emptyList()

        fun scanDir(assetDir: String, relDir: String) {
            val children = runCatching { source.list(assetDir) }.getOrDefault(emptyList()).sorted()
            for (name in children) {
                if (name.isBlank() || name.startsWith(".")) continue
                val childRel = if (relDir.isEmpty()) name else "$relDir/$name"
                val childAssetPath = resolveTextureAssetPath(childRel) ?: continue
                val nested = runCatching { source.list(childAssetPath) }.getOrDefault(emptyList())
                if (nested.isNotEmpty()) {
                    scanDir(childAssetPath, childRel)
                    continue
                }
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in SUPPORTED_IMAGE_EXTENSIONS) continue

                val relWithoutExt = childRel.substringBeforeLast('.').lowercase()
                val baseWithoutExt = name.substringBeforeLast('.').lowercase()
                val entry = ExternalTextureAssetEntry(
                    normalizedKey = relWithoutExt,
                    relativePath = childRel,
                    assetPath = childAssetPath,
                    extension = ext
                )
                discoveredAssetsList.add(entry)
                externalAssetRegistry.putIfAbsent(relWithoutExt, entry)
                externalAssetRegistry.putIfAbsent(childRel.lowercase(), entry)
                if (relWithoutExt.contains('/')) {
                    externalAssetRegistry.putIfAbsent(relWithoutExt.replace('/', '_'), entry)
                    externalAssetRegistry.putIfAbsent(baseWithoutExt, entry)
                }
            }
        }

        scanDir(TEXTURE_ASSET_ROOT, "")
        return discoveredAssetsList
    }

    fun findExternalAsset(query: String): ExternalTextureAssetEntry? {
        discoverExternalAssets()
        val key = normalizeLookupKey(query)
        if (key.isEmpty()) return null
        return externalAssetRegistry[key]
    }

    fun availableExternalTextureNames(): Set<String> {
        discoverExternalAssets()
        return externalAssetRegistry.keys
    }

    /**
     * Clears stale GPU handle maps after EGL context loss without calling `glDeleteTextures` on an
     * invalidated context. Preserves the discovered asset index.
     */
    fun onGlContextLost() {
        glReady = false
        glTextures.clear()
        samplerObjects.clear()
        neutralFallbackEntry = null
        neutralFallback3dEntry = null
        preparedPresetRef = null
        preparedPolicy = null
        preparedBindings = emptyList()
        lastBoundAuxUnitMax = 0
    }

    /**
     * Initializes GPU texture resources on the GL thread: discovers assets in `milk_textures/`,
     * allocates the shared 2x2 neutral fallback texture and ES 3.0 sampler objects, and preloads
     * bundled external image assets up to [preloadLimit].
     */
    fun onGlContextReady(
        capabilities: TextureCapabilityInfo = TextureCapabilityInfo.detectFromCurrentGlContext(),
        preloadLimit: Int = DEFAULT_PRELOAD_EXTERNAL_LIMIT
    ) {
        onGlContextLost()
        this.capabilities = capabilities
        diagnostics.clear()
        glReady = true

        ensureNeutralFallbackTexture()
        ensureSamplersCreated()

        val assets = discoverExternalAssets()
        var preloaded = 0
        for (entry in assets) {
            if (preloaded >= preloadLimit) break
            getOrUploadExternalTexture(entry)
            preloaded++
        }
    }

    /**
     * Releases all active GL texture and sampler allocations on the active GL thread.
     */
    fun releaseGlResources() {
        val texIds = glTextures.values.map { it.textureId }.filter { it != 0 }.distinct().toIntArray()
        if (texIds.isNotEmpty()) {
            glBackend.deleteTextures(texIds)
        }
        val samplerIds = samplerObjects.values.filter { it != 0 }.distinct().toIntArray()
        if (samplerIds.isNotEmpty()) {
            glBackend.deleteSamplers(samplerIds)
        }
        onGlContextLost()
    }

    /**
     * Reports the shader sampler declaration type expected for [ref] under [shader3dPolicy].
     */
    fun effectiveShaderSamplerType(
        ref: MilkDropSamplerRef,
        shader3dPolicy: Shader3dFallbackPolicy = Shader3dFallbackPolicy.SHADER_ADAPTED_TO_2D_WHEN_UNSUPPORTED
    ): ShaderSamplerType {
        if (ref.category != MilkDropSamplerCategory.NOISE_3D_VOLUME) {
            return ShaderSamplerType.SAMPLER_2D
        }
        return when (shader3dPolicy) {
            Shader3dFallbackPolicy.SHADER_ADAPTED_TO_2D_WHEN_UNSUPPORTED -> {
                if (capabilities.supports3dTextures) ShaderSamplerType.SAMPLER_3D
                else ShaderSamplerType.SAMPLER_2D
            }
            Shader3dFallbackPolicy.STRICT_SAMPLER_3D -> ShaderSamplerType.SAMPLER_3D
        }
    }

    /**
     * Ensures every sampler referenced by [preset] has its backing GPU resource decoded/generated
     * and cached once on the GL thread, and builds the zero-allocation binding plan used per frame.
     */
    fun preparePresetTextures(
        preset: ParsedMilkDropPreset,
        shader3dPolicy: Shader3dFallbackPolicy = Shader3dFallbackPolicy.SHADER_ADAPTED_TO_2D_WHEN_UNSUPPORTED
    ): List<PreparedTextureBinding> {
        if (preparedPresetRef === preset && preparedPolicy == shader3dPolicy && glReady) {
            return preparedBindings
        }
        if (!glReady) {
            preparedPresetRef = preset
            preparedPolicy = shader3dPolicy
            preparedBindings = emptyList()
            return emptyList()
        }

        val maxAuxUnits = (capabilities.maxTextureImageUnits - 1).coerceAtLeast(0)
        val plan = ArrayList<PreparedTextureBinding>(min(preset.samplerRefs.size, maxAuxUnits))
        var nextUnit = 1

        for (ref in preset.samplerRefs) {
            if (nextUnit >= capabilities.maxTextureImageUnits) {
                recordDiagnostic(
                    "unit_limit",
                    "Sampler '${ref.samplerSymbol}' exceeded max GL texture image units (${capabilities.maxTextureImageUnits})."
                )
                break
            }

            val expectedSamplerType = effectiveShaderSamplerType(ref, shader3dPolicy)
            val resolved = resolveTextureEntryForSampler(ref, expectedSamplerType)
            val targetMatches = resolved.glTarget == expectedSamplerType.requiredGlTarget
            val hasTexture = ref.category == MilkDropSamplerCategory.MAIN_FEEDBACK || resolved.textureId != 0
            val bindable = targetMatches && hasTexture

            val samplerId = samplerObjects[SamplerModeKey(ref.filter, ref.wrap)] ?: 0
            plan.add(
                PreparedTextureBinding(
                    samplerSymbol = ref.samplerSymbol,
                    resolvedName = ref.resolvedName,
                    textureUnit = nextUnit,
                    filter = ref.filter,
                    wrap = ref.wrap,
                    category = ref.category,
                    origin = resolved.origin,
                    expectedShaderSamplerType = expectedSamplerType,
                    glTarget = if (bindable) resolved.glTarget else 0,
                    staticTextureId = if (bindable) resolved.textureId else 0,
                    samplerId = samplerId,
                    isFallback = resolved.isFallback || !bindable,
                    isBoundOnGpu = bindable
                )
            )
            nextUnit++
        }

        preparedPresetRef = preset
        preparedPolicy = shader3dPolicy
        preparedBindings = plan
        return plan
    }

    /**
     * Binds all prepared preset textures to their assigned auxiliary texture units `1..N` on the
     * GL thread and restores active texture unit `0` cleanly for built-in feedback/composite passes.
     * Enforces target parity so a `GL_TEXTURE_2D` fallback is never bound to a `sampler3D` slot.
     */
    fun bindPreparedTextures(mainFeedbackTexId: Int) {
        if (!glReady) return
        val plan = preparedBindings
        var highestBoundUnit = 0

        for (i in plan.indices) {
            val binding = plan[i]
            if (!binding.isBoundOnGpu) {
                glBackend.unbindSamplerUnit(binding.textureUnit)
                continue
            }
            if (binding.glTarget != binding.expectedShaderSamplerType.requiredGlTarget) {
                recordDiagnostic(
                    "target_mismatch:${binding.resolvedName}",
                    "Prevented binding target 0x${binding.glTarget.toString(16)} to ${binding.expectedShaderSamplerType} on unit ${binding.textureUnit}."
                )
                glBackend.unbindSamplerUnit(binding.textureUnit)
                continue
            }
            val texId = when (binding.category) {
                MilkDropSamplerCategory.MAIN_FEEDBACK -> mainFeedbackTexId
                else -> binding.staticTextureId
            }
            if (texId != 0) {
                glBackend.bindTextureUnit(
                    unit = binding.textureUnit,
                    glTarget = binding.glTarget,
                    textureId = texId,
                    samplerId = binding.samplerId
                )
                if (binding.textureUnit > highestBoundUnit) {
                    highestBoundUnit = binding.textureUnit
                }
            } else {
                glBackend.unbindSamplerUnit(binding.textureUnit)
            }
        }

        if (lastBoundAuxUnitMax > highestBoundUnit) {
            for (staleUnit in (highestBoundUnit + 1)..lastBoundAuxUnitMax) {
                glBackend.unbindSamplerUnit(staleUnit)
            }
        }
        lastBoundAuxUnitMax = highestBoundUnit

        glBackend.unbindSamplerUnit(0)
        glBackend.setActiveTextureUnit(0)
    }

    /**
     * Resolves the 2D texture and sampler object for a MilkDrop textured custom shape on the GL
     * thread. Standard MilkDrop shapes (`textureRef == null`) sample the main feedback buffer
     * (`mainFeedbackTexId`), falling back safely to the 2x2 neutral fallback texture whenever the
     * target texture is missing, invalid, corrupt, reserved (blur), or 3D-only.
     */
    fun resolveCustomShapeTexture(
        textureRef: String?,
        mainFeedbackTexId: Int,
        defaultWrap: MilkDropTextureWrap = MilkDropTextureWrap.WRAP
    ): ShapeTextureBinding {
        val defaultSamplerId = getSamplerId(MilkDropTextureFilter.LINEAR, defaultWrap)
        if (!glReady) {
            return ShapeTextureBinding(
                glTarget = GLES30.GL_TEXTURE_2D,
                textureId = 0,
                samplerId = defaultSamplerId,
                origin = TextureAssetOrigin.MISSING_FALLBACK,
                isFallback = true
            )
        }

        val trimmed = textureRef?.trim()?.takeIf { it.isNotEmpty() }
        if (trimmed == null) {
            return if (mainFeedbackTexId > 0) {
                ShapeTextureBinding(
                    glTarget = GLES30.GL_TEXTURE_2D,
                    textureId = mainFeedbackTexId,
                    samplerId = defaultSamplerId,
                    origin = TextureAssetOrigin.MAIN_FEEDBACK,
                    isFallback = false
                )
            } else {
                recordDiagnostic(
                    "shape_main_unavailable",
                    "Textured custom shape requested main feedback before allocation; bound neutral fallback texture."
                )
                val fallback = ensureNeutralFallbackTexture()
                ShapeTextureBinding(
                    glTarget = GLES30.GL_TEXTURE_2D,
                    textureId = fallback.textureId,
                    samplerId = defaultSamplerId,
                    origin = TextureAssetOrigin.MISSING_FALLBACK,
                    isFallback = true
                )
            }
        }

        if (trimmed.contains("..") || trimmed.contains('\\') || trimmed.startsWith('.')) {
            recordDiagnostic(
                "shape_invalid:$trimmed",
                "Invalid custom shape texture reference '$trimmed'; bound neutral fallback texture."
            )
            val fallback = ensureNeutralFallbackTexture()
            return ShapeTextureBinding(
                glTarget = GLES30.GL_TEXTURE_2D,
                textureId = fallback.textureId,
                samplerId = defaultSamplerId,
                origin = TextureAssetOrigin.MISSING_FALLBACK,
                isFallback = true
            )
        }

        val ref = MilkDropPresetParser.parseSamplerReference(trimmed)
        val effectiveWrap = if (ref.hasExplicitSamplingPrefix) ref.wrap else defaultWrap
        val samplerId = getSamplerId(ref.filter, effectiveWrap)

        return when (ref.category) {
            MilkDropSamplerCategory.MAIN_FEEDBACK -> {
                if (mainFeedbackTexId > 0) {
                    ShapeTextureBinding(
                        glTarget = GLES30.GL_TEXTURE_2D,
                        textureId = mainFeedbackTexId,
                        samplerId = samplerId,
                        origin = TextureAssetOrigin.MAIN_FEEDBACK,
                        isFallback = false
                    )
                } else {
                    recordDiagnostic(
                        "shape_main_unavailable",
                        "Textured custom shape requested main feedback before allocation; bound neutral fallback texture."
                    )
                    val fallback = ensureNeutralFallbackTexture()
                    ShapeTextureBinding(
                        glTarget = GLES30.GL_TEXTURE_2D,
                        textureId = fallback.textureId,
                        samplerId = samplerId,
                        origin = TextureAssetOrigin.MISSING_FALLBACK,
                        isFallback = true
                    )
                }
            }
            MilkDropSamplerCategory.BLUR_PYRAMID -> {
                recordDiagnostic(
                    "reserved:${ref.resolvedName}",
                    "Sampler '${ref.resolvedName}' is reserved for future multi-pass blur pyramid; bound neutral fallback to custom shape."
                )
                val fallback = ensureNeutralFallbackTexture()
                ShapeTextureBinding(
                    glTarget = GLES30.GL_TEXTURE_2D,
                    textureId = fallback.textureId,
                    samplerId = samplerId,
                    origin = TextureAssetOrigin.RESERVED_BLUR,
                    isFallback = true
                )
            }
            MilkDropSamplerCategory.NOISE_3D_VOLUME -> {
                recordDiagnostic(
                    "shape_unsupported_3d:${ref.resolvedName}",
                    "3D volume texture '${ref.resolvedName}' is unsupported for 2D custom shape sampling; bound 2D neutral fallback."
                )
                val fallback = ensureNeutralFallbackTexture()
                ShapeTextureBinding(
                    glTarget = GLES30.GL_TEXTURE_2D,
                    textureId = fallback.textureId,
                    samplerId = samplerId,
                    origin = TextureAssetOrigin.MISSING_FALLBACK,
                    isFallback = true
                )
            }
            MilkDropSamplerCategory.NOISE_2D,
            MilkDropSamplerCategory.EXTERNAL_TEXTURE -> {
                val entry = resolveTextureEntryForSampler(ref, ShaderSamplerType.SAMPLER_2D)
                val safeTexId = if (entry.glTarget == GLES30.GL_TEXTURE_2D && entry.textureId > 0) {
                    entry.textureId
                } else {
                    ensureNeutralFallbackTexture().textureId
                }
                ShapeTextureBinding(
                    glTarget = GLES30.GL_TEXTURE_2D,
                    textureId = safeTexId,
                    samplerId = samplerId,
                    origin = entry.origin,
                    isFallback = entry.isFallback || entry.textureId <= 0
                )
            }
        }
    }

    fun bindCustomShapeTexture(binding: ShapeTextureBinding, unit: Int = 0) {
        if (!glReady) return
        if (binding.glTarget == GLES30.GL_TEXTURE_2D && binding.textureId > 0) {
            glBackend.bindTextureUnit(
                unit = unit,
                glTarget = binding.glTarget,
                textureId = binding.textureId,
                samplerId = binding.samplerId
            )
        } else {
            val fallback = ensureNeutralFallbackTexture()
            if (fallback.textureId > 0) {
                glBackend.bindTextureUnit(
                    unit = unit,
                    glTarget = GLES30.GL_TEXTURE_2D,
                    textureId = fallback.textureId,
                    samplerId = binding.samplerId
                )
            } else {
                glBackend.unbindSamplerUnit(unit)
            }
        }
    }

    fun unbindCustomShapeTexture(unit: Int = 0) {
        if (!glReady) return
        glBackend.unbindSamplerUnit(unit)
        glBackend.setActiveTextureUnit(unit)
    }

    fun getCurrentBindings(): List<PreparedTextureBinding> = preparedBindings

    fun getCachedTextureEntry(cacheKey: String): GlTextureEntry? = glTextures[cacheKey]

    fun getCachedTextureCount(): Int = glTextures.size

    fun getSamplerId(filter: MilkDropTextureFilter, wrap: MilkDropTextureWrap): Int {
        return samplerObjects[SamplerModeKey(filter, wrap)] ?: 0
    }

    fun getDiagnostics(): List<String> = diagnostics.values.toList()

    fun getLoadedExternalTextureKeys(): List<String> {
        return glTextures.values
            .filter { it.origin == TextureAssetOrigin.EXTERNAL_ASSET }
            .map { it.key.removePrefix(CACHE_PREFIX_EXTERNAL) }
    }

    fun getLoadedNoiseTextureKeys(): List<String> {
        return glTextures.values
            .filter {
                it.origin == TextureAssetOrigin.PROCEDURAL_NOISE_2D ||
                    it.origin == TextureAssetOrigin.PROCEDURAL_NOISE_3D
            }
            .map { it.key.substringAfter(':') }
    }

    private fun resolveTextureEntryForSampler(
        ref: MilkDropSamplerRef,
        expectedSamplerType: ShaderSamplerType
    ): GlTextureEntry {
        return when (ref.category) {
            MilkDropSamplerCategory.MAIN_FEEDBACK -> GlTextureEntry(
                key = "builtin:main",
                textureId = 0, // Dynamically supplied per frame from fboTexIds[readIndex]
                glTarget = GLES30.GL_TEXTURE_2D,
                width = 0,
                height = 0,
                depth = 1,
                origin = TextureAssetOrigin.MAIN_FEEDBACK,
                isFallback = false
            )
            MilkDropSamplerCategory.BLUR_PYRAMID -> {
                recordDiagnostic(
                    "reserved:${ref.resolvedName}",
                    "Sampler '${ref.resolvedName}' is reserved for future multi-pass blur pyramid (GetBlur1/GetBlur2/GetBlur3 not implemented in Milestone 3); bound neutral fallback."
                )
                val fallback = ensureNeutralFallbackTexture()
                fallback.copy(origin = TextureAssetOrigin.RESERVED_BLUR, isFallback = true)
            }
            MilkDropSamplerCategory.NOISE_2D -> {
                val type = ProceduralNoiseType.fromNormalizedName(ref.resolvedName)
                    ?: ProceduralNoiseType.NOISE_LQ
                getOrGenerateNoise2d(type)
            }
            MilkDropSamplerCategory.NOISE_3D_VOLUME -> {
                val type = ProceduralNoiseType.fromNormalizedName(ref.resolvedName)
                    ?: ProceduralNoiseType.NOISEVOL_LQ
                getOrGenerateNoise3dWithFallback(type, expectedSamplerType)
            }
            MilkDropSamplerCategory.EXTERNAL_TEXTURE -> {
                val entry = findExternalAsset(ref.resolvedName)
                if (entry == null) {
                    recordDiagnostic(
                        "missing:${ref.resolvedName}",
                        "External texture '${ref.resolvedName}' not found in $TEXTURE_ASSET_ROOT/; bound neutral fallback texture."
                    )
                    ensureNeutralFallbackTexture()
                } else {
                    getOrUploadExternalTexture(entry)
                }
            }
        }
    }

    private fun getOrUploadExternalTexture(entry: ExternalTextureAssetEntry): GlTextureEntry {
        val cacheKey = "$CACHE_PREFIX_EXTERNAL${entry.normalizedKey}"
        glTextures[cacheKey]?.let { return it }

        val source = assetSource
        val bytes = source?.let { runCatching { it.openBytes(entry.assetPath) }.getOrNull() }
        if (bytes == null || bytes.isEmpty()) {
            recordDiagnostic(
                "unreadable:${entry.normalizedKey}",
                "External texture '${entry.assetPath}' missing or unreadable; bound neutral fallback texture."
            )
            val fallback = ensureNeutralFallbackTexture()
            glTextures[cacheKey] = fallback
            return fallback
        }

        val uploaded = glBackend.uploadEncodedImage2d(bytes, capabilities.max2dTextureSize)
        if (uploaded == null || uploaded.textureId == 0) {
            recordDiagnostic(
                "decode_fail:${entry.normalizedKey}",
                "Failed to decode/upload '${entry.assetPath}'; bound neutral fallback texture."
            )
            val fallback = ensureNeutralFallbackTexture()
            glTextures[cacheKey] = fallback
            return fallback
        }

        val cached = GlTextureEntry(
            key = cacheKey,
            textureId = uploaded.textureId,
            glTarget = GLES30.GL_TEXTURE_2D,
            width = uploaded.width,
            height = uploaded.height,
            depth = 1,
            origin = TextureAssetOrigin.EXTERNAL_ASSET,
            isFallback = false
        )
        glTextures[cacheKey] = cached
        return cached
    }

    private fun getOrGenerateNoise2d(type: ProceduralNoiseType): GlTextureEntry {
        val safeType = if (type.is3D) {
            if (type == ProceduralNoiseType.NOISEVOL_HQ) ProceduralNoiseType.NOISE_HQ
            else ProceduralNoiseType.NOISE_LQ
        } else {
            type
        }
        val cacheKey = "$CACHE_PREFIX_NOISE_2D${safeType.normalizedName}"
        glTextures[cacheKey]?.let { return it }

        val rgba = DeterministicNoiseGenerator.generateRgbaBytes(safeType)
        val texId = glBackend.uploadRgba2d(safeType.width, safeType.height, rgba)
        if (texId == 0) {
            recordDiagnostic(
                "noise2d_fail:${safeType.normalizedName}",
                "GL upload failed for 2D procedural noise '${safeType.normalizedName}'; bound neutral fallback."
            )
            return ensureNeutralFallbackTexture()
        }

        val entry = GlTextureEntry(
            key = cacheKey,
            textureId = texId,
            glTarget = GLES30.GL_TEXTURE_2D,
            width = safeType.width,
            height = safeType.height,
            depth = 1,
            origin = TextureAssetOrigin.PROCEDURAL_NOISE_2D,
            isFallback = false
        )
        glTextures[cacheKey] = entry
        return entry
    }

    private fun getOrGenerateNoise3dWithFallback(
        type: ProceduralNoiseType,
        expectedSamplerType: ShaderSamplerType
    ): GlTextureEntry {
        val fallback2dType = if (type == ProceduralNoiseType.NOISEVOL_HQ) {
            ProceduralNoiseType.NOISE_HQ
        } else {
            ProceduralNoiseType.NOISE_LQ
        }

        if (!capabilities.supports3dTextures) {
            if (expectedSamplerType == ShaderSamplerType.SAMPLER_2D) {
                recordDiagnostic(
                    "noise3d_adapted_2d:${type.normalizedName}",
                    "3D textures unsupported (GLES=${capabilities.glEsMajorVersion}, max3D=${capabilities.max3dTextureSize}, OES_texture_3D=${capabilities.hasOesTexture3d}); using type-matched 2D '${fallback2dType.normalizedName}' under sampler2D rewrite."
                )
                return getOrGenerateNoise2d(fallback2dType).copy(isFallback = true)
            }
            recordDiagnostic(
                "noise3d_unbound:${type.normalizedName}",
                "3D textures unsupported for sampler3D '${type.normalizedName}'; withheld GL_TEXTURE_2D bind to avoid sampler3D type mismatch."
            )
            return UNBOUND_3D_FALLBACK_ENTRY
        }

        val cacheKey = "$CACHE_PREFIX_NOISE_3D${type.normalizedName}"
        glTextures[cacheKey]?.let { return it }

        val rgba = DeterministicNoiseGenerator.generateRgbaBytes(type)
        val texId = glBackend.uploadRgba3d(type.width, type.height, type.depth, rgba)
        if (texId == 0) {
            val neutral3d = ensureNeutralFallback3dTexture()
            if (neutral3d != null) {
                recordDiagnostic(
                    "noise3d_upload_fail:${type.normalizedName}",
                    "GL 3D texture upload failed for '${type.normalizedName}'; bound minimal 3D neutral fallback texture."
                )
                return neutral3d
            }
            recordDiagnostic(
                "noise3d_upload_fail:${type.normalizedName}",
                "GL 3D texture upload failed for '${type.normalizedName}'; withheld GL_TEXTURE_2D bind to preserve sampler3D type safety."
            )
            return UNBOUND_3D_FALLBACK_ENTRY
        }

        val entry = GlTextureEntry(
            key = cacheKey,
            textureId = texId,
            glTarget = GLES30.GL_TEXTURE_3D,
            width = type.width,
            height = type.height,
            depth = type.depth,
            origin = TextureAssetOrigin.PROCEDURAL_NOISE_3D,
            isFallback = false
        )
        glTextures[cacheKey] = entry
        return entry
    }

    private fun ensureNeutralFallback3dTexture(): GlTextureEntry? {
        neutralFallback3dEntry?.let { return it }
        glTextures[CACHE_KEY_NEUTRAL_FALLBACK_3D]?.let {
            neutralFallback3dEntry = it
            return it
        }
        val texId = glBackend.uploadRgba3d(2, 2, 2, NEUTRAL_FALLBACK_3D_PIXELS)
        if (texId == 0) return null
        val created = GlTextureEntry(
            key = CACHE_KEY_NEUTRAL_FALLBACK_3D,
            textureId = texId,
            glTarget = GLES30.GL_TEXTURE_3D,
            width = 2,
            height = 2,
            depth = 2,
            origin = TextureAssetOrigin.MISSING_FALLBACK,
            isFallback = true
        )
        glTextures[CACHE_KEY_NEUTRAL_FALLBACK_3D] = created
        neutralFallback3dEntry = created
        return created
    }

    private fun ensureNeutralFallbackTexture(): GlTextureEntry {
        neutralFallbackEntry?.let { return it }
        val existing = glTextures[CACHE_KEY_NEUTRAL_FALLBACK]
        if (existing != null) {
            neutralFallbackEntry = existing
            return existing
        }
        val texId = glBackend.uploadRgba2d(2, 2, NEUTRAL_FALLBACK_PIXELS)
        val created = GlTextureEntry(
            key = CACHE_KEY_NEUTRAL_FALLBACK,
            textureId = texId,
            glTarget = GLES30.GL_TEXTURE_2D,
            width = 2,
            height = 2,
            depth = 1,
            origin = TextureAssetOrigin.MISSING_FALLBACK,
            isFallback = true
        )
        if (texId != 0) {
            glTextures[CACHE_KEY_NEUTRAL_FALLBACK] = created
        }
        neutralFallbackEntry = created
        return created
    }

    private fun ensureSamplersCreated() {
        for (filter in MilkDropTextureFilter.entries) {
            for (wrap in MilkDropTextureWrap.entries) {
                val modeKey = SamplerModeKey(filter, wrap)
                if (!samplerObjects.containsKey(modeKey)) {
                    samplerObjects[modeKey] = glBackend.createSampler(filter, wrap)
                }
            }
        }
    }

    private fun recordDiagnostic(key: String, message: String) {
        if (!diagnostics.containsKey(key)) {
            diagnostics[key] = message
        }
    }

    companion object {
        const val TEXTURE_ASSET_ROOT = "milk_textures"
        const val DEFAULT_PRELOAD_EXTERNAL_LIMIT = 32

        private const val CACHE_PREFIX_EXTERNAL = "ext:"
        private const val CACHE_PREFIX_NOISE_2D = "noise2d:"
        private const val CACHE_PREFIX_NOISE_3D = "noise3d:"
        private const val CACHE_KEY_NEUTRAL_FALLBACK = "fallback:neutral"
        private const val CACHE_KEY_NEUTRAL_FALLBACK_3D = "fallback:neutral3d"

        val SUPPORTED_IMAGE_EXTENSIONS: Set<String> = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")

        private val UNBOUND_3D_FALLBACK_ENTRY = GlTextureEntry(
            key = "fallback:unbound3d",
            textureId = 0,
            glTarget = 0,
            width = 0,
            height = 0,
            depth = 0,
            origin = TextureAssetOrigin.MISSING_FALLBACK,
            isFallback = true
        )

        // 2x2 opaque black RGBA fallback pixels (avoids blowing out additive or multiplicative shaders)
        private val NEUTRAL_FALLBACK_PIXELS = byteArrayOf(
            0, 0, 0, -1,
            0, 0, 0, -1,
            0, 0, 0, -1,
            0, 0, 0, -1
        )

        // 2x2x2 opaque black 3D RGBA fallback voxels for sampler3D when 3D upload fails on a 3D context
        private val NEUTRAL_FALLBACK_3D_PIXELS = ByteArray(2 * 2 * 2 * 4) { idx ->
            if (idx % 4 == 3) -1 else 0
        }
    }
}
