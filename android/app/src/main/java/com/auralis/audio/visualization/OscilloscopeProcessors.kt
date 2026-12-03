package com.auralis.audio.visualization

import com.auralis.audio.domain.model.OscilloscopeChannelDisplay
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.OscilloscopeTriggerSlope
import com.auralis.audio.domain.model.OscilloscopeTriggerSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class OscilloscopeSignalMetrics(
    val peakLeft: Float = 0f,
    val peakRight: Float = 0f,
    val rmsLeft: Float = 0f,
    val rmsRight: Float = 0f,
    val stereoCorrelation: Float = 0f,
    val estimatedFreqHz: Float = 0f
)

object OscilloscopeMetricsCalculator {

    private const val SILENCE_EPS = 1e-6f

    fun computeMetrics(
        left: FloatArray,
        right: FloatArray,
        length: Int,
        sampleRateHz: Int,
        freqSourceChannel: FloatArray = left
    ): OscilloscopeSignalMetrics {
        val n = min(length, min(left.size, right.size))
        if (n <= 0) return OscilloscopeSignalMetrics()

        var peakL = 0f
        var peakR = 0f
        var sumSqL = 0.0
        var sumSqR = 0.0
        var sumLR = 0.0

        for (i in 0 until n) {
            val lRaw = left[i]
            val rRaw = right[i]
            val l = if (lRaw.isFinite()) lRaw else 0f
            val r = if (rRaw.isFinite()) rRaw else 0f
            val al = abs(l)
            val ar = abs(r)
            if (al > peakL) peakL = al
            if (ar > peakR) peakR = ar
            sumSqL += l.toDouble() * l.toDouble()
            sumSqR += r.toDouble() * r.toDouble()
            sumLR += l.toDouble() * r.toDouble()
        }

        val rmsL = sqrt(sumSqL / n).toFloat().coerceIn(0f, 1.5f)
        val rmsR = sqrt(sumSqR / n).toFloat().coerceIn(0f, 1.5f)
        val denom = sqrt(sumSqL * sumSqR)
        val correlation = if (denom > 1e-9) {
            (sumLR / denom).toFloat().coerceIn(-1f, 1f)
        } else {
            0f
        }

        val freqHz = estimateFrequencyHz(
            samples = freqSourceChannel,
            length = min(n, freqSourceChannel.size),
            sampleRateHz = sampleRateHz,
            rmsHint = max(rmsL, rmsR)
        )

        return OscilloscopeSignalMetrics(
            peakLeft = peakL.coerceIn(0f, 1.5f),
            peakRight = peakR.coerceIn(0f, 1.5f),
            rmsLeft = rmsL,
            rmsRight = rmsR,
            stereoCorrelation = correlation,
            estimatedFreqHz = freqHz
        )
    }

    fun estimateFrequencyHz(
        samples: FloatArray,
        length: Int,
        sampleRateHz: Int,
        rmsHint: Float = -1f
    ): Float {
        val n = min(length, samples.size)
        if (n < 16 || sampleRateHz <= 0) return 0f

        val rms = if (rmsHint >= 0f) {
            rmsHint
        } else {
            var sumSq = 0.0
            for (i in 0 until n) {
                val v = if (samples[i].isFinite()) samples[i] else 0f
                sumSq += v * v
            }
            sqrt(sumSq / n).toFloat()
        }

        if (rms < 0.002f) return 0f

        val hyst = max(0.004f, rms * 0.15f)
        var armed = samples[0] < -hyst
        var firstCrossing = -1f
        var lastCrossing = -1f
        var cycles = 0

        for (i in 1 until n) {
            val prev = if (samples[i - 1].isFinite()) samples[i - 1] else 0f
            val curr = if (samples[i].isFinite()) samples[i] else 0f
            if (!armed && prev < -hyst) {
                armed = true
            }
            if (armed && prev < 0f && curr >= 0f) {
                val diff = curr - prev
                val frac = if (abs(diff) > SILENCE_EPS) (-prev / diff).coerceIn(0f, 1f) else 0f
                val exactPos = (i - 1).toFloat() + frac
                if (firstCrossing < 0f) {
                    firstCrossing = exactPos
                } else {
                    lastCrossing = exactPos
                    cycles++
                }
                armed = false
            }
        }

        if (cycles < 1 || lastCrossing <= firstCrossing) return 0f
        val avgPeriodSamples = (lastCrossing - firstCrossing) / cycles.toFloat()
        if (avgPeriodSamples <= 1.5f) return 0f
        val freq = sampleRateHz.toFloat() / avgPeriodSamples
        return if (freq in 15f..22000f) freq else 0f
    }
}

class ClassicTraceOutput(
    maxPoints: Int = ClassicOscilloscopeProcessor.MAX_OUTPUT_POINTS
) {
    val primaryX = FloatArray(maxPoints)
    val primaryY = FloatArray(maxPoints)
    val secondaryX = FloatArray(maxPoints)
    val secondaryY = FloatArray(maxPoints)
    var pointCount: Int = 0
    var drawSecondary: Boolean = false
    var triggered: Boolean = false
    var triggerSampleOffset: Int = 0
    var triggerSubSampleFrac: Float = 0f
    var displaySamples: Int = 0
    var effectiveTimebaseMsPerDiv: Float = 0f
    var metrics: OscilloscopeSignalMetrics = OscilloscopeSignalMetrics()
}

/**
 * Pure-Kotlin real-time time-domain (X-T) oscilloscope DSP processor.
 * Zero heap allocations per frame. Handles rising/falling edge triggering with hysteresis,
 * sub-sample linear interpolation for phase stability, Catmull-Rom smooth trace at fast
 * timebases, and min-max envelope decimation at slow timebases so transients never alias.
 */
class ClassicOscilloscopeProcessor(
    maxInputFrames: Int = MAX_INPUT_FRAMES
) {
    companion object {
        const val HORIZONTAL_DIVS = 10
        const val VERTICAL_DIVS = 8
        const val VERTICAL_NDC_SCALE = 0.88f
        const val PRE_TRIGGER_RATIO = 0.20f
        const val MAX_OUTPUT_POINTS = 1024
        const val MAX_INPUT_FRAMES = AudioSpectrumAnalyzer.RING_SIZE
        private const val SILENCE_PEAK_THRESHOLD = 0.0012f
        private const val SILENCE_RMS_THRESHOLD = 0.0004f
    }

    private val triggerBuffer = FloatArray(maxInputFrames.coerceAtLeast(64))
    private val primarySourceBuffer = FloatArray(maxInputFrames.coerceAtLeast(64))
    private val secondarySourceBuffer = FloatArray(maxInputFrames.coerceAtLeast(64))

    fun computeDisplaySampleCount(timebaseMsPerDiv: Float, sampleRateHz: Int): Int {
        val clampedTb = if (timebaseMsPerDiv.isFinite()) {
            timebaseMsPerDiv.coerceIn(
                OscilloscopeSettings.MIN_TIMEBASE_MS_PER_DIV,
                OscilloscopeSettings.MAX_TIMEBASE_MS_PER_DIV
            )
        } else {
            2.0f
        }
        val totalWindowSec = (clampedTb * HORIZONTAL_DIVS) / 1000.0
        val maxWindow = (triggerBuffer.size - 256).coerceAtLeast(16)
        return (totalWindowSec * sampleRateHz.coerceIn(8000, 192000))
            .roundToInt()
            .coerceIn(16, maxWindow)
    }

    fun process(
        left: FloatArray,
        right: FloatArray,
        availableFrames: Int,
        sampleRateHz: Int,
        settings: OscilloscopeSettings,
        out: ClassicTraceOutput
    ) {
        val safeSr = sampleRateHz.coerceIn(8000, 192000)
        val safeAvail = min(availableFrames, min(left.size, right.size)).coerceIn(0, triggerBuffer.size)
        val displaySamples = computeDisplaySampleCount(settings.timebaseMsPerDiv, safeSr)
        out.displaySamples = displaySamples

        if (safeAvail < 4) {
            emitFlatZeroLine(out)
            out.effectiveTimebaseMsPerDiv = (displaySamples.toFloat() * 1000f) / (HORIZONTAL_DIVS.toFloat() * safeSr.toFloat())
            out.metrics = OscilloscopeSignalMetrics()
            out.triggered = false
            out.triggerSampleOffset = 0
            out.triggerSubSampleFrac = 0f
            return
        }

        val gain = settings.amplitudeGain.coerceIn(OscilloscopeSettings.MIN_GAIN, OscilloscopeSettings.MAX_GAIN)

        // Populate trigger channel & display channel(s) without allocating
        var trigPeak = 0f
        var trigSumSq = 0.0
        for (i in 0 until safeAvail) {
            val lRaw = left[i]
            val rRaw = right[i]
            val l = if (lRaw.isFinite()) lRaw else 0f
            val r = if (rRaw.isFinite()) rRaw else 0f
            val t = when (settings.triggerSource) {
                OscilloscopeTriggerSource.LEFT -> l
                OscilloscopeTriggerSource.RIGHT -> r
                OscilloscopeTriggerSource.MONO_SUM -> 0.5f * (l + r)
            }
            triggerBuffer[i] = t
            val at = abs(t)
            if (at > trigPeak) trigPeak = at
            trigSumSq += t * t

            when (settings.channelDisplay) {
                OscilloscopeChannelDisplay.DUAL_CHANNEL -> {
                    primarySourceBuffer[i] = l
                    secondarySourceBuffer[i] = r
                }
                OscilloscopeChannelDisplay.LEFT_ONLY -> {
                    primarySourceBuffer[i] = l
                }
                OscilloscopeChannelDisplay.RIGHT_ONLY -> {
                    primarySourceBuffer[i] = r
                }
                OscilloscopeChannelDisplay.MONO_SUM -> {
                    primarySourceBuffer[i] = 0.5f * (l + r)
                }
            }
        }

        val metricsWindow = min(safeAvail, max(displaySamples, 1024))
        val metricsOffset = safeAvail - metricsWindow
        val freqWindow = min(safeAvail, max(metricsWindow, (safeSr / 15).coerceIn(1024, 16384)))
        val freqOffset = safeAvail - freqWindow
        // Compute metrics over recent slice
        var peakL = 0f
        var peakR = 0f
        var sumSqL = 0.0
        var sumSqR = 0.0
        var sumLR = 0.0
        for (i in metricsOffset until safeAvail) {
            val l = if (left[i].isFinite()) left[i] else 0f
            val r = if (right[i].isFinite()) right[i] else 0f
            val al = abs(l)
            val ar = abs(r)
            if (al > peakL) peakL = al
            if (ar > peakR) peakR = ar
            sumSqL += l * l
            sumSqR += r * r
            sumLR += l.toDouble() * r.toDouble()
        }
        val rmsL = sqrt(sumSqL / metricsWindow).toFloat().coerceIn(0f, 1.5f)
        val rmsR = sqrt(sumSqR / metricsWindow).toFloat().coerceIn(0f, 1.5f)
        val denom = sqrt(sumSqL * sumSqR)
        val correlation = if (denom > 1e-9) (sumLR / denom).toFloat().coerceIn(-1f, 1f) else 0f
        val trigRms = sqrt(trigSumSq / safeAvail).toFloat()

        // Frequency estimation over a wider slice so low frequencies work even at fast timebases
        val estFreq = estimateSliceFrequency(
            buf = triggerBuffer,
            start = freqOffset,
            end = safeAvail,
            sampleRateHz = safeSr,
            rmsHint = max(rmsL, rmsR)
        )

        out.metrics = OscilloscopeSignalMetrics(
            peakLeft = peakL.coerceIn(0f, 1.5f),
            peakRight = peakR.coerceIn(0f, 1.5f),
            rmsLeft = rmsL,
            rmsRight = rmsR,
            stereoCorrelation = correlation,
            estimatedFreqHz = estFreq
        )

        val drawSecondary = settings.channelDisplay == OscilloscopeChannelDisplay.DUAL_CHANNEL
        out.drawSecondary = drawSecondary

        // Silence guard -> auto-trigger smoothly near zero
        val isSilent = trigPeak < SILENCE_PEAK_THRESHOLD || trigRms < SILENCE_RMS_THRESHOLD

        val effectiveWindow = min(displaySamples, safeAvail)
        out.displaySamples = effectiveWindow
        out.effectiveTimebaseMsPerDiv =
            (effectiveWindow.toFloat() * 1000f) / (HORIZONTAL_DIVS.toFloat() * safeSr.toFloat())
        val preSamples = (effectiveWindow * PRE_TRIGGER_RATIO).roundToInt().coerceIn(1, effectiveWindow - 2)
        val postSamples = effectiveWindow - preSamples

        // Target trigger amplitude corresponds to the graticule trigger line divided by gain
        val targetLevel = (settings.triggerLevel.coerceIn(-0.95f, 0.95f) / gain).coerceIn(-0.98f, 0.98f)
        val hysteresis = max(0.012f / gain, trigRms * 0.14f).coerceIn(0.004f, 0.08f)

        var triggered = false
        var triggerIdx = safeAvail - postSamples
        var triggerFrac = 0f

        if (!isSilent && safeAvail >= effectiveWindow) {
            val earliestIdx = preSamples + 1
            val latestIdx = safeAvail - postSamples - 1
            if (latestIdx >= earliestIdx) {
                val found = findMostRecentTrigger(
                    buf = triggerBuffer,
                    earliestIdx = earliestIdx,
                    latestIdx = latestIdx,
                    targetLevel = targetLevel,
                    hysteresis = hysteresis,
                    slope = settings.triggerSlope
                )
                if (found >= 0) {
                    val prev = triggerBuffer[found - 1]
                    val curr = triggerBuffer[found]
                    val denomCross = curr - prev
                    triggerFrac = if (abs(denomCross) > 1e-6f) {
                        ((targetLevel - prev) / denomCross).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    triggerIdx = found - 1
                    triggered = true
                }
            }
        }

        val startFloat: Float = if (triggered) {
            (triggerIdx.toFloat() + triggerFrac - preSamples.toFloat())
                .coerceIn(0f, max(0, safeAvail - effectiveWindow).toFloat())
        } else {
            max(0, safeAvail - effectiveWindow).toFloat()
        }

        out.triggered = triggered
        out.triggerSampleOffset = if (triggered) triggerIdx else 0
        out.triggerSubSampleFrac = if (triggered) triggerFrac else 0f

        resampleTrace(
            primarySrc = primarySourceBuffer,
            secondarySrc = secondarySourceBuffer,
            available = safeAvail,
            startFloat = startFloat,
            windowSamples = effectiveWindow,
            gain = gain,
            drawSecondary = drawSecondary,
            out = out
        )
    }

    private fun findMostRecentTrigger(
        buf: FloatArray,
        earliestIdx: Int,
        latestIdx: Int,
        targetLevel: Float,
        hysteresis: Float,
        slope: OscilloscopeTriggerSlope
    ): Int {
        // Scan backward from latestIdx to earliestIdx for the freshest Schmitt-hysteresis crossing.
        val lookbackLimit = 4096
        for (i in latestIdx downTo earliestIdx) {
            val prev = buf[i - 1]
            val curr = buf[i]
            val crossed = when (slope) {
                OscilloscopeTriggerSlope.RISING -> prev < targetLevel && curr >= targetLevel
                OscilloscopeTriggerSlope.FALLING -> prev > targetLevel && curr <= targetLevel
            }
            if (!crossed) continue

            // Walk backward to verify signal first reached the armed hysteresis zone without
            // re-crossing targetLevel in between (prevents threshold noise double-triggers).
            val checkStart = max(0, i - lookbackLimit)
            var armed = false
            for (k in (i - 1) downTo checkStart) {
                val sample = buf[k]
                val reCrossedWithoutArming = when (slope) {
                    OscilloscopeTriggerSlope.RISING -> sample >= targetLevel
                    OscilloscopeTriggerSlope.FALLING -> sample <= targetLevel
                }
                if (reCrossedWithoutArming) {
                    break
                }
                val ok = when (slope) {
                    OscilloscopeTriggerSlope.RISING -> sample <= targetLevel - hysteresis
                    OscilloscopeTriggerSlope.FALLING -> sample >= targetLevel + hysteresis
                }
                if (ok) {
                    armed = true
                    break
                }
            }
            if (armed) return i
        }
        return -1
    }

    private fun resampleTrace(
        primarySrc: FloatArray,
        secondarySrc: FloatArray,
        available: Int,
        startFloat: Float,
        windowSamples: Int,
        gain: Float,
        drawSecondary: Boolean,
        out: ClassicTraceOutput
    ) {
        if (windowSamples <= 2) {
            emitFlatZeroLine(out)
            return
        }

        val yScale = gain * VERTICAL_NDC_SCALE

        if (windowSamples <= 256) {
            // Smooth Catmull-Rom upsampling for ultra-clean curves on fast timebases
            val outCount = min(MAX_OUTPUT_POINTS, max(256, windowSamples * 4))
            val maxSampleIdx = available - 1
            val span = (windowSamples - 1).toFloat()
            for (i in 0 until outCount) {
                val u = i.toFloat() / (outCount - 1).toFloat()
                val xNdc = -1f + 2f * u
                val pos = (startFloat + u * span).coerceIn(0f, maxSampleIdx.toFloat())
                out.primaryX[i] = xNdc
                out.primaryY[i] = (catmullRomSample(primarySrc, available, pos) * yScale)
                    .coerceIn(-1.15f, 1.15f)
                if (drawSecondary) {
                    out.secondaryX[i] = xNdc
                    out.secondaryY[i] = (catmullRomSample(secondarySrc, available, pos) * yScale)
                        .coerceIn(-1.15f, 1.15f)
                }
            }
            out.pointCount = outCount
            out.drawSecondary = drawSecondary
        } else if (windowSamples <= MAX_OUTPUT_POINTS) {
            val outCount = windowSamples
            val baseStart = startFloat
            for (i in 0 until outCount) {
                val u = i.toFloat() / (outCount - 1).toFloat()
                val xNdc = -1f + 2f * u
                val pos = (baseStart + i.toFloat()).coerceIn(0f, (available - 1).toFloat())
                out.primaryX[i] = xNdc
                out.primaryY[i] = (linearSample(primarySrc, available, pos) * yScale)
                    .coerceIn(-1.15f, 1.15f)
                if (drawSecondary) {
                    out.secondaryX[i] = xNdc
                    out.secondaryY[i] = (linearSample(secondarySrc, available, pos) * yScale)
                        .coerceIn(-1.15f, 1.15f)
                }
            }
            out.pointCount = outCount
            out.drawSecondary = drawSecondary
        } else {
            // Min-max peak-envelope decimation across buckets so fast transients never alias
            val buckets = MAX_OUTPUT_POINTS / 2
            val startIdx = startFloat.roundToInt().coerceIn(0, available - 1)
            val usableSamples = min(windowSamples, available - startIdx)
            val samplesPerBucket = usableSamples.toFloat() / buckets.toFloat()
            var writeIdx = 0

            for (b in 0 until buckets) {
                val bStart = (startIdx + (b * samplesPerBucket).toInt()).coerceIn(0, available - 1)
                val bEnd = (startIdx + ((b + 1) * samplesPerBucket).toInt()).coerceIn(bStart + 1, available)
                val uCenter = (b.toFloat() + 0.5f) / buckets.toFloat()
                val xLeft = -1f + 2f * (b.toFloat() / buckets.toFloat())
                val xRight = -1f + 2f * ((b + 0.5f) / buckets.toFloat())

                var minP = Float.POSITIVE_INFINITY
                var maxP = Float.NEGATIVE_INFINITY
                var minPIdx = bStart
                var maxPIdx = bStart

                var minS = Float.POSITIVE_INFINITY
                var maxS = Float.NEGATIVE_INFINITY
                var minSIdx = bStart
                var maxSIdx = bStart

                for (s in bStart until bEnd) {
                    val vp = primarySrc[s]
                    if (vp < minP) {
                        minP = vp
                        minPIdx = s
                    }
                    if (vp > maxP) {
                        maxP = vp
                        maxPIdx = s
                    }
                    if (drawSecondary) {
                        val vs = secondarySrc[s]
                        if (vs < minS) {
                            minS = vs
                            minSIdx = s
                        }
                        if (vs > maxS) {
                            maxS = vs
                            maxSIdx = s
                        }
                    }
                }

                if (!minP.isFinite()) minP = 0f
                if (!maxP.isFinite()) maxP = 0f
                val firstP = if (minPIdx <= maxPIdx) minP else maxP
                val secondP = if (minPIdx <= maxPIdx) maxP else minP
                out.primaryX[writeIdx] = xLeft
                out.primaryY[writeIdx] = (firstP * yScale).coerceIn(-1.15f, 1.15f)
                out.primaryX[writeIdx + 1] = xRight.coerceAtLeast(-1f + 2f * uCenter)
                out.primaryY[writeIdx + 1] = (secondP * yScale).coerceIn(-1.15f, 1.15f)

                if (drawSecondary) {
                    if (!minS.isFinite()) minS = 0f
                    if (!maxS.isFinite()) maxS = 0f
                    val firstS = if (minSIdx <= maxSIdx) minS else maxS
                    val secondS = if (minSIdx <= maxSIdx) maxS else minS
                    out.secondaryX[writeIdx] = xLeft
                    out.secondaryY[writeIdx] = (firstS * yScale).coerceIn(-1.15f, 1.15f)
                    out.secondaryX[writeIdx + 1] = out.primaryX[writeIdx + 1]
                    out.secondaryY[writeIdx + 1] = (secondS * yScale).coerceIn(-1.15f, 1.15f)
                }

                writeIdx += 2
            }
            out.pointCount = writeIdx
            out.drawSecondary = drawSecondary
        }
    }

    private fun emitFlatZeroLine(out: ClassicTraceOutput) {
        out.pointCount = 2
        out.primaryX[0] = -1f
        out.primaryY[0] = 0f
        out.primaryX[1] = 1f
        out.primaryY[1] = 0f
        out.secondaryX[0] = -1f
        out.secondaryY[0] = 0f
        out.secondaryX[1] = 1f
        out.secondaryY[1] = 0f
    }

    private fun linearSample(src: FloatArray, len: Int, pos: Float): Float {
        val i0 = pos.toInt().coerceIn(0, len - 1)
        val i1 = (i0 + 1).coerceIn(0, len - 1)
        val frac = (pos - i0.toFloat()).coerceIn(0f, 1f)
        return src[i0] * (1f - frac) + src[i1] * frac
    }

    private fun catmullRomSample(src: FloatArray, len: Int, pos: Float): Float {
        val i1 = pos.toInt().coerceIn(0, len - 1)
        val t = (pos - i1.toFloat()).coerceIn(0f, 1f)
        val i0 = (i1 - 1).coerceIn(0, len - 1)
        val i2 = (i1 + 1).coerceIn(0, len - 1)
        val i3 = (i1 + 2).coerceIn(0, len - 1)
        val p0 = src[i0]
        val p1 = src[i1]
        val p2 = src[i2]
        val p3 = src[i3]
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (
            (2f * p1) +
                (-p0 + p2) * t +
                (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
                (-p0 + 3f * p1 - 3f * p2 + p3) * t3
            )
    }

    private fun estimateSliceFrequency(
        buf: FloatArray,
        start: Int,
        end: Int,
        sampleRateHz: Int,
        rmsHint: Float
    ): Float {
        val len = end - start
        if (len < 16 || sampleRateHz <= 0 || rmsHint < 0.002f) return 0f
        val hyst = max(0.004f, rmsHint * 0.15f)
        var armed = buf[start] < -hyst
        var firstCross = -1f
        var lastCross = -1f
        var cycles = 0
        for (i in (start + 1) until end) {
            val prev = buf[i - 1]
            val curr = buf[i]
            if (!armed && prev < -hyst) armed = true
            if (armed && prev < 0f && curr >= 0f) {
                val diff = curr - prev
                val frac = if (abs(diff) > 1e-6f) (-prev / diff).coerceIn(0f, 1f) else 0f
                val exact = (i - 1).toFloat() + frac
                if (firstCross < 0f) {
                    firstCross = exact
                } else {
                    lastCross = exact
                    cycles++
                }
                armed = false
            }
        }
        if (cycles < 1 || lastCross <= firstCross) return 0f
        val period = (lastCross - firstCross) / cycles.toFloat()
        if (period <= 1.5f) return 0f
        val hz = sampleRateHz.toFloat() / period
        return if (hz in 15f..22000f) hz else 0f
    }
}

class StereoXyTraceOutput(
    maxPoints: Int = StereoXyOscilloscopeProcessor.MAX_POINTS
) {
    val xNdc = FloatArray(maxPoints)
    val yNdc = FloatArray(maxPoints)
    var pointCount: Int = 0
    var scaleX: Float = 0.88f
    var scaleY: Float = 0.88f
    var metrics: OscilloscopeSignalMetrics = OscilloscopeSignalMetrics()
}

/**
 * Pure-Kotlin Stereo XY (Lissajous) vectorscope processor.
 * Maps instantaneous synchronized Left -> X and Right -> Y amplitudes with optional
 * visualization-only polarity inversion, arbitrary rotation in isotropic audio space,
 * and exact viewport aspect-ratio correction so mono is 45° and quadrature is circular.
 */
class StereoXyOscilloscopeProcessor {

    companion object {
        const val MAX_POINTS = 4096
        const val BASE_SQUARE_SCALE = 0.88f

        fun computeAspectScales(viewportWidth: Int, viewportHeight: Int): Pair<Float, Float> {
            val w = viewportWidth.coerceAtLeast(1).toFloat()
            val h = viewportHeight.coerceAtLeast(1).toFloat()
            val aspect = w / h
            return if (aspect >= 1f) {
                (BASE_SQUARE_SCALE / aspect) to BASE_SQUARE_SCALE
            } else {
                BASE_SQUARE_SCALE to (BASE_SQUARE_SCALE * aspect)
            }
        }
    }

    fun process(
        left: FloatArray,
        right: FloatArray,
        frameCount: Int,
        sampleRateHz: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        settings: OscilloscopeSettings,
        out: StereoXyTraceOutput
    ) {
        val (scaleX, scaleY) = computeAspectScales(viewportWidth, viewportHeight)
        out.scaleX = scaleX
        out.scaleY = scaleY

        val count = min(frameCount, min(left.size, right.size)).coerceIn(0, MAX_POINTS)
        if (count <= 0) {
            out.pointCount = 1
            out.xNdc[0] = 0f
            out.yNdc[0] = 0f
            out.metrics = OscilloscopeSignalMetrics()
            return
        }

        val gain = settings.xyGain.coerceIn(OscilloscopeSettings.MIN_GAIN, OscilloscopeSettings.MAX_GAIN)
        val invL = if (settings.invertLeftChannel) -1f else 1f
        val invR = if (settings.invertRightChannel) -1f else 1f
        val rotDeg = settings.xyRotationDeg.coerceIn(-180f, 180f)
        val hasRotation = abs(rotDeg) > 0.01f
        val cosR: Float
        val sinR: Float
        if (hasRotation) {
            val rad = (rotDeg.toDouble() * PI / 180.0)
            cosR = cos(rad).toFloat()
            sinR = sin(rad).toFloat()
        } else {
            cosR = 1f
            sinR = 0f
        }

        // Subsample evenly if input exceeds MAX_POINTS (typically delta <= 2048 so 1:1)
        val outCount = min(count, MAX_POINTS)
        for (i in 0 until outCount) {
            val lRaw = left[i]
            val rRaw = right[i]
            val lClean = if (lRaw.isFinite()) lRaw else 0f
            val rClean = if (rRaw.isFinite()) rRaw else 0f

            val gx = lClean * invL * gain
            val gy = rClean * invR * gain

            val rx: Float
            val ry: Float
            if (hasRotation) {
                rx = gx * cosR - gy * sinR
                ry = gx * sinR + gy * cosR
            } else {
                rx = gx
                ry = gy
            }

            // Soft clamp at 1.35x viewport bounds so high-gain signals extend crisply off-grid without NaN/Inf
            out.xNdc[i] = (rx * scaleX).coerceIn(-1.35f, 1.35f)
            out.yNdc[i] = (ry * scaleY).coerceIn(-1.35f, 1.35f)
        }
        out.pointCount = outCount
        out.metrics = OscilloscopeMetricsCalculator.computeMetrics(
            left = left,
            right = right,
            length = count,
            sampleRateHz = sampleRateHz
        )
    }
}

/**
 * Expands 2D NDC polylines into screen-space anti-aliased capsule quads (4 vertices + 6 indices
 * per segment) with exact pixel-space SDF coordinates so line thickness and round joins remain
 * identical across Android GPUs even where `glLineWidth` is capped at 1.0px.
 */
object OscilloscopeCapsuleBuilder {
    const val FLOATS_PER_VERTEX = 6 // ndcX, ndcY, localU_px, localV_px, segLen_px, radius_px
    const val MAX_SEGMENTS = 4096
    const val MAX_VERTICES = MAX_SEGMENTS * 4
    const val MAX_INDICES = MAX_SEGMENTS * 6

    fun buildPolylineCapsules(
        xs: FloatArray,
        ys: FloatArray,
        pointCount: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        traceThicknessPx: Float,
        outVertices: FloatArray,
        outIndices: ShortArray
    ): Int {
        val count = min(pointCount, min(xs.size, ys.size))
        if (count <= 0) return 0

        val w = viewportWidth.coerceAtLeast(1).toFloat()
        val h = viewportHeight.coerceAtLeast(1).toFloat()
        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val invHalfW = 1f / halfW
        val invHalfH = 1f / halfH

        val radiusPx = (traceThicknessPx.coerceIn(1f, 6f) * 0.5f)
        val aaPadPx = radiusPx + 1.6f

        var segCount = 0
        val targetSegments = if (count == 1) 1 else (count - 1).coerceAtMost(MAX_SEGMENTS)

        for (s in 0 until targetSegments) {
            val i0 = s
            val i1 = if (count == 1) 0 else s + 1
            val x0Ndc = xs[i0]
            val y0Ndc = ys[i0]
            val x1Ndc = xs[i1]
            val y1Ndc = ys[i1]
            if (!x0Ndc.isFinite() || !y0Ndc.isFinite() || !x1Ndc.isFinite() || !y1Ndc.isFinite()) {
                continue
            }

            val p0x = x0Ndc * halfW
            val p0y = y0Ndc * halfH
            val p1x = x1Ndc * halfW
            val p1y = y1Ndc * halfH

            val dx = p1x - p0x
            val dy = p1y - p0y
            val lenPx = sqrt(dx * dx + dy * dy)

            val tx: Float
            val ty: Float
            if (lenPx > 1e-4f) {
                tx = dx / lenPx
                ty = dy / lenPx
            } else {
                tx = 1f
                ty = 0f
            }
            val nx = -ty
            val ny = tx

            val vBase = segCount * 4
            val fBase = vBase * FLOATS_PER_VERTEX

            // Corner 0: p0 - t*pad - n*pad -> (-pad, -pad)
            writeVertex(
                out = outVertices,
                offset = fBase,
                ndcX = (p0x - tx * aaPadPx - nx * aaPadPx) * invHalfW,
                ndcY = (p0y - ty * aaPadPx - ny * aaPadPx) * invHalfH,
                localU = -aaPadPx,
                localV = -aaPadPx,
                segLen = lenPx,
                radius = radiusPx
            )
            // Corner 1: p0 - t*pad + n*pad -> (-pad, +pad)
            writeVertex(
                out = outVertices,
                offset = fBase + FLOATS_PER_VERTEX,
                ndcX = (p0x - tx * aaPadPx + nx * aaPadPx) * invHalfW,
                ndcY = (p0y - ty * aaPadPx + ny * aaPadPx) * invHalfH,
                localU = -aaPadPx,
                localV = aaPadPx,
                segLen = lenPx,
                radius = radiusPx
            )
            // Corner 2: p1 + t*pad - n*pad -> (len + pad, -pad)
            writeVertex(
                out = outVertices,
                offset = fBase + FLOATS_PER_VERTEX * 2,
                ndcX = (p1x + tx * aaPadPx - nx * aaPadPx) * invHalfW,
                ndcY = (p1y + ty * aaPadPx - ny * aaPadPx) * invHalfH,
                localU = lenPx + aaPadPx,
                localV = -aaPadPx,
                segLen = lenPx,
                radius = radiusPx
            )
            // Corner 3: p1 + t*pad + n*pad -> (len + pad, +pad)
            writeVertex(
                out = outVertices,
                offset = fBase + FLOATS_PER_VERTEX * 3,
                ndcX = (p1x + tx * aaPadPx + nx * aaPadPx) * invHalfW,
                ndcY = (p1y + ty * aaPadPx + ny * aaPadPx) * invHalfH,
                localU = lenPx + aaPadPx,
                localV = aaPadPx,
                segLen = lenPx,
                radius = radiusPx
            )

            val iBase = segCount * 6
            val v0 = vBase.toShort()
            val v1 = (vBase + 1).toShort()
            val v2 = (vBase + 2).toShort()
            val v3 = (vBase + 3).toShort()
            outIndices[iBase] = v0
            outIndices[iBase + 1] = v1
            outIndices[iBase + 2] = v2
            outIndices[iBase + 3] = v2
            outIndices[iBase + 4] = v1
            outIndices[iBase + 5] = v3

            segCount++
        }
        return segCount * 6
    }

    private inline fun writeVertex(
        out: FloatArray,
        offset: Int,
        ndcX: Float,
        ndcY: Float,
        localU: Float,
        localV: Float,
        segLen: Float,
        radius: Float
    ) {
        out[offset] = ndcX
        out[offset + 1] = ndcY
        out[offset + 2] = localU
        out[offset + 3] = localV
        out[offset + 4] = segLen
        out[offset + 5] = radius
    }
}

/**
 * Builds calibrated oscilloscope graticule lines (GL_LINES) with (xNdc, yNdc, alphaWeight)
 * for Classic X-T (10x8 divisions, center crosshairs, sub-ticks, trigger markers) and
 * Stereo XY (8x8 aspect-corrected square, 45° M/S reference diagonals, sub-ticks).
 */
object OscilloscopeGraticuleBuilder {
    const val FLOATS_PER_VERTEX = 3 // ndcX, ndcY, alphaWeight
    const val MAX_VERTICES = 2048

    fun buildClassicGraticule(
        settings: OscilloscopeSettings,
        outVertices: FloatArray
    ): Int {
        var idx = 0
        val yBound = ClassicOscilloscopeProcessor.VERTICAL_NDC_SCALE
        val xBound = 1.0f

        if (settings.gridVisible) {
            // 10 horizontal divisions (11 vertical lines)
            for (d in 0..ClassicOscilloscopeProcessor.HORIZONTAL_DIVS) {
                if (d == 5 && settings.centerAxesVisible) continue
                val x = -xBound + (2f * xBound * d / ClassicOscilloscopeProcessor.HORIZONTAL_DIVS)
                val alpha = if (d == 0 || d == ClassicOscilloscopeProcessor.HORIZONTAL_DIVS) 0.55f else 0.30f
                idx = pushLine(outVertices, idx, x, -yBound, x, yBound, alpha)
            }
            // 8 vertical divisions (9 horizontal lines)
            for (d in 0..ClassicOscilloscopeProcessor.VERTICAL_DIVS) {
                if (d == 4 && settings.centerAxesVisible) continue
                val y = -yBound + (2f * yBound * d / ClassicOscilloscopeProcessor.VERTICAL_DIVS)
                val alpha = if (d == 0 || d == ClassicOscilloscopeProcessor.VERTICAL_DIVS) 0.55f else 0.30f
                idx = pushLine(outVertices, idx, -xBound, y, xBound, y, alpha)
            }
        }

        if (settings.centerAxesVisible) {
            // Major center axes
            idx = pushLine(outVertices, idx, -xBound, 0f, xBound, 0f, 0.85f)
            idx = pushLine(outVertices, idx, 0f, -yBound, 0f, yBound, 0.85f)

            // Minor sub-division ticks along center X (5 ticks per div = 50 intervals)
            val tickH = 0.022f
            val totalXTicks = ClassicOscilloscopeProcessor.HORIZONTAL_DIVS * 5
            for (t in 1 until totalXTicks) {
                if (t % 5 == 0) continue
                val tx = -xBound + (2f * xBound * t / totalXTicks)
                idx = pushLine(outVertices, idx, tx, -tickH, tx, tickH, 0.45f)
            }

            // Minor sub-division ticks along center Y (5 ticks per div = 40 intervals)
            val tickW = 0.016f
            val totalYTicks = ClassicOscilloscopeProcessor.VERTICAL_DIVS * 5
            for (t in 1 until totalYTicks) {
                if (t % 5 == 0) continue
                val ty = -yBound + (2f * yBound * t / totalYTicks)
                idx = pushLine(outVertices, idx, -tickW, ty, tickW, ty, 0.45f)
            }
        }

        if (settings.showTriggerMarker) {
            val trigY = settings.triggerLevel.coerceIn(-0.95f, 0.95f) * yBound
            val trigX = -1f + 2f * ClassicOscilloscopeProcessor.PRE_TRIGGER_RATIO
            // Dashed horizontal trigger level line
            val dashCount = 24
            for (d in 0 until dashCount) {
                val x0 = -xBound + (2f * xBound * (d.toFloat() / dashCount))
                val x1 = -xBound + (2f * xBound * ((d + 0.45f) / dashCount))
                idx = pushLine(outVertices, idx, x0, trigY, x1, trigY, 0.72f)
            }
            // Pre-trigger time marker tick + crosshair accent
            idx = pushLine(outVertices, idx, trigX, -yBound, trigX, -yBound + 0.055f, 0.95f)
            idx = pushLine(outVertices, idx, trigX, yBound - 0.055f, trigX, yBound, 0.95f)
            idx = pushLine(outVertices, idx, trigX - 0.028f, trigY, trigX + 0.028f, trigY, 1.0f)
            idx = pushLine(outVertices, idx, trigX, trigY - 0.032f, trigX, trigY + 0.032f, 1.0f)
        }

        return idx / FLOATS_PER_VERTEX
    }

    fun buildStereoXyGraticule(
        viewportWidth: Int,
        viewportHeight: Int,
        settings: OscilloscopeSettings,
        outVertices: FloatArray
    ): Int {
        var idx = 0
        val (scaleX, scaleY) = StereoXyOscilloscopeProcessor.computeAspectScales(
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight
        )
        val divs = 8

        if (settings.gridVisible) {
            for (d in 0..divs) {
                if (d == divs / 2 && settings.centerAxesVisible) continue
                val u = -1f + (2f * d / divs)
                val alpha = if (d == 0 || d == divs) 0.62f else 0.28f
                idx = pushLine(outVertices, idx, u * scaleX, -scaleY, u * scaleX, scaleY, alpha)
                idx = pushLine(outVertices, idx, -scaleX, u * scaleY, scaleX, u * scaleY, alpha)
            }
            // Subtle 45-degree Mono (+45) and Side (-45) vectorscope reference diagonals
            idx = pushLine(outVertices, idx, -scaleX, -scaleY, scaleX, scaleY, 0.22f)
            idx = pushLine(outVertices, idx, -scaleX, scaleY, scaleX, -scaleY, 0.22f)
        }

        if (settings.centerAxesVisible) {
            idx = pushLine(outVertices, idx, -scaleX, 0f, scaleX, 0f, 0.85f)
            idx = pushLine(outVertices, idx, 0f, -scaleY, 0f, scaleY, 0.85f)

            val totalTicks = divs * 4
            val tickX = 0.018f * scaleX
            val tickY = 0.018f * scaleY
            for (t in 1 until totalTicks) {
                if (t % 4 == 0) continue
                val u = -1f + (2f * t / totalTicks)
                idx = pushLine(outVertices, idx, u * scaleX, -tickY, u * scaleX, tickY, 0.42f)
                idx = pushLine(outVertices, idx, -tickX, u * scaleY, tickX, u * scaleY, 0.42f)
            }
        }

        return idx / FLOATS_PER_VERTEX
    }

    private inline fun pushLine(
        out: FloatArray,
        startOffset: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        alpha: Float
    ): Int {
        if (startOffset + FLOATS_PER_VERTEX * 2 > out.size) return startOffset
        out[startOffset] = x0
        out[startOffset + 1] = y0
        out[startOffset + 2] = alpha
        out[startOffset + 3] = x1
        out[startOffset + 4] = y1
        out[startOffset + 5] = alpha
        return startOffset + FLOATS_PER_VERTEX * 2
    }
}

object OscilloscopePersistenceMath {
    fun computeDecayFactor(
        dtMs: Float,
        persistenceDurationMs: Float,
        decayStrength: Float
    ): Float {
        if (!dtMs.isFinite() || dtMs <= 0f) return 0.90f
        if (!persistenceDurationMs.isFinite() || persistenceDurationMs <= 5f) return 0f
        val clampedDt = dtMs.coerceIn(1f, 100f)
        val clampedDur = persistenceDurationMs.coerceIn(5f, 1200f)
        val strength = if (decayStrength.isFinite()) decayStrength.coerceIn(0.1f, 0.98f) else 0.65f
        val tauMs = clampedDur * (0.35f + 0.85f * strength)
        return kotlin.math.exp((-clampedDt / tauMs).toDouble()).toFloat().coerceIn(0f, 0.985f)
    }
}
