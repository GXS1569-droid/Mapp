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
 * 8 new Dreamscapes visualizations (+2 existing = 10 DREAMSCAPES total).
 */
object DreamscapeVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        pastelCloudDrift(),
        velvetTwilightSun(),
        lunarMistLake(),
        etherealPrismVeil(),
        starlitHorizonGlow(),
        floatingLanternSky(),
        lavenderDreamFog(),
        solsticeMirageBands()
    )

    private fun dreamDesc(
        id: String,
        name: String,
        description: String,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.MINIMAL_CLEAN),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.VIOLET
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.F_ABSTRACT,
        description = description,
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(palette = palette, speed = 0.72f, trailDecay = 0.75f, smoothing = 0.65f),
        primaryCategory = VisualizationMainCategory.DREAMSCAPES,
        secondaryCategories = secondary,
        searchTags = listOf("dreamscape", "ambient", "pastel", "serene") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.DREAM_HORIZON, densityHint = 4)
    )

    private fun pastelCloudDrift() = shaderEntry(
        descriptor = dreamDesc(
            id = "dream_pastel_cloud_drift",
            name = "Pastel Cumulus Drift",
            description = "Velvet slow-drifting clouds blushing softly across low-mid frequency swells.",
            tags = listOf("clouds", "pastel", "soft"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float n = fbm2(uv * 2.6 + vec2(uTime * 0.06, uTime * 0.03));
                float n2 = fbm2(uv * 4.2 - vec2(uTime * 0.04, 0.0) + n * 0.6);
                float glow = smoothstep(0.22, 0.85, (n + n2) * 0.55 + uAudioAtt.y * 0.18 * uParams0.y);
                vec3 col = mix(uColBg, samplePalette(n * 0.7 + uv.y * 0.3), glow * 0.78);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun velvetTwilightSun() = shaderEntry(
        descriptor = dreamDesc(
            id = "dream_velvet_twilight_sun",
            name = "Velvet Twilight Orb",
            description = "Soft diffused twilight sun hovering serenely above glowing calm horizon waves.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.RETRO_VINTAGE),
            tags = listOf("twilight", "sun", "orb"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                float sun = exp(-length(p - vec2(0.0, 0.08)) * (3.8 - uAudioAtt.y * 1.2 * sens));
                float horizon = exp(-abs(p.y + 0.12) * 14.0) * (0.5 + uAudio.x * 0.5 * sens);
                vec3 col = mix(uColBg, samplePalette(vUv.y + 0.2), clamp(sun * 0.85 + horizon * 0.6, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun lunarMistLake() = shaderEntry(
        descriptor = dreamDesc(
            id = "dream_lunar_mist_lake",
            name = "Moonlit Mirror Lake",
            description = "Full moon reflection shimmering gently over still nocturnal lake waters.",
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS),
            tags = listOf("moon", "lake", "reflection"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                float sens = uParams0.y;
                float moon = smoothstep(0.11, 0.09, length((uv - vec2(0.5, 0.72)) * vec2(aspect, 1.0)));
                float ripple = sin(uv.y * 65.0 - uTime * 1.8) * 0.018;
                float refl = exp(-abs(uv.x - 0.5 + ripple) * (10.0 - uv.y * 5.0)) * step(uv.y, 0.45) * (0.55 + uAudio.y * 0.6 * sens);
                vec3 col = mix(uColBg, samplePalette(uv.y), refl * 0.75) + uColAccent * moon * 0.88;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun etherealPrismVeil() = shaderEntry(
        descriptor = dreamDesc(
            id = "dream_ethereal_prism_veil",
            name = "Ethereal Prism Curtains",
            description = "Silky diagonal light veils sweeping peacefully across ambient atmospheric gradients.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("prism", "veil", "sheer"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float wave1 = exp(-abs(uv.y - (0.5 + 0.22 * sin(uv.x * 3.0 + uTime * 0.35))) * 6.5);
                float wave2 = exp(-abs(uv.y - (0.48 + 0.18 * cos(uv.x * 2.5 - uTime * 0.28))) * 7.5);
                float lum = (wave1 + wave2) * (0.55 + uAudio.y * 0.55 * sens);
                vec3 col = mix(uColBg, samplePalette(uv.x * 0.6 + wave1 * 0.2), clamp(lum, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun starlitHorizonGlow() = shaderEntry(
        descriptor = dreamDesc(
            id = "dream_starlit_horizon_glow",
            name = "Starlit Dusk Horizon",
            description = "Twinkling twilight starfield fading warmly into a gentle bass-reactive horizon band.",
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE),
            tags = listOf("stars", "dusk", "horizon"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float stars = pow(hash21(floor(uv * 160.0)), 24.0) * smoothstep(0.25, 0.9, uv.y) * (0.6 + uAudio.z * 0.8 * sens);
                float glow = exp(-abs(uv.y - 0.24) * 5.0) * (0.55 + uAudioAtt.y * 0.6 * sens);
                vec3 col = mix(uColBg, samplePalette(uv.x * 0.5 + 0.1), glow * 0.8) + uColAccent * stars;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun floatingLanternSky() = shaderEntry(
        descriptor = dreamDesc(
            id = "dream_floating_lantern_sky",
            name = "Lantern Festival Drift",
            description = "Warm glowing sky lanterns ascending quietly through twilight mist in time with vocals.",
            secondary = setOf(VisualizationMainCategory.PARTICLES),
            tags = listOf("lanterns", "sky", "warm"),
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
                    float y = fract(fi * 0.13 + uTime * (0.08 + fi * 0.015)) * 1.4 - 0.7;
                    float x = (hash21(vec2(fi, 2.3)) - 0.5) * 1.4 + sin(uTime * 0.4 + fi) * 0.08;
                    float d = length(p - vec2(x, y));
                    float glow = (0.008 + sampleSpectrum(fi * 0.12) * 0.008 * sens) / max(d * d, 0.001);
                    col += mix(uColPrimary, uColAccent, 0.5) * glow * 0.28;
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun lavenderDreamFog() = shaderEntry(
        descriptor = dreamDesc(
            id = "dream_lavender_dream_fog",
            name = "Soft Chromatic Mist",
            description = "Slow layered harmonic mist waves dissolving smoothly across ambient frequencies.",
            tags = listOf("fog", "mist", "ambient"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float n = fbm2(uv * 2.2 + vec2(sin(uTime * 0.12), cos(uTime * 0.09)));
                float sp = sampleSpectrum(fract(n)) * uParams0.y;
                vec3 col = mix(uColBg, samplePalette(n + uv.x * 0.25), smoothstep(0.15, 0.85, n + sp * 0.2) * 0.72);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun solsticeMirageBands() = shaderEntry(
        descriptor = dreamDesc(
            id = "dream_solstice_mirage_bands",
            name = "Solstice Horizon Bands",
            description = "Soft glowing atmospheric strata breathing gently outward around center horizon.",
            tags = listOf("solstice", "strata", "bands"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float ySym = abs(uv.y - 0.5);
                float sp = sampleSpectrum(clamp(ySym * 2.0, 0.0, 1.0)) * sens;
                float bands = 0.5 + 0.5 * cos(ySym * 22.0 - uTime * 1.1 + sp * 2.0);
                float env = exp(-ySym * 3.8) * (0.55 + sp * 0.6);
                vec3 col = mix(uColBg, samplePalette(ySym * 1.4), bands * env);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
