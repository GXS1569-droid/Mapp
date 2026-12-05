package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowSceneType
import kotlin.math.max
import kotlin.math.sin

/**
 * SCENE 2 — INFINITE TUNNEL
 *
 * Visual identity:
 * - Converging perspective laser rails rushing continuously toward/from a central vanishing point
 * - Repeating 3D geometric frames (polygons / star-beveled rings) projected via perspective division `1 / z`
 * - Rotating twist & banking camera motion creating unmistakable 3D spatial depth
 * - Smooth depth wrapping without visual popping
 *
 * Audio response:
 * - Bass boosts forward tunnel speed, frame radial expansion & depth surge
 * - Mid frequencies control tunnel roll/rotation, twist & camera vanishing-point bank
 * - High frequencies ignite diagonal cross-lattice rails & fine depth struts
 * - Beat events trigger synchronized glowing pulse frames surging from infinity
 */
class InfiniteTunnelLaserScene : LaserShowScene {
    override val sceneType: LaserShowSceneType = LaserShowSceneType.INFINITE_TUNNEL

    private val colorPrimary = LaserRgbColor()
    private val colorSecondary = LaserRgbColor()

    private val prevRingX = FloatArray(MAX_SIDES)
    private val prevRingY = FloatArray(MAX_SIDES)
    private val curRingX = FloatArray(MAX_SIDES)
    private val curRingY = FloatArray(MAX_SIDES)

    companion object {
        private const val MAX_SIDES = 18
        private const val MAX_RINGS = 18
    }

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

        val sides = s.symmetry.coerceIn(4, 16)
        val complexity = s.geometryComplexity.coerceIn(0.35f, 1.8f)
        val transformAmt = s.transformationIntensity.coerceIn(0.1f, 2.0f)
        val moveAmt = s.movementIntensity.coerceIn(0.1f, 2.0f)

        val ringCount = (10 + (complexity * 4.5f).toInt()).coerceIn(9, MAX_RINGS)
        val zNear = 0.55f
        val zFar = 11.5f
        val zSpan = zFar - zNear

        // Vanishing point subtly steers like flying through a laser corridor
        val sway = (0.09f + mid * 0.14f) * moveAmt
        val vanishX = LaserPaletteMath.sinF(context.elapsedTime * 0.55f) * sway * context.aspectRatio * 0.55f
        val vanishY = LaserPaletteMath.cosF(context.elapsedTime * 0.43f) * sway * 0.55f

        val tunnelTwist = context.rotationPhase * (0.35f + mid * 0.45f)
        val depthAdvance = context.depthPhase * (0.95f + bass * 0.65f)
        val fovScale = (1.15f + bass * 0.28f + beat * 0.16f) * morphScale
        val twoPi = LaserPaletteMath.TWO_PI
        val sideStep = twoPi / sides.toFloat()

        // Sort back-to-front by wrapping phase u in [0..1) where 0=far, 1=near
        var hasPrevRing = false

        for (rIdx in 0 until ringCount) {
            val baseU = rIdx.toFloat() / ringCount.toFloat()
            val u = ((baseU + depthAdvance * 0.22f) % 1.0f + 1.0f) % 1.0f
            // Exponential depth curve packs rings densely near the vanishing point for realistic 3D horizon
            val depthFrac = u * u
            val z = zFar - depthFrac * (zSpan - 0.15f)
            val invZ = 1.0f / z

            // Smooth fade-in from vanishing point & gentle fade-out before clipping camera plane
            val farFade = LaserPaletteMath.smoothstep(0.02f, 0.24f, u)
            val nearFade = 1.0f - LaserPaletteMath.smoothstep(0.88f, 1.0f, u)
            val ringAlpha = blendAlpha * farFade * nearFade

            // Bass pulse ripples along the Z axis
            val zWave = sin((u * 9.0f - context.elapsedTime * 4.2f).toDouble()).toFloat() *
                (0.08f + bass * 0.20f) * transformAmt
            val radius3d = (1.42f + zWave + beat * 0.24f * u) * fovScale
            val ringTwist = tunnelTwist + (1f - u) * (0.85f + mid * 1.15f) * transformAmt

            // Dynamic cross-section star morphing driven by mid + transformationIntensity
            val starIndent = 0.16f * sin((context.morphPhase * 1.25f + u * 3.2f).toDouble()).toFloat() * transformAmt

            // Perspective-projected tunnel frame vertices
            for (v in 0 until sides) {
                val angle = ringTwist + v * sideStep
                val vertexScale = if ((v and 1) == 0) (1.0f + starIndent) else (1.0f - starIndent)
                val wx = vanishX * (1f - u) + LaserPaletteMath.cosF(angle) * radius3d * vertexScale
                val wy = vanishY * (1f - u) + LaserPaletteMath.sinF(angle) * radius3d * vertexScale
                curRingX[v] = wx * invZ
                curRingY[v] = wy * invZ
            }

            if (ringAlpha > 0.01f) {
                LaserPaletteMath.samplePaletteColor(
                    settings = s,
                    t = u * 0.85f,
                    colorShift = context.colorPhase * 0.25f,
                    out = colorPrimary
                )

                // Coordinated beat pulse highlight traveling cleanly along the tunnel frames
                val pulsePos = (context.beatShockwavePhase * 0.75f) % 1.0f
                val pulseDist = kotlin.math.abs(u - pulsePos)
                val pulseBoost = max(0f, 1f - pulseDist * 5.2f) * (0.45f + beat * 1.05f)
                val frameIntensity = ringAlpha * (0.48f + u * 0.45f + bass * 0.28f + pulseBoost)

                for (v in 0 until sides) {
                    val nextV = (v + 1) % sides
                    emitter.emitBeam(
                        x1 = curRingX[v],
                        y1 = curRingY[v],
                        x2 = curRingX[nextV],
                        y2 = curRingY[nextV],
                        r = colorPrimary.r,
                        g = colorPrimary.g,
                        b = colorPrimary.b,
                        intensity = frameIntensity,
                        widthScale = 0.65f + u * 0.55f,
                        coreBias = 0.95f + u * 0.35f
                    )
                }

                // Connect consecutive depth rings ONLY when they do not wrap across u=1 -> u=0
                if (hasPrevRing && u > (1f / ringCount.toFloat()) * 0.5f) {
                    // Check distance sanity to prevent wraparound streaks
                    val dxTest = curRingX[0] - prevRingX[0]
                    val dyTest = curRingY[0] - prevRingY[0]
                    if (dxTest * dxTest + dyTest * dyTest < 1.8f) {
                        LaserPaletteMath.samplePaletteColor(
                            settings = s,
                            t = u * 0.85f + 0.38f,
                            colorShift = context.colorPhase * 0.32f,
                            out = colorSecondary
                        )
                        val railIntensity = ringAlpha * (0.36f + u * 0.42f + treble * 0.35f)
                        for (v in 0 until sides) {
                            emitter.emitBeam(
                                x1 = prevRingX[v],
                                y1 = prevRingY[v],
                                x2 = curRingX[v],
                                y2 = curRingY[v],
                                r = colorSecondary.r,
                                g = colorSecondary.g,
                                b = colorSecondary.b,
                                intensity = railIntensity,
                                widthScale = 0.58f + u * 0.38f,
                                coreBias = 0.90f
                            )

                            // High-frequency diagonal cross-brace lattice between frames
                            if ((v and 1) == 0 && (treble > 0.16f || !audio.isAudioActive)) {
                                val nextV = (v + 1) % sides
                                emitter.emitBeam(
                                    x1 = prevRingX[v],
                                    y1 = prevRingY[v],
                                    x2 = curRingX[nextV],
                                    y2 = curRingY[nextV],
                                    r = colorSecondary.r,
                                    g = colorSecondary.g,
                                    b = colorSecondary.b,
                                    intensity = railIntensity * (0.38f + treble * 0.62f),
                                    widthScale = 0.45f,
                                    coreBias = 1.05f
                                )
                            }
                        }
                    }
                }
            }

            for (v in 0 until sides) {
                prevRingX[v] = curRingX[v]
                prevRingY[v] = curRingY[v]
            }
            hasPrevRing = true
        }

        // Continuous vanishing-point perspective guide beams (horizon -> outer screen corners)
        val railCount = max(4, sides / 2)
        val railStep = twoPi / railCount.toFloat()
        LaserPaletteMath.samplePaletteColor(s, 0.55f, context.colorPhase * 0.45f, colorSecondary)
        val horizonX = vanishX * (1f / zFar)
        val horizonY = vanishY * (1f / zFar)

        for (i in 0 until railCount) {
            val angle = tunnelTwist + i * railStep
            val binVal = if (audio.isAudioActive) audio.bands[(i * 3) % LaserShowAudioFrame.BAND_COUNT] else 0.2f
            val reach = (1.65f + bass * 0.35f) * morphScale
            emitter.emitBeam(
                x1 = horizonX,
                y1 = horizonY,
                x2 = horizonX + LaserPaletteMath.cosF(angle) * reach,
                y2 = horizonY + LaserPaletteMath.sinF(angle) * reach,
                r = colorSecondary.r,
                g = colorSecondary.g,
                b = colorSecondary.b,
                intensity = blendAlpha * (0.34f + treble * 0.42f + binVal * 0.22f + beat * 0.28f),
                widthScale = 0.62f,
                coreBias = 1.10f
            )
        }

        // Vanishing point luminous anchor
        emitter.emitFocalPoint(
            x = horizonX,
            y = horizonY,
            radius = (0.036f + bass * 0.035f + beat * 0.045f) * morphScale,
            r = colorPrimary.r,
            g = colorPrimary.g,
            b = colorPrimary.b,
            intensity = blendAlpha * (0.85f + beat * 0.65f + bass * 0.35f)
        )
    }
}
