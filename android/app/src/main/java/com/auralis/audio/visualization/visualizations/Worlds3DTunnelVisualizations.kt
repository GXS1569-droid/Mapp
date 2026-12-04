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
 * 13 new 3D Worlds & Tunnels visualizations (+3 existing = 16 WORLDS_3D_TUNNELS total).
 */
object Worlds3DTunnelVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        wormholeSingularity(),
        voxelCanyonFlight(),
        toroidalInnerTube(),
        pyramidPulseChamber(),
        crystalCaveRaymarch(),
        hypercubeTesseract(),
        twistedHelixVault(),
        infiniteGridCorridor(),
        starshipWarpTube(),
        octagonalVaultRings(),
        canyonWireframeFlight(),
        sphericalGeodesicDome(),
        plasmaTunnelHorizon()
    )

    private fun tunnelDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.CYBERPUNK,
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.E_GEOMETRIC,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_3D,
        defaultConfig = VisualizationConfig(
            palette = palette,
            depthPerspective = 1.2f,
            trailDecay = 0.62f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.WORLDS_3D_TUNNELS,
        secondaryCategories = secondary,
        searchTags = listOf("3d", "tunnel", "perspective", "depth") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_TUNNEL, densityHint = 5, circular = true),
        customParameterDefs = customParams
    )

    private fun wormholeSingularity() = shaderEntry(
        descriptor = tunnelDesc(
            id = "world3d_wormhole_singularity",
            name = "Wormhole Singularity",
            description = "Curved spacetime vortex bending polar spectrum rays toward a pulsing gravitational core.",
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("wormhole", "singularity", "warp"),
            palette = AuralisColorPalette.VIOLET,
            customParams = listOf(VisualizationSpecificParamDef("twist_rate", "Spacetime Twist", 0.2f, 2.2f, 1.1f))
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) - touchCenteredAspect() * (0.28 * uTouch.z);
                float sens = uParams0.y;
                float r = max(length(p), 0.025);
                float ang = atan(p.y, p.x + 1e-5);
                float depth = 1.0 / r * (0.7 + uParams2.y * 0.45);
                float twist = ang + depth * 0.35 * uCustom0.x * uParams1.y - uTime * 0.6;
                float sp = sampleSpectrum(fract(abs(sin(twist * 3.0)))) * sens;
                float rings = 0.5 + 0.5 * sin(depth * 3.5 - uTime * (3.0 + uAudio.x * 3.2 * sens));
                float streaks = pow(0.5 + 0.5 * cos(twist * (10.0 + uParams0.z * 8.0)), 4.0);
                float lum = (rings * 0.45 + streaks * (0.65 + sp * 0.8)) * smoothstep(0.03, 0.28, r);
                vec3 col = mix(uColBg, samplePalette(depth * 0.14 + sp * 0.3), lum);
                col += uColAccent * exp(-r * 6.5) * (0.4 + uPulse.x * 0.8) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun voxelCanyonFlight() = shaderEntry(
        descriptor = tunnelDesc(
            id = "world3d_voxel_canyon_flight",
            name = "Voxel Canyon Flight",
            description = "Procedural 3D terrain canyon walls rising on FFT bands as camera sweeps overhead.",
            perfTier = VisualizationPerfTier.HEAVY,
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("voxel", "canyon", "terrain", "flight"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                vec3 col = uColBg;
                float maxZ = clamp(24.0 * uWorkloadScale, 12.0, 28.0);
                for (int i = 1; i < 29; i++) {
                    if (float(i) > maxZ) break;
                    float z = 1.0 + float(i) * 0.28;
                    float sx = uv.x * z;
                    float canyon = abs(sx) - (0.55 + 0.22 * sin(z * 0.7 + uTime * 1.4));
                    float sp = sampleSpectrum(fract(abs(sx) * 0.45)) * sens;
                    float h = -0.35 + max(canyon, 0.0) * 0.65 + sp * 0.42 + noise2(vec2(sx * 2.5, z + uTime * 2.5)) * 0.22;
                    float yScreen = h / z * uParams2.y;
                    if (uv.y < yScreen && uv.y > yScreen - 0.06) {
                        float fade = exp(-float(i) * 0.09);
                        col = mix(col, samplePalette(float(i) * 0.05 + sp * 0.35) * (0.45 + fade * 0.8), 0.75);
                    }
                }
                col += uColAccent * exp(-abs(uv.y) * 9.0) * (0.2 + uAudio.x * 0.4 * sens) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun toroidalInnerTube() = shaderEntry(
        descriptor = tunnelDesc(
            id = "world3d_toroidal_inner_tube",
            name = "Toroidal Warp Tube",
            description = "Curved S-bend neon torus interior twisting smoothly across bass and stereo width.",
            secondary = setOf(VisualizationMainCategory.CYBERPUNK, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("torus", "bend", "warp"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                vec2 wobble = vec2(sin(uTime * 0.8), cos(uTime * 0.65)) * (0.22 + uAudio.x * 0.14 * sens);
                vec2 q = p - wobble;
                float r = max(length(q), 0.03);
                float a = atan(q.y, q.x + 1e-5) / 6.28318 + 0.5;
                float d = 0.5 / r * uParams2.y - uTime * (1.4 + uAudio.y * 0.8 * sens);
                float gx = abs(fract(a * (12.0 + uParams0.z * 6.0)) - 0.5);
                float gy = abs(fract(d * 2.0) - 0.5);
                float grid = exp(-min(gx, gy) * 18.0);
                float sp = sampleSpectrum(fract(a * 2.0)) * sens;
                vec3 col = mix(uColBg, samplePalette(d * 0.25 + sp * 0.35), grid * smoothstep(0.04, 0.35, r));
                col += uColAccent * exp(-r * 7.0) * (0.3 + uPulse.x * 0.6) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun pyramidPulseChamber() = hybridEntry(
        descriptor = tunnelDesc(
            id = "world3d_pyramid_pulse_chamber",
            name = "Pyramid Pulse Chamber",
            description = "Depth-projected nested 3D pyramid vault with glowing perspective ribs and beat shockwaves.",
            tech = VisualizationRenderTech.OPENGL_ES_HYBRID,
            secondary = setOf(VisualizationMainCategory.ARCHITECTURE, VisualizationMainCategory.CYBERPUNK),
            tags = listOf("pyramid", "chamber", "vault"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        backgroundFragmentBody = """
            void main() {
                vec2 p = (vUv - 0.5) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0);
                float glow = exp(-length(p) * 3.5) * (0.4 + uPulse.x * 0.7);
                vec3 col = mix(uColBg, uColSecondary * 0.55, glow);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    ) { viz, toolkit, audio, config, animTimeSec ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val depthCount = (10 * toolkit.workloadScale * config.density.coerceIn(0.6f, 1.4f)).roundToInt().coerceIn(5, 16)
        val travel = (animTimeSec * (0.55f + audio.bass * 0.65f * config.sensitivity)) % 1f
        val thick = 0.008f * config.thickness
        val rgb = FloatArray(3)
        for (i in 0 until depthCount) {
            val z = ((i.toFloat() / depthCount) - travel + 1f) % 1f
            val sc = (1.15f / (0.18f + z * 1.6f * config.depthPerspective)) * config.scale * 0.45f
            val rot = animTimeSec * 0.25f * config.rotation + z * 0.8f
            val fade = (1f - z).coerceIn(0.15f, 1f)
            GlColorMath.samplePalette3(z + animTimeSec * config.colorCycleSpeed * 0.08f, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgb)
            for (s in 0 until 3) {
                val a0 = rot + s * (2f * PI.toFloat() / 3f)
                val a1 = rot + (s + 1) * (2f * PI.toFloat() / 3f)
                geom.addThickSegment(
                    cos(a0) * sc / aspect, sin(a0) * sc,
                    cos(a1) * sc / aspect, sin(a1) * sc,
                    thick * fade, aspect, rgb[0] * fade, rgb[1] * fade, rgb[2] * fade, fade
                )
            }
        }
    }

    private fun crystalCaveRaymarch() = shaderEntry(
        descriptor = tunnelDesc(
            id = "world3d_crystal_cave_raymarch",
            name = "Crystal Cavern Depth",
            description = "Specular crystalline tunnel walls shimmering smoothly with treble sparkle and stereo balance.",
            perfTier = VisualizationPerfTier.HEAVY,
            secondary = setOf(VisualizationMainCategory.UNDERWATER, VisualizationMainCategory.ABSTRACT_ART),
            tags = listOf("crystal", "cave", "specular"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                vec3 ro = vec3(sin(uTime * 0.5) * 0.35, cos(uTime * 0.4) * 0.25, uTime * 1.1);
                vec3 rd = normalize(vec3(uv, 1.1 * max(uParams1.x, 0.4)));
                float t = 0.0;
                float accum = 0.0;
                float steps = clamp(28.0 * uWorkloadScale, 14.0, 32.0);
                for (int i = 0; i < 32; i++) {
                    if (float(i) >= steps) break;
                    vec3 p = ro + rd * t;
                    float facets = abs(sin(p.x * 2.4) * cos(p.y * 2.4) + sin(p.z * 1.8) * 0.5);
                    float tunnel = 1.25 - length(p.xy - vec2(sin(p.z * 0.4), cos(p.z * 0.3)) * 0.35) + facets * (0.28 + uAudio.x * 0.18 * sens);
                    accum += exp(-abs(tunnel) * 8.0) * 0.12;
                    if (tunnel < 0.02 || t > 10.0) break;
                    t += max(tunnel * 0.45, 0.05);
                }
                float sp = sampleSpectrum(fract(t * 0.14)) * sens;
                vec3 col = mix(uColBg, samplePalette(t * 0.15 + sp * 0.35), clamp(accum, 0.0, 1.0));
                col += uColAccent * pow(accum, 2.0) * (0.4 + uAudio.z * 0.6 * sens) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun hypercubeTesseract() = geomEntry(
        descriptor = tunnelDesc(
            id = "world3d_hypercube_tesseract",
            name = "4D Tesseract Projection",
            description = "Double-rotating 4D hypercube projected cleanly into 3D perspective space on bass transients.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("4d", "tesseract", "hypercube"),
            palette = AuralisColorPalette.AURORA
        ),
        trailScale = 0.80f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.007f * config.thickness
        val fov = 2.4f * config.depthPerspective.coerceIn(0.6f, 1.8f)
        val rotXW = animTimeSec * 0.65f * (if (config.rotation == 0f) 0.4f else config.rotation)
        val rotYZ = animTimeSec * 0.48f * (if (config.rotation == 0f) 0.4f else config.rotation)
        val scale = 0.52f * config.scale * (1f + audio.bass * 0.25f * config.sensitivity)

        val px = FloatArray(16)
        val py = FloatArray(16)
        val cxw = cos(rotXW); val sxw = sin(rotXW)
        val cyz = cos(rotYZ); val syz = sin(rotYZ)

        for (v in 0 until 16) {
            val x0 = if ((v and 1) != 0) 1f else -1f
            val y0 = if ((v and 2) != 0) 1f else -1f
            val z0 = if ((v and 4) != 0) 1f else -1f
            val w0 = if ((v and 8) != 0) 1f else -1f

            val x1 = x0 * cxw - w0 * sxw
            val w1 = x0 * sxw + w0 * cxw
            val y1 = y0 * cyz - z0 * syz
            val z1 = y0 * syz + z0 * cyz

            val wProj = 1f / (2.5f - w1)
            val x3 = x1 * wProj * scale
            val y3 = y1 * wProj * scale
            val z3 = z1 * wProj * scale + 2.3f
            px[v] = (x3 / z3) * fov / aspect
            py[v] = (y3 / z3) * fov
        }

        for (a in 0 until 16) {
            for (bit in 0 until 4) {
                val b = a xor (1 shl bit)
                if (a < b) {
                    GlColorMath.samplePalette3((a / 16f) + animTimeSec * config.colorCycleSpeed * 0.06f, 0f,
                        config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                    geom.addThickSegment(px[a], py[a], px[b], py[b], thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                }
            }
        }
    }

    private fun twistedHelixVault() = geomEntry(
        descriptor = tunnelDesc(
            id = "world3d_twisted_helix_vault",
            name = "Twisted DNA Corridor",
            description = "Twin glowing DNA helix strands spiraling deep into 3D perspective with rung bridges.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.ORGANIC_CELLULAR, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("dna", "helix", "corridor"),
            palette = AuralisColorPalette.NEON
        ),
        trailScale = 0.75f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val steps = (36 * toolkit.workloadScale * config.density.coerceIn(0.6f, 1.3f)).roundToInt().coerceIn(18, 48)
        val thick = 0.008f * config.thickness
        var pxA = 0f; var pyA = 0f; var pxB = 0f; var pyB = 0f
        for (i in 0 until steps) {
            val z = 0.4f + (i.toFloat() / steps) * 2.8f
            val u = i.toFloat() / steps
            val band = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
            val twist = u * 6.5f + animTimeSec * (1.6f + config.rotation)
            val rad = (0.36f + band * 0.14f) * config.scale
            val ax = (cos(twist) * rad / z) * config.depthPerspective / aspect
            val ay = (sin(twist) * rad / z) * config.depthPerspective
            val bx = (cos(twist + PI.toFloat()) * rad / z) * config.depthPerspective / aspect
            val by = (sin(twist + PI.toFloat()) * rad / z) * config.depthPerspective
            val fade = (1f - u * 0.72f).coerceIn(0.2f, 1f)
            GlColorMath.samplePalette3(u + animTimeSec * config.colorCycleSpeed * 0.06f, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) {
                geom.addThickSegment(pxA, pyA, ax, ay, thick * fade, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], fade)
                geom.addThickSegment(pxB, pyB, bx, by, thick * fade, aspect, rgbTmp[2], rgbTmp[0], rgbTmp[1], fade)
            }
            if (i % 2 == 0) {
                geom.addThickSegment(ax, ay, bx, by, thick * 0.55f * fade, aspect, 1f, 1f, 1f, fade * 0.65f)
            }
            pxA = ax; pyA = ay; pxB = bx; pyB = by
        }
    }

    private fun infiniteGridCorridor() = shaderEntry(
        descriptor = tunnelDesc(
            id = "world3d_infinite_grid_corridor",
            name = "Cyber Floor & Ceiling Vault",
            description = "High-contrast twin perspective floor and ceiling planes accelerating with beat pulses.",
            secondary = setOf(VisualizationMainCategory.CYBERPUNK, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("corridor", "floor", "ceiling", "grid"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                float py = max(abs(uv.y), 0.015);
                float z = (0.35 * uParams2.y) / py;
                float x = uv.x * z;
                float moveZ = z - uTime * (2.4 + uAudio.x * 2.0 * sens);
                float gx = abs(fract(x * (1.2 + uParams0.z * 0.6)) - 0.5);
                float gz = abs(fract(moveZ * 0.8) - 0.5);
                float lines = exp(-min(gx, gz) * (16.0 / max(uParams2.z, 0.5)));
                float horizon = exp(-py * 16.0);
                float sp = sampleSpectrum(fract(abs(uv.x) * 1.4)) * sens;
                vec3 col = mix(uColBg, samplePalette(fract(z * 0.08 + sp * 0.3)), lines * smoothstep(0.015, 0.16, py) * (0.65 + uPulse.x * 0.45));
                col += uColAccent * horizon * (0.55 + sp * 0.6) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun starshipWarpTube() = shaderEntry(
        descriptor = tunnelDesc(
            id = "world3d_starship_warp_tube",
            name = "Hyperspace Warp Conduit",
            description = "Streaking volumetric warp beams accelerating symmetrically from center depth.",
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("hyperspace", "warp", "beams"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float r = max(length(p), 0.02);
                float ang = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float rayId = floor(ang * 24.0 / 6.28318 * (0.6 + uParams0.z * 0.6));
                float rnd = hash21(vec2(rayId, 3.7));
                float speed = 2.0 + rnd * 2.5 + uAudio.x * 2.5 * sens;
                float trail = fract(0.6 / r - uTime * speed + rnd);
                float beam = smoothstep(0.55, 0.98, trail) * exp(-abs(fract(ang * 24.0 / 6.28318) - 0.5) * 9.0);
                vec3 col = mix(uColBg, samplePalette(rnd + uAudio.y * 0.3 * sens), beam * smoothstep(0.03, 0.25, r));
                col += uColAccent * exp(-r * 8.0) * (0.35 + uPulse.x * 0.6) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun octagonalVaultRings() = geomEntry(
        descriptor = tunnelDesc(
            id = "world3d_octagonal_vault_rings",
            name = "Octagonal Reactor Shaft",
            description = "Perspective octagonal segments illuminated sequentially by logarithmic FFT spectrum tiers.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.ARCHITECTURE, VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("octagon", "shaft", "reactor"),
            palette = AuralisColorPalette.EMERALD
        ),
        trailScale = 0.55f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val frames = (14 * toolkit.workloadScale * config.density.coerceIn(0.6f, 1.4f)).roundToInt().coerceIn(7, 22)
        val travel = (animTimeSec * (0.65f + audio.bass * 0.8f * config.sensitivity)) % 1f
        val thick = 0.008f * config.thickness
        for (i in 0 until frames) {
            val z = ((i.toFloat() / frames) - travel + 1f) % 1f
            val e = audio.logBands[(z * 110f).toInt().coerceIn(0, 127)] * config.sensitivity
            val rad = (1.1f / (0.16f + z * 1.45f * config.depthPerspective)) * config.scale * (0.4f + e * 0.08f)
            val rot = animTimeSec * config.rotation * 0.4f + z * 0.9f
            val fade = (1f - z).coerceIn(0.15f, 1f)
            GlColorMath.samplePalette3(z, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            for (s in 0 until 8) {
                val a0 = rot + s * (2f * PI.toFloat() / 8f)
                val a1 = rot + (s + 1) * (2f * PI.toFloat() / 8f)
                geom.addThickSegment(cos(a0) * rad / aspect, sin(a0) * rad, cos(a1) * rad / aspect, sin(a1) * rad,
                    thick * fade, aspect, rgbTmp[0] * fade, rgbTmp[1] * fade, rgbTmp[2] * fade, fade)
            }
        }
    }

    private fun canyonWireframeFlight() = geomEntry(
        descriptor = tunnelDesc(
            id = "world3d_canyon_wireframe_flight",
            name = "Wireframe Terrain Horizon",
            description = "Scrolling 3D perspective heightfield grid deformed directly by real-time FFT spectrum bands.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.CYBERPUNK, VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("terrain", "wireframe", "horizon", "mesh"),
            palette = AuralisColorPalette.AURORA
        ),
        trailScale = 0.48f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rows = (14 * toolkit.workloadScale).roundToInt().coerceIn(8, 18)
        val cols = 28
        val scroll = (animTimeSec * (1.2f + audio.bass * 0.8f * config.sensitivity)) % 1f
        val thick = 0.005f * config.thickness

        for (r in 0 until rows) {
            val z0 = 0.55f + ((r.toFloat() - scroll + 1f) / rows) * 2.6f
            val fade = (1f - (r.toFloat() / rows)).coerceIn(0.15f, 1f)
            GlColorMath.samplePalette3(r.toFloat() / rows, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            var px = 0f; var py = 0f
            for (c in 0..cols) {
                val u = c.toFloat() / cols.toFloat()
                val wx = (u - 0.5f) * 3.4f
                val symDist = kotlin.math.abs(u - 0.5f) * 2f
                val band = audio.logBands[(symDist * 110f).toInt().coerceIn(0, 127)] * config.sensitivity
                val wy = -0.65f + symDist * 0.55f + band * 0.55f
                val sx = (wx / z0) * config.depthPerspective / aspect * config.scale
                val sy = (wy / z0) * config.depthPerspective * config.scale
                if (c > 0) {
                    geom.addThickSegment(px, py, sx, sy, thick * fade, aspect, rgbTmp[0] * fade, rgbTmp[1] * fade, rgbTmp[2] * fade, fade)
                }
                px = sx; py = sy
            }
        }
    }

    private fun sphericalGeodesicDome() = geomEntry(
        descriptor = tunnelDesc(
            id = "world3d_spherical_geodesic_dome",
            name = "Geodesic 3D Sphere",
            description = "Latitude-longitude 3D spherical lattice breathing radially to spectral frequency envelopes.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.COSMIC_SPACE),
            tags = listOf("geodesic", "sphere", "3d"),
            palette = AuralisColorPalette.VIOLET
        ),
        trailScale = 0.74f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val latN = (7 * toolkit.workloadScale).roundToInt().coerceIn(5, 10)
        val lonN = 18
        val rotY = animTimeSec * 0.65f * (if (config.rotation == 0f) 0.5f else config.rotation)
        val rotX = 0.45f * sin(animTimeSec * 0.4f)
        val cy = cos(rotY); val sy = sin(rotY)
        val cx = cos(rotX); val sx = sin(rotX)
        val thick = 0.0055f * config.thickness

        for (i in 1 until latN) {
            val phi = PI.toFloat() * i.toFloat() / latN.toFloat()
            val uLat = i.toFloat() / latN.toFloat()
            GlColorMath.samplePalette3(uLat, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            var px = 0f; var py = 0f
            for (j in 0..lonN) {
                val theta = 2f * PI.toFloat() * j.toFloat() / lonN.toFloat()
                val band = audio.logBands[((j % lonN).toFloat() / lonN * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
                val rad = (0.58f + band * 0.16f) * config.scale
                val vx = rad * sin(phi) * cos(theta)
                val vy = rad * cos(phi)
                val vz = rad * sin(phi) * sin(theta)
                val x1 = vx * cy + vz * sy
                val z1 = -vx * sy + vz * cy
                val y2 = vy * cx - z1 * sx
                val z2 = vy * sx + z1 * cx + 2.2f
                val sx2 = (x1 / z2) * 1.9f * config.depthPerspective / aspect
                val sy2 = (y2 / z2) * 1.9f * config.depthPerspective
                if (j > 0) {
                    geom.addThickSegment(px, py, sx2, sy2, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.90f)
                }
                px = sx2; py = sy2
            }
        }
    }

    private fun plasmaTunnelHorizon() = shaderEntry(
        descriptor = tunnelDesc(
            id = "world3d_plasma_tunnel_horizon",
            name = "Plasma Vortex Tunnel",
            description = "Volumetric swirling plasma walls rushing toward center singularity on bass kicks.",
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("plasma", "tunnel", "swirl"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float r = max(length(p), 0.03);
                float ang = atan(p.y, p.x + 1e-5);
                float sens = uParams0.y;
                float z = 0.6 / r * uParams2.y;
                vec2 uvT = vec2(ang * 2.0 + sin(z * 0.7 - uTime), z - uTime * (1.8 + uAudio.x * 1.4 * sens));
                float n = fbm2(uvT * (1.2 + uParams0.z * 0.6));
                float sp = sampleSpectrum(fract(abs(sin(ang * 2.0)))) * sens;
                float mask = smoothstep(0.03, 0.3, r) * (0.4 + n * 0.8 + sp * 0.45);
                vec3 col = mix(uColBg, samplePalette(n + z * 0.08), clamp(mask, 0.0, 1.0));
                col += uColAccent * pow(n, 2.5) * (0.5 + uPulse.x * 0.7) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
