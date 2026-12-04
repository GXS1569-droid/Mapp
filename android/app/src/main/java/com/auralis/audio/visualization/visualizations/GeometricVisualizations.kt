package com.auralis.audio.visualization.visualizations

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualizationAudioRequirement
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationParameterId
import com.auralis.audio.domain.model.VisualizationPerfTier
import com.auralis.audio.domain.model.VisualizationRenderTech
import com.auralis.audio.domain.model.VisualizationThumbnailMotif
import com.auralis.audio.domain.model.VisualizationThumbnailSpec
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.engine.BaseAuralisVisualization
import com.auralis.audio.visualization.gl.GlRenderToolkit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object GeometricVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> BaseAuralisVisualization>> = listOf(
        ROTATING_STRUCTURES_DESC to { RotatingGeometricStructuresVisualization(ROTATING_STRUCTURES_DESC) },
        REACTIVE_POLYGONS_DESC to { AudioReactivePolygonsVisualization(REACTIVE_POLYGONS_DESC) },
        CIRCULAR_RINGS_DESC to { CircularRingsVisualization(CIRCULAR_RINGS_DESC) },
        CONCENTRIC_FREQ_DESC to { ConcentricFrequencyRingsVisualization(CONCENTRIC_FREQ_DESC) },
        EXPANDING_BEAT_DESC to { ExpandingBeatRingsVisualization(EXPANDING_BEAT_DESC) },
        SYMMETRICAL_DESC to { SymmetricalGeometricPatternsVisualization(SYMMETRICAL_DESC) },
        WIREFRAME_DESC to { ReactiveWireframeStructuresVisualization(WIREFRAME_DESC) },
        LAYERED_TUNNELS_DESC to { LayeredGeometricTunnelsVisualization(LAYERED_TUNNELS_DESC) },
        FRACTAL_INSPIRED_DESC to { FractalGeometricPatternsVisualization(FRACTAL_INSPIRED_DESC) }
    )

    val ROTATING_STRUCTURES_DESC = VisualizationDescriptor(
        id = "geom_rotating_structures",
        name = "Rotating Geometric Structures",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.GEOMETRIC_WORLDS,
        secondaryCategories = setOf(VisualizationMainCategory.ARCHITECTURE, VisualizationMainCategory.MINIMAL_CLEAN),
        searchTags = listOf("rotating", "polygons", "nested", "architecture", "shapes"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_POLYGONS, densityHint = 5),
        description = "Nested counter-rotating harmonic polygons expanding smoothly with multi-band audio energy.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION,
            VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.AURORA, rotation = 0.55f, trailDecay = 0.72f)
    )

    val REACTIVE_POLYGONS_DESC = VisualizationDescriptor(
        id = "geom_reactive_polygons",
        name = "Audio-Reactive Polygons",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.GEOMETRIC_WORLDS,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.CYBERPUNK),
        searchTags = listOf("polygons", "morph", "contour", "deform", "rings"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_POLYGONS, densityHint = 4),
        description = "Deforming frequency-modulated polygon contours flexing around bass and midrange peaks.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION,
            VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.FREQUENCY_FOCUS, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.CYBERPUNK, trailDecay = 0.68f)
    )

    val CIRCULAR_RINGS_DESC = VisualizationDescriptor(
        id = "geom_circular_rings",
        name = "Circular Rings",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.GEOMETRIC_WORLDS,
        secondaryCategories = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.AUDIO_INSTRUMENTS),
        searchTags = listOf("gyroscope", "rings", "interlocking", "circular", "hud"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_RINGS, densityHint = 5, circular = true),
        description = "Segmented interlocking gyroscope rings rotating at harmonic frequency multiples.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION,
            VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.ICE_BLUE, trailDecay = 0.66f)
    )

    val CONCENTRIC_FREQ_DESC = VisualizationDescriptor(
        id = "geom_concentric_freq",
        name = "Concentric Frequency Rings",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.GEOMETRIC_WORLDS,
        secondaryCategories = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS, VisualizationMainCategory.SPECTRUM_FREQUENCY),
        searchTags = listOf("concentric", "gauge", "arcs", "frequency", "radial"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_RINGS, densityHint = 6, circular = true),
        description = "Multi-ring radial gauge mapping sub-bass through treble directly to arc sweep angles.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION, VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMERALD, trailDecay = 0.60f)
    )

    val EXPANDING_BEAT_DESC = VisualizationDescriptor(
        id = "geom_expanding_beat",
        name = "Expanding Beat Rings",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.LIGHT_ENERGY,
        secondaryCategories = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.PARTICLES),
        searchTags = listOf("shockwave", "rings", "beat", "pulse", "expanding"),
        audioRequirements = setOf(VisualizationAudioRequirement.BEAT_ONSET, VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_RINGS, densityHint = 4, circular = true),
        description = "Rhythmic beat-triggered shockwave rings radiating across the canvas.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.FREQUENCY_FOCUS,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.NEON, trailDecay = 0.78f)
    )

    val SYMMETRICAL_DESC = VisualizationDescriptor(
        id = "geom_symmetrical_patterns",
        name = "Symmetrical Geometric Patterns",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.KALEIDOSCOPE,
        secondaryCategories = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.MATHEMATICAL),
        searchTags = listOf("mandala", "kaleidoscope", "symmetry", "lattice", "touch"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.STEREO_CHANNELS),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_KALEIDOSCOPE, densityHint = 6, circular = true),
        description = "Kaleidoscopic radial mandala lattices shifting symmetry arms with stereo width.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION,
            VisualizationParameterId.MIRROR_SYMMETRY, VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.VIOLET, mirrorSymmetry = 0.8f, trailDecay = 0.74f)
    )

    val WIREFRAME_DESC = VisualizationDescriptor(
        id = "geom_wireframe_structures",
        name = "Reactive Wireframe Structures",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.ARCHITECTURE,
        secondaryCategories = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.WORLDS_3D_TUNNELS),
        searchTags = listOf("wireframe", "polyhedra", "cube", "3d", "architecture"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_POLYGONS, densityHint = 5),
        description = "3D perspective wireframe polyhedra morphing and tumbling in response to beats and bass.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION, VisualizationParameterId.DEPTH_PERSPECTIVE,
            VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.ICE_BLUE, depthPerspective = 1.15f, trailDecay = 0.70f)
    )

    val LAYERED_TUNNELS_DESC = VisualizationDescriptor(
        id = "geom_layered_tunnels",
        name = "Layered Geometric Tunnels",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.WORLDS_3D_TUNNELS,
        secondaryCategories = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.CYBERPUNK),
        searchTags = listOf("tunnel", "corridor", "warp", "3d", "hexagon"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_TUNNEL, densityHint = 5, circular = true),
        description = "Infinite perspective polygon corridor rushing forward with beat-locked rotational twist.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION,
            VisualizationParameterId.DEPTH_PERSPECTIVE, VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.CYBERPUNK, depthPerspective = 1.2f, trailDecay = 0.45f)
    )

    val FRACTAL_INSPIRED_DESC = VisualizationDescriptor(
        id = "geom_fractal_inspired",
        name = "Fractal-Inspired Geometric Patterns",
        category = VisualizationCategory.E_GEOMETRIC,
        primaryCategory = VisualizationMainCategory.FRACTALS,
        secondaryCategories = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.GEOMETRIC_WORLDS),
        searchTags = listOf("fractal", "recursive", "triangle", "spiro", "self-similar"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_FRACTAL, densityHint = 5),
        description = "Recursive self-similar geometric spiro-fractals breathing and twisting with harmonic overtones.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION,
            VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMBER, trailDecay = 0.76f)
    )
}

private class RotatingGeometricStructuresVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val count = (7 * config.density).roundToInt().coerceIn(3, 14)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val thick = 0.008f * config.thickness

        for (layer in 0 until count) {
            val u = layer.toFloat() / count.toFloat()
            val band = ((u * 96f).toInt()).coerceIn(0, 127)
            val e = audio.logBands[band] * config.sensitivity
            val sides = 3 + (layer % 5)
            val rad = (0.14f + u * 0.68f + e * 0.16f) * config.scale
            val dir = if (layer % 2 == 0) 1f else -1f
            val rot = animTimeSec * config.rotation * dir * (0.5f + u) + audio.beatPulse * 0.25f * dir

            sampleColor(u, config)
            val r = rgbTmp[0]; val g = rgbTmp[1]; val b = rgbTmp[2]
            for (s in 0 until sides) {
                val a0 = rot + s * (2f * PI.toFloat() / sides)
                val a1 = rot + (s + 1) * (2f * PI.toFloat() / sides)
                geom.addThickSegment(
                    cos(a0) * rad / aspect, sin(a0) * rad,
                    cos(a1) * rad / aspect, sin(a1) * rad,
                    thick, aspect, r, g, b, 0.92f
                )
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.80f).coerceIn(0f, 0.92f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class AudioReactivePolygonsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val rings = 3
        val verts = (24 * config.density).roundToInt().coerceIn(8, 64)
        val thick = 0.009f * config.thickness

        val focus = focusedEnergy(audio, config)
        for (ring in 0 until rings) {
            val baseR = (0.24f + ring * 0.22f + focus * 0.04f) * config.scale
            val rot = animTimeSec * config.rotation * (if (ring % 2 == 0) 1f else -0.7f)
            var px = 0f; var py = 0f
            var fx = 0f; var fy = 0f

            for (i in 0 until verts) {
                val u = i.toFloat() / verts.toFloat()
                val band = ((u * 127f).toInt() + ring * 20) % 128
                val amp = (audio.logBands[band] * config.sensitivity * 0.24f) + focus * 0.06f
                val ang = rot + u * 2f * PI.toFloat()
                val rad = baseR + amp
                val x = cos(ang) * rad / aspect
                val y = sin(ang) * rad
                sampleColor(u + ring * 0.25f, config)
                if (i == 0) {
                    fx = x; fy = y
                } else {
                    geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
                }
                px = x; py = y
            }
            sampleColor(ring * 0.25f, config)
            geom.addThickSegment(px, py, fx, fy, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.80f).coerceIn(0f, 0.90f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class CircularRingsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val ringCount = (6 * config.density).roundToInt().coerceIn(3, 12)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()

        for (rIdx in 0 until ringCount) {
            val u = rIdx.toFloat() / ringCount.toFloat()
            val e = audio.logBands[(u * 100f).toInt().coerceIn(0, 127)] * config.sensitivity
            val innerR = (0.14f + u * 0.68f) * config.scale
            val outerR = innerR + (0.022f + e * 0.032f) * config.thickness.coerceIn(0.5f, 1.8f)
            val segs = 24
            val gapSegs = 2
            val dir = if (rIdx % 2 == 0) 1f else -1f
            val baseRot = animTimeSec * config.rotation * dir * (0.4f + u * 0.8f)

            sampleColor(u, config)
            for (s in 0 until segs) {
                if (s % 4 >= 4 - gapSegs) continue
                val a0 = baseRot + s * (2f * PI.toFloat() / segs)
                val a1 = baseRot + (s + 0.85f) * (2f * PI.toFloat() / segs)
                geom.addRingSegment(0f, 0f, innerR, outerR, a0, a1, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], (0.65f + e * 0.35f).coerceIn(0.4f, 1f))
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.78f).coerceIn(0f, 0.90f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class ConcentricFrequencyRingsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val ringCount = (10 * config.density).roundToInt().coerceIn(4, 16)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()

        for (i in 0 until ringCount) {
            val u = i.toFloat() / ringCount.toFloat()
            val band = (u * 110f).toInt().coerceIn(0, 127)
            val level = (audio.logBands[band] * config.sensitivity).coerceIn(0.08f, 1.0f)
            val sweep = level * 2f * PI.toFloat()
            val startAng = animTimeSec * config.rotation * (0.3f + u * 0.4f) + i * 0.35f
            val innerR = (0.12f + u * 0.72f) * config.scale
            val outerR = innerR + 0.028f * config.thickness.coerceIn(0.5f, 1.6f)
            val arcSteps = (level * 36f).roundToInt().coerceIn(4, 40)

            sampleColor(u, config)
            for (s in 0 until arcSteps) {
                val t0 = s.toFloat() / arcSteps
                val t1 = (s + 1).toFloat() / arcSteps
                geom.addRingSegment(
                    0f, 0f, innerR, outerR,
                    startAng + t0 * sweep, startAng + t1 * sweep, aspect,
                    rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f
                )
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.72f).coerceIn(0f, 0.88f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

internal class ExpandingBeatRingsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object { private const val RING_POOL = 12 }
    internal val radii = FloatArray(RING_POOL) { it * 0.1f }
    internal val alphaPool = FloatArray(RING_POOL) { 0f }
    private val hueOffset = FloatArray(RING_POOL)
    private var nextIdx = 0
    private var cooldown = 0f

    internal fun stepRings(dtSec: Float, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig) {
        val dt = (dtSec * config.speed).coerceIn(0.0005f, 0.25f)
        cooldown -= dt
        val focus = focusedEnergy(audio, config)
        if ((audio.isBeat || audio.beatPulse > 0.72f || focus > 0.95f) && cooldown <= 0f) {
            radii[nextIdx] = 0.05f
            alphaPool[nextIdx] = 1.0f
            hueOffset[nextIdx] = audio.spectralCentroid
            nextIdx = (nextIdx + 1) % RING_POOL
            cooldown = 0.16f
        }

        val alphaFade = expDecayFactor(0.85f, dt)
        val expandRate = 0.65f + (audio.bass * 0.28f + focus * 0.24f)
        for (i in 0 until RING_POOL) {
            if (alphaPool[i] <= 0.01f) continue
            radii[i] += dt * expandRate
            alphaPool[i] *= alphaFade
        }
    }

    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        stepRings(frameDtSec, audio, config)

        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val segs = 48

        for (i in 0 until RING_POOL) {
            if (alphaPool[i] <= 0.01f) continue
            val rad = radii[i] * config.scale
            val thick = 0.022f * config.thickness * alphaPool[i]
            sampleColor(hueOffset[i] + radii[i] * 0.5f, config)
            for (s in 0 until segs) {
                val a0 = s * (2f * PI.toFloat() / segs)
                val a1 = (s + 1) * (2f * PI.toFloat() / segs)
                geom.addRingSegment(0f, 0f, rad, rad + thick, a0, a1, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], alphaPool[i])
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.82f).coerceIn(0f, 0.92f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class SymmetricalGeometricPatternsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val folds = (6 + (config.mirrorSymmetry * 6f).roundToInt()).coerceIn(4, 12)
        val depthLayers = (4 * config.density).roundToInt().coerceIn(2, 7)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val thick = 0.007f * config.thickness
        val cx = touchNdcX * touchPresence * 0.22f
        val cy = touchNdcY * touchPresence * 0.22f
        val touchTwist = (touchNdcX - touchNdcY) * touchPresence * 0.85f

        for (layer in 0 until depthLayers) {
            val lu = layer.toFloat() / depthLayers
            val band = (lu * 96f).toInt().coerceIn(0, 127)
            val e = audio.logBands[band] * config.sensitivity
            val rInner = (0.12f + lu * 0.45f) * config.scale
            val rOuter = (rInner + 0.16f + e * 0.28f) * config.scale
            val baseRot = animTimeSec * config.rotation * (if (layer % 2 == 0) 0.7f else -0.7f) +
                touchTwist * (if (layer % 2 == 0) 1f else -1f)
            sampleColor(lu, config)
            val r = rgbTmp[0]; val g = rgbTmp[1]; val b = rgbTmp[2]

            for (f in 0 until folds) {
                val aMid = baseRot + f * (2f * PI.toFloat() / folds)
                val spread = (PI.toFloat() / folds) * (0.45f + audio.stereoWidth * 0.4f + touchPresence * 0.18f)
                val xTip = cx + cos(aMid) * rOuter / aspect; val yTip = cy + sin(aMid) * rOuter
                val xL = cx + cos(aMid - spread) * rInner / aspect; val yL = cy + sin(aMid - spread) * rInner
                val xR = cx + cos(aMid + spread) * rInner / aspect; val yR = cy + sin(aMid + spread) * rInner
                geom.addThickSegment(xL, yL, xTip, yTip, thick, aspect, r, g, b, 0.90f)
                geom.addThickSegment(xTip, yTip, xR, yR, thick, aspect, r, g, b, 0.90f)
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.80f).coerceIn(0f, 0.92f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class ReactiveWireframeStructuresVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    // Octahedron + Cube hybrid vertices in unit 3D space
    private val cubeVerts = arrayOf(
        floatArrayOf(-1f, -1f, -1f), floatArrayOf(1f, -1f, -1f),
        floatArrayOf(1f,  1f, -1f), floatArrayOf(-1f,  1f, -1f),
        floatArrayOf(-1f, -1f,  1f), floatArrayOf(1f, -1f,  1f),
        floatArrayOf(1f,  1f,  1f), floatArrayOf(-1f,  1f,  1f)
    )
    private val cubeEdges = arrayOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 0,
        4 to 5, 5 to 6, 6 to 7, 7 to 4,
        0 to 4, 1 to 5, 2 to 6, 3 to 7,
        0 to 6, 1 to 7, 2 to 4, 3 to 5
    )
    private val projX = FloatArray(8)
    private val projY = FloatArray(8)

    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val fov = 2.4f * config.depthPerspective.coerceIn(0.6f, 1.8f)
        val thick = 0.008f * config.thickness

        for (shell in 0..1) {
            val s = (if (shell == 0) 0.44f else 0.24f) * config.scale * (1f + audio.bass * 0.35f * config.sensitivity + audio.beatPulse * 0.15f)
            val rx = animTimeSec * (0.65f + shell * 0.4f) * (if (config.rotation == 0f) 0.4f else config.rotation)
            val ry = animTimeSec * (0.85f - shell * 0.35f) * (if (config.rotation == 0f) 0.4f else config.rotation)
            val cx = cos(rx); val sx = sin(rx)
            val cy = cos(ry); val sy = sin(ry)

            for (v in 0 until 8) {
                val px = cubeVerts[v][0] * s
                val py = cubeVerts[v][1] * s
                val pz = cubeVerts[v][2] * s
                // Rotate Y then X
                val x1 = px * cy + pz * sy
                val z1 = -px * sy + pz * cy
                val y2 = py * cx - z1 * sx
                val z2 = py * sx + z1 * cx + 2.6f
                projX[v] = (x1 / z2) * fov / aspect
                projY[v] = (y2 / z2) * fov
            }

            sampleColor(shell * 0.45f, config)
            for ((a, b) in cubeEdges) {
                geom.addThickSegment(projX[a], projY[a], projX[b], projY[b], thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.78f).coerceIn(0f, 0.90f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class LayeredGeometricTunnelsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val frames = (14 * config.density).roundToInt().coerceIn(6, 24)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val sides = 6
        val travel = (animTimeSec * (0.7f + audio.bass * 0.9f * config.sensitivity)) % 1f
        val thick = 0.008f * config.thickness

        for (i in 0 until frames) {
            val zNorm = ((i.toFloat() / frames) - travel + 1f) % 1f // 0 = near, 1 = far
            val scaleFactor = (1.15f / (0.18f + zNorm * 1.4f * config.depthPerspective)) * config.scale * 0.42f
            val rot = animTimeSec * config.rotation * 0.5f + zNorm * 1.6f * (0.4f + audio.mid)
            val fade = (1f - zNorm).coerceIn(0.1f, 1f)
            sampleColor(zNorm, config)
            val r = rgbTmp[0] * fade; val g = rgbTmp[1] * fade; val b = rgbTmp[2] * fade

            for (s in 0 until sides) {
                val a0 = rot + s * (2f * PI.toFloat() / sides)
                val a1 = rot + (s + 1) * (2f * PI.toFloat() / sides)
                geom.addThickSegment(
                    cos(a0) * scaleFactor / aspect, sin(a0) * scaleFactor,
                    cos(a1) * scaleFactor / aspect, sin(a1) * scaleFactor,
                    thick * fade, aspect, r, g, b, fade
                )
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.45f).coerceIn(0f, 0.65f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class FractalGeometricPatternsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val maxDepth = (4 * config.density).roundToInt().coerceIn(2, 4)
        val rootR = (0.72f + audio.bass * 0.14f * config.sensitivity) * config.scale
        val baseRot = animTimeSec * config.rotation * 0.5f
        val thick = 0.006f * config.thickness

        fun drawTriangleBranch(cx: Float, cy: Float, rad: Float, rot: Float, depth: Int) {
            if (depth <= 0 || rad < 0.03f) return
            sampleColor(depth / 4f + animTimeSec * 0.05f, config)
            val r = rgbTmp[0]; val g = rgbTmp[1]; val b = rgbTmp[2]

            var px = cx + cos(rot) * rad / aspect
            var py = cy + sin(rot) * rad
            for (k in 1..3) {
                val ang = rot + k * (2f * PI.toFloat() / 3f)
                val nx = cx + cos(ang) * rad / aspect
                val ny = cy + sin(ang) * rad
                geom.addThickSegment(px, py, nx, ny, thick, aspect, r, g, b, 0.85f)
                px = nx; py = ny
            }

            val childR = rad * (0.48f + audio.mid * 0.06f * config.sensitivity)
            val childDist = rad * 0.52f
            val twist = rot + (0.35f + audio.treble * 0.4f) * (if (depth % 2 == 0) 1f else -1f)
            for (k in 0 until 3) {
                val ang = rot + k * (2f * PI.toFloat() / 3f)
                drawTriangleBranch(
                    cx = cx + cos(ang) * childDist / aspect,
                    cy = cy + sin(ang) * childDist,
                    rad = childR,
                    rot = twist,
                    depth = depth - 1
                )
            }
        }

        drawTriangleBranch(0f, 0f, rootR, baseRot, maxDepth)

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.82f).coerceIn(0f, 0.92f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}
