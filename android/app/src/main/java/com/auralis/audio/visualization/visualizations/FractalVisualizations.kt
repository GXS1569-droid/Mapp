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
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 11 new Fractal visualizations (+1 existing geom_fractal_inspired = 12 FRACTALS total).
 */
object FractalVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        juliaOrbitBloom(),
        mandelbrotBeatZoom(),
        burningShipPulse(),
        sierpinskiHarmonicWeb(),
        kaliFoldKaleidoFractal(),
        newtonBasinRipples(),
        apollonianOrbitals(),
        recursiveTreeSpectrum(),
        kochSnowflakeResonance(),
        dragonCurveAudioRibbon(),
        mengerSliceCorridor()
    )

    private fun fractalDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        perfTier: VisualizationPerfTier = VisualizationPerfTier.STANDARD,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.MATHEMATICAL),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.VIOLET,
        customParams: List<VisualizationSpecificParamDef> = emptyList()
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.E_GEOMETRIC,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(
            palette = palette,
            trailDecay = 0.72f,
            extraParameters = customParams.associate { it.key to it.defaultValue }
        ),
        primaryCategory = VisualizationMainCategory.FRACTALS,
        secondaryCategories = secondary,
        searchTags = listOf("fractal", "recursive", "math") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = perfTier,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_FRACTAL, densityHint = 6, circular = true),
        customParameterDefs = customParams
    )

    private fun juliaOrbitBloom() = shaderEntry(
        descriptor = fractalDesc(
            id = "frac_julia_orbit_bloom",
            name = "Julia Orbit Bloom",
            description = "Dynamic complex Julia set whose seed morphs continuously with stereo balance and sub-bass pulse.",
            perfTier = VisualizationPerfTier.HEAVY,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.COSMIC_SPACE),
            tags = listOf("julia", "complex", "orbit", "bloom"),
            palette = AuralisColorPalette.VIOLET,
            customParams = listOf(
                VisualizationSpecificParamDef("orbit_trap", "Orbit Trap Bias", 0.2f, 2.0f, 1.0f),
                VisualizationSpecificParamDef("escape_power", "Iteration Gain", 0.5f, 1.5f, 1.0f)
            )
        ),
        feedbackZoom = 0.996f,
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 z = ((vUv - 0.5) * vec2(aspect, 1.0)) * (2.5 / max(uParams1.x, 0.4));
                z = rot2(uTime * 0.25 * uParams1.y) * z;
                float sens = uParams0.y;
                float trapBias = max(uCustom0.x, 0.2);
                vec2 tOff = touchCenteredAspect() * (0.28 * uTouch.z);
                vec2 c = vec2(
                    -0.745 + 0.16 * cos(uTime * 0.45) + uAudio.x * 0.11 * sens,
                    0.186 + 0.15 * sin(uTime * 0.37) + uTouch.w * 0.08
                ) + tOff;
                float minTrap = 9.0;
                float smoothIter = 0.0;
                float maxIt = clamp(32.0 * uWorkloadScale * (0.65 + 0.45 * uParams0.z), 16.0, 44.0);
                for (int i = 0; i < 44; i++) {
                    if (float(i) >= maxIt) break;
                    z = vec2(z.x * z.x - z.y * z.y, 2.0 * z.x * z.y) + c;
                    float m2 = dot(z, z);
                    minTrap = min(minTrap, abs(length(z) - trapBias * (0.45 + uAudio.y * 0.25 * sens)));
                    if (m2 > 24.0) break;
                    smoothIter += 1.0;
                }
                float trapGlow = exp(-minTrap * (5.0 + uPulse.x * 4.0)) * uCustom0.y;
                float band = sampleSpectrum(fract(smoothIter / 32.0)) * sens;
                vec3 col = mix(uColBg, samplePalette(smoothIter * 0.06 + minTrap), clamp(smoothIter / maxIt, 0.0, 1.0));
                col += uColAccent * trapGlow * (0.45 + band * 0.65) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun mandelbrotBeatZoom() = shaderEntry(
        descriptor = fractalDesc(
            id = "frac_mandelbrot_beat_zoom",
            name = "Mandelbrot Harmonic Dive",
            description = "Smooth-colored Seahorse Valley dive accelerating forward on bass transients and spectral flux.",
            perfTier = VisualizationPerfTier.HEAVY,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.WORLDS_3D_TUNNELS),
            tags = listOf("mandelbrot", "zoom", "dive", "seahorse"),
            palette = AuralisColorPalette.AURORA,
            customParams = listOf(
                VisualizationSpecificParamDef("zoom_depth", "Zoom Oscillation", 0.3f, 2.0f, 1.0f)
            )
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                float sens = uParams0.y;
                float zCycle = 0.5 + 0.5 * sin(uTime * 0.35 + uAudioAtt.y * 1.2);
                float zoom = exp(-mix(1.2, 5.2 * max(uCustom0.x, 0.3), zCycle)) / max(uParams1.x, 0.4);
                vec2 center = vec2(-0.74364388, 0.1318259) + touchCenteredAspect() * zoom * uTouch.z;
                vec2 c = center + rot2(uTime * 0.2 * uParams1.y) * ((vUv - 0.5) * vec2(aspect, 1.0) * zoom * 2.2);
                vec2 z = vec2(0.0);
                float iter = 0.0;
                float maxIt = clamp(36.0 * uWorkloadScale * (0.7 + uParams0.z * 0.35), 18.0, 48.0);
                for (int i = 0; i < 48; i++) {
                    if (float(i) >= maxIt) break;
                    z = vec2(z.x * z.x - z.y * z.y, 2.0 * z.x * z.y) + c;
                    if (dot(z, z) > 64.0) {
                        iter = float(i) + 1.0 - log(log(length(z))) / log(2.0);
                        break;
                    }
                    iter += 1.0;
                }
                float interior = step(maxIt - 0.5, iter);
                float norm = fract(iter * 0.08 + uAudio.x * 0.25 * sens);
                float sp = sampleSpectrum(norm) * sens;
                vec3 col = mix(samplePalette(norm) * (0.45 + sp * 0.8), uColBg * 0.4, interior);
                col += uColAccent * exp(-abs(norm - 0.5) * 14.0) * uPulse.x * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun burningShipPulse() = shaderEntry(
        descriptor = fractalDesc(
            id = "frac_burning_ship_pulse",
            name = "Burning Ship Cathedral",
            description = "Absolute-value complex fractal silhouette glowing like neon gothic spires on sub-bass hits.",
            perfTier = VisualizationPerfTier.HEAVY,
            secondary = setOf(VisualizationMainCategory.ARCHITECTURE, VisualizationMainCategory.CYBERPUNK),
            tags = listOf("burning ship", "gothic", "spires"),
            palette = AuralisColorPalette.EMBER,
            customParams = listOf(
                VisualizationSpecificParamDef("spire_glow", "Spire Contrast", 0.4f, 2.0f, 1.15f)
            )
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                float sens = uParams0.y;
                vec2 p = (vUv - 0.5) * vec2(aspect, -1.0) * (1.8 / max(uParams1.x, 0.4));
                vec2 center = vec2(-1.762, -0.028) + touchCenteredAspect() * 0.04 * uTouch.z;
                float zm = 0.045 / (1.0 + 0.4 * sin(uTime * 0.4) + uAudio.x * 0.3 * sens);
                vec2 c = center + p * zm;
                vec2 z = vec2(0.0);
                float trap = 9.0;
                float it = 0.0;
                float maxIt = clamp(32.0 * uWorkloadScale, 16.0, 40.0);
                for (int i = 0; i < 40; i++) {
                    if (float(i) >= maxIt) break;
                    z = abs(z);
                    z = vec2(z.x * z.x - z.y * z.y, 2.0 * z.x * z.y) + c;
                    trap = min(trap, min(abs(z.x), abs(z.y)));
                    if (dot(z, z) > 32.0) break;
                    it += 1.0;
                }
                float ridge = exp(-trap * 8.0 * uCustom0.x);
                float sp = sampleSpectrum(fract(it / 24.0)) * sens;
                vec3 col = mix(uColBg, samplePalette(it * 0.09 + ridge * 0.4), ridge * (0.5 + sp * 0.7) + (it / maxIt) * 0.45);
                col += uColAccent * pow(ridge, 2.0) * uPulse.x * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun sierpinskiHarmonicWeb() = shaderEntry(
        descriptor = fractalDesc(
            id = "frac_sierpinski_harmonic_web",
            name = "Sierpinski Harmonic IFS",
            description = "Folded triangle IFS distance field breathing with beat onset and spectral centroid tinting.",
            perfTier = VisualizationPerfTier.STANDARD,
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.KALEIDOSCOPE),
            tags = listOf("sierpinski", "ifs", "tetrahedron"),
            palette = AuralisColorPalette.NEON,
            customParams = listOf(
                VisualizationSpecificParamDef("fold_depth", "Fractal Folds", 3.0f, 8.0f, 6.0f)
            )
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = ((vUv - 0.5) * vec2(aspect, 1.0)) * (2.2 / max(uParams1.x, 0.4));
                p = rot2(uTime * 0.35 * uParams1.y) * p;
                float sens = uParams0.y;
                float scale = 1.0;
                int folds = int(clamp(uCustom0.x * uWorkloadScale, 3.0, 8.0));
                vec2 a1 = vec2(1.0, 1.0);
                vec2 a2 = vec2(-1.0, 1.0);
                vec2 a3 = vec2(0.0, -1.2);
                float bandBoost = 1.9 + uAudio.x * 0.25 * sens;
                for (int i = 0; i < 8; i++) {
                    if (i >= folds) break;
                    if (p.x + p.y < 0.0) p.xy = -p.yx;
                    if (p.x - p.y < 0.0) p.xy = p.yx;
                    p = p * bandBoost - vec2(0.85 + 0.15 * sin(uTime * 0.8));
                    scale *= bandBoost;
                }
                float d = (length(p) - 0.75) / scale;
                float line = exp(-abs(d) * 55.0);
                float sp = sampleSpectrum(fract(abs(d) * 8.0)) * sens;
                vec3 col = mix(uColBg, samplePalette(sp + float(folds) * 0.1), line * (0.65 + uPulse.x * 0.6));
                col += uColAccent * exp(-abs(d) * 140.0) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun kaliFoldKaleidoFractal() = shaderEntry(
        descriptor = fractalDesc(
            id = "frac_kali_fold_kaleido",
            name = "Kali Fold Inversion Matrix",
            description = "Circle-inversion fractal lattice streaming neon filaments driven by midrange harmonics.",
            perfTier = VisualizationPerfTier.STANDARD,
            secondary = setOf(VisualizationMainCategory.KALEIDOSCOPE, VisualizationMainCategory.CYBERPUNK),
            tags = listOf("kali", "inversion", "filament"),
            palette = AuralisColorPalette.CYBERPUNK,
            customParams = listOf(
                VisualizationSpecificParamDef("julia_fold", "Fold Constant", 0.5f, 1.4f, 0.92f)
            )
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = ((vUv - 0.5) * vec2(aspect, 1.0)) * (2.0 / max(uParams1.x, 0.4));
                p = rot2(uTime * 0.2 * uParams1.y) * p;
                float sens = uParams0.y;
                float acc = 0.0;
                float pa = 0.0;
                float cFold = uCustom0.x + uAudio.y * 0.18 * sens + uTouch.z * 0.12;
                for (int i = 0; i < 10; i++) {
                    if (float(i) >= 10.0 * uWorkloadScale) break;
                    p = abs(p) / max(dot(p, p), 0.04) - vec2(cFold, cFold * 0.88 + 0.12 * sin(uTime * 0.4));
                    float l = length(p);
                    acc += exp(-abs(l - pa) * 3.5);
                    pa = l;
                }
                float val = clamp(acc * 0.16, 0.0, 1.4);
                float sp = sampleSpectrum(fract(val)) * sens;
                vec3 col = mix(uColBg, samplePalette(val * 0.8 + sp * 0.3), clamp(val, 0.0, 1.0));
                col += uColAccent * pow(val, 2.2) * (0.4 + uPulse.x * 0.5) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun newtonBasinRipples() = shaderEntry(
        descriptor = fractalDesc(
            id = "frac_newton_basin_ripples",
            name = "Newton Basin Harmonics",
            description = "Complex root-finding fractal basins rippling along crystal boundaries with treble shimmer.",
            perfTier = VisualizationPerfTier.HEAVY,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.ABSTRACT_ART),
            tags = listOf("newton", "roots", "basins"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 z = ((vUv - 0.5) * vec2(aspect, 1.0)) * (2.6 / max(uParams1.x, 0.4));
                z = rot2(uTime * 0.28 * uParams1.y) * z;
                float sens = uParams0.y;
                float relax = 1.0 + 0.25 * sin(uTime * 0.9) + uAudio.x * 0.22 * sens;
                float steps = 0.0;
                for (int i = 0; i < 20; i++) {
                    vec2 z2 = vec2(z.x * z.x - z.y * z.y, 2.0 * z.x * z.y);
                    vec2 z3 = vec2(z2.x * z.x - z2.y * z.y, z2.x * z.y + z2.y * z.x) - vec2(1.0, 0.0);
                    vec2 dz = 3.0 * z2;
                    float den = max(dot(dz, dz), 0.0001);
                    vec2 div = vec2(z3.x * dz.x + z3.y * dz.y, z3.y * dz.x - z3.x * dz.y) / den;
                    z -= relax * div;
                    if (length(div) < 0.008) break;
                    steps += 1.0;
                }
                float rootAngle = (atan(z.y, z.x + 1e-5) + 3.14159) / 6.28318;
                float band = sampleSpectrum(rootAngle) * sens;
                float shade = exp(-steps * 0.13);
                vec3 col = mix(uColBg, samplePalette(rootAngle + steps * 0.03), shade * (0.55 + band * 0.65));
                col += uColAccent * exp(-abs(steps - 7.0) * 0.55) * uPulse.y * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun apollonianOrbitals() = shaderEntry(
        descriptor = fractalDesc(
            id = "frac_apollonian_orbitals",
            name = "Apollonian Sphere Gasket",
            description = "Nested tangent fractal circles glowing at edge intersections in time with percussion.",
            perfTier = VisualizationPerfTier.STANDARD,
            secondary = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS, VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("apollonian", "gasket", "circles"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = ((vUv - 0.5) * vec2(aspect, 1.0)) * (1.8 / max(uParams1.x, 0.4));
                p = rot2(uTime * 0.22 * uParams1.y) * p;
                float sens = uParams0.y;
                float scale = 1.0;
                float orbit = 0.0;
                for (int i = 0; i < 8; i++) {
                    p = -1.0 + 2.0 * fract(0.5 * p + 0.5);
                    float r2 = max(dot(p, p), 0.05);
                    float k = (1.15 + uAudio.x * 0.16 * sens) / r2;
                    p *= k;
                    scale *= k;
                    orbit += exp(-abs(r2 - 0.5) * 6.0);
                }
                float d = 0.25 * abs(p.y) / max(scale, 0.01);
                float edge = exp(-d * 95.0);
                float sp = sampleSpectrum(fract(orbit * 0.15)) * sens;
                vec3 col = mix(uColBg, samplePalette(orbit * 0.12 + sp * 0.35), clamp(edge * 0.9 + orbit * 0.08, 0.0, 1.0));
                col += uColAccent * edge * (0.4 + uPulse.x * 0.7) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun recursiveTreeSpectrum() = geomEntry(
        descriptor = fractalDesc(
            id = "frac_recursive_tree_spectrum",
            name = "Harmonic Fractal Canopy",
            description = "Audio-reactive recursive branching canopy swaying in frequency-weighted wind currents.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            perfTier = VisualizationPerfTier.STANDARD,
            secondary = setOf(VisualizationMainCategory.NATURE_ELEMENTS, VisualizationMainCategory.ORGANIC_CELLULAR),
            tags = listOf("tree", "branch", "canopy", "nature"),
            palette = AuralisColorPalette.AURORA,
            customParams = listOf(
                VisualizationSpecificParamDef("branch_spread", "Branch Angle", 0.25f, 0.85f, 0.48f)
            )
        ),
        trailScale = 0.72f
    ) { viz, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val spreadBase = config.getExtraParameter("branch_spread", 0.48f) + audio.mid * 0.24f * config.sensitivity
        val maxDepth = (5 * toolkit.workloadScale * config.density.coerceIn(0.6f, 1.3f)).roundToInt().coerceIn(4, 7)
        val thickBase = 0.012f * config.thickness

        fun branch(x: Float, y: Float, len: Float, angle: Float, depth: Int) {
            if (depth <= 0 || len < 0.02f) return
            val sway = sin(animTimeSec * 1.4f + depth * 0.7f) * (0.08f + audio.treble * 0.18f * config.sensitivity)
            val a = angle + sway
            val nx = x + (cos(a) * len) / aspect
            val ny = y + sin(a) * len
            val t = 1f - depth.toFloat() / maxDepth.toFloat()
            val band = audio.logBands[(t * 110f).toInt().coerceIn(0, 127)] * config.sensitivity
            GlColorMath.samplePalette3(
                t + animTimeSec * config.colorCycleSpeed * 0.08f,
                0f,
                config.effectivePrimaryArgb(),
                config.effectiveSecondaryArgb(),
                config.effectiveAccentArgb(),
                rgbTmp
            )
            val bright = (0.65f + band * 0.5f).coerceIn(0.4f, 1.2f)
            geom.addCapsuleSegment(
                x, y, nx, ny,
                thickBase * (depth.toFloat() / maxDepth.toFloat()).coerceAtLeast(0.25f),
                aspect,
                rgbTmp[0] * bright, rgbTmp[1] * bright, rgbTmp[2] * bright, 0.92f
            )
            val nextLen = len * (0.68f + audio.bass * 0.06f)
            branch(nx, ny, nextLen, a + spreadBase, depth - 1)
            branch(nx, ny, nextLen, a - spreadBase, depth - 1)
        }

        branch(0f, -0.78f, 0.42f * config.scale, (PI / 2.0).toFloat(), maxDepth)
    }

    private fun kochSnowflakeResonance() = geomEntry(
        descriptor = fractalDesc(
            id = "frac_koch_snowflake_resonance",
            name = "Koch Crystal Resonance",
            description = "Recursive Koch snowflake harmonics pulsating radially across three octave tiers.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            perfTier = VisualizationPerfTier.STANDARD,
            secondary = setOf(VisualizationMainCategory.KALEIDOSCOPE, VisualizationMainCategory.GEOMETRIC_WORLDS),
            tags = listOf("koch", "crystal", "snowflake"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.76f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val depth = (3 * toolkit.workloadScale).roundToInt().coerceIn(2, 3)
        val thick = 0.0055f * config.thickness

        fun kochEdge(x0: Float, y0: Float, x1: Float, y1: Float, d: Int, layerU: Float) {
            if (d <= 0) {
                GlColorMath.samplePalette3(
                    layerU + animTimeSec * config.colorCycleSpeed * 0.06f, 0f,
                    config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp
                )
                geom.addThickSegment(x0, y0, x1, y1, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
                return
            }
            val dx = x1 - x0
            val dy = y1 - y0
            val ax = x0 + dx / 3f
            val ay = y0 + dy / 3f
            val bx = x0 + dx * 2f / 3f
            val by = y0 + dy * 2f / 3f
            val pulse = 0.866f + audio.treble * 0.35f * config.sensitivity
            val px = 0.5f * (x0 + x1) - (dy * aspect) * (pulse / 3f) / aspect
            val py = 0.5f * (y0 + y1) + (dx * aspect) * (pulse / 3f)
            kochEdge(x0, y0, ax, ay, d - 1, layerU)
            kochEdge(ax, ay, px, py, d - 1, layerU + 0.1f)
            kochEdge(px, py, bx, by, d - 1, layerU + 0.2f)
            kochEdge(bx, by, x1, y1, d - 1, layerU + 0.3f)
        }

        for (ring in 0..2) {
            val r = (0.30f + ring * 0.22f + audio.logBands[ring * 32] * 0.12f * config.sensitivity) * config.scale
            val rot = animTimeSec * config.rotation * (if (ring % 2 == 0) 0.45f else -0.35f) + ring * 0.52f
            val ptsX = FloatArray(3) { i -> cos(rot + i * (2f * PI.toFloat() / 3f)) * r / aspect }
            val ptsY = FloatArray(3) { i -> sin(rot + i * (2f * PI.toFloat() / 3f)) * r }
            for (s in 0..2) {
                kochEdge(ptsX[s], ptsY[s], ptsX[(s + 1) % 3], ptsY[(s + 1) % 3], depth, ring * 0.33f)
            }
        }
    }

    private fun dragonCurveAudioRibbon() = geomEntry(
        descriptor = fractalDesc(
            id = "frac_dragon_curve_ribbon",
            name = "Heighway Dragon Folding",
            description = "Space-filling Heighway dragon curve flexing step angles with stereo correlation and bass.",
            tech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            perfTier = VisualizationPerfTier.STANDARD,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL, VisualizationMainCategory.WAVEFORMS),
            tags = listOf("dragon", "curve", "folding"),
            palette = AuralisColorPalette.NEON
        ),
        trailScale = 0.80f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val order = (9 * toolkit.workloadScale).roundToInt().coerceIn(7, 10)
        val count = 1 shl order
        val stepLen = (1.15f * config.scale) / 2f.pow(order * 0.5f)
        val turnAngle = (PI / 2.0).toFloat() * (0.85f + 0.25f * sin(animTimeSec * 0.4f) + audio.bass * 0.25f * config.sensitivity)
        var x = -0.32f / aspect
        var y = 0.1f
        var ang = animTimeSec * config.rotation * 0.3f
        val thick = 0.0055f * config.thickness

        for (i in 0 until count) {
            // Dragon curve fold turn direction via lowest set bit above bit 0
            val turn = if (((i and -i) shl 1) and i != 0) -1f else 1f
            ang += turn * turnAngle * 0.5f
            val u = i.toFloat() / count.toFloat()
            val band = audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity
            val step = stepLen * (1f + band * 0.25f)
            val nx = x + (cos(ang) * step) / aspect
            val ny = y + sin(ang) * step
            GlColorMath.samplePalette3(
                u + animTimeSec * config.colorCycleSpeed * 0.08f, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp
            )
            geom.addThickSegment(x, y, nx, ny, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.9f)
            x = nx; y = ny
            ang += turn * turnAngle * 0.5f
        }
    }

    private fun mengerSliceCorridor() = shaderEntry(
        descriptor = fractalDesc(
            id = "frac_menger_slice_corridor",
            name = "Menger Sponge Corridor",
            description = "Raymarched infinite 3D Menger sponge cross-tunnel rushing forward on bass energy.",
            perfTier = VisualizationPerfTier.HEAVY,
            secondary = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS, VisualizationMainCategory.ARCHITECTURE),
            tags = listOf("menger", "raymarch", "3d", "sponge"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            float sdMengerBox(vec3 p) {
                vec3 d = abs(p) - vec3(1.0);
                return min(max(d.x, max(d.y, d.z)), 0.0) + length(max(d, 0.0));
            }
            float mapMenger(vec3 p, float morph) {
                p = mod(p, 2.0) - 1.0;
                float d = sdMengerBox(p);
                float s = 1.0;
                for (int m = 0; m < 3; m++) {
                    vec3 a = mod(p * s, 2.0) - 1.0;
                    s *= 3.0;
                    vec3 r = abs(1.0 - 3.0 * abs(a)) - morph * 0.12;
                    float da = max(r.x, r.y);
                    float db = max(r.y, r.z);
                    float dc = max(r.z, r.x);
                    float c = (min(da, min(db, dc)) - 1.0) / s;
                    d = max(d, c);
                }
                return d;
            }
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 uv = (vUv - 0.5) * vec2(aspect, 1.0);
                float sens = uParams0.y;
                vec3 ro = vec3(0.0, 0.0, uTime * (0.9 + uAudioAtt.y * 0.9 * sens));
                vec3 rd = normalize(vec3(rot2(uTime * 0.25 * uParams1.y) * uv, 1.2 * max(uParams1.x, 0.4)));
                float t = 0.0;
                float glow = 0.0;
                float maxSteps = clamp(32.0 * uWorkloadScale, 16.0, 36.0);
                for (int i = 0; i < 36; i++) {
                    if (float(i) >= maxSteps) break;
                    vec3 pos = ro + rd * t;
                    float dist = mapMenger(pos, uAudio.x * sens);
                    glow += exp(-abs(dist) * 12.0) * 0.08;
                    if (dist < 0.005 || t > 10.0) break;
                    t += dist * 0.85;
                }
                float fog = exp(-t * 0.28);
                float sp = sampleSpectrum(fract(t * 0.15)) * sens;
                vec3 col = mix(uColBg, samplePalette(t * 0.12 + sp * 0.35), fog * 0.85) + uColAccent * glow * (0.7 + uPulse.x * 0.6) * uParams1.z;
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
