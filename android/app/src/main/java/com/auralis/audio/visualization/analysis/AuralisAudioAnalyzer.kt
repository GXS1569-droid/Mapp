package com.auralis.audio.visualization.analysis

import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import com.auralis.audio.visualization.StereoSnapshotMeta
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Rich, zero-allocation per-frame audio analysis snapshot shared across all Auralis
 * OpenGL ES visualizations.
 */
class AuralisAudioAnalysisSnapshot {
    companion object {
        const val LOG_BAND_COUNT = 128
        const val LINEAR_SPECTRUM_BINS = 256
        const val WAVEFORM_SAMPLES = 256
    }

    // 128 perceptually spaced logarithmic frequency bands (normalized 0..1.5)
    val logBands = FloatArray(LOG_BAND_COUNT)
    val logBandPeaks = FloatArray(LOG_BAND_COUNT)

    // 256 linear FFT spectrum magnitudes (normalized 0..1.5)
    val linearSpectrum = FloatArray(LINEAR_SPECTRUM_BINS)

    // Downsampled recent time-domain windows (-1..1)
    val waveformLeft = FloatArray(WAVEFORM_SAMPLES)
    val waveformRight = FloatArray(WAVEFORM_SAMPLES)
    val waveformMono = FloatArray(WAVEFORM_SAMPLES)
    val waveformMid = FloatArray(WAVEFORM_SAMPLES)
    val waveformSide = FloatArray(WAVEFORM_SAMPLES)

    // Multi-band frequency energies & slow envelopes
    var subBass: Float = 0f
    var bass: Float = 0f
    var lowMid: Float = 0f
    var mid: Float = 0f
    var highMid: Float = 0f
    var treble: Float = 0f
    var presence: Float = 0f

    var bassAtt: Float = 0f
    var midAtt: Float = 0f
    var trebleAtt: Float = 0f

    // Dynamics & transients
    var rmsLeft: Float = 0f
    var rmsRight: Float = 0f
    var rmsMono: Float = 0f
    var peakLeft: Float = 0f
    var peakRight: Float = 0f
    var peakMono: Float = 0f

    var beatPulse: Float = 0f
    var onsetPulse: Float = 0f
    var isBeat: Boolean = false
    var isTransient: Boolean = false
    var estimatedBpm: Float = 0f

    // Spectral descriptors
    var spectralCentroid: Float = 0f // 0..1 normalized across spectrum
    var spectralFlux: Float = 0f     // 0..1 normalized frame-to-frame onset energy

    // Stereo / spatial metrics
    var midEnergy: Float = 0f
    var sideEnergy: Float = 0f
    var stereoWidth: Float = 0f       // 0 (mono) .. 1 (wide)
    var stereoBalance: Float = 0f     // -1 (left) .. +1 (right)
    var stereoCorrelation: Float = 1f // -1 (anti-phase) .. +1 (mono)
    var phaseDelta: Float = 0f        // 0..1 normalized decorrelation

    // Stream metadata
    var sampleRateHz: Int = 48000
    var activeFftSize: Int = 1024
    var isAudioActive: Boolean = false
    var streamEpoch: Int = 0
}

/**
 * Pure-Kotlin real-time audio feature extractor consuming post-DSP stereo PCM from
 * [AudioSpectrumAnalyzer]. Allocates all FFT workspaces, Hann windows, log-band bin tables,
 * and smoothing buffers at construction time so [analyze] executes with zero per-frame allocations.
 */
class AuralisAudioAnalyzer(
    private val spectrumAnalyzer: AudioSpectrumAnalyzer
) {
    companion object {
        private const val MAX_FFT_SIZE = 2048
        private const val MIN_FREQ_HZ = 24.0
        private const val MAX_FREQ_HZ = 18000.0
        private const val SILENCE_RMS_THRESHOLD = 0.0005f
    }

    private val leftWindow = FloatArray(MAX_FFT_SIZE)
    private val rightWindow = FloatArray(MAX_FFT_SIZE)
    private val snapshotMeta = StereoSnapshotMeta()

    private val fftReal = FloatArray(MAX_FFT_SIZE)
    private val fftImag = FloatArray(MAX_FFT_SIZE)
    private val magLinear = FloatArray(MAX_FFT_SIZE / 2)
    private val prevLogBands = FloatArray(AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT)
    private val smoothedLogBands = FloatArray(AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT)
    private val peakHoldBands = FloatArray(AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT)

    private val hann512 = buildHannWindow(512)
    private val hann1024 = buildHannWindow(1024)
    private val hann2048 = buildHannWindow(2048)

    // Precomputed log band frequency edges in Hz
    private val bandFreqEdges = FloatArray(AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT + 1) { b ->
        val t = b.toDouble() / AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT.toDouble()
        (MIN_FREQ_HZ * (MAX_FREQ_HZ / MIN_FREQ_HZ).pow(t)).toFloat()
    }

    // Adaptive beat & onset state
    private var prevFlux = 0f
    private var avgBassFlux = 0.05f
    private var avgSpectralFlux = 0.05f
    private var beatPulseEnv = 0f
    private var onsetPulseEnv = 0f
    private var lastBeatTimeMs = 0L
    private var beatIntervalMsAvg = 0f
    private var lastStreamEpoch = -1

    // Smoothed band levels
    private var sSubBass = 0f
    private var sBass = 0f
    private var sLowMid = 0f
    private var sMid = 0f
    private var sHighMid = 0f
    private var sTreble = 0f
    private var sPresence = 0f
    private var attBass = 0f
    private var attMid = 0f
    private var attTreble = 0f
    private var sCentroid = 0.25f

    fun resetState() {
        smoothedLogBands.fill(0f)
        prevLogBands.fill(0f)
        peakHoldBands.fill(0f)
        magLinear.fill(0f)
        sSubBass = 0f
        sBass = 0f
        sLowMid = 0f
        sMid = 0f
        sHighMid = 0f
        sTreble = 0f
        sPresence = 0f
        attBass = 0f
        attMid = 0f
        attTreble = 0f
        sCentroid = 0.25f
        beatPulseEnv = 0f
        onsetPulseEnv = 0f
        avgBassFlux = 0.05f
        avgSpectralFlux = 0.05f
        prevFlux = 0f
        lastBeatTimeMs = 0L
        beatIntervalMsAvg = 0f
    }

    fun analyze(
        out: AuralisAudioAnalysisSnapshot,
        requestedFftSize: Int = 1024,
        audioSensitivity: Float = 1.0f,
        beatSensitivity: Float = 1.0f,
        smoothing: Float = 0.45f,
        dtSec: Float = 1f / 60f,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val fftSize = when {
            requestedFftSize <= 512 -> 512
            requestedFftSize <= 1024 -> 1024
            else -> 2048
        }
        val gain = audioSensitivity.coerceIn(0.2f, 2.5f)
        val beatGain = beatSensitivity.coerceIn(0.2f, 2.5f)
        val smoothAlpha = smoothing.coerceIn(0.0f, 0.94f)
        val dt = dtSec.coerceIn(0.002f, 0.1f)

        val readCount = spectrumAnalyzer.readLatestStereoWindow(
            requestedFrames = fftSize,
            outLeft = leftWindow,
            outRight = rightWindow,
            outMeta = snapshotMeta,
            staleTimeoutMs = 260L
        )

        if (snapshotMeta.streamEpoch != lastStreamEpoch) {
            lastStreamEpoch = snapshotMeta.streamEpoch
            resetState()
        }
        out.streamEpoch = snapshotMeta.streamEpoch
        out.sampleRateHz = snapshotMeta.sampleRateHz
        out.activeFftSize = fftSize

        if (!snapshotMeta.isActiveSignal || readCount < 64) {
            decayToSilence(out, dt)
            return
        }

        // Pad head with zeros if stream just started with fewer than fftSize samples
        val validOffset = fftSize - min(readCount, fftSize)
        if (validOffset > 0) {
            for (i in 0 until validOffset) {
                leftWindow[fftSize - 1 - i] = if (i < readCount) leftWindow[readCount - 1 - i] else 0f
                rightWindow[fftSize - 1 - i] = if (i < readCount) rightWindow[readCount - 1 - i] else 0f
            }
            for (i in 0 until validOffset) {
                leftWindow[i] = 0f
                rightWindow[i] = 0f
            }
        }

        val hann = when (fftSize) {
            512 -> hann512
            1024 -> hann1024
            else -> hann2048
        }

        var sumSqL = 0.0
        var sumSqR = 0.0
        var sumSqM = 0.0
        var sumSqMid = 0.0
        var sumSqSide = 0.0
        var dotLR = 0.0
        var peakL = 0f
        var peakR = 0f

        for (i in 0 until fftSize) {
            val l = leftWindow[i]
            val r = rightWindow[i]
            val mono = 0.5f * (l + r)
            val midS = mono
            val sideS = 0.5f * (l - r)

            sumSqL += l * l
            sumSqR += r * r
            sumSqM += mono * mono
            sumSqMid += midS * midS
            sumSqSide += sideS * sideS
            dotLR += l * r

            val al = abs(l)
            val ar = abs(r)
            if (al > peakL) peakL = al
            if (ar > peakR) peakR = ar

            fftReal[i] = mono * hann[i]
            fftImag[i] = 0f
        }

        val invN = 1.0 / fftSize.toDouble()
        val rmsL = sqrt(sumSqL * invN).toFloat()
        val rmsR = sqrt(sumSqR * invN).toFloat()
        val rmsM = sqrt(sumSqM * invN).toFloat()
        val midE = sqrt(sumSqMid * invN).toFloat()
        val sideE = sqrt(sumSqSide * invN).toFloat()

        val active = rmsM > SILENCE_RMS_THRESHOLD || max(peakL, peakR) > SILENCE_RMS_THRESHOLD
        out.isAudioActive = active

        // Stereo metrics
        val denomLR = sqrt(sumSqL * sumSqR)
        val corr = if (denomLR > 1e-8) (dotLR / denomLR).toFloat().coerceIn(-1f, 1f) else 1f
        val lrTotal = rmsL + rmsR
        val balance = if (lrTotal > 1e-5f) ((rmsR - rmsL) / lrTotal).coerceIn(-1f, 1f) else 0f
        val msDenom = midE + sideE
        val width = if (msDenom > 1e-5f) (sideE / msDenom * 1.45f).coerceIn(0f, 1f) else 0f

        out.rmsLeft = (rmsL * gain).coerceIn(0f, 1.5f)
        out.rmsRight = (rmsR * gain).coerceIn(0f, 1.5f)
        out.rmsMono = (rmsM * gain).coerceIn(0f, 1.5f)
        out.peakLeft = (peakL * gain).coerceIn(0f, 1.5f)
        out.peakRight = (peakR * gain).coerceIn(0f, 1.5f)
        out.peakMono = (max(peakL, peakR) * gain).coerceIn(0f, 1.5f)
        out.midEnergy = (midE * gain).coerceIn(0f, 1.5f)
        out.sideEnergy = (sideE * gain).coerceIn(0f, 1.5f)
        out.stereoWidth = if (active) width else out.stereoWidth * 0.88f
        out.stereoBalance = if (active) balance else 0f
        out.stereoCorrelation = if (active) corr else 1f
        out.phaseDelta = ((1f - out.stereoCorrelation) * 0.5f).coerceIn(0f, 1f)

        // Downsample most recent 256 stereo/mid/side samples into waveform slots
        val waveStride = max(1, fftSize / AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES)
        val waveStart = fftSize - (AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES * waveStride)
        for (i in 0 until AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES) {
            val idx = (waveStart + i * waveStride).coerceIn(0, fftSize - 1)
            val l = (leftWindow[idx] * gain).coerceIn(-1.25f, 1.25f)
            val r = (rightWindow[idx] * gain).coerceIn(-1.25f, 1.25f)
            out.waveformLeft[i] = l
            out.waveformRight[i] = r
            out.waveformMono[i] = 0.5f * (l + r)
            out.waveformMid[i] = 0.5f * (l + r)
            out.waveformSide[i] = 0.5f * (l - r)
        }

        // Compute Radix-2 FFT in-place for exact active fftSize
        computeRadix2Fft(fftReal, fftImag, fftSize)

        val sr = snapshotMeta.sampleRateHz.toFloat()
        val half = fftSize / 2
        val binHz = sr / fftSize.toFloat()
        val fftScale = 2.0f / fftSize.toFloat()

        // Magnitude spectrum + spectral centroid
        var weightedFreqSum = 0f
        var totalMagSum = 0f
        magLinear[0] = 0f
        for (k in 1 until half) {
            val mag = hypot(fftReal[k], fftImag[k]) * fftScale
            magLinear[k] = mag
            val f = k * binHz
            if (f <= 16000f) {
                weightedFreqSum += mag * f
                totalMagSum += mag
            }
        }

        // Fill 256 linear bins
        val linBins = AuralisAudioAnalysisSnapshot.LINEAR_SPECTRUM_BINS
        for (b in 0 until linBins) {
            val srcK = ((b.toFloat() / linBins.toFloat()) * (half - 1)).toInt().coerceIn(1, half - 1)
            val norm = (ln(1f + magLinear[srcK] * 16f * gain) / 2.2f).coerceIn(0f, 1.4f)
            out.linearSpectrum[b] = out.linearSpectrum[b] * smoothAlpha * 0.6f + norm * (1f - smoothAlpha * 0.6f)
        }

        // 7 frequency band accumulators
        var subBassSum = 0f; var subBassN = 0
        var bassSum = 0f; var bassN = 0
        var lowMidSum = 0f; var lowMidN = 0
        var midSum = 0f; var midN = 0
        var highMidSum = 0f; var highMidN = 0
        var trebleSum = 0f; var trebleN = 0
        var presenceSum = 0f; var presenceN = 0

        for (k in 1 until half) {
            val freq = k * binHz
            val m = magLinear[k]
            when {
                freq < 60f -> { subBassSum += m; subBassN++ }
                freq < 250f -> { bassSum += m; bassN++ }
                freq < 500f -> { lowMidSum += m; lowMidN++ }
                freq < 2000f -> { midSum += m; midN++ }
                freq < 4000f -> { highMidSum += m; highMidN++ }
                freq < 10000f -> { trebleSum += m; trebleN++ }
                freq <= 18000f -> { presenceSum += m; presenceN++ }
            }
        }

        val rawSub = compress((subBassSum / max(1, subBassN)) * 6.0f * gain)
        val rawBass = compress((bassSum / max(1, bassN)) * 8.0f * gain)
        val rawLowMid = compress((lowMidSum / max(1, lowMidN)) * 10.5f * gain)
        val rawMid = compress((midSum / max(1, midN)) * 13.5f * gain)
        val rawHighMid = compress((highMidSum / max(1, highMidN)) * 17.5f * gain)
        val rawTreb = compress((trebleSum / max(1, trebleN)) * 22.0f * gain)
        val rawPres = compress((presenceSum / max(1, presenceN)) * 26.0f * gain)

        // Attack/release asymmetric smoothing (fast attack, smooth release), frame-rate independent (exact at 60 FPS)
        val dtFrames60 = (dt * 60f).coerceIn(0.25f, 4.5f)
        fun envelope(prev: Float, raw: Float): Float {
            val attack = 0.68f - smoothAlpha * 0.30f
            val release = 0.25f - smoothAlpha * 0.16f
            val baseFactor = if (raw > prev) attack.coerceIn(0.15f, 0.85f) else release.coerceIn(0.05f, 0.60f)
            val factor = 1f - (1f - baseFactor).pow(dtFrames60)
            return prev + (raw - prev) * factor
        }

        sSubBass = envelope(sSubBass, rawSub)
        sBass = envelope(sBass, rawBass)
        sLowMid = envelope(sLowMid, rawLowMid)
        sMid = envelope(sMid, rawMid)
        sHighMid = envelope(sHighMid, rawHighMid)
        sTreble = envelope(sTreble, rawTreb)
        sPresence = envelope(sPresence, rawPres)

        val slowKeep = 0.94f.pow(dtFrames60)
        val slowTake = 1f - slowKeep
        attBass = attBass * slowKeep + sBass * slowTake
        attMid = attMid * slowKeep + sMid * slowTake
        attTreble = attTreble * slowKeep + sTreble * slowTake

        out.subBass = sSubBass
        out.bass = sBass
        out.lowMid = sLowMid
        out.mid = sMid
        out.highMid = sHighMid
        out.treble = sTreble
        out.presence = sPresence
        out.bassAtt = attBass
        out.midAtt = attMid
        out.trebleAtt = attTreble

        // 128 logarithmic frequency bands + spectral flux + peak hold
        var fluxAccum = 0f
        var bassFluxAccum = 0f
        val peakDecay = 0.35f * dt
        for (b in 0 until AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT) {
            val fLo = bandFreqEdges[b]
            val fHi = bandFreqEdges[b + 1]
            val fCenter = 0.5f * (fLo + fHi)

            val kStart = (fLo / binHz).toInt().coerceIn(1, half - 1)
            val kEnd = (fHi / binHz).toInt().coerceIn(kStart, half - 1)

            val rawMag = if (kEnd == kStart) {
                // Linear interpolation between adjacent FFT bins for low bands
                val exactK = (fCenter / binHz).coerceIn(1f, (half - 1.001f))
                val k0 = exactK.toInt()
                val frac = exactK - k0
                magLinear[k0] * (1f - frac) + magLinear[(k0 + 1).coerceAtMost(half - 1)] * frac
            } else {
                var peakBin = 0f
                var avgBin = 0f
                var cnt = 0
                for (k in kStart..kEnd) {
                    val m = magLinear[k]
                    avgBin += m
                    if (m > peakBin) peakBin = m
                    cnt++
                }
                0.55f * (avgBin / max(1, cnt)) + 0.45f * peakBin
            }

            // Mild perceptual tilt compensation toward higher frequencies
            val freqBoost = 1.0f + (b.toFloat() / AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT.toFloat()) * 1.45f
            val valBand = (ln(1f + rawMag * 12f * gain * freqBoost) / 2.25f).coerceIn(0f, 1.35f)
            val sm = envelope(smoothedLogBands[b], valBand)
            smoothedLogBands[b] = sm
            out.logBands[b] = sm

            val diff = max(0f, valBand - prevLogBands[b])
            fluxAccum += diff
            if (b < 32) {
                bassFluxAccum += diff
            }
            prevLogBands[b] = valBand

            val decayedPeak = max(0f, peakHoldBands[b] - peakDecay)
            peakHoldBands[b] = max(decayedPeak, sm)
            out.logBandPeaks[b] = peakHoldBands[b]
        }

        // Spectral centroid normalized 0..1
        val rawCentroid = if (totalMagSum > 1e-5f) {
            (weightedFreqSum / totalMagSum / 10000f).coerceIn(0f, 1f)
        } else {
            0.25f
        }
        val centroidKeep = 0.85f.pow(dtFrames60)
        sCentroid = sCentroid * centroidKeep + rawCentroid * (1f - centroidKeep)
        out.spectralCentroid = sCentroid

        // Beat / onset / transient detection
        val normFlux = (fluxAccum / AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT.toFloat() * 3.5f).coerceIn(0f, 1.5f)
        val normBassFlux = (bassFluxAccum / 32f * 3.2f).coerceIn(0f, 1.8f)

        val fluxKeep = 0.92f.pow(dtFrames60)
        val bassFluxKeep = 0.90f.pow(dtFrames60)
        avgSpectralFlux = avgSpectralFlux * fluxKeep + normFlux * (1f - fluxKeep)
        avgBassFlux = avgBassFlux * bassFluxKeep + normBassFlux * (1f - bassFluxKeep)

        val bassThreshold = (0.045f + avgBassFlux * (1.75f / beatGain)).coerceIn(0.03f, 0.95f)
        val transientThreshold = (0.055f + avgSpectralFlux * (1.80f / beatGain)).coerceIn(0.04f, 0.95f)

        val minCooldownMs = 230L
        val beatTriggered = active &&
            normBassFlux > bassThreshold &&
            (sBass + sSubBass * 0.8f) > (attBass * 1.12f) &&
            (nowMs - lastBeatTimeMs) >= minCooldownMs

        val transientTriggered = active &&
            normFlux > transientThreshold &&
            normFlux > prevFlux * 1.15f
        prevFlux = normFlux

        if (beatTriggered) {
            val deltaBeatMs = nowMs - lastBeatTimeMs
            if (lastBeatTimeMs > 0L && deltaBeatMs in 300L..1200L) {
                beatIntervalMsAvg = if (beatIntervalMsAvg <= 0f) {
                    deltaBeatMs.toFloat()
                } else {
                    beatIntervalMsAvg * 0.78f + deltaBeatMs.toFloat() * 0.22f
                }
                out.estimatedBpm = (60_000f / beatIntervalMsAvg).coerceIn(50f, 200f)
            }
            lastBeatTimeMs = nowMs
            beatPulseEnv = 1.0f
        } else {
            beatPulseEnv *= kotlin.math.exp((-5.5f * dt).toDouble()).toFloat()
        }

        if (transientTriggered) {
            onsetPulseEnv = max(onsetPulseEnv, (normFlux * 1.1f).coerceIn(0.35f, 1.0f))
        } else {
            onsetPulseEnv *= kotlin.math.exp((-7.0f * dt).toDouble()).toFloat()
        }

        out.isBeat = beatTriggered
        out.isTransient = transientTriggered
        out.beatPulse = beatPulseEnv.coerceIn(0f, 1f)
        out.onsetPulse = onsetPulseEnv.coerceIn(0f, 1f)
        out.spectralFlux = normFlux.coerceIn(0f, 1f)
    }

    private fun decayToSilence(out: AuralisAudioAnalysisSnapshot, dt: Float) {
        val dtFrames60 = (dt * 60f).coerceIn(0.25f, 4.5f)
        val decay = kotlin.math.exp((-6.5f * dt).toDouble()).toFloat().coerceIn(0.55f, 0.96f)
        val slowDecay = 0.94f.pow(dtFrames60)
        val peakDecay = 0.45f * dt

        out.isAudioActive = false
        out.isBeat = false
        out.isTransient = false
        out.spectralFlux = 0f

        sSubBass *= decay
        sBass *= decay
        sLowMid *= decay
        sMid *= decay
        sHighMid *= decay
        sTreble *= decay
        sPresence *= decay
        attBass *= slowDecay
        attMid *= slowDecay
        attTreble *= slowDecay
        beatPulseEnv *= decay
        onsetPulseEnv *= decay

        out.subBass = sSubBass
        out.bass = sBass
        out.lowMid = sLowMid
        out.mid = sMid
        out.highMid = sHighMid
        out.treble = sTreble
        out.presence = sPresence
        out.bassAtt = attBass
        out.midAtt = attMid
        out.trebleAtt = attTreble
        out.beatPulse = beatPulseEnv
        out.onsetPulse = onsetPulseEnv

        out.rmsLeft = 0f
        out.rmsRight = 0f
        out.rmsMono = 0f
        out.peakLeft = 0f
        out.peakRight = 0f
        out.peakMono = 0f
        out.midEnergy = 0f
        out.sideEnergy = 0f
        out.stereoWidth *= 0.85f
        out.stereoBalance = 0f
        out.stereoCorrelation = 1f
        out.phaseDelta = 0f

        for (i in 0 until AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT) {
            smoothedLogBands[i] *= decay
            prevLogBands[i] *= decay
            peakHoldBands[i] = max(0f, peakHoldBands[i] - peakDecay)
            out.logBands[i] = smoothedLogBands[i]
            out.logBandPeaks[i] = peakHoldBands[i]
        }
        for (i in 0 until AuralisAudioAnalysisSnapshot.LINEAR_SPECTRUM_BINS) {
            out.linearSpectrum[i] *= decay
        }
        out.waveformLeft.fill(0f)
        out.waveformRight.fill(0f)
        out.waveformMono.fill(0f)
        out.waveformMid.fill(0f)
        out.waveformSide.fill(0f)
    }

    private fun compress(x: Float): Float {
        if (x <= 0f || !x.isFinite()) return 0f
        return (ln(1f + x * 2.1f) / 1.55f).coerceIn(0f, 1.5f)
    }

    private fun buildHannWindow(size: Int): FloatArray = FloatArray(size) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (size - 1)))).toFloat()
    }

    private fun computeRadix2Fft(real: FloatArray, imag: FloatArray, n: Int) {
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
            val angleStep = -2.0 * PI / len
            val wLenReal = cos(angleStep).toFloat()
            val wLenImag = sin(angleStep).toFloat()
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
