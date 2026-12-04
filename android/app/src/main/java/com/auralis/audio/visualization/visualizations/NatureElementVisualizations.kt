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
 * 14 new Nature & Elements visualizations (+2 existing = 16 NATURE_ELEMENTS total).
 */
object NatureElementVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        auroraBorealisCurtains(),
        thunderstormLightning(),
        wildfireEmberSparks(),
        oceanTideHorizon(),
        windSweptDunes(),
        frostCrystalGrowth(),
        northernPineSilhouette(),
        waterfallMistCascade(),
        solarEclipseHorizon(),
        monsoonRainCurtain(),
        volcanicAshPlume(),
        bioluminescentFireflies(),
        glacialIceFractures(),
        canyonSunsetContours()
    )

    private fun natureDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.DREAMSCAPES),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.AURORA,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.NATURE_AURORA,
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.B_SPECTRUM,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(
            palette = palette,
            trailDecay = 0.68f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.NATURE_ELEMENTS,
        secondaryCategories = secondary,
        searchTags = listOf("nature", "elements", "organic", "landscape") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5),
        customParameterDefs = customParams
    )

    private fun auroraBorealisCurtains() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_aurora_borealis_curtains",
            name = "Aurora Borealis Ribbons",
            description = "Shimmering polar magnetosphere curtains drifting vertically with spectral energy.",
            tags = listOf("aurora", "northern lights", "polar"),
            palette = AuralisColorPalette.AURORA,
            customParams = listOf(VisualizationSpecificParamDef("curtain_height", "Curtain Stretch", 0.5f, 2.0f, 1.1f))
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float sp = sampleSpectrum(uv.x) * sens;
                float wave = sin(uv.x * 5.2 + uTime * 0.45 + fbm2(vec2(uv.x * 3.0, uTime * 0.2)) * 3.2);
                float baseY = 0.35 + 0.14 * wave;
                float distAbove = max(uv.y - baseY, 0.0);
                float rays = 0.55 + 0.45 * noise2(vec2(uv.x * 28.0 + uTime * 0.3, uv.y * 2.0 - uTime * 0.6));
                float curtain = smoothstep(-0.03, 0.05, uv.y - baseY) * exp(-distAbove * (3.2 / max(uCustom0.x, 0.4)));
                float lum = curtain * rays * (0.65 + sp * 0.85 + uPulse.x * 0.25);
                vec3 col = mix(uColBg, samplePalette(uv.x * 0.6 + distAbove), clamp(lum, 0.0, 1.0));
                col += uColAccent * exp(-abs(uv.y - baseY) * 32.0) * (0.4 + sp * 0.5) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun thunderstormLightning() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_thunderstorm_lightning",
            name = "Thunderstorm Arc Discharge",
            description = "Forking jagged lightning bolts illuminating storm clouds sharply on transient peaks.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.WAVEFORMS),
            tags = listOf("lightning", "thunder", "storm", "arc"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                float cloud = fbm2(p * 3.0 + vec2(uTime * 0.15, 0.0));
                float flash = clamp(uPulse.y * 0.9 + uPulse.x * 0.5, 0.0, 1.2);
                float w = sampleWaveMono(vUv.y) * 0.28 * sens;
                float boltDist = abs(p.x - w - (fbm2(vec2(vUv.y * 12.0, floor(uTime * 8.0))) - 0.5) * 0.25);
                float bolt = exp(-boltDist * (28.0 - uParams2.z * 8.0)) * (0.35 + flash);
                vec3 col = mix(uColBg, uColSecondary * 0.4, cloud * (0.4 + flash * 0.8)) + mix(uColPrimary, uColAccent, bolt) * bolt * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun wildfireEmberSparks() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_wildfire_ember_sparks",
            name = "Bonfire Flame & Embers",
            description = "Buoyant turbulent flame tongues throwing luminous embers upward on bass hits.",
            secondary = setOf(VisualizationMainCategory.PARTICLES, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("fire", "flame", "embers"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float xOff = (uv.x - 0.5) * 2.2;
                float flameHeight = 0.42 + uAudio.x * 0.35 * sens + sampleSpectrum(uv.x) * 0.18 * sens;
                float n = fbm2(vec2(uv.x * 5.0, uv.y * 4.0 - uTime * 1.9));
                float fire = smoothstep(flameHeight + 0.25, 0.05, uv.y + abs(xOff) * 0.55 - n * 0.35);
                float sparks = pow(hash21(floor(vec2(uv.x * 55.0, uv.y * 45.0 - uTime * 9.0))), 20.0) * (0.4 + uPulse.x);
                vec3 col = mix(uColBg, mix(uColPrimary, uColAccent, fire), fire) + uColAccent * sparks;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun oceanTideHorizon() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_ocean_tide_horizon",
            name = "Oceanic Swell Horizon",
            description = "Layered ocean wave crests catching moonlight speculars across bass swells.",
            secondary = setOf(VisualizationMainCategory.UNDERWATER, VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("ocean", "waves", "tide", "sea"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec3 col = mix(uColBg, uColSecondary * 0.25, uv.y);
                for (int i = 0; i < 5; i++) {
                    float fi = float(i);
                    float sp = sampleSpectrum(fi * 0.18 + 0.05) * sens;
                    float crestY = 0.52 - fi * 0.09 + 0.035 * sin(uv.x * (4.0 + fi * 1.5) + uTime * (0.9 + fi * 0.25) + fi) + sp * 0.05;
                    float below = smoothstep(crestY + 0.012, crestY - 0.012, uv.y);
                    float foam = exp(-abs(uv.y - crestY) * 55.0);
                    col = mix(col, samplePalette(fi * 0.2) * (0.35 + (4.0 - fi) * 0.12), below * 0.78);
                    col += uColAccent * foam * (0.35 + uAudio.z * 0.45 * sens);
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun windSweptDunes() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_wind_swept_dunes",
            name = "Desert Dune Silhouettes",
            description = "Smooth sculpted desert dune ridges shifting softly with warm midrange harmonics.",
            tags = listOf("desert", "dunes", "ridges"),
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.SPECTRUM_MOUNTAIN
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec3 col = mix(uColBg, uColAccent * 0.32, pow(uv.y, 1.4));
                for (int i = 0; i < 4; i++) {
                    float fi = float(i);
                    float sp = sampleSpectrum(uv.x * 0.5 + fi * 0.1) * sens;
                    float ridge = 0.62 - fi * 0.13 + 0.07 * sin(uv.x * 2.8 + fi * 1.7 + uTime * 0.18) + sp * 0.07;
                    float mask = smoothstep(ridge + 0.008, ridge - 0.008, uv.y);
                    float rim = exp(-abs(uv.y - ridge) * 45.0);
                    col = mix(col, mix(uColBg, uColPrimary, 0.35 + fi * 0.18), mask);
                    col += uColSecondary * rim * 0.35;
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun frostCrystalGrowth() = geomEntry(
        descriptor = natureDesc(
            id = "nature_frost_crystal_growth",
            name = "Dendritic Frost Crystals",
            description = "Hexagonal winter ice dendrites branching outward smoothly with treble shimmer.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.FRACTALS, VisualizationMainCategory.KALEIDOSCOPE),
            tags = listOf("frost", "ice", "dendrite", "crystal"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.78f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val arms = 6
        val subCount = (5 * toolkit.workloadScale * config.density.coerceIn(0.6f, 1.3f)).roundToInt().coerceIn(3, 7)
        val thick = 0.006f * config.thickness
        val rot = animTimeSec * config.rotation * 0.25f

        for (a in 0 until arms) {
            val baseAng = rot + a * (2f * PI.toFloat() / arms)
            val len = (0.68f + audio.bass * 0.16f * config.sensitivity) * config.scale
            val ex = cos(baseAng) * len / aspect
            val ey = sin(baseAng) * len
            GlColorMath.samplePalette3(a / 6f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(0f, 0f, ex, ey, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.9f)

            for (s in 1..subCount) {
                val frac = s.toFloat() / (subCount + 1)
                val sx = cos(baseAng) * len * frac / aspect
                val sy = sin(baseAng) * len * frac
                val band = audio.logBands[(frac * 110f).toInt().coerceIn(0, 127)] * config.sensitivity
                val branchLen = (1f - frac * 0.55f) * (0.14f + band * 0.12f) * config.scale
                for (side in listOf(-1f, 1f)) {
                    val bAng = baseAng + side * (PI.toFloat() / 3f)
                    val bx = sx + cos(bAng) * branchLen / aspect
                    val by = sy + sin(bAng) * branchLen
                    geom.addThickSegment(sx, sy, bx, by, thick * 0.7f, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.85f)
                }
            }
        }
    }

    private fun northernPineSilhouette() = hybridEntry(
        descriptor = natureDesc(
            id = "nature_northern_pine_silhouette",
            name = "Alpine Skyline & Skyglow",
            description = "Starry twilight skyglow hovering above crisp harmonic mountain & pine ridge silhouettes.",
            tech = VisualizationRenderTech.OPENGL_ES_HYBRID,
            tags = listOf("alpine", "skyline", "mountains", "pine"),
            palette = AuralisColorPalette.EMERALD,
            motif = VisualizationThumbnailMotif.SPECTRUM_MOUNTAIN
        ),
        additiveGeometryOverlay = false,
        backgroundFragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float skyGlow = exp(-abs(uv.y - 0.42) * 3.5) * (0.5 + uAudio.x * 0.6 * sens);
                float stars = pow(hash21(floor(uv * 160.0)), 22.0) * smoothstep(0.35, 0.9, uv.y);
                vec3 col = mix(uColBg, uColPrimary * 0.65, skyGlow) + uColAccent * stars * (0.5 + uAudio.z * sens);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    ) { _, toolkit, audio, config, _ ->
        val geom = toolkit.geometry
        val cols = 48
        val stepX = 2f / cols
        for (i in 0 until cols) {
            val u = i.toFloat() / cols
            val band = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
            val top = -0.58f + band * 0.45f * config.scale + 0.08f * sin(u * 14f)
            val x0 = -1f + i * stepX
            geom.addQuadGradientY(x0, x0 + stepX + 0.002f, -1f, top, 0.02f, 0.04f, 0.05f, 0.96f, 0.04f, 0.09f, 0.10f, 0.94f)
        }
    }

    private fun waterfallMistCascade() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_waterfall_mist_cascade",
            name = "Waterfall Mist Cascade",
            description = "Cascading vertical water curtains foaming into radiant spectral mist at the basin.",
            secondary = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.UNDERWATER),
            tags = listOf("waterfall", "mist", "cascade"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float sp = sampleSpectrum(uv.x) * sens;
                float stream = fbm2(vec2(uv.x * (10.0 + uParams0.z * 6.0), uv.y * 2.5 + uTime * (1.8 + sp * 1.2)));
                float mist = exp(-abs(uv.y - 0.16) * 7.5) * (0.5 + uAudio.x * 0.8 * sens);
                float curtain = smoothstep(0.25, 0.85, stream) * smoothstep(0.08, 0.4, uv.y);
                vec3 col = mix(uColBg, samplePalette(uv.x * 0.5 + stream * 0.4), curtain * 0.8) + uColAccent * mist * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun solarEclipseHorizon() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_solar_eclipse_horizon",
            name = "Total Eclipse Diamond Ring",
            description = "Dark lunar silhouette framed by a pulsating spectral solar corona and diamond flare.",
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("eclipse", "corona", "diamond"),
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.SPATIAL_ORBIT
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float sp = sampleSpectrum(fract(abs(ang) / 3.14159)) * sens;
                float outerGlow = exp(-max(r - 0.25, 0.0) * 8.0) * (0.45 + sp * 0.8 + uPulse.x * 0.5);
                float diamond = exp(-length(p - vec2(0.18, 0.16)) * 16.0) * (0.6 + uPulse.y * 0.9);
                float moon = smoothstep(0.22, 0.24, r);
                vec3 col = mix(uColBg, samplePalette(ang * 0.15 + r), outerGlow * moon) + uColAccent * diamond * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun monsoonRainCurtain() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_monsoon_rain_curtain",
            name = "Monsoon Night Rain",
            description = "Slanted rain streaks falling smoothly through diffused neon reflections synced to treble.",
            secondary = setOf(VisualizationMainCategory.DREAMSCAPES, VisualizationMainCategory.CYBERPUNK),
            tags = listOf("rain", "monsoon", "night"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec2 tilted = vec2(uv.x + uv.y * 0.18, uv.y);
                float colX = floor(tilted.x * (48.0 + uParams0.z * 24.0));
                float rnd = hash21(vec2(colX, 9.3));
                float dropY = fract(tilted.y * 2.2 + uTime * (1.8 + rnd * 1.4 + uAudio.z * 0.9 * sens) + rnd * 12.0);
                float streak = smoothstep(0.72, 0.99, dropY) * exp(-abs(fract(tilted.x * (48.0 + uParams0.z * 24.0)) - 0.5) * 14.0);
                float puddle = exp(-abs(uv.y - 0.12) * 18.0) * (0.4 + uAudio.x * 0.6 * sens);
                vec3 col = mix(uColBg, samplePalette(rnd), streak * (0.55 + uAudio.z * 0.5 * sens)) + uColSecondary * puddle;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun volcanicAshPlume() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_volcanic_ash_plume",
            name = "Volcanic Lightning Plume",
            description = "Billowing dark ash clouds pierced intermittently by ember flashes and low-end rumble.",
            tags = listOf("volcano", "ash", "plume"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float n = fbm2(vec2(uv.x * 3.5, uv.y * 3.5 - uTime * 0.45));
                float glow = exp(-uv.y * 2.6) * (0.5 + uAudio.x * 0.9 * sens + uPulse.x * 0.6);
                vec3 col = mix(uColBg, samplePalette(n * 0.8), smoothstep(0.25, 0.9, n) * glow);
                col += uColAccent * pow(n, 3.0) * uPulse.y * 0.7 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun bioluminescentFireflies() = geomEntry(
        descriptor = natureDesc(
            id = "nature_bioluminescent_fireflies",
            name = "Bioluminescent Fireflies",
            description = "Drifting warm forest fireflies brightening gracefully in response to melodic mid frequencies.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.PARTICLES, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("fireflies", "forest", "bioluminescent"),
            palette = AuralisColorPalette.EMERALD,
            motif = VisualizationThumbnailMotif.PARTICLE_SWARM
        ),
        trailScale = 0.84f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val count = (64 * toolkit.workloadScale * config.particleCount.coerceIn(0.4f, 1.8f)).roundToInt().coerceIn(28, 128)
        for (i in 0 until count) {
            val fi = i.toFloat()
            val band = audio.logBands[(i * 2) % 128] * config.sensitivity
            val x = sin(animTimeSec * (0.35f + (i % 7) * 0.06f) + fi * 1.9f) * 0.88f / aspect
            val y = cos(animTimeSec * (0.28f + (i % 5) * 0.07f) + fi * 2.3f) * 0.82f
            val blink = 0.35f + 0.65f * kotlin.math.abs(sin(animTimeSec * 1.4f + fi))
            GlColorMath.samplePalette3(fi / count, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addPoint(x, y, (8f + band * 18f) * blink, rgbTmp[0], rgbTmp[1], rgbTmp[2], (blink * 0.9f).coerceIn(0.2f, 1f))
        }
    }

    private fun glacialIceFractures() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_glacial_ice_fractures",
            name = "Glacial Voronoi Fractures",
            description = "Crystalline polar ice plates splitting cleanly with sparkling refractions on snare hits.",
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.UNDERWATER),
            tags = listOf("glacier", "ice", "voronoi"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (4.0 + uParams0.z * 2.0);
                float sens = uParams0.y;
                vec2 i = floor(p);
                vec2 f = fract(p);
                float md = 8.0;
                float md2 = 8.0;
                for (int y = -1; y <= 1; y++) {
                    for (int x = -1; x <= 1; x++) {
                        vec2 g = vec2(float(x), float(y));
                        vec2 o = vec2(hash21(i + g), hash21(i + g + 17.3));
                        o = 0.5 + 0.4 * sin(uTime * 0.5 + 6.2831 * o);
                        float d = length(g + o - f);
                        if (d < md) { md2 = md; md = d; }
                        else if (d < md2) { md2 = d; }
                    }
                }
                float crack = exp(-(md2 - md) * 16.0) * (0.5 + uPulse.y * 0.8);
                vec3 col = mix(uColBg, samplePalette(md), 0.35 + uAudio.y * 0.35 * sens) + uColAccent * crack * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun canyonSunsetContours() = shaderEntry(
        descriptor = natureDesc(
            id = "nature_canyon_sunset_contours",
            name = "Terracotta Canyon Echo",
            description = "Layered desert canyon mesas pulsing softly against an ember twilight sun.",
            tags = listOf("canyon", "sunset", "terracotta"),
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.DREAM_HORIZON
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                float sens = uParams0.y;
                vec2 sunPos = vec2(0.5, 0.62 + uAudio.x * 0.05 * sens);
                float sun = exp(-length((uv - sunPos) * vec2(aspect, 1.0)) * 6.5);
                vec3 col = mix(uColBg, uColAccent * 0.85, sun * (0.7 + uPulse.x * 0.4));
                for (int i = 0; i < 4; i++) {
                    float fi = float(i);
                    float sp = sampleSpectrum(uv.x * 0.4 + fi * 0.2) * sens;
                    float h = 0.48 - fi * 0.10 + 0.05 * floor(sin(uv.x * 7.0 + fi) * 3.0) * 0.3 + sp * 0.05;
                    float mask = smoothstep(h + 0.01, h - 0.01, uv.y);
                    col = mix(col, mix(uColBg, uColPrimary, 0.25 + fi * 0.18), mask);
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
