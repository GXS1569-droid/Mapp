package com.auralis.audio.visualization.gl

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Kotlin RGB/HSV palette math & color mixing utilities for visualizations.
 */
object GlColorMath {
    fun argbRed(argb: Long): Float = ((argb shr 16) and 0xFFL) / 255f
    fun argbGreen(argb: Long): Float = ((argb shr 8) and 0xFFL) / 255f
    fun argbBlue(argb: Long): Float = (argb and 0xFFL) / 255f

    fun mixChannel(a: Float, b: Float, t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return a + (b - a) * c
    }

    /**
     * Evaluates a 3-stop palette gradient across `t` in [0, 1] with optional cyclic phase shift.
     * Writes RGB into [outRgb] at [offset] (3 floats).
     */
    fun samplePalette3(
        t: Float,
        phaseShift: Float,
        primaryArgb: Long,
        secondaryArgb: Long,
        accentArgb: Long,
        outRgb: FloatArray,
        offset: Int = 0
    ) {
        val u = ((t + phaseShift) % 1f + 1f) % 1f
        val r0 = argbRed(primaryArgb); val g0 = argbGreen(primaryArgb); val b0 = argbBlue(primaryArgb)
        val r1 = argbRed(secondaryArgb); val g1 = argbGreen(secondaryArgb); val b1 = argbBlue(secondaryArgb)
        val r2 = argbRed(accentArgb); val g2 = argbGreen(accentArgb); val b2 = argbBlue(accentArgb)

        if (u < 0.5f) {
            val k = u * 2f
            outRgb[offset] = mixChannel(r0, r1, k)
            outRgb[offset + 1] = mixChannel(g0, g1, k)
            outRgb[offset + 2] = mixChannel(b0, b1, k)
        } else {
            val k = (u - 0.5f) * 2f
            outRgb[offset] = mixChannel(r1, r2, k)
            outRgb[offset + 1] = mixChannel(g1, g2, k)
            outRgb[offset + 2] = mixChannel(b1, b2, k)
        }
    }
}

/**
 * Zero-allocation 2D/3D dynamic geometry batcher supporting:
 * - Solid / gradient triangles (`GL_TRIANGLES`) for bars, quads, ribbons, polygons, mountains
 * - Colored lines (`GL_LINES`) for wireframes, vector shapes, and grids
 * - Soft-glow point sprites (`GL_POINTS`) with per-vertex size & RGBA color
 */
class GlDynamicGeometry {
    companion object {
        // Vertex layout for TRIANGLES & LINES: x, y, r, g, b, a (6 floats)
        const val FLOATS_PER_COLOR_VERT = 6
        const val MAX_COLOR_VERTICES = 32_768

        // Vertex layout for POINTS: x, y, sizePx, r, g, b, a (7 floats)
        const val FLOATS_PER_POINT_VERT = 7
        const val MAX_POINT_VERTICES = 8_192

        private const val COLOR_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec4 aColor;
            out vec4 vColor;
            void main() {
                vColor = aColor;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        private const val COLOR_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in vec4 vColor;
            out vec4 fragColor;
            void main() {
                fragColor = vColor;
            }
        """

        private const val POINT_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in float aSize;
            layout(location = 2) in vec4 aColor;
            out vec4 vColor;
            void main() {
                vColor = aColor;
                gl_Position = vec4(aPos, 0.0, 1.0);
                gl_PointSize = aSize;
            }
        """

        private const val POINT_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in vec4 vColor;
            out vec4 fragColor;
            void main() {
                vec2 d = gl_PointCoord - vec2(0.5);
                float r2 = dot(d, d) * 4.0;
                if (r2 > 1.0) discard;
                float glow = exp(-r2 * 2.8) * (1.0 - r2);
                fragColor = vec4(vColor.rgb, vColor.a * glow);
            }
        """
    }

    private val colorData = FloatArray(MAX_COLOR_VERTICES * FLOATS_PER_COLOR_VERT)
    private val colorBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(colorData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private val pointData = FloatArray(MAX_POINT_VERTICES * FLOATS_PER_POINT_VERT)
    private val pointBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(pointData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private var colorVertexCount = 0
    private var pointVertexCount = 0

    private var colorVbo = 0
    private var pointVbo = 0

    private val colorProgram = GlShaderProgram("auralis_color_geom", COLOR_VERTEX_SHADER, COLOR_FRAGMENT_SHADER)
    private val pointProgram = GlShaderProgram("auralis_point_sprite", POINT_VERTEX_SHADER, POINT_FRAGMENT_SHADER)

    fun initialize(): Boolean {
        release()
        if (!colorProgram.compileIfNeeded() || !pointProgram.compileIfNeeded()) {
            return false
        }
        val vbos = IntArray(2)
        GLES30.glGenBuffers(2, vbos, 0)
        colorVbo = vbos[0]
        pointVbo = vbos[1]

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, colorVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, colorData.size * 4, null, GLES30.GL_DYNAMIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, pointVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, pointData.size * 4, null, GLES30.GL_DYNAMIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return true
    }

    fun resetBatch() {
        colorVertexCount = 0
        pointVertexCount = 0
    }

    fun addVertex(x: Float, y: Float, r: Float, g: Float, b: Float, a: Float) {
        if (colorVertexCount >= MAX_COLOR_VERTICES) return
        val base = colorVertexCount * FLOATS_PER_COLOR_VERT
        colorData[base] = x
        colorData[base + 1] = y
        colorData[base + 2] = r
        colorData[base + 3] = g
        colorData[base + 4] = b
        colorData[base + 5] = a
        colorVertexCount++
    }

    fun addLine(
        x0: Float, y0: Float, x1: Float, y1: Float,
        r0: Float, g0: Float, b0: Float, a0: Float,
        r1: Float = r0, g1: Float = g0, b1: Float = b0, a1: Float = a0
    ) {
        if (colorVertexCount + 2 > MAX_COLOR_VERTICES) return
        addVertex(x0, y0, r0, g0, b0, a0)
        addVertex(x1, y1, r1, g1, b1, a1)
    }

    fun addTriangle(
        x0: Float, y0: Float, r0: Float, g0: Float, b0: Float, a0: Float,
        x1: Float, y1: Float, r1: Float, g1: Float, b1: Float, a1: Float,
        x2: Float, y2: Float, r2: Float, g2: Float, b2: Float, a2: Float
    ) {
        if (colorVertexCount + 3 > MAX_COLOR_VERTICES) return
        addVertex(x0, y0, r0, g0, b0, a0)
        addVertex(x1, y1, r1, g1, b1, a1)
        addVertex(x2, y2, r2, g2, b2, a2)
    }

    fun addQuadGradientY(
        left: Float, right: Float, bottom: Float, top: Float,
        rBot: Float, gBot: Float, bBot: Float, aBot: Float,
        rTop: Float, gTop: Float, bTop: Float, aTop: Float
    ) {
        if (colorVertexCount + 6 > MAX_COLOR_VERTICES) return
        addVertex(left, bottom, rBot, gBot, bBot, aBot)
        addVertex(right, bottom, rBot, gBot, bBot, aBot)
        addVertex(right, top, rTop, gTop, bTop, aTop)
        addVertex(left, bottom, rBot, gBot, bBot, aBot)
        addVertex(right, top, rTop, gTop, bTop, aTop)
        addVertex(left, top, rTop, gTop, bTop, aTop)
    }

    /**
     * Adds an arbitrary thick segment quad corrected by aspect ratio so thickness stays uniform
     * across both horizontal and vertical segments.
     */
    fun addThickSegment(
        x0: Float, y0: Float, x1: Float, y1: Float,
        halfThicknessNdcY: Float,
        aspect: Float,
        r0: Float, g0: Float, b0: Float, a0: Float,
        r1: Float = r0, g1: Float = g0, b1: Float = b0, a1: Float = a0
    ) {
        if (colorVertexCount + 6 > MAX_COLOR_VERTICES) return
        val safeAspect = aspect.coerceAtLeast(0.25f)
        val dx = (x1 - x0) * safeAspect
        val dy = y1 - y0
        val len = hypot(dx, dy)
        if (len < 1e-6f || !len.isFinite()) return
        val nx = (-dy / len) * (halfThicknessNdcY / safeAspect)
        val ny = (dx / len) * halfThicknessNdcY

        addVertex(x0 - nx, y0 - ny, r0, g0, b0, a0)
        addVertex(x0 + nx, y0 + ny, r0, g0, b0, a0)
        addVertex(x1 + nx, y1 + ny, r1, g1, b1, a1)

        addVertex(x0 - nx, y0 - ny, r0, g0, b0, a0)
        addVertex(x1 + nx, y1 + ny, r1, g1, b1, a1)
        addVertex(x1 - nx, y1 - ny, r1, g1, b1, a1)
    }

    /**
     * Adds an aspect-corrected beveled capsule segment (quad body + tapered end caps) so lines
     * stay clean, thick, and gap-free across all mobile GPU drivers without relying on `GL_LINES`.
     */
    fun addCapsuleSegment(
        x0: Float, y0: Float, x1: Float, y1: Float,
        halfThicknessNdcY: Float,
        aspect: Float,
        r0: Float, g0: Float, b0: Float, a0: Float,
        r1: Float = r0, g1: Float = g0, b1: Float = b0, a1: Float = a0
    ) {
        if (colorVertexCount + 12 > MAX_COLOR_VERTICES) {
            addThickSegment(x0, y0, x1, y1, halfThicknessNdcY, aspect, r0, g0, b0, a0, r1, g1, b1, a1)
            return
        }
        val safeAspect = aspect.coerceAtLeast(0.25f)
        val dx = (x1 - x0) * safeAspect
        val dy = y1 - y0
        val len = hypot(dx, dy)
        if (len < 1e-6f || !len.isFinite()) return

        val ux = (dx / len) * (halfThicknessNdcY / safeAspect)
        val uy = (dy / len) * halfThicknessNdcY
        val nx = (-dy / len) * (halfThicknessNdcY / safeAspect)
        val ny = (dx / len) * halfThicknessNdcY

        // Core quad
        addVertex(x0 - nx, y0 - ny, r0, g0, b0, a0)
        addVertex(x0 + nx, y0 + ny, r0, g0, b0, a0)
        addVertex(x1 + nx, y1 + ny, r1, g1, b1, a1)

        addVertex(x0 - nx, y0 - ny, r0, g0, b0, a0)
        addVertex(x1 + nx, y1 + ny, r1, g1, b1, a1)
        addVertex(x1 - nx, y1 - ny, r1, g1, b1, a1)

        // Beveled end caps
        addVertex(x0 - nx, y0 - ny, r0, g0, b0, a0)
        addVertex(x0 - ux, y0 - uy, r0, g0, b0, a0 * 0.85f)
        addVertex(x0 + nx, y0 + ny, r0, g0, b0, a0)

        addVertex(x1 - nx, y1 - ny, r1, g1, b1, a1)
        addVertex(x1 + nx, y1 + ny, r1, g1, b1, a1)
        addVertex(x1 + ux, y1 + uy, r1, g1, b1, a1 * 0.85f)
    }

    /**
     * Adds a thick ring arc segment between two angles.
     */
    fun addRingSegment(
        cx: Float, cy: Float,
        innerR: Float, outerR: Float,
        angle0: Float, angle1: Float,
        aspect: Float,
        r0: Float, g0: Float, b0: Float, a0: Float,
        r1: Float = r0, g1: Float = g0, b1: Float = b0, a1: Float = a0
    ) {
        if (colorVertexCount + 6 > MAX_COLOR_VERTICES) return
        val invA = 1f / aspect.coerceAtLeast(0.25f)
        val c0 = cos(angle0); val s0 = sin(angle0)
        val c1 = cos(angle1); val s1 = sin(angle1)

        val ix0 = cx + c0 * innerR * invA; val iy0 = cy + s0 * innerR
        val ox0 = cx + c0 * outerR * invA; val oy0 = cy + s0 * outerR
        val ix1 = cx + c1 * innerR * invA; val iy1 = cy + s1 * innerR
        val ox1 = cx + c1 * outerR * invA; val oy1 = cy + s1 * outerR

        addVertex(ix0, iy0, r0, g0, b0, a0)
        addVertex(ox0, oy0, r0, g0, b0, a0)
        addVertex(ox1, oy1, r1, g1, b1, a1)

        addVertex(ix0, iy0, r0, g0, b0, a0)
        addVertex(ox1, oy1, r1, g1, b1, a1)
        addVertex(ix1, iy1, r1, g1, b1, a1)
    }

    fun addPoint(x: Float, y: Float, sizePx: Float, r: Float, g: Float, b: Float, a: Float) {
        if (pointVertexCount >= MAX_POINT_VERTICES) return
        val base = pointVertexCount * FLOATS_PER_POINT_VERT
        pointData[base] = x
        pointData[base + 1] = y
        pointData[base + 2] = sizePx.coerceIn(1f, 96f)
        pointData[base + 3] = r
        pointData[base + 4] = g
        pointData[base + 5] = b
        pointData[base + 6] = a
        pointVertexCount++
    }

    fun flushTriangles(additiveBlend: Boolean = false) {
        flushColorGeometry(GLES30.GL_TRIANGLES, additiveBlend)
    }

    fun flushLines(lineWidthPx: Float = 2f, additiveBlend: Boolean = false) {
        GLES30.glLineWidth(lineWidthPx.coerceIn(1f, 8f))
        flushColorGeometry(GLES30.GL_LINES, additiveBlend)
    }

    fun flushPoints(additiveBlend: Boolean = true) {
        if (pointVertexCount <= 0 || pointVbo == 0 || pointProgram.programId == 0) {
            pointVertexCount = 0
            return
        }
        val floatsCount = pointVertexCount * FLOATS_PER_POINT_VERT
        pointBuffer.clear()
        pointBuffer.put(pointData, 0, floatsCount)
        pointBuffer.position(0)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
        if (additiveBlend) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        } else {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        pointProgram.use()
        val stride = FLOATS_PER_POINT_VERT * 4
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, pointVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, floatsCount * 4, pointBuffer)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, stride, 8)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, stride, 12)

        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, pointVertexCount)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDisable(GLES30.GL_BLEND)
        pointVertexCount = 0
    }

    private fun flushColorGeometry(mode: Int, additiveBlend: Boolean) {
        if (colorVertexCount <= 0 || colorVbo == 0 || colorProgram.programId == 0) {
            colorVertexCount = 0
            return
        }
        val floatsCount = colorVertexCount * FLOATS_PER_COLOR_VERT
        colorBuffer.clear()
        colorBuffer.put(colorData, 0, floatsCount)
        colorBuffer.position(0)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
        if (additiveBlend) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        } else {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        colorProgram.use()
        val stride = FLOATS_PER_COLOR_VERT * 4
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, colorVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, floatsCount * 4, colorBuffer)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, 8)

        GLES30.glDrawArrays(mode, 0, colorVertexCount)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDisable(GLES30.GL_BLEND)
        colorVertexCount = 0
    }

    fun release() {
        val ids = IntArray(2)
        var n = 0
        if (colorVbo != 0) ids[n++] = colorVbo
        if (pointVbo != 0) ids[n++] = pointVbo
        if (n > 0) GLES30.glDeleteBuffers(n, ids, 0)
        colorVbo = 0
        pointVbo = 0
        colorProgram.release()
        pointProgram.release()
    }

    fun onContextLost() {
        colorVbo = 0
        pointVbo = 0
        colorProgram.onContextLost()
        pointProgram.onContextLost()
    }
}
