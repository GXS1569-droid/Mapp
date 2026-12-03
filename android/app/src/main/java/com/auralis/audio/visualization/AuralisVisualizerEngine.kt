package com.auralis.audio.visualization

import android.content.Context
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.OscilloscopeTelemetry
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderPassGraphBuilder
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.visualization.shader.AudioAnalysisSource
import com.auralis.audio.visualization.shader.AudioTextureBridge
import com.auralis.audio.visualization.shader.BuiltInTestShaders
import com.auralis.audio.visualization.shader.ShaderProgramManager
import com.auralis.audio.visualization.shader.ShaderSurfaceRenderer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.max

/**
 * Production visualization engine backed by [AudioSpectrumAnalyzer], [ShaderSurfaceRenderer],
 * and [AuralisOscilloscopeGlRenderer] multiplexed via [AuralisCompositeVisualizerRenderer].
 *
 * Audio decoding and DSP write lock-free stereo PCM snapshots via [submitPcmFrames] /
 * [submitPcmFloatFrames], completely independent from the OpenGL render thread.
 */
class AuralisVisualizerEngine(
    @Suppress("UNUSED_PARAMETER") context: Context? = null
) : VisualizerEngine {

    val spectrumAnalyzer = AudioSpectrumAnalyzer()
    val audioAnalysisSource = AudioAnalysisSource(spectrumAnalyzer)
    val shaderProgramManager = ShaderProgramManager()
    val audioTextureBridge = AudioTextureBridge()

    override val isNativeLibraryLoaded: Boolean = true

    private val defaultShader = BuiltInTestShaders.defaultTestShader()
    private val defaultPlan = ShaderPassGraphBuilder.build(defaultShader)

    private val _visualizerState = MutableStateFlow(
        VisualizerState(
            enabled = true,
            targetFps = 60,
            quality = VisualizerQuality.HIGH,
            brightness = 1.0f,
            audioSensitivity = 1.0f,
            beatDetectionSensitivity = 1.0f,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = engineNameForMode(VisualizationEngineMode.SHADER_ENGINE),
            visualizationMode = VisualizationEngineMode.SHADER_ENGINE,
            activeShaderId = defaultShader.metadata.id,
            activeShaderName = defaultShader.metadata.name,
            activeShaderAuthor = defaultShader.metadata.author,
            activeShaderPassCount = defaultPlan.executionOrder.size.coerceAtLeast(1),
            activeShaderUsesFeedback = defaultPlan.feedbackPasses.isNotEmpty(),
            availableShaders = BuiltInTestShaders.allBuiltInMetadata()
        )
    )
    override val visualizerState: StateFlow<VisualizerState> = _visualizerState.asStateFlow()

    private val errorCoordinator = VisualizerEngineErrorCoordinator()

    val oscilloscopeRenderer: AuralisOscilloscopeGlRenderer = AuralisOscilloscopeGlRenderer(
        spectrumAnalyzer = spectrumAnalyzer,
        onTelemetryUpdate = { telemetry ->
            _visualizerState.update { state ->
                state.copy(
                    measuredFps = telemetry.measuredFps,
                    currentRmsLevel = max(telemetry.rmsLeft, telemetry.rmsRight),
                    oscilloscopeTelemetry = telemetry
                )
            }
        },
        onEngineError = { err ->
            errorCoordinator.onOscilloscopeError(err)
            _visualizerState.update { errorCoordinator.applyTo(it) }
        }
    )

    val shaderRenderer: ShaderSurfaceRenderer = ShaderSurfaceRenderer(
        audioAnalysisSource = audioAnalysisSource,
        programManager = shaderProgramManager,
        audioTextureBridge = audioTextureBridge,
        initialShader = defaultShader,
        onTelemetryUpdate = { telemetry ->
            _visualizerState.update { state ->
                state.copy(
                    measuredFps = telemetry.measuredFps,
                    currentBassLevel = telemetry.bass,
                    currentMidLevel = telemetry.mid,
                    currentTrebleLevel = telemetry.treble,
                    currentRmsLevel = telemetry.rms,
                    activeShaderPassCount = telemetry.passCount,
                    activeShaderUsesFeedback = telemetry.usesFeedback,
                    activeShaderBufferFormat = telemetry.bufferFormat
                )
            }
        },
        onCompilationStatusChanged = { status ->
            _visualizerState.update { state ->
                state.copy(shaderCompilationStatus = status)
            }
        },
        onEngineError = { err ->
            errorCoordinator.onShaderEngineError(err)
            _visualizerState.update { errorCoordinator.applyTo(it) }
        }
    )

    val compositeRenderer: AuralisCompositeVisualizerRenderer = AuralisCompositeVisualizerRenderer(
        shaderRenderer = shaderRenderer,
        oscilloscopeRenderer = oscilloscopeRenderer
    )

    override suspend fun setActiveShader(definition: ShaderDefinition) {
        shaderRenderer.setShader(definition)
        val plan = ShaderPassGraphBuilder.build(definition)
        _visualizerState.update {
            it.copy(
                activeShaderId = definition.metadata.id,
                activeShaderName = definition.metadata.name,
                activeShaderAuthor = definition.metadata.author,
                activeShaderPassCount = plan.executionOrder.size.coerceAtLeast(definition.effectivePasses().size),
                activeShaderUsesFeedback = plan.feedbackPasses.isNotEmpty()
            )
        }
    }

    override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
        submitPcmFrames(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
    }

    override fun submitPcmFrames(
        interleavedSamples: ShortArray,
        length: Int,
        sampleRateHz: Int,
        channelCount: Int
    ) {
        if (!_visualizerState.value.enabled) return
        spectrumAnalyzer.submitShortPcm(
            interleaved = interleavedSamples,
            length = length.coerceAtMost(interleavedSamples.size),
            sampleRateHz = sampleRateHz,
            channelCount = channelCount
        )
    }

    override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
        submitPcmFloatFrames(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
    }

    override fun submitPcmFloatFrames(
        interleavedSamples: FloatArray,
        length: Int,
        sampleRateHz: Int,
        channelCount: Int
    ) {
        if (!_visualizerState.value.enabled) return
        spectrumAnalyzer.submitFloatPcm(
            interleaved = interleavedSamples,
            length = length.coerceAtMost(interleavedSamples.size),
            sampleRateHz = sampleRateHz,
            channelCount = channelCount
        )
    }

    override fun onStreamDiscontinuity() {
        spectrumAnalyzer.onStreamDiscontinuity()
        oscilloscopeRenderer.clearPersistence()
    }

    override fun onSurfaceCreated(widthPx: Int, heightPx: Int) {
        shaderRenderer.onSurfaceCreatedInternal(widthPx, heightPx)
        oscilloscopeRenderer.onSurfaceCreatedInternal(widthPx, heightPx)
    }

    override fun onSurfaceChanged(widthPx: Int, heightPx: Int) {
        shaderRenderer.onSurfaceChangedInternal(widthPx, heightPx)
        oscilloscopeRenderer.onSurfaceChangedInternal(widthPx, heightPx)
    }

    override fun onDrawFrame() {
        compositeRenderer.onDrawFrame(null)
    }

    override fun onSurfaceDestroyed() {
        compositeRenderer.releaseGlResources()
    }

    override fun onTouchInput(normalizedX: Float, normalizedY: Float, isPressed: Boolean) {
        when (_visualizerState.value.visualizationMode) {
            VisualizationEngineMode.SHADER_ENGINE -> shaderRenderer.setTouch(normalizedX, normalizedY, isPressed)
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> Unit
        }
    }

    override suspend fun setEnabled(enabled: Boolean) {
        oscilloscopeRenderer.enabled = enabled
        shaderRenderer.enabled = enabled
        if (!enabled) {
            spectrumAnalyzer.reset()
            oscilloscopeRenderer.clearPersistence()
        }
        _visualizerState.update {
            it.copy(
                enabled = enabled,
                currentBassLevel = if (enabled) it.currentBassLevel else 0f,
                currentMidLevel = if (enabled) it.currentMidLevel else 0f,
                currentTrebleLevel = if (enabled) it.currentTrebleLevel else 0f,
                currentRmsLevel = if (enabled) it.currentRmsLevel else 0f,
                oscilloscopeTelemetry = if (enabled) it.oscilloscopeTelemetry else OscilloscopeTelemetry()
            )
        }
    }

    override suspend fun setFullScreen(fullScreen: Boolean) {
        _visualizerState.update { it.copy(isFullScreen = fullScreen) }
    }

    override suspend fun updateSensitivity(audioSensitivity: Float, beatSensitivity: Float) {
        val clampedAudio = audioSensitivity.coerceIn(0.2f, 2.5f)
        val clampedBeat = beatSensitivity.coerceIn(0.2f, 2.5f)
        shaderRenderer.audioSensitivity = clampedAudio
        shaderRenderer.beatSensitivity = clampedBeat
        _visualizerState.update {
            it.copy(
                audioSensitivity = clampedAudio,
                beatDetectionSensitivity = clampedBeat
            )
        }
    }

    override suspend fun updateBrightness(brightness: Float) {
        val clamped = brightness.coerceIn(0.4f, 1.6f)
        shaderRenderer.brightness = clamped
        _visualizerState.update { it.copy(brightness = clamped) }
    }

    override suspend fun updateTargetFps(fps: Int) {
        val clamped = fps.coerceIn(30, 120)
        oscilloscopeRenderer.targetFps = clamped
        shaderRenderer.targetFps = clamped
        _visualizerState.update { it.copy(targetFps = clamped) }
    }

    override suspend fun updateQuality(quality: VisualizerQuality) {
        shaderRenderer.quality = quality
        _visualizerState.update { it.copy(quality = quality) }
    }

    override suspend fun restoreVisualizerSettings(
        enabled: Boolean,
        targetFps: Int,
        quality: VisualizerQuality,
        brightness: Float,
        audioSensitivity: Float,
        beatSensitivity: Float
    ) {
        val fps = targetFps.coerceIn(30, 120)
        val bright = brightness.coerceIn(0.4f, 1.6f)
        val audio = audioSensitivity.coerceIn(0.2f, 2.5f)
        val beat = beatSensitivity.coerceIn(0.2f, 2.5f)

        oscilloscopeRenderer.enabled = enabled
        shaderRenderer.enabled = enabled
        oscilloscopeRenderer.targetFps = fps
        shaderRenderer.targetFps = fps
        shaderRenderer.quality = quality
        shaderRenderer.brightness = bright
        shaderRenderer.audioSensitivity = audio
        shaderRenderer.beatSensitivity = beat

        _visualizerState.update {
            it.copy(
                enabled = enabled,
                targetFps = fps,
                quality = quality,
                brightness = bright,
                audioSensitivity = audio,
                beatDetectionSensitivity = beat
            )
        }
    }

    override suspend fun setVisualizationMode(mode: VisualizationEngineMode) {
        compositeRenderer.mode = mode
        if (mode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE ||
            mode == VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
        ) {
            oscilloscopeRenderer.mode = mode
            oscilloscopeRenderer.clearPersistence()
        }
        _visualizerState.update {
            errorCoordinator.applyModeTransition(it, mode)
        }
    }

    override suspend fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {
        val sanitized = settings.sanitized()
        oscilloscopeRenderer.settings = sanitized
        _visualizerState.update { it.copy(oscilloscopeSettings = sanitized) }
    }

    override suspend fun restoreOscilloscopeState(
        mode: VisualizationEngineMode,
        settings: OscilloscopeSettings
    ) {
        val sanitized = settings.sanitized()
        oscilloscopeRenderer.settings = sanitized
        if (mode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE ||
            mode == VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
        ) {
            oscilloscopeRenderer.mode = mode
            oscilloscopeRenderer.clearPersistence()
        }
        compositeRenderer.mode = mode
        _visualizerState.update {
            errorCoordinator.applyModeTransition(
                state = it.copy(oscilloscopeSettings = sanitized),
                mode = mode
            )
        }
    }

    companion object {
        fun engineNameForMode(mode: VisualizationEngineMode): String = when (mode) {
            VisualizationEngineMode.SHADER_ENGINE -> "Auralis OpenGL ES 3.0 Shader Engine"
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> "Auralis Classic Oscilloscope (X-T)"
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Auralis Stereo XY Vectorscope"
        }
    }
}

/**
 * Pure-Kotlin coordinator owning independent Shader Engine and Oscilloscope renderer error states.
 * Sequential surface initialization of multiple renderers on the same GL surface cannot clear an
 * active error belonging to another visualization engine.
 */
internal class VisualizerEngineErrorCoordinator {
    @Volatile
    var shaderEngineError: String? = null
        private set

    @Volatile
    var oscilloscopeError: String? = null
        private set

    fun onShaderEngineError(err: String?) {
        shaderEngineError = err
    }

    fun onOscilloscopeError(err: String?) {
        oscilloscopeError = err
    }

    fun applyModeTransition(
        state: VisualizerState,
        mode: VisualizationEngineMode
    ): VisualizerState = applyTo(
        state.copy(
            visualizationMode = mode,
            engineName = AuralisVisualizerEngine.engineNameForMode(mode)
        )
    )

    fun applyTo(state: VisualizerState): VisualizerState {
        val activeError = when (state.visualizationMode) {
            VisualizationEngineMode.SHADER_ENGINE -> shaderEngineError
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> oscilloscopeError
        }
        return state.copy(
            engineStatus = if (activeError == null) {
                VisualizerEngineStatus.READY
            } else {
                VisualizerEngineStatus.ERROR
            },
            lastErrorMessage = activeError
        )
    }
}
