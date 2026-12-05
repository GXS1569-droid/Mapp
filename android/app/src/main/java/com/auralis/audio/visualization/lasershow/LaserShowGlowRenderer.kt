package com.auralis.audio.visualization.lasershow

import android.opengl.GLES30
import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

/**
 * Dedicated multi-pass OpenGL ES 3.0 offscreen bloom & composite glow pipeline for Laser Show.
 * Separates optical glow spread from the crisp beam geometry pass so Sharp, Glow, and Hybrid
 * profiles achieve realistic stage luminosity without clipping or bleeding onto the rest of Auralis.
 * Falls back cleanly to single-pass rendering if offscreen FBO attachments are unsupported.
 */
class LaserShowGlowRenderer {

    companion object {
        private const val QUAD_VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;

out vec2 vUv;

void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

        private const val BLUR_FRAGMENT_SHADER = """#version 300 es
precision highp float;

in vec2 vUv;

uniform sampler2D uSourceTex;
uniform vec2 uTexelOffset; // (dx, 0.0) or (0.0, dy)
uniform float uBlurSpread;

out vec4 fragColor;

void main() {
    vec2 stepUv = uTexelOffset * uBlurSpread;
    vec3 sum = texture(uSourceTex, vUv).rgb * 0.22702703;
    sum += texture(uSourceTex, vUv + stepUv * 1.3846154).rgb * 0.31621622;
    sum += texture(uSourceTex, vUv - stepUv * 1.3846154).rgb * 0.31621622;
    sum += texture(uSourceTex, vUv + stepUv * 3.2307692).rgb * 0.07027027;
    sum += texture(uSourceTex, vUv - stepUv * 3.2307692).rgb * 0.07027027;
    fragColor = vec4(sum, 1.0);
}
"""

        private const val COMPOSITE_FRAGMENT_SHADER = """#version 300 es
precision highp float;

in vec2 vUv;

uniform sampler2D uSceneTex;
uniform sampler2D uBloomTex;
uniform float uGlowMix;
uniform float uBgTone;
uniform float uBrightness;

out vec4 fragColor;

void main() {
    vec3 sharp = texture(uSceneTex, vUv).rgb;
    vec3 bloom = texture(uBloomTex, vUv).rgb;

    // Subtle deep stage horizon falloff respecting backgroundDarkness
    vec2 centered = vUv * 2.0 - 1.0;
    float radialAtt = clamp(1.0 - dot(centered, centered) * 0.35, 0.0, 1.0);
    vec3 bg = vec3(uBgTone * 0.35, uBgTone * 0.48, uBgTone * 0.85) * (0.35 + 0.65 * radialAtt);

    vec3 combined = bg + sharp + bloom * uGlowMix;
    // Soft filmic shoulder preserves vivid laser hues even when beams intersect brightly
    vec3 mapped = combined / (vec3(1.0) + combined * 0.24);
    mapped *= clamp(uBrightness * 0.14 + 0.88, 0.65, 1.32);

    fragColor = vec4(clamp(mapped, 0.0, 1.0), 1.0);
}
"""
    }

    private var blurProgram = 0
    private var uBlurSourceLoc = -1
    private var uBlurOffsetLoc = -1
    private var uBlurSpreadLoc = -1

    private var compositeProgram = 0
    private var uSceneTexLoc = -1
    private var uBloomTexLoc = -1
    private var uGlowMixLoc = -1
    private var uBgToneLoc = -1
    private var uCompositeBrightnessLoc = -1

    private var quadVao = 0
    private var quadVbo = 0

    private var sceneFbo = 0
    private var sceneTex = 0
    private var blurFboA = 0
    private var blurTexA = 0
    private var blurFboB = 0
    private var blurTexB = 0

    private var fboWidth = 0
    private var fboHeight = 0
    private var blurWidth = 0
    private var blurHeight = 0

    var supportsOffscreenGlow: Boolean = false
        private set
    var isInitialized: Boolean = false
        private set
    var lastError: String? = null
        private set

    private val quadBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(16 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f, -1f, 0f, 0f,
                    1f, -1f, 1f, 0f,
                    -1f, 1f, 0f, 1f,
                    1f, 1f, 1f, 1f
                )
            )
            flip()
        }

    fun initGl(): Boolean {
        release()
        lastError = null

        blurProgram = LaserGlUtils.compileProgram(QUAD_VERTEX_SHADER, BLUR_FRAGMENT_SHADER) { err ->
            lastError = err
        }
        compositeProgram = LaserGlUtils.compileProgram(QUAD_VERTEX_SHADER, COMPOSITE_FRAGMENT_SHADER) { err ->
            lastError = err
        }
        if (blurProgram == 0 || compositeProgram == 0) {
            release()
            return false
        }

        uBlurSourceLoc = GLES30.glGetUniformLocation(blurProgram, "uSourceTex")
        uBlurOffsetLoc = GLES30.glGetUniformLocation(blurProgram, "uTexelOffset")
        uBlurSpreadLoc = GLES30.glGetUniformLocation(blurProgram, "uBlurSpread")

        uSceneTexLoc = GLES30.glGetUniformLocation(compositeProgram, "uSceneTex")
        uBloomTexLoc = GLES30.glGetUniformLocation(compositeProgram, "uBloomTex")
        uGlowMixLoc = GLES30.glGetUniformLocation(compositeProgram, "uGlowMix")
        uBgToneLoc = GLES30.glGetUniformLocation(compositeProgram, "uBgTone")
        uCompositeBrightnessLoc = GLES30.glGetUniformLocation(compositeProgram, "uBrightness")

        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        quadVao = vaos[0]
        quadVbo = vbos[0]

        GLES30.glBindVertexArray(quadVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 16 * 4, quadBuffer, GLES30.GL_STATIC_DRAW)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)

        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        isInitialized = true
        return true
    }

    fun ensureSize(width: Int, height: Int) {
        if (!isInitialized) return
        val maxSizeArr = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxSizeArr, 0)
        val maxTex = maxSizeArr[0].coerceIn(512, 4096)

        val safeW = width.coerceIn(64, maxTex)
        val safeH = height.coerceIn(64, maxTex)
        if (safeW == fboWidth && safeH == fboHeight && sceneFbo != 0) return

        deleteFbos()
        fboWidth = safeW
        fboHeight = safeH
        blurWidth = max(48, safeW / 3)
        blurHeight = max(48, safeH / 3)

        val fbos = IntArray(3)
        val texs = IntArray(3)
        GLES30.glGenFramebuffers(3, fbos, 0)
        GLES30.glGenTextures(3, texs, 0)
        sceneFbo = fbos[0]
        blurFboA = fbos[1]
        blurFboB = fbos[2]
        sceneTex = texs[0]
        blurTexA = texs[1]
        blurTexB = texs[2]

        // Use RGBA8 by default for universal GLES 3.0 FBO completeness without extension variance
        val okScene = setupColorTarget(sceneFbo, sceneTex, fboWidth, fboHeight)
        val okA = setupColorTarget(blurFboA, blurTexA, blurWidth, blurHeight)
        val okB = setupColorTarget(blurFboB, blurTexB, blurWidth, blurHeight)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        supportsOffscreenGlow = okScene && okA && okB
        if (!supportsOffscreenGlow) {
            deleteFbos()
        }
    }

    /**
     * Binds the offscreen scene FBO so [LaserShowBeamRenderer] draws crisp beams into [sceneTex].
     * Returns `true` if offscreen rendering is active, or `false` if falling back directly to FBO 0.
     */
    fun beginScenePass(viewportW: Int, viewportH: Int): Boolean {
        if (!isInitialized || !supportsOffscreenGlow || sceneFbo == 0) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewportW, viewportH)
            return false
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
        GLES30.glViewport(0, 0, fboWidth, fboHeight)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        return true
    }

    /**
     * Runs horizontal + vertical bloom passes and composites onto the default framebuffer (0).
     */
    fun endAndComposite(viewportW: Int, viewportH: Int, settings: LaserShowSettings) {
        if (!isInitialized || !supportsOffscreenGlow || sceneFbo == 0) return

        val safe = settings.sanitized()
        val effectiveGlowMix = when (safe.beamStyle) {
            LaserShowBeamStyle.SHARP -> 0.08f * safe.glowIntensity
            LaserShowBeamStyle.GLOW -> 1.15f * safe.glowIntensity
            LaserShowBeamStyle.HYBRID -> 0.72f * safe.glowIntensity
        }
        val bgTone = (1.0f - safe.backgroundDarkness).coerceIn(0f, 0.4f)
        val spread = (0.75f + safe.glowRadius * 1.15f).coerceIn(0.6f, 3.2f)

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(blurProgram)
        GLES30.glBindVertexArray(quadVao)

        // Horizontal blur pass: sceneTex -> blurFboA
        if (effectiveGlowMix > 0.01f) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboA)
            GLES30.glViewport(0, 0, blurWidth, blurHeight)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneTex)
            GLES30.glUniform1i(uBlurSourceLoc, 0)
            GLES30.glUniform2f(uBlurOffsetLoc, 1.0f / blurWidth.toFloat(), 0f)
            GLES30.glUniform1f(uBlurSpreadLoc, spread)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

            // Vertical blur pass: blurTexA -> blurFboB
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboB)
            GLES30.glViewport(0, 0, blurWidth, blurHeight)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, blurTexA)
            GLES30.glUniform2f(uBlurOffsetLoc, 0f, 1.0f / blurHeight.toFloat())
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboB)
            GLES30.glViewport(0, 0, blurWidth, blurHeight)
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }

        // Composite onto default screen FBO 0
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewportW, viewportH)

        GLES30.glUseProgram(compositeProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneTex)
        GLES30.glUniform1i(uSceneTexLoc, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, blurTexB)
        GLES30.glUniform1i(uBloomTexLoc, 1)

        GLES30.glUniform1f(uGlowMixLoc, effectiveGlowMix)
        GLES30.glUniform1f(uBgToneLoc, bgTone)
        GLES30.glUniform1f(uCompositeBrightnessLoc, safe.brightness)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glBindVertexArray(0)
        GLES30.glUseProgram(0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    private fun setupColorTarget(fbo: Int, tex: Int, width: Int, height: Int): Boolean {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            width,
            height,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            tex,
            0
        )
        return GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
    }

    private fun deleteFbos() {
        val fbos = intArrayOf(sceneFbo, blurFboA, blurFboB)
        if (fbos.any { it != 0 }) {
            GLES30.glDeleteFramebuffers(3, fbos, 0)
        }
        val texs = intArrayOf(sceneTex, blurTexA, blurTexB)
        if (texs.any { it != 0 }) {
            GLES30.glDeleteTextures(3, texs, 0)
        }
        sceneFbo = 0
        blurFboA = 0
        blurFboB = 0
        sceneTex = 0
        blurTexA = 0
        blurTexB = 0
        fboWidth = 0
        fboHeight = 0
        supportsOffscreenGlow = false
    }

    fun release() {
        deleteFbos()
        if (blurProgram != 0) {
            GLES30.glDeleteProgram(blurProgram)
            blurProgram = 0
        }
        if (compositeProgram != 0) {
            GLES30.glDeleteProgram(compositeProgram)
            compositeProgram = 0
        }
        if (quadVao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(quadVao), 0)
            quadVao = 0
        }
        if (quadVbo != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(quadVbo), 0)
            quadVbo = 0
        }
        isInitialized = false
    }
}
