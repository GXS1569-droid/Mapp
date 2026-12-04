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
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.engine.BaseAuralisVisualization
import com.auralis.audio.visualization.gl.GlRenderToolkit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object RetroDigitalVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> BaseAuralisVisualization>> = listOf(
        RETRO_EQ_DESC to { RetroEqualizerDisplayVisualization(RETRO_EQ_DESC) },
        DIGITAL_WAVE_DESC to { DigitalWaveformDisplayVisualization(DIGITAL_WAVE_DESC) },
        MATRIX_FIELD_DESC to { MatrixAudioFieldVisualization(MATRIX_FIELD_DESC) },
        NEON_GRID_DESC to { NeonGridVisualization(NEON_GRID_DESC) },
        DIGITAL_SPECTRUM_DESC to { DigitalSpectrumAnalyzerVisualization(DIGITAL_SPECTRUM_DESC) },
        RETRO_VECTOR_DESC to { RetroVectorDisplayVisualization(RETRO_VECTOR_DESC) },
        WIREFRAME_GRID_DESC to { ReactiveWireframeGridVisualization(WIREFRAME_GRID_DESC) },
        DIGITAL_PULSE_DESC to { DigitalPulsePatternsVisualization(DIGITAL_PULSE_DESC) }
    )

    val RETRO_EQ_DESC = VisualizationDescriptor(
        id = "retro_eq_display",
        name = "Retro Equalizer Display",
        category = VisualizationCategory.G_RETRO_DIGITAL,
        primaryCategory = VisualizationMainCategory.RETRO_VINTAGE,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.AUDIO_INSTRUMENTS),
        searchTags = listOf("retro", "led", "rack", "eq", "vintage", "bars"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_COLUMNS, densityHint = 5),
        description = "Vintage LED studio rack analyzer with stepped peak-hold indicators and warm phosphor falloff.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.SMOOTHING, VisualizationParameterId.GLOW,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMBER, density = 0.85f)
    )

    val DIGITAL_WAVE_DESC = VisualizationDescriptor(
        id = "retro_digital_waveform",
        name = "Digital Waveform Display",
        category = VisualizationCategory.G_RETRO_DIGITAL,
        primaryCategory = VisualizationMainCategory.RETRO_VINTAGE,
        secondaryCategories = setOf(VisualizationMainCategory.WAVEFORMS, VisualizationMainCategory.GLITCH_DIGITAL),
        searchTags = listOf("crt", "digital", "quantized", "oscilloscope", "grid", "stairstep"),
        audioRequirements = setOf(VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.WAVEFORM_RIBBON, densityHint = 4),
        description = "Sample-and-hold quantized stairstep CRT digital oscilloscope trace with calibration grid.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMERALD, trailDecay = 0.58f)
    )

    val MATRIX_FIELD_DESC = VisualizationDescriptor(
        id = "retro_matrix_field",
        name = "Matrix-Inspired Audio Field",
        category = VisualizationCategory.G_RETRO_DIGITAL,
        primaryCategory = VisualizationMainCategory.GLITCH_DIGITAL,
        secondaryCategories = setOf(VisualizationMainCategory.MOTION_TYPOGRAPHY, VisualizationMainCategory.CYBERPUNK),
        searchTags = listOf("matrix", "glyph", "cascade", "digital", "rain"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.RETRO_MATRIX, densityHint = 6),
        description = "Cascading digital glyphs & vertical pulse streams whose luminance follows FFT energy.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMERALD, trailDecay = 0.72f)
    )

    val NEON_GRID_DESC = VisualizationDescriptor(
        id = "retro_neon_grid",
        name = "Neon Grid",
        category = VisualizationCategory.G_RETRO_DIGITAL,
        primaryCategory = VisualizationMainCategory.CYBERPUNK,
        secondaryCategories = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS, VisualizationMainCategory.RETRO_VINTAGE),
        searchTags = listOf("synthwave", "outrun", "sunset", "grid", "neon", "horizon"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.RETRO_GRID, densityHint = 5),
        description = "Synthwave receding 3D perspective horizon grid & segmented sunset reacting to sub-bass.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.DEPTH_PERSPECTIVE, VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.CYBERPUNK, depthPerspective = 1.2f, trailDecay = 0.35f)
    )

    val DIGITAL_SPECTRUM_DESC = VisualizationDescriptor(
        id = "retro_digital_spectrum",
        name = "Digital Spectrum Analyzer",
        category = VisualizationCategory.G_RETRO_DIGITAL,
        primaryCategory = VisualizationMainCategory.GLITCH_DIGITAL,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.AUDIO_INSTRUMENTS),
        searchTags = listOf("digital", "fft", "studio", "calibration", "analyzer"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.SPECTRUM_BARS, densityHint = 6),
        description = "High-precision pixel-cell FFT analyzer grid with digital tick markers and dual peak trails.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.SMOOTHING, VisualizationParameterId.GLOW,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.ICE_BLUE)
    )

    val RETRO_VECTOR_DESC = VisualizationDescriptor(
        id = "retro_vector_display",
        name = "Retro Vector Display",
        category = VisualizationCategory.G_RETRO_DIGITAL,
        primaryCategory = VisualizationMainCategory.RETRO_VINTAGE,
        secondaryCategories = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS, VisualizationMainCategory.CYBERPUNK),
        searchTags = listOf("arcade", "vector", "radar", "scanner", "1980s"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.RETRO_VECTOR, densityHint = 5, circular = true),
        description = "1980s monochrome/neon arcade vector graphics radar & polyhedral scanner.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE, VisualizationParameterId.ROTATION, VisualizationParameterId.THICKNESS,
            VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.AURORA, trailDecay = 0.80f)
    )

    val WIREFRAME_GRID_DESC = VisualizationDescriptor(
        id = "retro_wireframe_grid",
        name = "Audio-Reactive Wireframe Grid",
        category = VisualizationCategory.G_RETRO_DIGITAL,
        primaryCategory = VisualizationMainCategory.CYBERPUNK,
        secondaryCategories = setOf(VisualizationMainCategory.WORLDS_3D_TUNNELS, VisualizationMainCategory.ARCHITECTURE),
        searchTags = listOf("wireframe", "mesh", "3d", "cyber", "grid", "ripple"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.RETRO_GRID, densityHint = 5),
        description = "Perspective 3D wireframe mesh surface dynamically rippled by real-time spectrum bins.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE, VisualizationParameterId.DEPTH_PERSPECTIVE,
            VisualizationParameterId.THICKNESS, VisualizationParameterId.GLOW, VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.NEON, depthPerspective = 1.15f, trailDecay = 0.30f)
    )

    val DIGITAL_PULSE_DESC = VisualizationDescriptor(
        id = "retro_digital_pulse",
        name = "Digital Pulse Patterns",
        category = VisualizationCategory.G_RETRO_DIGITAL,
        primaryCategory = VisualizationMainCategory.MOTION_TYPOGRAPHY,
        secondaryCategories = setOf(VisualizationMainCategory.GLITCH_DIGITAL, VisualizationMainCategory.GEOMETRIC_WORLDS),
        searchTags = listOf("pulse", "matrix", "rings", "led", "beat", "quantized"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GEOMETRIC_RINGS, densityHint = 5, circular = true),
        description = "Quantized concentric LED matrix rings illuminating rhythmically on beats and spectral peaks.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED, VisualizationParameterId.SENSITIVITY, VisualizationParameterId.DENSITY,
            VisualizationParameterId.INTENSITY, VisualizationParameterId.SCALE, VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY, VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.VIOLET, trailDecay = 0.65f)
    )
}

private class RetroEqualizerDisplayVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val bands = (18 * config.density).roundToInt().coerceIn(8, 32)
        val segs = 14
        val geom = toolkit.geometry
        geom.resetBatch()

        val marginX = 0.08f
        val colStep = (2f - marginX * 2f) / bands
        val colW = colStep * 0.78f
        val botY = -0.82f
        val totalH = 1.62f * config.scale.coerceIn(0.6f, 1.3f)
        val rowStep = totalH / segs
        val segH = rowStep * 0.72f

        for (b in 0 until bands) {
            val bandIdx = ((b.toFloat() / (bands - 1).coerceAtLeast(1)) * 127f).toInt()
            val level = (audio.logBands[bandIdx] * config.sensitivity).coerceIn(0f, 1.0f)
            val peak = (audio.logBandPeaks[bandIdx] * config.sensitivity).coerceIn(0f, 1.0f)
            val lit = (level * segs).roundToInt().coerceIn(0, segs)
            val pkSeg = (peak * segs).roundToInt().coerceIn(0, segs - 1)
            val x0 = -1f + marginX + b * colStep + (colStep - colW) * 0.5f
            val x1 = x0 + colW

            for (s in 0 until segs) {
                val u = s.toFloat() / segs
                sampleColor(u, config)
                val active = s < lit || (s == pkSeg && peak > 0.05f)
                val alpha = if (s == pkSeg && peak > 0.05f) 1.0f else if (active) 0.90f else 0.09f
                val y0 = botY + s * rowStep
                geom.addQuadGradientY(x0, x1, y0, y0 + segH, rgbTmp[0], rgbTmp[1], rgbTmp[2], alpha, rgbTmp[0], rgbTmp[1], rgbTmp[2], alpha)
            }
        }

        toolkit.beginTrailPass(decay = 0.30f)
        geom.flushTriangles(additiveBlend = false)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class DigitalWaveformDisplayVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()

        // Background retro graticule lines
        sampleColor(0.2f, config)
        val gr = rgbTmp[0] * 0.25f; val gg = rgbTmp[1] * 0.25f; val gb = rgbTmp[2] * 0.25f
        for (k in -4..4) {
            val y = k * 0.2f
            geom.addLine(-0.96f, y, 0.96f, y, gr, gg, gb, 0.45f)
            val x = k * 0.24f
            geom.addLine(x, -0.88f, x, 0.88f, gr, gg, gb, 0.45f)
        }
        toolkit.beginTrailPass(decay = (config.trailDecay * 0.75f).coerceIn(0f, 0.88f))
        geom.flushLines(lineWidthPx = 1.5f)

        // Quantized stair-step waveform
        geom.resetBatch()
        val steps = (64 * config.density).roundToInt().coerceIn(24, 128)
        val quantLevels = 18f
        val amp = 0.72f * config.sensitivity * config.scale
        val thick = 0.010f * config.thickness

        var prevX = -0.96f
        var prevY = 0f
        for (i in 0 until steps) {
            val u = i.toFloat() / (steps - 1).toFloat()
            val wIdx = (u * (AuralisAudioAnalysisSnapshot.WAVEFORM_SAMPLES - 1)).toInt()
            val rawY = (audio.waveformMono[wIdx] * amp).coerceIn(-0.88f, 0.88f)
            val qY = floor(rawY * quantLevels + 0.5f) / quantLevels
            val x = -0.96f + 1.92f * u
            sampleColor(u, config)
            if (i > 0) {
                geom.addThickSegment(prevX, prevY, x, prevY, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.95f)
                geom.addThickSegment(x, prevY, x, qY, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.95f)
            }
            prevX = x; prevY = qY
        }

        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

internal class MatrixAudioFieldVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object { private const val COLS = 44 }
    internal val headY = FloatArray(COLS) { 1f - ((it * 0.37f) % 2f) }
    private val speedMul = FloatArray(COLS) { 0.65f + (it % 5) * 0.18f }

    internal fun stepMatrix(cols: Int, dtSec: Float, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig) {
        val dt = (dtSec * config.speed).coerceIn(0.0005f, 0.25f)
        for (c in 0 until cols) {
            val band = ((c.toFloat() / cols) * 127f).toInt().coerceIn(0, 127)
            val e = (audio.logBands[band] * config.sensitivity).coerceIn(0f, 1.3f)
            headY[c] -= dt * speedMul[c] * (0.55f + e * 1.6f)
            if (headY[c] < -1.15f) headY[c] = 1.08f
        }
    }

    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val cols = (32 * config.density).roundToInt().coerceIn(16, COLS)
        val geom = toolkit.geometry
        geom.resetBatch()

        stepMatrix(cols, frameDtSec, audio, config)
        val colStep = 1.92f / cols
        val cellW = colStep * 0.58f
        val cellH = 0.042f

        for (c in 0 until cols) {
            val band = ((c.toFloat() / cols) * 127f).toInt().coerceIn(0, 127)
            val e = (audio.logBands[band] * config.sensitivity).coerceIn(0f, 1.3f)
            val x0 = -0.96f + c * colStep + (colStep - cellW) * 0.5f
            val x1 = x0 + cellW
            val trailCells = 9
            for (k in 0 until trailCells) {
                val cy = headY[c] + k * (cellH * 1.35f)
                if (cy < -1.0f || cy > 1.0f) continue
                val fade = (1f - k.toFloat() / trailCells) * (0.45f + e * 0.55f)
                sampleColor(c.toFloat() / cols, config)
                val r = if (k == 0) min(1f, rgbTmp[0] + 0.45f) else rgbTmp[0]
                val g = if (k == 0) min(1f, rgbTmp[1] + 0.45f) else rgbTmp[1]
                val b = if (k == 0) min(1f, rgbTmp[2] + 0.45f) else rgbTmp[2]
                geom.addQuadGradientY(x0, x1, cy, cy + cellH, r, g, b, fade, r, g, b, fade)
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.78f).coerceIn(0f, 0.90f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class NeonGridVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()

        val horizonY = 0.08f
        // Segmented retro sun above horizon
        val sunSlices = 8
        val sunR = 0.42f + audio.bass * 0.08f * config.sensitivity
        for (s in 0 until sunSlices) {
            val u = s.toFloat() / sunSlices
            val y0 = horizonY + 0.04f + u * sunR * 1.45f
            val y1 = y0 + (sunR * 1.45f / sunSlices) * (0.55f + 0.35f * (1f - u))
            val dy = (y0 - (horizonY + sunR * 0.5f)) / (sunR * 0.9f)
            val halfW = kotlin.math.sqrt((1f - dy * dy).coerceIn(0.01f, 1f)) * sunR / aspect.coerceAtLeast(0.7f)
            sampleColor(u * 0.7f, config)
            geom.addQuadGradientY(-halfW, halfW, y0, y1, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
        }

        // Single FBO beginTrailPass, flushing sun first then additive perspective grid capsules before single composite
        toolkit.beginTrailPass(decay = (config.trailDecay * 0.35f).coerceIn(0f, 0.45f))
        geom.flushTriangles(additiveBlend = false)

        // Perspective synthwave ground grid capsules
        geom.resetBatch()
        sampleColor(0.55f, config)
        val r = rgbTmp[0]; val g = rgbTmp[1]; val b = rgbTmp[2]
        val lineThick = 0.0052f * config.thickness

        // Horizon bar
        geom.addCapsuleSegment(-1f, horizonY, 1f, horizonY, lineThick * 1.2f, aspect, r, g, b, 1f)

        val scroll = (animTimeSec * (0.65f + audio.bass * 0.9f)) % 1f
        val hLines = (12 * config.density).roundToInt().coerceIn(6, 20)
        for (i in 0 until hLines) {
            val t = ((i.toFloat() / hLines) + scroll / hLines) % 1f
            val persp = t * t // quadratic crowding toward horizon
            val y = horizonY - (persp * 1.08f * config.depthPerspective.coerceIn(0.6f, 1.4f))
            if (y >= -1f) {
                geom.addCapsuleSegment(
                    -1f, y, 1f, y,
                    halfThicknessNdcY = lineThick * (0.45f + persp * 0.65f),
                    aspect = aspect,
                    r0 = r, g0 = g, b0 = b, a0 = (0.35f + persp * 0.65f).coerceIn(0.2f, 1f)
                )
            }
        }

        val vLines = (16 * config.density).roundToInt().coerceIn(8, 28)
        for (i in -vLines / 2..vLines / 2) {
            val xTop = i * (0.14f / (vLines / 12f))
            val xBot = xTop * 6.5f
            geom.addCapsuleSegment(xTop, horizonY, xBot, -1f, lineThick * 0.85f, aspect, r, g, b, 0.85f)
        }

        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class DigitalSpectrumAnalyzerVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()

        // Studio calibration grid
        for (db in 0..5) {
            val y = -0.80f + db * 0.32f
            geom.addLine(-0.96f, y, 0.96f, y, 0.35f, 0.45f, 0.60f, 0.28f)
        }
        toolkit.beginTrailPass(decay = 0.20f)
        geom.flushLines(1.2f)

        geom.resetBatch()
        val bins = (64 * config.density).roundToInt().coerceIn(24, 128)
        val stepX = 1.88f / bins
        val barW = stepX * 0.62f
        val botY = -0.80f
        val hScale = 1.56f * config.scale.coerceIn(0.6f, 1.3f)

        for (i in 0 until bins) {
            val u = i.toFloat() / (bins - 1)
            val idx = (u * 127f).toInt().coerceIn(0, 127)
            val v = (audio.logBands[idx] * config.sensitivity).coerceIn(0f, 1.0f)
            val pk = (audio.logBandPeaks[idx] * config.sensitivity).coerceIn(0f, 1.0f)
            val x0 = -0.94f + i * stepX + (stepX - barW) * 0.5f
            val x1 = x0 + barW
            sampleColor(u, config)
            geom.addQuadGradientY(
                x0, x1, botY, botY + v * hScale,
                rgbTmp[0] * 0.4f, rgbTmp[1] * 0.4f, rgbTmp[2] * 0.4f, 0.9f,
                rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.98f
            )
            val py = botY + pk * hScale
            geom.addQuadGradientY(x0, x1, py, py + 0.015f, 1f, 1f, 1f, 0.92f, 1f, 1f, 1f, 0.92f)
        }

        geom.flushTriangles(additiveBlend = false)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class RetroVectorDisplayVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val thick = 0.008f * config.thickness

        // Outer vector radar ring
        val radarR = 0.80f * config.scale.coerceIn(0.6f, 1.2f)
        val segs = 36
        sampleColor(0.2f, config)
        val rr = rgbTmp[0]; val rg = rgbTmp[1]; val rb = rgbTmp[2]
        for (i in 0 until segs) {
            val a0 = i * (2f * PI.toFloat() / segs)
            val a1 = (i + 1) * (2f * PI.toFloat() / segs)
            geom.addThickSegment(
                cos(a0) * radarR / aspect, sin(a0) * radarR,
                cos(a1) * radarR / aspect, sin(a1) * radarR,
                thick * 0.6f, aspect, rr, rg, rb, 0.45f
            )
        }

        // Vector sweep beam + reactive vector star
        val sweepAng = -animTimeSec * (1.2f + absRot(config.rotation))
        geom.addThickSegment(0f, 0f, cos(sweepAng) * radarR / aspect, sin(sweepAng) * radarR, thick, aspect, 1f, 1f, 1f, 0.85f)

        val starPts = 16
        var px = 0f; var py = 0f; var fx = 0f; var fy = 0f
        for (i in 0 until starPts) {
            val u = i.toFloat() / starPts
            val e = audio.logBands[(u * 127f).toInt()] * config.sensitivity
            val r = (0.25f + e * 0.48f) * config.scale
            val a = sweepAng * 0.4f + u * 2f * PI.toFloat()
            val x = cos(a) * r / aspect; val y = sin(a) * r
            sampleColor(u, config)
            if (i == 0) { fx = x; fy = y } else geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f)
            px = x; py = y
        }
        geom.addThickSegment(px, py, fx, fy, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f)

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.85f).coerceIn(0.35f, 0.94f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }

    private fun absRot(v: Float): Float = if (kotlin.math.abs(v) < 0.1f) 0.4f else kotlin.math.abs(v)
}

private class ReactiveWireframeGridVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val cols = (22 * config.density).roundToInt().coerceIn(10, 32)
        val rows = (14 * config.density).roundToInt().coerceIn(8, 22)
        val geom = toolkit.geometry
        geom.resetBatch()

        val fov = 1.9f * config.depthPerspective.coerceIn(0.6f, 1.6f)
        val aspect = toolkit.aspectRatio()
        val baseHalfThick = 0.0046f * config.thickness

        fun px(wx: Float, wz: Float): Float = (wx / wz) * fov / aspect.coerceAtLeast(0.6f)
        fun py(wy: Float, wz: Float): Float = ((wy - 0.55f) / wz) * fov + 0.16f

        for (r in 0 until rows) {
            val zr = 1.1f + r * 0.22f
            val depthFade = (1f - r.toFloat() / rows).coerceIn(0.15f, 1f)
            val segHalfThick = baseHalfThick * (0.45f + depthFade * 0.55f)
            for (c in 0 until cols) {
                val u = c.toFloat() / (cols - 1)
                val wx = (u - 0.5f) * 3.4f * config.scale
                val band = ((u * 127f).toInt() + r * 5) % 128
                val h = audio.logBands[band] * config.sensitivity * 0.45f * sin(u * PI.toFloat() + animTimeSec * 2f + r * 0.4f)
                val sx = px(wx, zr); val sy = py(h, zr)

                sampleColor(u * 0.8f + (r.toFloat() / rows) * 0.2f, config)
                val cr = rgbTmp[0] * depthFade; val cg = rgbTmp[1] * depthFade; val cb = rgbTmp[2] * depthFade

                if (c + 1 < cols) {
                    val uN = (c + 1).toFloat() / (cols - 1)
                    val wxN = (uN - 0.5f) * 3.4f * config.scale
                    val bN = ((uN * 127f).toInt() + r * 5) % 128
                    val hN = audio.logBands[bN] * config.sensitivity * 0.45f * sin(uN * PI.toFloat() + animTimeSec * 2f + r * 0.4f)
                    geom.addCapsuleSegment(sx, sy, px(wxN, zr), py(hN, zr), segHalfThick, aspect, cr, cg, cb, 0.92f)
                }
                if (r + 1 < rows) {
                    val zrN = 1.1f + (r + 1) * 0.22f
                    val bR = ((u * 127f).toInt() + (r + 1) * 5) % 128
                    val hR = audio.logBands[bR] * config.sensitivity * 0.45f * sin(u * PI.toFloat() + animTimeSec * 2f + (r + 1) * 0.4f)
                    geom.addCapsuleSegment(sx, sy, px(wx, zrN), py(hR, zrN), segHalfThick * 0.78f, aspect, cr, cg, cb, 0.72f)
                }
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.30f).coerceIn(0f, 0.40f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class DigitalPulsePatternsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    override fun render(toolkit: GlRenderToolkit, audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig, globalBrightness: Float) {
        val rings = (7 * config.density).roundToInt().coerceIn(4, 12)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()

        for (rIdx in 0 until rings) {
            val u = rIdx.toFloat() / rings
            val cells = 12 + rIdx * 6
            val rad = (0.14f + u * 0.70f) * config.scale
            val pulseWave = sin(animTimeSec * 4.5f - rIdx * 0.85f) * 0.5f + 0.5f
            val audioE = audio.logBands[(u * 100f).toInt().coerceIn(0, 127)] * config.sensitivity
            val threshold = (audioE * 1.2f + audio.beatPulse * 0.45f).coerceIn(0f, 1.3f)

            for (c in 0 until cells) {
                val cu = c.toFloat() / cells
                val a0 = cu * 2f * PI.toFloat()
                val a1 = a0 + (2f * PI.toFloat() / cells) * 0.76f
                val active = (threshold + pulseWave * 0.35f) > (0.35f + (c % 3) * 0.15f)
                sampleColor(u * 0.6f + cu * 0.4f, config)
                val alpha = if (active) 0.92f else 0.12f
                geom.addRingSegment(0f, 0f, rad, rad + 0.042f, a0, a1, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], alpha)
            }
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.72f).coerceIn(0f, 0.88f))
        geom.flushTriangles(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}
