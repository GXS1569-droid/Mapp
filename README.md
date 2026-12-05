# Auralis

Auralis is a native Android music player, equalizer, audio-effects and visualization app.

The supported application lives in `android/` and is built with Kotlin, Jetpack Compose, Media3, Room and DataStore. The former AI Studio React/Vite/Express preview shell has been removed from the active project.

## Build and test

Requirements: JDK 17, Android SDK 36, and Gradle 8.11.1.

From the repository root:

```bash
gradle -p android --no-daemon compileDebugKotlin compileDebugUnitTestKotlin testDebugUnitTest assembleDebug
```

The debug APK is produced at:

```
android/app/build/outputs/apk/debug/app-debug.apk
```

## Project principles

- Keep playback, MediaSession, DSP and visualization processing native.
- Keep audio processing independent of UI animations and rendering.
- Preserve local music-library data and user settings across upgrades.
- Use album artwork for smoothly animated accent colors when dynamic accents are enabled.
