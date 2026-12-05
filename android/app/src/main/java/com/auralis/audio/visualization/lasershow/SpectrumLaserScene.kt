package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowSceneType
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * SCENE 4 — SPECTRUM
 *
 * Visual identity:
 * - Multicolor evolving geometric laser structures (harmonic rose crowns, twin symmetry wings, and chromatic radial webs)
 * - Smooth, coherent color transitions cycling across geometry layers & vertices
 * - Dynamic dual focal points orbiting symmetrically around center stage
 * - Multi-layered intersecting & morphing beams without falling back to flat equalizer bars
 *
 * Audio response:
 * - Bass drives large-scale harmonic wave expansion & outer envelope amplitude
 * - Mid frequencies drive geometry rotation, morphing & chromatic transition speed
 * - High frequencies ignite crisp fine chromatic inner rays & vertex shimmer
 * - Beat events trigger synchronized multicolor visual phase shifts & focal bursts
 */
class SpectrumLaserScene : LaserShowScene {
    override val sceneType: LaserShowSceneType = LaserShowSceneType.SPECTRUM

    private val colorA = LaserRgbColor()
    private val colorB = LaserRgbColor()

    private val ringX = FloatArray(MAX_POINTS)
    private val ringY = FloatArray(MAX_POINTS)
    private val innerX = FloatArray(MAX_POINTS)
    private val innerY = FloatArray(MAX_POINTS)

    companion object {
        private const val MAX_POINTS = 64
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
        val mid = context.effectiveEnergy(audio.mid, 0.19f)
        val treble = context.effectiveEnergy(audio.treble, 0.16f)
        val beat = audio.beatPulse

        val sym = s.symmetry.coerceIn(2, 16)
        val complexity = s.geometryComplexity.coerceIn(0.35f, 1.8f)
        val transformAmt = s.transformationIntensity.coerceIn(0.1f, 2.0f)
        val moveAmt = s.movementIntensity.coerceIn(0.1f, 2.0f)

        val twoPi = LaserPaletteMath.TWO_PI
        val pointCount = max(18, (sym * 4 * (0.7f + complexity * 0.45f)).toInt()).coerceIn(18, MAX_POINTS)
        val angleStep = twoPi / pointCount.toFloat()

        // Smooth multicolor evolution rate responds to mid energy & spectral centroid
        val chromaPhase = context.colorPhase * (0.45f + mid * 0.45f) + audio.spectralCentroid * 0.35f
        val baseSpin = context.rotationPhase * (0.38f + mid * 0.48f)
        val largeAmp = (0.68f + bass * 0.38f + beat * 0.24f) * morphScale
        val lobes = max(3, sym / 2)

        // Dynamic twin orbiting focal points
        val orbitR = (0.14f + mid * 0.14f) * moveAmt * morphScale
        val orbitAngle = context.elapsedTime * (0.85f + mid * 0.55f)
        val f1x = LaserPaletteMath.cosF(orbitAngle) * orbitR * context.aspectRatio * 0.6f
        val f1y = LaserPaletteMath.sinF(orbitAngle) * orbitR
        val f2x = -f1x
        val f2y = -f1y

        // Layer 1 & Layer 2: Multicolor Harmonic Rose Crown + Counter-Phased Inner Envelope
        for (i in 0 until pointCount) {
            val theta = baseSpin + i * angleStep
            val binIdx = (i * LaserShowAudioFrame.BAND_COUNT / pointCount)
                .coerceIn(0, LaserShowAudioFrame.BAND_COUNT - 1)
            val binEnergy = if (audio.isAudioActive) {
                audio.bands[binIdx]
            } else {
                0.18f + 0.08f * sin((i * 0.6f + context.elapsedTime * 1.4f).toDouble()).toFloat()
            }

            val harmonic1 = sin((theta * lobes + context.morphPhase * 1.6f).toDouble()).toFloat()
            val harmonic2 = cos((theta * (lobes + 2) - context.morphPhase * 1.2f).toDouble()).toFloat()

            val outerR = (largeAmp * (0.62f + 0.26f * harmonic1 * transformAmt + binEnergy * 0.38f))
                .coerceIn(0.22f, 1.55f)
            val innerR = (largeAmp * (0.34f + 0.16f * harmonic2 * transformAmt + bass * 0.18f + beat * 0.12f))
                .coerceIn(0.12f, 1.05f)

            ringX[i] = LaserPaletteMath.cosF(theta) * outerR
            ringY[i] = LaserPaletteMath.sinF(theta) * outerR
            innerX[i] = LaserPaletteMath.cosF(-theta + 0.25f) * innerR
            innerY[i] = LaserPaletteMath.sinF(-theta + 0.25f) * innerR
        }

        // Emit multicolor perimeter beams + diagonal harmonic cross-strands
        for (i in 0 until pointCount) {
            val next = (i + 1) % pointCount
            val tFrac = i.toFloat() / pointCount.toFloat()
            LaserPaletteMath.sampleSpectrumSweepColor(
                settings = s,
                huePhase = tFrac + chromaPhase,
                paletteMix = 0.28f,
                out = colorA
            )
            LaserPaletteMath.sampleSpectrumSweepColor(
                settings = s,
                huePhase = tFrac + chromaPhase + 0.42f,
                paletteMix = 0.28f,
                out = colorB
            )

            emitter.emitBeam(
                x1 = ringX[i],
                y1 = ringY[i],
                x2 = ringX[next],
                y2 = ringY[next],
                r = colorA.r,
                g = colorA.g,
                b = colorA.b,
                intensity = blendAlpha * (0.76f + bass * 0.34f + beat * 0.40f),
                widthScale = 1.02f,
                coreBias = 1.12f
            )

            emitter.emitBeam(
                x1 = innerX[i],
                y1 = innerY[i],
                x2 = innerX[next],
                y2 = innerY[next],
                r = colorB.r,
                g = colorB.g,
                b = colorB.b,
                intensity = blendAlpha * (0.66f + mid * 0.36f + beat * 0.30f),
                widthScale = 0.82f,
                coreBias = 1.05f
            )

            // Cross-connect harmonic struts across layers every N steps
            if ((i % max(2, pointCount / (sym * 2))) == 0) {
                val crossIdx = (i + pointCount / 4) % pointCount
                emitter.emitBeam(
                    x1 = innerX[i],
                    y1 = innerY[i],
                    x2 = ringX[crossIdx],
                    y2 = ringY[crossIdx],
                    r = colorA.r,
                    g = colorA.g,
                    b = colorA.b,
                    intensity = blendAlpha * (0.42f + treble * 0.56f + beat * 0.24f),
                    widthScale = 0.58f,
                    coreBias = 1.0f
                )
            }
        }

        // Layer 3: Symmetrical Chromatic Rays bridging Twin Dynamic Focal Points to Outer Harmonic Peaks
        val spokeStride = max(2, pointCount / sym.coerceIn(2, 16))
        for (i in 0 until pointCount step spokeStride) {
            val tFrac = i.toFloat() / pointCount.toFloat()
            LaserPaletteMath.sampleSpectrumSweepColor(
                settings = s,
                huePhase = tFrac + chromaPhase + 0.18f,
                paletteMix = 0.22f,
                out = colorA
            )
            val useFirstFocal = ((i / spokeStride) and 1) == 0
            val fx = if (useFirstFocal) f1x else f2x
            val fy = if (useFirstFocal) f1y else f2y

            emitter.emitBeam(
                x1 = fx,
                y1 = fy,
                x2 = ringX[i],
                y2 = ringY[i],
                r = colorA.r,
                g = colorA.g,
                b = colorA.b,
                intensity = blendAlpha * (0.50f + treble * 0.58f + mid * 0.24f + beat * 0.32f),
                widthScale = 0.66f,
                coreBias = 1.15f
            )
        }

        // Dual chromatic focal points linked by energetic central laser filament
        LaserPaletteMath.sampleSpectrumSweepColor(s, chromaPhase, 0.2f, colorA)
        LaserPaletteMath.sampleSpectrumSweepColor(s, chromaPhase + 0.5f, 0.2f, colorB)

        emitter.emitBeam(
            x1 = f1x,
            y1 = f1y,
            x2 = f2x,
            y2 = f2y,
            r = (colorA.r + colorB.r) * 0.5f,
            g = (colorA.g + colorB.g) * 0.5f,
            b = (colorA.b + colorB.b) * 0.5f,
            intensity = blendAlpha * (0.85f + beat * 0.55f + treble * 0.35f),
            widthScale = 0.90f,
            coreBias = 1.3f
        )

        val nodeRad = (0.034f + bass * 0.032f + beat * 0.042f) * morphScale
        emitter.emitFocalPoint(f1x, f1y, nodeRad, colorA.r, colorA.g, colorA.b, blendAlpha * (0.95f + beat * 0.6f))
        emitter.emitFocalPoint(f2x, f2y, nodeRad, colorB.r, colorB.g, colorB.b, blendAlpha * (0.95f + beat * 0.6f))
    }
}
