package com.auralis.audio.visualization.engine

import android.opengl.GLES30
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationParameterId
import com.auralis.audio.domain.model.VisualizationPerformanceMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.analysis.AuralisAudioAnalyzer
import com.auralis.audio.visualization.gl.GlRenderToolkit
import kotlin.math.roundToInt

data class VisualTelemetrySnapshot(
    val measuredFps: Int = 0,
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val rms: Float = 0f,
    val peak: Float = 0f,
    val beatPulse: Float = 0f,
    val estimatedBpm: Float = 0f,
    val stereoCorrelation: Float = 1f,
    val stereoWidth: Float = 0f,
    val isAudioActive: Boolean = false,
    val adaptiveWorkloadScale: Float = 1.0f
)

/**
 * OpenGL ES 3.0 renderer hosting all native Auralis visualizations (Categories B-H).
 * Owns the render-thread [GlRenderToolkit], feeds [AuralisAudioAnalyzer] once per frame,
 * updates & renders the active [AuralisVisualization] via [AuralisVisualizationManager],
 * and isolates errors cleanly.
 */
class AuralisVisualSurfaceRenderer(
    spectrumAnalyzer: AudioSpectrumAnalyzer,
    private val visualizationManager: AuralisVisualizationManager,
    private val onTelemetryUpdate: (VisualTelemetrySnapshot) -> Unit,
    private val onFallbackNotice: (String?) -> Unit,
    private val onEngineError: (String?) -> Unit
) {
    private val audioAnalyzer = AuralisAudioAnalyzer(spectrumAnalyzer)
    private val analysisSnapshot = AuralisAudioAnalysisSnapshot()
    private val toolkit = GlRenderToolkit()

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
    var performanceMode: VisualizationPerformanceMode = VisualizationPerformanceMode.AUTO

    @Volatile
    private var touchX: Float = 0.5f

    @Volatile
    private var touchY: Float = 0.5f

    @Volatile
    private var touchPressed: Boolean = false

    @Volatile
    private var surfaceInitialized: Boolean = false

    @Volatile
    private var lastAppliedQualityScale: Float = -1f

    private var lastFrameNs: Long = 0L
    private var totalTimeSec: Float = 0f
    private var fpsWindowStartNs: Long = 0L
    private var fpsCounter: Int = 0
    private var measuredFps: Int = 0
    private var lastTelemetryMs: Long = 0L
    private var smoothedFrameWorkMs: Float = 8f
    private var adaptiveWorkloadScale: Float = 1.0f

    fun setTouch(nx: Float, ny: Float, isPressed: Boolean) {
        touchX = if (nx.isFinite()) nx.coerceIn(0f, 1f) else 0.5f
        touchY = if (ny.isFinite()) ny.coerceIn(0f, 1f) else 0.5f
        touchPressed = isPressed
    }

    fun resetAudioAnalysis() {
        touchPressed = false
        audioAnalyzer.resetState()
        toolkit.framebufferPool.clearAll()
    }

    fun onSurfaceCreatedInternal(widthPx: Int, heightPx: Int) {
        val currentScale = quality.renderScale
        toolkit.onContextLost()
        visualizationManager.onGlContextLost()
        val initErr = toolkit.initialize(widthPx, heightPx, currentScale)
        if (initErr != null) {
            surfaceInitialized = false
            onEngineError(initErr)
            return
        }
        lastAppliedQualityScale = currentScale
        surfaceInitialized = true
        lastFrameNs = System.nanoTime()
        fpsWindowStartNs = lastFrameNs
        fpsCounter = 0
        onEngineError(null)
    }

    fun onSurfaceChangedInternal(widthPx: Int, heightPx: Int) {
        if (!surfaceInitialized) {
            onSurfaceCreatedInternal(widthPx, heightPx)
            return
        }
        val scale = quality.renderScale
        lastAppliedQualityScale = scale
        toolkit.resize(widthPx, heightPx, scale)
        visualizationManager.resizeActive(widthPx, heightPx)
    }

    fun onDrawFrameInternal() {
        val frameStartNs = System.nanoTime()
        val dtSec = if (lastFrameNs > 0L) {
            ((frameStartNs - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.002f, 0.08f)
        } else {
            1f / 60f
        }
        lastFrameNs = frameStartNs
        totalTimeSec += dtSec

        fpsCounter++
        val elapsedNs = frameStartNs - fpsWindowStartNs
        if (elapsedNs >= 1_000_000_000L) {
            measuredFps = ((fpsCounter * 1_000_000_000.0) / elapsedNs.toDouble()).roundToInt()
            fpsCounter = 0
            fpsWindowStartNs = frameStartNs
        }

        val config = visualizationManager.currentConfigSnapshot()
        toolkit.frameDtSec = dtSec
        toolkit.activeBackgroundConfig = config

        if (!surfaceInitialized) {
            GLES30.glClearColor(0.02f, 0.03f, 0.05f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        if (!enabled) {
            touchPressed = false
            lastFrameNs = 0L
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, toolkit.surfaceWidth, toolkit.surfaceHeight)
            toolkit.clearBackground(config)
            dispatchTelemetry(inactive = true, force = true)
            return
        }

        val currentQuality = quality
        toolkit.qualityTier = currentQuality.ordinal
        toolkit.workloadScale = computeEffectiveWorkloadScale()
        if (currentQuality.renderScale != lastAppliedQualityScale) {
            lastAppliedQualityScale = currentQuality.renderScale
            toolkit.resize(toolkit.surfaceWidth, toolkit.surfaceHeight, currentQuality.renderScale)
        }

        val activeDesc = visualizationManager.activeDescriptor()
        val effectiveSmoothing = if (VisualizationParameterId.SMOOTHING in activeDesc.supportedParameters) {
            config.smoothing
        } else {
            activeDesc.defaultConfig.smoothing
        }

        val nowMs = System.currentTimeMillis()
        audioAnalyzer.analyze(
            out = analysisSnapshot,
            requestedFftSize = currentQuality.fftSize,
            audioSensitivity = audioSensitivity,
            beatSensitivity = beatSensitivity,
            smoothing = effectiveSmoothing,
            dtSec = dtSec,
            nowMs = nowMs
        )
        toolkit.audioTexture.uploadSnapshot(analysisSnapshot)

        val touch = TouchState(touchX, touchY, touchPressed)
        val fallbackNotice = visualizationManager.renderActive(
            toolkit = toolkit,
            audio = analysisSnapshot,
            dtSec = dtSec,
            totalTimeSec = totalTimeSec,
            globalBrightness = brightness,
            touch = touch
        )
        if (fallbackNotice != null) {
            onFallbackNotice(fallbackNotice)
        }

        val workEndNs = System.nanoTime()
        val workMs = ((workEndNs - frameStartNs) / 1_000_000.0).toFloat().coerceIn(0.5f, 100f)
        smoothedFrameWorkMs = smoothedFrameWorkMs * 0.90f + workMs * 0.10f
        updateAdaptiveWorkloadScale()

        dispatchTelemetry(inactive = false, force = false, nowMs = nowMs)
        paceFrameRate(frameStartNs)
    }

    private fun updateAdaptiveWorkloadScale() {
        val targetBudgetMs = (1000f / targetFps.coerceIn(30, 120)) * 0.78f
        adaptiveWorkloadScale = when (performanceMode) {
            VisualizationPerformanceMode.AUTO -> {
                if (smoothedFrameWorkMs > targetBudgetMs * 1.15f) {
                    (adaptiveWorkloadScale - 0.015f).coerceIn(0.55f, 1.15f)
                } else if (smoothedFrameWorkMs < targetBudgetMs * 0.75f) {
                    (adaptiveWorkloadScale + 0.008f).coerceIn(0.55f, 1.10f)
                } else {
                    adaptiveWorkloadScale
                }
            }
            else -> performanceMode.workloadMultiplier
        }
    }

    private fun computeEffectiveWorkloadScale(): Float =
        when (performanceMode) {
            VisualizationPerformanceMode.AUTO -> adaptiveWorkloadScale
            else -> performanceMode.workloadMultiplier
        }

    fun onSurfaceDestroyedInternal() {
        touchPressed = false
        lastFrameNs = 0L
        visualizationManager.releaseAll()
        toolkit.release()
        surfaceInitialized = false
    }

    private fun dispatchTelemetry(
        inactive: Boolean,
        force: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (!force && nowMs - lastTelemetryMs < 60L) return
        lastTelemetryMs = nowMs
        val snap = if (inactive) {
            VisualTelemetrySnapshot(measuredFps = measuredFps, adaptiveWorkloadScale = computeEffectiveWorkloadScale())
        } else {
            VisualTelemetrySnapshot(
                measuredFps = measuredFps,
                bass = analysisSnapshot.bass,
                mid = analysisSnapshot.mid,
                treble = analysisSnapshot.treble,
                rms = analysisSnapshot.rmsMono,
                peak = analysisSnapshot.peakMono,
                beatPulse = analysisSnapshot.beatPulse,
                estimatedBpm = analysisSnapshot.estimatedBpm,
                stereoCorrelation = analysisSnapshot.stereoCorrelation,
                stereoWidth = analysisSnapshot.stereoWidth,
                isAudioActive = analysisSnapshot.isAudioActive,
                adaptiveWorkloadScale = computeEffectiveWorkloadScale()
            )
        }
        onTelemetryUpdate(snap)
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
                // Render thread wakeup
            }
        }
    }
}
