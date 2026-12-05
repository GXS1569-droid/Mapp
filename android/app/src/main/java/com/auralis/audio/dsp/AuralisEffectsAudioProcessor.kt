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
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Real-time Media3 [AudioProcessor] implementing Auralis's Audio Effects Engine:
 * Preamp -> Bass/Treble Shelves -> Stereo/Channel/Crossfeed Matrix ->
 * Soft-Knee Compressor (Peak/RMS, Linked/Dual-Mono) ->
 * Schroeder Stereo Algorithmic Reverb -> Output Gain -> Lookahead Brickwall Peak Limiter.
 *
 * Key DSP guarantees:
 * - Lock-free parameter snapshots (`AtomicReference`) and zero heap allocations on the audio thread.
 * - `Output Gain` is applied BEFORE the `Brickwall Limiter` so `limiterCeilingDb` is always honored.
 * - Lookahead stereo-linked limiter eliminates rising-edge flat-top clipping and harmonic distortion,
 *   and also acts as a transparent `-0.15 dBFS` output safety guard when Effects is bypassed
 *   (`effectsMasterEnabled == false` with `limiterEnabled == true`) so upstream EQ boosts never
 *   hard-clip Android `AudioTrack`.
 * - Fixed circular pre-delay indexing (`0 ms` pre-delay reads current frame, not stale buffer tail).
 */
@OptIn(UnstableApi::class)
class AuralisEffectsAudioProcessor : BaseAudioProcessor() {

    data class EffectsDiagnostics(
        val sampleRateHz: Int = 48000,
        val channelCount: Int = 2,
        val encodingLabel: String = "Unconfigured",
        val activeStages: List<String> = emptyList(),
        val peakOutputDb: Float = -120f,
        val limiterGainReductionDb: Float = 0f
    )

    companion object {
        private const val BYPASS_SAFETY_CEILING = 0.9829 // -0.15 dBFS transparent output guard
        private const val MAX_LOOKAHEAD_SAMPLES = 128
    }

    private val controlLock = Any()

    @Volatile
    private var latestState: AudioEffectsState = AudioEffectsState()
    private val pendingState = AtomicReference<AudioEffectsState?>(null)

    private var configuredSampleRateHz: Double = 48000.0
    private var configuredChannelCount: Int = 2
    private var configuredEncoding: Int = C.ENCODING_PCM_FLOAT

    @Volatile
    private var diagSampleRateHz: Int = 48000

    @Volatile
    private var diagChannelCount: Int = 2

    @Volatile
    private var diagEncoding: Int = C.ENCODING_PCM_FLOAT

    @Volatile
    private var diagPeakOutputDb: Float = -120f

    @Volatile
    private var diagLimiterGrDb: Float = 0f

    // Audio-thread-owned state
    private var activeState: AudioEffectsState = AudioEffectsState()
    private var sampleRateHz: Double = 48000.0
    private var hasProcessedAudioAfterReset: Boolean = false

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

    // Limiter state & pre-allocated lookahead ring buffer with O(1) monotonic peak deque
    private var limiterGain = 1.0
    private var lookaheadLength = 64
    private val lookaheadBufL = DoubleArray(MAX_LOOKAHEAD_SAMPLES)
    private val lookaheadBufR = DoubleArray(MAX_LOOKAHEAD_SAMPLES)
    private var lookaheadIdx = 0
    private var lookaheadSampleCounter: Long = 0L
    private val dequeSampleIds = LongArray(MAX_LOOKAHEAD_SAMPLES)
    private val dequePeakValues = DoubleArray(MAX_LOOKAHEAD_SAMPLES)
    private var dequeHead = 0
    private var dequeSize = 0

    // Cached audio-thread scalars (recomputed only when activeState/sampleRate/laLen changes)
    private var cachedParamState: AudioEffectsState? = null
    private var cachedSampleRateHz: Double = -1.0
    private var cachedLookaheadLength: Int = -1
    private var cachedCeilingLin: Double = BYPASS_SAFETY_CEILING
    private var cachedLimiterAttackCoeff: Double = 0.9
    private var cachedLimiterReleaseCoeff: Double = 0.999
    private var cachedPreampLin: Double = 1.0
    private var cachedOutputLin: Double = 1.0
    private var cachedLeftTrimLin: Double = 1.0
    private var cachedRightTrimLin: Double = 1.0
    private var cachedBalL: Double = 1.0
    private var cachedBalR: Double = 1.0
    private var cachedCompAttackCoeff: Double = 0.99
    private var cachedCompReleaseCoeff: Double = 0.999
    private var cachedRmsWindowCoeff: Double = 0.99
    private var cachedMakeupLin: Double = 1.0
    private var cachedPreDelaySamples: Int = 0
    private var cachedReverbFeedback: Double = 0.78
    private var cachedReverbDamp: Double = 0.4

    // Zero-allocation primitive frame output fields
    private var frameOutL = 0.0
    private var frameOutR = 0.0
    private var ditherState: Long = 0x2545F4914F6CDD1DL

    // Stereo Schroeder / Freeverb delay networks
    private var reverbPreDelayL = DoubleArray(max(2, (48000.0 * 0.25).toInt() + 1))
    private var reverbPreDelayR = DoubleArray(max(2, (48000.0 * 0.25).toInt() + 1))
    private var preDelayIdx = 0
    private var combFiltersL = createCombBank(48000.0, stereoSpread = 0)
    private var combFiltersR = createCombBank(48000.0, stereoSpread = 23)
    private var allpassFiltersL = createAllpassBank(48000.0, stereoSpread = 0)
    private var allpassFiltersR = createAllpassBank(48000.0, stereoSpread = 23)

    fun getDiagnostics(): EffectsDiagnostics {
        val s = latestState
        val stages = buildList {
            if (!s.effectsMasterEnabled) {
                add(if (s.limiterEnabled) "Bypassed (Safety Guard)" else "Bypassed")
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
                if (s.outputGainDb != 0f) add("Output Gain")
                if (s.limiterEnabled) add("Lookahead Limiter")
                if (isEmpty()) add("Unity Pass")
            }
        }
        return EffectsDiagnostics(
            sampleRateHz = diagSampleRateHz,
            channelCount = diagChannelCount,
            encodingLabel = when (diagEncoding) {
                C.ENCODING_PCM_16BIT -> "PCM 16-bit"
                C.ENCODING_PCM_FLOAT -> "PCM 32-bit Float"
                else -> "Unconfigured"
            },
            activeStages = stages,
            peakOutputDb = diagPeakOutputDb,
            limiterGainReductionDb = diagLimiterGrDb
        )
    }

    fun updateState(newState: AudioEffectsState) {
        synchronized(controlLock) {
            latestState = newState
            pendingState.set(newState)
        }
    }

    private fun applyToneCoefficients(s: AudioEffectsState, sr: Double, immediate: Boolean) {
        val bassGain = if (s.effectsMasterEnabled && s.bassBoostEnabled && s.bassBoostStrength.isFinite()) {
            (s.bassBoostStrength.coerceIn(0f, 1f) * 12.0f).toDouble()
        } else {
            0.0
        }
        val trebleGain = if (s.effectsMasterEnabled && s.trebleBoostEnabled && s.trebleBoostStrength.isFinite()) {
            (s.trebleBoostStrength.coerceIn(0f, 1f) * 12.0f).toDouble()
        } else {
            0.0
        }

        val bassFreq = if (s.bassCenterFreqHz.isFinite()) s.bassCenterFreqHz.toDouble() else 85.0
        val trebleFreq = if (s.trebleCenterFreqHz.isFinite()) s.trebleCenterFreqHz.toDouble() else 9500.0
        val rampSamples = max(32, (sr * 0.004).toInt())

        val bassCoeff = BiquadCoefficients.compute(
            filterType = ParametricFilterType.LOW_SHELF,
            frequencyHz = bassFreq,
            gainDb = bassGain,
            qFactor = EqResponseAnalyzer.GLOBAL_SHELF_Q,
            sampleRateHz = sr
        )
        val trebleCoeff = BiquadCoefficients.compute(
            filterType = ParametricFilterType.HIGH_SHELF,
            frequencyHz = trebleFreq,
            gainDb = trebleGain,
            qFactor = EqResponseAnalyzer.GLOBAL_SHELF_Q,
            sampleRateHz = sr
        )
        bassLeft.setCoefficients(bassCoeff, immediate = immediate, rampSamples = rampSamples)
        bassRight.setCoefficients(bassCoeff, immediate = immediate, rampSamples = rampSamples)
        trebleLeft.setCoefficients(trebleCoeff, immediate = immediate, rampSamples = rampSamples)
        trebleRight.setCoefficients(trebleCoeff, immediate = immediate, rampSamples = rampSamples)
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

        val srChanged: Boolean
        val chChanged: Boolean
        synchronized(controlLock) {
            val newSr = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0)
            srChanged = newSr != configuredSampleRateHz
            chChanged = inputAudioFormat.channelCount != configuredChannelCount
            configuredSampleRateHz = newSr
            configuredChannelCount = inputAudioFormat.channelCount
            configuredEncoding = inputAudioFormat.encoding

            diagSampleRateHz = inputAudioFormat.sampleRate
            diagChannelCount = inputAudioFormat.channelCount
            diagEncoding = inputAudioFormat.encoding
            pendingState.set(latestState)
        }

        sampleRateHz = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0)
        lookaheadLength = (sampleRateHz * 0.00133).toInt().coerceIn(16, MAX_LOOKAHEAD_SAMPLES)
        if (srChanged || chChanged) {
            rebuildReverbBuffers(sampleRateHz)
            resetAudioThreadState()
        }
        pendingState.getAndSet(null)?.let { next ->
            activeState = next
            applyToneCoefficients(next, sampleRateHz, immediate = !hasProcessedAudioAfterReset)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        resetAudioThreadState()
        pendingState.getAndSet(null)?.let { next ->
            activeState = next
        }
        applyToneCoefficients(activeState, sampleRateHz, immediate = true)
    }

    override fun onReset() {
        onFlush()
    }

    override fun onQueueEndOfStream() {
        val channels = inputAudioFormat.channelCount
        val encoding = inputAudioFormat.encoding
        if (!hasProcessedAudioAfterReset ||
            !activeState.limiterEnabled ||
            channels !in 1..2 ||
            (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT)
        ) {
            return
        }
        val laLen = lookaheadLength.coerceIn(16, MAX_LOOKAHEAD_SAMPLES)
        val bytesPerFrame = channels * if (encoding == C.ENCODING_PCM_16BIT) 2 else 4
        val outputBuffer = replaceOutputBuffer(laLen * bytesPerFrame)
        val sr = sampleRateHz.coerceAtLeast(8000.0)
        val ceilingLin = if (activeState.effectsMasterEnabled) {
            dbToLinear(finiteOr(activeState.limiterCeilingDb, -0.3)).coerceIn(0.1, 0.999)
        } else {
            BYPASS_SAFETY_CEILING
        }
        val limiterAttackCoeff = exp(-1.0 / max(1.0, laLen * 0.16))
        val limiterReleaseCoeff = exp(-1.0 / (max(0.005, finiteOr(activeState.limiterReleaseMs, 50.0) / 1000.0) * sr))

        for (i in 0 until laLen) {
            applyLookaheadLimiterSample(
                inL = 0.0,
                inR = 0.0,
                laLen = laLen,
                ceilingLin = ceilingLin,
                attackCoeff = limiterAttackCoeff,
                releaseCoeff = limiterReleaseCoeff
            )
            val outL = if (frameOutL.isFinite()) frameOutL.coerceIn(-ceilingLin, ceilingLin) else 0.0
            val outR = if (frameOutR.isFinite()) frameOutR.coerceIn(-ceilingLin, ceilingLin) else 0.0
            if (encoding == C.ENCODING_PCM_16BIT) {
                outputBuffer.putShort(floatToPcm16Dithered(outL))
                if (channels == 2) outputBuffer.putShort(floatToPcm16Dithered(outR))
            } else {
                outputBuffer.putFloat(outL.toFloat())
                if (channels == 2) outputBuffer.putFloat(outR.toFloat())
            }
        }
        hasProcessedAudioAfterReset = false
        outputBuffer.flip()
    }

    private fun resetAudioThreadState() {
        hasProcessedAudioAfterReset = false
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
        lookaheadBufL.fill(0.0)
        lookaheadBufR.fill(0.0)
        dequeSampleIds.fill(0L)
        dequePeakValues.fill(0.0)
        lookaheadIdx = 0
        lookaheadSampleCounter = 0L
        dequeHead = 0
        dequeSize = 0
        diagPeakOutputDb = -120f
        diagLimiterGrDb = 0f
        reverbPreDelayL.fill(0.0)
        reverbPreDelayR.fill(0.0)
        preDelayIdx = 0
        combFiltersL.forEach { it.clear() }
        combFiltersR.forEach { it.clear() }
        allpassFiltersL.forEach { it.clear() }
        allpassFiltersR.forEach { it.clear() }
    }

    private fun rebuildReverbBuffers(sr: Double) {
        val maxPreDelaySamples = max(2, (sr * 0.25).toInt() + 1)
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

        pendingState.getAndSet(null)?.let { next ->
            activeState = next
            applyToneCoefficients(next, sampleRateHz, immediate = !hasProcessedAudioAfterReset)
        }

        val s = activeState
        val sr = sampleRateHz.coerceAtLeast(8000.0)
        val laLen = lookaheadLength.coerceIn(16, MAX_LOOKAHEAD_SAMPLES)
        val limiterActive = s.limiterEnabled

        if (!s.effectsMasterEnabled && !limiterActive) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            diagLimiterGrDb = 0f
            hasProcessedAudioAfterReset = true
            return
        }

        ensureCachedAudioParams(s, sr, laLen)
        val ceilingLin = cachedCeilingLin
        val limiterAttackCoeff = cachedLimiterAttackCoeff
        val limiterReleaseCoeff = cachedLimiterReleaseCoeff
        val preampLin = cachedPreampLin
        val outputLin = cachedOutputLin
        val leftTrimLin = cachedLeftTrimLin
        val rightTrimLin = cachedRightTrimLin
        val balL = cachedBalL
        val balR = cachedBalR
        val attackCoeff = cachedCompAttackCoeff
        val releaseCoeff = cachedCompReleaseCoeff
        val rmsWindowCoeff = cachedRmsWindowCoeff
        val makeupLin = cachedMakeupLin
        val preDelaySamples = cachedPreDelaySamples
        val feedback = cachedReverbFeedback
        val damp = cachedReverbDamp

        var outPeak = 0.0
        var minLimiterGain = 1.0

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frames = remaining / (2 * channels)
                for (i in 0 until frames) {
                    val rawL = inputBuffer.short.toDouble() / 32768.0
                    val rawR = if (channels == 2) inputBuffer.short.toDouble() / 32768.0 else rawL

                    if (s.effectsMasterEnabled) {
                        processEffectsPreLimiter(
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
                            reverbDamp = damp
                        )
                    } else {
                        frameOutL = if (rawL.isFinite()) rawL else 0.0
                        frameOutR = if (rawR.isFinite()) rawR else 0.0
                    }

                    if (limiterActive) {
                        applyLookaheadLimiterSample(
                            inL = frameOutL,
                            inR = frameOutR,
                            laLen = laLen,
                            ceilingLin = ceilingLin,
                            attackCoeff = limiterAttackCoeff,
                            releaseCoeff = limiterReleaseCoeff
                        )
                        if (limiterGain < minLimiterGain) minLimiterGain = limiterGain
                    }

                    val outL = if (frameOutL.isFinite()) frameOutL else 0.0
                    val outR = if (frameOutR.isFinite()) frameOutR else 0.0
                    outPeak = max(outPeak, abs(outL))
                    if (channels == 2) outPeak = max(outPeak, abs(outR))

                    outputBuffer.putShort(floatToPcm16Dithered(outL))
                    if (channels == 2) {
                        outputBuffer.putShort(floatToPcm16Dithered(outR))
                    }
                }
            }

            C.ENCODING_PCM_FLOAT -> {
                val frames = remaining / (4 * channels)
                for (i in 0 until frames) {
                    val rawL = inputBuffer.float.toDouble()
                    val rawR = if (channels == 2) inputBuffer.float.toDouble() else rawL
                    val safeInL = if (rawL.isFinite()) rawL else 0.0
                    val safeInR = if (rawR.isFinite()) rawR else 0.0

                    if (s.effectsMasterEnabled) {
                        processEffectsPreLimiter(
                            inL = safeInL,
                            inR = safeInR,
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
                            reverbDamp = damp
                        )
                    } else {
                        frameOutL = safeInL
                        frameOutR = safeInR
                    }

                    if (limiterActive) {
                        applyLookaheadLimiterSample(
                            inL = frameOutL,
                            inR = frameOutR,
                            laLen = laLen,
                            ceilingLin = ceilingLin,
                            attackCoeff = limiterAttackCoeff,
                            releaseCoeff = limiterReleaseCoeff
                        )
                        if (limiterGain < minLimiterGain) minLimiterGain = limiterGain
                    }

                    val outL = if (frameOutL.isFinite()) frameOutL else 0.0
                    val outR = if (frameOutR.isFinite()) frameOutR else 0.0
                    val finalL = if (limiterActive) outL.coerceIn(-ceilingLin, ceilingLin) else outL
                    val finalR = if (limiterActive) outR.coerceIn(-ceilingLin, ceilingLin) else outR

                    outPeak = max(outPeak, abs(finalL))
                    if (channels == 2) outPeak = max(outPeak, abs(finalR))

                    outputBuffer.putFloat(finalL.toFloat())
                    if (channels == 2) {
                        outputBuffer.putFloat(finalR.toFloat())
                    }
                }
            }

            else -> outputBuffer.put(inputBuffer)
        }

        diagPeakOutputDb = if (outPeak > 1e-6) {
            (20.0 * log10(outPeak)).toFloat().coerceIn(-120f, 36f)
        } else {
            -120f
        }
        diagLimiterGrDb = if (minLimiterGain < 0.9999) {
            (-20.0 * log10(max(1e-9, minLimiterGain))).toFloat()
        } else {
            0f
        }

        hasProcessedAudioAfterReset = true
        outputBuffer.flip()
    }

    /**
     * Exposed as internal for deterministic unit testing of the DSP pipeline without ExoPlayer buffers.
     */
    internal fun processStereoFrameForTest(
        inL: Double,
        inR: Double,
        sampleRate: Double = 48000.0
    ): Pair<Double, Double> = synchronized(controlLock) {
        val sr = sampleRate.coerceAtLeast(8000.0)
        if (sr != sampleRateHz) {
            sampleRateHz = sr
            lookaheadLength = (sr * 0.00133).toInt().coerceIn(16, MAX_LOOKAHEAD_SAMPLES)
            rebuildReverbBuffers(sr)
            applyToneCoefficients(latestState, sr, immediate = true)
        }
        pendingState.getAndSet(null)?.let { next ->
            activeState = next
            applyToneCoefficients(next, sr, immediate = true)
        } ?: run {
            activeState = latestState
            applyToneCoefficients(activeState, sr, immediate = true)
        }

        val s = activeState
        if (!s.effectsMasterEnabled) return@synchronized inL to inR

        val preampLin = dbToLinear(finiteOr(s.preampDb, 0.0))
        val outputLin = dbToLinear(finiteOr(s.outputGainDb, 0.0))
        val leftTrimLin = dbToLinear(finiteOr(s.leftChannelGainDb, 0.0))
        val rightTrimLin = dbToLinear(finiteOr(s.rightChannelGainDb, 0.0))
        val stereoBal = finiteOr(s.stereoBalance, 0.0).coerceIn(-1.0, 1.0)
        val balL = min(1.0, 1.0 - stereoBal)
        val balR = min(1.0, 1.0 + stereoBal)
        val attackCoeff = exp(-1.0 / (max(0.0005, finiteOr(s.compressorAttackMs, 10.0) / 1000.0) * sr))
        val releaseCoeff = exp(-1.0 / (max(0.01, finiteOr(s.compressorReleaseMs, 150.0) / 1000.0) * sr))
        val rmsWindowCoeff = exp(-1.0 / (0.012 * sr))
        val makeupLin = dbToLinear(finiteOr(s.compressorMakeupGainDb, 0.0))
        val preDelaySamples = ((finiteOr(s.reverbPreDelayMs, 14.0) / 1000.0) * sr).toInt()
            .coerceIn(0, reverbPreDelayL.size - 1)
        val feedback = (0.68 +
            finiteOr(s.reverbRoomSize, 0.45).coerceIn(0.0, 1.0) * 0.24 +
            (finiteOr(s.reverbDecaySeconds, 1.4).coerceIn(0.1, 10.0) / 6.0) * 0.06
            ).coerceIn(0.45, 0.96)
        val damp = finiteOr(s.reverbDamping, 0.4).coerceIn(0.05, 0.92)

        processEffectsPreLimiter(
            inL = inL,
            inR = inR,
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
            reverbDamp = damp
        )

        if (s.limiterEnabled) {
            val ceilingLin = dbToLinear(finiteOr(s.limiterCeilingDb, -0.3)).coerceIn(0.1, 0.999)
            val limiterRelease = exp(-1.0 / (max(0.005, finiteOr(s.limiterReleaseMs, 50.0) / 1000.0) * sr))
            val peak = max(abs(frameOutL), abs(frameOutR))
            val targetGain = if (peak > ceilingLin) ceilingLin / peak else 1.0
            limiterGain = if (targetGain < limiterGain) {
                targetGain
            } else {
                limiterRelease * limiterGain + (1.0 - limiterRelease) * targetGain
            }
            frameOutL = (frameOutL * limiterGain).coerceIn(-ceilingLin, ceilingLin)
            frameOutR = (frameOutR * limiterGain).coerceIn(-ceilingLin, ceilingLin)
        }

        return@synchronized frameOutL to frameOutR
    }

    private fun processEffectsPreLimiter(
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
        reverbDamp: Double
    ) {
        // 1. Preamp
        var l = (if (inL.isFinite()) inL else 0.0) * preampLin
        var r = (if (inR.isFinite()) inR else 0.0) * preampLin

        // 2. Bass & Treble Shelves (stepped smoothly during ramps, skipped once flat/bypassed)
        if (!bassLeft.isBypassed) l = bassLeft.processSample(l)
        if (!bassRight.isBypassed) r = bassRight.processSample(r)
        if (!trebleLeft.isBypassed) l = trebleLeft.processSample(l)
        if (!trebleRight.isBypassed) r = trebleRight.processSample(r)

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
            val width = finiteOr(s.stereoWidth, 1.0).coerceIn(0.0, 2.5)
            val mid = 0.5 * (l + r)
            val side = 0.5 * (l - r) * width
            l = mid + side
            r = mid - side
        }

        // 5. Headphone Crossfeed (low-passed cross-channel bleed)
        if (s.crossfeedEnabled && s.crossfeedAmount.isFinite() && s.crossfeedAmount > 0f) {
            val amt = s.crossfeedAmount.toDouble().coerceIn(0.0, 1.0) * 0.35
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
            val thresholdDb = finiteOr(s.compressorThresholdDb, -18.0).coerceIn(-60.0, 0.0)
            val ratio = finiteOr(s.compressorRatio, 3.0).coerceIn(1.0, 20.0)
            val kneeDb = finiteOr(s.compressorKneeDb, 6.0).coerceIn(0.0, 40.0)

            val levelL = if (s.compressorDetectorMode == CompressorDetectorMode.RMS) {
                compRmsSqLeft = rmsWindowCoeff * compRmsSqLeft + (1.0 - rmsWindowCoeff) * (l * l)
                sqrt(max(0.0, compRmsSqLeft))
            } else {
                abs(l)
            }
            val levelR = if (s.compressorDetectorMode == CompressorDetectorMode.RMS) {
                compRmsSqRight = rmsWindowCoeff * compRmsSqRight + (1.0 - rmsWindowCoeff) * (r * r)
                sqrt(max(0.0, compRmsSqRight))
            } else {
                abs(r)
            }

            if (s.compressorStereoLinked) {
                val peak = max(levelL, levelR)
                val c = if (peak > compEnvLeft) attackCoeff else releaseCoeff
                compEnvLeft = c * compEnvLeft + (1.0 - c) * peak
                val gain = computeCompressorGain(
                    envLinear = compEnvLeft,
                    thresholdDb = thresholdDb,
                    ratio = ratio,
                    kneeDb = kneeDb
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
                    thresholdDb = thresholdDb,
                    ratio = ratio,
                    kneeDb = kneeDb
                ) * makeupLin
                val gainR = computeCompressorGain(
                    envLinear = compEnvRight,
                    thresholdDb = thresholdDb,
                    ratio = ratio,
                    kneeDb = kneeDb
                ) * makeupLin
                l *= gainL
                r *= gainR
            }
        }

        // 8. Stereo Algorithmic Reverb (Pre-delay write-first + Parallel Damped Combs + Series Allpasses)
        if (s.reverbEnabled && s.reverbWetMix.isFinite() && s.reverbWetMix > 0f) {
            val len = reverbPreDelayL.size
            reverbPreDelayL[preDelayIdx] = l
            reverbPreDelayR[preDelayIdx] = r
            val readIdx = (preDelayIdx - preDelaySamples + len) % len
            val delayedL = reverbPreDelayL[readIdx]
            val delayedR = reverbPreDelayR[readIdx]
            preDelayIdx = (preDelayIdx + 1) % len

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

            val dry = finiteOr(s.reverbDryLevel, 0.9).coerceIn(0.0, 1.5)
            val wet = finiteOr(s.reverbWetMix, 0.25).coerceIn(0.0, 1.0) * 0.35
            l = l * dry + wetL * wet
            r = r * dry + wetR * wet
        }

        // 9. Output Gain BEFORE Limiter so limiter ceiling is strictly honored
        l *= outputLin
        r *= outputLin

        frameOutL = if (l.isFinite()) l else 0.0
        frameOutR = if (r.isFinite()) r else 0.0
    }

    private fun ensureCachedAudioParams(s: AudioEffectsState, sr: Double, laLen: Int) {
        if (s === cachedParamState && sr == cachedSampleRateHz && laLen == cachedLookaheadLength) {
            return
        }
        cachedParamState = s
        cachedSampleRateHz = sr
        cachedLookaheadLength = laLen

        cachedCeilingLin = if (s.effectsMasterEnabled) {
            dbToLinear(finiteOr(s.limiterCeilingDb, -0.3)).coerceIn(0.1, 0.999)
        } else {
            BYPASS_SAFETY_CEILING
        }
        cachedLimiterAttackCoeff = exp(-1.0 / max(1.0, laLen * 0.16))
        cachedLimiterReleaseCoeff = exp(-1.0 / (max(0.005, finiteOr(s.limiterReleaseMs, 50.0) / 1000.0) * sr))

        cachedPreampLin = dbToLinear(finiteOr(s.preampDb, 0.0))
        cachedOutputLin = dbToLinear(finiteOr(s.outputGainDb, 0.0))
        cachedLeftTrimLin = dbToLinear(finiteOr(s.leftChannelGainDb, 0.0))
        cachedRightTrimLin = dbToLinear(finiteOr(s.rightChannelGainDb, 0.0))

        val stereoBal = finiteOr(s.stereoBalance, 0.0).coerceIn(-1.0, 1.0)
        cachedBalL = min(1.0, 1.0 - stereoBal)
        cachedBalR = min(1.0, 1.0 + stereoBal)

        cachedCompAttackCoeff = exp(-1.0 / (max(0.0005, finiteOr(s.compressorAttackMs, 10.0) / 1000.0) * sr))
        cachedCompReleaseCoeff = exp(-1.0 / (max(0.01, finiteOr(s.compressorReleaseMs, 150.0) / 1000.0) * sr))
        cachedRmsWindowCoeff = exp(-1.0 / (0.012 * sr))
        cachedMakeupLin = dbToLinear(finiteOr(s.compressorMakeupGainDb, 0.0))

        cachedPreDelaySamples = if (reverbPreDelayL.isNotEmpty()) {
            ((finiteOr(s.reverbPreDelayMs, 14.0) / 1000.0) * sr).toInt()
                .coerceIn(0, reverbPreDelayL.size - 1)
        } else {
            0
        }
        cachedReverbFeedback = (0.68 +
            finiteOr(s.reverbRoomSize, 0.45).coerceIn(0.0, 1.0) * 0.24 +
            (finiteOr(s.reverbDecaySeconds, 1.4).coerceIn(0.1, 10.0) / 6.0) * 0.06
            ).coerceIn(0.45, 0.96)
        cachedReverbDamp = finiteOr(s.reverbDamping, 0.4).coerceIn(0.05, 0.92)
    }

    private fun applyLookaheadLimiterSample(
        inL: Double,
        inR: Double,
        laLen: Int,
        ceilingLin: Double,
        attackCoeff: Double,
        releaseCoeff: Double
    ) {
        val sampleId = lookaheadSampleCounter++
        val delayedL = lookaheadBufL[lookaheadIdx]
        val delayedR = lookaheadBufR[lookaheadIdx]

        lookaheadBufL[lookaheadIdx] = inL
        lookaheadBufR[lookaheadIdx] = inR
        val inPeak = max(abs(inL), abs(inR))
        lookaheadIdx = (lookaheadIdx + 1) % laLen

        val oldestValidId = sampleId - laLen.toLong() + 1L
        while (dequeSize > 0 && dequeSampleIds[dequeHead] < oldestValidId) {
            dequeHead = (dequeHead + 1) % MAX_LOOKAHEAD_SAMPLES
            dequeSize--
        }
        while (dequeSize > 0) {
            val tailSlot = (dequeHead + dequeSize - 1) % MAX_LOOKAHEAD_SAMPLES
            if (dequePeakValues[tailSlot] <= inPeak) {
                dequeSize--
            } else {
                break
            }
        }
        if (dequeSize < MAX_LOOKAHEAD_SAMPLES) {
            val insertSlot = (dequeHead + dequeSize) % MAX_LOOKAHEAD_SAMPLES
            dequeSampleIds[insertSlot] = sampleId
            dequePeakValues[insertSlot] = inPeak
            dequeSize++
        }
        val windowMax = if (dequeSize > 0) dequePeakValues[dequeHead] else inPeak

        val targetGain = if (windowMax > ceilingLin) ceilingLin / windowMax else 1.0
        limiterGain = if (targetGain < limiterGain) {
            attackCoeff * limiterGain + (1.0 - attackCoeff) * targetGain
        } else {
            releaseCoeff * limiterGain + (1.0 - releaseCoeff) * targetGain
        }

        val delayedPeak = max(abs(delayedL), abs(delayedR))
        if (delayedPeak * limiterGain > ceilingLin && delayedPeak > 1e-12) {
            limiterGain = ceilingLin / delayedPeak
        }

        frameOutL = delayedL * limiterGain
        frameOutR = delayedR * limiterGain
    }

    private fun computeCompressorGain(
        envLinear: Double,
        thresholdDb: Double,
        ratio: Double,
        kneeDb: Double
    ): Double {
        if (!envLinear.isFinite() || envLinear <= 1e-9 || ratio <= 1.001) return 1.0
        val inputDb = 20.0 * log10(envLinear)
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

    private fun finiteOr(value: Float, fallback: Double): Double =
        if (value.isFinite()) value.toDouble() else fallback

    private fun dbToLinear(db: Double): Double {
        if (!db.isFinite()) return 1.0
        val clamped = db.coerceIn(-60.0, 36.0)
        val lin = 10.0.pow(clamped / 20.0)
        return if (lin.isFinite()) lin else 1.0
    }

    private fun nextUnitRandom(): Double {
        var x = ditherState
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        ditherState = x
        return ((x ushr 11).toDouble()) / 9007199254740992.0
    }

    private fun floatToPcm16Dithered(sample: Double): Short {
        val dither = (nextUnitRandom() - nextUnitRandom()) / 32768.0
        val clamped = (sample + dither).coerceIn(-1.0, 1.0)
        return (clamped * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
    }

    private class CombFilter(size: Int) {
        private val buffer = DoubleArray(max(1, size))
        private var idx = 0
        private var filterStore = 0.0

        fun process(input: Double, feedback: Double, damp: Double): Double {
            val output = buffer[idx]
            filterStore = output * (1.0 - damp) + filterStore * damp
            if (abs(filterStore) < 1e-24) filterStore = 0.0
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
