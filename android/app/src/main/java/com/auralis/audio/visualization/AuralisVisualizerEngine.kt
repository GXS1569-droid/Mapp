package com.auralis.audio.visualization

import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.OscilloscopeTelemetry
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
import com.auralis.audio.visualization.engine.AuralisVisualSurfaceRenderer
import com.auralis.audio.visualization.engine.AuralisVisualizationManager
import com.auralis.audio.visualization.engine.VisualizationRegistry
import com.auralis.audio.visualization.lasershow.LaserShowEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.max

/**
 * Production visualization engine backed by [AudioSpectrumAnalyzer], [AuralisVisualSurfaceRenderer]
 * (Categories B-H across 56 original visualizations), and [AuralisOscilloscopeGlRenderer]
 * (Category A Dual-Mode Oscilloscopes) multiplexed via [AuralisCompositeVisualizerRenderer].
 */
class AuralisVisualizerEngine(
    nanoTimeProvider: () -> Long = { System.nanoTime() }
) : VisualizerEngine {

    val spectrumAnalyzer = AudioSpectrumAnalyzer(nanoTimeProvider = nanoTimeProvider)
    val visualizationManager = AuralisVisualizationManager(VisualizationRegistry.DEFAULT_VISUALIZATION_ID)

    override val isNativeLibraryLoaded: Boolean = true

    @Volatile
    private var lastNonOscVisualId: String = VisualizationRegistry.DEFAULT_VISUALIZATION_ID

    @Volatile
    var spectrumConsumerActive: Boolean = false
        set(value) {
            val prev = field
            field = value
            if (prev && !value && !_visualizerState.value.enabled) {
                spectrumAnalyzer.reset()
            }
        }

    private val defaultDescriptor = VisualizationRegistry.findDescriptor(VisualizationRegistry.DEFAULT_VISUALIZATION_ID)!!

    private val _visualizerState = MutableStateFlow(
        VisualizerState(
            enabled = true,
            targetFps = 60,
            quality = VisualizerQuality.HIGH,
            brightness = 1.0f,
            audioSensitivity = 1.0f,
            beatDetectionSensitivity = 1.0f,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = engineNameForMode(VisualizationEngineMode.AURALIS_VISUAL_ENGINE),
            visualizationMode = VisualizationEngineMode.AURALIS_VISUAL_ENGINE,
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

    private val errorCoordinator = VisualizerEngineErrorCoordinator()

    val oscilloscopeRenderer: AuralisOscilloscopeGlRenderer = AuralisOscilloscopeGlRenderer(
        spectrumAnalyzer = spectrumAnalyzer,
        onTelemetryUpdate = { telemetry ->
            _visualizerState.update { state ->
                state.copy(
                    measuredFps = telemetry.measuredFps,
                    currentRmsLevel = max(telemetry.rmsLeft, telemetry.rmsRight),
                    currentPeakLevel = max(telemetry.peakLeft, telemetry.peakRight),
                    stereoCorrelation = telemetry.stereoCorrelation,
                    isAudioActive = telemetry.isActiveSignal,
                    oscilloscopeTelemetry = telemetry
                )
            }
        },
        onEngineError = { err ->
            errorCoordinator.onOscilloscopeError(err)
            _visualizerState.update { errorCoordinator.applyTo(it) }
        }
    )

    val visualSurfaceRenderer: AuralisVisualSurfaceRenderer = AuralisVisualSurfaceRenderer(
        spectrumAnalyzer = spectrumAnalyzer,
        visualizationManager = visualizationManager,
        onTelemetryUpdate = { telemetry ->
            _visualizerState.update { state ->
                state.copy(
                    measuredFps = telemetry.measuredFps,
                    currentBassLevel = telemetry.bass,
                    currentMidLevel = telemetry.mid,
                    currentTrebleLevel = telemetry.treble,
                    currentRmsLevel = telemetry.rms,
                    currentPeakLevel = telemetry.peak,
                    currentBeatPulse = telemetry.beatPulse,
                    estimatedBpm = telemetry.estimatedBpm,
                    stereoCorrelation = telemetry.stereoCorrelation,
                    stereoWidth = telemetry.stereoWidth,
                    isAudioActive = telemetry.isAudioActive,
                    adaptiveWorkloadScale = telemetry.adaptiveWorkloadScale
                )
            }
        },
        onFallbackNotice = { notice ->
            val currentDesc = visualizationManager.activeDescriptor()
            _visualizerState.update { state ->
                state.copy(
                    activeVisualizationId = currentDesc.id,
                    activeVisualizationName = currentDesc.name,
                    activeVisualizationCategory = currentDesc.category,
                    activeMainCategory = currentDesc.primaryCategory,
                    activeVisualizationDescription = currentDesc.description,
                    activeRenderTech = currentDesc.renderTech,
                    activeConfig = visualizationManager.currentConfigSnapshot(),
                    supportedParameters = currentDesc.supportedParameters,
                    customParameterDefs = currentDesc.customParameterDefs,
                    fallbackNotice = notice
                )
            }
        },
        onEngineError = { err ->
            errorCoordinator.onVisualEngineError(err)
            _visualizerState.update { errorCoordinator.applyTo(it) }
        }
    )

    val laserShowEngine: LaserShowEngine = LaserShowEngine(
        spectrumAnalyzer = spectrumAnalyzer,
        onEngineError = { err ->
            errorCoordinator.onLaserShowError(err)
            _visualizerState.update { errorCoordinator.applyTo(it) }
        }
    )

    val compositeRenderer: AuralisCompositeVisualizerRenderer = AuralisCompositeVisualizerRenderer(
        visualRenderer = visualSurfaceRenderer,
        oscilloscopeRenderer = oscilloscopeRenderer,
        laserShowRenderer = laserShowEngine.renderer
    )

    override suspend fun selectVisualization(visualizationId: String) {
        val desc = VisualizationRegistry.findDescriptor(visualizationId)
            ?: VisualizationRegistry.findDescriptor(VisualizationRegistry.DEFAULT_VISUALIZATION_ID)!!
        val targetMode = VisualizationRegistry.resolveEngineModeForVisualization(desc.id)

        if (targetMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
            lastNonOscVisualId = desc.id
            visualizationManager.selectVisualization(desc.id)
        } else {
            oscilloscopeRenderer.mode = targetMode
            oscilloscopeRenderer.clearPersistence()
        }
        compositeRenderer.mode = targetMode

        val config = if (targetMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
            visualizationManager.currentConfigSnapshot()
        } else {
            desc.defaultConfig
        }

        _visualizerState.update { state ->
            val updated = state.copy(
                activeVisualizationId = desc.id,
                activeVisualizationName = desc.name,
                activeVisualizationCategory = desc.category,
                activeMainCategory = desc.primaryCategory,
                activeVisualizationDescription = desc.description,
                activeRenderTech = desc.renderTech,
                activeConfig = config,
                supportedParameters = desc.supportedParameters,
                customParameterDefs = desc.customParameterDefs,
                activePresetId = null,
                activePresetName = null,
                fallbackNotice = null,
                recentVisualizationIds = prependRecentId(state.recentVisualizationIds, desc.id)
            )
            errorCoordinator.applyModeTransition(updated, targetMode)
        }
    }

    override suspend fun nextVisualization(categoryFilter: VisualizationCategory?): String {
        val nextId = VisualizationRegistry.nextId(
            currentId = _visualizerState.value.activeVisualizationId,
            categoryFilter = categoryFilter
        )
        selectVisualization(nextId)
        return nextId
    }

    override suspend fun previousVisualization(categoryFilter: VisualizationCategory?): String {
        val prevId = VisualizationRegistry.previousId(
            currentId = _visualizerState.value.activeVisualizationId,
            categoryFilter = categoryFilter
        )
        selectVisualization(prevId)
        return prevId
    }

    override suspend fun updateVisualizationConfig(config: VisualizationConfig) {
        val sanitized = visualizationManager.updateActiveConfig(config)
        _visualizerState.update {
            it.copy(
                activeConfig = sanitized,
                activePresetId = null,
                activePresetName = null
            )
        }
    }

    override suspend fun applyVisualPreset(preset: VisualPreset) {
        val desc = VisualizationRegistry.findDescriptor(preset.visualizationId) ?: return
        val targetMode = VisualizationRegistry.resolveEngineModeForVisualization(desc.id)
        if (targetMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
            lastNonOscVisualId = desc.id
            visualizationManager.selectVisualization(desc.id)
            visualizationManager.updateConfigFor(desc.id, preset.config)
        } else {
            oscilloscopeRenderer.mode = targetMode
            oscilloscopeRenderer.clearPersistence()
        }
        compositeRenderer.mode = targetMode

        _visualizerState.update { state ->
            val updated = state.copy(
                activeVisualizationId = desc.id,
                activeVisualizationName = desc.name,
                activeVisualizationCategory = desc.category,
                activeMainCategory = desc.primaryCategory,
                activeVisualizationDescription = desc.description,
                activeRenderTech = desc.renderTech,
                activeConfig = preset.config.sanitizedFor(desc),
                supportedParameters = desc.supportedParameters,
                customParameterDefs = desc.customParameterDefs,
                activePresetId = preset.id,
                activePresetName = preset.name,
                fallbackNotice = null,
                recentVisualizationIds = prependRecentId(state.recentVisualizationIds, desc.id)
            )
            errorCoordinator.applyModeTransition(updated, targetMode)
        }
    }

    override suspend fun clearActivePresetMarker() {
        _visualizerState.update { it.copy(activePresetId = null, activePresetName = null) }
    }

    override suspend fun restoreVisualConfigs(
        configs: Map<String, VisualizationConfig>,
        activeId: String,
        favoriteIds: Set<String>
    ) {
        val desc = VisualizationRegistry.findDescriptor(activeId)
            ?: VisualizationRegistry.findDescriptor(VisualizationRegistry.DEFAULT_VISUALIZATION_ID)!!
        val targetMode = VisualizationRegistry.resolveEngineModeForVisualization(desc.id)

        val renderableActiveId = if (!desc.isBuiltInOscilloscope) {
            lastNonOscVisualId = desc.id
            desc.id
        } else {
            lastNonOscVisualId
        }

        visualizationManager.restoreConfigs(configs, renderableActiveId)
        if (targetMode != VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
            oscilloscopeRenderer.mode = targetMode
            oscilloscopeRenderer.clearPersistence()
        }
        compositeRenderer.mode = targetMode

        val activeCfg = if (targetMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
            visualizationManager.currentConfigSnapshot()
        } else {
            desc.defaultConfig
        }

        _visualizerState.update { state ->
            val updated = state.copy(
                activeVisualizationId = desc.id,
                activeVisualizationName = desc.name,
                activeVisualizationCategory = desc.category,
                activeMainCategory = desc.primaryCategory,
                activeVisualizationDescription = desc.description,
                activeRenderTech = desc.renderTech,
                activeConfig = activeCfg,
                supportedParameters = desc.supportedParameters,
                customParameterDefs = desc.customParameterDefs,
                favoriteVisualizationIds = favoriteIds
            )
            errorCoordinator.applyModeTransition(updated, targetMode)
        }
    }

    override suspend fun updateFavoriteVisualizations(favoriteIds: Set<String>) {
        _visualizerState.update { it.copy(favoriteVisualizationIds = favoriteIds) }
    }

    override suspend fun setPresetStatusMessage(message: String?) {
        _visualizerState.update { it.copy(presetStatusMessage = message) }
    }

    override suspend fun updatePerformanceMode(mode: VisualizationPerformanceMode) {
        visualSurfaceRenderer.performanceMode = mode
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

    private fun prependRecentId(existing: List<String>, newId: String): List<String> =
        (listOf(newId) + existing.filter { it != newId }).take(24)

    override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
        submitPcmFrames(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
    }

    override fun submitPcmFrames(
        interleavedSamples: ShortArray,
        length: Int,
        sampleRateHz: Int,
        channelCount: Int
    ) {
        if (!_visualizerState.value.enabled && !spectrumConsumerActive) return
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
        if (!_visualizerState.value.enabled && !spectrumConsumerActive) return
        spectrumAnalyzer.submitFloatPcm(
            interleaved = interleavedSamples,
            length = length.coerceAtMost(interleavedSamples.size),
            sampleRateHz = sampleRateHz,
            channelCount = channelCount
        )
    }

    override fun sampleLogSpectrumBars(outBands: FloatArray): Boolean {
        return spectrumAnalyzer.readLogSpectrumBars(
            outBands = outBands,
            sensitivity = _visualizerState.value.audioSensitivity
        )
    }

    override fun onStreamDiscontinuity() {
        spectrumAnalyzer.onStreamDiscontinuity()
        oscilloscopeRenderer.clearPersistence()
        visualSurfaceRenderer.resetAudioAnalysis()
        laserShowEngine.onStreamDiscontinuity()
    }

    override fun onSurfaceCreated(widthPx: Int, heightPx: Int) {
        visualSurfaceRenderer.onSurfaceCreatedInternal(widthPx, heightPx)
        oscilloscopeRenderer.onSurfaceCreatedInternal(widthPx, heightPx)
        laserShowEngine.renderer.onSurfaceCreatedInternal(widthPx, heightPx)
    }

    override fun onSurfaceChanged(widthPx: Int, heightPx: Int) {
        visualSurfaceRenderer.onSurfaceChangedInternal(widthPx, heightPx)
        oscilloscopeRenderer.onSurfaceChangedInternal(widthPx, heightPx)
        laserShowEngine.renderer.onSurfaceChangedInternal(widthPx, heightPx)
    }

    override fun onDrawFrame() {
        compositeRenderer.onDrawFrame(null)
        if (_visualizerState.value.visualizationMode == VisualizationEngineMode.LASER_SHOW) {
            val lsState = laserShowEngine.state.value
            val t = lsState.telemetry
            _visualizerState.update {
                it.copy(
                    measuredFps = t.measuredFps,
                    currentBassLevel = t.bassLevel,
                    currentMidLevel = t.midLevel,
                    currentTrebleLevel = t.trebleLevel,
                    currentBeatPulse = t.beatPulse,
                    isAudioActive = t.isAudioActive,
                    laserShowState = lsState
                )
            }
        }
    }

    override fun onSurfaceDestroyed() {
        compositeRenderer.releaseGlResources()
    }

    override fun onTouchInput(normalizedX: Float, normalizedY: Float, isPressed: Boolean) {
        if (_visualizerState.value.visualizationMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
            visualSurfaceRenderer.setTouch(normalizedX, normalizedY, isPressed)
        }
    }

    override suspend fun setEnabled(enabled: Boolean) {
        oscilloscopeRenderer.enabled = enabled
        visualSurfaceRenderer.enabled = enabled
        laserShowEngine.enabled = enabled
        if (!enabled) {
            oscilloscopeRenderer.clearPersistence()
            visualSurfaceRenderer.resetAudioAnalysis()
            laserShowEngine.onStreamDiscontinuity()
        }
        _visualizerState.update {
            it.copy(
                enabled = enabled,
                currentBassLevel = if (enabled) it.currentBassLevel else 0f,
                currentMidLevel = if (enabled) it.currentMidLevel else 0f,
                currentTrebleLevel = if (enabled) it.currentTrebleLevel else 0f,
                currentRmsLevel = if (enabled) it.currentRmsLevel else 0f,
                currentPeakLevel = if (enabled) it.currentPeakLevel else 0f,
                currentBeatPulse = if (enabled) it.currentBeatPulse else 0f,
                isAudioActive = if (enabled) it.isAudioActive else false,
                oscilloscopeTelemetry = if (enabled) it.oscilloscopeTelemetry else OscilloscopeTelemetry(),
                laserShowState = laserShowEngine.state.value
            )
        }
        if (!enabled && !spectrumConsumerActive) {
            spectrumAnalyzer.reset()
        }
    }

    override suspend fun setFullScreen(fullScreen: Boolean) {
        _visualizerState.update { it.copy(isFullScreen = fullScreen) }
    }

    override suspend fun updateSensitivity(audioSensitivity: Float, beatSensitivity: Float) {
        val clampedAudio = audioSensitivity.coerceIn(0.2f, 2.5f)
        val clampedBeat = beatSensitivity.coerceIn(0.2f, 2.5f)
        visualSurfaceRenderer.audioSensitivity = clampedAudio
        visualSurfaceRenderer.beatSensitivity = clampedBeat
        _visualizerState.update {
            it.copy(
                audioSensitivity = clampedAudio,
                beatDetectionSensitivity = clampedBeat
            )
        }
    }

    override suspend fun updateBrightness(brightness: Float) {
        val clamped = brightness.coerceIn(0.4f, 1.6f)
        visualSurfaceRenderer.brightness = clamped
        _visualizerState.update { it.copy(brightness = clamped) }
    }

    override suspend fun updateTargetFps(fps: Int) {
        val clamped = fps.coerceIn(30, 120)
        oscilloscopeRenderer.targetFps = clamped
        visualSurfaceRenderer.targetFps = clamped
        laserShowEngine.targetFps = clamped
        _visualizerState.update { it.copy(targetFps = clamped) }
    }

    override suspend fun updateQuality(quality: VisualizerQuality) {
        visualSurfaceRenderer.quality = quality
        _visualizerState.update { it.copy(quality = quality) }
    }

    override suspend fun updateDelayMs(delayMs: Int) {
        val sanitized = VisualizationDelayConfig.sanitizeDelayMs(delayMs)
        spectrumAnalyzer.updateDelayMs(sanitized)
        _visualizerState.update { it.copy(visualizationDelayMs = sanitized) }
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
        val fps = targetFps.coerceIn(30, 120)
        val bright = brightness.coerceIn(0.4f, 1.6f)
        val audio = audioSensitivity.coerceIn(0.2f, 2.5f)
        val beat = beatSensitivity.coerceIn(0.2f, 2.5f)
        val sanitizedDelay = VisualizationDelayConfig.sanitizeDelayMs(delayMs)

        oscilloscopeRenderer.enabled = enabled
        visualSurfaceRenderer.enabled = enabled
        laserShowEngine.enabled = enabled
        oscilloscopeRenderer.targetFps = fps
        visualSurfaceRenderer.targetFps = fps
        laserShowEngine.targetFps = fps
        visualSurfaceRenderer.quality = quality
        visualSurfaceRenderer.brightness = bright
        visualSurfaceRenderer.audioSensitivity = audio
        visualSurfaceRenderer.beatSensitivity = beat
        spectrumAnalyzer.updateDelayMs(sanitizedDelay)

        _visualizerState.update {
            it.copy(
                enabled = enabled,
                targetFps = fps,
                quality = quality,
                brightness = bright,
                audioSensitivity = audio,
                beatDetectionSensitivity = beat,
                visualizationDelayMs = sanitizedDelay
            )
        }
        if (!enabled && !spectrumConsumerActive) {
            spectrumAnalyzer.reset()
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

        val visId = VisualizationRegistry.visualizationIdForEngineMode(mode, lastNonOscVisualId)
        val desc = VisualizationRegistry.findDescriptor(visId) ?: defaultDescriptor
        if (!desc.isBuiltInOscilloscope) {
            lastNonOscVisualId = desc.id
            visualizationManager.selectVisualization(desc.id)
        }

        val activeCfg = if (mode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
            visualizationManager.currentConfigSnapshot()
        } else {
            desc.defaultConfig
        }

        _visualizerState.update { state ->
            val withMode = state.copy(
                activeVisualizationId = desc.id,
                activeVisualizationName = desc.name,
                activeVisualizationCategory = desc.category,
                activeMainCategory = desc.primaryCategory,
                activeVisualizationDescription = desc.description,
                activeRenderTech = desc.renderTech,
                activeConfig = activeCfg,
                supportedParameters = desc.supportedParameters,
                customParameterDefs = desc.customParameterDefs,
                oscilloscopeSettings = oscilloscopeSettingsOverride ?: state.oscilloscopeSettings
            )
            errorCoordinator.applyModeTransition(withMode, mode)
        }
    }

    override suspend fun updateLaserShowSettings(settings: LaserShowSettings) {
        laserShowEngine.updateSettings(settings)
        syncLaserShowState()
    }

    override suspend fun setLaserShowOperatingMode(operatingMode: LaserShowOperatingMode) {
        laserShowEngine.setOperatingMode(operatingMode)
        syncLaserShowState()
    }

    override suspend fun selectLaserShowScene(scene: LaserShowSceneType) {
        laserShowEngine.selectScene(scene)
        syncLaserShowState()
    }

    override suspend fun triggerNextLaserShowScene() {
        laserShowEngine.triggerNextEvolutionScene()
        syncLaserShowState()
    }

    override suspend fun selectLaserShowBeamStyle(beamStyle: LaserShowBeamStyle) {
        laserShowEngine.selectBeamStyle(beamStyle)
        syncLaserShowState()
    }

    override suspend fun resetLaserShowSettings() {
        laserShowEngine.resetSettings()
        syncLaserShowState()
    }

    override suspend fun applyLaserShowPreset(preset: LaserShowPreset) {
        laserShowEngine.applyPreset(preset)
        syncLaserShowState()
    }

    override suspend fun saveCustomLaserShowPreset(name: String): LaserShowPreset {
        val created = laserShowEngine.saveCustomPreset(name)
        syncLaserShowState()
        return created
    }

    override suspend fun renameCustomLaserShowPreset(presetId: String, newName: String) {
        laserShowEngine.renameCustomPreset(presetId, newName)
        syncLaserShowState()
    }

    override suspend fun duplicateLaserShowPreset(presetId: String) {
        laserShowEngine.duplicatePreset(presetId)
        syncLaserShowState()
    }

    override suspend fun deleteCustomLaserShowPreset(presetId: String) {
        laserShowEngine.deleteCustomPreset(presetId)
        syncLaserShowState()
    }

    override suspend fun clearLaserShowPresetStatus() {
        laserShowEngine.clearPresetStatus()
        syncLaserShowState()
    }

    override suspend fun restoreLaserShowState(
        settings: LaserShowSettings,
        customPresets: List<LaserShowPreset>,
        activePresetId: String?
    ) {
        laserShowEngine.restorePersisted(settings, customPresets, activePresetId)
        syncLaserShowState()
    }

    private fun syncLaserShowState() {
        val ls = laserShowEngine.state.value
        _visualizerState.update { it.copy(laserShowState = ls) }
    }

    companion object {
        fun engineNameForMode(mode: VisualizationEngineMode): String = when (mode) {
            VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> "Auralis Visual Engine (OpenGL ES 3.0)"
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> "Auralis Classic Oscilloscope (X-T)"
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Auralis Stereo XY Vectorscope"
            VisualizationEngineMode.LASER_SHOW -> "Auralis Laser Show Engine (OpenGL ES 3.0)"
        }
    }
}

/**
 * Pure-Kotlin coordinator owning independent Visual Engine, Oscilloscope, and Laser Show
 * renderer error states. Sequential surface initialization or failure of one renderer
 * cannot leak into another mode's active error state.
 */
internal class VisualizerEngineErrorCoordinator {
    @Volatile
    var visualEngineError: String? = null
        private set

    @Volatile
    var oscilloscopeError: String? = null
        private set

    @Volatile
    var laserShowError: String? = null
        private set

    fun onVisualEngineError(err: String?) {
        visualEngineError = err
    }

    fun onOscilloscopeError(err: String?) {
        oscilloscopeError = err
    }

    fun onLaserShowError(err: String?) {
        laserShowError = err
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
            VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> visualEngineError
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> oscilloscopeError
            VisualizationEngineMode.LASER_SHOW -> laserShowError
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
