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

enum class AccentColorPreset(val displayName: String, val darkArgb: Long, val lightArgb: Long) {
    NEON_GREEN("Poweramp Neon", 0xFF2BFF7CL, 0xFF007A33L),
    CYAN("Auralis Cyan", 0xFF56CCF2L, 0xFF006788L),
    AMBER("Warm Amber", 0xFFF0B45AL, 0xFF8C5300L),
    EMERALD("Studio Emerald", 0xFF4ADE80L, 0xFF0B7A43L),
    VIOLET("Prism Violet", 0xFFA78BFAL, 0xFF5B3CC4L),
    ROSE("Crimson Coral", 0xFFFB7185L, 0xFFB81D3FL)
}

data class AppSettings(
    val themePreference: ThemePreference = ThemePreference.DARK,
    val controlMode: ControlMode = ControlMode.BASIC,
    val gaplessPlayback: Boolean = true,
    val replayGainEnabled: Boolean = false,
    val keepScreenOnVisualizer: Boolean = true,
    val blurredNowPlayingBackground: Boolean = true,
    val playerInlineVisualizer: Boolean = false,
    val dynamicAccentEnabled: Boolean = true,
    val manualAccentPreset: AccentColorPreset = AccentColorPreset.NEON_GREEN,
    val outputRouting: AudioOutputRouting = AudioOutputRouting.AUTO,
    val activePresetId: String? = null
)
