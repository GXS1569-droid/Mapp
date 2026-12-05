package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reusable zero-allocation emitter used by every Laser Show scene to record real-time
 * geometric laser segments and focal energy points in normalized stage space:
 * `x` in [-aspect, +aspect], `y` in [-1, +1] (center origin `(0, 0)`).
 */
interface LaserBeamEmitter {
    fun emitBeam(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        r: Float,
        g: Float,
        b: Float,
        intensity: Float = 1.0f,
        widthScale: Float = 1.0f,
        coreBias: Float = 1.0f
    )

    fun emitFocalPoint(
        x: Float,
        y: Float,
        radius: Float,
        r: Float,
        g: Float,
        b: Float,
        intensity: Float = 1.0f
    )
}

/**
 * Pre-allocated flat SoA buffer storing emitted laser beams and focal nodes per frame
 * without any per-frame object allocations.
 */
class LaserBeamBuffer(
    val maxBeams: Int = DEFAULT_MAX_BEAMS,
    val maxNodes: Int = DEFAULT_MAX_NODES
) : LaserBeamEmitter {
    companion object {
        const val DEFAULT_MAX_BEAMS = 2048
        const val DEFAULT_MAX_NODES = 128
    }

    var beamCount: Int = 0
        private set
    var nodeCount: Int = 0
        private set

    val x1 = FloatArray(maxBeams)
    val y1 = FloatArray(maxBeams)
    val x2 = FloatArray(maxBeams)
    val y2 = FloatArray(maxBeams)
    val r = FloatArray(maxBeams)
    val g = FloatArray(maxBeams)
    val b = FloatArray(maxBeams)
    val intensity = FloatArray(maxBeams)
    val widthScale = FloatArray(maxBeams)
    val coreBias = FloatArray(maxBeams)

    val nodeX = FloatArray(maxNodes)
    val nodeY = FloatArray(maxNodes)
    val nodeRadius = FloatArray(maxNodes)
    val nodeR = FloatArray(maxNodes)
    val nodeG = FloatArray(maxNodes)
    val nodeB = FloatArray(maxNodes)
    val nodeIntensity = FloatArray(maxNodes)

    fun clear() {
        beamCount = 0
        nodeCount = 0
    }

    override fun emitBeam(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        r: Float,
        g: Float,
        b: Float,
        intensity: Float,
        widthScale: Float,
        coreBias: Float
    ) {
        val idx = beamCount
        if (idx >= maxBeams) return
        if (!x1.isFinite() || !y1.isFinite() || !x2.isFinite() || !y2.isFinite()) return
        val dx = x2 - x1
        val dy = y2 - y1
        if (dx * dx + dy * dy < 1e-7f) return

        this.x1[idx] = x1
        this.y1[idx] = y1
        this.x2[idx] = x2
        this.y2[idx] = y2
        this.r[idx] = r.coerceIn(0f, 1.5f)
        this.g[idx] = g.coerceIn(0f, 1.5f)
        this.b[idx] = b.coerceIn(0f, 1.5f)
        this.intensity[idx] = intensity.coerceIn(0f, 2.5f)
        this.widthScale[idx] = widthScale.coerceIn(0.25f, 3.0f)
        this.coreBias[idx] = coreBias.coerceIn(0.25f, 2.2f)
        beamCount = idx + 1
    }

    override fun emitFocalPoint(
        x: Float,
        y: Float,
        radius: Float,
        r: Float,
        g: Float,
        b: Float,
        intensity: Float
    ) {
        val idx = nodeCount
        if (idx >= maxNodes) return
        if (!x.isFinite() || !y.isFinite() || !radius.isFinite()) return

        nodeX[idx] = x
        nodeY[idx] = y
        nodeRadius[idx] = radius.coerceIn(0.004f, 0.55f)
        nodeR[idx] = r.coerceIn(0f, 1.5f)
        nodeG[idx] = g.coerceIn(0f, 1.5f)
        nodeB[idx] = b.coerceIn(0f, 1.5f)
        nodeIntensity[idx] = intensity.coerceIn(0f, 2.5f)
        nodeCount = idx + 1
    }
}

/**
 * Reusable mutable RGB triple to avoid boxing or allocations while evaluating color palettes.
 */
class LaserRgbColor {
    var r: Float = 1f
    var g: Float = 1f
    var b: Float = 1f
}

object LaserPaletteMath {
    fun samplePaletteColor(
        settings: LaserShowSettings,
        t: Float,
        colorShift: Float,
        out: LaserRgbColor
    ) {
        val p = settings.effectivePrimaryArgb()
        val s = settings.effectiveSecondaryArgb()
        val a = settings.effectiveAccentArgb()

        val pR = ((p ushr 16) and 0xFFL) / 255f
        val pG = ((p ushr 8) and 0xFFL) / 255f
        val pB = (p and 0xFFL) / 255f

        val sR = ((s ushr 16) and 0xFFL) / 255f
        val sG = ((s ushr 8) and 0xFFL) / 255f
        val sB = (s and 0xFFL) / 255f

        val aR = ((a ushr 16) and 0xFFL) / 255f
        val aG = ((a ushr 8) and 0xFFL) / 255f
        val aB = (a and 0xFFL) / 255f

        val wrapped = ((t + colorShift) % 1.0f + 1.0f) % 1.0f
        when {
            wrapped < 0.3333f -> {
                val u = wrapped * 3f
                out.r = pR + (sR - pR) * u
                out.g = pG + (sG - pG) * u
                out.b = pB + (sB - pB) * u
            }
            wrapped < 0.6666f -> {
                val u = (wrapped - 0.3333f) * 3f
                out.r = sR + (aR - sR) * u
                out.g = sG + (aG - sG) * u
                out.b = sB + (aB - sB) * u
            }
            else -> {
                val u = (wrapped - 0.6666f) * 3f
                out.r = aR + (pR - aR) * u
                out.g = aG + (pG - aG) * u
                out.b = aB + (pB - aB) * u
            }
        }
    }

    /**
     * Smooth HSV/spectrum sweep blended harmoniously with the user's selected palette
     * for [LaserShowSceneType.SPECTRUM] and harmonic highlights.
     */
    fun sampleSpectrumSweepColor(
        settings: LaserShowSettings,
        huePhase: Float,
        paletteMix: Float,
        out: LaserRgbColor
    ) {
        val h = ((huePhase % 1.0f) + 1.0f) % 1.0f * 6.0f
        val sector = h.toInt() % 6
        val f = h - h.toInt()
        val q = 1f - f
        var sr = 1f
        var sg = 0f
        var sb = 0f
        when (sector) {
            0 -> { sr = 1f; sg = f; sb = 0.08f }
            1 -> { sr = q; sg = 1f; sb = 0.12f }
            2 -> { sr = 0.10f; sg = 1f; sb = f }
            3 -> { sr = 0.10f; sg = q; sb = 1f }
            4 -> { sr = f; sg = 0.14f; sb = 1f }
            else -> { sr = 1f; sg = 0.12f; sb = q }
        }
        samplePaletteColor(settings, huePhase, 0f, out)
        val specMix = 1f - paletteMix.coerceIn(0f, 1f)
        out.r = out.r * (1f - specMix) + sr * specMix
        out.g = out.g * (1f - specMix) + sg * specMix
        out.b = out.b * (1f - specMix) + sb * specMix
    }

    inline fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun cosF(rad: Float): Float = cos(rad.toDouble()).toFloat()
    fun sinF(rad: Float): Float = sin(rad.toDouble()).toFloat()
    const val TWO_PI = (2.0 * PI).toFloat()
}
