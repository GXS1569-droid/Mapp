package com.auralis.audio.dsp

import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricFilterType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * Normalized 2nd-order IIR Biquad coefficients (Direct Form I)
 * computed via Robert Bristow-Johnson's Audio EQ Cookbook formulas.
 */
data class BiquadCoefficients(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double
) {
    val isUnity: Boolean
        get() = b0 == 1.0 && b1 == 0.0 && b2 == 0.0 && a1 == 0.0 && a2 == 0.0

    /**
     * Evaluates magnitude squared |H(e^{jw})|^2 at frequency [frequencyHz] and [sampleRateHz].
     */
    fun magnitudeSquaredAt(frequencyHz: Double, sampleRateHz: Double): Double {
        if (!frequencyHz.isFinite() || !sampleRateHz.isFinite() || sampleRateHz <= 0.0) {
            return 1.0
        }
        val omega = 2.0 * PI * frequencyHz.coerceIn(0.0, sampleRateHz * 0.5) / sampleRateHz
        val cosW = cos(omega)
        val sinW = sin(omega)
        val cos2W = cos(2.0 * omega)
        val sin2W = sin(2.0 * omega)

        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)

        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)

        val numMagSq = numRe * numRe + numIm * numIm
        val denMagSq = max(1e-18, denRe * denRe + denIm * denIm)
        val magSq = numMagSq / denMagSq
        return if (magSq.isFinite()) magSq else 1.0
    }

    companion object {
        val UNITY = BiquadCoefficients(1.0, 0.0, 0.0, 0.0, 0.0)

        fun compute(
            filterType: ParametricFilterType,
            frequencyHz: Double,
            gainDb: Double,
            qFactor: Double,
            sampleRateHz: Double
        ): BiquadCoefficients {
            if (!sampleRateHz.isFinite() || sampleRateHz <= 0.0) return UNITY

            val sr = sampleRateHz.coerceAtLeast(1000.0)
            val minFreq = min(10.0, sr * 0.25)
            val maxFreq = sr * 0.48
            val safeFreq = if (frequencyHz.isFinite()) frequencyHz.coerceIn(minFreq, maxFreq) else 1000.0
            val safeQ = if (qFactor.isFinite()) qFactor.coerceIn(0.1, 20.0) else 1.0
            val safeGainDb = if (gainDb.isFinite()) gainDb.coerceIn(-30.0, 30.0) else 0.0

            if ((filterType == ParametricFilterType.PEAKING ||
                    filterType == ParametricFilterType.LOW_SHELF ||
                    filterType == ParametricFilterType.HIGH_SHELF) &&
                abs(safeGainDb) < 1e-6
            ) {
                return UNITY
            }

            val w0 = 2.0 * PI * safeFreq / sr
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * safeQ)
            val aLinear = 10.0.pow(safeGainDb / 40.0)
            if (!alpha.isFinite() || !aLinear.isFinite() || aLinear <= 1e-9) return UNITY

            var b0 = 1.0
            var b1 = 0.0
            var b2 = 0.0
            var a0 = 1.0
            var a1 = 0.0
            var a2 = 0.0

            when (filterType) {
                ParametricFilterType.PEAKING -> {
                    b0 = 1.0 + alpha * aLinear
                    b1 = -2.0 * cosW0
                    b2 = 1.0 - alpha * aLinear
                    a0 = 1.0 + alpha / aLinear
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha / aLinear
                }
                ParametricFilterType.LOW_SHELF -> {
                    val twoSqrtAAlpha = 2.0 * sqrt(aLinear) * alpha
                    b0 = aLinear * ((aLinear + 1.0) - (aLinear - 1.0) * cosW0 + twoSqrtAAlpha)
                    b1 = 2.0 * aLinear * ((aLinear - 1.0) - (aLinear + 1.0) * cosW0)
                    b2 = aLinear * ((aLinear + 1.0) - (aLinear - 1.0) * cosW0 - twoSqrtAAlpha)
                    a0 = (aLinear + 1.0) + (aLinear - 1.0) * cosW0 + twoSqrtAAlpha
                    a1 = -2.0 * ((aLinear - 1.0) + (aLinear + 1.0) * cosW0)
                    a2 = (aLinear + 1.0) + (aLinear - 1.0) * cosW0 - twoSqrtAAlpha
                }
                ParametricFilterType.HIGH_SHELF -> {
                    val twoSqrtAAlpha = 2.0 * sqrt(aLinear) * alpha
                    b0 = aLinear * ((aLinear + 1.0) + (aLinear - 1.0) * cosW0 + twoSqrtAAlpha)
                    b1 = -2.0 * aLinear * ((aLinear - 1.0) + (aLinear + 1.0) * cosW0)
                    b2 = aLinear * ((aLinear + 1.0) + (aLinear - 1.0) * cosW0 - twoSqrtAAlpha)
                    a0 = (aLinear + 1.0) - (aLinear - 1.0) * cosW0 + twoSqrtAAlpha
                    a1 = 2.0 * ((aLinear - 1.0) - (aLinear + 1.0) * cosW0)
                    a2 = (aLinear + 1.0) - (aLinear - 1.0) * cosW0 - twoSqrtAAlpha
                }
                ParametricFilterType.LOW_PASS -> {
                    b0 = (1.0 - cosW0) / 2.0
                    b1 = 1.0 - cosW0
                    b2 = (1.0 - cosW0) / 2.0
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha
                }
                ParametricFilterType.HIGH_PASS -> {
                    b0 = (1.0 + cosW0) / 2.0
                    b1 = -(1.0 + cosW0)
                    b2 = (1.0 + cosW0) / 2.0
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha
                }
                ParametricFilterType.BAND_PASS -> {
                    b0 = alpha
                    b1 = 0.0
                    b2 = -alpha
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha
                }
                ParametricFilterType.NOTCH -> {
                    b0 = 1.0
                    b1 = -2.0 * cosW0
                    b2 = 1.0
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha
                }
            }

            if (!a0.isFinite() || abs(a0) <= 1e-12) return UNITY
            val invA0 = 1.0 / a0
            val b0n = b0 * invA0
            val b1n = b1 * invA0
            val b2n = b2 * invA0
            val a1n = a1 * invA0
            val a2n = a2 * invA0

            if (!b0n.isFinite() || !b1n.isFinite() || !b2n.isFinite() ||
                !a1n.isFinite() || !a2n.isFinite()
            ) {
                return UNITY
            }
            // Jury-Marden stability guarantee: causal 2nd-order poles strictly inside unit circle
            if (abs(a2n) >= 1.0 || abs(a1n) >= 1.0 + a2n) {
                return UNITY
            }

            return BiquadCoefficients(
                b0 = b0n,
                b1 = b1n,
                b2 = b2n,
                a1 = a1n,
                a2 = a2n
            )
        }
    }
}

/**
 * Stateful 64-bit Direct Form I biquad filter node for single-channel PCM audio.
 *
 * Uses Direct Form I delay history (x[n-1], x[n-2], y[n-1], y[n-2]) with linear coefficient
 * interpolation so live parameter drags, filter-type transitions, and band toggles never reset
 * active filter memory or emit audible clicks/pops while preserving guaranteed pole stability
 * across the convex IIR stability triangle.
 */
class BiquadFilterNode {
    private var b0: Double = 1.0
    private var b1: Double = 0.0
    private var b2: Double = 0.0
    private var a1: Double = 0.0
    private var a2: Double = 0.0

    private var targetB0: Double = 1.0
    private var targetB1: Double = 0.0
    private var targetB2: Double = 0.0
    private var targetA1: Double = 0.0
    private var targetA2: Double = 0.0

    private var stepB0: Double = 0.0
    private var stepB1: Double = 0.0
    private var stepB2: Double = 0.0
    private var stepA1: Double = 0.0
    private var stepA2: Double = 0.0
    private var rampStepsRemaining: Int = 0

    private var x1: Double = 0.0
    private var x2: Double = 0.0
    private var y1: Double = 0.0
    private var y2: Double = 0.0

    val isBypassed: Boolean
        get() = rampStepsRemaining == 0 &&
            b0 == 1.0 && b1 == 0.0 && b2 == 0.0 && a1 == 0.0 && a2 == 0.0

    val isRamping: Boolean
        get() = rampStepsRemaining > 0

    fun setCoefficients(
        newCoefficients: BiquadCoefficients,
        immediate: Boolean = true,
        rampSamples: Int = 192
    ) {
        if (immediate || rampSamples <= 1) {
            b0 = newCoefficients.b0
            b1 = newCoefficients.b1
            b2 = newCoefficients.b2
            a1 = newCoefficients.a1
            a2 = newCoefficients.a2
            targetB0 = b0
            targetB1 = b1
            targetB2 = b2
            targetA1 = a1
            targetA2 = a2
            stepB0 = 0.0
            stepB1 = 0.0
            stepB2 = 0.0
            stepA1 = 0.0
            stepA2 = 0.0
            rampStepsRemaining = 0
            if (newCoefficients.isUnity) {
                resetState()
            }
            return
        }

        if (rampStepsRemaining == 0 &&
            b0 == newCoefficients.b0 &&
            b1 == newCoefficients.b1 &&
            b2 == newCoefficients.b2 &&
            a1 == newCoefficients.a1 &&
            a2 == newCoefficients.a2
        ) {
            return
        }

        targetB0 = newCoefficients.b0
        targetB1 = newCoefficients.b1
        targetB2 = newCoefficients.b2
        targetA1 = newCoefficients.a1
        targetA2 = newCoefficients.a2

        val invSteps = 1.0 / rampSamples
        stepB0 = (targetB0 - b0) * invSteps
        stepB1 = (targetB1 - b1) * invSteps
        stepB2 = (targetB2 - b2) * invSteps
        stepA1 = (targetA1 - a1) * invSteps
        stepA2 = (targetA2 - a2) * invSteps
        rampStepsRemaining = rampSamples
    }

    fun resetState() {
        x1 = 0.0
        x2 = 0.0
        y1 = 0.0
        y2 = 0.0
    }

    fun processSample(input: Double): Double {
        if (rampStepsRemaining > 0) {
            rampStepsRemaining--
            if (rampStepsRemaining == 0) {
                b0 = targetB0
                b1 = targetB1
                b2 = targetB2
                a1 = targetA1
                a2 = targetA2
                if (isBypassed) {
                    resetState()
                    return if (input.isFinite()) input else 0.0
                }
            } else {
                b0 += stepB0
                b1 += stepB1
                b2 += stepB2
                a1 += stepA1
                a2 += stepA2
            }
        } else if (isBypassed) {
            return if (input.isFinite()) input else 0.0
        }

        val safeIn = if (input.isFinite()) input else 0.0
        var y0 = b0 * safeIn + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        if (!y0.isFinite()) {
            resetState()
            return 0.0
        }
        if (abs(y0) < 1e-24) {
            y0 = 0.0
        }
        x2 = x1
        x1 = safeIn
        y2 = y1
        y1 = y0
        return y0
    }
}

data class EqFrequencyResponsePoint(
    val frequencyHz: Float,
    val leftGainDb: Float,
    val rightGainDb: Float,
    val selectedBandGainDb: Float
)

/**
 * Pure-math equalizer transfer-function evaluator shared between DSP and UI graph.
 */
object EqResponseAnalyzer {
    private const val GRAPHIC_EQ_Q = 1.41421356 // ~1 octave bandwidth at low/mid frequencies
    private const val GRAPHIC_EQ_BW_OCTAVES = 1.0
    const val GLOBAL_BASS_FREQ_HZ = 85.0
    const val GLOBAL_TREBLE_FREQ_HZ = 9000.0
    const val GLOBAL_SHELF_Q = 0.70710678

    /**
     * Computes the Nyquist-compensated RBJ Q factor for a 1-octave Graphic EQ band so
     * high-frequency bands (8 kHz, 16 kHz) preserve consistent octave width across
     * 44.1 kHz, 48 kHz, 96 kHz, and 192 kHz sample rates.
     */
    fun computeGraphicEqQ(centerFrequencyHz: Double, sampleRateHz: Double): Double {
        if (!sampleRateHz.isFinite() || sampleRateHz <= 0.0 || !centerFrequencyHz.isFinite()) {
            return GRAPHIC_EQ_Q
        }
        val sr = sampleRateHz.coerceAtLeast(1000.0)
        val clampedFreq = centerFrequencyHz.coerceIn(min(10.0, sr * 0.25), sr * 0.48)
        val w0 = 2.0 * PI * clampedFreq / sr
        val sinW0 = sin(w0)
        if (sinW0 <= 1e-6) return GRAPHIC_EQ_Q
        val sinhArg = (ln(2.0) / 2.0) * GRAPHIC_EQ_BW_OCTAVES * (w0 / sinW0)
        val sinhTerm = sinh(sinhArg)
        if (!sinhTerm.isFinite() || sinhTerm <= 1e-6) return GRAPHIC_EQ_Q
        return (1.0 / (2.0 * sinhTerm)).coerceIn(0.35, 2.0)
    }

    fun buildChannelCoefficients(
        state: EqualizerState,
        sampleRateHz: Double,
        channel: EqChannelAssignment
    ): List<BiquadCoefficients> {
        if (!state.enabled || !sampleRateHz.isFinite() || sampleRateHz <= 0.0) return emptyList()

        val list = ArrayList<BiquadCoefficients>(16)

        // Global Bass & Treble shelves apply across both Graphic and Parametric EQ topologies
        if (state.bassDb.isFinite() && abs(state.bassDb) > 1e-4f) {
            list.add(
                BiquadCoefficients.compute(
                    filterType = ParametricFilterType.LOW_SHELF,
                    frequencyHz = GLOBAL_BASS_FREQ_HZ,
                    gainDb = state.bassDb.toDouble(),
                    qFactor = GLOBAL_SHELF_Q,
                    sampleRateHz = sampleRateHz
                )
            )
        }
        if (state.trebleDb.isFinite() && abs(state.trebleDb) > 1e-4f) {
            list.add(
                BiquadCoefficients.compute(
                    filterType = ParametricFilterType.HIGH_SHELF,
                    frequencyHz = GLOBAL_TREBLE_FREQ_HZ,
                    gainDb = state.trebleDb.toDouble(),
                    qFactor = GLOBAL_SHELF_Q,
                    sampleRateHz = sampleRateHz
                )
            )
        }

        when (state.topology) {
            EqualizerTopology.GRAPHIC -> {
                state.graphicBands.forEach { band ->
                    if (band.enabled && band.gainDb.isFinite() && abs(band.gainDb) > 1e-4f) {
                        val freq = band.centerFrequencyHz.toDouble()
                        list.add(
                            BiquadCoefficients.compute(
                                filterType = ParametricFilterType.PEAKING,
                                frequencyHz = freq,
                                gainDb = band.gainDb.toDouble(),
                                qFactor = computeGraphicEqQ(freq, sampleRateHz),
                                sampleRateHz = sampleRateHz
                            )
                        )
                    }
                }
            }
            EqualizerTopology.PARAMETRIC -> {
                state.parametricBands.forEach { band ->
                    if (!band.enabled) return@forEach
                    val appliesToChannel = when {
                        state.stereoLinkEnabled -> true
                        band.channel == EqChannelAssignment.STEREO_LINKED -> true
                        else -> band.channel == channel
                    }
                    if (appliesToChannel) {
                        list.add(
                            BiquadCoefficients.compute(
                                filterType = band.filterType,
                                frequencyHz = band.frequencyHz.toDouble(),
                                gainDb = band.gainDb.toDouble(),
                                qFactor = band.qFactor.toDouble(),
                                sampleRateHz = sampleRateHz
                            )
                        )
                    }
                }
            }
        }
        return list
    }

    fun computeResponseCurve(
        state: EqualizerState,
        pointCount: Int = 96,
        sampleRateHz: Double = 48000.0
    ): List<EqFrequencyResponsePoint> {
        val leftCoeffs = buildChannelCoefficients(state, sampleRateHz, EqChannelAssignment.LEFT_ONLY)
        val rightCoeffs = buildChannelCoefficients(state, sampleRateHz, EqChannelAssignment.RIGHT_ONLY)

        val selectedBand = state.parametricBands.find { it.id == state.selectedParametricBandId }
        val selectedCoeff = if (
            state.enabled &&
            state.topology == EqualizerTopology.PARAMETRIC &&
            selectedBand != null &&
            selectedBand.enabled
        ) {
            BiquadCoefficients.compute(
                filterType = selectedBand.filterType,
                frequencyHz = selectedBand.frequencyHz.toDouble(),
                gainDb = selectedBand.gainDb.toDouble(),
                qFactor = selectedBand.qFactor.toDouble(),
                sampleRateHz = sampleRateHz
            )
        } else {
            null
        }

        val minLog = ln(20.0)
        val maxLog = ln(20000.0)
        val preampOffset = if (state.enabled) state.preampDb else 0f

        return List(pointCount) { index ->
            val ratio = index.toDouble() / max(1, pointCount - 1)
            val freq = kotlin.math.exp(minLog + ratio * (maxLog - minLog))

            var leftMagSq = 1.0
            for (c in leftCoeffs) {
                leftMagSq *= c.magnitudeSquaredAt(freq, sampleRateHz)
            }
            var rightMagSq = 1.0
            for (c in rightCoeffs) {
                rightMagSq *= c.magnitudeSquaredAt(freq, sampleRateHz)
            }

            val leftDb = (10.0 * log10(max(1e-12, leftMagSq))).toFloat() + preampOffset
            val rightDb = (10.0 * log10(max(1e-12, rightMagSq))).toFloat() + preampOffset

            val selectedDb = if (selectedCoeff != null) {
                (10.0 * log10(max(1e-12, selectedCoeff.magnitudeSquaredAt(freq, sampleRateHz)))).toFloat()
            } else {
                0f
            }

            EqFrequencyResponsePoint(
                frequencyHz = freq.toFloat(),
                leftGainDb = leftDb,
                rightGainDb = rightDb,
                selectedBandGainDb = selectedDb
            )
        }
    }
}
