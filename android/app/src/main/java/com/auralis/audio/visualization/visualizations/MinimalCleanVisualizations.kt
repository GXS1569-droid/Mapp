package com.auralis.audio.visualization.visualizations

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualizationAudioRequirement
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationPerfTier
import com.auralis.audio.domain.model.VisualizationRenderTech
import com.auralis.audio.domain.model.VisualizationThumbnailMotif
import com.auralis.audio.domain.model.VisualizationThumbnailSpec
import com.auralis.audio.visualization.engine.AuralisVisualization
import com.auralis.audio.visualization.gl.GlColorMath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 10 brand-new Minimal & Clean visualizations (0 existing -> 10 MINIMAL_CLEAN total).
 */
object MinimalCleanVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        zenBreathCircle(),
        studioHairlineHorizon(),
        minimalDotEqualizer(),
        singleSilkRibbon(),
        nordicMonolithBars(),
        cleanStereoPendulum(),
        subtleArcProgress(),
        pureHarmonicSine(),
        floatingBeadMatrix(),
        ambientHaloRing()
    )

    private fun minDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.DREAMSCAPES),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.MONOCHROME,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.MINIMAL_LINE
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.C_WAVEFORM,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.MINIMAL,
        defaultConfig = VisualizationConfig(
            palette = palette,
            glow = 0.45f,
            trailDecay = 0.55f,
            smoothing = 0.62f
        ),
        primaryCategory = VisualizationMainCategory.MINIMAL_CLEAN,
        secondaryCategories = secondary,
        searchTags = listOf("minimal", "clean", "studio", "calm") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 3, circular = motif == VisualizationThumbnailMotif.GEOMETRIC_RINGS)
    )

    private fun zenBreathCircle() = shaderEntry(
        descriptor = minDesc(
            id = "min_zen_breath_circle",
            name = "Zen Breath Circle",
            description = "Single ultra-clean breathing ring expanding gently in phase with RMS energy.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            tags = listOf("zen", "circle", "breath"),
            palette = AuralisColorPalette.ICE_BLUE,
            motif = VisualizationThumbnailMotif.GEOMETRIC_RINGS
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float sens = uParams0.y;
                float targetR = 0.34 + uAudio.w * 0.16 * sens + uAudioAtt.y * 0.08 * sens;
                float thick = 0.005 * max(uParams2.z, 0.5);
                float ring = exp(-abs(r - targetR) / thick);
                float aura = exp(-abs(r - targetR) * 14.0) * 0.28;
                vec3 col = mix(uColBg, samplePalette(r), clamp(ring + aura, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun studioHairlineHorizon() = geomEntry(
        descriptor = minDesc(
            id = "min_studio_hairline_horizon",
            name = "Studio Hairline Trace",
            description = "Refined razor-thin horizontal waveform balanced over a quiet ambient baseline.",
            secondary = setOf(VisualizationMainCategory.WAVEFORMS),
            tags = listOf("hairline", "horizon", "waveform"),
            palette = AuralisColorPalette.MONOCHROME
        ),
        trailScale = 0.42f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = audio.waveformMono.size
        val thick = 0.004f * config.thickness
        var px = -0.92f
        var py = audio.waveformMono[0] * 0.35f * config.sensitivity * config.scale
        for (i in 1 until n) {
            val u = i.toFloat() / (n - 1)
            val x = -0.92f + u * 1.84f
            val y = audio.waveformMono[i] * 0.35f * config.sensitivity * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
            px = x; py = y
        }
    }

    private fun minimalDotEqualizer() = geomEntry(
        descriptor = minDesc(
            id = "min_minimal_dot_equalizer",
            name = "Minimal Dot Matrix",
            description = "Precision low-clutter 16-column floating studio dots tracking logarithmic bands cleanly.",
            secondary = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("dots", "equalizer", "studio"),
            palette = AuralisColorPalette.AURORA
        ),
        trailScale = 0.35f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val cols = 16
        for (c in 0 until cols) {
            val u = c / (cols - 1f)
            val x = -0.78f + u * 1.56f
            val level = (audio.logBands[c * 8] * config.sensitivity).coerceIn(0f, 1.1f)
            val activeRows = (level * 12f).roundToInt().coerceIn(1, 12)
            for (r in 0 until activeRows) {
                val y = (-0.52f + r * 0.09f) * config.scale
                GlColorMath.samplePalette3(r / 12f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                geom.addPoint(x, y, 10f * config.thickness.coerceIn(0.6f, 1.6f), rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.90f)
            }
        }
    }

    private fun singleSilkRibbon() = geomEntry(
        descriptor = minDesc(
            id = "min_single_silk_ribbon",
            name = "Single Silk Harmonic",
            description = "Pure fluid mono wave gliding without visual noise or harsh bloom.",
            secondary = setOf(VisualizationMainCategory.WAVEFORMS, VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("silk", "clean", "ribbon"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.62f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val pts = 96
        val thick = 0.007f * config.thickness
        var px = -0.95f
        var py = 0f
        for (i in 0 until pts) {
            val u = i / (pts - 1f)
            val x = -0.95f + u * 1.90f
            val w = audio.waveformMono[(u * 255f).toInt().coerceIn(0, 255)] * 0.25f * config.sensitivity
            val y = (sin(u * 4f + animTimeSec * 0.9f) * 0.10f * audio.mid + w) * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) {
                geom.addCapsuleSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.90f)
            }
            px = x; py = y
        }
    }

    private fun nordicMonolithBars() = geomEntry(
        descriptor = minDesc(
            id = "min_nordic_monolith_bars",
            name = "Nordic Minimal Bars",
            description = "Wide spaced architectural studio bars with subtle gradient caps and generous negative space.",
            secondary = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("nordic", "bars", "architecture"),
            palette = AuralisColorPalette.MONOCHROME,
            motif = VisualizationThumbnailMotif.SPECTRUM_BARS
        ),
        trailScale = 0.35f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val count = 12
        val span = 1.44f
        val step = span / count
        val barW = step * 0.42f * config.thickness.coerceIn(0.6f, 1.4f)
        for (i in 0 until count) {
            val u = i.toFloat() / (count - 1)
            val cx = -span * 0.5f + step * (i + 0.5f)
            val lvl = (audio.logBands[i * 10] * config.sensitivity * config.scale).coerceIn(0.03f, 1.15f)
            val top = -0.52f + lvl * 0.95f
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addQuadGradientY(
                cx - barW * 0.5f, cx + barW * 0.5f, -0.52f, top,
                rgbTmp[0] * 0.35f, rgbTmp[1] * 0.35f, rgbTmp[2] * 0.35f, 0.85f,
                rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.95f
            )
        }
    }

    private fun cleanStereoPendulum() = geomEntry(
        descriptor = minDesc(
            id = "min_clean_stereo_pendulum",
            name = "Stereo Balance Pendulum",
            description = "Minimalist swinging harmonic dot tracking stereo left/right balance and amplitude.",
            secondary = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("pendulum", "stereo", "balance"),
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.SPATIAL_ORBIT
        ),
        trailScale = 0.78f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val sway = (audio.stereoBalance * 0.65f + sin(animTimeSec * 1.1f) * 0.12f) * config.scale
        val bx = sway / aspect
        val by = -0.35f + audio.rmsMono * 0.55f * config.sensitivity
        GlColorMath.samplePalette3(0.35f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
        geom.addThickSegment(0f, 0.72f, bx, by, 0.0045f * config.thickness, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.75f)
        geom.addPoint(bx, by, 26f + audio.beatPulse * 18f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f)
    }

    private fun subtleArcProgress() = geomEntry(
        descriptor = minDesc(
            id = "min_subtle_arc_progress",
            name = "Minimal Dual Arcs",
            description = "Clean opposing bass and treble circular arc meters with whisper-soft trails.",
            secondary = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS, VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("arc", "clean", "meter"),
            palette = AuralisColorPalette.ICE_BLUE,
            motif = VisualizationThumbnailMotif.GEOMETRIC_RINGS
        ),
        trailScale = 0.45f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val bassSweep = (audio.bass * config.sensitivity).coerceIn(0.08f, 1.0f) * PI.toFloat() * 1.4f
        val trebSweep = (audio.treble * config.sensitivity).coerceIn(0.08f, 1.0f) * PI.toFloat() * 1.4f
        val thick = 0.018f * config.thickness.coerceIn(0.6f, 1.5f)
        GlColorMath.samplePalette3(0.1f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
        val segs = 32
        for (s in 0 until segs) {
            val t0 = s.toFloat() / segs
            val t1 = (s + 1).toFloat() / segs
            geom.addRingSegment(0f, 0f, 0.42f * config.scale, (0.42f + thick) * config.scale,
                (PI * 0.5 - bassSweep * 0.5).toFloat() + t0 * bassSweep,
                (PI * 0.5 - bassSweep * 0.5).toFloat() + t1 * bassSweep,
                aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            geom.addRingSegment(0f, 0f, 0.34f * config.scale, (0.34f + thick * 0.8f) * config.scale,
                (-PI * 0.5 - trebSweep * 0.5).toFloat() + t0 * trebSweep,
                (-PI * 0.5 - trebSweep * 0.5).toFloat() + t1 * trebSweep,
                aspect, rgbTmp[1], rgbTmp[2], rgbTmp[0], 0.85f)
        }
    }

    private fun pureHarmonicSine() = shaderEntry(
        descriptor = minDesc(
            id = "min_pure_harmonic_sine",
            name = "Pure Sine Envelope",
            description = "Anti-aliased analytic glowing sine wave modulating cleanly by midrange energy.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            secondary = setOf(VisualizationMainCategory.WAVEFORMS),
            tags = listOf("sine", "analytic", "clean"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float y = 0.5 + 0.18 * sin(uv.x * 6.28318 * 2.0 + uTime * 2.2) * (0.25 + uAudio.y * sens) * uParams1.x;
                float d = abs(uv.y - y);
                float line = exp(-d / (0.004 * max(uParams2.z, 0.5)));
                vec3 col = mix(uColBg, samplePalette(uv.x), clamp(line, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun floatingBeadMatrix() = geomEntry(
        descriptor = minDesc(
            id = "min_floating_bead_matrix",
            name = "Kinetic Bead Lattice",
            description = "Minimalist 8x5 floating orb lattice breathing vertically with octave energy.",
            secondary = setOf(VisualizationMainCategory.PARTICLES, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("beads", "lattice", "minimal"),
            palette = AuralisColorPalette.MONOCHROME
        ),
        trailScale = 0.45f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val cols = 9
        val rows = 5
        for (c in 0 until cols) {
            val x = -0.72f + (c.toFloat() / (cols - 1)) * 1.44f
            val band = audio.logBands[c * 14] * config.sensitivity
            for (r in 0 until rows) {
                val uR = r.toFloat() / (rows - 1)
                val y = (-0.42f + uR * 0.84f + sin(animTimeSec * 1.3f + c * 0.4f) * band * 0.14f) * config.scale
                GlColorMath.samplePalette3((c + r) * 0.08f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                geom.addPoint(x, y, (8f + band * 14f).coerceIn(5f, 24f), rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.86f)
            }
        }
    }

    private fun ambientHaloRing() = shaderEntry(
        descriptor = minDesc(
            id = "min_ambient_halo_ring",
            name = "Focus Ambient Halo",
            description = "Soft diffused focal ring designed for distraction-free background listening.",
            tags = listOf("focus", "halo", "ambient"),
            palette = AuralisColorPalette.VIOLET,
            motif = VisualizationThumbnailMotif.GEOMETRIC_RINGS
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float sens = uParams0.y;
                float halo = exp(-abs(r - 0.36) * (7.5 - uAudioAtt.y * 2.5 * sens));
                vec3 col = mix(uColBg, samplePalette(r * 0.8), halo * 0.82);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
