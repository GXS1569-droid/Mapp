package com.auralis.audio.visualization

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.auralis.audio.domain.model.VisualizerQuality
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * OpenGL ES 3.0 MilkDrop-compatible renderer using dual ping-pong FBO feedback textures,
 * GLSL ES 3.00 warp/decay/gamma/post-process shaders, per-frame EEL expression evaluation,
 * audio-reactive waveforms/shapes, touch ripple interaction, and smooth preset crossfades.
 */
class AuralisMilkDropGlRenderer(
    private val spectrumAnalyzer: AudioSpectrumAnalyzer,
    private val onTelemetryUpdate: (fps: Int, bass: Float, mid: Float, treb: Float, rms: Float) -> Unit,
    private val onEngineError: (String?) -> Unit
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

    @Volatile
    var transitionDurationSec: Float = 2.0f

    @Volatile
    private var touchX: Float = 0.5f

    @Volatile
    private var touchY: Float = 0.5f

    @Volatile
    private var touchActive: Boolean = false
    private var touchEnergy: Float = 0f

    @Volatile
    private var pendingPreset: ParsedMilkDropPreset? = null

    private var currentPreset: ParsedMilkDropPreset =
        MilkDropPresetParser.parse(BuiltInMilkDropPresets.entries.first().rawMilk)
            ?: ParsedMilkDropPreset(name = "Default", author = "Auralis")
    private var previousPreset: ParsedMilkDropPreset? = null
    private var transitionStartMs: Long = 0L

    private val evaluator = MilkDropExpressionEvaluator().apply {
        reset(currentPreset)
    }
    private val prevEvaluator = MilkDropExpressionEvaluator()

    private val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
    private val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)

    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var fboWidth = 0
    private var fboHeight = 0
    private var allocatedScale = -1f

    private val fboIds = IntArray(2)
    private val fboTexIds = IntArray(2)
    private var readIndex = 0
    private var fboInitialized = false

    private var warpProgram = 0
    private var lineProgram = 0
    private var quadVbo = 0

    // Pre-allocated vertex float buffer for waveforms & shapes (up to 1024 xy vertices)
    private val vertexFloats = FloatArray(2048)
    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(vertexFloats.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private val quadVertices: FloatBuffer = ByteBuffer
        .allocateDirect(16 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    // x, y, u, v
                    -1f, -1f, 0f, 0f,
                    1f, -1f, 1f, 0f,
                    -1f, 1f, 0f, 1f,
                    1f, 1f, 1f, 1f
                )
            )
            position(0)
        }

    // Timing & telemetry
    private var startTimeMs = SystemClock.elapsedRealtime()
    private var lastFrameEndMs = SystemClock.elapsedRealtime()
    private var frameCounter = 0
    private var fpsWindowStartMs = SystemClock.elapsedRealtime()
    private var measuredFps = 60
    private var lastTelemetryReportMs = 0L
    private var totalFrameCount = 0

    fun setPreset(parsed: ParsedMilkDropPreset) {
        pendingPreset = parsed
    }

    fun setTouch(nx: Float, ny: Float, pressed: Boolean) {
        touchX = nx.coerceIn(0f, 1f)
        touchY = (1f - ny).coerceIn(0f, 1f) // Flip screen Y to GL texture Y
        touchActive = pressed
        if (pressed) {
            touchEnergy = 1.0f
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        onSurfaceCreatedInternal(max(1, surfaceWidth), max(1, surfaceHeight))
    }

    fun onSurfaceCreatedInternal(widthPx: Int, heightPx: Int) {
        surfaceWidth = max(1, widthPx)
        surfaceHeight = max(1, heightPx)
        startTimeMs = SystemClock.elapsedRealtime()
        fpsWindowStartMs = startTimeMs
        frameCounter = 0
        fboInitialized = false

        val compiledWarp = buildProgram(QUAD_VERTEX_SHADER, WARP_FRAGMENT_SHADER)
        val compiledLine = buildProgram(LINE_VERTEX_SHADER, LINE_FRAGMENT_SHADER)
        if (compiledWarp == 0 || compiledLine == 0) {
            onEngineError("Failed to compile OpenGL ES 3.0 MilkDrop shaders")
            return
        }
        warpProgram = compiledWarp
        lineProgram = compiledLine

        val vbos = IntArray(1)
        GLES30.glGenBuffers(1, vbos, 0)
        quadVbo = vbos[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        quadVertices.position(0)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            16 * 4,
            quadVertices,
            GLES30.GL_STATIC_DRAW
        )
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        onEngineError(null)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        onSurfaceChangedInternal(width, height)
    }

    fun onSurfaceChangedInternal(widthPx: Int, heightPx: Int) {
        surfaceWidth = max(1, widthPx)
        surfaceHeight = max(1, heightPx)
        ensureFbosAllocated()
    }

    fun onSurfaceDestroyedInternal() {
        releaseGlResources()
    }

    override fun onDrawFrame(gl: GL10?) {
        onDrawFrameInternal()
    }

    fun onDrawFrameInternal() {
        if (warpProgram == 0 || lineProgram == 0) return

        // Enforce target FPS cleanly without blocking audio threads
        val targetFrameIntervalMs = (1000.0 / targetFps.coerceIn(30, 120)).toLong()
        val nowBeforeSleep = SystemClock.elapsedRealtime()
        val elapsedSinceLast = nowBeforeSleep - lastFrameEndMs
        if (elapsedSinceLast in 0 until targetFrameIntervalMs) {
            val sleepMs = targetFrameIntervalMs - elapsedSinceLast
            if (sleepMs > 1L) {
                try {
                    Thread.sleep(sleepMs)
                } catch (_: InterruptedException) {
                }
            }
        }

        val nowMs = SystemClock.elapsedRealtime()
        lastFrameEndMs = nowMs

        if (!enabled) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, max(1, surfaceWidth), max(1, surfaceHeight))
            GLES30.glClearColor(0.03f, 0.04f, 0.06f, 1.0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        // Handle pending preset switch with smooth crossfade
        val incoming = pendingPreset
        if (incoming != null) {
            pendingPreset = null
            if (transitionDurationSec > 0.05f) {
                previousPreset = currentPreset
                prevEvaluator.vars.clear()
                prevEvaluator.vars.putAll(evaluator.vars)
                transitionStartMs = nowMs
            } else {
                previousPreset = null
            }
            currentPreset = incoming
            evaluator.reset(incoming)
        }

        ensureFbosAllocated()
        if (!fboInitialized) return

        val analysis = spectrumAnalyzer.analyzeFrame(
            audioSensitivity = audioSensitivity,
            beatSensitivity = beatSensitivity,
            outWaveformL = waveL,
            outWaveformR = waveR
        )

        totalFrameCount++
        frameCounter++
        val fpsElapsed = nowMs - fpsWindowStartMs
        if (fpsElapsed >= 500L) {
            measuredFps = ((frameCounter * 1000L) / max(1L, fpsElapsed)).toInt().coerceIn(1, 240)
            frameCounter = 0
            fpsWindowStartMs = nowMs
        }

        if (nowMs - lastTelemetryReportMs >= 110L) {
            lastTelemetryReportMs = nowMs
            onTelemetryUpdate(
                measuredFps,
                analysis.bass,
                analysis.mid,
                analysis.treb,
                analysis.rms
            )
        }

        val timeSec = (nowMs - startTimeMs) / 1000.0
        val fpsD = max(15.0, measuredFps.toDouble())
        evaluator.evaluateFrame(
            preset = currentPreset,
            timeSec = timeSec,
            frameCount = totalFrameCount,
            fps = fpsD,
            bass = analysis.bass.toDouble(),
            mid = analysis.mid.toDouble(),
            treb = analysis.treb.toDouble(),
            bassAtt = analysis.bassAtt.toDouble(),
            midAtt = analysis.midAtt.toDouble(),
            trebAtt = analysis.trebAtt.toDouble()
        )

        var blendT = 1.0f
        val prev = previousPreset
        if (prev != null && transitionDurationSec > 0.05f) {
            val progress = ((nowMs - transitionStartMs) / 1000f) / transitionDurationSec
            if (progress >= 1.0f) {
                previousPreset = null
                blendT = 1.0f
            } else {
                blendT = progress.coerceIn(0f, 1f)
                prevEvaluator.evaluateFrame(
                    preset = prev,
                    timeSec = timeSec,
                    frameCount = totalFrameCount,
                    fps = fpsD,
                    bass = analysis.bass.toDouble(),
                    mid = analysis.mid.toDouble(),
                    treb = analysis.treb.toDouble(),
                    bassAtt = analysis.bassAtt.toDouble(),
                    midAtt = analysis.midAtt.toDouble(),
                    trebAtt = analysis.trebAtt.toDouble()
                )
            }
        }

        fun evalVar(name: String, def: Float): Float {
            val cur = evaluator.getDouble(name, def.toDouble()).toFloat()
            return if (previousPreset != null && blendT < 1f) {
                val old = prevEvaluator.getDouble(name, def.toDouble()).toFloat()
                old + (cur - old) * blendT
            } else {
                cur
            }
        }

        val zoom = evalVar("zoom", currentPreset.zoom).coerceIn(0.75f, 1.35f)
        val rot = evalVar("rot", currentPreset.rot).coerceIn(-0.4f, 0.4f)
        val cx = evalVar("cx", currentPreset.cx).coerceIn(-0.5f, 1.5f)
        val cy = evalVar("cy", currentPreset.cy).coerceIn(-0.5f, 1.5f)
        val dx = evalVar("dx", currentPreset.dx).coerceIn(-0.25f, 0.25f)
        val dy = evalVar("dy", currentPreset.dy).coerceIn(-0.25f, 0.25f)
        val sx = evalVar("sx", currentPreset.sx).coerceIn(0.75f, 1.35f)
        val sy = evalVar("sy", currentPreset.sy).coerceIn(0.75f, 1.35f)
        val warp = evalVar("warp", currentPreset.warp).coerceIn(0f, 2.5f)
        val decay = evalVar("decay", currentPreset.decay).coerceIn(0.50f, 0.999f)
        val gamma = evalVar("gamma", currentPreset.gammaAdj).coerceIn(0.4f, 3.0f)
        val waveRCol = evalVar("wave_r", currentPreset.waveR).coerceIn(0f, 1f)
        val waveGCol = evalVar("wave_g", currentPreset.waveG).coerceIn(0f, 1f)
        val waveBCol = evalVar("wave_b", currentPreset.waveB).coerceIn(0f, 1f)
        var waveAlpha = evalVar("wave_a", currentPreset.waveAlpha).coerceIn(0f, 1f)
        if (currentPreset.modWaveAlphaByVolume) {
            val span = max(0.05f, currentPreset.modWaveAlphaEnd - currentPreset.modWaveAlphaStart)
            val volScale = ((analysis.rms * 2.2f - currentPreset.modWaveAlphaStart) / span).coerceIn(0.15f, 1f)
            waveAlpha *= volScale
        }
        val rawWaveScale = evalVar("wave_scale", currentPreset.waveScale).coerceIn(0.005f, 32.0f)
        val waveScale = min(rawWaveScale, 4.5f)
        val waveX = evalVar("wave_x", currentPreset.waveX).coerceIn(0f, 1f)
        val waveY = evalVar("wave_y", currentPreset.waveY).coerceIn(0f, 1f)

        if (!touchActive) {
            touchEnergy *= 0.90f
        } else {
            touchEnergy = 1.0f
        }

        val writeIndex = 1 - readIndex

        // 1) Feedback Warp Pass into write FBO
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIds[writeIndex])
        GLES30.glViewport(0, 0, fboWidth, fboHeight)

        GLES30.glUseProgram(warpProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexIds[readIndex])
        GLES30.glUniform1i(GLES30.glGetUniformLocation(warpProgram, "uPrevTex"), 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uTime"), timeSec.toFloat())
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uZoom"), zoom)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uRot"), rot)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(warpProgram, "uCenter"), cx, cy)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(warpProgram, "uOffset"), dx, dy)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(warpProgram, "uStretch"), sx, sy)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uWarp"), warp)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uWarpSpeed"), currentPreset.warpAnimSpeed)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uWarpScale"), currentPreset.warpScale)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uDecay"), decay)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uGamma"), gamma)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uBrightness"), brightness)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(warpProgram, "uDarkenCenter"), if (currentPreset.darkenCenter) 1 else 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(warpProgram, "uInvert"), if (currentPreset.invert) 1 else 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(warpProgram, "uSolarize"), if (currentPreset.solarize) 1 else 0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(warpProgram, "uTouchPos"), touchX, touchY)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uTouchEnergy"), touchEnergy)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uBass"), analysis.bass)

        drawFullscreenQuad(warpProgram)

        // 2) Geometry Pass (Shapes + Primary Waveform + Custom Waves) into write FBO
        GLES30.glUseProgram(lineProgram)
        val colorLoc = GLES30.glGetUniformLocation(lineProgram, "uColor")

        // Custom shapes (executing shape_M_per_frame EEL when present)
        for (shape in currentPreset.customShapes) {
            if (!shape.enabled) continue
            val dyn = evaluator.evaluateCustomShape(shape.index)
            val sxNorm = dyn?.x ?: shape.x
            val syNorm = dyn?.y ?: shape.y
            val sRad = dyn?.radius ?: shape.radius
            val sAng = dyn?.ang ?: shape.ang
            val sr = dyn?.r ?: shape.r
            val sg = dyn?.g ?: shape.g
            val sb = dyn?.b ?: shape.b
            val sa = dyn?.a ?: shape.a
            val sides = dyn?.sides ?: shape.sides

            val pulseRadius = sRad * (1f + analysis.bass * 0.25f)
            val cxNdc = sxNorm * 2f - 1f
            val cyNdc = syNorm * 2f - 1f
            val count = min(sides + 1, vertexFloats.size / 2)
            for (i in 0 until count) {
                val angle = (i.toFloat() / sides.toFloat()) * (2f * PI.toFloat()) + sAng + timeSec.toFloat() * 0.2f
                vertexFloats[i * 2] = cxNdc + cos(angle) * pulseRadius
                vertexFloats[i * 2 + 1] = cyNdc + sin(angle) * pulseRadius
            }
            if (shape.additive) {
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            } else {
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
            GLES30.glUniform4f(
                colorLoc,
                (sr * brightness).coerceIn(0f, 1.5f),
                (sg * brightness).coerceIn(0f, 1.5f),
                (sb * brightness).coerceIn(0f, 1.5f),
                sa
            )
            GLES30.glLineWidth(if (shape.thickOutline) 4.0f else 2.5f)
            drawVertexArray(lineProgram, GLES30.GL_LINE_STRIP, count)
        }

        // Main MilkDrop waveform
        if (waveAlpha > 0.002f) {
            drawMilkDropWaveform(
                lineProgram = lineProgram,
                colorLoc = colorLoc,
                mode = currentPreset.waveMode,
                waveScale = waveScale * (0.65f + audioSensitivity * 0.55f),
                centerX = waveX * 2f - 1f,
                centerY = waveY * 2f - 1f,
                r = waveRCol * brightness,
                g = waveGCol * brightness,
                b = waveBCol * brightness,
                a = waveAlpha,
                timeSec = timeSec.toFloat(),
                useDots = currentPreset.waveDots,
                drawThick = currentPreset.waveThick,
                additive = currentPreset.additiveWaves
            )
        }

        // Custom waves (executing wave_M_init / per_frame / per_point EEL when present)
        for (cw in currentPreset.customWaves) {
            if (!cw.enabled) continue
            val points = evaluator.evaluateCustomWavePoints(cw.index, waveL, waveR, maxPoints = 256)
            if (points != null && points.isNotEmpty()) {
                if (cw.additive) {
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                } else {
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                }
                val count = min(points.size, vertexFloats.size / 2)
                for (i in 0 until count) {
                    val pt = points[i]
                    vertexFloats[i * 2] = (pt.x * 2f - 1f).coerceIn(-1.5f, 1.5f)
                    vertexFloats[i * 2 + 1] = (pt.y * 2f - 1f).coerceIn(-1.5f, 1.5f)
                }
                val midPt = points[count / 2]
                GLES30.glUniform4f(
                    colorLoc,
                    (midPt.r * brightness).coerceIn(0f, 1.5f),
                    (midPt.g * brightness).coerceIn(0f, 1.5f),
                    (midPt.b * brightness).coerceIn(0f, 1.5f),
                    points.maxOf { it.a }.coerceIn(0.05f, 1f)
                )
                GLES30.glLineWidth(if (cw.drawThick) 3.8f else 2.2f)
                drawVertexArray(
                    lineProgram,
                    if (cw.useDots) GLES30.GL_POINTS else GLES30.GL_LINE_STRIP,
                    count
                )
            } else {
                drawMilkDropWaveform(
                    lineProgram = lineProgram,
                    colorLoc = colorLoc,
                    mode = (cw.index + 2) % 7,
                    waveScale = waveScale * 0.8f,
                    centerX = 0f,
                    centerY = 0f,
                    r = cw.r * brightness,
                    g = cw.g * brightness,
                    b = cw.b * brightness,
                    a = cw.a,
                    timeSec = timeSec.toFloat() + cw.index,
                    useDots = cw.useDots,
                    drawThick = cw.drawThick,
                    additive = cw.additive
                )
            }
        }
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // 3) Blit write FBO cleanly to screen framebuffer
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, max(1, surfaceWidth), max(1, surfaceHeight))
        GLES30.glUseProgram(warpProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexIds[writeIndex])
        GLES30.glUniform1i(GLES30.glGetUniformLocation(warpProgram, "uPrevTex"), 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uZoom"), 1.0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uRot"), 0.0f)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(warpProgram, "uCenter"), 0.5f, 0.5f)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(warpProgram, "uOffset"), 0.0f, 0.0f)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(warpProgram, "uStretch"), 1.0f, 1.0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uWarp"), 0.0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uDecay"), 1.0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uGamma"), 1.0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uBrightness"), 1.0f)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(warpProgram, "uDarkenCenter"), 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(warpProgram, "uInvert"), 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(warpProgram, "uSolarize"), 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(warpProgram, "uTouchEnergy"), 0.0f)
        drawFullscreenQuad(warpProgram)

        readIndex = writeIndex
    }

    private fun drawMilkDropWaveform(
        lineProgram: Int,
        colorLoc: Int,
        mode: Int,
        waveScale: Float,
        centerX: Float,
        centerY: Float,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        timeSec: Float,
        useDots: Boolean = false,
        drawThick: Boolean = false,
        additive: Boolean = false
    ) {
        val sampleCount = 256
        val step = AudioSpectrumAnalyzer.FFT_SIZE / sampleCount
        for (i in 0 until sampleCount) {
            val sIdx = (i * step).coerceIn(0, AudioSpectrumAnalyzer.FFT_SIZE - 1)
            val l = waveL[sIdx] * waveScale
            val rightVal = waveR[sIdx] * waveScale
            val mono = 0.5f * (l + rightVal)
            val t = i.toFloat() / (sampleCount - 1).toFloat()

            val x: Float
            val y: Float
            when (mode) {
                0 -> { // Circular MilkDrop ring
                    val theta = t * 2f * PI.toFloat() + timeSec * 0.25f
                    val radius = (0.38f + mono * 0.28f).coerceIn(0.05f, 0.92f)
                    x = centerX + cos(theta) * radius
                    y = centerY + sin(theta) * radius
                }
                1 -> { // X/Y Stereo Phase Lissajous
                    x = centerX + (l * 0.65f).coerceIn(-0.95f, 0.95f)
                    y = centerY + (rightVal * 0.65f).coerceIn(-0.95f, 0.95f)
                }
                2 -> { // Radial star burst
                    val theta = t * 2f * PI.toFloat()
                    val radius = (0.28f + kotlin.math.abs(mono) * 0.45f).coerceIn(0.05f, 0.95f)
                    x = centerX + cos(theta) * radius
                    y = centerY + sin(theta) * radius
                }
                4 -> { // Tilted horizon
                    x = (t * 1.8f - 0.9f)
                    y = centerY + mono * 0.42f + sin(t * 6.28f + timeSec) * 0.05f
                }
                5 -> { // Centered double spiral / spectrum cloud
                    val sIdx2 = ((i + 48) * step) % AudioSpectrumAnalyzer.FFT_SIZE
                    val s2 = 0.5f * (waveL[sIdx2] + waveR[sIdx2]) * waveScale
                    val theta = t * 4f * PI.toFloat() + timeSec * 0.35f
                    val radius = (0.24f + kotlin.math.abs(mono + s2) * 0.36f).coerceIn(0.05f, 0.92f)
                    x = centerX + cos(theta) * radius
                    y = centerY + sin(theta) * radius
                }
                else -> { // Centered horizontal oscilloscope
                    x = t * 1.84f - 0.92f
                    y = centerY + mono * 0.48f
                }
            }
            vertexFloats[i * 2] = x.coerceIn(-1.2f, 1.2f)
            vertexFloats[i * 2 + 1] = y.coerceIn(-1.2f, 1.2f)
        }
        if (additive) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        } else {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
        GLES30.glUniform4f(
            colorLoc,
            r.coerceIn(0f, 1.5f),
            g.coerceIn(0f, 1.5f),
            b.coerceIn(0f, 1.5f),
            a.coerceIn(0.05f, 1f)
        )
        GLES30.glLineWidth(if (drawThick) 4.2f else 2.6f)
        drawVertexArray(lineProgram, if (useDots) GLES30.GL_POINTS else GLES30.GL_LINE_STRIP, sampleCount)
    }

    private fun drawFullscreenQuad(program: Int) {
        val posLoc = GLES30.glGetAttribLocation(program, "aPos")
        val uvLoc = GLES30.glGetAttribLocation(program, "aUv")
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun drawVertexArray(program: Int, primitive: Int, vertexCount: Int) {
        val posLoc = GLES30.glGetAttribLocation(program, "aPos")
        vertexBuffer.position(0)
        vertexBuffer.put(vertexFloats, 0, vertexCount * 2)
        vertexBuffer.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 0, vertexBuffer)
        GLES30.glDrawArrays(primitive, 0, vertexCount)
        GLES30.glDisableVertexAttribArray(posLoc)
    }

    private fun ensureFbosAllocated() {
        val scale = quality.renderScale
        val targetW = max(128, (surfaceWidth * scale).toInt())
        val targetH = max(128, (surfaceHeight * scale).toInt())
        if (fboInitialized && targetW == fboWidth && targetH == fboHeight && allocatedScale == scale) {
            return
        }
        deleteFbos()

        fboWidth = targetW
        fboHeight = targetH
        allocatedScale = scale

        GLES30.glGenFramebuffers(2, fboIds, 0)
        GLES30.glGenTextures(2, fboTexIds, 0)

        for (i in 0..1) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexIds[i])
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                GLES30.GL_RGBA8,
                fboWidth,
                fboHeight,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                null
            )
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_MIRRORED_REPEAT)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_MIRRORED_REPEAT)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIds[i])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D,
                fboTexIds[i],
                0
            )
            GLES30.glClearColor(0.02f, 0.03f, 0.05f, 1.0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        fboInitialized = true
    }

    private fun deleteFbos() {
        if (!fboInitialized) return
        GLES30.glDeleteFramebuffers(2, fboIds, 0)
        GLES30.glDeleteTextures(2, fboTexIds, 0)
        fboInitialized = false
    }

    private fun releaseGlResources() {
        deleteFbos()
        if (quadVbo != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(quadVbo), 0)
            quadVbo = 0
        }
        if (warpProgram != 0) {
            GLES30.glDeleteProgram(warpProgram)
            warpProgram = 0
        }
        if (lineProgram != 0) {
            GLES30.glDeleteProgram(lineProgram)
            lineProgram = 0
        }
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vs == 0 || fs == 0) return 0
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (status[0] == 0) {
            GLES30.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private companion object {
        const val QUAD_VERTEX_SHADER = """#version 300 es
            in vec2 aPos;
            in vec2 aUv;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        const val WARP_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            in vec2 vUv;
            out vec4 fragColor;

            uniform sampler2D uPrevTex;
            uniform float uTime;
            uniform float uZoom;
            uniform float uRot;
            uniform vec2 uCenter;
            uniform vec2 uOffset;
            uniform vec2 uStretch;
            uniform float uWarp;
            uniform float uWarpSpeed;
            uniform float uWarpScale;
            uniform float uDecay;
            uniform float uGamma;
            uniform float uBrightness;
            uniform int uDarkenCenter;
            uniform int uInvert;
            uniform int uSolarize;
            uniform vec2 uTouchPos;
            uniform float uTouchEnergy;
            uniform float uBass;

            void main() {
                vec2 p = vUv - uCenter;
                p = vec2(p.x / max(0.25, uStretch.x), p.y / max(0.25, uStretch.y));
                float invZoom = 1.0 / max(0.25, uZoom);
                p *= invZoom;

                float c = cos(uRot);
                float s = sin(uRot);
                vec2 rotated = vec2(p.x * c - p.y * s, p.x * s + p.y * c);
                vec2 uv = rotated + uCenter - uOffset;

                if (uWarp > 0.0001) {
                    float t = uTime * uWarpSpeed * 0.45;
                    float ws = uWarpScale * 4.0;
                    vec2 warpOffset = vec2(
                        sin(uv.y * ws + t) * cos(uv.x * ws * 0.7 - t * 0.8),
                        cos(uv.x * ws - t * 0.9) * sin(uv.y * ws * 0.7 + t * 0.7)
                    );
                    uv += warpOffset * (uWarp * 0.012);
                }

                if (uTouchEnergy > 0.01) {
                    vec2 dTouch = uv - uTouchPos;
                    float dist = length(dTouch);
                    float ripple = sin(dist * 28.0 - uTime * 9.0) * exp(-dist * 7.5);
                    uv += normalize(dTouch + vec2(0.0001)) * ripple * uTouchEnergy * 0.028;
                }

                vec3 col = texture(uPrevTex, uv).rgb * uDecay;

                if (uDarkenCenter == 1) {
                    float d = length(vUv - vec2(0.5));
                    col *= smoothstep(0.0, 0.36, d) * 0.96 + 0.04;
                }
                if (uInvert == 1) {
                    col = vec3(1.0) - col;
                }
                if (uSolarize == 1) {
                    col = abs(col - vec3(0.5)) * 2.0;
                }

                col = pow(max(col, vec3(0.0)), vec3(1.0 / max(0.4, uGamma)));
                col *= uBrightness;

                // Subtle touch glow highlight when interacting
                if (uTouchEnergy > 0.02) {
                    float glow = exp(-length(vUv - uTouchPos) * 18.0) * uTouchEnergy * 0.25;
                    col += vec3(0.34, 0.80, 0.95) * glow;
                }

                fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
            }
        """

        const val LINE_VERTEX_SHADER = """#version 300 es
            in vec2 aPos;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        const val LINE_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform vec4 uColor;
            out vec4 fragColor;
            void main() {
                fragColor = uColor;
            }
        """
    }
}
