package com.auralis.audio.visualization

import android.opengl.GLSurfaceView
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.visualization.engine.AuralisVisualSurfaceRenderer
import com.auralis.audio.visualization.lasershow.LaserShowRenderer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Single [GLSurfaceView.Renderer] multiplexing [AuralisVisualSurfaceRenderer],
 * [AuralisOscilloscopeGlRenderer], and [LaserShowRenderer] inside the same OpenGL ES 3.0 surface
 * so switching between any Auralis visualization, Dual-Mode Oscilloscopes, or Laser Show never
 * recreates the surface, never pauses playback, and never touches DSP state.
 */
class AuralisCompositeVisualizerRenderer(
    val visualRenderer: AuralisVisualSurfaceRenderer,
    val oscilloscopeRenderer: AuralisOscilloscopeGlRenderer,
    val laserShowRenderer: LaserShowRenderer? = null
) : GLSurfaceView.Renderer {

    @Volatile
    var mode: VisualizationEngineMode = VisualizationEngineMode.AURALIS_VISUAL_ENGINE

    private var lastRenderedMode: VisualizationEngineMode? = null

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        visualRenderer.onSurfaceCreatedInternal(1, 1)
        oscilloscopeRenderer.onSurfaceCreatedInternal(1, 1)
        laserShowRenderer?.onSurfaceCreatedInternal(1, 1)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        visualRenderer.onSurfaceChangedInternal(width, height)
        oscilloscopeRenderer.onSurfaceChangedInternal(width, height)
        laserShowRenderer?.onSurfaceChangedInternal(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val currentMode = mode
        if (currentMode != lastRenderedMode) {
            when (currentMode) {
                VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
                VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                    oscilloscopeRenderer.mode = currentMode
                    oscilloscopeRenderer.clearPersistence()
                }
                VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> {
                    visualRenderer.resetAudioAnalysis()
                }
                VisualizationEngineMode.LASER_SHOW -> {
                    laserShowRenderer?.resetAudioAnalysis()
                }
            }
            lastRenderedMode = currentMode
        }

        when (currentMode) {
            VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> visualRenderer.onDrawFrameInternal()
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                oscilloscopeRenderer.mode = currentMode
                oscilloscopeRenderer.onDrawFrameInternal()
            }
            VisualizationEngineMode.LASER_SHOW -> {
                laserShowRenderer?.onDrawFrameInternal()
            }
        }
    }

    fun releaseGlResources() {
        visualRenderer.onSurfaceDestroyedInternal()
        oscilloscopeRenderer.releaseGlResources()
        laserShowRenderer?.releaseGlResources()
    }
}
