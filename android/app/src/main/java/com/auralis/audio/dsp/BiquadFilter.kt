package com.auralis.audio.dsp

import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricFilterType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Normalized 2nd-order IIR Biquad coefficients (Direct Form I / Transposed Direct Form II)
 * computed via Robert Bristow-Johnson's Audio EQ Cookbook formulas.
 */
data class BiquadCoefficients(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double
) {
    /**
     * Evaluates magnitude squared |H(e^{jw})|^2 at frequency [frequencyHz] and [sampleRateHz].
     */
    fun magnitudeSquaredAt(frequencyHz: Double, sampleRateHz: Double): Double {
        val omega = 2.0 * PI * frequencyHz / sampleRateHz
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
        return numMagSq / denMagSq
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
            if (sampleRateHz <= 0.0) return UNITY
            val clampedFreq = frequencyHz.coerceIn(10.0, sampleRateHz * 0.48)
            val clampedQ = qFactor.coerceIn(0.1, 20.0)
            val w0 = 2.0 * PI * clampedFreq / sampleRateHz
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * clampedQ)
            val aLinear = 10.0.pow(gainDb / 40.0)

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

            if (a0 == 0.0) return UNITY
            return BiquadCoefficients(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0
            )
        }
    }
}

/**
 * Stateful Transposed Direct Form II biquad filter node for single-channel PCM audio.
 */
class BiquadFilterNode {
    @Volatile
    private var coeffs: BiquadCoefficients = BiquadCoefficients.UNITY
    private var z1: Double = 0.0
    private var z2: Double = 0.0

    fun setCoefficients(newCoefficients: BiquadCoefficients) {
        coeffs = newCoefficients
    }

    fun resetState() {
        z1 = 0.0
        z2 = 0.0
    }

    fun processSample(input: Double): Double {
        val c = coeffs
        val out = c.b0 * input + z1
        z1 = c.b1 * input - c.a1 * out + z2
        z2 = c.b2 * input - c.a2 * out
        return out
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
    private const val GRAPHIC_EQ_Q = 1.41421356 // ~1 octave bandwidth
    private const val GLOBAL_BASS_FREQ_HZ = 85.0
    private const val GLOBAL_TREBLE_FREQ_HZ = 9000.0
    private const val GLOBAL_SHELF_Q = 0.70710678

    fun buildChannelCoefficients(
        state: EqualizerState,
        sampleRateHz: Double,
        channel: EqChannelAssignment
    ): List<BiquadCoefficients> {
        if (!state.enabled) return emptyList()

        val list = ArrayList<BiquadCoefficients>(16)

        // Global Bass & Treble shelves apply across both Graphic and Parametric EQ topologies
        if (state.bassDb != 0f) {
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
        if (state.trebleDb != 0f) {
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
                    if (band.enabled && band.gainDb != 0f) {
                        list.add(
                            BiquadCoefficients.compute(
                                filterType = ParametricFilterType.PEAKING,
                                frequencyHz = band.centerFrequencyHz.toDouble(),
                                gainDb = band.gainDb.toDouble(),
                                qFactor = GRAPHIC_EQ_Q,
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
