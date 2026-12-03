# Auralis Android Application (Milestone 1 Foundation)

- **Package**: `com.auralis.audio`
- **Minimum SDK**: 26 (Android 8.0)
- **Target / Compile SDK**: 36 (Android 16, tested target device: Realme 12 5G)
- **UI**: Jetpack Compose + Material 3 (Light, Dark, System themes)
- **Build System**: Gradle Kotlin DSL + Version Catalog (`gradle/libs.versions.toml`)

## Architecture Layers

1. `domain.model`: Immutable state & models (`ControlMode`, `AudioTrack`, `PlaybackState`, `EqualizerState`, `AudioEffectsState`, `AudioPreset`, `VisualizerState`, `AppSettings`).
2. `playback`: `PlaybackController` interface and `FoundationPlaybackController` stub (ready for Media3 `ExoPlayer` + `MediaSessionService`).
3. `dsp`: `DspEngine` interface and `FoundationDspEngine` state store shared across Basic, Advanced, and Expert modes.
4. `visualization`: `VisualizerEngine` and `AudioSpectrumSink` contracts for OpenGL ES 3.0 Shadertoy GLSL rendering (`ShaderSurfaceRenderer`, `ShaderProgramManager`) and dual-mode oscilloscopes (`AuralisOscilloscopeGlRenderer`).
5. `data`: Room database (`AuralisDatabase`, `PresetDao`, `PresetEntity`), DataStore (`UserPreferencesDataStore`), and repositories (`AudioSessionRepository`, `PresetRepository`, `SettingsRepository`).
6. `ui`: Material 3 theme, Compose Navigation (`AuralisRootScaffold`), `AuralisMainViewModel`, and 6 navigable screens.

## Native Library & Integration Notes

- **Media3 Playback (Milestone 2)**: Wire `androidx.media3.exoplayer.ExoPlayer` and a foreground `MediaSessionService` inside a `Media3PlaybackController` implementing `PlaybackController`, plus a local `MediaStore` scanner for `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`.
- **Native DSP Engine (Milestone 2/3)**: Requires either Android's `AudioEffect` APIs or an NDK C++ `AudioProcessor` (e.g., Google Oboe + custom biquad IIR cascade, stereo M/S matrix, crossfeed, and lookahead limiter) linked via CMake (`externalNativeBuild`).
- **Visualization Engine**: Native OpenGL ES 3.0 Shadertoy GLSL rendering (`ShaderSurfaceRenderer`, `ShaderProgramManager`, `AudioAnalysisSource`, `AudioTextureBridge`) and real-time Classic X-T / Stereo XY oscilloscopes behind `VisualizerEngine` + `AuralisCompositeVisualizerRenderer`.
