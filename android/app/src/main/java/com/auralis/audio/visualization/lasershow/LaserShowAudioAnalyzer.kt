package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowSettings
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
 * Reusable zero-allocation audio reactivity frame consumed by all Laser Show scenes
 * and telemetry reporting.
 */
class LaserShowAudioFrame {
    companion object {
        const val BAND_COUNT = 32
    }

    val bands = FloatArray(BAND_COUNT)

    var subBass: Float = 0f
    var bass: Float = 0f
    var mid: Float = 0f
    var treble: Float = 0f
    var overallEnergy: Float = 0f

    var bassRaw: Float = 0f
    var midRaw: Float = 0f
    var trebleRaw: Float = 0f

    var beatPulse: Float = 0f
    var onsetPulse: Float = 0f
    var isBeat: Boolean = false

    var stereoWidth: Float = 0f
    var stereoBalance: Float = 0f
    var spectralCentroid: Float = 0.35f
    var isAudioActive: Boolean = false
    var sampleRateHz: Int = 48000

    fun resetToZero() {
        bands.fill(0f)
        subBass = 0f
        bass = 0f
        mid = 0f
        treble = 0f
        overallEnergy = 0f
        bassRaw = 0f
        midRaw = 0f
        trebleRaw = 0f
        beatPulse = 0f
        onsetPulse = 0f
        isBeat = false
        stereoWidth = 0f
        stereoBalance = 0f
        spectralCentroid = 0.35f
        isAudioActive = false
    }
}

/**
 * Dedicated real-time audio analyzer for Laser Show.
 * Consumes post-DSP stereo PCM from Auralis's shared [AudioSpectrumAnalyzer] ring buffer
 * without competing playback/DSP pipelines, blocking the audio thread, allocating per-frame
 * heap memory, or fabricating fake random reactivity.
 */
class LaserShowAudioAnalyzer(
    private val spectrumAnalyzer: AudioSpectrumAnalyzer
) {
    companion object {
        const val FFT_SIZE = 1024
        private const val HALF_FFT = FFT_SIZE / 2
        private const val MIN_FREQ_HZ = 28.0
        private const val MAX_FREQ_HZ = 16500.0
        private const val SILENCE_RMS_THRESHOLD = 0.00055f
        private const val FLUX_HISTORY_SIZE = 24
    }

    private val leftWindow = FloatArray(FFT_SIZE)
    private val rightWindow = FloatArray(FFT_SIZE)
    private val snapshotMeta = StereoSnapshotMeta()

    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val magBins = FloatArray(HALF_FFT)
    private val prevBands = FloatArray(LaserShowAudioFrame.BAND_COUNT)
    private val smoothedBands = FloatArray(LaserShowAudioFrame.BAND_COUNT)
    private val bandFreqEdges = FloatArray(LaserShowAudioFrame.BAND_COUNT + 1) { b ->
        val t = b.toDouble() / LaserShowAudioFrame.BAND_COUNT.toDouble()
        (MIN_FREQ_HZ * (MAX_FREQ_HZ / MIN_FREQ_HZ).pow(t)).toFloat()
    }

    // Envelope states
    private var envSubBass = 0f
    private var envBass = 0f
    private var envMid = 0f
    private var envTreble = 0f
    private var envOverall = 0f
    private var envBeat = 0f
    private var envOnset = 0f
    private var envCentroid = 0.35f
    private var envStereoWidth = 0f
    private var envStereoBalance = 0f
    private var agcPeak = 0.25f

    // Adaptive beat detector (spectral flux + bass transient)
    private val fluxHistory = FloatArray(FLUX_HISTORY_SIZE)
    private var fluxHistoryIdx = 0
    private var fluxHistoryCount = 0
    private var prevLowEnergy = 0f
    private var beatCooldownSec = 0f

    private var lastEpoch = -1

    fun reset() {
        smoothedBands.fill(0f)
        prevBands.fill(0f)
        fluxHistory.fill(0f)
        fluxHistoryIdx = 0
        fluxHistoryCount = 0
        prevLowEnergy = 0f
        beatCooldownSec = 0f
        envSubBass = 0f
        envBass = 0f
        envMid = 0f
        envTreble = 0f
        envOverall = 0f
        envBeat = 0f
        envOnset = 0f
        envCentroid = 0.35f
        envStereoWidth = 0f
        envStereoBalance = 0f
        agcPeak = 0.25f
        lastEpoch = -1
    }

    /**
     * Reads latest audio frames from [AudioSpectrumAnalyzer] and computes smoothed
     * [outFrame] values according to [settings].
     */
    fun analyze(
        dtSec: Float,
        settings: LaserShowSettings,
        outFrame: LaserShowAudioFrame
    ) {
        val count = spectrumAnalyzer.readLatestStereoWindow(
            requestedFrames = FFT_SIZE,
            outLeft = leftWindow,
            outRight = rightWindow,
            outMeta = snapshotMeta,
            staleTimeoutMs = 260L
        )
        if (snapshotMeta.streamEpoch != lastEpoch) {
            lastEpoch = snapshotMeta.streamEpoch
            beatCooldownSec = 0f
            prevLowEnergy = 0f
        }
        analyzeStereoSamples(
            left = leftWindow,
            right = rightWindow,
            frameCount = count,
            sampleRateHz = snapshotMeta.sampleRateHz,
            isSignalAvailable = snapshotMeta.isActiveSignal && count >= 128,
            dtSec = dtSec,
            settings = settings,
            outFrame = outFrame
        )
    }

    /**
     * Pure deterministic analysis entrypoint for both live GL rendering and unit testing.
     */
    fun analyzeStereoSamples(
        left: FloatArray,
        right: FloatArray,
        frameCount: Int,
        sampleRateHz: Int,
        isSignalAvailable: Boolean,
        dtSec: Float,
        settings: LaserShowSettings,
        outFrame: LaserShowAudioFrame
    ) {
        val dt = dtSec.coerceIn(0.001f, 0.08f)
        val safeSr = sampleRateHz.coerceIn(8000, 192000)
        val safeSettings = settings.sanitized()
        outFrame.sampleRateHz = safeSr
        beatCooldownSec = max(0f, beatCooldownSec - dt)

        val usableFrames = min(frameCount, min(left.size, right.size))
        var rmsLAcc = 0.0
        var rmsRAcc = 0.0
        var dotAcc = 0.0
        var midSqAcc = 0.0
        var sideSqAcc = 0.0

        if (isSignalAvailable && usableFrames >= 128) {
            for (i in 0 until usableFrames) {
                val l = if (left[i].isFinite()) left[i].coerceIn(-1.5f, 1.5f) else 0f
                val r = if (right[i].isFinite()) right[i].coerceIn(-1.5f, 1.5f) else 0f
                rmsLAcc += (l * l).toDouble()
                rmsRAcc += (r * r).toDouble()
                dotAcc += (l * r).toDouble()
                val m = 0.5 * (l + r)
                val s = 0.5 * (l - r)
                midSqAcc += m * m
                sideSqAcc += s * s
            }
        }

        val rmsL = if (usableFrames > 0) sqrt(rmsLAcc / usableFrames).toFloat() else 0f
        val rmsR = if (usableFrames > 0) sqrt(rmsRAcc / usableFrames).toFloat() else 0f
        val rmsMono = 0.5f * (rmsL + rmsR)
        val activeAudio = isSignalAvailable && usableFrames >= 128 && rmsMono > SILENCE_RMS_THRESHOLD

        if (!activeAudio) {
            decayGracefully(dt, safeSettings, outFrame)
            return
        }

        // Stereo width & balance
        val rawWidth = if (midSqAcc + sideSqAcc > 1e-8) {
            (sqrt(sideSqAcc) / (sqrt(midSqAcc) + sqrt(sideSqAcc) + 1e-6)).toFloat().coerceIn(0f, 1f)
        } else 0f
        val rawBalance = if (rmsL + rmsR > 1e-6f) {
            ((rmsR - rmsL) / (rmsL + rmsR)).coerceIn(-1f, 1f)
        } else 0f

        // Fill 1024-sample Hann-windowed mono buffer for FFT
        fftReal.fill(0f)
        fftImag.fill(0f)
        val offset = max(0, usableFrames - FFT_SIZE)
        val copyCount = min(usableFrames, FFT_SIZE)
        for (i in 0 until copyCount) {
            val idx = offset + i
            val l = if (left[idx].isFinite()) left[idx] else 0f
            val r = if (right[idx].isFinite()) right[idx] else 0f
            fftReal[i] = 0.5f * (l + r) * hannWindow[i]
        }

        computeFftInPlace(fftReal, fftImag, FFT_SIZE)

        val normFactor = 2.0f / (FFT_SIZE.toFloat() * 0.5f)
        var maxMag = 0.001f
        for (k in 1 until HALF_FFT) {
            val mag = hypot(fftReal[k], fftImag[k]) * normFactor
            magBins[k] = mag
            if (mag > maxMag) maxMag = mag
        }
        magBins[0] = 0f

        // Smooth AGC so quiet and loud tracks drive rich laser dynamics without clipping
        agcPeak = if (maxMag > agcPeak) {
            agcPeak + (maxMag - agcPeak) * (1f - kotlin.math.exp(-dt * 4.5f))
        } else {
            max(0.06f, agcPeak + (maxMag - agcPeak) * (1f - kotlin.math.exp(-dt * 0.35f)))
        }
        val agcGain = (0.85f / max(0.07f, agcPeak)).coerceIn(0.45f, 8.5f)

        val hzPerBin = safeSr.toFloat() / FFT_SIZE.toFloat()
        var centroidNum = 0.0
        var centroidDen = 0.0
        var totalFlux = 0f

        for (b in 0 until LaserShowAudioFrame.BAND_COUNT) {
            val fLow = bandFreqEdges[b]
            val fHigh = bandFreqEdges[b + 1]
            val binStart = max(1, (fLow / hzPerBin).toInt())
            val binEnd = max(binStart, min(HALF_FFT - 1, (fHigh / hzPerBin).toInt()))

            var peakBin = 0f
            var sumSq = 0f
            var countBins = 0
            for (k in binStart..binEnd) {
                val m = magBins[k] * agcGain
                if (m > peakBin) peakBin = m
                sumSq += m * m
                countBins++
            }
            val rmsBin = if (countBins > 0) sqrt(sumSq / countBins) else 0f
            val combined = (0.58f * peakBin + 0.42f * rmsBin)
            // Log compression keeps quiet highs visible while preventing bass saturation
            val compressed = (ln(1.0 + combined * 2.2) / ln(3.2)).toFloat().coerceIn(0f, 1.8f)

            val delta = compressed - prevBands[b]
            if (delta > 0f) {
                // Weight low/low-mid onset flux slightly higher for rhythmic lock
                val weight = if (b < 10) 1.35f else 0.9f
                totalFlux += delta * weight
            }
            prevBands[b] = compressed

            val smoothing = safeSettings.reactionSmoothness
            val attackCoeff = lerp(0.85f, 0.24f, smoothing)
            val releaseCoeff = lerp(0.48f, 0.09f, smoothing)
            val target = compressed
            val current = smoothedBands[b]
            val coeff = if (target > current) attackCoeff else releaseCoeff
            smoothedBands[b] = current + (target - current) * coeff
            outFrame.bands[b] = smoothedBands[b]

            val fCenter = 0.5f * (fLow + fHigh)
            centroidNum += (fCenter * smoothedBands[b]).toDouble()
            centroidDen += smoothedBands[b].toDouble()
        }

        val rawCentroid = if (centroidDen > 1e-5) {
            (ln(max(40.0, centroidNum / centroidDen) / MIN_FREQ_HZ) / ln(MAX_FREQ_HZ / MIN_FREQ_HZ))
                .toFloat()
                .coerceIn(0f, 1f)
        } else {
            0.35f
        }

        // Band energies: subBass [0..3] (~28-75 Hz), bass [0..7] (~28-175 Hz),
        // mid [8..20] (~175-2.6 kHz), treble [21..31] (~2.6-16.5 kHz)
        var rawSubBass = 0f
        for (b in 0..3) rawSubBass += outFrame.bands[b]
        rawSubBass /= 4f

        var rawBass = 0f
        for (b in 0..7) rawBass += outFrame.bands[b]
        rawBass /= 8f

        var rawMid = 0f
        for (b in 8..20) rawMid += outFrame.bands[b]
        rawMid /= 13f

        var rawTreble = 0f
        for (b in 21 until LaserShowAudioFrame.BAND_COUNT) rawTreble += outFrame.bands[b]
        rawTreble /= 11f

        val ovr = safeSettings.overallSensitivity
        val scaledSubBass = (rawSubBass * safeSettings.bassSensitivity * ovr).coerceIn(0f, 2.2f)
        val scaledBass = (rawBass * safeSettings.bassSensitivity * ovr).coerceIn(0f, 2.2f)
        val scaledMid = (rawMid * safeSettings.midSensitivity * ovr).coerceIn(0f, 2.2f)
        val scaledTreble = (rawTreble * safeSettings.trebleSensitivity * ovr).coerceIn(0f, 2.2f)
        val scaledOverall = ((scaledBass * 0.42f + scaledMid * 0.36f + scaledTreble * 0.22f)).coerceIn(0f, 2.2f)

        // Adaptive spectral-flux + low-end transient beat detector
        val normFlux = (totalFlux / 5.5f).coerceIn(0f, 2.0f)
        fluxHistory[fluxHistoryIdx] = normFlux
        fluxHistoryIdx = (fluxHistoryIdx + 1) % FLUX_HISTORY_SIZE
        fluxHistoryCount = min(FLUX_HISTORY_SIZE, fluxHistoryCount + 1)

        var meanFlux = 0f
        var maxFlux = 0f
        for (i in 0 until fluxHistoryCount) {
            val v = fluxHistory[i]
            meanFlux += v
            if (v > maxFlux) maxFlux = v
        }
        if (fluxHistoryCount > 0) meanFlux /= fluxHistoryCount.toFloat()

        val lowJump = (rawBass - prevLowEnergy).coerceAtLeast(0f)
        prevLowEnergy = rawBass

        val threshold = max(0.08f, meanFlux * 1.45f + 0.045f)
        val combinedFlux = normFlux * 0.72f + lowJump * 1.4f
        val beatTriggered = combinedFlux > threshold && beatCooldownSec <= 0f && (rawBass > 0.08f || rmsMono > 0.015f)
        var beatStrength = 0f
        if (beatTriggered) {
            beatCooldownSec = 0.19f
            beatStrength = ((combinedFlux - threshold * 0.5f) * safeSettings.beatResponse * ovr)
                .coerceIn(0.35f, 1.85f)
        }

        // Smooth asymmetric envelopes + anti-jump slew limiting
        val smooth = safeSettings.reactionSmoothness
        val maxUp = lerp(22.0f, 4.8f, smooth) * dt
        val maxDown = lerp(11.0f, 2.2f, smooth) * dt
        val atk = lerp(0.76f, 0.18f, smooth)
        val rel = lerp(0.36f, 0.07f, smooth)

        envSubBass = stepEnvelope(envSubBass, scaledSubBass, atk, rel, maxUp, maxDown)
        envBass = stepEnvelope(envBass, scaledBass, atk, rel, maxUp, maxDown)
        envMid = stepEnvelope(envMid, scaledMid, atk, rel, maxUp, maxDown)
        envTreble = stepEnvelope(envTreble, scaledTreble, atk, rel, maxUp, maxDown)
        envOverall = stepEnvelope(envOverall, scaledOverall, atk, rel, maxUp, maxDown)
        envCentroid += (rawCentroid - envCentroid) * lerp(0.35f, 0.08f, smooth)
        envStereoWidth += (rawWidth - envStereoWidth) * 0.18f
        envStereoBalance += (rawBalance - envStereoBalance) * 0.18f

        if (beatTriggered) {
            envBeat = max(envBeat, beatStrength)
        } else {
            val beatDecay = kotlin.math.exp(-dt * lerp(8.5f, 3.8f, smooth))
            envBeat *= beatDecay
        }
        val targetOnset = (normFlux * safeSettings.beatResponse * ovr).coerceIn(0f, 1.5f)
        envOnset = if (targetOnset > envOnset) {
            envOnset + (targetOnset - envOnset) * 0.65f
        } else {
            envOnset * kotlin.math.exp(-dt * 7.5f)
        }

        outFrame.subBass = envSubBass
        outFrame.bass = envBass
        outFrame.mid = envMid
        outFrame.treble = envTreble
        outFrame.overallEnergy = envOverall
        outFrame.bassRaw = rawBass
        outFrame.midRaw = rawMid
        outFrame.trebleRaw = rawTreble
        outFrame.beatPulse = envBeat
        outFrame.onsetPulse = envOnset
        outFrame.isBeat = beatTriggered
        outFrame.stereoWidth = envStereoWidth
        outFrame.stereoBalance = envStereoBalance
        outFrame.spectralCentroid = envCentroid
        outFrame.isAudioActive = true
    }

    private fun decayGracefully(
        dt: Float,
        settings: LaserShowSettings,
        outFrame: LaserShowAudioFrame
    ) {
        val decayRate = kotlin.math.exp(-dt * lerp(5.0f, 2.2f, settings.reactionSmoothness))
        envSubBass *= decayRate
        envBass *= decayRate
        envMid *= decayRate
        envTreble *= decayRate
        envOverall *= decayRate
        envBeat *= decayRate
        envOnset *= decayRate
        envStereoWidth *= decayRate
        envStereoBalance *= decayRate
        prevLowEnergy *= decayRate

        for (b in 0 until LaserShowAudioFrame.BAND_COUNT) {
            smoothedBands[b] *= decayRate
            prevBands[b] *= decayRate
            outFrame.bands[b] = smoothedBands[b]
        }

        outFrame.subBass = envSubBass
        outFrame.bass = envBass
        outFrame.mid = envMid
        outFrame.treble = envTreble
        outFrame.overallEnergy = envOverall
        outFrame.bassRaw = 0f
        outFrame.midRaw = 0f
        outFrame.trebleRaw = 0f
        outFrame.beatPulse = envBeat
        outFrame.onsetPulse = envOnset
        outFrame.isBeat = false
        outFrame.stereoWidth = envStereoWidth
        outFrame.stereoBalance = envStereoBalance
        outFrame.spectralCentroid = envCentroid
        outFrame.isAudioActive = false
    }

    private fun stepEnvelope(
        current: Float,
        target: Float,
        attackCoeff: Float,
        releaseCoeff: Float,
        maxUpStep: Float,
        maxDownStep: Float
    ): Float {
        val coeff = if (target > current) attackCoeff else releaseCoeff
        val desiredDelta = (target - current) * coeff
        val clampedDelta = if (desiredDelta >= 0f) {
            min(desiredDelta, maxUpStep)
        } else {
            max(desiredDelta, -maxDownStep)
        }
        return (current + clampedDelta).coerceIn(0f, 2.2f)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

    private fun computeFftInPlace(real: FloatArray, imag: FloatArray, n: Int) {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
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
            val angle = (-2.0 * PI / len)
            val wStepR = cos(angle).toFloat()
            val wStepI = sin(angle).toFloat()

            var i = 0
            while (i < n) {
                var wR = 1f
                var wI = 0f
                for (k in 0 until halfLen) {
                    val evenIdx = i + k
                    val oddIdx = evenIdx + halfLen
                    val oR = real[oddIdx]
                    val oI = imag[oddIdx]

                    val tR = wR * oR - wI * oI
                    val tI = wR * oI + wI * oR

                    real[oddIdx] = real[evenIdx] - tR
                    imag[oddIdx] = imag[evenIdx] - tI
                    real[evenIdx] += tR
                    imag[evenIdx] += tI

                    val nextWR = wR * wStepR - wI * wStepI
                    wI = wR * wStepI + wI * wStepR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
