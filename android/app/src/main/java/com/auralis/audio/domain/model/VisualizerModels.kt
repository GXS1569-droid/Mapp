package com.auralis.audio.domain.model

enum class VisualizerEngineStatus(val label: String) {
    NOT_INTEGRATED("Visualizer Engine Not Ready"),
    INITIALIZING("Initializing OpenGL ES 3.0 Surface"),
    READY("Auralis OpenGL ES 3.0 MilkDrop Engine Ready"),
    ERROR("Visualizer Error")
}

enum class VisualizerQuality(val displayName: String, val renderScale: Float) {
    LOW("Low (0.5x)", 0.50f),
    MEDIUM("Medium (0.75x)", 0.75f),
    HIGH("High (1.0x)", 1.00f),
    ULTRA("Ultra (1.25x)", 1.25f)
}

enum class MilkDropCompatibilityStatus(val displayName: String) {
    FULL_MILKDROP_CORE("Core Compatible"),
    PARTIAL_SHADER_FALLBACK("Partial (Shader/Texture Fallback)"),
    INCOMPATIBLE("Incompatible")
}

data class MilkDropPresetInfo(
    val id: String,
    val name: String,
    val author: String = "Unknown",
    val collectionName: String = "Built-in",
    val relativePath: String = "",
    val sourceUri: String? = null,
    val localCopyPath: String? = null,
    val isBuiltIn: Boolean = false,
    val isFavorite: Boolean = false,
    val compatibility: MilkDropCompatibilityStatus = MilkDropCompatibilityStatus.FULL_MILKDROP_CORE,
    val compatibilityNote: String = "Standard .milk parameters & equations",
    val importedAtEpochMs: Long = 0L
)

data class MilkDropImportSummary(
    val importedCount: Int = 0,
    val partialCount: Int = 0,
    val skippedCount: Int = 0,
    val message: String = "",
    val errorDetails: List<String> = emptyList()
)

data class VisualizerState(
    val enabled: Boolean = false,
    val isFullScreen: Boolean = false,
    val targetFps: Int = 60,
    val quality: VisualizerQuality = VisualizerQuality.HIGH,
    val brightness: Float = 1.0f, // 0.4f .. 1.6f
    val audioSensitivity: Float = 1.0f, // 0.2f .. 2.5f
    val beatDetectionSensitivity: Float = 1.0f, // 0.2f .. 2.5f
    val transitionDurationSec: Float = 2.0f, // 0.0f .. 8.0f
    val autoSwitchEnabled: Boolean = false,
    val autoSwitchIntervalSec: Int = 25, // 5 .. 120s
    val activePreset: MilkDropPresetInfo? = null,
    val availablePresets: List<MilkDropPresetInfo> = emptyList(),
    val engineStatus: VisualizerEngineStatus = VisualizerEngineStatus.READY,
    val engineName: String = "Auralis OpenGL ES 3.0 MilkDrop Engine",
    val measuredFps: Int = 0,
    val currentBassLevel: Float = 0f,
    val currentMidLevel: Float = 0f,
    val currentTrebleLevel: Float = 0f,
    val currentRmsLevel: Float = 0f,
    val lastImportSummary: MilkDropImportSummary? = null,
    val lastErrorMessage: String? = null,
    val visualizationMode: VisualizationEngineMode = VisualizationEngineMode.MILKDROP,
    val oscilloscopeSettings: OscilloscopeSettings = OscilloscopeSettings(),
    val oscilloscopeTelemetry: OscilloscopeTelemetry = OscilloscopeTelemetry(),
    val activeShaderName: String = "Spectral Horizon",
    val activeShaderAuthor: String = "Auralis",
    val shaderCompilationStatus: ShaderCompilationStatus = ShaderCompilationStatus()
)
