package com.auralis.audio.data.repository

import com.auralis.audio.data.local.db.PresetMapper
import com.auralis.audio.data.local.preferences.PersistedVisualizerSettings
import com.auralis.audio.data.local.preferences.UserPreferencesDataStore
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.AppSettings
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioOutputRouting
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.FeatureCustomizationState
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.visualization.lasershow.DataStoreLaserShowSettingsRepository
import com.auralis.audio.visualization.lasershow.LaserShowSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull

class SettingsRepository(
    private val dataStore: UserPreferencesDataStore
) {
    val settings: Flow<AppSettings> = dataStore.settingsFlow
    val featureCustomization: Flow<FeatureCustomizationState> = dataStore.featureCustomizationFlow
    val laserShowSettingsRepository: LaserShowSettingsRepository = DataStoreLaserShowSettingsRepository(dataStore)

    suspend fun setThemePreference(theme: ThemePreference) =
        dataStore.setThemePreference(theme)

    suspend fun setControlMode(mode: ControlMode) =
        dataStore.setControlMode(mode)

    suspend fun setGaplessPlayback(enabled: Boolean) =
        dataStore.setGaplessPlayback(enabled)

    suspend fun setReplayGainEnabled(enabled: Boolean) =
        dataStore.setReplayGainEnabled(enabled)

    suspend fun setKeepScreenOnVisualizer(enabled: Boolean) =
        dataStore.setKeepScreenOnVisualizer(enabled)

    suspend fun setBlurredNowPlayingBackground(enabled: Boolean) =
        dataStore.setBlurredNowPlayingBackground(enabled)

    suspend fun setPlayerInlineVisualizer(enabled: Boolean) =
        dataStore.setPlayerInlineVisualizer(enabled)

    suspend fun setDynamicAccentEnabled(enabled: Boolean) =
        dataStore.setDynamicAccentEnabled(enabled)

    suspend fun setManualAccentPreset(preset: AccentColorPreset) =
        dataStore.setManualAccentPreset(preset)

    suspend fun setOutputRouting(routing: AudioOutputRouting) =
        dataStore.setOutputRouting(routing)

    suspend fun setActivePresetId(presetId: String?) =
        dataStore.setActivePresetId(presetId)

    suspend fun saveEqualizerSnapshot(state: EqualizerState) {
        dataStore.saveEqualizerSnapshot(PresetMapper.serializeEqualizerSnapshot(state))
    }

    suspend fun loadEqualizerSnapshot(): EqualizerState? {
        val raw = dataStore.equalizerSnapshotFlow.firstOrNull() ?: return null
        return PresetMapper.deserializeEqualizerSnapshot(raw)
    }

    suspend fun saveEffectsSnapshot(state: AudioEffectsState) {
        dataStore.saveEffectsSnapshot(PresetMapper.serializeEffectsSnapshot(state))
    }

    suspend fun loadEffectsSnapshot(): AudioEffectsState? {
        val raw = dataStore.effectsSnapshotFlow.firstOrNull() ?: return null
        return PresetMapper.deserializeEffectsSnapshot(raw)
    }

    suspend fun saveVisualizerSettings(settings: PersistedVisualizerSettings) {
        dataStore.saveVisualizerSettings(settings)
    }

    suspend fun loadVisualizerSettings(): PersistedVisualizerSettings? {
        return dataStore.visualizerSettingsFlow.firstOrNull()
    }

    suspend fun loadSafTrackUris(): Set<String> {
        return dataStore.safTrackUrisFlow.firstOrNull() ?: emptySet()
    }

    suspend fun addSafTrackUris(uris: Set<String>) {
        dataStore.addSafTrackUris(uris)
    }

    suspend fun setSafTrackUris(uris: Set<String>) {
        dataStore.setSafTrackUris(uris)
    }

    suspend fun loadRecentlyPlayedIds(): List<String> {
        return dataStore.recentlyPlayedIdsFlow.firstOrNull() ?: emptyList()
    }

    suspend fun saveRecentlyPlayedIds(ids: List<String>) {
        dataStore.saveRecentlyPlayedIds(ids)
    }

    suspend fun loadPlaybackParameters(): Pair<Float, Float> {
        return dataStore.playbackParametersFlow.firstOrNull() ?: (1.0f to 1.0f)
    }

    suspend fun savePlaybackParameters(speed: Float, pitch: Float) {
        dataStore.savePlaybackParameters(speed, pitch)
    }

    suspend fun loadPlayerVolume(): Pair<Float, Boolean> {
        return dataStore.playerVolumeFlow.firstOrNull() ?: (1.0f to false)
    }

    suspend fun savePlayerVolume(volume: Float, isMuted: Boolean) {
        dataStore.savePlayerVolume(volume, isMuted)
    }

    suspend fun loadPlaybackSession(): com.auralis.audio.data.local.preferences.PersistedPlaybackSession {
        return dataStore.playbackSessionFlow.firstOrNull()
            ?: com.auralis.audio.data.local.preferences.PersistedPlaybackSession()
    }

    suspend fun savePlaybackSession(session: com.auralis.audio.data.local.preferences.PersistedPlaybackSession) {
        dataStore.savePlaybackSession(session)
    }

    suspend fun loadActiveUiProfileId(): String? {
        return dataStore.activeUiProfileIdFlow.firstOrNull()
    }

    suspend fun loadActiveUiConfigJson(): String? {
        return dataStore.activeUiConfigJsonFlow.firstOrNull()
    }

    suspend fun saveActiveUiProfile(profileId: String, configJson: String) {
        dataStore.saveActiveUiProfile(profileId, configJson)
    }

    suspend fun saveFeatureCustomization(state: FeatureCustomizationState) {
        dataStore.saveFeatureCustomization(state)
    }

    suspend fun loadLaserShowSettings(): LaserShowSettings =
        laserShowSettingsRepository.loadSettings()

    suspend fun saveLaserShowSettings(settings: LaserShowSettings) =
        laserShowSettingsRepository.saveSettings(settings)

    suspend fun loadLaserShowCustomPresets(): List<LaserShowPreset> =
        laserShowSettingsRepository.loadCustomPresets()

    suspend fun saveLaserShowCustomPresets(presets: List<LaserShowPreset>) =
        laserShowSettingsRepository.saveCustomPresets(presets)

    suspend fun loadLaserShowActivePresetId(): String? =
        laserShowSettingsRepository.loadActivePresetId()

    suspend fun saveLaserShowActivePresetId(presetId: String?) =
        laserShowSettingsRepository.saveActivePresetId(presetId)
}
