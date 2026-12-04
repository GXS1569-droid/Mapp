package com.auralis.audio.ui.navigation

import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.AppSettings
import com.auralis.audio.domain.model.NavTabId
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.domain.model.UiNavigationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerampNavigationAndSettingsTest {

    @Test
    fun appSettingsDefaultToPowerampObsidianAndNeonGreen() {
        val defaults = AppSettings()
        assertEquals(ThemePreference.DARK, defaults.themePreference)
        assertEquals(AccentColorPreset.NEON_GREEN, defaults.manualAccentPreset)
        assertFalse(defaults.playerInlineVisualizer)
    }

    @Test
    fun primaryBottomTabsMatchPowerampFourTabLayout() {
        val tabs = AuralisPrimaryTab.entries
        assertEquals(4, tabs.size)
        assertEquals(
            listOf("Library", "Player", "EQ", "Visuals"),
            tabs.map { it.label }
        )
        assertEquals(AuralisDestination.SONGS, AuralisPrimaryTab.LIBRARY.destination)
        assertEquals(AuralisDestination.PLAYER, AuralisPrimaryTab.PLAYER.destination)
        assertEquals(AuralisDestination.EQUALIZER, AuralisPrimaryTab.EQUALIZER.destination)
        assertEquals(AuralisDestination.VISUALIZER, AuralisPrimaryTab.VISUALS.destination)
    }

    @Test
    fun destinationsMapToExpectedPrimaryTabsAndEqualizerWorkspaceTabs() {
        assertEquals(AuralisPrimaryTab.PLAYER, AuralisDestination.PLAYER.primaryTab())
        assertEquals(AuralisPrimaryTab.LIBRARY, AuralisDestination.GENRES.primaryTab())
        assertEquals(AuralisPrimaryTab.LIBRARY, AuralisDestination.RECENTLY_PLAYED.primaryTab())
        assertEquals(AuralisPrimaryTab.LIBRARY, AuralisDestination.RECENTLY_ADDED.primaryTab())
        assertEquals(AuralisPrimaryTab.LIBRARY, AuralisDestination.QUEUE.primaryTab())

        assertEquals(AuralisPrimaryTab.EQUALIZER, AuralisDestination.EQUALIZER.primaryTab())
        assertEquals(AuralisPrimaryTab.EQUALIZER, AuralisDestination.PARAMETRIC_EQ.primaryTab())
        assertEquals(AuralisPrimaryTab.EQUALIZER, AuralisDestination.TONE.primaryTab())
        assertEquals(AuralisPrimaryTab.EQUALIZER, AuralisDestination.EFFECTS.primaryTab())

        assertEquals(EqualizerWorkspaceTab.GRAPHIC, AuralisDestination.EQUALIZER.eqWorkspaceTab)
        assertEquals(EqualizerWorkspaceTab.PARAMETRIC, AuralisDestination.PARAMETRIC_EQ.eqWorkspaceTab)
        assertEquals(EqualizerWorkspaceTab.TONE, AuralisDestination.TONE.eqWorkspaceTab)
        assertEquals(EqualizerWorkspaceTab.EFFECTS, AuralisDestination.EFFECTS.eqWorkspaceTab)

        assertEquals(AuralisPrimaryTab.VISUALS, AuralisDestination.VISUALIZER.primaryTab())
        assertEquals(AuralisPrimaryTab.VISUALS, AuralisDestination.VISUALIZER_BROWSER.primaryTab())
        assertNull(AuralisDestination.UI_STUDIO.primaryTab())
        assertNull(AuralisDestination.SETTINGS.primaryTab())
        assertNull(AuralisDestination.ABOUT.primaryTab())
    }

    @Test
    fun defaultNavigationAndDesignSystemPresetsRenderFourPrimaryTabs() {
        val expectedTabIds = listOf(
            NavTabId.LIBRARY,
            NavTabId.PLAYER,
            NavTabId.EQUALIZER,
            NavTabId.VISUALS
        )
        val expectedLabels = listOf("Library", "Player", "EQ", "Visuals")

        val baseNav = UiNavigationConfig().sanitized()
        assertEquals(expectedTabIds, baseNav.visibleBottomTabs())
        assertEquals(expectedLabels, baseNav.visibleBottomTabs().map { baseNav.labelFor(it) })
        assertTrue(NavTabId.STUDIO in baseNav.hiddenBottomTabs)

        UiDesignSystem.entries.forEach { system ->
            val presetNav = UiDesignSystemDefaults.presetFor(system).navigation.sanitized()
            val visible = presetNav.visibleBottomTabs()
            assertEquals("Expected 4 tabs for ${system.name}", expectedTabIds, visible)
            assertEquals(
                "Expected 4 labels for ${system.name}",
                expectedLabels,
                visible.map { presetNav.labelFor(it) }
            )
            assertTrue(
                "Studio tab should remain restorable via UI Studio customization for ${system.name}",
                NavTabId.STUDIO in presetNav.copy(hiddenBottomTabs = emptySet()).visibleBottomTabs()
            )
        }

        assertEquals(AuralisDestination.UI_STUDIO, NavTabId.STUDIO.resolveDestination())
        assertNull(AuralisPrimaryTab.fromNavTabId(NavTabId.STUDIO))
    }
}
