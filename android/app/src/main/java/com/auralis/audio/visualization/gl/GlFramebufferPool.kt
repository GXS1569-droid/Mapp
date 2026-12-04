package com.auralis.audio.visualization.gl

import android.opengl.GLES30
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Ping-pong offscreen framebuffer pool supporting motion trails, glow accumulation,
 * feedback decay, and quality-scaled resolution rendering with RGBA16F -> RGBA8 fallback.
 */
class GlFramebufferPool {
    private val fboIds = IntArray(2)
    private val texIds = IntArray(2)

    var width: Int = 0
        private set
    var height: Int = 0
        private set
    var isReady: Boolean = false
        private set

    private var readIdx: Int = 0
    private var maxTextureSize: Int = 2048

    fun ensureSize(surfaceWidth: Int, surfaceHeight: Int, qualityScale: Float) {
        val maxTexArr = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexArr, 0)
        if (maxTexArr[0] > 0) {
            maxTextureSize = max(512, maxTexArr[0])
        }

        val clampedScale = qualityScale.coerceIn(0.4f, 1.35f)
        val rawW = (surfaceWidth.coerceAtLeast(1) * clampedScale).roundToInt().coerceAtLeast(64)
        val rawH = (surfaceHeight.coerceAtLeast(1) * clampedScale).roundToInt().coerceAtLeast(64)
        val maxDim = min(maxTextureSize, 2048).toFloat()
        val capScale = if (max(rawW, rawH) > maxDim) maxDim / max(rawW, rawH).toFloat() else 1f
        val targetW = (rawW * capScale).roundToInt().coerceAtLeast(64)
        val targetH = (rawH * capScale).roundToInt().coerceAtLeast(64)

        if (isReady && targetW == width && targetH == height) return

        release()
        width = targetW
        height = targetH

        // Try RGBA16F first for smooth HDR trail fade, fall back to RGBA8 if unsupported
        if (!allocatePair(GLES30.GL_RGBA16F, GLES30.GL_HALF_FLOAT)) {
            release()
            if (!allocatePair(GLES30.GL_RGBA8, GLES30.GL_UNSIGNED_BYTE)) {
                release()
                isReady = false
                return
            }
        }

        isReady = true
        clearAll()
    }

    private fun allocatePair(internalFormat: Int, pixelType: Int): Boolean {
        GLES30.glGenFramebuffers(2, fboIds, 0)
        GLES30.glGenTextures(2, texIds, 0)

        for (i in 0..1) {
            if (fboIds[i] == 0 || texIds[i] == 0) return false
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texIds[i])
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                internalFormat,
                width,
                height,
                0,
                GLES30.GL_RGBA,
                pixelType,
                null
            )
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIds[i])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D,
                texIds[i],
                0
            )
            val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
                return false
            }
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        readIdx = 0
        return true
    }

    fun readTextureId(): Int = if (isReady) texIds[readIdx] else 0

    fun writeFboId(): Int = if (isReady) fboIds[1 - readIdx] else 0

    fun beginWrite() {
        if (!isReady) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, writeFboId())
        GLES30.glViewport(0, 0, width, height)
    }

    fun commitFlip() {
        if (!isReady) return
        readIdx = 1 - readIdx
    }

    fun clearAll() {
        if (fboIds[0] == 0 && fboIds[1] == 0) return
        for (i in 0..1) {
            if (fboIds[i] != 0) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIds[i])
                GLES30.glClearColor(0f, 0f, 0f, 0f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            }
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        readIdx = 0
    }

    fun release() {
        if (fboIds[0] != 0 || fboIds[1] != 0) {
            GLES30.glDeleteFramebuffers(2, fboIds, 0)
            fboIds.fill(0)
        }
        if (texIds[0] != 0 || texIds[1] != 0) {
            GLES30.glDeleteTextures(2, texIds, 0)
            texIds.fill(0)
        }
        isReady = false
        width = 0
        height = 0
    }

    fun onContextLost() {
        fboIds.fill(0)
        texIds.fill(0)
        isReady = false
        width = 0
        height = 0
    }
}
