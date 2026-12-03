package com.auralis.audio.visualization.shader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.opengl.GLES30
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

/**
 * Decodes user-selected SAF image URIs off the render thread onto bottom-up RGBA8 [ByteBuffer]s
 * and manages their GLES 3.0 `GL_TEXTURE_2D` lifecycle cleanly on the GL thread.
 */
class UserImageTextureLoader(
    private val context: Context? = null,
    private val maxDimensionPx: Int = 1024
) {

    private class DecodedImage(
        val width: Int,
        val height: Int,
        val rgbaBytes: ByteArray,
        val revision: Long
    )

    private class GlUploadedTexture(
        var textureId: Int,
        var width: Int,
        var height: Int,
        var uploadedRevision: Long
    )

    private val revisionGen = AtomicLong(1L)
    private val pendingDecoded = ConcurrentHashMap<String, DecodedImage>()
    private val failedUris = ConcurrentHashMap.newKeySet<String>()
    private val glTextures = HashMap<String, GlUploadedTexture>(8)
    private val texIdScratch = IntArray(1)
    private var stagingDirectBuffer: ByteBuffer? = null

    suspend fun preloadUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        if (uriString == IsfInputValue.AUDIO_TEXTURE_URI || uriString == IsfInputValue.NOISE_TEXTURE_URI) {
            return true
        }
        val appContext = context ?: return false
        if (pendingDecoded.containsKey(uriString)) return true

        return withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                val resolver = appContext.contentResolver

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    failedUris += uriString
                    return@runCatching false
                }

                var sampleSize = 1
                val longest = max(bounds.outWidth, bounds.outHeight)
                while ((longest / sampleSize) > maxDimensionPx) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: run {
                    failedUris += uriString
                    return@runCatching false
                }

                val argbBitmap = if (decoded.config != Bitmap.Config.ARGB_8888) {
                    decoded.copy(Bitmap.Config.ARGB_8888, false).also { decoded.recycle() }
                } else {
                    decoded
                }

                val w = argbBitmap.width
                val h = argbBitmap.height
                val pixels = IntArray(w * h)
                argbBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                argbBitmap.recycle()

                // Flip rows bottom-up so GL UV (0,0) matches standard ISF bottom-left origin
                val rgba = ByteArray(w * h * 4)
                var outIdx = 0
                for (y in (h - 1) downTo 0) {
                    val rowStart = y * w
                    for (x in 0 until w) {
                        val argb = pixels[rowStart + x]
                        rgba[outIdx++] = ((argb shr 16) and 0xFF).toByte()
                        rgba[outIdx++] = ((argb shr 8) and 0xFF).toByte()
                        rgba[outIdx++] = (argb and 0xFF).toByte()
                        rgba[outIdx++] = ((argb ushr 24) and 0xFF).toByte()
                    }
                }

                failedUris.remove(uriString)
                pendingDecoded[uriString] = DecodedImage(
                    width = w,
                    height = h,
                    rgbaBytes = rgba,
                    revision = revisionGen.incrementAndGet()
                )
                true
            }.getOrElse {
                failedUris += uriString
                false
            }
        }
    }

    fun isUriFailed(uriString: String?): Boolean =
        !uriString.isNullOrBlank() && failedUris.contains(uriString)

    /**
     * Binds an ISF image texture onto [textureUnitIndex] and populates `outSize[0..1]`.
     * Must be invoked exclusively on the OpenGL ES render thread.
     */
    fun bindImageTexture(
        uriString: String?,
        textureUnitIndex: Int,
        filter: ShaderTextureFilter,
        wrap: ShaderTextureWrap,
        audioTextureBridge: AudioTextureBridge,
        outSize: FloatArray
    ) {
        if (uriString.isNullOrBlank()) {
            audioTextureBridge.bindFallbackTexture(textureUnitIndex)
            outSize[0] = 1f
            outSize[1] = 1f
            return
        }
        if (uriString == IsfInputValue.AUDIO_TEXTURE_URI) {
            audioTextureBridge.bindAudioTexture(textureUnitIndex, filter, wrap)
            outSize[0] = AudioTexturePacker.WIDTH.toFloat()
            outSize[1] = AudioTexturePacker.HEIGHT.toFloat()
            return
        }
        if (uriString == IsfInputValue.NOISE_TEXTURE_URI) {
            audioTextureBridge.bindProceduralTexture(textureUnitIndex, filter, wrap)
            outSize[0] = AudioTextureBridge.NOISE_TEXTURE_SIZE.toFloat()
            outSize[1] = AudioTextureBridge.NOISE_TEXTURE_SIZE.toFloat()
            return
        }

        val pending = pendingDecoded[uriString]
        val existing = glTextures[uriString]

        if (pending != null && (existing == null || existing.uploadedRevision != pending.revision || existing.textureId == 0)) {
            val uploaded = uploadToGl(pending, existing)
            if (uploaded != null) {
                glTextures[uriString] = uploaded
            }
        }

        val ready = glTextures[uriString]
        if (ready != null && ready.textureId != 0) {
            audioTextureBridge.bindExternalTexture(textureUnitIndex, ready.textureId, filter, wrap)
            outSize[0] = ready.width.toFloat()
            outSize[1] = ready.height.toFloat()
        } else {
            audioTextureBridge.bindFallbackTexture(textureUnitIndex)
            outSize[0] = 1f
            outSize[1] = 1f
        }
    }

    private fun uploadToGl(decoded: DecodedImage, target: GlUploadedTexture?): GlUploadedTexture? {
        val texId = if (target != null && target.textureId != 0) {
            target.textureId
        } else {
            GLES30.glGenTextures(1, texIdScratch, 0)
            texIdScratch[0]
        }
        if (texId == 0) return null

        val byteCount = decoded.rgbaBytes.size
        val buf = ensureStagingDirectBuffer(byteCount)
        buf.clear()
        buf.put(decoded.rgbaBytes, 0, byteCount)
        buf.position(0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            decoded.width,
            decoded.height,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            buf
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        return if (target != null) {
            target.textureId = texId
            target.width = decoded.width
            target.height = decoded.height
            target.uploadedRevision = decoded.revision
            target
        } else {
            GlUploadedTexture(texId, decoded.width, decoded.height, decoded.revision)
        }
    }

    private fun ensureStagingDirectBuffer(minBytes: Int): ByteBuffer {
        val current = stagingDirectBuffer
        if (current != null && current.capacity() >= minBytes) {
            return current
        }
        val created = ByteBuffer.allocateDirect(minBytes).order(ByteOrder.nativeOrder())
        stagingDirectBuffer = created
        return created
    }

    fun onContextLost() {
        glTextures.clear()
    }

    fun release() {
        if (glTextures.isNotEmpty()) {
            val ids = IntArray(glTextures.size)
            var count = 0
            for (entry in glTextures.values) {
                if (entry.textureId != 0) {
                    ids[count++] = entry.textureId
                }
            }
            if (count > 0) {
                GLES30.glDeleteTextures(count, ids, 0)
            }
            glTextures.clear()
        }
    }
}
