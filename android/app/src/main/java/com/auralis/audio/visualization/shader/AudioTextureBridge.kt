package com.auralis.audio.visualization.shader

import android.opengl.GLES30
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Pure Kotlin packer converting [AudioAnalysisSnapshot] into an interleaved RGBA8 `512 x 2`
 * byte payload matching Shadertoy's audio `iChannel0` layout:
 * - Row 0 (v = 0.25): 512 normalized FFT spectrum bins (`R=G=B=fft`, `A=255`).
 * - Row 1 (v = 0.75): 512 normalized time-domain waveform samples (`R=mono`, `G=left`, `B=right`, `A=255`).
 */
object AudioTexturePacker {
    const val WIDTH = 512
    const val HEIGHT = 2
    const val CHANNELS = 4
    const val BYTE_COUNT = WIDTH * HEIGHT * CHANNELS

    fun packRgba8(
        snapshot: AudioAnalysisSnapshot,
        outBytes: ByteArray,
        useSmoothedSpectrum: Boolean = false
    ) {
        if (outBytes.size < BYTE_COUNT) return
        val spectrum = if (useSmoothedSpectrum) snapshot.smoothedSpectrum512 else snapshot.spectrum512

        // Row 0: FFT spectrum magnitudes
        var offset = 0
        for (i in 0 until WIDTH) {
            val mag = spectrum[i]
            val q = if (mag.isFinite()) (mag.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255) else 0
            val b = q.toByte()
            outBytes[offset++] = b
            outBytes[offset++] = b
            outBytes[offset++] = b
            outBytes[offset++] = 0xFF.toByte()
        }

        // Row 1: Time-domain waveform centered at 128 (0.5)
        for (i in 0 until WIDTH) {
            val mono = quantizeSignedSample(snapshot.waveformMono512[i])
            val left = quantizeSignedSample(snapshot.waveformLeft512[i])
            val right = quantizeSignedSample(snapshot.waveformRight512[i])
            outBytes[offset++] = mono
            outBytes[offset++] = left
            outBytes[offset++] = right
            outBytes[offset++] = 0xFF.toByte()
        }
    }

    /**
     * Generates a deterministic 2D RGBA8 procedural noise tile (`size x size`) for Shadertoy
     * `TEXTURE_2D` noise channels without external image files or runtime RNG allocations.
     */
    fun generateProceduralNoiseRgba8(size: Int = 128): ByteArray {
        val out = ByteArray(size * size * CHANNELS)
        var state = 0x9E3779B97F4A7C15UL
        var offset = 0
        for (i in 0 until size * size) {
            state = state xor (state shr 12)
            state = state xor (state shl 25)
            state = state xor (state shr 27)
            val v = state * 0x2545F4914F6CDD1DUL
            out[offset++] = ((v shr 8) and 0xFFUL).toByte()
            out[offset++] = ((v shr 16) and 0xFFUL).toByte()
            out[offset++] = ((v shr 24) and 0xFFUL).toByte()
            out[offset++] = ((v shr 32) and 0xFFUL).toByte()
        }
        return out
    }

    private inline fun quantizeSignedSample(sample: Float): Byte {
        val norm = if (sample.isFinite()) (sample.coerceIn(-1f, 1f) * 0.5f + 0.5f) else 0.5f
        return (norm * 255f).roundToInt().coerceIn(0, 255).toByte()
    }
}

/**
 * Manages GLES 3.0 texture resources backing Shadertoy-compatible audio `iChannel0..3`,
 * procedural 2D noise textures, and a 1x1 black fallback texture with zero per-frame allocations.
 * All GL methods MUST be invoked only on the OpenGL ES render thread.
 */
class AudioTextureBridge {
    companion object {
        const val NOISE_TEXTURE_SIZE = 128
    }

    private val stagingBytes = ByteArray(AudioTexturePacker.BYTE_COUNT)
    private val directBuffer: ByteBuffer = ByteBuffer
        .allocateDirect(AudioTexturePacker.BYTE_COUNT)
        .order(ByteOrder.nativeOrder())
    private val fallbackBuffer: ByteBuffer = ByteBuffer
        .allocateDirect(4)
        .order(ByteOrder.nativeOrder())
        .apply {
            put(0.toByte())
            put(0.toByte())
            put(0.toByte())
            put(0xFF.toByte())
            position(0)
        }
    private val noiseBuffer: ByteBuffer = ByteBuffer
        .allocateDirect(NOISE_TEXTURE_SIZE * NOISE_TEXTURE_SIZE * 4)
        .order(ByteOrder.nativeOrder())
        .apply {
            put(AudioTexturePacker.generateProceduralNoiseRgba8(NOISE_TEXTURE_SIZE))
            position(0)
        }
    private val texIdScratch = IntArray(3)

    private var audioTextureId: Int = 0
    private var fallbackTextureId: Int = 0
    private var noiseTextureId: Int = 0
    private var initialized: Boolean = false
    private var lastUploadedRevision: Long = -1L

    fun ensureInitialized() {
        if (initialized && audioTextureId != 0 && fallbackTextureId != 0 && noiseTextureId != 0) return

        GLES30.glGenTextures(3, texIdScratch, 0)
        audioTextureId = texIdScratch[0]
        fallbackTextureId = texIdScratch[1]
        noiseTextureId = texIdScratch[2]

        // Zero-initialize 512x2 RGBA8 audio texture with neutral 0.5 waveform row
        stagingBytes.fill(0)
        var row1Offset = AudioTexturePacker.WIDTH * AudioTexturePacker.CHANNELS
        for (i in 0 until AudioTexturePacker.WIDTH) {
            stagingBytes[row1Offset++] = 128.toByte()
            stagingBytes[row1Offset++] = 128.toByte()
            stagingBytes[row1Offset++] = 128.toByte()
            stagingBytes[row1Offset++] = 0xFF.toByte()
        }
        directBuffer.clear()
        directBuffer.put(stagingBytes, 0, AudioTexturePacker.BYTE_COUNT)
        directBuffer.position(0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTextureId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            AudioTexturePacker.WIDTH,
            AudioTexturePacker.HEIGHT,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            directBuffer
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        // 1x1 black opaque fallback texture for unbound channels
        fallbackBuffer.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fallbackTextureId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            1,
            1,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            fallbackBuffer
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        // 128x128 procedural RGBA8 noise texture for TEXTURE_2D channels
        noiseBuffer.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, noiseTextureId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            NOISE_TEXTURE_SIZE,
            NOISE_TEXTURE_SIZE,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            noiseBuffer
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        initialized = audioTextureId != 0 && fallbackTextureId != 0 && noiseTextureId != 0
        lastUploadedRevision = -1L
    }

    fun upload(snapshot: AudioAnalysisSnapshot) {
        ensureInitialized()
        if (!initialized || audioTextureId == 0) return
        if (snapshot.snapshotRevision != 0L && snapshot.snapshotRevision == lastUploadedRevision) {
            return
        }

        AudioTexturePacker.packRgba8(snapshot, stagingBytes)
        directBuffer.clear()
        directBuffer.put(stagingBytes, 0, AudioTexturePacker.BYTE_COUNT)
        directBuffer.position(0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTextureId)
        GLES30.glTexSubImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            0,
            0,
            AudioTexturePacker.WIDTH,
            AudioTexturePacker.HEIGHT,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            directBuffer
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        lastUploadedRevision = snapshot.snapshotRevision
    }

    fun bindAudioTexture(
        textureUnitIndex: Int,
        filter: ShaderTextureFilter = ShaderTextureFilter.LINEAR,
        wrap: ShaderTextureWrap = ShaderTextureWrap.CLAMP
    ) {
        if (!initialized || audioTextureId == 0) return
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + textureUnitIndex)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTextureId)
        applySamplerParameters(filter, wrap)
    }

    fun bindProceduralTexture(
        textureUnitIndex: Int,
        filter: ShaderTextureFilter = ShaderTextureFilter.LINEAR,
        wrap: ShaderTextureWrap = ShaderTextureWrap.REPEAT
    ) {
        if (!initialized || noiseTextureId == 0) {
            bindFallbackTexture(textureUnitIndex)
            return
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + textureUnitIndex)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, noiseTextureId)
        applySamplerParameters(filter, wrap)
    }

    fun bindFallbackTexture(textureUnitIndex: Int) {
        if (!initialized || fallbackTextureId == 0) return
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + textureUnitIndex)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fallbackTextureId)
    }

    fun bindExternalTexture(
        textureUnitIndex: Int,
        textureId: Int,
        filter: ShaderTextureFilter = ShaderTextureFilter.LINEAR,
        wrap: ShaderTextureWrap = ShaderTextureWrap.CLAMP
    ) {
        if (textureId == 0) {
            bindFallbackTexture(textureUnitIndex)
            return
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + textureUnitIndex)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        applySamplerParameters(filter, wrap)
    }

    fun unbindAll(channelCount: Int = 4) {
        for (unit in 0 until channelCount) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    fun release() {
        texIdScratch[0] = audioTextureId
        texIdScratch[1] = fallbackTextureId
        texIdScratch[2] = noiseTextureId
        var count = 0
        for (i in 0 until 3) {
            if (texIdScratch[i] != 0) {
                texIdScratch[count++] = texIdScratch[i]
            }
        }
        if (count > 0) {
            GLES30.glDeleteTextures(count, texIdScratch, 0)
        }
        onContextLost()
    }

    fun onContextLost() {
        audioTextureId = 0
        fallbackTextureId = 0
        noiseTextureId = 0
        initialized = false
        lastUploadedRevision = -1L
    }

    private fun applySamplerParameters(filter: ShaderTextureFilter, wrap: ShaderTextureWrap) {
        val glFilter = when (filter) {
            ShaderTextureFilter.LINEAR -> GLES30.GL_LINEAR
            ShaderTextureFilter.NEAREST -> GLES30.GL_NEAREST
        }
        val glWrap = when (wrap) {
            ShaderTextureWrap.CLAMP -> GLES30.GL_CLAMP_TO_EDGE
            ShaderTextureWrap.REPEAT -> GLES30.GL_REPEAT
        }
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, glFilter)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, glFilter)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, glWrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, glWrap)
    }
}
