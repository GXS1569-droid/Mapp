package com.auralis.audio.visualization

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Lightweight, non-blocking Media3 [AudioProcessor] placed after EQ and Effects in the
 * ExoPlayer render chain. It copies post-DSP PCM frames untouched to the audio sink while
 * forwarding a slice to [AudioSpectrumSink] without allocations or locks.
 */
@OptIn(UnstableApi::class)
class AuralisVisualizerTapAudioProcessor(
    private val spectrumSink: AudioSpectrumSink
) : BaseAudioProcessor() {

    @Volatile
    var tapEnabled: Boolean = true

    private val scratchShorts = ShortArray(8192)
    private val scratchFloats = FloatArray(8192)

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
        return inputAudioFormat
    }

    override fun onFlush() {
        if (tapEnabled) {
            spectrumSink.onStreamDiscontinuity()
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        // Pass audio through bit-identically with zero latency or blocking
        outputBuffer.put(inputBuffer)
        outputBuffer.flip()

        if (!tapEnabled) return

        val format = inputAudioFormat
        if (format.channelCount !in 1..2 || format.sampleRate <= 0) return
        val channels = format.channelCount
        val sampleRate = format.sampleRate

        val savedPosition = outputBuffer.position()
        val savedOrder = outputBuffer.order()
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        try {
            when (format.encoding) {
                C.ENCODING_PCM_16BIT -> {
                    var totalShorts = outputBuffer.remaining() / 2
                    val maxChunk = (scratchShorts.size / channels) * channels
                    while (totalShorts >= channels) {
                        val alignedChunk = (min(totalShorts, maxChunk) / channels) * channels
                        if (alignedChunk <= 0) break
                        for (i in 0 until alignedChunk) {
                            scratchShorts[i] = outputBuffer.getShort()
                        }
                        spectrumSink.submitPcmFrames(scratchShorts, alignedChunk, sampleRate, channels)
                        totalShorts -= alignedChunk
                    }
                }
                C.ENCODING_PCM_FLOAT -> {
                    var totalFloats = outputBuffer.remaining() / 4
                    val maxChunk = (scratchFloats.size / channels) * channels
                    while (totalFloats >= channels) {
                        val alignedChunk = (min(totalFloats, maxChunk) / channels) * channels
                        if (alignedChunk <= 0) break
                        for (i in 0 until alignedChunk) {
                            scratchFloats[i] = outputBuffer.getFloat()
                        }
                        spectrumSink.submitPcmFloatFrames(scratchFloats, alignedChunk, sampleRate, channels)
                        totalFloats -= alignedChunk
                    }
                }
            }
        } finally {
            outputBuffer.position(savedPosition)
            outputBuffer.order(savedOrder)
        }
    }
}
