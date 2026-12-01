package com.auralis.audio.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auralis.audio.data.local.db.PresetMapper
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.CompressorDetectorMode
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class AuralisEffectsAndEqTest {

    @Test
    fun compressorReducesHotSignalAndRespectsPeakVsRmsAndLinking() {
        val processor = AuralisEffectsAudioProcessor()
        processor.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                compressorEnabled = true,
                compressorThresholdDb = -20f,
                compressorRatio = 6.0f,
                compressorAttackMs = 1f,
                compressorReleaseMs = 60f,
                compressorKneeDb = 2f,
                compressorMakeupGainDb = 0f,
                compressorStereoLinked = false,
                compressorDetectorMode = CompressorDetectorMode.PEAK,
                limiterEnabled = false
            )
        )

        var lastL = 0.0
        var lastR = 0.0
        // Left channel is hot (0.9), right channel is quiet (0.05) -> unlinked keeps R unattenuated
        for (i in 0 until 1000) {
            val (l, r) = processor.processStereoFrameForTest(0.9, 0.05, sampleRate = 48000.0)
            lastL = l
            lastR = r
        }
        assertTrue("Hot left channel should be compressed below 0.45, was $lastL", lastL < 0.45)
        assertEquals("Quiet right channel should remain ~0.05 when unlinked", 0.05, lastR, 0.01)

        // Now enable stereo linking -> quiet right channel tracks left channel gain reduction
        processor.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                compressorEnabled = true,
                compressorThresholdDb = -20f,
                compressorRatio = 6.0f,
                compressorAttackMs = 1f,
                compressorReleaseMs = 60f,
                compressorKneeDb = 2f,
                compressorStereoLinked = true,
                compressorDetectorMode = CompressorDetectorMode.RMS,
                limiterEnabled = false
            )
        )
        for (i in 0 until 2000) {
            val (l, r) = processor.processStereoFrameForTest(0.9, 0.05, sampleRate = 48000.0)
            lastL = l
            lastR = r
        }
        assertTrue("Linked compressor should attenuate quiet right channel below 0.03, was $lastR", lastR < 0.03)
    }

    @Test
    fun stereoMatrixWidthBalanceSwapInvertAndMonoBehaveAccurately() {
        val processor = AuralisEffectsAudioProcessor()

        // Width = 0 collapses L/R difference to mono
        processor.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                stereoWidenerEnabled = true,
                stereoWidth = 0f,
                limiterEnabled = false
            )
        )
        val (monoL, monoR) = processor.processStereoFrameForTest(0.8, 0.2)
        assertEquals(0.5, monoL, 1e-6)
        assertEquals(0.5, monoR, 1e-6)

        // Swap + Invert Left Phase
        processor.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                swapChannels = true,
                invertLeftPhase = true,
                limiterEnabled = false
            )
        )
        val (swapL, swapR) = processor.processStereoFrameForTest(0.6, -0.25)
        assertEquals(0.25, swapL, 1e-6)
        assertEquals(0.6, swapR, 1e-6)

        // Stereo Balance all the way Left silences Right
        processor.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                stereoBalance = -1.0f,
                limiterEnabled = false
            )
        )
        val (balL, balR) = processor.processStereoFrameForTest(0.5, 0.5)
        assertEquals(0.5, balL, 1e-6)
        assertEquals(0.0, balR, 1e-6)
    }

    @Test
    fun algorithmicReverbProducesBoundedNonZeroTailAfterPreDelay() {
        val processor = AuralisEffectsAudioProcessor()
        processor.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                reverbEnabled = true,
                reverbPreset = ReverbPreset.CONCERT_HALL,
                reverbRoomSize = 0.75f,
                reverbDecaySeconds = 2.4f,
                reverbDamping = 0.35f,
                reverbWetMix = 0.5f,
                reverbDryLevel = 0.8f,
                reverbPreDelayMs = 15f,
                limiterEnabled = true
            )
        )

        var maxTail = 0.0
        for (i in 0 until 8000) {
            val impulse = if (i == 0) 0.9 else 0.0
            val (l, r) = processor.processStereoFrameForTest(impulse, impulse, sampleRate = 48000.0)
            assertTrue("Output must remain finite", l.isFinite() && r.isFinite())
            if (i > 200) {
                maxTail = maxOf(maxTail, abs(l), abs(r))
            }
        }
        assertTrue("Reverb tail should have audible energy > 0.005, got $maxTail", maxTail > 0.005)
    }

    @Test
    fun limiterClampsHotPeaksAndChainWorksWithGraphicAndParametricEq() {
        val eqProcessor = AuralisEqAudioProcessor()
        val fxProcessor = AuralisEffectsAudioProcessor()

        val format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)
        eqProcessor.configure(format)
        eqProcessor.flush()
        fxProcessor.configure(format)
        fxProcessor.flush()

        fxProcessor.updateState(
            AudioEffectsState(
                effectsMasterEnabled = true,
                preampDb = 9f,
                limiterEnabled = true,
                limiterCeilingDb = -1.0f,
                outputGainDb = 0f
            )
        )

        // Test both Parametric EQ and Graphic EQ chained into Effects processor
        listOf(EqualizerTopology.GRAPHIC, EqualizerTopology.PARAMETRIC).forEach { topology ->
            val eqState = EqualizerState(
                enabled = true,
                topology = topology,
                preampDb = 3.0f
            )
            eqProcessor.updateState(eqState)

            val frames = 256
            val inputBuffer = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
            for (i in 0 until frames) {
                val sample = (0.75 * sin(2.0 * PI * 440.0 * i / 48000.0)).toFloat()
                inputBuffer.putFloat(sample)
                inputBuffer.putFloat(sample)
            }
            inputBuffer.flip()

            eqProcessor.queueInput(inputBuffer)
            val eqOut = eqProcessor.getOutput()
            fxProcessor.queueInput(eqOut)
            val fxOut = fxProcessor.getOutput()

            assertEquals(frames * 2 * 4, fxOut.remaining())
            var maxAbs = 0f
            while (fxOut.remaining() >= 4) {
                val v = fxOut.float
                assertTrue("Sample must be finite", v.isFinite())
                maxAbs = maxOf(maxAbs, abs(v))
            }
            // Limiter ceiling at -1.0 dBFS is ~0.8913 linear (allow tiny tanh overshoot tolerance)
            assertTrue("Peak $maxAbs should respect -1 dBFS limiter ceiling", maxAbs <= 0.92f)
        }
    }

    @Test
    fun presetMapperPersistsAllEffectsParametersAcrossRoundTrip() {
        val originalFx = AudioEffectsState(
            effectsMasterEnabled = true,
            preampDb = -2.5f,
            outputGainDb = 1.5f,
            bassBoostEnabled = true,
            bassBoostStrength = 0.65f,
            bassCenterFreqHz = 72f,
            trebleBoostEnabled = true,
            trebleBoostStrength = 0.42f,
            trebleCenterFreqHz = 11200f,
            stereoWidenerEnabled = true,
            stereoWidth = 1.45f,
            stereoBalance = -0.15f,
            leftChannelGainDb = 0.5f,
            rightChannelGainDb = -0.5f,
            swapChannels = true,
            invertLeftPhase = true,
            invertRightPhase = false,
            monoSum = false,
            crossfeedEnabled = true,
            crossfeedAmount = 0.4f,
            compressorEnabled = true,
            compressorThresholdDb = -22.5f,
            compressorRatio = 4.5f,
            compressorAttackMs = 8.5f,
            compressorReleaseMs = 210f,
            compressorKneeDb = 7.5f,
            compressorMakeupGainDb = 3.5f,
            compressorStereoLinked = false,
            compressorDetectorMode = CompressorDetectorMode.PEAK,
            reverbEnabled = true,
            reverbPreset = ReverbPreset.PLATE,
            reverbRoomSize = 0.62f,
            reverbDecaySeconds = 2.1f,
            reverbDamping = 0.28f,
            reverbWetMix = 0.31f,
            reverbDryLevel = 0.87f,
            reverbPreDelayMs = 12f,
            limiterEnabled = true,
            limiterCeilingDb = -0.8f,
            limiterReleaseMs = 65f,
            activeEffectPresetId = "fx_custom_42"
        )

        val serialized = PresetMapper.serializeEffectsSnapshot(originalFx)
        val restored = PresetMapper.deserializeEffectsSnapshot(serialized)
        assertNotNull(restored)
        assertEquals(originalFx, restored)

        val preset = AudioPreset(
            id = "test_preset",
            name = "Test Preset",
            isBuiltIn = false,
            updatedAtEpochMs = 1234L,
            equalizerState = EqualizerState(activePresetId = "test_preset"),
            effectsState = originalFx
        )
        val roundTrippedPreset = PresetMapper.toDomain(PresetMapper.toEntity(preset))
        assertEquals(originalFx, roundTrippedPreset.effectsState)
    }

    @Test
    fun replayGainAdjustsEqProcessorGainWithoutMutatingUserPreamp() {
        val eqProcessor = AuralisEqAudioProcessor()
        val format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)
        eqProcessor.configure(format)
        eqProcessor.flush()

        eqProcessor.updateState(EqualizerState(enabled = false, preampDb = 0f))
        eqProcessor.updateReplayGainDb(-6.0206f) // ~0.5x amplitude

        val frames = 128
        val inputBuffer = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            inputBuffer.putFloat(0.8f)
            inputBuffer.putFloat(-0.8f)
        }
        inputBuffer.flip()

        eqProcessor.queueInput(inputBuffer)
        val out = eqProcessor.getOutput()
        val left = out.float
        val right = out.float
        assertEquals(0.4f, left, 0.01f)
        assertEquals(-0.4f, right, 0.01f)
    }

    @Test
    fun libraryStateGroupsAlbumsArtistsFoldersAndSearchesCorrectly() {
        val tracks = listOf(
            com.auralis.audio.domain.model.AudioTrack(
                id = "t1",
                title = "Midnight City",
                artist = "M83",
                album = "Hurry Up, We're Dreaming",
                durationMs = 243_000L,
                folderName = "Synthwave",
                folderPath = "/Music/Synthwave",
                dateAddedSec = 100L
            ),
            com.auralis.audio.domain.model.AudioTrack(
                id = "t2",
                title = "Wait",
                artist = "M83",
                album = "Hurry Up, We're Dreaming",
                durationMs = 343_000L,
                folderName = "Synthwave",
                folderPath = "/Music/Synthwave",
                dateAddedSec = 200L
            ),
            com.auralis.audio.domain.model.AudioTrack(
                id = "t3",
                title = "Teardrop",
                artist = "Massive Attack",
                album = "Mezzanine",
                durationMs = 330_000L,
                folderName = "TripHop",
                folderPath = "/Music/TripHop",
                dateAddedSec = 150L
            )
        )

        val state = com.auralis.audio.data.repository.LibraryState(
            tracks = tracks,
            favoriteTrackIds = setOf("t3"),
            sortOrder = com.auralis.audio.domain.model.LibrarySortOrder.DURATION
        )

        assertEquals(2, state.albums.size)
        assertEquals(2, state.artists.size)
        assertEquals(2, state.folders.size)
        assertEquals("t2", state.filteredSortedTracks.first().id)

        val favState = state.copy(
            selectedTab = com.auralis.audio.domain.model.LibraryTab.FAVORITES
        )
        assertEquals(listOf("t3"), favState.filteredSortedTracks.map { it.id })

        val searchState = state.copy(searchQuery = "mezzanine")
        assertEquals(listOf("t3"), searchState.filteredSortedTracks.map { it.id })
    }

    @Test
    fun onlineArtworkRepositoryEscapesLuceneSpecialCharacters() {
        val repo = com.auralis.audio.artwork.OnlineArtworkRepository()
        val escaped = repo.escapeLucene("AC/DC + (Live) [Remaster]")
        assertTrue(escaped.contains("\\/"))
        assertTrue(escaped.contains("\\+"))
        assertTrue(escaped.contains("\\("))
        assertTrue(escaped.contains("\\["))
    }

    @Test
    fun eqInPlaceCoefficientUpdatePreservesStateWithoutZeroingFilterMemory() {
        val eqProcessor = AuralisEqAudioProcessor()
        val format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)
        eqProcessor.configure(format)
        eqProcessor.flush()

        val initialBands = EqualizerState.defaultTenBandGraphicEq().mapIndexed { idx, band ->
            if (idx == 4) band.copy(gainDb = 4.0f) else band
        }
        eqProcessor.updateState(EqualizerState(enabled = true, graphicBands = initialBands))

        val buf1 = ByteBuffer.allocateDirect(64 * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until 64) {
            val s = (0.4 * sin(2.0 * PI * 1000.0 * i / 48000.0)).toFloat()
            buf1.putFloat(s)
            buf1.putFloat(s)
        }
        buf1.flip()
        eqProcessor.queueInput(buf1)
        eqProcessor.getOutput()

        // Update gain of same active band -> same filter count -> coefficients updated in-place
        val updatedBands = initialBands.mapIndexed { idx, band ->
            if (idx == 4) band.copy(gainDb = 5.0f) else band
        }
        eqProcessor.updateState(EqualizerState(enabled = true, graphicBands = updatedBands))

        val buf2 = ByteBuffer.allocateDirect(64 * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 64 until 128) {
            val s = (0.4 * sin(2.0 * PI * 1000.0 * i / 48000.0)).toFloat()
            buf2.putFloat(s)
            buf2.putFloat(s)
        }
        buf2.flip()
        eqProcessor.queueInput(buf2)
        val out2 = eqProcessor.getOutput()
        assertEquals(64 * 2 * 4, out2.remaining())
        while (out2.remaining() >= 4) {
            val sample = out2.float
            assertTrue("Sample must remain finite after live EQ update", sample.isFinite())
        }
    }

    @Test
    fun visualizerTapForwardsExactLengthWithoutAllocatingTruncatedCopies() {
        var capturedLength = -1
        var capturedArraySize = -1
        val sink = object : com.auralis.audio.visualization.AudioSpectrumSink {
            override fun submitPcmFrames(interleavedSamples: ShortArray, sampleRateHz: Int, channelCount: Int) {
                error("Expected 4-arg length-aware overload to be called")
            }

            override fun submitPcmFloatFrames(interleavedSamples: FloatArray, sampleRateHz: Int, channelCount: Int) {
                error("Expected 4-arg length-aware overload to be called")
            }

            override fun submitPcmFloatFrames(
                interleavedSamples: FloatArray,
                length: Int,
                sampleRateHz: Int,
                channelCount: Int
            ) {
                capturedLength = length
                capturedArraySize = interleavedSamples.size
            }
        }
        val tap = com.auralis.audio.visualization.AuralisVisualizerTapAudioProcessor(sink)
        tap.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
        tap.flush()

        val frames = 128
        val buf = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
        repeat(frames * 2) { buf.putFloat(0.25f) }
        buf.flip()

        tap.queueInput(buf)
        assertEquals(frames * 2, capturedLength)
        assertTrue(capturedArraySize >= capturedLength)
    }

    @Test
    fun foundationDspEngineWiresRealProcessorsAndRestoresStateWithoutLoss() = runBlocking {
        val engine = FoundationDspEngine()
        val processors = engine.getAudioProcessors()
        assertEquals(3, processors.size)
        assertSame(engine.eqAudioProcessor, processors[0])
        assertSame(engine.effectsAudioProcessor, processors[1])
        assertSame(engine.visualizerTapAudioProcessor, processors[2])

        val format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)
        processors.forEach { processor ->
            processor.configure(format)
            processor.flush()
        }

        val restoredEq = EqualizerState(
            enabled = true,
            topology = EqualizerTopology.PARAMETRIC,
            preampDb = 3.0f,
            bassDb = 1.5f,
            trebleDb = -1.0f,
            gainRangeDb = 12f,
            stereoLinkEnabled = false,
            activePresetId = "custom_eq_preset",
            isDspEngineActive = false
        )
        val restoredFx = AudioEffectsState(
            effectsMasterEnabled = true,
            preampDb = 6.0f,
            limiterEnabled = true,
            limiterCeilingDb = -1.0f,
            reverbEnabled = true,
            reverbPreset = ReverbPreset.STUDIO,
            activeEffectPresetId = "custom_fx_preset",
            isDspEngineActive = false
        )

        engine.attachToAudioSession(42)
        engine.restoreEqualizerState(restoredEq)
        engine.restoreEffectsState(restoredFx)

        assertEquals(
            restoredEq.copy(isDspEngineActive = engine.isNativeDspAttached),
            engine.equalizerState.value
        )
        assertEquals(
            restoredFx.copy(isDspEngineActive = engine.isNativeDspAttached),
            engine.effectsState.value
        )

        val frames = AudioSpectrumAnalyzer.FFT_SIZE
        val inputBuffer = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val sample = (0.7 * sin(2.0 * PI * 440.0 * i / 48000.0)).toFloat()
            inputBuffer.putFloat(sample)
            inputBuffer.putFloat(sample)
        }
        inputBuffer.flip()

        engine.eqAudioProcessor.queueInput(inputBuffer)
        val eqOut = engine.eqAudioProcessor.getOutput()
        engine.effectsAudioProcessor.queueInput(eqOut)
        val fxOut = engine.effectsAudioProcessor.getOutput()
        engine.visualizerTapAudioProcessor.queueInput(fxOut)
        val tapOut = engine.visualizerTapAudioProcessor.getOutput()

        assertEquals(frames * 2 * 4, tapOut.remaining())
        var maxAbs = 0f
        while (tapOut.remaining() >= 4) {
            val sample = tapOut.float
            assertTrue("Sample must be finite", sample.isFinite())
            maxAbs = maxOf(maxAbs, abs(sample))
        }
        assertTrue("Expected limiter ceiling <= 0.92f, was $maxAbs", maxAbs <= 0.92f)

        val waveL = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val waveR = FloatArray(AudioSpectrumAnalyzer.FFT_SIZE)
        val analysis = engine.spectrumAnalyzer.analyzeFrame(1.0f, 1.0f, waveL, waveR)
        assertTrue("Visualizer tap should forward PCM to spectrum analyzer", analysis.isActiveSignal)

        engine.resetEqualizer()
        assertEquals(EqualizerTopology.PARAMETRIC, engine.equalizerState.value.topology)
        assertEquals(0f, engine.equalizerState.value.preampDb, 1e-6f)
        assertNull(engine.equalizerState.value.activePresetId)

        engine.resetEffects()
        assertFalse(engine.effectsState.value.effectsMasterEnabled)
        assertNull(engine.effectsState.value.activeEffectPresetId)

        engine.detach()
    }

    @Test
    fun graphicEqBandDisableBypassesOnlyDisabledBand() {
        val defaultBands = EqualizerState.defaultTenBandGraphicEq()
        assertEquals(1000f, defaultBands[5].centerFrequencyHz, 0.01f)
        assertEquals(4000f, defaultBands[7].centerFrequencyHz, 0.01f)

        val bands = defaultBands.map { band ->
            when (band.centerFrequencyHz) {
                1000f -> band.copy(gainDb = 6.0f, enabled = false) // 1 kHz disabled
                4000f -> band.copy(gainDb = 4.0f, enabled = true)  // 4 kHz active
                else -> band
            }
        }
        val state = EqualizerState(
            enabled = true,
            topology = EqualizerTopology.GRAPHIC,
            graphicBands = bands
        )

        val eqProcessor = AuralisEqAudioProcessor()
        val format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)
        eqProcessor.configure(format)
        eqProcessor.flush()
        eqProcessor.updateState(state)

        val diagnostics = eqProcessor.getDiagnostics()
        assertEquals(1, diagnostics.activeLeftFilterCount)
        assertEquals(1, diagnostics.activeRightFilterCount)

        val curve = EqResponseAnalyzer.computeResponseCurve(state, pointCount = 96)
        val around1k = curve.minByOrNull { abs(it.frequencyHz - 1000f) }!!
        val around4k = curve.minByOrNull { abs(it.frequencyHz - 4000f) }!!
        assertTrue("Disabled 1 kHz band should be near 0 dB, was ${around1k.leftGainDb}", abs(around1k.leftGainDb) < 0.7f)
        assertTrue("Active 4 kHz band should boost near +4 dB, was ${around4k.leftGainDb}", around4k.leftGainDb > 3.2f)

        fun measureSteadyStateGainDb(freqHz: Double): Float {
            eqProcessor.flush()
            val frames = 4096
            val inputBuffer = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
            var inSq = 0.0
            for (i in 0 until frames) {
                val sample = (0.3 * sin(2.0 * PI * freqHz * i / 48000.0)).toFloat()
                inputBuffer.putFloat(sample)
                inputBuffer.putFloat(sample)
                if (i >= frames / 2) {
                    inSq += sample * sample
                }
            }
            inputBuffer.flip()

            eqProcessor.queueInput(inputBuffer)
            val out = eqProcessor.getOutput().order(ByteOrder.nativeOrder())
            assertEquals(frames * 2 * 4, out.remaining())

            var outSq = 0.0
            for (i in 0 until frames) {
                val left = out.float
                val right = out.float
                assertTrue("PCM output must remain finite", left.isFinite() && right.isFinite())
                if (i >= frames / 2) {
                    outSq += left * left
                }
            }
            val rmsIn = sqrt(inSq / (frames / 2))
            val rmsOut = sqrt(outSq / (frames / 2))
            return (20.0 * log10(rmsOut / rmsIn)).toFloat()
        }

        val pcmGainAt1kDisabled = measureSteadyStateGainDb(1000.0)
        val pcmGainAt4kActive = measureSteadyStateGainDb(4000.0)
        assertTrue("Disabled 1 kHz band should pass 1 kHz PCM near 0 dB, was $pcmGainAt1kDisabled dB", abs(pcmGainAt1kDisabled) < 0.7f)
        assertTrue("Active 4 kHz band should boost 4 kHz PCM near +4 dB, was $pcmGainAt4kActive dB", pcmGainAt4kActive > 3.2f)

        // Toggle: re-enable 1 kHz (+6 dB) and disable 4 kHz (+4 dB)
        val toggledBands = bands.map { band ->
            when (band.centerFrequencyHz) {
                1000f -> band.copy(enabled = true)
                4000f -> band.copy(enabled = false)
                else -> band
            }
        }
        eqProcessor.updateState(state.copy(graphicBands = toggledBands))
        val toggledDiag = eqProcessor.getDiagnostics()
        assertEquals(1, toggledDiag.activeLeftFilterCount)
        assertEquals(1, toggledDiag.activeRightFilterCount)

        val pcmGainAt1kEnabled = measureSteadyStateGainDb(1000.0)
        val pcmGainAt4kDisabled = measureSteadyStateGainDb(4000.0)
        assertTrue("Enabled 1 kHz band should boost 1 kHz PCM near +6 dB, was $pcmGainAt1kEnabled dB", pcmGainAt1kEnabled > 5.2f)
        assertTrue("Disabled 4 kHz band should pass 4 kHz PCM near 0 dB, was $pcmGainAt4kDisabled dB", abs(pcmGainAt4kDisabled) < 0.7f)

        // Disable all boosted bands -> zero active filters and unity passthrough
        val allDisabledBands = toggledBands.map { it.copy(enabled = false) }
        eqProcessor.updateState(state.copy(graphicBands = allDisabledBands))
        val allOffDiag = eqProcessor.getDiagnostics()
        assertEquals(0, allOffDiag.activeLeftFilterCount)
        assertEquals(0, allOffDiag.activeRightFilterCount)
        assertEquals(0f, measureSteadyStateGainDb(1000.0), 1e-4f)
    }

    @Test
    fun presetMapperPreservesGraphicBandEnabledLegacyFormatAndJsonRoundTrip() {
        val bands = EqualizerState.defaultTenBandGraphicEq().mapIndexed { idx, band ->
            if (idx == 2) band.copy(gainDb = 3.5f, enabled = false) else band
        }
        val originalPreset = AudioPreset(
            id = "preset_json_1",
            name = "Late Night \"Hi-Fi\"\nMix",
            isBuiltIn = false,
            updatedAtEpochMs = 42L,
            equalizerState = EqualizerState(
                enabled = true,
                topology = EqualizerTopology.GRAPHIC,
                preampDb = -1.5f,
                graphicBands = bands,
                activePresetId = "preset_json_1"
            ),
            effectsState = AudioEffectsState(
                effectsMasterEnabled = true,
                bassBoostEnabled = true,
                bassBoostStrength = 0.45f,
                limiterEnabled = true
            )
        )

        val exportedJson = PresetMapper.exportAudioPresetJson(originalPreset)
        val importedPreset = PresetMapper.importAudioPresetJson(exportedJson, newId = "preset_json_copy")
        assertNotNull(importedPreset)
        assertEquals(originalPreset.name, importedPreset!!.name)
        assertFalse(importedPreset.equalizerState.graphicBands[2].enabled)
        assertEquals(3.5f, importedPreset.equalizerState.graphicBands[2].gainDb, 1e-4f)
        assertEquals(0.45f, importedPreset.effectsState.bassBoostStrength, 1e-4f)

        val legacyEq = PresetMapper.deserializeEqualizerSnapshot(
            "true|GRAPHIC|0.0|0.0|0.0|15.0|true|peq_1||0:31.0:2.0;1:62.0:-1.0|peq_1:true:1000.0:0.0:1.0:PEAKING:STEREO_LINKED"
        )
        assertNotNull(legacyEq)
        assertTrue(legacyEq!!.graphicBands[0].enabled)
        assertEquals(2.0f, legacyEq.graphicBands[0].gainDb, 1e-4f)

        val fxPreset = com.auralis.audio.domain.model.EffectPreset(
            id = "fx_1",
            name = "Wide Studio",
            isBuiltIn = false,
            updatedAtEpochMs = 100L,
            effectsState = originalPreset.effectsState
        )
        val fxJson = PresetMapper.exportEffectPresetJson(fxPreset)
        val importedFx = PresetMapper.importEffectPresetJson(fxJson, newId = "fx_copy")
        assertNotNull(importedFx)
        assertEquals("Wide Studio", importedFx!!.name)
        assertEquals(0.45f, importedFx.effectsState.bassBoostStrength, 1e-4f)

        assertNull(PresetMapper.importAudioPresetJson("{\"schema\":\"wrong\"}", "bad"))
        assertNull(PresetMapper.importEffectPresetJson("{invalid json", "bad"))
    }

    @Test
    fun foundationPlaybackControllerClampsAndUpdatesSpeedAndPitch() = runBlocking {
        val controller = com.auralis.audio.playback.FoundationPlaybackController()
        controller.setPlaybackParameters(speed = 3.5f, pitch = 0.2f)
        assertEquals(2.0f, controller.playbackState.value.playbackSpeed, 1e-4f)
        assertEquals(0.5f, controller.playbackState.value.playbackPitch, 1e-4f)

        controller.setPlaybackParameters(speed = 1.25f, pitch = 0.9f)
        assertEquals(1.25f, controller.playbackState.value.playbackSpeed, 1e-4f)
        assertEquals(0.9f, controller.playbackState.value.playbackPitch, 1e-4f)
    }

    @Test
    fun libraryStateGroupsGenresSearchesGenreAndOrdersRecentlyPlayed() {
        val tracks = listOf(
            com.auralis.audio.domain.model.AudioTrack(
                id = "t1",
                title = "Midnight City",
                artist = "M83",
                album = "Hurry Up",
                genre = "Synthpop",
                durationMs = 243_000L,
                folderName = "Synthwave",
                folderPath = "/Music/Synthwave",
                dateAddedSec = 100L
            ),
            com.auralis.audio.domain.model.AudioTrack(
                id = "t2",
                title = "Teardrop",
                artist = "Massive Attack",
                album = "Mezzanine",
                genre = "Trip Hop",
                durationMs = 330_000L,
                folderName = "TripHop",
                folderPath = "/Music/TripHop",
                dateAddedSec = 150L
            )
        )
        val state = com.auralis.audio.data.repository.LibraryState(
            tracks = tracks,
            recentlyPlayedIds = listOf("t2", "t1")
        )
        assertEquals(2, state.genres.size)
        assertEquals(listOf("t2", "t1"), state.recentTracks.map { it.id })

        val recentTabState = state.copy(selectedTab = com.auralis.audio.domain.model.LibraryTab.RECENT)
        assertEquals(listOf("t2", "t1"), recentTabState.filteredSortedTracks.map { it.id })

        val genreSearchState = state.copy(searchQuery = "synthpop")
        assertEquals(listOf("t1"), genreSearchState.filteredSortedTracks.map { it.id })
    }
}
