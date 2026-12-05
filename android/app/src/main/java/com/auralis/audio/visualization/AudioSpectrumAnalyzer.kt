package com.auralis.audio.visualization

import com.auralis.audio.domain.model.VisualizationDelayConfig
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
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
 * Reusable metadata holder populated by [AudioSpectrumAnalyzer.readLatestStereoWindow] and
 * [AudioSpectrumAnalyzer.readStereoDeltaWindow] with zero heap allocations.
 */
class StereoSnapshotMeta {
    var frameCount: Int = 0
    var sampleRateHz: Int = 48000
    var streamEpoch: Int = 0
    var endFrameIndex: Long = 0L
    var isActiveSignal: Boolean = false
    var hasContinuityOverlap: Boolean = false
}

/**
 * Lock-free audio analysis bridge between the Media3 PCM tap thread and the OpenGL ES render thread.
 * Performs zero heap allocations on the audio thread and maintains a 262,144-frame synchronized stereo
 * ring buffer (~1.365 s even at 192 kHz) plus a bounded monotonic timeline index so Universal Visualization
 * Delay (0..1000 ms) applies uniformly across Shader Engine FFT analysis, Dual-Mode Oscilloscopes,
 * Laser Show, and Compose UI spectrum bars without ever delaying audio playback.
 */
class AudioSpectrumAnalyzer(
    private val nanoTimeProvider: () -> Long = { System.nanoTime() }
) {

    companion object {
        const val FFT_SIZE = 512
        const val RING_SIZE = 262144
        private const val RING_MASK = RING_SIZE - 1
        private const val RING_MASK_LONG = (RING_SIZE - 1).toLong()
        private const val SAFE_READ_HEADROOM = 256
        private const val TIMELINE_SIZE = 8192
        private const val TIMELINE_MASK_LONG = (TIMELINE_SIZE - 1).toLong()
        private const val NS_PER_MS = 1_000_000L
    }

    private val leftRing = FloatArray(RING_SIZE)
    private val rightRing = FloatArray(RING_SIZE)
    private val writeSeq = AtomicLong(0L)
    private val writeIndex = AtomicInteger(0)
    private val totalFramesWritten = AtomicLong(0L)
    private val streamEpoch = AtomicInteger(0)
    private val discontinuitySeq = AtomicLong(0L)
    private val resetGeneration = AtomicLong(0L)

    // Pre-allocated bounded monotonic submission timeline (written exclusively under writeSeq odd/even seqlock)
    private val timelineEndFrame = LongArray(TIMELINE_SIZE)
    private val timelineTimeNs = LongArray(TIMELINE_SIZE)
    private val timelineEpoch = IntArray(TIMELINE_SIZE)
    private val timelineWriteCount = AtomicLong(0L)

    @Volatile
    private var epochStartFrame: Long = 0L

    @Volatile
    private var sampleRateHz: Int = 48000

    @Volatile
    private var lastSubmittedTimeNs: Long = 0L

    @Volatile
    private var hasSubmittedData: Boolean = false

    @Volatile
    private var clearFftSmoothingPending: Boolean = false

    @Volatile
    var visualizationDelayMs: Int = VisualizationDelayConfig.DEFAULT_DELAY_MS
        private set

    // Pre-allocated render-thread FFT workspace
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val spectrumMagnitudes = FloatArray(FFT_SIZE / 2)

    // Separate UI-spectrum FFT workspace guarded by uiSpectrumLock so UI polling never races with GL rendering
    private val uiSpectrumLock = Any()
    private val uiFftReal = FloatArray(FFT_SIZE)
    private val uiFftImag = FloatArray(FFT_SIZE)
    private val uiBandSmoothed = FloatArray(64)
    private var lastUiResetGeneration = 0L
    private var lastUiDiscontinuitySeq = 0L

    private var smoothedBass = 0f
    private var smoothedMid = 0f
    private var smoothedTreb = 0f
    private var bassAtt = 0f
    private var midAtt = 0f
    private var trebAtt = 0f

    fun currentSampleRateHz(): Int = sampleRateHz

    fun updateDelayMs(delayMs: Int) {
        visualizationDelayMs = VisualizationDelayConfig.sanitizeDelayMs(delayMs)
    }

    private inline fun sanitizeUnitFloat(value: Float): Float {
        return if (value.isFinite()) value.coerceIn(-1f, 1f) else 0f
    }

    fun submitShortPcm(interleaved: ShortArray, length: Int, sampleRateHz: Int, channelCount: Int) {
        val safeLen = min(length, interleaved.size)
        if (safeLen <= 0 || channelCount <= 0) return
        val clampedSr = sampleRateHz.coerceIn(8000, 192000)
        val genAtStart = resetGeneration.get()
        val discAtStart = discontinuitySeq.get()

        val seqBefore = writeSeq.get()
        writeSeq.set(seqBefore + 1L) // Mark odd (write in progress)

        var total = totalFramesWritten.get()
        if (this.sampleRateHz != clampedSr) {
            this.sampleRateHz = clampedSr
            epochStartFrame = total
            streamEpoch.incrementAndGet()
        }
        val ch = channelCount.coerceAtLeast(1)
        var i = 0
        while (i + ch - 1 < safeLen) {
            val l = interleaved[i] / 32768f
            val r = if (ch >= 2) interleaved[i + 1] / 32768f else l
            val slot = (total and RING_MASK_LONG).toInt()
            leftRing[slot] = l
            rightRing[slot] = r
            total++
            i += ch
        }
        totalFramesWritten.set(total)
        writeIndex.lazySet((total and RING_MASK_LONG).toInt())
        if (resetGeneration.get() != genAtStart) {
            // reset() occurred concurrently: quarantine frames written before/during reset
            epochStartFrame = total
            streamEpoch.incrementAndGet()
            hasSubmittedData = false
        } else {
            val activeEpoch = if (discontinuitySeq.get() != discAtStart) {
                epochStartFrame = total
                streamEpoch.incrementAndGet()
            } else {
                streamEpoch.get()
            }
            val nowNs = nanoTimeProvider()
            lastSubmittedTimeNs = nowNs
            hasSubmittedData = true
            val tlCount = timelineWriteCount.get()
            val tlSlot = (tlCount and TIMELINE_MASK_LONG).toInt()
            timelineEndFrame[tlSlot] = total
            timelineTimeNs[tlSlot] = nowNs
            timelineEpoch[tlSlot] = activeEpoch
            timelineWriteCount.set(tlCount + 1L)
        }
        writeSeq.set(seqBefore + 2L) // Mark even (write committed)
    }

    fun submitFloatPcm(interleaved: FloatArray, length: Int, sampleRateHz: Int, channelCount: Int) {
        val safeLen = min(length, interleaved.size)
        if (safeLen <= 0 || channelCount <= 0) return
        val clampedSr = sampleRateHz.coerceIn(8000, 192000)
        val genAtStart = resetGeneration.get()
        val discAtStart = discontinuitySeq.get()

        val seqBefore = writeSeq.get()
        writeSeq.set(seqBefore + 1L) // Mark odd (write in progress)

        var total = totalFramesWritten.get()
        if (this.sampleRateHz != clampedSr) {
            this.sampleRateHz = clampedSr
            epochStartFrame = total
            streamEpoch.incrementAndGet()
        }
        val ch = channelCount.coerceAtLeast(1)
        var i = 0
        while (i + ch - 1 < safeLen) {
            val l = sanitizeUnitFloat(interleaved[i])
            val r = if (ch >= 2) sanitizeUnitFloat(interleaved[i + 1]) else l
            val slot = (total and RING_MASK_LONG).toInt()
            leftRing[slot] = l
            rightRing[slot] = r
            total++
            i += ch
        }
        totalFramesWritten.set(total)
        writeIndex.lazySet((total and RING_MASK_LONG).toInt())
        if (resetGeneration.get() != genAtStart) {
            epochStartFrame = total
            streamEpoch.incrementAndGet()
            hasSubmittedData = false
        } else {
            val activeEpoch = if (discontinuitySeq.get() != discAtStart) {
                epochStartFrame = total
                streamEpoch.incrementAndGet()
            } else {
                streamEpoch.get()
            }
            val nowNs = nanoTimeProvider()
            lastSubmittedTimeNs = nowNs
            hasSubmittedData = true
            val tlCount = timelineWriteCount.get()
            val tlSlot = (tlCount and TIMELINE_MASK_LONG).toInt()
            timelineEndFrame[tlSlot] = total
            timelineTimeNs[tlSlot] = nowNs
            timelineEpoch[tlSlot] = activeEpoch
            timelineWriteCount.set(tlCount + 1L)
        }
        writeSeq.set(seqBefore + 2L) // Mark even (write committed)
    }

    /**
     * Marks a stream seek / track change / processor flush without clearing audio output or
     * blocking the audio thread so oscilloscopes never mix pre-seek and post-seek sweeps.
     */
    fun onStreamDiscontinuity() {
        discontinuitySeq.incrementAndGet()
        epochStartFrame = totalFramesWritten.get()
        streamEpoch.incrementAndGet()
        // A seek or track change starts a new signal history; do not carry the previous
        // track's smoothed bass/mid/treble energy into the new delayed stream.
        clearFftSmoothingPending = true
    }

    /**
     * Non-blocking logical reset safe to call from the UI thread without racing against
     * active audio-thread ring writes or GL-thread FFT smoothing fields.
     */
    fun reset() {
        resetGeneration.incrementAndGet()
        hasSubmittedData = false
        epochStartFrame = totalFramesWritten.get()
        streamEpoch.incrementAndGet()
        clearFftSmoothingPending = true
    }

    /**
     * Resolves the delayed `endFrame` inside an active seqlock read attempt.
     * Returns `-1L` when no active delayed audio window is available (either stale/paused,
     * pre-discontinuity, or still ramping up to [visualizationDelayMs]).
     */
    private fun resolveDelayedEndFrameLocked(
        nowNs: Long,
        activeDelayMs: Int,
        staleTimeoutMs: Long,
        currentEpoch: Int,
        totalWritten: Long,
        epochBase: Long
    ): Long {
        if (!hasSubmittedData || totalWritten <= epochBase) return -1L
        val staleTimeoutNs = staleTimeoutMs.coerceAtLeast(1L) * NS_PER_MS
        if (activeDelayMs <= 0) {
            val elapsedNs = nowNs - lastSubmittedTimeNs
            return if (elapsedNs in 0L..staleTimeoutNs) totalWritten else -1L
        }

        val tlCount = timelineWriteCount.get()
        if (tlCount <= 0L) return -1L

        val latestIdx = tlCount - 1L
        val latestSlot = (latestIdx and TIMELINE_MASK_LONG).toInt()
        if (timelineEpoch[latestSlot] != currentEpoch) return -1L

        val targetTimeNs = nowNs - activeDelayMs.toLong() * NS_PER_MS
        val oldestIdx = max(0L, tlCount - TIMELINE_SIZE.toLong())

        var lo = oldestIdx
        var hi = latestIdx
        var bestIdx = -1L
        while (lo <= hi) {
            val mid = lo + ((hi - lo) ushr 1)
            val slot = (mid and TIMELINE_MASK_LONG).toInt()
            if (timelineEpoch[slot] != currentEpoch) {
                lo = mid + 1L
            } else if (timelineTimeNs[slot] <= targetTimeNs) {
                bestIdx = mid
                lo = mid + 1L
            } else {
                hi = mid - 1L
            }
        }
        if (bestIdx < 0L) return -1L

        val bestSlot = (bestIdx and TIMELINE_MASK_LONG).toInt()
        val chunkTimeNs = timelineTimeNs[bestSlot]
        val ageNs = targetTimeNs - chunkTimeNs
        if (ageNs < 0L || ageNs > staleTimeoutNs) return -1L

        val candidateEndFrame = timelineEndFrame[bestSlot]
        val minRetainedFrame = max(epochBase, totalWritten - (RING_SIZE - SAFE_READ_HEADROOM).toLong())
        return if (candidateEndFrame > minRetainedFrame && candidateEndFrame <= totalWritten) {
            candidateEndFrame
        } else {
            -1L
        }
    }

    /**
     * Reads up to [requestedFrames] contiguous post-discontinuity stereo frames ending at the
     * delayed audio target into [outLeft] and [outRight] without allocating. Uses an odd/even seqlock
     * plus generation verification so concurrent producer writes or flushes never tear a frame window.
     */
    fun readLatestStereoWindow(
        requestedFrames: Int,
        outLeft: FloatArray,
        outRight: FloatArray,
        outMeta: StereoSnapshotMeta,
        staleTimeoutMs: Long = 240L
    ): Int {
        val maxOut = min(requestedFrames, min(outLeft.size, outRight.size))
            .coerceIn(0, RING_SIZE - SAFE_READ_HEADROOM)
        val nowNs = nanoTimeProvider()
        val activeDelayMs = visualizationDelayMs

        if (!hasSubmittedData || maxOut <= 0) {
            outMeta.frameCount = 0
            outMeta.sampleRateHz = sampleRateHz
            outMeta.streamEpoch = streamEpoch.get()
            outMeta.endFrameIndex = totalFramesWritten.get()
            outMeta.isActiveSignal = false
            outMeta.hasContinuityOverlap = false
            return 0
        }

        for (attempt in 0 until 6) {
            val seq1 = writeSeq.get()
            if ((seq1 and 1L) != 0L) continue
            val gen1 = resetGeneration.get()
            val disc1 = discontinuitySeq.get()

            val sr = sampleRateHz
            val epoch = streamEpoch.get()
            val totalWritten = totalFramesWritten.get()
            val epochBase = epochStartFrame
            val endFrame = resolveDelayedEndFrameLocked(
                nowNs = nowNs,
                activeDelayMs = activeDelayMs,
                staleTimeoutMs = staleTimeoutMs,
                currentEpoch = epoch,
                totalWritten = totalWritten,
                epochBase = epochBase
            )
            if (endFrame <= 0L) {
                val seq2 = writeSeq.get()
                if (seq2 != seq1 || gen1 != resetGeneration.get() || disc1 != discontinuitySeq.get()) continue
                outMeta.frameCount = 0
                outMeta.sampleRateHz = sr
                outMeta.streamEpoch = epoch
                outMeta.endFrameIndex = totalWritten
                outMeta.isActiveSignal = false
                outMeta.hasContinuityOverlap = false
                return 0
            }

            val minRetainedFrame = max(epochBase, totalWritten - (RING_SIZE - SAFE_READ_HEADROOM).toLong())
            val contiguousAvailable = (endFrame - minRetainedFrame).coerceIn(0L, (RING_SIZE - SAFE_READ_HEADROOM).toLong())
            val count = min(maxOut.toLong(), contiguousAvailable).toInt()
            if (count <= 0) {
                val seq2 = writeSeq.get()
                if (seq2 != seq1) continue
                outMeta.frameCount = 0
                outMeta.sampleRateHz = sr
                outMeta.streamEpoch = epoch
                outMeta.endFrameIndex = endFrame
                outMeta.isActiveSignal = false
                outMeta.hasContinuityOverlap = false
                return 0
            }

            val startFrame = endFrame - count
            for (i in 0 until count) {
                val slot = ((startFrame + i) and RING_MASK_LONG).toInt()
                outLeft[i] = leftRing[slot]
                outRight[i] = rightRing[slot]
            }

            val seq2 = writeSeq.get()
            val endAfter = totalFramesWritten.get()
            if (seq1 == seq2 &&
                gen1 == resetGeneration.get() &&
                disc1 == discontinuitySeq.get() &&
                endAfter >= startFrame &&
                (endAfter - startFrame) <= (RING_SIZE - 64).toLong()
            ) {
                outMeta.frameCount = count
                outMeta.sampleRateHz = sr
                outMeta.streamEpoch = epoch
                outMeta.endFrameIndex = endFrame
                outMeta.isActiveSignal = true
                outMeta.hasContinuityOverlap = false
                return count
            }
        }

        outMeta.frameCount = 0
        outMeta.sampleRateHz = sampleRateHz
        outMeta.streamEpoch = streamEpoch.get()
        outMeta.endFrameIndex = totalFramesWritten.get()
        outMeta.isActiveSignal = false
        outMeta.hasContinuityOverlap = false
        return 0
    }

    /**
     * Reads the exact contiguous stereo delta written up to the current delayed target frame
     * since [lastFrameIndex] (including 1 overlap sample when contiguous so connected XY traces
     * never have inter-frame gaps).
     */
    fun readStereoDeltaWindow(
        lastFrameIndex: Long,
        lastEpoch: Int,
        maxFrames: Int,
        defaultSeedFrames: Int,
        outLeft: FloatArray,
        outRight: FloatArray,
        outMeta: StereoSnapshotMeta,
        staleTimeoutMs: Long = 240L
    ): Int {
        val cap = min(maxFrames, min(outLeft.size, outRight.size))
            .coerceIn(0, RING_SIZE - SAFE_READ_HEADROOM)
        val nowNs = nanoTimeProvider()
        val activeDelayMs = visualizationDelayMs

        if (!hasSubmittedData || cap <= 0) {
            outMeta.frameCount = 0
            outMeta.sampleRateHz = sampleRateHz
            outMeta.streamEpoch = streamEpoch.get()
            outMeta.endFrameIndex = totalFramesWritten.get()
            outMeta.isActiveSignal = false
            outMeta.hasContinuityOverlap = false
            return 0
        }

        for (attempt in 0 until 6) {
            val seq1 = writeSeq.get()
            if ((seq1 and 1L) != 0L) continue
            val gen1 = resetGeneration.get()
            val disc1 = discontinuitySeq.get()

            val sr = sampleRateHz
            val currentEpoch = streamEpoch.get()
            val totalWritten = totalFramesWritten.get()
            val epochBase = epochStartFrame
            val endFrame = resolveDelayedEndFrameLocked(
                nowNs = nowNs,
                activeDelayMs = activeDelayMs,
                staleTimeoutMs = staleTimeoutMs,
                currentEpoch = currentEpoch,
                totalWritten = totalWritten,
                epochBase = epochBase
            )
            if (endFrame <= 0L) {
                val seq2 = writeSeq.get()
                if (seq2 != seq1 || gen1 != resetGeneration.get() || disc1 != discontinuitySeq.get()) continue
                outMeta.frameCount = 0
                outMeta.sampleRateHz = sr
                outMeta.streamEpoch = currentEpoch
                outMeta.endFrameIndex = totalWritten
                outMeta.isActiveSignal = false
                outMeta.hasContinuityOverlap = false
                return 0
            }

            val minRetainedFrame = max(epochBase, totalWritten - (RING_SIZE - SAFE_READ_HEADROOM).toLong())
            val contiguousAvailable = (endFrame - minRetainedFrame).coerceIn(0L, (RING_SIZE - SAFE_READ_HEADROOM).toLong())
            if (contiguousAvailable <= 0L) {
                val seq2 = writeSeq.get()
                if (seq2 != seq1) continue
                outMeta.frameCount = 0
                outMeta.sampleRateHz = sr
                outMeta.streamEpoch = currentEpoch
                outMeta.endFrameIndex = endFrame
                outMeta.isActiveSignal = false
                outMeta.hasContinuityOverlap = false
                return 0
            }

            val canContinue = currentEpoch == lastEpoch &&
                lastFrameIndex > minRetainedFrame &&
                lastFrameIndex <= endFrame &&
                (totalWritten - (lastFrameIndex - 1L)) <= (RING_SIZE - SAFE_READ_HEADROOM).toLong()

            val startFrame: Long
            val overlap: Boolean
            if (canContinue) {
                val delta = endFrame - lastFrameIndex
                if (delta <= 0L) {
                    val seq2 = writeSeq.get()
                    if (seq2 != seq1) continue
                    outMeta.frameCount = 0
                    outMeta.sampleRateHz = sr
                    outMeta.streamEpoch = currentEpoch
                    outMeta.endFrameIndex = endFrame
                    outMeta.isActiveSignal = true
                    outMeta.hasContinuityOverlap = false
                    return 0
                }
                if (delta + 1L <= cap.toLong()) {
                    startFrame = lastFrameIndex - 1L
                    overlap = true
                } else {
                    startFrame = endFrame - min(cap.toLong(), contiguousAvailable)
                    overlap = false
                }
            } else {
                val seed = min(cap.toLong(), min(defaultSeedFrames.toLong(), contiguousAvailable))
                startFrame = endFrame - seed
                overlap = false
            }

            val count = (endFrame - startFrame).toInt().coerceIn(0, cap)
            for (i in 0 until count) {
                val slot = ((startFrame + i) and RING_MASK_LONG).toInt()
                outLeft[i] = leftRing[slot]
                outRight[i] = rightRing[slot]
            }

            val seq2 = writeSeq.get()
            val endAfter = totalFramesWritten.get()
            if (seq1 == seq2 &&
                gen1 == resetGeneration.get() &&
                disc1 == discontinuitySeq.get() &&
                endAfter >= startFrame &&
                (endAfter - startFrame) <= (RING_SIZE - 64).toLong()
            ) {
                outMeta.frameCount = count
                outMeta.sampleRateHz = sr
                outMeta.streamEpoch = currentEpoch
                outMeta.endFrameIndex = endFrame
                outMeta.isActiveSignal = true
                outMeta.hasContinuityOverlap = overlap
                return count
            }
        }

        outMeta.frameCount = 0
        outMeta.sampleRateHz = sampleRateHz
        outMeta.streamEpoch = streamEpoch.get()
        outMeta.endFrameIndex = totalFramesWritten.get()
        outMeta.isActiveSignal = false
        outMeta.hasContinuityOverlap = false
        return 0
    }

    /**
     * Reads the delayed 512 stereo samples, computes the FFT, and returns normalized
     * frequency bands (`bass`, `mid`, `treb`, `*_att`) + RMS level, optionally filling
     * [outSpectrum] with normalized FFT bin amplitudes for shader audio textures.
     */
    fun analyzeFrame(
        audioSensitivity: Float,
        beatSensitivity: Float,
        outWaveformL: FloatArray,
        outWaveformR: FloatArray,
        staleTimeoutMs: Long = 220L,
        outSpectrum: FloatArray? = null
    ): AudioAnalysisFrame {
        if (clearFftSmoothingPending) {
            clearFftSmoothingPending = false
            smoothedBass = 0f
            smoothedMid = 0f
            smoothedTreb = 0f
            bassAtt = 0f
            midAtt = 0f
            trebAtt = 0f
        }

        val nowNs = nanoTimeProvider()
        val activeDelayMs = visualizationDelayMs
        var sr = sampleRateHz

        var sumSq = 0f
        val waveLen = min(outWaveformL.size, FFT_SIZE)
        var captured = false
        var activeResolved = hasSubmittedData
        if (activeResolved) {
            for (attempt in 0 until 6) {
                val seq1 = writeSeq.get()
                if ((seq1 and 1L) != 0L) continue
                val gen1 = resetGeneration.get()
                val disc1 = discontinuitySeq.get()
                sr = sampleRateHz
                val currentEpoch = streamEpoch.get()
                val totalWritten = totalFramesWritten.get()
                val epochBase = epochStartFrame
                val endTotal = resolveDelayedEndFrameLocked(
                    nowNs = nowNs,
                    activeDelayMs = activeDelayMs,
                    staleTimeoutMs = staleTimeoutMs,
                    currentEpoch = currentEpoch,
                    totalWritten = totalWritten,
                    epochBase = epochBase
                )
                if (endTotal <= 0L) {
                    val seq2 = writeSeq.get()
                    if (seq2 != seq1 || gen1 != resetGeneration.get() || disc1 != discontinuitySeq.get()) continue
                    activeResolved = false
                    break
                }
                val minRetainedFrame = max(epochBase, totalWritten - (RING_SIZE - SAFE_READ_HEADROOM).toLong())
                if (endTotal - minRetainedFrame < FFT_SIZE.toLong()) {
                    val seq2 = writeSeq.get()
                    if (seq2 != seq1 || gen1 != resetGeneration.get() || disc1 != discontinuitySeq.get()) continue
                    activeResolved = false
                    break
                }
                val startTotal = endTotal - FFT_SIZE
                var localSumSq = 0f
                for (i in 0 until FFT_SIZE) {
                    val slot = ((startTotal + i) and RING_MASK_LONG).toInt()
                    val l = leftRing[slot]
                    val r = rightRing[slot]
                    if (i < waveLen) {
                        outWaveformL[i] = l
                        outWaveformR[i] = r
                    }
                    val mono = 0.5f * (l + r)
                    localSumSq += mono * mono
                    fftReal[i] = mono * hannWindow[i]
                    fftImag[i] = 0f
                }
                val endAfter = totalFramesWritten.get()
                if (writeSeq.get() == seq1 &&
                    gen1 == resetGeneration.get() &&
                    disc1 == discontinuitySeq.get() &&
                    endAfter >= startTotal &&
                    (endAfter - startTotal) <= (RING_SIZE - 64).toLong()
                ) {
                    sumSq = localSumSq
                    captured = true
                    break
                }
            }
        }

        if (!activeResolved || !captured) {
            // Smoothly decay levels to zero when paused, silent, or waiting for initial delay window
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

    /**
     * Thread-safe logarithmic spectrum analyzer readout for Jetpack Compose UI analyzers
     * (Equalizer & Now Playing). Uses its own lock-guarded FFT workspace independent of the GL thread.
     * Returns true while active audio or trailing decay energy remains non-zero.
     */
    fun readLogSpectrumBars(
        outBands: FloatArray,
        sensitivity: Float = 1.0f,
        staleTimeoutMs: Long = 220L
    ): Boolean = synchronized(uiSpectrumLock) {
        val barCount = outBands.size.coerceIn(0, uiBandSmoothed.size)
        if (barCount <= 0) return@synchronized false

        val currentResetGen = resetGeneration.get()
        val currentDiscontinuitySeq = discontinuitySeq.get()
        if (currentResetGen != lastUiResetGeneration) {
            lastUiResetGeneration = currentResetGen
            uiBandSmoothed.fill(0f)
        }
        if (currentDiscontinuitySeq != lastUiDiscontinuitySeq) {
            lastUiDiscontinuitySeq = currentDiscontinuitySeq
            uiBandSmoothed.fill(0f)
        }

        val nowNs = nanoTimeProvider()
        val activeDelayMs = visualizationDelayMs

        if (!hasSubmittedData) {
            var anyActive = false
            for (b in 0 until barCount) {
                val decayed = uiBandSmoothed[b] * 0.72f
                uiBandSmoothed[b] = if (decayed < 0.008f) 0f else decayed
                outBands[b] = uiBandSmoothed[b]
                if (outBands[b] > 0f) anyActive = true
            }
            return@synchronized anyActive
        }

        var sr = sampleRateHz
        var captured = false
        for (attempt in 0 until 6) {
            val seq1 = writeSeq.get()
            if ((seq1 and 1L) != 0L) continue
            val gen1 = resetGeneration.get()
            val disc1 = discontinuitySeq.get()
            sr = sampleRateHz
            val currentEpoch = streamEpoch.get()
            val totalWritten = totalFramesWritten.get()
            val epochBase = epochStartFrame
            val endTotal = resolveDelayedEndFrameLocked(
                nowNs = nowNs,
                activeDelayMs = activeDelayMs,
                staleTimeoutMs = staleTimeoutMs,
                currentEpoch = currentEpoch,
                totalWritten = totalWritten,
                epochBase = epochBase
            )
            if (endTotal <= 0L) {
                val seq2 = writeSeq.get()
                if (seq2 != seq1 || gen1 != resetGeneration.get() || disc1 != discontinuitySeq.get()) continue
                break
            }
            val minRetainedFrame = max(epochBase, totalWritten - (RING_SIZE - SAFE_READ_HEADROOM).toLong())
            if (endTotal - minRetainedFrame < FFT_SIZE.toLong()) {
                val seq2 = writeSeq.get()
                if (seq2 != seq1 || gen1 != resetGeneration.get() || disc1 != discontinuitySeq.get()) continue
                break
            }
            val startTotal = endTotal - FFT_SIZE
            for (i in 0 until FFT_SIZE) {
                val slot = ((startTotal + i) and RING_MASK_LONG).toInt()
                val mono = 0.5f * (leftRing[slot] + rightRing[slot])
                uiFftReal[i] = mono * hannWindow[i]
                uiFftImag[i] = 0f
            }
            val endAfter = totalFramesWritten.get()
            if (writeSeq.get() == seq1 &&
                gen1 == resetGeneration.get() &&
                disc1 == discontinuitySeq.get() &&
                endAfter >= startTotal &&
                (endAfter - startTotal) <= (RING_SIZE - 64).toLong()
            ) {
                captured = true
                break
            }
        }

        if (!captured) {
            val latestResetGen = resetGeneration.get()
            if (latestResetGen != lastUiResetGeneration) {
                lastUiResetGeneration = latestResetGen
                uiBandSmoothed.fill(0f)
                outBands.fill(0f, 0, barCount)
                return@synchronized false
            }
            var anyActive = false
            for (b in 0 until barCount) {
                val decayed = uiBandSmoothed[b] * 0.72f
                uiBandSmoothed[b] = if (decayed < 0.008f) 0f else decayed
                outBands[b] = uiBandSmoothed[b]
                if (outBands[b] > 0f) anyActive = true
            }
            return@synchronized anyActive
        }

        computeRadix2Fft(uiFftReal, uiFftImag)

        val binHz = sr.toFloat() / FFT_SIZE.toFloat()
        val half = FFT_SIZE / 2
        val scale = 2.0f / FFT_SIZE.toFloat()
        val gain = sensitivity.coerceIn(0.4f, 2.5f)
        val minFreq = 32.0
        val maxFreq = 16000.0
        val ratio = maxFreq / minFreq
        var anyNonZero = false

        for (b in 0 until barCount) {
            val fLow = minFreq * ratio.pow(b.toDouble() / barCount.toDouble())
            val fHigh = minFreq * ratio.pow((b + 1).toDouble() / barCount.toDouble())
            val binStart = max(1, (fLow / binHz.toDouble()).toInt())
            val binEnd = min(half - 1, max(binStart, (fHigh / binHz.toDouble()).toInt()))

            var peakMag = 0f
            var sumMag = 0f
            var count = 0
            for (k in binStart..binEnd) {
                val mag = hypot(uiFftReal[k], uiFftImag[k]) * scale
                if (mag > peakMag) peakMag = mag
                sumMag += mag
                count++
            }
            val avgMag = if (count > 0) sumMag / count.toFloat() else 0f
            val combined = avgMag * 0.55f + peakMag * 0.45f
            // High-frequency perceptual boost for cleaner full-range visual balance
            val tilt = 1.0f + (b.toFloat() / barCount.toFloat()) * 1.15f
            val normalized = (ln(1f + combined * 22.0f * gain * tilt) / 2.6f).coerceIn(0f, 1f)

            val prev = uiBandSmoothed[b]
            val smoothed = if (normalized > prev) {
                prev * 0.25f + normalized * 0.75f
            } else {
                prev * 0.76f + normalized * 0.24f
            }
            uiBandSmoothed[b] = if (smoothed < 0.008f) 0f else smoothed
            outBands[b] = uiBandSmoothed[b]
            if (outBands[b] > 0f) anyNonZero = true
        }

        return@synchronized anyNonZero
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
