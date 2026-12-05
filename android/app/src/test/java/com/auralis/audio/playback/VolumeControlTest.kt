package com.auralis.audio.playback

import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.ui.design.AuralisColorResolver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeControlTest {

    @Test
    fun playbackStateDefaultsToFullUnmutedVolume() {
        val defaults = PlaybackState()
        assertEquals(1.0f, defaults.volume, 0.0001f)
        assertFalse(defaults.isMuted)
    }

    @Test
    fun setVolumeClampsToUnitRange() = runBlocking {
        val controller = FoundationPlaybackController()

        controller.setVolume(-0.4f)
        assertEquals(0f, controller.playbackState.value.volume, 0.0001f)

        controller.setVolume(1.85f)
        assertEquals(1f, controller.playbackState.value.volume, 0.0001f)

        controller.setVolume(0.64f)
        assertEquals(0.64f, controller.playbackState.value.volume, 0.0001f)
    }

    @Test
    fun muteAndUnmutePreserveRememberedNonZeroVolume() = runBlocking {
        val controller = FoundationPlaybackController()

        controller.setVolume(0.72f)
        controller.setMuted(true)
        assertTrue(controller.playbackState.value.isMuted)
        assertEquals(0.72f, controller.playbackState.value.volume, 0.0001f)

        controller.setMuted(false)
        assertFalse(controller.playbackState.value.isMuted)
        assertEquals(0.72f, controller.playbackState.value.volume, 0.0001f)
    }

    @Test
    fun raisingVolumeWhileMutedUnmutesAutomaticallyWhileZeroVolumeKeepsMute() = runBlocking {
        val controller = FoundationPlaybackController()

        controller.setVolume(0.55f)
        controller.setMuted(true)
        assertTrue(controller.playbackState.value.isMuted)

        controller.setVolume(0.0f)
        assertTrue(
            "Setting zero volume while muted should retain muted flag",
            controller.playbackState.value.isMuted
        )

        controller.setVolume(0.38f)
        assertFalse(
            "Raising volume above zero while muted should unmute cleanly",
            controller.playbackState.value.isMuted
        )
        assertEquals(0.38f, controller.playbackState.value.volume, 0.0001f)
    }

    @Test
    fun dynamicArtworkAccentOverridesBuiltInPresetDefaultsUnlessCustomColorsEnabled() {
        val extracted = com.auralis.audio.ui.theme.AlbumArtworkPaletteEngine.fromPreset(AccentColorPreset.AMBER)
        val builtInObsidian = UiDesignSystemDefaults.presetFor(UiDesignSystem.POWERAMP_OBSIDIAN)
        assertFalse(builtInObsidian.colors.customColorsEnabled)

        val resolvedDynamic = AuralisColorResolver.resolve(
            uiConfig = builtInObsidian,
            useDarkTheme = true,
            dynamicAccentEnabled = true,
            manualAccentPreset = AccentColorPreset.NEON_GREEN,
            extractedAccentPalette = extracted
        )
        val resolvedManual = AuralisColorResolver.resolve(
            uiConfig = builtInObsidian,
            useDarkTheme = true,
            dynamicAccentEnabled = false,
            manualAccentPreset = AccentColorPreset.NEON_GREEN,
            extractedAccentPalette = extracted
        )

        assertTrue(
            "Built-in design system with dynamicAccentEnabled=true must adapt accent to artwork palette",
            resolvedDynamic.primaryAccentArgb != resolvedManual.primaryAccentArgb
        )
    }
}
