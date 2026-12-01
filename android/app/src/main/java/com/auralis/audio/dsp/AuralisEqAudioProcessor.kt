package com.auralis.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import java.nio.ByteBuffer
import kotlin.math.pow

/**
 * Real-time Media3 [AudioProcessor] performing stereo 64-bit biquad IIR filtering
 * for both Graphic EQ and Parametric EQ topologies, plus global Preamp and Bass/Treble shelves.
 *
 * Attach this processor to Media3 `DefaultAudioSink.Builder().setAudioProcessors(arrayOf(processor))`
 * when ExoPlayer playback is wired in Milestone 2.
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
        val replayGainDb: Float = 0f
    )

    private val lock = Any()
    private var currentState: EqualizerState = EqualizerState()
    private var replayGainOffsetDb: Float = 0f
    private var preampLinear: Double = 1.0
    private var leftFilters: List<BiquadFilterNode> = emptyList()
    private var rightFilters: List<BiquadFilterNode> = emptyList()
    private var activeSampleRateHz: Double = 48000.0
    private var activeChannelCount: Int = 2
    private var activeEncoding: Int = C.ENCODING_PCM_FLOAT

    fun getDiagnostics(): EqDiagnostics = synchronized(lock) {
        EqDiagnostics(
            sampleRateHz = activeSampleRateHz.toInt(),
            channelCount = activeChannelCount,
            encodingLabel = when (activeEncoding) {
                C.ENCODING_PCM_16BIT -> "PCM 16-bit"
                C.ENCODING_PCM_FLOAT -> "PCM 32-bit Float"
                else -> "Unconfigured"
            },
            activeLeftFilterCount = if (currentState.enabled) leftFilters.size else 0,
            activeRightFilterCount = if (currentState.enabled) rightFilters.size else 0,
            eqPreampDb = if (currentState.enabled) currentState.preampDb else 0f,
            replayGainDb = replayGainOffsetDb
        )
    }

    fun updateState(state: EqualizerState) {
        synchronized(lock) {
            currentState = state
            rebuildFiltersLocked()
        }
    }

    fun setReplayGainDb(gainDb: Float) {
        val clamped = gainDb.coerceIn(-18f, 12f)
        synchronized(lock) {
            replayGainOffsetDb = clamped
            preampLinear = computePreampLinearLocked()
        }
    }

    fun updateReplayGainDb(gainDb: Float) = setReplayGainDb(gainDb)

    private fun computePreampLinearLocked(): Double {
        val eqDb = if (currentState.enabled) currentState.preampDb.toDouble() else 0.0
        val rgDb = replayGainOffsetDb.toDouble()
        return 10.0.pow((eqDb + rgDb) / 20.0)
    }

    private fun rebuildFiltersLocked() {
        val sr = if (inputAudioFormat.sampleRate > 0) {
            inputAudioFormat.sampleRate.toDouble()
        } else {
            activeSampleRateHz
        }
        activeSampleRateHz = sr
        preampLinear = computePreampLinearLocked()

        val leftCoeffs = EqResponseAnalyzer.buildChannelCoefficients(
            state = currentState,
            sampleRateHz = sr,
            channel = EqChannelAssignment.LEFT_ONLY
        )
        val rightCoeffs = EqResponseAnalyzer.buildChannelCoefficients(
            state = currentState,
            sampleRateHz = sr,
            channel = EqChannelAssignment.RIGHT_ONLY
        )

        if (leftFilters.size == leftCoeffs.size) {
            for (i in leftCoeffs.indices) {
                leftFilters[i].setCoefficients(leftCoeffs[i])
            }
        } else {
            leftFilters = leftCoeffs.map { coeff ->
                BiquadFilterNode().apply { setCoefficients(coeff) }
            }
        }
        if (rightFilters.size == rightCoeffs.size) {
            for (i in rightCoeffs.indices) {
                rightFilters[i].setCoefficients(rightCoeffs[i])
            }
        } else {
            rightFilters = rightCoeffs.map { coeff ->
                BiquadFilterNode().apply { setCoefficients(coeff) }
            }
        }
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
            activeSampleRateHz = inputAudioFormat.sampleRate.toDouble()
            activeChannelCount = inputAudioFormat.channelCount
            activeEncoding = inputAudioFormat.encoding
            rebuildFiltersLocked()
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        synchronized(lock) {
            leftFilters.forEach { it.resetState() }
            rightFilters.forEach { it.resetState() }
        }
    }

    override fun onReset() {
        synchronized(lock) {
            leftFilters = emptyList()
            rightFilters = emptyList()
        }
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
            val eqBypassed = !currentState.enabled || (leftFilters.isEmpty() && rightFilters.isEmpty())
            if (eqBypassed && preampLinear == 1.0) {
                outputBuffer.put(inputBuffer)
                outputBuffer.flip()
                return
            }

            val applyFilters = currentState.enabled && (leftFilters.isNotEmpty() || rightFilters.isNotEmpty())

            when (encoding) {
                C.ENCODING_PCM_16BIT -> {
                    while (inputBuffer.remaining() >= 2 * channels) {
                        val leftIn = inputBuffer.short.toDouble() / 32768.0
                        val leftScaled = leftIn * preampLinear
                        val leftFiltered = if (applyFilters) processChannel(leftScaled, leftFilters) else leftScaled
                        val leftOut = (if (leftFiltered.isFinite()) leftFiltered else 0.0).coerceIn(-1.0, 1.0)
                        outputBuffer.putShort((leftOut * 32767.0).toInt().toShort())

                        if (channels == 2) {
                            val rightIn = inputBuffer.short.toDouble() / 32768.0
                            val rightScaled = rightIn * preampLinear
                            val rightFiltered = if (applyFilters) processChannel(rightScaled, rightFilters) else rightScaled
                            val rightOut = (if (rightFiltered.isFinite()) rightFiltered else 0.0).coerceIn(-1.0, 1.0)
                            outputBuffer.putShort((rightOut * 32767.0).toInt().toShort())
                        }
                    }
                }
                C.ENCODING_PCM_FLOAT -> {
                    while (inputBuffer.remaining() >= 4 * channels) {
                        val leftIn = inputBuffer.float.toDouble()
                        val leftScaled = leftIn * preampLinear
                        val leftFiltered = if (applyFilters) processChannel(leftScaled, leftFilters) else leftScaled
                        val leftOut = if (leftFiltered.isFinite()) leftFiltered else 0.0
                        outputBuffer.putFloat(leftOut.toFloat())

                        if (channels == 2) {
                            val rightIn = inputBuffer.float.toDouble()
                            val rightScaled = rightIn * preampLinear
                            val rightFiltered = if (applyFilters) processChannel(rightScaled, rightFilters) else rightScaled
                            val rightOut = if (rightFiltered.isFinite()) rightFiltered else 0.0
                            outputBuffer.putFloat(rightOut.toFloat())
                        }
                    }
                }
                else -> outputBuffer.put(inputBuffer)
            }
        }
        outputBuffer.flip()
    }

    private fun processChannel(sample: Double, filters: List<BiquadFilterNode>): Double {
        var value = sample
        for (i in filters.indices) {
            value = filters[i].processSample(value)
        }
        return value
    }
}
