package com.auralis.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricFilterType
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Real-time Media3 [AudioProcessor] performing stereo 64-bit Direct Form I biquad IIR filtering
 * for both Graphic EQ and Parametric EQ topologies, plus global Preamp, ReplayGain, and
 * Bass/Treble shelves.
 *
 * Key DSP guarantees:
 * - Lock-free wait-free parameter delivery to the audio thread (`AtomicReference`).
 * - Persistent per-band filter slots preserving active IIR state across live slider/toggle edits.
 * - Sample-accurate coefficient & preamp smoothing when audio is actively streaming (zero clicks).
 * - Full 32-bit float inter-stage headroom in `PCM_FLOAT` and zero-delay lookahead adaptive headroom
 *   plus 1-LSB TPDF dithering in `PCM_16BIT` so EQ boosts never hard-clip.
 */
@OptIn(UnstableApi::class)
class AuralisEqAudioProcessor : BaseAudioProcessor() {

    data class EqDiagnostics(
        val sampleRateHz: Int = 48000,
        val channelCount: Int = 2,
        val encodingLabel: String = "Unconfigured",
        val activeLeftFilterCount: Int = 0,
        val activeRightFilterCount: Int = 0,
        val eqPreampDb: Float = 0f,
        val replayGainDb: Float = 0f,
        val peakOutputDb: Float = -120f,
        val headroomGainReductionDb: Float = 0f
    )

    private data class EqControlSnapshot(
        val state: EqualizerState,
        val replayGainDb: Float,
        val preampLinear: Double,
        val activeLeftCount: Int,
        val activeRightCount: Int
    )

    private class ParametricFilterSlot {
        var boundBandId: String? = null
        val left = BiquadFilterNode()
        val right = BiquadFilterNode()

        fun resetState() {
            left.resetState()
            right.resetState()
        }

        fun setUnity(immediate: Boolean, rampSamples: Int) {
            left.setCoefficients(BiquadCoefficients.UNITY, immediate = immediate, rampSamples = rampSamples)
            right.setCoefficients(BiquadCoefficients.UNITY, immediate = immediate, rampSamples = rampSamples)
        }
    }

    companion object {
        private const val MAX_GRAPHIC_SLOTS = 16
        private const val MAX_PARAMETRIC_SLOTS = 16
        private const val PCM16_SAFETY_CEILING = 0.9885 // -0.1 dBFS
        private const val PCM16_LOOKAHEAD_FRAMES = 32
        private const val MIN_SLOPE_EXP_DENOM = 1e-12
    }

    private val controlLock = Any()
    private var requestedState: EqualizerState = EqualizerState()
    private var requestedReplayGainDb: Float = 0f
    private var configuredSampleRateHz: Double = 48000.0
    private var configuredChannelCount: Int = 2
    private var configuredEncoding: Int = C.ENCODING_PCM_FLOAT

    private val pendingSnapshot = AtomicReference<EqControlSnapshot?>(null)

    @Volatile
    private var diagSampleRateHz: Int = 48000

    @Volatile
    private var diagChannelCount: Int = 2

    @Volatile
    private var diagEncoding: Int = C.ENCODING_PCM_FLOAT

    @Volatile
    private var diagActiveLeftCount: Int = 0

    @Volatile
    private var diagActiveRightCount: Int = 0

    @Volatile
    private var diagEqPreampDb: Float = 0f

    @Volatile
    private var diagReplayGainDb: Float = 0f

    @Volatile
    private var diagPeakOutputDb: Float = -120f

    @Volatile
    private var diagHeadroomGrDb: Float = 0f

    // Audio-thread-owned state (never mutated concurrently during queueInput)
    private var activeSnapshot = EqControlSnapshot(
        state = EqualizerState(),
        replayGainDb = 0f,
        preampLinear = 1.0,
        activeLeftCount = 0,
        activeRightCount = 0
    )
    private var audioSampleRateHz: Double = 48000.0
    private var hasProcessedAudioAfterReset: Boolean = false

    private var currentPreampLinear: Double = 1.0
    private var targetPreampLinear: Double = 1.0
    private var preampStepLinear: Double = 0.0
    private var preampRampRemaining: Int = 0

    private val bassLeft = BiquadFilterNode()
    private val bassRight = BiquadFilterNode()
    private val trebleLeft = BiquadFilterNode()
    private val trebleRight = BiquadFilterNode()
    private val graphicLeft = Array(MAX_GRAPHIC_SLOTS) { BiquadFilterNode() }
    private val graphicRight = Array(MAX_GRAPHIC_SLOTS) { BiquadFilterNode() }
    private val parametricSlots = Array(MAX_PARAMETRIC_SLOTS) { ParametricFilterSlot() }

    // Reusable PCM_16BIT scratch buffers (allocated only on size growth)
    private var scratchL = DoubleArray(2048)
    private var scratchR = DoubleArray(2048)
    private var adaptiveHeadroomGain: Double = 1.0
    private var ditherState: Long = 0x5DEECE66DL

    fun getDiagnostics(): EqDiagnostics = EqDiagnostics(
        sampleRateHz = diagSampleRateHz,
        channelCount = diagChannelCount,
        encodingLabel = when (diagEncoding) {
            C.ENCODING_PCM_16BIT -> "PCM 16-bit"
            C.ENCODING_PCM_FLOAT -> "PCM 32-bit Float"
            else -> "Unconfigured"
        },
        activeLeftFilterCount = diagActiveLeftCount,
        activeRightFilterCount = diagActiveRightCount,
        eqPreampDb = diagEqPreampDb,
        replayGainDb = diagReplayGainDb,
        peakOutputDb = diagPeakOutputDb,
        headroomGainReductionDb = diagHeadroomGrDb
    )

    fun updateState(state: EqualizerState) {
        synchronized(controlLock) {
            requestedState = state
            publishSnapshotLocked()
        }
    }

    fun setReplayGainDb(gainDb: Float) {
        val safeDb = if (gainDb.isFinite()) gainDb.coerceIn(-18f, 12f) else 0f
        synchronized(controlLock) {
            requestedReplayGainDb = safeDb
            publishSnapshotLocked()
        }
    }

    fun updateReplayGainDb(gainDb: Float) = setReplayGainDb(gainDb)

    private fun publishSnapshotLocked() {
        val state = requestedState
        val eqDb = if (state.enabled && state.preampDb.isFinite()) {
            state.preampDb.toDouble().coerceIn(-24.0, 24.0)
        } else {
            0.0
        }
        val rgDb = requestedReplayGainDb.toDouble().coerceIn(-18.0, 12.0)
        val preampLin = 10.0.pow((eqDb + rgDb) / 20.0)

        val sr = configuredSampleRateHz.coerceAtLeast(8000.0)
        val leftCount = countActiveChannelFilters(state, EqChannelAssignment.LEFT_ONLY, sr)
        val rightCount = countActiveChannelFilters(state, EqChannelAssignment.RIGHT_ONLY, sr)

        diagActiveLeftCount = leftCount
        diagActiveRightCount = rightCount
        diagEqPreampDb = if (state.enabled && state.preampDb.isFinite()) state.preampDb else 0f
        diagReplayGainDb = requestedReplayGainDb

        pendingSnapshot.set(
            EqControlSnapshot(
                state = state,
                replayGainDb = requestedReplayGainDb,
                preampLinear = if (preampLin.isFinite()) preampLin else 1.0,
                activeLeftCount = leftCount,
                activeRightCount = rightCount
            )
        )
    }

    private fun countActiveChannelFilters(
        state: EqualizerState,
        channel: EqChannelAssignment,
        sampleRateHz: Double
    ): Int {
        if (!state.enabled || !sampleRateHz.isFinite() || sampleRateHz <= 0.0) return 0
        var count = 0
        if (state.bassDb.isFinite() && abs(state.bassDb) > 1e-4f) count++
        if (state.trebleDb.isFinite() && abs(state.trebleDb) > 1e-4f) count++
        when (state.topology) {
            EqualizerTopology.GRAPHIC -> {
                for (band in state.graphicBands) {
                    if (band.enabled && band.gainDb.isFinite() && abs(band.gainDb) > 1e-4f) {
                        count++
                    }
                }
            }
            EqualizerTopology.PARAMETRIC -> {
                for (band in state.parametricBands) {
                    if (!band.enabled) continue
                    val applies = state.stereoLinkEnabled ||
                        band.channel == EqChannelAssignment.STEREO_LINKED ||
                        band.channel == channel
                    if (applies) count++
                }
            }
        }
        return count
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
            val newSr = inputAudioFormat.sampleRate.toDouble()
            srChanged = newSr != configuredSampleRateHz
            chChanged = inputAudioFormat.channelCount != configuredChannelCount
            configuredSampleRateHz = newSr
            configuredChannelCount = inputAudioFormat.channelCount
            configuredEncoding = inputAudioFormat.encoding

            diagSampleRateHz = inputAudioFormat.sampleRate
            diagChannelCount = inputAudioFormat.channelCount
            diagEncoding = inputAudioFormat.encoding
            publishSnapshotLocked()
        }

        audioSampleRateHz = inputAudioFormat.sampleRate.toDouble()
        if (srChanged || chChanged) {
            resetAudioThreadFilters()
        }
        pendingSnapshot.getAndSet(null)?.let { snap ->
            applyAudioThreadSnapshot(snap, immediate = !hasProcessedAudioAfterReset)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        resetAudioThreadFilters()
        val snap = pendingSnapshot.getAndSet(null) ?: activeSnapshot
        applyAudioThreadSnapshot(snap, immediate = true)
    }

    override fun onReset() {
        resetAudioThreadFilters()
        for (slot in parametricSlots) {
            slot.boundBandId = null
        }
        val snap = pendingSnapshot.getAndSet(null) ?: activeSnapshot
        applyAudioThreadSnapshot(snap, immediate = true)
    }

    private fun resetAudioThreadFilters() {
        hasProcessedAudioAfterReset = false
        adaptiveHeadroomGain = 1.0
        diagPeakOutputDb = -120f
        diagHeadroomGrDb = 0f
        bassLeft.resetState()
        bassRight.resetState()
        trebleLeft.resetState()
        trebleRight.resetState()
        for (i in 0 until MAX_GRAPHIC_SLOTS) {
            graphicLeft[i].resetState()
            graphicRight[i].resetState()
        }
        for (slot in parametricSlots) {
            slot.resetState()
        }
    }

    private fun applyAudioThreadSnapshot(snapshot: EqControlSnapshot, immediate: Boolean) {
        activeSnapshot = snapshot
        val sr = audioSampleRateHz.coerceAtLeast(8000.0)
        val rampSamples = max(32, (sr * 0.004).toInt()) // ~4 ms smooth glide

        if (immediate) {
            currentPreampLinear = snapshot.preampLinear
            targetPreampLinear = snapshot.preampLinear
            preampStepLinear = 0.0
            preampRampRemaining = 0
        } else if (targetPreampLinear != snapshot.preampLinear) {
            targetPreampLinear = snapshot.preampLinear
            preampStepLinear = (targetPreampLinear - currentPreampLinear) / rampSamples
            preampRampRemaining = rampSamples
        }

        val state = snapshot.state
        val bassCoeff = if (state.enabled && state.bassDb.isFinite() && abs(state.bassDb) > 1e-4f) {
            BiquadCoefficients.compute(
                filterType = ParametricFilterType.LOW_SHELF,
                frequencyHz = EqResponseAnalyzer.GLOBAL_BASS_FREQ_HZ,
                gainDb = state.bassDb.toDouble(),
                qFactor = EqResponseAnalyzer.GLOBAL_SHELF_Q,
                sampleRateHz = sr
            )
        } else {
            BiquadCoefficients.UNITY
        }
        bassLeft.setCoefficients(bassCoeff, immediate = immediate, rampSamples = rampSamples)
        bassRight.setCoefficients(bassCoeff, immediate = immediate, rampSamples = rampSamples)

        val trebleCoeff = if (state.enabled && state.trebleDb.isFinite() && abs(state.trebleDb) > 1e-4f) {
            BiquadCoefficients.compute(
                filterType = ParametricFilterType.HIGH_SHELF,
                frequencyHz = EqResponseAnalyzer.GLOBAL_TREBLE_FREQ_HZ,
                gainDb = state.trebleDb.toDouble(),
                qFactor = EqResponseAnalyzer.GLOBAL_SHELF_Q,
                sampleRateHz = sr
            )
        } else {
            BiquadCoefficients.UNITY
        }
        trebleLeft.setCoefficients(trebleCoeff, immediate = immediate, rampSamples = rampSamples)
        trebleRight.setCoefficients(trebleCoeff, immediate = immediate, rampSamples = rampSamples)

        // Graphic EQ persistent slots (0..MAX_GRAPHIC_SLOTS-1)
        val graphicActive = state.enabled && state.topology == EqualizerTopology.GRAPHIC
        for (slotIdx in 0 until MAX_GRAPHIC_SLOTS) {
            var coeff = BiquadCoefficients.UNITY
            if (graphicActive && slotIdx < state.graphicBands.size) {
                val band = state.graphicBands[slotIdx]
                if (band.enabled && band.gainDb.isFinite() && abs(band.gainDb) > 1e-4f) {
                    val freq = band.centerFrequencyHz.toDouble()
                    coeff = BiquadCoefficients.compute(
                        filterType = ParametricFilterType.PEAKING,
                        frequencyHz = freq,
                        gainDb = band.gainDb.toDouble(),
                        qFactor = EqResponseAnalyzer.computeGraphicEqQ(freq, sr),
                        sampleRateHz = sr
                    )
                }
            }
            graphicLeft[slotIdx].setCoefficients(coeff, immediate = immediate, rampSamples = rampSamples)
            graphicRight[slotIdx].setCoefficients(coeff, immediate = immediate, rampSamples = rampSamples)
        }

        // Parametric EQ persistent keyed slots (zero allocation using bitmask)
        var usedSlotMask = 0
        val paramActive = state.enabled && state.topology == EqualizerTopology.PARAMETRIC
        if (paramActive) {
            val bands = state.parametricBands
            for (bIdx in bands.indices) {
                val band = bands[bIdx]
                if (!band.enabled) continue

                var slotIndex = -1
                for (sIdx in 0 until MAX_PARAMETRIC_SLOTS) {
                    if (parametricSlots[sIdx].boundBandId == band.id) {
                        slotIndex = sIdx
                        break
                    }
                }
                if (slotIndex < 0) {
                    // Find an unassigned slot, or a bypassed slot
                    for (sIdx in 0 until MAX_PARAMETRIC_SLOTS) {
                        val slot = parametricSlots[sIdx]
                        if (slot.boundBandId == null || (slot.left.isBypassed && slot.right.isBypassed)) {
                            slotIndex = sIdx
                            break
                        }
                    }
                }
                if (slotIndex < 0) continue

                usedSlotMask = usedSlotMask or (1 shl slotIndex)
                val slot = parametricSlots[slotIndex]
                if (slot.boundBandId != band.id) {
                    slot.resetState()
                    slot.boundBandId = band.id
                }

                val coeff = BiquadCoefficients.compute(
                    filterType = band.filterType,
                    frequencyHz = band.frequencyHz.toDouble(),
                    gainDb = band.gainDb.toDouble(),
                    qFactor = band.qFactor.toDouble(),
                    sampleRateHz = sr
                )
                val applyLeft = state.stereoLinkEnabled ||
                    band.channel == EqChannelAssignment.STEREO_LINKED ||
                    band.channel == EqChannelAssignment.LEFT_ONLY
                val applyRight = state.stereoLinkEnabled ||
                    band.channel == EqChannelAssignment.STEREO_LINKED ||
                    band.channel == EqChannelAssignment.RIGHT_ONLY

                slot.left.setCoefficients(
                    if (applyLeft) coeff else BiquadCoefficients.UNITY,
                    immediate = immediate,
                    rampSamples = rampSamples
                )
                slot.right.setCoefficients(
                    if (applyRight) coeff else BiquadCoefficients.UNITY,
                    immediate = immediate,
                    rampSamples = rampSamples
                )
            }
        }

        // Smoothly ramp any removed/disabled/inactive parametric slots to UNITY
        for (sIdx in 0 until MAX_PARAMETRIC_SLOTS) {
            if ((usedSlotMask and (1 shl sIdx)) == 0) {
                val slot = parametricSlots[sIdx]
                if (slot.boundBandId != null) {
                    slot.setUnity(immediate = immediate, rampSamples = rampSamples)
                    if (slot.left.isBypassed && slot.right.isBypassed) {
                        slot.boundBandId = null
                    }
                }
            }
        }
    }

    private fun areAllFiltersBypassed(): Boolean {
        if (!bassLeft.isBypassed || !bassRight.isBypassed) return false
        if (!trebleLeft.isBypassed || !trebleRight.isBypassed) return false
        for (i in 0 until MAX_GRAPHIC_SLOTS) {
            if (!graphicLeft[i].isBypassed || !graphicRight[i].isBypassed) return false
        }
        for (i in 0 until MAX_PARAMETRIC_SLOTS) {
            val slot = parametricSlots[i]
            if (!slot.left.isBypassed || !slot.right.isBypassed) return false
        }
        return true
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

        pendingSnapshot.getAndSet(null)?.let { snap ->
            applyAudioThreadSnapshot(snap, immediate = !hasProcessedAudioAfterReset)
        }

        val allBypassed = areAllFiltersBypassed()
        if (allBypassed &&
            preampRampRemaining == 0 &&
            abs(currentPreampLinear - 1.0) < 1e-9 &&
            adaptiveHeadroomGain >= 0.99999
        ) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            hasProcessedAudioAfterReset = true
            return
        }

        val sr = audioSampleRateHz.coerceAtLeast(8000.0)
        var maxPeak = 0.0

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frames = remaining / (2 * channels)
                if (frames <= 0) {
                    outputBuffer.put(inputBuffer)
                    outputBuffer.flip()
                    return
                }
                ensureScratchCapacity(frames)

                for (i in 0 until frames) {
                    val preamp = stepPreampLinear()
                    val rawL = inputBuffer.short.toDouble() / 32768.0
                    val processedL = processLeftSample(rawL * preamp)
                    val safeL = if (processedL.isFinite()) processedL else 0.0
                    scratchL[i] = safeL
                    val absL = abs(safeL)
                    if (absL > maxPeak) maxPeak = absL

                    if (channels == 2) {
                        val rawR = inputBuffer.short.toDouble() / 32768.0
                        val processedR = processRightSample(rawR * preamp)
                        val safeR = if (processedR.isFinite()) processedR else 0.0
                        scratchR[i] = safeR
                        val absR = abs(safeR)
                        if (absR > maxPeak) maxPeak = absR
                    }
                }

                val writeGainFastPath = maxPeak <= PCM16_SAFETY_CEILING && adaptiveHeadroomGain >= 0.99999
                if (writeGainFastPath) {
                    adaptiveHeadroomGain = 1.0
                    diagHeadroomGrDb = 0f
                    diagPeakOutputDb = linearToDbFloat(maxPeak)
                    for (i in 0 until frames) {
                        outputBuffer.putShort(floatToPcm16Dithered(scratchL[i]))
                        if (channels == 2) {
                            outputBuffer.putShort(floatToPcm16Dithered(scratchR[i]))
                        }
                    }
                } else {
                    // Zero-delay within-buffer lookahead adaptive headroom so boosted 16-bit PCM
                    // never hard-clips while preserving transient shape without pumping.
                    val releaseCoeff = exp(-1.0 / (0.800 * sr))
                    var minGainApplied = 1.0
                    var outMax = 0.0

                    for (i in 0 until frames) {
                        val curL = scratchL[i]
                        val curR = if (channels == 2) scratchR[i] else 0.0
                        val instantPeak = max(abs(curL), abs(curR))

                        val lookEnd = min(frames, i + PCM16_LOOKAHEAD_FRAMES)
                        var futurePeak = instantPeak
                        var peakOffset = 0
                        for (j in (i + 1) until lookEnd) {
                            val p = if (channels == 2) max(abs(scratchL[j]), abs(scratchR[j])) else abs(scratchL[j])
                            if (p > futurePeak) {
                                futurePeak = p
                                peakOffset = j - i
                            }
                        }

                        val requiredFutureGain = if (futurePeak > PCM16_SAFETY_CEILING) {
                            PCM16_SAFETY_CEILING / futurePeak
                        } else {
                            1.0
                        }

                        if (requiredFutureGain < adaptiveHeadroomGain) {
                            val steps = max(1, peakOffset + 1)
                            val delta = (adaptiveHeadroomGain - requiredFutureGain) / steps
                            adaptiveHeadroomGain = max(requiredFutureGain, adaptiveHeadroomGain - delta)
                        } else {
                            adaptiveHeadroomGain = releaseCoeff * adaptiveHeadroomGain + (1.0 - releaseCoeff) * 1.0
                        }

                        val instantCeilingGain = if (instantPeak * adaptiveHeadroomGain > PCM16_SAFETY_CEILING) {
                            PCM16_SAFETY_CEILING / instantPeak
                        } else {
                            adaptiveHeadroomGain
                        }
                        if (instantCeilingGain < adaptiveHeadroomGain) {
                            adaptiveHeadroomGain = instantCeilingGain
                        }
                        if (adaptiveHeadroomGain < minGainApplied) {
                            minGainApplied = adaptiveHeadroomGain
                        }

                        val outL = curL * adaptiveHeadroomGain
                        outMax = max(outMax, abs(outL))
                        outputBuffer.putShort(floatToPcm16Dithered(outL))
                        if (channels == 2) {
                            val outR = curR * adaptiveHeadroomGain
                            outMax = max(outMax, abs(outR))
                            outputBuffer.putShort(floatToPcm16Dithered(outR))
                        }
                    }

                    diagPeakOutputDb = linearToDbFloat(outMax)
                    diagHeadroomGrDb = if (minGainApplied < 0.9999) {
                        (-20.0 * log10(max(MIN_SLOPE_EXP_DENOM, minGainApplied))).toFloat()
                    } else {
                        0f
                    }
                }
            }

            C.ENCODING_PCM_FLOAT -> {
                val frames = remaining / (4 * channels)
                for (i in 0 until frames) {
                    val preamp = stepPreampLinear()
                    val rawL = inputBuffer.float.toDouble()
                    val safeInL = if (rawL.isFinite()) rawL else 0.0
                    val processedL = processLeftSample(safeInL * preamp)
                    val outL = if (processedL.isFinite()) processedL else 0.0
                    val absL = abs(outL)
                    if (absL > maxPeak) maxPeak = absL
                    outputBuffer.putFloat(outL.toFloat())

                    if (channels == 2) {
                        val rawR = inputBuffer.float.toDouble()
                        val safeInR = if (rawR.isFinite()) rawR else 0.0
                        val processedR = processRightSample(safeInR * preamp)
                        val outR = if (processedR.isFinite()) processedR else 0.0
                        val absR = abs(outR)
                        if (absR > maxPeak) maxPeak = absR
                        outputBuffer.putFloat(outR.toFloat())
                    }
                }
                diagHeadroomGrDb = 0f
                diagPeakOutputDb = linearToDbFloat(maxPeak)
            }

            else -> outputBuffer.put(inputBuffer)
        }

        hasProcessedAudioAfterReset = true
        outputBuffer.flip()
    }

    private fun stepPreampLinear(): Double {
        if (preampRampRemaining > 0) {
            preampRampRemaining--
            if (preampRampRemaining == 0) {
                currentPreampLinear = targetPreampLinear
            } else {
                currentPreampLinear += preampStepLinear
            }
        }
        return currentPreampLinear
    }

    private fun processLeftSample(sample: Double): Double {
        var value = sample
        value = bassLeft.processSample(value)
        value = trebleLeft.processSample(value)
        for (i in 0 until MAX_GRAPHIC_SLOTS) {
            value = graphicLeft[i].processSample(value)
        }
        for (i in 0 until MAX_PARAMETRIC_SLOTS) {
            value = parametricSlots[i].left.processSample(value)
        }
        return value
    }

    private fun processRightSample(sample: Double): Double {
        var value = sample
        value = bassRight.processSample(value)
        value = trebleRight.processSample(value)
        for (i in 0 until MAX_GRAPHIC_SLOTS) {
            value = graphicRight[i].processSample(value)
        }
        for (i in 0 until MAX_PARAMETRIC_SLOTS) {
            value = parametricSlots[i].right.processSample(value)
        }
        return value
    }

    private fun ensureScratchCapacity(frames: Int) {
        if (frames > scratchL.size) {
            scratchL = DoubleArray(frames)
            scratchR = DoubleArray(frames)
        }
    }

    private fun nextUnitRandom(): Double {
        var x = ditherState
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        ditherState = x
        return ((x ushr 11).toDouble()) / 9007199254740992.0 // [0, 1)
    }

    private fun floatToPcm16Dithered(sample: Double): Short {
        val dither = (nextUnitRandom() - nextUnitRandom()) / 32768.0
        val clamped = (sample + dither).coerceIn(-1.0, 1.0)
        return (clamped * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
    }

    private fun linearToDbFloat(peak: Double): Float {
        if (!peak.isFinite() || peak <= 1e-6) return -120f
        return (20.0 * log10(peak)).toFloat().coerceIn(-120f, 36f)
    }
}
