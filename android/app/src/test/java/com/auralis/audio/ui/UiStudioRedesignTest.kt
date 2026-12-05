package com.auralis.audio.ui

import com.auralis.audio.data.local.db.UiProfileJsonCodec
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.HeroPresentationMode
import com.auralis.audio.domain.model.HeroSizePreset
import com.auralis.audio.domain.model.NavTabId
import com.auralis.audio.domain.model.PreampPlacement
import com.auralis.audio.domain.model.UiButtonStyle
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.domain.model.UiFontFamilyOption
import com.auralis.audio.domain.model.UiKnobStyle
import com.auralis.audio.domain.model.UiProfile
import com.auralis.audio.domain.model.UiTransitionCurve
import com.auralis.audio.ui.design.AuralisColorResolver
import com.auralis.audio.ui.studio.StudioComponentCategory
import com.auralis.audio.ui.studio.StudioEditMode
import com.auralis.audio.ui.studio.StudioSection
import com.auralis.audio.ui.studio.StudioSettingId
import com.auralis.audio.ui.studio.UiStudioChangeDescriber
import com.auralis.audio.ui.studio.UiStudioSettingRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiStudioRedesignTest {

    @Test
    fun registryCoversAllSettingIdsWithoutDuplicatesOrBlankCopy() {
        val registeredIds = UiStudioSettingRegistry.allSettings.map { it.id }
        assertEquals(
            "Every StudioSettingId must be registered once",
            StudioSettingId.entries.toSet(),
            registeredIds.toSet()
        )
        assertEquals(
            "Duplicate StudioSettingId entries detected",
            registeredIds.size,
            registeredIds.distinct().size
        )

        UiStudioSettingRegistry.allSettings.forEach { def ->
            assertTrue("Missing title for ${def.id}", def.title.isNotBlank())
            assertTrue("Missing description for ${def.id}", def.description.isNotBlank())
            assertTrue("Missing affectedComponentsSummary for ${def.id}", def.affectedComponentsSummary.isNotBlank())
            assertTrue("Missing affectedScreens for ${def.id}", def.affectedScreens.isNotEmpty())
            assertTrue("Missing keywords for ${def.id}", def.keywords.isNotEmpty())
        }
    }

    @Test
    fun globalSearchMatchesTitlesKeywordsComponentsAndScreensWithRoutingMetadata() {
        val config = UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS)

        val playButtonResults = UiStudioSettingRegistry.search("play button", config, includeAdvanced = true)
        assertTrue(
            "Expected Play Button style in search results",
            playButtonResults.any { it.definition.id == StudioSettingId.PRIMARY_BUTTON_STYLE }
        )
        val playMatch = playButtonResults.first { it.definition.id == StudioSettingId.PRIMARY_BUTTON_STYLE }
        assertEquals(StudioSection.COMPONENTS, playMatch.definition.section)
        assertEquals(StudioComponentCategory.BUTTONS, playMatch.definition.componentCategory)
        assertEquals(CustomizableScreenId.NOW_PLAYING.displayName, playMatch.groupLabel)

        val opacityResults = UiStudioSettingRegistry.search("opacity", config, includeAdvanced = true)
        assertTrue(opacityResults.any { it.definition.id == StudioSettingId.SURFACE_OPACITY })

        val preampResults = UiStudioSettingRegistry.search("preamp", config, includeAdvanced = true)
        assertTrue(preampResults.any { it.definition.id == StudioSettingId.EQ_PREAMP_PLACEMENT })

        val drawerResults = UiStudioSettingRegistry.search("hamburger menu", config, includeAdvanced = true)
        assertTrue(drawerResults.any { it.definition.id == StudioSettingId.DRAWER_MENU_CONFIG })

        val multiTokenResults = UiStudioSettingRegistry.search("rotary knob", config, includeAdvanced = true)
        assertEquals(StudioSettingId.ROTARY_KNOB_STYLE, multiTokenResults.first().definition.id)

        assertTrue(UiStudioSettingRegistry.search("   ", config).isEmpty())
    }

    @Test
    fun beginnerModeHidesAdvancedControlsNonDestructivelyAndPreservesAllUiConfigValues() {
        val base = UiDesignSystemDefaults.presetFor(UiDesignSystem.NEON_FLOW)
        val advancedCustomized = base.copy(
            colors = base.colors.copy(
                customColorsEnabled = true,
                blurIntensityDp = 28f,
                buttonContainerArgb = 0xFFFF2E63L,
                buttonContentArgb = 0xFFFFFFFFL
            ),
            typography = base.typography.copy(
                letterSpacingEm = 0.08f,
                tabularNumerals = false
            ),
            componentStyle = base.componentStyle.copy(
                borderWidthDp = 2.4f,
                shadowElevationDp = 12f,
                cardPaddingDp = 18f,
                sectionSpacingDp = 16f,
                preampPlacement = PreampPlacement.RIGHT,
                showNumericEqValues = false
            ),
            animation = base.animation.copy(
                transitionCurve = UiTransitionCurve.SPRING,
                speedMultiplier = 1.6f,
                audioReactiveGlow = true
            )
        ).sanitized()

        // Beginner mode filters out advanced entries cleanly
        val beginnerSettings = StudioSection.entries.flatMap { section ->
            UiStudioSettingRegistry.settingsForSection(section, StudioEditMode.BEGINNER)
        }
        val advancedSettings = StudioSection.entries.flatMap { section ->
            UiStudioSettingRegistry.settingsForSection(section, StudioEditMode.ADVANCED)
        }
        assertTrue(beginnerSettings.isNotEmpty())
        assertTrue(advancedSettings.size > beginnerSettings.size)
        assertTrue(beginnerSettings.none { it.isAdvanced })

        // Beginner search excludes advanced-only controls unless Advanced mode is enabled
        val beginnerPreamp = UiStudioSettingRegistry.search("preamp layout", advancedCustomized, includeAdvanced = false)
        assertTrue(beginnerPreamp.none { it.definition.isAdvanced })
        val advancedPreamp = UiStudioSettingRegistry.search("preamp layout", advancedCustomized, includeAdvanced = true)
        assertTrue(advancedPreamp.any { it.definition.id == StudioSettingId.EQ_PREAMP_PLACEMENT })

        // Saving/serializing a config edited with advanced values preserves every advanced property even if mode toggles
        val serialized = UiProfileJsonCodec.serializeConfigJson(advancedCustomized)
        val restored = UiProfileJsonCodec.deserializeConfigJson(serialized)
        assertEquals(advancedCustomized, restored)
    }

    @Test
    fun perSettingResetTargetsOnlyThatSettingWithoutOverwritingOtherCustomizations() {
        val base = UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS)
        val edited = base.copy(
            colors = base.colors.copy(
                customColorsEnabled = true,
                surfaceAlpha = 0.42f,
                accentArgb = 0xFFFF5E8EL
            ),
            componentStyle = base.componentStyle.copy(
                cornerRadiusDp = 26f,
                buttonStyle = UiButtonStyle.PILL,
                knobStyle = UiKnobStyle.NEON_GLOW
            ),
            playerHero = base.playerHero.copy(
                presentationMode = HeroPresentationMode.ALWAYS_VISUALIZER,
                sizePreset = HeroSizePreset.WIDE
            )
        ).sanitized()

        val cornerResetDef = UiStudioSettingRegistry.byId(StudioSettingId.CARD_CORNER_RADIUS)
        assertNotNull(cornerResetDef)
        val afterCornerReset = cornerResetDef!!.resetAction(edited).sanitized()

        assertEquals(base.componentStyle.cornerRadiusDp, afterCornerReset.componentStyle.cornerRadiusDp, 0.01f)
        // Other settings must remain intact
        assertEquals(0.42f, afterCornerReset.colors.surfaceAlpha, 0.01f)
        assertEquals(0xFFFF5E8EL, afterCornerReset.colors.accentArgb)
        assertEquals(UiButtonStyle.PILL, afterCornerReset.componentStyle.buttonStyle)
        assertEquals(HeroPresentationMode.ALWAYS_VISUALIZER, afterCornerReset.playerHero.presentationMode)
    }

    @Test
    fun changeDescriberEmitsPlainLanguageDescriptionsForEdits() {
        val base = UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS)
        assertNull(UiStudioChangeDescriber.describeChange(base, base))

        val fontEdited = base.copy(
            typography = base.typography.copy(fontFamily = UiFontFamilyOption.MONOSPACE, fontScale = 1.15f)
        )
        val fontMsg = UiStudioChangeDescriber.describeChange(base, fontEdited)
        assertNotNull(fontMsg)
        assertTrue(
            "Expected typography description to include font displayName '${UiFontFamilyOption.MONOSPACE.displayName}', was: $fontMsg",
            fontMsg!!.contains(UiFontFamilyOption.MONOSPACE.displayName, ignoreCase = true)
        )
        assertTrue("Expected typography description to include 'typography', was: $fontMsg", fontMsg.contains("typography", ignoreCase = true))
        assertTrue("Expected typography description to include '1.15x', was: $fontMsg", fontMsg.contains("1.15x"))

        val navEdited = base.copy(
            navigation = base.navigation.copy(bottomTabOrder = listOf(NavTabId.PLAYER, NavTabId.LIBRARY, NavTabId.EQUALIZER, NavTabId.VISUALS, NavTabId.STUDIO))
        )
        val navMsg = UiStudioChangeDescriber.describeChange(base, navEdited)
        assertNotNull(navMsg)
        assertTrue("Expected navigation description to mention 'navigation', was: $navMsg", navMsg!!.contains("navigation", ignoreCase = true))
        assertTrue("Expected navigation description to mention 'tabs', was: $navMsg", navMsg.contains("tabs", ignoreCase = true))
    }

    @Test
    fun semanticColorResolverGuaranteesWcagContrastAcrossAllDesignSystemsThemesAndPresets() {
        UiDesignSystem.entries.forEach { system ->
            val presetConfig = UiDesignSystemDefaults.presetFor(system)
            listOf(true, false).forEach { darkTheme ->
                AccentColorPreset.entries.forEach { accentPreset ->
                    val resolved = AuralisColorResolver.resolve(
                        uiConfig = presetConfig,
                        useDarkTheme = darkTheme,
                        dynamicAccentEnabled = false,
                        manualAccentPreset = accentPreset,
                        extractedAccentPalette = null
                    )

                    val textContrast = AuralisColorResolver.contrastRatio(resolved.primaryTextArgb, resolved.cardBackgroundArgb)
                    val secondaryTextContrast = AuralisColorResolver.contrastRatio(resolved.secondaryTextArgb, resolved.cardBackgroundArgb)
                    val buttonContrast = AuralisColorResolver.contrastRatio(resolved.buttonContentArgb, resolved.buttonBackgroundArgb)
                    val primaryIconContrast = AuralisColorResolver.contrastRatio(resolved.primaryIconArgb, resolved.cardBackgroundArgb)
                    val secondaryIconContrast = AuralisColorResolver.contrastRatio(resolved.secondaryIconArgb, resolved.cardBackgroundArgb)
                    val disabledContrast = AuralisColorResolver.contrastRatio(resolved.disabledStateArgb, resolved.cardBackgroundArgb)
                    val selectedContrast = AuralisColorResolver.contrastRatio(resolved.selectedStateArgb, resolved.cardBackgroundArgb)

                    assertTrue(
                        "Primary text contrast too low for $system (dark=$darkTheme, accent=$accentPreset): $textContrast",
                        textContrast >= 4.5
                    )
                    assertTrue(
                        "Secondary text contrast too low for $system (dark=$darkTheme, accent=$accentPreset): $secondaryTextContrast",
                        secondaryTextContrast >= 4.5
                    )
                    assertTrue(
                        "Button content contrast too low for $system (dark=$darkTheme, accent=$accentPreset): $buttonContrast",
                        buttonContrast >= 4.5
                    )
                    assertTrue(
                        "Primary icon contrast too low for $system (dark=$darkTheme): $primaryIconContrast",
                        primaryIconContrast >= 4.5
                    )
                    assertTrue(
                        "Secondary icon contrast too low for $system (dark=$darkTheme): $secondaryIconContrast",
                        secondaryIconContrast >= 3.5
                    )
                    assertTrue(
                        "Disabled state contrast too low for $system (dark=$darkTheme): $disabledContrast",
                        disabledContrast >= 3.0
                    )
                    assertTrue(
                        "Selected state contrast too low for $system (dark=$darkTheme, accent=$accentPreset): $selectedContrast",
                        selectedContrast >= 3.0
                    )
                }
            }
        }
    }

    @Test
    fun semanticColorResolverRecoversSafeContrastFromAdversarialCustomPalettes() {
        val base = UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS)
        // Adversarial dark theme: black text on near-black card, black icon on black button, zero-contrast disabled state
        val brokenDark = base.copy(
            colors = base.colors.copy(
                customColorsEnabled = true,
                backgroundArgb = 0xFF050505L,
                surfaceArgb = 0xFF0A0A0AL,
                primaryTextArgb = 0xFF000000L,
                secondaryTextArgb = 0xFF0B0B0BL,
                buttonContainerArgb = 0xFF000000L,
                buttonContentArgb = 0xFF050505L,
                inactiveStateArgb = 0xFF0C0C0CL,
                activeStateArgb = 0xFF101010L
            )
        )
        val resolvedDark = AuralisColorResolver.resolve(brokenDark, useDarkTheme = true)
        assertTrue(AuralisColorResolver.contrastRatio(resolvedDark.primaryTextArgb, resolvedDark.cardBackgroundArgb) >= 4.5)
        assertTrue(AuralisColorResolver.contrastRatio(resolvedDark.secondaryTextArgb, resolvedDark.cardBackgroundArgb) >= 4.5)
        assertTrue(AuralisColorResolver.contrastRatio(resolvedDark.buttonContentArgb, resolvedDark.buttonBackgroundArgb) >= 4.5)
        assertTrue(AuralisColorResolver.contrastRatio(resolvedDark.disabledStateArgb, resolvedDark.cardBackgroundArgb) >= 3.0)
        assertTrue(AuralisColorResolver.contrastRatio(resolvedDark.selectedStateArgb, resolvedDark.cardBackgroundArgb) >= 3.0)

        // Adversarial light theme: white text on white button
        val brokenLightButton = base.copy(
            colors = base.colors.copy(
                customColorsEnabled = true,
                buttonContainerArgb = 0xFFFFFFFFL,
                buttonContentArgb = 0xFFFEFEFEL
            )
        )
        val resolvedLight = AuralisColorResolver.resolve(brokenLightButton, useDarkTheme = false)
        assertTrue(AuralisColorResolver.contrastRatio(resolvedLight.buttonContentArgb, resolvedLight.buttonBackgroundArgb) >= 4.5)
    }

    @Test
    fun nowPlayingAlwaysMaintainsHeroFirstProtectedControlsAndTwelveScreensAndDefaultTabs() {
        val defaultConfig = UiConfig().sanitized()
        assertEquals(
            listOf(NavTabId.HOME, NavTabId.LIBRARY, NavTabId.PLAYER, NavTabId.AUDIO, NavTabId.SETTINGS),
            defaultConfig.navigation.visibleBottomTabs()
        )
        assertEquals(12, CustomizableScreenId.entries.size)
        val npSlots = defaultConfig.layoutFor(CustomizableScreenId.NOW_PLAYING).slots
        assertEquals(UiComponentId.PLAYER_HERO_STAGE, npSlots.first().componentId)
        assertTrue(defaultConfig.layoutFor(CustomizableScreenId.NOW_PLAYING).isVisible(UiComponentId.PLAYER_TRACK_INFO))
        assertTrue(defaultConfig.layoutFor(CustomizableScreenId.NOW_PLAYING).isVisible(UiComponentId.PLAYER_SEEKBAR))
        assertTrue(defaultConfig.layoutFor(CustomizableScreenId.NOW_PLAYING).isVisible(UiComponentId.PLAYER_TRANSPORT_CONTROLS))

        val roundTripProfile = UiProfile(
            id = "test_studio_2",
            name = "Studio 2.0 Verified",
            isBuiltIn = false,
            updatedAtEpochMs = 1_760_000_000_000L,
            config = defaultConfig
        )
        val json = UiProfileJsonCodec.exportProfileJson(roundTripProfile)
        val imported = UiProfileJsonCodec.parseProfileJson(json, assignedId = "assigned").getOrNull()
        assertNotNull(imported)
        assertEquals(defaultConfig, imported!!.config)
    }
}
