package com.auralis.audio.visualization.gl

import android.opengl.GLES30
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Shared OpenGL ES 3.0 render-thread toolkit owned by the visualization surface renderer.
 * Provides shared full-screen quad geometry, ping-pong FBO persistence/bloom compositing,
 * dynamic audio texture binding, and the zero-allocation [GlDynamicGeometry] batcher.
 */
class GlRenderToolkit {
    companion object {
        const val QUAD_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aUv;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        private const val DECAY_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uPrevTex;
            uniform float uDecay;
            uniform float uZoom;
            in vec2 vUv;
            out vec4 fragColor;
            void main() {
                vec2 centered = (vUv - 0.5) * uZoom + 0.5;
                if (centered.x < 0.0 || centered.x > 1.0 || centered.y < 0.0 || centered.y > 1.0) {
                    fragColor = vec4(0.0);
                    return;
                }
                vec4 prev = texture(uPrevTex, centered);
                vec3 col = max(vec3(0.0), prev.rgb * uDecay - vec3(0.002));
                float a = max(0.0, prev.a * uDecay - 0.002);
                fragColor = vec4(col, a);
            }
        """

        private const val COMPOSITE_BLOOM_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uSourceTex;
            uniform vec2 uTexelSize;
            uniform float uGlow;
            uniform float uBrightness;
            in vec2 vUv;
            out vec4 fragColor;
            void main() {
                vec3 base = texture(uSourceTex, vUv).rgb;
                vec2 t1 = uTexelSize * 2.4;
                vec2 t2 = uTexelSize * 5.2;
                vec3 bloom = vec3(0.0);
                bloom += texture(uSourceTex, vUv + vec2(t1.x, 0.0)).rgb;
                bloom += texture(uSourceTex, vUv - vec2(t1.x, 0.0)).rgb;
                bloom += texture(uSourceTex, vUv + vec2(0.0, t1.y)).rgb;
                bloom += texture(uSourceTex, vUv - vec2(0.0, t1.y)).rgb;
                bloom += texture(uSourceTex, vUv + t2).rgb * 0.6;
                bloom += texture(uSourceTex, vUv - t2).rgb * 0.6;
                bloom += texture(uSourceTex, vUv + vec2(t2.x, -t2.y)).rgb * 0.6;
                bloom += texture(uSourceTex, vUv + vec2(-t2.x, t2.y)).rgb * 0.6;
                bloom *= (1.0 / 6.4);

                vec3 combined = (base + bloom * uGlow * 0.85) * uBrightness;
                // Soft tone curve prevents harsh flat white clipping while preserving neon cores
                vec3 mapped = combined / (vec3(1.0) + combined * 0.18);
                fragColor = vec4(clamp(mapped, 0.0, 1.0), 1.0);
            }
        """
    }

    val geometry = GlDynamicGeometry()
    val framebufferPool = GlFramebufferPool()
    val audioTexture = GlAudioDataTexture()

    private val quadBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(4 * 4 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f, -1f, 0f, 0f,
                     1f, -1f, 1f, 0f,
                    -1f,  1f, 0f, 1f,
                     1f,  1f, 1f, 1f
                )
            )
            position(0)
        }

    private var quadVbo: Int = 0
    private val decayProgram = GlShaderProgram("auralis_trail_decay", QUAD_VERTEX_SHADER, DECAY_FRAGMENT_SHADER)
    private val compositeProgram = GlShaderProgram("auralis_bloom_composite", QUAD_VERTEX_SHADER, COMPOSITE_BLOOM_FRAGMENT_SHADER)

    var surfaceWidth: Int = 1
        private set
    var surfaceHeight: Int = 1
        private set

    var frameDtSec: Float = 1f / 60f
    var activeBackgroundConfig: VisualizationConfig = VisualizationConfig()
    var qualityTier: Int = 2
    var workloadScale: Float = 1.0f

    fun initialize(width: Int, height: Int, qualityScale: Float): String? {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)

        if (quadVbo == 0) {
            val ids = IntArray(1)
            GLES30.glGenBuffers(1, ids, 0)
            quadVbo = ids[0]
            quadBuffer.position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 4 * 4 * 4, quadBuffer, GLES30.GL_STATIC_DRAW)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        }

        if (!geometry.initialize()) {
            return "Failed compiling OpenGL ES geometry shaders"
        }
        if (!decayProgram.compileIfNeeded()) {
            return decayProgram.lastError ?: "Failed compiling trail decay shader"
        }
        if (!compositeProgram.compileIfNeeded()) {
            return compositeProgram.lastError ?: "Failed compiling bloom composite shader"
        }
        audioTexture.initialize()
        framebufferPool.ensureSize(surfaceWidth, surfaceHeight, qualityScale)
        return null
    }

    fun resize(width: Int, height: Int, qualityScale: Float) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        framebufferPool.ensureSize(surfaceWidth, surfaceHeight, qualityScale)
    }

    fun clearBackground(config: VisualizationConfig, darkenFactor: Float = 1f) {
        val bg = config.effectiveBackgroundArgb()
        val r = GlColorMath.argbRed(bg) * darkenFactor
        val g = GlColorMath.argbGreen(bg) * darkenFactor
        val b = GlColorMath.argbBlue(bg) * darkenFactor
        GLES30.glClearColor(r, g, b, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
    }

    fun beginTrailPass(decay: Float, zoom: Float = 1.0f) {
        if (!framebufferPool.isReady) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            clearBackground(activeBackgroundConfig)
            return
        }
        val prevTex = framebufferPool.readTextureId()
        framebufferPool.beginWrite()
        if (decay <= 0.01f) {
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        // Normalize persistence and zoom across 30/60/90/120 FPS (reference = 60 FPS)
        val dtScale60 = (frameDtSec * 60f).coerceIn(0.25f, 4.5f)
        val dtDecay = Math.pow(decay.coerceIn(0.01f, 0.975f).toDouble(), dtScale60.toDouble()).toFloat()
        val dtZoom = 1f + (zoom.coerceIn(0.95f, 1.05f) - 1f) * dtScale60

        GLES30.glDisable(GLES30.GL_BLEND)
        decayProgram.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, prevTex)
        decayProgram.setInt("uPrevTex", 0)
        decayProgram.setFloat("uDecay", dtDecay.coerceIn(0f, 0.985f))
        decayProgram.setFloat("uZoom", dtZoom.coerceIn(0.94f, 1.06f))
        drawFullScreenQuad()
    }

    fun endTrailAndComposite(config: VisualizationConfig, globalBrightness: Float) {
        if (!framebufferPool.isReady) return
        framebufferPool.commitFlip()

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        clearBackground(config)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_COLOR)

        compositeProgram.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, framebufferPool.readTextureId())
        compositeProgram.setInt("uSourceTex", 0)
        compositeProgram.setVec2(
            "uTexelSize",
            1f / framebufferPool.width.coerceAtLeast(1),
            1f / framebufferPool.height.coerceAtLeast(1)
        )
        compositeProgram.setFloat("uGlow", config.glow.coerceIn(0f, 1.5f))
        compositeProgram.setFloat("uBrightness", (config.intensity * globalBrightness).coerceIn(0.3f, 2.2f))
        drawFullScreenQuad()

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glUseProgram(0)
    }

    fun drawFullScreenQuad() {
        if (quadVbo == 0) return
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun bindShaderFieldUniforms(
        program: GlShaderProgram,
        timeSec: Float,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float,
        touchX: Float,
        touchY: Float,
        touchActive: Boolean,
        touchStrength: Float = if (touchActive) 1f else 0f
    ) {
        program.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTexture.audioTextureId)
        program.setInt("uAudioTex", 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTexture.noiseTextureId)
        program.setInt("uNoiseTex", 1)

        program.setVec2("uResolution", surfaceWidth.toFloat(), surfaceHeight.toFloat())
        program.setFloat("uTime", timeSec)
        program.setVec4("uAudio", audio.bass, audio.mid, audio.treble, audio.rmsMono)
        program.setVec4("uAudioAtt", audio.subBass, audio.bassAtt, audio.midAtt, audio.trebleAtt)
        program.setVec4("uPulse", audio.beatPulse, audio.onsetPulse, audio.stereoWidth, audio.spectralCentroid)
        program.setVec4("uTouch", touchX.coerceIn(0f, 1f), touchY.coerceIn(0f, 1f), touchStrength.coerceIn(0f, 1f), audio.stereoCorrelation)
        program.setVec4("uTouchParams", if (touchActive) 1f else 0f, touchStrength.coerceIn(0f, 1f), aspectRatio(), qualityTier.toFloat())

        val p = config.effectivePrimaryArgb()
        val s = config.effectiveSecondaryArgb()
        val a = config.effectiveAccentArgb()
        val bg = config.effectiveBackgroundArgb()
        program.setVec3("uColPrimary", GlColorMath.argbRed(p), GlColorMath.argbGreen(p), GlColorMath.argbBlue(p))
        program.setVec3("uColSecondary", GlColorMath.argbRed(s), GlColorMath.argbGreen(s), GlColorMath.argbBlue(s))
        program.setVec3("uColAccent", GlColorMath.argbRed(a), GlColorMath.argbGreen(a), GlColorMath.argbBlue(a))
        program.setVec3("uColBg", GlColorMath.argbRed(bg), GlColorMath.argbGreen(bg), GlColorMath.argbBlue(bg))

        program.setVec4("uParams0", config.speed, config.sensitivity, config.density, (config.intensity * globalBrightness))
        program.setVec4("uParams1", config.scale, config.rotation, config.glow, config.colorCycleSpeed)
        program.setVec4("uParams2", config.mirrorSymmetry, config.depthPerspective, config.thickness, config.frequencyFocus)
        program.setFloat("uWorkloadScale", workloadScale.coerceIn(0.45f, 1.25f))
    }

    fun bindCustomParamUniforms(
        program: GlShaderProgram,
        c0: Float = 0f,
        c1: Float = 0f,
        c2: Float = 0f,
        c3: Float = 0f,
        c4: Float = 0f,
        c5: Float = 0f,
        c6: Float = 0f,
        c7: Float = 0f
    ) {
        program.setVec4("uCustom0", c0, c1, c2, c3)
        program.setVec4("uCustom1", c4, c5, c6, c7)
    }

    fun aspectRatio(): Float = surfaceWidth.toFloat() / surfaceHeight.coerceAtLeast(1).toFloat()

    fun release() {
        if (quadVbo != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(quadVbo), 0)
            quadVbo = 0
        }
        decayProgram.release()
        compositeProgram.release()
        geometry.release()
        framebufferPool.release()
        audioTexture.release()
    }

    fun onContextLost() {
        quadVbo = 0
        decayProgram.onContextLost()
        compositeProgram.onContextLost()
        geometry.onContextLost()
        framebufferPool.onContextLost()
        audioTexture.onContextLost()
    }
}
