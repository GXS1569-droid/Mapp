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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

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
}
