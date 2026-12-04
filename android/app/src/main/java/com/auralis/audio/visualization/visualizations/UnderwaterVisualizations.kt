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
 * 10 brand-new Underwater visualizations (0 existing -> 10 UNDERWATER total).
 */
object UnderwaterVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        sunlitCausticMesh(),
        abyssalJellyfishPulse(),
        deepSeaSonarSweep(),
        risingBubbleColumns(),
        kelpForestCurrents(),
        bioluminescentTrench(),
        mantaRayWaveGlide(),
        tidalVortexWhirlpool(),
        hydrothermalVentPlume(),
        arcticIceShelfUnderside()
    )

    private fun uwDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.FLUID_LIQUID),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.ICE_BLUE
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.F_ABSTRACT,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.72f),
        primaryCategory = VisualizationMainCategory.UNDERWATER,
        secondaryCategories = secondary,
        searchTags = listOf("underwater", "ocean", "abyss", "caustics", "sonar") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.OCEAN_CAUSTICS, densityHint = 5)
    )

    private fun sunlitCausticMesh() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_sunlit_caustic_mesh",
            name = "Submerged Sunlight Caustics",
            description = "Refracted turquoise caustic webs shimmering smoothly over a deep sunlit seabed.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("caustics", "sunlight", "refraction"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (3.5 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                vec2 a = p + vec2(sin(uTime * 0.4 + p.y * 2.0), cos(uTime * 0.35 + p.x * 2.0)) * 0.35;
                float c1 = abs(sin(a.x * 3.0 + uTime * 0.8) + sin(a.y * 3.2 - uTime * 0.7));
                float c2 = abs(cos(a.x * 2.8 - uTime * 0.6) + cos(a.y * 3.4 + uTime * 0.5));
                float net = exp(-min(c1, c2) * 5.5);
                float sp = sampleSpectrum(vUv.x) * sens;
                vec3 col = mix(uColBg, samplePalette(vUv.y * 0.6 + net * 0.3), net * (0.65 + sp * 0.65 + uPulse.x * 0.25));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun abyssalJellyfishPulse() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_abyssal_jellyfish_pulse",
            name = "Abyssal Medusa Biolume",
            description = "Translucent glowing jellyfish bell contracting rhythmically to bass beats with trailing tentacles.",
            secondary = setOf(VisualizationMainCategory.ORGANIC_CELLULAR, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("jellyfish", "medusa", "bioluminescent"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float pulse = sin(uTime * 2.1 + uPulse.x * 1.4);
                vec2 bellCenter = vec2(0.0, 0.12 + pulse * 0.05);
                vec2 bp = p - bellCenter;
                float bell = exp(-abs(length(vec2(bp.x, bp.y * 1.4)) - 0.24) * 18.0) * smoothstep(-0.08, 0.05, bp.y);
                float tentacle = 0.0;
                for (int i = -2; i <= 2; i++) {
                    float fi = float(i);
                    float tx = fi * 0.055 + 0.04 * sin(p.y * 9.0 + uTime * 2.2 + fi);
                    float sp = sampleSpectrum(abs(fi) * 0.2 + 0.1) * sens;
                    tentacle += exp(-abs(bp.x - tx) * 42.0) * smoothstep(0.05, -0.55 - sp * 0.15, bp.y) * smoothstep(-0.65, -0.05, bp.y);
                }
                vec3 col = mix(uColBg, samplePalette(p.y + 0.5), clamp(bell + tentacle * 0.75, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun deepSeaSonarSweep() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_deep_sea_sonar_sweep",
            name = "Abyssal Sonar Ping",
            description = "Hydrographic acoustic radar sweep lighting up seabed spectral contacts with phosphor decay.",
            secondary = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("sonar", "ping", "hydrographic"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5);
                float sweep = fract((ang - uTime * 0.7) / 6.28318);
                float beam = smoothstep(0.75, 1.0, sweep);
                float rings = exp(-abs(fract(r * 5.0) - 0.5) * 28.0) * 0.4;
                float sp = sampleSpectrum(clamp(r * 1.1, 0.0, 1.0)) * uParams0.y;
                float ping = exp(-abs(r - fract(uTime * 0.35) * 0.8) * 22.0) * (0.4 + uPulse.x * 0.7);
                vec3 col = mix(uColBg, samplePalette(r), (beam * (0.45 + sp * 0.7) + rings + ping) * smoothstep(0.82, 0.78, r));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun risingBubbleColumns() = geomEntry(
        descriptor = uwDesc(
            id = "uw_rising_bubble_columns",
            name = "Effervescent Bubble Streams",
            description = "Buoyant shimmering underwater air bubbles spiraling upward faster on drum hits.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.PARTICLES),
            tags = listOf("bubbles", "rising", "stream"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.65f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val count = (90 * toolkit.workloadScale * config.particleCount.coerceIn(0.4f, 1.8f)).roundToInt().coerceIn(40, 180)
        for (i in 0 until count) {
            val fi = i.toFloat()
            val band = audio.logBands[i % 128] * config.sensitivity
            val baseX = -0.88f + ((i * 37) % 100) / 100f * 1.76f
            val x = baseX + sin(animTimeSec * 2.2f + fi) * 0.045f
            val rise = ((animTimeSec * (0.28f + (i % 5) * 0.09f) + fi * 0.13f) % 2f) - 1f
            GlColorMath.samplePalette3(fi / count, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addPoint(x, rise, (7f + band * 18f).coerceIn(5f, 28f), rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.85f)
        }
    }

    private fun kelpForestCurrents() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_kelp_forest_currents",
            name = "Kelp Canopy Sway",
            description = "Tall submarine kelp fronds undulating lazily across soft emerald underwater light shafts.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS),
            tags = listOf("kelp", "seaweed", "forest"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float rays = 0.35 * pow(max(0.0, sin(uv.x * 12.0 + uv.y * 3.0 + uTime * 0.3)), 3.0) * uv.y;
                vec3 col = mix(uColBg, uColSecondary * 0.45, rays);
                for (int i = 0; i < 7; i++) {
                    float fi = float(i);
                    float sp = sampleSpectrum(fi * 0.14 + 0.05) * sens;
                    float sway = sin(uv.y * 5.0 - uTime * (1.0 + fi * 0.1) + fi) * (0.04 + sp * 0.05);
                    float d = abs(uv.x - (0.1 + fi * 0.13 + sway));
                    float leaf = exp(-d * 30.0) * smoothstep(0.9, 0.15, uv.y);
                    col += samplePalette(fi * 0.15) * leaf * 0.65;
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun bioluminescentTrench() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_bioluminescent_trench",
            name = "Hadal Trench Biolume",
            description = "Deep ocean canyon glowing with neon cyan vents and drifting abyssal particles.",
            tags = listOf("trench", "hadal", "abyss"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float canyon = abs(uv.x - 0.5) * 1.4 - uv.y * 0.35 + fbm2(uv * 5.0) * 0.15;
                float wall = smoothstep(0.28, 0.34, canyon);
                float vent = exp(-abs(uv.x - 0.5) * 7.0) * exp(-uv.y * 2.5) * (0.5 + uAudio.x * 0.8 * sens);
                vec3 col = mix(uColBg + samplePalette(uv.y) * vent, uColBg * 0.3, wall);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun mantaRayWaveGlide() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_manta_ray_wave_glide",
            name = "Pelagic Wave Glide",
            description = "Graceful undulating pelagic wing contours swimming across frequency-tinted ocean depths.",
            secondary = setOf(VisualizationMainCategory.WAVEFORMS),
            tags = listOf("manta", "pelagic", "glide"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float wing = 0.5 + 0.16 * sin(uv.x * 6.28318 + uTime * 1.8) * exp(-abs(uv.x - 0.5) * 2.2) + sampleWaveMono(uv.x) * 0.12 * sens;
                float body = exp(-abs(uv.y - wing) * 22.0) * smoothstep(0.05, 0.25, uv.x) * smoothstep(0.95, 0.75, uv.x);
                vec3 col = mix(uColBg, samplePalette(uv.x), body * (0.75 + uPulse.x * 0.4));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun tidalVortexWhirlpool() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_tidal_vortex_whirlpool",
            name = "Maelstrom Tidal Vortex",
            description = "Rotating deep-water whirlpool drawing glowing foam ribbons toward center depth.",
            tags = listOf("whirlpool", "maelstrom", "vortex"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = max(length(p), 0.03);
                float a = atan(p.y, p.x + 1e-5) + 1.2 / (r + 0.15) * 0.5 - uTime * (1.1 + uParams1.y * 0.4);
                float foam = smoothstep(0.1, 0.9, 0.5 + 0.5 * sin(a * 5.0 - r * 12.0));
                float sp = sampleSpectrum(clamp(r, 0.0, 1.0)) * uParams0.y;
                vec3 col = mix(uColBg, samplePalette(r * 0.8 + foam * 0.25), foam * smoothstep(0.04, 0.3, r) * (0.55 + sp * 0.7));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun hydrothermalVentPlume() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_hydrothermal_vent_plume",
            name = "Thermal Sea Vent Plume",
            description = "Superheated deep-sea mineral plumes billowing upward through bioluminescent currents.",
            tags = listOf("vent", "hydrothermal", "plume"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float swirl = fbm2(vec2(uv.x * 4.0, uv.y * 4.5 - uTime * (0.9 + uAudio.x * 0.8 * sens)));
                float colMask = exp(-abs(uv.x - 0.5 + (swirl - 0.5) * 0.25) * 5.0);
                vec3 col = mix(uColBg, samplePalette(swirl + uv.y * 0.4), colMask * smoothstep(0.15, 0.9, swirl) * (0.65 + uAudio.x * 0.6 * sens));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun arcticIceShelfUnderside() = shaderEntry(
        descriptor = uwDesc(
            id = "uw_arctic_ice_shelf_underside",
            name = "Under-Ice Arctic Ceiling",
            description = "Inverted glowing glacial ice canopy refracting polar twilight above serene dark waters.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("arctic", "ice", "shelf"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float iceEdge = 0.62 - sampleSpectrum(uv.x) * 0.22 * sens - fbm2(vec2(uv.x * 6.0, uTime * 0.15)) * 0.14;
                float above = smoothstep(iceEdge - 0.02, iceEdge + 0.02, uv.y);
                float shimmer = exp(-abs(uv.y - iceEdge) * 24.0);
                vec3 col = mix(uColBg, samplePalette(uv.x * 0.5 + 0.2) * 0.72, above) + uColAccent * shimmer * (0.5 + uPulse.x * 0.5);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
