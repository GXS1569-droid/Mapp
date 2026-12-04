package com.auralis.audio.ui

import com.auralis.audio.data.local.db.UiProfileJsonCodec
import com.auralis.audio.domain.model.ComponentAlignment
import com.auralis.audio.domain.model.ComponentSizePreset
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.HeroPresentationMode
import com.auralis.audio.domain.model.HeroSizePreset
import com.auralis.audio.domain.model.NavTabId
import com.auralis.audio.domain.model.PreampPlacement
import com.auralis.audio.domain.model.ScreenComponentSlot
import com.auralis.audio.domain.model.ScreenLayoutConfig
import com.auralis.audio.domain.model.UiBackgroundMode
import com.auralis.audio.domain.model.UiButtonStyle
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.domain.model.UiEqSliderStyle
import com.auralis.audio.domain.model.UiFontFamilyOption
import com.auralis.audio.domain.model.UiKnobStyle
import com.auralis.audio.domain.model.UiNavBarPosition
import com.auralis.audio.domain.model.UiNavBarStyle
import com.auralis.audio.domain.model.UiProfile
import com.auralis.audio.domain.model.UiTransitionCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiCustomizationSystemTest {

    @Test
    fun allFourDesignSystemsProduceDistinctBuiltInPresets() {
        val presets = UiDesignSystem.entries.map { UiDesignSystemDefaults.presetFor(it) }
        assertEquals(4, presets.size)

        // Distinct corner geometry, button style, knob style, and navbar positions/styles
        val accents = presets.map { it.colors.accentArgb }.toSet()
        assertEquals(4, accents.size)

        val buttonStyles = presets.map { it.componentStyle.buttonStyle }.toSet()
        assertEquals(4, buttonStyles.size)

        val navStyles = presets.map { it.navigation.navBarStyle }.toSet()
        assertEquals(4, navStyles.size)

        val builtIns = UiDesignSystemDefaults.builtInProfiles()
        assertEquals(4, builtIns.size)
        assertTrue(builtIns.all { it.isBuiltIn })
    }

    @Test
    fun mandatoryNowPlayingOrderMatchesExactHierarchyForAllDesignSystems() {
        val expectedOrder = listOf(
            UiComponentId.PLAYER_HERO_STAGE,
            UiComponentId.PLAYER_TRACK_INFO,
            UiComponentId.PLAYER_AUDIO_BADGES,
            UiComponentId.PLAYER_SPECTRUM_STRIP,
            UiComponentId.PLAYER_SEEKBAR,
            UiComponentId.PLAYER_TRANSPORT_CONTROLS,
            UiComponentId.PLAYER_ACTION_DOCK,
            UiComponentId.PLAYER_LIBRARY_PROMPT
        )

        UiDesignSystem.entries.forEach { system ->
            val config = UiDesignSystemDefaults.presetFor(system)
            val actualOrder = config.layoutFor(CustomizableScreenId.NOW_PLAYING)
                .slots
                .map { it.componentId }
            assertEquals(
                "Now Playing slot order mismatch for ${system.name}",
                expectedOrder,
                actualOrder
            )
        }
    }

    @Test
    fun allTwelveScreensHaveCompleteNonDuplicateDefaultLayouts() {
        assertEquals(12, CustomizableScreenId.entries.size)

        UiDesignSystem.entries.forEach { system ->
            val config = UiDesignSystemDefaults.presetFor(system)
            CustomizableScreenId.entries.forEach { screen ->
                val expected = UiComponentId.componentsFor(screen)
                val layout = config.layoutFor(screen)
                val actual = layout.slots.map { it.componentId }
                assertEquals(
                    "Missing or extra components in $screen for $system",
                    expected.toSet(),
                    actual.toSet()
                )
                assertEquals(
                    "Duplicate components found in $screen for $system",
                    actual.size,
                    actual.distinct().size
                )
            }
        }
    }

    @Test
    fun sanitizationClampsOutOfRangeValuesAndProtectsEssentialNavigationAndSlots() {
        val base = UiDesignSystemDefaults.presetFor(UiDesignSystem.NEON_FLOW)
        val broken = base.copy(
            colors = base.colors.copy(
                accentArgb = 0x00123456L, // missing alpha
                surfaceAlpha = 0.02f,
                blurIntensityDp = 99f
            ),
            typography = base.typography.copy(
                fontScale = 3.5f,
                letterSpacingEm = -0.5f
            ),
            componentStyle = base.componentStyle.copy(
                cornerRadiusDp = 120f,
                borderWidthDp = -2f,
                cardPaddingDp = 1f
            ),
            animation = base.animation.copy(
                speedMultiplier = 10f
            ),
            navigation = base.navigation.copy(
                hiddenBottomTabs = setOf(NavTabId.LIBRARY, NavTabId.PLAYER, NavTabId.EQUALIZER, NavTabId.VISUALS, NavTabId.STUDIO),
                hiddenDrawerRoutes = setOf("player", "library/songs", "settings", "ui_studio", "equalizer")
            ),
            screenLayouts = mapOf(
                CustomizableScreenId.NOW_PLAYING to ScreenLayoutConfig(
                    screen = CustomizableScreenId.NOW_PLAYING,
                    slots = listOf(
                        ScreenComponentSlot(UiComponentId.PLAYER_TRANSPORT_CONTROLS, visible = false, spacingAfterDp = 99),
                        ScreenComponentSlot(UiComponentId.PLAYER_SEEKBAR, visible = false, spacingAfterDp = -5)
                    )
                )
            )
        )

        val safe = broken.sanitized()
        assertEquals(0xFF123456L, safe.colors.accentArgb)
        assertEquals(0.25f, safe.colors.surfaceAlpha, 0.001f)
        assertEquals(36f, safe.colors.blurIntensityDp, 0.001f)
        assertEquals(1.32f, safe.typography.fontScale, 0.001f)
        assertEquals(-0.04f, safe.typography.letterSpacingEm, 0.001f)
        assertEquals(32f, safe.componentStyle.cornerRadiusDp, 0.001f)
        assertEquals(0f, safe.componentStyle.borderWidthDp, 0.001f)
        assertEquals(6f, safe.componentStyle.cardPaddingDp, 0.001f)
        assertEquals(2.0f, safe.animation.speedMultiplier, 0.001f)

        // Protected bottom tabs remain visible (>= 2 tabs)
        val visibleTabs = safe.navigation.visibleBottomTabs()
        assertTrue(visibleTabs.size >= 2)
        assertTrue(NavTabId.LIBRARY in visibleTabs)
        assertTrue(NavTabId.PLAYER in visibleTabs)

        // Protected drawer routes cannot be hidden
        assertFalse("settings" in safe.navigation.hiddenDrawerRoutes)
        assertFalse("ui_studio" in safe.navigation.hiddenDrawerRoutes)
        assertFalse("player" in safe.navigation.hiddenDrawerRoutes)
        assertFalse("library/songs" in safe.navigation.hiddenDrawerRoutes)
        assertTrue("equalizer" in safe.navigation.hiddenDrawerRoutes)

        // Protected Now Playing slots remain visible and missing slots get backfilled
        val npLayout = safe.layoutFor(CustomizableScreenId.NOW_PLAYING)
        assertTrue(npLayout.isVisible(UiComponentId.PLAYER_TRANSPORT_CONTROLS))
        assertTrue(npLayout.isVisible(UiComponentId.PLAYER_SEEKBAR))
        assertEquals(32, npLayout.slotFor(UiComponentId.PLAYER_TRANSPORT_CONTROLS)?.spacingAfterDp)
        assertEquals(0, npLayout.slotFor(UiComponentId.PLAYER_SEEKBAR)?.spacingAfterDp)
        assertEquals(UiComponentId.componentsFor(CustomizableScreenId.NOW_PLAYING).size, npLayout.slots.size)
    }

    @Test
    fun profileJsonCodecRoundTripsCustomProfileAndRejectsMalformedPayloads() {
        val base = UiDesignSystemDefaults.presetFor(UiDesignSystem.LIQUID_UI)
        val customized = base.copy(
            colors = base.colors.copy(
                customColorsEnabled = true,
                accentArgb = 0xFFFF5E8EL,
                surfaceAlpha = 0.68f
            ),
            typography = base.typography.copy(
                fontFamily = UiFontFamilyOption.MONOSPACE,
                fontScale = 1.12f,
                tabularNumerals = false
            ),
            componentStyle = base.componentStyle.copy(
                cornerRadiusDp = 24f,
                buttonStyle = UiButtonStyle.PILL,
                knobStyle = UiKnobStyle.NEON_GLOW,
                eqSliderStyle = UiEqSliderStyle.LIQUID_CAPSULE,
                preampPlacement = PreampPlacement.RIGHT,
                showNumericEqValues = false,
                compactDensity = true
            ),
            background = base.background.copy(
                mode = UiBackgroundMode.CUSTOM_IMAGE,
                customImageUri = "content://media/external/images/42",
                backdropAlpha = 0.35f
            ),
            animation = base.animation.copy(
                transitionCurve = UiTransitionCurve.SPRING,
                speedMultiplier = 1.4f
            ),
            navigation = base.navigation.copy(
                bottomTabOrder = listOf(NavTabId.PLAYER, NavTabId.LIBRARY, NavTabId.STUDIO, NavTabId.EQUALIZER, NavTabId.VISUALS),
                hiddenBottomTabs = setOf(NavTabId.VISUALS),
                navBarStyle = UiNavBarStyle.NEON_EDGE,
                navBarPosition = UiNavBarPosition.TOP,
                customTabLabels = mapOf(NavTabId.PLAYER to "Deck", NavTabId.STUDIO to "Theme"),
                drawerDestinationOrder = listOf("player", "equalizer", "settings")
            ),
            playerHero = base.playerHero.copy(
                presentationMode = HeroPresentationMode.HYBRID_OVERLAY,
                sizePreset = HeroSizePreset.WIDE,
                cornerRadiusDp = 28f,
                showOverlayHint = false
            ),
            screenLayouts = mapOf(
                CustomizableScreenId.GRAPHIC_EQ to ScreenLayoutConfig(
                    screen = CustomizableScreenId.GRAPHIC_EQ,
                    slots = listOf(
                        ScreenComponentSlot(UiComponentId.EQ_SPECTRUM_STRIP, true, ComponentSizePreset.EXPANDED, ComponentAlignment.CENTER, 16),
                        ScreenComponentSlot(UiComponentId.EQ_HEADER_AND_TABS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                        ScreenComponentSlot(UiComponentId.EQ_GRAPHIC_SLIDERS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 12),
                        ScreenComponentSlot(UiComponentId.EQ_CURVE_PREVIEW, false, ComponentSizePreset.COMPACT, ComponentAlignment.STRETCH, 8),
                        ScreenComponentSlot(UiComponentId.EQ_GAIN_RANGE, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 10),
                        ScreenComponentSlot(UiComponentId.EQ_PRESET_MANAGER, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 12)
                    )
                )
            )
        ).sanitized()

        val profile = UiProfile(
            id = "custom_1",
            name = "Cyber Liquid Rig",
            isBuiltIn = false,
            updatedAtEpochMs = 1_750_000_000_000L,
            config = customized
        )

        val exportedJson = UiProfileJsonCodec.exportProfileJson(profile)
        val parsedResult = UiProfileJsonCodec.parseProfileJson(exportedJson, assignedId = "imported_99")
        assertTrue("Expected valid parse result", parsedResult.isSuccess)
        val imported = parsedResult.getOrNull()
        assertNotNull(imported)
        assertEquals("Cyber Liquid Rig", imported?.name)
        assertFalse(imported?.isBuiltIn ?: true)
        assertEquals(customized, imported?.config)

        // Internal config round-trip
        val rawCfgJson = UiProfileJsonCodec.serializeConfigJson(customized)
        val decodedCfg = UiProfileJsonCodec.deserializeConfigJson(rawCfgJson)
        assertEquals(customized, decodedCfg)

        // Reject invalid payloads cleanly
        assertTrue(UiProfileJsonCodec.parseProfileJson("", "id1").isFailure)
        assertTrue(UiProfileJsonCodec.parseProfileJson("{not-json", "id2").isFailure)
        assertTrue(
            UiProfileJsonCodec.parseProfileJson(
                """{"schema":"other.app","schemaVersion":1,"config":{}}""",
                "id3"
            ).isFailure
        )
        assertTrue(
            UiProfileJsonCodec.parseProfileJson(
                """{"schema":"auralis.ui_profile.v1","schemaVersion":999,"config":{}}""",
                "id4"
            ).isFailure
        )
        assertNull(UiProfileJsonCodec.deserializeConfigJson("{bad json"))
    }
}
