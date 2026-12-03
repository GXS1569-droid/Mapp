package com.auralis.audio.visualization

import android.opengl.GLSurfaceView
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.visualization.shader.ShaderSurfaceRenderer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Single [GLSurfaceView.Renderer] multiplexing [ShaderSurfaceRenderer] and
 * [AuralisOscilloscopeGlRenderer] inside the same OpenGL ES 3.0 surface so switching between
 * Shader Engine, Classic X-T Oscilloscope, and Stereo XY Vectorscope never recreates the
 * surface, never pauses playback, and never touches DSP state.
 */
class AuralisCompositeVisualizerRenderer(
    val shaderRenderer: ShaderSurfaceRenderer,
    val oscilloscopeRenderer: AuralisOscilloscopeGlRenderer
) : GLSurfaceView.Renderer {

    @Volatile
    var mode: VisualizationEngineMode = VisualizationEngineMode.SHADER_ENGINE

    private var lastRenderedMode: VisualizationEngineMode? = null

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        shaderRenderer.onSurfaceCreatedInternal(1, 1)
        oscilloscopeRenderer.onSurfaceCreatedInternal(1, 1)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        shaderRenderer.onSurfaceChangedInternal(width, height)
        oscilloscopeRenderer.onSurfaceChangedInternal(width, height)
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
            VisualizationEngineMode.SHADER_ENGINE,
            VisualizationEngineMode.ISF_ENGINE -> shaderRenderer.onDrawFrameInternal()
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                oscilloscopeRenderer.mode = currentMode
                oscilloscopeRenderer.onDrawFrameInternal()
            }
        }
    }

    fun releaseGlResources() {
        shaderRenderer.onSurfaceDestroyedInternal()
        oscilloscopeRenderer.releaseGlResources()
    }
}
