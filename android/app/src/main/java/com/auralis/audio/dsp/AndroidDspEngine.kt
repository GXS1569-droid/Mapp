package com.auralis.audio.dsp

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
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
 * and [AuralisVisualizerTapAudioProcessor] (non-blocking post-DSP PCM tap for visualizers).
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
@OptIn(UnstableApi::class)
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

    companion object {
        private const val TAG = "AndroidDspEngine"

        private fun safeLogW(msg: String, tr: Throwable? = null) {
            runCatching { Log.w(TAG, msg, tr) }
        }

        private fun safeLogE(msg: String, tr: Throwable? = null) {
            runCatching { Log.e(TAG, msg, tr) }
        }
    }

    private val stateLock = Any()

    override val isNativeDspAttached: Boolean
        get() = usePcmProcessors || audioEffectBridge.isAttached

    private val _equalizerState = MutableStateFlow(EqualizerState(isDspEngineActive = usePcmProcessors))
    override val equalizerState: StateFlow<EqualizerState> = _equalizerState.asStateFlow()

    private val _effectsState = MutableStateFlow(AudioEffectsState(isDspEngineActive = usePcmProcessors))
    override val effectsState: StateFlow<AudioEffectsState> = _effectsState.asStateFlow()

    init {
        eqAudioProcessor.updateState(_equalizerState.value)
        effectsAudioProcessor.updateState(_effectsState.value)
    }

    override suspend fun attachToAudioSession(audioSessionId: Int) {
        synchronized(stateLock) {
            if (usePcmProcessors) {
                // Ensure system AudioEffect bridge is released so zero duplicate EQ/FX processing occurs.
                runCatching { audioEffectBridge.release() }
                    .onFailure { safeLogW("Failed to release AndroidAudioEffectBridge", it) }
                eqAudioProcessor.updateState(_equalizerState.value)
                effectsAudioProcessor.updateState(_effectsState.value)
                _equalizerState.update { it.copy(isDspEngineActive = true) }
                _effectsState.update { it.copy(isDspEngineActive = true) }
                return
            }
            runCatching {
                audioEffectBridge.attach(
                    audioSessionId = audioSessionId,
                    eqState = _equalizerState.value,
                    fxState = _effectsState.value
                )
            }.onFailure { err ->
                safeLogE("Failed to attach AndroidAudioEffectBridge to session $audioSessionId", err)
            }
            val attached = audioEffectBridge.isAttached
            _equalizerState.update { it.copy(isDspEngineActive = attached) }
            _effectsState.update { it.copy(isDspEngineActive = attached) }
        }
    }

    override suspend fun detach() {
        synchronized(stateLock) {
            runCatching { audioEffectBridge.release() }
            runCatching { eqAudioProcessor.flush() }
            runCatching { effectsAudioProcessor.flush() }
            runCatching { visualizerTapAudioProcessor.flush() }
            _equalizerState.update { it.copy(isDspEngineActive = usePcmProcessors) }
            _effectsState.update { it.copy(isDspEngineActive = usePcmProcessors) }
        }
    }

    override fun applyReplayGainDb(gainDb: Float) {
        eqAudioProcessor.setReplayGainDb(gainDb)
    }

    override suspend fun restoreEqualizerState(state: EqualizerState) {
        synchronized(stateLock) {
            val synced = state.copy(isDspEngineActive = isNativeDspAttached)
            _equalizerState.value = synced
            eqAudioProcessor.updateState(synced)
            if (!usePcmProcessors) {
                audioEffectBridge.applyState(synced, _effectsState.value)
            }
        }
    }

    override suspend fun restoreEffectsState(state: AudioEffectsState) {
        synchronized(stateLock) {
            val synced = state.copy(isDspEngineActive = isNativeDspAttached)
            _effectsState.value = synced
            effectsAudioProcessor.updateState(synced)
            if (!usePcmProcessors) {
                audioEffectBridge.applyEffectsState(synced, _equalizerState.value)
            }
        }
    }

    override suspend fun updateEqualizer(transform: (EqualizerState) -> EqualizerState) {
        synchronized(stateLock) {
            val next = transform(_equalizerState.value).copy(isDspEngineActive = isNativeDspAttached)
            _equalizerState.value = next
            eqAudioProcessor.updateState(next)
            if (!usePcmProcessors) {
                audioEffectBridge.applyState(next, _effectsState.value)
            }
        }
    }

    override suspend fun updateEffects(transform: (AudioEffectsState) -> AudioEffectsState) {
        synchronized(stateLock) {
            val next = transform(_effectsState.value).copy(isDspEngineActive = isNativeDspAttached)
            _effectsState.value = next
            effectsAudioProcessor.updateState(next)
            if (!usePcmProcessors) {
                audioEffectBridge.applyEffectsState(next, _equalizerState.value)
            }
        }
    }

    override suspend fun resetEqualizer() {
        synchronized(stateLock) {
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
    }

    override suspend fun resetEffects() {
        synchronized(stateLock) {
            val reset = AudioEffectsState(isDspEngineActive = isNativeDspAttached)
            _effectsState.value = reset
            effectsAudioProcessor.updateState(reset)
            if (!usePcmProcessors) {
                audioEffectBridge.applyEffectsState(reset, _equalizerState.value)
            }
        }
    }
}
