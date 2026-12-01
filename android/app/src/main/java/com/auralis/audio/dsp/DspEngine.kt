package com.auralis.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.visualization.AuralisVisualizerTapAudioProcessor
import kotlinx.coroutines.flow.StateFlow

/**
 * Decoupled DSP engine interface independent of Compose UI and ControlMode.
 * Manages real-time Media3 [AuralisEqAudioProcessor] + [AuralisEffectsAudioProcessor] +
 * [AuralisVisualizerTapAudioProcessor] and Android audio session [AndroidAudioEffectBridge] sync.
 */
@OptIn(UnstableApi::class)
interface DspEngine {
    val equalizerState: StateFlow<EqualizerState>
    val effectsState: StateFlow<AudioEffectsState>
    val eqAudioProcessor: AuralisEqAudioProcessor
    val effectsAudioProcessor: AuralisEffectsAudioProcessor
    val visualizerTapAudioProcessor: AuralisVisualizerTapAudioProcessor
    val isNativeDspAttached: Boolean

    fun getAudioProcessors(): List<AudioProcessor> =
        listOf(eqAudioProcessor, effectsAudioProcessor, visualizerTapAudioProcessor)

    suspend fun attachToAudioSession(audioSessionId: Int)
    suspend fun detach()

    fun applyReplayGainDb(gainDb: Float) = Unit

    suspend fun restoreEqualizerState(state: EqualizerState)
    suspend fun restoreEffectsState(state: AudioEffectsState)
    suspend fun updateEqualizer(transform: (EqualizerState) -> EqualizerState)
    suspend fun updateEffects(transform: (AudioEffectsState) -> AudioEffectsState)
    suspend fun resetEqualizer()
    suspend fun resetEffects()
}
