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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 5 new Motion & Typography visualizations (+1 existing retro_binary_bars = 6 MOTION_TYPOGRAPHY total).
 */
object MotionTypographyVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        kineticTickerRibbon(),
        sevenSegmentBpmClock(),
        kineticBarcodePulse(),
        morseCodeTelemetry(),
        glyphBannerMatrix()
    )

    private fun motionDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.GLITCH_DIGITAL),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.NEON
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.G_RETRO_DIGITAL,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.45f),
        primaryCategory = VisualizationMainCategory.MOTION_TYPOGRAPHY,
        secondaryCategories = secondary,
        searchTags = listOf("motion", "typography", "kinetic", "glyph", "banner") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.MOTION_GLYPHS, densityHint = 5)
    )

    private fun kineticTickerRibbon() = geomEntry(
        descriptor = motionDesc(
            id = "motion_kinetic_ticker_ribbon",
            name = "Kinetic Telemetry Marquee",
            description = "Scrolling multi-row geometric vector glyph ticker accelerating dynamically with BPM beats.",
            tags = listOf("marquee", "ticker", "glyph"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        trailScale = 0.42f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rows = 4
        val cols = 14
        val thick = 0.008f * config.thickness
        for (r in 0 until rows) {
            val dir = if (r % 2 == 0) 1f else -1f
            val y = (-0.52f + r * 0.34f) * config.scale
            val scroll = (animTimeSec * (0.4f + audio.bass * 0.6f * config.sensitivity) * dir) % 1f
            for (c in 0 until cols) {
                val u = ((c.toFloat() / cols) + scroll + 1f) % 1f
                val x = -0.92f + u * 1.84f
                val band = audio.logBands[((c + r * 3) * 8) % 128] * config.sensitivity
                val h = (0.06f + band * 0.14f) * config.scale
                val w = 0.045f / aspect
                GlColorMath.samplePalette3(u + r * 0.2f, 0f,
                    config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                val glyphType = (c + r) % 4
                when (glyphType) {
                    0 -> {
                        geom.addThickSegment(x - w, y - h, x, y + h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                        geom.addThickSegment(x, y + h, x + w, y - h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                    }
                    1 -> {
                        geom.addThickSegment(x - w, y + h, x + w, y + h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                        geom.addThickSegment(x, y + h, x, y - h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                    }
                    2 -> {
                        geom.addThickSegment(x - w, y - h, x + w, y + h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                        geom.addThickSegment(x - w, y + h, x + w, y - h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                    }
                    else -> {
                        geom.addThickSegment(x - w, y, x + w, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                        geom.addThickSegment(x - w, y - h, x - w, y + h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                    }
                }
            }
        }
    }

    private fun sevenSegmentBpmClock() = geomEntry(
        descriptor = motionDesc(
            id = "motion_seven_segment_bpm",
            name = "7-Segment Kinetic Counter",
            description = "Bold glowing seven-segment numeric blocks pulsing with live BPM tempo and audio energy.",
            secondary = setOf(VisualizationMainCategory.RETRO_VINTAGE, VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("7-segment", "counter", "bpm", "numeric"),
            palette = AuralisColorPalette.EMBER
        ),
        trailScale = 0.40f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.014f * config.thickness
        val digits = 3
        val bpmVal = if (audio.estimatedBpm > 20f) audio.estimatedBpm.roundToInt() else (120 + (audio.bass * 30f).roundToInt())
        val digitMask = intArrayOf(0b1111110, 0b0110000, 0b1101101, 0b1111001, 0b0110011, 0b1011011, 0b1011111, 0b1110000, 0b1111111, 0b1111011)
        val vals = intArrayOf((bpmVal / 100) % 10, (bpmVal / 10) % 10, bpmVal % 10)
        val pulse = 1f + audio.beatPulse * 0.14f
        val w = 0.16f * config.scale * pulse / aspect
        val h = 0.18f * config.scale * pulse
        for (d in 0 until digits) {
            val cx = ((d - 1) * 0.44f) * config.scale / aspect
            val mask = digitMask[vals[d].coerceIn(0, 9)]
            GlColorMath.samplePalette3(d / 3f + animTimeSec * 0.04f, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            fun seg(bit: Int, x0: Float, y0: Float, x1: Float, y1: Float) {
                val a = if ((mask and (1 shl bit)) != 0) 0.95f else 0.10f
                geom.addCapsuleSegment(x0, y0, x1, y1, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], a)
            }
            seg(6, cx - w, h, cx + w, h)
            seg(5, cx + w, h, cx + w, 0f)
            seg(4, cx + w, 0f, cx + w, -h)
            seg(3, cx - w, -h, cx + w, -h)
            seg(2, cx - w, 0f, cx - w, -h)
            seg(1, cx - w, h, cx - w, 0f)
            seg(0, cx - w, 0f, cx + w, 0f)
        }
    }

    private fun kineticBarcodePulse() = shaderEntry(
        descriptor = motionDesc(
            id = "motion_kinetic_barcode_pulse",
            name = "Kinetic Barcode Matrix",
            description = "Variable-width motion-graphic barcode stripes expanding width and brightness on bass hits.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            secondary = setOf(VisualizationMainCategory.MINIMAL_CLEAN, VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("barcode", "stripes", "poster"),
            palette = AuralisColorPalette.MONOCHROME
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float col = floor(uv.x * (28.0 + uParams0.z * 18.0));
                float rnd = hash21(vec2(col, 6.4));
                float sp = sampleSpectrum(col / (28.0 + uParams0.z * 18.0)) * sens;
                float bar = step(fract(uv.x * (28.0 + uParams0.z * 18.0)), 0.3 + sp * 0.55) * step(abs(uv.y - 0.5), 0.24 + sp * 0.2 + uPulse.x * 0.08);
                vec3 c = mix(uColBg, samplePalette(rnd * 0.5 + uv.x * 0.4), bar);
                fragColor = vec4(clamp(c * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun morseCodeTelemetry() = geomEntry(
        descriptor = motionDesc(
            id = "motion_morse_code_telemetry",
            name = "Kinetic Morse Stream",
            description = "Animated telegraph dash-and-dot visual language pulsing outward in rhythmic lanes.",
            tags = listOf("morse", "telegraph", "rhythm"),
            palette = AuralisColorPalette.AURORA
        ),
        trailScale = 0.50f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rows = 7
        val thick = 0.012f * config.thickness
        for (r in 0 until rows) {
            val y = (-0.60f + r * 0.20f) * config.scale
            val band = audio.logBands[r * 16] * config.sensitivity
            val speed = 0.25f + (r % 3) * 0.14f
            for (k in 0 until 10) {
                val u = ((k / 10f) + animTimeSec * speed) % 1f
                val x = -0.88f + u * 1.76f
                val len = if ((k + r) % 2 == 0) 0.10f else 0.025f
                GlColorMath.samplePalette3(r / 7f, 0f,
                    config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                geom.addCapsuleSegment(x, y, x + len * (0.7f + band * 0.7f), y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], (0.45f + band * 0.55f).coerceIn(0.3f, 1f))
            }
        }
    }

    private fun glyphBannerMatrix() = shaderEntry(
        descriptor = motionDesc(
            id = "motion_glyph_banner_matrix",
            name = "Kinetic Poster Grid",
            description = "Bold Swiss-style motion poster grid rotating geometric chevron glyphs on beat onsets.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            secondary = setOf(VisualizationMainCategory.ABSTRACT_ART, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("swiss", "poster", "chevron", "grid"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (5.0 + uParams0.z * 3.0);
                vec2 id = floor(p);
                vec2 f = fract(p) - 0.5;
                float sens = uParams0.y;
                float rnd = hash21(id);
                float rot = floor(rnd * 4.0 + floor(uTime * (0.8 + uPulse.x * 0.6))) * 1.5708;
                vec2 q = rot2(rot) * f;
                float chev = exp(-abs(abs(q.x) - q.y - 0.1) * 18.0) * step(abs(q.x), 0.36);
                float sp = sampleSpectrum(fract(id.x * 0.13 + 0.5)) * sens;
                vec3 col = mix(uColBg, samplePalette(rnd + sp * 0.3), chev * (0.55 + sp * 0.6));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
