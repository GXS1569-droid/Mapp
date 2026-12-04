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
 * 13 new Cosmic & Space visualizations (+3 existing = 16 COSMIC_SPACE total).
 */
object CosmicSpaceVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        spiralGalaxyArm(),
        blackHoleAccretion(),
        pulsarLighthouse(),
        nebulaDustClouds(),
        planetaryRingSystem(),
        supernovaShockShell(),
        constellationNetwork(),
        binaryStarEclipse(),
        cosmicRayShower(),
        asteroidBeltDrift(),
        solarCoronaFlares(),
        gravitationalLensing(),
        deepFieldQuasars()
    )

    private fun cosmicDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.PARTICLES),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.VIOLET,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.PARTICLE_ORBIT,
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.D_PARTICLE,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(
            palette = palette,
            trailDecay = 0.72f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.COSMIC_SPACE,
        secondaryCategories = secondary,
        searchTags = listOf("cosmic", "space", "stars", "galaxy") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5, circular = true),
        customParameterDefs = customParams
    )

    private fun spiralGalaxyArm() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_spiral_galaxy_arm",
            name = "Spiral Galaxy Arms",
            description = "Logarithmic galactic dust arms spinning around a radiant spectral core.",
            secondary = setOf(VisualizationMainCategory.PARTICLES, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("galaxy", "spiral", "nebula"),
            palette = AuralisColorPalette.AURORA,
            customParams = listOf(VisualizationSpecificParamDef("arm_count", "Spiral Arms", 2.0f, 6.0f, 3.0f))
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                p = rot2(uTime * 0.25 * uParams1.y) * p;
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float arms = floor(uCustom0.x);
                float spiral = sin(ang * arms + r * (9.0 + uParams0.z * 4.0) - uTime * 0.8);
                float dust = fbm2(p * 4.0 + vec2(uTime * 0.1));
                float sp = sampleSpectrum(clamp(r * 0.85, 0.0, 1.0)) * sens;
                float armGlow = smoothstep(-0.2, 0.95, spiral) * exp(-r * 2.2) * (0.6 + dust * 0.6 + sp * 0.55);
                float core = exp(-r * 9.0) * (0.8 + uPulse.x * 0.7);
                vec3 col = mix(uColBg, samplePalette(r + dust * 0.3), armGlow) + uColAccent * core * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun blackHoleAccretion() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_black_hole_accretion",
            name = "Event Horizon Accretion",
            description = "Relativistic glowing accretion disk curving above and below a dark event horizon.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.WORLDS_3D_TUNNELS),
            tags = listOf("black hole", "accretion", "horizon"),
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.SPATIAL_ORBIT
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                vec2 q = vec2(p.x, p.y * 2.35);
                float rDisk = length(q);
                float rSphere = length(p);
                float sens = uParams0.y;
                float ang = atan(q.y, q.x + 1e-5);
                float swirl = fbm2(vec2(ang * 2.0 + uTime * 1.6, rDisk * 8.0));
                float disk = exp(-abs(rDisk - 0.42) * 14.0) * (0.6 + swirl * 0.8 + uAudio.x * 0.6 * sens);
                float halo = exp(-abs(rSphere - 0.21) * 18.0) * (0.5 + uPulse.x * 0.7);
                float holeMask = smoothstep(0.16, 0.20, rSphere);
                vec3 col = mix(uColBg, samplePalette(rDisk + swirl * 0.3), (disk + halo) * holeMask);
                col += uColAccent * halo * holeMask * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun pulsarLighthouse() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_pulsar_lighthouse",
            name = "Neutron Pulsar Beams",
            description = "Rapidly spinning magnetosphere beams sweeping across frequency-reactive starlight.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("pulsar", "neutron", "beams"),
            palette = AuralisColorPalette.ICE_BLUE,
            motif = VisualizationThumbnailMotif.LIGHT_BEAMS
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float rot = uTime * (1.8 * uParams1.y) + uPulse.x * 0.25;
                float beam = pow(abs(cos(ang - rot)), 14.0) * exp(-r * 1.1);
                float ring = exp(-abs(r - (0.28 + uAudio.x * 0.14 * sens)) * 22.0);
                vec3 col = mix(uColBg, samplePalette(r * 0.7), beam * (0.75 + uAudio.y * 0.6 * sens) + ring * 0.6);
                col += uColAccent * exp(-r * 11.0) * (0.7 + uPulse.x * 0.7) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun nebulaDustClouds() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_nebula_dust_clouds",
            name = "Carina Nebula Veil",
            description = "Layered ionized cosmic gas curtains illuminated softly by harmonic spectrum overtones.",
            secondary = setOf(VisualizationMainCategory.DREAMSCAPES, VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("nebula", "carina", "gas"),
            palette = AuralisColorPalette.VIOLET,
            motif = VisualizationThumbnailMotif.DREAM_HORIZON
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (1.8 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                float n1 = fbm2(p + vec2(uTime * 0.08, -uTime * 0.05));
                float n2 = fbm2(p * 2.1 - vec2(uTime * 0.11, uTime * 0.06) + n1 * 0.9);
                float sp = sampleSpectrum(fract(n2)) * sens;
                float cloud = smoothstep(0.25, 0.88, n2 + sp * 0.28);
                float stars = pow(hash21(floor(vUv * 180.0)), 24.0) * (0.5 + uAudio.z * 0.9 * sens);
                vec3 col = mix(uColBg, samplePalette(n1 * 0.8 + n2 * 0.4), cloud * 0.85) + uColAccent * stars;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun planetaryRingSystem() = hybridEntry(
        descriptor = cosmicDesc(
            id = "cosmic_planetary_ring_system",
            name = "Saturnian Harmonic Rings",
            description = "Glowing procedural gas giant encircled by inclined spectral ring divisions.",
            tech = VisualizationRenderTech.OPENGL_ES_HYBRID,
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("planet", "saturn", "rings", "orbit"),
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.SPATIAL_ORBIT
        ),
        backgroundFragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float body = smoothstep(0.22, 0.19, r);
                float bands = 0.5 + 0.5 * sin(p.y * 28.0 + fbm2(p * 8.0) * 3.0);
                vec3 col = mix(uColBg, mix(uColPrimary, uColSecondary, bands), body * 0.85);
                col += uColAccent * exp(-abs(r - 0.205) * 36.0) * (0.4 + uPulse.x * 0.5) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    ) { _, toolkit, audio, config, animTimeSec ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rings = (8 * toolkit.workloadScale * config.density.coerceIn(0.6f, 1.4f)).roundToInt().coerceIn(5, 14)
        val thick = 0.0055f * config.thickness
        val tilt = 0.36f + 0.08f * sin(animTimeSec * 0.4f)
        val rgb = FloatArray(3)
        for (i in 0 until rings) {
            val u = i.toFloat() / rings
            val band = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
            val rx = (0.32f + u * 0.44f + band * 0.06f) * config.scale
            val ry = rx * tilt
            GlColorMath.samplePalette3(u + animTimeSec * config.colorCycleSpeed * 0.06f, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgb)
            val segs = 40
            for (s in 0 until segs) {
                val a0 = animTimeSec * 0.2f * config.rotation + s * (2f * PI.toFloat() / segs)
                val a1 = animTimeSec * 0.2f * config.rotation + (s + 1) * (2f * PI.toFloat() / segs)
                geom.addThickSegment(
                    cos(a0) * rx / aspect, sin(a0) * ry,
                    cos(a1) * rx / aspect, sin(a1) * ry,
                    thick, aspect, rgb[0], rgb[1], rgb[2], (0.55f + band * 0.45f).coerceIn(0.35f, 1f)
                )
            }
        }
    }

    private fun supernovaShockShell() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_supernova_shock_shell",
            name = "Supernova Shock Shell",
            description = "Expanding filamentous supernova remnant glowing hotly at shock-front boundaries.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.PARTICLES),
            tags = listOf("supernova", "shockwave", "remnant"),
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.PARTICLE_BURST
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float n = fbm2(vec2(ang * 3.0, r * 6.0 - uTime * 0.9));
                float shellR = 0.25 + fract(uTime * 0.25) * 0.55 + uAudio.x * 0.14 * sens;
                float shell = exp(-abs(r - shellR + (n - 0.5) * 0.16) * 18.0);
                float sp = sampleSpectrum(fract(abs(ang) / 3.14159)) * sens;
                vec3 col = mix(uColBg, samplePalette(n + r), shell * (0.7 + sp * 0.6));
                col += uColAccent * exp(-r * 6.5) * (0.5 + uPulse.x * 0.8) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun constellationNetwork() = geomEntry(
        descriptor = cosmicDesc(
            id = "cosmic_constellation_network",
            name = "Harmonic Constellation Map",
            description = "Audio-coupled celestial star nodes dynamically linking when orbital proximity peaks.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.PARTICLES, VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("constellation", "stars", "network", "graph"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.70f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val count = (26 * toolkit.workloadScale * config.density.coerceIn(0.6f, 1.4f)).roundToInt().coerceIn(14, 42)
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        val thick = 0.004f * config.thickness
        for (i in 0 until count) {
            val fi = i.toFloat()
            val band = audio.logBands[(i * 4) % 128] * config.sensitivity
            val orb = (0.18f + (i % 7) * 0.10f + band * 0.08f) * config.scale
            val ang = animTimeSec * (0.25f + (i % 5) * 0.09f) * config.rotation + fi * 1.15f
            xs[i] = cos(ang) * orb / aspect
            ys[i] = sin(ang * 1.13f + fi * 0.3f) * orb
            GlColorMath.samplePalette3(fi / count, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addPoint(xs[i], ys[i], (7f + band * 14f).coerceIn(5f, 24f), rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.95f)
        }
        val thresholdSq = 0.28f * 0.28f * config.scale * config.scale
        for (i in 0 until count) {
            for (j in i + 1 until count) {
                val dx = (xs[i] - xs[j]) * aspect
                val dy = ys[i] - ys[j]
                val d2 = dx * dx + dy * dy
                if (d2 < thresholdSq) {
                    val alpha = (1f - d2 / thresholdSq) * (0.35f + audio.mid * 0.45f)
                    GlColorMath.samplePalette3((i + j) * 0.03f, 0f,
                        config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                    geom.addThickSegment(xs[i], ys[i], xs[j], ys[j], thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], alpha.coerceIn(0.05f, 0.85f))
                }
            }
        }
    }

    private fun binaryStarEclipse() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_binary_star_eclipse",
            name = "Binary Star Corona",
            description = "Dual orbiting stellar bodies exchanging tidal plasma filaments across stereo channels.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("binary", "stars", "eclipse", "corona"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float sep = 0.28 + uPulse.z * 0.22;
                float a = uTime * (0.9 * uParams1.y);
                vec2 c1 = vec2(cos(a), sin(a)) * sep;
                vec2 c2 = -c1;
                float l1 = (0.04 + uAudio.x * 0.045 * sens) / max(dot(p - c1, p - c1), 0.004);
                float l2 = (0.04 + uAudio.z * 0.045 * sens) / max(dot(p - c2, p - c2), 0.004);
                float bridge = exp(-sdSegment(p, c1, c2) * 14.0) * (0.35 + uAudio.y * 0.8 * sens);
                vec3 col = uColBg + uColPrimary * l1 * 0.35 + uColSecondary * l2 * 0.35 + uColAccent * bridge * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cosmicRayShower() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_cosmic_ray_shower",
            name = "Cosmic Ray Cascade",
            description = "High-energy diagonal Cherenkov particle streaks triggered by high-frequency transients.",
            tags = listOf("cosmic ray", "streaks", "cherenkov"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                p = rot2(0.45 + 0.15 * uParams1.y) * p;
                float sens = uParams0.y;
                float colId = floor(p.x * (16.0 + uParams0.z * 12.0));
                float xLocal = abs(fract(p.x * (16.0 + uParams0.z * 12.0)) - 0.5);
                float rnd = hash21(vec2(colId, 5.1));
                float yMove = fract(p.y * 1.4 + uTime * (1.2 + rnd * 1.8) + rnd * 7.0);
                float streak = smoothstep(0.6, 0.99, yMove) * exp(-xLocal * 12.0);
                float sp = sampleSpectrum(rnd) * sens;
                vec3 col = mix(uColBg, samplePalette(rnd + uAudio.z * 0.25), streak * (0.5 + sp * 0.9 + uPulse.y * 0.5));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun asteroidBeltDrift() = geomEntry(
        descriptor = cosmicDesc(
            id = "cosmic_asteroid_belt_drift",
            name = "Orbital Asteroid Belt",
            description = "Elliptical Keplerian particle ring rotating around a central acoustic gravity anchor.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            tags = listOf("asteroid", "belt", "kepler"),
            palette = AuralisColorPalette.EMBER
        ),
        trailScale = 0.78f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val count = (120 * toolkit.workloadScale * config.particleCount.coerceIn(0.4f, 1.8f)).roundToInt().coerceIn(50, 260)
        for (i in 0 until count) {
            val fi = i.toFloat()
            val band = audio.logBands[i % 128] * config.sensitivity
            val radius = (0.34f + ((i * 19) % 100) / 250f + band * 0.07f) * config.scale
            val speed = (0.4f / radius.coerceAtLeast(0.2f)) * (if (config.rotation == 0f) 0.5f else config.rotation)
            val ang = animTimeSec * speed + fi * 2.3999f
            val x = cos(ang) * radius / aspect
            val y = sin(ang) * radius * 0.62f
            GlColorMath.samplePalette3(fi / count, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addPoint(x, y, (4f + band * 12f).coerceIn(3f, 20f), rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.9f)
        }
    }

    private fun solarCoronaFlares() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_solar_corona_flares",
            name = "Solar Prominence Flares",
            description = "Magnetic plasma loops erupting outward from a glowing solar photosphere on drum hits.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.NATURE_ELEMENTS),
            tags = listOf("solar", "sun", "flares", "corona"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float sp = sampleSpectrum(fract(abs(ang) / 3.14159)) * sens;
                float flare = fbm2(vec2(cos(ang) * 3.0, sin(ang) * 3.0) + vec2(r * 4.0 - uTime * 0.8));
                float corona = exp(-max(r - 0.22, 0.0) * (5.2 - flare * 2.5 - sp * 1.4));
                float disc = smoothstep(0.23, 0.19, r);
                vec3 col = mix(uColBg, samplePalette(flare * 0.9 + r * 0.5), corona * 0.85) + uColAccent * disc * (0.85 + uPulse.x * 0.4);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun gravitationalLensing() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_gravitational_lensing",
            name = "Einstein Ring Lensing",
            description = "Spacetime mass distortion bending a background starfield into luminous Einstein arcs.",
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("einstein", "lensing", "gravity"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                vec2 center = touchCenteredAspect() * (0.4 * uTouch.z);
                vec2 d = p - center;
                float r = max(length(d), 0.04);
                float sens = uParams0.y;
                float rs = 0.22 + uAudio.x * 0.09 * sens;
                vec2 lensed = d * (1.0 - (rs * rs) / (r * r));
                vec2 grid = lensed * 12.0 + vec2(uTime * 0.35, 0.0);
                float stars = pow(hash21(floor(grid)), 16.0);
                float einsteinRing = exp(-abs(r - rs) * 28.0) * (0.6 + uPulse.x * 0.7);
                vec3 col = mix(uColBg, samplePalette(r + stars), stars * 0.9) + uColAccent * einsteinRing * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun deepFieldQuasars() = shaderEntry(
        descriptor = cosmicDesc(
            id = "cosmic_deep_field_quasars",
            name = "Deep Field Quasar Jets",
            description = "Multi-parallax star clusters pulsing quietly alongside twin relativistic quasar jets.",
            secondary = setOf(VisualizationMainCategory.DREAMSCAPES, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("quasar", "deep field", "stars"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                vec3 col = uColBg;
                for (int layer = 0; layer < 3; layer++) {
                    float fl = float(layer) + 1.0;
                    vec2 g = p * (14.0 * fl) + vec2(uTime * 0.12 * fl, -uTime * 0.08 * fl);
                    vec2 cell = floor(g);
                    vec2 f = fract(g) - 0.5;
                    float rnd = hash21(cell + fl * 17.3);
                    if (rnd > 0.78) {
                        float sp = sampleSpectrum(rnd) * sens;
                        float star = exp(-length(f) * 9.0) * (0.4 + sp * 0.9);
                        col += samplePalette(rnd) * star;
                    }
                }
                float jet = exp(-abs(p.x - p.y * 0.4) * 28.0) * exp(-length(p) * 1.4) * (0.4 + uAudio.x * 0.8 * sens);
                col += uColAccent * jet * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
