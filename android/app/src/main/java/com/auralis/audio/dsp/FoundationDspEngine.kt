package com.auralis.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import com.auralis.audio.visualization.AudioSpectrumSink
import com.auralis.audio.visualization.AuralisVisualizerTapAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Unified DSP engine coordinator implementing [DspEngine] with real-time Media3
 * [AuralisEqAudioProcessor], [AuralisEffectsAudioProcessor], and
 * [AuralisVisualizerTapAudioProcessor], plus optional [AndroidAudioEffectBridge] sync.
 *
 * Preserves shared Equalizer and Effects parameters across Basic, Advanced, and Expert
 * control modes as well as Graphic and Parametric EQ topologies.
 */
@OptIn(UnstableApi::class)
class FoundationDspEngine(
    val spectrumAnalyzer: AudioSpectrumAnalyzer = AudioSpectrumAnalyzer(),
    spectrumSink: AudioSpectrumSink = AnalyzerSpectrumSink(spectrumAnalyzer),
    override val eqAudioProcessor: AuralisEqAudioProcessor = AuralisEqAudioProcessor(),
    override val effectsAudioProcessor: AuralisEffectsAudioProcessor = AuralisEffectsAudioProcessor(),
    override val visualizerTapAudioProcessor: AuralisVisualizerTapAudioProcessor =
        AuralisVisualizerTapAudioProcessor(spectrumSink),
    private val audioEffectBridge: AndroidAudioEffectBridge = AndroidAudioEffectBridge(),
    private val usePcmProcessors: Boolean = true
) : DspEngine {

    private class AnalyzerSpectrumSink(
        private val analyzer: AudioSpectrumAnalyzer
    ) : AudioSpectrumSink {
        override fun submitPcmFrames(
            interleavedSamples: ShortArray,
            sampleRateHz: Int,
            channelCount: Int
        ) {
            analyzer.submitShortPcm(
                interleaved = interleavedSamples,
                length = interleavedSamples.size,
                sampleRateHz = sampleRateHz,
                channelCount = channelCount
            )
        }

        override fun submitPcmFrames(
            interleavedSamples: ShortArray,
            length: Int,
            sampleRateHz: Int,
            channelCount: Int
        ) {
            analyzer.submitShortPcm(
                interleaved = interleavedSamples,
                length = length.coerceAtMost(interleavedSamples.size),
                sampleRateHz = sampleRateHz,
                channelCount = channelCount
            )
        }

        override fun submitPcmFloatFrames(
            interleavedSamples: FloatArray,
            sampleRateHz: Int,
            channelCount: Int
        ) {
            analyzer.submitFloatPcm(
                interleaved = interleavedSamples,
                length = interleavedSamples.size,
                sampleRateHz = sampleRateHz,
                channelCount = channelCount
            )
        }

        override fun submitPcmFloatFrames(
            interleavedSamples: FloatArray,
            length: Int,
            sampleRateHz: Int,
            channelCount: Int
        ) {
            analyzer.submitFloatPcm(
                interleaved = interleavedSamples,
                length = length.coerceAtMost(interleavedSamples.size),
                sampleRateHz = sampleRateHz,
                channelCount = channelCount
            )
        }
    }

    private val stateLock = Any()

    override val isNativeDspAttached: Boolean
        get() = usePcmProcessors || audioEffectBridge.isAttached

    private val _equalizerState = MutableStateFlow(
        EqualizerState(isDspEngineActive = usePcmProcessors)
    )
    override val equalizerState: StateFlow<EqualizerState> = _equalizerState.asStateFlow()

    private val _effectsState = MutableStateFlow(
        AudioEffectsState(isDspEngineActive = usePcmProcessors)
    )
    override val effectsState: StateFlow<AudioEffectsState> = _effectsState.asStateFlow()

    init {
        eqAudioProcessor.updateState(_equalizerState.value)
        effectsAudioProcessor.updateState(_effectsState.value)
    }

    override suspend fun attachToAudioSession(audioSessionId: Int) {
        synchronized(stateLock) {
            if (usePcmProcessors) {
                audioEffectBridge.release()
                eqAudioProcessor.updateState(_equalizerState.value)
                effectsAudioProcessor.updateState(_effectsState.value)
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
    }

    override suspend fun detach() {
        synchronized(stateLock) {
            audioEffectBridge.release()
            eqAudioProcessor.flush()
            effectsAudioProcessor.flush()
            visualizerTapAudioProcessor.flush()
            spectrumAnalyzer.reset()
            _equalizerState.update { it.copy(isDspEngineActive = usePcmProcessors) }
            _effectsState.update { it.copy(isDspEngineActive = usePcmProcessors) }
        }
    }

    override fun applyReplayGainDb(gainDb: Float) {
        eqAudioProcessor.setReplayGainDb(gainDb)
    }

    override suspend fun restoreEqualizerState(state: EqualizerState) {
        synchronized(stateLock) {
            val restored = state.copy(isDspEngineActive = isNativeDspAttached)
            _equalizerState.value = restored
            eqAudioProcessor.updateState(restored)
            if (!usePcmProcessors) {
                audioEffectBridge.applyState(restored, _effectsState.value)
            }
        }
    }

    override suspend fun restoreEffectsState(state: AudioEffectsState) {
        synchronized(stateLock) {
            val restored = state.copy(isDspEngineActive = isNativeDspAttached)
            _effectsState.value = restored
            effectsAudioProcessor.updateState(restored)
            if (!usePcmProcessors) {
                audioEffectBridge.applyEffectsState(restored, _equalizerState.value)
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

