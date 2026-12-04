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
import com.auralis.audio.visualization.gl.GlColorMath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 11 new Kaleidoscope visualizations (+1 existing geom_symmetrical_patterns = 12 KALEIDOSCOPE total).
 */
object KaleidoscopeVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        stainedGlassCathedral(),
        hexMirrorPrism(),
        sacredLotusBloom(),
        pinwheelSpectrumSlices(),
        diamondFacetSpinner(),
        origamiFoldSymmetry(),
        crystalSnowFlurry(),
        hypnoticPolarMandala(),
        kaleidoFluidMirage(),
        celticKnotInterlace(),
        mirrorStarburstWheel()
    )

    private fun kaleidoDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.VIOLET,
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.E_GEOMETRIC,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_KALEIDOSCOPE,
        defaultConfig = VisualizationConfig(
            palette = palette,
            mirrorSymmetry = 0.75f,
            trailDecay = 0.70f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.KALEIDOSCOPE,
        secondaryCategories = secondary,
        searchTags = listOf("kaleidoscope", "mandala", "mirror", "symmetry") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_KALEIDOSCOPE, densityHint = 6, circular = true),
        customParameterDefs = customParams
    )

    private fun stainedGlassCathedral() = shaderEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_stained_glass_cathedral",
            name = "Rose Window Cathedral",
            description = "Twelve-fold stained-glass gothic rose window pulsing luminously with choral harmonics.",
            secondary = setOf(VisualizationMainCategory.ARCHITECTURE, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("rose window", "stained glass", "cathedral"),
            palette = AuralisColorPalette.CYBERPUNK,
            customParams = listOf(VisualizationSpecificParamDef("rose_petals", "Fold Petals", 6.0f, 16.0f, 12.0f))
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5) + uTime * 0.25 * uParams1.y;
                float folds = floor(uCustom0.x);
                float sector = abs(fract(ang * folds / 6.28318) - 0.5) * 2.0;
                float sens = uParams0.y;
                float sp = sampleSpectrum(fract(r + sector * 0.35)) * sens;
                float lead = exp(-abs(sector - 0.5) * 16.0) + exp(-abs(fract(r * 5.0) - 0.5) * 18.0);
                float glass = smoothstep(0.05, 0.9, sin(r * 14.0 - uTime + sector * 3.14159) * 0.5 + 0.5);
                vec3 col = mix(uColBg, samplePalette(r * 0.8 + sector * 0.4), glass * (0.55 + sp * 0.65) * exp(-r * 0.65));
                col *= (1.0 - clamp(lead * 0.55, 0.0, 0.7));
                col += uColAccent * exp(-r * 7.0) * (0.4 + uPulse.x * 0.6) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun hexMirrorPrism() = shaderEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_hex_mirror_prism",
            name = "Hexagonal Mirror Prism",
            description = "Tiled hexagonal kaleidoscopic mirror chamber refracting vibrant audio patterns.",
            tags = listOf("hexagon", "mirror", "prism"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5) + uTime * 0.3 * uParams1.y;
                float seg = 6.28318 / 6.0;
                a = abs(mod(a, seg) - seg * 0.5);
                vec2 kp = vec2(cos(a), sin(a)) * r;
                float sens = uParams0.y;
                float pat = sin(kp.x * 16.0 - uTime * 2.0) * cos(kp.y * 16.0 + uTime * 1.6);
                float sp = sampleSpectrum(fract(kp.x * 1.2)) * sens;
                vec3 col = mix(uColBg, samplePalette(pat * 0.5 + r), smoothstep(0.0, 0.9, abs(pat) + sp * 0.45));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun sacredLotusBloom() = shaderEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_sacred_lotus_bloom",
            name = "Sacred Lotus Mandala",
            description = "Layered multi-petal lotus petals blooming harmoniously outward with bass swells.",
            secondary = setOf(VisualizationMainCategory.DREAMSCAPES, VisualizationMainCategory.ORGANIC_CELLULAR),
            tags = listOf("lotus", "mandala", "petals"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float petals = 8.0 + floor(uParams2.x * 8.0);
                vec3 col = uColBg;
                for (int i = 0; i < 4; i++) {
                    float fi = float(i);
                    float rot = a + uTime * 0.25 * uParams1.y * ((i % 2 == 0) ? 1.0 : -1.0);
                    float sp = sampleSpectrum(fi * 0.22 + 0.05) * sens;
                    float shape = 0.14 + fi * 0.11 + 0.07 * abs(cos(rot * petals * 0.5)) * (0.7 + sp + uAudio.x * 0.4);
                    float edge = exp(-abs(r - shape) * 38.0);
                    col += samplePalette(fi * 0.24 + r * 0.3) * edge * (0.65 + uPulse.x * 0.45);
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun pinwheelSpectrumSlices() = geomEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_pinwheel_spectrum_slices",
            name = "Kaleido Spectrum Pinwheel",
            description = "Radial mirrored spectrum wedges spinning cleanly into a high-contrast optical pinwheel.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("pinwheel", "wedges", "radial"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        trailScale = 0.72f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val arms = (6 + (config.mirrorSymmetry * 6f).roundToInt()).coerceIn(4, 12)
        val rot = animTimeSec * config.rotation * 0.5f
        val thick = 0.006f * config.thickness
        for (arm in 0 until arms) {
            val baseA = rot + arm * (2f * PI.toFloat() / arms)
            for (b in 0 until 8) {
                val u = b / 8f
                val band = audio.logBands[b * 14] * config.sensitivity
                val r0 = (0.12f + u * 0.55f) * config.scale
                val r1 = r0 + (0.04f + band * 0.16f) * config.scale
                val da = (PI.toFloat() / arms) * 0.42f
                GlColorMath.samplePalette3(u + arm * 0.05f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                geom.addRingSegment(0f, 0f, r0, r1, baseA - da, baseA + da, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.9f)
                if (thick > 0f) {
                    geom.addThickSegment(
                        cos(baseA) * r0 / aspect, sin(baseA) * r0,
                        cos(baseA) * r1 / aspect, sin(baseA) * r1,
                        thick * 0.5f, aspect, 1f, 1f, 1f, 0.35f
                    )
                }
            }
        }
    }

    private fun diamondFacetSpinner() = shaderEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_diamond_facet_spinner",
            name = "Diamond Cut Refract",
            description = "Brillant-cut gemstone facets flashing rainbow dispersion peaks on treble transients.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("diamond", "gem", "refract"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5) + uTime * 0.35 * uParams1.y;
                float seg = 6.28318 / 8.0;
                float sA = abs(mod(a, seg) - seg * 0.5);
                vec2 q = vec2(cos(sA), sin(sA)) * r;
                float sens = uParams0.y;
                float facet = abs(sin(q.x * 12.0 + q.y * 8.0) * cos(q.x * 8.0 - q.y * 12.0));
                float glint = pow(facet, 3.0) * (0.6 + uAudio.z * 0.9 * sens + uPulse.y * 0.6);
                vec3 col = mix(uColBg, samplePalette(facet + r * 0.6), glint * exp(-r * 0.8));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun origamiFoldSymmetry() = shaderEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_origami_fold_symmetry",
            name = "Origami Kaleido Folds",
            description = "Crisp geometric paper-fold planes opening and closing rhythmically with bass beats.",
            tags = listOf("origami", "folds", "paper"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                for (int i = 0; i < 4; i++) {
                    p = abs(p) - vec2(0.18 + uAudio.x * 0.08 * sens);
                    p = rot2(uTime * 0.25 * uParams1.y + 0.52) * p;
                }
                float ridge = exp(-min(abs(p.x), abs(p.y)) * 24.0);
                vec3 col = mix(uColBg, samplePalette(length(p) * 1.4), 0.35 + ridge * 0.8) + uColAccent * ridge * uPulse.x * 0.4 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun crystalSnowFlurry() = shaderEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_crystal_snow_flurry",
            name = "Mirror Snow Crystal",
            description = "Rotating 6-axis winter crystal mandala with delicate audio-modulated lace ribs.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.FRACTALS),
            tags = listOf("snow", "crystal", "lace"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5) + uTime * 0.2 * uParams1.y;
                float seg = 6.28318 / 6.0;
                a = abs(mod(a, seg) - seg * 0.5);
                vec2 q = vec2(cos(a), sin(a)) * r;
                float sens = uParams0.y;
                float sp = sampleSpectrum(clamp(r * 1.2, 0.0, 1.0)) * sens;
                float ribs = exp(-abs(sin(q.x * 24.0) - q.y * 5.0) * 14.0) * exp(-r * 1.4);
                float axis = exp(-abs(q.y) * 45.0) * smoothstep(0.65, 0.0, r);
                vec3 col = mix(uColBg, samplePalette(r + sp * 0.3), (ribs + axis) * (0.65 + uPulse.x * 0.4));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun hypnoticPolarMandala() = shaderEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_hypnotic_polar_mandala",
            name = "Hypnotic Polar Bloom",
            description = "Concentric harmonic flower waves oscillating across counter-rotating mirror folds.",
            tags = listOf("hypnotic", "polar", "bloom"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float f1 = sin(r * 22.0 - uTime * 2.5 + cos(a * 6.0 + uTime) * (1.2 + uAudio.x * sens));
                float f2 = cos(r * 15.0 + uTime * 1.8 - sin(a * 10.0 - uTime) * 1.4);
                float m = smoothstep(0.1, 0.9, 0.5 + 0.25 * (f1 + f2));
                vec3 col = mix(uColBg, samplePalette(r * 0.9 + m * 0.35), m * (0.7 + uPulse.x * 0.3));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun kaleidoFluidMirage() = shaderEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_fluid_mirage",
            name = "Mirrored Fluid Mirage",
            description = "Eight-fold mirrored domain-warped liquid plasma swirling continuously around center.",
            secondary = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.ABSTRACT_ART),
            tags = listOf("mirage", "fluid", "mirror"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5) + uTime * 0.2 * uParams1.y;
                float seg = 6.28318 / 8.0;
                a = abs(mod(a, seg) - seg * 0.5);
                vec2 kp = vec2(cos(a), sin(a)) * r;
                float sens = uParams0.y;
                float flow = fbm2(kp * 4.2 + vec2(uTime * 0.35, uAudio.x * 0.4 * sens));
                vec3 col = mix(uColBg, samplePalette(flow + r * 0.5), smoothstep(0.2, 0.9, flow + 0.15));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun celticKnotInterlace() = geomEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_celtic_knot_interlace",
            name = "Harmonic Knotwork Lace",
            description = "Interwoven rose-curve geometric ribbons rotating around symmetric overtone nodes.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("celtic", "knot", "rose", "lace"),
            palette = AuralisColorPalette.EMERALD
        ),
        trailScale = 0.78f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val steps = (140 * toolkit.workloadScale).roundToInt().coerceIn(72, 200)
        val thick = 0.007f * config.thickness
        val rot = animTimeSec * config.rotation * 0.3f
        val k = 5f / 3f
        var px = 0f; var py = 0f
        for (i in 0..steps) {
            val u = i.toFloat() / steps
            val theta = u * 6f * PI.toFloat()
            val band = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
            val r = (0.52f + 0.24f * cos(k * theta) + band * 0.12f) * config.scale
            val x = cos(theta + rot) * r / aspect
            val y = sin(theta + rot) * r
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) {
                geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.9f)
            }
            px = x; py = y
        }
    }

    private fun mirrorStarburstWheel() = geomEntry(
        descriptor = kaleidoDesc(
            id = "kaleido_mirror_starburst_wheel",
            name = "Starburst Prism Wheel",
            description = "Counter-rotating crystalline starburst spokes pulsing dynamically with beat transients.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("starburst", "wheel", "spokes"),
            palette = AuralisColorPalette.NEON
        ),
        trailScale = 0.74f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val spokes = (16 * config.density).roundToInt().coerceIn(8, 28)
        val thick = 0.006f * config.thickness
        for (ring in 0..1) {
            val dir = if (ring == 0) 1f else -1f
            val baseRot = animTimeSec * config.rotation * 0.45f * dir
            for (s in 0 until spokes) {
                val u = s.toFloat() / spokes
                val band = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
                val a0 = baseRot + u * 2f * PI.toFloat()
                val rIn = (0.08f + ring * 0.18f) * config.scale
                val rOut = (rIn + 0.24f + band * 0.24f + audio.beatPulse * 0.08f) * config.scale
                GlColorMath.samplePalette3(u + ring * 0.4f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                geom.addThickSegment(
                    cos(a0) * rIn / aspect, sin(a0) * rIn,
                    cos(a0) * rOut / aspect, sin(a0) * rOut,
                    thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f
                )
            }
        }
    }
}
