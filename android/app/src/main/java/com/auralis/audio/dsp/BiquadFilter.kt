package com.auralis.audio.dsp

import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricFilterType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * Normalized 2nd-order IIR Biquad coefficients (Transposed Direct Form II)
 * computed via Robert Bristow-Johnson's Audio EQ Cookbook formulas with
 * finite-domain, pole-stability, and Nyquist-range guarantees.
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

    fun isStableAndFinite(): Boolean {
        if (!b0.isFinite() || !b1.isFinite() || !b2.isFinite() ||
            !a1.isFinite() || !a2.isFinite()
        ) {
            return false
        }
        // Jury stability criteria for 1 + a1*z^-1 + a2*z^-2 = 0 (poles strictly inside unit circle)
        return abs(a2) < 1.0 - 1e-9 && abs(a1) < 1.0 + a2 - 1e-9
    }

    /**
     * Evaluates magnitude squared |H(e^{jw})|^2 at frequency [frequencyHz] and [sampleRateHz].
     */
    fun magnitudeSquaredAt(frequencyHz: Double, sampleRateHz: Double): Double {
        if (!frequencyHz.isFinite() || !sampleRateHz.isFinite() || sampleRateHz <= 0.0) {
            return 1.0
        }
        val clampedFreq = frequencyHz.coerceIn(0.0, sampleRateHz * 0.5)
        val omega = 2.0 * PI * clampedFreq / sampleRateHz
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

        /**
         * Constant-octave effective Q for RBJ peaking filters, compensating for
         * bilinear frequency warping as center frequency approaches Nyquist.
         */
        fun graphicBandQ(
            frequencyHz: Double,
            sampleRateHz: Double,
            bwOctaves: Double = 1.05
        ): Double {
            if (!frequencyHz.isFinite() || !sampleRateHz.isFinite() || sampleRateHz < 1000.0) {
                return 1.41421356
            }
            val maxFreq = min(20000.0, sampleRateHz * 0.495)
            val clampedFreq = frequencyHz.coerceIn(10.0, maxFreq)
            val w0 = 2.0 * PI * clampedFreq / sampleRateHz
            val sinW0 = max(1e-6, sin(w0))
            val qEff = 1.0 / (2.0 * sinh((ln(2.0) / 2.0) * bwOctaves * (w0 / sinW0)))
            return if (qEff.isFinite()) qEff.coerceIn(0.1, 20.0) else 1.41421356
        }

        fun compute(
            filterType: ParametricFilterType,
            frequencyHz: Double,
            gainDb: Double,
            qFactor: Double,
            sampleRateHz: Double
        ): BiquadCoefficients {
            if (!sampleRateHz.isFinite() || sampleRateHz < 1000.0) return UNITY
            if (!frequencyHz.isFinite() || !gainDb.isFinite() || !qFactor.isFinite()) return UNITY

            val maxFreq = min(20000.0, sampleRateHz * 0.495)
            val clampedFreq = frequencyHz.coerceIn(10.0, max(10.0, maxFreq))
            val clampedQ = qFactor.coerceIn(0.1, 20.0)
            val clampedGainDb = gainDb.coerceIn(-36.0, 36.0)

            // Exact unity bypass when peaking/shelf gain is negligible
            if ((filterType == ParametricFilterType.PEAKING ||
                    filterType == ParametricFilterType.LOW_SHELF ||
                    filterType == ParametricFilterType.HIGH_SHELF) &&
                abs(clampedGainDb) < 1e-6
            ) {
                return UNITY
            }

            val w0 = 2.0 * PI * clampedFreq / sampleRateHz
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * clampedQ)
            val aLinear = 10.0.pow(clampedGainDb / 40.0)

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

            if (!a0.isFinite() || abs(a0) < 1e-12) return UNITY
            val result = BiquadCoefficients(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0
            )
            return if (result.isStableAndFinite()) result else UNITY
        }
    }
}

/**
 * Stateful Transposed Direct Form II biquad filter node for single-channel PCM audio.
 * Sanitizes non-finite inputs before they can corrupt filter delay memory and flushes denormals.
 */
class BiquadFilterNode {
    @Volatile
    private var coeffs: BiquadCoefficients = BiquadCoefficients.UNITY
    private var z1: Double = 0.0
    private var z2: Double = 0.0

    fun setCoefficients(newCoefficients: BiquadCoefficients) {
        coeffs = if (newCoefficients.isStableAndFinite()) newCoefficients else BiquadCoefficients.UNITY
    }

    fun resetState() {
        z1 = 0.0
        z2 = 0.0
    }

    fun processSample(input: Double): Double {
        val c = coeffs
        val x = if (input.isFinite()) input else 0.0
        if (!z1.isFinite() || !z2.isFinite()) {
            z1 = 0.0
            z2 = 0.0
        }
        val out = c.b0 * x + z1
        var nextZ1 = c.b1 * x - c.a1 * out + z2
        var nextZ2 = c.b2 * x - c.a2 * out
        if (abs(nextZ1) < 1e-18) nextZ1 = 0.0
        if (abs(nextZ2) < 1e-18) nextZ2 = 0.0
        z1 = nextZ1
        z2 = nextZ2
        return if (out.isFinite()) out else 0.0
    }
}

/**
 * Click-free smoothed TDF-II biquad filter node that preserves delay state across live
 * coefficient changes and linearly interpolates coefficients across a convex stability region.
 */
class SmoothedBiquadFilterNode {
    private var curB0 = 1.0
    private var curB1 = 0.0
    private var curB2 = 0.0
    private var curA1 = 0.0
    private var curA2 = 0.0

    private var tgtB0 = 1.0
    private var tgtB1 = 0.0
    private var tgtB2 = 0.0
    private var tgtA1 = 0.0
    private var tgtA2 = 0.0

    private var stepB0 = 0.0
    private var stepB1 = 0.0
    private var stepB2 = 0.0
    private var stepA1 = 0.0
    private var stepA2 = 0.0

    private var rampRemaining = 0
    private var settledUnity = true

    private var z1 = 0.0
    private var z2 = 0.0

    val isBypassedSettled: Boolean
        get() = settledUnity && rampRemaining == 0

    fun resetState() {
        z1 = 0.0
        z2 = 0.0
    }

    fun snapToUnity() {
        curB0 = 1.0; curB1 = 0.0; curB2 = 0.0; curA1 = 0.0; curA2 = 0.0
        tgtB0 = 1.0; tgtB1 = 0.0; tgtB2 = 0.0; tgtA1 = 0.0; tgtA2 = 0.0
        stepB0 = 0.0; stepB1 = 0.0; stepB2 = 0.0; stepA1 = 0.0; stepA2 = 0.0
        rampRemaining = 0
        settledUnity = true
        z1 = 0.0
        z2 = 0.0
    }

    fun setTarget(coefficients: BiquadCoefficients, rampSamples: Int) {
        val safe = if (coefficients.isStableAndFinite()) coefficients else BiquadCoefficients.UNITY
        if (safe.b0 == tgtB0 && safe.b1 == tgtB1 && safe.b2 == tgtB2 &&
            safe.a1 == tgtA1 && safe.a2 == tgtA2 && (rampSamples > 0 || rampRemaining == 0)
        ) {
            return
        }
        tgtB0 = safe.b0
        tgtB1 = safe.b1
        tgtB2 = safe.b2
        tgtA1 = safe.a1
        tgtA2 = safe.a2

        if (rampSamples <= 1) {
            curB0 = tgtB0; curB1 = tgtB1; curB2 = tgtB2; curA1 = tgtA1; curA2 = tgtA2
            stepB0 = 0.0; stepB1 = 0.0; stepB2 = 0.0; stepA1 = 0.0; stepA2 = 0.0
            rampRemaining = 0
            settledUnity = safe.isUnity
            if (settledUnity) {
                z1 = 0.0
                z2 = 0.0
            }
            return
        }

        val inv = 1.0 / rampSamples
        stepB0 = (tgtB0 - curB0) * inv
        stepB1 = (tgtB1 - curB1) * inv
        stepB2 = (tgtB2 - curB2) * inv
        stepA1 = (tgtA1 - curA1) * inv
        stepA2 = (tgtA2 - curA2) * inv
        rampRemaining = rampSamples
        settledUnity = false
    }

    fun processSample(input: Double): Double {
        if (settledUnity && rampRemaining == 0) {
            return input
        }
        if (rampRemaining > 0) {
            rampRemaining--
            if (rampRemaining == 0) {
                curB0 = tgtB0; curB1 = tgtB1; curB2 = tgtB2; curA1 = tgtA1; curA2 = tgtA2
                if (tgtB0 == 1.0 && tgtB1 == 0.0 && tgtB2 == 0.0 && tgtA1 == 0.0 && tgtA2 == 0.0) {
                    settledUnity = true
                    z1 = 0.0
                    z2 = 0.0
                    return input
                }
            } else {
                curB0 += stepB0
                curB1 += stepB1
                curB2 += stepB2
                curA1 += stepA1
                curA2 += stepA2
            }
        }

        val x = if (input.isFinite()) input else 0.0
        if (!z1.isFinite() || !z2.isFinite()) {
            z1 = 0.0
            z2 = 0.0
        }
        val out = curB0 * x + z1
        var nextZ1 = curB1 * x - curA1 * out + z2
        var nextZ2 = curB2 * x - curA2 * out
        if (abs(nextZ1) < 1e-18) nextZ1 = 0.0
        if (abs(nextZ2) < 1e-18) nextZ2 = 0.0
        z1 = nextZ1
        z2 = nextZ2
        return if (out.isFinite()) out else 0.0
    }
}

data class EqFrequencyResponsePoint(
    val frequencyHz: Float,
    val leftGainDb: Float,
    val rightGainDb: Float,
    val selectedBandGainDb: Float
)

data class GraphicBandCoefficientPlan(
    val bandIndex: Int,
    val frequencyHz: Double,
    val qFactor: Double,
    val solvedGainDb: Double,
    val coefficients: BiquadCoefficients
)

/**
 * Pure-math equalizer transfer-function evaluator shared between DSP and UI graph.
 */
object EqResponseAnalyzer {
    private const val GRAPHIC_BW_OCTAVES = 1.05
    private const val GLOBAL_BASS_FREQ_HZ = 85.0
    private const val GLOBAL_TREBLE_FREQ_HZ = 9000.0
    private const val GLOBAL_SHELF_Q = 0.70710678

    /**
     * Computes interaction-compensated Graphic EQ coefficients across enabled non-zero bands,
     * keeping single-band edits 100% isolated (exact target gain, 0 spillover) while eliminating
     * cumulative multi-band overlap overshoot and Nyquist cramping at 44.1 / 48 kHz.
     */
    fun buildGraphicBandPlan(
        state: EqualizerState,
        sampleRateHz: Double
    ): List<GraphicBandCoefficientPlan> {
        if (!state.enabled || !sampleRateHz.isFinite() || sampleRateHz < 1000.0) return emptyList()
        val activeBands = state.graphicBands.filter {
            it.enabled && it.gainDb.isFinite() && abs(it.gainDb) > 1e-4f
        }
        if (activeBands.isEmpty()) return emptyList()

        val n = activeBands.size
        val freqs = DoubleArray(n) { band ->
            val raw = activeBands[band].centerFrequencyHz.toDouble()
            if (raw.isFinite()) raw.coerceIn(10.0, min(20000.0, sampleRateHz * 0.495)) else 1000.0
        }
        val targets = DoubleArray(n) { idx ->
            activeBands[idx].gainDb.toDouble().coerceIn(-24.0, 24.0)
        }
        val qs = DoubleArray(n) { idx ->
            BiquadCoefficients.graphicBandQ(freqs[idx], sampleRateHz, GRAPHIC_BW_OCTAVES)
        }

        if (n == 1) {
            val coeff = BiquadCoefficients.compute(
                filterType = ParametricFilterType.PEAKING,
                frequencyHz = freqs[0],
                gainDb = targets[0],
                qFactor = qs[0],
                sampleRateHz = sampleRateHz
            )
            return listOf(
                GraphicBandCoefficientPlan(
                    bandIndex = activeBands[0].index,
                    frequencyHz = freqs[0],
                    qFactor = qs[0],
                    solvedGainDb = targets[0],
                    coefficients = coeff
                )
            )
        }

        // Build inter-band coupling matrix M[i][j] = dB response at band i per dB on band j
        val matrix = Array(n) { i ->
            DoubleArray(n) { j ->
                if (i == j) {
                    1.0
                } else {
                    val probe = if (abs(targets[j]) >= 0.5) targets[j] else 6.0
                    val c = BiquadCoefficients.compute(
                        ParametricFilterType.PEAKING,
                        freqs[j],
                        probe,
                        qs[j],
                        sampleRateHz
                    )
                    (10.0 * log10(max(1e-12, c.magnitudeSquaredAt(freqs[i], sampleRateHz)))) / probe
                }
            }
        }

        var solved = solveLinearSystem(matrix, targets)
        for (k in 0 until n) {
            solved[k] = if (solved[k].isFinite()) solved[k].coerceIn(-30.0, 30.0) else targets[k]
        }

        // 2 Gauss-Newton refinement steps against true cascaded magnitude
        val stepCoeffs = Array(n) { BiquadCoefficients.UNITY }
        val error = DoubleArray(n)
        for (iter in 0 until 2) {
            for (j in 0 until n) {
                stepCoeffs[j] = BiquadCoefficients.compute(
                    ParametricFilterType.PEAKING,
                    freqs[j],
                    solved[j],
                    qs[j],
                    sampleRateHz
                )
            }
            for (i in 0 until n) {
                var magSq = 1.0
                for (j in 0 until n) {
                    magSq *= stepCoeffs[j].magnitudeSquaredAt(freqs[i], sampleRateHz)
                }
                error[i] = targets[i] - 10.0 * log10(max(1e-12, magSq))
            }
            val delta = solveLinearSystem(matrix, error)
            for (j in 0 until n) {
                val next = solved[j] + (if (delta[j].isFinite()) delta[j] else 0.0)
                solved[j] = next.coerceIn(-30.0, 30.0)
            }
        }

        return List(n) { j ->
            val coeff = BiquadCoefficients.compute(
                filterType = ParametricFilterType.PEAKING,
                frequencyHz = freqs[j],
                gainDb = solved[j],
                qFactor = qs[j],
                sampleRateHz = sampleRateHz
            )
            GraphicBandCoefficientPlan(
                bandIndex = activeBands[j].index,
                frequencyHz = freqs[j],
                qFactor = qs[j],
                solvedGainDb = solved[j],
                coefficients = coeff
            )
        }
    }

    private fun solveLinearSystem(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size
        val aug = Array(n) { r ->
            DoubleArray(n + 1) { c -> if (c < n) a[r][c] else b[r] }
        }
        for (i in 0 until n) {
            var maxRow = i
            var maxVal = abs(aug[i][i])
            for (r in i + 1 until n) {
                val v = abs(aug[r][i])
                if (v > maxVal) {
                    maxVal = v
                    maxRow = r
                }
            }
            if (maxRow != i) {
                val tmp = aug[i]
                aug[i] = aug[maxRow]
                aug[maxRow] = tmp
            }
            val pivot = aug[i][i]
            if (abs(pivot) < 1e-9 || !pivot.isFinite()) continue
            for (c in i..n) aug[i][c] /= pivot
            for (r in 0 until n) {
                if (r == i) continue
                val factor = aug[r][i]
                if (factor == 0.0) continue
                for (c in i..n) aug[r][c] -= factor * aug[i][c]
            }
        }
        return DoubleArray(n) { i ->
            val v = aug[i][n]
            if (v.isFinite()) v else b[i]
        }
    }

    fun buildChannelCoefficients(
        state: EqualizerState,
        sampleRateHz: Double,
        channel: EqChannelAssignment
    ): List<BiquadCoefficients> {
        if (!state.enabled || !sampleRateHz.isFinite() || sampleRateHz < 1000.0) return emptyList()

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
                buildGraphicBandPlan(state, sampleRateHz).forEach { plan ->
                    list.add(plan.coefficients)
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

    /**
     * Computes maximum positive EQ boost in dB across 20 Hz..Nyquist (excluding preamp)
     * so headroom diagnostics can report required compensation accurately.
     */
    fun estimateMaxPositiveBoostDb(
        state: EqualizerState,
        sampleRateHz: Double = 48000.0
    ): Float {
        if (!state.enabled) return 0f
        val leftCoeffs = buildChannelCoefficients(state, sampleRateHz, EqChannelAssignment.LEFT_ONLY)
        val rightCoeffs = buildChannelCoefficients(state, sampleRateHz, EqChannelAssignment.RIGHT_ONLY)
        if (leftCoeffs.isEmpty() && rightCoeffs.isEmpty()) return 0f

        val minLog = ln(20.0)
        val maxFreq = min(20000.0, sampleRateHz * 0.49)
        val maxLog = ln(max(21.0, maxFreq))
        var maxBoost = 0.0
        val steps = 64
        for (i in 0 until steps) {
            val freq = exp(minLog + (i.toDouble() / (steps - 1)) * (maxLog - minLog))
            var lSq = 1.0
            for (c in leftCoeffs) lSq *= c.magnitudeSquaredAt(freq, sampleRateHz)
            var rSq = 1.0
            for (c in rightCoeffs) rSq *= c.magnitudeSquaredAt(freq, sampleRateHz)
            val peakDb = 10.0 * log10(max(1e-12, max(lSq, rSq)))
            if (peakDb > maxBoost) maxBoost = peakDb
        }
        return maxBoost.toFloat()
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
        val preampOffset = if (state.enabled && state.preampDb.isFinite()) state.preampDb else 0f

        return List(pointCount) { index ->
            val ratio = index.toDouble() / max(1, pointCount - 1)
            val freq = exp(minLog + ratio * (maxLog - minLog))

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

