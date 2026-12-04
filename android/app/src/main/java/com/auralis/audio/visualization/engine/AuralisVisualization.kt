package com.auralis.audio.visualization.engine

import android.opengl.GLES30
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.gl.GlColorMath
import com.auralis.audio.visualization.gl.GlRenderToolkit
import com.auralis.audio.visualization.gl.GlShaderProgram

data class TouchState(
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.5f,
    val isPressed: Boolean = false
)

/**
 * Core rendering contract implemented by every Auralis native visualization.
 * Completely independent from playback, Media3, and DSP processing.
 */
interface AuralisVisualization {
    val descriptor: VisualizationDescriptor

    fun initialize(toolkit: GlRenderToolkit)
    fun onAudioData(audio: AuralisAudioAnalysisSnapshot)
    fun update(dtSec: Float, totalTimeSec: Float, config: VisualizationConfig, touch: TouchState)
    fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    )

    fun resize(width: Int, height: Int) {}
    fun pause() {}
    fun resume() {}
    fun release() {}
    fun onContextLost() {}
}

/**
 * Base class with zero-allocation scratch state, color sampling helpers, and standard
 * timing accumulators shared by geometry- and hybrid-rendered visualizations.
 */
abstract class BaseAuralisVisualization(
    override val descriptor: VisualizationDescriptor
) : AuralisVisualization {

    protected val rgbTmp = FloatArray(3)
    protected var animTimeSec: Float = 0f
    protected var colorPhase: Float = 0f
    protected var touchState: TouchState = TouchState()

    override fun initialize(toolkit: GlRenderToolkit) = Unit

    override fun onAudioData(audio: AuralisAudioAnalysisSnapshot) = Unit

    override fun update(
        dtSec: Float,
        totalTimeSec: Float,
        config: VisualizationConfig,
        touch: TouchState
    ) {
        animTimeSec += dtSec * config.speed
        colorPhase = (colorPhase + dtSec * config.colorCycleSpeed * 0.14f) % 1f
        touchState = touch
    }

    protected fun sampleColor(t: Float, config: VisualizationConfig, outRgb: FloatArray = rgbTmp) {
        GlColorMath.samplePalette3(
            t = t,
            phaseShift = colorPhase,
            primaryArgb = config.effectivePrimaryArgb(),
            secondaryArgb = config.effectiveSecondaryArgb(),
            accentArgb = config.effectiveAccentArgb(),
            outRgb = outRgb,
            offset = 0
        )
    }

    protected fun focusedEnergy(audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig): Float {
        val f = config.frequencyFocus.coerceIn(0f, 1f)
        val raw = when {
            f < 0.33f -> {
                val k = f / 0.33f
                audio.bass * (1f - k) + audio.lowMid * k
            }
            f < 0.66f -> {
                val k = (f - 0.33f) / 0.33f
                audio.lowMid * (1f - k) + audio.mid * k
            }
            else -> {
                val k = (f - 0.66f) / 0.34f
                audio.mid * (1f - k) + audio.treble * k
            }
        }
        return (raw * config.sensitivity).coerceIn(0f, 1.8f)
    }
}

/**
 * Base class for OpenGL ES 3.0 procedural fragment-field visualizations (fluid color fields,
 * organic wave fields, reactive caustics, fractal fields, ambient gradient landscapes) using
 * shared quad geometry, audio/noise textures, palette uniforms, and optional FBO bloom/trails.
 */
abstract class ShaderFieldAuralisVisualization(
    descriptor: VisualizationDescriptor,
    fragmentBodyGlsl: String,
    private val useTrailFbo: Boolean = true,
    private val feedbackZoom: Float = 1.0f
) : BaseAuralisVisualization(descriptor) {

    private val program = GlShaderProgram(
        name = "auralis_vis_${descriptor.id}",
        vertexSource = GlRenderToolkit.QUAD_VERTEX_SHADER,
        fragmentSource = buildFragmentShader(fragmentBodyGlsl)
    )

    override fun initialize(toolkit: GlRenderToolkit) {
        if (!program.compileIfNeeded()) {
            throw IllegalStateException(program.lastError ?: "Failed compiling GLSL for ${descriptor.id}")
        }
    }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        if (program.programId == 0 && !program.compileIfNeeded()) {
            throw IllegalStateException(program.lastError ?: "GLSL unavailable for ${descriptor.id}")
        }

        if (useTrailFbo && toolkit.framebufferPool.isReady) {
            toolkit.beginTrailPass(decay = (config.trailDecay * 0.85f).coerceIn(0f, 0.94f), zoom = feedbackZoom)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            toolkit.bindShaderFieldUniforms(
                program = program,
                timeSec = animTimeSec,
                audio = audio,
                config = config,
                globalBrightness = 1.0f,
                touchX = touchState.normalizedX,
                touchY = touchState.normalizedY,
                touchActive = touchState.isPressed
            )
            program.setFloat("uBlendAlpha", (1.0f - config.trailDecay * 0.62f).coerceIn(0.22f, 1.0f))
            toolkit.drawFullScreenQuad()
            GLES30.glDisable(GLES30.GL_BLEND)
            toolkit.endTrailAndComposite(config, globalBrightness)
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, toolkit.surfaceWidth, toolkit.surfaceHeight)
            GLES30.glDisable(GLES30.GL_BLEND)
            toolkit.bindShaderFieldUniforms(
                program = program,
                timeSec = animTimeSec,
                audio = audio,
                config = config,
                globalBrightness = globalBrightness,
                touchX = touchState.normalizedX,
                touchY = touchState.normalizedY,
                touchActive = touchState.isPressed
            )
            program.setFloat("uBlendAlpha", 1.0f)
            toolkit.drawFullScreenQuad()
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glUseProgram(0)
    }

    override fun release() {
        program.release()
    }

    override fun onContextLost() {
        program.onContextLost()
    }

    companion object {
        private fun buildFragmentShader(body: String): String = """#version 300 es
            precision highp float;
            uniform sampler2D uAudioTex;
            uniform sampler2D uNoiseTex;
            uniform vec2 uResolution;
            uniform float uTime;
            uniform float uBlendAlpha;
            uniform vec4 uAudio;      // bass, mid, treble, rms
            uniform vec4 uAudioAtt;   // subBass, bassAtt, midAtt, trebleAtt
            uniform vec4 uPulse;      // beatPulse, onsetPulse, stereoWidth, centroid
            uniform vec4 uTouch;      // nx, ny, pressed, stereoCorrelation
            uniform vec3 uColPrimary;
            uniform vec3 uColSecondary;
            uniform vec3 uColAccent;
            uniform vec3 uColBg;
            uniform vec4 uParams0;    // speed, sensitivity, density, intensity*brightness
            uniform vec4 uParams1;    // scale, rotation, glow, colorCycleSpeed
            uniform vec4 uParams2;    // mirrorSymmetry, depthPerspective, thickness, frequencyFocus
            in vec2 vUv;
            out vec4 fragColor;

            float sampleSpectrum(float x) {
                return texture(uAudioTex, vec2(clamp(x, 0.0, 1.0), 0.125)).r;
            }
            float samplePeak(float x) {
                return texture(uAudioTex, vec2(clamp(x, 0.0, 1.0), 0.125)).g;
            }
            float sampleWaveMono(float x) {
                return texture(uAudioTex, vec2(clamp(x, 0.0, 1.0), 0.375)).b * 2.0 - 1.0;
            }
            float sampleWaveLeft(float x) {
                return texture(uAudioTex, vec2(clamp(x, 0.0, 1.0), 0.375)).r * 2.0 - 1.0;
            }
            float sampleWaveRight(float x) {
                return texture(uAudioTex, vec2(clamp(x, 0.0, 1.0), 0.375)).g * 2.0 - 1.0;
            }
            vec3 samplePalette(float t) {
                float u = fract(t + uTime * uParams1.w * 0.14);
                if (u < 0.5) return mix(uColPrimary, uColSecondary, u * 2.0);
                return mix(uColSecondary, uColAccent, (u - 0.5) * 2.0);
            }
            mat2 rot2(float a) {
                float c = cos(a), s = sin(a);
                return mat2(c, -s, s, c);
            }

            $body
        """.trimIndent()
    }
}
