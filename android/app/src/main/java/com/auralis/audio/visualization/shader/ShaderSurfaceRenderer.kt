package com.auralis.audio.visualization.shader

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.auralis.audio.domain.model.ShaderCompilationState
import com.auralis.audio.domain.model.ShaderCompilationStatus
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderRenderTelemetry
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
 * Dedicated Android OpenGL ES 3.0 renderer for Shadertoy-compatible GLSL visualizations.
 * Reuses [AudioAnalysisSource], [AudioTextureBridge], and [ShaderProgramManager] with zero
 * per-frame heap allocations or per-frame shader compilations.
 */
class ShaderSurfaceRenderer(
    private val audioAnalysisSource: AudioAnalysisSource,
    private val programManager: ShaderProgramManager = ShaderProgramManager(),
    private val audioTextureBridge: AudioTextureBridge = AudioTextureBridge(),
    initialShader: ShaderDefinition = BuiltInTestShaders.defaultTestShader(),
    private val onTelemetryUpdate: (ShaderRenderTelemetry) -> Unit = {},
    private val onCompilationStatusChanged: (ShaderCompilationStatus) -> Unit = {},
    private val onEngineError: (String?) -> Unit = {}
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

    private var activeProgram: CachedShaderProgram? = null
    private var lastValidFallbackProgram: CachedShaderProgram? = null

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

    private val clockState = ShaderRendererClockState()
    private val audioSnapshot = AudioAnalysisSnapshot()
    private val channelTime = floatArrayOf(0f, 0f, 0f, 0f)
    private val channelResolution = floatArrayOf(
        AudioTexturePacker.WIDTH.toFloat(), AudioTexturePacker.HEIGHT.toFloat(), 1f,
        1f, 1f, 1f,
        1f, 1f, 1f,
        1f, 1f, 1f
    )
    private val calendar: Calendar = Calendar.getInstance()
    private var lastTelemetryDispatchMs: Long = 0L

    fun setShader(definition: ShaderDefinition) {
        synchronized(shaderLock) {
            if (requestedShader.programCacheKey() != definition.programCacheKey()) {
                requestedShader = definition
                compileDirty = true
            }
        }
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
            GLES30.glClearColor(0.01f, 0.015f, 0.025f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        if (compileDirty) {
            compileRequestedShaderIfNeeded()
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        if (!isEnabled) {
            GLES30.glClearColor(0.01f, 0.015f, 0.025f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            dispatchTelemetry(force = true, inactive = true)
            return
        }

        val programToDraw = activeProgram ?: lastValidFallbackProgram
        if (programToDraw == null || quadVbo == 0) {
            GLES30.glClearColor(0.01f, 0.015f, 0.025f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            dispatchTelemetry(force = false, inactive = false)
            paceFrameRate(frameStartNs)
            return
        }

        audioAnalysisSource.sampleFrame(
            audioSensitivity = audioSensitivity.coerceIn(0.2f, 2.5f),
            beatSensitivity = beatSensitivity.coerceIn(0.2f, 2.5f),
            outSnapshot = audioSnapshot
        )
        audioTextureBridge.upload(audioSnapshot)

        val u = programToDraw.uniforms
        GLES30.glUseProgram(programToDraw.programId)

        // Bind iChannel0 (live FFT/waveform audio texture) and iChannel1..3 fallbacks
        audioTextureBridge.bindAudioTexture(0)
        if (u.iChannels[0] >= 0) GLES30.glUniform1i(u.iChannels[0], 0)
        for (ch in 1 until 4) {
            audioTextureBridge.bindFallbackTexture(ch)
            if (u.iChannels[ch] >= 0) GLES30.glUniform1i(u.iChannels[ch], ch)
        }

        bindUniforms(u, dtSec)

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
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        audioTextureBridge.unbindAll(4)
        GLES30.glUseProgram(0)

        dispatchTelemetry(force = false, inactive = false)
        paceFrameRate(frameStartNs)
    }

    fun onSurfaceDestroyedInternal() {
        releaseGlResources()
    }

    fun releaseGlResources() {
        if (quadVbo != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(quadVbo), 0)
            quadVbo = 0
        }
        audioTextureBridge.release()
        programManager.releaseAll()
        activeProgram = null
        lastValidFallbackProgram = null
    }

    private fun onContextLost() {
        quadVbo = 0
        audioTextureBridge.onContextLost()
        programManager.onContextLost()
        activeProgram = null
        lastValidFallbackProgram = null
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

        val result = programManager.getOrCompile(target)
        onCompilationStatusChanged(result.status)

        if (result.program != null) {
            activeProgram = result.program
            lastValidFallbackProgram = result.program
            onEngineError(null)
        } else {
            val primaryDiag = result.status.diagnostics.firstOrNull()
            val lineSuffix = primaryDiag?.lineNumber?.let { " (line $it)" }.orEmpty()
            val errMsg = "Shader '${target.metadata.name}' failed$lineSuffix: ${result.status.summary}"
            onEngineError(errMsg)

            // Ensure a valid fallback built-in shader stays available if initial compile failed
            if (lastValidFallbackProgram == null && target.metadata.id != BuiltInTestShaders.DEFAULT_TEST_SHADER_ID) {
                val fallbackRes = programManager.getOrCompile(BuiltInTestShaders.defaultTestShader())
                if (fallbackRes.program != null) {
                    lastValidFallbackProgram = fallbackRes.program
                }
            }
            activeProgram = null
        }
    }

    private fun createQuadBuffer() {
        if (quadVbo != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(quadVbo), 0)
            quadVbo = 0
        }
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        quadVbo = ids[0]
        if (quadVbo != 0) {
            quadVerticesBuffer.position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 4 * 4 * 4, quadVerticesBuffer, GLES30.GL_STATIC_DRAW)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        }
    }

    private fun bindUniforms(u: ShaderUniformLocations, dtSec: Float) {
        val w = surfaceWidth.toFloat()
        val h = surfaceHeight.toFloat()
        val t = clockState.elapsedTimeSec

        if (u.iResolution >= 0) GLES30.glUniform3f(u.iResolution, w, h, 1.0f)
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
            calendar.timeInMillis = System.currentTimeMillis()
            val year = calendar.get(Calendar.YEAR).toFloat()
            val month = calendar.get(Calendar.MONTH).toFloat()
            val day = calendar.get(Calendar.DAY_OF_MONTH).toFloat()
            val secs = (calendar.get(Calendar.HOUR_OF_DAY) * 3600 +
                calendar.get(Calendar.MINUTE) * 60 +
                calendar.get(Calendar.SECOND)) + calendar.get(Calendar.MILLISECOND) * 0.001f
            GLES30.glUniform4f(u.iDate, year, month, day, secs)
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

    private fun dispatchTelemetry(force: Boolean, inactive: Boolean) {
        val nowMs = System.currentTimeMillis()
        if (!force && nowMs - lastTelemetryDispatchMs < 60L) return
        lastTelemetryDispatchMs = nowMs
        if (inactive) {
            onTelemetryUpdate(
                ShaderRenderTelemetry(
                    measuredFps = clockState.measuredFps,
                    elapsedTimeSec = clockState.elapsedTimeSec,
                    frameCount = clockState.frameCount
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
                    isAudioActive = audioSnapshot.isActiveSignal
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
