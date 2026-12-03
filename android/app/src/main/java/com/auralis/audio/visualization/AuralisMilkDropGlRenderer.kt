package com.auralis.audio.visualization

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.auralis.audio.domain.model.VisualizerQuality
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure geometry and UV helper for MilkDrop custom shapes (`textured = 1`, `tex_ang`, `tex_zoom`).
 * Kept GL-free so UV rotation, zoom, and triangle-fan vertex generation can be unit-tested on JVM.
 */
object MilkDropCustomShapeGeometry {
    const val MIN_TEX_ZOOM = 0.005f
    const val MAX_TEX_ZOOM = 100.0f
    const val FLOATS_PER_VERTEX = 8

    fun sanitizeTexZoom(texZoom: Float): Float {
        if (!texZoom.isFinite()) return 1.0f
        if (abs(texZoom) < MIN_TEX_ZOOM) {
            return if (texZoom < 0f) -MIN_TEX_ZOOM else MIN_TEX_ZOOM
        }
        return texZoom.coerceIn(-MAX_TEX_ZOOM, MAX_TEX_ZOOM)
    }

    fun computeRimUv(
        vertexIndex: Int,
        sides: Int,
        texAng: Float,
        texZoom: Float
    ): Pair<Float, Float> {
        val safeSides = sides.coerceIn(3, 100)
        val safeZoom = sanitizeTexZoom(texZoom)
        val baseAngle = (vertexIndex.toFloat() / safeSides.toFloat()) * (2f * PI.toFloat())
        val texAngle = baseAngle + if (texAng.isFinite()) texAng else 0f
        val uvRadius = 0.5f / safeZoom
        val u = 0.5f + cos(texAngle) * uvRadius
        val v = 0.5f + sin(texAngle) * uvRadius
        return u to v
    }

    fun writeTexturedFanVertices(
        out: FloatArray,
        cxNdc: Float,
        cyNdc: Float,
        rx: Float,
        ry: Float,
        sides: Int,
        ang: Float,
        texAng: Float,
        texZoom: Float,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        r2: Float,
        g2: Float,
        b2: Float,
        a2: Float
    ): Int {
        val safeSides = sides.coerceIn(3, 100)
        val vertexCount = safeSides + 2
        if (out.size < vertexCount * FLOATS_PER_VERTEX) return 0

        val safeAng = if (ang.isFinite()) ang else 0f
        val safeTexAng = if (texAng.isFinite()) texAng else 0f
        val safeZoom = sanitizeTexZoom(texZoom)
        val uvRadius = 0.5f / safeZoom
        val twoPiOverSides = (2f * PI.toFloat()) / safeSides.toFloat()

        var offset = 0
        // Center vertex
        out[offset++] = cxNdc
        out[offset++] = cyNdc
        out[offset++] = 0.5f
        out[offset++] = 0.5f
        out[offset++] = r
        out[offset++] = g
        out[offset++] = b
        out[offset++] = a

        // Rim vertices
        for (i in 0..safeSides) {
            val baseAngle = i.toFloat() * twoPiOverSides
            val posAngle = baseAngle + safeAng
            val texAngle = baseAngle + safeTexAng
            out[offset++] = cxNdc + cos(posAngle) * rx
            out[offset++] = cyNdc + sin(posAngle) * ry
            out[offset++] = 0.5f + cos(texAngle) * uvRadius
            out[offset++] = 0.5f + sin(texAngle) * uvRadius
            out[offset++] = r2
            out[offset++] = g2
            out[offset++] = b2
            out[offset++] = a2
        }
        return vertexCount
    }
}

/**
 * OpenGL ES 3.0 MilkDrop-compatible renderer using dual ping-pong FBO feedback textures,
 * GLSL ES 3.00 warp/decay/composite shaders, 24x18 deformed vertex grid for `per_pixel` equations,
 * per-vertex RGBA geometry (shapes with radial gradients + borders, motion vectors, waveforms,
 * custom waves), touch ripple interaction, and smooth preset crossfades.
 */
class AuralisMilkDropGlRenderer(
    private val spectrumAnalyzer: AudioSpectrumAnalyzer,
    private val onTelemetryUpdate: (fps: Int, bass: Float, mid: Float, treb: Float, rms: Float) -> Unit,
    private val onEngineError: (String?) -> Unit,
    private val shaderLoader: MilkDropShaderLoader = MilkDropShaderLoader(),
    private val textureManager: MilkDropTextureManager = MilkDropTextureManager()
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
    private val spectrumBins = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE / 2)

    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var fboWidth = 0
    private var fboHeight = 0
    private var allocatedScale = -1f
    private var maxTextureSize = 2048

    private val fboIds = IntArray(2)
    private val fboTexIds = IntArray(2)
    private var readIndex = 0
    private var fboInitialized = false
    private var lastShaderError: String? = null

    private var warpProgram = 0
    private var lineProgram = 0
    private var texturedShapeProgram = 0
    private var compositeProgram = 0
    private var blurProgram = 0
    private var blurAaProgram = 0
    private var loadedShaderBundle: MilkDropShaderBundle = MilkDropShaderBundle.EMPTY_INLINE_ONLY
    private var quadVbo = 0
    private var warpMeshVbo = 0
    private var warpMeshEbo = 0

    // Cached GL attribute & uniform locations (zero per-frame glGet*Location calls)
    private var warpPosLoc = -1
    private var warpUvLoc = -1
    private var uWarpPrevTex = -1
    private var uWarpTime = -1
    private var uWarpZoom = -1
    private var uWarpZoomExp = -1
    private var uWarpRot = -1
    private var uWarpCenter = -1
    private var uWarpOffset = -1
    private var uWarpStretch = -1
    private var uWarpAmt = -1
    private var uWarpSpeed = -1
    private var uWarpScale = -1
    private var uWarpDecay = -1
    private var uWarpDarkenCenter = -1
    private var uWarpTexWrap = -1
    private var uWarpUseVertexUv = -1
    private var uWarpDesaturate = -1
    private var uWarpTouchPos = -1
    private var uWarpTouchEnergy = -1

    private var linePosLoc = -1
    private var lineColorLoc = -1
    private var uLinePointSize = -1

    private var texShapePosLoc = -1
    private var texShapeUvLoc = -1
    private var texShapeColorLoc = -1
    private var uTexShapeTex = -1

    private var compPosLoc = -1
    private var compUvLoc = -1
    private var uCompMainTex = -1
    private var uCompTexelSize = -1
    private var uCompGamma = -1
    private var uCompBrightness = -1
    private var uCompBrighten = -1
    private var uCompDarken = -1
    private var uCompInvert = -1
    private var uCompSolarize = -1
    private var uCompEchoAlpha = -1
    private var uCompEchoZoom = -1
    private var uCompEchoOrient = -1
    private var uCompMirrorX = -1
    private var uCompKaleidoFins = -1
    private var uCompEdgeGlow = -1
    private var uCompEdgeGain = -1
    private var uCompSwizzleBgr = -1
    private var uCompMult = -1
    private var uCompBias = -1
    private var uCompTime = -1

    // Pre-allocated vertex float buffer for colored geometry (x, y, r, g, b, a -> up to 2048 vertices)
    private val vertexFloats = FloatArray(2048 * 6)
    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(vertexFloats.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    // Pre-allocated vertex float buffer for textured custom shape geometry (x, y, u, v, r, g, b, a -> max 102 vertices)
    private val texturedShapeFloats = FloatArray(128 * MilkDropCustomShapeGeometry.FLOATS_PER_VERTEX)
    private val texturedShapeBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(texturedShapeFloats.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    // Scratch buffers for custom wave, shape, and per-pixel evaluation (zero per-frame allocations)
    private val customWaveScratch = FloatArray(512 * 6)
    private val shapeScratch = FloatArray(22)
    private val perPixelScratch = FloatArray(10)

    // Deformed grid mesh for per_pixel evaluation (24x18 quads -> 25x19 vertices)
    private val meshVertexCount = (MESH_COLS + 1) * (MESH_ROWS + 1)
    private val meshIndexCount = MESH_COLS * MESH_ROWS * 6
    private val meshFloats = FloatArray(meshVertexCount * 4)
    private val meshBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(meshFloats.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    private val meshIndexBuffer: ShortBuffer = ByteBuffer
        .allocateDirect(meshIndexCount * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
        .apply {
            for (row in 0 until MESH_ROWS) {
                for (col in 0 until MESH_COLS) {
                    val tl = row * (MESH_COLS + 1) + col
                    val tr = tl + 1
                    val bl = tl + (MESH_COLS + 1)
                    val br = bl + 1
                    put(tl.toShort())
                    put(bl.toShort())
                    put(tr.toShort())
                    put(tr.toShort())
                    put(bl.toShort())
                    put(br.toShort())
                }
            }
            position(0)
        }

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
        touchY = (1f - ny).coerceIn(0f, 1f)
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
        // Reset stale GL object handles from any lost EGL context before recreating resources
        fboInitialized = false
        fboWidth = 0
        fboHeight = 0
        allocatedScale = -1f
        readIndex = 0
        fboIds.fill(0)
        fboTexIds.fill(0)
        warpProgram = 0
        lineProgram = 0
        texturedShapeProgram = 0
        compositeProgram = 0
        blurProgram = 0
        blurAaProgram = 0
        quadVbo = 0
        warpMeshVbo = 0
        warpMeshEbo = 0
        lastShaderError = null
        textureManager.onGlContextLost()

        val texCaps = TextureCapabilityInfo.detectFromCurrentGlContext()
        maxTextureSize = texCaps.max2dTextureSize.coerceIn(512, 4096)

        // Load optional GLSL shader assets on the GL thread; never compile or link on the UI thread.
        val shaderBundle = runCatching { shaderLoader.loadBundle(targetGlEsMajorVersion = 3) }
            .getOrDefault(MilkDropShaderBundle.EMPTY_INLINE_ONLY)
        loadedShaderBundle = shaderBundle

        val compiledWarp = buildProgramWithFallback(
            assetVertex = shaderBundle.warpVertex.source,
            inlineVertex = QUAD_VERTEX_SHADER,
            assetFragment = shaderBundle.warpFragment.source,
            inlineFragment = WARP_FRAGMENT_SHADER,
            label = "WarpShader"
        )
        val compiledLine = buildProgramWithFallback(
            assetVertex = shaderBundle.lineVertex.source,
            inlineVertex = LINE_VERTEX_SHADER,
            assetFragment = shaderBundle.lineFragment.source,
            inlineFragment = LINE_FRAGMENT_SHADER,
            label = "GeometryShader"
        )
        val compiledComp = buildProgramWithFallback(
            assetVertex = shaderBundle.compositeVertex.source,
            inlineVertex = QUAD_VERTEX_SHADER,
            assetFragment = shaderBundle.compositeFragment.source,
            inlineFragment = COMPOSITE_FRAGMENT_SHADER,
            label = "CompositeShader"
        )
        if (compiledWarp == 0 || compiledLine == 0 || compiledComp == 0) {
            if (compiledWarp != 0) GLES30.glDeleteProgram(compiledWarp)
            if (compiledLine != 0) GLES30.glDeleteProgram(compiledLine)
            if (compiledComp != 0) GLES30.glDeleteProgram(compiledComp)
            onEngineError(lastShaderError ?: "Failed to compile OpenGL ES 3.0 MilkDrop shaders")
            return
        }
        warpProgram = compiledWarp
        lineProgram = compiledLine
        compositeProgram = compiledComp

        // Optional GLES 1.00 blur programs from milk/shaders/ (blur_vs.glsl + blur_fs.glsl / blur_aa_fs.glsl).
        // Missing, empty, or incompatible blur shaders never interrupt core rendering.
        blurProgram = buildOptionalProgram(
            vertexSrc = shaderBundle.blurVertex.source,
            fragmentSrc = shaderBundle.blurFragment.source,
            label = "BlurShader"
        )
        blurAaProgram = buildOptionalProgram(
            vertexSrc = shaderBundle.blurVertex.source,
            fragmentSrc = shaderBundle.blurAaFragment.source,
            label = "BlurAaShader"
        )
        texturedShapeProgram = buildOptionalProgram(
            vertexSrc = TEXTURED_SHAPE_VERTEX_SHADER,
            fragmentSrc = TEXTURED_SHAPE_FRAGMENT_SHADER,
            label = "TexturedShapeShader"
        )

        cacheShaderLocations()

        val vbos = IntArray(3)
        GLES30.glGenBuffers(3, vbos, 0)
        quadVbo = vbos[0]
        warpMeshVbo = vbos[1]
        warpMeshEbo = vbos[2]

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        quadVertices.position(0)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 16 * 4, quadVertices, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, warpMeshVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, meshFloats.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, warpMeshEbo)
        meshIndexBuffer.position(0)
        GLES30.glBufferData(
            GLES30.GL_ELEMENT_ARRAY_BUFFER,
            meshIndexCount * 2,
            meshIndexBuffer,
            GLES30.GL_STATIC_DRAW
        )
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // Initialize MilkDrop texture registry, procedural noise, samplers & neutral fallback on GL thread
        runCatching {
            textureManager.onGlContextReady(capabilities = texCaps)
            textureManager.preparePresetTextures(currentPreset)
        }
        onEngineError(null)
    }

    private fun cacheShaderLocations() {
        warpPosLoc = GLES30.glGetAttribLocation(warpProgram, "aPos")
        warpUvLoc = GLES30.glGetAttribLocation(warpProgram, "aUv")
        uWarpPrevTex = GLES30.glGetUniformLocation(warpProgram, "uPrevTex")
        uWarpTime = GLES30.glGetUniformLocation(warpProgram, "uTime")
        uWarpZoom = GLES30.glGetUniformLocation(warpProgram, "uZoom")
        uWarpZoomExp = GLES30.glGetUniformLocation(warpProgram, "uZoomExp")
        uWarpRot = GLES30.glGetUniformLocation(warpProgram, "uRot")
        uWarpCenter = GLES30.glGetUniformLocation(warpProgram, "uCenter")
        uWarpOffset = GLES30.glGetUniformLocation(warpProgram, "uOffset")
        uWarpStretch = GLES30.glGetUniformLocation(warpProgram, "uStretch")
        uWarpAmt = GLES30.glGetUniformLocation(warpProgram, "uWarp")
        uWarpSpeed = GLES30.glGetUniformLocation(warpProgram, "uWarpSpeed")
        uWarpScale = GLES30.glGetUniformLocation(warpProgram, "uWarpScale")
        uWarpDecay = GLES30.glGetUniformLocation(warpProgram, "uDecay")
        uWarpDarkenCenter = GLES30.glGetUniformLocation(warpProgram, "uDarkenCenter")
        uWarpTexWrap = GLES30.glGetUniformLocation(warpProgram, "uTexWrap")
        uWarpUseVertexUv = GLES30.glGetUniformLocation(warpProgram, "uUseVertexUv")
        uWarpDesaturate = GLES30.glGetUniformLocation(warpProgram, "uDesaturate")
        uWarpTouchPos = GLES30.glGetUniformLocation(warpProgram, "uTouchPos")
        uWarpTouchEnergy = GLES30.glGetUniformLocation(warpProgram, "uTouchEnergy")

        linePosLoc = GLES30.glGetAttribLocation(lineProgram, "aPos")
        lineColorLoc = GLES30.glGetAttribLocation(lineProgram, "aColor")
        uLinePointSize = GLES30.glGetUniformLocation(lineProgram, "uPointSize")

        if (texturedShapeProgram != 0) {
            texShapePosLoc = GLES30.glGetAttribLocation(texturedShapeProgram, "aPos")
            texShapeUvLoc = GLES30.glGetAttribLocation(texturedShapeProgram, "aUv")
            texShapeColorLoc = GLES30.glGetAttribLocation(texturedShapeProgram, "aColor")
            uTexShapeTex = GLES30.glGetUniformLocation(texturedShapeProgram, "uShapeTex")
        } else {
            texShapePosLoc = -1
            texShapeUvLoc = -1
            texShapeColorLoc = -1
            uTexShapeTex = -1
        }

        compPosLoc = GLES30.glGetAttribLocation(compositeProgram, "aPos")
        compUvLoc = GLES30.glGetAttribLocation(compositeProgram, "aUv")
        uCompMainTex = GLES30.glGetUniformLocation(compositeProgram, "uMainTex")
        uCompTexelSize = GLES30.glGetUniformLocation(compositeProgram, "uTexelSize")
        uCompGamma = GLES30.glGetUniformLocation(compositeProgram, "uGamma")
        uCompBrightness = GLES30.glGetUniformLocation(compositeProgram, "uBrightness")
        uCompBrighten = GLES30.glGetUniformLocation(compositeProgram, "uBrighten")
        uCompDarken = GLES30.glGetUniformLocation(compositeProgram, "uDarken")
        uCompInvert = GLES30.glGetUniformLocation(compositeProgram, "uInvert")
        uCompSolarize = GLES30.glGetUniformLocation(compositeProgram, "uSolarize")
        uCompEchoAlpha = GLES30.glGetUniformLocation(compositeProgram, "uEchoAlpha")
        uCompEchoZoom = GLES30.glGetUniformLocation(compositeProgram, "uEchoZoom")
        uCompEchoOrient = GLES30.glGetUniformLocation(compositeProgram, "uEchoOrient")
        uCompMirrorX = GLES30.glGetUniformLocation(compositeProgram, "uMirrorX")
        uCompKaleidoFins = GLES30.glGetUniformLocation(compositeProgram, "uKaleidoFins")
        uCompEdgeGlow = GLES30.glGetUniformLocation(compositeProgram, "uEdgeGlow")
        uCompEdgeGain = GLES30.glGetUniformLocation(compositeProgram, "uEdgeGain")
        uCompSwizzleBgr = GLES30.glGetUniformLocation(compositeProgram, "uSwizzleBgr")
        uCompMult = GLES30.glGetUniformLocation(compositeProgram, "uCompMult")
        uCompBias = GLES30.glGetUniformLocation(compositeProgram, "uCompBias")
        uCompTime = GLES30.glGetUniformLocation(compositeProgram, "uTime")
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
        if (warpProgram == 0 || lineProgram == 0 || compositeProgram == 0) return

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

        val incoming = pendingPreset
        if (incoming != null) {
            pendingPreset = null
            if (transitionDurationSec > 0.05f) {
                previousPreset = currentPreset
                prevEvaluator.reset(currentPreset)
                prevEvaluator.vars.putAll(evaluator.vars)
                transitionStartMs = nowMs
            } else {
                previousPreset = null
            }
            currentPreset = incoming
            evaluator.reset(incoming)
            runCatching { textureManager.preparePresetTextures(incoming) }
        }

        ensureFbosAllocated()
        if (!fboInitialized) return

        val analysis = spectrumAnalyzer.analyzeFrame(
            audioSensitivity = audioSensitivity,
            beatSensitivity = beatSensitivity,
            outWaveformL = waveL,
            outWaveformR = waveR,
            outSpectrum = spectrumBins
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

        val prev = previousPreset
        val blendT = if (prev != null && transitionDurationSec > 0.05f) {
            val progress = ((nowMs - transitionStartMs) / 1000f) / transitionDurationSec
            if (progress >= 1.0f) {
                previousPreset = null
                1.0f
            } else {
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
                progress.coerceIn(0f, 1f)
            }
        } else {
            1.0f
        }

        val zoom = evalVar("zoom", currentPreset.zoom, blendT).coerceIn(0.25f, 4.0f)
        val zoomExp = evalVar("zoomexp", currentPreset.zoomExp, blendT).coerceIn(0.1f, 8.0f)
        val rot = evalVar("rot", currentPreset.rot, blendT).coerceIn(-3.14f, 3.14f)
        val cx = evalVar("cx", currentPreset.cx, blendT).coerceIn(-1.0f, 2.0f)
        val cy = evalVar("cy", currentPreset.cy, blendT).coerceIn(-1.0f, 2.0f)
        val dx = evalVar("dx", currentPreset.dx, blendT).coerceIn(-0.5f, 0.5f)
        val dy = evalVar("dy", currentPreset.dy, blendT).coerceIn(-0.5f, 0.5f)
        val sx = evalVar("sx", currentPreset.sx, blendT).coerceIn(0.25f, 4.0f)
        val sy = evalVar("sy", currentPreset.sy, blendT).coerceIn(0.25f, 4.0f)
        val warp = evalVar("warp", currentPreset.warp, blendT).coerceIn(0f, 4.0f)
        val decay = evalVar("decay", currentPreset.decay, blendT).coerceIn(0.20f, 0.999f)
        val gamma = evalVar("gamma", currentPreset.gammaAdj, blendT).coerceIn(0.3f, 4.0f)
        val darkenCenter = evaluator.getDouble("darken_center", if (currentPreset.darkenCenter) 1.0 else 0.0) >= 0.5
        val brighten = evaluator.getDouble("brighten", if (currentPreset.brighten) 1.0 else 0.0) >= 0.5
        val darken = evaluator.getDouble("darken", if (currentPreset.darken) 1.0 else 0.0) >= 0.5
        val invert = evaluator.getDouble("invert", if (currentPreset.invert) 1.0 else 0.0) >= 0.5
        val solarize = evaluator.getDouble("solarize", if (currentPreset.solarize) 1.0 else 0.0) >= 0.5
        val echoAlpha = evalVar("echo_alpha", currentPreset.videoEchoAlpha, blendT).coerceIn(0f, 1f)
        val echoZoom = evalVar("echo_zoom", currentPreset.videoEchoZoom, blendT).coerceIn(0.25f, 4f)
        val echoOrient = evaluator.getDouble("echo_orient", currentPreset.videoEchoOrientation.toDouble()).roundToInt().coerceIn(0, 3)

        val waveMode = evaluator.getDouble("wave_mode", currentPreset.waveMode.toDouble()).roundToInt().coerceIn(0, 7)
        val waveMystery = evalVar("wave_mystery", currentPreset.waveParam, blendT)
        val waveDots = evaluator.getDouble("wave_dots", if (currentPreset.waveDots) 1.0 else 0.0) >= 0.5
        val waveThick = evaluator.getDouble("wave_thick", if (currentPreset.waveThick) 1.0 else 0.0) >= 0.5
        val waveAdditive = evaluator.getDouble("wave_additive", if (currentPreset.additiveWaves) 1.0 else 0.0) >= 0.5
        val waveRCol = evalVar("wave_r", currentPreset.waveR, blendT).coerceIn(0f, 1.5f)
        val waveGCol = evalVar("wave_g", currentPreset.waveG, blendT).coerceIn(0f, 1.5f)
        val waveBCol = evalVar("wave_b", currentPreset.waveB, blendT).coerceIn(0f, 1.5f)
        var waveAlpha = evalVar("wave_a", currentPreset.waveAlpha, blendT).coerceIn(0f, 1f)
        if (currentPreset.modWaveAlphaByVolume) {
            val span = max(0.05f, currentPreset.modWaveAlphaEnd - currentPreset.modWaveAlphaStart)
            val volScale = ((analysis.rms * 2.2f - currentPreset.modWaveAlphaStart) / span).coerceIn(0.15f, 1f)
            waveAlpha *= volScale
        }
        val rawWaveScale = evalVar("wave_scale", currentPreset.waveScale, blendT).coerceIn(0.005f, 32.0f)
        val waveScale = min(rawWaveScale, 6.0f)
        val waveX = evalVar("wave_x", currentPreset.waveX, blendT).coerceIn(-0.5f, 1.5f)
        val waveY = evalVar("wave_y", currentPreset.waveY, blendT).coerceIn(-0.5f, 1.5f)

        if (!touchActive) {
            touchEnergy *= 0.90f
        } else {
            touchEnergy = 1.0f
        }

        val writeIndex = 1 - readIndex

        // 1) Feedback Warp Pass into write FBO (pure warp + decay + darkenCenter, NEVER gamma/invert!)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIds[writeIndex])
        GLES30.glViewport(0, 0, fboWidth, fboHeight)
        GLES30.glDisable(GLES30.GL_BLEND)

        GLES30.glUseProgram(warpProgram)
        textureManager.bindPreparedTextures(mainFeedbackTexId = fboTexIds[readIndex])
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexIds[readIndex])
        val wrapMode = if (currentPreset.texWrap) GLES30.GL_MIRRORED_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrapMode)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrapMode)

        val usePerPixelMesh = evaluator.hasPerPixelEquations
        GLES30.glUniform1i(uWarpPrevTex, 0)
        GLES30.glUniform1f(uWarpTime, timeSec.toFloat())
        GLES30.glUniform1f(uWarpZoom, zoom)
        GLES30.glUniform1f(uWarpZoomExp, zoomExp)
        GLES30.glUniform1f(uWarpRot, rot)
        GLES30.glUniform2f(uWarpCenter, cx, cy)
        GLES30.glUniform2f(uWarpOffset, dx, dy)
        GLES30.glUniform2f(uWarpStretch, sx, sy)
        GLES30.glUniform1f(uWarpAmt, warp)
        GLES30.glUniform1f(uWarpSpeed, currentPreset.warpAnimSpeed)
        GLES30.glUniform1f(uWarpScale, currentPreset.warpScale)
        GLES30.glUniform1f(uWarpDecay, decay)
        GLES30.glUniform1i(uWarpDarkenCenter, if (darkenCenter) 1 else 0)
        GLES30.glUniform1i(uWarpTexWrap, if (currentPreset.texWrap) 1 else 0)
        GLES30.glUniform1i(uWarpUseVertexUv, if (usePerPixelMesh) 1 else 0)
        GLES30.glUniform1f(uWarpDesaturate, currentPreset.shaderHints.desaturateAmount)
        GLES30.glUniform2f(uWarpTouchPos, touchX, touchY)
        GLES30.glUniform1f(uWarpTouchEnergy, touchEnergy)

        if (usePerPixelMesh) {
            drawPerPixelDeformedMesh(timeSec.toFloat())
        } else {
            drawFullscreenQuad(warpProgram, warpPosLoc, warpUvLoc)
        }

        // 2) Geometry Pass into write FBO (Borders, Motion Vectors, Custom Shapes, Main Wave, Custom Waves)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(lineProgram)

        // 2a. Outer & Inner Borders
        drawBorderIfVisible(
            size = evalVar("ob_size", currentPreset.obSize, blendT).coerceIn(0f, 0.5f),
            r = evalVar("ob_r", currentPreset.obR, blendT),
            g = evalVar("ob_g", currentPreset.obG, blendT),
            b = evalVar("ob_b", currentPreset.obB, blendT),
            a = evalVar("ob_a", currentPreset.outerBorderAlpha, blendT),
            isInner = false
        )
        drawBorderIfVisible(
            size = evalVar("ib_size", currentPreset.ibSize, blendT).coerceIn(0f, 0.5f),
            r = evalVar("ib_r", currentPreset.ibR, blendT),
            g = evalVar("ib_g", currentPreset.ibG, blendT),
            b = evalVar("ib_b", currentPreset.ibB, blendT),
            a = evalVar("ib_a", currentPreset.innerBorderAlpha, blendT),
            isInner = true
        )

        // 2b. Motion Vectors (only draw when mv_a > 0 AND both grid axes mv_x/mv_y > 0)
        val mvA = evalVar("mv_a", currentPreset.motionVectorsAlpha, blendT).coerceIn(0f, 1f)
        val mvX = evalVar("mv_x", currentPreset.motionVectorsX, blendT).roundToInt().coerceAtMost(64)
        val mvY = evalVar("mv_y", currentPreset.motionVectorsY, blendT).roundToInt().coerceAtMost(48)
        if (mvA > 0.002f && mvX > 0 && mvY > 0) {
            drawMotionVectors(
                mvX = mvX,
                mvY = mvY,
                mvDx = evalVar("mv_dx", currentPreset.mvDx, blendT),
                mvDy = evalVar("mv_dy", currentPreset.mvDy, blendT),
                mvL = evalVar("mv_l", currentPreset.mvL, blendT).coerceIn(0f, 5f),
                r = evalVar("mv_r", currentPreset.mvR, blendT).coerceIn(0f, 1f),
                g = evalVar("mv_g", currentPreset.mvG, blendT).coerceIn(0f, 1f),
                b = evalVar("mv_b", currentPreset.mvB, blendT).coerceIn(0f, 1f),
                a = mvA,
                zoom = zoom,
                rot = rot,
                cx = cx,
                cy = cy,
                dx = dx,
                dy = dy
            )
        }

        // 2c. Custom Shapes (filled gradient/textured fan + optional border, respecting num_inst without forced spin)
        val aspect = fboWidth.toFloat() / max(1, fboHeight).toFloat()
        val shapeDefaultWrap = if (currentPreset.texWrap) MilkDropTextureWrap.WRAP else MilkDropTextureWrap.CLAMP
        val hasTexturedShapePipeline = texturedShapeProgram != 0 &&
            texShapePosLoc >= 0 &&
            texShapeUvLoc >= 0 &&
            texShapeColorLoc >= 0 &&
            uTexShapeTex >= 0
        var activeGeometryProgram = lineProgram
        val shapes = currentPreset.customShapes
        for (sIdx in shapes.indices) {
            val shape = shapes[sIdx]
            if (!shape.enabled) continue
            val instances = shape.numInst.coerceIn(1, 64)
            for (inst in 0 until instances) {
                if (!evaluator.evaluateCustomShapeInto(shape.index, inst, shapeScratch)) continue
                val dynX = shapeScratch[0]
                val dynY = shapeScratch[1]
                val dynRadius = shapeScratch[2]
                val dynAng = shapeScratch[3]
                val dynR = shapeScratch[4]
                val dynG = shapeScratch[5]
                val dynB = shapeScratch[6]
                val dynA = shapeScratch[7]
                val sides = shapeScratch[8].toInt().coerceIn(3, 100)
                val dynR2 = shapeScratch[9]
                val dynG2 = shapeScratch[10]
                val dynB2 = shapeScratch[11]
                val dynA2 = shapeScratch[12]
                val dynBorderR = shapeScratch[13]
                val dynBorderG = shapeScratch[14]
                val dynBorderB = shapeScratch[15]
                val dynBorderA = shapeScratch[16]
                val blendAdditive = shapeScratch[17] >= 0.5f
                val thickOutline = shapeScratch[18] >= 0.5f
                val isTextured = shapeScratch[19] >= 0.5f
                val dynTexAng = shapeScratch[20]
                val dynTexZoom = shapeScratch[21]

                if (blendAdditive) {
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                } else {
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                }

                val cxNdc = dynX * 2f - 1f
                val cyNdc = dynY * 2f - 1f
                val rx = dynRadius
                val ry = dynRadius * aspect

                // Filled radial gradient or textured fan (center color r/g/b/a -> rim color r2/g2/b2/a2)
                if (dynA > 0.002f || dynA2 > 0.002f) {
                    if (isTextured && hasTexturedShapePipeline) {
                        val texBinding = textureManager.resolveCustomShapeTexture(
                            textureRef = shape.textureRef,
                            mainFeedbackTexId = fboTexIds[readIndex],
                            defaultWrap = shapeDefaultWrap
                        )
                        if (activeGeometryProgram != texturedShapeProgram) {
                            GLES30.glUseProgram(texturedShapeProgram)
                            activeGeometryProgram = texturedShapeProgram
                        }
                        textureManager.bindCustomShapeTexture(texBinding, unit = 0)
                        GLES30.glUniform1i(uTexShapeTex, 0)
                        val vertexCount = MilkDropCustomShapeGeometry.writeTexturedFanVertices(
                            out = texturedShapeFloats,
                            cxNdc = cxNdc,
                            cyNdc = cyNdc,
                            rx = rx,
                            ry = ry,
                            sides = sides,
                            ang = dynAng,
                            texAng = dynTexAng,
                            texZoom = dynTexZoom,
                            r = dynR,
                            g = dynG,
                            b = dynB,
                            a = dynA,
                            r2 = dynR2,
                            g2 = dynG2,
                            b2 = dynB2,
                            a2 = dynA2
                        )
                        drawTexturedShapeVertices(vertexCount)
                        textureManager.unbindCustomShapeTexture(unit = 0)
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
                    } else {
                        if (activeGeometryProgram != lineProgram) {
                            GLES30.glUseProgram(lineProgram)
                            activeGeometryProgram = lineProgram
                        }
                        var offset = 0
                        vertexFloats[offset++] = cxNdc
                        vertexFloats[offset++] = cyNdc
                        vertexFloats[offset++] = dynR
                        vertexFloats[offset++] = dynG
                        vertexFloats[offset++] = dynB
                        vertexFloats[offset++] = dynA
                        for (i in 0..sides) {
                            val angle = (i.toFloat() / sides.toFloat()) * (2f * PI.toFloat()) + dynAng
                            vertexFloats[offset++] = cxNdc + cos(angle) * rx
                            vertexFloats[offset++] = cyNdc + sin(angle) * ry
                            vertexFloats[offset++] = dynR2
                            vertexFloats[offset++] = dynG2
                            vertexFloats[offset++] = dynB2
                            vertexFloats[offset++] = dynA2
                        }
                        drawColoredVertices(GLES30.GL_TRIANGLE_FAN, sides + 2)
                    }
                }

                // Shape border outline when border_a > 0.002
                if (dynBorderA > 0.002f) {
                    if (activeGeometryProgram != lineProgram) {
                        GLES30.glUseProgram(lineProgram)
                        activeGeometryProgram = lineProgram
                    }
                    var offset = 0
                    for (i in 0..sides) {
                        val angle = (i.toFloat() / sides.toFloat()) * (2f * PI.toFloat()) + dynAng
                        vertexFloats[offset++] = cxNdc + cos(angle) * rx
                        vertexFloats[offset++] = cyNdc + sin(angle) * ry
                        vertexFloats[offset++] = dynBorderR
                        vertexFloats[offset++] = dynBorderG
                        vertexFloats[offset++] = dynBorderB
                        vertexFloats[offset++] = dynBorderA
                    }
                    GLES30.glLineWidth(if (thickOutline) 3.8f else 2.0f)
                    drawColoredVertices(GLES30.GL_LINE_STRIP, sides + 1)
                }
            }
        }
        if (activeGeometryProgram != lineProgram) {
            GLES30.glUseProgram(lineProgram)
        }

        // 2d. Main MilkDrop waveform
        if (waveAlpha > 0.002f) {
            drawMilkDropWaveform(
                mode = waveMode,
                waveMystery = waveMystery,
                waveScale = waveScale * (0.65f + audioSensitivity * 0.55f),
                centerX = waveX * 2f - 1f,
                centerY = (1f - waveY) * 2f - 1f,
                r = waveRCol.coerceIn(0f, 1f),
                g = waveGCol.coerceIn(0f, 1f),
                b = waveBCol.coerceIn(0f, 1f),
                a = waveAlpha,
                timeSec = timeSec.toFloat(),
                useDots = waveDots,
                drawThick = waveThick,
                additive = waveAdditive
            )
        }

        // 2e. Custom waves (per-vertex RGBA + spectrum/smoothing/sep + zero allocation)
        val waves = currentPreset.customWaves
        for (wIdx in waves.indices) {
            val cw = waves[wIdx]
            if (!cw.enabled) continue
            val ptCount = evaluator.evaluateCustomWavePointsInto(
                index = cw.index,
                waveL = waveL,
                waveR = waveR,
                spectrumBins = spectrumBins,
                outXyRgba = customWaveScratch,
                maxPoints = 512
            )
            if (ptCount > 0) {
                if (cw.additive) {
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                } else {
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                }

                if (cw.useDots) {
                    var outIdx = 0
                    for (i in 0 until ptCount) {
                        val src = i * 6
                        val alpha = customWaveScratch[src + 5]
                        if (alpha <= 0.002f) continue
                        vertexFloats[outIdx++] = customWaveScratch[src] * 2f - 1f
                        vertexFloats[outIdx++] = customWaveScratch[src + 1] * 2f - 1f
                        vertexFloats[outIdx++] = customWaveScratch[src + 2]
                        vertexFloats[outIdx++] = customWaveScratch[src + 3]
                        vertexFloats[outIdx++] = customWaveScratch[src + 4]
                        vertexFloats[outIdx++] = alpha
                    }
                    val drawCount = outIdx / 6
                    if (drawCount > 0) {
                        GLES30.glUniform1f(uLinePointSize, if (cw.drawThick) 5.0f else 2.8f)
                        drawColoredVertices(GLES30.GL_POINTS, drawCount)
                    }
                } else {
                    // Emit explicit GL_LINES segments skipping zero-alpha gaps so disconnected shapes never streak
                    var outIdx = 0
                    val maxSegs = min(ptCount - 1, (vertexFloats.size / 12) - 1)
                    for (i in 1..maxSegs) {
                        val p0 = (i - 1) * 6
                        val p1 = i * 6
                        val a0 = customWaveScratch[p0 + 5]
                        val a1 = customWaveScratch[p1 + 5]
                        if (a0 <= 0.002f || a1 <= 0.002f) continue
                        vertexFloats[outIdx++] = customWaveScratch[p0] * 2f - 1f
                        vertexFloats[outIdx++] = customWaveScratch[p0 + 1] * 2f - 1f
                        vertexFloats[outIdx++] = customWaveScratch[p0 + 2]
                        vertexFloats[outIdx++] = customWaveScratch[p0 + 3]
                        vertexFloats[outIdx++] = customWaveScratch[p0 + 4]
                        vertexFloats[outIdx++] = a0

                        vertexFloats[outIdx++] = customWaveScratch[p1] * 2f - 1f
                        vertexFloats[outIdx++] = customWaveScratch[p1 + 1] * 2f - 1f
                        vertexFloats[outIdx++] = customWaveScratch[p1 + 2]
                        vertexFloats[outIdx++] = customWaveScratch[p1 + 3]
                        vertexFloats[outIdx++] = customWaveScratch[p1 + 4]
                        vertexFloats[outIdx++] = a1
                    }
                    val drawCount = outIdx / 6
                    if (drawCount >= 2) {
                        GLES30.glLineWidth(if (cw.drawThick) 3.8f else 2.2f)
                        drawColoredVertices(GLES30.GL_LINES, drawCount)
                    }
                }
            } else {
                drawMilkDropWaveform(
                    mode = (cw.index + 2) % 7,
                    waveMystery = 0f,
                    waveScale = waveScale * 0.8f,
                    centerX = 0f,
                    centerY = 0f,
                    r = cw.r.coerceIn(0f, 1f),
                    g = cw.g.coerceIn(0f, 1f),
                    b = cw.b.coerceIn(0f, 1f),
                    a = cw.a.coerceIn(0f, 1f),
                    timeSec = timeSec.toFloat() + cw.index,
                    useDots = cw.useDots,
                    drawThick = cw.drawThick,
                    additive = cw.additive
                )
            }
        }
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // 3) Final Screen Composite Pass: single-pass gamma, brightness, video echo, post filters, comp hints
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, max(1, surfaceWidth), max(1, surfaceHeight))
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(compositeProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindSampler(0, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexIds[writeIndex])

        val hints = currentPreset.shaderHints
        GLES30.glUniform1i(uCompMainTex, 0)
        GLES30.glUniform2f(uCompTexelSize, 1.0f / fboWidth.toFloat(), 1.0f / fboHeight.toFloat())
        GLES30.glUniform1f(uCompGamma, gamma)
        GLES30.glUniform1f(uCompBrightness, brightness)
        GLES30.glUniform1i(uCompBrighten, if (brighten) 1 else 0)
        GLES30.glUniform1i(uCompDarken, if (darken) 1 else 0)
        GLES30.glUniform1i(uCompInvert, if (invert) 1 else 0)
        GLES30.glUniform1i(uCompSolarize, if (solarize) 1 else 0)
        GLES30.glUniform1f(uCompEchoAlpha, echoAlpha)
        GLES30.glUniform1f(uCompEchoZoom, echoZoom)
        GLES30.glUniform1i(uCompEchoOrient, echoOrient)
        GLES30.glUniform1i(uCompMirrorX, if (hints.hasMirrorX) 1 else 0)
        GLES30.glUniform1i(uCompKaleidoFins, hints.kaleidoscopeFins)
        GLES30.glUniform1i(uCompEdgeGlow, if (hints.hasEdgeGlow) 1 else 0)
        GLES30.glUniform1f(uCompEdgeGain, hints.edgeGain)
        GLES30.glUniform1i(uCompSwizzleBgr, if (hints.swizzleBgr) 1 else 0)
        GLES30.glUniform1f(uCompMult, hints.outputMultiplier)
        GLES30.glUniform1f(uCompBias, hints.outputBias)
        GLES30.glUniform1f(uCompTime, timeSec.toFloat())

        drawFullscreenQuad(compositeProgram, compPosLoc, compUvLoc)

        readIndex = writeIndex
    }

    private fun drawPerPixelDeformedMesh(timeSec: Float) {
        evaluator.beginPerPixelPass()
        val aspect = fboHeight.toFloat() / max(1, fboWidth).toFloat()
        var offset = 0
        for (row in 0..MESH_ROWS) {
            val vGl = row.toFloat() / MESH_ROWS.toFloat()
            val ndcY = vGl * 2f - 1f
            val yMilk = 1.0 - vGl.toDouble()
            for (col in 0..MESH_COLS) {
                val uGl = col.toFloat() / MESH_COLS.toFloat()
                val ndcX = uGl * 2f - 1f
                val xMilk = uGl.toDouble()
                val dxC = xMilk - 0.5
                val dyC = (yMilk - 0.5) * aspect
                val rad = hypot(dxC, dyC) * 2.0
                val ang = atan2(dyC, dxC)

                evaluator.evaluatePerPixel(xMilk, yMilk, rad, ang, perPixelScratch)
                val pZoom = perPixelScratch[0].coerceIn(0.25f, 4.0f)
                val pZoomExp = perPixelScratch[1].coerceIn(0.1f, 8.0f)
                val pRot = perPixelScratch[2].coerceIn(-3.14f, 3.14f)
                val pCx = perPixelScratch[3].coerceIn(-1.0f, 2.0f)
                val pCy = perPixelScratch[4].coerceIn(-1.0f, 2.0f)
                val pDx = perPixelScratch[5].coerceIn(-0.5f, 0.5f)
                val pDy = perPixelScratch[6].coerceIn(-0.5f, 0.5f)
                val pSx = perPixelScratch[7].coerceIn(0.25f, 4.0f)
                val pSy = perPixelScratch[8].coerceIn(0.25f, 4.0f)
                val pWarp = perPixelScratch[9].coerceIn(0f, 4.0f)

                val effZoom = pZoom.toDouble().pow(pZoomExp.toDouble().pow(rad * 2.0 - 1.0)).toFloat()
                val invZoom = 1.0f / max(0.25f, effZoom)
                val px = ((xMilk.toFloat() - pCx) / max(0.25f, pSx)) * invZoom
                val py = ((yMilk.toFloat() - pCy) / max(0.25f, pSy)) * invZoom
                val c = cos(pRot)
                val s = sin(pRot)
                var warpedX = px * c - py * s + pCx - pDx
                var warpedY = px * s + py * c + pCy - pDy

                if (pWarp > 0.0001f) {
                    val t = timeSec * currentPreset.warpAnimSpeed * 0.45f
                    val ws = currentPreset.warpScale * 4.0f
                    warpedX += sin(warpedY * ws + t) * cos(warpedX * ws * 0.7f - t * 0.8f) * (pWarp * 0.012f)
                    warpedY += cos(warpedX * ws - t * 0.9f) * sin(warpedY * ws * 0.7f + t * 0.7f) * (pWarp * 0.012f)
                }

                meshFloats[offset++] = ndcX
                meshFloats[offset++] = ndcY
                meshFloats[offset++] = warpedX
                meshFloats[offset++] = 1.0f - warpedY
            }
        }

        meshBuffer.position(0)
        meshBuffer.put(meshFloats, 0, meshVertexCount * 4)
        meshBuffer.position(0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, warpMeshVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, meshVertexCount * 16, meshBuffer)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, warpMeshEbo)
        GLES30.glEnableVertexAttribArray(warpPosLoc)
        GLES30.glVertexAttribPointer(warpPosLoc, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(warpUvLoc)
        GLES30.glVertexAttribPointer(warpUvLoc, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, meshIndexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glDisableVertexAttribArray(warpPosLoc)
        GLES30.glDisableVertexAttribArray(warpUvLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun evalVar(name: String, def: Float, blendT: Float): Float {
        val cur = evaluator.getDouble(name, def.toDouble()).toFloat()
        return if (previousPreset != null && blendT < 1f) {
            val old = prevEvaluator.getDouble(name, def.toDouble()).toFloat()
            old + (cur - old) * blendT
        } else {
            cur
        }
    }

    private fun drawBorderIfVisible(
        size: Float,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        isInner: Boolean
    ) {
        val alpha = a.coerceIn(0f, 1f)
        if (alpha <= 0.002f || size <= 0.0005f) return
        val rr = r.coerceIn(0f, 1f)
        val gg = g.coerceIn(0f, 1f)
        val bb = b.coerceIn(0f, 1f)
        val outer = if (isInner) 0.96f else 1.0f
        val inset = (outer - size * 2f).coerceIn(0.05f, outer - 0.002f)

        var idx = 0
        idx = writeBorderQuad(idx, -outer, inset, outer, outer, rr, gg, bb, alpha) // top
        idx = writeBorderQuad(idx, -outer, -outer, outer, -inset, rr, gg, bb, alpha) // bottom
        idx = writeBorderQuad(idx, -outer, -inset, -inset, inset, rr, gg, bb, alpha) // left
        writeBorderQuad(idx, inset, -inset, outer, inset, rr, gg, bb, alpha) // right
        drawColoredVertices(GLES30.GL_TRIANGLES, 24)
    }

    private fun writeBorderQuad(
        startIdx: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        r: Float,
        g: Float,
        b: Float,
        a: Float
    ): Int {
        var idx = startIdx
        // Triangle 1: (x0,y0), (x1,y0), (x1,y1)
        vertexFloats[idx++] = x0; vertexFloats[idx++] = y0; vertexFloats[idx++] = r; vertexFloats[idx++] = g; vertexFloats[idx++] = b; vertexFloats[idx++] = a
        vertexFloats[idx++] = x1; vertexFloats[idx++] = y0; vertexFloats[idx++] = r; vertexFloats[idx++] = g; vertexFloats[idx++] = b; vertexFloats[idx++] = a
        vertexFloats[idx++] = x1; vertexFloats[idx++] = y1; vertexFloats[idx++] = r; vertexFloats[idx++] = g; vertexFloats[idx++] = b; vertexFloats[idx++] = a
        // Triangle 2: (x0,y0), (x1,y1), (x0,y1)
        vertexFloats[idx++] = x0; vertexFloats[idx++] = y0; vertexFloats[idx++] = r; vertexFloats[idx++] = g; vertexFloats[idx++] = b; vertexFloats[idx++] = a
        vertexFloats[idx++] = x1; vertexFloats[idx++] = y1; vertexFloats[idx++] = r; vertexFloats[idx++] = g; vertexFloats[idx++] = b; vertexFloats[idx++] = a
        vertexFloats[idx++] = x0; vertexFloats[idx++] = y1; vertexFloats[idx++] = r; vertexFloats[idx++] = g; vertexFloats[idx++] = b; vertexFloats[idx++] = a
        return idx
    }

    private fun drawMotionVectors(
        mvX: Int,
        mvY: Int,
        mvDx: Float,
        mvDy: Float,
        mvL: Float,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        zoom: Float,
        rot: Float,
        cx: Float,
        cy: Float,
        dx: Float,
        dy: Float
    ) {
        val c = cos(rot)
        val s = sin(rot)
        val invZ = 1.0f / max(0.25f, zoom)
        var outIdx = 0
        val maxVerts = vertexFloats.size / 6
        for (iy in 0 until mvY) {
            val ny = (iy + 0.5f) / mvY.toFloat() + mvDy
            for (ix in 0 until mvX) {
                if ((outIdx / 6) + 2 > maxVerts) break
                val nx = (ix + 0.5f) / mvX.toFloat() + mvDx
                val px = (nx - cx) * invZ
                val py = (ny - cy) * invZ
                val wx = (px * c - py * s + cx - dx)
                val wy = (px * s + py * c + cy - dy)
                val vx = (wx - nx) * mvL * 2f
                val vy = (wy - ny) * mvL * 2f

                val x0 = nx * 2f - 1f
                val y0 = (1f - ny) * 2f - 1f
                val x1 = x0 + vx
                val y1 = y0 - vy

                vertexFloats[outIdx++] = x0
                vertexFloats[outIdx++] = y0
                vertexFloats[outIdx++] = r
                vertexFloats[outIdx++] = g
                vertexFloats[outIdx++] = b
                vertexFloats[outIdx++] = a

                vertexFloats[outIdx++] = x1
                vertexFloats[outIdx++] = y1
                vertexFloats[outIdx++] = r
                vertexFloats[outIdx++] = g
                vertexFloats[outIdx++] = b
                vertexFloats[outIdx++] = a * 0.25f
            }
        }
        val count = outIdx / 6
        if (count >= 2) {
            GLES30.glLineWidth(2.0f)
            drawColoredVertices(GLES30.GL_LINES, count)
        }
    }

    private fun drawMilkDropWaveform(
        mode: Int,
        waveMystery: Float,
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
        var outIdx = 0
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
                    val theta = t * 2f * PI.toFloat() + timeSec * 0.25f + waveMystery * 1.5f
                    val radius = (0.38f + mono * 0.28f).coerceIn(0.05f, 0.92f)
                    x = centerX + cos(theta) * radius
                    y = centerY + sin(theta) * radius
                }
                1 -> { // X/Y Stereo Phase Lissajous
                    x = centerX + (l * 0.65f).coerceIn(-0.95f, 0.95f)
                    y = centerY + (rightVal * 0.65f).coerceIn(-0.95f, 0.95f)
                }
                2 -> { // Radial star burst
                    val theta = t * 2f * PI.toFloat() * (1f + abs(waveMystery))
                    val radius = (0.28f + abs(mono) * 0.45f).coerceIn(0.05f, 0.95f)
                    x = centerX + cos(theta) * radius
                    y = centerY + sin(theta) * radius
                }
                3 -> { // Classic horizontal + slope
                    x = t * 1.84f - 0.92f
                    y = centerY + mono * 0.46f + (t - 0.5f) * waveMystery * 0.4f
                }
                4 -> { // Tilted horizon
                    x = t * 1.8f - 0.9f
                    y = centerY + mono * 0.42f + sin(t * 6.28f + timeSec + waveMystery * 3.14f) * 0.05f
                }
                5 -> { // Centered double spiral / spectrum cloud
                    val sIdx2 = ((i + 48) * step) % AudioSpectrumAnalyzer.FFT_SIZE
                    val s2 = 0.5f * (waveL[sIdx2] + waveR[sIdx2]) * waveScale
                    val theta = t * 4f * PI.toFloat() + timeSec * 0.35f + waveMystery * 2.0f
                    val radius = (0.24f + abs(mono + s2) * 0.36f).coerceIn(0.05f, 0.92f)
                    x = centerX + cos(theta) * radius
                    y = centerY + sin(theta) * radius
                }
                else -> { // Centered horizontal oscilloscope
                    x = t * 1.84f - 0.92f
                    y = centerY + mono * 0.48f
                }
            }
            vertexFloats[outIdx++] = x.coerceIn(-1.2f, 1.2f)
            vertexFloats[outIdx++] = y.coerceIn(-1.2f, 1.2f)
            vertexFloats[outIdx++] = r
            vertexFloats[outIdx++] = g
            vertexFloats[outIdx++] = b
            vertexFloats[outIdx++] = a.coerceIn(0.01f, 1f)
        }
        if (additive) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        } else {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
        GLES30.glUniform1f(uLinePointSize, if (drawThick) 5.5f else 3.2f)
        GLES30.glLineWidth(if (drawThick) 4.2f else 2.6f)
        drawColoredVertices(if (useDots) GLES30.GL_POINTS else GLES30.GL_LINE_STRIP, sampleCount)
    }

    private fun drawFullscreenQuad(program: Int, posLoc: Int, uvLoc: Int) {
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

    private fun drawColoredVertices(primitive: Int, vertexCount: Int) {
        if (vertexCount <= 0) return
        val floatCount = min(vertexCount * 6, vertexFloats.size)
        vertexBuffer.position(0)
        vertexBuffer.put(vertexFloats, 0, floatCount)
        vertexBuffer.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glEnableVertexAttribArray(linePosLoc)
        GLES30.glVertexAttribPointer(linePosLoc, 2, GLES30.GL_FLOAT, false, 24, vertexBuffer)
        vertexBuffer.position(2)
        GLES30.glEnableVertexAttribArray(lineColorLoc)
        GLES30.glVertexAttribPointer(lineColorLoc, 4, GLES30.GL_FLOAT, false, 24, vertexBuffer)
        GLES30.glDrawArrays(primitive, 0, floatCount / 6)
        GLES30.glDisableVertexAttribArray(linePosLoc)
        GLES30.glDisableVertexAttribArray(lineColorLoc)
        vertexBuffer.position(0)
    }

    private fun drawTexturedShapeVertices(vertexCount: Int) {
        if (vertexCount <= 0 || texShapePosLoc < 0 || texShapeUvLoc < 0 || texShapeColorLoc < 0) return
        val strideBytes = MilkDropCustomShapeGeometry.FLOATS_PER_VERTEX * 4
        val floatCount = min(
            vertexCount * MilkDropCustomShapeGeometry.FLOATS_PER_VERTEX,
            texturedShapeFloats.size
        )
        texturedShapeBuffer.position(0)
        texturedShapeBuffer.put(texturedShapeFloats, 0, floatCount)
        texturedShapeBuffer.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glEnableVertexAttribArray(texShapePosLoc)
        GLES30.glVertexAttribPointer(
            texShapePosLoc,
            2,
            GLES30.GL_FLOAT,
            false,
            strideBytes,
            texturedShapeBuffer
        )
        texturedShapeBuffer.position(2)
        GLES30.glEnableVertexAttribArray(texShapeUvLoc)
        GLES30.glVertexAttribPointer(
            texShapeUvLoc,
            2,
            GLES30.GL_FLOAT,
            false,
            strideBytes,
            texturedShapeBuffer
        )
        texturedShapeBuffer.position(4)
        GLES30.glEnableVertexAttribArray(texShapeColorLoc)
        GLES30.glVertexAttribPointer(
            texShapeColorLoc,
            4,
            GLES30.GL_FLOAT,
            false,
            strideBytes,
            texturedShapeBuffer
        )
        GLES30.glDrawArrays(
            GLES30.GL_TRIANGLE_FAN,
            0,
            floatCount / MilkDropCustomShapeGeometry.FLOATS_PER_VERTEX
        )
        GLES30.glDisableVertexAttribArray(texShapePosLoc)
        GLES30.glDisableVertexAttribArray(texShapeUvLoc)
        GLES30.glDisableVertexAttribArray(texShapeColorLoc)
        texturedShapeBuffer.position(0)
    }

    private fun ensureFbosAllocated() {
        val scale = quality.renderScale
        val targetW = (surfaceWidth * scale).toInt().coerceIn(128, maxTextureSize)
        val targetH = (surfaceHeight * scale).toInt().coerceIn(128, maxTextureSize)
        if (fboInitialized && targetW == fboWidth && targetH == fboHeight && allocatedScale == scale) {
            return
        }
        deleteFbos()

        fboWidth = targetW
        fboHeight = targetH
        allocatedScale = scale

        GLES30.glGenFramebuffers(2, fboIds, 0)
        GLES30.glGenTextures(2, fboTexIds, 0)

        var allComplete = true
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
            val fbStatus = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            if (fbStatus != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                allComplete = false
                onEngineError("OpenGL FBO allocation incomplete (status=0x${fbStatus.toString(16)})")
                break
            }
            GLES30.glClearColor(0.02f, 0.03f, 0.05f, 1.0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        if (!allComplete) {
            GLES30.glDeleteFramebuffers(2, fboIds, 0)
            GLES30.glDeleteTextures(2, fboTexIds, 0)
            fboIds.fill(0)
            fboTexIds.fill(0)
            fboInitialized = false
            return
        }
        fboInitialized = true
    }

    private fun deleteFbos() {
        if (!fboInitialized) return
        GLES30.glDeleteFramebuffers(2, fboIds, 0)
        GLES30.glDeleteTextures(2, fboTexIds, 0)
        fboIds.fill(0)
        fboTexIds.fill(0)
        fboInitialized = false
    }

    private fun releaseGlResources() {
        textureManager.releaseGlResources()
        deleteFbos()
        val bufs = intArrayOf(quadVbo, warpMeshVbo, warpMeshEbo)
        GLES30.glDeleteBuffers(3, bufs, 0)
        quadVbo = 0
        warpMeshVbo = 0
        warpMeshEbo = 0
        if (warpProgram != 0) {
            GLES30.glDeleteProgram(warpProgram)
            warpProgram = 0
        }
        if (lineProgram != 0) {
            GLES30.glDeleteProgram(lineProgram)
            lineProgram = 0
        }
        if (texturedShapeProgram != 0) {
            GLES30.glDeleteProgram(texturedShapeProgram)
            texturedShapeProgram = 0
        }
        if (compositeProgram != 0) {
            GLES30.glDeleteProgram(compositeProgram)
            compositeProgram = 0
        }
        if (blurProgram != 0) {
            GLES30.glDeleteProgram(blurProgram)
            blurProgram = 0
        }
        if (blurAaProgram != 0) {
            GLES30.glDeleteProgram(blurAaProgram)
            blurAaProgram = 0
        }
    }

    private fun buildProgramWithFallback(
        assetVertex: String?,
        inlineVertex: String,
        assetFragment: String?,
        inlineFragment: String,
        label: String
    ): Int {
        val hasAssetOverride = !assetVertex.isNullOrBlank() || !assetFragment.isNullOrBlank()
        if (hasAssetOverride) {
            val candidateVertex = assetVertex?.takeIf { it.isNotBlank() } ?: inlineVertex
            val candidateFragment = assetFragment?.takeIf { it.isNotBlank() } ?: inlineFragment
            val assetProgram = buildProgram(candidateVertex, candidateFragment, "${label}Asset")
            if (assetProgram != 0) {
                lastShaderError = null
                return assetProgram
            }
            // Clear non-fatal asset compile/link diagnostic before falling back to inline shader
            lastShaderError = null
        }
        return buildProgram(inlineVertex, inlineFragment, label)
    }

    private fun buildOptionalProgram(
        vertexSrc: String?,
        fragmentSrc: String?,
        label: String
    ): Int {
        if (vertexSrc.isNullOrBlank() || fragmentSrc.isNullOrBlank()) return 0
        val savedError = lastShaderError
        val prog = buildProgram(vertexSrc, fragmentSrc, label)
        if (prog == 0) {
            lastShaderError = savedError
        }
        return prog
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String, label: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc, "$label.VS")
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc, "$label.FS")
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
            return 0
        }
        val prog = GLES30.glCreateProgram()
        if (prog == 0) {
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            lastShaderError = "$label glCreateProgram returned 0"
            return 0
        }
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(prog).orEmpty().trim()
            lastShaderError = "$label program link failed${if (log.isNotEmpty()) ": $log" else ""}"
            GLES30.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String, label: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            lastShaderError = "$label glCreateShader returned 0"
            return 0
        }
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader).orEmpty().trim()
            lastShaderError = "$label compile failed${if (log.isNotEmpty()) ": $log" else ""}"
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private companion object {
        const val MESH_COLS = 24
        const val MESH_ROWS = 18

        const val QUAD_VERTEX_SHADER = """#version 300 es
            in vec2 aPos;
            in vec2 aUv;
            out vec2 vUv;
            out vec2 vScreenUv;
            void main() {
                vUv = aUv;
                vScreenUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        const val WARP_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            in vec2 vUv;
            in vec2 vScreenUv;
            out vec4 fragColor;

            uniform sampler2D uPrevTex;
            uniform float uTime;
            uniform float uZoom;
            uniform float uZoomExp;
            uniform float uRot;
            uniform vec2 uCenter;
            uniform vec2 uOffset;
            uniform vec2 uStretch;
            uniform float uWarp;
            uniform float uWarpSpeed;
            uniform float uWarpScale;
            uniform float uDecay;
            uniform int uDarkenCenter;
            uniform int uTexWrap;
            uniform int uUseVertexUv;
            uniform float uDesaturate;
            uniform vec2 uTouchPos;
            uniform float uTouchEnergy;

            void main() {
                vec2 uv;
                if (uUseVertexUv == 1) {
                    uv = vUv;
                } else {
                    vec2 centerGl = vec2(uCenter.x, 1.0 - uCenter.y);
                    float rad = length(vScreenUv - vec2(0.5)) * 2.0;
                    float effZoom = pow(max(0.25, uZoom), pow(max(0.1, uZoomExp), rad * 2.0 - 1.0));
                    vec2 p = vScreenUv - centerGl;
                    p = vec2(p.x / max(0.25, uStretch.x), p.y / max(0.25, uStretch.y));
                    p /= max(0.25, effZoom);

                    float c = cos(uRot);
                    float s = sin(uRot);
                    vec2 rotated = vec2(p.x * c - p.y * s, p.x * s + p.y * c);
                    uv = rotated + centerGl - vec2(uOffset.x, -uOffset.y);

                    if (uWarp > 0.0001) {
                        float t = uTime * uWarpSpeed * 0.45;
                        float ws = uWarpScale * 4.0;
                        vec2 warpOffset = vec2(
                            sin(uv.y * ws + t) * cos(uv.x * ws * 0.7 - t * 0.8),
                            cos(uv.x * ws - t * 0.9) * sin(uv.y * ws * 0.7 + t * 0.7)
                        );
                        uv += warpOffset * (uWarp * 0.012);
                    }
                }

                if (uTouchEnergy > 0.01) {
                    vec2 dTouch = uv - uTouchPos;
                    float dist = length(dTouch);
                    float ripple = sin(dist * 28.0 - uTime * 9.0) * exp(-dist * 7.5);
                    uv += normalize(dTouch + vec2(0.0001)) * ripple * uTouchEnergy * 0.028;
                }

                if (uTexWrap == 0) {
                    uv = clamp(uv, vec2(0.001), vec2(0.999));
                }

                vec3 col = texture(uPrevTex, uv).rgb * uDecay;

                if (uDesaturate > 0.001) {
                    float lum = dot(col, vec3(0.299, 0.587, 0.114));
                    col = mix(col, vec3(lum), uDesaturate);
                }

                if (uDarkenCenter == 1) {
                    float d = length(vScreenUv - vec2(0.5));
                    col *= smoothstep(0.0, 0.36, d) * 0.96 + 0.04;
                }

                if (uTouchEnergy > 0.02) {
                    float glow = exp(-length(vScreenUv - uTouchPos) * 18.0) * uTouchEnergy * 0.25;
                    col += vec3(0.34, 0.80, 0.95) * glow;
                }

                fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
            }
        """

        const val COMPOSITE_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            in vec2 vUv;
            in vec2 vScreenUv;
            out vec4 fragColor;

            uniform sampler2D uMainTex;
            uniform vec2 uTexelSize;
            uniform float uGamma;
            uniform float uBrightness;
            uniform int uBrighten;
            uniform int uDarken;
            uniform int uInvert;
            uniform int uSolarize;
            uniform float uEchoAlpha;
            uniform float uEchoZoom;
            uniform int uEchoOrient;
            uniform int uMirrorX;
            uniform int uKaleidoFins;
            uniform int uEdgeGlow;
            uniform float uEdgeGain;
            uniform int uSwizzleBgr;
            uniform float uCompMult;
            uniform float uCompBias;
            uniform float uTime;

            vec2 applyKaleido(vec2 uv, int fins) {
                vec2 d = uv - vec2(0.5);
                float r = length(d);
                float a = atan(d.y, d.x) / 6.2831853 + uTime * 0.025;
                float sector = 1.0 / float(fins);
                a = abs(fract(a * float(fins)) / float(fins) - 0.5 * sector) * 6.2831853;
                return clamp(vec2(0.5) + vec2(cos(a), sin(a)) * r * 0.85, vec2(0.0), vec2(1.0));
            }

            void main() {
                vec2 sampleUv = vUv;
                if (uKaleidoFins > 0) {
                    sampleUv = applyKaleido(sampleUv, uKaleidoFins);
                }

                vec3 col = texture(uMainTex, sampleUv).rgb;

                if (uEdgeGlow == 1) {
                    vec3 blurCol = (
                        texture(uMainTex, sampleUv + vec2(uTexelSize.x * 2.5, 0.0)).rgb +
                        texture(uMainTex, sampleUv - vec2(uTexelSize.x * 2.5, 0.0)).rgb +
                        texture(uMainTex, sampleUv + vec2(0.0, uTexelSize.y * 2.5)).rgb +
                        texture(uMainTex, sampleUv - vec2(0.0, uTexelSize.y * 2.5)).rgb
                    ) * 0.25;
                    col = abs(blurCol - col) * uEdgeGain;
                }

                if (uMirrorX == 1) {
                    vec3 mirrored = texture(uMainTex, vec2(1.0 - sampleUv.x, sampleUv.y)).rgb;
                    if (uSwizzleBgr == 1) {
                        mirrored = mirrored.bgr;
                    }
                    col = clamp(col + mirrored * 0.85, 0.0, 1.0);
                } else if (uSwizzleBgr == 1) {
                    col = col.bgr;
                }

                if (uEchoAlpha > 0.001) {
                    vec2 echoUv = (sampleUv - vec2(0.5)) / max(0.25, uEchoZoom) + vec2(0.5);
                    if (uEchoOrient == 1 || uEchoOrient == 3) echoUv.x = 1.0 - echoUv.x;
                    if (uEchoOrient == 2 || uEchoOrient == 3) echoUv.y = 1.0 - echoUv.y;
                    vec3 echoCol = texture(uMainTex, clamp(echoUv, 0.0, 1.0)).rgb;
                    col = mix(col, max(col, echoCol), uEchoAlpha);
                }

                col = clamp(col * uCompMult + vec3(uCompBias), 0.0, 1.0);

                if (uBrighten == 1) {
                    col = sqrt(max(col, vec3(0.0)));
                }
                if (uDarken == 1) {
                    col = col * col;
                }
                if (uInvert == 1) {
                    col = vec3(1.0) - col;
                }
                if (uSolarize == 1) {
                    col = abs(col - vec3(0.5)) * 2.0;
                }

                col = pow(max(col, vec3(0.0001)), vec3(1.0 / clamp(uGamma, 0.3, 4.0)));
                col *= uBrightness;

                fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
            }
        """

        const val LINE_VERTEX_SHADER = """#version 300 es
            in vec2 aPos;
            in vec4 aColor;
            uniform float uPointSize;
            out vec4 vColor;
            void main() {
                vColor = aColor;
                gl_PointSize = max(1.0, uPointSize);
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        const val LINE_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in vec4 vColor;
            out vec4 fragColor;
            void main() {
                fragColor = vColor;
            }
        """

        const val TEXTURED_SHAPE_VERTEX_SHADER = """#version 300 es
            in vec2 aPos;
            in vec2 aUv;
            in vec4 aColor;
            out vec2 vUv;
            out vec4 vColor;
            void main() {
                vUv = aUv;
                vColor = aColor;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        const val TEXTURED_SHAPE_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            in vec2 vUv;
            in vec4 vColor;
            uniform sampler2D uShapeTex;
            out vec4 fragColor;
            void main() {
                vec4 texSample = texture(uShapeTex, vUv);
                fragColor = vec4(texSample.rgb * vColor.rgb, texSample.a * vColor.a);
            }
        """
    }
}
