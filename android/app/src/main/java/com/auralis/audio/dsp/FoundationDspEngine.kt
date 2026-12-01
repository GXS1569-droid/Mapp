package com.auralis.audio.dsp

import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.EqualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Milestone 1 unified DSP state container.
 * Ensures Basic, Advanced, and Expert UI modes share the exact same underlying
 * Equalizer and Effects parameters without resetting state on mode switches.
 * Native PCM / biquad DSP processing is not yet attached in Milestone 1.
 */
class FoundationDspEngine : DspEngine {
    override val isNativeDspAttached: Boolean = false

    private val _equalizerState = MutableStateFlow(
        EqualizerState(isDspEngineActive = false)
    )
    override val equalizerState: StateFlow<EqualizerState> = _equalizerState.asStateFlow()

    private val _effectsState = MutableStateFlow(
        AudioEffectsState(isDspEngineActive = false)
    )
    override val effectsState: StateFlow<AudioEffectsState> = _effectsState.asStateFlow()

    override suspend fun attachToAudioSession(audioSessionId: Int) {
        // Milestone 2: Attach Oboe / native C++ AudioProcessor or Android AudioEffect here.
    }

    override suspend fun detach() {
        // Milestone 2: Release native DSP resources cleanly.
    }

    override suspend fun updateEqualizer(transform: (EqualizerState) -> EqualizerState) {
        _equalizerState.update { current ->
            transform(current).copy(isDspEngineActive = false)
        }
    }

    override suspend fun updateEffects(transform: (AudioEffectsState) -> AudioEffectsState) {
        _effectsState.update { current ->
            transform(current).copy(isDspEngineActive = false)
        }
    }

    override suspend fun resetEqualizer() {
        _equalizerState.value = EqualizerState(isDspEngineActive = false)
    }

    override suspend fun resetEffects() {
        _effectsState.value = AudioEffectsState(isDspEngineActive = false)
    }
}
