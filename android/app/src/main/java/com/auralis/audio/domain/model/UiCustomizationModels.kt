package com.auralis.audio.domain.model

import kotlin.math.roundToInt

/**
 * Four primary visual architectures built into Auralis.
 * Each design system defines distinct geometry, panel material, typography, navigation structure,
 * control rendering, and animation character rather than merely swapping accent colors.
 */
enum class UiDesignSystem(
    val id: String,
    val displayName: String,
    val tagline: String,
    val description: String
) {
    MODERN_GLASS(
        id = "modern_glass",
        displayName = "Modern Glass",
        tagline = "Frosted depth & ambient album refraction",
        description = "Translucent layered glass surfaces, specular borders, blurred cover backdrops, and floating pill navigation."
    ),
    MINIMAL_FUSION(
        id = "minimal_fusion",
        displayName = "Minimal Fusion",
        tagline = "Swiss precision & editorial clarity",
        description = "Ultra-clean architectural hierarchy, razor-thin 1dp dividers, compact inline rows, and zero visual noise."
    ),
    NEON_FLOW(
        id = "neon_flow",
        displayName = "Neon Flow",
        tagline = "Audio-reactive glow & cyber spectrum rails",
        description = "Deep high-contrast obsidian stage, luminous cyan/emerald borders, reactive audio energy highlights, and crisp telemetry."
    ),
    LIQUID_UI(
        id = "liquid_ui",
        displayName = "Liquid UI",
        tagline = "Fluid capsules & organic flowing gradients",
        description = "Asymmetric soft capsules, dynamic multi-layered fluid gradient canvas, spring transitions, and floating dock navigation."
    );

    companion object {
        fun fromIdOrName(raw: String?): UiDesignSystem {
            if (raw.isNullOrBlank()) return MODERN_GLASS
            return entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.id.equals(raw, ignoreCase = true)
            } ?: MODERN_GLASS
        }
    }
}

enum class UiFontFamilyOption(val displayName: String) {
    DEFAULT("System Default"),
    SANS_SERIF("Clean Sans"),
    ROUNDED("Soft Geometric"),
    SERIF("Editorial Serif"),
    MONOSPACE("Precision Mono");

    companion object {
        fun fromName(raw: String?): UiFontFamilyOption =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SANS_SERIF
    }
}

enum class UiFontWeightPreset(val displayName: String) {
    LIGHT("Light"),
    REGULAR("Balanced"),
    BOLD("Bold Emphasis");

    companion object {
        fun fromName(raw: String?): UiFontWeightPreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REGULAR
    }
}

enum class UiButtonStyle(val displayName: String) {
    FILLED("Filled"),
    TONAL("Tonal"),
    GLASS("Translucent Glass"),
    OUTLINED("Outlined"),
    PILL("Fluid Capsule");

    companion object {
        fun fromName(raw: String?): UiButtonStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FILLED
    }
}

enum class UiIconStyle(val displayName: String) {
    OUTLINED("Outlined"),
    ROUNDED("Rounded Soft"),
    SHARP("Precision Sharp");

    companion object {
        fun fromName(raw: String?): UiIconStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OUTLINED
    }
}

enum class UiKnobStyle(val displayName: String) {
    HARDWARE("Anodized Hardware"),
    GLASS("Frosted Dial"),
    MINIMAL("Hairline Minimal"),
    NEON_GLOW("Neon Reactive"),
    LIQUID("Fluid Arc");

    companion object {
        fun fromName(raw: String?): UiKnobStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HARDWARE
    }
}

enum class UiEqSliderStyle(val displayName: String) {
    HARDWARE_RAIL("Hardware Rail"),
    MINIMAL_LINE("Minimal Hairline"),
    NEON_BAR("Glowing Neon Bar"),
    LIQUID_CAPSULE("Fluid Capsule");

    companion object {
        fun fromName(raw: String?): UiEqSliderStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HARDWARE_RAIL
    }
}

enum class PreampPlacement(val displayName: String) {
    LEFT("Left"),
    RIGHT("Right"),
    TOP("Top Bar");

    companion object {
        fun fromName(raw: String?): PreampPlacement =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEFT
    }
}

enum class UiBackgroundMode(val displayName: String) {
    SOLID("Solid Matte"),
    GRADIENT("Layered Gradient"),
    ALBUM_ART("Album Art Backdrop"),
    CUSTOM_IMAGE("Custom Image");

    companion object {
        fun fromName(raw: String?): UiBackgroundMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GRADIENT
    }
}

enum class UiTransitionCurve(val displayName: String) {
    SNAPPY("Snappy"),
    SMOOTH("Smooth Ease"),
    SPRING("Liquid Spring");

    companion object {
        fun fromName(raw: String?): UiTransitionCurve =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SMOOTH
    }
}

enum class UiNavBarStyle(val displayName: String) {
    SOLID_DOCK("Docked Bar"),
    GLASS_FLOAT("Floating Glass"),
    MINIMAL_HAIRLINE("Minimal Hairline"),
    NEON_EDGE("Neon Rail"),
    LIQUID_CAPSULE("Liquid Capsule");

    companion object {
        fun fromName(raw: String?): UiNavBarStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SOLID_DOCK
    }
}

enum class UiNavBarPosition(val displayName: String) {
    BOTTOM("Bottom"),
    TOP("Top"),
    FLOATING("Floating Pill");

    companion object {
        fun fromName(raw: String?): UiNavBarPosition =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BOTTOM
    }
}

enum class HeroPresentationMode(val displayName: String) {
    FOLLOW_SWITCH("ART / VIS Switch"),
    ALWAYS_ARTWORK("Artwork Priority"),
    ALWAYS_VISUALIZER("Live Visualizer"),
    HYBRID_OVERLAY("Art + Reactive Overlay");

    companion object {
        fun fromName(raw: String?): HeroPresentationMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FOLLOW_SWITCH
    }
}

enum class HeroSizePreset(val displayName: String, val maxWidthDp: Int, val aspectRatio: Float) {
    COMPACT("Compact", 268, 1.18f),
    STANDARD("Standard", 356, 1.0f),
    LARGE("Large", 412, 0.94f),
    WIDE("Cinematic Wide", 440, 1.33f);

    companion object {
        fun fromName(raw: String?): HeroSizePreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STANDARD
    }
}

enum class ArtVisSwitchStyle(val displayName: String) {
    PILL("Segmented Pill"),
    ICON("Compact Icon"),
    MINIMAL_TEXT("Minimal Text");

    companion object {
        fun fromName(raw: String?): ArtVisSwitchStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PILL
    }
}

enum class ComponentSizePreset(val displayName: String) {
    COMPACT("Compact"),
    STANDARD("Standard"),
    EXPANDED("Expanded");

    companion object {
        fun fromName(raw: String?): ComponentSizePreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STANDARD
    }
}

enum class ComponentAlignment(val displayName: String) {
    STRETCH("Fill"),
    START("Left"),
    CENTER("Center"),
    END("Right");

    companion object {
        fun fromName(raw: String?): ComponentAlignment =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STRETCH
    }
}

enum class NavTabId(val defaultLabel: String, val route: String, val isProtected: Boolean) {
    HOME("Home", "dashboard", true),
    LIBRARY("Library", "library/songs", true),
    PLAYER("Player", "player", true),
    AUDIO("Audio", "audio_studio", true),
    SETTINGS("Settings", "settings", true),
    EQUALIZER("EQ", "equalizer", false),
    VISUALS("Visuals", "visualizer", false),
    STUDIO("Studio", "ui_studio", false);

    companion object {
        fun fromName(raw: String?): NavTabId? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

enum class CustomizableScreenId(val displayName: String, val description: String) {
    NOW_PLAYING("Now Playing", "Player hero stage, metadata, seekbar, transport & dock"),
    LIBRARY("Library", "Category strip, search/sort toolbar, quick tiles & track lists"),
    NAVIGATION_DRAWER("Navigation Drawer", "Brand header, mini card & destination ordering"),
    MINI_PLAYER("Mini-Player", "Persistent bar progress, artwork & quick controls"),
    BOTTOM_NAVIGATION("Bottom Navigation", "Primary tabs, ordering, style & dock position"),
    GRAPHIC_EQ("Graphic Equalizer", "Vertical slider rack, preamp placement, spectrum & presets"),
    PARAMETRIC_EQ("Parametric Equalizer", "Response graph, band selector, knobs & filter chips"),
    TONE("Tone Controls", "Bass/Treble rotary dials & DSP enhancement shelves"),
    EFFECTS("Audio Effects", "Gain stage, stereo matrix, compressor, reverb & limiter"),
    VISUALIZER_BROWSER("Visualization Browser", "Search bar, category filters, presets & 300-visual gallery"),
    FULLSCREEN_VISUALIZER("Full-Screen Visualizer", "HUD overlays, quick controls & transport deck"),
    SETTINGS("Settings", "Audio DSP, visual engine, appearance, library & about");

    companion object {
        fun fromName(raw: String?): CustomizableScreenId? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

enum class UiComponentId(
    val displayName: String,
    val screen: CustomizableScreenId,
    val isProtectedEssential: Boolean = false
) {
    // Now Playing (strict 11-step visual hierarchy preserved by default)
    PLAYER_HERO_STAGE("Visualization / Artwork Hero Panel", CustomizableScreenId.NOW_PLAYING, false),
    PLAYER_TRACK_INFO("Track Title, Artist & Favorite Actions", CustomizableScreenId.NOW_PLAYING, true),
    PLAYER_AUDIO_BADGES("Format & Active EQ Badges", CustomizableScreenId.NOW_PLAYING, false),
    PLAYER_SPECTRUM_STRIP("Live 32-Band Spectrum Strip", CustomizableScreenId.NOW_PLAYING, false),
    PLAYER_SEEKBAR("Playback Seekbar & Timestamps", CustomizableScreenId.NOW_PLAYING, true),
    PLAYER_TRANSPORT_CONTROLS("Transport Deck (Play/Pause/Next/Prev)", CustomizableScreenId.NOW_PLAYING, true),
    PLAYER_ACTION_DOCK("Secondary Action Dock (Queue/Lyrics/EQ/FX/Tempo/Vis)", CustomizableScreenId.NOW_PLAYING, false),
    PLAYER_LIBRARY_PROMPT("Empty Library Quick-Load Card", CustomizableScreenId.NOW_PLAYING, false),

    // Library
    LIB_CATEGORY_TABS("Library Category Strip", CustomizableScreenId.LIBRARY, true),
    LIB_SEARCH_AND_SORT("Search, Scan & Sort Toolbar", CustomizableScreenId.LIBRARY, false),
    LIB_QUICK_ACTIONS("Count Badge, Shuffle & Play All", CustomizableScreenId.LIBRARY, false),
    LIB_CONTENT_LIST("Tracks / Albums / Playlists Grid", CustomizableScreenId.LIBRARY, true),

    // Drawer
    DRAWER_BRAND_HEADER("Auralis Brand Header", CustomizableScreenId.NAVIGATION_DRAWER, false),
    DRAWER_NOW_PLAYING_CARD("Drawer Current Track Card", CustomizableScreenId.NAVIGATION_DRAWER, false),
    DRAWER_NAV_ITEMS("Drawer Destination Menu", CustomizableScreenId.NAVIGATION_DRAWER, true),

    // Mini-Player
    MINI_PROGRESS_BAR("Linear Track Progress Strip", CustomizableScreenId.MINI_PLAYER, false),
    MINI_ARTWORK("Mini-Player Album Cover", CustomizableScreenId.MINI_PLAYER, false),
    MINI_TRACK_INFO("Title & Elapsed Time", CustomizableScreenId.MINI_PLAYER, true),
    MINI_PREV_BUTTON("Previous Track Button", CustomizableScreenId.MINI_PLAYER, false),
    MINI_PLAY_PAUSE_BUTTON("Play / Pause Button", CustomizableScreenId.MINI_PLAYER, true),
    MINI_NEXT_BUTTON("Next Track Button", CustomizableScreenId.MINI_PLAYER, false),

    // Bottom Navigation
    NAV_TAB_BAR("Primary Navigation Bar", CustomizableScreenId.BOTTOM_NAVIGATION, true),

    // Graphic EQ
    EQ_HEADER_AND_TABS("EQ Master Header & Mode Switch", CustomizableScreenId.GRAPHIC_EQ, true),
    EQ_GRAPHIC_SLIDERS("Vertical Graphic Sliders & Preamp", CustomizableScreenId.GRAPHIC_EQ, true),
    EQ_CURVE_PREVIEW("Live Frequency Curve Preview", CustomizableScreenId.GRAPHIC_EQ, false),
    EQ_SPECTRUM_STRIP("Post-DSP Live Spectrum Analyzer", CustomizableScreenId.GRAPHIC_EQ, false),
    EQ_GAIN_RANGE("Gain Range Scale (±6 to ±24 dB)", CustomizableScreenId.GRAPHIC_EQ, false),
    EQ_PRESET_MANAGER("EQ Preset Bank & JSON Manager", CustomizableScreenId.GRAPHIC_EQ, false),

    // Parametric EQ
    PEQ_HEADER_AND_TABS("PEQ Header & Workspace Tabs", CustomizableScreenId.PARAMETRIC_EQ, true),
    PEQ_FREQUENCY_GRAPH("Interactive Transfer Curve Graph", CustomizableScreenId.PARAMETRIC_EQ, true),
    PEQ_BAND_SELECTOR("Color-Coded Band Strip", CustomizableScreenId.PARAMETRIC_EQ, true),
    PEQ_BAND_KNOBS("Freq / Gain / Q Rotary Knobs", CustomizableScreenId.PARAMETRIC_EQ, true),
    PEQ_FILTER_CHIPS("Filter Topology & Channel Chips", CustomizableScreenId.PARAMETRIC_EQ, false),
    PEQ_PRESET_MANAGER("Parametric Preset Bank", CustomizableScreenId.PARAMETRIC_EQ, false),

    // Tone
    TONE_HEADER_AND_TABS("Tone Master Header & Tabs", CustomizableScreenId.TONE, true),
    TONE_ROTARY_DIALS("Bass, Treble & Preamp Rotary Dials", CustomizableScreenId.TONE, true),
    TONE_DSP_SHELVES("DSP Shelf Enhancement Sliders", CustomizableScreenId.TONE, false),

    // Audio Effects
    FX_HEADER_AND_TABS("Effects Master Header & Tabs", CustomizableScreenId.EFFECTS, true),
    FX_GAIN_STAGE("Preamp & Output Trim Knobs", CustomizableScreenId.EFFECTS, false),
    FX_STEREO_MATRIX("Stereo Width, Balance & Crossfeed", CustomizableScreenId.EFFECTS, false),
    FX_COMPRESSOR("Dynamics Compressor Rack", CustomizableScreenId.EFFECTS, false),
    FX_REVERB("Algorithmic Reverb Rack", CustomizableScreenId.EFFECTS, false),
    FX_LIMITER("Brickwall Limiter Rack", CustomizableScreenId.EFFECTS, false),
    FX_DIAGNOSTICS("Live Effects Diagnostics (Expert)", CustomizableScreenId.EFFECTS, false),
    FX_PRESET_MANAGER("Effect Preset Bank & JSON", CustomizableScreenId.EFFECTS, false),

    // Visualization Browser
    VIS_BROWSER_SEARCH("Visual Search Bar", CustomizableScreenId.VISUALIZER_BROWSER, false),
    VIS_BROWSER_CATEGORIES("24-Category Filter Strip", CustomizableScreenId.VISUALIZER_BROWSER, false),
    VIS_BROWSER_PRESETS("Curated Visual Presets Row", CustomizableScreenId.VISUALIZER_BROWSER, false),
    VIS_BROWSER_GRID("300-Visualization Gallery Cards", CustomizableScreenId.VISUALIZER_BROWSER, true),

    // Fullscreen Visualizer
    FS_VIS_TOP_HUD("Top Title & Diagnostic HUD", CustomizableScreenId.FULLSCREEN_VISUALIZER, false),
    FS_VIS_ENGINE_CONTROLS("Quick Visual / Scope Tuning Drawer", CustomizableScreenId.FULLSCREEN_VISUALIZER, false),
    FS_VIS_TRANSPORT_HUD("Floating Playback & Mode Controls", CustomizableScreenId.FULLSCREEN_VISUALIZER, true),

    // Settings
    SETTINGS_UI_STUDIO_BANNER("Auralis UI Studio Quick Launcher", CustomizableScreenId.SETTINGS, true),
    SETTINGS_AUDIO_DSP("Audio Engine & DSP Preferences", CustomizableScreenId.SETTINGS, true),
    SETTINGS_VISUALS("Now Playing & OpenGL Visual Settings", CustomizableScreenId.SETTINGS, false),
    SETTINGS_THEME_APPEARANCE("Theme & Dynamic Accent Controls", CustomizableScreenId.SETTINGS, false),
    SETTINGS_LIBRARY("Library Scanner & SAF Importer", CustomizableScreenId.SETTINGS, false),
    SETTINGS_ABOUT("About & Architecture Info", CustomizableScreenId.SETTINGS, false);

    companion object {
        fun fromName(raw: String?): UiComponentId? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }

        fun componentsFor(screen: CustomizableScreenId): List<UiComponentId> =
            entries.filter { it.screen == screen }
    }
}

data class ScreenComponentSlot(
    val componentId: UiComponentId,
    val visible: Boolean = true,
    val sizePreset: ComponentSizePreset = ComponentSizePreset.STANDARD,
    val alignment: ComponentAlignment = ComponentAlignment.STRETCH,
    val spacingAfterDp: Int = 12
) {
    fun sanitized(): ScreenComponentSlot = copy(
        visible = if (componentId.isProtectedEssential) true else visible,
        spacingAfterDp = spacingAfterDp.coerceIn(0, 32)
    )
}

data class ScreenLayoutConfig(
    val screen: CustomizableScreenId,
    val slots: List<ScreenComponentSlot>
) {
    fun slotFor(componentId: UiComponentId): ScreenComponentSlot? =
        slots.firstOrNull { it.componentId == componentId }

    fun isVisible(componentId: UiComponentId): Boolean =
        slots.firstOrNull { it.componentId == componentId }?.visible ?: true
}

data class UiColorsConfig(
    val customColorsEnabled: Boolean = false,
    val accentArgb: Long = 0xFF2BFF7CL,
    val secondaryAccentArgb: Long = 0xFF56CCF2L,
    val backgroundArgb: Long = 0xFF050608L,
    val surfaceArgb: Long = 0xFF0D1015L,
    val surfaceVariantArgb: Long = 0xFF151922L,
    val primaryTextArgb: Long = 0xFFE9EFF7L,
    val secondaryTextArgb: Long = 0xFF8E9BAEL,
    val buttonContainerArgb: Long = 0xFF2BFF7CL,
    val buttonContentArgb: Long = 0xFF04140BL,
    val activeStateArgb: Long = 0xFF2BFF7CL,
    val inactiveStateArgb: Long = 0xFF6B778AL,
    val borderArgb: Long = 0xFF222936L,
    val gradientStartArgb: Long = 0xFF0A1420L,
    val gradientEndArgb: Long = 0xFF050608L,
    val surfaceAlpha: Float = 0.94f,
    val blurIntensityDp: Float = 16f
) {
    fun sanitized(): UiColorsConfig = copy(
        accentArgb = ensureOpaqueRgb(accentArgb),
        secondaryAccentArgb = ensureOpaqueRgb(secondaryAccentArgb),
        backgroundArgb = ensureOpaqueRgb(backgroundArgb),
        surfaceArgb = ensureOpaqueRgb(surfaceArgb),
        surfaceVariantArgb = ensureOpaqueRgb(surfaceVariantArgb),
        primaryTextArgb = ensureOpaqueRgb(primaryTextArgb),
        secondaryTextArgb = ensureOpaqueRgb(secondaryTextArgb),
        buttonContainerArgb = ensureOpaqueRgb(buttonContainerArgb),
        buttonContentArgb = ensureOpaqueRgb(buttonContentArgb),
        activeStateArgb = ensureOpaqueRgb(activeStateArgb),
        inactiveStateArgb = ensureOpaqueRgb(inactiveStateArgb),
        borderArgb = ensureOpaqueRgb(borderArgb),
        gradientStartArgb = ensureOpaqueRgb(gradientStartArgb),
        gradientEndArgb = ensureOpaqueRgb(gradientEndArgb),
        surfaceAlpha = surfaceAlpha.coerceIn(0.25f, 1.0f),
        blurIntensityDp = blurIntensityDp.coerceIn(0f, 36f)
    )

    companion object {
        fun ensureOpaqueRgb(argb: Long): Long = (argb and 0x00FFFFFFL) or 0xFF000000L
    }
}

data class UiTypographyConfig(
    val fontFamily: UiFontFamilyOption = UiFontFamilyOption.SANS_SERIF,
    val fontScale: Float = 1.0f,
    val weightPreset: UiFontWeightPreset = UiFontWeightPreset.REGULAR,
    val letterSpacingEm: Float = 0.0f,
    val tabularNumerals: Boolean = true
) {
    fun sanitized(): UiTypographyConfig = copy(
        fontScale = fontScale.coerceIn(0.82f, 1.32f),
        letterSpacingEm = letterSpacingEm.coerceIn(-0.04f, 0.14f)
    )
}

data class UiComponentStyleConfig(
    val cornerRadiusDp: Float = 14f,
    val borderWidthDp: Float = 1.0f,
    val shadowElevationDp: Float = 4f,
    val cardPaddingDp: Float = 12f,
    val sectionSpacingDp: Float = 12f,
    val buttonStyle: UiButtonStyle = UiButtonStyle.FILLED,
    val iconStyle: UiIconStyle = UiIconStyle.OUTLINED,
    val knobStyle: UiKnobStyle = UiKnobStyle.HARDWARE,
    val eqSliderStyle: UiEqSliderStyle = UiEqSliderStyle.HARDWARE_RAIL,
    val preampPlacement: PreampPlacement = PreampPlacement.LEFT,
    val showNumericEqValues: Boolean = true,
    val compactDensity: Boolean = false
) {
    fun sanitized(): UiComponentStyleConfig = copy(
        cornerRadiusDp = cornerRadiusDp.coerceIn(0f, 32f),
        borderWidthDp = borderWidthDp.coerceIn(0f, 3.0f),
        shadowElevationDp = shadowElevationDp.coerceIn(0f, 20f),
        cardPaddingDp = cardPaddingDp.coerceIn(6f, 24f),
        sectionSpacingDp = sectionSpacingDp.coerceIn(4f, 24f)
    )
}

data class UiBackgroundConfig(
    val mode: UiBackgroundMode = UiBackgroundMode.ALBUM_ART,
    val customImageUri: String? = null,
    val audioReactiveTint: Boolean = true,
    val backdropAlpha: Float = 0.24f,
    val backdropBlurDp: Float = 36f
) {
    fun sanitized(): UiBackgroundConfig = copy(
        customImageUri = customImageUri?.trim()?.takeIf { it.isNotEmpty() },
        backdropAlpha = backdropAlpha.coerceIn(0.05f, 0.75f),
        backdropBlurDp = backdropBlurDp.coerceIn(0f, 56f)
    )
}

data class UiAnimationConfig(
    val enabled: Boolean = true,
    val speedMultiplier: Float = 1.0f,
    val respectReducedMotion: Boolean = true,
    val transitionCurve: UiTransitionCurve = UiTransitionCurve.SMOOTH,
    val audioReactiveGlow: Boolean = true
) {
    fun sanitized(): UiAnimationConfig = copy(
        speedMultiplier = speedMultiplier.coerceIn(0.4f, 2.0f)
    )

    fun durationMs(baseMs: Int): Int {
        if (!enabled) return 0
        return (baseMs / speedMultiplier.coerceIn(0.4f, 2.0f)).roundToInt().coerceIn(40, 1400)
    }
}

data class UiNavigationConfig(
    val bottomTabOrder: List<NavTabId> = listOf(
        NavTabId.HOME,
        NavTabId.LIBRARY,
        NavTabId.PLAYER,
        NavTabId.AUDIO,
        NavTabId.SETTINGS
    ),
    val hiddenBottomTabs: Set<NavTabId> = setOf(
        NavTabId.EQUALIZER,
        NavTabId.VISUALS,
        NavTabId.STUDIO
    ),
    val showNavLabels: Boolean = true,
    val navBarStyle: UiNavBarStyle = UiNavBarStyle.GLASS_FLOAT,
    val navBarPosition: UiNavBarPosition = UiNavBarPosition.BOTTOM,
    val customTabLabels: Map<NavTabId, String> = emptyMap(),
    val drawerDestinationOrder: List<String> = emptyList(),
    val hiddenDrawerRoutes: Set<String> = emptySet()
) {
    fun visibleBottomTabs(): List<NavTabId> {
        val base = bottomTabOrder.distinct()
        val missingProtected = listOf(
            NavTabId.HOME,
            NavTabId.LIBRARY,
            NavTabId.PLAYER,
            NavTabId.AUDIO,
            NavTabId.SETTINGS
        ).filter { it !in base }
        val full = (base + missingProtected).distinct()
        val visible = full.filter { tab -> tab.isProtected || tab !in hiddenBottomTabs }
        return if (visible.size >= 2) visible else full.take(5)
    }

    fun labelFor(tab: NavTabId): String =
        customTabLabels[tab]?.trim()?.takeIf { it.isNotEmpty() } ?: tab.defaultLabel

    fun sanitized(): UiNavigationConfig {
        val validTabs = bottomTabOrder.distinct().ifEmpty {
            listOf(
                NavTabId.HOME,
                NavTabId.LIBRARY,
                NavTabId.PLAYER,
                NavTabId.AUDIO,
                NavTabId.SETTINGS
            )
        }
        val safeOrder = (validTabs + NavTabId.entries).distinct()
        val safeHidden = hiddenBottomTabs.filter { !it.isProtected }.toSet()
        val protectedDrawerRoutes = setOf("dashboard", "player", "library/songs", "audio_studio", "settings", "ui_studio")
        val safeHiddenDrawer = hiddenDrawerRoutes.filter { it !in protectedDrawerRoutes }.toSet()
        val cleanedLabels = customTabLabels
            .mapValues { it.value.trim().take(18) }
            .filterValues { it.isNotEmpty() }
        return copy(
            bottomTabOrder = safeOrder,
            hiddenBottomTabs = safeHidden,
            customTabLabels = cleanedLabels,
            drawerDestinationOrder = drawerDestinationOrder.distinct(),
            hiddenDrawerRoutes = safeHiddenDrawer
        )
    }
}

data class PlayerHeroConfig(
    val presentationMode: HeroPresentationMode = HeroPresentationMode.FOLLOW_SWITCH,
    val sizePreset: HeroSizePreset = HeroSizePreset.STANDARD,
    val cornerRadiusDp: Float = 18f,
    val showOverlayHint: Boolean = true,
    val expandOnTap: Boolean = true,
    val showBorder: Boolean = true,
    val artVisSwitchStyle: ArtVisSwitchStyle = ArtVisSwitchStyle.PILL
) {
    fun sanitized(): PlayerHeroConfig = copy(
        cornerRadiusDp = cornerRadiusDp.coerceIn(0f, 36f)
    )
}

data class UiConfig(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val designSystem: UiDesignSystem = UiDesignSystem.MODERN_GLASS,
    val colors: UiColorsConfig = UiColorsConfig(),
    val typography: UiTypographyConfig = UiTypographyConfig(),
    val componentStyle: UiComponentStyleConfig = UiComponentStyleConfig(),
    val background: UiBackgroundConfig = UiBackgroundConfig(),
    val animation: UiAnimationConfig = UiAnimationConfig(),
    val navigation: UiNavigationConfig = UiNavigationConfig(),
    val playerHero: PlayerHeroConfig = PlayerHeroConfig(),
    val screenLayouts: Map<CustomizableScreenId, ScreenLayoutConfig> = emptyMap()
) {
    fun layoutFor(screen: CustomizableScreenId): ScreenLayoutConfig {
        val configured = screenLayouts[screen]
        val defaultSlots = UiDesignSystemDefaults.defaultLayoutFor(screen, designSystem)
        if (configured == null || configured.slots.isEmpty()) {
            return ScreenLayoutConfig(screen = screen, slots = defaultSlots)
        }
        val expectedIds = UiComponentId.componentsFor(screen)
        val existingById = configured.slots.associateBy { it.componentId }
        val ordered = configured.slots
            .filter { it.componentId in expectedIds }
            .distinctBy { it.componentId }
            .map { it.sanitized() }
            .toMutableList()
        for (missing in expectedIds) {
            if (missing !in existingById) {
                val fallback = defaultSlots.firstOrNull { it.componentId == missing }
                    ?: ScreenComponentSlot(missing)
                ordered += fallback
            }
        }
        // Safety net: ensure at least PLAYER_TRANSPORT_CONTROLS or PLAYER_SEEKBAR cannot vanish
        return ScreenLayoutConfig(screen = screen, slots = ordered)
    }

    fun sanitized(): UiConfig {
        val normalizedLayouts = CustomizableScreenId.entries.associateWith { screen ->
            layoutFor(screen)
        }
        return copy(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            colors = colors.sanitized(),
            typography = typography.sanitized(),
            componentStyle = componentStyle.sanitized(),
            background = background.sanitized(),
            animation = animation.sanitized(),
            navigation = navigation.sanitized(),
            playerHero = playerHero.sanitized(),
            screenLayouts = normalizedLayouts
        )
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class UiProfile(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val updatedAtEpochMs: Long,
    val config: UiConfig
)
