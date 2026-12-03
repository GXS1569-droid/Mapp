package com.auralis.audio.visualization

import android.content.Context
import com.auralis.audio.domain.model.MilkDropImportSummary
import com.auralis.audio.domain.model.MilkDropPresetInfo
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Production MilkDrop visualization engine backed by [AudioSpectrumAnalyzer] and
 * [AuralisMilkDropGlRenderer] (OpenGL ES 3.0).
 *
 * Audio decoding and DSP write lock-free PCM snapshots via [submitPcmFrames] /
 * [submitPcmFloatFrames], completely independent from the OpenGL render thread.
 */
class AuralisMilkDropEngine(
    context: Context? = null
) : MilkDropEngine {

    val spectrumAnalyzer = AudioSpectrumAnalyzer()

    override val isNativeLibraryLoaded: Boolean = true

    private val _visualizerState = MutableStateFlow(
        VisualizerState(
            enabled = true,
            targetFps = 60,
            quality = VisualizerQuality.HIGH,
            brightness = 1.0f,
            audioSensitivity = 1.0f,
            beatDetectionSensitivity = 1.0f,
            transitionDurationSec = 2.0f,
            autoSwitchEnabled = false,
            autoSwitchIntervalSec = 25,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = "Auralis OpenGL ES 3.0 MilkDrop Engine"
        )
    )
    override val visualizerState: StateFlow<VisualizerState> = _visualizerState.asStateFlow()

    val glRenderer: AuralisMilkDropGlRenderer = AuralisMilkDropGlRenderer(
        spectrumAnalyzer = spectrumAnalyzer,
        onTelemetryUpdate = { fps, bass, mid, treb, rms ->
            _visualizerState.update { state ->
                state.copy(
                    measuredFps = fps,
                    currentBassLevel = bass,
                    currentMidLevel = mid,
                    currentTrebleLevel = treb,
                    currentRmsLevel = rms
                )
            }
        },
        onEngineError = { err ->
            _visualizerState.update { state ->
                state.copy(
                    engineStatus = if (err == null) {
                        VisualizerEngineStatus.READY
                    } else {
                        VisualizerEngineStatus.ERROR
                    },
                    lastErrorMessage = err
                )
            }
        },
        shaderLoader = MilkDropShaderLoader(context),
        textureManager = MilkDropTextureManager(context)
    )

    override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
        submitPcmFrames(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
    }

    override fun submitPcmFrames(
        interleavedSamples: ShortArray,
        length: Int,
        sampleRateHz: Int,
        channelCount: Int
    ) {
        if (!_visualizerState.value.enabled) return
        spectrumAnalyzer.submitShortPcm(
            interleaved = interleavedSamples,
            length = length.coerceAtMost(interleavedSamples.size),
            sampleRateHz = sampleRateHz,
            channelCount = channelCount
        )
    }

    override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
        submitPcmFloatFrames(interleavedSamples, interleavedSamples.size, sampleRateHz, channelCount)
    }

    override fun submitPcmFloatFrames(
        interleavedSamples: FloatArray,
        length: Int,
        sampleRateHz: Int,
        channelCount: Int
    ) {
        if (!_visualizerState.value.enabled) return
        spectrumAnalyzer.submitFloatPcm(
            interleaved = interleavedSamples,
            length = length.coerceAtMost(interleavedSamples.size),
            sampleRateHz = sampleRateHz,
            channelCount = channelCount
        )
    }

    override fun onSurfaceCreated(widthPx: Int, heightPx: Int) {
        glRenderer.onSurfaceCreatedInternal(widthPx, heightPx)
    }

    override fun onSurfaceChanged(widthPx: Int, heightPx: Int) {
        glRenderer.onSurfaceChangedInternal(widthPx, heightPx)
    }

    override fun onDrawFrame() {
        glRenderer.onDrawFrameInternal()
    }

    override fun onSurfaceDestroyed() {
        glRenderer.onSurfaceDestroyedInternal()
    }

    override fun onTouchInput(normalizedX: Float, normalizedY: Float, isPressed: Boolean) {
        glRenderer.setTouch(normalizedX, normalizedY, isPressed)
    }

    override suspend fun setEnabled(enabled: Boolean) {
        glRenderer.enabled = enabled
        if (!enabled) {
            spectrumAnalyzer.reset()
        }
        _visualizerState.update {
            it.copy(
                enabled = enabled,
                currentBassLevel = if (enabled) it.currentBassLevel else 0f,
                currentMidLevel = if (enabled) it.currentMidLevel else 0f,
                currentTrebleLevel = if (enabled) it.currentTrebleLevel else 0f,
                currentRmsLevel = if (enabled) it.currentRmsLevel else 0f
            )
        }
    }

    override suspend fun setFullScreen(fullScreen: Boolean) {
        _visualizerState.update { it.copy(isFullScreen = fullScreen) }
    }

    override suspend fun loadPreset(preset: MilkDropPresetInfo) {
        _visualizerState.update { it.copy(activePreset = preset) }
    }

    override suspend fun loadParsedPreset(preset: MilkDropPresetInfo, parsed: ParsedMilkDropPreset) {
        glRenderer.setPreset(parsed)
        _visualizerState.update { it.copy(activePreset = preset) }
    }

    override suspend fun setPresetCatalog(presets: List<MilkDropPresetInfo>) {
        _visualizerState.update { current ->
            val updatedActive = current.activePreset?.let { active ->
                presets.find { it.id == active.id } ?: active
            }
            current.copy(
                availablePresets = presets,
                activePreset = updatedActive
            )
        }
    }

    override suspend fun updateSensitivity(audioSensitivity: Float, beatSensitivity: Float) {
        val clampedAudio = audioSensitivity.coerceIn(0.2f, 2.5f)
        val clampedBeat = beatSensitivity.coerceIn(0.2f, 2.5f)
        glRenderer.audioSensitivity = clampedAudio
        glRenderer.beatSensitivity = clampedBeat
        _visualizerState.update {
            it.copy(
                audioSensitivity = clampedAudio,
                beatDetectionSensitivity = clampedBeat
            )
        }
    }

    override suspend fun updateBrightness(brightness: Float) {
        val clamped = brightness.coerceIn(0.4f, 1.6f)
        glRenderer.brightness = clamped
        _visualizerState.update { it.copy(brightness = clamped) }
    }

    override suspend fun updateTargetFps(fps: Int) {
        val clamped = fps.coerceIn(30, 120)
        glRenderer.targetFps = clamped
        _visualizerState.update { it.copy(targetFps = clamped) }
    }

    override suspend fun updateQuality(quality: VisualizerQuality) {
        glRenderer.quality = quality
        _visualizerState.update { it.copy(quality = quality) }
    }

    override suspend fun updateTransitionDuration(durationSec: Float) {
        val clamped = durationSec.coerceIn(0f, 8f)
        glRenderer.transitionDurationSec = clamped
        _visualizerState.update { it.copy(transitionDurationSec = clamped) }
    }

    override suspend fun updateAutoSwitch(enabled: Boolean, intervalSec: Int) {
        val clampedInterval = intervalSec.coerceIn(5, 120)
        _visualizerState.update {
            it.copy(
                autoSwitchEnabled = enabled,
                autoSwitchIntervalSec = clampedInterval
            )
        }
    }

    override suspend fun reportImportSummary(summary: MilkDropImportSummary?) {
        _visualizerState.update { it.copy(lastImportSummary = summary) }
    }

    override suspend fun restoreVisualizerSettings(
        enabled: Boolean,
        targetFps: Int,
        quality: VisualizerQuality,
        brightness: Float,
        audioSensitivity: Float,
        beatSensitivity: Float,
        transitionDurationSec: Float,
        autoSwitchEnabled: Boolean,
        autoSwitchIntervalSec: Int
    ) {
        val fps = targetFps.coerceIn(30, 120)
        val bright = brightness.coerceIn(0.4f, 1.6f)
        val audio = audioSensitivity.coerceIn(0.2f, 2.5f)
        val beat = beatSensitivity.coerceIn(0.2f, 2.5f)
        val trans = transitionDurationSec.coerceIn(0f, 8f)
        val interval = autoSwitchIntervalSec.coerceIn(5, 120)

        glRenderer.enabled = enabled
        glRenderer.targetFps = fps
        glRenderer.quality = quality
        glRenderer.brightness = bright
        glRenderer.audioSensitivity = audio
        glRenderer.beatSensitivity = beat
        glRenderer.transitionDurationSec = trans

        _visualizerState.update {
            it.copy(
                enabled = enabled,
                targetFps = fps,
                quality = quality,
                brightness = bright,
                audioSensitivity = audio,
                beatDetectionSensitivity = beat,
                transitionDurationSec = trans,
                autoSwitchEnabled = autoSwitchEnabled,
                autoSwitchIntervalSec = interval
            )
        }
    }
}
