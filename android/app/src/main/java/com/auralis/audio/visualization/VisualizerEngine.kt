package com.auralis.audio.visualization

import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationAutoSwitchConfig
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDelayConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationPerformanceMode
import com.auralis.audio.domain.model.VisualizationPlaylist
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for feeding decoded PCM samples from the audio pipeline into
 * the active visualization engine without blocking audio playback.
 */
interface AudioSpectrumSink {
    fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int)
    fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int)

    fun submitPcmFrames(
        interleavedSamples: ShortArray,
        length: Int,
        sampleRateHz: Int,
        channelCount: Int
    ) {
        if (length == interleavedSamples.size) {
            submitPcmFrames(interleavedSamples, sampleRateHz, channelCount)
        } else {
            submitPcmFrames(interleavedSamples.copyOf(length), sampleRateHz, channelCount)
        }
    }

    fun submitPcmFloatFrames(
        interleavedSamples: FloatArray,
        length: Int,
        sampleRateHz: Int,
        channelCount: Int
    ) {
        if (length == interleavedSamples.size) {
            submitPcmFloatFrames(interleavedSamples, sampleRateHz, channelCount)
        } else {
            submitPcmFloatFrames(interleavedSamples.copyOf(length), sampleRateHz, channelCount)
        }
    }

    /**
     * Signals an audio stream discontinuity (seek, track change, or flush) from the audio thread.
     * Must remain lock-free and allocation-free.
     */
    fun onStreamDiscontinuity() {}
}

/**
 * Contract for Auralis's native OpenGL ES 3.0 Visualization Engine and Dual-Mode Oscilloscopes
 * (Classic X-T & Stereo XY). Completely independent from playback and DSP implementations.
 */
interface VisualizerEngine : AudioSpectrumSink {
    val visualizerState: StateFlow<VisualizerState>
    val isNativeLibraryLoaded: Boolean

    fun onSurfaceCreated(widthPx: Int, heightPx: Int)
    fun onSurfaceChanged(widthPx: Int, heightPx: Int)
    fun onDrawFrame()
    fun onSurfaceDestroyed()

    fun onTouchInput(normalizedX: Float, normalizedY: Float, isPressed: Boolean)

    fun sampleLogSpectrumBars(outBands: FloatArray): Boolean = false

    suspend fun setEnabled(enabled: Boolean)
    suspend fun setFullScreen(fullScreen: Boolean)

    suspend fun selectVisualization(visualizationId: String) {}
    suspend fun nextVisualization(categoryFilter: VisualizationCategory? = null): String =
        visualizerState.value.activeVisualizationId
    suspend fun previousVisualization(categoryFilter: VisualizationCategory? = null): String =
        visualizerState.value.activeVisualizationId
    suspend fun updateVisualizationConfig(config: VisualizationConfig) {}
    suspend fun applyVisualPreset(preset: VisualPreset) {}
    suspend fun clearActivePresetMarker() {}
    suspend fun restoreVisualConfigs(
        configs: Map<String, VisualizationConfig>,
        activeId: String,
        favoriteIds: Set<String>
    ) {}
    suspend fun updateFavoriteVisualizations(favoriteIds: Set<String>) {}
    suspend fun setPresetStatusMessage(message: String?) {}

    suspend fun updatePerformanceMode(mode: VisualizationPerformanceMode) {}
    suspend fun updateAutoSwitchConfig(config: VisualizationAutoSwitchConfig) {}
    suspend fun setVisualizationPlaylists(playlists: List<VisualizationPlaylist>, activePlaylistId: String?) {}
    suspend fun setVisualizationQueue(queueIds: List<String>) {}
    suspend fun restoreRecentVisualizations(recentIds: List<String>) {}

    suspend fun updateSensitivity(audioSensitivity: Float, beatSensitivity: Float)
    suspend fun updateBrightness(brightness: Float)
    suspend fun updateTargetFps(fps: Int)
    suspend fun updateQuality(quality: VisualizerQuality)
    suspend fun updateDelayMs(delayMs: Int) {}
    suspend fun restoreVisualizerSettings(
        enabled: Boolean,
        targetFps: Int,
        quality: VisualizerQuality,
        brightness: Float,
        audioSensitivity: Float,
        beatSensitivity: Float,
        delayMs: Int = VisualizationDelayConfig.DEFAULT_DELAY_MS
    )

    suspend fun setVisualizationMode(mode: VisualizationEngineMode) {}
    suspend fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {}
    suspend fun restoreOscilloscopeState(
        mode: VisualizationEngineMode,
        settings: OscilloscopeSettings
    ) {}

    // Laser Show controls (independent of the 300 visual catalog & Oscilloscopes)
    suspend fun updateLaserShowSettings(settings: LaserShowSettings) {}
    suspend fun setLaserShowOperatingMode(operatingMode: LaserShowOperatingMode) {}
    suspend fun selectLaserShowScene(scene: LaserShowSceneType) {}
    suspend fun triggerNextLaserShowScene() {}
    suspend fun selectLaserShowBeamStyle(beamStyle: LaserShowBeamStyle) {}
    suspend fun resetLaserShowSettings() {}
    suspend fun applyLaserShowPreset(preset: LaserShowPreset) {}
    suspend fun saveCustomLaserShowPreset(name: String): LaserShowPreset? = null
    suspend fun renameCustomLaserShowPreset(presetId: String, newName: String) {}
    suspend fun duplicateLaserShowPreset(presetId: String) {}
    suspend fun deleteCustomLaserShowPreset(presetId: String) {}
    suspend fun clearLaserShowPresetStatus() {}
    suspend fun restoreLaserShowState(
        settings: LaserShowSettings,
        customPresets: List<LaserShowPreset>,
        activePresetId: String?
    ) {}
}
