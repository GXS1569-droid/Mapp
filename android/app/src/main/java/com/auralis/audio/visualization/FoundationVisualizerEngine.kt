package com.auralis.audio.visualization

import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.ShaderPassGraphBuilder
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.visualization.shader.BuiltInIsfShaders
import com.auralis.audio.visualization.shader.BuiltInTestShaders
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Lightweight no-op fallback [VisualizerEngine] used only in JVM unit tests that do not construct
 * a GLSurfaceView renderer. Production uses [AuralisVisualizerEngine].
 */
class FoundationVisualizerEngine : VisualizerEngine {
    override val isNativeLibraryLoaded: Boolean = false

    private val defaultShader = BuiltInTestShaders.defaultTestShader()
    private val defaultIsfShader = BuiltInIsfShaders.pulseGridIsfShader()

    private var activeShadertoyDef: ShaderDefinition = defaultShader
    private var activeIsfDef: ShaderDefinition = defaultIsfShader

    private val _visualizerState = MutableStateFlow(
        VisualizerState(
            enabled = false,
            targetFps = 60,
            audioSensitivity = 1.0f,
            beatDetectionSensitivity = 1.0f,
            engineStatus = VisualizerEngineStatus.NOT_INTEGRATED,
            visualizationMode = VisualizationEngineMode.SHADER_ENGINE,
            engineName = AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.SHADER_ENGINE),
            activeShaderId = defaultShader.metadata.id,
            activeShaderName = defaultShader.metadata.name,
            activeShaderAuthor = defaultShader.metadata.author,
            activeShaderFormat = defaultShader.metadata.format,
            activeShaderDescription = defaultShader.metadata.description,
            activeShaderLicense = defaultShader.metadata.license,
            activeIsfShaderId = defaultIsfShader.metadata.id,
            activeIsfInputs = defaultIsfShader.resolvedIsfDocument()?.metadata?.inputs.orEmpty(),
            activeIsfPasses = defaultIsfShader.resolvedIsfDocument()?.metadata?.effectivePasses().orEmpty(),
            isfInputValues = defaultIsfShader.resolvedIsfDocument()?.metadata?.defaultInputValues().orEmpty(),
            availableShaders = BuiltInTestShaders.allBuiltInMetadata()
        )
    )
    override val visualizerState: StateFlow<VisualizerState> = _visualizerState.asStateFlow()

    override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) = Unit
    override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) = Unit

    override fun onSurfaceCreated(widthPx: Int, heightPx: Int) = Unit
    override fun onSurfaceChanged(widthPx: Int, heightPx: Int) = Unit
    override fun onDrawFrame() = Unit
    override fun onSurfaceDestroyed() = Unit
    override fun onTouchInput(normalizedX: Float, normalizedY: Float, isPressed: Boolean) = Unit

    override suspend fun setEnabled(enabled: Boolean) {
        _visualizerState.update { it.copy(enabled = enabled) }
    }

    override suspend fun setFullScreen(fullScreen: Boolean) {
        _visualizerState.update { it.copy(isFullScreen = fullScreen) }
    }

    override fun activeShadertoyId(): String = activeShadertoyDef.metadata.id

    override suspend fun setActiveShader(definition: ShaderDefinition) {
        if (definition.metadata.format == ShaderFormat.ISF_GLSL) {
            activeIsfDef = definition
        } else {
            activeShadertoyDef = definition
        }
        applyShaderMeta(definition, resetIsfValues = definition.metadata.format == ShaderFormat.ISF_GLSL)
    }

    override suspend fun restoreModeShaders(
        shadertoyDefinition: ShaderDefinition,
        isfDefinition: ShaderDefinition
    ) {
        activeShadertoyDef = shadertoyDefinition
        activeIsfDef = isfDefinition
        val activeDef = if (_visualizerState.value.visualizationMode == VisualizationEngineMode.ISF_ENGINE) {
            isfDefinition
        } else {
            shadertoyDefinition
        }
        applyShaderMeta(activeDef, resetIsfValues = activeDef.metadata.format == ShaderFormat.ISF_GLSL)
    }

    override suspend fun setIsfInputValues(values: Map<String, IsfInputValue>) {
        _visualizerState.update { it.copy(isfInputValues = values) }
    }

    override suspend fun updateAvailableShaders(shaders: List<ShaderMetadata>) {
        _visualizerState.update { it.copy(availableShaders = shaders) }
    }

    override suspend fun setImportStatusMessage(message: String?) {
        _visualizerState.update { it.copy(isfImportStatusMessage = message) }
    }

    private fun applyShaderMeta(definition: ShaderDefinition, resetIsfValues: Boolean) {
        val plan = ShaderPassGraphBuilder.build(definition)
        val isfDoc = definition.resolvedIsfDocument()
        val isIsf = definition.metadata.format == ShaderFormat.ISF_GLSL
        _visualizerState.update { state ->
            state.copy(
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
                activeIsfShaderId = if (isIsf) definition.metadata.id else activeIsfDef.metadata.id,
                activeIsfInputs = isfDoc?.metadata?.inputs ?: if (isIsf) emptyList() else state.activeIsfInputs,
                activeIsfPasses = isfDoc?.metadata?.effectivePasses() ?: if (isIsf) emptyList() else state.activeIsfPasses,
                isfInputValues = if (isIsf && resetIsfValues) {
                    isfDoc?.metadata?.defaultInputValues().orEmpty()
                } else {
                    state.isfInputValues
                }
            )
        }
    }

    override suspend fun updateSensitivity(audioSensitivity: Float, beatSensitivity: Float) {
        _visualizerState.update {
            it.copy(
                audioSensitivity = audioSensitivity.coerceIn(0.2f, 2.5f),
                beatDetectionSensitivity = beatSensitivity.coerceIn(0.2f, 2.5f)
            )
        }
    }

    override suspend fun updateBrightness(brightness: Float) {
        _visualizerState.update { it.copy(brightness = brightness.coerceIn(0.4f, 1.6f)) }
    }

    override suspend fun updateTargetFps(fps: Int) {
        _visualizerState.update { it.copy(targetFps = fps.coerceIn(30, 120)) }
    }

    override suspend fun updateQuality(quality: VisualizerQuality) {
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
        _visualizerState.update {
            it.copy(
                enabled = enabled,
                targetFps = targetFps.coerceIn(30, 120),
                quality = quality,
                brightness = brightness.coerceIn(0.4f, 1.6f),
                audioSensitivity = audioSensitivity.coerceIn(0.2f, 2.5f),
                beatDetectionSensitivity = beatSensitivity.coerceIn(0.2f, 2.5f)
            )
        }
    }

    override suspend fun setVisualizationMode(mode: VisualizationEngineMode) {
        when (mode) {
            VisualizationEngineMode.ISF_ENGINE -> applyShaderMeta(activeIsfDef, resetIsfValues = false)
            VisualizationEngineMode.SHADER_ENGINE -> applyShaderMeta(activeShadertoyDef, resetIsfValues = false)
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> Unit
        }
        _visualizerState.update {
            it.copy(
                visualizationMode = mode,
                engineName = AuralisVisualizerEngine.engineNameForMode(mode)
            )
        }
    }

    override suspend fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {
        _visualizerState.update { it.copy(oscilloscopeSettings = settings.sanitized()) }
    }

    override suspend fun restoreOscilloscopeState(
        mode: VisualizationEngineMode,
        settings: OscilloscopeSettings
    ) {
        when (mode) {
            VisualizationEngineMode.ISF_ENGINE -> applyShaderMeta(activeIsfDef, resetIsfValues = false)
            VisualizationEngineMode.SHADER_ENGINE -> applyShaderMeta(activeShadertoyDef, resetIsfValues = false)
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> Unit
        }
        _visualizerState.update {
            it.copy(
                visualizationMode = mode,
                engineName = AuralisVisualizerEngine.engineNameForMode(mode),
                oscilloscopeSettings = settings.sanitized()
            )
        }
    }
}
