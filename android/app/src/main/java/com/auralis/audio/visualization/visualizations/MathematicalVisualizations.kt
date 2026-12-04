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
 * 9 new Mathematical visualizations (+1 existing spatial_phase_correlation = 10 MATHEMATICAL total).
 */
object MathematicalVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        lorenzStrangeAttractor(),
        fourierEpicycleWheel(),
        chladniNodalPlates(),
        spirographHypotrochoid(),
        polarRoseHarmonics(),
        maurerRoseLattice(),
        goldenFibonacciSpiral(),
        cliffordAttractorField(),
        harmonicPendulumWave()
    )

    private fun mathDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.GEOMETRIC_WORLDS),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.AURORA
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.H_STEREO_SPATIAL,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.GEOMETRY_3D,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.78f),
        primaryCategory = VisualizationMainCategory.MATHEMATICAL,
        secondaryCategories = secondary,
        searchTags = listOf("math", "equation", "harmonic", "attractor") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.STEREO_CHANNELS),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.MATHEMATICAL_CURVE, densityHint = 5, circular = true)
    )

    private fun lorenzStrangeAttractor() = geomEntry(
        descriptor = mathDesc(
            id = "math_lorenz_strange_attractor",
            name = "Lorenz Butterfly Attractor",
            description = "Chaotic 3D Lorenz differential trajectory rotating continuously across bass and mid energies.",
            secondary = setOf(VisualizationMainCategory.COSMIC_SPACE, VisualizationMainCategory.PARTICLES),
            tags = listOf("lorenz", "chaos", "butterfly", "attractor"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        trailScale = 0.80f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val steps = (280 * toolkit.workloadScale).roundToInt().coerceIn(140, 400)
        val sigma = 10f
        val rho = 26f + audio.bass * 6f * config.sensitivity
        val beta = 8f / 3f
        val dt = 0.0085f
        var x = 0.1f + sin(animTimeSec * 0.4f) * 0.2f
        var y = 0.0f
        var z = 0.0f
        val rotY = animTimeSec * 0.55f * (if (config.rotation == 0f) 0.5f else config.rotation)
        val cy = cos(rotY); val sy = sin(rotY)
        val thick = 0.0055f * config.thickness
        var px = 0f; var py = 0f
        for (i in 0 until steps) {
            val dx = sigma * (y - x)
            val dy = x * (rho - z) - y
            val dz = x * y - beta * z
            x += dx * dt; y += dy * dt; z += dz * dt
            val sx = ((x * cy + (z - 25f) * sy) * 0.022f * config.scale) / aspect
            val sy2 = ((y * 0.022f) * config.scale)
            GlColorMath.samplePalette3(i.toFloat() / steps, 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 4) {
                geom.addThickSegment(px, py, sx, sy2, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.88f)
            }
            px = sx; py = sy2
        }
    }

    private fun fourierEpicycleWheel() = geomEntry(
        descriptor = mathDesc(
            id = "math_fourier_epicycle_wheel",
            name = "Fourier Epicycle Synthesis",
            description = "Nested harmonic rotating phasor circles summing directly into live audio waveform contours.",
            secondary = setOf(VisualizationMainCategory.WAVEFORMS, VisualizationMainCategory.AUDIO_INSTRUMENTS),
            tags = listOf("fourier", "epicycles", "phasor"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.82f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val harmonics = (8 * config.density).roundToInt().coerceIn(4, 12)
        val thick = 0.006f * config.thickness
        var cx = 0f; var cy = 0f
        for (h in 1..harmonics) {
            val band = audio.logBands[(h * 9) % 128] * config.sensitivity
            val r = ((0.36f / h) + band * 0.08f) * config.scale
            val freq = (h * 2 - 1) * (0.9f + config.rotation * 0.4f)
            val ang = animTimeSec * freq
            val nx = cx + cos(ang) * r / aspect
            val ny = cy + sin(ang) * r
            GlColorMath.samplePalette3(h / harmonics.toFloat(), 0f,
                config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(cx, cy, nx, ny, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            cx = nx; cy = ny
        }
        geom.addPoint(cx, cy, 20f + audio.beatPulse * 14f, 1f, 1f, 1f, 0.96f)
    }

    private fun chladniNodalPlates() = shaderEntry(
        descriptor = mathDesc(
            id = "math_chladni_nodal_plates",
            name = "Chladni Acoustic Sand Plate",
            description = "Resonant standing-wave nodal sand figures morphing as dominant pitch frequencies shift.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            secondary = setOf(VisualizationMainCategory.KALEIDOSCOPE, VisualizationMainCategory.NATURE_ELEMENTS),
            tags = listOf("chladni", "standing wave", "nodal"),
            palette = AuralisColorPalette.MONOCHROME
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float sens = uParams0.y;
                float n = 2.0 + floor(uAudio.x * 4.0 * sens + 1.5);
                float m = 3.0 + floor(uPulse.w * 5.0 + 1.0);
                float val = cos(n * 3.14159 * p.x) * cos(m * 3.14159 * p.y) - cos(m * 3.14159 * p.x) * cos(n * 3.14159 * p.y);
                float sand = exp(-abs(val) * 18.0);
                vec3 col = mix(uColBg, samplePalette(abs(val) * 0.5 + uPulse.w), sand * (0.75 + uAudio.y * 0.45 * sens));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun spirographHypotrochoid() = geomEntry(
        descriptor = mathDesc(
            id = "math_spirograph_hypotrochoid",
            name = "Hypotrochoid Spirograph",
            description = "Parametric rolling-circle trochoid curve expanding arm length dynamically to audio beats.",
            tags = listOf("spirograph", "hypotrochoid", "parametric"),
            palette = AuralisColorPalette.NEON
        ),
        trailScale = 0.80f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val steps = (220 * toolkit.workloadScale).roundToInt().coerceIn(110, 320)
        val R = 0.55f * config.scale
        val r = 0.21f * config.scale
        val d = (0.28f + audio.bass * 0.14f * config.sensitivity) * config.scale
        val thick = 0.0055f * config.thickness
        var px = 0f; var py = 0f
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            val t = u * 14f * PI.toFloat() + animTimeSec * 0.2f * config.rotation
            val x = ((R - r) * cos(t) + d * cos(((R - r) / r) * t)) / aspect
            val y = ((R - r) * sin(t) - d * sin(((R - r) / r) * t))
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.90f)
            px = x; py = y
        }
    }

    private fun polarRoseHarmonics() = geomEntry(
        descriptor = mathDesc(
            id = "math_polar_rose_harmonics",
            name = "Rhodonea Polar Rose",
            description = "Harmonic cosine-petal mathematical rose morphing petal count with spectral centroid.",
            secondary = setOf(VisualizationMainCategory.KALEIDOSCOPE),
            tags = listOf("rhodonea", "rose", "polar"),
            palette = AuralisColorPalette.VIOLET
        ),
        trailScale = 0.78f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val steps = (180 * toolkit.workloadScale).roundToInt().coerceIn(90, 260)
        val k = 3f + (audio.spectralCentroid * 5f).roundToInt()
        val thick = 0.006f * config.thickness
        var px = 0f; var py = 0f
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            val th = u * 2f * PI.toFloat()
            val rad = (0.72f * cos(k * th + animTimeSec * 0.8f * config.rotation) + audio.mid * 0.12f * config.sensitivity) * config.scale
            val x = cos(th) * rad / aspect
            val y = sin(th) * rad
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            px = x; py = y
        }
    }

    private fun maurerRoseLattice() = geomEntry(
        descriptor = mathDesc(
            id = "math_maurer_rose_lattice",
            name = "Maurer Rose Polygonal Web",
            description = "Chordal web linking integer-step polar rose vertices into glowing geometric star polygons.",
            tags = listOf("maurer", "chord", "lattice"),
            palette = AuralisColorPalette.AURORA
        ),
        trailScale = 0.74f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val n = 6f
        val dDeg = 71f + sin(animTimeSec * 0.25f) * 12f + audio.bass * 8f * config.sensitivity
        val thick = 0.0045f * config.thickness
        var px = 0f; var py = 0f
        for (theta in 0..360 step 2) {
            val k = theta * dDeg * (PI.toFloat() / 180f)
            val r = (0.72f * sin(n * k) + audio.mid * 0.08f * config.sensitivity) * config.scale
            val x = cos(k + animTimeSec * 0.2f * config.rotation) * r / aspect
            val y = sin(k + animTimeSec * 0.2f * config.rotation) * r
            GlColorMath.samplePalette3(theta / 360f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (theta > 0) geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.85f)
            px = x; py = y
        }
    }

    private fun goldenFibonacciSpiral() = geomEntry(
        descriptor = mathDesc(
            id = "math_golden_fibonacci_spiral",
            name = "Fibonacci Phyllotaxis",
            description = "Golden-angle 137.5° botanical seed spiral blooming outward smoothly with log frequency bands.",
            secondary = setOf(VisualizationMainCategory.ORGANIC_CELLULAR, VisualizationMainCategory.PARTICLES),
            tags = listOf("fibonacci", "golden", "phyllotaxis"),
            palette = AuralisColorPalette.EMERALD
        ),
        trailScale = 0.65f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val count = (160 * toolkit.workloadScale * config.density.coerceIn(0.6f, 1.4f)).roundToInt().coerceIn(72, 240)
        val goldenAngle = 2.3999632f
        val rot = animTimeSec * 0.35f * config.rotation
        for (i in 1..count) {
            val u = i / count.toFloat()
            val band = audio.logBands[(u * 127f).toInt().coerceIn(0, 127)] * config.sensitivity
            val r = (kotlin.math.sqrt(u) * 0.78f + band * 0.08f) * config.scale
            val a = i * goldenAngle + rot
            val x = cos(a) * r / aspect
            val y = sin(a) * r
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addPoint(x, y, (7f + band * 16f).coerceIn(5f, 24f), rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.94f)
        }
    }

    private fun cliffordAttractorField() = shaderEntry(
        descriptor = mathDesc(
            id = "math_clifford_attractor_field",
            name = "Harmonic Phase Interference",
            description = "Superimposed trigonometric eigenfunction interference moiré modulating with audio levels.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            tags = listOf("moire", "eigenfunction", "interference"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) * (4.0 / max(uParams1.x, 0.4));
                float sens = uParams0.y;
                float a = 1.6 + uAudio.x * 0.5 * sens;
                float b = -1.7 - uAudio.y * 0.4 * sens;
                float f = sin(a * p.y + uTime * 0.7) + cos(b * p.x - uTime * 0.6);
                float g = sin(b * p.x + p.y) + cos(a * p.y - p.x);
                float density = exp(-abs(f - g) * 3.5);
                vec3 col = mix(uColBg, samplePalette(f * 0.25 + 0.5), density * 0.9);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun harmonicPendulumWave() = geomEntry(
        descriptor = mathDesc(
            id = "math_harmonic_pendulum_wave",
            name = "Bessel Pendulum Wave",
            description = "Coordinated row of progressive-frequency harmonic oscillators forming traveling phase snakes.",
            secondary = setOf(VisualizationMainCategory.MINIMAL_CLEAN, VisualizationMainCategory.WAVEFORMS),
            tags = listOf("pendulum", "phase", "oscillator"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.76f
    ) { _, toolkit, audio, config, animTimeSec, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val nodes = 24
        val thick = 0.0045f * config.thickness
        var px = 0f; var py = 0f
        for (i in 0 until nodes) {
            val u = i / (nodes - 1f)
            val freq = 1.4f + i * 0.14f
            val band = audio.logBands[(u * 120f).toInt().coerceIn(0, 127)] * config.sensitivity
            val x = (-0.78f + u * 1.56f)
            val y = sin(animTimeSec * freq) * (0.42f + band * 0.25f) * config.scale
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.65f)
            geom.addPoint(x, y, (11f + band * 14f).coerceIn(7f, 24f), rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.95f)
            px = x; py = y
        }
    }
}
