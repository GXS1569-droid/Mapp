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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * +10 CYBERPUNK (2 -> 12)
 * +7 RETRO_VINTAGE (3 -> 10)
 */
object CyberpunkAndRetroExpansionVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        // 10 Cyberpunk
        cyberOutrunSunsetSkyline(),
        cyberNeonRainStreet(),
        cyberChromeSunHorizon(),
        cyberMechaHudCrosshair(),
        cyberHoloCityWireframe(),
        cyberCircuitBoardTrace(),
        cyberSynthHighway(),
        cyberLaserSecurityGrid(),
        cyberKatanaSlashArcs(),
        cyberOverdriveCore(),

        // 7 Retro & Vintage
        retroCassetteReelMeters(),
        retroArcadeAsteroids(),
        retroVinylTurntableStrobe(),
        retroNixieTubeGlow(),
        retro8BitSpriteBars(),
        retroSonarRadarSweep(),
        retroVectrexStarburst()
    )

    private fun cyberDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        palette: AuralisColorPalette = AuralisColorPalette.CYBERPUNK,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.CYBER_CITY,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS),
        tags: List<String> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.G_RETRO_DIGITAL,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_3D,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.65f, depthPerspective = 1.2f),
        primaryCategory = VisualizationMainCategory.CYBERPUNK,
        secondaryCategories = secondary,
        searchTags = listOf("cyberpunk", "synthwave", "neon", "outrun") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5)
    )

    private fun retroDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        palette: AuralisColorPalette = AuralisColorPalette.EMBER,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.RETRO_VECTOR,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
        tags: List<String> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.G_RETRO_DIGITAL,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.GEOMETRY_3D,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.64f),
        primaryCategory = VisualizationMainCategory.RETRO_VINTAGE,
        secondaryCategories = secondary,
        searchTags = listOf("retro", "vintage", "arcade", "analog") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5)
    )

    // --- 10 CYBERPUNK ---
    private fun cyberOutrunSunsetSkyline() = shaderEntry(
        descriptor = cyberDesc(
            id = "cyber_outrun_sunset_skyline",
            name = "Outrun Skyline Sunset",
            description = "Iconic slatted synthwave sun rising behind neon metropolis towers and racing grid.",
            tags = listOf("sunset", "skyline", "towers")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec2 p = (uv - vec2(0.5, 0.56)) * vec2(aspect, 1.0);
                float rSun = length(p);
                float slats = step(0.18, fract(uv.y * 22.0)) + step(0.62, uv.y);
                float sunMask = smoothstep(0.27, 0.25, rSun) * clamp(slats, 0.0, 1.0);
                vec3 sunCol = mix(uColPrimary, uColAccent, smoothstep(0.32, 0.78, uv.y));
                float bldgH = 0.36 + 0.16 * hash21(vec2(floor(uv.x * 24.0), 1.0)) + sampleSpectrum(floor(uv.x * 24.0) / 24.0) * 0.14 * sens;
                float isSky = step(0.46, uv.y);
                float tower = step(0.46, uv.y) * step(uv.y, bldgH);
                float gridY = max(0.46 - uv.y, 0.008);
                float z = 0.25 / gridY;
                float grid = exp(-min(abs(fract((uv.x - 0.5) * z * 2.4) - 0.5), abs(fract(z - uTime * 2.5) - 0.5)) * 14.0) * step(uv.y, 0.46);
                vec3 col = mix(uColBg, sunCol, sunMask * isSky);
                col = mix(col, uColBg * 0.5, tower);
                col += uColSecondary * grid * (0.65 + uPulse.x * 0.6) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cyberNeonRainStreet() = shaderEntry(
        descriptor = cyberDesc(
            id = "cyber_neon_rain_street",
            name = "Neo-Tokyo Rain Reflections",
            description = "Vertical neon signage streaks reflected across rain-slicked asphalt ripples.",
            palette = AuralisColorPalette.NEON,
            tags = listOf("rain", "reflections", "neon")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float col = floor(uv.x * 22.0);
                float rnd = hash21(vec2(col, 3.1));
                float sp = sampleSpectrum(col / 22.0) * sens;
                float signGlow = exp(-abs(fract(uv.x * 22.0) - 0.5) * 9.0) * smoothstep(0.15, 0.78, sp + rnd * 0.35);
                float rip = sin(uv.y * 85.0 - uTime * 3.0) * 0.025 * step(uv.y, 0.42);
                vec3 c = mix(uColBg, samplePalette(rnd + rip * 4.0), signGlow * (0.6 + uPulse.x * 0.5));
                fragColor = vec4(clamp(c * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cyberChromeSunHorizon() = shaderEntry(
        descriptor = cyberDesc(
            id = "cyber_chrome_sun_horizon",
            name = "Chrome Horizon Grid",
            description = "Mirror-chrome perspective horizon reflecting glowing laser mountains and spectrum arcs.",
            palette = AuralisColorPalette.ICE_BLUE,
            tags = listOf("chrome", "horizon", "grid")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float symY = max(abs(uv.y - 0.5), 0.015);
                float z = 0.22 / symY;
                float gx = abs(fract((uv.x - 0.5) * z * 2.2) - 0.5);
                float gz = abs(fract(z - uTime * 2.8) - 0.5);
                float grid = exp(-min(gx, gz) * 16.0);
                float sp = sampleSpectrum(uv.x) * sens;
                float peak = exp(-abs(symY - sp * 0.25) * 28.0);
                vec3 col = mix(uColBg, samplePalette(z * 0.08 + uv.x * 0.3), grid * 0.8 + peak * 0.9);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cyberMechaHudCrosshair() = geomEntry(
        descriptor = cyberDesc(
            id = "cyber_mecha_hud_crosshair",
            name = "Cybernetic Target HUD",
            description = "Rotating cybernetic reticle rings, rangefinder brackets, and peripheral spectrum ticks.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            motif = VisualizationThumbnailMotif.SPATIAL_RADAR,
            secondary = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("hud", "reticle", "cybernetic")
        ),
        trailScale = 0.55f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.007f * config.thickness
        val rot = animTimeSec * config.rotation * 0.6f
        val rInner = (0.28f + audio.bass * 0.08f * config.sensitivity) * config.scale
        val rOuter = (0.58f + audio.beatPulse * 0.06f) * config.scale
        GlColorMath.samplePalette3(0.25f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
        for (k in 0 until 4) {
            val a = rot + k * (kotlin.math.PI.toFloat() / 2f)
            geom.addRingSegment(0f, 0f, rInner, rInner + 0.02f, a - 0.35f, a + 0.35f, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            geom.addRingSegment(0f, 0f, rOuter, rOuter + 0.025f, -a - 0.25f, -a + 0.25f, aspect, rgbTmp[1], rgbTmp[2], rgbTmp[0], 0.90f)
        }
        for (t in 0 until 24) {
            val u = t / 24f
            val a = u * 2f * kotlin.math.PI.toFloat() - rot * 0.5f
            val band = audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity
            val r0 = rOuter + 0.04f
            val r1 = r0 + band * 0.22f
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(cos(a) * r0 / aspect, sin(a) * r0, cos(a) * r1 / aspect, sin(a) * r1, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
        }
    }

    private fun cyberHoloCityWireframe() = geomEntry(
        descriptor = cyberDesc(
            id = "cyber_holo_city_wireframe",
            name = "Hologram Cyber Skyline",
            description = "Perspective neon wireframe city blocks pulsing height dynamically across bass and mid.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.ARCHITECTURE, VisualizationMainCategory.WORLDS_3D_TUNNELS),
            tags = listOf("hologram", "skyline", "wireframe")
        ),
        trailScale = 0.52f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val cols = 16
        val thick = 0.006f * config.thickness
        val span = 1.76f
        val step = span / cols
        for (i in 0 until cols) {
            val u = i / (cols - 1f)
            val x = -span * 0.5f + i * step
            val band = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
            val h = (0.18f + ((i * 7) % 5) * 0.14f + band * 0.55f) * config.scale
            val w = step * 0.72f
            GlColorMath.samplePalette3(u + animTimeSec * 0.04f, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            val yB = -0.72f
            val yT = yB + h
            geom.addThickSegment(x, yB, x, yT, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
            geom.addThickSegment(x + w, yB, x + w, yT, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
            geom.addThickSegment(x, yT, x + w, yT, thick, aspect, rgbTmp[2], rgbTmp[0], rgbTmp[1], 0.96f)
        }
    }

    private fun cyberCircuitBoardTrace() = shaderEntry(
        descriptor = cyberDesc(
            id = "cyber_circuit_board_trace",
            name = "PCB Neon Logic Bus",
            description = "Orthogonal circuit trace pathways lighting up rapidly with transient data pulses.",
            palette = AuralisColorPalette.EMERALD,
            secondary = setOf(VisualizationMainCategory.GLITCH_DIGITAL),
            tags = listOf("circuit", "pcb", "traces")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (7.0 + uParams0.z * 3.0);
                vec2 id = floor(p);
                vec2 f = fract(p) - 0.5;
                float rnd = hash21(id);
                float d = (rnd > 0.5) ? abs(f.x - f.y) : abs(f.x + f.y);
                float trace = exp(-d * 18.0);
                float node = exp(-length(f) * 14.0) * step(0.65, rnd);
                float pulse = 0.5 + 0.5 * sin(uTime * 4.0 + id.x + id.y);
                float sp = sampleSpectrum(rnd) * uParams0.y;
                vec3 col = mix(uColBg, samplePalette(rnd), (trace * pulse + node) * (0.55 + sp * 0.75));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cyberSynthHighway() = shaderEntry(
        descriptor = cyberDesc(
            id = "cyber_synth_highway",
            name = "Midnight Synth Highway",
            description = "Curving futuristic neon expressway dashing beneath glowing synthwave lane markers.",
            tags = listOf("highway", "road", "outrun")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float py = max(0.55 - uv.y, 0.01);
                float z = 0.25 / py;
                float curve = sin(z * 0.25 - uTime * 1.4) * 0.22;
                float roadX = (uv.x - 0.5 - curve * (0.55 - uv.y)) * z;
                float edge = exp(-abs(abs(roadX) - 0.75) * 16.0);
                float dash = exp(-abs(roadX) * 24.0) * step(0.45, fract(z * 0.5 - uTime * 3.2));
                float horizon = exp(-abs(uv.y - 0.55) * 22.0) * (0.6 + uPulse.x * 0.6);
                vec3 col = mix(uColBg, uColPrimary, edge * step(uv.y, 0.55)) + uColAccent * (dash * step(uv.y, 0.55) + horizon);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cyberLaserSecurityGrid() = shaderEntry(
        descriptor = cyberDesc(
            id = "cyber_laser_security_grid",
            name = "Laser Vault Barrier",
            description = "Criss-crossing diagonal security laser beams flashing sharply on beat triggers.",
            palette = AuralisColorPalette.NEON,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("laser", "vault", "security")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                vec3 col = uColBg;
                for (int i = 0; i < 6; i++) {
                    float fi = float(i);
                    float ang = fi * 0.52 + sin(uTime * 0.6 + fi) * 0.25;
                    vec2 dir = vec2(cos(ang), sin(ang));
                    float d = abs(dot(p - vec2(sin(fi) * 0.2), vec2(-dir.y, dir.x)));
                    float sp = sampleSpectrum(fi * 0.16 + 0.05) * sens;
                    float beam = exp(-d * 42.0) * (0.45 + sp * 0.75 + uPulse.x * 0.4);
                    col += samplePalette(fi * 0.18) * beam * uParams1.z;
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cyberKatanaSlashArcs() = shaderEntry(
        descriptor = cyberDesc(
            id = "cyber_katana_slash_arcs",
            name = "Neon Blade Arcs",
            description = "High-velocity luminous crescent slashes sweeping smoothly around the soundstage.",
            palette = AuralisColorPalette.CYBERPUNK,
            tags = listOf("katana", "slash", "crescent")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                vec3 col = uColBg;
                for (int i = 0; i < 4; i++) {
                    float fi = float(i);
                    float rot = a + uTime * (1.8 + fi * 0.6) * ((i % 2 == 0) ? 1.0 : -1.0);
                    float arc = exp(-abs(r - (0.22 + fi * 0.13)) * 28.0) * smoothstep(-0.3, 0.8, sin(rot + fi));
                    col += samplePalette(fi * 0.25) * arc * (0.65 + uPulse.x * 0.5 + sampleSpectrum(fi * 0.22) * sens);
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cyberOverdriveCore() = shaderEntry(
        descriptor = cyberDesc(
            id = "cyber_overdrive_core",
            name = "Cyber Reactor Overdrive",
            description = "Spinning cyber-neon turbine blades pulsing rapidly with heavy electronic bass drops.",
            palette = AuralisColorPalette.NEON,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("turbine", "reactor", "overdrive")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5) + uTime * (1.2 + uAudio.x * 1.4 * uParams0.y);
                float blades = pow(abs(sin(a * 6.0 + r * 4.0)), 6.0) * exp(-r * 1.6);
                float rim = exp(-abs(r - 0.48) * 28.0);
                vec3 col = mix(uColBg, samplePalette(r * 1.2 + uPulse.x * 0.2), blades * 0.9 + rim * 0.7);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    // --- 7 RETRO & VINTAGE ---
    private fun retroCassetteReelMeters() = geomEntry(
        descriptor = retroDesc(
            id = "retro_cassette_reel_meters",
            name = "Analog Cassette Tape Reels",
            description = "Spinning twin vintage cassette spools synced with live playback dynamics and tape level bars.",
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.AUDIO_CONSOLE,
            tags = listOf("cassette", "tape", "spools", "analog")
        ),
        trailScale = 0.55f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.008f * config.thickness
        val rot = -animTimeSec * (1.4f + audio.rmsMono * 2.2f)
        val cxList = floatArrayOf(-0.42f / aspect, 0.42f / aspect)
        for (cIdx in 0..1) {
            val cx = cxList[cIdx]
            val r = (0.28f + audio.bass * 0.03f * config.sensitivity) * config.scale
            GlColorMath.samplePalette3(cIdx * 0.4f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            val segs = 28
            for (s in 0 until segs) {
                val a0 = s * (2f * kotlin.math.PI.toFloat() / segs)
                val a1 = (s + 1) * (2f * kotlin.math.PI.toFloat() / segs)
                geom.addRingSegment(cx, 0.08f, r, r + 0.018f, a0, a1, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            }
            for (tooth in 0 until 6) {
                val a = rot + tooth * (2f * kotlin.math.PI.toFloat() / 6f)
                geom.addThickSegment(cx + cos(a) * 0.06f / aspect, 0.08f + sin(a) * 0.06f,
                    cx + cos(a) * (r * 0.78f) / aspect, 0.08f + sin(a) * (r * 0.78f),
                    thick, aspect, rgbTmp[2], rgbTmp[0], rgbTmp[1], 0.94f)
            }
        }
        // Tape window bar at bottom
        val lvl = (audio.rmsMono * config.sensitivity * 1.3f).coerceIn(0.05f, 1f)
        geom.addQuadGradientY(-0.56f, -0.56f + lvl * 1.12f, -0.44f, -0.34f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.88f, rgbTmp[2], rgbTmp[0], rgbTmp[1], 0.95f)
    }

    private fun retroArcadeAsteroids() = geomEntry(
        descriptor = retroDesc(
            id = "retro_arcade_asteroids",
            name = "1979 Vector Asteroids",
            description = "Glowing monochrome vector polygons drifting and pulsing softly like classic vector CRT cabinets.",
            palette = AuralisColorPalette.ICE_BLUE,
            tags = listOf("asteroids", "vector", "crt", "1979")
        ),
        trailScale = 0.78f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rocks = 8
        val thick = 0.006f * config.thickness
        for (k in 0 until rocks) {
            val fk = k.toFloat()
            val band = audio.logBands[(k * 15) % 128] * config.sensitivity
            val cx = ((fk * 0.37f + animTimeSec * (0.12f + k % 3 * 0.05f)) % 2f - 1f) * 0.85f
            val cy = sin(fk * 2.1f + animTimeSec * 0.45f) * 0.65f
            val rad = (0.09f + (k % 3) * 0.05f + band * 0.08f) * config.scale
            val rot = animTimeSec * (0.5f + (k % 2) * 0.6f) * config.rotation
            GlColorMath.samplePalette3(fk / rocks, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            val sides = 7
            var px = 0f; var py = 0f; var fx = 0f; var fy = 0f
            for (s in 0 until sides) {
                val a = rot + s * (2f * kotlin.math.PI.toFloat() / sides)
                val jitter = 0.75f + 0.35f * sin(s * 2.7f + fk)
                val x = cx + cos(a) * rad * jitter / aspect
                val y = cy + sin(a) * rad * jitter
                if (s == 0) { fx = x; fy = y } else geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                px = x; py = y
            }
            geom.addThickSegment(px, py, fx, fy, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
        }
    }

    private fun retroVinylTurntableStrobe() = geomEntry(
        descriptor = retroDesc(
            id = "retro_vinyl_turntable_strobe",
            name = "Vinyl Grooves & Strobe Dots",
            description = "Spinning vinyl platter grooves ringed by beat-synced pitch-strobe dots and tonearm.",
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.SPATIAL_ORBIT,
            tags = listOf("vinyl", "turntable", "strobe", "record")
        ),
        trailScale = 0.58f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rot = animTimeSec * (1.8f + audio.bass * 0.5f) * (if (config.rotation == 0f) 0.6f else config.rotation)
        val rings = 8
        for (rIdx in 0 until rings) {
            val u = rIdx / rings.toFloat()
            val rad = (0.16f + u * 0.52f + audio.logBands[rIdx * 14] * 0.03f * config.sensitivity) * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            val segs = 32
            for (s in 0 until segs) {
                val a0 = rot + s * (2f * kotlin.math.PI.toFloat() / segs)
                val a1 = rot + (s + 0.7f) * (2f * kotlin.math.PI.toFloat() / segs)
                geom.addRingSegment(0f, 0f, rad, rad + 0.008f, a0, a1, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.85f)
            }
        }
        val dots = 36
        for (d in 0 until dots) {
            val a = rot + d * (2f * kotlin.math.PI.toFloat() / dots)
            val rD = 0.74f * config.scale
            geom.addPoint(cos(a) * rD / aspect, sin(a) * rD, 8f + audio.beatPulse * 8f, 1f, 0.75f, 0.35f, 0.92f)
        }
    }

    private fun retroNixieTubeGlow() = shaderEntry(
        descriptor = retroDesc(
            id = "retro_nixie_tube_glow",
            name = "Warm Nixie Cathode Columns",
            description = "Amber vacuum-tube cathode glow bars flickering warmly inside rounded glass envelopes.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.SPECTRUM_COLUMNS,
            tags = listOf("nixie", "vacuum tube", "amber", "cathode")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float tubes = 8.0;
                float id = floor(uv.x * tubes);
                float fx = abs(fract(uv.x * tubes) - 0.5);
                float glass = smoothstep(0.42, 0.35, fx) * step(0.15, uv.y) * step(uv.y, 0.85);
                float sp = sampleSpectrum(id / tubes) * uParams0.y;
                float filament = smoothstep(0.15 + sp * 0.7, 0.14, uv.y) * exp(-fx * 6.5);
                vec3 col = uColBg + uColPrimary * glass * 0.14 + mix(uColPrimary, uColAccent, 0.5) * filament * 1.15;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun retro8BitSpriteBars() = shaderEntry(
        descriptor = retroDesc(
            id = "retro_8bit_sprite_bars",
            name = "8-Bit Chiptune Spectrum",
            description = "Chunky pixel-art 8-bit console equalizer bricks bouncing in crisp arcade steps.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.NEON,
            motif = VisualizationThumbnailMotif.RETRO_MATRIX,
            tags = listOf("8-bit", "pixel", "chiptune", "arcade")
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                vec2 grid = floor(uv * vec2(16.0, 14.0));
                vec2 f = fract(uv * vec2(16.0, 14.0));
                float gap = step(0.12, f.x) * step(f.x, 0.88) * step(0.14, f.y) * step(f.y, 0.86);
                float sp = sampleSpectrum(grid.x / 16.0) * uParams0.y;
                float on = step(grid.y / 14.0, sp + 0.08);
                vec3 col = mix(uColBg, samplePalette(grid.y / 14.0), gap * on);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun retroSonarRadarSweep() = geomEntry(
        descriptor = retroDesc(
            id = "retro_sonar_radar_sweep",
            name = "Vintage CRT Radar Sweep",
            description = "Sweeping monochrome radar arm illuminating circular range rings and acoustic contacts.",
            palette = AuralisColorPalette.EMERALD,
            motif = VisualizationThumbnailMotif.SPATIAL_RADAR,
            tags = listOf("radar", "crt", "sweep")
        ),
        trailScale = 0.88f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.008f * config.thickness
        GlColorMath.samplePalette3(0.3f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
        for (ring in 1..4) {
            val r = ring * 0.18f * config.scale
            for (s in 0 until 32) {
                val a0 = s * (2f * kotlin.math.PI.toFloat() / 32f)
                val a1 = (s + 0.8f) * (2f * kotlin.math.PI.toFloat() / 32f)
                geom.addRingSegment(0f, 0f, r, r + 0.006f, a0, a1, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.35f)
            }
        }
        val sweepA = -animTimeSec * (1.2f + config.rotation * 0.4f)
        val rSweep = (0.72f + audio.beatPulse * 0.06f) * config.scale
        geom.addCapsuleSegment(0f, 0f, cos(sweepA) * rSweep / aspect, sin(sweepA) * rSweep, thick, aspect, rgbTmp[2], rgbTmp[0], rgbTmp[1], 0.96f)
    }

    private fun retroVectrexStarburst() = geomEntry(
        descriptor = retroDesc(
            id = "retro_vectrex_starburst",
            name = "Vectrex Starburst Tunnel",
            description = "Pure phosphor vector star polygons receding infinitely like an 80s arcade cabinet.",
            palette = AuralisColorPalette.ICE_BLUE,
            secondary = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS),
            tags = listOf("vectrex", "starburst", "vector")
        ),
        trailScale = 0.72f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val layers = 10
        val thick = 0.006f * config.thickness
        val travel = (animTimeSec * (0.55f + audio.bass * 0.65f * config.sensitivity)) % 1f
        for (l in 0 until layers) {
            val z = ((l.toFloat() / layers) - travel + 1f) % 1f
            val rad = (1.1f / (0.18f + z * 1.6f * config.depthPerspective)) * config.scale * 0.42f
            val rot = animTimeSec * 0.4f * config.rotation + z
            val fade = (1f - z).coerceIn(0.15f, 1f)
            GlColorMath.samplePalette3(z, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            val pts = 10
            var px = 0f; var py = 0f; var fx = 0f; var fy = 0f
            for (p in 0 until pts) {
                val rUse = if (p % 2 == 0) rad else rad * 0.48f
                val a = rot + p * (2f * kotlin.math.PI.toFloat() / pts)
                val x = cos(a) * rUse / aspect
                val y = sin(a) * rUse
                if (p == 0) { fx = x; fy = y } else geom.addThickSegment(px, py, x, y, thick * fade, aspect, rgbTmp[0] * fade, rgbTmp[1] * fade, rgbTmp[2] * fade, fade)
                px = x; py = y
            }
            geom.addThickSegment(px, py, fx, fy, thick * fade, aspect, rgbTmp[0] * fade, rgbTmp[1] * fade, rgbTmp[2] * fade, fade)
        }
    }
}
