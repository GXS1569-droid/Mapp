package com.auralis.audio.ui

import com.auralis.audio.data.repository.LibraryState
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.LibrarySortOrder
import com.auralis.audio.visualization.AudioSpectrumAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class PowerampLibraryAndSpectrumTest {

    @Test
    fun logSpectrumAnalyzerRespondsToSignalAndDecaysToZeroOnReset() {
        val analyzer = AudioSpectrumAnalyzer()
        val bars = FloatArray(32)

        // Initially idle -> returns false with all zero bars
        assertFalse(analyzer.readLogSpectrumBars(bars))
        assertTrue(bars.all { it == 0f })

        // Feed a 440 Hz stereo sine wave
        val frames = 2048
        val sr = 48000
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 440.0 * i / sr) * 0.8).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        analyzer.submitFloatPcm(pcm, pcm.size, sr, 2)

        val active = analyzer.readLogSpectrumBars(bars, sensitivity = 1.1f)
        assertTrue("Expected active log spectrum response", active)
        assertTrue("Expected finite bounded bar amplitudes", bars.all { it.isFinite() && it in 0f..1f })
        assertTrue("Expected peak bar energy > 0.2", (bars.maxOrNull() ?: 0f) > 0.2f)

        // After reset + repeated decay ticks, bars must drain completely back to zero
        analyzer.reset()
        var stillActive = true
        repeat(30) {
            stillActive = analyzer.readLogSpectrumBars(bars)
        }
        assertFalse("Spectrum bars should settle to inactive after reset decay", stillActive)
        assertTrue("Spectrum bars should reach 0f after full decay", bars.all { it == 0f })
    }

    @Test
    fun libraryStateGroupsGenresSortsByRecentAndPreservesRecentlyPlayedOrder() {
        val t1 = AudioTrack(
            id = "t1",
            title = "Midnight Pulse",
            artist = "Neon Grid",
            album = "Waveforms",
            durationMs = 210_000L,
            genre = "Synthwave",
            dateAddedSec = 100L
        )
        val t2 = AudioTrack(
            id = "t2",
            title = "Amber Drift",
            artist = "Cinder",
            album = "Afterglow",
            durationMs = 180_000L,
            genre = "synthwave",
            dateAddedSec = 300L
        )
        val t3 = AudioTrack(
            id = "t3",
            title = "Deep Sub",
            artist = "Analog Lab",
            album = "Test Tones",
            durationMs = 240_000L,
            genre = "Electronic",
            dateAddedSec = 200L
        )

        val state = LibraryState(
            tracks = listOf(t1, t2, t3),
            recentlyPlayedIds = listOf("t3", "t1"),
            sortOrder = LibrarySortOrder.RECENT
        )

        // Genres grouped case-insensitively and sorted alphabetically
        assertEquals(2, state.genres.size)
        assertEquals("Electronic", state.genres[0].genreName)
        assertEquals(1, state.genres[0].trackCount)
        assertEquals(2, state.genres[1].trackCount)

        // LibrarySortOrder.RECENT orders descending by dateAddedSec: t2 (300) -> t3 (200) -> t1 (100)
        assertEquals(listOf("t2", "t3", "t1"), state.filteredSortedTracks.map { it.id })

        // recentTracks preserves exact recentlyPlayedIds playback order
        assertEquals(listOf("t3", "t1"), state.recentTracks.map { it.id })

        // Search query filters genres & recentTracks consistently
        val searched = state.copy(searchQuery = "Midnight")
        assertEquals(listOf("t1"), searched.recentTracks.map { it.id })
        assertEquals(1, searched.genres.size)
    }
}
