package com.auralis.audio.ui.theme

import com.auralis.audio.domain.model.AccentColorPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumArtworkPaletteEngineTest {

    private val darkSurface = 0xFF11161E.toInt()
    private val lightSurface = 0xFFFFFFFF.toInt()

    @Test
    fun allManualPresetsMaintainWcagContrastOnDarkAndLightSurfaces() {
        for (preset in AccentColorPreset.entries) {
            val palette = AlbumArtworkPaletteEngine.fromPreset(preset)
            assertFalse(palette.isFromArtwork)
            val darkContrast = AlbumArtworkPaletteEngine.contrastRatio(palette.darkPrimaryArgb, darkSurface)
            val lightContrast = AlbumArtworkPaletteEngine.contrastRatio(palette.lightPrimaryArgb, lightSurface)
            val darkOnPrimaryContrast = AlbumArtworkPaletteEngine.contrastRatio(palette.darkOnPrimaryArgb, palette.darkPrimaryArgb)
            val lightOnPrimaryContrast = AlbumArtworkPaletteEngine.contrastRatio(palette.lightOnPrimaryArgb, palette.lightPrimaryArgb)

            assertTrue("Dark primary contrast too low for ${preset.name}: $darkContrast", darkContrast >= 4.5)
            assertTrue("Light primary contrast too low for ${preset.name}: $lightContrast", lightContrast >= 4.5)
            assertTrue("Dark onPrimary contrast too low for ${preset.name}: $darkOnPrimaryContrast", darkOnPrimaryContrast >= 4.5)
            assertTrue("Light onPrimary contrast too low for ${preset.name}: $lightOnPrimaryContrast", lightOnPrimaryContrast >= 4.5)
        }
    }

    @Test
    fun grayscaleOrNearBlackArtworkReturnsNullSoDefaultFallbackApplies() {
        val grayAndBlack = IntArray(64) { idx ->
            if (idx % 2 == 0) 0xFF121212.toInt() else 0xFFCCCCCC.toInt()
        }
        assertNull(AlbumArtworkPaletteEngine.derivePaletteFromArgbSamples(grayAndBlack))
        assertNull(AlbumArtworkPaletteEngine.derivePaletteFromArgbSamples(IntArray(0)))
    }

    @Test
    fun dominantVividArtworkSamplesProduceContrastSafeComplementaryPalette() {
        // Dominantly deep warm crimson with secondary teal highlights
        val pixels = IntArray(100) { idx ->
            when {
                idx < 70 -> 0xFFD93848.toInt()
                idx < 95 -> 0xFF1AA6B7.toInt()
                else -> 0xFF0A0A0A.toInt()
            }
        }
        val palette = AlbumArtworkPaletteEngine.derivePaletteFromArgbSamples(pixels)
        assertNotNull(palette)
        assertTrue(palette!!.isFromArtwork)

        val primaryHsl = FloatArray(3).also { AlbumArtworkPaletteEngine.argbToHsl(palette.darkPrimaryArgb, it) }
        val secondaryHsl = FloatArray(3).also { AlbumArtworkPaletteEngine.argbToHsl(palette.darkSecondaryArgb, it) }
        // Crimson hue sits near 354 deg (or < 20 deg)
        assertTrue("Expected crimson-like hue, got ${primaryHsl[0]}", primaryHsl[0] > 320f || primaryHsl[0] < 25f)
        // Secondary teal hue sits near 180..200 deg
        assertTrue("Expected teal-like secondary hue, got ${secondaryHsl[0]}", secondaryHsl[0] in 150f..220f)

        assertTrue(AlbumArtworkPaletteEngine.contrastRatio(palette.darkPrimaryArgb, darkSurface) >= 4.5)
        assertTrue(AlbumArtworkPaletteEngine.contrastRatio(palette.lightPrimaryArgb, lightSurface) >= 4.5)
    }

    @Test
    fun defaultCyanFallbackMatchesCyanPreset() {
        val defaultPalette = AlbumArtworkPaletteEngine.defaultCyanPalette()
        val cyanPalette = AlbumArtworkPaletteEngine.fromPreset(AccentColorPreset.CYAN)
        assertEquals(cyanPalette, defaultPalette)
    }

    @Test
    fun powerampNeonGreenPresetIsDefaultAndContrastSafe() {
        assertEquals(AccentColorPreset.NEON_GREEN, AccentColorPreset.entries.first())
        val neonPalette = AlbumArtworkPaletteEngine.fromPreset(AccentColorPreset.NEON_GREEN)
        assertTrue(AlbumArtworkPaletteEngine.contrastRatio(neonPalette.darkPrimaryArgb, darkSurface) >= 4.5)
        assertTrue(AlbumArtworkPaletteEngine.contrastRatio(neonPalette.lightPrimaryArgb, lightSurface) >= 4.5)
    }
}
