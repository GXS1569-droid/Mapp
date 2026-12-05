package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowBuiltInPresets
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.LaserShowState
import com.auralis.audio.domain.model.LaserShowTelemetry
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Top-level coordinator for the Auralis Laser Show visualization system.
 * Owns [LaserShowAudioAnalyzer], [LaserShowSceneController], [LaserShowPresetManager],
 * and [LaserShowRenderer], keeping Laser Show cleanly separated from the 300-vis engine
 * and Dual-Mode Oscilloscopes while sharing the existing audio-analysis buffer.
 */
class LaserShowEngine(
    spectrumAnalyzer: AudioSpectrumAnalyzer,
    onEngineError: (String?) -> Unit = {}
) {
    val audioAnalyzer = LaserShowAudioAnalyzer(spectrumAnalyzer)
    val sceneController = LaserShowSceneController()
    val presetManager = LaserShowPresetManager()

    private val _state = MutableStateFlow(
        LaserShowState(
            settings = LaserShowSettings(),
            telemetry = LaserShowTelemetry(),
            presets = presetManager.allPresets(),
            activePresetId = LaserShowBuiltInPresets.ID_CLASSIC_LASER,
            activePresetName = "Classic Laser"
        )
    )
    val state: StateFlow<LaserShowState> = _state.asStateFlow()

    val renderer: LaserShowRenderer = LaserShowRenderer(
        audioAnalyzer = audioAnalyzer,
        sceneController = sceneController,
        onTelemetryUpdate = { telemetry ->
            _state.update { current ->
                current.copy(telemetry = telemetry)
            }
        },
        onEngineError = onEngineError
    )

    var enabled: Boolean
        get() = renderer.enabled
        set(value) {
            renderer.enabled = value
            if (!value) {
                renderer.resetAudioAnalysis()
            }
        }

    var targetFps: Int
        get() = renderer.targetFps
        set(value) {
            renderer.targetFps = value.coerceIn(30, 120)
        }

    fun onStreamDiscontinuity() {
        renderer.resetAudioAnalysis()
    }

    fun updateSettings(newSettings: LaserShowSettings, clearActivePreset: Boolean = true) {
        val sanitized = newSettings.sanitized()
        val prev = _state.value.settings
        renderer.settings = sanitized

        if (sanitized.operatingMode == LaserShowOperatingMode.SELECTABLE_SCENES &&
            prev.selectedScene != sanitized.selectedScene
        ) {
            sceneController.requestManualScene(sanitized.selectedScene)
        }

        _state.update { current ->
            current.copy(
                settings = sanitized,
                activePresetId = if (clearActivePreset) null else current.activePresetId,
                activePresetName = if (clearActivePreset) null else current.activePresetName,
                telemetry = current.telemetry.copy(
                    beamStyle = sanitized.beamStyle,
                    operatingMode = sanitized.operatingMode
                )
            )
        }
    }

    fun setOperatingMode(mode: LaserShowOperatingMode) {
        val current = _state.value.settings
        if (current.operatingMode == mode) return
        val next = current.copy(operatingMode = mode)
        updateSettings(next, clearActivePreset = true)
    }

    fun selectScene(scene: LaserShowSceneType) {
        val current = _state.value.settings
        val next = current.copy(
            operatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
            selectedScene = scene
        )
        sceneController.requestManualScene(scene)
        updateSettings(next, clearActivePreset = true)
    }

    fun triggerNextEvolutionScene(): LaserShowSceneType {
        val current = _state.value.settings
        val ensuredMode = if (current.operatingMode != LaserShowOperatingMode.AUTO_EVOLUTION) {
            current.copy(operatingMode = LaserShowOperatingMode.AUTO_EVOLUTION)
        } else {
            current
        }
        val nextScene = sceneController.triggerNextEvolutionScene()
        if (ensuredMode != current) {
            updateSettings(ensuredMode, clearActivePreset = true)
        }
        return nextScene
    }

    /**
     * Switches between Sharp, Glow, and Hybrid laser beam styles live without stopping
     * playback or resetting ongoing scene animation phases.
     */
    fun selectBeamStyle(beamStyle: LaserShowBeamStyle) {
        val current = _state.value.settings
        if (current.beamStyle == beamStyle) return
        updateSettings(current.copy(beamStyle = beamStyle), clearActivePreset = true)
    }

    fun resetSettings(): LaserShowSettings {
        val defaults = LaserShowSettings()
        renderer.settings = defaults
        sceneController.requestManualScene(defaults.selectedScene)
        val classic = presetManager.findPreset(LaserShowBuiltInPresets.ID_CLASSIC_LASER)
        _state.update { current ->
            current.copy(
                settings = defaults,
                activePresetId = classic?.id,
                activePresetName = classic?.name,
                presetStatusMessage = "Restored Classic Laser defaults"
            )
        }
        return defaults
    }

    fun applyPreset(preset: LaserShowPreset) {
        val safeSettings = preset.settings.sanitized()
        renderer.settings = safeSettings
        if (safeSettings.operatingMode == LaserShowOperatingMode.SELECTABLE_SCENES) {
            sceneController.requestManualScene(safeSettings.selectedScene)
        }
        _state.update { current ->
            current.copy(
                settings = safeSettings,
                activePresetId = preset.id,
                activePresetName = preset.name,
                presetStatusMessage = "Applied '${preset.name}'"
            )
        }
    }

    fun applyPresetById(presetId: String): LaserShowPreset? {
        val found = presetManager.findPreset(presetId) ?: return null
        applyPreset(found)
        return found
    }

    fun saveCustomPreset(name: String): LaserShowPreset {
        val created = presetManager.saveCustomPreset(name, _state.value.settings)
        _state.update { current ->
            current.copy(
                presets = presetManager.allPresets(),
                activePresetId = created.id,
                activePresetName = created.name,
                presetStatusMessage = "Saved preset '${created.name}'"
            )
        }
        return created
    }

    fun renameCustomPreset(presetId: String, newName: String): LaserShowPreset? {
        val renamed = presetManager.renameCustomPreset(presetId, newName) ?: return null
        _state.update { current ->
            current.copy(
                presets = presetManager.allPresets(),
                activePresetName = if (current.activePresetId == renamed.id) renamed.name else current.activePresetName,
                presetStatusMessage = "Renamed preset to '${renamed.name}'"
            )
        }
        return renamed
    }

    fun duplicatePreset(presetId: String): LaserShowPreset? {
        val copy = presetManager.duplicatePreset(presetId) ?: return null
        _state.update { current ->
            current.copy(
                presets = presetManager.allPresets(),
                activePresetId = copy.id,
                activePresetName = copy.name,
                presetStatusMessage = "Duplicated '${copy.name}'"
            )
        }
        return copy
    }

    fun deleteCustomPreset(presetId: String): Boolean {
        val removed = presetManager.deleteCustomPreset(presetId)
        if (removed) {
            _state.update { current ->
                val clearedActive = current.activePresetId == presetId
                current.copy(
                    presets = presetManager.allPresets(),
                    activePresetId = if (clearedActive) null else current.activePresetId,
                    activePresetName = if (clearedActive) null else current.activePresetName,
                    presetStatusMessage = "Deleted custom Laser Show preset"
                )
            }
        }
        return removed
    }

    fun restorePersisted(
        settings: LaserShowSettings,
        customPresets: List<LaserShowPreset>,
        activePresetId: String?
    ) {
        val safe = settings.sanitized()
        presetManager.restoreCustomPresets(customPresets)
        val merged = presetManager.allPresets()
        val matchedPreset = activePresetId?.let { id -> merged.firstOrNull { it.id == id } }
        renderer.settings = safe
        sceneController.transitionController.reset(safe.selectedScene)
        _state.update { current ->
            current.copy(
                settings = safe,
                presets = merged,
                activePresetId = matchedPreset?.id,
                activePresetName = matchedPreset?.name,
                telemetry = current.telemetry.copy(
                    activeScene = safe.selectedScene,
                    beamStyle = safe.beamStyle,
                    operatingMode = safe.operatingMode
                )
            )
        }
    }

    fun clearPresetStatus() {
        _state.update { it.copy(presetStatusMessage = null) }
    }
}
