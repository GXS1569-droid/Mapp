package com.auralis.audio.domain.model

/**
 * Three progressive control modes sharing the exact same underlying DSP,
 * playback, and preset state. Switching modes only changes which controls
 * and parameter precision are exposed in the UI; it never resets state.
 */
enum class ControlMode(
    val displayName: String,
    val description: String
) {
    BASIC(
        displayName = "Basic",
        description = "Essential playback, 5-band graphic EQ, and simple tone switches"
    ),
    ADVANCED(
        displayName = "Advanced",
        description = "10-band graphic EQ, preamp, stereo effects, and preset management"
    ),
    EXPERT(
        displayName = "Expert",
        description = "Parametric biquad bands, 31-band view, limiter, and visualizer config"
    )
}

enum class ThemePreference(val displayName: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class ModuleStatus(val label: String) {
    FOUNDATION_READY("Foundation Ready"),
    INTERFACE_DEFINED("Interface Defined (Not Yet Implemented)"),
    NOT_IMPLEMENTED("Not Yet Implemented")
}
