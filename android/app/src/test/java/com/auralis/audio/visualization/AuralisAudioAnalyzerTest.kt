package com.auralis.audio.visualization

import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.analysis.AuralisAudioAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class AuralisAudioAnalyzerTest {

    private fun submitStereoSine(
        spectrumAnalyzer: AudioSpectrumAnalyzer,
        freqHz: Double,
        sampleRateHz: Int = 48000,
        frames: Int = 4096,
        ampLeft: Float = 0.7f,
        ampRight: Float = 0.7f,
        phaseRightRad: Double = 0.0
    ) {
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val angle = 2.0 * PI * freqHz * i / sampleRateHz.toDouble()
            pcm[i * 2] = (sin(angle) * ampLeft).toFloat()
            pcm[i * 2 + 1] = (sin(angle + phaseRightRad) * ampRight).toFloat()
        }
        spectrumAnalyzer.submitFloatPcm(pcm, pcm.size, sampleRateHz, 2)
    }

    @Test
    fun fftSupports512_1024_2048AndSeparatesBassFromTrebleEnergy() {
        val spectrum = AudioSpectrumAnalyzer()
        val analyzer = AuralisAudioAnalyzer(spectrum)
        val snap = AuralisAudioAnalysisSnapshot()

        // Low bass tone (100 Hz) across all supported FFT sizes
        submitStereoSine(spectrum, freqHz = 100.0, frames = 4096, ampLeft = 0.8f, ampRight = 0.8f)
        for (fftSize in listOf(512, 1024, 2048)) {
            repeat(5) { step ->
                analyzer.analyze(snap, requestedFftSize = fftSize, nowMs = 1000L + step * 16L)
            }
            assertEquals(fftSize, snap.activeFftSize)
            assertTrue(snap.isAudioActive)
            assertTrue("Bass energy should dominate treble for 100Hz tone", snap.bass > snap.treble * 2.5f)
            assertTrue("Low log bands should hold significant energy", (snap.logBands.take(36).maxOrNull() ?: 0f) > 0.25f)
        }

        // Switch stream -> high treble tone (7500 Hz)
        spectrum.onStreamDiscontinuity()
        submitStereoSine(spectrum, freqHz = 7500.0, frames = 4096, ampLeft = 0.8f, ampRight = 0.8f)
        repeat(6) { step ->
            analyzer.analyze(snap, requestedFftSize = 1024, nowMs = 2000L + step * 16L)
        }
        assertTrue("Treble energy should exceed bass for 7500Hz tone", snap.treble > snap.bass * 2.5f)
        assertTrue("Spectral centroid should move upper spectrum", snap.spectralCentroid > 0.45f)
    }

    @Test
    fun stereoCorrelationBalanceAndWidthAreComputedAccurately() {
        val spectrum = AudioSpectrumAnalyzer()
        val analyzer = AuralisAudioAnalyzer(spectrum)
        val snap = AuralisAudioAnalysisSnapshot()

        // 1. Identical mono signal -> correlation ~ +1.0, width ~ 0, balance ~ 0
        submitStereoSine(spectrum, freqHz = 440.0, phaseRightRad = 0.0)
        analyzer.analyze(snap, requestedFftSize = 1024, nowMs = 1000L)
        assertEquals(1.0f, snap.stereoCorrelation, 0.02f)
        assertEquals(0.0f, snap.stereoWidth, 0.02f)
        assertEquals(0.0f, snap.stereoBalance, 0.02f)

        // 2. Anti-phase stereo -> correlation ~ -1.0, high stereo width
        spectrum.onStreamDiscontinuity()
        submitStereoSine(spectrum, freqHz = 440.0, phaseRightRad = PI)
        analyzer.analyze(snap, requestedFftSize = 1024, nowMs = 1200L)
        assertEquals(-1.0f, snap.stereoCorrelation, 0.02f)
        assertTrue("Anti-phase should produce wide stereo image", snap.stereoWidth > 0.8f)
        assertEquals(1.0f, snap.phaseDelta, 0.02f)

        // 3. Hard right pan -> positive stereo balance
        spectrum.onStreamDiscontinuity()
        submitStereoSine(spectrum, freqHz = 440.0, ampLeft = 0.05f, ampRight = 0.85f)
        analyzer.analyze(snap, requestedFftSize = 1024, nowMs = 1400L)
        assertTrue("Right-heavy signal must produce positive stereoBalance", snap.stereoBalance > 0.7f)
    }

    @Test
    fun beatDetectionTriggersOnSuddenLowEndTransientAndRespectsSilenceDecay() {
        val spectrum = AudioSpectrumAnalyzer()
        val analyzer = AuralisAudioAnalyzer(spectrum)
        val snap = AuralisAudioAnalysisSnapshot()

        // Prime analyzer with quiet background frames
        submitStereoSine(spectrum, freqHz = 1000.0, ampLeft = 0.04f, ampRight = 0.04f)
        repeat(6) { idx ->
            analyzer.analyze(snap, requestedFftSize = 1024, nowMs = 1000L + idx * 20L)
        }

        // Inject strong kick drum / bass burst (70 Hz high amplitude)
        submitStereoSine(spectrum, freqHz = 70.0, ampLeft = 0.95f, ampRight = 0.95f)
        var detectedBeat = false
        for (i in 0..4) {
            analyzer.analyze(
                out = snap,
                requestedFftSize = 1024,
                beatSensitivity = 1.4f,
                nowMs = 1500L + i * 16L
            )
            if (snap.isBeat || snap.beatPulse > 0.5f) {
                detectedBeat = true
            }
        }
        assertTrue("Strong bass onset after quiet passage should raise beatPulse", detectedBeat)

        // Silence decay check
        spectrum.reset()
        repeat(35) { step ->
            analyzer.analyze(snap, requestedFftSize = 1024, dtSec = 1f / 30f, nowMs = 2500L + step * 33L)
        }
        assertFalse(snap.isAudioActive)
        assertTrue("Levels must decay smoothly toward zero during silence", snap.bass < 0.05f && snap.rmsMono == 0f)
    }

    @Test
    fun supportsVariableSampleRatesAndValidatesFiniteOutputs() {
        val spectrum = AudioSpectrumAnalyzer()
        val analyzer = AuralisAudioAnalyzer(spectrum)
        val snap = AuralisAudioAnalysisSnapshot()

        for (sr in listOf(44100, 48000, 96000)) {
            spectrum.onStreamDiscontinuity()
            val frames = 2048
            val pcm = FloatArray(frames * 2)
            for (i in 0 until frames) {
                pcm[i * 2] = (sin(2.0 * PI * 330.0 * i / sr) * 0.5).toFloat()
                pcm[i * 2 + 1] = (cos(2.0 * PI * 660.0 * i / sr) * 0.5).toFloat()
            }
            spectrum.submitFloatPcm(pcm, pcm.size, sr, 2)
            analyzer.analyze(snap, requestedFftSize = 1024, nowMs = 3000L)

            assertEquals(sr, snap.sampleRateHz)
            assertTrue(snap.logBands.all { it.isFinite() && it >= 0f })
            assertTrue(snap.linearSpectrum.all { it.isFinite() && it >= 0f })
            assertTrue(snap.waveformMono.all { it.isFinite() })
            assertTrue(snap.bass.isFinite() && snap.mid.isFinite() && snap.treble.isFinite())
        }
    }
}
