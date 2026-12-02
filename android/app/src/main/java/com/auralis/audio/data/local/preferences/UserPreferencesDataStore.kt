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
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.domain.model.VisualizerQuality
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
    val transitionDurationSec: Float = 2.0f,
    val autoSwitchEnabled: Boolean = false,
    val autoSwitchIntervalSec: Int = 25,
    val activeMilkDropPresetId: String? = null
)

class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val CONTROL_MODE = stringPreferencesKey("control_mode")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val REPLAY_GAIN_ENABLED = booleanPreferencesKey("replay_gain_enabled")
        val KEEP_SCREEN_ON_VISUALIZER = booleanPreferencesKey("keep_screen_on_visualizer")
        val BLURRED_NOW_PLAYING_BG = booleanPreferencesKey("blurred_now_playing_bg")
        val DYNAMIC_ACCENT_ENABLED = booleanPreferencesKey("dynamic_accent_enabled")
        val MANUAL_ACCENT_PRESET = stringPreferencesKey("manual_accent_preset")
        val OUTPUT_ROUTING = stringPreferencesKey("output_routing")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val EQUALIZER_SNAPSHOT = stringPreferencesKey("equalizer_snapshot")
        val EFFECTS_SNAPSHOT = stringPreferencesKey("effects_snapshot")

        // Visualizer keys
        val VIS_ENABLED = booleanPreferencesKey("vis_enabled")
        val VIS_TARGET_FPS = intPreferencesKey("vis_target_fps")
        val VIS_QUALITY = stringPreferencesKey("vis_quality")
        val VIS_BRIGHTNESS = floatPreferencesKey("vis_brightness")
        val VIS_AUDIO_SENS = floatPreferencesKey("vis_audio_sensitivity")
        val VIS_BEAT_SENS = floatPreferencesKey("vis_beat_sensitivity")
        val VIS_TRANSITION_SEC = floatPreferencesKey("vis_transition_sec")
        val VIS_AUTO_SWITCH = booleanPreferencesKey("vis_auto_switch")
        val VIS_AUTO_SWITCH_INTERVAL = intPreferencesKey("vis_auto_switch_interval")
        val VIS_ACTIVE_PRESET_ID = stringPreferencesKey("vis_active_preset_id")
        val SAF_TRACK_URIS = stringSetPreferencesKey("saf_track_uris")
        val RECENTLY_PLAYED_IDS = stringPreferencesKey("recently_played_ids")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val PLAYBACK_PITCH = floatPreferencesKey("playback_pitch")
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

    val visualizerSettingsFlow: Flow<PersistedVisualizerSettings> =
        context.auralisPreferencesDataStore.data.map { prefs ->
            PersistedVisualizerSettings(
                enabled = prefs[Keys.VIS_ENABLED] ?: true,
                targetFps = (prefs[Keys.VIS_TARGET_FPS] ?: 60).coerceIn(30, 120),
                quality = prefs[Keys.VIS_QUALITY]
                    ?.let { runCatching { VisualizerQuality.valueOf(it) }.getOrNull() }
                    ?: VisualizerQuality.HIGH,
                brightness = (prefs[Keys.VIS_BRIGHTNESS] ?: 1.0f).coerceIn(0.4f, 1.6f),
                audioSensitivity = (prefs[Keys.VIS_AUDIO_SENS] ?: 1.0f).coerceIn(0.2f, 2.5f),
                beatSensitivity = (prefs[Keys.VIS_BEAT_SENS] ?: 1.0f).coerceIn(0.2f, 2.5f),
                transitionDurationSec = (prefs[Keys.VIS_TRANSITION_SEC] ?: 2.0f).coerceIn(0f, 8f),
                autoSwitchEnabled = prefs[Keys.VIS_AUTO_SWITCH] ?: false,
                autoSwitchIntervalSec = (prefs[Keys.VIS_AUTO_SWITCH_INTERVAL] ?: 25).coerceIn(5, 120),
                activeMilkDropPresetId = prefs[Keys.VIS_ACTIVE_PRESET_ID]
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
            dynamicAccentEnabled = prefs[Keys.DYNAMIC_ACCENT_ENABLED] ?: true,
            manualAccentPreset = prefs[Keys.MANUAL_ACCENT_PRESET]
                ?.let { runCatching { AccentColorPreset.valueOf(it) }.getOrNull() }
                ?: AccentColorPreset.CYAN,
            outputRouting = prefs[Keys.OUTPUT_ROUTING]
                ?.let { runCatching { AudioOutputRouting.valueOf(it) }.getOrNull() }
                ?: AudioOutputRouting.AUTO,
            activePresetId = prefs[Keys.ACTIVE_PRESET_ID]
        )
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.THEME_PREFERENCE] = theme.name
        }
    }

    suspend fun setControlMode(mode: ControlMode) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.CONTROL_MODE] = mode.name
        }
    }

    suspend fun setGaplessPlayback(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.GAPLESS_PLAYBACK] = enabled
        }
    }

    suspend fun setReplayGainEnabled(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.REPLAY_GAIN_ENABLED] = enabled
        }
    }

    suspend fun setKeepScreenOnVisualizer(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.KEEP_SCREEN_ON_VISUALIZER] = enabled
        }
    }

    suspend fun setBlurredNowPlayingBackground(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.BLURRED_NOW_PLAYING_BG] = enabled
        }
    }

    suspend fun setDynamicAccentEnabled(enabled: Boolean) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.DYNAMIC_ACCENT_ENABLED] = enabled
        }
    }

    suspend fun setManualAccentPreset(preset: AccentColorPreset) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.MANUAL_ACCENT_PRESET] = preset.name
        }
    }

    suspend fun setOutputRouting(routing: AudioOutputRouting) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.OUTPUT_ROUTING] = routing.name
        }
    }

    suspend fun setActivePresetId(presetId: String?) {
        context.auralisPreferencesDataStore.edit { prefs ->
            if (presetId == null) {
                prefs.remove(Keys.ACTIVE_PRESET_ID)
            } else {
                prefs[Keys.ACTIVE_PRESET_ID] = presetId
            }
        }
    }

    suspend fun saveEqualizerSnapshot(serializedSnapshot: String) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_SNAPSHOT] = serializedSnapshot
        }
    }

    suspend fun saveEffectsSnapshot(serializedSnapshot: String) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.EFFECTS_SNAPSHOT] = serializedSnapshot
        }
    }

    suspend fun saveVisualizerSettings(settings: PersistedVisualizerSettings) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.VIS_ENABLED] = settings.enabled
            prefs[Keys.VIS_TARGET_FPS] = settings.targetFps
            prefs[Keys.VIS_QUALITY] = settings.quality.name
            prefs[Keys.VIS_BRIGHTNESS] = settings.brightness
            prefs[Keys.VIS_AUDIO_SENS] = settings.audioSensitivity
            prefs[Keys.VIS_BEAT_SENS] = settings.beatSensitivity
            prefs[Keys.VIS_TRANSITION_SEC] = settings.transitionDurationSec
            prefs[Keys.VIS_AUTO_SWITCH] = settings.autoSwitchEnabled
            prefs[Keys.VIS_AUTO_SWITCH_INTERVAL] = settings.autoSwitchIntervalSec
            if (settings.activeMilkDropPresetId == null) {
                prefs.remove(Keys.VIS_ACTIVE_PRESET_ID)
            } else {
                prefs[Keys.VIS_ACTIVE_PRESET_ID] = settings.activeMilkDropPresetId
            }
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
            if (uris.isEmpty()) {
                prefs.remove(Keys.SAF_TRACK_URIS)
            } else {
                prefs[Keys.SAF_TRACK_URIS] = uris
            }
        }
    }

    suspend fun saveRecentlyPlayedIds(trackIds: List<String>) {
        context.auralisPreferencesDataStore.edit { prefs ->
            val trimmed = trackIds.filter { it.isNotBlank() }.distinct().take(50)
            if (trimmed.isEmpty()) {
                prefs.remove(Keys.RECENTLY_PLAYED_IDS)
            } else {
                prefs[Keys.RECENTLY_PLAYED_IDS] = trimmed.joinToString("|")
            }
        }
    }

    suspend fun savePlaybackParameters(speed: Float, pitch: Float) {
        context.auralisPreferencesDataStore.edit { prefs ->
            prefs[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f)
            prefs[Keys.PLAYBACK_PITCH] = pitch.coerceIn(0.5f, 2.0f)
        }
    }
}
