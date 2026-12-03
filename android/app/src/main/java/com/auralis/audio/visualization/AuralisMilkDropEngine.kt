package com.auralis.audio.visualization

import android.content.Context
import com.auralis.audio.domain.model.MilkDropImportSummary
import com.auralis.audio.domain.model.MilkDropPresetInfo
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.OscilloscopeTelemetry
import com.auralis.audio.domain.model.ShaderDefinition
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
 * Production visualization engine backed by [AudioSpectrumAnalyzer],
 * [AuralisMilkDropGlRenderer], [ShaderSurfaceRenderer], and [AuralisOscilloscopeGlRenderer]
 * multiplexed cleanly via [AuralisCompositeVisualizerRenderer].
 *
 * Audio decoding and DSP write lock-free stereo PCM snapshots via [submitPcmFrames] /
 * [submitPcmFloatFrames], completely independent from the OpenGL render thread.
 */
class AuralisMilkDropEngine(
    context: Context? = null
) : MilkDropEngine {

    val spectrumAnalyzer = AudioSpectrumAnalyzer()
    val audioAnalysisSource = AudioAnalysisSource(spectrumAnalyzer)
    val shaderProgramManager = ShaderProgramManager()
    val audioTextureBridge = AudioTextureBridge()

    override val isNativeLibraryLoaded: Boolean = true

    private val defaultShader = BuiltInTestShaders.defaultTestShader()

    private val _visualizerState = MutableStateFlow(
        VisualizerState(
            enabled = true,
            targetFps = 60,
            quality = VisualizerQuality.HIGH,
            brightness = 1.0f,
            audioSensitivity = 1.0f,
            beatDetectionSensitivity = 1.0f,
            transitionDurationSec = 2.0f,
            autoSwitchEnabled = false,
            autoSwitchIntervalSec = 25,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = engineNameForMode(VisualizationEngineMode.MILKDROP),
            activeShaderName = defaultShader.metadata.name,
            activeShaderAuthor = defaultShader.metadata.author
        )
    )
    override val visualizerState: StateFlow<VisualizerState> = _visualizerState.asStateFlow()

    private val errorCoordinator = VisualizerEngineErrorCoordinator()

    val glRenderer: AuralisMilkDropGlRenderer = AuralisMilkDropGlRenderer(
        spectrumAnalyzer = spectrumAnalyzer,
        onTelemetryUpdate = { fps, bass, mid, treb, rms ->
            _visualizerState.update { state ->
                state.copy(
                    measuredFps = fps,
                    currentBassLevel = bass,
                    currentMidLevel = mid,
                    currentTrebleLevel = treb,
                    currentRmsLevel = rms
                )
            }
        },
        onEngineError = { err ->
            errorCoordinator.onMilkDropError(err)
            _visualizerState.update { errorCoordinator.applyTo(it) }
        },
        shaderLoader = MilkDropShaderLoader(context),
        textureManager = MilkDropTextureManager(context)
    )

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
                    currentRmsLevel = telemetry.rms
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
        milkDropRenderer = glRenderer,
        oscilloscopeRenderer = oscilloscopeRenderer,
        shaderRenderer = shaderRenderer
    )

    fun setActiveShader(definition: ShaderDefinition) {
        shaderRenderer.setShader(definition)
        _visualizerState.update {
            it.copy(
                activeShaderName = definition.metadata.name,
                activeShaderAuthor = definition.metadata.author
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
        glRenderer.onSurfaceCreatedInternal(widthPx, heightPx)
        oscilloscopeRenderer.onSurfaceCreatedInternal(widthPx, heightPx)
        shaderRenderer.onSurfaceCreatedInternal(widthPx, heightPx)
    }

    override fun onSurfaceChanged(widthPx: Int, heightPx: Int) {
        glRenderer.onSurfaceChangedInternal(widthPx, heightPx)
        oscilloscopeRenderer.onSurfaceChangedInternal(widthPx, heightPx)
        shaderRenderer.onSurfaceChangedInternal(widthPx, heightPx)
    }

    override fun onDrawFrame() {
        compositeRenderer.onDrawFrame(null)
    }

    override fun onSurfaceDestroyed() {
        compositeRenderer.releaseGlResources()
    }

    override fun onTouchInput(normalizedX: Float, normalizedY: Float, isPressed: Boolean) {
        when (_visualizerState.value.visualizationMode) {
            VisualizationEngineMode.MILKDROP -> glRenderer.setTouch(normalizedX, normalizedY, isPressed)
            VisualizationEngineMode.SHADER_ENGINE -> shaderRenderer.setTouch(normalizedX, normalizedY, isPressed)
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> Unit
        }
    }

    override suspend fun setEnabled(enabled: Boolean) {
        glRenderer.enabled = enabled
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

    override suspend fun loadPreset(preset: MilkDropPresetInfo) {
        _visualizerState.update { it.copy(activePreset = preset) }
    }

    override suspend fun loadParsedPreset(preset: MilkDropPresetInfo, parsed: ParsedMilkDropPreset) {
        glRenderer.setPreset(parsed)
        _visualizerState.update { it.copy(activePreset = preset) }
    }

    override suspend fun setPresetCatalog(presets: List<MilkDropPresetInfo>) {
        _visualizerState.update { current ->
            val updatedActive = current.activePreset?.let { active ->
                presets.find { it.id == active.id } ?: active
            }
            current.copy(
                availablePresets = presets,
                activePreset = updatedActive
            )
        }
    }

    override suspend fun updateSensitivity(audioSensitivity: Float, beatSensitivity: Float) {
        val clampedAudio = audioSensitivity.coerceIn(0.2f, 2.5f)
        val clampedBeat = beatSensitivity.coerceIn(0.2f, 2.5f)
        glRenderer.audioSensitivity = clampedAudio
        glRenderer.beatSensitivity = clampedBeat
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
        glRenderer.brightness = clamped
        shaderRenderer.brightness = clamped
        _visualizerState.update { it.copy(brightness = clamped) }
    }

    override suspend fun updateTargetFps(fps: Int) {
        val clamped = fps.coerceIn(30, 120)
        glRenderer.targetFps = clamped
        oscilloscopeRenderer.targetFps = clamped
        shaderRenderer.targetFps = clamped
        _visualizerState.update { it.copy(targetFps = clamped) }
    }

    override suspend fun updateQuality(quality: VisualizerQuality) {
        glRenderer.quality = quality
        shaderRenderer.quality = quality
        _visualizerState.update { it.copy(quality = quality) }
    }

    override suspend fun updateTransitionDuration(durationSec: Float) {
        val clamped = durationSec.coerceIn(0f, 8f)
        glRenderer.transitionDurationSec = clamped
        _visualizerState.update { it.copy(transitionDurationSec = clamped) }
    }

    override suspend fun updateAutoSwitch(enabled: Boolean, intervalSec: Int) {
        val clampedInterval = intervalSec.coerceIn(5, 120)
        _visualizerState.update {
            it.copy(
                autoSwitchEnabled = enabled,
                autoSwitchIntervalSec = clampedInterval
            )
        }
    }

    override suspend fun reportImportSummary(summary: MilkDropImportSummary?) {
        _visualizerState.update { it.copy(lastImportSummary = summary) }
    }

    override suspend fun restoreVisualizerSettings(
        enabled: Boolean,
        targetFps: Int,
        quality: VisualizerQuality,
        brightness: Float,
        audioSensitivity: Float,
        beatSensitivity: Float,
        transitionDurationSec: Float,
        autoSwitchEnabled: Boolean,
        autoSwitchIntervalSec: Int
    ) {
        val fps = targetFps.coerceIn(30, 120)
        val bright = brightness.coerceIn(0.4f, 1.6f)
        val audio = audioSensitivity.coerceIn(0.2f, 2.5f)
        val beat = beatSensitivity.coerceIn(0.2f, 2.5f)
        val trans = transitionDurationSec.coerceIn(0f, 8f)
        val interval = autoSwitchIntervalSec.coerceIn(5, 120)

        glRenderer.enabled = enabled
        oscilloscopeRenderer.enabled = enabled
        shaderRenderer.enabled = enabled
        glRenderer.targetFps = fps
        oscilloscopeRenderer.targetFps = fps
        shaderRenderer.targetFps = fps
        glRenderer.quality = quality
        shaderRenderer.quality = quality
        glRenderer.brightness = bright
        shaderRenderer.brightness = bright
        glRenderer.audioSensitivity = audio
        shaderRenderer.audioSensitivity = audio
        glRenderer.beatSensitivity = beat
        shaderRenderer.beatSensitivity = beat
        glRenderer.transitionDurationSec = trans

        _visualizerState.update {
            it.copy(
                enabled = enabled,
                targetFps = fps,
                quality = quality,
                brightness = bright,
                audioSensitivity = audio,
                beatDetectionSensitivity = beat,
                transitionDurationSec = trans,
                autoSwitchEnabled = autoSwitchEnabled,
                autoSwitchIntervalSec = interval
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
            VisualizationEngineMode.MILKDROP -> "Auralis OpenGL ES 3.0 MilkDrop Engine"
            VisualizationEngineMode.SHADER_ENGINE -> "Auralis OpenGL ES 3.0 Shader Engine"
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> "Auralis Classic Oscilloscope (X-T)"
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Auralis Stereo XY Vectorscope"
        }
    }
}

/**
 * Pure-Kotlin coordinator owning independent MilkDrop, Shader Engine, and Oscilloscope renderer
 * error states. Sequential surface initialization of multiple renderers on the same GL surface
 * cannot clear an active error belonging to another visualization engine.
 */
internal class VisualizerEngineErrorCoordinator {
    @Volatile
    var milkDropError: String? = null
        private set

    @Volatile
    var shaderEngineError: String? = null
        private set

    @Volatile
    var oscilloscopeError: String? = null
        private set

    fun onMilkDropError(err: String?) {
        milkDropError = err
    }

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
            engineName = AuralisMilkDropEngine.engineNameForMode(mode)
        )
    )

    fun applyTo(state: VisualizerState): VisualizerState {
        val activeError = when (state.visualizationMode) {
            VisualizationEngineMode.MILKDROP -> milkDropError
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
