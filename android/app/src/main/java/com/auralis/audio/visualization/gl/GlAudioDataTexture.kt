package com.auralis.audio.visualization.gl

import android.opengl.GLES30
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/**
 * Manages a 256x4 RGBA8 dynamic audio texture updated once per frame and a 128x128
 * static procedural RGBA8 noise texture for GPU shader-field visualizations.
 *
 * Audio Texture Layout (`uAudioTex`, 256 x 4 RGBA8):
 * - Row 0 (v = 0.125): Logarithmic Spectrum (128 bands interpolated to 256 texels)
 *   - R: smoothed band, G: peak hold, B: linear FFT magnitude, A: combined energy
 * - Row 1 (v = 0.375): Stereo Waveforms (256 samples mapped from -1..1 -> 0..1)
 *   - R: Left, G: Right, B: Mono, A: Side (L-R)/2
 * - Row 2 (v = 0.625): Global audio summary repeated across X for single-tap shader reads
 *   - R: subBass, G: bass, B: mid, A: treble
 * - Row 3 (v = 0.875): Beat / Spatial summary repeated across X
 *   - R: beatPulse, G: onsetPulse, B: stereoWidth, A: spectralCentroid
 */
class GlAudioDataTexture {
    companion object {
        const val WIDTH = 256
        const val HEIGHT = 4
        const val NOISE_SIZE = 128
    }

    private val audioBuffer: ByteBuffer = ByteBuffer
        .allocateDirect(WIDTH * HEIGHT * 4)
        .order(ByteOrder.nativeOrder())

    private val noiseBuffer: ByteBuffer = ByteBuffer
        .allocateDirect(NOISE_SIZE * NOISE_SIZE * 4)
        .order(ByteOrder.nativeOrder())

    var audioTextureId: Int = 0
        private set
    var noiseTextureId: Int = 0
        private set

    init {
        generateProceduralNoise()
    }

    fun initialize() {
        release()
        val ids = IntArray(2)
        GLES30.glGenTextures(2, ids, 0)
        audioTextureId = ids[0]
        noiseTextureId = ids[1]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTextureId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            WIDTH,
            HEIGHT,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        noiseBuffer.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, noiseTextureId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            NOISE_SIZE,
            NOISE_SIZE,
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
    }

    fun uploadSnapshot(snapshot: AuralisAudioAnalysisSnapshot) {
        if (audioTextureId == 0) return
        audioBuffer.clear()

        // Row 0: Spectrum (log band + peak hold + linear FFT)
        for (x in 0 until WIDTH) {
            val bandIdx = (x shr 1).coerceIn(0, AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT - 1)
            val nextIdx = (bandIdx + 1).coerceAtMost(AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT - 1)
            val frac = if ((x and 1) == 0) 0f else 0.5f

            val logVal = snapshot.logBands[bandIdx] * (1f - frac) + snapshot.logBands[nextIdx] * frac
            val peakVal = snapshot.logBandPeaks[bandIdx] * (1f - frac) + snapshot.logBandPeaks[nextIdx] * frac
            val linVal = snapshot.linearSpectrum[x.coerceIn(0, AuralisAudioAnalysisSnapshot.LINEAR_SPECTRUM_BINS - 1)]
            val energy = 0.65f * logVal + 0.35f * linVal

            audioBuffer.put(unitToByte(logVal))
            audioBuffer.put(unitToByte(peakVal))
            audioBuffer.put(unitToByte(linVal))
            audioBuffer.put(unitToByte(energy))
        }

        // Row 1: Waveforms (-1..1 -> 0..1)
        for (x in 0 until WIDTH) {
            val l = (snapshot.waveformLeft[x] * 0.5f + 0.5f)
            val r = (snapshot.waveformRight[x] * 0.5f + 0.5f)
            val m = (snapshot.waveformMono[x] * 0.5f + 0.5f)
            val s = (snapshot.waveformSide[x] * 0.5f + 0.5f)
            audioBuffer.put(unitToByte(l))
            audioBuffer.put(unitToByte(r))
            audioBuffer.put(unitToByte(m))
            audioBuffer.put(unitToByte(s))
        }

        // Row 2: Band energies
        val subB = unitToByte(snapshot.subBass)
        val bassB = unitToByte(snapshot.bass)
        val midB = unitToByte(snapshot.mid)
        val trebB = unitToByte(snapshot.treble)
        for (x in 0 until WIDTH) {
            audioBuffer.put(subB)
            audioBuffer.put(bassB)
            audioBuffer.put(midB)
            audioBuffer.put(trebB)
        }

        // Row 3: Beat & Spatial
        val beatB = unitToByte(snapshot.beatPulse)
        val onsetB = unitToByte(snapshot.onsetPulse)
        val widthB = unitToByte(snapshot.stereoWidth)
        val centB = unitToByte(snapshot.spectralCentroid)
        for (x in 0 until WIDTH) {
            audioBuffer.put(beatB)
            audioBuffer.put(onsetB)
            audioBuffer.put(widthB)
            audioBuffer.put(centB)
        }

        audioBuffer.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTextureId)
        GLES30.glTexSubImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            0,
            0,
            WIDTH,
            HEIGHT,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            audioBuffer
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    fun release() {
        val ids = IntArray(2)
        var count = 0
        if (audioTextureId != 0) ids[count++] = audioTextureId
        if (noiseTextureId != 0) ids[count++] = noiseTextureId
        if (count > 0) GLES30.glDeleteTextures(count, ids, 0)
        audioTextureId = 0
        noiseTextureId = 0
    }

    fun onContextLost() {
        audioTextureId = 0
        noiseTextureId = 0
    }

    private fun unitToByte(v: Float): Byte {
        val clamped = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return clamped.toByte()
    }

    private fun generateProceduralNoise() {
        noiseBuffer.clear()
        var seed = 0x13579BDFu
        fun nextFloat(): Float {
            seed = seed * 1664525u + 1013904223u
            return ((seed shr 8) and 0xFFFFu).toFloat() / 65535f
        }
        val grid = FloatArray(NOISE_SIZE * NOISE_SIZE) { nextFloat() }
        for (y in 0 until NOISE_SIZE) {
            for (x in 0 until NOISE_SIZE) {
                val r = (grid[y * NOISE_SIZE + x] * 255f).toInt().coerceIn(0, 255).toByte()
                val sx = (x + 17) % NOISE_SIZE
                val sy = (y + 31) % NOISE_SIZE
                val g = (grid[sy * NOISE_SIZE + sx] * 255f).toInt().coerceIn(0, 255).toByte()
                val smooth = ((sin(x * 0.19634954) * cos(y * 0.19634954) * 0.5 + 0.5) * 255.0).toInt().coerceIn(0, 255).toByte()
                val hash = (nextFloat() * 255f).toInt().coerceIn(0, 255).toByte()
                noiseBuffer.put(r)
                noiseBuffer.put(g)
                noiseBuffer.put(smooth)
                noiseBuffer.put(hash)
            }
        }
        noiseBuffer.position(0)
    }
}
