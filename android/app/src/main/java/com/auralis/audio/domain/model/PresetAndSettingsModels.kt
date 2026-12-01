package com.auralis.audio.domain.model

/**
 * Custom or built-in preset combining equalizer and audio effects configuration.
 */
data class AudioPreset(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val updatedAtEpochMs: Long,
    val equalizerState: EqualizerState,
    val effectsState: AudioEffectsState
)

/**
 * Dedicated multi-effect preset for the Audio Effects Engine.
 */
data class EffectPreset(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val updatedAtEpochMs: Long,
    val effectsState: AudioEffectsState
)

enum class AudioOutputRouting(val displayName: String) {
    AUTO("Automatic (System Default)"),
    AUDIO_TRACK("Android AudioTrack"),
    AAUDIO("AAudio Low-Latency (Future)")
}

data class AppSettings(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val controlMode: ControlMode = ControlMode.BASIC,
    val gaplessPlayback: Boolean = true,
    val replayGainEnabled: Boolean = false,
    val keepScreenOnVisualizer: Boolean = true,
    val blurredNowPlayingBackground: Boolean = true,
    val outputRouting: AudioOutputRouting = AudioOutputRouting.AUTO,
    val activePresetId: String? = null
)
