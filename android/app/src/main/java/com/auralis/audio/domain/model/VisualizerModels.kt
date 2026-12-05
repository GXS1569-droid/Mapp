package com.auralis.audio.domain.model

enum class VisualizerEngineStatus(val label: String) {
    NOT_INTEGRATED("Visualizer Engine Not Ready"),
    INITIALIZING("Initializing OpenGL ES 3.0 Surface"),
    READY("Auralis OpenGL ES 3.0 Visualizer Engine Ready"),
    ERROR("Visualizer Error")
}

enum class VisualizerQuality(val displayName: String, val renderScale: Float, val fftSize: Int) {
    LOW("Low (0.5x · 512 FFT)", 0.50f, 512),
    MEDIUM("Medium (0.75x · 1024 FFT)", 0.75f, 1024),
    HIGH("High (1.0x · 1024 FFT)", 1.00f, 1024),
    ULTRA("Ultra (1.25x · 2048 FFT)", 1.25f, 2048)
}

object VisualizationDelayConfig {
    const val MIN_DELAY_MS = 0
    const val MAX_DELAY_MS = 1000
    const val STEP_MS = 5
    const val DEFAULT_DELAY_MS = 0

    fun sanitizeDelayMs(delayMs: Int): Int {
        val clamped = delayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)
        val snapped = ((clamped + STEP_MS / 2) / STEP_MS) * STEP_MS
        return snapped.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)
    }
}

data class VisualizerState(
    val enabled: Boolean = false,
    val isFullScreen: Boolean = false,
    val targetFps: Int = 60,
    val quality: VisualizerQuality = VisualizerQuality.HIGH,
    val brightness: Float = 1.0f,
    val audioSensitivity: Float = 1.0f,
    val beatDetectionSensitivity: Float = 1.0f,
    val engineStatus: VisualizerEngineStatus = VisualizerEngineStatus.READY,
    val engineName: String = "Auralis Visual Engine (OpenGL ES 3.0)",
    val measuredFps: Int = 0,
    val currentBassLevel: Float = 0f,
    val currentMidLevel: Float = 0f,
    val currentTrebleLevel: Float = 0f,
    val currentRmsLevel: Float = 0f,
    val currentPeakLevel: Float = 0f,
    val currentBeatPulse: Float = 0f,
    val estimatedBpm: Float = 0f,
    val stereoCorrelation: Float = 0f,
    val stereoWidth: Float = 0f,
    val isAudioActive: Boolean = false,
    val lastErrorMessage: String? = null,
    val fallbackNotice: String? = null,
    val presetStatusMessage: String? = null,
    val visualizationMode: VisualizationEngineMode = VisualizationEngineMode.AURALIS_VISUAL_ENGINE,
    val oscilloscopeSettings: OscilloscopeSettings = OscilloscopeSettings(),
    val oscilloscopeTelemetry: OscilloscopeTelemetry = OscilloscopeTelemetry(),
    val activeVisualizationId: String = "spec_classic_bars",
    val activeVisualizationName: String = "Classic Vertical Bars",
    val activeVisualizationCategory: VisualizationCategory = VisualizationCategory.B_SPECTRUM,
    val activeMainCategory: VisualizationMainCategory = VisualizationMainCategory.SPECTRUM_FREQUENCY,
    val activeVisualizationDescription: String = "",
    val activeRenderTech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
    val activeConfig: VisualizationConfig = VisualizationConfig(),
    val supportedParameters: Set<VisualizationParameterId> = emptySet(),
    val customParameterDefs: List<VisualizationSpecificParamDef> = emptyList(),
    val activePresetId: String? = null,
    val activePresetName: String? = null,
    val availableVisualizations: List<VisualizationDescriptor> = emptyList(),
    val favoriteVisualizationIds: Set<String> = emptySet(),
    val recentVisualizationIds: List<String> = emptyList(),
    val visualizationQueue: List<String> = emptyList(),
    val playlists: List<VisualizationPlaylist> = emptyList(),
    val activePlaylistId: String? = null,
    val autoSwitchConfig: VisualizationAutoSwitchConfig = VisualizationAutoSwitchConfig(),
    val performanceMode: VisualizationPerformanceMode = VisualizationPerformanceMode.AUTO,
    val adaptiveWorkloadScale: Float = 1.0f,
    val laserShowState: LaserShowState = LaserShowState(),
    val visualizationDelayMs: Int = VisualizationDelayConfig.DEFAULT_DELAY_MS
)
