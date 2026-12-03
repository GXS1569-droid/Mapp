package com.auralis.audio.visualization

import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.VisualizationEngineMode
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
 * Contract for Auralis's OpenGL ES 3.0 visualization engine supporting Shadertoy-compatible
 * GLSL, Interactive Shader Format (ISF v2), and Dual-Mode Oscilloscopes (Classic X-T & Stereo XY).
 */
interface VisualizerEngine : AudioSpectrumSink {
    val visualizerState: StateFlow<VisualizerState>
    val isNativeLibraryLoaded: Boolean

    fun onSurfaceCreated(widthPx: Int, heightPx: Int)
    fun onSurfaceChanged(widthPx: Int, heightPx: Int)
    fun onDrawFrame()
    fun onSurfaceDestroyed()

    fun onTouchInput(normalizedX: Float, normalizedY: Float, isPressed: Boolean)

    suspend fun setEnabled(enabled: Boolean)
    suspend fun setFullScreen(fullScreen: Boolean)
    suspend fun setActiveShader(definition: ShaderDefinition) {}
    suspend fun restoreModeShaders(
        shadertoyDefinition: ShaderDefinition,
        isfDefinition: ShaderDefinition
    ) {}
    fun activeShadertoyId(): String = visualizerState.value.activeShaderId
    suspend fun setIsfInputValues(values: Map<String, IsfInputValue>) {}
    suspend fun updateAvailableShaders(shaders: List<ShaderMetadata>) {}
    suspend fun setImportStatusMessage(message: String?) {}
    suspend fun updateSensitivity(audioSensitivity: Float, beatSensitivity: Float)
    suspend fun updateBrightness(brightness: Float)
    suspend fun updateTargetFps(fps: Int)
    suspend fun updateQuality(quality: VisualizerQuality)
    suspend fun restoreVisualizerSettings(
        enabled: Boolean,
        targetFps: Int,
        quality: VisualizerQuality,
        brightness: Float,
        audioSensitivity: Float,
        beatSensitivity: Float
    )

    suspend fun setVisualizationMode(mode: VisualizationEngineMode) {}
    suspend fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {}
    suspend fun restoreOscilloscopeState(
        mode: VisualizationEngineMode,
        settings: OscilloscopeSettings
    ) {}
}
