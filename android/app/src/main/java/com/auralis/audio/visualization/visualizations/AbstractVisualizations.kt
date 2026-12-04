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
import com.auralis.audio.visualization.engine.ShaderFieldAuralisVisualization

object AbstractVisualizations {

    private val STD_FIELD_PARAMS = setOf(
        VisualizationParameterId.SPEED,
        VisualizationParameterId.SENSITIVITY,
        VisualizationParameterId.DENSITY,
        VisualizationParameterId.INTENSITY,
        VisualizationParameterId.SCALE,
        VisualizationParameterId.GLOW,
        VisualizationParameterId.TRAIL_DECAY,
        VisualizationParameterId.COLOR_CYCLE_SPEED
    )

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> ShaderFieldAuralisVisualization>> = listOf(
        FLUID_COLOR_DESC to { FluidColorFieldsVisualization(FLUID_COLOR_DESC) },
        ORGANIC_WAVE_DESC to { OrganicWaveFieldsVisualization(ORGANIC_WAVE_DESC) },
        GRADIENT_LANDSCAPES_DESC to { DynamicGradientLandscapesVisualization(GRADIENT_LANDSCAPES_DESC) },
        REACTIVE_LIGHT_DESC to { ReactiveLightFieldsVisualization(REACTIVE_LIGHT_DESC) },
        FLOWING_RIBBONS_DESC to { FlowingRibbonsVisualization(FLOWING_RIBBONS_DESC) },
        ENERGY_WAVES_DESC to { EnergyWavesVisualization(ENERGY_WAVES_DESC) },
        LAYERED_SHAPES_DESC to { LayeredAbstractShapesVisualization(LAYERED_SHAPES_DESC) },
        AMBIENT_BACKGROUNDS_DESC to { AmbientBackgroundsVisualization(AMBIENT_BACKGROUNDS_DESC) }
    )

    val FLUID_COLOR_DESC = VisualizationDescriptor(
        id = "abs_fluid_color_fields",
        name = "Fluid-Like Color Fields",
        category = VisualizationCategory.F_ABSTRACT,
        primaryCategory = VisualizationMainCategory.FLUID_LIQUID,
        secondaryCategories = setOf(VisualizationMainCategory.ABSTRACT_ART, VisualizationMainCategory.UNDERWATER),
        searchTags = listOf("fluid", "liquid", "warp", "iridescent", "touch", "curl"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.ABSTRACT_FLUID, densityHint = 5),
        description = "Domain-warped iridescent color currents surging with sub-bass and beat pulses.",
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = STD_FIELD_PARAMS,
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.AURORA, trailDecay = 0.72f)
    )

    val ORGANIC_WAVE_DESC = VisualizationDescriptor(
        id = "abs_organic_wave_fields",
        name = "Organic Wave Fields",
        category = VisualizationCategory.F_ABSTRACT,
        primaryCategory = VisualizationMainCategory.ORGANIC_CELLULAR,
        secondaryCategories = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.UNDERWATER),
        searchTags = listOf("organic", "cellular", "bioluminescent", "waves", "touch"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.ABSTRACT_WAVES, densityHint = 5),
        description = "Interfering bioluminescent harmonic wave contours drifting smoothly across space.",
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = STD_FIELD_PARAMS,
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.ICE_BLUE, trailDecay = 0.68f)
    )

    val GRADIENT_LANDSCAPES_DESC = VisualizationDescriptor(
        id = "abs_gradient_landscapes",
        name = "Dynamic Gradient Landscapes",
        category = VisualizationCategory.F_ABSTRACT,
        primaryCategory = VisualizationMainCategory.DREAMSCAPES,
        secondaryCategories = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.ABSTRACT_ART),
        searchTags = listOf("aurora", "horizon", "gradient", "landscape", "calm"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_MOUNTAIN, densityHint = 4),
        description = "Atmospheric aurora color horizons rolling continuously with spectrum energy.",
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = STD_FIELD_PARAMS,
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.VIOLET, trailDecay = 0.55f)
    )

    val REACTIVE_LIGHT_DESC = VisualizationDescriptor(
        id = "abs_reactive_light_fields",
        name = "Reactive Light Fields",
        category = VisualizationCategory.F_ABSTRACT,
        primaryCategory = VisualizationMainCategory.LIGHT_ENERGY,
        secondaryCategories = setOf(VisualizationMainCategory.ABSTRACT_ART, VisualizationMainCategory.UNDERWATER),
        searchTags = listOf("caustics", "plasma", "light", "filaments", "touch"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.ABSTRACT_LIGHT, densityHint = 5),
        description = "Volumetric caustic light lobes & glowing plasma filaments synced to stereo energy.",
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = STD_FIELD_PARAMS + VisualizationParameterId.FREQUENCY_FOCUS,
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMBER, glow = 1.0f, trailDecay = 0.74f)
    )

    val FLOWING_RIBBONS_DESC = VisualizationDescriptor(
        id = "abs_flowing_ribbons",
        name = "Flowing Ribbons",
        category = VisualizationCategory.F_ABSTRACT,
        primaryCategory = VisualizationMainCategory.FLUID_LIQUID,
        secondaryCategories = setOf(VisualizationMainCategory.WAVEFORMS, VisualizationMainCategory.ABSTRACT_ART),
        searchTags = listOf("ribbons", "silk", "wave", "melodic", "flow"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_RIBBON, densityHint = 5),
        description = "Silk-like undulating ribbons weaving across the canvas in phase with melodic mids.",
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = STD_FIELD_PARAMS + VisualizationParameterId.THICKNESS,
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.NEON, trailDecay = 0.78f)
    )

    val ENERGY_WAVES_DESC = VisualizationDescriptor(
        id = "abs_energy_waves",
        name = "Energy Waves",
        category = VisualizationCategory.F_ABSTRACT,
        primaryCategory = VisualizationMainCategory.LIGHT_ENERGY,
        secondaryCategories = setOf(VisualizationMainCategory.WAVEFORMS, VisualizationMainCategory.GEOMETRIC_WORLDS),
        searchTags = listOf("energy", "diffraction", "standing", "waves", "touch"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.ABSTRACT_WAVES, densityHint = 5, circular = true),
        description = "Concentric harmonic standing waves radiating outward with crisp diffraction bands.",
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = STD_FIELD_PARAMS + VisualizationParameterId.FREQUENCY_FOCUS,
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.CYBERPUNK, trailDecay = 0.76f)
    )

    val LAYERED_SHAPES_DESC = VisualizationDescriptor(
        id = "abs_layered_shapes",
        name = "Layered Abstract Shapes",
        category = VisualizationCategory.F_ABSTRACT,
        primaryCategory = VisualizationMainCategory.ABSTRACT_ART,
        secondaryCategories = setOf(VisualizationMainCategory.ORGANIC_CELLULAR, VisualizationMainCategory.GEOMETRIC_WORLDS),
        searchTags = listOf("abstract", "shapes", "morph", "organic", "translucent"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_POLYGONS, densityHint = 4),
        description = "Soft translucent geometric-organic silhouettes morphing smoothly to bass and treble.",
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = STD_FIELD_PARAMS + VisualizationParameterId.ROTATION,
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMERALD, trailDecay = 0.62f)
    )

    val AMBIENT_BACKGROUNDS_DESC = VisualizationDescriptor(
        id = "abs_ambient_backgrounds",
        name = "Frequency-Reactive Ambient Backgrounds",
        category = VisualizationCategory.F_ABSTRACT,
        primaryCategory = VisualizationMainCategory.DREAMSCAPES,
        secondaryCategories = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.MINIMAL_CLEAN),
        searchTags = listOf("ambient", "nebula", "deep", "space", "meditative"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.ABSTRACT_FLUID, densityHint = 3),
        description = "Serene deep-space nebula and breathing luminance aura tuned for ambient listening.",
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = STD_FIELD_PARAMS,
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.AURORA, speed = 0.65f, trailDecay = 0.60f)
    )
}

private class FluidColorFieldsVisualization(desc: VisualizationDescriptor) : ShaderFieldAuralisVisualization(
    descriptor = desc,
    fragmentBodyGlsl = """
        void main() {
            float scaleFac = 1.8 / max(uParams1.x, 0.4);
            vec2 p = (vUv - 0.5) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0) * scaleFac;
            vec2 tPos = touchCenteredAspect() * scaleFac;
            float tDist = length(p - tPos);
            float tSwirl = exp(-tDist * 1.9) * uTouch.z;
            p += vec2(-(p.y - tPos.y), p.x - tPos.x) * tSwirl * 0.65;

            float sens = uParams0.y;
            float t = uTime * 0.42;
            vec2 q = vec2(
                sin(p.x * 1.9 + t + uAudio.x * sens * 1.4),
                cos(p.y * 2.1 - t * 0.8 + uAudio.y * sens * 1.3)
            );
            vec2 r = vec2(
                sin(p.y * 2.7 + q.x * 2.3 + t * 0.7),
                cos(p.x * 2.5 + q.y * 2.1 - t * 0.9)
            );
            float f = 0.5 + 0.5 * sin((p.x + r.x * 1.4) * (1.5 + uParams0.z * 0.8) + length(r) * (2.0 + uPulse.x));
            float spec = sampleSpectrum(fract(f));
            vec3 col = mix(uColBg, samplePalette(f + spec * 0.35), smoothstep(0.15, 0.92, f + spec * 0.45 * sens));
            col += uColAccent * ((pow(f, 3.0) * uPulse.x * 0.45 + tSwirl * 0.35) * uParams1.z);
            fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
        }
    """
)

private class OrganicWaveFieldsVisualization(desc: VisualizationDescriptor) : ShaderFieldAuralisVisualization(
    descriptor = desc,
    fragmentBodyGlsl = """
        void main() {
            float scaleFac = 2.4 / max(uParams1.x, 0.4);
            vec2 p = (vUv - 0.5) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0) * scaleFac;
            float sens = uParams0.y;
            float dens = 4.0 + uParams0.z * 5.0;
            float wave = 0.0;
            for (int i = 0; i < 4; i++) {
                float fi = float(i);
                vec2 src = vec2(cos(uTime * 0.35 + fi * 1.57), sin(uTime * 0.41 + fi * 1.57)) * 0.75;
                float d = length(p - src);
                float sp = sampleSpectrum(fi * 0.22 + 0.08) * sens;
                wave += sin(d * dens - uTime * (1.8 + fi * 0.4) - sp * 4.0);
            }
            vec2 tPos = touchCenteredAspect() * scaleFac;
            float td = length(p - tPos);
            wave += sin(td * dens * 1.35 - uTime * 3.8) * exp(-td * 1.1) * uTouch.z * 1.8;

            float norm = 0.5 + 0.125 * wave;
            float contour = exp(-abs(fract(norm * 3.0) - 0.5) * 9.0);
            vec3 col = mix(uColBg, samplePalette(norm), 0.35 + 0.65 * norm) + uColAccent * contour * (0.4 + uAudio.y * sens * 0.5 + uTouch.z * 0.25);
            fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
        }
    """
)

private class DynamicGradientLandscapesVisualization(desc: VisualizationDescriptor) : ShaderFieldAuralisVisualization(
    descriptor = desc,
    fragmentBodyGlsl = """
        void main() {
            vec2 uv = vUv;
            float sens = uParams0.y;
            float sp = sampleSpectrum(uv.x) * sens;
            float h1 = 0.32 + 0.16 * sin(uv.x * 3.5 + uTime * 0.45) + sp * 0.24;
            float h2 = 0.52 + 0.14 * cos(uv.x * 2.3 - uTime * 0.32) + uAudio.y * 0.14 * sens;
            float h3 = 0.72 + 0.10 * sin(uv.x * 4.1 + uTime * 0.24) + uAudio.z * 0.12 * sens;

            vec3 sky = mix(uColBg, uColSecondary * 0.38, uv.y);
            float b1 = smoothstep(h1 + 0.08, h1 - 0.08, uv.y);
            float b2 = smoothstep(h2 + 0.10, h2 - 0.10, uv.y);
            float b3 = smoothstep(h3 + 0.12, h3 - 0.12, uv.y);
            float ridge = exp(-abs(uv.y - h1) * 28.0) * (0.5 + uPulse.x * 0.7);

            vec3 col = mix(sky, uColPrimary * 0.65, b3 * 0.5);
            col = mix(col, uColSecondary * 0.85, b2 * 0.65);
            col = mix(col, uColPrimary, b1 * 0.8);
            col += uColAccent * ridge * uParams1.z;
            fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
        }
    """
)

private class ReactiveLightFieldsVisualization(desc: VisualizationDescriptor) : ShaderFieldAuralisVisualization(
    descriptor = desc,
    fragmentBodyGlsl = """
        void main() {
            vec2 p = (vUv - 0.5) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0);
            vec2 tPos = touchCenteredAspect();
            float sens = uParams0.y;
            float focus = sampleFocusedEnergy(uParams2.w, sens);
            vec3 acc = uColBg;
            for (int i = 0; i < 6; i++) {
                float fi = float(i);
                float a = uTime * (0.35 + fi * 0.08) + fi * 1.047;
                float r = 0.26 + 0.16 * sin(uTime * 0.7 + fi);
                vec2 pos = vec2(cos(a), sin(a * 1.3)) * r;
                if (i == 0) {
                    pos = mix(pos, tPos, uTouch.z * 0.78);
                }
                float d = length(p - pos) * (1.2 / max(uParams1.x, 0.4));
                float band = sampleSpectrum(fi / 6.0 + 0.05) * sens;
                float glow = (0.018 + band * 0.036 + focus * 0.018 + uPulse.x * 0.025) / (d * d + 0.014);
                acc += samplePalette(fi / 6.0) * glow * 0.26 * uParams1.z;
            }
            vec3 mapped = acc / (1.0 + acc * 0.25);
            fragColor = vec4(clamp(mapped * uParams0.w, 0.0, 1.0), uBlendAlpha);
        }
    """
)

private class FlowingRibbonsVisualization(desc: VisualizationDescriptor) : ShaderFieldAuralisVisualization(
    descriptor = desc,
    fragmentBodyGlsl = """
        void main() {
            vec2 uv = vUv;
            float sens = uParams0.y;
            float thick = max(0.010, 0.022 * uParams2.z);
            vec3 col = uColBg;
            for (int i = 0; i < 5; i++) {
                float fi = float(i);
                float w = sampleWaveMono(fract(uv.x + fi * 0.12)) * 0.14 * sens;
                float yCurve = 0.5 + 0.22 * sin(uv.x * (3.2 + fi * 0.7) + uTime * (0.9 + fi * 0.15) + fi) + w;
                float dist = abs(uv.y - yCurve);
                float line = exp(-dist / thick);
                col += samplePalette(fi * 0.2 + uv.x * 0.4) * line * (0.45 + uAudio.y * 0.55);
            }
            fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
        }
    """
)

private class EnergyWavesVisualization(desc: VisualizationDescriptor) : ShaderFieldAuralisVisualization(
    descriptor = desc,
    fragmentBodyGlsl = """
        void main() {
            vec2 p = (vUv - 0.5) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0);
            vec2 origin = touchCenteredAspect() * (uTouch.z * 0.55);
            vec2 q = p - origin;
            float sens = uParams0.y;
            float focus = sampleFocusedEnergy(uParams2.w, sens);
            float r = length(q) / max(uParams1.x, 0.4);
            float ang = atan(q.y, q.x);
            float spec = sampleSpectrum(fract(abs(ang) / 3.14159)) * sens;
            float rings = sin(r * (16.0 + uParams0.z * 10.0) - uTime * 4.2 - spec * 3.2 - focus * 1.8);
            float pulse = smoothstep(0.35, 0.98, rings);
            float radialFade = exp(-r * 1.15);
            vec3 col = mix(uColBg, samplePalette(r * 0.8 + spec * 0.3), pulse * radialFade * (0.75 + uPulse.x * 0.5 + focus * 0.25));
            col += uColAccent * exp(-abs(r - 0.18 - uPulse.x * 0.22) * 18.0) * (0.55 + uTouch.z * 0.25);
            fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
        }
    """
)

private class LayeredAbstractShapesVisualization(desc: VisualizationDescriptor) : ShaderFieldAuralisVisualization(
    descriptor = desc,
    fragmentBodyGlsl = """
        void main() {
            vec2 p = (vUv - 0.5) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0) / max(uParams1.x, 0.4);
            float sens = uParams0.y;
            vec3 col = uColBg;
            for (int i = 0; i < 5; i++) {
                float fi = float(i);
                vec2 q = rot2(uTime * uParams1.y * 0.35 + fi * 0.65) * (p - vec2(sin(uTime * 0.4 + fi), cos(uTime * 0.3 + fi)) * 0.14);
                float e = sampleSpectrum(fi * 0.18 + 0.06) * sens;
                float ang = atan(q.y, q.x);
                float rad = 0.18 + fi * 0.09 + 0.05 * cos(ang * (3.0 + fi) + uTime) + e * 0.12;
                float sdf = length(q) - rad;
                float fill = smoothstep(0.025, -0.025, sdf) * 0.26;
                float edge = exp(-abs(sdf) * 42.0) * (0.55 + uPulse.x * 0.45);
                vec3 pCol = samplePalette(fi * 0.22);
                col += pCol * (fill + edge * 0.5);
            }
            fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
        }
    """
)

private class AmbientBackgroundsVisualization(desc: VisualizationDescriptor) : ShaderFieldAuralisVisualization(
    descriptor = desc,
    fragmentBodyGlsl = """
        void main() {
            vec2 uv = vUv;
            float sens = uParams0.y;
            vec2 n1 = texture(uNoiseTex, uv * 0.8 + vec2(uTime * 0.02, uTime * 0.015)).rg;
            vec2 n2 = texture(uNoiseTex, uv * 1.7 - vec2(uTime * 0.015, -uTime * 0.025) + n1 * 0.18).rg;
            float neb = smoothstep(0.18, 0.92, (n1.r + n2.g) * 0.5 + uAudioAtt.y * 0.22 * sens);
            float breath = 0.65 + 0.35 * sin(uTime * 0.6 + neb * 3.14);
            vec3 col = mix(uColBg, samplePalette(neb * 0.8 + n2.r * 0.25), neb * 0.72 * breath);
            col += uColAccent * pow(neb, 3.0) * (0.2 + uAudio.z * 0.35 * sens);
            fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
        }
    """
)
