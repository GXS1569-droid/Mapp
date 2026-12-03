package com.auralis.audio.domain.model

enum class VisualizerEngineStatus(val label: String) {
    NOT_INTEGRATED("Visualizer Engine Not Ready"),
    INITIALIZING("Initializing OpenGL ES 3.0 Surface"),
    READY("Auralis OpenGL ES 3.0 Visualizer Engine Ready"),
    ERROR("Visualizer Error")
}

enum class VisualizerQuality(val displayName: String, val renderScale: Float) {
    LOW("Low (0.5x)", 0.50f),
    MEDIUM("Medium (0.75x)", 0.75f),
    HIGH("High (1.0x)", 1.00f),
    ULTRA("Ultra (1.25x)", 1.25f)
}

data class VisualizerState(
    val enabled: Boolean = false,
    val isFullScreen: Boolean = false,
    val targetFps: Int = 60,
    val quality: VisualizerQuality = VisualizerQuality.HIGH,
    val brightness: Float = 1.0f, // 0.4f .. 1.6f
    val audioSensitivity: Float = 1.0f, // 0.2f .. 2.5f
    val beatDetectionSensitivity: Float = 1.0f, // 0.2f .. 2.5f
    val engineStatus: VisualizerEngineStatus = VisualizerEngineStatus.READY,
    val engineName: String = "Auralis OpenGL ES 3.0 Shader Engine",
    val measuredFps: Int = 0,
    val currentBassLevel: Float = 0f,
    val currentMidLevel: Float = 0f,
    val currentTrebleLevel: Float = 0f,
    val currentRmsLevel: Float = 0f,
    val lastErrorMessage: String? = null,
    val visualizationMode: VisualizationEngineMode = VisualizationEngineMode.SHADER_ENGINE,
    val oscilloscopeSettings: OscilloscopeSettings = OscilloscopeSettings(),
    val oscilloscopeTelemetry: OscilloscopeTelemetry = OscilloscopeTelemetry(),
    val activeShaderId: String = "auralis_shader_spectral_horizon",
    val activeShaderName: String = "Spectral Horizon",
    val activeShaderAuthor: String = "Auralis",
    val activeShaderPassCount: Int = 1,
    val activeShaderUsesFeedback: Boolean = false,
    val activeShaderBufferFormat: String = ShaderBufferFormat.RGBA8.displayName,
    val activeShaderFormat: ShaderFormat = ShaderFormat.SHADERTOY_GLSL,
    val activeShaderDescription: String = "",
    val activeShaderLicense: String = "Auralis Original",
    val activeShaderCompatibility: IsfCompatibilityStatus = IsfCompatibilityStatus.COMPATIBLE,
    val activeShaderDiagnostics: List<ShaderDiagnostic> = emptyList(),
    val activeIsfShaderId: String = "auralis_isf_pulse_grid",
    val activeIsfInputs: List<IsfInputDefinition> = emptyList(),
    val activeIsfPasses: List<IsfPassDefinition> = emptyList(),
    val isfInputValues: Map<String, IsfInputValue> = emptyMap(),
    val isfImportStatusMessage: String? = null,
    val availableShaders: List<ShaderMetadata> = emptyList(),
    val shaderCompilationStatus: ShaderCompilationStatus = ShaderCompilationStatus()
)
