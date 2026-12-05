package com.auralis.audio.visualization.lasershow

import com.auralis.audio.data.local.preferences.UserPreferencesDataStore
import com.auralis.audio.domain.model.LaserShowBuiltInPresets
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull

/**
 * Isolated persistence contract for Laser Show settings and custom presets.
 * Completely independent from Audio EQ presets, Effects presets, 300-Vis presets,
 * and Oscilloscope settings.
 */
interface LaserShowSettingsRepository {
    val settingsFlow: Flow<LaserShowSettings>
    val customPresetsFlow: Flow<List<LaserShowPreset>>
    val activePresetIdFlow: Flow<String?>

    suspend fun loadSettings(): LaserShowSettings
    suspend fun saveSettings(settings: LaserShowSettings)
    suspend fun resetSettings(): LaserShowSettings

    suspend fun loadCustomPresets(): List<LaserShowPreset>
    suspend fun saveCustomPresets(presets: List<LaserShowPreset>)

    suspend fun loadActivePresetId(): String?
    suspend fun saveActivePresetId(presetId: String?)
}

/**
 * DataStore-backed production implementation of [LaserShowSettingsRepository].
 */
class DataStoreLaserShowSettingsRepository(
    private val dataStore: UserPreferencesDataStore
) : LaserShowSettingsRepository {

    override val settingsFlow: Flow<LaserShowSettings> = dataStore.laserShowSettingsFlow
    override val customPresetsFlow: Flow<List<LaserShowPreset>> = dataStore.laserShowCustomPresetsFlow
    override val activePresetIdFlow: Flow<String?> = dataStore.laserShowActivePresetIdFlow

    override suspend fun loadSettings(): LaserShowSettings {
        return dataStore.laserShowSettingsFlow.firstOrNull()?.sanitized() ?: LaserShowSettings()
    }

    override suspend fun saveSettings(settings: LaserShowSettings) {
        dataStore.saveLaserShowSettings(settings.sanitized())
    }

    override suspend fun resetSettings(): LaserShowSettings {
        val defaults = LaserShowSettings()
        dataStore.saveLaserShowSettings(defaults)
        dataStore.saveLaserShowActivePresetId(LaserShowBuiltInPresets.ID_CLASSIC_LASER)
        return defaults
    }

    override suspend fun loadCustomPresets(): List<LaserShowPreset> {
        return dataStore.laserShowCustomPresetsFlow.firstOrNull() ?: emptyList()
    }

    override suspend fun saveCustomPresets(presets: List<LaserShowPreset>) {
        dataStore.saveLaserShowCustomPresets(presets.filter { !it.isBuiltIn })
    }

    override suspend fun loadActivePresetId(): String? {
        return dataStore.laserShowActivePresetIdFlow.firstOrNull()
    }

    override suspend fun saveActivePresetId(presetId: String?) {
        dataStore.saveLaserShowActivePresetId(presetId)
    }
}

/**
 * Pure-Kotlin in-memory implementation for unit tests and offline engine instantiation.
 */
class InMemoryLaserShowSettingsRepository(
    initialSettings: LaserShowSettings = LaserShowSettings(),
    initialCustomPresets: List<LaserShowPreset> = emptyList(),
    initialActivePresetId: String? = LaserShowBuiltInPresets.ID_CLASSIC_LASER
) : LaserShowSettingsRepository {

    private val _settings = MutableStateFlow(initialSettings.sanitized())
    private val _customPresets = MutableStateFlow(initialCustomPresets.filter { !it.isBuiltIn })
    private val _activePresetId = MutableStateFlow(initialActivePresetId)

    override val settingsFlow: Flow<LaserShowSettings> = _settings.asStateFlow()
    override val customPresetsFlow: Flow<List<LaserShowPreset>> = _customPresets.asStateFlow()
    override val activePresetIdFlow: Flow<String?> = _activePresetId.asStateFlow()

    override suspend fun loadSettings(): LaserShowSettings = _settings.value

    override suspend fun saveSettings(settings: LaserShowSettings) {
        _settings.value = settings.sanitized()
    }

    override suspend fun resetSettings(): LaserShowSettings {
        val defaults = LaserShowSettings()
        _settings.value = defaults
        _activePresetId.value = LaserShowBuiltInPresets.ID_CLASSIC_LASER
        return defaults
    }

    override suspend fun loadCustomPresets(): List<LaserShowPreset> = _customPresets.value

    override suspend fun saveCustomPresets(presets: List<LaserShowPreset>) {
        _customPresets.value = presets.filter { !it.isBuiltIn }
    }

    override suspend fun loadActivePresetId(): String? = _activePresetId.value

    override suspend fun saveActivePresetId(presetId: String?) {
        _activePresetId.value = presetId
    }
}
