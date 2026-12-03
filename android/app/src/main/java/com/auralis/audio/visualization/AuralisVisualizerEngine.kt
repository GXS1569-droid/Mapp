package com.auralis.audio.visualization

import android.content.Context
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.OscilloscopeTelemetry
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.ShaderPassGraphBuilder
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.visualization.shader.AudioAnalysisSource
import com.auralis.audio.visualization.shader.AudioTextureBridge
import com.auralis.audio.visualization.shader.BuiltInIsfShaders
import com.auralis.audio.visualization.shader.BuiltInTestShaders
import com.auralis.audio.visualization.shader.ShaderProgramManager
import com.auralis.audio.visualization.shader.ShaderSurfaceRenderer
import com.auralis.audio.visualization.shader.UserImageTextureLoader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.max

/**
 * Production visualization engine backed by [AudioSpectrumAnalyzer], [ShaderSurfaceRenderer]
 * (shared across Shadertoy GLSL and ISF v2), and [AuralisOscilloscopeGlRenderer] multiplexed via
 * [AuralisCompositeVisualizerRenderer].
 *
 * Audio decoding and DSP write lock-free stereo PCM snapshots via [submitPcmFrames] /
 * [submitPcmFloatFrames], completely independent from the OpenGL render thread.
 */
class AuralisVisualizerEngine(
    context: Context? = null
) : VisualizerEngine {

    val spectrumAnalyzer = AudioSpectrumAnalyzer()
    val audioAnalysisSource = AudioAnalysisSource(spectrumAnalyzer)
    val shaderProgramManager = ShaderProgramManager()
    val audioTextureBridge = AudioTextureBridge()
    val userImageTextureLoader = UserImageTextureLoader(context)

    override val isNativeLibraryLoaded: Boolean = true

    private val defaultShader = BuiltInTestShaders.defaultTestShader()
    private val defaultIsfShader = BuiltInIsfShaders.pulseGridIsfShader()
    private val defaultPlan = ShaderPassGraphBuilder.build(defaultShader)

    @Volatile
    private var activeShadertoyDefinition: ShaderDefinition = defaultShader

    @Volatile
    private var activeIsfDefinition: ShaderDefinition = defaultIsfShader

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
            activeShaderFormat = defaultShader.metadata.format,
            activeShaderDescription = defaultShader.metadata.description,
            activeShaderLicense = defaultShader.metadata.license,
            activeShaderCompatibility = defaultShader.metadata.compatibilityStatus,
            activeShaderDiagnostics = defaultShader.metadata.diagnostics,
            activeIsfShaderId = defaultIsfShader.metadata.id,
            activeIsfInputs = defaultIsfShader.resolvedIsfDocument()?.metadata?.inputs.orEmpty(),
            activeIsfPasses = defaultIsfShader.resolvedIsfDocument()?.metadata?.effectivePasses().orEmpty(),
            isfInputValues = defaultIsfShader.resolvedIsfDocument()?.metadata?.defaultInputValues().orEmpty(),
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
            if (shaderRenderer.currentShader().metadata.format == ShaderFormat.ISF_GLSL) {
                errorCoordinator.onIsfEngineError(err)
            } else {
                errorCoordinator.onShaderEngineError(err)
            }
            _visualizerState.update { errorCoordinator.applyTo(it) }
        },
        userImageTextureLoader = userImageTextureLoader
    )

    val compositeRenderer: AuralisCompositeVisualizerRenderer = AuralisCompositeVisualizerRenderer(
        shaderRenderer = shaderRenderer,
        oscilloscopeRenderer = oscilloscopeRenderer
    )

    override fun activeShadertoyId(): String = activeShadertoyDefinition.metadata.id

    override suspend fun setActiveShader(definition: ShaderDefinition) {
        if (definition.metadata.format == ShaderFormat.ISF_GLSL) {
            activeIsfDefinition = definition
            val isfDoc = definition.resolvedIsfDocument()
            val defaults = isfDoc?.metadata?.defaultInputValues().orEmpty()
            shaderRenderer.setIsfInputValues(defaults)
        } else {
            activeShadertoyDefinition = definition
        }
        shaderRenderer.setShader(definition)
        applyActiveShaderMetadata(definition, resetIsfValuesToDefaults = definition.metadata.format == ShaderFormat.ISF_GLSL)
    }

    override suspend fun restoreModeShaders(
        shadertoyDefinition: ShaderDefinition,
        isfDefinition: ShaderDefinition
    ) {
        activeShadertoyDefinition = shadertoyDefinition
        activeIsfDefinition = isfDefinition
        val targetDef = if (_visualizerState.value.visualizationMode == VisualizationEngineMode.ISF_ENGINE) {
            isfDefinition
        } else {
            shadertoyDefinition
        }
        shaderRenderer.setShader(targetDef)
        applyActiveShaderMetadata(targetDef, resetIsfValuesToDefaults = targetDef.metadata.format == ShaderFormat.ISF_GLSL)
    }

    override suspend fun setIsfInputValues(values: Map<String, IsfInputValue>) {
        shaderRenderer.setIsfInputValues(values)
        _visualizerState.update { it.copy(isfInputValues = values) }
    }

    override suspend fun updateAvailableShaders(shaders: List<ShaderMetadata>) {
        _visualizerState.update { it.copy(availableShaders = shaders) }
    }

    override suspend fun setImportStatusMessage(message: String?) {
        _visualizerState.update { it.copy(isfImportStatusMessage = message) }
    }

    private fun applyActiveShaderMetadata(
        definition: ShaderDefinition,
        resetIsfValuesToDefaults: Boolean
    ) {
        val plan = ShaderPassGraphBuilder.build(definition)
        val isfDoc = definition.resolvedIsfDocument()
        val isIsf = definition.metadata.format == ShaderFormat.ISF_GLSL
        _visualizerState.update { state ->
            val nextInputs = isfDoc?.metadata?.inputs
                ?: if (isIsf) emptyList() else state.activeIsfInputs
            val nextPasses = isfDoc?.metadata?.effectivePasses()
                ?: if (isIsf) emptyList() else state.activeIsfPasses
            val nextValues = when {
                isIsf && resetIsfValuesToDefaults -> isfDoc?.metadata?.defaultInputValues().orEmpty()
                else -> state.isfInputValues
            }
            val nextState = state.copy(
                activeShaderId = definition.metadata.id,
                activeShaderName = definition.metadata.name,
                activeShaderAuthor = definition.metadata.author,
                activeShaderPassCount = plan.executionOrder.size.coerceAtLeast(definition.effectivePasses().size),
                activeShaderUsesFeedback = plan.feedbackPasses.isNotEmpty(),
                activeShaderFormat = definition.metadata.format,
                activeShaderDescription = definition.metadata.description,
                activeShaderLicense = definition.metadata.license,
                activeShaderCompatibility = if (isIsf) {
                    definition.metadata.compatibilityStatus
                } else {
                    IsfCompatibilityStatus.COMPATIBLE
                },
                activeShaderDiagnostics = if (isIsf) {
                    definition.metadata.diagnostics
                } else {
                    emptyList()
                },
                activeIsfShaderId = if (isIsf) definition.metadata.id else activeIsfDefinition.metadata.id,
                activeIsfInputs = nextInputs,
                activeIsfPasses = nextPasses,
                isfInputValues = nextValues
            )
            errorCoordinator.applyTo(nextState)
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
            VisualizationEngineMode.SHADER_ENGINE,
            VisualizationEngineMode.ISF_ENGINE -> shaderRenderer.setTouch(normalizedX, normalizedY, isPressed)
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
        applyModeChange(mode = mode, oscilloscopeSettingsOverride = null)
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
        applyModeChange(mode = mode, oscilloscopeSettingsOverride = settings.sanitized())
    }

    private fun applyModeChange(
        mode: VisualizationEngineMode,
        oscilloscopeSettingsOverride: OscilloscopeSettings?
    ) {
        if (oscilloscopeSettingsOverride != null) {
            oscilloscopeRenderer.settings = oscilloscopeSettingsOverride
        }
        compositeRenderer.mode = mode
        if (mode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE ||
            mode == VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
        ) {
            oscilloscopeRenderer.mode = mode
            oscilloscopeRenderer.clearPersistence()
        }

        val targetShader = when (mode) {
            VisualizationEngineMode.ISF_ENGINE -> activeIsfDefinition
            VisualizationEngineMode.SHADER_ENGINE -> activeShadertoyDefinition
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> null
        }

        if (targetShader != null) {
            shaderRenderer.setShader(targetShader)
            if (targetShader.metadata.format == ShaderFormat.ISF_GLSL) {
                val defaults = targetShader.resolvedIsfDocument()?.metadata?.defaultInputValues().orEmpty()
                val currentValues = _visualizerState.value.isfInputValues
                val merged = if (currentValues.keys.containsAll(defaults.keys) && defaults.isNotEmpty()) {
                    currentValues
                } else {
                    defaults
                }
                shaderRenderer.setIsfInputValues(merged)
            }
            applyActiveShaderMetadata(targetShader, resetIsfValuesToDefaults = false)
        }

        _visualizerState.update { state ->
            val withOsc = if (oscilloscopeSettingsOverride != null) {
                state.copy(oscilloscopeSettings = oscilloscopeSettingsOverride)
            } else {
                state
            }
            errorCoordinator.applyModeTransition(withOsc, mode)
        }
    }

    companion object {
        fun engineNameForMode(mode: VisualizationEngineMode): String = when (mode) {
            VisualizationEngineMode.SHADER_ENGINE -> "Auralis OpenGL ES 3.0 Shadertoy Engine"
            VisualizationEngineMode.ISF_ENGINE -> "Auralis OpenGL ES 3.0 ISF Engine"
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> "Auralis Classic Oscilloscope (X-T)"
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Auralis Stereo XY Vectorscope"
        }
    }
}

/**
 * Pure-Kotlin coordinator owning independent Shadertoy, ISF, and Oscilloscope renderer error states.
 * Sequential surface initialization or failure of one engine cannot clear or leak into another mode's
 * active error state.
 */
internal class VisualizerEngineErrorCoordinator {
    @Volatile
    var shaderEngineError: String? = null
        private set

    @Volatile
    var isfEngineError: String? = null
        private set

    @Volatile
    var oscilloscopeError: String? = null
        private set

    fun onShaderEngineError(err: String?) {
        shaderEngineError = err
    }

    fun onIsfEngineError(err: String?) {
        isfEngineError = err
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
            VisualizationEngineMode.ISF_ENGINE -> isfEngineError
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
