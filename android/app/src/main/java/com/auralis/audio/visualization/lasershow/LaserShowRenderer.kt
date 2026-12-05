package com.auralis.audio.visualization.lasershow

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.LaserShowTelemetry
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Independent, dedicated real-time OpenGL ES 3.0 renderer for the Auralis Laser Show system.
 * Implements [GLSurfaceView.Renderer] directly and can be hosted standalone or multiplexed
 * smoothly inside [com.auralis.audio.visualization.AuralisCompositeVisualizerRenderer].
 *
 * Handles surface creation/destruction, EGL context recreation, screen resizing/aspect ratio,
 * GPU capability detection, frame pacing, audio analysis dispatch, and resource cleanup.
 */
class LaserShowRenderer(
    private val audioAnalyzer: LaserShowAudioAnalyzer,
    private val sceneController: LaserShowSceneController,
    private val onTelemetryUpdate: (LaserShowTelemetry) -> Unit = {},
    private val onEngineError: (String?) -> Unit = {}
) : GLSurfaceView.Renderer {

    private val beamRenderer = LaserShowBeamRenderer()
    private val glowRenderer = LaserShowGlowRenderer()
    private val beamBuffer = LaserBeamBuffer()
    private val audioFrame = LaserShowAudioFrame()

    @Volatile
    var settings: LaserShowSettings = LaserShowSettings()

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var targetFps: Int = 60

    @Volatile
    private var viewportW: Int = 1

    @Volatile
    private var viewportH: Int = 1

    @Volatile
    private var glVersionLabel: String = "OpenGL ES 3.0"

    @Volatile
    private var glInitialized: Boolean = false

    private var lastFrameNs: Long = 0L
    private var fpsWindowStartNs: Long = 0L
    private var fpsCounter: Int = 0
    private var measuredFps: Int = 0
    private var lastTelemetryMs: Long = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        onSurfaceCreatedInternal(viewportW, viewportH)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        onSurfaceChangedInternal(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        onDrawFrameInternal()
    }

    fun onSurfaceCreatedInternal(widthPx: Int, heightPx: Int) {
        viewportW = max(1, widthPx)
        viewportH = max(1, heightPx)
        lastFrameNs = System.nanoTime()
        fpsWindowStartNs = lastFrameNs
        fpsCounter = 0

        glVersionLabel = runCatching {
            GLES30.glGetString(GLES30.GL_VERSION)?.take(42) ?: "OpenGL ES 3.0"
        }.getOrDefault("OpenGL ES 3.0")

        val beamOk = beamRenderer.initGl()
        if (!beamOk) {
            glInitialized = false
            onEngineError(beamRenderer.lastError ?: "Failed to initialize Laser Show GLES 3.0 beam shader.")
            return
        }

        val glowOk = glowRenderer.initGl()
        if (glowOk) {
            glowRenderer.ensureSize(viewportW, viewportH)
        }
        // Even if offscreen bloom FBO init fails on a constrained GPU, beamRenderer still runs in single-pass!
        glInitialized = true
        onEngineError(null)
    }

    fun onSurfaceChangedInternal(widthPx: Int, heightPx: Int) {
        viewportW = max(1, widthPx)
        viewportH = max(1, heightPx)
        if (glInitialized && glowRenderer.isInitialized) {
            glowRenderer.ensureSize(viewportW, viewportH)
        }
    }

    fun onDrawFrameInternal() {
        val frameStartNs = System.nanoTime()
        val dtSec = if (lastFrameNs == 0L) {
            1f / 60f
        } else {
            ((frameStartNs - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.08f)
        }
        lastFrameNs = frameStartNs

        val currentSettings = settings.sanitized()
        val bgLevel = (1.0f - currentSettings.backgroundDarkness).coerceIn(0f, 0.4f)

        if (!glInitialized) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewportW, viewportH)
            GLES30.glClearColor(bgLevel * 0.25f, bgLevel * 0.35f, bgLevel * 0.55f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        if (!enabled) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewportW, viewportH)
            GLES30.glClearColor(bgLevel * 0.2f, bgLevel * 0.28f, bgLevel * 0.45f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        val aspectRatio = (viewportW.toFloat() / max(1, viewportH).toFloat()).coerceIn(0.4f, 3.0f)

        // 1. Real-time post-DSP audio analysis (zero allocations)
        audioAnalyzer.analyze(dtSec, currentSettings, audioFrame)

        // 2. Update scene controller & emit beams/focal points cleanly (supports dual-scene morph transitions)
        beamBuffer.clear()
        val transitionState = sceneController.updateAndEmit(
            dtSec = dtSec,
            aspectRatio = aspectRatio,
            settings = currentSettings,
            audio = audioFrame,
            emitter = beamBuffer
        )

        // 3. Render beams -> offscreen FBO (for optical glow) or direct screen fallback
        val usingOffscreen = glowRenderer.beginScenePass(viewportW, viewportH)
        if (!usingOffscreen) {
            GLES30.glClearColor(bgLevel * 0.30f, bgLevel * 0.42f, bgLevel * 0.72f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }

        beamRenderer.render(
            beamData = beamBuffer,
            aspectRatio = aspectRatio,
            settings = currentSettings
        )

        if (usingOffscreen) {
            glowRenderer.endAndComposite(viewportW, viewportH, currentSettings)
        }

        // 4. FPS & telemetry tracking
        fpsCounter++
        val elapsedWindowNs = frameStartNs - fpsWindowStartNs
        if (elapsedWindowNs >= 500_000_000L) {
            measuredFps = ((fpsCounter * 1_000_000_000.0) / elapsedWindowNs).roundToInt().coerceIn(0, 240)
            fpsCounter = 0
            fpsWindowStartNs = frameStartNs
        }

        val nowMs = System.currentTimeMillis()
        if (nowMs - lastTelemetryMs >= 65L) {
            lastTelemetryMs = nowMs
            onTelemetryUpdate(
                LaserShowTelemetry(
                    activeScene = transitionState.activeScene,
                    outgoingScene = transitionState.outgoingScene,
                    transitionProgress = transitionState.transitionProgress,
                    isTransitioning = transitionState.isTransitioning,
                    beamStyle = currentSettings.beamStyle,
                    operatingMode = currentSettings.operatingMode,
                    measuredFps = measuredFps,
                    bassLevel = audioFrame.bass,
                    midLevel = audioFrame.mid,
                    trebleLevel = audioFrame.treble,
                    beatPulse = audioFrame.beatPulse,
                    overallEnergy = audioFrame.overallEnergy,
                    isAudioActive = audioFrame.isAudioActive,
                    activeBeamCount = beamBuffer.beamCount,
                    glVersionLabel = glVersionLabel,
                    usesOffscreenGlow = usingOffscreen
                )
            )
        }

        // 5. Optional gentle frame pacing when targetFps < display refresh (e.g. 30/45 FPS mode)
        val fpsCap = targetFps.coerceIn(30, 120)
        if (fpsCap < 60) {
            val targetFrameNs = 1_000_000_000L / fpsCap.toLong()
            val spentNs = System.nanoTime() - frameStartNs
            val sleepMs = (targetFrameNs - spentNs) / 1_000_000L
            if (sleepMs in 2L..25L) {
                runCatching { Thread.sleep(sleepMs) }
            }
        }
    }

    fun resetAudioAnalysis() {
        audioAnalyzer.reset()
        audioFrame.resetToZero()
    }

    fun onContextLost() {
        glInitialized = false
        beamRenderer.release()
        glowRenderer.release()
    }

    fun onSurfaceDestroyed() {
        releaseGlResources()
    }

    fun releaseGlResources() {
        glInitialized = false
        beamRenderer.release()
        glowRenderer.release()
    }
}
