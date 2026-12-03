package com.auralis.audio.visualization.shader

import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Reusable pre-allocated container holding post-DSP audio features extracted from
 * [AudioSpectrumAnalyzer] on the GL render thread without per-frame heap allocations.
 */
class AudioAnalysisSnapshot {
    val spectrum512 = FloatArray(TEXTURE_BINS)
    val waveformMono512 = FloatArray(TEXTURE_BINS)
    val waveformLeft512 = FloatArray(TEXTURE_BINS)
    val waveformRight512 = FloatArray(TEXTURE_BINS)

    var bass: Float = 0f
    var mid: Float = 0f
    var treble: Float = 0f
    var bassAtt: Float = 0f
    var midAtt: Float = 0f
    var trebleAtt: Float = 0f
    var rms: Float = 0f
    var peakLeft: Float = 0f
    var peakRight: Float = 0f
    var rmsLeft: Float = 0f
    var rmsRight: Float = 0f
    var stereoCorrelation: Float = 0f
    var sampleRateHz: Int = 48000
    var isActiveSignal: Boolean = false

    fun clear() {
        spectrum512.fill(0f)
        waveformMono512.fill(0f)
        waveformLeft512.fill(0f)
        waveformRight512.fill(0f)
        bass = 0f
        mid = 0f
        treble = 0f
        bassAtt = 0f
        midAtt = 0f
        trebleAtt = 0f
        rms = 0f
        peakLeft = 0f
        peakRight = 0f
        rmsLeft = 0f
        rmsRight = 0f
        stereoCorrelation = 0f
        isActiveSignal = false
    }

    companion object {
        const val TEXTURE_BINS = 512
    }
}

/**
 * Adapter connecting the Shader Engine to the existing [AudioSpectrumAnalyzer].
 * Reuses the existing lock-free stereo ring buffer, 512-point FFT spectrum, bass/mid/treble bands,
 * and stereo waveforms without creating a duplicate FFT engine or altering the Media3 DSP pipeline.
 */
class AudioAnalysisSource(
    private val spectrumAnalyzer: AudioSpectrumAnalyzer
) {
    private val waveformL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
    private val waveformR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
    private val rawSpectrum256 = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE / 2)

    fun sampleFrame(
        audioSensitivity: Float,
        beatSensitivity: Float,
        outSnapshot: AudioAnalysisSnapshot
    ) {
        val frame = spectrumAnalyzer.analyzeFrame(
            audioSensitivity = audioSensitivity,
            beatSensitivity = beatSensitivity,
            outWaveformL = waveformL,
            outWaveformR = waveformR,
            outSpectrum = rawSpectrum256
        )

        outSnapshot.bass = sanitizeNonNegative(frame.bass)
        outSnapshot.mid = sanitizeNonNegative(frame.mid)
        outSnapshot.treble = sanitizeNonNegative(frame.treb)
        outSnapshot.bassAtt = sanitizeNonNegative(frame.bassAtt)
        outSnapshot.midAtt = sanitizeNonNegative(frame.midAtt)
        outSnapshot.trebleAtt = sanitizeNonNegative(frame.trebAtt)
        outSnapshot.rms = sanitizeNonNegative(frame.rms)
        outSnapshot.sampleRateHz = frame.sampleRateHz.coerceIn(8000, 192000)

        var peakL = 0f
        var peakR = 0f
        var sumSqL = 0f
        var sumSqR = 0f
        var sumLR = 0f

        val count = min(AudioAnalysisSnapshot.TEXTURE_BINS, waveformL.size)
        for (i in 0 until count) {
            val l = sanitizeUnit(waveformL[i])
            val r = sanitizeUnit(waveformR[i])
            val mono = 0.5f * (l + r)
            outSnapshot.waveformLeft512[i] = l
            outSnapshot.waveformRight512[i] = r
            outSnapshot.waveformMono512[i] = mono

            peakL = max(peakL, abs(l))
            peakR = max(peakR, abs(r))
            sumSqL += l * l
            sumSqR += r * r
            sumLR += l * r
        }

        val invCount = 1f / max(1, count).toFloat()
        outSnapshot.peakLeft = peakL
        outSnapshot.peakRight = peakR
        outSnapshot.rmsLeft = sqrt(sumSqL * invCount)
        outSnapshot.rmsRight = sqrt(sumSqR * invCount)

        val denom = sqrt(sumSqL * sumSqR)
        outSnapshot.stereoCorrelation = if (denom > 1e-6f) {
            (sumLR / denom).coerceIn(-1f, 1f)
        } else {
            0f
        }

        outSnapshot.isActiveSignal = frame.isActiveSignal && (peakL > 0.0004f || peakR > 0.0004f)

        // Interpolate the existing 256 FFT magnitude bins cleanly across the 512 Shadertoy bins
        val srcMax = rawSpectrum256.size - 1
        for (i in 0 until AudioAnalysisSnapshot.TEXTURE_BINS) {
            val pos = (i.toFloat() / (AudioAnalysisSnapshot.TEXTURE_BINS - 1).toFloat()) * srcMax.toFloat()
            val idx0 = pos.toInt().coerceIn(0, srcMax)
            val idx1 = (idx0 + 1).coerceIn(0, srcMax)
            val frac = pos - idx0.toFloat()
            val s0 = sanitizeNonNegative(rawSpectrum256[idx0])
            val s1 = sanitizeNonNegative(rawSpectrum256[idx1])
            // Map AudioSpectrumAnalyzer's 0..1.5 compressed spectrum into 0..1 Shadertoy texture range
            val interp = s0 + (s1 - s0) * frac
            outSnapshot.spectrum512[i] = (interp / 1.5f).coerceIn(0f, 1f)
        }
    }

    private inline fun sanitizeUnit(value: Float): Float =
        if (value.isFinite()) value.coerceIn(-1f, 1f) else 0f

    private inline fun sanitizeNonNegative(value: Float): Float =
        if (value.isFinite()) value.coerceAtLeast(0f) else 0f
}
