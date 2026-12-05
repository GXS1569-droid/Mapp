package com.auralis.audio.domain.model

object UiDesignSystemDefaults {

    const val ID_MODERN_GLASS = "builtin_modern_glass"
    const val ID_MINIMAL_FUSION = "builtin_minimal_fusion"
    const val ID_NEON_FLOW = "builtin_neon_flow"
    const val ID_LIQUID_UI = "builtin_liquid_ui"

    val BUILT_IN_IDS: Set<String> = setOf(
        ID_MODERN_GLASS,
        ID_MINIMAL_FUSION,
        ID_NEON_FLOW,
        ID_LIQUID_UI
    )

    fun profileIdFor(system: UiDesignSystem): String = when (system) {
        UiDesignSystem.MODERN_GLASS -> ID_MODERN_GLASS
        UiDesignSystem.MINIMAL_FUSION -> ID_MINIMAL_FUSION
        UiDesignSystem.NEON_FLOW -> ID_NEON_FLOW
        UiDesignSystem.LIQUID_UI -> ID_LIQUID_UI
    }

    fun builtInProfiles(nowEpochMs: Long = 1_700_000_000_000L): List<UiProfile> = listOf(
        UiProfile(
            id = ID_MODERN_GLASS,
            name = "Modern Glass",
            isBuiltIn = true,
            updatedAtEpochMs = nowEpochMs,
            config = presetFor(UiDesignSystem.MODERN_GLASS)
        ),
        UiProfile(
            id = ID_MINIMAL_FUSION,
            name = "Minimal Fusion",
            isBuiltIn = true,
            updatedAtEpochMs = nowEpochMs,
            config = presetFor(UiDesignSystem.MINIMAL_FUSION)
        ),
        UiProfile(
            id = ID_NEON_FLOW,
            name = "Neon Flow",
            isBuiltIn = true,
            updatedAtEpochMs = nowEpochMs,
            config = presetFor(UiDesignSystem.NEON_FLOW)
        ),
        UiProfile(
            id = ID_LIQUID_UI,
            name = "Liquid UI",
            isBuiltIn = true,
            updatedAtEpochMs = nowEpochMs,
            config = presetFor(UiDesignSystem.LIQUID_UI)
        )
    )

    fun presetFor(system: UiDesignSystem): UiConfig {
        val raw = when (system) {
            UiDesignSystem.MODERN_GLASS -> UiConfig(
                designSystem = UiDesignSystem.MODERN_GLASS,
                colors = UiColorsConfig(
                    customColorsEnabled = false,
                    accentArgb = 0xFF7AD7FFL,
                    secondaryAccentArgb = 0xFF88A4FFL,
                    backgroundArgb = 0xFF070B12L,
                    surfaceArgb = 0xFF121A26L,
                    surfaceVariantArgb = 0xFF1A2535L,
                    primaryTextArgb = 0xFFF2F6FFL,
                    secondaryTextArgb = 0xFF9FB0C8L,
                    buttonContainerArgb = 0xFF7AD7FFL,
                    buttonContentArgb = 0xFF04141EL,
                    activeStateArgb = 0xFF7AD7FFL,
                    inactiveStateArgb = 0xFF77869BL,
                    borderArgb = 0xFF394B63L,
                    gradientStartArgb = 0xFF0E1B2EL,
                    gradientEndArgb = 0xFF06090FL,
                    surfaceAlpha = 0.72f,
                    blurIntensityDp = 22f
                ),
                typography = UiTypographyConfig(
                    fontFamily = UiFontFamilyOption.SANS_SERIF,
                    fontScale = 1.0f,
                    weightPreset = UiFontWeightPreset.REGULAR,
                    letterSpacingEm = 0.01f,
                    tabularNumerals = true
                ),
                componentStyle = UiComponentStyleConfig(
                    cornerRadiusDp = 18f,
                    borderWidthDp = 1.0f,
                    shadowElevationDp = 8f,
                    cardPaddingDp = 14f,
                    sectionSpacingDp = 12f,
                    buttonStyle = UiButtonStyle.GLASS,
                    iconStyle = UiIconStyle.OUTLINED,
                    knobStyle = UiKnobStyle.GLASS,
                    eqSliderStyle = UiEqSliderStyle.HARDWARE_RAIL,
                    preampPlacement = PreampPlacement.LEFT,
                    showNumericEqValues = true,
                    compactDensity = false
                ),
                background = UiBackgroundConfig(
                    mode = UiBackgroundMode.ALBUM_ART,
                    audioReactiveTint = true,
                    backdropAlpha = 0.28f,
                    backdropBlurDp = 44f
                ),
                animation = UiAnimationConfig(
                    enabled = true,
                    speedMultiplier = 1.0f,
                    transitionCurve = UiTransitionCurve.SMOOTH,
                    audioReactiveGlow = true
                ),
                navigation = UiNavigationConfig(
                    bottomTabOrder = defaultBottomTabs(),
                    hiddenBottomTabs = defaultHiddenTabs(),
                    showNavLabels = true,
                    navBarStyle = UiNavBarStyle.GLASS_FLOAT,
                    navBarPosition = UiNavBarPosition.BOTTOM
                ),
                playerHero = PlayerHeroConfig(
                    presentationMode = HeroPresentationMode.FOLLOW_SWITCH,
                    sizePreset = HeroSizePreset.STANDARD,
                    cornerRadiusDp = 22f,
                    showOverlayHint = true,
                    expandOnTap = true,
                    showBorder = true,
                    artVisSwitchStyle = ArtVisSwitchStyle.PILL
                )
            )

            UiDesignSystem.MINIMAL_FUSION -> UiConfig(
                designSystem = UiDesignSystem.MINIMAL_FUSION,
                colors = UiColorsConfig(
                    customColorsEnabled = false,
                    accentArgb = 0xFFE6ECF5L,
                    secondaryAccentArgb = 0xFF94A3B8L,
                    backgroundArgb = 0xFF090A0CL,
                    surfaceArgb = 0xFF0F1115L,
                    surfaceVariantArgb = 0xFF171A20L,
                    primaryTextArgb = 0xFFF6F7F9L,
                    secondaryTextArgb = 0xFF8B93A1L,
                    buttonContainerArgb = 0xFFE6ECF5L,
                    buttonContentArgb = 0xFF0A0B0EL,
                    activeStateArgb = 0xFFFFFFFFL,
                    inactiveStateArgb = 0xFF646C79L,
                    borderArgb = 0xFF262A33L,
                    gradientStartArgb = 0xFF090A0CL,
                    gradientEndArgb = 0xFF090A0CL,
                    surfaceAlpha = 0.98f,
                    blurIntensityDp = 0f
                ),
                typography = UiTypographyConfig(
                    fontFamily = UiFontFamilyOption.SANS_SERIF,
                    fontScale = 0.96f,
                    weightPreset = UiFontWeightPreset.LIGHT,
                    letterSpacingEm = 0.02f,
                    tabularNumerals = true
                ),
                componentStyle = UiComponentStyleConfig(
                    cornerRadiusDp = 4f,
                    borderWidthDp = 0.8f,
                    shadowElevationDp = 0f,
                    cardPaddingDp = 10f,
                    sectionSpacingDp = 10f,
                    buttonStyle = UiButtonStyle.OUTLINED,
                    iconStyle = UiIconStyle.SHARP,
                    knobStyle = UiKnobStyle.MINIMAL,
                    eqSliderStyle = UiEqSliderStyle.MINIMAL_LINE,
                    preampPlacement = PreampPlacement.LEFT,
                    showNumericEqValues = true,
                    compactDensity = true
                ),
                background = UiBackgroundConfig(
                    mode = UiBackgroundMode.SOLID,
                    audioReactiveTint = false,
                    backdropAlpha = 0.10f,
                    backdropBlurDp = 0f
                ),
                animation = UiAnimationConfig(
                    enabled = true,
                    speedMultiplier = 1.35f,
                    transitionCurve = UiTransitionCurve.SNAPPY,
                    audioReactiveGlow = false
                ),
                navigation = UiNavigationConfig(
                    bottomTabOrder = defaultBottomTabs(),
                    hiddenBottomTabs = defaultHiddenTabs(),
                    showNavLabels = true,
                    navBarStyle = UiNavBarStyle.MINIMAL_HAIRLINE,
                    navBarPosition = UiNavBarPosition.BOTTOM
                ),
                playerHero = PlayerHeroConfig(
                    presentationMode = HeroPresentationMode.FOLLOW_SWITCH,
                    sizePreset = HeroSizePreset.STANDARD,
                    cornerRadiusDp = 4f,
                    showOverlayHint = true,
                    expandOnTap = true,
                    showBorder = true,
                    artVisSwitchStyle = ArtVisSwitchStyle.MINIMAL_TEXT
                )
            )

            UiDesignSystem.NEON_FLOW -> UiConfig(
                designSystem = UiDesignSystem.NEON_FLOW,
                colors = UiColorsConfig(
                    customColorsEnabled = false,
                    accentArgb = 0xFF2BFF7CL,
                    secondaryAccentArgb = 0xFF00E5FFL,
                    backgroundArgb = 0xFF040508L,
                    surfaceArgb = 0xFF0B0E16L,
                    surfaceVariantArgb = 0xFF131826L,
                    primaryTextArgb = 0xFFEFF8FFL,
                    secondaryTextArgb = 0xFF8DA2C0L,
                    buttonContainerArgb = 0xFF2BFF7CL,
                    buttonContentArgb = 0xFF03140AL,
                    activeStateArgb = 0xFF2BFF7CL,
                    inactiveStateArgb = 0xFF5D6C85L,
                    borderArgb = 0xFF214A3BL,
                    gradientStartArgb = 0xFF091B24L,
                    gradientEndArgb = 0xFF040508L,
                    surfaceAlpha = 0.90f,
                    blurIntensityDp = 12f
                ),
                typography = UiTypographyConfig(
                    fontFamily = UiFontFamilyOption.MONOSPACE,
                    fontScale = 1.0f,
                    weightPreset = UiFontWeightPreset.BOLD,
                    letterSpacingEm = 0.03f,
                    tabularNumerals = true
                ),
                componentStyle = UiComponentStyleConfig(
                    cornerRadiusDp = 12f,
                    borderWidthDp = 1.3f,
                    shadowElevationDp = 6f,
                    cardPaddingDp = 12f,
                    sectionSpacingDp = 12f,
                    buttonStyle = UiButtonStyle.FILLED,
                    iconStyle = UiIconStyle.SHARP,
                    knobStyle = UiKnobStyle.NEON_GLOW,
                    eqSliderStyle = UiEqSliderStyle.NEON_BAR,
                    preampPlacement = PreampPlacement.LEFT,
                    showNumericEqValues = true,
                    compactDensity = false
                ),
                background = UiBackgroundConfig(
                    mode = UiBackgroundMode.GRADIENT,
                    audioReactiveTint = true,
                    backdropAlpha = 0.25f,
                    backdropBlurDp = 24f
                ),
                animation = UiAnimationConfig(
                    enabled = true,
                    speedMultiplier = 1.2f,
                    transitionCurve = UiTransitionCurve.SNAPPY,
                    audioReactiveGlow = true
                ),
                navigation = UiNavigationConfig(
                    bottomTabOrder = defaultBottomTabs(),
                    hiddenBottomTabs = defaultHiddenTabs(),
                    showNavLabels = true,
                    navBarStyle = UiNavBarStyle.NEON_EDGE,
                    navBarPosition = UiNavBarPosition.BOTTOM
                ),
                playerHero = PlayerHeroConfig(
                    presentationMode = HeroPresentationMode.FOLLOW_SWITCH,
                    sizePreset = HeroSizePreset.STANDARD,
                    cornerRadiusDp = 14f,
                    showOverlayHint = true,
                    expandOnTap = true,
                    showBorder = true,
                    artVisSwitchStyle = ArtVisSwitchStyle.PILL
                )
            )

            UiDesignSystem.LIQUID_UI -> UiConfig(
                designSystem = UiDesignSystem.LIQUID_UI,
                colors = UiColorsConfig(
                    customColorsEnabled = false,
                    accentArgb = 0xFFA78BFAL,
                    secondaryAccentArgb = 0xFF38BDF8L,
                    backgroundArgb = 0xFF070814L,
                    surfaceArgb = 0xFF14172BL,
                    surfaceVariantArgb = 0xFF1E223FL,
                    primaryTextArgb = 0xFFF5F3FFL,
                    secondaryTextArgb = 0xFFA5B0D6L,
                    buttonContainerArgb = 0xFFA78BFAL,
                    buttonContentArgb = 0xFF130B29L,
                    activeStateArgb = 0xFF38BDF8L,
                    inactiveStateArgb = 0xFF6B7399L,
                    borderArgb = 0xFF363C66L,
                    gradientStartArgb = 0xFF211642L,
                    gradientEndArgb = 0xFF081426L,
                    surfaceAlpha = 0.80f,
                    blurIntensityDp = 26f
                ),
                typography = UiTypographyConfig(
                    fontFamily = UiFontFamilyOption.ROUNDED,
                    fontScale = 1.02f,
                    weightPreset = UiFontWeightPreset.REGULAR,
                    letterSpacingEm = 0.0f,
                    tabularNumerals = true
                ),
                componentStyle = UiComponentStyleConfig(
                    cornerRadiusDp = 26f,
                    borderWidthDp = 1.0f,
                    shadowElevationDp = 10f,
                    cardPaddingDp = 14f,
                    sectionSpacingDp = 14f,
                    buttonStyle = UiButtonStyle.PILL,
                    iconStyle = UiIconStyle.ROUNDED,
                    knobStyle = UiKnobStyle.LIQUID,
                    eqSliderStyle = UiEqSliderStyle.LIQUID_CAPSULE,
                    preampPlacement = PreampPlacement.LEFT,
                    showNumericEqValues = true,
                    compactDensity = false
                ),
                background = UiBackgroundConfig(
                    mode = UiBackgroundMode.GRADIENT,
                    audioReactiveTint = true,
                    backdropAlpha = 0.34f,
                    backdropBlurDp = 42f
                ),
                animation = UiAnimationConfig(
                    enabled = true,
                    speedMultiplier = 0.9f,
                    transitionCurve = UiTransitionCurve.SPRING,
                    audioReactiveGlow = true
                ),
                navigation = UiNavigationConfig(
                    bottomTabOrder = defaultBottomTabs(),
                    hiddenBottomTabs = defaultHiddenTabs(),
                    showNavLabels = true,
                    navBarStyle = UiNavBarStyle.LIQUID_CAPSULE,
                    navBarPosition = UiNavBarPosition.FLOATING
                ),
                playerHero = PlayerHeroConfig(
                    presentationMode = HeroPresentationMode.FOLLOW_SWITCH,
                    sizePreset = HeroSizePreset.STANDARD,
                    cornerRadiusDp = 28f,
                    showOverlayHint = true,
                    expandOnTap = true,
                    showBorder = true,
                    artVisSwitchStyle = ArtVisSwitchStyle.PILL
                )
            )
        }
        return raw.sanitized()
    }

    fun defaultBottomTabs(): List<NavTabId> = listOf(
        NavTabId.HOME,
        NavTabId.LIBRARY,
        NavTabId.PLAYER,
        NavTabId.AUDIO,
        NavTabId.SETTINGS
    )

    fun defaultHiddenTabs(): Set<NavTabId> = setOf(
        NavTabId.EQUALIZER,
        NavTabId.VISUALS,
        NavTabId.STUDIO
    )

    fun defaultLayoutFor(
        screen: CustomizableScreenId,
        designSystem: UiDesignSystem
    ): List<ScreenComponentSlot> {
        val spacing = when (designSystem) {
            UiDesignSystem.MINIMAL_FUSION -> 8
            UiDesignSystem.LIQUID_UI -> 14
            else -> 12
        }
        return when (screen) {
            CustomizableScreenId.NOW_PLAYING -> listOf(
                // MANDATORY DEFAULT ORDER across ALL 4 Design Systems:
                // Hero Visualization/Artwork Panel sits directly below Now Playing Header,
                // followed by Track Info, Format/EQ Badges, Live Spectrum, Seekbar,
                // Transport Controls, Secondary Action Dock, and Library Prompt (when empty).
                ScreenComponentSlot(
                    componentId = UiComponentId.PLAYER_HERO_STAGE,
                    visible = true,
                    sizePreset = ComponentSizePreset.STANDARD,
                    alignment = ComponentAlignment.CENTER,
                    spacingAfterDp = spacing
                ),
                ScreenComponentSlot(UiComponentId.PLAYER_TRACK_INFO, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 6),
                ScreenComponentSlot(UiComponentId.PLAYER_AUDIO_BADGES, true, ComponentSizePreset.STANDARD, ComponentAlignment.START, spacing),
                ScreenComponentSlot(UiComponentId.PLAYER_SPECTRUM_STRIP, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PLAYER_SEEKBAR, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PLAYER_TRANSPORT_CONTROLS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PLAYER_ACTION_DOCK, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PLAYER_LIBRARY_PROMPT, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8)
            )

            CustomizableScreenId.LIBRARY -> listOf(
                ScreenComponentSlot(UiComponentId.LIB_CATEGORY_TABS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.LIB_SEARCH_AND_SORT, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.LIB_QUICK_ACTIONS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.LIB_CONTENT_LIST, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8)
            )

            CustomizableScreenId.NAVIGATION_DRAWER -> listOf(
                ScreenComponentSlot(UiComponentId.DRAWER_BRAND_HEADER, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.DRAWER_NOW_PLAYING_CARD, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.DRAWER_NAV_ITEMS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8)
            )

            CustomizableScreenId.MINI_PLAYER -> listOf(
                ScreenComponentSlot(UiComponentId.MINI_PROGRESS_BAR, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 0),
                ScreenComponentSlot(UiComponentId.MINI_ARTWORK, true, ComponentSizePreset.STANDARD, ComponentAlignment.CENTER, 8),
                ScreenComponentSlot(UiComponentId.MINI_TRACK_INFO, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.MINI_PREV_BUTTON, designSystem != UiDesignSystem.MINIMAL_FUSION, ComponentSizePreset.COMPACT, ComponentAlignment.CENTER, 4),
                ScreenComponentSlot(UiComponentId.MINI_PLAY_PAUSE_BUTTON, true, ComponentSizePreset.STANDARD, ComponentAlignment.CENTER, 4),
                ScreenComponentSlot(UiComponentId.MINI_NEXT_BUTTON, true, ComponentSizePreset.STANDARD, ComponentAlignment.CENTER, 0)
            )

            CustomizableScreenId.BOTTOM_NAVIGATION -> listOf(
                ScreenComponentSlot(UiComponentId.NAV_TAB_BAR, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 0)
            )

            CustomizableScreenId.GRAPHIC_EQ -> listOf(
                ScreenComponentSlot(UiComponentId.EQ_HEADER_AND_TABS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.EQ_GRAPHIC_SLIDERS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.EQ_CURVE_PREVIEW, designSystem == UiDesignSystem.NEON_FLOW, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.EQ_SPECTRUM_STRIP, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.EQ_GAIN_RANGE, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.EQ_PRESET_MANAGER, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing)
            )

            CustomizableScreenId.PARAMETRIC_EQ -> listOf(
                ScreenComponentSlot(UiComponentId.PEQ_HEADER_AND_TABS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PEQ_FREQUENCY_GRAPH, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PEQ_BAND_SELECTOR, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PEQ_BAND_KNOBS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PEQ_FILTER_CHIPS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.PEQ_PRESET_MANAGER, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing)
            )

            CustomizableScreenId.TONE -> listOf(
                ScreenComponentSlot(UiComponentId.TONE_HEADER_AND_TABS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.TONE_ROTARY_DIALS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.TONE_DSP_SHELVES, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing)
            )

            CustomizableScreenId.EFFECTS -> listOf(
                ScreenComponentSlot(UiComponentId.FX_HEADER_AND_TABS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.FX_GAIN_STAGE, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.FX_STEREO_MATRIX, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.FX_COMPRESSOR, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.FX_REVERB, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.FX_LIMITER, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.FX_DIAGNOSTICS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.FX_PRESET_MANAGER, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing)
            )

            CustomizableScreenId.VISUALIZER_BROWSER -> listOf(
                ScreenComponentSlot(UiComponentId.VIS_BROWSER_SEARCH, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.VIS_BROWSER_CATEGORIES, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.VIS_BROWSER_PRESETS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 10),
                ScreenComponentSlot(UiComponentId.VIS_BROWSER_GRID, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 10)
            )

            CustomizableScreenId.FULLSCREEN_VISUALIZER -> listOf(
                ScreenComponentSlot(UiComponentId.FS_VIS_TOP_HUD, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.FS_VIS_ENGINE_CONTROLS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8),
                ScreenComponentSlot(UiComponentId.FS_VIS_TRANSPORT_HUD, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, 8)
            )

            CustomizableScreenId.SETTINGS -> listOf(
                ScreenComponentSlot(UiComponentId.SETTINGS_UI_STUDIO_BANNER, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.SETTINGS_AUDIO_DSP, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.SETTINGS_VISUALS, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.SETTINGS_THEME_APPEARANCE, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.SETTINGS_LIBRARY, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing),
                ScreenComponentSlot(UiComponentId.SETTINGS_ABOUT, true, ComponentSizePreset.STANDARD, ComponentAlignment.STRETCH, spacing)
            )
        }
    }
}
