package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowSceneType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * SCENE 3 — GEOMETRIC MATRIX
 *
 * Visual identity:
 * - Interlocking rotating triangles, beveled diamonds & crystalline matrix polygons
 * - Multiple overlapping counter-rotating symmetrical geometric layers
 * - Dynamic structural transformations smoothly morphing between triangular lattices & diamond stars
 * - Architectural laser bridging chords connecting inner & outer structures
 *
 * Audio response:
 * - Bass drives large-scale geometric layer expansion & structural breathing
 * - Mid frequencies accelerate counter-rotation & triangular/diamond structural morphing
 * - High frequencies ignite crisp inner filigree beams & micro-diamond accents
 * - Beat events trigger synchronized pulse flashes & matrix inversion accents
 */
class GeometricMatrixLaserScene : LaserShowScene {
    override val sceneType: LaserShowSceneType = LaserShowSceneType.GEOMETRIC_MATRIX

    private val colorA = LaserRgbColor()
    private val colorB = LaserRgbColor()
    private val colorC = LaserRgbColor()

    private val outerX = FloatArray(16)
    private val outerY = FloatArray(16)
    private val innerX = FloatArray(16)
    private val innerY = FloatArray(16)

    override fun emitGeometry(
        context: LaserShowSceneContext,
        emitter: LaserBeamEmitter,
        blendAlpha: Float,
        morphScale: Float
    ) {
        if (blendAlpha <= 0.004f) return
        val s = context.settings
        val audio = context.audio

        val bass = context.effectiveEnergy(audio.bass, 0.16f)
        val mid = context.effectiveEnergy(audio.mid, 0.18f)
        val treble = context.effectiveEnergy(audio.treble, 0.15f)
        val beat = audio.beatPulse

        val sym = s.symmetry.coerceIn(2, 16)
        val complexity = s.geometryComplexity.coerceIn(0.35f, 1.8f)
        val transformAmt = s.transformationIntensity.coerceIn(0.1f, 2.0f)
        val moveAmt = s.movementIntensity.coerceIn(0.1f, 2.0f)

        val largeScale = (0.80f + bass * 0.34f + beat * 0.22f) * morphScale
        val rotBase = context.rotationPhase * (0.42f + mid * 0.52f)
        val morphWave = 0.5f + 0.5f * sin((context.morphPhase * 0.95f).toDouble()).toFloat()

        // Slight architectural orbital parallax for depth feel
        val shiftX = LaserPaletteMath.sinF(context.elapsedTime * 0.61f) * 0.04f * moveAmt
        val shiftY = LaserPaletteMath.cosF(context.elapsedTime * 0.49f) * 0.04f * moveAmt

        // Layer 1: Interlocked Dual Rotating Triangles / Hexagram Matrix
        val triClusterCount = max(2, min(4, (sym / 2).coerceAtLeast(2)))
        val triBaseRadius = 0.78f * largeScale
        LaserPaletteMath.samplePaletteColor(s, 0.08f, context.colorPhase * 0.24f, colorA)
        LaserPaletteMath.samplePaletteColor(s, 0.44f, context.colorPhase * 0.30f, colorB)

        for (tIdx in 0 until triClusterCount) {
            val dir = if ((tIdx and 1) == 0) 1f else -1f
            val angleOffset = rotBase * dir * (0.85f + tIdx * 0.22f) + tIdx * (PI.toFloat() / triClusterCount.toFloat())
            val aspectSquash = 1f + (morphWave - 0.5f) * 0.32f * transformAmt * dir
            val rLayer = triBaseRadius * (1.0f - tIdx * 0.14f)
            val col = if ((tIdx and 1) == 0) colorA else colorB
            val intensity = blendAlpha * (0.72f + bass * 0.32f + beat * 0.38f - tIdx * 0.08f)

            emitTriangle(
                emitter = emitter,
                cx = shiftX * dir,
                cy = shiftY * dir,
                radiusX = rLayer * aspectSquash,
                radiusY = rLayer / max(0.65f, aspectSquash),
                rotation = angleOffset,
                r = col.r,
                g = col.g,
                b = col.b,
                intensity = intensity,
                widthScale = 1.05f - tIdx * 0.12f
            )
        }

        // Layer 2: Rotating Diamond Lattice Ring (4-point diamond crystals arranged around center)
        val diamondCount = max(4, (sym * (0.75f + complexity * 0.4f)).toInt()).coerceIn(4, 14)
        val twoPi = LaserPaletteMath.TWO_PI
        val step = twoPi / diamondCount.toFloat()
        val ringOrbitRadius = (0.48f + bass * 0.20f + beat * 0.12f) * morphScale
        val diamondLen = (0.28f + 0.12f * morphWave * transformAmt + mid * 0.14f) * morphScale
        val diamondWidth = (0.11f + treble * 0.08f) * morphScale

        LaserPaletteMath.samplePaletteColor(s, 0.68f, context.colorPhase * 0.38f, colorC)

        for (d in 0 until diamondCount) {
            val a = -rotBase * 1.18f + d * step
            val cx = shiftX * 0.5f + LaserPaletteMath.cosF(a) * ringOrbitRadius
            val cy = shiftY * 0.5f + LaserPaletteMath.sinF(a) * ringOrbitRadius
            val localRot = a + morphWave * 0.65f * transformAmt * (if ((d and 1) == 0) 1f else -1f)

            val ux = LaserPaletteMath.cosF(localRot)
            val uy = LaserPaletteMath.sinF(localRot)
            val px = -uy
            val py = ux

            val tipX1 = cx + ux * diamondLen
            val tipY1 = cy + uy * diamondLen
            val tipX2 = cx - ux * diamondLen
            val tipY2 = cy - uy * diamondLen
            val sideX1 = cx + px * diamondWidth
            val sideY1 = cy + py * diamondWidth
            val sideX2 = cx - px * diamondWidth
            val sideY2 = cy - py * diamondWidth

            val dIntensity = blendAlpha * (0.64f + mid * 0.38f + beat * 0.30f)

            emitter.emitBeam(tipX1, tipY1, sideX1, sideY1, colorC.r, colorC.g, colorC.b, dIntensity, 0.80f, 1.05f)
            emitter.emitBeam(sideX1, sideY1, tipX2, tipY2, colorC.r, colorC.g, colorC.b, dIntensity, 0.80f, 1.05f)
            emitter.emitBeam(tipX2, tipY2, sideX2, sideY2, colorC.r, colorC.g, colorC.b, dIntensity, 0.80f, 1.05f)
            emitter.emitBeam(sideX2, sideY2, tipX1, tipY1, colorC.r, colorC.g, colorC.b, dIntensity, 0.80f, 1.05f)

            outerX[d] = tipX1
            outerY[d] = tipY1
            innerX[d] = tipX2
            innerY[d] = tipY2
        }

        // Layer 3: Structural Matrix Chords bridging adjacent diamonds & criss-crossing inner web
        val webIntensity = blendAlpha * (0.45f + treble * 0.52f + beat * 0.25f)
        for (d in 0 until diamondCount) {
            val next = (d + 1) % diamondCount
            val skip = (d + 2) % diamondCount
            emitter.emitBeam(
                x1 = outerX[d],
                y1 = outerY[d],
                x2 = outerX[next],
                y2 = outerY[next],
                r = colorA.r,
                g = colorA.g,
                b = colorA.b,
                intensity = webIntensity * 0.85f,
                widthScale = 0.65f,
                coreBias = 1.0f
            )
            if (complexity >= 0.8f) {
                emitter.emitBeam(
                    x1 = innerX[d],
                    y1 = innerY[d],
                    x2 = innerX[skip],
                    y2 = innerY[skip],
                    r = colorB.r,
                    g = colorB.g,
                    b = colorB.b,
                    intensity = webIntensity * 0.72f,
                    widthScale = 0.55f,
                    coreBias = 1.15f
                )
            }
        }

        // Layer 4: High-Frequency Inner Crystalline Matrix Core (counter-rotating diamond + triangle)
        val innerScale = (0.22f + treble * 0.14f + beat * 0.12f) * morphScale
        val innerRot = rotBase * 2.15f
        emitTriangle(
            emitter = emitter,
            cx = 0f,
            cy = 0f,
            radiusX = innerScale,
            radiusY = innerScale,
            rotation = innerRot,
            r = colorC.r,
            g = colorC.g,
            b = colorC.b,
            intensity = blendAlpha * (0.78f + treble * 0.58f + beat * 0.42f),
            widthScale = 0.72f
        )
        emitTriangle(
            emitter = emitter,
            cx = 0f,
            cy = 0f,
            radiusX = innerScale * 0.92f,
            radiusY = innerScale * 0.92f,
            rotation = -innerRot + PI.toFloat(),
            r = colorA.r,
            g = colorA.g,
            b = colorA.b,
            intensity = blendAlpha * (0.78f + treble * 0.58f + beat * 0.42f),
            widthScale = 0.72f
        )

        emitter.emitFocalPoint(
            x = 0f,
            y = 0f,
            radius = (0.032f + bass * 0.03f + beat * 0.04f) * morphScale,
            r = colorC.r,
            g = colorC.g,
            b = colorC.b,
            intensity = blendAlpha * (0.9f + beat * 0.7f)
        )
    }

    private fun emitTriangle(
        emitter: LaserBeamEmitter,
        cx: Float,
        cy: Float,
        radiusX: Float,
        radiusY: Float,
        rotation: Float,
        r: Float,
        g: Float,
        b: Float,
        intensity: Float,
        widthScale: Float
    ) {
        val twoPiOver3 = (2.0 * PI / 3.0).toFloat()
        val x0 = cx + cos(rotation.toDouble()).toFloat() * radiusX
        val y0 = cy + sin(rotation.toDouble()).toFloat() * radiusY
        val x1 = cx + cos((rotation + twoPiOver3).toDouble()).toFloat() * radiusX
        val y1 = cy + sin((rotation + twoPiOver3).toDouble()).toFloat() * radiusY
        val x2 = cx + cos((rotation + 2f * twoPiOver3).toDouble()).toFloat() * radiusX
        val y2 = cy + sin((rotation + 2f * twoPiOver3).toDouble()).toFloat() * radiusY

        emitter.emitBeam(x0, y0, x1, y1, r, g, b, intensity, widthScale, 1.15f)
        emitter.emitBeam(x1, y1, x2, y2, r, g, b, intensity, widthScale, 1.15f)
        emitter.emitBeam(x2, y2, x0, y0, r, g, b, intensity, widthScale, 1.15f)
    }
}
