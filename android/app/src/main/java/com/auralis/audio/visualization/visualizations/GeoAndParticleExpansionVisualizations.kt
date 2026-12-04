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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * +12 GEOMETRIC_WORLDS (4 -> 16)
 * +12 PARTICLES (6 -> 18)
 */
object GeoAndParticleExpansionVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        // 12 Geometric Worlds
        geomPlatonicIcosahedron(),
        geomSacredMetatron(),
        geomPolyKaleidoPrism(),
        geomGeodesicDomeAura(),
        geomPenroseTilingPulse(),
        geomTesseractHypercube(),
        geomIslamicStarRosette(),
        geomHexHoneycombWave(),
        geomMobiusRibbonMesh(),
        geomVoronoiCrystalShards(),
        geomHarmonicPendulumWeb(),
        geomOrigamiFoldPlanes(),

        // 12 Particles
        partFlockingBoids(),
        partMagneticDipoles(),
        partAuroraSnowfall(),
        partAttractorLorenzSwarm(),
        partShockwaveFountain(),
        partAcousticChladniSand(),
        partLightningSparkNodes(),
        partQuantumProbabilityCloud(),
        partSpiralCometSwarm(),
        partRaindropRippleSparks(),
        partPrismRefractionDust(),
        partGravityWellSlingshot()
    )

    private fun geoDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        palette: AuralisColorPalette = AuralisColorPalette.AURORA,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.GEOMETRIC_POLYGONS,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.ARCHITECTURE),
        tags: List<String> = emptyList(),
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.E_GEOMETRIC,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.GEOMETRY_3D,
        defaultConfig = VisualizationConfig(
            palette = palette,
            trailDecay = 0.72f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.GEOMETRIC_WORLDS,
        secondaryCategories = secondary,
        searchTags = listOf("geometric", "polygon", "symmetry") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5, circular = motif == VisualizationThumbnailMotif.GEOMETRIC_RINGS),
        customParameterDefs = customParams
    )

    private fun partDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        palette: AuralisColorPalette = AuralisColorPalette.NEON,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.PARTICLE_SWARM,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.COSMIC_SPACE),
        tags: List<String> = emptyList(),
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.D_PARTICLE,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.GEOMETRY_PARTICLE,
        defaultConfig = VisualizationConfig(
            palette = palette,
            trailDecay = 0.80f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.PARTICLES,
        secondaryCategories = secondary,
        searchTags = listOf("particle", "swarm", "glow") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 6, circular = motif == VisualizationThumbnailMotif.PARTICLE_ORBIT),
        customParameterDefs = customParams
    )

    // ==================== 12 GEOMETRIC WORLDS ====================

    private fun geomPlatonicIcosahedron(): Pair<VisualizationDescriptor, () -> AuralisVisualization> {
        val phi = ((1.0 + sqrt(5.0)) * 0.5).toFloat()
        val rawVerts = arrayOf(
            floatArrayOf(-1f, phi, 0f), floatArrayOf(1f, phi, 0f), floatArrayOf(-1f, -phi, 0f), floatArrayOf(1f, -phi, 0f),
            floatArrayOf(0f, -1f, phi), floatArrayOf(0f, 1f, phi), floatArrayOf(0f, -1f, -phi), floatArrayOf(0f, 1f, -phi),
            floatArrayOf(phi, 0f, -1f), floatArrayOf(phi, 0f, 1f), floatArrayOf(-phi, 0f, -1f), floatArrayOf(-phi, 0f, 1f)
        ).map { v ->
            val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
            floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
        }
        val edges = arrayOf(
            0 to 1, 0 to 5, 0 to 7, 0 to 10, 0 to 11,
            1 to 5, 1 to 7, 1 to 8, 1 to 9,
            2 to 3, 2 to 4, 2 to 6, 2 to 10, 2 to 11,
            3 to 4, 3 to 6, 3 to 8, 3 to 9,
            4 to 5, 4 to 9, 4 to 11, 5 to 9, 5 to 11,
            6 to 7, 6 to 8, 6 to 10, 7 to 8, 7 to 10,
            8 to 9, 10 to 11
        )
        return geomEntry(
            descriptor = geoDesc(
                id = "geom_platonic_icosahedron",
                name = "Platonic Icosahedron Pulse",
                description = "Nested 3D rotating Platonic icosahedra breathing along frequency vertices in perspective.",
                palette = AuralisColorPalette.ICE_BLUE,
                tags = listOf("icosahedron", "3d", "platonic", "wireframe"),
                customParams = listOf(VisualizationSpecificParamDef("nested_shells", "Nested Shells", 1.0f, 3.0f, 2.0f))
            ),
            lineWidthScale = 2.2f
        ) { viz, toolkit, audio, config, animTimeSec, rgb ->
            val geom = toolkit.geometry
            val aspect = toolkit.aspectRatio()
            val shells = config.getExtraParameter("nested_shells", 2.0f).roundToInt().coerceIn(1, 3)
            val rotY = animTimeSec * (0.45f + config.rotation * 0.8f)
            val rotX = animTimeSec * 0.31f + audio.bass * 0.5f
            val cy = cos(rotY); val sy = sin(rotY)
            val cx = cos(rotX); val sx = sin(rotX)
            val fov = 2.1f + config.depthPerspective * 0.6f

            for (shell in 0 until shells) {
                val scaleBase = (0.34f + shell * 0.24f) * config.scale * (1f + audio.bass * 0.22f)
                val proj = Array(rawVerts.size) { FloatArray(3) }
                for (i in rawVerts.indices) {
                    val v = rawVerts[i]
                    val band = audio.logBands[(i * 10).coerceIn(0, 127)] * config.sensitivity
                    val s = scaleBase * (1f + band * 0.28f)
                    val x0 = v[0] * s; val y0 = v[1] * s; val z0 = v[2] * s
                    val x1 = x0 * cy - z0 * sy
                    val z1 = x0 * sy + z0 * cy
                    val y2 = y0 * cx - z1 * sx
                    val z2 = y0 * sx + z1 * cx + 2.4f
                    val persp = fov / max(z2, 0.5f)
                    proj[i][0] = (x1 * persp) / max(aspect, 0.5f)
                    proj[i][1] = y2 * persp
                    proj[i][2] = z2
                }
                edges.forEachIndexed { idx, (a, b) ->
                    val pa = proj[a]; val pb = proj[b]
                    viz.samplePaletteColor(idx / 30f + shell * 0.2f, config, config.intensity * (0.7f + audio.mid * 0.4f), rgb)
                    geom.addLine(pa[0], pa[1], pb[0], pb[1], rgb[0], rgb[1], rgb[2], 0.9f)
                }
                proj.forEachIndexed { idx, p ->
                    viz.samplePaletteColor(idx / 12f + 0.3f, config, config.glow + 0.4f, rgb)
                    geom.addPoint(p[0], p[1], 7f + audio.beatPulse * 6f, rgb[0], rgb[1], rgb[2], 0.95f)
                }
            }
        }
    }

    private fun geomSacredMetatron() = geomEntry(
        descriptor = geoDesc(
            id = "geom_sacred_metatron",
            name = "Sacred Metatron Lattice",
            description = "Thirteen-node Fruit of Life sacred geometry connected by harmonic chord matrices.",
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.GEOMETRIC_RINGS,
            secondary = setOf(VisualizationMainCategory.KALEIDOSCOPE, VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("metatron", "sacred", "fruit-of-life", "mandala")
        ),
        lineWidthScale = 1.6f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val scale = 0.24f * config.scale * (1f + audio.bass * 0.18f)
        val rot = animTimeSec * 0.18f * (0.3f + config.rotation)
        val nodes = ArrayList<Pair<Float, Float>>(13)
        nodes.add(0f to 0f)
        for (ring in 1..2) {
            val r = scale * ring * (1f + (if (ring == 1) audio.mid else audio.treble) * 0.15f)
            for (k in 0 until 6) {
                val a = rot + k * (PI.toFloat() / 3f)
                nodes.add((cos(a) * r) / max(aspect, 0.5f) to sin(a) * r)
            }
        }
        var lineIdx = 0
        for (i in nodes.indices) {
            for (j in i + 1 until nodes.size) {
                val band = audio.logBands[((lineIdx % 32) * 4).coerceIn(0, 127)] * config.sensitivity
                if (band > 0.08f || (i == 0) || (j - i == 1)) {
                    viz.samplePaletteColor(lineIdx / 78f, config, 0.55f + band * 0.7f, rgb)
                    geom.addLine(nodes[i].first, nodes[i].second, nodes[j].first, nodes[j].second, rgb[0], rgb[1], rgb[2], 0.35f + band * 0.55f)
                }
                lineIdx++
            }
        }
        nodes.forEachIndexed { idx, (nx, ny) ->
            val r = scale * 0.48f * (1f + audio.logBands[(idx * 10).coerceIn(0, 127)] * 0.35f * config.sensitivity)
            viz.samplePaletteColor(idx / 13f, config, config.glow + 0.3f, rgb)
            val segs = 28
            for (s in 0 until segs) {
                val a0 = s * (2f * PI.toFloat() / segs)
                val a1 = (s + 1) * (2f * PI.toFloat() / segs)
                geom.addRingSegment(nx, ny, r, r + 0.01f, a0, a1, aspect, rgb[0], rgb[1], rgb[2], 0.85f)
            }
        }
    }

    private fun geomPolyKaleidoPrism() = hybridEntry(
        descriptor = geoDesc(
            id = "geom_poly_kaleido_prism",
            name = "Polyhedral Kaleido Prism",
            description = "Shader caustic prism glow fused with crisp counter-rotating nested polygons.",
            tech = VisualizationRenderTech.OPENGL_ES_HYBRID,
            palette = AuralisColorPalette.VIOLET,
            secondary = setOf(VisualizationMainCategory.KALEIDOSCOPE, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("prism", "hybrid", "polygon", "caustic")
        ),
        backgroundFragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5) + uTime * 0.2;
                float poly = cos(6.0 * a) * 0.08 * (1.0 + uAudio.y);
                float ring = exp(-abs(r - 0.38 - poly) * 14.0);
                vec3 col = mix(uColBg, samplePalette(r * 1.4), ring * (0.75 + uAudio.x * 0.5));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    ) { viz, toolkit, audio, config, animTimeSec ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rgb = FloatArray(3)
        val count = (5 + config.density * 5f).roundToInt().coerceIn(4, 12)
        for (i in 0 until count) {
            val sides = 3 + (i % 4)
            val rad = (0.12f + i * 0.065f) * config.scale * (1f + audio.logBands[(i * 10).coerceIn(0, 127)] * 0.25f * config.sensitivity)
            val angle = animTimeSec * (if (i % 2 == 0) 0.5f else -0.4f) + i * 0.35f
            viz.samplePaletteColor(i / count.toFloat(), config, config.glow + 0.3f, rgb)
            for (s in 0 until sides) {
                val a0 = angle + s * (2f * PI.toFloat() / sides)
                val a1 = angle + (s + 1) * (2f * PI.toFloat() / sides)
                geom.addLine(
                    cos(a0) * rad / max(aspect, 0.5f), sin(a0) * rad,
                    cos(a1) * rad / max(aspect, 0.5f), sin(a1) * rad,
                    rgb[0], rgb[1], rgb[2], 0.85f
                )
            }
        }
    }

    private fun geomGeodesicDomeAura() = geomEntry(
        descriptor = geoDesc(
            id = "geom_geodesic_dome_aura",
            name = "Geodesic Dome Aura",
            description = "Triangulated spherical geodesic wireframe dome flexing along radial harmonic latitude bands.",
            palette = AuralisColorPalette.EMERALD,
            secondary = setOf(VisualizationMainCategory.ARCHITECTURE, VisualizationMainCategory.WORLDS_3D_TUNNELS),
            tags = listOf("geodesic", "sphere", "dome", "lattice")
        ),
        lineWidthScale = 1.5f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val latBands = (6 + config.density * 4f).roundToInt().coerceIn(5, 11)
        val lonSegs = (10 + config.density * 8f).roundToInt().coerceIn(8, 20)
        val yaw = animTimeSec * (0.35f + config.rotation * 0.6f)
        val pitch = 0.42f + sin(animTimeSec * 0.3f) * 0.22f
        val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)

        fun project(lat: Int, lon: Int): Pair<Float, Float> {
            val phi = (lat.toFloat() / latBands) * PI.toFloat() - PI.toFloat() * 0.5f
            val theta = (lon.toFloat() / lonSegs) * 2f * PI.toFloat() + (if (lat % 2 == 1) PI.toFloat() / lonSegs else 0f)
            val amp = 1f + audio.logBands[(((lat * 3 + lon) % 32) * 4).coerceIn(0, 127)] * 0.24f * config.sensitivity
            val r = 0.58f * config.scale * amp
            val x0 = cos(phi) * cos(theta) * r
            val y0 = sin(phi) * r
            val z0 = cos(phi) * sin(theta) * r
            val x1 = x0 * cy - z0 * sy
            val z1 = x0 * sy + z0 * cy
            val y2 = y0 * cp - z1 * sp
            val z2 = y0 * sp + z1 * cp + 2.2f
            val persp = 2.2f / max(z2, 0.5f)
            return ((x1 * persp) / max(aspect, 0.5f)) to (y2 * persp)
        }

        for (lat in 0 until latBands) {
            for (lon in 0 until lonSegs) {
                val p00 = project(lat, lon)
                val p01 = project(lat, (lon + 1) % lonSegs)
                val p10 = project(lat + 1, lon)
                viz.samplePaletteColor(lat / latBands.toFloat(), config, 0.7f + audio.mid * 0.3f, rgb)
                geom.addLine(p00.first, p00.second, p01.first, p01.second, rgb[0], rgb[1], rgb[2], 0.72f)
                geom.addLine(p00.first, p00.second, p10.first, p10.second, rgb[0], rgb[1], rgb[2], 0.62f)
                if (lat > 0 && lat < latBands - 1) {
                    val p11 = project(lat + 1, (lon + 1) % lonSegs)
                    geom.addLine(p00.first, p00.second, p11.first, p11.second, rgb[0], rgb[1], rgb[2], 0.45f)
                }
            }
        }
    }

    private fun geomPenroseTilingPulse() = shaderEntry(
        descriptor = geoDesc(
            id = "geom_penrose_tiling_pulse",
            name = "Penrose Resonance Tiling",
            description = "Five-fold quasi-crystalline Penrose interference lattice shimmering in harmonic waves.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.EMBER,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.KALEIDOSCOPE),
            tags = listOf("penrose", "quasicrystal", "tiling", "five-fold")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (5.5 / max(uParams1.x, 0.4));
                float sum = 0.0;
                float edge = 0.0;
                for (int i = 0; i < 5; i++) {
                    float a = float(i) * 1.256637 + uTime * 0.12 * uParams0.x;
                    vec2 dir = vec2(cos(a), sin(a));
                    float w = dot(p, dir) * (1.2 + 0.4 * uParams0.z) + uTime * 0.35 + sampleSpectrum(float(i) * 0.2) * 1.6 * uParams0.y;
                    sum += cos(w * 3.14159);
                    edge += smoothstep(0.92, 1.0, abs(cos(w * 1.5708)));
                }
                float val = clamp(abs(sum) * 0.28 + edge * 0.6, 0.0, 1.0);
                vec3 col = mix(uColBg, samplePalette(sum * 0.12), val * (0.9 + uPulse.x * 0.6));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun geomTesseractHypercube() = geomEntry(
        descriptor = geoDesc(
            id = "geom_tesseract_hypercube",
            name = "4D Tesseract Projection",
            description = "Rotating 4-dimensional hypercube projected cleanly through 3D perspective into 2D space.",
            palette = AuralisColorPalette.CYBERPUNK,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.WORLDS_3D_TUNNELS),
            tags = listOf("4d", "tesseract", "hypercube", "projection")
        ),
        lineWidthScale = 2.0f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rotXW = animTimeSec * (0.4f + config.rotation * 0.6f)
        val rotYZ = animTimeSec * 0.31f + audio.bass * 0.3f
        val rotXY = animTimeSec * 0.21f
        val cxw = cos(rotXW); val sxw = sin(rotXW)
        val cyz = cos(rotYZ); val syz = sin(rotYZ)
        val cxy = cos(rotXY); val sxy = sin(rotXY)

        val projected = Array(16) { FloatArray(2) }
        val wDepths = FloatArray(16)
        for (i in 0 until 16) {
            val x = if ((i and 1) != 0) 1f else -1f
            val y = if ((i and 2) != 0) 1f else -1f
            val z = if ((i and 4) != 0) 1f else -1f
            val w = if ((i and 8) != 0) 1f else -1f
            val x1 = x * cxw - w * sxw
            val w1 = x * sxw + w * cxw
            val y1 = y * cyz - z * syz
            val z1 = y * syz + z * cyz
            val x2 = x1 * cxy - y1 * sxy
            val y2 = x1 * sxy + y1 * cxy
            val wScale = (1.6f / max(2.6f - w1, 0.6f)) * config.scale * (0.36f + audio.bass * 0.08f)
            val x3 = x2 * wScale; val y3 = y2 * wScale; val z3 = z1 * wScale
            val p3 = 2.2f / max(2.4f - z3, 0.5f)
            projected[i][0] = (x3 * p3) / max(aspect, 0.5f)
            projected[i][1] = y3 * p3
            wDepths[i] = (w1 + 1f) * 0.5f
        }
        var edgeIdx = 0
        for (i in 0 until 16) {
            for (bit in 0 until 4) {
                val j = i xor (1 shl bit)
                if (i < j) {
                    viz.samplePaletteColor(edgeIdx / 32f, config, 0.65f + wDepths[i] * 0.45f + audio.beatPulse * 0.35f, rgb)
                    geom.addLine(projected[i][0], projected[i][1], projected[j][0], projected[j][1], rgb[0], rgb[1], rgb[2], 0.85f)
                    edgeIdx++
                }
            }
            viz.samplePaletteColor(wDepths[i], config, config.glow + 0.4f, rgb)
            geom.addPoint(projected[i][0], projected[i][1], 6f + audio.beatPulse * 5f, rgb[0], rgb[1], rgb[2], 0.9f)
        }
    }

    private fun geomIslamicStarRosette() = shaderEntry(
        descriptor = geoDesc(
            id = "geom_islamic_star_rosette",
            name = "Star Rosette Tessellation",
            description = "Intricate multi-pointed radial star rosettes interlocking harmoniously across beats.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.GEOMETRIC_KALEIDOSCOPE,
            secondary = setOf(VisualizationMainCategory.KALEIDOSCOPE, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("rosette", "tessellation", "star", "geometric")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (3.2 / max(uParams1.x, 0.4));
                vec2 cell = fract(p) - 0.5;
                float r = length(cell);
                float a = atan(cell.y, cell.x + 1e-5) + uTime * 0.25 * uParams0.x;
                float star = abs(cos(a * 4.0)) * 0.16 + 0.24 + uAudio.y * 0.08;
                float d1 = exp(-abs(r - star) * 26.0);
                float d2 = exp(-abs(r - (0.44 - star * 0.45)) * 22.0);
                float glow = clamp(d1 + d2 * 0.85, 0.0, 1.0);
                vec3 col = mix(uColBg, samplePalette(length(floor(p)) * 0.2 + r), glow * (0.9 + uPulse.x * 0.5));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun geomHexHoneycombWave() = shaderEntry(
        descriptor = geoDesc(
            id = "geom_hex_honeycomb_wave",
            name = "Hexagonal Honeycomb Ripple",
            description = "Beveled hexagonal grid cells rippling outward with sub-bass shockwaves.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.EMERALD,
            secondary = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("hexagon", "honeycomb", "ripple", "cells")
        ),
        fragmentBody = """
            float hexDist(vec2 p) {
                p = abs(p);
                return max(dot(p, normalize(vec2(1.0, 1.73205))), p.x);
            }
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0) * (7.0 + uParams0.z * 6.0);
                vec2 r = vec2(1.0, 1.73205);
                vec2 h = r * 0.5;
                vec2 a = mod(uv, r) - h;
                vec2 b = mod(uv - h, r) - h;
                vec2 gv = dot(a, a) < dot(b, b) ? a : b;
                vec2 id = uv - gv;
                float hd = hexDist(gv);
                float distC = length(id) * 0.12;
                float band = sampleSpectrum(clamp(distC, 0.0, 1.0)) * uParams0.y;
                float pulse = 0.5 + 0.5 * sin(length(id) * 1.4 - uTime * 3.5 * uParams0.x);
                float cell = smoothstep(0.47, 0.36, hd) * (0.25 + band * 1.1 + pulse * 0.3);
                float border = smoothstep(0.42, 0.48, hd) * (0.4 + uPulse.x * 0.7);
                vec3 col = mix(uColBg, samplePalette(distC), cell + border * 0.6);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun geomMobiusRibbonMesh() = geomEntry(
        descriptor = geoDesc(
            id = "geom_mobius_ribbon_mesh",
            name = "Möbius Wireframe Ribbon",
            description = "Twisted 3D non-orientable Möbius mesh rotating gracefully with stereo balance.",
            palette = AuralisColorPalette.VIOLET,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.WORLDS_3D_TUNNELS),
            tags = listOf("mobius", "strip", "topology", "wireframe")
        ),
        lineWidthScale = 1.6f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val uSteps = (36 + config.density * 28f).roundToInt().coerceIn(28, 72)
        val vSteps = 5
        val yaw = animTimeSec * (0.4f + config.rotation * 0.6f)
        val pitch = 0.5f + sin(animTimeSec * 0.37f) * 0.25f
        val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)

        fun pt(uIdx: Int, vIdx: Int): Pair<Float, Float> {
            val u = (uIdx.toFloat() / uSteps) * 2f * PI.toFloat()
            val v = ((vIdx.toFloat() / (vSteps - 1)) - 0.5f) * 0.44f * (1f + audio.logBands[((uIdx % 32) * 4).coerceIn(0, 127)] * 0.6f * config.sensitivity)
            val rad = 0.56f * config.scale
            val halfU = u * 0.5f
            val x0 = (rad + v * cos(halfU)) * cos(u)
            val y0 = (rad + v * cos(halfU)) * sin(u)
            val z0 = v * sin(halfU)
            val x1 = x0 * cy - z0 * sy
            val z1 = x0 * sy + z0 * cy
            val y2 = y0 * cp - z1 * sp
            val z2 = y0 * sp + z1 * cp + 2.1f
            val p = 2.1f / max(z2, 0.5f)
            return ((x1 * p) / max(aspect, 0.5f)) to (y2 * p)
        }

        for (i in 0 until uSteps) {
            viz.samplePaletteColor(i / uSteps.toFloat(), config, 0.7f + audio.mid * 0.35f, rgb)
            for (v in 0 until vSteps) {
                val p0 = pt(i, v)
                val p1 = pt((i + 1) % uSteps, if (i + 1 == uSteps) (vSteps - 1 - v) else v)
                geom.addLine(p0.first, p0.second, p1.first, p1.second, rgb[0], rgb[1], rgb[2], 0.75f)
                if (v < vSteps - 1 && i % 2 == 0) {
                    val pUp = pt(i, v + 1)
                    geom.addLine(p0.first, p0.second, pUp.first, pUp.second, rgb[0], rgb[1], rgb[2], 0.48f)
                }
            }
        }
    }

    private fun geomVoronoiCrystalShards() = shaderEntry(
        descriptor = geoDesc(
            id = "geom_voronoi_crystal_shards",
            name = "Crystal Shard Lattice",
            description = "Faceted Voronoi crystal mosaic reflecting iridescent highlights on transient peaks.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            palette = AuralisColorPalette.ICE_BLUE,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.ABSTRACT_ART),
            tags = listOf("voronoi", "crystal", "shards", "facets")
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0) * (3.5 + uParams0.z * 3.5);
                vec2 n = floor(uv);
                vec2 f = fract(uv);
                float md = 8.0;
                float md2 = 8.0;
                vec2 cid = vec2(0.0);
                for (int j = -1; j <= 1; j++) {
                    for (int i = -1; i <= 1; i++) {
                        vec2 g = vec2(float(i), float(j));
                        vec2 o = vec2(hash21(n + g), hash21(n + g + 17.3));
                        o = 0.5 + 0.42 * sin(uTime * 0.8 * uParams0.x + 6.2831 * o + uAudio.x * 1.5);
                        vec2 r = g + o - f;
                        float d = dot(r, r);
                        if (d < md) {
                            md2 = md;
                            md = d;
                            cid = n + g;
                        } else if (d < md2) {
                            md2 = d;
                        }
                    }
                }
                float edge = exp(-abs(sqrt(md2) - sqrt(md)) * 18.0);
                float tone = hash21(cid);
                float band = sampleSpectrum(tone) * uParams0.y;
                vec3 col = mix(uColBg, samplePalette(tone), 0.25 + band * 0.85 + edge * (0.6 + uPulse.x * 0.6));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun geomHarmonicPendulumWeb() = geomEntry(
        descriptor = geoDesc(
            id = "geom_harmonic_pendulum_web",
            name = "Harmonic Chord Web",
            description = "Cardioid modular multiplication chord strings shimmering across circular frequency nodes.",
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.GEOMETRIC_RINGS,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("cardioid", "chords", "modular", "string-art")
        ),
        lineWidthScale = 1.25f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = (48 + config.density * 48f).roundToInt().coerceIn(36, 120)
        val mult = 2f + sin(animTimeSec * 0.2f * config.speed) * 1.5f + audio.bass * 1.2f
        val r = 0.72f * config.scale
        for (i in 0 until n) {
            val a0 = (i.toFloat() / n) * 2f * PI.toFloat() + animTimeSec * 0.1f * config.rotation
            val a1 = ((i * mult) / n) * 2f * PI.toFloat() + animTimeSec * 0.1f * config.rotation
            val band = audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * config.sensitivity
            viz.samplePaletteColor(i / n.toFloat(), config, 0.45f + band * 0.8f, rgb)
            geom.addLine(
                cos(a0) * r / max(aspect, 0.5f), sin(a0) * r,
                cos(a1) * r / max(aspect, 0.5f), sin(a1) * r,
                rgb[0], rgb[1], rgb[2], 0.32f + band * 0.45f
            )
        }
    }

    private fun geomOrigamiFoldPlanes() = geomEntry(
        descriptor = geoDesc(
            id = "geom_origami_fold_planes",
            name = "Origami Fold Planes",
            description = "Faceted triangular origami planes folding smoothly along beat-reactive hinge axes.",
            palette = AuralisColorPalette.EMBER,
            secondary = setOf(VisualizationMainCategory.ABSTRACT_ART, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("origami", "planes", "facets", "fold")
        ),
        additive = false,
        lineWidthScale = 1.4f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val cols = 6; val rows = 5
        val pts = Array(cols + 1) { FloatArray((rows + 1) * 2) }
        for (x in 0..cols) {
            for (y in 0..rows) {
                val nx = (x.toFloat() / cols - 0.5f) * 1.55f * config.scale
                val ny = (y.toFloat() / rows - 0.5f) * 1.45f * config.scale
                val band = audio.logBands[(((x * 5 + y * 3) % 32) * 4).coerceIn(0, 127)] * config.sensitivity
                val dz = sin(animTimeSec * 1.6f * config.speed + x * 0.9f + y * 1.1f) * (0.08f + band * 0.2f)
                pts[x][y * 2] = (nx + dz * 0.4f) / max(aspect, 0.5f)
                pts[x][y * 2 + 1] = ny + dz
            }
        }
        for (x in 0 until cols) {
            for (y in 0 until rows) {
                val x00 = pts[x][y * 2]; val y00 = pts[x][y * 2 + 1]
                val x10 = pts[x + 1][y * 2]; val y10 = pts[x + 1][y * 2 + 1]
                val x01 = pts[x][(y + 1) * 2]; val y01 = pts[x][(y + 1) * 2 + 1]
                val x11 = pts[x + 1][(y + 1) * 2]; val y11 = pts[x + 1][(y + 1) * 2 + 1]
                val b = audio.logBands[(((x + y * 2) % 32) * 4).coerceIn(0, 127)] * config.sensitivity
                viz.samplePaletteColor((x + y) / 11f, config, 0.45f + b * 0.8f, rgb)
                geom.addTriangle(x00, y00, rgb[0], rgb[1], rgb[2], 0.55f, x10, y10, rgb[0], rgb[1], rgb[2], 0.55f, x11, y11, rgb[0], rgb[1], rgb[2], 0.55f)
                viz.samplePaletteColor((x + y + 0.5f) / 11f, config, 0.35f + b * 0.7f, rgb)
                geom.addTriangle(x00, y00, rgb[0], rgb[1], rgb[2], 0.55f, x11, y11, rgb[0], rgb[1], rgb[2], 0.55f, x01, y01, rgb[0], rgb[1], rgb[2], 0.55f)
                geom.addLine(x00, y00, x11, y11, 1f, 1f, 1f, 0.25f + b * 0.3f)
            }
        }
    }

    // ==================== 12 PARTICLES ====================

    private fun partFlockingBoids() = geomEntry(
        descriptor = partDesc(
            id = "part_flocking_boids",
            name = "Harmonic Flocking Swarm",
            description = "Synchronized luminous boid ribbons sweeping smoothly through melodic curl currents.",
            palette = AuralisColorPalette.AURORA,
            secondary = setOf(VisualizationMainCategory.ORGANIC_CELLULAR, VisualizationMainCategory.NATURE_ELEMENTS),
            tags = listOf("boids", "flock", "swarm", "birds")
        ),
        lineWidthScale = 1.6f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val count = viz.scaledParticleCount(140, toolkit, config)
        val aspect = toolkit.aspectRatio()
        val t = animTimeSec * (0.7f + config.speed * 0.5f)
        for (i in 0 until count) {
            val seed = i * 0.6180339f
            val band = audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * config.sensitivity
            val ang = t * (0.8f + (i % 5) * 0.14f) + seed * 12f
            val rx = sin(ang * 0.7f + cos(t * 0.4f + seed * 3f)) * (0.65f + band * 0.25f) * config.scale
            val ry = cos(ang * 0.9f + sin(t * 0.5f + seed * 5f)) * (0.55f + audio.mid * 0.25f) * config.scale
            val px = rx / max(aspect, 0.5f)
            val dx = cos(ang) * 0.045f * (1f + audio.beatPulse)
            val dy = -sin(ang) * 0.045f * (1f + audio.beatPulse)
            viz.samplePaletteColor(i / count.toFloat(), config, 0.65f + band * 0.6f, rgb)
            geom.addPoint(px, ry, 5f + band * 7f, rgb[0], rgb[1], rgb[2], 0.92f)
            geom.addLine(px, ry, px - dx / max(aspect, 0.5f), ry - dy, rgb[0], rgb[1], rgb[2], 0.55f)
        }
    }

    private fun partMagneticDipoles() = geomEntry(
        descriptor = partDesc(
            id = "part_magnetic_dipoles",
            name = "Magnetic Dipole Field",
            description = "Charged particles tracing glowing dipole flux arcs between dual stereo poles.",
            palette = AuralisColorPalette.ICE_BLUE,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("magnet", "dipole", "flux", "poles")
        ),
        lineWidthScale = 1.4f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val count = viz.scaledParticleCount(160, toolkit, config)
        val poleSep = 0.42f * config.scale
        for (i in 0 until count) {
            val lineId = i % 10
            val r0 = 0.22f + lineId * 0.11f + audio.bass * 0.18f
            val u = ((animTimeSec * (0.4f + config.speed * 0.35f) + i * 0.073f) % 1f) * PI.toFloat()
            val sign = if (i % 2 == 0) 1f else -1f
            val sinU = sin(u)
            val rad = r0 * sinU * sinU
            val x = (rad * cos(u) + (if (cos(u) >= 0f) 0.02f else -0.02f))
            val y = sign * rad * sinU * (1f + audio.logBands[(lineId * 12).coerceIn(0, 127)] * 0.35f * config.sensitivity)
            val px = (x * 1.15f + (lineId - 4.5f) * 0.005f) / max(aspect, 0.5f)
            viz.samplePaletteColor(lineId / 10f, config, 0.6f + audio.mid * 0.5f, rgb)
            geom.addPoint(px, y, 4.5f + audio.beatPulse * 5f, rgb[0], rgb[1], rgb[2], 0.9f)
        }
        viz.samplePaletteColor(0f, config, config.glow + 0.5f, rgb)
        geom.addPoint(-poleSep / max(aspect, 0.5f), 0f, 16f + audio.rmsLeft * 12f, rgb[0], rgb[1], rgb[2], 0.95f)
        geom.addPoint(poleSep / max(aspect, 0.5f), 0f, 16f + audio.rmsRight * 12f, rgb[0], rgb[1], rgb[2], 0.95f)
    }

    private fun partAuroraSnowfall() = geomEntry(
        descriptor = partDesc(
            id = "part_aurora_snowfall",
            name = "Bioluminescent Embers",
            description = "Floating glowing embers & crisp crystalline particles drifting across harmonic updrafts.",
            palette = AuralisColorPalette.EMBER,
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.DREAMSCAPES),
            tags = listOf("embers", "snow", "drift", "fireflies")
        )
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val count = viz.scaledParticleCount(180, toolkit, config)
        for (i in 0 until count) {
            val h1 = ((i * 37 % 100) / 100f)
            val h2 = ((i * 73 % 100) / 100f)
            val speed = 0.14f + h1 * 0.25f + audio.treble * 0.22f
            val y = (((h2 + animTimeSec * speed * config.speed) % 1f) * 2.1f) - 1.05f
            val x = (h1 * 2f - 1f) + sin(animTimeSec * 1.4f + i) * (0.06f + audio.mid * 0.08f)
            val band = audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * config.sensitivity
            viz.samplePaletteColor(h1, config, 0.5f + band * 0.8f, rgb)
            geom.addPoint(x, y, 3.5f + band * 10f + audio.beatPulse * 4f, rgb[0], rgb[1], rgb[2], 0.88f)
        }
    }

    private fun partAttractorLorenzSwarm() = geomEntry(
        descriptor = partDesc(
            id = "part_attractor_lorenz_swarm",
            name = "Strange Attractor Swarm",
            description = "Particle swarm tracing dual-lobe Lorenz chaotic trajectories pulsing with bass energy.",
            palette = AuralisColorPalette.VIOLET,
            motif = VisualizationThumbnailMotif.PARTICLE_ORBIT,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.COSMIC_SPACE),
            tags = listOf("lorenz", "attractor", "chaos", "butterfly")
        ),
        lineWidthScale = 1.3f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val steps = viz.scaledParticleCount(220, toolkit, config)
        var x = 0.1f + sin(animTimeSec * 0.4f) * 0.05f
        var y = 0.0f
        var z = 25.0f
        val dt = 0.0085f
        val rho = 28f + audio.bass * 6f
        val sigma = 10f
        val beta = 8f / 3f
        val rot = animTimeSec * 0.28f * (0.3f + config.rotation)
        val cr = cos(rot); val sr = sin(rot)
        var prevX = 0f; var prevY = 0f
        for (i in 0 until steps) {
            val dx = sigma * (y - x)
            val dy = x * (rho - z) - y
            val dz = x * y - beta * z
            x += dx * dt; y += dy * dt; z += dz * dt
            val sx = (x * cr - (z - 25f) * sr) * 0.032f * config.scale / max(aspect, 0.5f)
            val sy = (y * 0.028f + (z - 25f) * 0.012f) * config.scale
            val band = audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * config.sensitivity
            viz.samplePaletteColor(i / steps.toFloat(), config, 0.65f + band * 0.55f, rgb)
            geom.addPoint(sx, sy, 3.8f + band * 6f, rgb[0], rgb[1], rgb[2], 0.9f)
            if (i > 0) geom.addLine(prevX, prevY, sx, sy, rgb[0], rgb[1], rgb[2], 0.45f)
            prevX = sx; prevY = sy
        }
    }

    private fun partShockwaveFountain() = geomEntry(
        descriptor = partDesc(
            id = "part_shockwave_fountain",
            name = "Beat Fountain Cascade",
            description = "Parabolic particle jets arcing upward from the bass floor and cascading cleanly downward.",
            palette = AuralisColorPalette.EMBER,
            motif = VisualizationThumbnailMotif.PARTICLE_BURST,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("fountain", "jets", "gravity", "cascade")
        )
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val count = viz.scaledParticleCount(180, toolkit, config)
        val gravity = 1.65f
        for (i in 0 until count) {
            val phase = ((animTimeSec * (0.65f + config.speed * 0.35f) + (i * 0.037f)) % 1.35f)
            val norm = phase / 1.35f
            val angle = (((i * 29 % 100) / 100f) - 0.5f) * 0.95f
            val v0 = (1.55f + audio.bass * 0.65f + audio.beatPulse * 0.45f) * config.scale
            val vx = sin(angle) * 0.72f * v0
            val vy = cos(angle) * v0
            val px = vx * phase
            val py = -0.88f + vy * phase - 0.5f * gravity * phase * phase
            val band = audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * config.sensitivity
            viz.samplePaletteColor(norm, config, (1f - norm * 0.5f) * (0.8f + band * 0.6f), rgb)
            geom.addPoint(px, py, (1f - norm * 0.4f) * (5f + band * 7f), rgb[0], rgb[1], rgb[2], 1f - norm * 0.7f)
        }
    }

    private fun partAcousticChladniSand() = geomEntry(
        descriptor = partDesc(
            id = "part_acoustic_chladni_sand",
            name = "Chladni Nodal Sand",
            description = "Luminous particles migrating into resonant acoustic Chladni nodal patterns.",
            palette = AuralisColorPalette.EMBER,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.MINIMAL_CLEAN),
            tags = listOf("chladni", "cymatics", "nodes", "sand")
        )
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val count = viz.scaledParticleCount(240, toolkit, config)
        val n = 2f + (audio.bass * 4f).roundToInt().toFloat()
        val m = 3f + (audio.mid * 4f).roundToInt().toFloat()
        for (i in 0 until count) {
            val u = ((i * 43 % 100) / 100f) * 2f - 1f
            val v = ((i * 89 % 100) / 100f) * 2f - 1f
            val chladni = cos(n * PI.toFloat() * u) * cos(m * PI.toFloat() * v) - cos(m * PI.toFloat() * u) * cos(n * PI.toFloat() * v)
            val jitter = abs(chladni) * (0.04f + audio.treble * 0.08f)
            val px = (u * 0.85f * config.scale + sin(animTimeSec * 4f + i) * jitter) / max(aspect, 0.5f)
            val py = v * 0.85f * config.scale + cos(animTimeSec * 3.5f + i) * jitter
            val nodeGlow = (1f - min(1f, abs(chladni) * 1.4f))
            viz.samplePaletteColor(nodeGlow, config, 0.45f + nodeGlow * 0.85f, rgb)
            geom.addPoint(px, py, 3.5f + nodeGlow * 6f, rgb[0], rgb[1], rgb[2], 0.35f + nodeGlow * 0.65f)
        }
    }

    private fun partLightningSparkNodes() = geomEntry(
        descriptor = partDesc(
            id = "part_lightning_spark_nodes",
            name = "Arcing Spark Nodes",
            description = "Constellation of energetic spark particles firing crisp harmonic arcs between neighbors.",
            palette = AuralisColorPalette.CYBERPUNK,
            secondary = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.CYBERPUNK),
            tags = listOf("sparks", "arcs", "network", "lightning")
        ),
        lineWidthScale = 1.5f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = 36
        val xs = FloatArray(n)
        val ys = FloatArray(n)
        for (i in 0 until n) {
            val a = i * 0.42f + animTimeSec * (0.4f + (i % 3) * 0.15f) * config.speed
            val r = (0.25f + (i % 6) * 0.11f + audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * 0.14f * config.sensitivity) * config.scale
            xs[i] = cos(a) * r / max(aspect, 0.5f)
            ys[i] = sin(a * 1.15f + i) * r
            viz.samplePaletteColor(i / n.toFloat(), config, 0.7f + audio.beatPulse * 0.5f, rgb)
            geom.addPoint(xs[i], ys[i], 5.5f + audio.beatPulse * 5f, rgb[0], rgb[1], rgb[2], 0.95f)
        }
        val thresh = 0.36f + audio.mid * 0.22f
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val dx = xs[i] - xs[j]; val dy = ys[i] - ys[j]
                val d = sqrt(dx * dx + dy * dy)
                if (d < thresh) {
                    val alpha = (1f - d / thresh) * (0.45f + audio.beatPulse * 0.5f)
                    viz.samplePaletteColor((i + j) / 72f, config, 0.85f, rgb)
                    geom.addLine(xs[i], ys[i], xs[j], ys[j], rgb[0], rgb[1], rgb[2], alpha)
                }
            }
        }
    }

    private fun partQuantumProbabilityCloud() = hybridEntry(
        descriptor = partDesc(
            id = "part_quantum_probability_cloud",
            name = "Quantum Orbital Cloud",
            description = "Radiant orbital probability shader core encircled by quantized phase particle shells.",
            tech = VisualizationRenderTech.OPENGL_ES_HYBRID,
            palette = AuralisColorPalette.ICE_BLUE,
            motif = VisualizationThumbnailMotif.PARTICLE_ORBIT,
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("quantum", "orbital", "cloud", "hybrid")
        ),
        backgroundFragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0);
                float r = length(p);
                float a = atan(p.y, p.x + 1e-5);
                float lobe = abs(cos(a * 2.0 + uTime * 0.4)) * 0.22 + 0.14;
                float cloud = exp(-abs(r - lobe) * 9.0) * (0.6 + uAudio.x * 0.8);
                vec3 col = mix(uColBg, samplePalette(r * 1.5), cloud);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    ) { viz, toolkit, audio, config, animTimeSec ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rgb = FloatArray(3)
        val count = viz.scaledParticleCount(160, toolkit, config)
        for (i in 0 until count) {
            val shell = 1 + (i % 3)
            val a = animTimeSec * (0.8f / shell) * config.speed + i * 0.39f
            val r = (shell * 0.21f + sin(a * 2f) * 0.08f) * config.scale * (1f + audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * 0.2f * config.sensitivity)
            viz.samplePaletteColor(shell / 3f, config, 0.7f + audio.treble * 0.5f, rgb)
            geom.addPoint(cos(a) * r / max(aspect, 0.5f), sin(a) * r, 4f + audio.beatPulse * 4f, rgb[0], rgb[1], rgb[2], 0.88f)
        }
    }

    private fun partSpiralCometSwarm() = geomEntry(
        descriptor = partDesc(
            id = "part_spiral_comet_swarm",
            name = "Spiral Comet Tails",
            description = "Swirling luminous comets trailing smoothly around dual audio-reactive attractors.",
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.PARTICLE_ORBIT,
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.FLUID_LIQUID),
            tags = listOf("comet", "spiral", "tails", "swirl")
        ),
        trailScale = 0.90f,
        lineWidthScale = 2.0f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val comets = (16 + config.particleCount * 16f).roundToInt().coerceIn(12, 42)
        for (i in 0 until comets) {
            val band = audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * config.sensitivity
            val baseA = animTimeSec * (1.2f + (i % 4) * 0.25f) * config.speed + i * 0.62f
            val r = (0.14f + (i / comets.toFloat()) * 0.68f) * config.scale * (1f + band * 0.2f)
            val x0 = cos(baseA) * r / max(aspect, 0.5f); val y0 = sin(baseA) * r
            val x1 = cos(baseA - 0.18f) * (r * 0.95f) / max(aspect, 0.5f); val y1 = sin(baseA - 0.18f) * (r * 0.95f)
            viz.samplePaletteColor(i / comets.toFloat(), config, 0.7f + band * 0.6f, rgb)
            geom.addPoint(x0, y0, 6f + band * 7f, rgb[0], rgb[1], rgb[2], 0.95f)
            geom.addLine(x0, y0, x1, y1, rgb[0], rgb[1], rgb[2], 0.7f)
        }
    }

    private fun partRaindropRippleSparks() = geomEntry(
        descriptor = partDesc(
            id = "part_raindrop_ripple_sparks",
            name = "Raindrop Impact Sparks",
            description = "Horizontal basin strikes blooming into expanding rings and rebounding upward droplets.",
            palette = AuralisColorPalette.ICE_BLUE,
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.UNDERWATER),
            tags = listOf("rain", "ripples", "droplets", "splash")
        ),
        lineWidthScale = 1.4f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val drops = (10 + config.particleCount * 10f).roundToInt().coerceIn(8, 24)
        for (i in 0 until drops) {
            val cycle = (animTimeSec * (0.7f + (i % 5) * 0.12f) * config.speed + i * 0.37f) % 1.4f
            val x = (((i * 53 % 100) / 100f) * 1.7f - 0.85f)
            val impactY = -0.35f + ((i * 19 % 100) / 100f) * 0.55f
            viz.samplePaletteColor(i / drops.toFloat(), config, 0.7f + audio.treble * 0.5f, rgb)
            if (cycle < 0.5f) {
                val dropY = 0.95f - (cycle / 0.5f) * (0.95f - impactY)
                geom.addLine(x, dropY, x, dropY + 0.08f, rgb[0], rgb[1], rgb[2], 0.85f)
            } else {
                val r = (cycle - 0.5f) * (0.28f + audio.bass * 0.18f) * config.scale
                val alpha = 1f - (cycle - 0.5f) / 0.9f
                val segs = 24
                val safeAspect = max(aspect, 0.5f)
                for (s in 0 until segs) {
                    val a0 = s * (2f * PI.toFloat() / segs)
                    val a1 = (s + 1) * (2f * PI.toFloat() / segs)
                    geom.addCapsuleSegment(
                        x + cos(a0) * r / safeAspect, impactY + sin(a0) * r * 0.35f,
                        x + cos(a1) * r / safeAspect, impactY + sin(a1) * r * 0.35f,
                        0.0045f, safeAspect, rgb[0], rgb[1], rgb[2], alpha
                    )
                }
                geom.addPoint(x, impactY + sin((cycle - 0.5f) * PI.toFloat()) * 0.2f, 4.5f, rgb[0], rgb[1], rgb[2], alpha)
            }
        }
    }

    private fun partPrismRefractionDust() = geomEntry(
        descriptor = partDesc(
            id = "part_prism_refraction_dust",
            name = "Prism Spectral Dust",
            description = "Chromatic frequency-sorted dust streams fanning diagonally through a radiant prism beam.",
            palette = AuralisColorPalette.NEON,
            secondary = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.LIGHT_ENERGY),
            tags = listOf("prism", "refraction", "spectral", "dust")
        )
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val count = viz.scaledParticleCount(200, toolkit, config)
        for (i in 0 until count) {
            val bandIdx = i % 32
            val bandNorm = bandIdx / 31f
            val band = audio.logBands[(bandIdx * 4).coerceIn(0, 127)] * config.sensitivity
            val t = ((animTimeSec * (0.4f + band * 0.35f) * config.speed + (i * 0.023f)) % 1f)
            val px = -0.95f + t * 1.9f
            val spread = (bandNorm - 0.5f) * 1.25f * (0.2f + t) * config.scale
            val py = spread + sin(animTimeSec * 2f + i) * 0.02f
            viz.samplePaletteColor(bandNorm, config, 0.55f + band * 0.85f, rgb)
            geom.addPoint(px, py, 3.8f + band * 8f, rgb[0], rgb[1], rgb[2], (1f - t * 0.4f) * (0.4f + band * 0.6f))
        }
    }

    private fun partGravityWellSlingshot() = geomEntry(
        descriptor = partDesc(
            id = "part_gravity_well_slingshot",
            name = "Binary Gravity Slingshot",
            description = "Particles tracing figure-eight slingshot arcs around twin orbiting stereo mass wells.",
            palette = AuralisColorPalette.CYBERPUNK,
            motif = VisualizationThumbnailMotif.PARTICLE_ORBIT,
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("gravity", "binary", "slingshot", "lemniscate")
        ),
        trailScale = 0.88f
    ) { viz, toolkit, audio, config, animTimeSec, rgb ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val count = viz.scaledParticleCount(170, toolkit, config)
        val aScale = 0.68f * config.scale * (1f + audio.bass * 0.16f)
        for (i in 0 until count) {
            val t = animTimeSec * (0.85f + config.speed * 0.45f) + i * 0.09f
            val denom = 1f + sin(t) * sin(t)
            val lx = (aScale * cos(t) / denom) / max(aspect, 0.5f)
            val ly = (aScale * sin(t) * cos(t) / denom) * (1f + audio.logBands[((i % 32) * 4).coerceIn(0, 127)] * 0.35f * config.sensitivity)
            viz.samplePaletteColor(i / count.toFloat(), config, 0.65f + audio.mid * 0.5f, rgb)
            geom.addPoint(lx, ly, 4.5f + audio.beatPulse * 5f, rgb[0], rgb[1], rgb[2], 0.9f)
        }
    }
}
