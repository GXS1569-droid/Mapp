package com.auralis.audio.visualization.shader

import android.opengl.GLES30
import com.auralis.audio.domain.model.IsfPassSizeEvaluator
import com.auralis.audio.domain.model.ShaderBufferFormat
import com.auralis.audio.domain.model.ShaderFramebufferBudget
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderPassPlan
import com.auralis.audio.domain.model.ShaderPassSource
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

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
 * Shadertoy pipelines (`Buffer A..D`), ISF `PASSES` named targets (`PERSISTENT` ping-pong or
 * single-frame targets), and optional adaptive-resolution Image targets.
 *
 * Enforces explicit VRAM budgeting (`<= 64 MiB`), `GL_MAX_TEXTURE_SIZE` clamping, `RGBA16F` -> `RGBA8`
 * completeness fallback, zero per-frame allocations, and safe context-loss cleanup.
 * All methods MUST run exclusively on the OpenGL ES render thread.
 */
class ShaderPassFramebufferPool {

    private class BufferSlot(
        val slotKey: String,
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

    private val slots = LinkedHashMap<String, BufferSlot>(6)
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
        val offscreenPasses = plan.executionOrder.filter { it.isOffscreenSlot }
        val useScaledImageTarget = plan.finalTargetSlotKey == null &&
            ShaderFramebufferPolicy.shouldUseScaledImageTarget(qualityScale)

        val configKey = buildString {
            append(safeW).append('x').append(safeH)
            append('|').append((qualityScale * 100f).roundToInt())
            append('|').append(preferredFormat.name)
            append('|').append(plan.finalTargetSlotKey.orEmpty())
            for (p in offscreenPasses) {
                append('|').append(p.targetSlotKey())
                append(':').append((p.scaleFactor * 100f).roundToInt())
                append(':').append(p.widthExpr.orEmpty())
                append(':').append(p.heightExpr.orEmpty())
                append(':').append(p.preferFloatBuffer)
                append(':').append(p.isfFilter.name)
                append(':').append(p.isfWrap.name)
                append(':').append(isPingPongPass(p, plan))
            }
        }
        if (configKey == lastConfigKey && lastAllocationError == null) {
            return true
        }

        release()
        lastAllocationError = null

        probeGpuCapsIfNeeded()

        val wantsFloat = offscreenPasses.any { pass ->
            if (pass.kind == ShaderPassKind.ISF_PASS) pass.preferFloatBuffer
            else preferredFormat == ShaderBufferFormat.RGBA16F
        }
        val initialFormat = if (wantsFloat) {
            ShaderFramebufferPolicy.chooseBufferFormat(
                preferred = ShaderBufferFormat.RGBA16F,
                extensions = glExtensionsCached.orEmpty()
            )
        } else {
            ShaderBufferFormat.RGBA8
        }

        if (offscreenPasses.isNotEmpty()) {
            var allocatedOk = allocateOffscreenSlots(
                offscreenPasses = offscreenPasses,
                plan = plan,
                surfaceWidth = safeW,
                surfaceHeight = safeH,
                qualityScale = qualityScale,
                useScaledImageTarget = useScaledImageTarget,
                globalFormat = initialFormat
            )
            if (!allocatedOk && initialFormat == ShaderBufferFormat.RGBA16F) {
                releaseOffscreenSlots()
                allocatedOk = allocateOffscreenSlots(
                    offscreenPasses = offscreenPasses,
                    plan = plan,
                    surfaceWidth = safeW,
                    surfaceHeight = safeH,
                    qualityScale = qualityScale,
                    useScaledImageTarget = useScaledImageTarget,
                    globalFormat = ShaderBufferFormat.RGBA8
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

        if (useScaledImageTarget) {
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

    fun readTextureId(kind: ShaderPassKind): Int = readTextureId(kind.name)

    fun readTextureId(slotKey: String): Int {
        return slots[slotKey]?.readTexId() ?: 0
    }

    fun bufferWidth(kind: ShaderPassKind, surfaceWidth: Int): Int {
        if (kind == ShaderPassKind.IMAGE) {
            return if (imageFboId != 0) imageWidth else max(1, surfaceWidth)
        }
        return bufferWidth(kind.name, surfaceWidth)
    }

    fun bufferWidth(slotKey: String, surfaceWidth: Int): Int {
        return slots[slotKey]?.width ?: max(1, surfaceWidth)
    }

    fun bufferHeight(kind: ShaderPassKind, surfaceHeight: Int): Int {
        if (kind == ShaderPassKind.IMAGE) {
            return if (imageFboId != 0) imageHeight else max(1, surfaceHeight)
        }
        return bufferHeight(kind.name, surfaceHeight)
    }

    fun bufferHeight(slotKey: String, surfaceHeight: Int): Int {
        return slots[slotKey]?.height ?: max(1, surfaceHeight)
    }

    fun beginPassTarget(
        kind: ShaderPassKind,
        surfaceWidth: Int,
        surfaceHeight: Int,
        outSize: IntArray
    ) {
        if (kind.isOffscreenBuffer) {
            val slot = slots[kind.name]
            if (slot != null && slot.writeFboId() != 0) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, slot.writeFboId())
                GLES30.glViewport(0, 0, slot.width, slot.height)
                outSize[0] = slot.width
                outSize[1] = slot.height
                return
            }
        }
        bindImageOrDefaultScreen(kind == ShaderPassKind.IMAGE, surfaceWidth, surfaceHeight, outSize)
    }

    /**
     * Binds the render target FBO for [pass] (supports both Shadertoy buffers and named ISF targets),
     * sets its exact GL viewport, and writes `(w, h)` into [outSize] (`length >= 2`).
     */
    fun beginPassTarget(
        pass: ShaderPassSource,
        surfaceWidth: Int,
        surfaceHeight: Int,
        outSize: IntArray
    ) {
        if (pass.isOffscreenSlot) {
            val slot = slots[pass.targetSlotKey()]
            if (slot != null && slot.writeFboId() != 0) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, slot.writeFboId())
                GLES30.glViewport(0, 0, slot.width, slot.height)
                outSize[0] = slot.width
                outSize[1] = slot.height
                return
            }
        }
        bindImageOrDefaultScreen(pass.isFinalScreenPass, surfaceWidth, surfaceHeight, outSize)
    }

    private fun bindImageOrDefaultScreen(
        canUseScaledImageTarget: Boolean,
        surfaceWidth: Int,
        surfaceHeight: Int,
        outSize: IntArray
    ) {
        if (canUseScaledImageTarget && imageFboId != 0) {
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
        commitPassWrite(kind.name)
    }

    fun commitPassWrite(slotKey: String) {
        slots[slotKey]?.flip()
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

    private fun isPingPongPass(pass: ShaderPassSource, plan: ShaderPassPlan): Boolean {
        return pass.persistent ||
            pass.targetSlotKey() in plan.feedbackSlotKeys ||
            pass.kind in plan.feedbackPasses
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
        offscreenPasses: List<ShaderPassSource>,
        plan: ShaderPassPlan,
        surfaceWidth: Int,
        surfaceHeight: Int,
        qualityScale: Float,
        useScaledImageTarget: Boolean,
        globalFormat: ShaderBufferFormat
    ): Boolean {
        val offscreenBudget = if (useScaledImageTarget) {
            48L * 1024L * 1024L
        } else {
            ShaderFramebufferBudget.DEFAULT_MAX_BUDGET_BYTES
        }

        val pingPongCount = offscreenPasses.count { isPingPongPass(it, plan) }
        var highestFormat = ShaderBufferFormat.RGBA8

        for (pass in offscreenPasses) {
            val isPingPong = isPingPongPass(pass, plan)
            val passFormat = if (pass.kind == ShaderPassKind.ISF_PASS && !pass.preferFloatBuffer) {
                ShaderBufferFormat.RGBA8
            } else {
                globalFormat
            }
            if (passFormat == ShaderBufferFormat.RGBA16F) {
                highestFormat = ShaderBufferFormat.RGBA16F
            }

            val internalFormat = if (passFormat == ShaderBufferFormat.RGBA16F) GLES30.GL_RGBA16F else GLES30.GL_RGBA8
            val pixelType = if (passFormat == ShaderBufferFormat.RGBA16F) GLES30.GL_HALF_FLOAT else GLES30.GL_UNSIGNED_BYTE

            val dims = computeSlotDimensions(
                pass = pass,
                surfaceWidth = surfaceWidth,
                surfaceHeight = surfaceHeight,
                qualityScale = qualityScale,
                activeBufferCount = offscreenPasses.size,
                pingPongBufferCount = pingPongCount,
                bytesPerPixel = passFormat.bytesPerPixel,
                maxBudgetBytes = offscreenBudget
            )

            val glFilter = if (pass.isfFilter == ShaderTextureFilter.NEAREST) GLES30.GL_NEAREST else GLES30.GL_LINEAR
            val glWrap = if (pass.isfWrap == ShaderTextureWrap.REPEAT) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE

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
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, glFilter)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, glFilter)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, glWrap)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, glWrap)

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

            val key = pass.targetSlotKey()
            slots[key] = BufferSlot(
                slotKey = key,
                width = dims.width,
                height = dims.height,
                isPingPong = isPingPong,
                fboIds = fbos,
                texIds = texs,
                readIndex = 0
            )
        }

        activeFormat = highestFormat
        return true
    }

    private fun computeSlotDimensions(
        pass: ShaderPassSource,
        surfaceWidth: Int,
        surfaceHeight: Int,
        qualityScale: Float,
        activeBufferCount: Int,
        pingPongBufferCount: Int,
        bytesPerPixel: Int,
        maxBudgetBytes: Long
    ): com.auralis.audio.domain.model.ShaderPassDimensions {
        if (pass.kind == ShaderPassKind.ISF_PASS && (!pass.widthExpr.isNullOrBlank() || !pass.heightExpr.isNullOrBlank())) {
            val clampedMaxTex = max(ShaderFramebufferBudget.MIN_DIMENSION_PX, maxTextureSizeCached)
            val qScale = qualityScale.coerceIn(0.25f, 1.5f)
            val baseW = IsfPassSizeEvaluator.evaluate(pass.widthExpr, surfaceWidth, surfaceHeight, surfaceWidth)
            val baseH = IsfPassSizeEvaluator.evaluate(pass.heightExpr, surfaceWidth, surfaceHeight, surfaceHeight)
            var w = (baseW * qScale).roundToInt().coerceIn(ShaderFramebufferBudget.MIN_DIMENSION_PX, clampedMaxTex)
            var h = (baseH * qScale).roundToInt().coerceIn(ShaderFramebufferBudget.MIN_DIMENSION_PX, clampedMaxTex)
            val nonFeedbackCount = max(0, activeBufferCount - pingPongBufferCount)
            val totalSurfaces = max(1, nonFeedbackCount + pingPongBufferCount * 2)
            val rawBytes = w.toLong() * h.toLong() * bytesPerPixel.toLong() * totalSurfaces.toLong()
            var budgetScaled = false
            if (rawBytes > maxBudgetBytes && maxBudgetBytes > 0L) {
                val scaleDown = sqrt(maxBudgetBytes.toDouble() / rawBytes.toDouble()).toFloat()
                w = (w * scaleDown).roundToInt().coerceIn(ShaderFramebufferBudget.MIN_DIMENSION_PX, clampedMaxTex)
                h = (h * scaleDown).roundToInt().coerceIn(ShaderFramebufferBudget.MIN_DIMENSION_PX, clampedMaxTex)
                budgetScaled = true
            }
            return com.auralis.audio.domain.model.ShaderPassDimensions(
                width = w,
                height = h,
                estimatedMemoryBytes = w.toLong() * h.toLong() * bytesPerPixel.toLong() * totalSurfaces.toLong(),
                wasBudgetScaled = budgetScaled
            )
        }
        return ShaderFramebufferBudget.computeDimensions(
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
            qualityScale = qualityScale,
            passScale = pass.scaleFactor,
            maxTextureSize = maxTextureSizeCached,
            activeBufferCount = activeBufferCount,
            pingPongBufferCount = pingPongBufferCount,
            bytesPerPixel = bytesPerPixel,
            maxBudgetBytes = maxBudgetBytes
        )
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
