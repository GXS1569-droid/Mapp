package com.auralis.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.CompressorDetectorMode
import com.auralis.audio.domain.model.ParametricFilterType
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time Media3 [AudioProcessor] implementing Auralis's Audio Effects Engine:
 * Preamp -> Bass/Treble Shelves -> Stereo/Channel/Crossfeed Matrix ->
 * Soft-Knee Compressor (Peak/RMS, Linked/Dual-Mono) ->
 * Schroeder Stereo Algorithmic Reverb -> Brickwall Peak/Soft-Clip Limiter -> Output Gain.
 *
 * Parameter updates are applied atomically without flushing active filter/reverb delay lines,
 * preventing clicks or audio interruptions during real-time knob adjustments.
 */
@OptIn(UnstableApi::class)
class AuralisEffectsAudioProcessor : BaseAudioProcessor() {

    data class EffectsDiagnostics(
        val sampleRateHz: Int = 48000,
        val channelCount: Int = 2,
        val encodingLabel: String = "Unconfigured",
        val activeStages: List<String> = emptyList()
    )

    private val lock = Any()

    @Volatile
    private var state: AudioEffectsState = AudioEffectsState()
    private var sampleRateHz: Double = 48000.0
    private var activeChannelCount: Int = 2
    private var activeEncoding: Int = C.ENCODING_PCM_FLOAT

    // Tone shelf biquads (preserved across parameter updates to avoid interruptions)
    private val bassLeft = BiquadFilterNode()
    private val bassRight = BiquadFilterNode()
    private val trebleLeft = BiquadFilterNode()
    private val trebleRight = BiquadFilterNode()

    // Crossfeed 1-pole lowpass state
    private var crossfeedLpLeft = 0.0
    private var crossfeedLpRight = 0.0

    // Compressor envelopes
    private var compEnvLeft = 0.0
    private var compEnvRight = 0.0
    private var compRmsSqLeft = 0.0
    private var compRmsSqRight = 0.0

    // Limiter envelope
    private var limiterGain = 1.0

    // Stereo Schroeder / Freeverb delay networks
    private var reverbPreDelayL = DoubleArray(1)
    private var reverbPreDelayR = DoubleArray(1)
    private var preDelayIdx = 0
    private var combFiltersL = createCombBank(48000.0, stereoSpread = 0)
    private var combFiltersR = createCombBank(48000.0, stereoSpread = 23)
    private var allpassFiltersL = createAllpassBank(48000.0, stereoSpread = 0)
    private var allpassFiltersR = createAllpassBank(48000.0, stereoSpread = 23)

    fun getDiagnostics(): EffectsDiagnostics = synchronized(lock) {
        val s = state
        val stages = buildList {
            if (!s.effectsMasterEnabled) {
                add("Bypassed")
            } else {
                if (s.preampDb != 0f) add("Preamp")
                if (s.bassBoostEnabled && s.bassBoostStrength > 0f) add("Bass Shelf")
                if (s.trebleBoostEnabled && s.trebleBoostStrength > 0f) add("Treble Shelf")
                if (s.stereoWidenerEnabled ||
                    s.stereoBalance != 0f ||
                    s.swapChannels ||
                    s.monoSum ||
                    s.invertLeftPhase ||
                    s.invertRightPhase ||
                    s.leftChannelGainDb != 0f ||
                    s.rightChannelGainDb != 0f
                ) {
                    add("Stereo Matrix")
                }
                if (s.crossfeedEnabled && s.crossfeedAmount > 0f) add("Crossfeed")
                if (s.compressorEnabled) add("Compressor")
                if (s.reverbEnabled && s.reverbWetMix > 0f) add("Schroeder Reverb")
                if (s.limiterEnabled) add("Brickwall Limiter")
                if (s.outputGainDb != 0f) add("Output Gain")
                if (isEmpty()) add("Unity Pass")
            }
        }
        EffectsDiagnostics(
            sampleRateHz = sampleRateHz.toInt(),
            channelCount = activeChannelCount,
            encodingLabel = when (activeEncoding) {
                C.ENCODING_PCM_16BIT -> "PCM 16-bit"
                C.ENCODING_PCM_FLOAT -> "PCM 32-bit Float"
                else -> "Unconfigured"
            },
            activeStages = stages
        )
    }

    fun updateState(newState: AudioEffectsState) {
        synchronized(lock) {
            state = newState
            updateToneCoefficients(newState, sampleRateHz)
        }
    }

    private fun updateToneCoefficients(s: AudioEffectsState, sr: Double) {
        val bassGain = if (s.effectsMasterEnabled && s.bassBoostEnabled) {
            (s.bassBoostStrength * 12.0f).toDouble()
        } else {
            0.0
        }
        val trebleGain = if (s.effectsMasterEnabled && s.trebleBoostEnabled) {
            (s.trebleBoostStrength * 12.0f).toDouble()
        } else {
            0.0
        }

        val bassCoeff = BiquadCoefficients.compute(
            filterType = ParametricFilterType.LOW_SHELF,
            frequencyHz = s.bassCenterFreqHz.toDouble(),
            gainDb = bassGain,
            qFactor = 0.7071,
            sampleRateHz = sr
        )
        val trebleCoeff = BiquadCoefficients.compute(
            filterType = ParametricFilterType.HIGH_SHELF,
            frequencyHz = s.trebleCenterFreqHz.toDouble(),
            gainDb = trebleGain,
            qFactor = 0.7071,
            sampleRateHz = sr
        )
        bassLeft.setCoefficients(bassCoeff)
        bassRight.setCoefficients(bassCoeff)
        trebleLeft.setCoefficients(trebleCoeff)
        trebleRight.setCoefficients(trebleCoeff)
    }

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        if (inputAudioFormat.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount !in 1..2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        synchronized(lock) {
            sampleRateHz = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0)
            activeChannelCount = inputAudioFormat.channelCount
            activeEncoding = inputAudioFormat.encoding
            rebuildReverbBuffers(sampleRateHz)
            updateToneCoefficients(state, sampleRateHz)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        synchronized(lock) {
            bassLeft.resetState()
            bassRight.resetState()
            trebleLeft.resetState()
            trebleRight.resetState()
            crossfeedLpLeft = 0.0
            crossfeedLpRight = 0.0
            compEnvLeft = 0.0
            compEnvRight = 0.0
            compRmsSqLeft = 0.0
            compRmsSqRight = 0.0
            limiterGain = 1.0
            reverbPreDelayL.fill(0.0)
            reverbPreDelayR.fill(0.0)
            combFiltersL.forEach { it.clear() }
            combFiltersR.forEach { it.clear() }
            allpassFiltersL.forEach { it.clear() }
            allpassFiltersR.forEach { it.clear() }
        }
    }

    override fun onReset() {
        onFlush()
    }

    private fun rebuildReverbBuffers(sr: Double) {
        val maxPreDelaySamples = max(1, (sr * 0.15).toInt())
        reverbPreDelayL = DoubleArray(maxPreDelaySamples)
        reverbPreDelayR = DoubleArray(maxPreDelaySamples)
        preDelayIdx = 0
        combFiltersL = createCombBank(sr, stereoSpread = 0)
        combFiltersR = createCombBank(sr, stereoSpread = 23)
        allpassFiltersL = createAllpassBank(sr, stereoSpread = 0)
        allpassFiltersR = createAllpassBank(sr, stereoSpread = 23)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val channels = inputAudioFormat.channelCount
        val encoding = inputAudioFormat.encoding
        if (channels !in 1..2 || (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT)) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        synchronized(lock) {
            val s = state
            if (!s.effectsMasterEnabled) {
                outputBuffer.put(inputBuffer)
                outputBuffer.flip()
                return
            }

            val sr = sampleRateHz.coerceAtLeast(8000.0)
            val preampLin = dbToLinear(s.preampDb.toDouble())
            val outputLin = dbToLinear(s.outputGainDb.toDouble())
            val leftTrimLin = dbToLinear(s.leftChannelGainDb.toDouble())
            val rightTrimLin = dbToLinear(s.rightChannelGainDb.toDouble())

            // Balance attenuation law (constant-power-friendly linear taper)
            val balL = min(1.0, 1.0 - s.stereoBalance.toDouble())
            val balR = min(1.0, 1.0 + s.stereoBalance.toDouble())

            // Compressor coefficients
            val attackCoeff = exp(-1.0 / (max(0.0005, s.compressorAttackMs / 1000.0) * sr))
            val releaseCoeff = exp(-1.0 / (max(0.01, s.compressorReleaseMs / 1000.0) * sr))
            val rmsWindowCoeff = exp(-1.0 / (0.012 * sr))
            val makeupLin = dbToLinear(s.compressorMakeupGainDb.toDouble())

            // Reverb tuning from roomSize + decaySeconds + damping + preDelayMs
            val preDelaySamples = if (reverbPreDelayL.isNotEmpty()) {
                ((s.reverbPreDelayMs / 1000.0) * sr).toInt()
                    .coerceIn(0, reverbPreDelayL.size - 1)
            } else {
                0
            }
            val feedback = (0.68 + s.reverbRoomSize * 0.24 + (s.reverbDecaySeconds / 6.0) * 0.06)
                .coerceIn(0.45, 0.96)
            val damp = s.reverbDamping.toDouble().coerceIn(0.05, 0.92)

            // Limiter parameters
            val ceilingLin = dbToLinear(s.limiterCeilingDb.toDouble()).coerceIn(0.1, 1.0)
            val limiterRelease = exp(-1.0 / (max(0.005, s.limiterReleaseMs / 1000.0) * sr))

            when (encoding) {
                C.ENCODING_PCM_16BIT -> {
                    while (inputBuffer.remaining() >= 2 * channels) {
                        val rawL = inputBuffer.short.toDouble() / 32768.0
                        val rawR = if (channels == 2) inputBuffer.short.toDouble() / 32768.0 else rawL
                        val (outL, outR) = processStereoFrame(
                            inL = rawL,
                            inR = rawR,
                            s = s,
                            preampLin = preampLin,
                            outputLin = outputLin,
                            leftTrimLin = leftTrimLin,
                            rightTrimLin = rightTrimLin,
                            balL = balL,
                            balR = balR,
                            attackCoeff = attackCoeff,
                            releaseCoeff = releaseCoeff,
                            rmsWindowCoeff = rmsWindowCoeff,
                            makeupLin = makeupLin,
                            preDelaySamples = preDelaySamples,
                            reverbFeedback = feedback,
                            reverbDamp = damp,
                            ceilingLin = ceilingLin,
                            limiterRelease = limiterRelease
                        )
                        outputBuffer.putShort((outL.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort())
                        if (channels == 2) {
                            outputBuffer.putShort((outR.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort())
                        }
                    }
                }
                C.ENCODING_PCM_FLOAT -> {
                    while (inputBuffer.remaining() >= 4 * channels) {
                        val rawL = inputBuffer.float.toDouble()
                        val rawR = if (channels == 2) inputBuffer.float.toDouble() else rawL
                        val (outL, outR) = processStereoFrame(
                            inL = rawL,
                            inR = rawR,
                            s = s,
                            preampLin = preampLin,
                            outputLin = outputLin,
                            leftTrimLin = leftTrimLin,
                            rightTrimLin = rightTrimLin,
                            balL = balL,
                            balR = balR,
                            attackCoeff = attackCoeff,
                            releaseCoeff = releaseCoeff,
                            rmsWindowCoeff = rmsWindowCoeff,
                            makeupLin = makeupLin,
                            preDelaySamples = preDelaySamples,
                            reverbFeedback = feedback,
                            reverbDamp = damp,
                            ceilingLin = ceilingLin,
                            limiterRelease = limiterRelease
                        )
                        outputBuffer.putFloat(outL.coerceIn(-1.0, 1.0).toFloat())
                        if (channels == 2) {
                            outputBuffer.putFloat(outR.coerceIn(-1.0, 1.0).toFloat())
                        }
                    }
                }
                else -> outputBuffer.put(inputBuffer)
            }
        }
        outputBuffer.flip()
    }

    /**
     * Exposed as internal for deterministic unit testing of the DSP pipeline without ExoPlayer buffers.
     */
    internal fun processStereoFrameForTest(
        inL: Double,
        inR: Double,
        sampleRate: Double = 48000.0
    ): Pair<Double, Double> = synchronized(lock) {
        if (sampleRate != sampleRateHz) {
            sampleRateHz = sampleRate.coerceAtLeast(8000.0)
            rebuildReverbBuffers(sampleRateHz)
            updateToneCoefficients(state, sampleRateHz)
        }
        val s = state
        if (!s.effectsMasterEnabled) return@synchronized inL to inR

        val preampLin = dbToLinear(s.preampDb.toDouble())
        val outputLin = dbToLinear(s.outputGainDb.toDouble())
        val leftTrimLin = dbToLinear(s.leftChannelGainDb.toDouble())
        val rightTrimLin = dbToLinear(s.rightChannelGainDb.toDouble())
        val balL = min(1.0, 1.0 - s.stereoBalance.toDouble())
        val balR = min(1.0, 1.0 + s.stereoBalance.toDouble())
        val attackCoeff = exp(-1.0 / (max(0.0005, s.compressorAttackMs / 1000.0) * sampleRateHz))
        val releaseCoeff = exp(-1.0 / (max(0.01, s.compressorReleaseMs / 1000.0) * sampleRateHz))
        val rmsWindowCoeff = exp(-1.0 / (0.012 * sampleRateHz))
        val makeupLin = dbToLinear(s.compressorMakeupGainDb.toDouble())
        val preDelaySamples = ((s.reverbPreDelayMs / 1000.0) * sampleRateHz).toInt()
            .coerceIn(0, reverbPreDelayL.size - 1)
        val feedback = (0.68 + s.reverbRoomSize * 0.24 + (s.reverbDecaySeconds / 6.0) * 0.06)
            .coerceIn(0.45, 0.96)
        val damp = s.reverbDamping.toDouble().coerceIn(0.05, 0.92)
        val ceilingLin = dbToLinear(s.limiterCeilingDb.toDouble()).coerceIn(0.1, 1.0)
        val limiterRelease = exp(-1.0 / (max(0.005, s.limiterReleaseMs / 1000.0) * sampleRateHz))

        return@synchronized processStereoFrame(
            inL, inR, s, preampLin, outputLin, leftTrimLin, rightTrimLin, balL, balR,
            attackCoeff, releaseCoeff, rmsWindowCoeff, makeupLin,
            preDelaySamples, feedback, damp, ceilingLin, limiterRelease
        )
    }

    private fun processStereoFrame(
        inL: Double,
        inR: Double,
        s: AudioEffectsState,
        preampLin: Double,
        outputLin: Double,
        leftTrimLin: Double,
        rightTrimLin: Double,
        balL: Double,
        balR: Double,
        attackCoeff: Double,
        releaseCoeff: Double,
        rmsWindowCoeff: Double,
        makeupLin: Double,
        preDelaySamples: Int,
        reverbFeedback: Double,
        reverbDamp: Double,
        ceilingLin: Double,
        limiterRelease: Double
    ): Pair<Double, Double> {
        // 1. Preamp
        var l = inL * preampLin
        var r = inR * preampLin

        // 2. Bass & Treble Shelves
        if (s.bassBoostEnabled && s.bassBoostStrength > 0f) {
            l = bassLeft.processSample(l)
            r = bassRight.processSample(r)
        }
        if (s.trebleBoostEnabled && s.trebleBoostStrength > 0f) {
            l = trebleLeft.processSample(l)
            r = trebleRight.processSample(r)
        }

        // 3. Channel Swap, Phase Invert & Mono Sum
        if (s.swapChannels) {
            val tmp = l
            l = r
            r = tmp
        }
        if (s.invertLeftPhase) l = -l
        if (s.invertRightPhase) r = -r
        if (s.monoSum) {
            val m = 0.5 * (l + r)
            l = m
            r = m
        }

        // 4. Stereo Widening (Mid-Side matrix)
        if (s.stereoWidenerEnabled && !s.monoSum) {
            val mid = 0.5 * (l + r)
            val side = 0.5 * (l - r) * s.stereoWidth.toDouble()
            l = mid + side
            r = mid - side
        }

        // 5. Headphone Crossfeed (low-passed cross-channel bleed)
        if (s.crossfeedEnabled && s.crossfeedAmount > 0f) {
            val amt = s.crossfeedAmount.toDouble() * 0.35
            crossfeedLpLeft += 0.12 * (r - crossfeedLpLeft)
            crossfeedLpRight += 0.12 * (l - crossfeedLpRight)
            val nextL = (1.0 - amt * 0.5) * l + amt * crossfeedLpLeft
            val nextR = (1.0 - amt * 0.5) * r + amt * crossfeedLpRight
            l = nextL
            r = nextR
        }

        // 6. Balance & Per-Channel Gain Trim
        l *= balL * leftTrimLin
        r *= balR * rightTrimLin

        // 7. Dynamics Compressor (Peak/RMS, Soft Knee, Linked/Unlinked)
        if (s.compressorEnabled) {
            val levelL = if (s.compressorDetectorMode == CompressorDetectorMode.RMS) {
                compRmsSqLeft = rmsWindowCoeff * compRmsSqLeft + (1.0 - rmsWindowCoeff) * (l * l)
                sqrt(compRmsSqLeft)
            } else {
                abs(l)
            }
            val levelR = if (s.compressorDetectorMode == CompressorDetectorMode.RMS) {
                compRmsSqRight = rmsWindowCoeff * compRmsSqRight + (1.0 - rmsWindowCoeff) * (r * r)
                sqrt(compRmsSqRight)
            } else {
                abs(r)
            }

            if (s.compressorStereoLinked) {
                val peak = max(levelL, levelR)
                val c = if (peak > compEnvLeft) attackCoeff else releaseCoeff
                compEnvLeft = c * compEnvLeft + (1.0 - c) * peak
                val gain = computeCompressorGain(
                    envLinear = compEnvLeft,
                    thresholdDb = s.compressorThresholdDb.toDouble(),
                    ratio = s.compressorRatio.toDouble(),
                    kneeDb = s.compressorKneeDb.toDouble()
                ) * makeupLin
                l *= gain
                r *= gain
            } else {
                val cL = if (levelL > compEnvLeft) attackCoeff else releaseCoeff
                val cR = if (levelR > compEnvRight) attackCoeff else releaseCoeff
                compEnvLeft = cL * compEnvLeft + (1.0 - cL) * levelL
                compEnvRight = cR * compEnvRight + (1.0 - cR) * levelR
                val gainL = computeCompressorGain(
                    envLinear = compEnvLeft,
                    thresholdDb = s.compressorThresholdDb.toDouble(),
                    ratio = s.compressorRatio.toDouble(),
                    kneeDb = s.compressorKneeDb.toDouble()
                ) * makeupLin
                val gainR = computeCompressorGain(
                    envLinear = compEnvRight,
                    thresholdDb = s.compressorThresholdDb.toDouble(),
                    ratio = s.compressorRatio.toDouble(),
                    kneeDb = s.compressorKneeDb.toDouble()
                ) * makeupLin
                l *= gainL
                r *= gainR
            }
        }

        // 8. Stereo Algorithmic Reverb (Pre-delay + Parallel Damped Combs + Series Allpasses)
        if (s.reverbEnabled && s.reverbWetMix > 0f) {
            val readIdx = (preDelayIdx - preDelaySamples + reverbPreDelayL.size) % reverbPreDelayL.size
            val delayedL = reverbPreDelayL[readIdx]
            val delayedR = reverbPreDelayR[readIdx]
            reverbPreDelayL[preDelayIdx] = l
            reverbPreDelayR[preDelayIdx] = r
            preDelayIdx = (preDelayIdx + 1) % reverbPreDelayL.size

            val revInL = delayedL * 0.25
            val revInR = delayedR * 0.25

            var wetL = 0.0
            for (i in combFiltersL.indices) {
                wetL += combFiltersL[i].process(revInL, reverbFeedback, reverbDamp)
            }
            var wetR = 0.0
            for (i in combFiltersR.indices) {
                wetR += combFiltersR[i].process(revInR, reverbFeedback, reverbDamp)
            }
            for (i in allpassFiltersL.indices) {
                wetL = allpassFiltersL[i].process(wetL)
            }
            for (i in allpassFiltersR.indices) {
                wetR = allpassFiltersR[i].process(wetR)
            }

            val dry = s.reverbDryLevel.toDouble()
            val wet = s.reverbWetMix.toDouble() * 0.35
            l = l * dry + wetL * wet
            r = r * dry + wetR * wet
        }

        // 9. Peak Limiter + Soft-Clip Protection
        if (s.limiterEnabled) {
            val peak = max(abs(l), abs(r))
            val targetGain = if (peak > ceilingLin) ceilingLin / peak else 1.0
            limiterGain = if (targetGain < limiterGain) {
                targetGain
            } else {
                limiterRelease * limiterGain + (1.0 - limiterRelease) * targetGain
            }
            l *= limiterGain
            r *= limiterGain

            // Gentle tanh safety guard against inter-sample overs above ceiling
            if (abs(l) > ceilingLin) l = ceilingLin * tanh(l / ceilingLin)
            if (abs(r) > ceilingLin) r = ceilingLin * tanh(r / ceilingLin)
        }

        // 10. Output Gain & Finite Safety Guard
        l *= outputLin
        r *= outputLin
        if (!l.isFinite()) l = 0.0
        if (!r.isFinite()) r = 0.0

        return l to r
    }

    private fun computeCompressorGain(
        envLinear: Double,
        thresholdDb: Double,
        ratio: Double,
        kneeDb: Double
    ): Double {
        if (envLinear <= 1e-9 || ratio <= 1.001) return 1.0
        val inputDb = 20.0 * kotlin.math.log10(envLinear)
        val halfKnee = kneeDb / 2.0
        val outputDb = when {
            kneeDb > 0.0 && inputDb > (thresholdDb - halfKnee) && inputDb < (thresholdDb + halfKnee) -> {
                val delta = inputDb - thresholdDb + halfKnee
                inputDb + ((1.0 / ratio) - 1.0) * (delta * delta) / (2.0 * kneeDb)
            }
            inputDb >= (thresholdDb + halfKnee) -> {
                thresholdDb + (inputDb - thresholdDb) / ratio
            }
            else -> inputDb
        }
        return dbToLinear(outputDb - inputDb)
    }

    private fun dbToLinear(db: Double): Double = 10.0.pow(db / 20.0)

    private class CombFilter(size: Int) {
        private val buffer = DoubleArray(max(1, size))
        private var idx = 0
        private var filterStore = 0.0

        fun process(input: Double, feedback: Double, damp: Double): Double {
            val output = buffer[idx]
            filterStore = output * (1.0 - damp) + filterStore * damp
            buffer[idx] = input + filterStore * feedback
            idx = (idx + 1) % buffer.size
            return output
        }

        fun clear() {
            buffer.fill(0.0)
            filterStore = 0.0
            idx = 0
        }
    }

    private class AllpassFilter(size: Int) {
        private val buffer = DoubleArray(max(1, size))
        private var idx = 0

        fun process(input: Double): Double {
            val bufOut = buffer[idx]
            val output = -input + bufOut
            buffer[idx] = input + bufOut * 0.5
            idx = (idx + 1) % buffer.size
            return output
        }

        fun clear() {
            buffer.fill(0.0)
            idx = 0
        }
    }

    private fun createCombBank(sr: Double, stereoSpread: Int): List<CombFilter> {
        val scale = sr / 44100.0
        val tunings = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491)
        return tunings.map { base -> CombFilter(((base + stereoSpread) * scale).toInt()) }
    }

    private fun createAllpassBank(sr: Double, stereoSpread: Int): List<AllpassFilter> {
        val scale = sr / 44100.0
        val tunings = intArrayOf(556, 441, 341)
        return tunings.map { base -> AllpassFilter(((base + stereoSpread) * scale).toInt()) }
    }
}
