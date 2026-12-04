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
 * +12 SPECTRUM_FREQUENCY (6 -> 18)
 * +5 WAVEFORMS (7 -> 12)
 * +6 OSCILLOSCOPES (2 -> 8) -- runs in AURALIS_VISUAL_ENGINE (isBuiltInOscilloscope = false)
 */
object SpectrumWaveOscExpansionVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        // 12 Spectrum & Frequency
        specWaterfallSpectrogram(),
        specRadialEqualizerSun(),
        specInvertedStalactites(),
        specDualChannelSplitBars(),
        specHexagonSpectrumTiles(),
        specSpiralLogAnalyzer(),
        specPeakHoldFireworks(),
        specSegmentedGlassEq(),
        specCircularCrownBars(),
        specHarmonicCombFilter(),
        specPerspectiveRibbonBars(),
        specSubBassSeismicGraph(),

        // 5 Waveforms
        waveRibbonHorizonStack(),
        waveStereoTwinEnvelopes(),
        waveHarmonicPhaseLoop(),
        waveNeonPulseHeartline(),
        waveSymmetricFillAurora(),

        // 6 Oscilloscopes (Auralis Visual Engine, isBuiltInOscilloscope = false)
        oscPhosphorPersistXy(),
        oscHarmonicLissajous3D(),
        oscTriggeredDualTrace(),
        oscPolarVectorscope(),
        oscQuadBeamAnalyzer(),
        oscGraticuleBeamBurst()
    )

    private fun specDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        palette: AuralisColorPalette = AuralisColorPalette.AURORA,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.SPECTRUM_BARS,
        secondary: Set<VisualizationMainCategory> = emptySet(),
        tags: List<String> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.B_SPECTRUM,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.GEOMETRY_SPECTRUM,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.55f),
        primaryCategory = VisualizationMainCategory.SPECTRUM_FREQUENCY,
        secondaryCategories = secondary,
        searchTags = listOf("spectrum", "fft", "frequency") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5, circular = motif == VisualizationThumbnailMotif.SPECTRUM_RADIAL)
    )

    private fun waveDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        palette: AuralisColorPalette = AuralisColorPalette.ICE_BLUE,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.WAVEFORM_RIBBON,
        secondary: Set<VisualizationMainCategory> = emptySet(),
        tags: List<String> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.C_WAVEFORM,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.GEOMETRY_WAVE,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.68f),
        primaryCategory = VisualizationMainCategory.WAVEFORMS,
        secondaryCategories = secondary,
        searchTags = listOf("waveform", "pcm", "wave") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5)
    )

    private fun oscDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        palette: AuralisColorPalette = AuralisColorPalette.EMERALD,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.OSCILLOSCOPE_XY,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
        tags: List<String> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.A_OSCILLOSCOPE,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.GEOMETRY_WAVE,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.78f),
        isBuiltInOscilloscope = false,
        primaryCategory = VisualizationMainCategory.OSCILLOSCOPES,
        secondaryCategories = secondary,
        searchTags = listOf("oscilloscope", "scope", "trace", "phosphor") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM, VisualizationAudioRequirement.STEREO_CHANNELS),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 4, circular = motif == VisualizationThumbnailMotif.OSCILLOSCOPE_XY)
    )

    private fun specWaterfallSpectrogram() = shaderEntry(
        descriptor = specDesc(
            id = "spec_waterfall_spectrogram",
            name = "Scrolling Spectrogram",
            description = "Continuous scrolling time-vs-frequency thermal spectrogram illuminating harmonic trails.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.SPECTRUM_COLUMNS,
            secondary = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("spectrogram", "thermal", "waterfall")
        ),
        feedbackZoom = 1.0f,
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sp = sampleSpectrum(uv.x) * uParams0.y;
                float bandLine = exp(-abs(uv.y - (0.12 + fract(uTime * 0.15) * 0.75)) * 18.0);
                float wave = 0.5 + 0.5 * sin(uv.y * 28.0 - uTime * 3.2 + sp * 4.0);
                float lum = clamp(sp * (0.55 + bandLine * 0.7 + wave * 0.25), 0.0, 1.2);
                vec3 col = mix(uColBg, samplePalette(sp + uv.x * 0.25), clamp(lum, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun specRadialEqualizerSun() = geomEntry(
        descriptor = specDesc(
            id = "spec_radial_equalizer_sun",
            name = "Solar Flare Spectrum",
            description = "360-degree sunburst frequency bars radiating outward from an inner bass core.",
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.SPECTRUM_RADIAL,
            tags = listOf("sun", "radial", "flare")
        ),
        trailScale = 0.62f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val bars = (64 * config.density).roundToInt().coerceIn(32, 96)
        val thick = 0.008f * config.thickness
        val baseR = (0.24f + audio.bass * 0.08f * config.sensitivity) * config.scale
        val rot = animTimeSec * config.rotation * 0.25f
        for (i in 0 until bars) {
            val u = i / bars.toFloat()
            val band = audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity
            val a = rot + u * 2f * PI.toFloat()
            val rEnd = baseR + (0.04f + band * 0.45f) * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addCapsuleSegment(
                cos(a) * baseR / aspect, sin(a) * baseR,
                cos(a) * rEnd / aspect, sin(a) * rEnd,
                thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f
            )
        }
    }

    private fun specInvertedStalactites() = geomEntry(
        descriptor = specDesc(
            id = "spec_inverted_stalactites",
            name = "Mirror Cavern Columns",
            description = "Opposing ceiling and floor frequency columns reaching toward center in unison.",
            palette = AuralisColorPalette.VIOLET,
            motif = VisualizationThumbnailMotif.SPECTRUM_MIRRORED,
            tags = listOf("stalactites", "mirror", "columns")
        ),
        trailScale = 0.48f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val cols = (36 * config.density).roundToInt().coerceIn(18, 56)
        val step = 1.84f / cols
        val w = step * 0.65f
        for (i in 0 until cols) {
            val u = i / (cols - 1f)
            val x = -0.92f + i * step + step * 0.5f
            val lvl = (audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity * config.scale).coerceIn(0.03f, 0.85f)
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addQuadGradientY(x - w * 0.5f, x + w * 0.5f, -0.92f, -0.92f + lvl, rgbTmp[0] * 0.4f, rgbTmp[1] * 0.4f, rgbTmp[2] * 0.4f, 0.9f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f)
            geom.addQuadGradientY(x - w * 0.5f, x + w * 0.5f, 0.92f - lvl, 0.92f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f, rgbTmp[0] * 0.4f, rgbTmp[1] * 0.4f, rgbTmp[2] * 0.4f, 0.9f)
        }
    }

    private fun specDualChannelSplitBars() = geomEntry(
        descriptor = specDesc(
            id = "spec_dual_channel_split_bars",
            name = "Stereo Split Spectrum",
            description = "Opposing left-half and right-half spectrum banks colored cleanly by stereo balance.",
            palette = AuralisColorPalette.ICE_BLUE,
            secondary = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("stereo", "split", "dual")
        ),
        trailScale = 0.44f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val halfBars = 24
        val span = 0.88f
        val step = span / halfBars
        val w = step * 0.68f
        for (i in 0 until halfBars) {
            val u = i / (halfBars - 1f)
            val lvl = (audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity * config.scale).coerceIn(0.03f, 1.1f)
            val h = lvl * 0.72f
            val xR = 0.04f + i * step
            val xL = -0.04f - i * step
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addQuadGradientY(xR, xR + w, -0.58f, -0.58f + h, rgbTmp[0] * 0.3f, rgbTmp[1] * 0.3f, rgbTmp[2] * 0.3f, 0.9f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f)
            geom.addQuadGradientY(xL - w, xL, -0.58f, -0.58f + h, rgbTmp[1] * 0.3f, rgbTmp[2] * 0.3f, rgbTmp[0] * 0.3f, 0.9f, rgbTmp[1], rgbTmp[2], rgbTmp[0], 0.96f)
        }
    }

    private fun specHexagonSpectrumTiles() = shaderEntry(
        descriptor = specDesc(
            id = "spec_hexagon_spectrum_tiles",
            name = "Honeycomb Equalizer Grid",
            description = "Illuminated hexagonal equalizer cells pulsing across columns by octave amplitude.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.NEON,
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("honeycomb", "hexagon", "grid")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0) * (7.0 + uParams0.z * 4.0);
                vec2 r = vec2(1.0, 1.73205);
                vec2 h = r * 0.5;
                vec2 a = mod(uv, r) - h;
                vec2 b = mod(uv - h, r) - h;
                vec2 gv = (dot(a, a) < dot(b, b)) ? a : b;
                vec2 id = uv - gv;
                float hx = clamp((id.x / (7.0 * aspect)) + 0.5, 0.0, 1.0);
                float hy = clamp((id.y / 7.0) + 0.5, 0.0, 1.0);
                float sp = sampleSpectrum(hx) * uParams0.y;
                float activeCell = step(hy, 0.12 + sp * 0.85);
                float hexEdge = smoothstep(0.46, 0.38, max(abs(gv.x), dot(abs(gv), normalize(vec2(1.0, 1.73205)))));
                vec3 col = mix(uColBg, samplePalette(hx + hy * 0.25), activeCell * hexEdge * 0.92);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun specSpiralLogAnalyzer() = geomEntry(
        descriptor = specDesc(
            id = "spec_spiral_log_analyzer",
            name = "Archimedes Spiral FFT",
            description = "Full 128-band logarithmic spectrum coiled cleanly along an expanding spiral trajectory.",
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.SPECTRUM_RADIAL,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("spiral", "archimedes", "128-band")
        ),
        trailScale = 0.65f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = 96
        val thick = 0.008f * config.thickness
        val rot = animTimeSec * config.rotation * 0.35f
        for (i in 0 until n) {
            val u = i / n.toFloat()
            val band = audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity
            val a = rot + u * 4f * PI.toFloat()
            val r0 = (0.08f + u * 0.58f) * config.scale
            val r1 = r0 + (0.02f + band * 0.16f) * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(
                cos(a) * r0 / aspect, sin(a) * r0,
                cos(a) * r1 / aspect, sin(a) * r1,
                thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f
            )
        }
    }

    private fun specPeakHoldFireworks() = geomEntry(
        descriptor = specDesc(
            id = "spec_peak_hold_fireworks",
            name = "Floating Peak Caps",
            description = "Spectrum bars paired with glowing floating peak-hold beads lingering at transient maxima.",
            palette = AuralisColorPalette.CYBERPUNK,
            tags = listOf("peak", "hold", "caps")
        ),
        trailScale = 0.42f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val count = 32
        val span = 1.80f
        val step = span / count
        val barW = step * 0.62f
        for (i in 0 until count) {
            val u = i / (count - 1f)
            val idx = (u * 127f).toInt().coerceIn(0, 127)
            val v = (audio.logBands[idx] * config.sensitivity * config.scale).coerceIn(0.02f, 1.1f)
            val pk = (audio.logBandPeaks[idx] * config.sensitivity * config.scale).coerceIn(v, 1.18f)
            val x = -span * 0.5f + i * step + step * 0.5f
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addQuadGradientY(x - barW * 0.5f, x + barW * 0.5f, -0.68f, -0.68f + v * 1.15f,
                rgbTmp[0] * 0.25f, rgbTmp[1] * 0.25f, rgbTmp[2] * 0.25f, 0.85f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
            geom.addPoint(x, -0.68f + pk * 1.15f + 0.03f, 14f, 1f, 0.95f, 0.8f, 0.96f)
        }
    }

    private fun specSegmentedGlassEq() = shaderEntry(
        descriptor = specDesc(
            id = "spec_segmented_glass_eq",
            name = "Beveled Glass Equalizer",
            description = "Translucent beveled vertical glass equalizer strips catching bright specular rim highlights.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.ICE_BLUE,
            tags = listOf("glass", "bevel", "strips")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float cols = 20.0 + floor(uParams0.z * 10.0);
                float colX = floor(uv.x * cols) / cols;
                float fx = abs(fract(uv.x * cols) - 0.5);
                float sp = sampleSpectrum(colX) * uParams0.y;
                float yTop = 0.1 + sp * 0.78;
                float inBar = step(0.1, uv.y) * step(uv.y, yTop) * smoothstep(0.46, 0.38, fx);
                float rim = exp(-abs(uv.y - yTop) * 45.0) * step(fx, 0.42);
                vec3 col = mix(uColBg, samplePalette(colX) * (0.55 + 0.45 * (1.0 - fx * 2.0)), inBar * 0.82) + uColAccent * rim;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun specCircularCrownBars() = geomEntry(
        descriptor = specDesc(
            id = "spec_circular_crown_bars",
            name = "Symmetrical Crown Analyzer",
            description = "Opposing semi-circular equalizer arches forming a regal bilateral frequency crown.",
            palette = AuralisColorPalette.NEON,
            motif = VisualizationThumbnailMotif.SPECTRUM_RADIAL,
            tags = listOf("crown", "bilateral", "arch")
        ),
        trailScale = 0.56f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val half = 28
        val thick = 0.009f * config.thickness
        for (i in 0 until half) {
            val u = i / (half - 1f)
            val band = audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity
            val rIn = 0.30f * config.scale
            val rOut = (rIn + 0.04f + band * 0.44f) * config.scale
            val angR = (PI * 0.5 - u * PI).toFloat()
            val angL = (PI * 0.5 + u * PI).toFloat()
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addCapsuleSegment(cos(angR) * rIn / aspect, sin(angR) * rIn, cos(angR) * rOut / aspect, sin(angR) * rOut, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
            geom.addCapsuleSegment(cos(angL) * rIn / aspect, sin(angL) * rIn, cos(angL) * rOut / aspect, sin(angL) * rOut, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
        }
    }

    private fun specHarmonicCombFilter() = geomEntry(
        descriptor = specDesc(
            id = "spec_harmonic_comb_filter",
            name = "Filled Harmonic Contour",
            description = "Smooth filled frequency skyline tracing continuous spectral overtone contours cleanly.",
            palette = AuralisColorPalette.EMERALD,
            motif = VisualizationThumbnailMotif.SPECTRUM_MOUNTAIN,
            tags = listOf("contour", "skyline", "filled")
        ),
        trailScale = 0.46f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val pts = 64
        val step = 1.88f / (pts - 1)
        val baseY = -0.68f
        for (i in 0 until pts - 1) {
            val u0 = i / (pts - 1f); val u1 = (i + 1) / (pts - 1f)
            val h0 = audio.logBands[(u0 * 127f).toInt().coerceIn(0, 127)] * config.sensitivity * config.scale * 1.15f
            val h1 = audio.logBands[(u1 * 127f).toInt().coerceIn(0, 127)] * config.sensitivity * config.scale * 1.15f
            val x0 = -0.94f + i * step; val x1 = -0.94f + (i + 1) * step
            val y0 = (baseY + h0).coerceAtMost(0.92f)
            val y1 = (baseY + h1).coerceAtMost(0.92f)
            GlColorMath.samplePalette3(u0, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addTriangle(x0, baseY, rgbTmp[0] * 0.25f, rgbTmp[1] * 0.25f, rgbTmp[2] * 0.25f, 0.78f,
                x1, baseY, rgbTmp[0] * 0.25f, rgbTmp[1] * 0.25f, rgbTmp[2] * 0.25f, 0.78f,
                x1, y1, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
            geom.addTriangle(x0, baseY, rgbTmp[0] * 0.25f, rgbTmp[1] * 0.25f, rgbTmp[2] * 0.25f, 0.78f,
                x1, y1, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f,
                x0, y0, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
        }
    }

    private fun specPerspectiveRibbonBars() = geomEntry(
        descriptor = specDesc(
            id = "spec_perspective_ribbon_bars",
            name = "Slanted Neon EQ",
            description = "Dynamic diagonal slanted spectrum bars leaning smoothly into beat transients.",
            palette = AuralisColorPalette.CYBERPUNK,
            tags = listOf("slanted", "diagonal", "neon")
        ),
        trailScale = 0.50f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val count = 28
        val span = 1.62f
        val step = span / count
        val slant = 0.14f + audio.beatPulse * 0.08f
        val thick = 0.014f * config.thickness
        for (i in 0 until count) {
            val u = i / (count - 1f)
            val x = -span * 0.5f + i * step
            val h = (0.06f + audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity * config.scale * 1.15f)
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addCapsuleSegment(x, -0.58f, x + slant, -0.58f + h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
        }
    }

    private fun specSubBassSeismicGraph() = geomEntry(
        descriptor = specDesc(
            id = "spec_sub_bass_seismic_graph",
            name = "Sub-Bass Seismic Needles",
            description = "High-contrast seismic drum-style needles exploding across low-frequency spectrum peaks.",
            palette = AuralisColorPalette.EMBER,
            secondary = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("seismic", "sub-bass", "needles")
        ),
        trailScale = 0.72f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val cols = 48
        val thick = 0.0055f * config.thickness
        for (i in 0 until cols) {
            val u = i / (cols - 1f)
            val x = -0.92f + u * 1.84f
            val amp = (audio.logBands[(u * 48f).toInt().coerceIn(0, 127)] * config.sensitivity * 0.78f * config.scale).coerceIn(0.02f, 0.88f)
            val dir = if (i % 2 == 0) 1f else -1f
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(x, 0f, x, dir * amp, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
        }
    }

    // --- 5 WAVEFORMS ---
    private fun waveRibbonHorizonStack() = geomEntry(
        descriptor = waveDesc(
            id = "wave_ribbon_horizon_stack",
            name = "Perspective Wave Horizon",
            description = "Layered receding time-domain wave traces fanning toward depth perspective.",
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.WAVEFORM_LAYERED,
            secondary = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS),
            tags = listOf("stack", "horizon", "perspective")
        ),
        trailScale = 0.65f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val layers = 7
        val n = audio.waveformMono.size
        val thick = 0.0055f * config.thickness
        for (l in 0 until layers) {
            val uL = l / (layers - 1f)
            val yBase = -0.58f + uL * 0.95f
            val xScale = (1.84f * (1f - uL * 0.38f))
            GlColorMath.samplePalette3(uL, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            var px = -xScale * 0.5f; var py = yBase
            for (i in 0 until n step 4) {
                val u = i / (n - 1f)
                val x = -xScale * 0.5f + u * xScale
                val y = yBase + audio.waveformMono[i] * (0.28f * (1f - uL * 0.45f)) * config.sensitivity * config.scale
                if (i > 0) geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], (1f - uL * 0.5f))
                px = x; py = y
            }
        }
    }

    private fun waveStereoTwinEnvelopes() = geomEntry(
        descriptor = waveDesc(
            id = "wave_stereo_twin_envelopes",
            name = "Dual Stereo L/R Envelopes",
            description = "Upper Left-channel and lower Right-channel filled waveform mirrors glowing symmetrically.",
            palette = AuralisColorPalette.NEON,
            motif = VisualizationThumbnailMotif.WAVEFORM_LAYERED,
            secondary = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("stereo", "left", "right", "envelope")
        ),
        trailScale = 0.58f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = audio.waveformLeft.size
        val thick = 0.007f * config.thickness
        var px = -0.94f; var pyL = 0.34f; var pyR = -0.34f
        for (i in 0 until n step 2) {
            val u = i / (n - 1f)
            val x = -0.94f + u * 1.88f
            val yL = 0.34f + audio.waveformLeft[i] * 0.28f * config.sensitivity * config.scale
            val yR = -0.34f + audio.waveformRight[i] * 0.28f * config.sensitivity * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) {
                geom.addThickSegment(px, pyL, x, yL, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
                geom.addThickSegment(px, pyR, x, yR, thick, aspect, rgbTmp[1], rgbTmp[2], rgbTmp[0], 0.94f)
            }
            px = x; pyL = yL; pyR = yR
        }
    }

    private fun waveHarmonicPhaseLoop() = geomEntry(
        descriptor = waveDesc(
            id = "wave_harmonic_phase_loop",
            name = "Closed Harmonic Loop",
            description = "Seamless closed circular ribbon displaced smoothly around 360° by time-domain PCM samples.",
            palette = AuralisColorPalette.VIOLET,
            motif = VisualizationThumbnailMotif.WAVEFORM_CIRCULAR,
            tags = listOf("loop", "closed", "circular")
        ),
        trailScale = 0.72f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = audio.waveformMono.size
        val thick = 0.008f * config.thickness
        val rot = animTimeSec * 0.35f * config.rotation
        var px = 0f; var py = 0f; var fx = 0f; var fy = 0f
        for (i in 0 until n step 2) {
            val u = i / n.toFloat()
            val a = rot + u * 2f * PI.toFloat()
            val r = (0.48f + audio.waveformMono[i] * 0.26f * config.sensitivity) * config.scale
            val x = cos(a) * r / aspect
            val y = sin(a) * r
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i == 0) { fx = x; fy = y } else geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
            px = x; py = y
        }
        geom.addThickSegment(px, py, fx, fy, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
    }

    private fun waveNeonPulseHeartline() = shaderEntry(
        descriptor = waveDesc(
            id = "wave_neon_pulse_heartline",
            name = "EKG Phosphor Pulse Line",
            description = "Sharp luminous cathode-ray trace sweeping continuously across dual phosphor wave blooms.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.EMERALD,
            tags = listOf("ekg", "heartline", "cathode")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float w = sampleWaveMono(uv.x) * 0.28 * uParams0.y * uParams1.x;
                float scanHead = fract(uTime * 0.45);
                float trailMask = 0.35 + 0.65 * fract(scanHead - uv.x);
                float line = exp(-abs(uv.y - (0.5 + w)) / (0.006 * max(uParams2.z, 0.5)));
                vec3 col = mix(uColBg, samplePalette(uv.x), clamp(line * trailMask, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun waveSymmetricFillAurora() = shaderEntry(
        descriptor = waveDesc(
            id = "wave_symmetric_fill_aurora",
            name = "Symmetric Aurora Envelope",
            description = "Symmetrically mirrored glowing aura filling evenly around the instantaneous waveform.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.WAVEFORM_LAYERED,
            tags = listOf("symmetric", "aurora", "envelope")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float w = abs(sampleWaveMono(uv.x)) * 0.38 * uParams0.y * uParams1.x;
                float d = abs(uv.y - 0.5);
                float fill = smoothstep(w + 0.02, max(w - 0.02, 0.0), d);
                float edge = exp(-abs(d - w) * 32.0);
                vec3 col = mix(uColBg, samplePalette(uv.x + d), fill * 0.58) + uColAccent * edge * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    // --- 6 OSCILLOSCOPES (AURALIS_VISUAL_ENGINE) ---
    private fun oscPhosphorPersistXy() = geomEntry(
        descriptor = oscDesc(
            id = "osc_phosphor_persist_xy",
            name = "Deep Phosphor XY Vectorscope",
            description = "Long-persistence Left/Right Lissajous vectorscope tuned for rich spatial harmonics.",
            tags = listOf("vectorscope", "xy", "phosphor")
        ),
        trailScale = 0.90f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = audio.waveformLeft.size
        val thick = 0.0055f * config.thickness
        var px = 0f; var py = 0f
        for (i in 0 until n) {
            val l = audio.waveformLeft[i] * config.sensitivity * config.scale
            val r = audio.waveformRight[i] * config.sensitivity * config.scale
            val x = ((l - r) * 0.55f / aspect).coerceIn(-0.94f, 0.94f)
            val y = ((l + r) * 0.55f).coerceIn(-0.94f, 0.94f)
            GlColorMath.samplePalette3(i / n.toFloat(), 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.88f)
            px = x; py = y
        }
    }

    private fun oscHarmonicLissajous3D() = geomEntry(
        descriptor = oscDesc(
            id = "osc_harmonic_lissajous_3d",
            name = "3D Rotating Lissajous",
            description = "Three-axis phase-shifted L/R/Mid oscilloscope projected through 3D perspective rotation.",
            palette = AuralisColorPalette.ICE_BLUE,
            secondary = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS, VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("3d", "lissajous", "phase")
        ),
        trailScale = 0.82f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = audio.waveformLeft.size
        val rot = animTimeSec * 0.65f * (if (config.rotation == 0f) 0.5f else config.rotation)
        val cR = cos(rot); val sR = sin(rot)
        val thick = 0.006f * config.thickness
        var px = 0f; var py = 0f
        for (i in 0 until n step 2) {
            val l = audio.waveformLeft[i] * config.sensitivity * config.scale * 0.72f
            val r = audio.waveformRight[i] * config.sensitivity * config.scale * 0.72f
            val s = audio.waveformSide[i] * config.sensitivity * config.scale * 0.72f
            val rx = l * cR - s * sR
            val rz = l * sR + s * cR + 2.1f
            val sx = (rx / rz) * 2.1f / aspect
            val sy = (r / rz) * 2.1f
            GlColorMath.samplePalette3(i / n.toFloat(), 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) geom.addThickSegment(px, py, sx, sy, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            px = sx; py = sy
        }
    }

    private fun oscTriggeredDualTrace() = geomEntry(
        descriptor = oscDesc(
            id = "osc_triggered_dual_trace",
            name = "Zero-Cross Dual Beam Scope",
            description = "Zero-crossing stabilized Left and Right X-T scope beams over a faint calibrated graticule.",
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.OSCILLOSCOPE_XT,
            tags = listOf("triggered", "dual-beam", "graticule")
        ),
        trailScale = 0.65f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.006f * config.thickness
        // Subtle graticule lines
        for (g in -2..2) {
            val gy = g * 0.32f
            geom.addThickSegment(-0.94f, gy, 0.94f, gy, 0.002f, aspect, 0.3f, 0.6f, 0.5f, 0.22f)
        }
        val n = audio.waveformLeft.size
        var triggerIdx = 0
        for (i in 1 until n / 2) {
            if (audio.waveformMono[i - 1] < 0f && audio.waveformMono[i] >= 0f) {
                triggerIdx = i; break
            }
        }
        val count = n / 2
        var px = -0.92f; var pyL = 0.25f; var pyR = -0.25f
        for (i in 0 until count) {
            val u = i / (count - 1f)
            val idx = (triggerIdx + i).coerceIn(0, n - 1)
            val x = -0.92f + u * 1.84f
            val yL = 0.25f + audio.waveformLeft[idx] * 0.35f * config.sensitivity * config.scale
            val yR = -0.25f + audio.waveformRight[idx] * 0.35f * config.sensitivity * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) {
                geom.addThickSegment(px, pyL, x, yL, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
                geom.addThickSegment(px, pyR, x, yR, thick, aspect, rgbTmp[1], rgbTmp[2], rgbTmp[0], 0.94f)
            }
            px = x; pyL = yL; pyR = yR
        }
    }

    private fun oscPolarVectorscope() = geomEntry(
        descriptor = oscDesc(
            id = "osc_polar_vectorscope",
            name = "Polar Phase Vectorscope",
            description = "Polar-mapped time-domain stereo correlation scope spiraling around a zero-phase anchor.",
            palette = AuralisColorPalette.VIOLET,
            tags = listOf("polar", "phase", "vectorscope")
        ),
        trailScale = 0.80f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = audio.waveformMid.size
        val thick = 0.006f * config.thickness
        var px = 0f; var py = 0f
        for (i in 0 until n) {
            val u = i / n.toFloat()
            val mid = audio.waveformMid[i] * config.sensitivity
            val side = audio.waveformSide[i] * config.sensitivity
            val r = (0.36f + mid * 0.36f) * config.scale
            val ang = u * 2f * PI.toFloat() + side * 1.5f
            val x = cos(ang) * r / aspect
            val y = sin(ang) * r
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            px = x; py = y
        }
    }

    private fun oscQuadBeamAnalyzer() = geomEntry(
        descriptor = oscDesc(
            id = "osc_quad_beam_analyzer",
            name = "Quad-Trace Lab Scope",
            description = "Four simultaneous oscilloscope traces displaying Left, Right, Mid, and Side signals stacked cleanly.",
            palette = AuralisColorPalette.CYBERPUNK,
            motif = VisualizationThumbnailMotif.OSCILLOSCOPE_XT,
            tags = listOf("quad", "mid", "side", "lab")
        ),
        trailScale = 0.52f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val traces = arrayOf(audio.waveformLeft, audio.waveformRight, audio.waveformMid, audio.waveformSide)
        val offsets = floatArrayOf(0.56f, 0.19f, -0.19f, -0.56f)
        val thick = 0.005f * config.thickness
        for (t in 0 until 4) {
            val buf = traces[t]
            val y0 = offsets[t]
            GlColorMath.samplePalette3(t / 4f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            var px = -0.92f; var py = y0
            for (i in 0 until buf.size step 2) {
                val u = i / (buf.size - 1f)
                val x = -0.92f + u * 1.84f
                val y = y0 + buf[i] * 0.16f * config.sensitivity * config.scale
                if (i > 0) geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
                px = x; py = y
            }
        }
    }

    private fun oscGraticuleBeamBurst() = shaderEntry(
        descriptor = oscDesc(
            id = "osc_graticule_beam_burst",
            name = "CRT Phosphor Bloom Scope",
            description = "Authentic CRT phosphor X-T oscilloscope glow with radial beam halation and graticule tick marks.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.EMERALD,
            motif = VisualizationThumbnailMotif.OSCILLOSCOPE_XT,
            tags = listOf("crt", "phosphor", "halation")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float w = sampleWaveMono(uv.x) * 0.30 * uParams0.y * uParams1.x;
                float dist = abs(uv.y - (0.5 + w));
                float beam = exp(-dist / (0.005 * max(uParams2.z, 0.5)));
                float halo = exp(-dist * 16.0) * 0.35;
                float grat = exp(-min(abs(fract(uv.x * 10.0) - 0.5), abs(fract(uv.y * 8.0) - 0.5)) * 45.0) * 0.18;
                vec3 col = uColBg + uColPrimary * (halo + grat) + uColAccent * beam * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
