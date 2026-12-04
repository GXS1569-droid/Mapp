package com.auralis.audio.visualization.visualizations

import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.engine.BaseAuralisVisualization
import com.auralis.audio.visualization.engine.TouchState
import com.auralis.audio.visualization.engine.VisualizationRegistry
import com.auralis.audio.visualization.gl.GlRenderToolkit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class VisualizationSimulationStabilityTest {

    private class ProbeBaseVisualization(
        descriptor: VisualizationDescriptor
    ) : BaseAuralisVisualization(descriptor) {
        fun currentPresence(): Float = touchPresence
        fun currentTouchUvY(): Float = touchUvY
        fun currentTouchNdcY(): Float = touchNdcY
        fun sampleFocus(audio: AuralisAudioAnalysisSnapshot, config: VisualizationConfig): Float =
            focusedEnergy(audio, config)

        override fun render(
            toolkit: GlRenderToolkit,
            audio: AuralisAudioAnalysisSnapshot,
            config: VisualizationConfig,
            globalBrightness: Float
        ) = Unit
    }

    private fun testAudio(beat: Boolean = false): AuralisAudioAnalysisSnapshot {
        return AuralisAudioAnalysisSnapshot().apply {
            subBass = 0.25f
            bass = 0.90f
            lowMid = 0.55f
            mid = 0.45f
            highMid = 0.30f
            treble = 0.15f
            isBeat = beat
            beatPulse = if (beat) 0.9f else 0.1f
            isAudioActive = true
            for (i in logBands.indices) {
                logBands[i] = 0.4f + (i % 7) * 0.05f
            }
            for (i in waveformMono.indices) {
                waveformMono[i] = ((i % 16) / 16f) - 0.5f
            }
        }
    }

    @Test
    fun baseVisualizationTouchUsesGlYFlipAndTimeConsistentAttackDecayAndPauseReset() {
        val desc = VisualizationRegistry.findDescriptor("spec_classic_bars")!!
        val probe = ProbeBaseVisualization(desc)
        val cfg = VisualizationConfig()

        // View top (normalizedY = 0.15) maps to OpenGL bottom-up UV (0.85) and NDC (+0.70)
        probe.update(dtSec = 1f / 60f, totalTimeSec = 0.016f, config = cfg, touch = TouchState(0.5f, 0.15f, isPressed = true))
        assertEquals(0.85f, probe.currentTouchUvY(), 1e-4f)
        assertEquals(0.70f, probe.currentTouchNdcY(), 1e-4f)
        assertTrue(probe.currentPresence() > 0f)

        // Compare release decay over 0.25s at 30 FPS vs 120 FPS
        val probe30 = ProbeBaseVisualization(desc)
        val probe120 = ProbeBaseVisualization(desc)
        probe30.update(1f / 30f, 0.03f, cfg, TouchState(0.5f, 0.5f, true))
        probe120.update(1f / 120f, 0.01f, cfg, TouchState(0.5f, 0.5f, true))
        repeat(6) { probe30.update(1f / 30f, 0.2f, cfg, TouchState(0.5f, 0.5f, true)) }
        repeat(24) { probe120.update(1f / 120f, 0.2f, cfg, TouchState(0.5f, 0.5f, true)) }
        assertTrue(probe30.currentPresence() > 0.95f && probe120.currentPresence() > 0.95f)

        repeat(8) { probe30.update(1f / 30f, 0.5f, cfg, TouchState(0.5f, 0.5f, false)) }
        repeat(32) { probe120.update(1f / 120f, 0.5f, cfg, TouchState(0.5f, 0.5f, false)) }
        assertTrue(
            "Touch decay should closely match across 30/120 FPS (${probe30.currentPresence()} vs ${probe120.currentPresence()})",
            abs(probe30.currentPresence() - probe120.currentPresence()) < 0.03f
        )

        probe30.pause()
        assertEquals(0f, probe30.currentPresence(), 1e-5f)
    }

    @Test
    fun baseVisualizationFocusedEnergySmoothlyInterpolatesSixFrequencyBands() {
        val desc = VisualizationRegistry.findDescriptor("geom_expanding_beat")!!
        val probe = ProbeBaseVisualization(desc)
        val audio = AuralisAudioAnalysisSnapshot().apply {
            subBass = 0.20f
            bass = 1.00f
            lowMid = 0.60f
            mid = 0.40f
            highMid = 0.30f
            treble = 0.10f
        }
        assertEquals(0.20f, probe.sampleFocus(audio, VisualizationConfig(frequencyFocus = 0.00f, sensitivity = 1.0f)), 1e-4f)
        assertEquals(1.00f, probe.sampleFocus(audio, VisualizationConfig(frequencyFocus = 0.20f, sensitivity = 1.0f)), 1e-4f)
        assertEquals(0.60f, probe.sampleFocus(audio, VisualizationConfig(frequencyFocus = 0.40f, sensitivity = 1.0f)), 1e-4f)
        assertEquals(0.40f, probe.sampleFocus(audio, VisualizationConfig(frequencyFocus = 0.60f, sensitivity = 1.0f)), 1e-4f)
        assertEquals(0.30f, probe.sampleFocus(audio, VisualizationConfig(frequencyFocus = 0.80f, sensitivity = 1.0f)), 1e-4f)
        assertEquals(0.10f, probe.sampleFocus(audio, VisualizationConfig(frequencyFocus = 1.00f, sensitivity = 1.0f)), 1e-4f)
    }

    @Test
    fun historyAndPhysicsVisualizationsAdvanceConsistentlyAcross30And120Fps() {
        val cfg = VisualizationConfig(speed = 1.0f, particleCount = 1.0f, density = 1.0f)
        val activeAudio = testAudio(beat = false)
        val beatAudio = testAudio(beat = true)

        // 1. FilledSpectrumLandscape history advance over 0.5 seconds
        val specDesc = VisualizationRegistry.findDescriptor("spec_filled_landscape")!!
        val spec30 = FilledSpectrumLandscapeVisualization(specDesc)
        val spec120 = FilledSpectrumLandscapeVisualization(specDesc)
        repeat(15) { spec30.stepHistory(1f / 30f, activeAudio, cfg) }
        repeat(60) { spec120.stepHistory(1f / 120f, activeAudio, cfg) }
        assertEquals(spec30.history[9][12], spec120.history[9][12], 0.01f)

        // 2. LayeredWaveform history advance over 0.5 seconds
        val waveDesc = VisualizationRegistry.findDescriptor("wave_layered")!!
        val wave30 = LayeredWaveformVisualization(waveDesc)
        val wave120 = LayeredWaveformVisualization(waveDesc)
        repeat(15) { wave30.stepHistory(1f / 30f, activeAudio, cfg) }
        repeat(60) { wave120.stepHistory(1f / 120f, activeAudio, cfg) }
        assertEquals(wave30.ring[7][24], wave120.ring[7][24], 0.01f)

        // 3. MatrixAudioField column drop speed over 0.5 seconds
        val matDesc = VisualizationRegistry.findDescriptor("retro_matrix_field")!!
        val mat30 = MatrixAudioFieldVisualization(matDesc)
        val mat120 = MatrixAudioFieldVisualization(matDesc)
        repeat(15) { mat30.stepMatrix(32, 1f / 30f, activeAudio, cfg) }
        repeat(60) { mat120.stepMatrix(32, 1f / 120f, activeAudio, cfg) }
        assertTrue(
            "Matrix headY should stay frame-rate independent (${mat30.headY[0]} vs ${mat120.headY[0]})",
            abs(mat30.headY[0] - mat120.headY[0]) < 0.02f
        )

        // 4. ExpandingBeatRings radius & alpha decay over 0.5 seconds
        val ringDesc = VisualizationRegistry.findDescriptor("geom_expanding_beat")!!
        val ring30 = ExpandingBeatRingsVisualization(ringDesc)
        val ring120 = ExpandingBeatRingsVisualization(ringDesc)
        ring30.stepRings(1f / 30f, beatAudio, cfg)
        ring120.stepRings(1f / 120f, beatAudio, cfg)
        repeat(14) { ring30.stepRings(1f / 30f, activeAudio, cfg) }
        repeat(59) { ring120.stepRings(1f / 120f, activeAudio, cfg) }
        assertTrue(
            "Ring expansion radius should match across FPS (${ring30.radii[0]} vs ${ring120.radii[0]})",
            abs(ring30.radii[0] - ring120.radii[0]) < 0.04f
        )
        assertTrue(
            "Ring alpha decay should match across FPS (${ring30.alphaPool[0]} vs ${ring120.alphaPool[0]})",
            abs(ring30.alphaPool[0] - ring120.alphaPool[0]) < 0.04f
        )

        // 5. BeatParticleBursts exponential drag & lifetime across 30 vs 120 FPS
        val burstDesc = VisualizationRegistry.findDescriptor("part_beat_bursts")!!
        val burst30 = BeatParticleBurstsVisualization(burstDesc)
        val burst120 = BeatParticleBurstsVisualization(burstDesc)
        burst30.stepBursts(1f / 30f, beatAudio, cfg, aspect = 1.6f)
        burst120.stepBursts(1f / 120f, beatAudio, cfg, aspect = 1.6f)
        repeat(14) { burst30.stepBursts(1f / 30f, activeAudio, cfg, aspect = 1.6f) }
        repeat(59) { burst120.stepBursts(1f / 120f, activeAudio, cfg, aspect = 1.6f) }
        assertTrue(
            "Particle life should decay frame-rate independently (${burst30.life[0]} vs ${burst120.life[0]})",
            abs(burst30.life[0] - burst120.life[0]) < 0.04f
        )
        assertTrue(
            "Particle velocity drag should be frame-rate independent (${burst30.vx[0]} vs ${burst120.vx[0]})",
            abs(burst30.vx[0] - burst120.vx[0]) < 0.05f
        )
    }
}
