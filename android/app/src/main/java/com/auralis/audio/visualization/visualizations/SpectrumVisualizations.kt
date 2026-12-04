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
import com.auralis.audio.visualization.engine.TouchState
import com.auralis.audio.visualization.gl.GlRenderToolkit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object SpectrumVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> BaseAuralisVisualization>> = listOf(
        CLASSIC_BARS_DESC to { ClassicVerticalBarsVisualization(CLASSIC_BARS_DESC) },
        MIRRORED_DESC to { MirroredSpectrumVisualization(MIRRORED_DESC) },
        CIRCULAR_DESC to { CircularSpectrumVisualization(CIRCULAR_DESC) },
        RADIAL_DESC to { RadialSpectrumVisualization(RADIAL_DESC) },
        MOUNTAIN_DESC to { SpectrumMountainVisualization(MOUNTAIN_DESC) },
        SMOOTH_CURVE_DESC to { SmoothSpectrumCurveVisualization(SMOOTH_CURVE_DESC) },
        FILLED_LANDSCAPE_DESC to { FilledSpectrumLandscapeVisualization(FILLED_LANDSCAPE_DESC) },
        FREQUENCY_COLUMNS_DESC to { FrequencyColumnsVisualization(FREQUENCY_COLUMNS_DESC) },
        FLOATING_PARTICLES_DESC to { FloatingFrequencyParticlesVisualization(FLOATING_PARTICLES_DESC) },
        LANDSCAPE_3D_DESC to { SpectrumLandscape3DVisualization(LANDSCAPE_3D_DESC) }
    )

    val CLASSIC_BARS_DESC = VisualizationDescriptor(
        id = "spec_classic_bars",
        name = "Classic Vertical Bars",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.SPECTRUM_FREQUENCY,
        secondaryCategories = setOf(VisualizationMainCategory.MINIMAL_CLEAN, VisualizationMainCategory.AUDIO_INSTRUMENTS),
        searchTags = listOf("bars", "fft", "peak", "eq", "classic", "analyzer"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_BARS, densityHint = 5),
        description = "Precision logarithmic frequency bars with floating peak-hold indicators and phosphor bloom.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.SMOOTHING,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.AURORA,
            density = 1.0f,
            glow = 0.75f,
            trailDecay = 0.45f
        )
    )

    val MIRRORED_DESC = VisualizationDescriptor(
        id = "spec_mirrored",
        name = "Mirrored Spectrum",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.SPECTRUM_FREQUENCY,
        secondaryCategories = setOf(VisualizationMainCategory.KALEIDOSCOPE, VisualizationMainCategory.AUDIO_INSTRUMENTS),
        searchTags = listOf("mirrored", "symmetric", "dual", "horizon", "fft"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_MIRRORED, densityHint = 5),
        description = "Symmetrical dual-horizon spectrum bars reflecting upward and downward from the center axis.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.SMOOTHING,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.MIRROR_SYMMETRY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.CYBERPUNK,
            mirrorSymmetry = 0.85f,
            trailDecay = 0.55f
        )
    )

    val CIRCULAR_DESC = VisualizationDescriptor(
        id = "spec_circular",
        name = "Circular Spectrum",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.SPECTRUM_FREQUENCY,
        secondaryCategories = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.LIGHT_ENERGY),
        searchTags = listOf("circular", "ring", "360", "radial", "halo"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_RADIAL, densityHint = 6, circular = true),
        description = "Rotating 360-degree harmonic spectrum ring with reactive inner bass halo.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.ROTATION,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.MIRROR_SYMMETRY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.NEON,
            rotation = 0.45f,
            trailDecay = 0.62f
        )
    )

    val RADIAL_DESC = VisualizationDescriptor(
        id = "spec_radial",
        name = "Radial Spectrum",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.SPECTRUM_FREQUENCY,
        secondaryCategories = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.COSMIC_SPACE),
        searchTags = listOf("radial", "sunburst", "beams", "star", "core"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_RADIAL, densityHint = 5, circular = true),
        description = "Sunburst tapered frequency beams expanding symmetrically from an energetic core.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.ROTATION,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.EMBER,
            trailDecay = 0.68f,
            glow = 0.9f
        )
    )

    val MOUNTAIN_DESC = VisualizationDescriptor(
        id = "spec_mountain",
        name = "Spectrum Mountain",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.NATURE_ELEMENTS,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.DREAMSCAPES),
        searchTags = listOf("mountain", "ridge", "silhouette", "landscape", "peaks"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_MOUNTAIN, densityHint = 4),
        description = "Layered mountain silhouette ridges driven by real-time sub-bass, mid, and treble contours.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.SMOOTHING,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.ICE_BLUE,
            smoothing = 0.55f,
            trailDecay = 0.2f
        )
    )

    val SMOOTH_CURVE_DESC = VisualizationDescriptor(
        id = "spec_smooth_curve",
        name = "Smooth Spectrum Curve",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.SPECTRUM_FREQUENCY,
        secondaryCategories = setOf(VisualizationMainCategory.MINIMAL_CLEAN, VisualizationMainCategory.WAVEFORMS),
        searchTags = listOf("curve", "smooth", "spline", "contour", "underglow"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_MOUNTAIN, densityHint = 3),
        description = "Anti-aliased spline spectrum contour with translucent harmonic underglow fill.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.SMOOTHING,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.VIOLET,
            thickness = 1.25f,
            trailDecay = 0.52f
        )
    )

    val FILLED_LANDSCAPE_DESC = VisualizationDescriptor(
        id = "spec_filled_landscape",
        name = "Filled Spectrum Landscape",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.NATURE_ELEMENTS,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.WORLDS_3D_TUNNELS),
        searchTags = listOf("landscape", "valley", "depth", "terrain", "ridges"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_MOUNTAIN, densityHint = 5),
        description = "Rolling depth-sorted spectrum valleys receding into a luminous horizon mist.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.DEPTH_PERSPECTIVE,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.AURORA,
            depthPerspective = 1.15f,
            speed = 1.0f,
            trailDecay = 0.25f
        )
    )

    val FREQUENCY_COLUMNS_DESC = VisualizationDescriptor(
        id = "spec_frequency_columns",
        name = "Frequency Columns",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.SPECTRUM_FREQUENCY,
        secondaryCategories = setOf(VisualizationMainCategory.RETRO_VINTAGE, VisualizationMainCategory.AUDIO_INSTRUMENTS),
        searchTags = listOf("columns", "led", "cells", "studio", "segmented"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_COLUMNS, densityHint = 5),
        description = "Crisp segmented studio analyzer columns with discrete harmonic cells and peak caps.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.SMOOTHING,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.EMERALD,
            density = 0.9f
        )
    )

    val FLOATING_PARTICLES_DESC = VisualizationDescriptor(
        id = "spec_floating_particles",
        name = "Floating Frequency Particles",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.PARTICLES,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.LIGHT_ENERGY),
        searchTags = listOf("particles", "floating", "bubbles", "frequency", "emitter"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_SWARM, densityHint = 5),
        description = "Buoyant frequency-mapped particle emitters floating upward from energetic bands.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.NEON,
            trailDecay = 0.72f,
            particleCount = 1.1f
        )
    )

    val LANDSCAPE_3D_DESC = VisualizationDescriptor(
        id = "spec_landscape_3d",
        name = "3D-Style Spectrum Landscape",
        category = VisualizationCategory.B_SPECTRUM,
        primaryCategory = VisualizationMainCategory.WORLDS_3D_TUNNELS,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.CYBERPUNK),
        searchTags = listOf("3d", "waterfall", "spectrogram", "terrain", "wireframe"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.HEAVY,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.RETRO_GRID, densityHint = 5),
        description = "Perspective 3D spectrogram terrain waterfall projecting historical FFT ridges toward the viewer.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.DEPTH_PERSPECTIVE,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(
            palette = AuralisColorPalette.ICE_BLUE,
            depthPerspective = 1.25f,
            speed = 1.1f,
            trailDecay = 0.30f
        )
    )
}

private class ClassicVerticalBarsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val barCount = (48 * config.density).roundToInt().coerceIn(16, 96)
        val geom = toolkit.geometry
        geom.resetBatch()

        val marginX = 0.06f
        val usableW = 2f - marginX * 2f
        val step = usableW / barCount.toFloat()
        val gap = step * 0.24f
        val barW = (step - gap).coerceAtLeast(0.004f)
        val baseY = -0.78f
        val maxH = 1.48f * config.scale.coerceIn(0.5f, 1.5f)
        val ampGain = config.sensitivity

        for (i in 0 until barCount) {
            val bandIdx = ((i.toFloat() / (barCount - 1).coerceAtLeast(1)) * (AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT - 1)).toInt()
            val v = (audio.logBands[bandIdx] * ampGain).coerceIn(0f, 1.1f)
            val pk = (audio.logBandPeaks[bandIdx] * ampGain).coerceIn(0f, 1.12f)
            val left = -1f + marginX + i * step + gap * 0.5f
            val right = left + barW
            val top = (baseY + v * maxH).coerceAtMost(0.94f)
            val t = i.toFloat() / barCount.toFloat()
            sampleColor(t, config)
            val r = rgbTmp[0]; val g = rgbTmp[1]; val b = rgbTmp[2]

            geom.addQuadGradientY(
                left = left, right = right, bottom = baseY, top = top,
                rBot = r * 0.35f, gBot = g * 0.35f, bBot = b * 0.35f, aBot = 0.85f,
                rTop = min(1f, r * 1.2f), gTop = min(1f, g * 1.2f), bTop = min(1f, b * 1.2f), aTop = 0.98f
            )
            // Floating peak cap
            val capY = (baseY + pk * maxH).coerceIn(baseY + 0.015f, 0.95f)
            geom.addQuadGradientY(
                left = left, right = right, bottom = capY, top = capY + 0.018f,
                rBot = 1f, gBot = 1f, bBot = 1f, aBot = 0.88f,
                rTop = 1f, gTop = 1f, bTop = 1f, aTop = 0.88f
            )
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.72f).coerceIn(0f, 0.85f))
        geom.flushTriangles(additiveBlend = false)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class MirroredSpectrumVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val barCount = (52 * config.density).roundToInt().coerceIn(20, 96)
        val geom = toolkit.geometry
        geom.resetBatch()

        val marginX = 0.05f
        val step = (2f - marginX * 2f) / barCount.toFloat()
        val barW = step * 0.74f
        val sym = config.mirrorSymmetry
        val halfSpan = 0.82f * config.scale.coerceIn(0.5f, 1.4f)

        for (i in 0 until barCount) {
            val u = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val bandFrac = if (sym > 0.35f) kotlin.math.abs(u * 2f - 1f) else u
            val bandIdx = (bandFrac * (AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT - 1)).toInt()
            val v = (audio.logBands[bandIdx] * config.sensitivity).coerceIn(0.01f, 1.05f)
            val h = v * halfSpan

            val left = -1f + marginX + i * step + (step - barW) * 0.5f
            val right = left + barW
            sampleColor(u, config)
            val r = rgbTmp[0]; val g = rgbTmp[1]; val b = rgbTmp[2]

            geom.addQuadGradientY(
                left = left, right = right, bottom = 0f, top = h,
                rBot = r, gBot = g, bBot = b, aBot = 0.95f,
                rTop = min(1f, r * 1.25f), gTop = min(1f, g * 1.25f), bTop = min(1f, b * 1.25f), aTop = 0.78f
            )
            geom.addQuadGradientY(
                left = left, right = right, bottom = -h, top = 0f,
                rBot = r * 0.45f, gBot = g * 0.45f, bBot = b * 0.45f, aBot = 0.55f,
                rTop = r, gTop = g, bTop = b, aTop = 0.90f
            )
        }

        // Center horizon glow line
        geom.addQuadGradientY(
            left = -0.96f, right = 0.96f, bottom = -0.005f, top = 0.005f,
            rBot = 1f, gBot = 1f, bBot = 1f, aBot = 0.4f,
            rTop = 1f, gTop = 1f, bTop = 1f, aTop = 0.4f
        )

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.75f).coerceIn(0f, 0.88f))
        geom.flushTriangles(additiveBlend = false)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class CircularSpectrumVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    private var rotAngle = 0f

    override fun update(dtSec: Float, totalTimeSec: Float, config: VisualizationConfig, touch: TouchState) {
        super.update(dtSec, totalTimeSec, config, touch)
        rotAngle += dtSec * config.rotation * config.speed * 0.85f
    }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val count = (72 * config.density).roundToInt().coerceIn(28, 128)
        val geom = toolkit.geometry
        geom.resetBatch()

        val aspect = toolkit.aspectRatio()
        val baseRadius = (0.34f + audio.bass * 0.09f + audio.beatPulse * 0.05f) * config.scale.coerceIn(0.6f, 1.35f)
        val maxLen = 0.46f * config.scale.coerceIn(0.6f, 1.35f)
        val mirror = config.mirrorSymmetry > 0.35f
        val barWidthPx = (0.012f * config.thickness).coerceIn(0.004f, 0.04f)

        for (i in 0 until count) {
            val t = i.toFloat() / count.toFloat()
            val symT = if (mirror) {
                val folded = if (t <= 0.5f) t * 2f else (1f - t) * 2f
                folded
            } else {
                t
            }
            val bandIdx = (symT * (AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT - 1)).toInt()
            val v = (audio.logBands[bandIdx] * config.sensitivity).coerceIn(0.02f, 1.15f)
            val ang = rotAngle + t * (2f * PI.toFloat())
            val ca = cos(ang); val sa = sin(ang)
            val r0 = baseRadius
            val r1 = baseRadius + v * maxLen

            val x0 = (ca * r0) / aspect; val y0 = sa * r0
            val x1 = (ca * r1) / aspect; val y1 = sa * r1
            sampleColor(symT, config)

            geom.addThickSegment(
                x0 = x0, y0 = y0, x1 = x1, y1 = y1,
                halfThicknessNdcY = barWidthPx,
                aspect = aspect,
                r0 = rgbTmp[0], g0 = rgbTmp[1], b0 = rgbTmp[2], a0 = 0.85f,
                r1 = min(1f, rgbTmp[0] + 0.25f), g1 = min(1f, rgbTmp[1] + 0.25f), b1 = min(1f, rgbTmp[2] + 0.25f), a1 = 1f
            )
        }

        // Inner circular ring outline
        val ringSegs = 64
        for (k in 0 until ringSegs) {
            val a0 = k * (2f * PI.toFloat()) / ringSegs
            val a1 = (k + 1) * (2f * PI.toFloat()) / ringSegs
            sampleColor(k.toFloat() / ringSegs, config)
            geom.addRingSegment(
                cx = 0f, cy = 0f,
                innerR = baseRadius - 0.012f,
                outerR = baseRadius,
                angle0 = a0, angle1 = a1, aspect = aspect,
                r0 = rgbTmp[0], g0 = rgbTmp[1], b0 = rgbTmp[2], a0 = 0.7f
            )
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.80f).coerceIn(0f, 0.90f), zoom = 0.994f)
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class RadialSpectrumVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    private var rotAngle = 0f

    override fun update(dtSec: Float, totalTimeSec: Float, config: VisualizationConfig, touch: TouchState) {
        super.update(dtSec, totalTimeSec, config, touch)
        rotAngle += dtSec * config.rotation * config.speed * 0.6f
    }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val count = (48 * config.density).roundToInt().coerceIn(20, 96)
        val geom = toolkit.geometry
        geom.resetBatch()

        val aspect = toolkit.aspectRatio()
        val innerR = 0.08f + audio.subBass * 0.08f
        val dAng = (2f * PI.toFloat()) / count.toFloat()

        for (i in 0 until count) {
            val bandIdx = ((i.toFloat() / count) * (AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT - 1)).toInt()
            val v = (audio.logBands[bandIdx] * config.sensitivity).coerceIn(0.05f, 1.2f)
            val outerR = (innerR + v * 0.85f * config.scale).coerceAtMost(1.35f)
            val aCenter = rotAngle + i * dAng
            val halfWedge = dAng * 0.38f

            val xIn = cos(aCenter) * innerR / aspect
            val yIn = sin(aCenter) * innerR
            val xOutL = cos(aCenter - halfWedge) * outerR / aspect
            val yOutL = sin(aCenter - halfWedge) * outerR
            val xOutR = cos(aCenter + halfWedge) * outerR / aspect
            val yOutR = sin(aCenter + halfWedge) * outerR

            sampleColor(i.toFloat() / count, config)
            geom.addTriangle(
                xIn, yIn, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.95f,
                xOutL, yOutL, rgbTmp[0] * 0.5f, rgbTmp[1] * 0.5f, rgbTmp[2] * 0.5f, 0.35f,
                xOutR, yOutR, rgbTmp[0] * 0.5f, rgbTmp[1] * 0.5f, rgbTmp[2] * 0.5f, 0.35f
            )
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.82f).coerceIn(0f, 0.91f), zoom = 0.992f)
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class SpectrumMountainVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val points = (64 * config.density).roundToInt().coerceIn(24, 128)
        val geom = toolkit.geometry
        geom.resetBatch()

        val layers = 3
        val aspect = toolkit.aspectRatio()
        val lineThick = 0.008f * config.thickness

        for (layer in 0 until layers) {
            val baseY = -0.82f + layer * 0.32f
            val layerScale = (0.95f - layer * 0.18f) * config.scale
            val bandShift = layer * 16
            var prevX = -1f
            var prevY = baseY

            for (i in 0 until points) {
                val u = i.toFloat() / (points - 1).toFloat()
                // Mountain peak arch bias + frequency mapping
                val arch = sin(u * PI.toFloat())
                val bandIdx = ((u * (AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT - 1 - bandShift)).toInt() + bandShift)
                    .coerceIn(0, AuralisAudioAnalysisSnapshot.LOG_BAND_COUNT - 1)
                val v = (audio.logBands[bandIdx] * config.sensitivity) * (0.45f + 0.75f * arch)
                val x = -1f + 2f * u
                val y = (baseY + v * 0.95f * layerScale).coerceAtMost(0.95f)

                sampleColor(u * 0.75f + layer * 0.25f, config)
                val shade = 1.0f - layer * 0.22f
                val r = rgbTmp[0] * shade; val g = rgbTmp[1] * shade; val b = rgbTmp[2] * shade

                if (i > 0) {
                    // Fill silhouette down to bottom
                    geom.addTriangle(
                        prevX, -1f, r * 0.12f, g * 0.12f, b * 0.12f, 0.85f,
                        prevX, prevY, r * 0.65f, g * 0.65f, b * 0.65f, 0.85f,
                        x, y, r * 0.65f, g * 0.65f, b * 0.65f, 0.85f
                    )
                    geom.addTriangle(
                        prevX, -1f, r * 0.12f, g * 0.12f, b * 0.12f, 0.85f,
                        x, y, r * 0.65f, g * 0.65f, b * 0.65f, 0.85f,
                        x, -1f, r * 0.12f, g * 0.12f, b * 0.12f, 0.85f
                    )
                    // Bright ridge line
                    geom.addThickSegment(
                        prevX, prevY, x, y,
                        halfThicknessNdcY = lineThick, aspect = aspect,
                        r0 = min(1f, r * 1.3f), g0 = min(1f, g * 1.3f), b0 = min(1f, b * 1.3f), a0 = 0.98f
                    )
                }
                prevX = x
                prevY = y
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.55f).coerceIn(0f, 0.75f))
        geom.flushTriangles(additiveBlend = false)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class SmoothSpectrumCurveVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    private val smoothCurve = FloatArray(128)

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val count = (72 * config.density).roundToInt().coerceIn(24, 128)
        val geom = toolkit.geometry
        geom.resetBatch()

        val aspect = toolkit.aspectRatio()
        val baseY = -0.68f
        val thick = 0.011f * config.thickness

        // Spatial 3-tap box smoothing over frequency bins for silky curve
        for (i in 0 until count) {
            val idx = ((i.toFloat() / (count - 1).coerceAtLeast(1)) * 127f).toInt().coerceIn(0, 127)
            val prev = audio.logBands[(idx - 1).coerceAtLeast(0)]
            val cur = audio.logBands[idx]
            val next = audio.logBands[(idx + 1).coerceAtMost(127)]
            val avg = 0.25f * prev + 0.5f * cur + 0.25f * next
            smoothCurve[i] = (avg * config.sensitivity * config.scale).coerceIn(0f, 1.45f)
        }

        var prevX = -0.95f
        var prevY = baseY + smoothCurve[0]
        for (i in 1 until count) {
            val u = i.toFloat() / (count - 1).toFloat()
            val x = -0.95f + 1.90f * u
            val y = (baseY + smoothCurve[i]).coerceAtMost(0.92f)
            sampleColor(u, config)
            val r = rgbTmp[0]; val g = rgbTmp[1]; val b = rgbTmp[2]

            // Subtle translucent ribbon gradient beneath curve
            geom.addTriangle(
                prevX, baseY, r * 0.1f, g * 0.1f, b * 0.1f, 0.05f,
                prevX, prevY, r * 0.45f, g * 0.45f, b * 0.45f, 0.42f,
                x, y, r * 0.45f, g * 0.45f, b * 0.45f, 0.42f
            )
            geom.addTriangle(
                prevX, baseY, r * 0.1f, g * 0.1f, b * 0.1f, 0.05f,
                x, y, r * 0.45f, g * 0.45f, b * 0.45f, 0.42f,
                x, baseY, r * 0.1f, g * 0.1f, b * 0.1f, 0.05f
            )
            // Glowing top curve trace
            geom.addThickSegment(
                prevX, prevY, x, y,
                halfThicknessNdcY = thick, aspect = aspect,
                r0 = min(1f, r + 0.2f), g0 = min(1f, g + 0.2f), b0 = min(1f, b + 0.2f), a0 = 1f
            )
            prevX = x
            prevY = y
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.78f).coerceIn(0f, 0.88f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

internal class FilledSpectrumLandscapeVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object {
        private const val ROWS = 10
        private const val COLS = 48
    }

    internal val history = Array(ROWS) { FloatArray(COLS) }
    private var pushAccum = 0f

    internal fun stepHistory(dtSec: Float, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig) {
        pushAccum += (dtSec * config.speed * 21f).coerceIn(0f, 3f)
        while (pushAccum >= 1f) {
            pushAccum -= 1f
            for (r in ROWS - 1 downTo 1) {
                history[r - 1].copyInto(history[r])
            }
            for (c in 0 until COLS) {
                val band = ((c.toFloat() / (COLS - 1)) * 127f).toInt().coerceIn(0, 127)
                history[0][c] = (audio.logBands[band] * config.sensitivity).coerceIn(0f, 1.3f)
            }
        }
    }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        stepHistory(frameDtSec, audio, config)

        val geom = toolkit.geometry
        geom.resetBatch()

        // Draw back-to-front so nearer spectrum ridges cleanly overlap distant ones
        for (row in ROWS - 1 downTo 0) {
            val depthT = row.toFloat() / (ROWS - 1).toFloat() // 0 = front, 1 = back
            val yBase = -0.82f + depthT * 1.15f * config.depthPerspective.coerceIn(0.4f, 1.5f)
            val xSpan = 1.95f * (1.0f - depthT * 0.30f)
            val heightScale = (0.55f - depthT * 0.25f) * config.scale

            var prevX = -xSpan * 0.5f
            var prevY = yBase + history[row][0] * heightScale
            for (c in 1 until COLS) {
                val u = c.toFloat() / (COLS - 1).toFloat()
                val x = -xSpan * 0.5f + u * xSpan
                val y = (yBase + history[row][c] * heightScale).coerceAtMost(0.95f)

                sampleColor(u * 0.7f + depthT * 0.3f, config)
                val fade = 1.0f - depthT * 0.65f
                val r = rgbTmp[0] * fade; val g = rgbTmp[1] * fade; val b = rgbTmp[2] * fade

                geom.addTriangle(
                    prevX, yBase - 0.3f, r * 0.08f, g * 0.08f, b * 0.08f, 0.92f,
                    prevX, prevY, r, g, b, 0.95f,
                    x, y, r, g, b, 0.95f
                )
                geom.addTriangle(
                    prevX, yBase - 0.3f, r * 0.08f, g * 0.08f, b * 0.08f, 0.92f,
                    x, y, r, g, b, 0.95f,
                    x, yBase - 0.3f, r * 0.08f, g * 0.08f, b * 0.08f, 0.92f
                )
                prevX = x
                prevY = y
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.28f).coerceIn(0f, 0.38f))
        geom.flushTriangles(additiveBlend = false)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class FrequencyColumnsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val cols = (32 * config.density).roundToInt().coerceIn(12, 64)
        val rowsPerCol = 18
        val geom = toolkit.geometry
        geom.resetBatch()

        val marginX = 0.06f
        val stepX = (2f - marginX * 2f) / cols
        val colW = stepX * 0.72f
        val bottomY = -0.82f
        val totalH = 1.60f * config.scale.coerceIn(0.6f, 1.3f)
        val stepY = totalH / rowsPerCol
        val blockH = stepY * 0.68f

        for (c in 0 until cols) {
            val bandIdx = ((c.toFloat() / (cols - 1).coerceAtLeast(1)) * 127f).toInt()
            val v = (audio.logBands[bandIdx] * config.sensitivity).coerceIn(0f, 1.0f)
            val pk = (audio.logBandPeaks[bandIdx] * config.sensitivity).coerceIn(0f, 1.0f)
            val litCells = (v * rowsPerCol).roundToInt().coerceIn(0, rowsPerCol)
            val peakCell = (pk * rowsPerCol).roundToInt().coerceIn(0, rowsPerCol - 1)
            val left = -1f + marginX + c * stepX + (stepX - colW) * 0.5f
            val right = left + colW

            for (rIdx in 0 until rowsPerCol) {
                val isLit = rIdx < litCells
                val isPeak = rIdx == peakCell && pk > 0.04f
                val bY = bottomY + rIdx * stepY
                val tY = bY + blockH
                sampleColor(rIdx.toFloat() / rowsPerCol, config)
                val alpha = when {
                    isPeak -> 0.98f
                    isLit -> 0.90f
                    else -> 0.07f
                }
                val boost = if (isPeak) 1.35f else 1.0f
                geom.addQuadGradientY(
                    left = left, right = right, bottom = bY, top = tY,
                    rBot = min(1f, rgbTmp[0] * boost), gBot = min(1f, rgbTmp[1] * boost), bBot = min(1f, rgbTmp[2] * boost), aBot = alpha,
                    rTop = min(1f, rgbTmp[0] * boost), gTop = min(1f, rgbTmp[1] * boost), bTop = min(1f, rgbTmp[2] * boost), aTop = alpha
                )
            }
        }

        toolkit.beginTrailPass(decay = 0.25f)
        geom.flushTriangles(additiveBlend = false)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class FloatingFrequencyParticlesVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object {
        private const val MAX_P = 320
    }

    private val px = FloatArray(MAX_P) { (it * 0.618034f) % 1.8f - 0.9f }
    private val py = FloatArray(MAX_P) { ((it * 0.371f) % 1.8f) - 0.9f }
    private val vy = FloatArray(MAX_P) { 0.15f + (it % 7) * 0.04f }
    private val bandMap = IntArray(MAX_P) { (it * 127) / MAX_P }
    private val sizeBias = FloatArray(MAX_P) { 6f + (it % 11) * 1.4f }

    internal fun stepParticles(
        activeCount: Int,
        dt: Float,
        timeSec: Float,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig
    ) {
        for (i in 0 until activeCount) {
            val energy = (audio.logBands[bandMap[i]] * config.sensitivity).coerceIn(0f, 1.4f)
            py[i] += (vy[i] + energy * 1.4f) * dt
            px[i] += sin(timeSec * 1.7f + i * 0.37f) * 0.24f * dt * (0.5f + audio.treble)
            if (py[i] > 1.05f) {
                py[i] = -0.95f
                px[i] = -0.92f + (bandMap[i].toFloat() / 127f) * 1.84f
            }
        }
    }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val activeCount = (MAX_P * 0.65f * config.particleCount).roundToInt().coerceIn(48, MAX_P)
        val geom = toolkit.geometry
        geom.resetBatch()

        val dt = scaledDt(config)
        stepParticles(activeCount, dt, animTimeSec, audio, config)
        for (i in 0 until activeCount) {
            val energy = (audio.logBands[bandMap[i]] * config.sensitivity).coerceIn(0f, 1.4f)
            val u = bandMap[i].toFloat() / 127f
            sampleColor(u, config)
            val sz = (sizeBias[i] + energy * 24f) * (1f + audio.beatPulse * 0.25f)
            val alpha = (0.25f + energy * 0.72f).coerceIn(0.15f, 1f)
            geom.addPoint(px[i], py[i], sz, rgbTmp[0], rgbTmp[1], rgbTmp[2], alpha)
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.85f).coerceIn(0f, 0.93f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class SpectrumLandscape3DVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object {
        private const val SLICES = 22
        private const val BINS = 40
    }

    private val slices = Array(SLICES) { FloatArray(BINS) }
    private var stepAccum = 0f

    internal fun stepSlices(dtSec: Float, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig) {
        stepAccum += (dtSec * config.speed * 27f).coerceIn(0f, 3f)
        while (stepAccum >= 1f) {
            stepAccum -= 1f
            for (s in SLICES - 1 downTo 1) {
                slices[s - 1].copyInto(slices[s])
            }
            for (b in 0 until BINS) {
                val band = ((b.toFloat() / (BINS - 1)) * 127f).toInt().coerceIn(0, 127)
                slices[0][b] = (audio.logBands[band] * config.sensitivity).coerceIn(0f, 1.35f)
            }
        }
    }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        stepSlices(frameDtSec, audio, config)

        val geom = toolkit.geometry
        geom.resetBatch()

        val fov = 1.6f * config.depthPerspective.coerceIn(0.4f, 1.6f)
        val camHeight = 0.78f
        val aspect = toolkit.aspectRatio()
        val baseHalfThick = 0.0048f * config.thickness

        fun projectX(wx: Float, wz: Float): Float = (wx / (wz + fov)) * fov / aspect.coerceAtLeast(0.6f)
        fun projectY(wy: Float, wz: Float): Float = ((wy - camHeight) / (wz + fov)) * fov + 0.15f

        for (s in SLICES - 1 downTo 0) {
            val z = 0.25f + s * 0.16f
            val rowFade = (1f - s.toFloat() / SLICES.toFloat()).coerceIn(0.15f, 1f)
            val segHalfThick = baseHalfThick * (0.45f + rowFade * 0.55f)
            var prevX = 0f
            var prevY = 0f

            for (b in 0 until BINS) {
                val u = b.toFloat() / (BINS - 1).toFloat()
                val wx = (u - 0.5f) * 3.1f * config.scale
                val wy = slices[s][b] * 0.68f * config.scale
                val sx = projectX(wx, z)
                val sy = projectY(wy, z)

                sampleColor(u * 0.75f + (s.toFloat() / SLICES) * 0.25f, config)
                val r = rgbTmp[0] * rowFade
                val g = rgbTmp[1] * rowFade
                val bl = rgbTmp[2] * rowFade

                if (b > 0) {
                    geom.addCapsuleSegment(
                        prevX, prevY, sx, sy,
                        halfThicknessNdcY = segHalfThick,
                        aspect = aspect,
                        r0 = r, g0 = g, b0 = bl, a0 = 0.95f
                    )
                }
                if (s > 0) {
                    val zNear = 0.25f + (s - 1) * 0.16f
                    val wyNear = slices[s - 1][b] * 0.68f * config.scale
                    val sxNear = projectX(wx, zNear)
                    val syNear = projectY(wyNear, zNear)
                    geom.addCapsuleSegment(
                        sx, sy, sxNear, syNear,
                        halfThicknessNdcY = segHalfThick * 0.72f,
                        aspect = aspect,
                        r0 = r * 0.7f, g0 = g * 0.7f, b0 = bl * 0.7f, a0 = 0.65f
                    )
                }
                prevX = sx
                prevY = sy
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.32f).coerceIn(0f, 0.42f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}
