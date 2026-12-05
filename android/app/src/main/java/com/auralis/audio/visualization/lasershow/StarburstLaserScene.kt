package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowSceneType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * SCENE 1 — STARBURST
 *
 * Visual identity:
 * - Symmetrical primary and secondary radial laser rays erupting from a dynamic focal point
 * - Multi-layered intersecting chord & star-polygon webs expanding and contracting with depth
 * - Radiant central energy point with rotating inner cross-needles
 * - Fine high-frequency outer crown splitters reacting to treble bins
 *
 * Audio response:
 * - Bass expands radial reach & central core energy
 * - Mid frequencies accelerate counter-rotation & focal orbital drift
 * - High frequencies ignite fine secondary splitter rays & outer tips
 * - Beat events fire coordinated radial shockwave bursts & focal flare surges
 */
class StarburstLaserScene : LaserShowScene {
    override val sceneType: LaserShowSceneType = LaserShowSceneType.STARBURST

    private val colorTmp = LaserRgbColor()
    private val colorSec = LaserRgbColor()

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
        val treble = context.effectiveEnergy(audio.treble, 0.14f)
        val beat = audio.beatPulse

        val sym = s.symmetry.coerceIn(2, 16)
        val complexity = s.geometryComplexity.coerceIn(0.35f, 1.8f)
        val transformAmt = s.transformationIntensity.coerceIn(0.1f, 2.0f)
        val moveAmt = s.movementIntensity.coerceIn(0.1f, 2.0f)

        // Dynamic focal point drifting smoothly on Lissajous path scaled by mid & movement
        val focalDrift = (0.045f + mid * 0.085f) * moveAmt * morphScale
        val fx = LaserPaletteMath.cosF(context.elapsedTime * 0.72f) * focalDrift * context.aspectRatio * 0.65f
        val fy = LaserPaletteMath.sinF(context.elapsedTime * 1.13f) * focalDrift * 0.72f

        val baseExpand = (0.62f + bass * 0.56f + beat * 0.34f) * morphScale
        val midRot = context.rotationPhase * (0.48f + mid * 0.55f)
        val counterRot = -context.rotationPhase * (0.34f + mid * 0.42f)

        // Layer 1: Primary Radial Starburst Rays (with staggered inner-gap & harmonic ray lengths)
        val primaryRayCount = max(6, (sym * (1.25f + complexity * 0.75f)).toInt()).coerceIn(6, 36)
        val twoPi = LaserPaletteMath.TWO_PI
        val stepAngle = twoPi / primaryRayCount.toFloat()

        for (i in 0 until primaryRayCount) {
            val binIdx = (i * LaserShowAudioFrame.BAND_COUNT / primaryRayCount)
                .coerceIn(0, LaserShowAudioFrame.BAND_COUNT - 1)
            val bandMag = if (audio.isAudioActive) audio.bands[binIdx] else (0.15f + 0.08f * sin(i * 1.3f + context.elapsedTime))
            val isEven = (i and 1) == 0

            val angularWobble = sin((context.morphPhase * 1.7f + i * 0.85f).toDouble()).toFloat() * 0.045f * transformAmt
            val angle = midRot + i * stepAngle + angularWobble
            val cosA = LaserPaletteMath.cosF(angle)
            val sinA = LaserPaletteMath.sinF(angle)

            val innerR = (if (isEven) 0.032f else 0.095f) * (1f + beat * 0.35f) * morphScale
            val outerR = (baseExpand * (0.58f + bandMag * 0.52f + if (isEven) 0.24f else 0.06f))
                .coerceIn(0.24f, 1.85f)

            LaserPaletteMath.samplePaletteColor(
                settings = s,
                t = i.toFloat() / primaryRayCount.toFloat(),
                colorShift = context.colorPhase * 0.28f,
                out = colorTmp
            )

            val rayIntensity = blendAlpha * (0.68f + bass * 0.36f + beat * 0.40f + bandMag * 0.25f)
            emitter.emitBeam(
                x1 = fx + cosA * innerR,
                y1 = fy + sinA * innerR,
                x2 = fx + cosA * outerR,
                y2 = fy + sinA * outerR,
                r = colorTmp.r,
                g = colorTmp.g,
                b = colorTmp.b,
                intensity = rayIntensity,
                widthScale = if (isEven) 1.08f else 0.82f,
                coreBias = if (isEven) 1.15f else 0.92f
            )

            // High-frequency forked tip splitters on even primary rays
            if (isEven && (treble > 0.14f || !audio.isAudioActive)) {
                val forkSpread = (0.09f + treble * 0.14f) * transformAmt
                val forkBaseR = outerR * (0.56f + 0.10f * sin((context.morphPhase + i).toDouble()).toFloat())
                val forkTipR = outerR * (0.92f + treble * 0.26f)
                val bx = fx + cosA * forkBaseR
                val by = fy + sinA * forkBaseR

                LaserPaletteMath.samplePaletteColor(
                    settings = s,
                    t = (i.toFloat() / primaryRayCount.toFloat()) + 0.35f,
                    colorShift = context.colorPhase * 0.42f,
                    out = colorSec
                )

                val tipIntensity = blendAlpha * (0.42f + treble * 0.72f + beat * 0.25f)
                for (side in -1..1 step 2) {
                    val fa = angle + side * forkSpread
                    emitter.emitBeam(
                        x1 = bx,
                        y1 = by,
                        x2 = fx + LaserPaletteMath.cosF(fa) * forkTipR,
                        y2 = fy + LaserPaletteMath.sinF(fa) * forkTipR,
                        r = colorSec.r,
                        g = colorSec.g,
                        b = colorSec.b,
                        intensity = tipIntensity,
                        widthScale = 0.62f,
                        coreBias = 1.08f
                    )
                }
            }
        }

        // Layer 2: Intersecting Star-Chord Webs (2 counter-rotating concentric star-polygons)
        val chordSpokes = sym.coerceIn(3, 16)
        val chordStep = twoPi / chordSpokes.toFloat()
        val starJump = max(2, (chordSpokes / 2) - if (chordSpokes > 5) 1 else 0)

        for (layer in 0 until 2) {
            val layerRot = if (layer == 0) counterRot else (midRot * 1.35f + chordStep * 0.5f)
            val radius = (if (layer == 0) 0.34f + bass * 0.24f else 0.64f + bass * 0.32f + beat * 0.18f) * morphScale
            val pinch = (if (layer == 0) 0.55f else 0.72f) + 0.18f * sin((context.morphPhase * 1.4f + layer).toDouble()).toFloat() * transformAmt

            LaserPaletteMath.samplePaletteColor(
                settings = s,
                t = 0.22f + layer * 0.45f,
                colorShift = context.colorPhase * 0.35f,
                out = colorTmp
            )

            val chordIntensity = blendAlpha * (if (layer == 0) 0.84f + mid * 0.32f else 0.62f + bass * 0.34f)
            for (k in 0 until chordSpokes) {
                val a0 = layerRot + k * chordStep
                val a1 = layerRot + ((k + starJump) % chordSpokes) * chordStep
                val aMid = a0 + chordStep * 0.5f

                val x0 = fx + LaserPaletteMath.cosF(a0) * radius
                val y0 = fy + LaserPaletteMath.sinF(a0) * radius
                val x1 = fx + LaserPaletteMath.cosF(a1) * radius
                val y1 = fy + LaserPaletteMath.sinF(a1) * radius
                val xm = fx + LaserPaletteMath.cosF(aMid) * (radius * pinch)
                val ym = fy + LaserPaletteMath.sinF(aMid) * (radius * pinch)

                emitter.emitBeam(
                    x1 = x0,
                    y1 = y0,
                    x2 = x1,
                    y2 = y1,
                    r = colorTmp.r,
                    g = colorTmp.g,
                    b = colorTmp.b,
                    intensity = chordIntensity,
                    widthScale = 0.85f,
                    coreBias = 1.05f
                )

                // Intersecting petal edge to inner valley
                emitter.emitBeam(
                    x1 = x0,
                    y1 = y0,
                    x2 = xm,
                    y2 = ym,
                    r = colorTmp.r,
                    g = colorTmp.g,
                    b = colorTmp.b,
                    intensity = chordIntensity * 0.75f,
                    widthScale = 0.68f,
                    coreBias = 0.95f
                )
            }
        }

        // Layer 3: Expanding Beat Shockwave Star Ring
        val waveRadius = ((context.beatShockwavePhase * 1.15f) % 1.35f) * morphScale
        if (waveRadius > 0.06f && (beat > 0.08f || bass > 0.14f || !audio.isAudioActive)) {
            val fadeOut = (1f - waveRadius / 1.35f).coerceIn(0f, 1f)
            val shockIntensity = blendAlpha * fadeOut * (0.55f + beat * 0.85f + bass * 0.25f)
            val segments = max(8, sym * 2)
            val sStep = twoPi / segments.toFloat()
            LaserPaletteMath.samplePaletteColor(s, 0.72f, context.colorPhase * 0.6f, colorSec)

            for (i in 0 until segments) {
                val a0 = counterRot * 1.5f + i * sStep
                val a1 = a0 + sStep * 0.72f // broken dashed laser burst rather than static solid ring
                val spike = if ((i and 1) == 0) 1.12f else 0.92f
                emitter.emitBeam(
                    x1 = fx + LaserPaletteMath.cosF(a0) * waveRadius * spike,
                    y1 = fy + LaserPaletteMath.sinF(a0) * waveRadius * spike,
                    x2 = fx + LaserPaletteMath.cosF(a1) * waveRadius,
                    y2 = fy + LaserPaletteMath.sinF(a1) * waveRadius,
                    r = colorSec.r,
                    g = colorSec.g,
                    b = colorSec.b,
                    intensity = shockIntensity,
                    widthScale = 0.78f,
                    coreBias = 1.2f
                )
            }
        }

        // Layer 4: High-energy Central Star Core & Focal Node
        val coreCrossCount = min(8, max(3, sym / 2))
        val coreLength = (0.14f + bass * 0.16f + beat * 0.14f) * morphScale
        LaserPaletteMath.samplePaletteColor(s, 0.05f, context.colorPhase * 0.18f, colorTmp)
        for (c in 0 until coreCrossCount) {
            val ca = -midRot * 1.8f + c * (PI.toFloat() / coreCrossCount.toFloat())
            val dx = LaserPaletteMath.cosF(ca) * coreLength
            val dy = LaserPaletteMath.sinF(ca) * coreLength
            emitter.emitBeam(
                x1 = fx - dx,
                y1 = fy - dy,
                x2 = fx + dx,
                y2 = fy + dy,
                r = (colorTmp.r * 0.55f + 0.45f).coerceAtMost(1f),
                g = (colorTmp.g * 0.55f + 0.45f).coerceAtMost(1f),
                b = (colorTmp.b * 0.55f + 0.45f).coerceAtMost(1f),
                intensity = blendAlpha * (0.95f + beat * 0.65f + bass * 0.35f),
                widthScale = 1.15f,
                coreBias = 1.45f
            )
        }

        emitter.emitFocalPoint(
            x = fx,
            y = fy,
            radius = (0.048f + bass * 0.055f + beat * 0.065f) * morphScale,
            r = (colorTmp.r * 0.4f + 0.6f).coerceAtMost(1f),
            g = (colorTmp.g * 0.4f + 0.6f).coerceAtMost(1f),
            b = (colorTmp.b * 0.4f + 0.6f).coerceAtMost(1f),
            intensity = blendAlpha * (1.1f + bass * 0.5f + beat * 0.8f)
        )
    }
}
