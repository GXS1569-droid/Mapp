package com.auralis.audio.visualization

import com.auralis.audio.domain.model.MilkDropImportSummary
import com.auralis.audio.domain.model.MilkDropPresetInfo
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Lightweight no-op fallback [MilkDropEngine] used only in unit tests that do not construct
 * a GLSurfaceView renderer. Production uses [AuralisMilkDropEngine].
 */
class FoundationMilkDropEngine : MilkDropEngine {
    override val isNativeLibraryLoaded: Boolean = false

    private val _visualizerState = MutableStateFlow(
        VisualizerState(
            enabled = false,
            targetFps = 60,
            audioSensitivity = 1.0f,
            beatDetectionSensitivity = 1.0f,
            activePreset = null,
            availablePresets = emptyList(),
            engineStatus = VisualizerEngineStatus.NOT_INTEGRATED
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

    override suspend fun loadPreset(preset: MilkDropPresetInfo) {
        _visualizerState.update { it.copy(activePreset = preset) }
    }

    override suspend fun loadParsedPreset(preset: MilkDropPresetInfo, parsed: ParsedMilkDropPreset) {
        _visualizerState.update { it.copy(activePreset = preset) }
    }

    override suspend fun setPresetCatalog(presets: List<MilkDropPresetInfo>) {
        _visualizerState.update { it.copy(availablePresets = presets) }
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

    override suspend fun updateTransitionDuration(durationSec: Float) {
        _visualizerState.update { it.copy(transitionDurationSec = durationSec.coerceIn(0f, 8f)) }
    }

    override suspend fun updateAutoSwitch(enabled: Boolean, intervalSec: Int) {
        _visualizerState.update {
            it.copy(
                autoSwitchEnabled = enabled,
                autoSwitchIntervalSec = intervalSec.coerceIn(5, 120)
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
        _visualizerState.update {
            it.copy(
                enabled = enabled,
                targetFps = targetFps.coerceIn(30, 120),
                quality = quality,
                brightness = brightness.coerceIn(0.4f, 1.6f),
                audioSensitivity = audioSensitivity.coerceIn(0.2f, 2.5f),
                beatDetectionSensitivity = beatSensitivity.coerceIn(0.2f, 2.5f),
                transitionDurationSec = transitionDurationSec.coerceIn(0f, 8f),
                autoSwitchEnabled = autoSwitchEnabled,
                autoSwitchIntervalSec = autoSwitchIntervalSec.coerceIn(5, 120)
            )
        }
    }

    override suspend fun setVisualizationMode(mode: VisualizationEngineMode) {
        _visualizerState.update { it.copy(visualizationMode = mode) }
    }

    override suspend fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {
        _visualizerState.update { it.copy(oscilloscopeSettings = settings.sanitized()) }
    }

    override suspend fun restoreOscilloscopeState(
        mode: VisualizationEngineMode,
        settings: OscilloscopeSettings
    ) {
        _visualizerState.update {
            it.copy(
                visualizationMode = mode,
                oscilloscopeSettings = settings.sanitized()
            )
        }
    }
}
