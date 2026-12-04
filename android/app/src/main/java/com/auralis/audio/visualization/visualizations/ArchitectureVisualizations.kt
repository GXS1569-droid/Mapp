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
 * 9 new Architecture visualizations (+1 existing geom_wireframe_structures = 10 ARCHITECTURE total).
 */
object ArchitectureVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        brutalistMonolithGrid(),
        suspensionBridgeTruss(),
        geodesicPavilionRibs(),
        skylineAtriumPillars(),
        bauhausCantileverPlanes(),
        isometricCubeArray(),
        vaultedArchColonnade(),
        spiralStaircaseHelix(),
        steelFrameSkyscraper()
    )

    private fun archDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.ICE_BLUE
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.E_GEOMETRIC,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.GEOMETRY_3D,
        defaultConfig = VisualizationConfig(palette = palette, depthPerspective = 1.15f, trailDecay = 0.62f),
        primaryCategory = VisualizationMainCategory.ARCHITECTURE,
        secondaryCategories = secondary,
        searchTags = listOf("architecture", "structure", "truss", "monolith") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.ARCHITECTURE_GRID, densityHint = 5)
    )

    private fun brutalistMonolithGrid() = shaderEntry(
        descriptor = archDesc(
            id = "arch_brutalist_monolith_grid",
            name = "Brutalist Concrete Monoliths",
            description = "Monumental stepped concrete slabs casting rhythmic shadows under sub-bass illumination.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            tags = listOf("brutalist", "monolith", "slabs"),
            palette = AuralisColorPalette.MONOCHROME
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                vec3 col = uColBg;
                for (int i = 0; i < 6; i++) {
                    float fi = float(i);
                    float sp = sampleSpectrum(fi * 0.16 + 0.05) * sens;
                    vec2 center = vec2((fi - 2.5) * 0.24, -0.1 + sp * 0.14);
                    vec2 sz = vec2(0.09, 0.36 + sp * 0.22);
                    float d = sdBox(p - center, sz);
                    float fill = smoothstep(0.015, -0.01, d);
                    float edge = exp(-abs(d) * 55.0) * (0.4 + uPulse.x * 0.6);
                    col = mix(col, mix(uColBg * 1.4, samplePalette(fi * 0.18), 0.35 + sp * 0.5), fill * 0.85);
                    col += uColAccent * edge * uParams1.z;
                }
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun suspensionBridgeTruss() = geomEntry(
        descriptor = archDesc(
            id = "arch_suspension_bridge_truss",
            name = "Suspension Cable Span",
            description = "Architectural catenary cables and vertical tension hangers flexing with waveform energy.",
            secondary = setOf(VisualizationMainCategory.WAVEFORMS, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("bridge", "suspension", "cable"),
            palette = AuralisColorPalette.AURORA
        ),
        trailScale = 0.55f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.006f * config.thickness
        val towerX = 0.48f
        val towerTop = 0.56f * config.scale + audio.bass * 0.12f * config.sensitivity
        GlColorMath.samplePalette3(0.2f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
        geom.addThickSegment(-towerX, -0.58f, -towerX, towerTop, thick * 1.5f, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
        geom.addThickSegment(towerX, -0.58f, towerX, towerTop, thick * 1.5f, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
        geom.addThickSegment(-0.92f, -0.25f, 0.92f, -0.25f, thick, aspect, rgbTmp[1], rgbTmp[2], rgbTmp[0], 0.85f)

        val steps = 32
        var px = -0.92f; var py = -0.25f
        for (i in 1..steps) {
            val u = i / steps.toFloat()
            val x = -0.92f + u * 1.84f
            val localX = (x / towerX)
            val cableY = if (kotlin.math.abs(x) <= towerX) {
                -0.14f + (towerTop + 0.14f) * (localX * localX)
            } else {
                val edge = (kotlin.math.abs(x) - towerX) / (0.92f - towerX)
                towerTop * (1f - edge) + (-0.25f) * edge
            } + audio.waveformMono[(u * 255f).toInt().coerceIn(0, 255)] * 0.08f * config.sensitivity
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(px, py, x, cableY, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            if (i % 2 == 0) {
                geom.addThickSegment(x, cableY, x, -0.25f, thick * 0.5f, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.55f)
            }
            px = x; py = cableY
        }
    }

    private fun geodesicPavilionRibs() = geomEntry(
        descriptor = archDesc(
            id = "arch_geodesic_pavilion_ribs",
            name = "Steel Shell Pavilion",
            description = "Interlocking parabolic architectural ribs breathing rhythmically overhead.",
            tags = listOf("pavilion", "ribs", "dome"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.62f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val ribs = (12 * config.density).roundToInt().coerceIn(6, 20)
        val thick = 0.0055f * config.thickness
        for (r in 0 until ribs) {
            val u = r / ribs.toFloat()
            val band = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
            val span = (0.35f + u * 0.55f) * config.scale
            val apex = (-0.15f + u * 0.72f + band * 0.18f) * config.scale
            GlColorMath.samplePalette3(u + animTimeSec * config.colorCycleSpeed * 0.05f, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            var px = -span; var py = -0.62f
            for (s in 1..20) {
                val t = s / 20f
                val x = -span + t * 2f * span
                val y = -0.62f + (apex + 0.62f) * (1f - (2f * t - 1f) * (2f * t - 1f))
                geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.88f)
                px = x; py = y
            }
        }
    }

    private fun skylineAtriumPillars() = geomEntry(
        descriptor = archDesc(
            id = "arch_skyline_atrium_pillars",
            name = "Perspective Colonnade",
            description = "Receding architectural columns converging toward an audio-reactive luminous vanishing point.",
            secondary = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS, VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("pillars", "colonnade", "atrium"),
            palette = AuralisColorPalette.VIOLET
        ),
        trailScale = 0.52f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val pairs = (12 * toolkit.workloadScale).roundToInt().coerceIn(6, 16)
        val scroll = (animTimeSec * (0.45f + audio.bass * 0.5f * config.sensitivity)) % 1f
        val thick = 0.007f * config.thickness
        for (i in 0 until pairs) {
            val z = ((i.toFloat() / pairs) - scroll + 1f) % 1f
            val xOff = (0.85f / (0.18f + z * 1.5f * config.depthPerspective)) * config.scale * 0.45f
            val yTop = xOff * 0.75f
            val fade = (1f - z).coerceIn(0.15f, 1f)
            GlColorMath.samplePalette3(z, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(-xOff / aspect, -yTop, -xOff / aspect, yTop, thick * fade, aspect, rgbTmp[0] * fade, rgbTmp[1] * fade, rgbTmp[2] * fade, fade)
            geom.addThickSegment(xOff / aspect, -yTop, xOff / aspect, yTop, thick * fade, aspect, rgbTmp[0] * fade, rgbTmp[1] * fade, rgbTmp[2] * fade, fade)
            geom.addThickSegment(-xOff / aspect, yTop, xOff / aspect, yTop, thick * fade * 0.7f, aspect, rgbTmp[0] * fade, rgbTmp[1] * fade, rgbTmp[2] * fade, fade * 0.8f)
        }
    }

    private fun bauhausCantileverPlanes() = shaderEntry(
        descriptor = archDesc(
            id = "arch_bauhaus_cantilever_planes",
            name = "Bauhaus Constructivist",
            description = "Bold intersecting modernist architectural bars and circles shifting crisply on beats.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            secondary = setOf(VisualizationMainCategory.ABSTRACT_ART, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("bauhaus", "constructivist", "modernist"),
            palette = AuralisColorPalette.EMBER
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float b1 = smoothstep(0.01, -0.01, sdBox(p - vec2(-0.18 + uAudio.x * 0.12 * sens, 0.12), vec2(0.38, 0.08)));
                float b2 = smoothstep(0.01, -0.01, sdBox(p - vec2(0.22, -0.05 + uAudio.y * 0.14 * sens), vec2(0.07, 0.42)));
                float c1 = smoothstep(0.01, -0.01, sdCircle(p - vec2(-0.08, -0.14), 0.16 + uPulse.x * 0.06));
                vec3 col = uColBg;
                col = mix(col, uColPrimary, b1 * 0.88);
                col = mix(col, uColSecondary, b2 * 0.88);
                col = mix(col, uColAccent, c1 * 0.90);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun isometricCubeArray() = shaderEntry(
        descriptor = archDesc(
            id = "arch_isometric_cube_array",
            name = "Isometric Tower Matrix",
            description = "Tessellated isometric 3D architectural blocks rising in waves across spectral bands.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            secondary = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS, VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("isometric", "cubes", "towers"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0) * (6.0 + uParams0.z * 3.0);
                vec2 r = vec2(1.0, 1.73205);
                vec2 h = r * 0.5;
                vec2 a = mod(uv, r) - h;
                vec2 b = mod(uv - h, r) - h;
                vec2 gv = (dot(a, a) < dot(b, b)) ? a : b;
                vec2 id = uv - gv;
                float sp = sampleSpectrum(fract(id.x * 0.08 + id.y * 0.06)) * uParams0.y;
                float shade = (gv.x > 0.0) ? ((gv.y > gv.x * 0.577) ? 0.9 : 0.45) : ((gv.y > -gv.x * 0.577) ? 0.9 : 0.65);
                float edge = exp(-abs(max(abs(gv.x), abs(gv.y) * 0.86) - 0.42) * 28.0);
                vec3 col = mix(uColBg, samplePalette(sp + id.x * 0.05) * shade, 0.35 + sp * 0.7) + uColAccent * edge * 0.35 * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun vaultedArchColonnade() = geomEntry(
        descriptor = archDesc(
            id = "arch_vaulted_arch_colonnade",
            name = "Gothic Ribbed Arcade",
            description = "Layered pointed cathedral arches breathing cleanly outward with choral mid frequencies.",
            tags = listOf("gothic", "arch", "cathedral"),
            palette = AuralisColorPalette.VIOLET
        ),
        trailScale = 0.60f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val arches = (7 * config.density).roundToInt().coerceIn(4, 12)
        val thick = 0.007f * config.thickness
        for (i in 0 until arches) {
            val u = i / arches.toFloat()
            val e = audio.logBands[i * 15 % 128] * config.sensitivity
            val w = (0.22f + u * 0.65f + e * 0.08f) * config.scale
            val h = (0.28f + u * 0.62f + e * 0.10f) * config.scale
            GlColorMath.samplePalette3(u + animTimeSec * config.colorCycleSpeed * 0.04f, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(-w / aspect, -0.68f, -w / aspect, 0f, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.88f)
            geom.addThickSegment(w / aspect, -0.68f, w / aspect, 0f, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.88f)
            geom.addThickSegment(-w / aspect, 0f, 0f, h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            geom.addThickSegment(w / aspect, 0f, 0f, h, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
        }
    }

    private fun spiralStaircaseHelix() = geomEntry(
        descriptor = archDesc(
            id = "arch_spiral_staircase_helix",
            name = "Helical Atrium Stairwell",
            description = "3D perspective cantilevered steps winding cleanly upward inside a central structural shaft.",
            secondary = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS, VisualizationMainCategory.FRACTALS),
            tags = listOf("staircase", "helix", "cantilever"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.65f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val steps = (28 * toolkit.workloadScale).roundToInt().coerceIn(14, 38)
        val thick = 0.008f * config.thickness
        for (i in 0 until steps) {
            val u = i / steps.toFloat()
            val z = 0.45f + u * 2.2f
            val band = audio.logBands[(u * 115f).toInt().coerceIn(0, 127)] * config.sensitivity
            val ang = animTimeSec * 0.8f * (if (config.rotation == 0f) 0.5f else config.rotation) + u * 7.5f
            val rIn = 0.14f / z
            val rOut = (0.58f + band * 0.15f) / z * config.scale * config.depthPerspective
            val fade = (1f - u * 0.72f).coerceIn(0.2f, 1f)
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(
                cos(ang) * rIn / aspect, sin(ang) * rIn,
                cos(ang) * rOut / aspect, sin(ang) * rOut,
                thick * fade * 1.6f, aspect, rgbTmp[0] * fade, rgbTmp[1] * fade, rgbTmp[2] * fade, fade
            )
        }
    }

    private fun steelFrameSkyscraper() = geomEntry(
        descriptor = archDesc(
            id = "arch_steel_frame_skyscraper",
            name = "Structural Steel Diagrids",
            description = "Cross-braced architectural diagrid tower flexing dynamically to low-frequency resonance.",
            tags = listOf("skyscraper", "diagrid", "steel"),
            palette = AuralisColorPalette.EMERALD
        ),
        trailScale = 0.48f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val floors = 12
        val bays = 6
        val thick = 0.0055f * config.thickness
        val sway = sin(animTimeSec * 1.1f) * audio.bass * 0.10f * config.sensitivity
        for (f in 0 until floors) {
            val u = f / floors.toFloat()
            val y0 = -0.78f + u * 1.56f
            val y1 = -0.78f + ((f + 1f) / floors) * 1.56f
            val xOff0 = sway * u * u
            val xOff1 = sway * ((f + 1f) / floors) * ((f + 1f) / floors)
            val width = (0.54f - u * 0.18f) * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            for (b in 0 until bays) {
                val bu0 = -1f + 2f * (b.toFloat() / bays)
                val bu1 = -1f + 2f * ((b + 1f) / bays)
                val x0L = (xOff0 + bu0 * width) / aspect
                val x0R = (xOff0 + bu1 * width) / aspect
                val x1L = (xOff1 + bu0 * width) / aspect
                val x1R = (xOff1 + bu1 * width) / aspect
                geom.addThickSegment(x0L, y0, x1R, y1, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.85f)
                geom.addThickSegment(x0R, y0, x1L, y1, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.85f)
            }
        }
    }
}
