package com.auralis.audio.visualization.shader

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.auralis.audio.domain.model.IsfInputType
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.ShaderBufferFormat
import com.auralis.audio.domain.model.ShaderChannelBinding
import com.auralis.audio.domain.model.ShaderChannelInputKind
import com.auralis.audio.domain.model.ShaderCompilationState
import com.auralis.audio.domain.model.ShaderCompilationStatus
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderRenderTelemetry
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap
import com.auralis.audio.domain.model.ShaderUniformSnapshot
import com.auralis.audio.domain.model.VisualizerQuality
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Calendar
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Kotlin state helper for timing, frame counting, and Shadertoy mouse coordinates so
 * renderer lifecycle and uniform math can be verified on JVM without an EGL context.
 */
internal class ShaderRendererClockState {
    var elapsedTimeSec: Float = 0f
        private set
    var frameCount: Int = 0
        private set
    var lastFrameNs: Long = 0L
        private set
    var fpsWindowStartNs: Long = 0L
        private set
    var fpsCounter: Int = 0
        private set
    var measuredFps: Int = 0
        private set

    var mouseX: Float = 0f
        private set
    var mouseY: Float = 0f
        private set
    var mouseClickX: Float = 0f
        private set
    var mouseClickY: Float = 0f
    private var wasPressed: Boolean = false

    fun resetTiming(nowNs: Long) {
        lastFrameNs = nowNs
        fpsWindowStartNs = nowNs
        fpsCounter = 0
    }

    fun resetTimeAndFrames(nowNs: Long) {
        elapsedTimeSec = 0f
        frameCount = 0
        resetTiming(nowNs)
    }

    fun stepFrame(nowNs: Long, active: Boolean): Float {
        val dtSec = if (lastFrameNs > 0L && nowNs >= lastFrameNs) {
            ((nowNs - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.0005f, 0.10f)
        } else {
            1f / 60f
        }
        lastFrameNs = nowNs

        fpsCounter++
        val windowNs = nowNs - fpsWindowStartNs
        if (windowNs >= 1_000_000_000L) {
            measuredFps = ((fpsCounter * 1_000_000_000.0) / windowNs.toDouble()).roundToInt()
            fpsCounter = 0
            fpsWindowStartNs = nowNs
        }

        if (active) {
            elapsedTimeSec += dtSec
            frameCount++
        }
        return dtSec
    }

    fun updateTouch(
        normalizedX: Float,
        normalizedY: Float,
        isPressed: Boolean,
        viewportWidth: Float,
        viewportHeight: Float
    ) {
        val coords = ShaderUniformSnapshot.computeShadertoyMouse(
            normalizedX = normalizedX,
            normalizedY = normalizedY,
            isPressed = isPressed,
            wasPressed = wasPressed,
            lastClickX = mouseClickX,
            lastClickY = mouseClickY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight
        )
        mouseX = coords[0]
        mouseY = coords[1]
        mouseClickX = coords[2]
        mouseClickY = coords[3]
        wasPressed = isPressed
    }
}

/**
 * Shared Android OpenGL ES 3.0 multipass renderer powering both Shadertoy-compatible GLSL and
 * Interactive Shader Format (ISF v2) pipelines.
 * Coordinates [AudioAnalysisSource], [AudioTextureBridge], [UserImageTextureLoader],
 * [ShaderProgramManager], and [ShaderPassFramebufferPool] with zero per-frame heap allocations.
 */
class ShaderSurfaceRenderer(
    private val audioAnalysisSource: AudioAnalysisSource,
    private val programManager: ShaderProgramManager = ShaderProgramManager(),
    private val audioTextureBridge: AudioTextureBridge = AudioTextureBridge(),
    initialShader: ShaderDefinition = BuiltInTestShaders.defaultTestShader(),
    private val fboPool: ShaderPassFramebufferPool = ShaderPassFramebufferPool(),
    private val onTelemetryUpdate: (ShaderRenderTelemetry) -> Unit = {},
    private val onCompilationStatusChanged: (ShaderCompilationStatus) -> Unit = {},
    private val onEngineError: (String?) -> Unit = {},
    private val userImageTextureLoader: UserImageTextureLoader = UserImageTextureLoader()
) : GLSurfaceView.Renderer {

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var targetFps: Int = 60

    @Volatile
    var quality: VisualizerQuality = VisualizerQuality.HIGH

    @Volatile
    var brightness: Float = 1.0f

    @Volatile
    var audioSensitivity: Float = 1.0f

    @Volatile
    var beatSensitivity: Float = 1.0f

    private val shaderLock = Any()

    @Volatile
    private var requestedShader: ShaderDefinition = initialShader

    @Volatile
    private var compileDirty: Boolean = true

    @Volatile
    private var isfInputValuesSnapshot: Map<String, IsfInputValue> = emptyMap()
    private val lastConsumedEventCounts = HashMap<String, Long>(8)

    private var activePlan: CompiledMultipassPlan? = null
    private var lastValidFallbackPlan: CompiledMultipassPlan? = null
    private var lastCompiledShaderKey: String? = null

    private var surfaceWidth: Int = 1
    private var surfaceHeight: Int = 1
    private var quadVbo: Int = 0

    private val quadVerticesBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(4 * 4 * 4)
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
            position(0)
        }

    // Pre-allocated scratch buffers so onDrawFrame performs zero allocations
    private val clockState = ShaderRendererClockState()
    private val audioSnapshot = AudioAnalysisSnapshot()
    private val passTargetSize = IntArray(2)
    private val imageSizeScratch = FloatArray(2)
    private val quadVboScratch = IntArray(1)
    private val channelBindingsScratch = arrayOfNulls<ShaderChannelBinding>(4)
    private val channelTime = floatArrayOf(0f, 0f, 0f, 0f)
    private val channelResolution = FloatArray(12)
    private val calendar: Calendar = Calendar.getInstance()
    private var dateYear: Float = 2026f
    private var dateMonth: Float = 0f
    private var dateDay: Float = 1f
    private var dateSeconds: Float = 0f
    private var lastTelemetryDispatchMs: Long = 0L
    private var fboFailureReported: Boolean = false

    fun setShader(definition: ShaderDefinition) {
        synchronized(shaderLock) {
            if (requestedShader.programCacheKey() != definition.programCacheKey()) {
                requestedShader = definition
                compileDirty = true
            }
        }
    }

    fun setIsfInputValues(values: Map<String, IsfInputValue>) {
        isfInputValuesSnapshot = HashMap(values)
    }

    fun currentShader(): ShaderDefinition = requestedShader

    fun setTouch(normalizedX: Float, normalizedY: Float, isPressed: Boolean) {
        clockState.updateTouch(
            normalizedX = normalizedX,
            normalizedY = normalizedY,
            isPressed = isPressed,
            viewportWidth = surfaceWidth.toFloat(),
            viewportHeight = surfaceHeight.toFloat()
        )
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        onSurfaceCreatedInternal(1, 1)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        onSurfaceChangedInternal(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        onDrawFrameInternal()
    }

    fun onSurfaceCreatedInternal(widthPx: Int, heightPx: Int) {
        // EGL context may have been lost and recreated; discard stale GL handles safely
        onContextLost()
        surfaceWidth = max(1, widthPx)
        surfaceHeight = max(1, heightPx)

        createQuadBuffer()
        audioTextureBridge.ensureInitialized()
        clockState.resetTiming(System.nanoTime())
        compileDirty = true
        compileRequestedShaderIfNeeded()
    }

    fun onSurfaceChangedInternal(widthPx: Int, heightPx: Int) {
        surfaceWidth = max(1, widthPx)
        surfaceHeight = max(1, heightPx)
    }

    fun onDrawFrameInternal() {
        val frameStartNs = System.nanoTime()
        val isEnabled = enabled
        val dtSec = clockState.stepFrame(frameStartNs, active = isEnabled)

        if (surfaceWidth <= 0 || surfaceHeight <= 0) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glClearColor(0.01f, 0.015f, 0.025f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        if (compileDirty) {
            compileRequestedShaderIfNeeded()
        }

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        if (!isEnabled) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            GLES30.glClearColor(0.01f, 0.015f, 0.025f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            dispatchTelemetry(force = true, inactive = true, plan = activePlan ?: lastValidFallbackPlan)
            return
        }

        val planToDraw = activePlan ?: lastValidFallbackPlan
        if (planToDraw == null || quadVbo == 0) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            GLES30.glClearColor(0.01f, 0.015f, 0.025f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            dispatchTelemetry(force = false, inactive = false, plan = null)
            paceFrameRate(frameStartNs)
            return
        }

        val fboReady = fboPool.ensureConfigured(
            plan = planToDraw.plan,
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
            qualityScale = quality.renderScale,
            preferredFormat = ShaderBufferFormat.RGBA16F
        )
        if (!fboReady) {
            if (!fboFailureReported) {
                fboFailureReported = true
                onEngineError(fboPool.lastAllocationError ?: "Multipass framebuffer allocation failed.")
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            GLES30.glClearColor(0.01f, 0.015f, 0.025f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            paceFrameRate(frameStartNs)
            return
        }
        fboFailureReported = false

        audioAnalysisSource.sampleFrame(
            audioSensitivity = audioSensitivity.coerceIn(0.2f, 2.5f),
            beatSensitivity = beatSensitivity.coerceIn(0.2f, 2.5f),
            outSnapshot = audioSnapshot
        )
        audioTextureBridge.upload(audioSnapshot)
        refreshDateSnapshot()

        val executionOrder = planToDraw.plan.executionOrder
        for (passIdx in executionOrder.indices) {
            val pass = executionOrder[passIdx]
            val program = planToDraw.orderedPassPrograms.getOrNull(passIdx)
                ?: planToDraw.passPrograms[pass.kind]
                ?: continue
            val u = program.uniforms

            fboPool.beginPassTarget(
                pass = pass,
                surfaceWidth = surfaceWidth,
                surfaceHeight = surfaceHeight,
                outSize = passTargetSize
            )
            val passW = passTargetSize[0].toFloat()
            val passH = passTargetSize[1].toFloat()

            GLES30.glUseProgram(program.programId)

            val boundUnitCount = if (pass.kind == ShaderPassKind.ISF_PASS) {
                bindIsfPassUniformsAndTextures(
                    u = u,
                    passIndex = pass.passIndex,
                    passWidth = passW,
                    passHeight = passH,
                    dtSec = dtSec,
                    isLastPass = passIdx == executionOrder.lastIndex
                )
            } else {
                bindPassChannels(pass.channels, u)
                bindUniforms(u, passW, passH, dtSec)
                4
            }

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
            GLES30.glEnableVertexAttribArray(u.posAttrLoc)
            GLES30.glVertexAttribPointer(u.posAttrLoc, 2, GLES30.GL_FLOAT, false, 16, 0)
            if (u.uvAttrLoc >= 0) {
                GLES30.glEnableVertexAttribArray(u.uvAttrLoc)
                GLES30.glVertexAttribPointer(u.uvAttrLoc, 2, GLES30.GL_FLOAT, false, 16, 8)
            }

            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

            GLES30.glDisableVertexAttribArray(u.posAttrLoc)
            if (u.uvAttrLoc >= 0) {
                GLES30.glDisableVertexAttribArray(u.uvAttrLoc)
            }
            audioTextureBridge.unbindAll(boundUnitCount)

            if (pass.isOffscreenSlot) {
                fboPool.commitPassWrite(pass.targetSlotKey())
            }
        }

        val finalOffscreenSlot = planToDraw.plan.finalTargetSlotKey
        if (finalOffscreenSlot != null) {
            presentOffscreenTargetToScreen(finalOffscreenSlot)
        } else {
            fboPool.presentImageToScreenIfScaled(surfaceWidth, surfaceHeight)
        }

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glUseProgram(0)

        dispatchTelemetry(force = false, inactive = false, plan = planToDraw)
        paceFrameRate(frameStartNs)
    }

    fun onSurfaceDestroyedInternal() {
        releaseGlResources()
    }

    fun releaseGlResources() {
        if (quadVbo != 0) {
            quadVboScratch[0] = quadVbo
            GLES30.glDeleteBuffers(1, quadVboScratch, 0)
            quadVbo = 0
        }
        fboPool.release()
        audioTextureBridge.release()
        userImageTextureLoader.release()
        programManager.releaseAll()
        activePlan = null
        lastValidFallbackPlan = null
        lastCompiledShaderKey = null
    }

    private fun onContextLost() {
        quadVbo = 0
        fboPool.onContextLost()
        audioTextureBridge.onContextLost()
        userImageTextureLoader.onContextLost()
        programManager.onContextLost()
        activePlan = null
        lastValidFallbackPlan = null
        lastCompiledShaderKey = null
        fboFailureReported = false
    }

    private fun compileRequestedShaderIfNeeded() {
        val target = synchronized(shaderLock) {
            compileDirty = false
            requestedShader
        }

        onCompilationStatusChanged(
            ShaderCompilationStatus(
                state = ShaderCompilationState.COMPILING,
                shaderId = target.metadata.id,
                programKey = target.programCacheKey(),
                summary = "Compiling ${target.metadata.name}..."
            )
        )

        val result = programManager.getOrCompileMultipass(target)
        onCompilationStatusChanged(result.status)

        val compiled = result.compiledPlan
        if (compiled != null) {
            val isNewShader = compiled.programKey != lastCompiledShaderKey
            if (isNewShader) {
                clockState.resetTimeAndFrames(System.nanoTime())
                lastConsumedEventCounts.clear()
            }
            val fboConfigured = fboPool.ensureConfigured(
                plan = compiled.plan,
                surfaceWidth = surfaceWidth,
                surfaceHeight = surfaceHeight,
                qualityScale = quality.renderScale,
                preferredFormat = ShaderBufferFormat.RGBA16F
            )
            if (fboConfigured && isNewShader) {
                fboPool.clearAllBuffers()
            }

            activePlan = compiled
            lastValidFallbackPlan = compiled
            lastCompiledShaderKey = compiled.programKey
            fboFailureReported = false
            onEngineError(null)
        } else {
            val primaryDiag = result.status.diagnostics.firstOrNull { it.isError }
                ?: result.status.diagnostics.firstOrNull()
            val passSuffix = primaryDiag?.passKind?.let { " [${it.displayName}]" }.orEmpty()
            val lineSuffix = primaryDiag?.lineNumber?.let { " (line $it)" }.orEmpty()
            val errMsg = "Shader '${target.metadata.name}' failed$passSuffix$lineSuffix: ${result.status.summary}"
            onEngineError(errMsg)

            if (lastValidFallbackPlan == null) {
                val fallbackDef = if (target.metadata.format == ShaderFormat.ISF_GLSL &&
                    target.metadata.id != BuiltInIsfShaders.DEFAULT_ISF_SHADER_ID
                ) {
                    BuiltInIsfShaders.pulseGridIsfShader()
                } else if (target.metadata.id != BuiltInTestShaders.DEFAULT_TEST_SHADER_ID) {
                    BuiltInTestShaders.defaultTestShader()
                } else {
                    null
                }
                if (fallbackDef != null) {
                    val fallbackRes = programManager.getOrCompileMultipass(fallbackDef)
                    if (fallbackRes.compiledPlan != null) {
                        lastValidFallbackPlan = fallbackRes.compiledPlan
                    }
                }
            }
            activePlan = null
        }
    }

    private fun bindIsfPassUniformsAndTextures(
        u: ShaderUniformLocations,
        passIndex: Int,
        passWidth: Float,
        passHeight: Float,
        dtSec: Float,
        isLastPass: Boolean
    ): Int {
        var nextUnit = 0
        val t = clockState.elapsedTimeSec

        if (u.passIndexLoc >= 0) GLES30.glUniform1i(u.passIndexLoc, passIndex)
        if (u.renderSizeLoc >= 0) GLES30.glUniform2f(u.renderSizeLoc, passWidth, passHeight)
        if (u.isfTimeLoc >= 0) GLES30.glUniform1f(u.isfTimeLoc, t)
        if (u.isfTimeDeltaLoc >= 0) GLES30.glUniform1f(u.isfTimeDeltaLoc, dtSec)
        if (u.isfDateLoc >= 0) GLES30.glUniform4f(u.isfDateLoc, dateYear, dateMonth, dateDay, dateSeconds)
        if (u.isfFrameIndexLoc >= 0) GLES30.glUniform1i(u.isfFrameIndexLoc, clockState.frameCount)

        bindAuralisAudioUniforms(u)

        if (u.uAuralisAudioLoc >= 0 && nextUnit < 16) {
            audioTextureBridge.bindAudioTexture(nextUnit, ShaderTextureFilter.LINEAR, ShaderTextureWrap.CLAMP)
            GLES30.glUniform1i(u.uAuralisAudioLoc, nextUnit)
            nextUnit++
        }

        val inputs = u.isfInputUniforms
        val inputValues = isfInputValuesSnapshot
        for (i in inputs.indices) {
            val bound = inputs[i]
            val def = bound.definition
            val value = inputValues[def.name] ?: def.defaultValue()
            when (def.type) {
                IsfInputType.FLOAT -> {
                    val f = (value as? IsfInputValue.FloatValue)?.value ?: def.defaultFloat
                    if (bound.uniformLoc >= 0) {
                        GLES30.glUniform1f(bound.uniformLoc, f.coerceIn(def.minFloat, def.maxFloat))
                    }
                }
                IsfInputType.LONG -> {
                    val l = (value as? IsfInputValue.LongValue)?.value ?: def.defaultLong
                    if (bound.uniformLoc >= 0) {
                        GLES30.glUniform1i(bound.uniformLoc, l)
                    }
                }
                IsfInputType.BOOL -> {
                    val b = (value as? IsfInputValue.BoolValue)?.value ?: def.defaultBool
                    if (bound.uniformLoc >= 0) {
                        GLES30.glUniform1i(bound.uniformLoc, if (b) 1 else 0)
                    }
                }
                IsfInputType.POINT_2D -> {
                    val pt = value as? IsfInputValue.Point2DValue
                    val px = (pt?.x ?: def.defaultPointX).coerceIn(def.minPointX, def.maxPointX)
                    val py = (pt?.y ?: def.defaultPointY).coerceIn(def.minPointY, def.maxPointY)
                    if (bound.uniformLoc >= 0) {
                        GLES30.glUniform2f(bound.uniformLoc, px, py)
                    }
                }
                IsfInputType.COLOR -> {
                    val col = value as? IsfInputValue.ColorValue
                    val r = (col?.r ?: def.defaultColorR).coerceIn(0f, 1f)
                    val g = (col?.g ?: def.defaultColorG).coerceIn(0f, 1f)
                    val b = (col?.b ?: def.defaultColorB).coerceIn(0f, 1f)
                    val a = (col?.a ?: def.defaultColorA).coerceIn(0f, 1f)
                    if (bound.uniformLoc >= 0) {
                        GLES30.glUniform4f(bound.uniformLoc, r, g, b, a)
                    }
                }
                IsfInputType.EVENT -> {
                    val triggerCount = (value as? IsfInputValue.EventValue)?.triggerCount ?: 0L
                    val lastConsumed = lastConsumedEventCounts[def.name] ?: 0L
                    val activePulse = triggerCount > lastConsumed
                    if (bound.uniformLoc >= 0) {
                        GLES30.glUniform1i(bound.uniformLoc, if (activePulse) 1 else 0)
                    }
                    if (isLastPass && triggerCount != lastConsumed) {
                        lastConsumedEventCounts[def.name] = triggerCount
                    }
                }
                IsfInputType.IMAGE -> {
                    if (nextUnit < 16) {
                        val imgUri = (value as? IsfInputValue.ImageValue)?.uriString
                        userImageTextureLoader.bindImageTexture(
                            uriString = imgUri,
                            textureUnitIndex = nextUnit,
                            filter = ShaderTextureFilter.LINEAR,
                            wrap = ShaderTextureWrap.CLAMP,
                            audioTextureBridge = audioTextureBridge,
                            outSize = imageSizeScratch
                        )
                        if (bound.uniformLoc >= 0) GLES30.glUniform1i(bound.uniformLoc, nextUnit)
                        val iw = imageSizeScratch[0]
                        val ih = imageSizeScratch[1]
                        if (bound.imgSizeLoc >= 0) GLES30.glUniform2f(bound.imgSizeLoc, iw, ih)
                        if (bound.imgRectLoc >= 0) GLES30.glUniform4f(bound.imgRectLoc, 0f, 0f, iw, ih)
                        if (bound.flipLoc >= 0) GLES30.glUniform1i(bound.flipLoc, 0)
                        nextUnit++
                    }
                }
            }
        }

        val targets = u.isfTargetUniforms
        for (i in targets.indices) {
            if (nextUnit >= 16) break
            val target = targets[i]
            val texId = fboPool.readTextureId(target.slotKey)
            if (texId != 0) {
                audioTextureBridge.bindExternalTexture(nextUnit, texId, target.filter, target.wrap)
                val tw = fboPool.bufferWidth(target.slotKey, surfaceWidth).toFloat()
                val th = fboPool.bufferHeight(target.slotKey, surfaceHeight).toFloat()
                if (target.samplerLoc >= 0) GLES30.glUniform1i(target.samplerLoc, nextUnit)
                if (target.imgSizeLoc >= 0) GLES30.glUniform2f(target.imgSizeLoc, tw, th)
                if (target.imgRectLoc >= 0) GLES30.glUniform4f(target.imgRectLoc, 0f, 0f, tw, th)
                if (target.flipLoc >= 0) GLES30.glUniform1i(target.flipLoc, 0)
            } else {
                audioTextureBridge.bindFallbackTexture(nextUnit)
                if (target.samplerLoc >= 0) GLES30.glUniform1i(target.samplerLoc, nextUnit)
                if (target.imgSizeLoc >= 0) GLES30.glUniform2f(target.imgSizeLoc, 1f, 1f)
                if (target.imgRectLoc >= 0) GLES30.glUniform4f(target.imgRectLoc, 0f, 0f, 1f, 1f)
                if (target.flipLoc >= 0) GLES30.glUniform1i(target.flipLoc, 0)
            }
            nextUnit++
        }

        return nextUnit
    }

    private fun presentOffscreenTargetToScreen(slotKey: String) {
        val texId = fboPool.readTextureId(slotKey)
        val blit = programManager.getOrCreateBlitProgram() ?: return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        if (texId == 0) {
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        GLES30.glUseProgram(blit.programId)
        audioTextureBridge.bindExternalTexture(0, texId, ShaderTextureFilter.LINEAR, ShaderTextureWrap.CLAMP)
        if (blit.texLoc >= 0) GLES30.glUniform1i(blit.texLoc, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(blit.posAttrLoc)
        GLES30.glVertexAttribPointer(blit.posAttrLoc, 2, GLES30.GL_FLOAT, false, 16, 0)
        if (blit.uvAttrLoc >= 0) {
            GLES30.glEnableVertexAttribArray(blit.uvAttrLoc)
            GLES30.glVertexAttribPointer(blit.uvAttrLoc, 2, GLES30.GL_FLOAT, false, 16, 8)
        }
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(blit.posAttrLoc)
        if (blit.uvAttrLoc >= 0) {
            GLES30.glDisableVertexAttribArray(blit.uvAttrLoc)
        }
        audioTextureBridge.unbindAll(1)
    }

    private fun bindPassChannels(
        channels: List<ShaderChannelBinding>,
        u: ShaderUniformLocations
    ) {
        for (i in 0 until 4) {
            channelBindingsScratch[i] = null
        }
        for (i in channels.indices) {
            val binding = channels[i]
            if (binding.index in 0..3) {
                channelBindingsScratch[binding.index] = binding
            }
        }

        for (ch in 0 until 4) {
            val binding = channelBindingsScratch[ch]
            val resOffset = ch * 3
            when (binding?.kind) {
                ShaderChannelInputKind.AUDIO_FFT_WAVE -> {
                    audioTextureBridge.bindAudioTexture(ch, binding.filter, binding.wrap)
                    channelResolution[resOffset] = AudioTexturePacker.WIDTH.toFloat()
                    channelResolution[resOffset + 1] = AudioTexturePacker.HEIGHT.toFloat()
                    channelResolution[resOffset + 2] = 1f
                }
                ShaderChannelInputKind.BUFFER_A,
                ShaderChannelInputKind.BUFFER_B,
                ShaderChannelInputKind.BUFFER_C,
                ShaderChannelInputKind.BUFFER_D -> {
                    val targetKind = binding.kind.targetBufferKind()
                    val texId = if (targetKind != null) fboPool.readTextureId(targetKind) else 0
                    if (texId != 0 && targetKind != null) {
                        audioTextureBridge.bindExternalTexture(ch, texId, binding.filter, binding.wrap)
                        channelResolution[resOffset] = fboPool.bufferWidth(targetKind, surfaceWidth).toFloat()
                        channelResolution[resOffset + 1] = fboPool.bufferHeight(targetKind, surfaceHeight).toFloat()
                        channelResolution[resOffset + 2] = 1f
                    } else {
                        audioTextureBridge.bindFallbackTexture(ch)
                        channelResolution[resOffset] = 1f
                        channelResolution[resOffset + 1] = 1f
                        channelResolution[resOffset + 2] = 1f
                    }
                }
                ShaderChannelInputKind.TEXTURE_2D -> {
                    audioTextureBridge.bindProceduralTexture(ch, binding.filter, binding.wrap)
                    channelResolution[resOffset] = AudioTextureBridge.NOISE_TEXTURE_SIZE.toFloat()
                    channelResolution[resOffset + 1] = AudioTextureBridge.NOISE_TEXTURE_SIZE.toFloat()
                    channelResolution[resOffset + 2] = 1f
                }
                ShaderChannelInputKind.NONE,
                ShaderChannelInputKind.USER_IMAGE,
                null -> {
                    audioTextureBridge.bindFallbackTexture(ch)
                    channelResolution[resOffset] = 1f
                    channelResolution[resOffset + 1] = 1f
                    channelResolution[resOffset + 2] = 1f
                }
            }
            if (u.iChannels[ch] >= 0) {
                GLES30.glUniform1i(u.iChannels[ch], ch)
            }
        }
    }

    private fun createQuadBuffer() {
        if (quadVbo != 0) {
            quadVboScratch[0] = quadVbo
            GLES30.glDeleteBuffers(1, quadVboScratch, 0)
            quadVbo = 0
        }
        GLES30.glGenBuffers(1, quadVboScratch, 0)
        quadVbo = quadVboScratch[0]
        if (quadVbo != 0) {
            quadVerticesBuffer.position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 4 * 4 * 4, quadVerticesBuffer, GLES30.GL_STATIC_DRAW)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        }
    }

    private fun refreshDateSnapshot() {
        calendar.timeInMillis = System.currentTimeMillis()
        dateYear = calendar.get(Calendar.YEAR).toFloat()
        dateMonth = calendar.get(Calendar.MONTH).toFloat()
        dateDay = calendar.get(Calendar.DAY_OF_MONTH).toFloat()
        dateSeconds = (calendar.get(Calendar.HOUR_OF_DAY) * 3600 +
            calendar.get(Calendar.MINUTE) * 60 +
            calendar.get(Calendar.SECOND)) + calendar.get(Calendar.MILLISECOND) * 0.001f
    }

    private fun bindAuralisAudioUniforms(u: ShaderUniformLocations) {
        if (u.uBass >= 0) GLES30.glUniform1f(u.uBass, audioSnapshot.bass)
        if (u.uMid >= 0) GLES30.glUniform1f(u.uMid, audioSnapshot.mid)
        if (u.uTreble >= 0) GLES30.glUniform1f(u.uTreble, audioSnapshot.treble)
        if (u.uBassAtt >= 0) GLES30.glUniform1f(u.uBassAtt, audioSnapshot.bassAtt)
        if (u.uMidAtt >= 0) GLES30.glUniform1f(u.uMidAtt, audioSnapshot.midAtt)
        if (u.uTrebleAtt >= 0) GLES30.glUniform1f(u.uTrebleAtt, audioSnapshot.trebleAtt)
        if (u.uRms >= 0) GLES30.glUniform1f(u.uRms, audioSnapshot.rms)
        if (u.uPeakLeft >= 0) GLES30.glUniform1f(u.uPeakLeft, audioSnapshot.peakLeft)
        if (u.uPeakRight >= 0) GLES30.glUniform1f(u.uPeakRight, audioSnapshot.peakRight)
        if (u.uStereoCorrelation >= 0) GLES30.glUniform1f(u.uStereoCorrelation, audioSnapshot.stereoCorrelation)
        if (u.uAudioActive >= 0) GLES30.glUniform1f(u.uAudioActive, if (audioSnapshot.isActiveSignal) 1.0f else 0.0f)
        if (u.uAudioSensitivity >= 0) GLES30.glUniform1f(u.uAudioSensitivity, audioSensitivity.coerceIn(0.2f, 2.5f))
        if (u.uBeatSensitivity >= 0) GLES30.glUniform1f(u.uBeatSensitivity, beatSensitivity.coerceIn(0.2f, 2.5f))
        if (u.uBrightness >= 0) GLES30.glUniform1f(u.uBrightness, brightness.coerceIn(0.4f, 1.6f))
    }

    private fun bindUniforms(
        u: ShaderUniformLocations,
        passWidth: Float,
        passHeight: Float,
        dtSec: Float
    ) {
        val t = clockState.elapsedTimeSec

        if (u.iResolution >= 0) GLES30.glUniform3f(u.iResolution, passWidth, passHeight, 1.0f)
        if (u.iTime >= 0) GLES30.glUniform1f(u.iTime, t)
        if (u.iTimeDelta >= 0) GLES30.glUniform1f(u.iTimeDelta, dtSec)
        val fpsValue = if (clockState.measuredFps > 0) clockState.measuredFps.toFloat() else (1f / dtSec)
        if (u.iFrameRate >= 0) GLES30.glUniform1f(u.iFrameRate, fpsValue)
        if (u.iFrame >= 0) GLES30.glUniform1i(u.iFrame, clockState.frameCount)
        if (u.iMouse >= 0) {
            GLES30.glUniform4f(
                u.iMouse,
                clockState.mouseX,
                clockState.mouseY,
                clockState.mouseClickX,
                clockState.mouseClickY
            )
        }
        if (u.iDate >= 0) {
            GLES30.glUniform4f(u.iDate, dateYear, dateMonth, dateDay, dateSeconds)
        }
        if (u.iSampleRate >= 0) GLES30.glUniform1f(u.iSampleRate, audioSnapshot.sampleRateHz.toFloat())
        if (u.iChannelTime >= 0) {
            channelTime[0] = t
            channelTime[1] = t
            channelTime[2] = t
            channelTime[3] = t
            GLES30.glUniform1fv(u.iChannelTime, 4, channelTime, 0)
        }
        if (u.iChannelResolution >= 0) {
            GLES30.glUniform3fv(u.iChannelResolution, 4, channelResolution, 0)
        }

        bindAuralisAudioUniforms(u)
    }

    private fun dispatchTelemetry(
        force: Boolean,
        inactive: Boolean,
        plan: CompiledMultipassPlan?
    ) {
        val nowMs = System.currentTimeMillis()
        if (!force && nowMs - lastTelemetryDispatchMs < 60L) return
        lastTelemetryDispatchMs = nowMs
        val passCount = plan?.plan?.executionOrder?.size ?: 1
        val usesFeedback = plan?.plan?.feedbackPasses?.isNotEmpty() == true ||
            plan?.plan?.feedbackSlotKeys?.isNotEmpty() == true
        val formatName = fboPool.activeBufferFormat().displayName

        if (inactive) {
            onTelemetryUpdate(
                ShaderRenderTelemetry(
                    measuredFps = clockState.measuredFps,
                    elapsedTimeSec = clockState.elapsedTimeSec,
                    frameCount = clockState.frameCount,
                    passCount = passCount,
                    usesFeedback = usesFeedback,
                    bufferFormat = formatName
                )
            )
        } else {
            onTelemetryUpdate(
                ShaderRenderTelemetry(
                    measuredFps = clockState.measuredFps,
                    elapsedTimeSec = clockState.elapsedTimeSec,
                    frameCount = clockState.frameCount,
                    bass = audioSnapshot.bass,
                    mid = audioSnapshot.mid,
                    treble = audioSnapshot.treble,
                    rms = audioSnapshot.rms,
                    isAudioActive = audioSnapshot.isActiveSignal,
                    passCount = passCount,
                    usesFeedback = usesFeedback,
                    bufferFormat = formatName
                )
            )
        }
    }

    private fun paceFrameRate(frameStartNs: Long) {
        val target = targetFps.coerceIn(30, 120)
        if (target >= 120) return
        val budgetNs = 1_000_000_000L / target
        val elapsedNs = System.nanoTime() - frameStartNs
        val remainNs = budgetNs - elapsedNs
        if (remainNs > 1_500_000L) {
            val sleepMs = (remainNs / 1_000_000L).coerceAtMost(32L)
            try {
                Thread.sleep(sleepMs)
            } catch (_: InterruptedException) {
                // Ignored on render thread
            }
        }
    }
}
