package com.auralis.audio.visualization

import android.opengl.GLSurfaceView
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.visualization.shader.ShaderSurfaceRenderer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Single [GLSurfaceView.Renderer] multiplexing Auralis's untouched [AuralisMilkDropGlRenderer],
 * [ShaderSurfaceRenderer], and [AuralisOscilloscopeGlRenderer] inside the same OpenGL ES 3.0
 * surface so switching visualization modes never recreates the surface, never pauses playback,
 * and never touches DSP state.
 */
class AuralisCompositeVisualizerRenderer(
    val milkDropRenderer: AuralisMilkDropGlRenderer,
    val oscilloscopeRenderer: AuralisOscilloscopeGlRenderer,
    val shaderRenderer: ShaderSurfaceRenderer? = null
) : GLSurfaceView.Renderer {

    @Volatile
    var mode: VisualizationEngineMode = VisualizationEngineMode.MILKDROP

    private var lastRenderedMode: VisualizationEngineMode? = null

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        milkDropRenderer.onSurfaceCreatedInternal(1, 1)
        oscilloscopeRenderer.onSurfaceCreatedInternal(1, 1)
        shaderRenderer?.onSurfaceCreatedInternal(1, 1)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        milkDropRenderer.onSurfaceChangedInternal(width, height)
        oscilloscopeRenderer.onSurfaceChangedInternal(width, height)
        shaderRenderer?.onSurfaceChangedInternal(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val currentMode = mode
        if (currentMode != lastRenderedMode) {
            if (currentMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE ||
                currentMode == VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
            ) {
                oscilloscopeRenderer.mode = currentMode
                oscilloscopeRenderer.clearPersistence()
            }
            lastRenderedMode = currentMode
        }

        when (currentMode) {
            VisualizationEngineMode.MILKDROP -> milkDropRenderer.onDrawFrameInternal()
            VisualizationEngineMode.SHADER_ENGINE -> shaderRenderer?.onDrawFrameInternal()
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                oscilloscopeRenderer.mode = currentMode
                oscilloscopeRenderer.onDrawFrameInternal()
            }
        }
    }

    fun releaseGlResources() {
        milkDropRenderer.onSurfaceDestroyedInternal()
        oscilloscopeRenderer.releaseGlResources()
        shaderRenderer?.onSurfaceDestroyedInternal()
    }
}
