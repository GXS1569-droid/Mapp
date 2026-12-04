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
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object StereoSpatialVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> BaseAuralisVisualization>> = listOf(
        STEREO_ENERGY_DESC to { StereoEnergyDisplayVisualization(STEREO_ENERGY_DESC) },
        MID_SIDE_DESC to { MidSideVisualization(MID_SIDE_DESC) },
        STEREO_CORRELATION_DESC to { StereoCorrelationDisplayVisualization(STEREO_CORRELATION_DESC) },
        STEREO_FIELD_DESC to { StereoFieldVisualization(STEREO_FIELD_DESC) },
        SPATIAL_ORBIT_DESC to { SpatialOrbitVisualization(SPATIAL_ORBIT_DESC) },
        LR_SEPARATION_DESC to { LeftRightSeparationVisualization(LR_SEPARATION_DESC) }
    )

    val STEREO_ENERGY_DESC = VisualizationDescriptor(
        id = "spatial_stereo_energy",
        name = "Stereo Energy Display",
        category = VisualizationCategory.H_STEREO_SPATIAL,
        primaryCategory = VisualizationMainCategory.AUDIO_INSTRUMENTS,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.MINIMAL_CLEAN),
        searchTags = listOf("stereo", "left", "right", "rms", "peak", "meter"),
        audioRequirements = setOf(VisualizationAudioRequirement.STEREO_CHANNELS, VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPATIAL_METERS, densityHint = 4),
        description = "Real-time Left vs Right RMS/Peak channel energy columns bridged by a live stereo width ribbon.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE,
            VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.AURORA, trailDecay = 0.55f)
    )

    val MID_SIDE_DESC = VisualizationDescriptor(
        id = "spatial_mid_side",
        name = "Mid/Side Visualization",
        category = VisualizationCategory.H_STEREO_SPATIAL,
        primaryCategory = VisualizationMainCategory.AUDIO_INSTRUMENTS,
        secondaryCategories = setOf(VisualizationMainCategory.WAVEFORMS, VisualizationMainCategory.MATHEMATICAL),
        searchTags = listOf("mid", "side", "stereo", "spine", "wings", "phase"),
        audioRequirements = setOf(VisualizationAudioRequirement.MID_SIDE, VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPATIAL_METERS, densityHint = 5),
        description = "Decomposes audio into a luminous central Mid spine and expanding lateral Side stereo wings.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.CYBERPUNK, trailDecay = 0.68f)
    )

    val STEREO_CORRELATION_DESC = VisualizationDescriptor(
        id = "spatial_correlation",
        name = "Stereo Correlation Display",
        category = VisualizationCategory.H_STEREO_SPATIAL,
        primaryCategory = VisualizationMainCategory.MATHEMATICAL,
        secondaryCategories = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS, VisualizationMainCategory.OSCILLOSCOPES),
        searchTags = listOf("correlation", "phase", "lissajous", "meter", "stereo"),
        audioRequirements = setOf(VisualizationAudioRequirement.STEREO_CHANNELS, VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPATIAL_RADAR, densityHint = 4),
        description = "Precision phase-correlation meter (-1.0 anti-phase to +1.0 mono) with live L/R phase Lissajous halo.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE,
            VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.ICE_BLUE, trailDecay = 0.72f)
    )

    val STEREO_FIELD_DESC = VisualizationDescriptor(
        id = "spatial_stereo_field",
        name = "Stereo Field Visualization",
        category = VisualizationCategory.H_STEREO_SPATIAL,
        primaryCategory = VisualizationMainCategory.AUDIO_INSTRUMENTS,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.MATHEMATICAL),
        searchTags = listOf("azimuth", "radar", "stereo", "polar", "field"),
        audioRequirements = setOf(VisualizationAudioRequirement.STEREO_CHANNELS, VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPATIAL_RADAR, densityHint = 5),
        description = "180-degree polar spatial azimuth radar plotting real-time stereo L/R balance & phase spread.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMERALD, trailDecay = 0.75f)
    )

    val SPATIAL_ORBIT_DESC = VisualizationDescriptor(
        id = "spatial_orbit",
        name = "Spatial Orbit Visualization",
        category = VisualizationCategory.H_STEREO_SPATIAL,
        primaryCategory = VisualizationMainCategory.COSMIC_SPACE,
        secondaryCategories = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS, VisualizationMainCategory.PARTICLES),
        searchTags = listOf("orbit", "satellite", "stereo", "constellation", "lr"),
        audioRequirements = setOf(VisualizationAudioRequirement.STEREO_CHANNELS, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPATIAL_ORBIT, densityHint = 5, circular = true),
        description = "Twin Left and Right orbital satellites tracing phase-coupled trails around a shared bass core.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION, VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.VIOLET, trailDecay = 0.86f)
    )

    val LR_SEPARATION_DESC = VisualizationDescriptor(
        id = "spatial_lr_separation",
        name = "Left/Right Frequency Separation",
        category = VisualizationCategory.H_STEREO_SPATIAL,
        primaryCategory = VisualizationMainCategory.AUDIO_INSTRUMENTS,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.CYBERPUNK),
        searchTags = listOf("separation", "left", "right", "dual", "wings", "channels"),
        audioRequirements = setOf(VisualizationAudioRequirement.STEREO_CHANNELS, VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_MIRRORED, densityHint = 5),
        description = "Dual mirrored Left (upper) and Right (lower) stereo frequency wings highlighting channel separation.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.NEON, trailDecay = 0.62f)
    )
}

private class StereoEnergyDisplayVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val sens = config.sensitivity
        val scale = config.scale.coerceIn(0.6f, 1.3f)

        val lRms = (audio.rmsLeft * sens * 1.4f).coerceIn(0.02f, 1.0f)
        val rRms = (audio.rmsRight * sens * 1.4f).coerceIn(0.02f, 1.0f)
        val lPeak = (audio.peakLeft * sens * 1.1f).coerceIn(0.02f, 1.05f)
        val rPeak = (audio.peakRight * sens * 1.1f).coerceIn(0.02f, 1.05f)
        val topMax = 1.50f * scale
        val bot = -0.75f

        sampleColor(0.15f, config)
        val lr = rgbTmp[0]; val lg = rgbTmp[1]; val lb = rgbTmp[2]
        sampleColor(0.80f, config)
        val rr = rgbTmp[0]; val rg = rgbTmp[1]; val rb = rgbTmp[2]

        // Left & Right RMS + Peak backdrop columns
        geom.addQuadGradientY(-0.78f, -0.46f, bot, bot + lPeak * topMax, lr * 0.25f, lg * 0.25f, lb * 0.25f, 0.35f, lr * 0.5f, lg * 0.5f, lb * 0.5f, 0.45f)
        geom.addQuadGradientY(-0.78f, -0.46f, bot, bot + lRms * topMax, lr, lg, lb, 0.95f, min(1f, lr + 0.25f), min(1f, lg + 0.25f), min(1f, lb + 0.25f), 0.98f)

        geom.addQuadGradientY(0.46f, 0.78f, bot, bot + rPeak * topMax, rr * 0.25f, rg * 0.25f, rb * 0.25f, 0.35f, rr * 0.5f, rg * 0.5f, rb * 0.5f, 0.45f)
        geom.addQuadGradientY(0.46f, 0.78f, bot, bot + rRms * topMax, rr, rg, rb, 0.95f, min(1f, rr + 0.25f), min(1f, rg + 0.25f), min(1f, rb + 0.25f), 0.98f)

        // Stereo width central bridge bars
        val segs = 20
        val w = (audio.stereoWidth * 0.40f * scale).coerceIn(0.04f, 0.42f)
        val bal = audio.stereoBalance * 0.22f
        for (i in 0 until segs) {
            val u = i.toFloat() / (segs - 1)
            val y = -0.68f + u * 1.36f
            val bVal = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * sens * 0.35f
            val span = (w * 0.4f + bVal).coerceIn(0.04f, 0.40f)
            sampleColor(u, config)
            geom.addQuadGradientY(bal - span, bal + span, y, y + 0.032f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.85f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.85f)
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.70f).coerceIn(0f, 0.88f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class MidSideVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val n = AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES
        val thick = 0.009f * config.thickness
        val sens = config.sensitivity * config.scale

        sampleColor(0.2f, config)
        val mr = rgbTmp[0]; val mg = rgbTmp[1]; val mb = rgbTmp[2]
        sampleColor(0.75f, config)
        val sr = rgbTmp[0]; val sg = rgbTmp[1]; val sb = rgbTmp[2]

        // Center vertical Mid waveform spine
        var pMx = audio.waveformMid[0] * 0.45f * sens
        var pMy = -0.92f
        for (i in 1 until n) {
            val u = i.toFloat() / (n - 1)
            val x = (audio.waveformMid[i] * 0.45f * sens).coerceIn(-0.65f, 0.65f)
            val y = -0.92f + u * 1.84f
            geom.addThickSegment(pMx, pMy, x, y, thick, aspect, mr, mg, mb, 0.96f)
            pMx = x; pMy = y
        }

        // Lateral Left/Right Side wings
        var pSy = 0f
        var pSx = 0f
        for (i in 0 until n) {
            val u = i.toFloat() / (n - 1)
            val sideAmp = kotlin.math.abs(audio.waveformSide[i] * sens * 0.85f) + audio.sideEnergy * 0.25f * sens
            val y = -0.90f + u * 1.80f
            val x = (0.14f + sideAmp).coerceIn(0.10f, 0.94f)
            if (i > 0) {
                geom.addThickSegment(pSx, pSy, x, y, thick * 0.9f, aspect, sr, sg, sb, 0.85f)
                geom.addThickSegment(-pSx, pSy, -x, y, thick * 0.9f, aspect, sr, sg, sb, 0.85f)
            }
            pSx = x; pSy = y
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.78f).coerceIn(0f, 0.90f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class StereoCorrelationDisplayVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val thick = 0.008f * config.thickness

        // Bottom correlation meter bar (-1 .. +1)
        geom.addQuadGradientY(-0.84f, 0.84f, -0.84f, -0.74f, 0.2f, 0.25f, 0.32f, 0.45f, 0.2f, 0.25f, 0.32f, 0.45f)
        val corr = audio.stereoCorrelation.coerceIn(-1f, 1f)
        val markerX = corr * 0.80f
        val barColorR = if (corr >= 0f) 0.15f else 1.0f
        val barColorG = if (corr >= 0f) 0.92f else 0.32f
        val barColorB = if (corr >= 0f) 0.65f else 0.38f
        geom.addQuadGradientY(0f, markerX, -0.83f, -0.75f, barColorR, barColorG, barColorB, 0.92f, barColorR, barColorG, barColorB, 0.92f)
        geom.addQuadGradientY(markerX - 0.015f, markerX + 0.015f, -0.86f, -0.72f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f)

        // Upper XY correlation phase trace (M/S rotated)
        val gain = 0.52f * config.sensitivity * config.scale
        val n = AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES
        var px = (audio.waveformLeft[0] - audio.waveformRight[0]) * 0.707f * gain / aspect
        var py = 0.12f + (audio.waveformLeft[0] + audio.waveformRight[0]) * 0.707f * gain
        for (i in 1 until n) {
            val l = audio.waveformLeft[i]
            val r = audio.waveformRight[i]
            val nx = ((l - r) * 0.707f * gain / aspect).coerceIn(-0.92f, 0.92f)
            val ny = (0.12f + (l + r) * 0.707f * gain).coerceIn(-0.62f, 0.94f)
            sampleColor(i.toFloat() / n, config)
            geom.addThickSegment(px, py, nx, ny, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.90f)
            px = nx; py = ny
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.80f).coerceIn(0f, 0.91f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class StereoFieldVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()

        // 180-degree polar azimuth capsule arcs
        val cy = -0.68f
        sampleColor(0.25f, config)
        val arcThick = 0.0028f * config.thickness
        for (ring in 1..4) {
            val rad = ring * 0.34f * config.scale.coerceIn(0.6f, 1.2f)
            val segs = 32
            for (s in 0 until segs) {
                val a0 = s * (PI.toFloat() / segs)
                val a1 = (s + 1) * (PI.toFloat() / segs)
                geom.addCapsuleSegment(
                    cos(a0) * rad / aspect, cy + sin(a0) * rad,
                    cos(a1) * rad / aspect, cy + sin(a1) * rad,
                    arcThick, aspect,
                    rgbTmp[0] * 0.35f, rgbTmp[1] * 0.35f, rgbTmp[2] * 0.35f, 0.45f
                )
            }
        }

        // Plot live L/R spatial energy spokes inside semicircle
        val rays = (32 * config.density).roundToInt().coerceIn(16, 64)
        for (i in 0 until rays) {
            val u = i.toFloat() / (rays - 1) // 0 = Right (+x, 0 deg), 0.5 = Center (90 deg), 1 = Left (-x, 180 deg)
            val ang = u * PI.toFloat()
            val band = ((kotlin.math.abs(u - 0.5f) * 2f) * 127f).toInt().coerceIn(0, 127)
            val lW = audio.rmsLeft
            val rW = audio.rmsRight
            val panBias = if (u > 0.5f) lW / (lW + rW + 0.01f) else rW / (lW + rW + 0.01f)
            val rLen = (0.18f + audio.logBands[band] * config.sensitivity * (0.7f + panBias * 0.9f)) * config.scale
            val x1 = cos(ang) * rLen / aspect
            val y1 = cy + sin(ang) * rLen
            sampleColor(u, config)
            geom.addThickSegment(0f, cy, x1, y1, 0.009f * config.thickness, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.80f).coerceIn(0f, 0.91f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class SpatialOrbitVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()

        val orbs = (28 * config.particleCount).roundToInt().coerceIn(10, 64)
        val rot = animTimeSec * (0.9f + kotlin.math.abs(config.rotation))
        val spreadX = (0.35f + audio.stereoWidth * 0.45f) * config.scale

        // Left channel constellation
        sampleColor(0.15f, config)
        val lr = rgbTmp[0]; val lg = rgbTmp[1]; val lb = rgbTmp[2]
        for (i in 0 until orbs) {
            val phase = rot + i * 0.42f
            val r = (0.14f + audio.rmsLeft * 0.42f * config.sensitivity) * (0.6f + (i % 5) * 0.14f)
            val x = (-spreadX * 0.5f + cos(phase) * r) / aspect
            val y = sin(phase * 1.15f) * r
            geom.addPoint(x, y, 10f + audio.rmsLeft * 24f, lr, lg, lb, 0.92f)
        }

        // Right channel constellation
        sampleColor(0.75f, config)
        val rr = rgbTmp[0]; val rg = rgbTmp[1]; val rb = rgbTmp[2]
        for (i in 0 until orbs) {
            val phase = -rot + i * 0.42f
            val r = (0.14f + audio.rmsRight * 0.42f * config.sensitivity) * (0.6f + (i % 5) * 0.14f)
            val x = (spreadX * 0.5f + cos(phase) * r) / aspect
            val y = sin(phase * 1.15f) * r
            geom.addPoint(x, y, 10f + audio.rmsRight * 24f, rr, rg, rb, 0.92f)
        }

        // Center mono bass core
        sampleColor(0.5f, config)
        geom.addPoint(0f, 0f, 24f + audio.bass * 42f * config.sensitivity + audio.beatPulse * 24f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f)

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.88f).coerceIn(0.35f, 0.94f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class LeftRightSeparationVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val bins = (44 * config.density).roundToInt().coerceIn(16, 80)
        val geom = toolkit.geometry
        geom.resetBatch()

        val marginX = 0.06f
        val step = (2f - marginX * 2f) / bins
        val barW = step * 0.74f
        val maxH = 0.78f * config.scale.coerceIn(0.6f, 1.3f)

        val lFactor = (0.5f + audio.rmsLeft * 1.6f).coerceIn(0.2f, 1.5f)
        val rFactor = (0.5f + audio.rmsRight * 1.6f).coerceIn(0.2f, 1.5f)

        for (i in 0 until bins) {
            val u = i.toFloat() / (bins - 1)
            val idx = (u * 127f).toInt().coerceIn(0, 127)
            val waveTiltL = kotlin.math.abs(audio.waveformLeft[(u * 255f).toInt()]) * 0.35f
            val waveTiltR = kotlin.math.abs(audio.waveformRight[(u * 255f).toInt()]) * 0.35f

            val hL = ((audio.logBands[idx] * lFactor + waveTiltL) * config.sensitivity * 0.75f).coerceIn(0.02f, 1.0f) * maxH
            val hR = ((audio.logBands[idx] * rFactor + waveTiltR) * config.sensitivity * 0.75f).coerceIn(0.02f, 1.0f) * maxH

            val x0 = -1f + marginX + i * step + (step - barW) * 0.5f
            val x1 = x0 + barW

            sampleColor(u * 0.45f, config)
            geom.addQuadGradientY(x0, x1, 0.02f, 0.02f + hL, rgbTmp[0] * 0.5f, rgbTmp[1] * 0.5f, rgbTmp[2] * 0.5f, 0.85f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.98f)

            sampleColor(0.55f + u * 0.45f, config)
            geom.addQuadGradientY(x0, x1, -0.02f - hR, -0.02f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.98f, rgbTmp[0] * 0.5f, rgbTmp[1] * 0.5f, rgbTmp[2] * 0.5f, 0.85f)
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.72f).coerceIn(0f, 0.88f))
        geom.flushTriangles(additiveBlend = false)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}
