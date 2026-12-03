package com.auralis.audio.visualization.shader

import android.opengl.GLES30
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

    fun packRgba8(snapshot: AudioAnalysisSnapshot, outBytes: ByteArray) {
        if (outBytes.size < BYTE_COUNT) return

        // Row 0: FFT spectrum magnitudes
        var offset = 0
        for (i in 0 until WIDTH) {
            val mag = snapshot.spectrum512[i]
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

    private inline fun quantizeSignedSample(sample: Float): Byte {
        val norm = if (sample.isFinite()) (sample.coerceIn(-1f, 1f) * 0.5f + 0.5f) else 0.5f
        return (norm * 255f).roundToInt().coerceIn(0, 255).toByte()
    }
}

/**
 * Manages the GLES 3.0 texture resources backing Shadertoy-compatible `iChannel0` audio data and
 * a safe 1x1 black fallback texture for unbound sampler channels. All methods MUST be invoked only
 * on the OpenGL ES render thread.
 */
class AudioTextureBridge {
    private val stagingBytes = ByteArray(AudioTexturePacker.BYTE_COUNT)
    private val directBuffer: ByteBuffer = ByteBuffer
        .allocateDirect(AudioTexturePacker.BYTE_COUNT)
        .order(ByteOrder.nativeOrder())

    private var audioTextureId: Int = 0
    private var fallbackTextureId: Int = 0
    private var initialized: Boolean = false

    fun ensureInitialized() {
        if (initialized && audioTextureId != 0 && fallbackTextureId != 0) return

        val ids = IntArray(2)
        GLES30.glGenTextures(2, ids, 0)
        audioTextureId = ids[0]
        fallbackTextureId = ids[1]

        // Zero-initialize 512x2 RGBA8 audio texture
        stagingBytes.fill(0)
        // Row 1 neutral center waveform (0.5 -> 128)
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

        // 1x1 black opaque fallback texture for unbound iChannel1..3
        val fallbackBuf = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).apply {
            put(0.toByte())
            put(0.toByte())
            put(0.toByte())
            put(0xFF.toByte())
            position(0)
        }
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
            fallbackBuf
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        initialized = audioTextureId != 0 && fallbackTextureId != 0
    }

    fun upload(snapshot: AudioAnalysisSnapshot) {
        ensureInitialized()
        if (!initialized || audioTextureId == 0) return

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
    }

    fun bindAudioTexture(textureUnitIndex: Int) {
        if (!initialized || audioTextureId == 0) return
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + textureUnitIndex)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTextureId)
    }

    fun bindFallbackTexture(textureUnitIndex: Int) {
        if (!initialized || fallbackTextureId == 0) return
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + textureUnitIndex)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fallbackTextureId)
    }

    fun unbindAll(channelCount: Int = 4) {
        for (unit in 0 until channelCount) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    fun release() {
        val ids = intArrayOf(audioTextureId, fallbackTextureId)
        for (id in ids) {
            if (id != 0) {
                GLES30.glDeleteTextures(1, intArrayOf(id), 0)
            }
        }
        onContextLost()
    }

    fun onContextLost() {
        audioTextureId = 0
        fallbackTextureId = 0
        initialized = false
    }
}
