package com.auralis.audio.visualization.lasershow

import android.opengl.GLES30
import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.hypot
import kotlin.math.max

/**
 * Dedicated OpenGL ES 3.0 geometry & SDF shader renderer for Laser Show beams and focal nodes.
 * Supports Sharp, Glow, and Hybrid laser profiles over a shared pre-allocated VBO/IBO with
 * zero per-frame heap allocations.
 */
class LaserShowBeamRenderer {

    companion object {
        private const val FLOATS_PER_VERTEX = 9
        // Layout: aPos(2), aLocal(2), aSegLenAndWidth(2), aColor(3) + intensity encoded in width/color or 10 floats:
        // Let's use 10 floats cleanly: x, y, localX, localY, segLen, halfWidth, r, g, b, intensity
        private const val VERTEX_FLOAT_STRIDE = 10
        private const val VERTEX_BYTE_STRIDE = VERTEX_FLOAT_STRIDE * 4

        private const val BEAM_VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aLocal;
layout(location = 2) in vec2 aMetrics; // x = segLen, y = coreRadius
layout(location = 3) in vec4 aColorIntensity; // rgb = color, a = intensity

uniform float uAspect;

out vec2 vLocal;
out float vSegLen;
out float vCoreRadius;
out vec4 vColorIntensity;

void main() {
    vLocal = aLocal;
    vSegLen = aMetrics.x;
    vCoreRadius = aMetrics.y;
    vColorIntensity = aColorIntensity;
    gl_Position = vec4(aPos.x / max(0.25, uAspect), aPos.y, 0.0, 1.0);
}
"""

        private const val BEAM_FRAGMENT_SHADER = """#version 300 es
precision highp float;

in vec2 vLocal;
in float vSegLen;
in float vCoreRadius;
in vec4 vColorIntensity;

uniform int uBeamStyle; // 0 = SHARP, 1 = GLOW, 2 = HYBRID
uniform float uBrightness;
uniform float uCoreBrightness;
uniform float uGlowIntensity;
uniform float uGlowRadius;

out vec4 fragColor;

void main() {
    float dx = max(0.0, max(-vLocal.x, vLocal.x - vSegLen));
    float dy = abs(vLocal.y);
    float dist = sqrt(dx * dx + dy * dy);

    float coreR = max(0.0018, vCoreRadius);
    float glowR = coreR * (1.8 + uGlowRadius * 4.4);

    float coreTerm = 0.0;
    float haloTerm = 0.0;
    float hotCenter = 0.0;

    if (uBeamStyle == 0) {
        // SHARP LASER: concentrated razor line, steep edge falloff, negligible bloom
        float dNorm = dist / coreR;
        coreTerm = exp(-pow(dNorm, 2.35) * 3.4) * (0.95 + 0.45 * uCoreBrightness);
        haloTerm = exp(-dNorm * 2.2) * 0.05 * uGlowIntensity;
        hotCenter = exp(-pow(dNorm * 1.85, 2.4) * 3.8) * 0.55 * uCoreBrightness;
    } else if (uBeamStyle == 1) {
        // GLOW LASER: wide luminous beam with deep atmospheric diffusion
        float dCore = dist / (coreR * 1.55);
        float dHalo = dist / glowR;
        coreTerm = exp(-pow(dCore, 1.65) * 1.55) * (0.62 + 0.25 * uCoreBrightness);
        haloTerm = (exp(-dHalo * 2.15) * 0.72 + exp(-pow(dHalo, 1.3) * 4.0) * 0.42) * max(0.25, uGlowIntensity);
        hotCenter = exp(-pow(dCore * 1.4, 2.0) * 2.0) * 0.30 * uCoreBrightness;
    } else {
        // HYBRID LASER: crisp clearly defined core + rich surrounding glow aura
        float dCore = dist / coreR;
        float dHalo = dist / glowR;
        coreTerm = exp(-pow(dCore, 2.25) * 3.0) * (0.92 + 0.42 * uCoreBrightness);
        haloTerm = (exp(-dHalo * 2.35) * 0.52 + exp(-pow(dHalo, 1.35) * 3.8) * 0.32) * uGlowIntensity;
        hotCenter = exp(-pow(dCore * 1.75, 2.4) * 3.2) * 0.50 * uCoreBrightness;
    }

    float intensity = vColorIntensity.a * uBrightness;
    vec3 baseCol = vColorIntensity.rgb;
    vec3 whiteHot = mix(baseCol, vec3(1.0), 0.78);
    vec3 hdrCol = baseCol * (coreTerm + haloTerm) * intensity + whiteHot * hotCenter * intensity;
    float alpha = clamp((coreTerm + haloTerm * 0.85) * intensity, 0.0, 1.0);

    if (alpha < 0.002 && max(hdrCol.r, max(hdrCol.g, hdrCol.b)) < 0.002) {
        discard;
    }
    fragColor = vec4(hdrCol, alpha);
}
"""
    }

    private var beamProgram = 0
    private var uAspectLoc = -1
    private var uBeamStyleLoc = -1
    private var uBrightnessLoc = -1
    private var uCoreBrightnessLoc = -1
    private var uGlowIntensityLoc = -1
    private var uGlowRadiusLoc = -1

    private var vaoId = 0
    private var vboId = 0
    private var iboId = 0

    private val totalMaxQuads = LaserBeamBuffer.DEFAULT_MAX_BEAMS + LaserBeamBuffer.DEFAULT_MAX_NODES
    private val vertexArray = FloatArray(totalMaxQuads * 4 * VERTEX_FLOAT_STRIDE)
    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(vertexArray.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    private val indexBuffer: ShortBuffer = ByteBuffer
        .allocateDirect(totalMaxQuads * 6 * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
        .apply {
            for (q in 0 until totalMaxQuads) {
                val base = (q * 4).toShort()
                put(base)
                put((base + 1).toShort())
                put((base + 2).toShort())
                put(base)
                put((base + 2).toShort())
                put((base + 3).toShort())
            }
            flip()
        }

    var isInitialized: Boolean = false
        private set
    var lastError: String? = null
        private set

    fun initGl(): Boolean {
        release()
        lastError = null

        beamProgram = LaserGlUtils.compileProgram(BEAM_VERTEX_SHADER, BEAM_FRAGMENT_SHADER) { err ->
            lastError = err
        }
        if (beamProgram == 0) return false

        uAspectLoc = GLES30.glGetUniformLocation(beamProgram, "uAspect")
        uBeamStyleLoc = GLES30.glGetUniformLocation(beamProgram, "uBeamStyle")
        uBrightnessLoc = GLES30.glGetUniformLocation(beamProgram, "uBrightness")
        uCoreBrightnessLoc = GLES30.glGetUniformLocation(beamProgram, "uCoreBrightness")
        uGlowIntensityLoc = GLES30.glGetUniformLocation(beamProgram, "uGlowIntensity")
        uGlowRadiusLoc = GLES30.glGetUniformLocation(beamProgram, "uGlowRadius")

        val vaos = IntArray(1)
        val vbos = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]
        iboId = vbos[1]

        GLES30.glBindVertexArray(vaoId)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            vertexArray.size * 4,
            null,
            GLES30.GL_DYNAMIC_DRAW
        )

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboId)
        GLES30.glBufferData(
            GLES30.GL_ELEMENT_ARRAY_BUFFER,
            totalMaxQuads * 6 * 2,
            indexBuffer,
            GLES30.GL_STATIC_DRAW
        )

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, VERTEX_BYTE_STRIDE, 0)

        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, VERTEX_BYTE_STRIDE, 2 * 4)

        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, VERTEX_BYTE_STRIDE, 4 * 4)

        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, VERTEX_BYTE_STRIDE, 6 * 4)

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        isInitialized = true
        return true
    }

    fun render(
        beamData: LaserBeamBuffer,
        aspectRatio: Float,
        settings: LaserShowSettings
    ) {
        if (!isInitialized || beamProgram == 0) return

        val safe = settings.sanitized()
        val beamCount = beamData.beamCount
        val nodeCount = beamData.nodeCount
        val quadCount = (beamCount + nodeCount).coerceAtMost(totalMaxQuads)
        if (quadCount <= 0) return

        val styleInt = when (safe.beamStyle) {
            LaserShowBeamStyle.SHARP -> 0
            LaserShowBeamStyle.GLOW -> 1
            LaserShowBeamStyle.HYBRID -> 2
        }

        val baseCoreWidth = when (safe.beamStyle) {
            LaserShowBeamStyle.SHARP -> 0.0046f * safe.beamThickness
            LaserShowBeamStyle.GLOW -> 0.0076f * safe.beamThickness
            LaserShowBeamStyle.HYBRID -> 0.0052f * safe.beamThickness
        }
        val envelopeMult = when (safe.beamStyle) {
            LaserShowBeamStyle.SHARP -> 2.4f
            LaserShowBeamStyle.GLOW -> 2.8f + safe.glowRadius * 4.4f
            LaserShowBeamStyle.HYBRID -> 2.4f + safe.glowRadius * 3.8f
        }

        var vFloatOffset = 0

        // Expand each beam into an aspect-correct capsule quad
        for (i in 0 until beamCount) {
            val x1 = beamData.x1[i]
            val y1 = beamData.y1[i]
            val x2 = beamData.x2[i]
            val y2 = beamData.y2[i]
            val dx = x2 - x1
            val dy = y2 - y1
            val len = hypot(dx, dy)
            if (len < 1e-4f) continue

            val tx = dx / len
            val ty = dy / len
            val nx = -ty
            val ny = tx

            val coreR = baseCoreWidth * beamData.widthScale[i]
            val halfW = max(0.012f, coreR * envelopeMult)

            val sx = x1 - tx * halfW
            val sy = y1 - ty * halfW
            val ex = x2 + tx * halfW
            val ey = y2 + ty * halfW

            val r = beamData.r[i]
            val g = beamData.g[i]
            val b = beamData.b[i]
            val inten = beamData.intensity[i] * (0.65f + 0.35f * beamData.coreBias[i])

            // v0: start - normal
            vFloatOffset = putVertex(vFloatOffset, sx - nx * halfW, sy - ny * halfW, -halfW, -halfW, len, coreR, r, g, b, inten)
            // v1: start + normal
            vFloatOffset = putVertex(vFloatOffset, sx + nx * halfW, sy + ny * halfW, -halfW, halfW, len, coreR, r, g, b, inten)
            // v2: end + normal
            vFloatOffset = putVertex(vFloatOffset, ex + nx * halfW, ey + ny * halfW, len + halfW, halfW, len, coreR, r, g, b, inten)
            // v3: end - normal
            vFloatOffset = putVertex(vFloatOffset, ex - nx * halfW, ey - ny * halfW, len + halfW, -halfW, len, coreR, r, g, b, inten)
        }

        // Expand each focal point node as a zero-length circular SDF capsule
        for (n in 0 until nodeCount) {
            if (vFloatOffset + 4 * VERTEX_FLOAT_STRIDE > vertexArray.size) break
            val cx = beamData.nodeX[n]
            val cy = beamData.nodeY[n]
            val rad = beamData.nodeRadius[n]
            val coreR = rad * 0.42f * safe.beamThickness.coerceIn(0.6f, 1.5f)
            val halfW = max(0.025f, rad * (1.6f + safe.glowRadius * 1.4f))

            val r = beamData.nodeR[n]
            val g = beamData.nodeG[n]
            val b = beamData.nodeB[n]
            val inten = beamData.nodeIntensity[n]

            vFloatOffset = putVertex(vFloatOffset, cx - halfW, cy - halfW, -halfW, -halfW, 0f, coreR, r, g, b, inten)
            vFloatOffset = putVertex(vFloatOffset, cx - halfW, cy + halfW, -halfW, halfW, 0f, coreR, r, g, b, inten)
            vFloatOffset = putVertex(vFloatOffset, cx + halfW, cy + halfW, halfW, halfW, 0f, coreR, r, g, b, inten)
            vFloatOffset = putVertex(vFloatOffset, cx + halfW, cy - halfW, halfW, -halfW, 0f, coreR, r, g, b, inten)
        }

        val activeQuads = vFloatOffset / (4 * VERTEX_FLOAT_STRIDE)
        if (activeQuads <= 0) return

        vertexBuffer.clear()
        vertexBuffer.put(vertexArray, 0, vFloatOffset)
        vertexBuffer.flip()

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)

        GLES30.glUseProgram(beamProgram)
        GLES30.glUniform1f(uAspectLoc, aspectRatio.coerceIn(0.4f, 3.0f))
        GLES30.glUniform1i(uBeamStyleLoc, styleInt)
        GLES30.glUniform1f(uBrightnessLoc, safe.brightness)
        GLES30.glUniform1f(uCoreBrightnessLoc, safe.coreBrightness)
        GLES30.glUniform1f(uGlowIntensityLoc, safe.glowIntensity)
        GLES30.glUniform1f(uGlowRadiusLoc, safe.glowRadius)

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vFloatOffset * 4, vertexBuffer)

        GLES30.glDrawElements(GLES30.GL_TRIANGLES, activeQuads * 6, GLES30.GL_UNSIGNED_SHORT, 0)

        GLES30.glBindVertexArray(0)
        GLES30.glUseProgram(0)
    }

    private fun putVertex(
        offset: Int,
        x: Float,
        y: Float,
        localX: Float,
        localY: Float,
        segLen: Float,
        coreRadius: Float,
        r: Float,
        g: Float,
        b: Float,
        intensity: Float
    ): Int {
        vertexArray[offset] = x
        vertexArray[offset + 1] = y
        vertexArray[offset + 2] = localX
        vertexArray[offset + 3] = localY
        vertexArray[offset + 4] = segLen
        vertexArray[offset + 5] = coreRadius
        vertexArray[offset + 6] = r
        vertexArray[offset + 7] = g
        vertexArray[offset + 8] = b
        vertexArray[offset + 9] = intensity
        return offset + VERTEX_FLOAT_STRIDE
    }

    fun release() {
        if (beamProgram != 0) {
            GLES30.glDeleteProgram(beamProgram)
            beamProgram = 0
        }
        if (vaoId != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
            vaoId = 0
        }
        if (vboId != 0 || iboId != 0) {
            GLES30.glDeleteBuffers(2, intArrayOf(vboId, iboId), 0)
            vboId = 0
            iboId = 0
        }
        isInitialized = false
    }
}

internal object LaserGlUtils {
    fun compileProgram(
        vertexSrc: String,
        fragmentSrc: String,
        onError: (String) -> Unit
    ): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc, onError)
        if (vs == 0) return 0
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc, onError)
        if (fs == 0) {
            GLES30.glDeleteShader(vs)
            return 0
        }
        val program = GLES30.glCreateProgram()
        if (program == 0) {
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            onError("Failed to create OpenGL ES 3.0 program object.")
            return 0
        }
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (linkStatus[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            onError("Laser Show GL program link error: $log")
            return 0
        }
        return program
    }

    private fun compileShader(
        type: Int,
        source: String,
        onError: (String) -> Unit
    ): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            onError("Failed to allocate OpenGL ES 3.0 shader.")
            return 0
        }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            onError("Laser Show shader compile error: $log")
            return 0
        }
        return shader
    }
}
