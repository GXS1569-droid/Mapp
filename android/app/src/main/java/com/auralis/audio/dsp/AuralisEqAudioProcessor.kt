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
import java.util.concurrent.atomic.AtomicLong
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
 * Real-time Media3 [AudioProcessor] performing stereo 64-bit biquad IIR filtering
 * for both Graphic EQ and Parametric EQ topologies, plus global Preamp, ReplayGain,
 * global Bass/Treble shelves, and transparent peak-hold adaptive headroom protection.
 *
 * Audio-thread processing is completely lock-free and allocation-free.
 */
@OptIn(UnstableApi::class)
class AuralisEqAudioProcessor : BaseAudioProcessor() {

    companion object {
        private const val MAX_GRAPHIC_SLOTS = 16
        private const val MAX_PARAMETRIC_SLOTS = 16
        private const val GLOBAL_BASS_FREQ_HZ = 85.0
        private const val GLOBAL_TREBLE_FREQ_HZ = 9000.0
        private const val GLOBAL_SHELF_Q = 0.70710678

        private const val RAMP_DURATION_SEC = 0.008 // 8 ms smooth parameter ramp
        private const val HEADROOM_KNEE_START = 0.985 // -0.13 dBFS (zero loss on sub-threshold signals)
        private const val HEADROOM_CEILING = 0.998    // -0.017 dBFS asymptotic safety ceiling
        private const val HEADROOM_HOLD_SEC = 0.035   // 35 ms peak hold prevents low-freq wave modulation
        private const val HEADROOM_ATTACK_SEC = 0.0015
        private const val HEADROOM_RELEASE_SEC = 0.400
    }

    data class EqDiagnostics(
        val sampleRateHz: Int = 48000,
        val channelCount: Int = 2,
        val encodingLabel: String = "Unconfigured",
        val activeLeftFilterCount: Int = 0,
        val activeRightFilterCount: Int = 0,
        val eqPreampDb: Float = 0f,
        val replayGainDb: Float = 0f,
        val outputPeakLinear: Float = 0f,
        val outputPeakDb: Float = -120f,
        val headroomReductionDb: Float = 0f,
        val clippedSampleCount: Long = 0L,
        val estimatedMaxBoostDb: Float = 0f,
        val recommendedPreampDb: Float = 0f
    )

    private class ParametricSlotSpec(
        val id: String,
        val coeff: BiquadCoefficients
    )

    private class DspSnapshot(
        val version: Long,
        val enabled: Boolean,
        val sampleRateHz: Double,
        val channelCount: Int,
        val encoding: Int,
        val topology: EqualizerTopology,
        val eqPreampDb: Float,
        val replayGainDb: Float,
        val targetPreampLinear: Double,
        val bassCoeff: BiquadCoefficients,
        val trebleCoeff: BiquadCoefficients,
        val graphicSlots: Array<BiquadCoefficients>,
        val parametricLeft: List<ParametricSlotSpec>,
        val parametricRight: List<ParametricSlotSpec>,
        val activeLeftFilterCount: Int,
        val activeRightFilterCount: Int,
        val estimatedMaxBoostDb: Float,
        val recommendedPreampDb: Float
    )

    private class ChannelFilterBank {
        val bass = SmoothedBiquadFilterNode()
        val treble = SmoothedBiquadFilterNode()
        val graphic = Array(MAX_GRAPHIC_SLOTS) { SmoothedBiquadFilterNode() }
        val parametricIds = arrayOfNulls<String>(MAX_PARAMETRIC_SLOTS)
        val parametricNodes = Array(MAX_PARAMETRIC_SLOTS) { SmoothedBiquadFilterNode() }
        val activeParametric = arrayOfNulls<SmoothedBiquadFilterNode>(MAX_PARAMETRIC_SLOTS)
        var activeParametricCount = 0

        fun resetStatesOnly() {
            bass.resetState()
            treble.resetState()
            for (i in graphic.indices) graphic[i].resetState()
            for (i in parametricNodes.indices) parametricNodes[i].resetState()
        }

        fun snapAllToUnity() {
            bass.snapToUnity()
            treble.snapToUnity()
            for (i in graphic.indices) graphic[i].snapToUnity()
            for (i in parametricNodes.indices) {
                parametricNodes[i].snapToUnity()
                parametricIds[i] = null
                activeParametric[i] = null
            }
            activeParametricCount = 0
        }

        fun syncTargets(
            snap: DspSnapshot,
            specs: List<ParametricSlotSpec>,
            rampSamples: Int
        ) {
            bass.setTarget(snap.bassCoeff, rampSamples)
            treble.setTarget(snap.trebleCoeff, rampSamples)

            for (i in 0 until MAX_GRAPHIC_SLOTS) {
                val target = if (snap.enabled && snap.topology == EqualizerTopology.GRAPHIC) {
                    snap.graphicSlots[i]
                } else {
                    BiquadCoefficients.UNITY
                }
                graphic[i].setTarget(target, rampSamples)
            }

            // Reconcile persistent Parametric slots by band ID so changing one band never
            // resets the delay memory (z1, z2) of unrelated bands.
            val specCount = min(specs.size, MAX_PARAMETRIC_SLOTS)
            val usedSlot = BooleanArray(MAX_PARAMETRIC_SLOTS)
            activeParametricCount = 0

            if (snap.enabled && snap.topology == EqualizerTopology.PARAMETRIC) {
                for (i in 0 until specCount) {
                    val spec = specs[i]
                    var slotIdx = -1
                    for (s in 0 until MAX_PARAMETRIC_SLOTS) {
                        if (parametricIds[s] == spec.id) {
                            slotIdx = s
                            break
                        }
                    }
                    if (slotIdx < 0) {
                        // Prefer unused settled-unity slot first
                        for (s in 0 until MAX_PARAMETRIC_SLOTS) {
                            if (parametricIds[s] == null) {
                                slotIdx = s
                                break
                            }
                        }
                    }
                    if (slotIdx < 0) {
                        for (s in 0 until MAX_PARAMETRIC_SLOTS) {
                            if (!usedSlot[s] && parametricNodes[s].isBypassedSettled) {
                                slotIdx = s
                                break
                            }
                        }
                    }
                    if (slotIdx < 0) {
                        for (s in 0 until MAX_PARAMETRIC_SLOTS) {
                            if (!usedSlot[s]) {
                                slotIdx = s
                                parametricNodes[s].resetState()
                                break
                            }
                        }
                    }
                    if (slotIdx >= 0) {
                        usedSlot[slotIdx] = true
                        parametricIds[slotIdx] = spec.id
                        parametricNodes[slotIdx].setTarget(spec.coeff, rampSamples)
                        activeParametric[activeParametricCount++] = parametricNodes[slotIdx]
                    }
                }
            }

            // Any remaining occupied slots smoothly ramp back to UNITY instead of clicking
            for (s in 0 until MAX_PARAMETRIC_SLOTS) {
                if (!usedSlot[s]) {
                    if (!parametricNodes[s].isBypassedSettled) {
                        parametricNodes[s].setTarget(BiquadCoefficients.UNITY, rampSamples)
                        activeParametric[activeParametricCount++] = parametricNodes[s]
                    } else {
                        parametricIds[s] = null
                    }
                }
            }
        }

        fun isAllSettledUnity(): Boolean {
            if (!bass.isBypassedSettled || !treble.isBypassedSettled) return false
            for (i in graphic.indices) {
                if (!graphic[i].isBypassedSettled) return false
            }
            for (i in 0 until activeParametricCount) {
                val node = activeParametric[i]
                if (node != null && !node.isBypassedSettled) return false
            }
            return true
        }

        fun processSample(input: Double): Double {
            var value = input
            value = bass.processSample(value)
            value = treble.processSample(value)
            for (i in graphic.indices) {
                val node = graphic[i]
                if (!node.isBypassedSettled) {
                    value = node.processSample(value)
                }
            }
            for (i in 0 until activeParametricCount) {
                val node = activeParametric[i]
                if (node != null && !node.isBypassedSettled) {
                    value = node.processSample(value)
                }
            }
            return value
        }
    }

    private val stateLock = Any()
    private val versionCounter = AtomicLong(1L)
    private var currentState: EqualizerState = EqualizerState()
    private var replayGainOffsetDb: Float = 0f
    private var configuredSampleRateHz: Double = 48000.0
    private var configuredChannelCount: Int = 2
    private var configuredEncoding: Int = C.ENCODING_PCM_FLOAT

    private val snapshotRef = AtomicReference(buildSnapshotLocked())

    // Audio-thread-only DSP state (never accessed concurrently with queueInput)
    private val leftBank = ChannelFilterBank()
    private val rightBank = ChannelFilterBank()
    private var appliedVersion = -1L
    private var currentPreampLinear = 1.0
    private var targetPreampLinear = 1.0
    private var stepPreampLinear = 0.0
    private var preampRampRemaining = 0
    private var samplesProcessedSinceFlush = 0L

    // Audio-thread adaptive headroom state (35 ms peak hold + C1 asymptotic ceiling)
    private var headroomGain = 1.0
    private var headroomHoldSamples = 0
    private var cachedSampleRateForTiming = -1.0
    private var holdLengthSamples = 1680
    private var headroomAttackCoeff = 0.986
    private var headroomReleaseCoeff = 0.99994

    // Lock-free telemetry for UI / tests
    @Volatile
    private var lastOutputPeakLinear: Float = 0f
    @Volatile
    private var lastHeadroomReductionDb: Float = 0f
    private val clippedSamplesCounter = AtomicLong(0L)

    fun getDiagnostics(): EqDiagnostics {
        val snap = snapshotRef.get()
        val peak = lastOutputPeakLinear
        val peakDb = if (peak > 1e-6f) (20.0 * log10(peak.toDouble())).toFloat() else -120f
        return EqDiagnostics(
            sampleRateHz = snap.sampleRateHz.toInt(),
            channelCount = snap.channelCount,
            encodingLabel = when (snap.encoding) {
                C.ENCODING_PCM_16BIT -> "PCM 16-bit"
                C.ENCODING_PCM_FLOAT -> "PCM 32-bit Float"
                else -> "Unconfigured"
            },
            activeLeftFilterCount = snap.activeLeftFilterCount,
            activeRightFilterCount = snap.activeRightFilterCount,
            eqPreampDb = snap.eqPreampDb,
            replayGainDb = snap.replayGainDb,
            outputPeakLinear = peak,
            outputPeakDb = peakDb,
            headroomReductionDb = lastHeadroomReductionDb,
            clippedSampleCount = clippedSamplesCounter.get(),
            estimatedMaxBoostDb = snap.estimatedMaxBoostDb,
            recommendedPreampDb = snap.recommendedPreampDb
        )
    }

    fun updateState(state: EqualizerState) {
        synchronized(stateLock) {
            currentState = state
            snapshotRef.set(buildSnapshotLocked())
        }
    }

    fun setReplayGainDb(gainDb: Float) {
        val safe = if (gainDb.isFinite()) gainDb.coerceIn(-18f, 12f) else 0f
        synchronized(stateLock) {
            replayGainOffsetDb = safe
            snapshotRef.set(buildSnapshotLocked())
        }
    }

    fun updateReplayGainDb(gainDb: Float) = setReplayGainDb(gainDb)

    private fun buildSnapshotLocked(): DspSnapshot {
        val sr = configuredSampleRateHz.coerceAtLeast(8000.0)
        val s = currentState
        val eqPreampDb = if (s.enabled && s.preampDb.isFinite()) {
            s.preampDb.coerceIn(-24f, 24f)
        } else {
            0f
        }
        val rgDb = if (replayGainOffsetDb.isFinite()) {
            replayGainOffsetDb.coerceIn(-18f, 12f)
        } else {
            0f
        }
        val preampLinear = 10.0.pow((eqPreampDb.toDouble() + rgDb.toDouble()) / 20.0)

        val bassCoeff = if (s.enabled && s.bassDb.isFinite() && abs(s.bassDb) > 1e-4f) {
            BiquadCoefficients.compute(
                filterType = ParametricFilterType.LOW_SHELF,
                frequencyHz = GLOBAL_BASS_FREQ_HZ,
                gainDb = s.bassDb.toDouble(),
                qFactor = GLOBAL_SHELF_Q,
                sampleRateHz = sr
            )
        } else {
            BiquadCoefficients.UNITY
        }

        val trebleCoeff = if (s.enabled && s.trebleDb.isFinite() && abs(s.trebleDb) > 1e-4f) {
            BiquadCoefficients.compute(
                filterType = ParametricFilterType.HIGH_SHELF,
                frequencyHz = GLOBAL_TREBLE_FREQ_HZ,
                gainDb = s.trebleDb.toDouble(),
                qFactor = GLOBAL_SHELF_Q,
                sampleRateHz = sr
            )
        } else {
            BiquadCoefficients.UNITY
        }

        val graphicSlots = Array(MAX_GRAPHIC_SLOTS) { BiquadCoefficients.UNITY }
        var activeGraphicCount = 0
        if (s.enabled && s.topology == EqualizerTopology.GRAPHIC) {
            val plan = EqResponseAnalyzer.buildGraphicBandPlan(s, sr)
            for (p in plan) {
                val slotIdx = p.bandIndex
                if (slotIdx in 0 until MAX_GRAPHIC_SLOTS && !p.coefficients.isUnity) {
                    graphicSlots[slotIdx] = p.coefficients
                    activeGraphicCount++
                }
            }
        }

        val parametricLeft = ArrayList<ParametricSlotSpec>(MAX_PARAMETRIC_SLOTS)
        val parametricRight = ArrayList<ParametricSlotSpec>(MAX_PARAMETRIC_SLOTS)
        if (s.enabled && s.topology == EqualizerTopology.PARAMETRIC) {
            for (band in s.parametricBands) {
                if (!band.enabled) continue
                val coeff = BiquadCoefficients.compute(
                    filterType = band.filterType,
                    frequencyHz = band.frequencyHz.toDouble(),
                    gainDb = band.gainDb.toDouble(),
                    qFactor = band.qFactor.toDouble(),
                    sampleRateHz = sr
                )
                val appliesLeft = s.stereoLinkEnabled ||
                    band.channel == EqChannelAssignment.STEREO_LINKED ||
                    band.channel == EqChannelAssignment.LEFT_ONLY
                val appliesRight = s.stereoLinkEnabled ||
                    band.channel == EqChannelAssignment.STEREO_LINKED ||
                    band.channel == EqChannelAssignment.RIGHT_ONLY
                if (appliesLeft) parametricLeft.add(ParametricSlotSpec(band.id, coeff))
                if (appliesRight) parametricRight.add(ParametricSlotSpec(band.id, coeff))
            }
        }

        val globalActiveCount = (if (!bassCoeff.isUnity) 1 else 0) + (if (!trebleCoeff.isUnity) 1 else 0)
        val activeLeftCount = if (!s.enabled) {
            0
        } else if (s.topology == EqualizerTopology.GRAPHIC) {
            globalActiveCount + activeGraphicCount
        } else {
            globalActiveCount + parametricLeft.size
        }
        val activeRightCount = if (!s.enabled) {
            0
        } else if (s.topology == EqualizerTopology.GRAPHIC) {
            globalActiveCount + activeGraphicCount
        } else {
            globalActiveCount + parametricRight.size
        }

        val maxBoostDb = EqResponseAnalyzer.estimateMaxPositiveBoostDb(s, sr)
        val recPreampDb = if (maxBoostDb > 0.1f) -maxBoostDb else 0f

        return DspSnapshot(
            version = versionCounter.getAndIncrement(),
            enabled = s.enabled,
            sampleRateHz = sr,
            channelCount = configuredChannelCount,
            encoding = configuredEncoding,
            topology = s.topology,
            eqPreampDb = eqPreampDb,
            replayGainDb = rgDb,
            targetPreampLinear = if (preampLinear.isFinite()) preampLinear else 1.0,
            bassCoeff = bassCoeff,
            trebleCoeff = trebleCoeff,
            graphicSlots = graphicSlots,
            parametricLeft = parametricLeft,
            parametricRight = parametricRight,
            activeLeftFilterCount = activeLeftCount,
            activeRightFilterCount = activeRightCount,
            estimatedMaxBoostDb = maxBoostDb,
            recommendedPreampDb = recPreampDb
        )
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
        synchronized(stateLock) {
            configuredSampleRateHz = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0)
            configuredChannelCount = inputAudioFormat.channelCount
            configuredEncoding = inputAudioFormat.encoding
            snapshotRef.set(buildSnapshotLocked())
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        leftBank.resetStatesOnly()
        rightBank.resetStatesOnly()
        samplesProcessedSinceFlush = 0L
        appliedVersion = -1L
        preampRampRemaining = 0
        headroomGain = 1.0
        headroomHoldSamples = 0
        lastOutputPeakLinear = 0f
        lastHeadroomReductionDb = 0f
    }

    override fun onReset() {
        leftBank.snapAllToUnity()
        rightBank.snapAllToUnity()
        samplesProcessedSinceFlush = 0L
        appliedVersion = -1L
        currentPreampLinear = 1.0
        targetPreampLinear = 1.0
        stepPreampLinear = 0.0
        preampRampRemaining = 0
        headroomGain = 1.0
        headroomHoldSamples = 0
        lastOutputPeakLinear = 0f
        lastHeadroomReductionDb = 0f
        clippedSamplesCounter.set(0L)
    }

    private fun updateHeadroomTimingIfNeeded(sr: Double) {
        if (sr == cachedSampleRateForTiming) return
        cachedSampleRateForTiming = sr
        holdLengthSamples = max(1, (HEADROOM_HOLD_SEC * sr).roundToInt())
        headroomAttackCoeff = exp(-1.0 / (HEADROOM_ATTACK_SEC * sr))
        headroomReleaseCoeff = exp(-1.0 / (HEADROOM_RELEASE_SEC * sr))
    }

    private fun syncAudioThreadSnapshot(snap: DspSnapshot) {
        updateHeadroomTimingIfNeeded(snap.sampleRateHz)
        val snapImmediate = samplesProcessedSinceFlush == 0L
        val rampSamples = if (snapImmediate) {
            0
        } else {
            max(1, (RAMP_DURATION_SEC * snap.sampleRateHz).roundToInt())
        }

        leftBank.syncTargets(snap, snap.parametricLeft, rampSamples)
        rightBank.syncTargets(snap, snap.parametricRight, rampSamples)

        targetPreampLinear = snap.targetPreampLinear
        if (snapImmediate) {
            currentPreampLinear = targetPreampLinear
            stepPreampLinear = 0.0
            preampRampRemaining = 0
        } else if (abs(targetPreampLinear - currentPreampLinear) > 1e-9) {
            stepPreampLinear = (targetPreampLinear - currentPreampLinear) / rampSamples
            preampRampRemaining = rampSamples
        } else {
            currentPreampLinear = targetPreampLinear
            stepPreampLinear = 0.0
            preampRampRemaining = 0
        }
        appliedVersion = snap.version
    }

    private fun stepPreampLinear(): Double {
        if (preampRampRemaining > 0) {
            preampRampRemaining--
            if (preampRampRemaining == 0) {
                currentPreampLinear = targetPreampLinear
            } else {
                currentPreampLinear += stepPreampLinear
            }
        }
        return currentPreampLinear
    }

    private fun softLimitC1(x: Double): Double {
        val ax = abs(x)
        if (ax <= HEADROOM_KNEE_START) return x
        val headroom = HEADROOM_CEILING - HEADROOM_KNEE_START
        val excess = (ax - HEADROOM_KNEE_START) / headroom
        val shaped = HEADROOM_KNEE_START + headroom * (excess / (1.0 + excess))
        return if (x >= 0.0) shaped else -shaped
    }

    private fun applyAdaptiveHeadroomStereo(rawL: Double, rawR: Double): Pair<Double, Double> {
        val absPeak = max(abs(rawL), abs(rawR))
        if (!absPeak.isFinite()) return 0.0 to 0.0

        val postPeak = absPeak * headroomGain
        if (postPeak > HEADROOM_KNEE_START) {
            val desired = (HEADROOM_KNEE_START * 0.995) / max(absPeak, 1e-9)
            if (desired < headroomGain) {
                headroomGain = headroomAttackCoeff * headroomGain + (1.0 - headroomAttackCoeff) * desired
            }
            headroomHoldSamples = holdLengthSamples
        } else if (headroomHoldSamples > 0) {
            headroomHoldSamples--
        } else if (headroomGain < 1.0) {
            headroomGain = headroomReleaseCoeff * headroomGain + (1.0 - headroomReleaseCoeff) * 1.0
            if (headroomGain > 0.999999) headroomGain = 1.0
        }

        val outL = softLimitC1(rawL * headroomGain)
        val outR = softLimitC1(rawR * headroomGain)
        return outL to outR
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val snap = snapshotRef.get()
        if (snap.version != appliedVersion) {
            syncAudioThreadSnapshot(snap)
        }

        val outputBuffer = replaceOutputBuffer(remaining).order(inputBuffer.order())
        val channels = inputAudioFormat.channelCount
        val encoding = inputAudioFormat.encoding
        if (channels !in 1..2 || (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT)) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val leftAllUnity = leftBank.isAllSettledUnity()
        val rightAllUnity = rightBank.isAllSettledUnity()
        val preampSettledUnity = preampRampRemaining == 0 && abs(currentPreampLinear - 1.0) < 1e-9

        if (!snap.enabled && leftAllUnity && rightAllUnity && preampSettledUnity) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        var bufferPeak = 0.0
        var minHeadroomGain = headroomGain

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (inputBuffer.remaining() >= 2 * channels) {
                    val preamp = stepPreampLinear()
                    val rawL = inputBuffer.short.toDouble() / 32768.0
                    val rawR = if (channels == 2) inputBuffer.short.toDouble() / 32768.0 else rawL

                    val inL = if (rawL.isFinite()) rawL * preamp else 0.0
                    val inR = if (rawR.isFinite()) rawR * preamp else 0.0

                    val filtL = if (leftAllUnity) inL else leftBank.processSample(inL)
                    val filtR = if (channels == 2) {
                        if (rightAllUnity) inR else rightBank.processSample(inR)
                    } else {
                        filtL
                    }

                    val (safeL, safeR) = applyAdaptiveHeadroomStereo(filtL, filtR)
                    if (headroomGain < minHeadroomGain) minHeadroomGain = headroomGain

                    val peakSample = max(abs(safeL), abs(safeR))
                    if (peakSample > bufferPeak) bufferPeak = peakSample
                    if (peakSample > 1.0) clippedSamplesCounter.incrementAndGet()

                    val finalL = (if (safeL.isFinite()) safeL else 0.0).coerceIn(-1.0, 1.0)
                    outputBuffer.putShort((finalL * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
                    if (channels == 2) {
                        val finalR = (if (safeR.isFinite()) safeR else 0.0).coerceIn(-1.0, 1.0)
                        outputBuffer.putShort((finalR * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
                    }
                    samplesProcessedSinceFlush++
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (inputBuffer.remaining() >= 4 * channels) {
                    val preamp = stepPreampLinear()
                    val rawL = inputBuffer.float.toDouble()
                    val rawR = if (channels == 2) inputBuffer.float.toDouble() else rawL

                    val inL = if (rawL.isFinite()) rawL * preamp else 0.0
                    val inR = if (rawR.isFinite()) rawR * preamp else 0.0

                    val filtL = if (leftAllUnity) inL else leftBank.processSample(inL)
                    val filtR = if (channels == 2) {
                        if (rightAllUnity) inR else rightBank.processSample(inR)
                    } else {
                        filtL
                    }

                    val (safeL, safeR) = applyAdaptiveHeadroomStereo(filtL, filtR)
                    if (headroomGain < minHeadroomGain) minHeadroomGain = headroomGain

                    val peakSample = max(abs(safeL), abs(safeR))
                    if (peakSample > bufferPeak) bufferPeak = peakSample
                    if (peakSample > 1.0) clippedSamplesCounter.incrementAndGet()

                    val outL = if (safeL.isFinite()) safeL.toFloat() else 0f
                    outputBuffer.putFloat(outL)
                    if (channels == 2) {
                        val outR = if (safeR.isFinite()) safeR.toFloat() else 0f
                        outputBuffer.putFloat(outR)
                    }
                    samplesProcessedSinceFlush++
                }
            }
            else -> outputBuffer.put(inputBuffer)
        }

        lastOutputPeakLinear = bufferPeak.toFloat()
        lastHeadroomReductionDb = if (minHeadroomGain < 0.9999) {
            (20.0 * log10(max(1e-6, minHeadroomGain))).toFloat()
        } else {
            0f
        }
        outputBuffer.flip()
    }
}

