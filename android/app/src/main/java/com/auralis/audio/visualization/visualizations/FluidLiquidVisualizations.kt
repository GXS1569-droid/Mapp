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

/**
 * 14 new Fluid & Liquid visualizations (+2 existing abs_fluid_color_fields, abs_flowing_ribbons = 16 FLUID_LIQUID total).
 */
object FluidLiquidVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        ferrofluidSpikes(),
        chromeMercuryPool(),
        iridescentSoapFilm(),
        lavaMagmaConvection(),
        marbleInkVortex(),
        oilSlickSpectrum(),
        liquidCrystalWaves(),
        rippledPondHarmonics(),
        velvetSilkCurrents(),
        viscosityShearStreaks(),
        moltenGoldFlow(),
        mercuryDropletCluster(),
        thermoFluidPlumes(),
        neonInkDiffusion()
    )

    private fun fluidDesc(
        id: String,
        name: String,
        description: String,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.ABSTRACT_ART),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.AURORA,
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.F_ABSTRACT,
        description = description,
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(
            palette = palette,
            trailDecay = 0.74f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.FLUID_LIQUID,
        secondaryCategories = secondary,
        searchTags = listOf("fluid", "liquid", "flow", "warp") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.ABSTRACT_FLUID, densityHint = 5),
        customParameterDefs = customParams
    )

    private fun ferrofluidSpikes() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_ferrofluid_spikes",
            name = "Ferrofluid Magnetic Spikes",
            description = "Metallic dark magnetic fluid erupting into radial harmonic spikes synced to sub-bass.",
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("ferrofluid", "magnetic", "spikes", "metallic"),
            palette = AuralisColorPalette.ICE_BLUE,
            customParams = listOf(VisualizationSpecificParamDef("spike_freq", "Magnetic Lobes", 6.0f, 24.0f, 14.0f))
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                p = rot2(uTime * 0.25 * uParams1.y) * p;
                float sens = uParams0.y;
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5);
                float sp = sampleSpectrum(fract(abs(ang) / 3.14159)) * sens;
                float lobes = floor(uCustom0.x);
                float spike = 0.24 + 0.14 * abs(sin(ang * lobes + uTime * 2.1)) * (0.4 + uAudio.x * 1.1 * sens) + sp * 0.15;
                float body = smoothstep(spike + 0.025, spike - 0.025, r);
                float specEdge = exp(-abs(r - spike) * 42.0) * (0.65 + uPulse.x * 0.7);
                vec3 metal = mix(uColBg * 0.5, samplePalette(ang * 0.2 + r), 0.25 + 0.65 * pow(max(0.0, 1.0 - r / max(spike, 0.05)), 1.5));
                vec3 col = mix(uColBg, metal, body) + uColAccent * specEdge * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun chromeMercuryPool() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_chrome_mercury_pool",
            name = "Chrome Mercury Pool",
            description = "Reflective liquid metal surface rippling outward from audio transients and finger touches.",
            secondary = setOf(VisualizationMainCategory.ABSTRACT_ART, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("chrome", "mercury", "metal", "ripples"),
            palette = AuralisColorPalette.MONOCHROME
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (2.6 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                vec2 tp = touchCenteredAspect() * (2.6 / max(uParams1.x, 0.4));
                float dTouch = length(p - tp);
                float h = sin(length(p) * 9.0 - uTime * 3.0 - uAudio.x * 4.0 * sens);
                h += 0.6 * cos(p.x * 5.2 + p.y * 4.7 + uTime * 1.8 + uAudio.y * 2.5 * sens);
                h += sin(dTouch * 14.0 - uTime * 5.0) * exp(-dTouch * 1.4) * uTouch.z * 1.5;
                vec2 grad = vec2(dFdx(h), dFdy(h)) * 18.0;
                float spec = pow(clamp(dot(normalize(vec3(grad, 0.35)), normalize(vec3(0.4, 0.6, 0.7))), 0.0, 1.0), 6.0);
                vec3 col = mix(uColBg, samplePalette(0.5 + h * 0.2), 0.35 + spec * 0.85) + uColAccent * spec * 0.45 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun iridescentSoapFilm() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_iridescent_soap_film",
            name = "Iridescent Thin-Film Swirl",
            description = "Thin-film interference bands shifting spectral hues dynamically across fluid curls.",
            tags = listOf("iridescent", "soap", "film", "rainbow"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (2.0 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                vec2 q = vec2(fbm2(p + uTime * 0.25), fbm2(p * 1.3 - uTime * 0.2 + vec2(3.1, 1.7)));
                float film = fbm2(p * (1.5 + uParams0.z * 0.5) + q * (1.8 + uAudio.x * 0.9 * sens));
                float sp = sampleSpectrum(fract(film)) * sens;
                vec3 irid = hsv2rgb(vec3(fract(film * 2.2 + uTime * 0.1 * uParams1.w + sp * 0.25), 0.78, 0.95));
                vec3 pal = mix(samplePalette(film), irid, 0.55);
                vec3 col = mix(uColBg, pal, smoothstep(0.18, 0.88, film + 0.18));
                col += uColAccent * pow(film, 3.0) * uPulse.x * 0.4 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun lavaMagmaConvection() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_lava_magma_convection",
            name = "Magma Convection Core",
            description = "Slow-boiling molten basalt fissures glowing brighter as bass energy intensifies.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("lava", "magma", "volcanic"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (2.2 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                float n1 = fbm2(p + vec2(0.0, -uTime * 0.22));
                float n2 = fbm2(p * 2.2 + vec2(n1 * 1.4, -uTime * 0.35));
                float crack = exp(-abs(n1 - n2) * 14.0);
                float heat = clamp(crack * (0.65 + uAudio.x * 0.9 * sens + uPulse.x * 0.5), 0.0, 1.4);
                vec3 col = mix(uColBg * 0.7, samplePalette(heat * 0.7), clamp(heat * 0.85, 0.0, 1.0));
                col += uColAccent * pow(heat, 2.0) * 0.55 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun marbleInkVortex() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_marble_ink_vortex",
            name = "Ebru Marble Ink Vortex",
            description = "Swirling marbled pigment ribbons twisted around touch coordinates and stereo motion.",
            tags = listOf("marble", "ink", "ebru", "vortex"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                vec2 tp = touchCenteredAspect() / max(uParams1.x, 0.4);
                float r = length(p - tp * uTouch.z);
                float sens = uParams0.y;
                p = rot2(exp(-r * 1.8) * (1.2 + uAudio.x * 1.4 * sens) * uParams1.y) * p;
                vec2 w = p;
                for (int i = 0; i < 4; i++) {
                    w += 0.22 * vec2(sin(w.y * 3.1 + uTime * 0.6 + float(i)), cos(w.x * 2.9 - uTime * 0.5));
                }
                float vein = 0.5 + 0.5 * sin(w.x * 5.0 + w.y * 4.0);
                vec3 col = mix(uColBg, samplePalette(vein + uAudio.y * 0.2 * sens), smoothstep(0.1, 0.9, vein));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun oilSlickSpectrum() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_oil_slick_spectrum",
            name = "Prism Oil Slick",
            description = "High-gloss liquid film contoured directly by logarithmic spectrum peaks.",
            tags = listOf("oil", "slick", "prism", "gloss"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float sp = sampleSpectrum(uv.x) * sens;
                float wv = fbm2(uv * (3.0 + uParams0.z * 2.0) + vec2(uTime * 0.18, sp * 0.55));
                float contours = exp(-abs(fract(wv * 6.0 + sp) - 0.5) * 10.0);
                vec3 col = mix(uColBg, samplePalette(wv * 1.4 + sp * 0.4), 0.35 + contours * 0.75);
                col += uColAccent * contours * uPulse.x * 0.45 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun liquidCrystalWaves() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_liquid_crystal_waves",
            name = "Nematic Liquid Crystal",
            description = "Schlieren nematic crystal disclinations bending light intensity with midrange audio.",
            secondary = setOf(VisualizationMainCategory.ORGANIC_CELLULAR, VisualizationMainCategory.KALEIDOSCOPE),
            tags = listOf("crystal", "nematic", "lcd"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (2.5 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                float theta = 0.0;
                for (int i = 0; i < 4; i++) {
                    float fi = float(i);
                    vec2 q = p - vec2(sin(uTime * 0.4 + fi * 1.7), cos(uTime * 0.35 - fi * 1.3)) * 0.7;
                    float charge = (i % 2 == 0) ? 1.0 : -1.0;
                    theta += charge * atan(q.y, q.x + 1e-5) * (0.8 + sampleSpectrum(fi * 0.25) * 0.4 * sens);
                }
                float crossBrush = pow(abs(sin(2.0 * theta + uTime * 0.6)), 1.5);
                vec3 col = mix(uColBg, samplePalette(fract(theta * 0.318)), crossBrush * (0.7 + uAudio.y * 0.4 * sens));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun rippledPondHarmonics() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_rippled_pond_harmonics",
            name = "Harmonic Rain Pond",
            description = "Concentric overlapping water ring ripples spawned across stereo positions by drum onsets.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.UNDERWATER),
            tags = listOf("pond", "ripples", "rain", "water"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float sum = 0.0;
                for (int i = 0; i < 5; i++) {
                    float fi = float(i);
                    float phase = fract(uTime * 0.35 + fi * 0.2);
                    vec2 center = vec2(sin(fi * 4.2 + floor(uTime * 0.35 + fi * 0.2)) * 0.55, cos(fi * 2.9) * 0.35);
                    if (i == 0) center = mix(center, touchCenteredAspect() / max(uParams1.x, 0.4), uTouch.z);
                    float d = length(p - center);
                    float ring = exp(-abs(d - phase * 0.9) * 26.0) * (1.0 - phase);
                    sum += ring * (0.5 + sampleSpectrum(fi * 0.2 + 0.05) * sens);
                }
                vec3 col = mix(uColBg, samplePalette(sum * 0.6), clamp(sum, 0.0, 1.0)) + uColAccent * pow(sum, 2.0) * 0.5 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun velvetSilkCurrents() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_velvet_silk_currents",
            name = "Velvet Silk Currents",
            description = "Soft folded satin folds undulating smoothly across horizontal time-domain wave envelopes.",
            secondary = setOf(VisualizationMainCategory.DREAMSCAPES, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("silk", "velvet", "satin", "folds"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float w = sampleWaveMono(uv.x) * 0.16 * sens;
                float f1 = sin(uv.x * 5.0 + uTime * 0.7 + uv.y * 3.0 + w * 4.0);
                float f2 = cos(uv.y * 4.0 - uTime * 0.5 + f1 * 1.4);
                float sheen = pow(0.5 + 0.5 * sin(f2 * 3.14159), 2.5);
                vec3 col = mix(uColBg, samplePalette(0.5 + f2 * 0.4), sheen * (0.6 + uAudio.y * 0.45 * sens));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun viscosityShearStreaks() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_viscosity_shear_streaks",
            name = "Shear Viscosity Streams",
            description = "Couette fluid shear layers tearing into glowing filaments on high-frequency transients.",
            tags = listOf("shear", "viscosity", "streams"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                vec2 p = vUv * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0);
                float sens = uParams0.y;
                float shear = (p.y - 0.5) * (2.5 + uAudio.x * 2.0 * sens);
                vec2 q = vec2(p.x + shear * 0.4 + uTime * 0.35, p.y);
                float n = fbm2(q * vec2(2.2, 7.5 + uParams0.z * 3.0));
                float sp = sampleSpectrum(fract(p.y)) * sens;
                float streak = smoothstep(0.38, 0.85, n + sp * 0.35);
                vec3 col = mix(uColBg, samplePalette(n + p.y * 0.4), streak);
                col += uColAccent * pow(streak, 3.0) * uPulse.y * 0.6 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun moltenGoldFlow() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_molten_gold_flow",
            name = "Molten Alloy Drift",
            description = "Slow metallic currents pooling with bright specular highlights around midrange peaks.",
            secondary = setOf(VisualizationMainCategory.ABSTRACT_ART, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("molten", "gold", "alloy"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                vec2 p = (vUv - 0.5) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0) * (2.0 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                float f = fbm2(p * 1.8 + vec2(fbm2(p + uTime * 0.16), fbm2(p - uTime * 0.14)));
                float sp = sampleSpectrum(fract(f * 2.0)) * sens;
                float crest = smoothstep(0.45, 0.82, f + sp * 0.25);
                vec3 col = mix(uColBg, samplePalette(f * 1.1), crest * 0.85) + uColAccent * pow(crest, 4.0) * 0.7 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun mercuryDropletCluster() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_mercury_droplet_cluster",
            name = "Metaball Coalescence",
            description = "Surface-tension liquid metaballs fusing and splitting cleanly in orbital beat motion.",
            secondary = setOf(VisualizationMainCategory.ORGANIC_CELLULAR, VisualizationMainCategory.PARTICLES),
            tags = listOf("metaball", "droplets", "blobs"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float field = 0.0;
                for (int i = 0; i < 7; i++) {
                    float fi = float(i);
                    float a = uTime * (0.45 + fi * 0.1) * uParams1.y + fi * 0.9;
                    vec2 c = vec2(cos(a), sin(a * 1.4)) * (0.28 + 0.16 * sin(uTime * 0.8 + fi));
                    if (i == 0) c = mix(c, touchCenteredAspect() / max(uParams1.x, 0.4), uTouch.z);
                    float rad = 0.075 + sampleSpectrum(fi * 0.14) * 0.055 * sens;
                    field += (rad * rad) / max(dot(p - c, p - c), 0.0005);
                }
                float blob = smoothstep(0.92, 1.08, field);
                float rim = exp(-abs(field - 1.0) * 7.0);
                vec3 col = mix(uColBg, samplePalette(field * 0.35), blob * 0.85) + uColAccent * rim * (0.5 + uPulse.x * 0.5) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun thermoFluidPlumes() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_thermo_fluid_plumes",
            name = "Thermal Buoyancy Plumes",
            description = "Rising convective smoke-and-fluid plumes accelerating upward with low-frequency punches.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("plume", "smoke", "thermal", "convection"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec2 p = vec2((uv.x - 0.5) * (uResolution.x / max(uResolution.y, 1.0)), uv.y);
                float warp = fbm2(p * 3.0 - vec2(0.0, uTime * (0.5 + uAudio.x * 0.7 * sens)));
                float plume = exp(-abs(p.x + (warp - 0.5) * 0.55) * (3.8 - uv.y * 1.4));
                float sp = sampleSpectrum(fract(uv.y)) * sens;
                vec3 col = mix(uColBg, samplePalette(warp + uv.y * 0.5), clamp(plume * (0.5 + sp * 0.7), 0.0, 1.0));
                col += uColAccent * pow(plume, 2.5) * uPulse.x * 0.45 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun neonInkDiffusion() = shaderEntry(
        descriptor = fluidDesc(
            id = "fluid_neon_ink_diffusion",
            name = "Diffusive Neon Ink",
            description = "Turbulent curl-advected pigment blooms expanding organically across deep dark canvas.",
            tags = listOf("ink", "diffusion", "curl", "bloom"),
            palette = AuralisColorPalette.NEON
        ),
        feedbackZoom = 0.992f,
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                vec2 jet = vec2(cos(uTime * 0.7), sin(uTime * 0.9)) * 0.28;
                if (uTouch.z > 0.05) jet = mix(jet, touchCenteredAspect() / max(uParams1.x, 0.4), uTouch.z);
                float n = fbm2(p * 3.5 + vec2(uTime * 0.28, -uTime * 0.22));
                float d = length(p - jet + (n - 0.5) * 0.35);
                float ink = exp(-d * (4.2 - uAudio.x * 1.6 * sens));
                vec3 col = mix(uColBg, samplePalette(n + d), clamp(ink * (0.75 + uPulse.x * 0.6), 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
