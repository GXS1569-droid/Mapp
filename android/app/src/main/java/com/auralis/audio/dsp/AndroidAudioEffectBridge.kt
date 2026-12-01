package com.auralis.audio.dsp

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import kotlin.math.roundToInt

/**
 * Optional Android AudioEffect session bridge for system-level session processing.
 * Note: Full arbitrary parametric Q/filter-type biquads, M/S stereo matrix, crossfeed,
 * and Schroeder algorithmic reverb are processed directly in PCM by
 * [AuralisEqAudioProcessor] and [AuralisEffectsAudioProcessor].
 * When an audioSessionId is attached, [AndroidAudioEffectBridge] also synchronizes
 * Graphic EQ, input gain, broadband MBC compressor, and brickwall limiter to Android's
 * [DynamicsProcessing] (API 28+) or [Equalizer] (API 26-27).
 */
class AndroidAudioEffectBridge {

    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var attachedSessionId: Int = 0

    val isAttached: Boolean
        get() = attachedSessionId != 0 && (dynamicsProcessing != null || legacyEqualizer != null)

    fun attach(
        audioSessionId: Int,
        eqState: EqualizerState,
        fxState: AudioEffectsState = AudioEffectsState()
    ) {
        release()
        if (audioSessionId == 0) return
        attachedSessionId = audioSessionId

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val bandCount = eqState.graphicBands.size.coerceAtLeast(10)
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true,
                    bandCount,
                    true,
                    1,
                    false,
                    0,
                    true
                ).build()
                dynamicsProcessing = DynamicsProcessing(0, audioSessionId, config).apply {
                    enabled = eqState.enabled || fxState.effectsMasterEnabled
                }
            } else {
                legacyEqualizer = Equalizer(0, audioSessionId).apply {
                    enabled = eqState.enabled
                }
            }
            applyState(eqState, fxState)
        }.onFailure {
            release()
        }
    }

    fun applyState(eqState: EqualizerState, fxState: AudioEffectsState = AudioEffectsState()) {
        if (!isAttached) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dp = dynamicsProcessing ?: return
            runCatching {
                val masterActive = eqState.enabled || fxState.effectsMasterEnabled
                dp.enabled = masterActive
                val combinedInputGain = eqState.preampDb + if (fxState.effectsMasterEnabled) {
                    fxState.preampDb + fxState.outputGainDb
                } else {
                    0f
                }
                dp.setInputGainAllChannelsTo(combinedInputGain.coerceIn(-24f, 24f))

                if (eqState.topology == EqualizerTopology.GRAPHIC) {
                    eqState.graphicBands.forEachIndexed { idx, band ->
                        val eqBand = DynamicsProcessing.EqBand(
                            eqState.enabled && band.enabled,
                            band.centerFrequencyHz,
                            band.gainDb + eqState.bassDb * if (band.centerFrequencyHz <= 125f) 0.5f else 0f
                        )
                        dp.setPreEqBandAllChannelsTo(idx, eqBand)
                    }
                }

                // Broadband MBC Compressor sync (API 28+)
                val compActive = fxState.effectsMasterEnabled && fxState.compressorEnabled
                val mbcBand = DynamicsProcessing.MbcBand(
                    compActive,
                    20000f,
                    fxState.compressorAttackMs,
                    fxState.compressorReleaseMs,
                    fxState.compressorRatio,
                    fxState.compressorThresholdDb,
                    fxState.compressorKneeDb,
                    -60f,
                    1.0f,
                    0f,
                    fxState.compressorMakeupGainDb
                )
                dp.setMbcBandAllChannelsTo(0, mbcBand)

                // Limiter sync (API 28+)
                val limiterActive = fxState.effectsMasterEnabled && fxState.limiterEnabled
                val limiter = DynamicsProcessing.Limiter(
                    true,
                    limiterActive,
                    if (fxState.compressorStereoLinked) 0 else 1,
                    fxState.limiterReleaseMs.coerceAtMost(10f),
                    fxState.limiterReleaseMs,
                    10.0f,
                    fxState.limiterCeilingDb,
                    0f
                )
                dp.setLimiterAllChannelsTo(limiter)
            }
        } else {
            val eq = legacyEqualizer ?: return
            runCatching {
                eq.enabled = eqState.enabled
                val numBands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                for (bandIdx in 0 until numBands) {
                    val centerHz = eq.getCenterFreq(bandIdx.toShort()) / 1000f
                    val nearest = eqState.graphicBands.minByOrNull {
                        kotlin.math.abs(it.centerFrequencyHz - centerHz)
                    }
                    val nearestGain = if (nearest != null && nearest.enabled) nearest.gainDb else 0f
                    val gainMb = (nearestGain * 100f).roundToInt()
                        .coerceIn(minMb, maxMb)
                    eq.setBandLevel(bandIdx.toShort(), gainMb.toShort())
                }
            }
        }
    }

    fun applyEffectsState(fxState: AudioEffectsState, eqState: EqualizerState) {
        applyState(eqState, fxState)
    }

    fun release() {
        runCatching { dynamicsProcessing?.release() }
        runCatching { legacyEqualizer?.release() }
        dynamicsProcessing = null
        legacyEqualizer = null
        attachedSessionId = 0
    }
}
