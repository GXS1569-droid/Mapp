package com.auralis.audio.visualization

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.OscilloscopeTelemetry
import com.auralis.audio.domain.model.VisualizationEngineMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Production OpenGL ES 3.0 renderer for Auralis's dual-mode Dual-Beam / Vectorscope Oscilloscope:
 * - [VisualizationEngineMode.CLASSIC_OSCILLOSCOPE] (Triggered X-T time-domain waveform)
 * - [VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE] (Stereo XY Lissajous vectorscope)
 *
 * Uses screen-space anti-aliased capsule quads for razor-sharp, uniform trace thickness across
 * all Android GPUs, ping-pong persistence FBOs with `GL_MAX` accumulation and time-accurate decay,
 * controlled multi-tap phosphor bloom, and calibrated major/minor graticules.
 *
 * Performs zero heap allocations in the per-frame render loop.
 */
class AuralisOscilloscopeGlRenderer(
    private val spectrumAnalyzer: AudioSpectrumAnalyzer,
    private val onTelemetryUpdate: (OscilloscopeTelemetry) -> Unit,
    private val onEngineError: (String?) -> Unit
) : GLSurfaceView.Renderer {

    companion object {
        private const val QUAD_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aUv;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        private const val DECAY_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uPrevTex;
            uniform float uDecay;
            in vec2 vUv;
            out vec4 fragColor;
            void main() {
                vec4 prev = texture(uPrevTex, vUv);
                vec3 decayed = max(vec3(0.0), prev.rgb * uDecay - vec3(0.0058));
                float a = max(0.0, prev.a * uDecay - 0.0058);
                fragColor = vec4(decayed, a);
            }
        """

        private const val CAPSULE_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aLocal;
            layout(location = 2) in vec2 aSegMeta;
            out vec2 vLocal;
            out vec2 vSegMeta;
            void main() {
                vLocal = aLocal;
                vSegMeta = aSegMeta;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        private const val CAPSULE_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform vec3 uColor;
            uniform float uBrightness;
            uniform float uHaloStrength;
            in vec2 vLocal;
            in vec2 vSegMeta;
            out vec4 fragColor;
            void main() {
                float segLen = vSegMeta.x;
                float radius = vSegMeta.y;
                float clampedU = clamp(vLocal.x, 0.0, segLen);
                float dist = length(vec2(vLocal.x - clampedU, vLocal.y));

                float coreEdge = max(0.20, radius);
                float body = 1.0 - smoothstep(max(0.10, coreEdge - 0.85), coreEdge + 0.95, dist);
                float hotCenter = 1.0 - smoothstep(0.0, max(0.35, coreEdge * 0.65), dist);

                float haloSigma = max(1.2, coreEdge + 1.45);
                float halo = exp(-(dist * dist) / (haloSigma * haloSigma)) * uHaloStrength;

                float intensity = clamp((body + halo) * uBrightness, 0.0, 1.4);
                vec3 tinted = mix(uColor, vec3(1.0), hotCenter * 0.34);
                vec3 rgb = clamp(tinted * intensity, vec3(0.0), vec3(1.0));
                float alpha = clamp(body + halo * 0.85, 0.0, 1.0);
                if (alpha <= 0.002 && dot(rgb, rgb) <= 0.0001) discard;
                fragColor = vec4(rgb, alpha);
            }
        """

        private const val COMPOSITE_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uTraceTex;
            uniform vec2 uTexelSize;
            uniform float uGlowIntensity;
            uniform float uBrightness;
            in vec2 vUv;
            out vec4 fragColor;
            void main() {
                vec3 center = texture(uTraceTex, vUv).rgb;
                vec2 step1 = uTexelSize * 2.2;
                vec2 step2 = uTexelSize * 4.8;

                vec3 bloom = vec3(0.0);
                bloom += texture(uTraceTex, vUv + vec2(step1.x, 0.0)).rgb;
                bloom += texture(uTraceTex, vUv - vec2(step1.x, 0.0)).rgb;
                bloom += texture(uTraceTex, vUv + vec2(0.0, step1.y)).rgb;
                bloom += texture(uTraceTex, vUv - vec2(0.0, step1.y)).rgb;
                bloom += texture(uTraceTex, vUv + step2).rgb * 0.65;
                bloom += texture(uTraceTex, vUv - step2).rgb * 0.65;
                bloom += texture(uTraceTex, vUv + vec2(step2.x, -step2.y)).rgb * 0.65;
                bloom += texture(uTraceTex, vUv + vec2(-step2.x, step2.y)).rgb * 0.65;
                bloom *= (1.0 / 6.6);

                vec3 combined = center * uBrightness + bloom * (uGlowIntensity * 0.92 * uBrightness);
                // Soft shoulder to prevent clipped white blowout on overlapping phosphor passes
                vec3 finalRgb = combined / (vec3(1.0) + combined * 0.22);
                fragColor = vec4(clamp(finalRgb, vec3(0.0), vec3(1.0)), 1.0);
            }
        """

        private const val GRATICULE_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in float aAlpha;
            out float vAlpha;
            void main() {
                vAlpha = aAlpha;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        private const val GRATICULE_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform vec3 uGridColor;
            uniform float uGridBrightness;
            in float vAlpha;
            out vec4 fragColor;
            void main() {
                float a = clamp(vAlpha * uGridBrightness, 0.0, 0.95);
                fragColor = vec4(uGridColor, a);
            }
        """
    }

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var mode: VisualizationEngineMode = VisualizationEngineMode.CLASSIC_OSCILLOSCOPE

    @Volatile
    var targetFps: Int = 60

    @Volatile
    var settings: OscilloscopeSettings = OscilloscopeSettings()

    @Volatile
    private var pendingClearPersistence: Boolean = false

    private val classicProcessor = ClassicOscilloscopeProcessor()
    private val stereoXyProcessor = StereoXyOscilloscopeProcessor()
    private val classicOutput = ClassicTraceOutput()
    private val stereoXyOutput = StereoXyTraceOutput()

    // Pre-allocated audio snapshot arrays (zero GC pressure per frame)
    private val leftSamples = FloatArray(AudioSpectrumAnalyzer.RING_SIZE)
    private val rightSamples = FloatArray(AudioSpectrumAnalyzer.RING_SIZE)
    private val snapshotMeta = StereoSnapshotMeta()
    private var lastXyFrameIndex: Long = -1L
    private var lastXyEpoch: Int = -1
    private var lastXyMetrics: OscilloscopeSignalMetrics = OscilloscopeSignalMetrics()

    // Pre-allocated geometry buffers
    private val capsuleVertices = FloatArray(OscilloscopeCapsuleBuilder.MAX_VERTICES * OscilloscopeCapsuleBuilder.FLOATS_PER_VERTEX)
    private val capsuleIndices = ShortArray(OscilloscopeCapsuleBuilder.MAX_INDICES)
    private val capsuleVertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(capsuleVertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    private val capsuleIndexBuffer: ShortBuffer = ByteBuffer
        .allocateDirect(capsuleIndices.size * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()

    private val graticuleVertices = FloatArray(OscilloscopeGraticuleBuilder.MAX_VERTICES * OscilloscopeGraticuleBuilder.FLOATS_PER_VERTEX)
    private val graticuleVertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(graticuleVertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private val quadBuffer: FloatBuffer = ByteBuffer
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

    // GL state
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var fboWidth = 0
    private var fboHeight = 0
    private var maxTextureSize = 2048

    private val fboIds = IntArray(2)
    private val fboTexIds = IntArray(2)
    private var readIndex = 0
    private var fboInitialized = false

    private var decayProgram = 0
    private var capsuleProgram = 0
    private var compositeProgram = 0
    private var graticuleProgram = 0

    private var quadVbo = 0
    private var capsuleVbo = 0
    private var capsuleEbo = 0
    private var graticuleVbo = 0

    // Cached GL locations
    private var decayPosLoc = -1
    private var decayUvLoc = -1
    private var uDecayPrevTex = -1
    private var uDecayFactor = -1

    private var capPosLoc = -1
    private var capLocalLoc = -1
    private var capMetaLoc = -1
    private var uCapColor = -1
    private var uCapBrightness = -1
    private var uCapHalo = -1

    private var compPosLoc = -1
    private var compUvLoc = -1
    private var uCompTraceTex = -1
    private var uCompTexelSize = -1
    private var uCompGlow = -1
    private var uCompBrightness = -1

    private var gratPosLoc = -1
    private var gratAlphaLoc = -1
    private var uGratColor = -1
    private var uGratBrightness = -1

    // Frame timing & telemetry throttling
    private var lastFrameNs = 0L
    private var fpsWindowStartNs = 0L
    private var fpsCounter = 0
    private var measuredFps = 0
    private var lastTelemetryDispatchMs = 0L

    fun clearPersistence() {
        pendingClearPersistence = true
        lastXyFrameIndex = -1L
        lastXyEpoch = -1
        lastXyMetrics = OscilloscopeSignalMetrics()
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
        releaseGlResources()
        surfaceWidth = max(1, widthPx)
        surfaceHeight = max(1, heightPx)

        val maxTexArr = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexArr, 0)
        maxTextureSize = max(512, maxTexArr[0])

        val err = compilePrograms()
        if (err != null) {
            onEngineError(err)
            return
        }

        createStaticAndDynamicBuffers()
        allocateOrResizeFbos()
        pendingClearPersistence = true
        lastFrameNs = System.nanoTime()
        fpsWindowStartNs = lastFrameNs
        fpsCounter = 0
        onEngineError(null)
    }

    fun onSurfaceChangedInternal(widthPx: Int, heightPx: Int) {
        surfaceWidth = max(1, widthPx)
        surfaceHeight = max(1, heightPx)
        allocateOrResizeFbos()
        pendingClearPersistence = true
    }

    fun onDrawFrameInternal() {
        val frameStartNs = System.nanoTime()
        val dtMs = if (lastFrameNs > 0L) {
            ((frameStartNs - lastFrameNs) / 1_000_000.0).toFloat().coerceIn(1f, 100f)
        } else {
            16.67f
        }
        lastFrameNs = frameStartNs

        fpsCounter++
        val elapsedFpsNs = frameStartNs - fpsWindowStartNs
        if (elapsedFpsNs >= 1_000_000_000L) {
            measuredFps = ((fpsCounter * 1_000_000_000.0) / elapsedFpsNs.toDouble()).roundToInt()
            fpsCounter = 0
            fpsWindowStartNs = frameStartNs
        }

        val s = settings.sanitized()
        val bg = s.backgroundTheme
        val activeMode = mode

        if (surfaceWidth <= 0 || surfaceHeight <= 0 || capsuleProgram == 0 || graticuleProgram == 0) {
            GLES30.glClearColor(bg.red, bg.green, bg.blue, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        if (!enabled) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            GLES30.glClearColor(bg.red, bg.green, bg.blue, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            drawGraticule(s, activeMode)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            GLES30.glUseProgram(0)
            dispatchTelemetry(
                metrics = OscilloscopeSignalMetrics(),
                triggered = false,
                triggerOffset = 0,
                sampleRateHz = spectrumAnalyzer.currentSampleRateHz(),
                isActiveSignal = false,
                effectiveTimebaseMsPerDiv = 0f,
                force = true
            )
            return
        }

        if (pendingClearPersistence) {
            clearPersistenceFbos()
            pendingClearPersistence = false
        }

        val isClassic = activeMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
        val metrics: OscilloscopeSignalMetrics
        val triggered: Boolean
        val triggerOffset: Int
        val sampleRateHz: Int
        val isActiveSignal: Boolean
        val effectiveTimebaseMsPerDiv: Float
        val shouldDrawXy: Boolean

        if (isClassic) {
            val activeSrHint = spectrumAnalyzer.currentSampleRateHz()
            val neededWindow = classicProcessor.computeDisplaySampleCount(
                timebaseMsPerDiv = s.timebaseMsPerDiv,
                sampleRateHz = activeSrHint
            )
            // Read enough margin for trigger lookback at high sample rates (up to 192 kHz)
            val requestFrames = min(
                AudioSpectrumAnalyzer.RING_SIZE - 256,
                max(4096, neededWindow * 4)
            )
            val avail = spectrumAnalyzer.readLatestStereoWindow(
                requestedFrames = requestFrames,
                outLeft = leftSamples,
                outRight = rightSamples,
                outMeta = snapshotMeta
            )
            sampleRateHz = snapshotMeta.sampleRateHz
            isActiveSignal = snapshotMeta.isActiveSignal
            classicProcessor.process(
                left = leftSamples,
                right = rightSamples,
                availableFrames = avail,
                sampleRateHz = sampleRateHz,
                settings = s,
                out = classicOutput
            )
            metrics = classicOutput.metrics
            triggered = classicOutput.triggered
            triggerOffset = classicOutput.triggerSampleOffset
            effectiveTimebaseMsPerDiv = classicOutput.effectiveTimebaseMsPerDiv
            shouldDrawXy = false
        } else {
            val avail = spectrumAnalyzer.readStereoDeltaWindow(
                lastFrameIndex = lastXyFrameIndex,
                lastEpoch = lastXyEpoch,
                maxFrames = StereoXyOscilloscopeProcessor.MAX_POINTS,
                defaultSeedFrames = 1024,
                outLeft = leftSamples,
                outRight = rightSamples,
                outMeta = snapshotMeta
            )
            lastXyFrameIndex = snapshotMeta.endFrameIndex
            lastXyEpoch = snapshotMeta.streamEpoch
            sampleRateHz = snapshotMeta.sampleRateHz
            isActiveSignal = snapshotMeta.isActiveSignal
            if (avail > 0) {
                stereoXyProcessor.process(
                    left = leftSamples,
                    right = rightSamples,
                    frameCount = avail,
                    sampleRateHz = sampleRateHz,
                    viewportWidth = surfaceWidth,
                    viewportHeight = surfaceHeight,
                    settings = s,
                    out = stereoXyOutput
                )
                lastXyMetrics = stereoXyOutput.metrics
                metrics = stereoXyOutput.metrics
                shouldDrawXy = stereoXyOutput.pointCount > 0
            } else if (isActiveSignal) {
                // Between audio buffer callbacks on 90/120 Hz displays: decay phosphor without
                // emitting a synthetic (0, 0) center dot or zeroing telemetry metrics.
                metrics = lastXyMetrics
                shouldDrawXy = false
            } else {
                lastXyFrameIndex = -1L
                lastXyEpoch = -1
                lastXyMetrics = OscilloscopeSignalMetrics()
                metrics = lastXyMetrics
                shouldDrawXy = false
            }
            triggered = false
            triggerOffset = 0
            effectiveTimebaseMsPerDiv = 0f
        }

        val primaryColor = s.effectivePrimaryArgb()
        val secondaryColor = s.effectiveSecondaryArgb()

        if (fboInitialized && decayProgram != 0 && compositeProgram != 0) {
            val writeIndex = 1 - readIndex
            val prevTexId = fboTexIds[readIndex]
            val targetFboId = fboIds[writeIndex]

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, targetFboId)
            GLES30.glViewport(0, 0, fboWidth, fboHeight)

            // 1. Decay previous phosphor persistence buffer into targetFboId
            val decayFactor = OscilloscopePersistenceMath.computeDecayFactor(
                dtMs = dtMs,
                persistenceDurationMs = s.persistenceDurationMs,
                decayStrength = s.decayStrength
            )
            if (decayFactor <= 0.001f) {
                GLES30.glClearColor(0f, 0f, 0f, 0f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            } else {
                GLES30.glDisable(GLES30.GL_BLEND)
                drawDecayPass(prevTexId, decayFactor)
            }

            // 2. Deposit new trace pass using GL_MAX so intersections never clip to white
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendEquation(GLES30.GL_MAX)
            GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)

            if (isClassic) {
                if (classicOutput.drawSecondary) {
                    drawPolylineTrace(
                        xs = classicOutput.secondaryX,
                        ys = classicOutput.secondaryY,
                        pointCount = classicOutput.pointCount,
                        argb = secondaryColor,
                        thicknessPx = s.traceThicknessPx,
                        brightness = 1.0f,
                        haloStrength = 0.25f + s.glowIntensity * 0.35f,
                        targetW = fboWidth,
                        targetH = fboHeight
                    )
                }
                drawPolylineTrace(
                    xs = classicOutput.primaryX,
                    ys = classicOutput.primaryY,
                    pointCount = classicOutput.pointCount,
                    argb = primaryColor,
                    thicknessPx = s.traceThicknessPx,
                    brightness = 1.0f,
                    haloStrength = 0.28f + s.glowIntensity * 0.40f,
                    targetW = fboWidth,
                    targetH = fboHeight
                )
            } else if (shouldDrawXy) {
                drawPolylineTrace(
                    xs = stereoXyOutput.xNdc,
                    ys = stereoXyOutput.yNdc,
                    pointCount = stereoXyOutput.pointCount,
                    argb = primaryColor,
                    thicknessPx = s.traceThicknessPx,
                    brightness = 1.0f,
                    haloStrength = 0.28f + s.glowIntensity * 0.42f,
                    targetW = fboWidth,
                    targetH = fboHeight
                )
            }

            GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
            readIndex = writeIndex

            // 3. Composite background + calibrated graticule + bloomed trace to default framebuffer
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glClearColor(bg.red, bg.green, bg.blue, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

            drawGraticule(s, activeMode)
            drawCompositePass(
                traceTexId = fboTexIds[readIndex],
                glowIntensity = s.glowIntensity,
                brightness = s.traceBrightness
            )
        } else {
            // Safe direct-to-screen fallback if FBO creation failed on constrained GPUs
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            GLES30.glClearColor(bg.red, bg.green, bg.blue, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

            drawGraticule(s, activeMode)

            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

            if (isClassic) {
                if (classicOutput.drawSecondary) {
                    drawPolylineTrace(
                        xs = classicOutput.secondaryX,
                        ys = classicOutput.secondaryY,
                        pointCount = classicOutput.pointCount,
                        argb = secondaryColor,
                        thicknessPx = s.traceThicknessPx,
                        brightness = s.traceBrightness,
                        haloStrength = 0.25f + s.glowIntensity * 0.35f,
                        targetW = surfaceWidth,
                        targetH = surfaceHeight
                    )
                }
                drawPolylineTrace(
                    xs = classicOutput.primaryX,
                    ys = classicOutput.primaryY,
                    pointCount = classicOutput.pointCount,
                    argb = primaryColor,
                    thicknessPx = s.traceThicknessPx,
                    brightness = s.traceBrightness,
                    haloStrength = 0.28f + s.glowIntensity * 0.40f,
                    targetW = surfaceWidth,
                    targetH = surfaceHeight
                )
            } else if (shouldDrawXy) {
                drawPolylineTrace(
                    xs = stereoXyOutput.xNdc,
                    ys = stereoXyOutput.yNdc,
                    pointCount = stereoXyOutput.pointCount,
                    argb = primaryColor,
                    thicknessPx = s.traceThicknessPx,
                    brightness = s.traceBrightness,
                    haloStrength = 0.28f + s.glowIntensity * 0.42f,
                    targetW = surfaceWidth,
                    targetH = surfaceHeight
                )
            }
            GLES30.glDisable(GLES30.GL_BLEND)
        }

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glUseProgram(0)

        dispatchTelemetry(
            metrics = metrics,
            triggered = triggered,
            triggerOffset = triggerOffset,
            sampleRateHz = sampleRateHz,
            isActiveSignal = isActiveSignal,
            effectiveTimebaseMsPerDiv = effectiveTimebaseMsPerDiv
        )

        paceFrameRate(frameStartNs)
    }

    fun onSurfaceDestroyedInternal() {
        releaseGlResources()
    }

    fun releaseGlResources() {
        if (fboIds[0] != 0 || fboIds[1] != 0) {
            GLES30.glDeleteFramebuffers(2, fboIds, 0)
            fboIds.fill(0)
        }
        if (fboTexIds[0] != 0 || fboTexIds[1] != 0) {
            GLES30.glDeleteTextures(2, fboTexIds, 0)
            fboTexIds.fill(0)
        }
        fboInitialized = false

        val vbos = intArrayOf(quadVbo, capsuleVbo, capsuleEbo, graticuleVbo)
        for (id in vbos) {
            if (id != 0) GLES30.glDeleteBuffers(1, intArrayOf(id), 0)
        }
        quadVbo = 0
        capsuleVbo = 0
        capsuleEbo = 0
        graticuleVbo = 0

        val progs = intArrayOf(decayProgram, capsuleProgram, compositeProgram, graticuleProgram)
        for (p in progs) {
            if (p != 0) GLES30.glDeleteProgram(p)
        }
        decayProgram = 0
        capsuleProgram = 0
        compositeProgram = 0
        graticuleProgram = 0
    }

    private fun drawDecayPass(prevTexId: Int, decayFactor: Float) {
        GLES30.glUseProgram(decayProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, prevTexId)
        GLES30.glUniform1i(uDecayPrevTex, 0)
        GLES30.glUniform1f(uDecayFactor, decayFactor)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(decayPosLoc)
        GLES30.glVertexAttribPointer(decayPosLoc, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(decayUvLoc)
        GLES30.glVertexAttribPointer(decayUvLoc, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(decayPosLoc)
        GLES30.glDisableVertexAttribArray(decayUvLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun drawPolylineTrace(
        xs: FloatArray,
        ys: FloatArray,
        pointCount: Int,
        argb: Long,
        thicknessPx: Float,
        brightness: Float,
        haloStrength: Float,
        targetW: Int,
        targetH: Int
    ) {
        val indexCount = OscilloscopeCapsuleBuilder.buildPolylineCapsules(
            xs = xs,
            ys = ys,
            pointCount = pointCount,
            viewportWidth = targetW,
            viewportHeight = targetH,
            traceThicknessPx = thicknessPx,
            outVertices = capsuleVertices,
            outIndices = capsuleIndices
        )
        if (indexCount <= 0) return

        val vertexFloatsCount = (indexCount / 6) * 4 * OscilloscopeCapsuleBuilder.FLOATS_PER_VERTEX
        capsuleVertexBuffer.clear()
        capsuleVertexBuffer.put(capsuleVertices, 0, vertexFloatsCount)
        capsuleVertexBuffer.position(0)

        capsuleIndexBuffer.clear()
        capsuleIndexBuffer.put(capsuleIndices, 0, indexCount)
        capsuleIndexBuffer.position(0)

        val r = ((argb shr 16) and 0xFFL) / 255f
        val g = ((argb shr 8) and 0xFFL) / 255f
        val b = (argb and 0xFFL) / 255f

        GLES30.glUseProgram(capsuleProgram)
        GLES30.glUniform3f(uCapColor, r, g, b)
        GLES30.glUniform1f(uCapBrightness, brightness)
        GLES30.glUniform1f(uCapHalo, haloStrength)

        val strideBytes = OscilloscopeCapsuleBuilder.FLOATS_PER_VERTEX * 4
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, capsuleVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vertexFloatsCount * 4, capsuleVertexBuffer)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, capsuleEbo)
        GLES30.glBufferSubData(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0, indexCount * 2, capsuleIndexBuffer)

        GLES30.glEnableVertexAttribArray(capPosLoc)
        GLES30.glVertexAttribPointer(capPosLoc, 2, GLES30.GL_FLOAT, false, strideBytes, 0)
        GLES30.glEnableVertexAttribArray(capLocalLoc)
        GLES30.glVertexAttribPointer(capLocalLoc, 2, GLES30.GL_FLOAT, false, strideBytes, 8)
        GLES30.glEnableVertexAttribArray(capMetaLoc)
        GLES30.glVertexAttribPointer(capMetaLoc, 2, GLES30.GL_FLOAT, false, strideBytes, 16)

        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)

        GLES30.glDisableVertexAttribArray(capPosLoc)
        GLES30.glDisableVertexAttribArray(capLocalLoc)
        GLES30.glDisableVertexAttribArray(capMetaLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawGraticule(s: OscilloscopeSettings, activeMode: VisualizationEngineMode) {
        val vertexCount = if (activeMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
            OscilloscopeGraticuleBuilder.buildClassicGraticule(s, graticuleVertices)
        } else {
            OscilloscopeGraticuleBuilder.buildStereoXyGraticule(
                viewportWidth = surfaceWidth,
                viewportHeight = surfaceHeight,
                settings = s,
                outVertices = graticuleVertices
            )
        }
        if (vertexCount <= 0) return

        val floatsCount = vertexCount * OscilloscopeGraticuleBuilder.FLOATS_PER_VERTEX
        graticuleVertexBuffer.clear()
        graticuleVertexBuffer.put(graticuleVertices, 0, floatsCount)
        graticuleVertexBuffer.position(0)

        val bg = s.backgroundTheme
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        GLES30.glUseProgram(graticuleProgram)
        GLES30.glUniform3f(uGratColor, bg.gridRed * 2.1f, bg.gridGreen * 2.1f, bg.gridBlue * 2.1f)
        GLES30.glUniform1f(uGratBrightness, s.gridBrightness.coerceIn(0.05f, 1.0f))

        val strideBytes = OscilloscopeGraticuleBuilder.FLOATS_PER_VERTEX * 4
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, graticuleVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, floatsCount * 4, graticuleVertexBuffer)

        GLES30.glEnableVertexAttribArray(gratPosLoc)
        GLES30.glVertexAttribPointer(gratPosLoc, 2, GLES30.GL_FLOAT, false, strideBytes, 0)
        GLES30.glEnableVertexAttribArray(gratAlphaLoc)
        GLES30.glVertexAttribPointer(gratAlphaLoc, 1, GLES30.GL_FLOAT, false, strideBytes, 8)

        GLES30.glDrawArrays(GLES30.GL_LINES, 0, vertexCount)

        GLES30.glDisableVertexAttribArray(gratPosLoc)
        GLES30.glDisableVertexAttribArray(gratAlphaLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawCompositePass(traceTexId: Int, glowIntensity: Float, brightness: Float) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
        // Screen blend composites phosphor over background & graticule without clipping to flat white
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_COLOR)

        GLES30.glUseProgram(compositeProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, traceTexId)
        GLES30.glUniform1i(uCompTraceTex, 0)
        GLES30.glUniform2f(uCompTexelSize, 1f / fboWidth.coerceAtLeast(1), 1f / fboHeight.coerceAtLeast(1))
        GLES30.glUniform1f(uCompGlow, glowIntensity.coerceIn(0f, 1f))
        GLES30.glUniform1f(uCompBrightness, brightness.coerceIn(0.4f, 1.6f))

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(compPosLoc)
        GLES30.glVertexAttribPointer(compPosLoc, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(compUvLoc)
        GLES30.glVertexAttribPointer(compUvLoc, 2, GLES30.GL_FLOAT, false, 16, 8)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(compPosLoc)
        GLES30.glDisableVertexAttribArray(compUvLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun allocateOrResizeFbos() {
        val w = surfaceWidth.coerceAtLeast(1)
        val h = surfaceHeight.coerceAtLeast(1)
        val maxDim = min(maxTextureSize, 2048).toFloat()
        val scale = if (max(w, h) > maxDim) maxDim / max(w, h).toFloat() else 1f
        val targetW = (w * scale).roundToInt().coerceAtLeast(64)
        val targetH = (h * scale).roundToInt().coerceAtLeast(64)

        if (fboInitialized && targetW == fboWidth && targetH == fboHeight) return

        if (fboIds[0] != 0 || fboIds[1] != 0) {
            GLES30.glDeleteFramebuffers(2, fboIds, 0)
            fboIds.fill(0)
        }
        if (fboTexIds[0] != 0 || fboTexIds[1] != 0) {
            GLES30.glDeleteTextures(2, fboTexIds, 0)
            fboTexIds.fill(0)
        }

        fboWidth = targetW
        fboHeight = targetH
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
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIds[i])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D,
                fboTexIds[i],
                0
            )
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
                GLES30.glDeleteFramebuffers(2, fboIds, 0)
                fboIds.fill(0)
                GLES30.glDeleteTextures(2, fboTexIds, 0)
                fboTexIds.fill(0)
                fboInitialized = false
                return
            }
        }

        clearPersistenceFbos()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        readIndex = 0
        fboInitialized = true
    }

    private fun clearPersistenceFbos() {
        if (fboIds[0] == 0 && fboIds[1] == 0) return
        for (i in 0..1) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIds[i])
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun createStaticAndDynamicBuffers() {
        val ids = IntArray(4)
        GLES30.glGenBuffers(4, ids, 0)
        quadVbo = ids[0]
        capsuleVbo = ids[1]
        capsuleEbo = ids[2]
        graticuleVbo = ids[3]

        quadBuffer.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 4 * 4 * 4, quadBuffer, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, capsuleVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, capsuleVertices.size * 4, null, GLES30.GL_DYNAMIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, capsuleEbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, capsuleIndices.size * 2, null, GLES30.GL_DYNAMIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, graticuleVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, graticuleVertices.size * 4, null, GLES30.GL_DYNAMIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun compilePrograms(): String? {
        val decayRes = linkProgram(QUAD_VERTEX_SHADER, DECAY_FRAGMENT_SHADER)
        if (decayRes.second != null) {
            releaseGlResources()
            return "Oscilloscope decay shader error: ${decayRes.second}"
        }
        decayProgram = decayRes.first
        decayPosLoc = GLES30.glGetAttribLocation(decayProgram, "aPos")
        decayUvLoc = GLES30.glGetAttribLocation(decayProgram, "aUv")
        uDecayPrevTex = GLES30.glGetUniformLocation(decayProgram, "uPrevTex")
        uDecayFactor = GLES30.glGetUniformLocation(decayProgram, "uDecay")
        if (decayPosLoc < 0 || decayUvLoc < 0 || uDecayPrevTex < 0 || uDecayFactor < 0) {
            releaseGlResources()
            return "Oscilloscope decay shader missing required attribute/uniform location"
        }

        val capRes = linkProgram(CAPSULE_VERTEX_SHADER, CAPSULE_FRAGMENT_SHADER)
        if (capRes.second != null) {
            releaseGlResources()
            return "Oscilloscope trace shader error: ${capRes.second}"
        }
        capsuleProgram = capRes.first
        capPosLoc = GLES30.glGetAttribLocation(capsuleProgram, "aPos")
        capLocalLoc = GLES30.glGetAttribLocation(capsuleProgram, "aLocal")
        capMetaLoc = GLES30.glGetAttribLocation(capsuleProgram, "aSegMeta")
        uCapColor = GLES30.glGetUniformLocation(capsuleProgram, "uColor")
        uCapBrightness = GLES30.glGetUniformLocation(capsuleProgram, "uBrightness")
        uCapHalo = GLES30.glGetUniformLocation(capsuleProgram, "uHaloStrength")
        if (capPosLoc < 0 || capLocalLoc < 0 || capMetaLoc < 0 ||
            uCapColor < 0 || uCapBrightness < 0 || uCapHalo < 0
        ) {
            releaseGlResources()
            return "Oscilloscope trace shader missing required attribute/uniform location"
        }

        val compRes = linkProgram(QUAD_VERTEX_SHADER, COMPOSITE_FRAGMENT_SHADER)
        if (compRes.second != null) {
            releaseGlResources()
            return "Oscilloscope composite shader error: ${compRes.second}"
        }
        compositeProgram = compRes.first
        compPosLoc = GLES30.glGetAttribLocation(compositeProgram, "aPos")
        compUvLoc = GLES30.glGetAttribLocation(compositeProgram, "aUv")
        uCompTraceTex = GLES30.glGetUniformLocation(compositeProgram, "uTraceTex")
        uCompTexelSize = GLES30.glGetUniformLocation(compositeProgram, "uTexelSize")
        uCompGlow = GLES30.glGetUniformLocation(compositeProgram, "uGlowIntensity")
        uCompBrightness = GLES30.glGetUniformLocation(compositeProgram, "uBrightness")
        if (compPosLoc < 0 || compUvLoc < 0 || uCompTraceTex < 0 ||
            uCompTexelSize < 0 || uCompGlow < 0 || uCompBrightness < 0
        ) {
            releaseGlResources()
            return "Oscilloscope composite shader missing required attribute/uniform location"
        }

        val gratRes = linkProgram(GRATICULE_VERTEX_SHADER, GRATICULE_FRAGMENT_SHADER)
        if (gratRes.second != null) {
            releaseGlResources()
            return "Oscilloscope graticule shader error: ${gratRes.second}"
        }
        graticuleProgram = gratRes.first
        gratPosLoc = GLES30.glGetAttribLocation(graticuleProgram, "aPos")
        gratAlphaLoc = GLES30.glGetAttribLocation(graticuleProgram, "aAlpha")
        uGratColor = GLES30.glGetUniformLocation(graticuleProgram, "uGridColor")
        uGratBrightness = GLES30.glGetUniformLocation(graticuleProgram, "uGridBrightness")
        if (gratPosLoc < 0 || gratAlphaLoc < 0 || uGratColor < 0 || uGratBrightness < 0) {
            releaseGlResources()
            return "Oscilloscope graticule shader missing required attribute/uniform location"
        }

        return null
    }

    private fun linkProgram(vsSource: String, fsSource: String): Pair<Int, String?> {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSource)
        if (vs.first == 0) return 0 to vs.second
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSource)
        if (fs.first == 0) {
            GLES30.glDeleteShader(vs.first)
            return 0 to fs.second
        }
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs.first)
        GLES30.glAttachShader(program, fs.first)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs.first)
        GLES30.glDeleteShader(fs.first)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            return 0 to log
        }
        return program to null
    }

    private fun compileShader(type: Int, source: String): Pair<Int, String?> {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            return 0 to log
        }
        return shader to null
    }

    private fun dispatchTelemetry(
        metrics: OscilloscopeSignalMetrics,
        triggered: Boolean,
        triggerOffset: Int,
        sampleRateHz: Int,
        isActiveSignal: Boolean,
        effectiveTimebaseMsPerDiv: Float = 0f,
        force: Boolean = false
    ) {
        val nowMs = System.currentTimeMillis()
        if (!force && nowMs - lastTelemetryDispatchMs < 60L) return
        lastTelemetryDispatchMs = nowMs
        onTelemetryUpdate(
            OscilloscopeTelemetry(
                peakLeft = metrics.peakLeft,
                peakRight = metrics.peakRight,
                rmsLeft = metrics.rmsLeft,
                rmsRight = metrics.rmsRight,
                triggered = triggered,
                triggerIndexOffset = triggerOffset,
                sampleRateHz = sampleRateHz,
                isActiveSignal = isActiveSignal,
                measuredFps = measuredFps,
                estimatedFreqHz = metrics.estimatedFreqHz,
                stereoCorrelation = metrics.stereoCorrelation,
                effectiveTimebaseMsPerDiv = effectiveTimebaseMsPerDiv
            )
        )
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
