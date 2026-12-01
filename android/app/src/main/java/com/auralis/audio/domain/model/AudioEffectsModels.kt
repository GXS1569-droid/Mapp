package com.auralis.audio.domain.model

enum class ReverbPreset(val displayName: String) {
    NONE("None"),
    SMALL_ROOM("Small Room"),
    STUDIO("Studio"),
    CONCERT_HALL("Concert Hall"),
    PLATE("Plate"),
    CUSTOM("Custom")
}

enum class CompressorDetectorMode(val displayName: String) {
    PEAK("Peak"),
    RMS("RMS")
}

/**
 * Shared audio effects parameters persisted independently of the UI control mode
 * (Basic, Advanced, Expert). Switching control modes never resets any parameter.
 */
data class AudioEffectsState(
    val effectsMasterEnabled: Boolean = false,
    val preampDb: Float = 0f, // -12f .. +12f
    val outputGainDb: Float = 0f, // -24f .. +12f

    // Bass Enhancement
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Float = 0f, // 0.0f .. 1.0f (maps up to +12 dB shelf)
    val bassCenterFreqHz: Float = 85f, // 40f .. 160f

    // Treble Enhancement
    val trebleBoostEnabled: Boolean = false,
    val trebleBoostStrength: Float = 0f, // 0.0f .. 1.0f (maps up to +12 dB shelf)
    val trebleCenterFreqHz: Float = 9500f, // 4000f .. 16000f

    // Stereo & Channel Controls
    val stereoWidenerEnabled: Boolean = false,
    val stereoWidth: Float = 1.0f, // 0.0f (Mono) .. 2.0f (Wide)
    val stereoBalance: Float = 0f, // -1.0f (Left) .. +1.0f (Right)
    val leftChannelGainDb: Float = 0f, // -12f .. +12f
    val rightChannelGainDb: Float = 0f, // -12f .. +12f
    val swapChannels: Boolean = false,
    val invertLeftPhase: Boolean = false,
    val invertRightPhase: Boolean = false,
    val monoSum: Boolean = false,
    val crossfeedEnabled: Boolean = false,
    val crossfeedAmount: Float = 0.35f, // 0.0f .. 1.0f

    // Dynamics Compressor
    val compressorEnabled: Boolean = false,
    val compressorThresholdDb: Float = -18f, // -48f .. 0f
    val compressorRatio: Float = 3.0f, // 1.0f .. 20.0f
    val compressorAttackMs: Float = 10f, // 0.5f .. 100f
    val compressorReleaseMs: Float = 150f, // 20f .. 1000f
    val compressorKneeDb: Float = 6f, // 0f .. 18f
    val compressorMakeupGainDb: Float = 0f, // -6f .. +24f
    val compressorStereoLinked: Boolean = true,
    val compressorDetectorMode: CompressorDetectorMode = CompressorDetectorMode.RMS,

    // Algorithmic Reverb
    val reverbEnabled: Boolean = false,
    val reverbPreset: ReverbPreset = ReverbPreset.NONE,
    val reverbRoomSize: Float = 0.45f, // 0.0f .. 1.0f
    val reverbDecaySeconds: Float = 1.4f, // 0.2f .. 6.0f
    val reverbDamping: Float = 0.4f, // 0.0f .. 1.0f
    val reverbWetMix: Float = 0.25f, // 0.0f .. 1.0f
    val reverbDryLevel: Float = 0.9f, // 0.0f .. 1.0f
    val reverbPreDelayMs: Float = 14f, // 0f .. 120f

    // Limiter
    val limiterEnabled: Boolean = true,
    val limiterCeilingDb: Float = -0.3f, // -6.0f .. -0.1f
    val limiterReleaseMs: Float = 50f, // 10f .. 300f

    val activeEffectPresetId: String? = null,
    val isDspEngineActive: Boolean = false
)
