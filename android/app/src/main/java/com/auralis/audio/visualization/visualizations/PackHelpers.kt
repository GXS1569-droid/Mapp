package com.auralis.audio.visualization.visualizations

import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationParameterId
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.engine.AuralisVisualization
import com.auralis.audio.visualization.engine.BaseAuralisVisualization
import com.auralis.audio.visualization.engine.HybridAuralisVisualization
import com.auralis.audio.visualization.engine.ShaderFieldAuralisVisualization
import com.auralis.audio.visualization.gl.GlRenderToolkit

internal object VisParamSets {
    val SHADER_STANDARD = setOf(
        VisualizationParameterId.SPEED,
        VisualizationParameterId.SENSITIVITY,
        VisualizationParameterId.DENSITY,
        VisualizationParameterId.INTENSITY,
        VisualizationParameterId.SCALE,
        VisualizationParameterId.ROTATION,
        VisualizationParameterId.GLOW,
        VisualizationParameterId.TRAIL_DECAY,
        VisualizationParameterId.COLOR_CYCLE_SPEED,
        VisualizationParameterId.FREQUENCY_FOCUS
    )

    val SHADER_KALEIDOSCOPE = SHADER_STANDARD + VisualizationParameterId.MIRROR_SYMMETRY

    val SHADER_3D = SHADER_STANDARD + VisualizationParameterId.DEPTH_PERSPECTIVE

    val GEOMETRY_SPECTRUM = setOf(
        VisualizationParameterId.SPEED,
        VisualizationParameterId.SENSITIVITY,
        VisualizationParameterId.DENSITY,
        VisualizationParameterId.INTENSITY,
        VisualizationParameterId.SCALE,
        VisualizationParameterId.SMOOTHING,
        VisualizationParameterId.THICKNESS,
        VisualizationParameterId.GLOW,
        VisualizationParameterId.TRAIL_DECAY,
        VisualizationParameterId.COLOR_CYCLE_SPEED,
        VisualizationParameterId.FREQUENCY_FOCUS
    )

    val GEOMETRY_WAVE = setOf(
        VisualizationParameterId.SPEED,
        VisualizationParameterId.SENSITIVITY,
        VisualizationParameterId.DENSITY,
        VisualizationParameterId.INTENSITY,
        VisualizationParameterId.SCALE,
        VisualizationParameterId.THICKNESS,
        VisualizationParameterId.GLOW,
        VisualizationParameterId.TRAIL_DECAY,
        VisualizationParameterId.MIRROR_SYMMETRY,
        VisualizationParameterId.COLOR_CYCLE_SPEED
    )

    val GEOMETRY_PARTICLE = setOf(
        VisualizationParameterId.SPEED,
        VisualizationParameterId.SENSITIVITY,
        VisualizationParameterId.PARTICLE_COUNT,
        VisualizationParameterId.INTENSITY,
        VisualizationParameterId.SCALE,
        VisualizationParameterId.ROTATION,
        VisualizationParameterId.GLOW,
        VisualizationParameterId.TRAIL_DECAY,
        VisualizationParameterId.COLOR_CYCLE_SPEED,
        VisualizationParameterId.FREQUENCY_FOCUS
    )

    val GEOMETRY_3D = setOf(
        VisualizationParameterId.SPEED,
        VisualizationParameterId.SENSITIVITY,
        VisualizationParameterId.DENSITY,
        VisualizationParameterId.INTENSITY,
        VisualizationParameterId.SCALE,
        VisualizationParameterId.ROTATION,
        VisualizationParameterId.DEPTH_PERSPECTIVE,
        VisualizationParameterId.THICKNESS,
        VisualizationParameterId.GLOW,
        VisualizationParameterId.TRAIL_DECAY,
        VisualizationParameterId.COLOR_CYCLE_SPEED
    )

    val MINIMAL = setOf(
        VisualizationParameterId.SPEED,
        VisualizationParameterId.SENSITIVITY,
        VisualizationParameterId.INTENSITY,
        VisualizationParameterId.SCALE,
        VisualizationParameterId.SMOOTHING,
        VisualizationParameterId.THICKNESS,
        VisualizationParameterId.GLOW,
        VisualizationParameterId.TRAIL_DECAY,
        VisualizationParameterId.COLOR_CYCLE_SPEED
    )

    val INSTRUMENT = setOf(
        VisualizationParameterId.SENSITIVITY,
        VisualizationParameterId.DENSITY,
        VisualizationParameterId.INTENSITY,
        VisualizationParameterId.SCALE,
        VisualizationParameterId.SMOOTHING,
        VisualizationParameterId.THICKNESS,
        VisualizationParameterId.GLOW,
        VisualizationParameterId.TRAIL_DECAY,
        VisualizationParameterId.COLOR_CYCLE_SPEED
    )
}

internal fun shaderEntry(
    descriptor: VisualizationDescriptor,
    useTrailFbo: Boolean = true,
    feedbackZoom: Float = 1.0f,
    fragmentBody: String
): Pair<VisualizationDescriptor, () -> AuralisVisualization> = descriptor to {
    object : ShaderFieldAuralisVisualization(
        descriptor = descriptor,
        fragmentBodyGlsl = fragmentBody,
        useTrailFbo = useTrailFbo,
        feedbackZoom = feedbackZoom
    ) {}
}

internal fun hybridEntry(
    descriptor: VisualizationDescriptor,
    feedbackZoom: Float = 1.0f,
    additiveGeometryOverlay: Boolean = true,
    backgroundFragmentBody: String,
    overlayBlock: (
        viz: BaseAuralisVisualization,
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        animTimeSec: Float
    ) -> Unit
): Pair<VisualizationDescriptor, () -> AuralisVisualization> = descriptor to {
    object : HybridAuralisVisualization(
        descriptor = descriptor,
        backgroundFragmentBodyGlsl = backgroundFragmentBody,
        feedbackZoom = feedbackZoom,
        additiveGeometryOverlay = additiveGeometryOverlay
    ) {
        override fun buildGeometryOverlay(
            toolkit: GlRenderToolkit,
            audio: AuralisAudioAnalysisSnapshot,
            config: VisualizationConfig
        ) {
            overlayBlock(this, toolkit, audio, config, animTimeSec)
        }
    }
}

internal fun geomEntry(
    descriptor: VisualizationDescriptor,
    trailScale: Float = 0.78f,
    additive: Boolean = true,
    lineWidthScale: Float = 0f,
    drawBlock: (
        viz: BaseAuralisVisualization,
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        animTimeSec: Float,
        rgbTmp: FloatArray
    ) -> Unit
): Pair<VisualizationDescriptor, () -> AuralisVisualization> = descriptor to {
    object : BaseAuralisVisualization(descriptor) {
        override fun render(
            toolkit: GlRenderToolkit,
            audio: AuralisAudioAnalysisSnapshot,
            config: VisualizationConfig,
            globalBrightness: Float
        ) {
            val geom = toolkit.geometry
            geom.resetBatch()
            drawBlock(this, toolkit, audio, config, animTimeSec, rgbTmp)
            toolkit.beginTrailPass(decay = (config.trailDecay * trailScale).coerceIn(0f, 0.93f))
            geom.flushTriangles(additiveBlend = additive)
            if (lineWidthScale > 0f) {
                geom.flushLines(
                    lineWidthPx = (lineWidthScale * config.thickness).coerceIn(1f, 7f),
                    additiveBlend = additive
                )
            }
            geom.flushPoints(additiveBlend = true)
            toolkit.endTrailAndComposite(config, globalBrightness)
        }
    }
}
