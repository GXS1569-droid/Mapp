# Auralis Android Application

- **Package**: `com.auralis.audio`
- **Minimum SDK**: 26 (Android 8.0)
- **Target / Compile SDK**: 36 (Android 16)
- **UI**: Jetpack Compose + Material 3 (Light, Dark, System themes)
- **Build System**: Gradle Kotlin DSL + Version Catalog (`gradle/libs.versions.toml`)

## Architecture Layers

1. `domain.model`: Immutable state & models (`ControlMode`, `AudioTrack`, `PlaybackState`, `EqualizerState`, `AudioEffectsState`, `AudioPreset`, `VisualizerState`, `VisualizationDescriptor`, `VisualizationConfig`, `VisualPreset`, `AppSettings`).
2. `playback`: `PlaybackController`, `AndroidMedia3PlaybackController`, and `AuralisPlaybackService` (`ExoPlayer` + `MediaSessionService`) with local `MediaStore` and SAF scanning.
3. `dsp`: `DspEngine`, `AndroidDspEngine`, 64-bit `AuralisEqAudioProcessor`, and `AuralisEffectsAudioProcessor` shared across Basic, Advanced, and Expert modes.
4. `visualization`: Decoupled native Auralis OpenGL ES 3.0 visualization platform (`AudioSpectrumAnalyzer`, `AuralisAudioAnalyzer`, `GlRenderToolkit`, `AuralisVisualSurfaceRenderer`, `AuralisVisualizationManager`, `VisualizationRegistry` with 58 visualizations across Categories A–H) alongside the permanent Dual-Mode Oscilloscopes (`AuralisOscilloscopeGlRenderer`) behind `VisualizerEngine` + `AuralisCompositeVisualizerRenderer`.
5. `data`: Room database v9 (`AuralisDatabase`, `PresetDao`, `EffectPresetDao`, `LibraryDao`, `VisualPresetDao`), DataStore (`UserPreferencesDataStore`), and repositories (`AudioSessionRepository`, `MusicLibraryRepository`, `PresetRepository`, `VisualPresetRepository`, `SettingsRepository`).
6. `ui`: Material 3 theme, Compose Navigation (`AuralisRootScaffold`), `AuralisMainViewModel`, Visualizer Config/Presets, Visual Browser, and oscilloscope instrumentation UI.
