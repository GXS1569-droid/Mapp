package com.auralis.audio.visualization

import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationAutoSwitchConfig
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDelayConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationPerformanceMode
import com.auralis.audio.domain.model.VisualizationPlaylist
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.visualization.engine.VisualizationRegistry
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

    private val defaultDescriptor = VisualizationRegistry.findDescriptor(VisualizationRegistry.DEFAULT_VISUALIZATION_ID)!!
    private var lastNonOscVisualId: String = defaultDescriptor.id
    private val configs = mutableMapOf(defaultDescriptor.id to defaultDescriptor.defaultConfig)

    private val _visualizerState = MutableStateFlow(
        VisualizerState(
            enabled = false,
            targetFps = 60,
            audioSensitivity = 1.0f,
            beatDetectionSensitivity = 1.0f,
            engineStatus = VisualizerEngineStatus.NOT_INTEGRATED,
            visualizationMode = VisualizationEngineMode.AURALIS_VISUAL_ENGINE,
            engineName = AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.AURALIS_VISUAL_ENGINE),
            activeVisualizationId = defaultDescriptor.id,
            activeVisualizationName = defaultDescriptor.name,
            activeVisualizationCategory = defaultDescriptor.category,
            activeMainCategory = defaultDescriptor.primaryCategory,
            activeVisualizationDescription = defaultDescriptor.description,
            activeRenderTech = defaultDescriptor.renderTech,
            activeConfig = defaultDescriptor.defaultConfig,
            supportedParameters = defaultDescriptor.supportedParameters,
            customParameterDefs = defaultDescriptor.customParameterDefs,
            availableVisualizations = VisualizationRegistry.allDescriptors(),
            playlists = VisualizationRegistry.builtInPlaylists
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

    override suspend fun selectVisualization(visualizationId: String) {
        val desc = VisualizationRegistry.findDescriptor(visualizationId) ?: defaultDescriptor
        val targetMode = VisualizationRegistry.resolveEngineModeForVisualization(desc.id)
        if (!desc.isBuiltInOscilloscope) lastNonOscVisualId = desc.id
        val cfg = configs.getOrPut(desc.id) { desc.defaultConfig }
        _visualizerState.update {
            it.copy(
                visualizationMode = targetMode,
                engineName = AuralisVisualizerEngine.engineNameForMode(targetMode),
                activeVisualizationId = desc.id,
                activeVisualizationName = desc.name,
                activeVisualizationCategory = desc.category,
                activeMainCategory = desc.primaryCategory,
                activeVisualizationDescription = desc.description,
                activeRenderTech = desc.renderTech,
                activeConfig = cfg,
                supportedParameters = desc.supportedParameters,
                customParameterDefs = desc.customParameterDefs,
                activePresetId = null,
                activePresetName = null,
                recentVisualizationIds = (listOf(desc.id) + it.recentVisualizationIds.filter { id -> id != desc.id }).take(24)
            )
        }
    }

    override suspend fun nextVisualization(categoryFilter: VisualizationCategory?): String {
        val next = VisualizationRegistry.nextId(_visualizerState.value.activeVisualizationId, categoryFilter)
        selectVisualization(next)
        return next
    }

    override suspend fun previousVisualization(categoryFilter: VisualizationCategory?): String {
        val prev = VisualizationRegistry.previousId(_visualizerState.value.activeVisualizationId, categoryFilter)
        selectVisualization(prev)
        return prev
    }

    override suspend fun updateVisualizationConfig(config: VisualizationConfig) {
        val desc = VisualizationRegistry.findDescriptor(_visualizerState.value.activeVisualizationId)
        val clean = config.sanitizedFor(desc)
        configs[_visualizerState.value.activeVisualizationId] = clean
        _visualizerState.update { it.copy(activeConfig = clean, activePresetId = null, activePresetName = null) }
    }

    override suspend fun applyVisualPreset(preset: VisualPreset) {
        val desc = VisualizationRegistry.findDescriptor(preset.visualizationId) ?: return
        val cleanConfig = preset.config.sanitizedFor(desc)
        configs[desc.id] = cleanConfig
        val mode = VisualizationRegistry.resolveEngineModeForVisualization(desc.id)
        if (!desc.isBuiltInOscilloscope) lastNonOscVisualId = desc.id
        _visualizerState.update {
            it.copy(
                visualizationMode = mode,
                engineName = AuralisVisualizerEngine.engineNameForMode(mode),
                activeVisualizationId = desc.id,
                activeVisualizationName = desc.name,
                activeVisualizationCategory = desc.category,
                activeMainCategory = desc.primaryCategory,
                activeVisualizationDescription = desc.description,
                activeRenderTech = desc.renderTech,
                activeConfig = cleanConfig,
                supportedParameters = desc.supportedParameters,
                customParameterDefs = desc.customParameterDefs,
                activePresetId = preset.id,
                activePresetName = preset.name
            )
        }
    }

    override suspend fun updateFavoriteVisualizations(favoriteIds: Set<String>) {
        _visualizerState.update { it.copy(favoriteVisualizationIds = favoriteIds) }
    }

    override suspend fun setPresetStatusMessage(message: String?) {
        _visualizerState.update { it.copy(presetStatusMessage = message) }
    }

    override suspend fun updatePerformanceMode(mode: VisualizationPerformanceMode) {
        _visualizerState.update { it.copy(performanceMode = mode) }
    }

    override suspend fun updateAutoSwitchConfig(config: VisualizationAutoSwitchConfig) {
        _visualizerState.update { it.copy(autoSwitchConfig = config) }
    }

    override suspend fun setVisualizationPlaylists(
        playlists: List<VisualizationPlaylist>,
        activePlaylistId: String?
    ) {
        _visualizerState.update { state ->
            val resolvedActive = activePlaylistId?.takeIf { id -> playlists.any { it.id == id } }
            state.copy(playlists = playlists, activePlaylistId = resolvedActive)
        }
    }

    override suspend fun setVisualizationQueue(queueIds: List<String>) {
        val valid = queueIds.filter { VisualizationRegistry.isKnownId(it) }.take(64)
        _visualizerState.update { it.copy(visualizationQueue = valid) }
    }

    override suspend fun restoreRecentVisualizations(recentIds: List<String>) {
        val valid = recentIds.filter { VisualizationRegistry.isKnownId(it) }.distinct().take(24)
        _visualizerState.update { it.copy(recentVisualizationIds = valid) }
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

    override suspend fun updateDelayMs(delayMs: Int) {
        _visualizerState.update {
            it.copy(visualizationDelayMs = VisualizationDelayConfig.sanitizeDelayMs(delayMs))
        }
    }

    override suspend fun restoreVisualizerSettings(
        enabled: Boolean,
        targetFps: Int,
        quality: VisualizerQuality,
        brightness: Float,
        audioSensitivity: Float,
        beatSensitivity: Float,
        delayMs: Int
    ) {
        _visualizerState.update {
            it.copy(
                enabled = enabled,
                targetFps = targetFps.coerceIn(30, 120),
                quality = quality,
                brightness = brightness.coerceIn(0.4f, 1.6f),
                audioSensitivity = audioSensitivity.coerceIn(0.2f, 2.5f),
                beatDetectionSensitivity = beatSensitivity.coerceIn(0.2f, 2.5f),
                visualizationDelayMs = VisualizationDelayConfig.sanitizeDelayMs(delayMs)
            )
        }
    }

    override suspend fun setVisualizationMode(mode: VisualizationEngineMode) {
        val id = VisualizationRegistry.visualizationIdForEngineMode(mode, lastNonOscVisualId)
        selectVisualization(id)
    }

    override suspend fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {
        _visualizerState.update { it.copy(oscilloscopeSettings = settings.sanitized()) }
    }

    override suspend fun restoreOscilloscopeState(
        mode: VisualizationEngineMode,
        settings: OscilloscopeSettings
    ) {
        val id = VisualizationRegistry.visualizationIdForEngineMode(mode, lastNonOscVisualId)
        selectVisualization(id)
        _visualizerState.update { it.copy(oscilloscopeSettings = settings.sanitized()) }
    }
}
