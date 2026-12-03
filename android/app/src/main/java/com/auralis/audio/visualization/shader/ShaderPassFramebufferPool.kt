package com.auralis.audio.visualization.shader

import android.opengl.GLES30
import com.auralis.audio.domain.model.ShaderBufferFormat
import com.auralis.audio.domain.model.ShaderFramebufferBudget
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderPassPlan
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Kotlin helper tracking framebuffer layout state and format capability decisions without
 * requiring an active OpenGL context in JVM unit tests.
 */
internal object ShaderFramebufferPolicy {
    fun chooseBufferFormat(
        preferred: ShaderBufferFormat,
        extensions: String
    ): ShaderBufferFormat {
        if (preferred != ShaderBufferFormat.RGBA16F) return ShaderBufferFormat.RGBA8
        val supportsFloatRender = extensions.contains("GL_EXT_color_buffer_float", ignoreCase = true) ||
            extensions.contains("GL_EXT_color_buffer_half_float", ignoreCase = true)
        return if (supportsFloatRender) ShaderBufferFormat.RGBA16F else ShaderBufferFormat.RGBA8
    }

    fun shouldUseScaledImageTarget(qualityScale: Float): Boolean {
        return abs(qualityScale - 1.0f) > 0.01f
    }
}

/**
 * Manages GLES 3.0 offscreen Framebuffer Objects (FBOs) and ping-pong textures for multipass
 * Shadertoy pipelines (`Buffer A..D`) as well as optional adaptive-resolution Image targets.
 *
 * Enforces explicit VRAM budgeting (`<= 64 MiB`), `GL_MAX_TEXTURE_SIZE` clamping, `RGBA16F` -> `RGBA8`
 * completeness fallback, zero per-frame allocations, and safe context-loss cleanup.
 * All methods MUST run exclusively on the OpenGL ES render thread.
 */
class ShaderPassFramebufferPool {

    private class BufferSlot(
        val kind: ShaderPassKind,
        val width: Int,
        val height: Int,
        val isPingPong: Boolean,
        val fboIds: IntArray,
        val texIds: IntArray,
        var readIndex: Int = 0
    ) {
        fun readTexId(): Int = texIds[readIndex]
        fun writeFboId(): Int = if (isPingPong) fboIds[1 - readIndex] else fboIds[0]
        fun flip() {
            if (isPingPong) {
                readIndex = 1 - readIndex
            }
        }
    }

    private val slots = LinkedHashMap<ShaderPassKind, BufferSlot>(4)
    private val intScratch = IntArray(4)
    private val fboScratch = IntArray(2)
    private val texScratch = IntArray(2)

    private var imageFboId: Int = 0
    private var imageTexId: Int = 0
    private var imageWidth: Int = 1
    private var imageHeight: Int = 1

    private var activeFormat: ShaderBufferFormat = ShaderBufferFormat.RGBA8
    private var lastConfigKey: String? = null
    private var maxTextureSizeCached: Int = 2048
    private var glExtensionsCached: String? = null

    var lastAllocationError: String? = null
        private set

    fun activeBufferFormat(): ShaderBufferFormat = activeFormat

    fun ensureConfigured(
        plan: ShaderPassPlan,
        surfaceWidth: Int,
        surfaceHeight: Int,
        qualityScale: Float,
        preferredFormat: ShaderBufferFormat = ShaderBufferFormat.RGBA16F
    ): Boolean {
        val safeW = max(1, surfaceWidth)
        val safeH = max(1, surfaceHeight)
        val offscreenPasses = plan.executionOrder.filter { it.kind.isOffscreenBuffer }

        val configKey = buildString {
            append(safeW).append('x').append(safeH)
            append('|').append((qualityScale * 100f).roundToInt())
            append('|').append(preferredFormat.name)
            for (p in offscreenPasses) {
                append('|').append(p.kind.name)
                append(':').append((p.scaleFactor * 100f).roundToInt())
                append(':').append(p.kind in plan.feedbackPasses)
            }
        }
        if (configKey == lastConfigKey && lastAllocationError == null) {
            return true
        }

        release()
        lastAllocationError = null

        probeGpuCapsIfNeeded()

        val initialFormat = ShaderFramebufferPolicy.chooseBufferFormat(
            preferred = preferredFormat,
            extensions = glExtensionsCached.orEmpty()
        )

        if (offscreenPasses.isNotEmpty()) {
            var allocatedOk = allocateOffscreenSlots(
                offscreenPasses = offscreenPasses,
                feedbackPasses = plan.feedbackPasses,
                surfaceWidth = safeW,
                surfaceHeight = safeH,
                qualityScale = qualityScale,
                format = initialFormat
            )
            if (!allocatedOk && initialFormat == ShaderBufferFormat.RGBA16F) {
                releaseOffscreenSlots()
                allocatedOk = allocateOffscreenSlots(
                    offscreenPasses = offscreenPasses,
                    feedbackPasses = plan.feedbackPasses,
                    surfaceWidth = safeW,
                    surfaceHeight = safeH,
                    qualityScale = qualityScale,
                    format = ShaderBufferFormat.RGBA8
                )
            }
            if (!allocatedOk) {
                releaseOffscreenSlots()
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                lastAllocationError = "Failed to allocate offscreen multipass framebuffers."
                return false
            }
        } else {
            activeFormat = ShaderBufferFormat.RGBA8
        }

        if (ShaderFramebufferPolicy.shouldUseScaledImageTarget(qualityScale)) {
            allocateScaledImageTarget(safeW, safeH, qualityScale)
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        lastConfigKey = configKey
        return true
    }

    fun clearAllBuffers() {
        for (slot in slots.values) {
            val count = if (slot.isPingPong) 2 else 1
            for (i in 0 until count) {
                if (slot.fboIds[i] != 0) {
                    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, slot.fboIds[i])
                    GLES30.glViewport(0, 0, slot.width, slot.height)
                    GLES30.glClearColor(0f, 0f, 0f, 0f)
                    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
                }
            }
            slot.readIndex = 0
        }
        if (imageFboId != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, imageFboId)
            GLES30.glViewport(0, 0, imageWidth, imageHeight)
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun readTextureId(kind: ShaderPassKind): Int {
        return slots[kind]?.readTexId() ?: 0
    }

    fun bufferWidth(kind: ShaderPassKind, surfaceWidth: Int): Int {
        if (kind == ShaderPassKind.IMAGE) {
            return if (imageFboId != 0) imageWidth else max(1, surfaceWidth)
        }
        return slots[kind]?.width ?: max(1, surfaceWidth)
    }

    fun bufferHeight(kind: ShaderPassKind, surfaceHeight: Int): Int {
        if (kind == ShaderPassKind.IMAGE) {
            return if (imageFboId != 0) imageHeight else max(1, surfaceHeight)
        }
        return slots[kind]?.height ?: max(1, surfaceHeight)
    }

    /**
     * Binds the render target FBO for [kind], sets its exact GL viewport, and writes `(w, h)` into
     * [outSize] (`length >= 2`).
     */
    fun beginPassTarget(
        kind: ShaderPassKind,
        surfaceWidth: Int,
        surfaceHeight: Int,
        outSize: IntArray
    ) {
        if (kind.isOffscreenBuffer) {
            val slot = slots[kind]
            if (slot != null && slot.writeFboId() != 0) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, slot.writeFboId())
                GLES30.glViewport(0, 0, slot.width, slot.height)
                outSize[0] = slot.width
                outSize[1] = slot.height
                return
            }
        }
        if (kind == ShaderPassKind.IMAGE && imageFboId != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, imageFboId)
            GLES30.glViewport(0, 0, imageWidth, imageHeight)
            outSize[0] = imageWidth
            outSize[1] = imageHeight
            return
        }
        val safeW = max(1, surfaceWidth)
        val safeH = max(1, surfaceHeight)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, safeW, safeH)
        outSize[0] = safeW
        outSize[1] = safeH
    }

    fun commitPassWrite(kind: ShaderPassKind) {
        slots[kind]?.flip()
    }

    fun presentImageToScreenIfScaled(surfaceWidth: Int, surfaceHeight: Int) {
        if (imageFboId == 0) return
        val safeW = max(1, surfaceWidth)
        val safeH = max(1, surfaceHeight)
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, imageFboId)
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
        GLES30.glBlitFramebuffer(
            0, 0, imageWidth, imageHeight,
            0, 0, safeW, safeH,
            GLES30.GL_COLOR_BUFFER_BIT,
            GLES30.GL_LINEAR
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun release() {
        releaseOffscreenSlots()
        releaseScaledImageTarget()
        lastConfigKey = null
        lastAllocationError = null
        activeFormat = ShaderBufferFormat.RGBA8
    }

    fun onContextLost() {
        slots.clear()
        imageFboId = 0
        imageTexId = 0
        imageWidth = 1
        imageHeight = 1
        lastConfigKey = null
        lastAllocationError = null
        glExtensionsCached = null
    }

    private fun probeGpuCapsIfNeeded() {
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, intScratch, 0)
        if (intScratch[0] >= 64) {
            maxTextureSizeCached = intScratch[0]
        }
        if (glExtensionsCached == null) {
            glExtensionsCached = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty()
        }
    }

    private fun allocateOffscreenSlots(
        offscreenPasses: List<com.auralis.audio.domain.model.ShaderPassSource>,
        feedbackPasses: Set<ShaderPassKind>,
        surfaceWidth: Int,
        surfaceHeight: Int,
        qualityScale: Float,
        format: ShaderBufferFormat
    ): Boolean {
        val internalFormat = if (format == ShaderBufferFormat.RGBA16F) GLES30.GL_RGBA16F else GLES30.GL_RGBA8
        val pixelType = if (format == ShaderBufferFormat.RGBA16F) GLES30.GL_HALF_FLOAT else GLES30.GL_UNSIGNED_BYTE

        // Reserve up to 16 MiB if a scaled image target is also active, keeping total FBO footprint <= 64 MiB
        val offscreenBudget = if (ShaderFramebufferPolicy.shouldUseScaledImageTarget(qualityScale)) {
            48L * 1024L * 1024L
        } else {
            ShaderFramebufferBudget.DEFAULT_MAX_BUDGET_BYTES
        }

        for (pass in offscreenPasses) {
            val isPingPong = pass.kind in feedbackPasses
            val dims = ShaderFramebufferBudget.computeDimensions(
                surfaceWidth = surfaceWidth,
                surfaceHeight = surfaceHeight,
                qualityScale = qualityScale,
                passScale = pass.scaleFactor,
                maxTextureSize = maxTextureSizeCached,
                activeBufferCount = offscreenPasses.size,
                pingPongBufferCount = feedbackPasses.size,
                bytesPerPixel = format.bytesPerPixel,
                maxBudgetBytes = offscreenBudget
            )

            val surfaceCount = if (isPingPong) 2 else 1
            val fbos = IntArray(2)
            val texs = IntArray(2)
            GLES30.glGenFramebuffers(surfaceCount, fboScratch, 0)
            GLES30.glGenTextures(surfaceCount, texScratch, 0)

            for (i in 0 until surfaceCount) {
                fbos[i] = fboScratch[i]
                texs[i] = texScratch[i]
                if (fbos[i] == 0 || texs[i] == 0) {
                    deletePairArrays(surfaceCount, fbos, texs)
                    return false
                }

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texs[i])
                GLES30.glTexImage2D(
                    GLES30.GL_TEXTURE_2D,
                    0,
                    internalFormat,
                    dims.width,
                    dims.height,
                    0,
                    GLES30.GL_RGBA,
                    pixelType,
                    null
                )
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[i])
                GLES30.glFramebufferTexture2D(
                    GLES30.GL_FRAMEBUFFER,
                    GLES30.GL_COLOR_ATTACHMENT0,
                    GLES30.GL_TEXTURE_2D,
                    texs[i],
                    0
                )
                val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
                if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                    deletePairArrays(surfaceCount, fbos, texs)
                    return false
                }

                GLES30.glViewport(0, 0, dims.width, dims.height)
                GLES30.glClearColor(0f, 0f, 0f, 0f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            }

            slots[pass.kind] = BufferSlot(
                kind = pass.kind,
                width = dims.width,
                height = dims.height,
                isPingPong = isPingPong,
                fboIds = fbos,
                texIds = texs,
                readIndex = 0
            )
        }

        activeFormat = format
        return true
    }

    private fun allocateScaledImageTarget(
        surfaceWidth: Int,
        surfaceHeight: Int,
        qualityScale: Float
    ) {
        val dims = ShaderFramebufferBudget.computeDimensions(
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
            qualityScale = qualityScale,
            passScale = 1.0f,
            maxTextureSize = maxTextureSizeCached,
            activeBufferCount = 1,
            pingPongBufferCount = 0,
            bytesPerPixel = ShaderBufferFormat.RGBA8.bytesPerPixel,
            maxBudgetBytes = 16L * 1024L * 1024L
        )

        GLES30.glGenFramebuffers(1, fboScratch, 0)
        GLES30.glGenTextures(1, texScratch, 0)
        val fbo = fboScratch[0]
        val tex = texScratch[0]
        if (fbo == 0 || tex == 0) {
            if (fbo != 0) GLES30.glDeleteFramebuffers(1, fboScratch, 0)
            if (tex != 0) GLES30.glDeleteTextures(1, texScratch, 0)
            return
        }

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            dims.width,
            dims.height,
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
        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glDeleteFramebuffers(1, fboScratch, 0)
            GLES30.glDeleteTextures(1, texScratch, 0)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            return
        }

        GLES30.glViewport(0, 0, dims.width, dims.height)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        imageFboId = fbo
        imageTexId = tex
        imageWidth = dims.width
        imageHeight = dims.height
    }

    private fun releaseOffscreenSlots() {
        for (slot in slots.values) {
            val count = if (slot.isPingPong) 2 else 1
            deletePairArrays(count, slot.fboIds, slot.texIds)
        }
        slots.clear()
    }

    private fun releaseScaledImageTarget() {
        if (imageFboId != 0) {
            fboScratch[0] = imageFboId
            GLES30.glDeleteFramebuffers(1, fboScratch, 0)
            imageFboId = 0
        }
        if (imageTexId != 0) {
            texScratch[0] = imageTexId
            GLES30.glDeleteTextures(1, texScratch, 0)
            imageTexId = 0
        }
        imageWidth = 1
        imageHeight = 1
    }

    private fun deletePairArrays(count: Int, fbos: IntArray, texs: IntArray) {
        var fboCount = 0
        var texCount = 0
        for (i in 0 until count) {
            if (fbos[i] != 0) {
                fboScratch[fboCount++] = fbos[i]
                fbos[i] = 0
            }
            if (texs[i] != 0) {
                texScratch[texCount++] = texs[i]
                texs[i] = 0
            }
        }
        if (fboCount > 0) GLES30.glDeleteFramebuffers(fboCount, fboScratch, 0)
        if (texCount > 0) GLES30.glDeleteTextures(texCount, texScratch, 0)
    }
}
