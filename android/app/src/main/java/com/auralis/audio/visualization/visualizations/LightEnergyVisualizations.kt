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
 * 9 new Light & Energy visualizations (+3 existing = 12 LIGHT_ENERGY total).
 */
object LightEnergyVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        volumetricGodRays(),
        laserConcertBeams(),
        prismRainbowDiffraction(),
        teslaCoilArcs(),
        photonShockwaveCore(),
        chasingSpotlights(),
        neonPlasmaOrb(),
        kryptonLaserFan(),
        radiantSunburstHalo()
    )

    private fun lightDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.ABSTRACT_ART),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.NEON
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.F_ABSTRACT,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(palette = palette, glow = 1.05f, trailDecay = 0.72f),
        primaryCategory = VisualizationMainCategory.LIGHT_ENERGY,
        secondaryCategories = secondary,
        searchTags = listOf("light", "energy", "beam", "laser", "plasma") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.LIGHT_BEAMS, densityHint = 5)
    )

    private fun volumetricGodRays() = shaderEntry(
        descriptor = lightDesc(
            id = "light_volumetric_god_rays",
            name = "Volumetric Crepuscular Rays",
            description = "Radiant volumetric light shafts fanning outward from center touch point on bass hits.",
            secondary = setOf(VisualizationMainCategory.DREAMSCAPES, VisualizationMainCategory.COSMIC_SPACE),
            tags = listOf("god rays", "volumetric", "shafts"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 origin = touchCenteredAspect() * (0.45 * uTouch.z);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) - origin;
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float sp = sampleSpectrum(fract(abs(a) / 3.14159)) * sens;
                float rays = pow(0.5 + 0.5 * sin(a * (9.0 + uParams0.z * 6.0) + uTime * 0.8), 3.0);
                float lum = rays * exp(-r * 1.1) * (0.55 + sp * 0.85 + uPulse.x * 0.45);
                vec3 col = mix(uColBg, samplePalette(r * 0.6 + sp * 0.25), lum) + uColAccent * exp(-r * 8.0) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun laserConcertBeams() = geomEntry(
        descriptor = lightDesc(
            id = "light_laser_concert_beams",
            name = "Arena Laser Array",
            description = "Crisp sweeping concert laser fans cutting sharply across dark stage fog on drum hits.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.CYBERPUNK, VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("laser", "concert", "stage", "beams"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        trailScale = 0.68f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val emitters = 3
        val beamsPer = (8 * config.density).roundToInt().coerceIn(4, 14)
        val thick = 0.0065f * config.thickness
        for (e in 0 until emitters) {
            val ex = (e - 1) * 0.55f
            val ey = -0.82f
            val sweep = sin(animTimeSec * (1.1f + e * 0.25f) * config.rotation) * 0.65f
            for (b in 0 until beamsPer) {
                val u = b / (beamsPer - 1f) - 0.5f
                val band = audio.logBands[((b + e * 7) * 5) % 128] * config.sensitivity
                val ang = (PI * 0.5).toFloat() + u * 1.15f + sweep
                val len = (1.35f + band * 0.45f) * config.scale
                val tx = ex + cos(ang) * len / aspect
                val ty = ey + sin(ang) * len
                GlColorMath.samplePalette3(u + 0.5f + e * 0.25f, 0f,
                    config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                geom.addThickSegment(ex, ey, tx, ty, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], (0.45f + band * 0.55f).coerceIn(0.25f, 0.96f))
            }
        }
    }

    private fun prismRainbowDiffraction() = shaderEntry(
        descriptor = lightDesc(
            id = "light_prism_rainbow_diffraction",
            name = "Prism Dispersion Fan",
            description = "Triangular optical crystal splitting incoming treble energy into bright spectral beams.",
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("prism", "rainbow", "optics"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float tri = max(abs(p.x) * 0.866 + p.y * 0.5, -p.y) - 0.16;
                float edge = exp(-abs(tri) * 48.0);
                float inRay = exp(-abs(p.y + p.x * 0.28 + 0.04) * 35.0) * step(p.x, -0.04);
                float fan = exp(-abs(p.y - (p.x - 0.04) * 0.35) * 8.0) * step(0.04, p.x);
                float sp = sampleSpectrum(clamp(vUv.y, 0.0, 1.0)) * sens;
                vec3 rainbow = hsv2rgb(vec3(fract(vUv.y * 1.8 + uTime * 0.12), 0.85, 1.0));
                vec3 col = uColBg + uColAccent * (edge + inRay * 0.8) + rainbow * fan * (0.45 + sp * 0.85) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun teslaCoilArcs() = shaderEntry(
        descriptor = lightDesc(
            id = "light_tesla_coil_arcs",
            name = "Tesla Plasma Arcs",
            description = "High-voltage branching electrical arcs snapping from central coil toward touch point.",
            tags = listOf("tesla", "arcs", "electricity", "voltage"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                vec2 target = mix(vec2(cos(uTime * 1.3), sin(uTime * 1.7)) * 0.48, touchCenteredAspect(), uTouch.z);
                float sens = uParams0.y;
                vec3 col = uColBg;
                for (int i = 0; i < 4; i++) {
                    float fi = float(i);
                    vec2 dir = target * (0.7 + 0.3 * sin(uTime + fi));
                    float proj = clamp(dot(p, dir) / max(dot(dir, dir), 1e-4), 0.0, 1.0);
                    float jitter = (noise2(vec2(proj * 12.0, floor(uTime * 14.0) + fi * 9.0)) - 0.5) * (0.14 + uAudio.x * 0.1 * sens);
                    float d = length(p - dir * proj + vec2(-dir.y, dir.x) * jitter);
                    float arc = exp(-d * 34.0) * (0.55 + uPulse.y * 0.85);
                    col += mix(uColPrimary, uColAccent, arc) * arc * 0.7;
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun photonShockwaveCore() = shaderEntry(
        descriptor = lightDesc(
            id = "light_photon_shockwave_core",
            name = "Photon Implosion Core",
            description = "Blinding central photon core emitting concentric shock rings with intense bloom.",
            tags = listOf("photon", "core", "shockwave"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float sens = uParams0.y;
                float core = (0.04 + uAudio.x * 0.05 * sens + uPulse.x * 0.04) / max(r * r, 0.004);
                float wave = exp(-abs(r - fract(uTime * 0.55) * 0.9) * 20.0) * (0.4 + uPulse.x * 0.8);
                vec3 col = uColBg + samplePalette(r) * core * 0.25 + uColAccent * wave * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun chasingSpotlights() = shaderEntry(
        descriptor = lightDesc(
            id = "light_chasing_spotlights",
            name = "Chasing Stage Cones",
            description = "Intersecting theatrical spotlight cones sweeping cleanly to bass and midrange rhythms.",
            tags = listOf("spotlight", "cones", "theater"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec3 col = uColBg;
                for (int i = 0; i < 4; i++) {
                    float fi = float(i);
                    float srcX = 0.2 + fi * 0.2;
                    float targetX = 0.5 + 0.4 * sin(uTime * (0.8 + fi * 0.25) + fi);
                    float coneX = mix(srcX, targetX, uv.y);
                    float cone = exp(-abs(uv.x - coneX) * (12.0 - uv.y * 7.0));
                    float sp = sampleSpectrum(fi * 0.22 + 0.06) * sens;
                    col += samplePalette(fi * 0.24) * cone * (0.35 + sp * 0.65);
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun neonPlasmaOrb() = shaderEntry(
        descriptor = lightDesc(
            id = "light_neon_plasma_orb",
            name = "Static Plasma Sphere",
            description = "Glass plasma globe channeling writhing ionized tendrils radially to perimeter.",
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("plasma sphere", "orb", "tendrils"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float tendrils = pow(abs(sin(a * 5.0 + sin(r * 14.0 - uTime * 3.0) * 1.4)), 10.0);
                float sphereRim = exp(-abs(r - 0.45) * 32.0);
                float mask = smoothstep(0.47, 0.43, r);
                vec3 col = mix(uColBg, samplePalette(r * 1.4 + tendrils * 0.3), (tendrils * (0.6 + uAudio.x * 0.7 * sens) + 0.12) * mask) + uColAccent * sphereRim * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun kryptonLaserFan() = shaderEntry(
        descriptor = lightDesc(
            id = "light_krypton_laser_fan",
            name = "Krypton Horizon Fan",
            description = "Sharp rotating krypton-green and neon beams slicing across a glowing horizontal fog line.",
            tags = listOf("krypton", "fan", "laser"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (uv - vec2(0.5, 0.12)) * vec2(aspect, 1.0);
                float a = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float sp = sampleSpectrum(fract(abs(a) / 3.14159)) * sens;
                float fan = pow(0.5 + 0.5 * cos(a * 16.0 - sin(uTime * 1.3) * 2.5), 14.0);
                float fog = exp(-abs(uv.y - 0.15) * 12.0) * 0.5;
                vec3 col = mix(uColBg, samplePalette(sp + uv.y * 0.4), fan * step(0.12, uv.y) * (0.55 + sp * 0.75)) + uColSecondary * fog;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun radiantSunburstHalo() = shaderEntry(
        descriptor = lightDesc(
            id = "light_radiant_sunburst_halo",
            name = "Chromatic Corona Halo",
            description = "Radiant multi-spectral light ring bursting outward harmoniously with stereo width.",
            tags = listOf("halo", "sunburst", "corona"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float halo = exp(-abs(r - (0.30 + uPulse.z * 0.12 + uAudio.x * 0.08 * sens)) * 16.0);
                float rays = 0.5 + 0.5 * cos(a * 18.0 + uTime * 0.9);
                vec3 col = mix(uColBg, samplePalette(a / 6.28318 + 0.5), halo * (0.65 + rays * 0.5 + uPulse.x * 0.4) * uParams1.z);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
