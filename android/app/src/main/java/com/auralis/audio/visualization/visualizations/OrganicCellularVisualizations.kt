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

/**
 * 11 new Organic & Cellular visualizations (+1 existing abs_organic_wave_fields = 12 ORGANIC_CELLULAR total).
 */
object OrganicCellularVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        voronoiMembranes(),
        neuralSynapsePulse(),
        mitosisCellDivision(),
        coralReefPolyps(),
        reactionDiffusionTuring(),
        slimeMoldNetwork(),
        bioluminescentSpores(),
        pollenDriftBloom(),
        amoebaMorphCycle(),
        heartbeatPulseVessel(),
        myceliumRootLattice()
    )

    private fun orgDesc(
        id: String,
        name: String,
        description: String,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.ABSTRACT_ART),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.EMERALD
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.F_ABSTRACT,
        description = description,
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.72f),
        primaryCategory = VisualizationMainCategory.ORGANIC_CELLULAR,
        secondaryCategories = secondary,
        searchTags = listOf("organic", "cellular", "bio", "membrane") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.CELLULAR_BIO, densityHint = 5)
    )

    private fun voronoiMembranes() = shaderEntry(
        descriptor = orgDesc(
            id = "org_voronoi_membranes",
            name = "Living Voronoi Cells",
            description = "Pulsating biological tissue cells expanding membranes cleanly to bass frequencies.",
            tags = listOf("voronoi", "cells", "tissue"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (3.5 + uParams0.z * 2.5);
                vec2 n = floor(p);
                vec2 f = fract(p);
                float sens = uParams0.y;
                float md = 8.0;
                float md2 = 8.0;
                for (int y = -1; y <= 1; y++) {
                    for (int x = -1; x <= 1; x++) {
                        vec2 g = vec2(float(x), float(y));
                        vec2 o = vec2(hash21(n + g), hash21(n + g + 31.4));
                        o = 0.5 + 0.38 * sin(uTime * 0.9 + 6.2831 * o);
                        float d = length(g + o - f);
                        if (d < md) { md2 = md; md = d; }
                        else if (d < md2) { md2 = d; }
                    }
                }
                float wall = exp(-(md2 - md) * 14.0);
                float nucleus = exp(-md * (6.0 - uAudio.x * 2.5 * sens));
                vec3 col = mix(uColBg, samplePalette(md * 1.4), wall * 0.8 + nucleus * (0.45 + uPulse.x * 0.5));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun neuralSynapsePulse() = shaderEntry(
        descriptor = orgDesc(
            id = "org_neural_synapse_pulse",
            name = "Neural Synapse Axons",
            description = "Firing bio-electric synaptic filaments cascading signals outward on drum transients.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.PARTICLES),
            tags = listOf("neural", "synapse", "axon"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float web = abs(sin(p.x * 8.0 + sin(p.y * 6.0 + uTime)) + cos(p.y * 8.0 - cos(p.x * 6.0 - uTime * 0.8)));
                float axon = exp(-web * 9.0);
                float firing = smoothstep(0.4, 0.95, sin(length(p) * 10.0 - uTime * 4.5));
                vec3 col = mix(uColBg, samplePalette(length(p) * 0.8), axon * (0.55 + firing * (0.65 + uPulse.y * 0.8 + uAudio.z * 0.5 * sens)));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun mitosisCellDivision() = shaderEntry(
        descriptor = orgDesc(
            id = "org_mitosis_cell_division",
            name = "Mitosis Phase Division",
            description = "Organic lipid bilayers dividing rhythmically and recombining with harmonic bass.",
            secondary = setOf(VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("mitosis", "division", "nucleus"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float split = 0.22 * (0.5 + 0.5 * sin(uTime * 0.85)) + uAudio.x * 0.09 * sens;
                vec2 c1 = vec2(-split, 0.05 * sin(uTime));
                vec2 c2 = vec2(split, -0.05 * sin(uTime));
                float f = 0.035 / max(dot(p - c1, p - c1), 0.002) + 0.035 / max(dot(p - c2, p - c2), 0.002);
                float membrane = exp(-abs(f - 1.1) * 6.5);
                vec3 col = mix(uColBg, samplePalette(f * 0.35), smoothstep(0.8, 1.4, f) * 0.45) + uColAccent * membrane * (0.7 + uPulse.x * 0.6) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun coralReefPolyps() = shaderEntry(
        descriptor = orgDesc(
            id = "org_coral_reef_polyps",
            name = "Bioluminescent Coral Reef",
            description = "Undulating soft sea-anemone tentacles swaying organically with midrange currents.",
            secondary = setOf(VisualizationMainCategory.UNDERWATER, VisualizationMainCategory.NATURE_ELEMENTS),
            tags = listOf("coral", "anemone", "reef"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec3 col = uColBg;
                for (int i = 0; i < 6; i++) {
                    float fi = float(i);
                    float sp = sampleSpectrum(fi * 0.16 + 0.05) * sens;
                    float baseX = 0.15 + fi * 0.14;
                    float sway = sin(uv.y * 7.0 - uTime * (1.2 + fi * 0.2) + fi) * 0.06 * (0.5 + sp);
                    float d = abs(uv.x - (baseX + sway));
                    float stalk = exp(-d * 38.0) * smoothstep(0.75 + sp * 0.18, 0.15, uv.y);
                    float tip = exp(-length(uv - vec2(baseX + sway, 0.72 + sp * 0.12)) * 22.0);
                    col += samplePalette(fi * 0.18) * (stalk * 0.65 + tip * 0.9);
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun reactionDiffusionTuring() = shaderEntry(
        descriptor = orgDesc(
            id = "org_reaction_diffusion_turing",
            name = "Turing Morphogenesis Spots",
            description = "Self-organizing Gray-Scott biological stripe and spot contours pulsing smoothly with audio.",
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.ABSTRACT_ART),
            tags = listOf("turing", "spots", "morphogenesis"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (5.5 + uParams0.z * 3.0);
                float sens = uParams0.y;
                float n1 = fbm2(p + vec2(uTime * 0.18, -uTime * 0.12));
                float n2 = fbm2(p * 1.85 - vec2(uTime * 0.15, uTime * 0.1) + n1 * 1.5);
                float pattern = sin((n1 - n2) * 18.0 + uAudio.x * 2.5 * sens);
                float band = smoothstep(-0.15, 0.25, pattern);
                vec3 col = mix(uColBg, samplePalette(n2 + 0.2), band * 0.85);
                col += uColAccent * exp(-abs(pattern) * 9.0) * uPulse.x * 0.4 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun slimeMoldNetwork() = shaderEntry(
        descriptor = orgDesc(
            id = "org_slime_mold_network",
            name = "Physarum Vascular Trails",
            description = "Branching organic nutrient channels pulsing cyclically like living vascular veins.",
            tags = listOf("physarum", "veins", "vascular"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (3.2 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                float ridge = 1.0 - abs(fbm2(p + vec2(uTime * 0.12)) * 2.0 - 1.0);
                float ridge2 = 1.0 - abs(fbm2(p * 2.1 - vec2(uTime * 0.16)) * 2.0 - 1.0);
                float vein = pow(max(ridge, ridge2), 5.0) * (0.7 + uAudio.y * 0.8 * sens);
                vec3 col = mix(uColBg, samplePalette(ridge2), clamp(vein, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun bioluminescentSpores() = shaderEntry(
        descriptor = orgDesc(
            id = "org_bioluminescent_spores",
            name = "Glowing Plankton Bloom",
            description = "Drifting glowing plankton clusters flickering softly whenever harmonic treble shines.",
            secondary = setOf(VisualizationMainCategory.UNDERWATER, VisualizationMainCategory.PARTICLES),
            tags = listOf("plankton", "spores", "bioluminescent"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec2 g = uv * (22.0 + uParams0.z * 12.0) + vec2(sin(uTime * 0.4 + uv.y * 4.0) * 0.5, -uTime * 0.3);
                vec2 cell = floor(g);
                vec2 f = fract(g) - 0.5;
                float rnd = hash21(cell);
                float sp = sampleSpectrum(rnd) * sens;
                float glow = exp(-length(f) * 7.5) * step(0.55, rnd) * (0.4 + sp * 1.1);
                vec3 col = mix(uColBg, samplePalette(rnd), clamp(glow, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun pollenDriftBloom() = shaderEntry(
        descriptor = orgDesc(
            id = "org_pollen_drift_bloom",
            name = "Floral Pollen Currents",
            description = "Soft bokeh organic spores drifting through gentle harmonic acoustic drafts.",
            secondary = setOf(VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("pollen", "bokeh", "spores"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                vec3 col = uColBg;
                for (int i = 0; i < 8; i++) {
                    float fi = float(i);
                    vec2 pos = vec2(sin(uTime * (0.3 + fi * 0.05) + fi * 1.7), cos(uTime * (0.25 + fi * 0.04) + fi * 2.1)) * 0.45;
                    float r = 0.07 + sampleSpectrum(fi * 0.12) * 0.07 * sens;
                    float disc = smoothstep(r + 0.04, r - 0.03, length(p - pos));
                    col += samplePalette(fi * 0.14) * disc * 0.45;
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun amoebaMorphCycle() = shaderEntry(
        descriptor = orgDesc(
            id = "org_amoeba_morph_cycle",
            name = "Protist Pseudopod Flow",
            description = "Single-cell organic membrane extending fluid pseudopods toward audio transients.",
            secondary = setOf(VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("amoeba", "pseudopod", "cell"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float sp = sampleSpectrum(fract(abs(a) / 3.14159)) * sens;
                float rad = 0.30 + 0.08 * sin(a * 4.0 + uTime * 1.4) + 0.05 * cos(a * 7.0 - uTime) + sp * 0.12;
                float cellBody = smoothstep(rad + 0.03, rad - 0.02, r);
                float wall = exp(-abs(r - rad) * 32.0);
                float nuc = smoothstep(0.14, 0.05, length(p - vec2(sin(uTime), cos(uTime * 0.7)) * 0.08));
                vec3 col = mix(uColBg, samplePalette(r + sp * 0.3), cellBody * 0.55 + wall * 0.9) + uColAccent * nuc * 0.75;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun heartbeatPulseVessel() = shaderEntry(
        descriptor = orgDesc(
            id = "org_heartbeat_pulse_vessel",
            name = "Cardiac Pulse Membrane",
            description = "Rhythmic arterial expansion wave synchronized tightly with sub-bass beat detection.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("heartbeat", "pulse", "arterial"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float sens = uParams0.y;
                float pulse = sin(r * 16.0 - uTime * 3.8 - uPulse.x * 2.5);
                float tissue = fbm2(p * 4.5 + uTime * 0.25);
                float lum = (0.4 + 0.6 * smoothstep(0.1, 0.9, pulse * 0.5 + 0.5)) * exp(-r * 1.3) * (0.65 + uAudio.x * 0.8 * sens);
                vec3 col = mix(uColBg, samplePalette(tissue + r * 0.5), lum);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun myceliumRootLattice() = shaderEntry(
        descriptor = orgDesc(
            id = "org_mycelium_root_lattice",
            name = "Mycelium Forest Web",
            description = "Subterranean glowing fungal filaments relaying spectral pulses across dark soil.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS),
            tags = listOf("mycelium", "roots", "fungal"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (4.0 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                float web1 = exp(-abs(sin(p.x * 2.4 + fbm2(p) * 3.0) + cos(p.y * 2.6 - uTime * 0.3)) * 12.0);
                float web2 = exp(-abs(cos(p.x * 3.1 - uTime * 0.2) - sin(p.y * 2.9 + fbm2(p * 1.5) * 2.5)) * 14.0);
                float signal = clamp((web1 + web2) * (0.5 + uAudio.y * 0.8 * sens), 0.0, 1.2);
                vec3 col = mix(uColBg, samplePalette(web1 * 0.6 + 0.2), clamp(signal, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
