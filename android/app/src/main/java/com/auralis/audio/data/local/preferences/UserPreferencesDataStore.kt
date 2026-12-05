package com.auralis.audio.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.AppSettings
import com.auralis.audio.domain.model.AudioOutputRouting
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.FeatureCustomizationState
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.domain.model.VisualizationAutoSwitchConfig
import com.auralis.audio.domain.model.VisualizationAutoSwitchInterval
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDelayConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationPerformanceMode
import com.auralis.audio.domain.model.VisualizationPlaylist
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.visualization.engine.VisualizationRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.auralisPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "auralis_settings"
)

data class PersistedVisualizerSettings(
    val enabled: Boolean = true,
    val targetFps: Int = 60,
    val quality: VisualizerQuality = VisualizerQuality.HIGH,
    val brightness: Float = 1.0f,
    val audioSensitivity: Float = 1.0f,
    val beatSensitivity: Float = 1.0f,
    val visualizationMode: VisualizationEngineMode = VisualizationEngineMode.AURALIS_VISUAL_ENGINE,
    val oscilloscopeSettings: OscilloscopeSettings = OscilloscopeSettings(),
    val activeVisualizationId: String = VisualizationRegistry.DEFAULT_VISUALIZATION_ID,
    val perVisualizationConfigs: Map<String, VisualizationConfig> = emptyMap(),
    val favoriteVisualizationIds: Set<String> = emptySet(),
    val recentVisualizationIds: List<String> = emptyList(),
    val visualizationQueue: List<String> = emptyList(),
    val customPlaylists: List<VisualizationPlaylist> = emptyList(),
    val activePlaylistId: String? = null,
    val autoSwitchConfig: VisualizationAutoSwitchConfig = VisualizationAutoSwitchConfig(),
    val performanceMode: VisualizationPerformanceMode = VisualizationPerformanceMode.AUTO,
    val visualizationDelayMs: Int = VisualizationDelayConfig.DEFAULT_DELAY_MS
)

data class PersistedPlaybackSession(
    val queueTrackIds: List<String> = emptyList(),
    val currentTrackId: String? = null,
    val positionMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false
)

class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val CONTROL_MODE = stringPreferencesKey("control_mode")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val REPLAY_GAIN_ENABLED = booleanPreferencesKey("replay_gain_enabled")
        val KEEP_SCREEN_ON_VISUALIZER = booleanPreferencesKey("keep_screen_on_visualizer")
        val BLURRED_NOW_PLAYING_BG = booleanPreferencesKey("blurred_now_playing_bg")
        val PLAYER_INLINE_VISUALIZER = booleanPreferencesKey("player_inline_visualizer")
        val DYNAMIC_ACCENT_ENABLED = booleanPreferencesKey("dynamic_accent_enabled")
        val MANUAL_ACCENT_PRESET = stringPreferencesKey("manual_accent_preset")
        val OUTPUT_ROUTING = stringPreferencesKey("output_routing")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val EQUALIZER_SNAPSHOT = stringPreferencesKey("equalizer_snapshot")
        val EFFECTS_SNAPSHOT = stringPreferencesKey("effects_snapshot")

        // Native Auralis Visualizer keys
        val VIS_ENABLED = booleanPreferencesKey("vis_enabled")
        val VIS_TARGET_FPS = intPreferencesKey("vis_target_fps")
        val VIS_QUALITY = stringPreferencesKey("vis_quality")
        val VIS_BRIGHTNESS = floatPreferencesKey("vis_brightness")
        val VIS_AUDIO_SENS = floatPreferencesKey("vis_audio_sensitivity")
        val VIS_BEAT_SENS = floatPreferencesKey("vis_beat_sensitivity")
        val VIS_MODE = stringPreferencesKey("vis_mode")
        val OSCILLOSCOPE_SETTINGS = stringPreferencesKey("oscilloscope_settings")
        val VIS_ACTIVE_ID = stringPreferencesKey("vis_active_id")
        val VIS_CONFIGS_SERIALIZED = stringPreferencesKey("vis_configs_serialized")
        val VIS_FAVORITES = stringSetPreferencesKey("vis_favorites")
        val VIS_RECENT_IDS = stringPreferencesKey("vis_recent_ids")
        val VIS_QUEUE_IDS = stringPreferencesKey("vis_queue_ids")
        val VIS_CUSTOM_PLAYLISTS = stringPreferencesKey("vis_custom_playlists")
        val VIS_ACTIVE_PLAYLIST_ID = stringPreferencesKey("vis_active_playlist_id")
        val VIS_AUTOSWITCH_CONFIG = stringPreferencesKey("vis_autoswitch_config")
        val VIS_PERFORMANCE_MODE = stringPreferencesKey("vis_performance_mode")
        val VIS_DELAY_MS = intPreferencesKey("vis_delay_ms")

        // Isolated Laser Show persistence keys
        val LASER_SHOW_SETTINGS = stringPreferencesKey("laser_show_settings")
        val LASER_SHOW_CUSTOM_PRESETS = stringPreferencesKey("laser_show_custom_presets")
        val LASER_SHOW_ACTIVE_PRESET_ID = stringPreferencesKey("laser_show_active_preset_id")

        // Legacy keys cleaned on write
        val LEGACY_VIS_ACTIVE_SHADER_ID = stringPreferencesKey("vis_active_shader_id")
        val LEGACY_VIS_ACTIVE_ISF_SHADER_ID = stringPreferencesKey("vis_active_isf_shader_id")
        val LEGACY_VIS_TRANSITION_SEC = floatPreferencesKey("vis_transition_sec")
        val LEGACY_VIS_AUTO_SWITCH = booleanPreferencesKey("vis_auto_switch")
        val LEGACY_VIS_AUTO_SWITCH_INTERVAL = intPreferencesKey("vis_auto_switch_interval")
        val LEGACY_VIS_ACTIVE_PRESET_ID = stringPreferencesKey("vis_active_preset_id")

        val SAF_TRACK_URIS = stringSetPreferencesKey("saf_track_uris")
        val RECENTLY_PLAYED_IDS = stringPreferencesKey("recently_played_ids")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val PLAYBACK_PITCH = floatPreferencesKey("playback_pitch")
        val PLAYER_VOLUME = floatPreferencesKey("player_volume")
        val PLAYER_MUTED = booleanPreferencesKey("player_muted")

        // Playback session continuity keys
        val LAST_QUEUE_TRACK_IDS = stringPreferencesKey("last_queue_track_ids")
        val LAST_CURRENT_TRACK_ID = stringPreferencesKey("last_current_track_id")
        val LAST_POSITION_MS = stringPreferencesKey("last_position_ms")
        val LAST_REPEAT_MODE = stringPreferencesKey("last_repeat_mode")
        val LAST_SHUFFLE_ENABLED = booleanPreferencesKey("last_shuffle_enabled")

        // Auralis UI Studio & Design System keys
        val ACTIVE_UI_PROFILE_ID = stringPreferencesKey("active_ui_profile_id")
        val ACTIVE_UI_CONFIG_JSON = stringPreferencesKey("active_ui_config_json")

        // Quick Settings-style Feature Tile Customization
        val FEATURE_TILE_CUSTOMIZATION = stringPreferencesKey("feature_tile_customization")
    }

    val activeUiProfileIdFlow: Flow<String?> = context.auralisPreferencesDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_UI_PROFILE_ID]
    }

    val activeUiConfigJsonFlow: Flow<String?> = context.auralisPreferencesDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_UI_CONFIG_JSON]
    }

    val featureCustomizationFlow: Flow<FeatureCustomizationState> =
        context.auralisPreferencesDataStore.data.map { prefs ->
            FeatureCustomizationCodec.deserialize(prefs[Keys.FEATURE_TILE_CUSTOMIZATION])
        }

    val laserShowSettingsFlow: Flow<LaserShowSettings> =
        context.auralisPreferencesDataStore.data.map { prefs ->
            LaserShowSettings.deserialize(prefs[Keys.LASER_SHOW_SETTINGS]) ?: LaserShowSettings()
        }

    val laserShowCustomPresetsFlow: Flow<List<LaserShowPreset>> =
        context.auralisPreferencesDataStore.data.map { prefs ->
            deserializeLaserShowPresets(prefs[Keys.LASER_SHOW_CUSTOM_PRESETS])
        }

    val laserShowActivePresetIdFlow: Flow<String?> =
        context.auralisPreferencesDataStore.data.map { prefs ->
            prefs[Keys.LASER_SHOW_ACTIVE_PRESET_ID]
        }

    val equalizerSnapshotFlow: Flow<String?> = context.auralisPreferencesDataStore.data.map { prefs ->
        prefs[Keys.EQUALIZER_SNAPSHOT]
    }

    val effectsSnapshotFlow: Flow<String?> = context.auralisPreferencesDataStore.data.map { prefs ->
        prefs[Keys.EFFECTS_SNAPSHOT]
    }

    val safTrackUrisFlow: Flow<Set<String>> = context.auralisPreferencesDataStore.data.map { prefs ->
        prefs[Keys.SAF_TRACK_URIS] ?: emptySet()
    }

    val recentlyPlayedIdsFlow: Flow<List<String>> = context.auralisPreferencesDataStore.data.map { prefs ->
        prefs[Keys.RECENTLY_PLAYED_IDS]
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    val playbackParametersFlow: Flow<Pair<Float, Float>> = context.auralisPreferencesDataStore.data.map { prefs ->
        val speed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f)
        val pitch = (prefs[Keys.PLAYBACK_PITCH] ?: 1.0f).coerceIn(0.5f, 2.0f)
        speed to pitch
    }

    val playerVolumeFlow: Flow<Pair<Float, Boolean>> = context.auralisPreferencesDataStore.data.map { prefs ->
        val volume = (prefs[Keys.PLAYER_VOLUME] ?: 1.0f).coerceIn(0f, 1f)
        val muted = prefs[Keys.PLAYER_MUTED] ?: false
        volume to muted
    }

    val playbackSessionFlow: Flow<PersistedPlaybackSession> =
        context.auralisPreferencesDataStore.data.map { prefs ->
            PersistedPlaybackSession(
                queueTrackIds = prefs[Keys.LAST_QUEUE_TRACK_IDS]
                    ?.split("|")
                    ?.filter { it.isNotBlank() }
                    ?: emptyList(),
                currentTrackId = prefs[Keys.LAST_CURRENT_TRACK_ID],
                positionMs = (prefs[Keys.LAST_POSITION_MS]?.toLongOrNull() ?: 0L).coerceAtLeast(0L),
                repeatMode = prefs[Keys.LAST_REPEAT_MODE]
                    ?.let { runCatching { RepeatMode.valueOf(it) }.getOrNull() }
                    ?: RepeatMode.OFF,
                shuffleEnabled = prefs[Keys.LAST_SHUFFLE_ENABLED] ?: false
            )
        }

    val visualizerSettingsFlow: Flow<PersistedVisualizerSettings> =
        context.auralisPreferencesDataStore.data.map { prefs ->
            val rawActiveId = prefs[Keys.VIS_ACTIVE_ID]
            val activeId = if (VisualizationRegistry.isKnownId(rawActiveId)) {
                rawActiveId!!
            } else {
                VisualizationRegistry.DEFAULT_VISUALIZATION_ID
            }
            PersistedVisualizerSettings(
                enabled = prefs[Keys.VIS_ENABLED] ?: true,
                targetFps = (prefs[Keys.VIS_TARGET_FPS] ?: 60).coerceIn(30, 120),
                quality = prefs[Keys.VIS_QUALITY]
                    ?.let { runCatching { VisualizerQuality.valueOf(it) }.getOrNull() }
                    ?: VisualizerQuality.HIGH,
                brightness = (prefs[Keys.VIS_BRIGHTNESS] ?: 1.0f).coerceIn(0.4f, 1.6f),
                audioSensitivity = (prefs[Keys.VIS_AUDIO_SENS] ?: 1.0f).coerceIn(0.2f, 2.5f),
                beatSensitivity = (prefs[Keys.VIS_BEAT_SENS] ?: 1.0f).coerceIn(0.2f, 2.5f),
                visualizationMode = VisualizationEngineMode.fromPersistedName(prefs[Keys.VIS_MODE]),
                oscilloscopeSettings = OscilloscopeSettings.deserialize(prefs[Keys.OSCILLOSCOPE_SETTINGS])
                    ?: OscilloscopeSettings(),
                activeVisualizationId = activeId,
                perVisualizationConfigs = deserializeConfigMap(prefs[Keys.VIS_CONFIGS_SERIALIZED]),
                favoriteVisualizationIds = (prefs[Keys.VIS_FAVORITES] ?: emptySet())
                    .filter { VisualizationRegistry.isKnownId(it) }
                    .toSet(),
                recentVisualizationIds = prefs[Keys.VIS_RECENT_IDS]
                    ?.split("|")
                    ?.filter { VisualizationRegistry.isKnownId(it) }
                    ?.distinct()
                    ?.take(24)
                    ?: emptyList(),
                visualizationQueue = prefs[Keys.VIS_QUEUE_IDS]
                    ?.split("|")
                    ?.filter { VisualizationRegistry.isKnownId(it) }
                    ?.take(64)
                    ?: emptyList(),
                customPlaylists = deserializePlaylists(prefs[Keys.VIS_CUSTOM_PLAYLISTS]),
                activePlaylistId = prefs[Keys.VIS_ACTIVE_PLAYLIST_ID]?.takeIf { it.isNotBlank() },
                autoSwitchConfig = deserializeAutoSwitch(prefs[Keys.VIS_AUTOSWITCH_CONFIG]),
                performanceMode = VisualizationPerformanceMode.fromName(prefs[Keys.VIS_PERFORMANCE_MODE]),
                visualizationDelayMs = VisualizationDelayConfig.sanitizeDelayMs(
                    prefs[Keys.VIS_DELAY_MS] ?: VisualizationDelayConfig.DEFAULT_DELAY_MS
                )
            )
        }

    val settingsFlow: Flow<AppSettings> = context.auralisPreferencesDataStore.data.map { prefs ->
        AppSettings(
            themePreference = prefs[Keys.THEME_PREFERENCE]
                ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
                ?: ThemePreference.DARK,
            controlMode = prefs[Keys.CONTROL_MODE]
                ?.let { runCatching { ControlMode.valueOf(it) }.getOrNull() }
                ?: ControlMode.BASIC,
            gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
            replayGainEnabled = prefs[Keys.REPLAY_GAIN_ENABLED] ?: false,
            keepScreenOnVisualizer = prefs[Keys.KEEP_SCREEN_ON_VISUALIZER] ?: true,
            blurredNowPlayingBackground = prefs[Keys.BLURRED_NOW_PLAYING_BG] ?: true,
            playerInlineVisualizer = prefs[Keys.PLAYER_INLINE_VISUALIZER] ?: false,
            dynamicAccentEnabled = prefs[Keys.DYNAMIC_ACCENT_ENABLED] ?: true,
            manualAccentPreset = prefs[Keys.MANUAL_ACCENT_PRESET]
                ?.let { runCatching { AccentColorPreset.valueOf(it) }.getOrNull() }
                ?: AccentColorPreset.NEON_GREEN,
            outputRouting = prefs[Keys.OUTPUT_ROUTING]
                ?.let { runCatching { AudioOutputRouting.valueOf(it) }.getOrNull() }
                ?: AudioOutputRouting.AUTO,
            activePresetId = prefs[Keys.ACTIVE_PRESET_ID]
        )
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.auralisPreferencesDataStore.edit { it[Keys.THEME_PREFERENCE] = theme.name }
    }

    suspend fun setControlMode(mode: ControlMode) {
        context.auralisPreferencesDataStore.edit { it[Keys.CONTROL_MODE] = mode.name }
    }

    suspend fun setGaplessPlayback(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { it[Keys.GAPLESS_PLAYBACK] = enabled }
    }

    suspend fun setReplayGainEnabled(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { it[Keys.REPLAY_GAIN_ENABLED] = enabled }
    }

    suspend fun setKeepScreenOnVisualizer(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { it[Keys.KEEP_SCREEN_ON_VISUALIZER] = enabled }
    }

    suspend fun setBlurredNowPlayingBackground(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { it[Keys.BLURRED_NOW_PLAYING_BG] = enabled }
    }

    suspend fun setPlayerInlineVisualizer(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { it[Keys.PLAYER_INLINE_VISUALIZER] = enabled }
    }

    suspend fun setDynamicAccentEnabled(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { it[Keys.DYNAMIC_ACCENT_ENABLED] = enabled }
    }

    suspend fun setManualAccentPreset(preset: AccentColorPreset) {
        context.auralisPreferencesDataStore.edit { it[Keys.MANUAL_ACCENT_PRESET] = preset.name }
    }

    suspend fun setOutputRouting(routing: AudioOutputRouting) {
        context.auralisPreferencesDataStore.edit { it[Keys.OUTPUT_ROUTING] = routing.name }
    }

    suspend fun setActivePresetId(presetId: String?) {
        context.auralisPreferencesDataStore.edit { prefs ->
            if (presetId == null) prefs.remove(Keys.ACTIVE_PRESET_ID) else prefs[Keys.ACTIVE_PRESET_ID] = presetId
        }
    }

    suspend fun saveEqualizerSnapshot(serializedSnapshot: String) {
        context.auralisPreferencesDataStore.edit { it[Keys.EQUALIZER_SNAPSHOT] = serializedSnapshot }
    }

    suspend fun saveEffectsSnapshot(serializedSnapshot: String) {
        context.auralisPreferencesDataStore.edit { it[Keys.EFFECTS_SNAPSHOT] = serializedSnapshot }
    }

    suspend fun saveVisualizerSettings(settings: PersistedVisualizerSettings) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.VIS_ENABLED] = settings.enabled
            prefs[Keys.VIS_TARGET_FPS] = settings.targetFps
            prefs[Keys.VIS_QUALITY] = settings.quality.name
            prefs[Keys.VIS_BRIGHTNESS] = settings.brightness
            prefs[Keys.VIS_AUDIO_SENS] = settings.audioSensitivity
            prefs[Keys.VIS_BEAT_SENS] = settings.beatSensitivity
            prefs[Keys.VIS_MODE] = settings.visualizationMode.name
            prefs[Keys.OSCILLOSCOPE_SETTINGS] = settings.oscilloscopeSettings.serialize()
            prefs[Keys.VIS_ACTIVE_ID] = settings.activeVisualizationId
            val existingConfigs = deserializeConfigMap(prefs[Keys.VIS_CONFIGS_SERIALIZED]).toMutableMap()
            existingConfigs.putAll(settings.perVisualizationConfigs)
            prefs[Keys.VIS_CONFIGS_SERIALIZED] = serializeConfigMap(existingConfigs)
            prefs[Keys.VIS_FAVORITES] = settings.favoriteVisualizationIds
            if (settings.recentVisualizationIds.isEmpty()) prefs.remove(Keys.VIS_RECENT_IDS)
            else prefs[Keys.VIS_RECENT_IDS] = settings.recentVisualizationIds.take(24).joinToString("|")
            if (settings.visualizationQueue.isEmpty()) prefs.remove(Keys.VIS_QUEUE_IDS)
            else prefs[Keys.VIS_QUEUE_IDS] = settings.visualizationQueue.take(64).joinToString("|")
            if (settings.customPlaylists.isEmpty()) prefs.remove(Keys.VIS_CUSTOM_PLAYLISTS)
            else prefs[Keys.VIS_CUSTOM_PLAYLISTS] = serializePlaylists(settings.customPlaylists)
            if (settings.activePlaylistId.isNullOrBlank()) prefs.remove(Keys.VIS_ACTIVE_PLAYLIST_ID)
            else prefs[Keys.VIS_ACTIVE_PLAYLIST_ID] = settings.activePlaylistId
            prefs[Keys.VIS_AUTOSWITCH_CONFIG] = serializeAutoSwitch(settings.autoSwitchConfig)
            prefs[Keys.VIS_PERFORMANCE_MODE] = settings.performanceMode.name
            prefs[Keys.VIS_DELAY_MS] = VisualizationDelayConfig.sanitizeDelayMs(settings.visualizationDelayMs)

            prefs.remove(Keys.LEGACY_VIS_ACTIVE_SHADER_ID)
            prefs.remove(Keys.LEGACY_VIS_ACTIVE_ISF_SHADER_ID)
            prefs.remove(Keys.LEGACY_VIS_TRANSITION_SEC)
            prefs.remove(Keys.LEGACY_VIS_AUTO_SWITCH)
            prefs.remove(Keys.LEGACY_VIS_AUTO_SWITCH_INTERVAL)
            prefs.remove(Keys.LEGACY_VIS_ACTIVE_PRESET_ID)
        }
    }

    suspend fun addSafTrackUris(uris: Set<String>) {
        if (uris.isEmpty()) return
        context.auralisPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.SAF_TRACK_URIS] ?: emptySet()
            prefs[Keys.SAF_TRACK_URIS] = current + uris
        }
    }

    suspend fun setSafTrackUris(uris: Set<String>) {
        context.auralisPreferencesDataStore.edit { prefs ->
            if (uris.isEmpty()) prefs.remove(Keys.SAF_TRACK_URIS) else prefs[Keys.SAF_TRACK_URIS] = uris
        }
    }

    suspend fun saveRecentlyPlayedIds(trackIds: List<String>) {
        context.auralisPreferencesDataStore.edit { prefs ->
            val trimmed = trackIds.filter { it.isNotBlank() }.distinct().take(50)
            if (trimmed.isEmpty()) prefs.remove(Keys.RECENTLY_PLAYED_IDS)
            else prefs[Keys.RECENTLY_PLAYED_IDS] = trimmed.joinToString("|")
        }
    }

    suspend fun savePlaybackParameters(speed: Float, pitch: Float) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f)
            prefs[Keys.PLAYBACK_PITCH] = pitch.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun savePlayerVolume(volume: Float, isMuted: Boolean) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.PLAYER_VOLUME] = volume.coerceIn(0f, 1f)
            prefs[Keys.PLAYER_MUTED] = isMuted
        }
    }

    suspend fun savePlaybackSession(session: PersistedPlaybackSession) {
        context.auralisPreferencesDataStore.edit { prefs ->
            val trimmedIds = session.queueTrackIds.filter { it.isNotBlank() }.take(250)
            if (trimmedIds.isEmpty()) {
                prefs.remove(Keys.LAST_QUEUE_TRACK_IDS)
                prefs.remove(Keys.LAST_CURRENT_TRACK_ID)
                prefs.remove(Keys.LAST_POSITION_MS)
            } else {
                prefs[Keys.LAST_QUEUE_TRACK_IDS] = trimmedIds.joinToString("|")
                val trackId = session.currentTrackId?.takeIf { it.isNotBlank() }
                if (trackId != null) prefs[Keys.LAST_CURRENT_TRACK_ID] = trackId
                else prefs.remove(Keys.LAST_CURRENT_TRACK_ID)
                prefs[Keys.LAST_POSITION_MS] = session.positionMs.coerceAtLeast(0L).toString()
            }
            prefs[Keys.LAST_REPEAT_MODE] = session.repeatMode.name
            prefs[Keys.LAST_SHUFFLE_ENABLED] = session.shuffleEnabled
        }
    }

    suspend fun saveActiveUiProfile(profileId: String, configJson: String) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_UI_PROFILE_ID] = profileId
            prefs[Keys.ACTIVE_UI_CONFIG_JSON] = configJson
        }
    }

    suspend fun saveFeatureCustomization(state: FeatureCustomizationState) {
        val serialized = FeatureCustomizationCodec.serialize(state)
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.FEATURE_TILE_CUSTOMIZATION] = serialized
        }
    }

    suspend fun saveLaserShowSettings(settings: LaserShowSettings) {
        val serialized = settings.sanitized().serialize()
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.LASER_SHOW_SETTINGS] = serialized
        }
    }

    suspend fun saveLaserShowCustomPresets(presets: List<LaserShowPreset>) {
        val encoded = serializeLaserShowPresets(presets)
        context.auralisPreferencesDataStore.edit { prefs ->
            if (encoded.isBlank()) prefs.remove(Keys.LASER_SHOW_CUSTOM_PRESETS)
            else prefs[Keys.LASER_SHOW_CUSTOM_PRESETS] = encoded
        }
    }

    suspend fun saveLaserShowActivePresetId(presetId: String?) {
        context.auralisPreferencesDataStore.edit { prefs ->
            if (presetId.isNullOrBlank()) prefs.remove(Keys.LASER_SHOW_ACTIVE_PRESET_ID)
            else prefs[Keys.LASER_SHOW_ACTIVE_PRESET_ID] = presetId
        }
    }

    companion object {
        private fun serializeConfigMap(map: Map<String, VisualizationConfig>): String {
            if (map.isEmpty()) return ""
            return map.entries.joinToString("\n") { (id, cfg) ->
                "$id|${cfg.sanitized().serializeCompact()}"
            }
        }

        private fun deserializeConfigMap(raw: String?): Map<String, VisualizationConfig> {
            if (raw.isNullOrBlank()) return emptyMap()
            val out = LinkedHashMap<String, VisualizationConfig>()
            for (line in raw.split('\n')) {
                val bar = line.indexOf('|')
                if (bar <= 0 || bar >= line.lastIndex) continue
                val id = line.substring(0, bar).trim()
                if (!VisualizationRegistry.isKnownId(id)) continue
                val cfg = VisualizationConfig.deserializeCompact(line.substring(bar + 1)) ?: continue
                out[id] = cfg
            }
            return out
        }

        private fun serializeAutoSwitch(cfg: VisualizationAutoSwitchConfig): String = listOf(
            cfg.interval.name,
            cfg.shuffle.toString(),
            cfg.avoidRecentRepeats.toString(),
            cfg.pauseWhenAudioPaused.toString(),
            cfg.categoryFilter?.name.orEmpty(),
            cfg.playlistId.orEmpty().replace("|", "_")
        ).joinToString("|")

        private fun deserializeAutoSwitch(raw: String?): VisualizationAutoSwitchConfig {
            if (raw.isNullOrBlank()) return VisualizationAutoSwitchConfig()
            val parts = raw.split("|")
            if (parts.size < 4) return VisualizationAutoSwitchConfig()
            return VisualizationAutoSwitchConfig(
                interval = VisualizationAutoSwitchInterval.fromName(parts.getOrNull(0)),
                shuffle = parts.getOrNull(1)?.toBooleanStrictOrNull() ?: false,
                avoidRecentRepeats = parts.getOrNull(2)?.toBooleanStrictOrNull() ?: true,
                pauseWhenAudioPaused = parts.getOrNull(3)?.toBooleanStrictOrNull() ?: true,
                categoryFilter = parts.getOrNull(4)?.takeIf { it.isNotBlank() }?.let {
                    VisualizationMainCategory.fromIdOrName(it)
                },
                playlistId = parts.getOrNull(5)?.takeIf { it.isNotBlank() }
            )
        }

        private fun serializePlaylists(playlists: List<VisualizationPlaylist>): String {
            return playlists.filter { !it.isBuiltIn }.joinToString("\n") { pl ->
                val safeName = pl.name.replace("\n", " ").replace("\t", " ")
                val safeDesc = pl.description.replace("\n", " ").replace("\t", " ")
                val ids = pl.visualizationIds.filter { VisualizationRegistry.isKnownId(it) }.joinToString(",")
                "${pl.id}\t$safeName\t$safeDesc\t$ids"
            }
        }

        private fun deserializePlaylists(raw: String?): List<VisualizationPlaylist> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split('\n').mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < 4) return@mapNotNull null
                val id = parts[0].trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = parts[1].trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val desc = parts[2].trim()
                val visIds = parts[3].split(',').map { it.trim() }.filter { VisualizationRegistry.isKnownId(it) }
                VisualizationPlaylist(id = id, name = name, description = desc, visualizationIds = visIds, isBuiltIn = false)
            }
        }

        private fun serializeLaserShowPresets(presets: List<LaserShowPreset>): String {
            return presets.filter { !it.isBuiltIn }.joinToString("\n") { it.serializeCompact() }
        }

        private fun deserializeLaserShowPresets(raw: String?): List<LaserShowPreset> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split('\n').mapNotNull { line ->
                if (line.isBlank()) null else LaserShowPreset.deserializeCompact(line)
            }
        }
    }
}
