package com.auralis.audio.visualization.visualizations

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualizationAudioRequirement
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationPerfTier
import com.auralis.audio.domain.model.VisualizationRenderTech
import com.auralis.audio.domain.model.VisualizationSpecificParamDef
import com.auralis.audio.domain.model.VisualizationThumbnailMotif
import com.auralis.audio.domain.model.VisualizationThumbnailSpec
import com.auralis.audio.visualization.engine.AuralisVisualization
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * +15 ABSTRACT_ART (1 -> 16)
 */
object AbstractArtExpansionVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        absKandinskyImprovisation(),
        absWatercolorPigmentBloom(),
        absStainedGlassPrism(),
        absKineticBrushStrokes(),
        absOpArtMoireWaves(),
        absBauhausKineticBlocks(),
        absMarbleGoldKintsugi(),
        absChromaticPrismShards(),
        absCubistRhythmCollage(),
        absPointillistStippleField(),
        absNeonSilkFolds(),
        absInterferenceContourArt(),
        absSuprematistOrbit(),
        absPsychedelicLavaFolds(),
        absExpressionistLightArcs()
    )

    private fun artDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        palette: AuralisColorPalette = AuralisColorPalette.VIOLET,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.ABSTRACT_FLUID,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.FLUID_LIQUID),
        tags: List<String> = emptyList(),
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.F_ABSTRACT,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(
            palette = palette,
            trailDecay = 0.72f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.ABSTRACT_ART,
        secondaryCategories = secondary,
        searchTags = listOf("abstract", "art", "painterly", "generative") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5),
        customParameterDefs = customParams
    )

    private fun absKandinskyImprovisation() = hybridEntry(
        descriptor = artDesc(
            id = "abs_kandinsky_improvisation",
            name = "Kandinsky Acoustic Shapes",
            description = "Constructive floating orbs, intersecting musical vectors and arcs painted over an atmospheric wash.",
            tech = VisualizationRenderTech.OPENGL_ES_HYBRID,
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.GEOMETRIC_POLYGONS,
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("kandinsky", "modernist", "bauhaus", "shapes")
        ),
        backgroundFragmentBody = """
            void main() {
                vec2 p = vUv - 0.5;
                float n = fbm2(p * 3.2 + vec2(uTime * 0.08, -uTime * 0.05));
                vec3 col = mix(uColBg, samplePalette(n * 0.6), 0.25 + n * 0.35 + uAudio.x * 0.2);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    ) { viz, toolkit, audio, config, animTimeSec ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rgb = FloatArray(3)
        for (i in 0 until 7) {
            val band = audio.logBands[(i * 16).coerceIn(0, 127)] * config.sensitivity
            val ang = animTimeSec * (0.25f + i * 0.07f) * config.speed + i * 1.1f
            val cx = cos(ang) * (0.25f + i * 0.06f) / max(aspect, 0.5f)
            val cy = sin(ang * 0.8f + i) * (0.25f + i * 0.05f)
            val rad = (0.07f + band * 0.14f) * config.scale
            val thickness = 0.015f + band * 0.02f
            viz.samplePaletteColor(i / 7f, config, 0.65f + band * 0.55f, rgb)
            val segs = 28
            for (s in 0 until segs) {
                val a0 = s * (2f * PI.toFloat() / segs)
                val a1 = (s + 1) * (2f * PI.toFloat() / segs)
                geom.addRingSegment(cx, cy, rad, rad + thickness, a0, a1, aspect, rgb[0], rgb[1], rgb[2], 0.85f)
            }
            val lx = cos(ang + 1.57f) * 0.45f / max(aspect, 0.5f)
            val ly = sin(ang + 1.57f) * 0.45f
            geom.addLine(cx - lx * 0.5f, cy - ly * 0.5f, cx + lx * 0.5f, cy + ly * 0.5f, rgb[0], rgb[1], rgb[2], 0.7f)
        }
    }

    private fun absWatercolorPigmentBloom() = shaderEntry(
        descriptor = artDesc(
            id = "abs_watercolor_pigment_bloom",
            name = "Watercolor Pigment Bloom",
            description = "Soft bleeding FBM pigment plumes expanding gently with bass and melodic swells.",
            palette = AuralisColorPalette.AURORA,
            secondary = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("watercolor", "pigment", "bloom", "ink")
        ),
        feedbackZoom = 1.003f,
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (1.8 / max(uParams1.x, 0.4));
                vec2 q = vec2(fbm2(p + uTime * 0.12), fbm2(p + vec2(4.2, 1.7) - uTime * 0.1));
                float f = fbm2(p + q * (1.8 + uAudio.x * 1.4));
                float wash = smoothstep(0.25, 0.85, f + uAudio.y * 0.25);
                vec3 col = mix(uColBg, samplePalette(f * 1.1 + q.x * 0.4), wash * (0.8 + uPulse.x * 0.5));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun absStainedGlassPrism() = shaderEntry(
        descriptor = artDesc(
            id = "abs_stained_glass_prism",
            name = "Stained Glass Mosaic",
            description = "Luminous cathedral stained-glass facets glowing dynamically across the harmonic spectrum.",
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.ABSTRACT_LIGHT,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("stained-glass", "cathedral", "mosaic", "lead")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0) * (4.0 + uParams0.z * 3.0);
                vec2 n = floor(uv); vec2 f = fract(uv);
                float md = 8.0; float md2 = 8.0; vec2 cid = vec2(0.0);
                for (int j = -1; j <= 1; j++) {
                    for (int i = -1; i <= 1; i++) {
                        vec2 g = vec2(float(i), float(j));
                        vec2 o = 0.5 + 0.35 * sin(uTime * 0.35 * uParams0.x + 6.2831 * vec2(hash21(n + g), hash21(n + g + 9.2)));
                        vec2 r = g + o - f;
                        float d = dot(r, r);
                        if (d < md) { md2 = md; md = d; cid = n + g; } else if (d < md2) { md2 = d; }
                    }
                }
                float border = smoothstep(0.02, 0.08, sqrt(md2) - sqrt(md));
                float h = hash21(cid);
                float b = sampleSpectrum(h) * uParams0.y;
                vec3 col = mix(uColBg, samplePalette(h), (0.35 + b * 0.95) * border);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun absKineticBrushStrokes() = geomEntry(
        descriptor = artDesc(
            id = "abs_kinetic_brush_strokes",
            name = "Kinetic Ink Brushstrokes",
            description = "Expressive sweeping calligraphic ink arcs darting across the canvas on musical transients.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.WAVEFORM_RIBBON,
            secondary = setOf(VisualizationMainCategory.MOTION_TYPOGRAPHY),
            tags = listOf("ink", "brush", "calligraphy", "stroke")
        ),
        trailScale = 0.90f,
        lineWidthScale = 3.2f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val strokes = (8 + config.density * 8f).roundToInt().coerceIn(6, 18)
        for (i in 0 until strokes) {
            val band = audio.logBands[((i * 127) / strokes.coerceAtLeast(1)).coerceIn(0, 127)] * config.sensitivity
            val t = animTimeSec * (0.45f + (i % 4) * 0.12f) * config.speed + i * 0.77f
            val segs = 14
            viz.samplePaletteColor(i / strokes.toFloat(), config, 0.65f + band * 0.65f, rgb)
            var px = 0f; var py = 0f
            for (s in 0..segs) {
                val u = s / segs.toFloat()
                val ang = t + u * 2.2f + sin(t * 0.6f) * 0.8f
                val x = cos(ang + i) * (0.3f + u * 0.55f) * config.scale
                val y = sin(ang * 1.3f - i * 0.4f) * (0.25f + u * 0.5f + band * 0.25f) * config.scale
                if (s > 0) geom.addLine(px, py, x, y, rgb[0], rgb[1], rgb[2], (1f - u * 0.4f) * (0.5f + band * 0.5f))
                px = x; py = y
            }
        }
    }

    private fun absOpArtMoireWaves() = shaderEntry(
        descriptor = artDesc(
            id = "abs_op_art_moire_waves",
            name = "Op-Art Moiré Interference",
            description = "Hypnotic high-contrast optical Moiré wave patterns shifting cleanly with Left/Right phase.",
            palette = AuralisColorPalette.MONOCHROME,
            motif = VisualizationThumbnailMotif.MINIMAL_LINE,
            secondary = setOf(VisualizationMainCategory.MINIMAL_CLEAN, VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("op-art", "moire", "optical", "interference")
        ),
        useTrailFbo = false,
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                vec2 c1 = vec2(-0.22 - uAudio.w * 0.12, sin(uTime * 0.4) * 0.14);
                vec2 c2 = vec2( 0.22 + uAudio.w * 0.12, cos(uTime * 0.35) * 0.14);
                float freq = (24.0 + uParams0.z * 20.0) / max(uParams1.x, 0.4);
                float w1 = sin(length(p - c1) * freq - uTime * 2.4 * uParams0.x);
                float w2 = sin(length(p - c2) * freq - uTime * 2.4 * uParams0.x);
                float moire = smoothstep(0.1, 0.9, abs(w1 * w2));
                vec3 col = mix(uColBg, samplePalette(length(p) * 0.6), moire * (0.8 + uPulse.x * 0.4));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun absBauhausKineticBlocks() = geomEntry(
        descriptor = artDesc(
            id = "abs_bauhaus_kinetic_blocks",
            name = "Bauhaus Kinetic Composition",
            description = "Balanced modernist triangles, bars and concentric discs gliding smoothly in musical counterpoint.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.GEOMETRIC_POLYGONS,
            secondary = setOf(VisualizationMainCategory.ARCHITECTURE, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("bauhaus", "modern", "blocks", "composition")
        ),
        additive = false,
        lineWidthScale = 1.5f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        for (i in 0 until 8) {
            val band = audio.logBands[(i * 16).coerceIn(0, 127)] * config.sensitivity
            val x = -0.78f + i * 0.22f
            val h = 0.22f + band * 0.65f
            val y = sin(animTimeSec * 0.8f * config.speed + i * 0.7f) * 0.22f
            viz.samplePaletteColor(i / 8f, config, 0.7f + band * 0.4f, rgb)
            geom.addQuadGradientY(
                x - 0.06f, x + 0.06f, y - h * 0.5f, y + h * 0.5f,
                rgb[0] * 0.7f, rgb[1] * 0.7f, rgb[2] * 0.7f, 0.75f,
                rgb[0], rgb[1], rgb[2], 0.82f
            )
            if (i % 2 == 0) {
                val r = 0.09f + band * 0.08f
                val segs = 24
                for (s in 0 until segs) {
                    val a0 = s * (2f * PI.toFloat() / segs)
                    val a1 = (s + 1) * (2f * PI.toFloat() / segs)
                    geom.addRingSegment(x, -y * 0.8f, r, r + 0.015f, a0, a1, aspect, rgb[0], rgb[1], rgb[2], 0.9f)
                }
            }
        }
    }

    private fun absMarbleGoldKintsugi() = shaderEntry(
        descriptor = artDesc(
            id = "abs_marble_gold_kintsugi",
            name = "Gold Kintsugi Veins",
            description = "Dark swirling stone veined with glowing metallic harmonic seams flaring on every beat.",
            palette = AuralisColorPalette.EMBER,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("kintsugi", "gold", "marble", "veins")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (2.4 / max(uParams1.x, 0.4));
                float w = fbm2(p + vec2(uTime * 0.07, -uTime * 0.04));
                float vein1 = abs(sin((p.x + p.y * 0.7 + w * 2.8) * 3.5));
                float vein2 = abs(cos((p.x * 0.6 - p.y + w * 2.2) * 3.0));
                float crack = exp(-min(vein1, vein2) * 26.0) * (0.7 + uPulse.x * 1.1);
                float stone = 0.08 + w * 0.18;
                vec3 gold = mix(uColBg, samplePalette(w * 0.4), crack + stone * 0.4);
                fragColor = vec4(clamp(gold * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun absChromaticPrismShards() = shaderEntry(
        descriptor = artDesc(
            id = "abs_chromatic_prism_shards",
            name = "Chromatic Prism Facets",
            description = "Translucent overlapping triangular planes refracting spectral color bands across space.",
            palette = AuralisColorPalette.NEON,
            motif = VisualizationThumbnailMotif.ABSTRACT_LIGHT,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("prism", "chromatic", "shards", "refraction")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                vec3 accum = vec3(0.0);
                for (int i = 0; i < 6; i++) {
                    float fi = float(i);
                    float a = uTime * (0.25 + fi * 0.07) * uParams0.x + fi * 1.05;
                    vec2 q = vec2(p.x * cos(a) - p.y * sin(a), p.x * sin(a) + p.y * cos(a));
                    float band = sampleSpectrum(fi / 5.0) * uParams0.y;
                    float plane = smoothstep(0.35 + band * 0.25, 0.0, abs(q.x + q.y * 0.6) - 0.04);
                    accum += samplePalette(fi / 6.0) * plane * 0.45;
                }
                fragColor = vec4(clamp((uColBg * 0.25 + accum) * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun absCubistRhythmCollage() = geomEntry(
        descriptor = artDesc(
            id = "abs_cubist_rhythm_collage",
            name = "Cubist Rhythm Collage",
            description = "Intersecting translucent angular planes shifting in harmonic stereo polyrhythms.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            palette = AuralisColorPalette.CYBERPUNK,
            motif = VisualizationThumbnailMotif.GEOMETRIC_POLYGONS,
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("cubist", "collage", "angular", "planes")
        ),
        additive = true,
        lineWidthScale = 1.4f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val count = (10 + config.density * 8f).roundToInt().coerceIn(8, 22)
        for (i in 0 until count) {
            val band = audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * config.sensitivity
            val cx = sin(i * 1.7f + animTimeSec * 0.35f) * 0.65f
            val cy = cos(i * 2.3f - animTimeSec * 0.28f) * 0.58f
            val sz = (0.14f + band * 0.22f) * config.scale
            val a = animTimeSec * 0.3f + i * 0.55f
            val x1 = cx + cos(a) * sz; val y1 = cy + sin(a) * sz
            val x2 = cx + cos(a + 2.1f) * sz; val y2 = cy + sin(a + 2.1f) * sz
            val x3 = cx + cos(a + 4.1f) * sz; val y3 = cy + sin(a + 4.1f) * sz
            viz.samplePaletteColor(i / count.toFloat(), config, 0.45f + band * 0.7f, rgb)
            geom.addTriangle(x1, y1, rgb[0], rgb[1], rgb[2], 0.32f, x2, y2, rgb[0], rgb[1], rgb[2], 0.32f, x3, y3, rgb[0], rgb[1], rgb[2], 0.32f)
            geom.addLine(x1, y1, x2, y2, rgb[0], rgb[1], rgb[2], 0.65f)
            geom.addLine(x2, y2, x3, y3, rgb[0], rgb[1], rgb[2], 0.65f)
        }
    }

    private fun absPointillistStippleField() = geomEntry(
        descriptor = artDesc(
            id = "abs_pointillist_stipple_field",
            name = "Pointillist Color Field",
            description = "Shimmering painterly tapestry of luminous stippled dots undulating to spectrum waves.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.PARTICLE_SWARM,
            secondary = setOf(VisualizationMainCategory.PARTICLES),
            tags = listOf("pointillism", "stipple", "dots", "tapestry")
        )
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val cols = 16; val rows = 10
        for (x in 0 until cols) {
            for (y in 0 until rows) {
                val u = x / (cols - 1f); val v = y / (rows - 1f)
                val band = audio.logBands[(((x * 2 + y) % 32) * 4).coerceIn(0, 127)] * config.sensitivity
                val px = (u * 1.75f - 0.875f) + sin(animTimeSec * 1.2f + y * 0.6f) * 0.03f
                val py = (v * 1.65f - 0.825f) + cos(animTimeSec * 1.1f + x * 0.5f) * 0.03f
                viz.samplePaletteColor(u * 0.6f + v * 0.4f, config, 0.4f + band * 0.85f, rgb)
                geom.addPoint(px, py, 5f + band * 14f, rgb[0], rgb[1], rgb[2], 0.45f + band * 0.55f)
            }
        }
    }

    private fun absNeonSilkFolds() = shaderEntry(
        descriptor = artDesc(
            id = "abs_neon_silk_folds",
            name = "Iridescent Silk Folds",
            description = "Draped metallic silk waves catching luminous audio-reactive rim highlights.",
            palette = AuralisColorPalette.VIOLET,
            secondary = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("silk", "drape", "folds", "iridescent")
        ),
        fragmentBody = """
            void main() {
                vec2 p = vUv * 2.0 - 1.0;
                float fold = 0.0;
                for (int i = 0; i < 4; i++) {
                    float fi = float(i) + 1.0;
                    fold += sin(p.x * fi * 2.2 + sin(p.y * 2.0 + uTime * 0.6 * fi) * (1.2 + uAudio.y)) / fi;
                }
                float rim = pow(clamp(abs(cos(fold * 3.14159)), 0.0, 1.0), 4.0);
                vec3 col = mix(uColBg, samplePalette(fold * 0.25), 0.35 + rim * (0.85 + uPulse.x * 0.5));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun absInterferenceContourArt() = shaderEntry(
        descriptor = artDesc(
            id = "abs_interference_contour_art",
            name = "Topographic Color Contours",
            description = "Layered painterly isoline bands undulating smoothly like animated contour silkscreens.",
            palette = AuralisColorPalette.EMERALD,
            motif = VisualizationThumbnailMotif.ABSTRACT_WAVES,
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS),
            tags = listOf("topographic", "contours", "isolines", "silkscreen")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (2.6 / max(uParams1.x, 0.4));
                float n = fbm2(p + vec2(uTime * 0.1 * uParams0.x, 0.0)) + uAudio.x * 0.22;
                float levels = 7.0 + uParams0.z * 7.0;
                float bands = fract(n * levels);
                float line = exp(-abs(bands - 0.5) * 14.0);
                vec3 col = mix(uColBg, samplePalette(floor(n * levels) / levels), 0.22 + line * 0.95);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun absSuprematistOrbit() = geomEntry(
        descriptor = artDesc(
            id = "abs_suprematist_orbit",
            name = "Suprematist Orbit Geometry",
            description = "Dynamic diagonal wedges, crosses and spheres balanced in clean rhythmic equilibrium.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.GEOMETRIC_POLYGONS,
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("suprematist", "malevich", "diagonal", "wedges")
        ),
        additive = false,
        lineWidthScale = 1.8f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rot = animTimeSec * 0.22f * config.speed + 0.55f
        val cr = cos(rot); val sr = sin(rot)
        for (i in 0 until 6) {
            val band = audio.logBands[(i * 20).coerceIn(0, 127)] * config.sensitivity
            val d = -0.55f + i * 0.22f
            val len = 0.35f + band * 0.45f
            val thick = 0.035f + band * 0.03f
            val cx = d * cr; val cy = d * sr
            viz.samplePaletteColor(i / 6f, config, 0.7f + band * 0.5f, rgb)
            val ux = -sr * len; val uy = cr * len
            val nx = cr * thick; val ny = sr * thick
            geom.addTriangle(cx - ux - nx, cy - uy - ny, rgb[0], rgb[1], rgb[2], 0.8f, cx + ux - nx, cy + uy - ny, rgb[0], rgb[1], rgb[2], 0.8f, cx + ux + nx, cy + uy + ny, rgb[0], rgb[1], rgb[2], 0.8f)
            geom.addTriangle(cx - ux - nx, cy - uy - ny, rgb[0], rgb[1], rgb[2], 0.8f, cx + ux + nx, cy + uy + ny, rgb[0], rgb[1], rgb[2], 0.8f, cx - ux + nx, cy - uy + ny, rgb[0], rgb[1], rgb[2], 0.8f)
        }
        viz.samplePaletteColor(0.85f, config, 1.0f + audio.beatPulse * 0.5f, rgb)
        val rRing = 0.16f + audio.bass * 0.1f
        val segs = 32
        for (s in 0 until segs) {
            val a0 = s * (2f * PI.toFloat() / segs)
            val a1 = (s + 1) * (2f * PI.toFloat() / segs)
            geom.addRingSegment(0.28f * cr, 0.28f * sr, rRing, rRing + 0.025f, a0, a1, aspect, rgb[0], rgb[1], rgb[2], 0.92f)
        }
    }

    private fun absPsychedelicLavaFolds() = shaderEntry(
        descriptor = artDesc(
            id = "abs_psychedelic_lava_folds",
            name = "Oil Projector Light Blobs",
            description = "Classic liquid-light projector blobs merging and glowing with chromatic boundary halos.",
            palette = AuralisColorPalette.NEON,
            secondary = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.RETRO_VINTAGE),
            tags = listOf("oil-light", "psychedelic", "blobs", "lava")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (1.8 / max(uParams1.x, 0.4));
                float field = 0.0;
                for (int i = 0; i < 6; i++) {
                    float fi = float(i);
                    float a = uTime * (0.38 + fi * 0.08) * uParams0.x + fi * 1.047;
                    vec2 c = vec2(cos(a) * 0.55, sin(a * 1.3 + fi) * 0.42);
                    float rad = 0.18 + sampleSpectrum(fi / 5.0) * 0.14 * uParams0.y;
                    field += (rad * rad) / max(dot(p - c, p - c), 0.015);
                }
                float rim = exp(-abs(field - 1.8) * 3.5);
                float body = smoothstep(1.3, 2.4, field);
                vec3 col = mix(uColBg, samplePalette(field * 0.18), body * 0.65 + rim * (0.85 + uPulse.x * 0.5));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun absExpressionistLightArcs() = hybridEntry(
        descriptor = artDesc(
            id = "abs_expressionist_light_arcs",
            name = "Expressionist Light Arcs",
            description = "Radiant painterly aura fields paired with sweeping glowing harmonic ribbon arcs.",
            tech = VisualizationRenderTech.OPENGL_ES_HYBRID,
            palette = AuralisColorPalette.VIOLET,
            motif = VisualizationThumbnailMotif.ABSTRACT_LIGHT,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("expressionist", "arcs", "ribbons", "aura")
        ),
        backgroundFragmentBody = """
            void main() {
                vec2 p = vUv - 0.5;
                float glow = exp(-dot(p, p) * 3.2) * (0.45 + uAudio.x * 0.45);
                float w = sin(p.x * 4.0 + uTime * 0.5) * cos(p.y * 3.5 - uTime * 0.4);
                vec3 col = mix(uColBg, samplePalette(w * 0.3), glow + max(w, 0.0) * 0.3);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    ) { viz, toolkit, audio, config, animTimeSec ->
        val geom = toolkit.geometry
        val rgb = FloatArray(3)
        for (arc in 0 until 8) {
            val band = audio.logBands[(arc * 16).coerceIn(0, 127)] * config.sensitivity
            val rad = (0.18f + arc * 0.085f) * config.scale
            val startA = animTimeSec * (0.4f + arc * 0.1f) * config.speed + arc
            val sweep = 1.4f + band * 2.2f
            val steps = 20
            viz.samplePaletteColor(arc / 8f, config, 0.7f + band * 0.6f, rgb)
            var px = 0f; var py = 0f
            for (s in 0..steps) {
                val a = startA + (s / steps.toFloat()) * sweep
                val x = cos(a) * rad; val y = sin(a) * rad * 0.75f
                if (s > 0) geom.addLine(px, py, x, y, rgb[0], rgb[1], rgb[2], 0.85f)
                px = x; py = y
            }
        }
    }
}
