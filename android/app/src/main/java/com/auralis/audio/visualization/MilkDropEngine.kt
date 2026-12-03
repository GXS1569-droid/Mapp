package com.auralis.audio.visualization

import com.auralis.audio.domain.model.MilkDropImportSummary
import com.auralis.audio.domain.model.MilkDropPresetInfo
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for feeding decoded PCM samples from the audio pipeline into
 * the MilkDrop visualization renderer without blocking audio playback.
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
 * Contract for Auralis's OpenGL ES 3.0 visualization engine (MilkDrop + native Oscilloscopes).
 * Exposes only controls genuinely implemented by the renderers.
 */
interface MilkDropEngine : AudioSpectrumSink {
    val visualizerState: StateFlow<VisualizerState>
    val isNativeLibraryLoaded: Boolean

    fun onSurfaceCreated(widthPx: Int, heightPx: Int)
    fun onSurfaceChanged(widthPx: Int, heightPx: Int)
    fun onDrawFrame()
    fun onSurfaceDestroyed()

    fun onTouchInput(normalizedX: Float, normalizedY: Float, isPressed: Boolean)

    suspend fun setEnabled(enabled: Boolean)
    suspend fun setFullScreen(fullScreen: Boolean)
    suspend fun loadPreset(preset: MilkDropPresetInfo)
    suspend fun loadParsedPreset(preset: MilkDropPresetInfo, parsed: ParsedMilkDropPreset)
    suspend fun setPresetCatalog(presets: List<MilkDropPresetInfo>)
    suspend fun updateSensitivity(audioSensitivity: Float, beatSensitivity: Float)
    suspend fun updateBrightness(brightness: Float)
    suspend fun updateTargetFps(fps: Int)
    suspend fun updateQuality(quality: VisualizerQuality)
    suspend fun updateTransitionDuration(durationSec: Float)
    suspend fun updateAutoSwitch(enabled: Boolean, intervalSec: Int)
    suspend fun reportImportSummary(summary: MilkDropImportSummary?)
    suspend fun restoreVisualizerSettings(
        enabled: Boolean,
        targetFps: Int,
        quality: VisualizerQuality,
        brightness: Float,
        audioSensitivity: Float,
        beatSensitivity: Float,
        transitionDurationSec: Float,
        autoSwitchEnabled: Boolean,
        autoSwitchIntervalSec: Int
    )

    suspend fun setVisualizationMode(mode: com.auralis.audio.domain.model.VisualizationEngineMode) {}
    suspend fun updateOscilloscopeSettings(settings: com.auralis.audio.domain.model.OscilloscopeSettings) {}
    suspend fun restoreOscilloscopeState(
        mode: com.auralis.audio.domain.model.VisualizationEngineMode,
        settings: com.auralis.audio.domain.model.OscilloscopeSettings
    ) {}
}
