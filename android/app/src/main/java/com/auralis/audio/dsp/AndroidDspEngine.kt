package com.auralis.audio.dsp

import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.visualization.AudioSpectrumSink
import com.auralis.audio.visualization.AuralisVisualizerTapAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Production DSP coordinator backed by [AuralisEqAudioProcessor] (64-bit RBJ biquad
 * Media3 AudioProcessor), [AuralisEffectsAudioProcessor] (real-time PCM effects chain),
 * and [AuralisVisualizerTapAudioProcessor] (non-blocking post-DSP PCM tap for MilkDrop).
 *
 * Processing order:
 * 1. [AuralisEqAudioProcessor]: ReplayGain + EQ Preamp + Bass/Treble + Graphic or Parametric EQ
 * 2. [AuralisEffectsAudioProcessor]: FX Preamp -> Bass/Treble Shelves -> Stereo/Crossfeed Matrix ->
 *    Compressor -> Schroeder Reverb -> Brickwall Limiter -> Output Gain
 * 3. [AuralisVisualizerTapAudioProcessor]: Post-DSP FFT/Waveform snapshot (zero audio mutation)
 *
 * [AndroidAudioEffectBridge] is intentionally bypassed when [usePcmProcessors] is true so
 * Android system DynamicsProcessing / Equalizer never applies duplicate EQ, gain, or limiting.
 */
class AndroidDspEngine(
    spectrumSink: AudioSpectrumSink = object : AudioSpectrumSink {
        override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) = Unit
        override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) = Unit
    },
    override val eqAudioProcessor: AuralisEqAudioProcessor = AuralisEqAudioProcessor(),
    override val effectsAudioProcessor: AuralisEffectsAudioProcessor = AuralisEffectsAudioProcessor(),
    override val visualizerTapAudioProcessor: AuralisVisualizerTapAudioProcessor =
        AuralisVisualizerTapAudioProcessor(spectrumSink),
    private val audioEffectBridge: AndroidAudioEffectBridge = AndroidAudioEffectBridge(),
    private val usePcmProcessors: Boolean = true
) : DspEngine {

    override val isNativeDspAttached: Boolean
        get() = usePcmProcessors || audioEffectBridge.isAttached

    private val _equalizerState = MutableStateFlow(EqualizerState(isDspEngineActive = usePcmProcessors))
    override val equalizerState: StateFlow<EqualizerState> = _equalizerState.asStateFlow()

    private val _effectsState = MutableStateFlow(AudioEffectsState(isDspEngineActive = usePcmProcessors))
    override val effectsState: StateFlow<AudioEffectsState> = _effectsState.asStateFlow()

    override suspend fun attachToAudioSession(audioSessionId: Int) {
        if (usePcmProcessors) {
            // Ensure system AudioEffect bridge is released so zero duplicate EQ/FX processing occurs.
            audioEffectBridge.release()
            _equalizerState.update { it.copy(isDspEngineActive = true) }
            _effectsState.update { it.copy(isDspEngineActive = true) }
            return
        }
        audioEffectBridge.attach(
            audioSessionId = audioSessionId,
            eqState = _equalizerState.value,
            fxState = _effectsState.value
        )
        val attached = audioEffectBridge.isAttached
        _equalizerState.update { it.copy(isDspEngineActive = attached) }
        _effectsState.update { it.copy(isDspEngineActive = attached) }
    }

    override suspend fun detach() {
        audioEffectBridge.release()
        _equalizerState.update { it.copy(isDspEngineActive = usePcmProcessors) }
        _effectsState.update { it.copy(isDspEngineActive = usePcmProcessors) }
    }

    override fun applyReplayGainDb(gainDb: Float) {
        eqAudioProcessor.setReplayGainDb(gainDb)
    }

    override suspend fun restoreEqualizerState(state: EqualizerState) {
        val synced = state.copy(isDspEngineActive = isNativeDspAttached)
        _equalizerState.value = synced
        eqAudioProcessor.updateState(synced)
        if (!usePcmProcessors) {
            audioEffectBridge.applyState(synced, _effectsState.value)
        }
    }

    override suspend fun restoreEffectsState(state: AudioEffectsState) {
        val synced = state.copy(isDspEngineActive = isNativeDspAttached)
        _effectsState.value = synced
        effectsAudioProcessor.updateState(synced)
        if (!usePcmProcessors) {
            audioEffectBridge.applyEffectsState(synced, _equalizerState.value)
        }
    }

    override suspend fun updateEqualizer(transform: (EqualizerState) -> EqualizerState) {
        _equalizerState.update { current ->
            val next = transform(current).copy(isDspEngineActive = isNativeDspAttached)
            eqAudioProcessor.updateState(next)
            if (!usePcmProcessors) {
                audioEffectBridge.applyState(next, _effectsState.value)
            }
            next
        }
    }

    override suspend fun updateEffects(transform: (AudioEffectsState) -> AudioEffectsState) {
        _effectsState.update { current ->
            val next = transform(current).copy(isDspEngineActive = isNativeDspAttached)
            effectsAudioProcessor.updateState(next)
            if (!usePcmProcessors) {
                audioEffectBridge.applyEffectsState(next, _equalizerState.value)
            }
            next
        }
    }

    override suspend fun resetEqualizer() {
        val current = _equalizerState.value
        val reset = EqualizerState(
            enabled = current.enabled,
            topology = current.topology,
            preampDb = 0f,
            bassDb = 0f,
            trebleDb = 0f,
            gainRangeDb = current.gainRangeDb,
            stereoLinkEnabled = current.stereoLinkEnabled,
            graphicBands = EqualizerState.defaultTenBandGraphicEq(),
            parametricBands = EqualizerState.defaultParametricEq(),
            selectedParametricBandId = "peq_1",
            activePresetId = null,
            isDspEngineActive = isNativeDspAttached
        )
        _equalizerState.value = reset
        eqAudioProcessor.updateState(reset)
        if (!usePcmProcessors) {
            audioEffectBridge.applyState(reset, _effectsState.value)
        }
    }

    override suspend fun resetEffects() {
        val reset = AudioEffectsState(isDspEngineActive = isNativeDspAttached)
        _effectsState.value = reset
        effectsAudioProcessor.updateState(reset)
        if (!usePcmProcessors) {
            audioEffectBridge.applyEffectsState(reset, _equalizerState.value)
        }
    }
}
