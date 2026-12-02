package com.auralis.audio.visualization

import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class AudioAnalysisFrame(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treb: Float = 0f,
    val bassAtt: Float = 0f,
    val midAtt: Float = 0f,
    val trebAtt: Float = 0f,
    val rms: Float = 0f,
    val sampleRateHz: Int = 48000,
    val isActiveSignal: Boolean = false
)

/**
 * Lock-free audio analysis bridge between the Media3 PCM tap thread and the OpenGL ES render thread.
 * Performs zero heap allocations on the audio thread and computes a 512-point Hann-windowed
 * Radix-2 FFT + stereo oscilloscope snapshot on demand for MilkDrop equations and waveforms.
 */
class AudioSpectrumAnalyzer {

    companion object {
        const val FFT_SIZE = 512
        const val RING_SIZE = 2048
        private const val RING_MASK = RING_SIZE - 1
    }

    private val leftRing = FloatArray(RING_SIZE)
    private val rightRing = FloatArray(RING_SIZE)
    private val writeIndex = AtomicInteger(0)

    @Volatile
    private var sampleRateHz: Int = 48000

    @Volatile
    private var lastSubmittedTimeMs: Long = 0L

    // Pre-allocated render-thread FFT workspace
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val spectrumMagnitudes = FloatArray(FFT_SIZE / 2)

    private var smoothedBass = 0f
    private var smoothedMid = 0f
    private var smoothedTreb = 0f
    private var bassAtt = 0f
    private var midAtt = 0f
    private var trebAtt = 0f

    fun submitShortPcm(interleaved: ShortArray, length: Int, sampleRateHz: Int, channelCount: Int) {
        if (length <= 0 || channelCount <= 0) return
        this.sampleRateHz = sampleRateHz.coerceIn(8000, 192000)
        var idx = writeIndex.get()
        val ch = channelCount.coerceAtLeast(1)
        var i = 0
        while (i + ch - 1 < length) {
            val l = interleaved[i] / 32768f
            val r = if (ch >= 2) interleaved[i + 1] / 32768f else l
            val slot = idx and RING_MASK
            leftRing[slot] = l
            rightRing[slot] = r
            idx++
            i += ch
        }
        writeIndex.lazySet(idx)
        lastSubmittedTimeMs = System.currentTimeMillis()
    }

    fun submitFloatPcm(interleaved: FloatArray, length: Int, sampleRateHz: Int, channelCount: Int) {
        if (length <= 0 || channelCount <= 0) return
        this.sampleRateHz = sampleRateHz.coerceIn(8000, 192000)
        var idx = writeIndex.get()
        val ch = channelCount.coerceAtLeast(1)
        var i = 0
        while (i + ch - 1 < length) {
            val l = interleaved[i].coerceIn(-1f, 1f)
            val r = if (ch >= 2) interleaved[i + 1].coerceIn(-1f, 1f) else l
            val slot = idx and RING_MASK
            leftRing[slot] = l
            rightRing[slot] = r
            idx++
            i += ch
        }
        writeIndex.lazySet(idx)
        lastSubmittedTimeMs = System.currentTimeMillis()
    }

    fun reset() {
        leftRing.fill(0f)
        rightRing.fill(0f)
        writeIndex.set(0)
        smoothedBass = 0f
        smoothedMid = 0f
        smoothedTreb = 0f
        bassAtt = 0f
        midAtt = 0f
        trebAtt = 0f
        lastSubmittedTimeMs = 0L
    }

    /**
     * Reads the latest 512 stereo samples, computes the FFT, and returns normalized MilkDrop
     * frequency bands (`bass`, `mid`, `treb`, `*_att`) + RMS level, optionally filling
     * [outSpectrum] with normalized FFT bin amplitudes for spectrum custom waves.
     */
    fun analyzeFrame(
        audioSensitivity: Float,
        beatSensitivity: Float,
        outWaveformL: FloatArray,
        outWaveformR: FloatArray,
        staleTimeoutMs: Long = 220L,
        outSpectrum: FloatArray? = null
    ): AudioAnalysisFrame {
        val now = System.currentTimeMillis()
        val isRecent = lastSubmittedTimeMs > 0L && (now - lastSubmittedTimeMs) <= staleTimeoutMs
        val sr = sampleRateHz

        if (!isRecent) {
            // Smoothly decay levels to zero when paused or silent
            smoothedBass *= 0.84f
            smoothedMid *= 0.84f
            smoothedTreb *= 0.84f
            bassAtt *= 0.90f
            midAtt *= 0.90f
            trebAtt *= 0.90f
            outWaveformL.fill(0f)
            outWaveformR.fill(0f)
            outSpectrum?.fill(0f)
            return AudioAnalysisFrame(
                bass = smoothedBass,
                mid = smoothedMid,
                treb = smoothedTreb,
                bassAtt = bassAtt,
                midAtt = midAtt,
                trebAtt = trebAtt,
                rms = 0f,
                sampleRateHz = sr,
                isActiveSignal = false
            )
        }

        val endIdx = writeIndex.get()
        val startIdx = endIdx - FFT_SIZE
        var sumSq = 0f
        val waveLen = min(outWaveformL.size, FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            val slot = (startIdx + i) and RING_MASK
            val l = leftRing[slot]
            val r = rightRing[slot]
            if (i < waveLen) {
                outWaveformL[i] = l
                outWaveformR[i] = r
            }
            val mono = 0.5f * (l + r)
            sumSq += mono * mono
            fftReal[i] = mono * hannWindow[i]
            fftImag[i] = 0f
        }
        val rms = sqrt(sumSq / FFT_SIZE).coerceIn(0f, 1f)

        computeRadix2Fft(fftReal, fftImag)

        val binHz = sr.toFloat() / FFT_SIZE.toFloat()
        var bassAccum = 0f
        var bassBins = 0
        var midAccum = 0f
        var midBins = 0
        var trebAccum = 0f
        var trebBins = 0

        val gain = audioSensitivity.coerceIn(0.2f, 2.5f)
        val beatGain = beatSensitivity.coerceIn(0.2f, 2.5f)
        val half = FFT_SIZE / 2
        val scale = 2.0f / FFT_SIZE.toFloat()
        if (outSpectrum != null && outSpectrum.isNotEmpty()) {
            outSpectrum[0] = 0f
        }
        for (k in 1 until half) {
            val mag = hypot(fftReal[k], fftImag[k]) * scale
            spectrumMagnitudes[k] = mag
            if (outSpectrum != null && k < outSpectrum.size) {
                outSpectrum[k] = (ln(1f + mag * 14.0f * gain) / 2.2f).coerceIn(0f, 1.5f)
            }
            val freq = k * binHz
            when {
                freq < 250f -> {
                    bassAccum += mag
                    bassBins++
                }
                freq < 2500f -> {
                    midAccum += mag
                    midBins++
                }
                freq <= 16000f -> {
                    trebAccum += mag
                    trebBins++
                }
            }
        }

        val rawBass = compressEnergy((bassAccum / max(1, bassBins)) * 7.5f * gain * beatGain)
        val rawMid = compressEnergy((midAccum / max(1, midBins)) * 11.0f * gain)
        val rawTreb = compressEnergy((trebAccum / max(1, trebBins)) * 18.0f * gain)

        smoothedBass = if (rawBass > smoothedBass) {
            smoothedBass * 0.35f + rawBass * 0.65f
        } else {
            smoothedBass * 0.78f + rawBass * 0.22f
        }
        smoothedMid = if (rawMid > smoothedMid) {
            smoothedMid * 0.40f + rawMid * 0.60f
        } else {
            smoothedMid * 0.80f + rawMid * 0.20f
        }
        smoothedTreb = if (rawTreb > smoothedTreb) {
            smoothedTreb * 0.35f + rawTreb * 0.65f
        } else {
            smoothedTreb * 0.78f + rawTreb * 0.22f
        }

        bassAtt = bassAtt * 0.94f + smoothedBass * 0.06f
        midAtt = midAtt * 0.94f + smoothedMid * 0.06f
        trebAtt = trebAtt * 0.94f + smoothedTreb * 0.06f

        return AudioAnalysisFrame(
            bass = smoothedBass,
            mid = smoothedMid,
            treb = smoothedTreb,
            bassAtt = bassAtt,
            midAtt = midAtt,
            trebAtt = trebAtt,
            rms = (rms * gain).coerceIn(0f, 1.5f),
            sampleRateHz = sr,
            isActiveSignal = rms > 0.0004f
        )
    }

    private fun compressEnergy(x: Float): Float {
        if (x <= 0f) return 0f
        return (ln(1f + x * 2.2f) / 1.45f).coerceIn(0f, 2.5f)
    }

    private fun computeRadix2Fft(real: FloatArray, imag: FloatArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angleStep = (-2.0 * PI / len).toFloat()
            val wLenReal = cos(angleStep.toDouble()).toFloat()
            val wLenImag = sin(angleStep.toDouble()).toFloat()
            var start = 0
            while (start < n) {
                var wReal = 1f
                var wImag = 0f
                for (k in 0 until halfLen) {
                    val uIdx = start + k
                    val vIdx = uIdx + halfLen
                    val vRe = real[vIdx] * wReal - imag[vIdx] * wImag
                    val vIm = real[vIdx] * wImag + imag[vIdx] * wReal
                    real[vIdx] = real[uIdx] - vRe
                    imag[vIdx] = imag[uIdx] - vIm
                    real[uIdx] += vRe
                    imag[uIdx] += vIm
                    val nextWRe = wReal * wLenReal - wImag * wLenImag
                    wImag = wReal * wLenImag + wImag * wLenReal
                    wReal = nextWRe
                }
                start += len
            }
            len = len shl 1
        }
    }
}
