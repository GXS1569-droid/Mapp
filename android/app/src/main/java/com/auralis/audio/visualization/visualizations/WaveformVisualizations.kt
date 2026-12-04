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

object WaveformVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> BaseAuralisVisualization>> = listOf(
        NEON_DESC to { NeonWaveformVisualization(NEON_DESC) },
        DUAL_CHANNEL_DESC to { DualChannelWaveformVisualization(DUAL_CHANNEL_DESC) },
        MIRRORED_DESC to { MirroredWaveformVisualization(MIRRORED_DESC) },
        CIRCULAR_DESC to { CircularWaveformVisualization(CIRCULAR_DESC) },
        RIBBON_DESC to { WaveformRibbonVisualization(RIBBON_DESC) },
        LAYERED_DESC to { LayeredWaveformVisualization(LAYERED_DESC) },
        PARTICLE_DESC to { ParticleWaveformVisualization(PARTICLE_DESC) },
        OSCILLATING_TRAILS_DESC to { OscillatingWaveformTrailsVisualization(OSCILLATING_TRAILS_DESC) }
    )

    val NEON_DESC = VisualizationDescriptor(
        id = "wave_neon",
        name = "Neon Waveform",
        category = VisualizationCategory.C_WAVEFORM,
        primaryCategory = VisualizationMainCategory.WAVEFORMS,
        secondaryCategories = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.MINIMAL_CLEAN),
        searchTags = listOf("neon", "waveform", "oscillogram", "glow", "time"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_RIBBON, densityHint = 4),
        description = "High-contrast aspect-corrected neon time-domain waveform with intense phosphor halo.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.NEON, glow = 1.0f, trailDecay = 0.65f)
    )

    val DUAL_CHANNEL_DESC = VisualizationDescriptor(
        id = "wave_dual_channel",
        name = "Dual-Channel Waveform",
        category = VisualizationCategory.C_WAVEFORM,
        primaryCategory = VisualizationMainCategory.WAVEFORMS,
        secondaryCategories = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS, VisualizationMainCategory.MINIMAL_CLEAN),
        searchTags = listOf("dual", "stereo", "left", "right", "channel"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM, VisualizationAudioRequirement.STEREO_CHANNELS),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_RIBBON, densityHint = 5),
        description = "Independent Left (upper) and Right (lower) stereo waveform ribbons with channel coloring.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.AURORA, trailDecay = 0.55f)
    )

    val MIRRORED_DESC = VisualizationDescriptor(
        id = "wave_mirrored",
        name = "Mirrored Waveform",
        category = VisualizationCategory.C_WAVEFORM,
        primaryCategory = VisualizationMainCategory.WAVEFORMS,
        secondaryCategories = setOf(VisualizationMainCategory.KALEIDOSCOPE, VisualizationMainCategory.SPECTRUM_FREQUENCY),
        searchTags = listOf("mirrored", "symmetric", "bilateral", "envelope"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_RIBBON, densityHint = 5),
        description = "Symmetric bilateral envelope reflecting positive and negative excursions from center.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.CYBERPUNK, trailDecay = 0.58f)
    )

    val CIRCULAR_DESC = VisualizationDescriptor(
        id = "wave_circular",
        name = "Circular Waveform",
        category = VisualizationCategory.C_WAVEFORM,
        primaryCategory = VisualizationMainCategory.WAVEFORMS,
        secondaryCategories = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.KALEIDOSCOPE),
        searchTags = listOf("circular", "polar", "loop", "radial", "ring"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_CIRCULAR, densityHint = 5, circular = true),
        description = "Closed polar loop displaced radially by real-time audio waveform pressure.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.ROTATION,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.ICE_BLUE, trailDecay = 0.72f)
    )

    val RIBBON_DESC = VisualizationDescriptor(
        id = "wave_ribbon",
        name = "Waveform Ribbon",
        category = VisualizationCategory.C_WAVEFORM,
        primaryCategory = VisualizationMainCategory.WAVEFORMS,
        secondaryCategories = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.ABSTRACT_ART),
        searchTags = listOf("ribbon", "silk", "strands", "harmonic", "flow"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_RIBBON, densityHint = 6),
        description = "Multi-strand undulating silk ribbons twisted by stereo L/R signal harmonics.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.VIOLET, trailDecay = 0.76f)
    )

    val LAYERED_DESC = VisualizationDescriptor(
        id = "wave_layered",
        name = "Layered Waveform",
        category = VisualizationCategory.C_WAVEFORM,
        primaryCategory = VisualizationMainCategory.WORLDS_3D_TUNNELS,
        secondaryCategories = setOf(VisualizationMainCategory.WAVEFORMS, VisualizationMainCategory.RETRO_VINTAGE),
        searchTags = listOf("layered", "depth", "cascade", "3d", "planes"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_LAYERED, densityHint = 5),
        description = "Cascading history of stereo waveform planes receding along perspective depth.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.DEPTH_PERSPECTIVE,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMERALD, depthPerspective = 1.15f, trailDecay = 0.25f)
    )

    val PARTICLE_DESC = VisualizationDescriptor(
        id = "wave_particle",
        name = "Particle Waveform",
        category = VisualizationCategory.C_WAVEFORM,
        primaryCategory = VisualizationMainCategory.WAVEFORMS,
        secondaryCategories = setOf(VisualizationMainCategory.PARTICLES, VisualizationMainCategory.LIGHT_ENERGY),
        searchTags = listOf("particle", "sprites", "dots", "waveform", "transient"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_SWARM, densityHint = 4),
        description = "Luminous point-sprite particles riding the live stereo waveform and bursting on transients.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMBER, trailDecay = 0.80f)
    )

    val OSCILLATING_TRAILS_DESC = VisualizationDescriptor(
        id = "wave_oscillating_trails",
        name = "Oscillating Waveform Trails",
        category = VisualizationCategory.C_WAVEFORM,
        primaryCategory = VisualizationMainCategory.WAVEFORMS,
        secondaryCategories = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS, VisualizationMainCategory.DREAMSCAPES),
        searchTags = listOf("oscillating", "trails", "feedback", "tunnel", "phase"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM, VisualizationAudioRequirement.STEREO_CHANNELS, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_CIRCULAR, densityHint = 5),
        description = "Feedback-zoomed oscillating phase trails producing hypnotic receding wave tunnels.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.FREQUENCY_FOCUS,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.AURORA, trailDecay = 0.90f)
    )
}

private class NeonWaveformVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val n = AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES
        val thick = 0.012f * config.thickness
        val amp = 0.65f * config.sensitivity * config.scale

        var px = -0.96f
        var py = (audio.waveformMono[0] * amp).coerceIn(-0.92f, 0.92f)
        for (i in 1 until n) {
            val u = i.toFloat() / (n - 1).toFloat()
            val x = -0.96f + 1.92f * u
            val y = (audio.waveformMono[i] * amp).coerceIn(-0.92f, 0.92f)
            sampleColor(u, config)
            geom.addThickSegment(
                px, py, x, y,
                halfThicknessNdcY = thick, aspect = aspect,
                r0 = min(1f, rgbTmp[0] * 1.25f), g0 = min(1f, rgbTmp[1] * 1.25f), b0 = min(1f, rgbTmp[2] * 1.25f), a0 = 0.98f
            )
            px = x; py = y
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.78f).coerceIn(0f, 0.90f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class DualChannelWaveformVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val n = AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES
        val thick = 0.009f * config.thickness
        val amp = 0.36f * config.sensitivity * config.scale

        sampleColor(0.15f, config)
        val lr = rgbTmp[0]; val lg = rgbTmp[1]; val lb = rgbTmp[2]
        sampleColor(0.75f, config)
        val rr = rgbTmp[0]; val rg = rgbTmp[1]; val rb = rgbTmp[2]

        var pxL = -0.95f; var pyL = 0.42f + audio.waveformLeft[0] * amp
        var pxR = -0.95f; var pyR = -0.42f + audio.waveformRight[0] * amp
        for (i in 1 until n) {
            val u = i.toFloat() / (n - 1).toFloat()
            val x = -0.95f + 1.90f * u
            val yL = (0.42f + audio.waveformLeft[i] * amp).coerceIn(-0.02f, 0.94f)
            val yR = (-0.42f + audio.waveformRight[i] * amp).coerceIn(-0.94f, 0.02f)

            geom.addThickSegment(pxL, pyL, x, yL, thick, aspect, lr, lg, lb, 0.95f)
            geom.addThickSegment(pxR, pyR, x, yR, thick, aspect, rr, rg, rb, 0.95f)
            pxL = x; pyL = yL; pxR = x; pyR = yR
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.72f).coerceIn(0f, 0.88f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class MirroredWaveformVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val n = AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES
        val amp = 0.72f * config.sensitivity * config.scale
        val thick = 0.008f * config.thickness

        var px = -0.96f
        var py = kotlin.math.abs(audio.waveformMono[0] * amp).coerceIn(0.01f, 0.90f)
        for (i in 1 until n) {
            val u = i.toFloat() / (n - 1).toFloat()
            val x = -0.96f + 1.92f * u
            val y = kotlin.math.abs(audio.waveformMono[i] * amp).coerceIn(0.01f, 0.90f)
            sampleColor(u, config)
            val r = rgbTmp[0]; val g = rgbTmp[1]; val b = rgbTmp[2]

            geom.addTriangle(px, -py, r, g, b, 0.25f, px, py, r, g, b, 0.35f, x, y, r, g, b, 0.35f)
            geom.addTriangle(px, -py, r, g, b, 0.25f, x, y, r, g, b, 0.35f, x, -y, r, g, b, 0.25f)
            geom.addThickSegment(px, py, x, y, thick, aspect, 1f, 1f, 1f, 0.85f)
            geom.addThickSegment(px, -py, x, -y, thick, aspect, r, g, b, 0.9f)
            px = x; py = y
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.74f).coerceIn(0f, 0.88f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class CircularWaveformVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val n = AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES
        val baseR = (0.45f + audio.bass * 0.08f) * config.scale.coerceIn(0.6f, 1.3f)
        val disp = 0.28f * config.sensitivity * config.scale
        val rot = animTimeSec * config.rotation * 0.8f
        val thick = 0.010f * config.thickness

        fun xAt(idx: Int): Float {
            val u = idx.toFloat() / n.toFloat()
            val ang = rot + u * 2f * PI.toFloat()
            val r = baseR + audio.waveformMono[idx % n] * disp
            return cos(ang) * r / aspect
        }
        fun yAt(idx: Int): Float {
            val u = idx.toFloat() / n.toFloat()
            val ang = rot + u * 2f * PI.toFloat()
            val r = baseR + audio.waveformMono[idx % n] * disp
            return sin(ang) * r
        }

        var px = xAt(0); var py = yAt(0)
        for (i in 1..n) {
            val idx = i % n
            val x = xAt(idx); val y = yAt(idx)
            sampleColor(idx.toFloat() / n.toFloat(), config)
            geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f)
            px = x; py = y
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.80f).coerceIn(0f, 0.92f), zoom = 0.993f)
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class WaveformRibbonVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val strands = (5 * config.density).roundToInt().coerceIn(2, 9)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val n = 128
        val thick = 0.009f * config.thickness

        for (s in 0 until strands) {
            val phaseOffset = s * 0.65f + animTimeSec * (1.2f + s * 0.2f)
            val yOffset = (s - strands * 0.5f) * 0.08f
            val amp = (0.48f - s * 0.03f) * config.sensitivity * config.scale
            var px = -0.98f
            var py = yOffset + audio.waveformMono[0] * amp

            for (i in 1 until n) {
                val u = i.toFloat() / (n - 1).toFloat()
                val wIdx = (u * (AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES - 1)).toInt()
                val carrier = sin(u * 6f + phaseOffset) * 0.08f * (0.4f + audio.mid)
                val x = -0.98f + 1.96f * u
                val y = (yOffset + audio.waveformMono[wIdx] * amp + carrier).coerceIn(-0.92f, 0.92f)
                sampleColor(u * 0.7f + s.toFloat() / strands * 0.3f, config)
                geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.82f)
                px = x; py = y
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.84f).coerceIn(0f, 0.92f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

internal class LayeredWaveformVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object {
        private const val LAYERS = 8
        private const val SAMPLES = 96
    }

    internal val ring = Array(LAYERS) { FloatArray(SAMPLES) }
    private var pushAccum = 0f

    internal fun stepHistory(dtSec: Float, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig) {
        pushAccum += (dtSec * config.speed * 28f).coerceIn(0f, 3f)
        while (pushAccum >= 1f) {
            pushAccum -= 1f
            for (l in LAYERS - 1 downTo 1) {
                ring[l - 1].copyInto(ring[l])
            }
            for (i in 0 until SAMPLES) {
                val src = (i * AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES / SAMPLES)
                    .coerceIn(0, AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES - 1)
                ring[0][i] = audio.waveformMono[src] * config.sensitivity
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
        val aspect = toolkit.aspectRatio()

        for (l in LAYERS - 1 downTo 0) {
            val depth = l.toFloat() / (LAYERS - 1).toFloat()
            val yBase = -0.52f + depth * 1.05f * config.depthPerspective.coerceIn(0.4f, 1.5f)
            val xSpan = 1.90f * (1f - depth * 0.32f)
            val amp = 0.35f * (1f - depth * 0.35f) * config.scale
            val fade = 1f - depth * 0.65f
            var px = -xSpan * 0.5f
            var py = yBase + ring[l][0] * amp
            for (i in 1 until SAMPLES) {
                val u = i.toFloat() / (SAMPLES - 1).toFloat()
                val x = -xSpan * 0.5f + xSpan * u
                val y = (yBase + ring[l][i] * amp).coerceIn(-0.96f, 0.96f)
                sampleColor(u * 0.7f + depth * 0.3f, config)
                geom.addThickSegment(
                    px, py, x, y,
                    halfThicknessNdcY = 0.006f * config.thickness * fade, aspect = aspect,
                    r0 = rgbTmp[0] * fade, g0 = rgbTmp[1] * fade, b0 = rgbTmp[2] * fade, a0 = fade
                )
                px = x; py = y
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.25f).coerceIn(0f, 0.36f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class ParticleWaveformVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val count = (180 * config.particleCount).roundToInt().coerceIn(64, 512)
        val geom = toolkit.geometry
        geom.resetBatch()
        val amp = 0.72f * config.sensitivity * config.scale

        for (i in 0 until count) {
            val u = i.toFloat() / (count - 1).toFloat()
            val wIdx = (u * (AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES - 1)).toInt()
            val wVal = audio.waveformMono[wIdx]
            val jitter = sin(animTimeSec * 8f + i * 1.7f) * 0.04f * (audio.treble + audio.beatPulse)
            val x = -0.95f + 1.90f * u
            val y = (wVal * amp + jitter).coerceIn(-0.92f, 0.92f)
            sampleColor(u, config)
            val sz = (12f + kotlin.math.abs(wVal) * 26f + audio.beatPulse * 10f)
            geom.addPoint(x, y, sz, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.86f).coerceIn(0f, 0.94f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class OscillatingWaveformTrailsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val n = AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES
        val focus = focusedEnergy(audio, config)
        val amp = 0.58f * config.sensitivity * config.scale * (0.85f + focus * 0.28f)
        val yDrift = sin(animTimeSec * 1.4f) * (0.14f + focus * 0.06f)
        val thick = 0.010f * config.thickness

        var px = -0.95f
        var py = yDrift + audio.waveformLeft[0] * amp
        for (i in 1 until n) {
            val u = i.toFloat() / (n - 1).toFloat()
            val x = -0.95f + 1.90f * u
            val y = (yDrift + (audio.waveformLeft[i] * 0.6f + audio.waveformRight[i] * 0.4f) * amp).coerceIn(-0.92f, 0.92f)
            sampleColor(u, config)
            geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            px = x; py = y
        }

        val zoom = (0.978f - audio.beatPulse * 0.010f - focus * 0.008f).coerceIn(0.95f, 0.992f)
        toolkit.beginTrailPass(decay = (0.72f + config.trailDecay * 0.24f).coerceIn(0.4f, 0.95f), zoom = zoom)
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}
