package com.auralis.audio.ui.studio

import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import kotlin.math.roundToInt

enum class StudioSection(
    val title: String,
    val shortTitle: String,
    val subtitle: String
) {
    OVERVIEW(
        title = "Overview",
        shortTitle = "Overview",
        subtitle = "Active theme summary, quick actions & recent edits"
    ),
    DESIGN_SYSTEMS(
        title = "Design Systems",
        shortTitle = "Designs",
        subtitle = "Switch between Auralis's 4 core visual architectures"
    ),
    LAYOUT_EDITOR(
        title = "Layout Editor",
        shortTitle = "Layout",
        subtitle = "Reorder, resize & toggle sections across 12 screens"
    ),
    COMPONENTS(
        title = "Components",
        shortTitle = "Components",
        subtitle = "Customize buttons, icons, cards, sliders, knobs & players"
    ),
    APPEARANCE(
        title = "Appearance",
        shortTitle = "Appearance",
        subtitle = "Semantic colors, contrast check, typography & backdrops"
    ),
    NAVIGATION(
        title = "Navigation",
        shortTitle = "Navigation",
        subtitle = "Configure bottom tabs, bar style & drawer menu"
    ),
    PROFILES(
        title = "Profiles",
        shortTitle = "Profiles",
        subtitle = "Save, switch, duplicate, rename & share JSON profiles"
    ),
    ADVANCED(
        title = "Advanced Settings",
        shortTitle = "Advanced",
        subtitle = "Precision geometry, motion physics & expert DSP layout"
    )
}

enum class StudioEditMode(val label: String, val description: String) {
    BEGINNER(
        label = "Beginner",
        description = "Shows essential, easy-to-understand visual controls with plain descriptions."
    ),
    ADVANCED(
        label = "Advanced",
        description = "Unlocks precision spacing, borders, shadows, specular blur, typography tracking, and motion curves."
    )
}

enum class StudioComponentCategory(
    val title: String,
    val description: String
) {
    BUTTONS("Buttons", "Play button shape, fill color & foreground contrast"),
    ICONS("Icons", "Icon styling, active tint & inactive icon contrast"),
    CARDS_SURFACES("Cards & Surfaces", "Panel roundness, translucency, borders & spacing"),
    SLIDERS("Sliders & Knobs", "Graphic EQ faders, rotary knobs & value readouts"),
    TEXT_TYPOGRAPHY("Text & Typography", "Font style, text size, weight & alignment"),
    NAVIGATION_ELEMENTS("Navigation Elements", "Tab bar dock material, placement & labels"),
    PLAYBACK_CONTROLS("Playback Controls", "Now Playing hero stage, transport deck & dock"),
    EQ_CONTROLS("EQ Controls", "Preamp fader placement, curve visibility & density"),
    VISUALIZATION_PANELS("Visualization Panels", "Hero stage mode, size, ART/VIS toggle & backdrop"),
    MINI_PLAYER("Mini-player", "Persistent playback bar density, controls & progress"),
    DRAWER_ELEMENTS("Drawer Elements", "Side drawer destination order, brand header & mini card")
}

enum class StudioSettingId {
    DESIGN_SYSTEM_PRESET,
    CUSTOM_COLORS_LOCK,
    PRIMARY_ACCENT_COLOR,
    SECONDARY_ACCENT_COLOR,
    BACKGROUND_COLOR,
    SURFACE_CARD_COLOR,
    ELEVATED_SURFACE_COLOR,
    PRIMARY_TEXT_COLOR,
    SECONDARY_TEXT_COLOR,
    BUTTON_BACKGROUND_COLOR,
    BUTTON_TEXT_COLOR,
    ACTIVE_STATE_COLOR,
    INACTIVE_STATE_COLOR,
    BORDER_COLOR,
    GRADIENT_COLORS,
    SURFACE_OPACITY,
    GLASS_SPECULAR_BLUR,
    FONT_FAMILY,
    FONT_SCALE,
    FONT_WEIGHT,
    LETTER_SPACING,
    TABULAR_NUMERALS,
    CARD_CORNER_RADIUS,
    BORDER_WIDTH,
    SHADOW_ELEVATION,
    CARD_PADDING,
    GLOBAL_SECTION_SPACING,
    COMPACT_DENSITY,
    PRIMARY_BUTTON_STYLE,
    ICON_STYLE,
    ROTARY_KNOB_STYLE,
    EQ_SLIDER_STYLE,
    EQ_PREAMP_PLACEMENT,
    EQ_NUMERIC_LABELS,
    BACKGROUND_MODE,
    CUSTOM_BACKDROP_IMAGE,
    BACKDROP_OPACITY,
    BACKDROP_BLUR,
    AUDIO_REACTIVE_TINT,
    UI_ANIMATIONS_ENABLED,
    REDUCED_MOTION_RESPECT,
    AUDIO_REACTIVE_GLOW,
    ANIMATION_SPEED,
    TRANSITION_CURVE,
    NAV_BAR_POSITION,
    NAV_BAR_STYLE,
    SHOW_NAV_LABELS,
    BOTTOM_TABS_CONFIG,
    DRAWER_MENU_CONFIG,
    HERO_PRESENTATION_MODE,
    HERO_SIZE_PRESET,
    HERO_ART_VIS_SWITCH_STYLE,
    HERO_CORNER_RADIUS,
    HERO_OVERLAY_HINT,
    HERO_TAP_FULLSCREEN,
    HERO_BORDER,
    SCREEN_LAYOUT_SLOTS
}

data class StudioSettingDefinition(
    val id: StudioSettingId,
    val title: String,
    val description: String,
    val section: StudioSection,
    val componentCategory: StudioComponentCategory,
    val affectedScreens: List<CustomizableScreenId>,
    val affectedComponentsSummary: String,
    val isAdvanced: Boolean,
    val keywords: List<String>,
    val defaultValueProvider: (UiDesignSystem) -> String,
    val currentValueFormatter: (UiConfig) -> String,
    val resetAction: (UiConfig) -> UiConfig
)

data class StudioSearchResult(
    val definition: StudioSettingDefinition,
    val groupLabel: String,
    val score: Int,
    val matchReason: String
)

object UiStudioSettingRegistry {

    private val allScreens = CustomizableScreenId.entries
    private val eqScreens = listOf(
        CustomizableScreenId.GRAPHIC_EQ,
        CustomizableScreenId.PARAMETRIC_EQ,
        CustomizableScreenId.TONE,
        CustomizableScreenId.EFFECTS
    )

    val allSettings: List<StudioSettingDefinition> = listOf(
        StudioSettingDefinition(
            id = StudioSettingId.DESIGN_SYSTEM_PRESET,
            title = "Visual Design System",
            description = "Switches the overall look, panel material, typography, navigation dock, and animation style between Modern Glass, Minimal Fusion, Neon Flow, and Liquid UI.",
            section = StudioSection.DESIGN_SYSTEMS,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Entire application",
            isAdvanced = false,
            keywords = listOf("theme", "skin", "preset", "modern glass", "minimal fusion", "neon flow", "liquid ui", "style"),
            defaultValueProvider = { it.displayName },
            currentValueFormatter = { it.designSystem.displayName },
            resetAction = { UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS) }
        ),

        // Appearance -> Colors
        StudioSettingDefinition(
            id = StudioSettingId.CUSTOM_COLORS_LOCK,
            title = "Lock Custom Studio Colors",
            description = "Uses your chosen accent and button colors everywhere instead of adapting colors from the current album cover.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All accents, buttons & active highlights",
            isAdvanced = false,
            keywords = listOf("lock colors", "album art color", "dynamic accent", "override", "custom palette"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).colors.customColorsEnabled) "Locked" else "Dynamic" },
            currentValueFormatter = { if (it.colors.customColorsEnabled) "Custom Locked" else "Dynamic Album" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(customColorsEnabled = def.colors.customColorsEnabled))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.PRIMARY_ACCENT_COLOR,
            title = "Primary Accent Color",
            description = "Main highlight color used for active tabs, switches, progress sliders, and featured badges.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.BUTTONS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Active switches, seekbar progress, badges & primary accents",
            isAdvanced = false,
            keywords = listOf("accent", "highlight", "brand color", "primary color", "slider progress", "tint"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.accentArgb) },
            currentValueFormatter = { formatHex(it.colors.accentArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(accentArgb = def.colors.accentArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.SECONDARY_ACCENT_COLOR,
            title = "Secondary Accent Color",
            description = "Complementary accent used for preamp indicators, secondary meters, and gradient glow.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.SLIDERS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Preamp fader, stereo meters & secondary accents",
            isAdvanced = false,
            keywords = listOf("secondary color", "preamp color", "dual tone", "gradient accent"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.secondaryAccentArgb) },
            currentValueFormatter = { formatHex(it.colors.secondaryAccentArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(secondaryAccentArgb = def.colors.secondaryAccentArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.BACKGROUND_COLOR,
            title = "Screen Background Color",
            description = "Base canvas color behind all cards, track lists, and navigation bars in dark theme.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "App backdrop & recessed wells",
            isAdvanced = false,
            keywords = listOf("background", "canvas", "obsidian", "dark background", "bg"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.backgroundArgb) },
            currentValueFormatter = { formatHex(it.colors.backgroundArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(backgroundArgb = def.colors.backgroundArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.SURFACE_CARD_COLOR,
            title = "Card & Panel Color",
            description = "Fill color of panels, cards, mini-player bar, and control racks.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All panels, cards & mini-player",
            isAdvanced = false,
            keywords = listOf("card background", "panel color", "surface", "container"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.surfaceArgb) },
            currentValueFormatter = { formatHex(it.colors.surfaceArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(surfaceArgb = def.colors.surfaceArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.ELEVATED_SURFACE_COLOR,
            title = "Elevated Surface Color",
            description = "Fill color for raised chips, inactive badge backgrounds, and nested control wells.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Chips, metric badges & nested cards",
            isAdvanced = true,
            keywords = listOf("elevated surface", "surface variant", "chip background", "toolbar"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.surfaceVariantArgb) },
            currentValueFormatter = { formatHex(it.colors.surfaceVariantArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(surfaceVariantArgb = def.colors.surfaceVariantArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.PRIMARY_TEXT_COLOR,
            title = "Primary Text & Icon Color",
            description = "Main color for titles, headings, primary labels, and active playback icons.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.TEXT_TYPOGRAPHY,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Headings, song titles & primary icons",
            isAdvanced = false,
            keywords = listOf("text color", "font color", "icon color", "contrast", "readability", "primary text"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.primaryTextArgb) },
            currentValueFormatter = { formatHex(it.colors.primaryTextArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(primaryTextArgb = def.colors.primaryTextArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.SECONDARY_TEXT_COLOR,
            title = "Secondary Text & Subtitle Color",
            description = "Color for artist names, timestamps, captions, and helper descriptions.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.TEXT_TYPOGRAPHY,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Subtitles, metadata & descriptions",
            isAdvanced = true,
            keywords = listOf("subtitle color", "muted text", "secondary text", "caption", "contrast"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.secondaryTextArgb) },
            currentValueFormatter = { formatHex(it.colors.secondaryTextArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(secondaryTextArgb = def.colors.secondaryTextArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.BUTTON_BACKGROUND_COLOR,
            title = "Primary Button Fill Color",
            description = "Background fill color of main action buttons and the filled Play/Pause button.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.BUTTONS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING, CustomizableScreenId.MINI_PLAYER, CustomizableScreenId.LIBRARY),
            affectedComponentsSummary = "Play button & primary action buttons",
            isAdvanced = true,
            keywords = listOf("button color", "play button color", "button fill", "cta"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.buttonContainerArgb) },
            currentValueFormatter = { formatHex(it.colors.buttonContainerArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(buttonContainerArgb = def.colors.buttonContainerArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.BUTTON_TEXT_COLOR,
            title = "Primary Button Text & Icon Color",
            description = "Foreground color for icons and text placed inside primary filled buttons.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.BUTTONS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING, CustomizableScreenId.MINI_PLAYER, CustomizableScreenId.LIBRARY),
            affectedComponentsSummary = "Play icon & button labels",
            isAdvanced = true,
            keywords = listOf("button text", "play icon color", "on primary", "button contrast"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.buttonContentArgb) },
            currentValueFormatter = { formatHex(it.colors.buttonContentArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(buttonContentArgb = def.colors.buttonContentArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.ACTIVE_STATE_COLOR,
            title = "Selected & Active State Color",
            description = "Highlight tint used for selected navigation tabs, active segments, and enabled indicators.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.NAVIGATION_ELEMENTS,
            affectedScreens = listOf(CustomizableScreenId.BOTTOM_NAVIGATION, CustomizableScreenId.GRAPHIC_EQ, CustomizableScreenId.NOW_PLAYING),
            affectedComponentsSummary = "Selected nav tab, active chips & toggles",
            isAdvanced = true,
            keywords = listOf("selected color", "active tab", "active state", "highlighted"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.activeStateArgb) },
            currentValueFormatter = { formatHex(it.colors.activeStateArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(activeStateArgb = def.colors.activeStateArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.INACTIVE_STATE_COLOR,
            title = "Inactive & Disabled Control Color",
            description = "Color used for unselected tabs, idle secondary icons, and disabled controls.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.ICONS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Unselected icons, idle tabs & disabled states",
            isAdvanced = true,
            keywords = listOf("inactive color", "disabled state", "unselected icon", "dimmed"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.inactiveStateArgb) },
            currentValueFormatter = { formatHex(it.colors.inactiveStateArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(inactiveStateArgb = def.colors.inactiveStateArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.BORDER_COLOR,
            title = "Card Border & Divider Color",
            description = "Color of card outlines, hairline dividers, and slider rail borders.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Card borders & section dividers",
            isAdvanced = true,
            keywords = listOf("border color", "outline", "divider", "stroke"),
            defaultValueProvider = { formatHex(UiDesignSystemDefaults.presetFor(it).colors.borderArgb) },
            currentValueFormatter = { formatHex(it.colors.borderArgb) },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(borderArgb = def.colors.borderArgb))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.GRADIENT_COLORS,
            title = "Backdrop Gradient Colors",
            description = "Top and bottom gradient tint colors blended over screen backgrounds.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Full-screen ambient backdrop",
            isAdvanced = true,
            keywords = listOf("gradient", "top gradient", "bottom gradient", "aura"),
            defaultValueProvider = {
                val c = UiDesignSystemDefaults.presetFor(it).colors
                "${formatHex(c.gradientStartArgb)} -> ${formatHex(c.gradientEndArgb)}"
            },
            currentValueFormatter = {
                "${formatHex(it.colors.gradientStartArgb)} -> ${formatHex(it.colors.gradientEndArgb)}"
            },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(
                    colors = cfg.colors.copy(
                        gradientStartArgb = def.colors.gradientStartArgb,
                        gradientEndArgb = def.colors.gradientEndArgb
                    )
                )
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.SURFACE_OPACITY,
            title = "Card & Panel Opacity",
            description = "Controls how solid or see-through panels, mini-player, and navigation bars appear over the background.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All glass cards, mini-player & tab dock",
            isAdvanced = false,
            keywords = listOf("opacity", "transparency", "translucent", "glass", "alpha", "frosted"),
            defaultValueProvider = { "${(UiDesignSystemDefaults.presetFor(it).colors.surfaceAlpha * 100).roundToInt()}%" },
            currentValueFormatter = { "${(it.colors.surfaceAlpha * 100).roundToInt()}%" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(surfaceAlpha = def.colors.surfaceAlpha))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.GLASS_SPECULAR_BLUR,
            title = "Glass Specular Shimmer",
            description = "Adjusts frosted top-edge highlight intensity and soft glass diffusion on Modern Glass and Liquid UI cards.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Frosted glass & liquid card sheen",
            isAdvanced = true,
            keywords = listOf("specular", "frosted blur", "glass sheen", "shimmer"),
            defaultValueProvider = { "${UiDesignSystemDefaults.presetFor(it).colors.blurIntensityDp.roundToInt()} dp" },
            currentValueFormatter = { "${it.colors.blurIntensityDp.roundToInt()} dp" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(colors = cfg.colors.copy(blurIntensityDp = def.colors.blurIntensityDp))
            }
        ),

        // Appearance -> Typography
        StudioSettingDefinition(
            id = StudioSettingId.FONT_FAMILY,
            title = "Font Style",
            description = "Selects the typeface used for song titles, headings, labels, and numbers across the app.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.TEXT_TYPOGRAPHY,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All text & labels",
            isAdvanced = false,
            keywords = listOf("font", "typeface", "monospace", "serif", "sans", "rounded", "typography"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).typography.fontFamily.displayName },
            currentValueFormatter = { it.typography.fontFamily.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(typography = cfg.typography.copy(fontFamily = def.typography.fontFamily))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.FONT_SCALE,
            title = "Text Size Scale",
            description = "Makes headings, track titles, and labels larger or smaller without changing system-wide accessibility.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.TEXT_TYPOGRAPHY,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All titles, body copy & metrics",
            isAdvanced = false,
            keywords = listOf("text size", "font size", "scale", "bigger text", "smaller text"),
            defaultValueProvider = { "${String.format("%.2f", UiDesignSystemDefaults.presetFor(it).typography.fontScale)}x" },
            currentValueFormatter = { "${String.format("%.2f", it.typography.fontScale)}x" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(typography = cfg.typography.copy(fontScale = def.typography.fontScale))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.FONT_WEIGHT,
            title = "Text Thickness (Weight)",
            description = "Chooses between Light, Balanced, or Bold font weights across headings and track rows.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.TEXT_TYPOGRAPHY,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Headings, track titles & labels",
            isAdvanced = true,
            keywords = listOf("bold", "light", "font weight", "thickness"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).typography.weightPreset.displayName },
            currentValueFormatter = { it.typography.weightPreset.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(typography = cfg.typography.copy(weightPreset = def.typography.weightPreset))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.LETTER_SPACING,
            title = "Letter Spacing",
            description = "Fine-tunes horizontal spacing between characters for tighter compact cards or airy editorial text.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.TEXT_TYPOGRAPHY,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All typography styles",
            isAdvanced = true,
            keywords = listOf("tracking", "letter spacing", "kerning"),
            defaultValueProvider = { "${String.format("%.2f", UiDesignSystemDefaults.presetFor(it).typography.letterSpacingEm)} em" },
            currentValueFormatter = { "${String.format("%.2f", it.typography.letterSpacingEm)} em" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(typography = cfg.typography.copy(letterSpacingEm = def.typography.letterSpacingEm))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.TABULAR_NUMERALS,
            title = "Aligned Digital Numbers",
            description = "Keeps digits equal-width so track timers, dB values, and FPS readouts never jitter while updating.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.TEXT_TYPOGRAPHY,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Seekbar clocks, EQ dB labels & FPS meters",
            isAdvanced = true,
            keywords = listOf("tabular numerals", "monospace numbers", "timer jitter", "clock numbers"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).typography.tabularNumerals) "On" else "Off" },
            currentValueFormatter = { if (it.typography.tabularNumerals) "Aligned" else "Proportional" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(typography = cfg.typography.copy(tabularNumerals = def.typography.tabularNumerals))
            }
        ),

        // Components & Geometry
        StudioSettingDefinition(
            id = StudioSettingId.CARD_CORNER_RADIUS,
            title = "Card Corner Roundness",
            description = "Adjusts corner rounding from sharp architectural rectangles (0 dp) to soft pill-like panels (32 dp).",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Panels, cards, buttons & preview stages",
            isAdvanced = false,
            keywords = listOf("corner radius", "roundness", "rounded corners", "sharp corners", "square", "pill"),
            defaultValueProvider = { "${UiDesignSystemDefaults.presetFor(it).componentStyle.cornerRadiusDp.roundToInt()} dp" },
            currentValueFormatter = { "${it.componentStyle.cornerRadiusDp.roundToInt()} dp" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(cornerRadiusDp = def.componentStyle.cornerRadiusDp))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.BORDER_WIDTH,
            title = "Card Outline Thickness",
            description = "Controls border stroke thickness around cards and hardware panels (0 dp removes borders).",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All panels, segmented bars & cards",
            isAdvanced = true,
            keywords = listOf("border width", "outline width", "stroke", "hairline"),
            defaultValueProvider = { "${String.format("%.1f", UiDesignSystemDefaults.presetFor(it).componentStyle.borderWidthDp)} dp" },
            currentValueFormatter = { "${String.format("%.1f", it.componentStyle.borderWidthDp)} dp" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(borderWidthDp = def.componentStyle.borderWidthDp))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.SHADOW_ELEVATION,
            title = "Card Drop Shadow",
            description = "Controls soft elevation depth beneath panels (flat on Minimal Fusion).",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Cards & floating surfaces",
            isAdvanced = true,
            keywords = listOf("shadow", "elevation", "depth"),
            defaultValueProvider = { "${UiDesignSystemDefaults.presetFor(it).componentStyle.shadowElevationDp.roundToInt()} dp" },
            currentValueFormatter = { "${it.componentStyle.shadowElevationDp.roundToInt()} dp" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(shadowElevationDp = def.componentStyle.shadowElevationDp))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.CARD_PADDING,
            title = "Inner Card Padding",
            description = "Adjusts breathing room inside every card and hardware panel.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Inside all cards & EQ panels",
            isAdvanced = true,
            keywords = listOf("padding", "inner spacing", "margins", "breathing room"),
            defaultValueProvider = { "${UiDesignSystemDefaults.presetFor(it).componentStyle.cardPaddingDp.roundToInt()} dp" },
            currentValueFormatter = { "${it.componentStyle.cardPaddingDp.roundToInt()} dp" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(cardPaddingDp = def.componentStyle.cardPaddingDp))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.GLOBAL_SECTION_SPACING,
            title = "Global Section Spacing",
            description = "Adjusts the vertical gap between stacked sections across all customizable screens.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Vertical gaps between screen sections",
            isAdvanced = true,
            keywords = listOf("section spacing", "gap", "vertical spacing", "distance"),
            defaultValueProvider = { "${UiDesignSystemDefaults.presetFor(it).componentStyle.sectionSpacingDp.roundToInt()} dp" },
            currentValueFormatter = { "${it.componentStyle.sectionSpacingDp.roundToInt()} dp" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(sectionSpacingDp = def.componentStyle.sectionSpacingDp))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.COMPACT_DENSITY,
            title = "Compact Layout Density",
            description = "Tightens vertical spacing and mini-player height so more controls fit on screen at once.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.MINI_PLAYER,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Mini-player, Library list & screen spacing",
            isAdvanced = false,
            keywords = listOf("compact", "density", "tight", "fit more", "mini player height"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).componentStyle.compactDensity) "Compact" else "Standard" },
            currentValueFormatter = { if (it.componentStyle.compactDensity) "Compact" else "Standard" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(compactDensity = def.componentStyle.compactDensity))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.PRIMARY_BUTTON_STYLE,
            title = "Play & Primary Button Style",
            description = "Chooses how main action buttons and the Now Playing Play/Pause button look (Filled, Tonal, Glass, Outlined, or Pill).",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.BUTTONS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING, CustomizableScreenId.MINI_PLAYER),
            affectedComponentsSummary = "Now Playing Play/Pause & action buttons",
            isAdvanced = false,
            keywords = listOf("play button", "button style", "pill", "outlined", "glass button", "tonal"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).componentStyle.buttonStyle.displayName },
            currentValueFormatter = { it.componentStyle.buttonStyle.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(buttonStyle = def.componentStyle.buttonStyle))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.ICON_STYLE,
            title = "Icon & Indicator Treatment",
            description = "Adjusts icon button framing and indicator corners between Outlined, Rounded Soft, and Precision Sharp.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.ICONS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Transport icons, dock actions & nav icons",
            isAdvanced = true,
            keywords = listOf("icon style", "sharp icons", "rounded icons", "outlined icons"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).componentStyle.iconStyle.displayName },
            currentValueFormatter = { it.componentStyle.iconStyle.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(iconStyle = def.componentStyle.iconStyle))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.ROTARY_KNOB_STYLE,
            title = "Rotary Knob Style",
            description = "Changes visual finish of rotary dials in Tone, Parametric EQ, and Effects racks.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.SLIDERS,
            affectedScreens = listOf(CustomizableScreenId.PARAMETRIC_EQ, CustomizableScreenId.TONE, CustomizableScreenId.EFFECTS),
            affectedComponentsSummary = "Bass, Treble, Freq/Q & Compressor knobs",
            isAdvanced = false,
            keywords = listOf("knob", "dial", "rotary", "bass knob", "treble knob", "hardware dial"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).componentStyle.knobStyle.displayName },
            currentValueFormatter = { it.componentStyle.knobStyle.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(knobStyle = def.componentStyle.knobStyle))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.EQ_SLIDER_STYLE,
            title = "Graphic EQ Fader Style",
            description = "Chooses how vertical EQ sliders look: Hardware Rail, Minimal Hairline, Glowing Neon Bar, or Fluid Capsule.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.SLIDERS,
            affectedScreens = listOf(CustomizableScreenId.GRAPHIC_EQ),
            affectedComponentsSummary = "10-band & 5-band Graphic EQ faders",
            isAdvanced = false,
            keywords = listOf("eq slider", "fader", "equalizer bars", "neon bar", "liquid capsule"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).componentStyle.eqSliderStyle.displayName },
            currentValueFormatter = { it.componentStyle.eqSliderStyle.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(eqSliderStyle = def.componentStyle.eqSliderStyle))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.EQ_PREAMP_PLACEMENT,
            title = "EQ Preamp Fader Position",
            description = "Places the Graphic EQ Preamp control on the Left, Right, or Top Bar above sliders.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.EQ_CONTROLS,
            affectedScreens = listOf(CustomizableScreenId.GRAPHIC_EQ),
            affectedComponentsSummary = "Graphic EQ Preamp slider",
            isAdvanced = true,
            keywords = listOf("preamp", "eq layout", "left preamp", "right preamp", "top preamp"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).componentStyle.preampPlacement.displayName },
            currentValueFormatter = { it.componentStyle.preampPlacement.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(preampPlacement = def.componentStyle.preampPlacement))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.EQ_NUMERIC_LABELS,
            title = "Show Numeric dB Labels on EQ Sliders",
            description = "Displays or hides the top dB readout above each vertical Graphic EQ slider.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.EQ_CONTROLS,
            affectedScreens = listOf(CustomizableScreenId.GRAPHIC_EQ),
            affectedComponentsSummary = "EQ slider dB numbers",
            isAdvanced = true,
            keywords = listOf("db label", "eq numbers", "numeric values", "slider readout"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).componentStyle.showNumericEqValues) "Shown" else "Hidden" },
            currentValueFormatter = { if (it.componentStyle.showNumericEqValues) "Shown" else "Hidden" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(componentStyle = cfg.componentStyle.copy(showNumericEqValues = def.componentStyle.showNumericEqValues))
            }
        ),

        // Backgrounds
        StudioSettingDefinition(
            id = StudioSettingId.BACKGROUND_MODE,
            title = "App Background Mode",
            description = "Selects Solid Matte, Layered Gradient, Blurred Album Art, or a Custom Image behind screens.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Full-bleed app backdrop layer",
            isAdvanced = false,
            keywords = listOf("wallpaper", "background mode", "album art backdrop", "gradient", "solid", "custom image"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).background.mode.displayName },
            currentValueFormatter = { it.background.mode.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(background = cfg.background.copy(mode = def.background.mode))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.CUSTOM_BACKDROP_IMAGE,
            title = "Custom Background Image",
            description = "Choose a custom photo from your device to render behind Auralis glass & liquid surfaces.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Custom backdrop wallpaper",
            isAdvanced = false,
            keywords = listOf("photo", "wallpaper", "image picker", "custom picture"),
            defaultValueProvider = { "None" },
            currentValueFormatter = { if (it.background.customImageUri.isNullOrBlank()) "Not set" else "Custom image active" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(background = cfg.background.copy(customImageUri = null, mode = def.background.mode))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.BACKDROP_OPACITY,
            title = "Backdrop Image Visibility",
            description = "Controls how strongly album artwork or your custom photo shows through the background.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Backdrop image layer",
            isAdvanced = false,
            keywords = listOf("backdrop alpha", "wallpaper opacity", "album art dim"),
            defaultValueProvider = { "${(UiDesignSystemDefaults.presetFor(it).background.backdropAlpha * 100).roundToInt()}%" },
            currentValueFormatter = { "${(it.background.backdropAlpha * 100).roundToInt()}%" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(background = cfg.background.copy(backdropAlpha = def.background.backdropAlpha))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.BACKDROP_BLUR,
            title = "Backdrop Image Blur",
            description = "Softens album art or custom wallpaper behind screens for cleaner foreground legibility.",
            section = StudioSection.APPEARANCE,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Backdrop blur strength",
            isAdvanced = true,
            keywords = listOf("backdrop blur", "wallpaper blur", "gaussian blur"),
            defaultValueProvider = { "${UiDesignSystemDefaults.presetFor(it).background.backdropBlurDp.roundToInt()} dp" },
            currentValueFormatter = { "${it.background.backdropBlurDp.roundToInt()} dp" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(background = cfg.background.copy(backdropBlurDp = def.background.backdropBlurDp))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.AUDIO_REACTIVE_TINT,
            title = "Music-Reactive Background Pulse",
            description = "Subtly brightens background radial glows in sync with live audio spectrum energy.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Ambient background glow",
            isAdvanced = true,
            keywords = listOf("reactive", "audio reactive", "beat background", "pulse"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).background.audioReactiveTint) "On" else "Off" },
            currentValueFormatter = { if (it.background.audioReactiveTint) "Active" else "Static" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(background = cfg.background.copy(audioReactiveTint = def.background.audioReactiveTint))
            }
        ),

        // Animations
        StudioSettingDefinition(
            id = StudioSettingId.UI_ANIMATIONS_ENABLED,
            title = "Enable UI Transitions",
            description = "Turns smooth screen, color, and card animations on or off.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Screen & color transitions",
            isAdvanced = true,
            keywords = listOf("animation", "motion", "transitions", "disable animations"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).animation.enabled) "Enabled" else "Off" },
            currentValueFormatter = { if (it.animation.enabled) "Enabled" else "Disabled" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(animation = cfg.animation.copy(enabled = def.animation.enabled))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.REDUCED_MOTION_RESPECT,
            title = "Follow System Reduced Motion",
            description = "Automatically disables UI transitions when Android accessibility reduced-motion is active.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Accessibility motion handling",
            isAdvanced = true,
            keywords = listOf("reduced motion", "accessibility", "motion sickness"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).animation.respectReducedMotion) "Follow System" else "Always On" },
            currentValueFormatter = { if (it.animation.respectReducedMotion) "Follows System" else "Ignored" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(animation = cfg.animation.copy(respectReducedMotion = def.animation.respectReducedMotion))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.AUDIO_REACTIVE_GLOW,
            title = "Music-Reactive Panel Glow",
            description = "Allows Neon Flow and Liquid UI accents to respond subtly to music playback energy.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Ambient glow intensity",
            isAdvanced = true,
            keywords = listOf("glow", "neon glow", "audio reactive"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).animation.audioReactiveGlow) "On" else "Off" },
            currentValueFormatter = { if (it.animation.audioReactiveGlow) "Active" else "Off" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(animation = cfg.animation.copy(audioReactiveGlow = def.animation.audioReactiveGlow))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.ANIMATION_SPEED,
            title = "Animation Speed",
            description = "Speeds up or slows down screen transitions and theme color blending.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All UI transition durations",
            isAdvanced = true,
            keywords = listOf("animation speed", "faster", "slower", "transition speed"),
            defaultValueProvider = { "${String.format("%.2f", UiDesignSystemDefaults.presetFor(it).animation.speedMultiplier)}x" },
            currentValueFormatter = { "${String.format("%.2f", it.animation.speedMultiplier)}x" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(animation = cfg.animation.copy(speedMultiplier = def.animation.speedMultiplier))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.TRANSITION_CURVE,
            title = "Animation Motion Feel",
            description = "Chooses Snappy, Smooth Ease, or Liquid Spring motion curves when switching views.",
            section = StudioSection.ADVANCED,
            componentCategory = StudioComponentCategory.CARDS_SURFACES,
            affectedScreens = allScreens,
            affectedComponentsSummary = "Navigation & state transitions",
            isAdvanced = true,
            keywords = listOf("curve", "easing", "spring", "snappy", "smooth"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).animation.transitionCurve.displayName },
            currentValueFormatter = { it.animation.transitionCurve.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(animation = cfg.animation.copy(transitionCurve = def.animation.transitionCurve))
            }
        ),

        // Navigation
        StudioSettingDefinition(
            id = StudioSettingId.NAV_BAR_POSITION,
            title = "Navigation Bar Position",
            description = "Docks primary navigation tabs at the Bottom, Top below the app header, or as a Floating Pill.",
            section = StudioSection.NAVIGATION,
            componentCategory = StudioComponentCategory.NAVIGATION_ELEMENTS,
            affectedScreens = listOf(CustomizableScreenId.BOTTOM_NAVIGATION),
            affectedComponentsSummary = "Primary tab bar placement",
            isAdvanced = false,
            keywords = listOf("bottom bar", "top bar", "floating dock", "nav position", "tab placement"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).navigation.navBarPosition.displayName },
            currentValueFormatter = { it.navigation.navBarPosition.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(navigation = cfg.navigation.copy(navBarPosition = def.navigation.navBarPosition))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.NAV_BAR_STYLE,
            title = "Navigation Bar Visual Style",
            description = "Selects Docked Bar, Floating Glass, Minimal Hairline, Neon Rail, or Liquid Capsule styling.",
            section = StudioSection.NAVIGATION,
            componentCategory = StudioComponentCategory.NAVIGATION_ELEMENTS,
            affectedScreens = listOf(CustomizableScreenId.BOTTOM_NAVIGATION),
            affectedComponentsSummary = "Primary navigation dock frame",
            isAdvanced = false,
            keywords = listOf("nav style", "dock style", "glass float", "capsule", "neon rail"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).navigation.navBarStyle.displayName },
            currentValueFormatter = { it.navigation.navBarStyle.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(navigation = cfg.navigation.copy(navBarStyle = def.navigation.navBarStyle))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.SHOW_NAV_LABELS,
            title = "Show Navigation Tab Labels",
            description = "Shows or hides text labels beneath icons in the primary navigation bar.",
            section = StudioSection.NAVIGATION,
            componentCategory = StudioComponentCategory.NAVIGATION_ELEMENTS,
            affectedScreens = listOf(CustomizableScreenId.BOTTOM_NAVIGATION),
            affectedComponentsSummary = "Primary navigation tab captions",
            isAdvanced = false,
            keywords = listOf("tab labels", "hide labels", "icons only", "navigation text"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).navigation.showNavLabels) "Shown" else "Icons Only" },
            currentValueFormatter = { if (it.navigation.showNavLabels) "Shown" else "Icons Only" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(navigation = cfg.navigation.copy(showNavLabels = def.navigation.showNavLabels))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.BOTTOM_TABS_CONFIG,
            title = "Primary Tab Order, Visibility & Names",
            description = "Reorder Home, Library, Player, Audio, and Settings tabs, rename tab labels, or pin optional shortcuts.",
            section = StudioSection.NAVIGATION,
            componentCategory = StudioComponentCategory.NAVIGATION_ELEMENTS,
            affectedScreens = listOf(CustomizableScreenId.BOTTOM_NAVIGATION),
            affectedComponentsSummary = "Bottom navigation tab items",
            isAdvanced = false,
            keywords = listOf("tabs", "reorder tabs", "rename tab", "hide tab", "home tab", "library tab", "player tab", "audio tab", "settings tab"),
            defaultValueProvider = { "Home, Library, Player, Audio, Settings" },
            currentValueFormatter = { cfg -> cfg.navigation.visibleBottomTabs().joinToString(", ") { cfg.navigation.labelFor(it) } },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(
                    navigation = cfg.navigation.copy(
                        bottomTabOrder = def.navigation.bottomTabOrder,
                        hiddenBottomTabs = def.navigation.hiddenBottomTabs,
                        customTabLabels = emptyMap()
                    )
                )
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.DRAWER_MENU_CONFIG,
            title = "Side Drawer Order & Visibility",
            description = "Organize or hide secondary destinations in the slide-out navigation drawer while protecting essentials.",
            section = StudioSection.NAVIGATION,
            componentCategory = StudioComponentCategory.DRAWER_ELEMENTS,
            affectedScreens = listOf(CustomizableScreenId.NAVIGATION_DRAWER),
            affectedComponentsSummary = "Navigation drawer items",
            isAdvanced = false,
            keywords = listOf("drawer", "hamburger menu", "side menu", "menu order", "drawer items"),
            defaultValueProvider = { "Default order" },
            currentValueFormatter = {
                val hiddenCount = it.navigation.hiddenDrawerRoutes.size
                if (hiddenCount == 0) "All destinations visible" else "$hiddenCount hidden"
            },
            resetAction = { cfg ->
                cfg.copy(
                    navigation = cfg.navigation.copy(
                        drawerDestinationOrder = emptyList(),
                        hiddenDrawerRoutes = emptySet()
                    )
                )
            }
        ),

        // Now Playing Hero Stage
        StudioSettingDefinition(
            id = StudioSettingId.HERO_PRESENTATION_MODE,
            title = "Now Playing Hero Display Mode",
            description = "Chooses whether the large panel above track info follows the ART/VIS switch, locks to Artwork, locks to Live Visualizer, or overlays reactive visuals on cover art.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.PLAYBACK_CONTROLS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING),
            affectedComponentsSummary = "Now Playing hero artwork & visualizer box",
            isAdvanced = false,
            keywords = listOf("hero", "now playing", "album art", "visualizer", "art vis", "stage mode"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).playerHero.presentationMode.displayName },
            currentValueFormatter = { it.playerHero.presentationMode.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(playerHero = cfg.playerHero.copy(presentationMode = def.playerHero.presentationMode))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.HERO_SIZE_PRESET,
            title = "Now Playing Hero Size & Aspect",
            description = "Resizes the Now Playing artwork/visualizer panel between Compact, Standard, Large, and Cinematic Wide.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.PLAYBACK_CONTROLS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING),
            affectedComponentsSummary = "Now Playing hero box dimensions",
            isAdvanced = false,
            keywords = listOf("hero size", "artwork size", "visualizer size", "wide", "compact", "large"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).playerHero.sizePreset.displayName },
            currentValueFormatter = { it.playerHero.sizePreset.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(playerHero = cfg.playerHero.copy(sizePreset = def.playerHero.sizePreset))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.HERO_ART_VIS_SWITCH_STYLE,
            title = "ART / VIS Toggle Style",
            description = "Changes how the Artwork / Visualizer mode toggle appears on the Now Playing hero panel.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING),
            affectedComponentsSummary = "ART/VIS switch pill",
            isAdvanced = true,
            keywords = listOf("art vis switch", "toggle style", "pill switch"),
            defaultValueProvider = { UiDesignSystemDefaults.presetFor(it).playerHero.artVisSwitchStyle.displayName },
            currentValueFormatter = { it.playerHero.artVisSwitchStyle.displayName },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(playerHero = cfg.playerHero.copy(artVisSwitchStyle = def.playerHero.artVisSwitchStyle))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.HERO_CORNER_RADIUS,
            title = "Hero Stage Corner Radius",
            description = "Sets corner rounding specifically for the Now Playing artwork & visualizer container.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.PLAYBACK_CONTROLS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING),
            affectedComponentsSummary = "Now Playing hero panel corners",
            isAdvanced = true,
            keywords = listOf("hero radius", "artwork corners", "stage corners"),
            defaultValueProvider = { "${UiDesignSystemDefaults.presetFor(it).playerHero.cornerRadiusDp.roundToInt()} dp" },
            currentValueFormatter = { "${it.playerHero.cornerRadiusDp.roundToInt()} dp" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(playerHero = cfg.playerHero.copy(cornerRadiusDp = def.playerHero.cornerRadiusDp))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.HERO_OVERLAY_HINT,
            title = "Hero Overlay Status Caption",
            description = "Shows or hides the visualization preset name & tap hint overlaid at the bottom of the Now Playing visual stage.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.VISUALIZATION_PANELS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING),
            affectedComponentsSummary = "Hero bottom caption overlay",
            isAdvanced = false,
            keywords = listOf("overlay hint", "caption", "tap hint", "preset name"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).playerHero.showOverlayHint) "Shown" else "Hidden" },
            currentValueFormatter = { if (it.playerHero.showOverlayHint) "Shown" else "Hidden" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(playerHero = cfg.playerHero.copy(showOverlayHint = def.playerHero.showOverlayHint))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.HERO_TAP_FULLSCREEN,
            title = "Tap Hero Stage to Expand",
            description = "Lets tapping the Now Playing hero panel open full-screen artwork or full-screen visualization.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.PLAYBACK_CONTROLS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING),
            affectedComponentsSummary = "Now Playing hero tap action",
            isAdvanced = true,
            keywords = listOf("tap expand", "fullscreen artwork", "fullscreen visualizer"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).playerHero.expandOnTap) "On" else "Off" },
            currentValueFormatter = { if (it.playerHero.expandOnTap) "Enabled" else "Disabled" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(playerHero = cfg.playerHero.copy(expandOnTap = def.playerHero.expandOnTap))
            }
        ),
        StudioSettingDefinition(
            id = StudioSettingId.HERO_BORDER,
            title = "Hero Stage Frame Border",
            description = "Adds or removes the crisp outline border framing the Now Playing artwork/visualizer box.",
            section = StudioSection.COMPONENTS,
            componentCategory = StudioComponentCategory.PLAYBACK_CONTROLS,
            affectedScreens = listOf(CustomizableScreenId.NOW_PLAYING),
            affectedComponentsSummary = "Now Playing hero frame outline",
            isAdvanced = true,
            keywords = listOf("hero border", "artwork frame"),
            defaultValueProvider = { if (UiDesignSystemDefaults.presetFor(it).playerHero.showBorder) "Shown" else "Hidden" },
            currentValueFormatter = { if (it.playerHero.showBorder) "Shown" else "Hidden" },
            resetAction = { cfg ->
                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem)
                cfg.copy(playerHero = cfg.playerHero.copy(showBorder = def.playerHero.showBorder))
            }
        ),

        // Layout Slots
        StudioSettingDefinition(
            id = StudioSettingId.SCREEN_LAYOUT_SLOTS,
            title = "Screen Sections Order, Visibility & Size",
            description = "Reorder sections up or down, hide optional panels, and tune slot spacing on all 12 Auralis screens.",
            section = StudioSection.LAYOUT_EDITOR,
            componentCategory = StudioComponentCategory.PLAYBACK_CONTROLS,
            affectedScreens = allScreens,
            affectedComponentsSummary = "All 12 screen section slots",
            isAdvanced = false,
            keywords = listOf("reorder", "layout", "hide section", "show section", "move up", "move down", "spacing", "slots", "seekbar", "spectrum", "action dock", "mini player"),
            defaultValueProvider = { "Default layout" },
            currentValueFormatter = { cfg ->
                val visibleNowPlaying = cfg.layoutFor(CustomizableScreenId.NOW_PLAYING).slots.count { it.visible }
                "$visibleNowPlaying Now Playing sections active"
            },
            resetAction = { cfg ->
                val resetMap = CustomizableScreenId.entries.associateWith { scr ->
                    com.auralis.audio.domain.model.ScreenLayoutConfig(
                        screen = scr,
                        slots = UiDesignSystemDefaults.defaultLayoutFor(scr, cfg.designSystem)
                    )
                }
                cfg.copy(screenLayouts = resetMap)
            }
        )
    )

    fun byId(id: StudioSettingId): StudioSettingDefinition? = allSettings.firstOrNull { it.id == id }

    fun settingsForSection(
        section: StudioSection,
        mode: StudioEditMode
    ): List<StudioSettingDefinition> = allSettings.filter { def ->
        def.section == section && (mode == StudioEditMode.ADVANCED || !def.isAdvanced)
    }

    fun settingsForComponentCategory(
        category: StudioComponentCategory,
        mode: StudioEditMode
    ): List<StudioSettingDefinition> = allSettings.filter { def ->
        def.componentCategory == category && (mode == StudioEditMode.ADVANCED || !def.isAdvanced)
    }

    fun search(
        query: String,
        config: UiConfig,
        includeAdvanced: Boolean = true
    ): List<StudioSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val tokens = trimmed.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()

        return allSettings.mapNotNull { def ->
            if (!includeAdvanced && def.isAdvanced) return@mapNotNull null

            val titleL = def.title.lowercase()
            val descL = def.description.lowercase()
            val compSummaryL = def.affectedComponentsSummary.lowercase()
            val catTitleL = def.componentCategory.title.lowercase()
            val sectionTitleL = def.section.title.lowercase()
            val screenNamesL = def.affectedScreens.joinToString(" ") {
                "${it.displayName} ${it.description}".lowercase()
            }
            val keywordsL = def.keywords.joinToString(" ").lowercase()

            var score = 0
            var matchedReason = ""
            val allTokensMatch = tokens.all { tok ->
                var tokenScore = 0
                when {
                    titleL == trimmed.lowercase() -> {
                        tokenScore = 100
                        matchedReason = "Exact title match"
                    }
                    titleL.contains(tok) -> {
                        tokenScore = 60
                        if (matchedReason.isEmpty()) matchedReason = "Title"
                    }
                    keywordsL.contains(tok) -> {
                        tokenScore = 45
                        if (matchedReason.isEmpty()) matchedReason = "Keyword"
                    }
                    catTitleL.contains(tok) || compSummaryL.contains(tok) -> {
                        tokenScore = 35
                        if (matchedReason.isEmpty()) matchedReason = "Component"
                    }
                    screenNamesL.contains(tok) -> {
                        tokenScore = 25
                        if (matchedReason.isEmpty()) matchedReason = "Screen"
                    }
                    descL.contains(tok) || sectionTitleL.contains(tok) -> {
                        tokenScore = 20
                        if (matchedReason.isEmpty()) matchedReason = "Description"
                    }
                }
                score += tokenScore
                tokenScore > 0
            }

            if (!allTokensMatch) return@mapNotNull null

            val groupLabel = if (def.affectedScreens.size == CustomizableScreenId.entries.size) {
                "Global · ${def.section.title}"
            } else {
                def.affectedScreens.firstOrNull()?.displayName ?: def.section.title
            }
            StudioSearchResult(
                definition = def,
                groupLabel = groupLabel,
                score = score,
                matchReason = matchedReason
            )
        }.sortedWith(compareByDescending<StudioSearchResult> { it.score }.thenBy { it.definition.title })
    }

    fun formatHex(argb: Long): String = String.format("#%06X", (argb and 0xFFFFFFL).toInt())
}

object UiStudioChangeDescriber {
    fun describeChange(before: UiConfig, after: UiConfig): String? {
        if (before == after) return null
        return when {
            before.designSystem != after.designSystem ->
                "Switched design system to ${after.designSystem.displayName}"
            before.colors.customColorsEnabled != after.colors.customColorsEnabled ->
                if (after.colors.customColorsEnabled) "Locked custom Studio colors" else "Enabled dynamic album colors"
            before.colors.accentArgb != after.colors.accentArgb ->
                "Updated Primary Accent to ${UiStudioSettingRegistry.formatHex(after.colors.accentArgb)}"
            before.colors.secondaryAccentArgb != after.colors.secondaryAccentArgb ->
                "Updated Secondary Accent to ${UiStudioSettingRegistry.formatHex(after.colors.secondaryAccentArgb)}"
            before.colors.surfaceAlpha != after.colors.surfaceAlpha ->
                "Set panel opacity to ${(after.colors.surfaceAlpha * 100).roundToInt()}%"
            before.colors != after.colors ->
                "Adjusted Studio color palette"
            before.typography != after.typography ->
                "Updated typography (${after.typography.fontFamily.displayName}, ${String.format("%.2f", after.typography.fontScale)}x)"
            before.componentStyle != after.componentStyle ->
                "Adjusted component geometry (${after.componentStyle.buttonStyle.displayName}, ${after.componentStyle.cornerRadiusDp.roundToInt()}dp corners)"
            before.background != after.background ->
                "Updated background (${after.background.mode.displayName})"
            before.navigation != after.navigation ->
                "Updated navigation (${after.navigation.navBarPosition.displayName}, ${after.navigation.visibleBottomTabs().size} tabs)"
            before.playerHero != after.playerHero ->
                "Updated Now Playing hero stage (${after.playerHero.presentationMode.displayName})"
            before.screenLayouts != after.screenLayouts ->
                "Modified screen component layout"
            before.animation != after.animation ->
                "Adjusted UI animation & motion"
            else -> "Customized UI configuration"
        }
    }
}
