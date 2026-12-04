package com.auralis.audio.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.UiColorsConfig
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.ui.theme.AlbumArtworkPaletteEngine
import com.auralis.audio.ui.theme.ExtractedAccentPalette
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin semantic color palette resolved from [UiConfig] + active Light/Dark theme +
 * optional dynamic album palette. Tested directly on JVM without Compose runtime dependencies.
 */
data class ResolvedSemanticPalette(
    val primaryTextArgb: Long,
    val secondaryTextArgb: Long,
    val primaryIconArgb: Long,
    val secondaryIconArgb: Long,
    val primaryAccentArgb: Long,
    val secondaryAccentArgb: Long,
    val surfaceBackgroundArgb: Long,
    val elevatedSurfaceArgb: Long,
    val cardBackgroundArgb: Long,
    val buttonBackgroundArgb: Long,
    val buttonContentArgb: Long,
    val borderArgb: Long,
    val selectedStateArgb: Long,
    val disabledStateArgb: Long,
    val sliderTrackArgb: Long,
    val sliderProgressArgb: Long
) {
    fun rolePairs(): List<Pair<String, Long>> = listOf(
        "Primary Text" to primaryTextArgb,
        "Secondary Text" to secondaryTextArgb,
        "Primary Icon" to primaryIconArgb,
        "Secondary Icon" to secondaryIconArgb,
        "Primary Accent" to primaryAccentArgb,
        "Secondary Accent" to secondaryAccentArgb,
        "Surface Background" to surfaceBackgroundArgb,
        "Elevated Surface" to elevatedSurfaceArgb,
        "Card Background" to cardBackgroundArgb,
        "Button Background" to buttonBackgroundArgb,
        "Button Content" to buttonContentArgb,
        "Border" to borderArgb,
        "Selected State" to selectedStateArgb,
        "Disabled State" to disabledStateArgb,
        "Slider Track" to sliderTrackArgb,
        "Slider Progress" to sliderProgressArgb
    )
}

@Immutable
data class AuralisSemanticColors(
    val primaryText: Color,
    val secondaryText: Color,
    val primaryIcon: Color,
    val secondaryIcon: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val surfaceBackground: Color,
    val elevatedSurface: Color,
    val cardBackground: Color,
    val buttonBackground: Color,
    val buttonContent: Color,
    val border: Color,
    val selectedState: Color,
    val disabledState: Color,
    val sliderTrack: Color,
    val sliderProgress: Color
) {
    companion object {
        fun fromResolved(palette: ResolvedSemanticPalette): AuralisSemanticColors =
            AuralisSemanticColors(
                primaryText = Color(palette.primaryTextArgb),
                secondaryText = Color(palette.secondaryTextArgb),
                primaryIcon = Color(palette.primaryIconArgb),
                secondaryIcon = Color(palette.secondaryIconArgb),
                primaryAccent = Color(palette.primaryAccentArgb),
                secondaryAccent = Color(palette.secondaryAccentArgb),
                surfaceBackground = Color(palette.surfaceBackgroundArgb),
                elevatedSurface = Color(palette.elevatedSurfaceArgb),
                cardBackground = Color(palette.cardBackgroundArgb),
                buttonBackground = Color(palette.buttonBackgroundArgb),
                buttonContent = Color(palette.buttonContentArgb),
                border = Color(palette.borderArgb),
                selectedState = Color(palette.selectedStateArgb),
                disabledState = Color(palette.disabledStateArgb),
                sliderTrack = Color(palette.sliderTrackArgb),
                sliderProgress = Color(palette.sliderProgressArgb)
            )
    }
}

val LocalAuralisSemanticColors = staticCompositionLocalOf {
    AuralisSemanticColors.fromResolved(
        AuralisColorResolver.resolve(
            uiConfig = UiConfig(),
            useDarkTheme = true,
            dynamicAccentEnabled = true,
            manualAccentPreset = AccentColorPreset.NEON_GREEN,
            extractedAccentPalette = null
        )
    )
}

object AuralisColorResolver {

    private const val LIGHT_BG_ARGB = 0xFFF2F5F8L
    private const val LIGHT_SURFACE_ARGB = 0xFFFFFFFFL
    private const val LIGHT_SURFACE_ELEVATED_ARGB = 0xFFEAEFF5L
    private const val LIGHT_TEXT_PRIMARY_ARGB = 0xFF10161DL
    private const val LIGHT_TEXT_SECONDARY_ARGB = 0xFF475464L
    private const val LIGHT_BORDER_ARGB = 0xFFC0CDDBL
    private const val LIGHT_DISABLED_ARGB = 0xFF6B7786L

    fun resolve(
        uiConfig: UiConfig,
        useDarkTheme: Boolean = true,
        dynamicAccentEnabled: Boolean = true,
        manualAccentPreset: AccentColorPreset = AccentColorPreset.NEON_GREEN,
        extractedAccentPalette: ExtractedAccentPalette? = null
    ): ResolvedSemanticPalette {
        val safe = uiConfig.sanitized()
        val colors = safe.colors
        val activePalette = if (dynamicAccentEnabled && extractedAccentPalette != null) {
            extractedAccentPalette
        } else {
            AlbumArtworkPaletteEngine.fromPreset(manualAccentPreset)
        }

        val surfaceBg = if (useDarkTheme) {
            UiColorsConfig.ensureOpaqueRgb(colors.backgroundArgb)
        } else {
            LIGHT_BG_ARGB
        }
        val cardBg = if (useDarkTheme) {
            UiColorsConfig.ensureOpaqueRgb(colors.surfaceArgb)
        } else {
            LIGHT_SURFACE_ARGB
        }
        val elevatedSurface = if (useDarkTheme) {
            UiColorsConfig.ensureOpaqueRgb(colors.surfaceVariantArgb)
        } else {
            LIGHT_SURFACE_ELEVATED_ARGB
        }

        val rawPrimaryAccent = if (colors.customColorsEnabled) {
            UiColorsConfig.ensureOpaqueRgb(colors.accentArgb)
        } else {
            (if (useDarkTheme) activePalette.darkPrimaryArgb else activePalette.lightPrimaryArgb).toLong() and 0xFFFFFFFFL
        }
        val primaryAccent = ensureMinimumContrast(
            fgArgb = rawPrimaryAccent,
            bgArgb = cardBg,
            minRatio = 3.2,
            preferLightOnDark = useDarkTheme
        )

        val rawSecondaryAccent = if (colors.customColorsEnabled) {
            UiColorsConfig.ensureOpaqueRgb(colors.secondaryAccentArgb)
        } else {
            (if (useDarkTheme) activePalette.darkSecondaryArgb else activePalette.lightSecondaryArgb).toLong() and 0xFFFFFFFFL
        }
        val secondaryAccent = ensureMinimumContrast(
            fgArgb = rawSecondaryAccent,
            bgArgb = cardBg,
            minRatio = 3.2,
            preferLightOnDark = useDarkTheme
        )

        val rawPrimaryText = if (useDarkTheme) {
            UiColorsConfig.ensureOpaqueRgb(colors.primaryTextArgb)
        } else {
            LIGHT_TEXT_PRIMARY_ARGB
        }
        val primaryText = ensureMinimumContrast(
            fgArgb = rawPrimaryText,
            bgArgb = cardBg,
            minRatio = 4.5,
            preferLightOnDark = isDarkColor(cardBg)
        )

        val rawSecondaryText = if (useDarkTheme) {
            UiColorsConfig.ensureOpaqueRgb(colors.secondaryTextArgb)
        } else {
            LIGHT_TEXT_SECONDARY_ARGB
        }
        val secondaryText = ensureMinimumContrast(
            fgArgb = rawSecondaryText,
            bgArgb = cardBg,
            minRatio = 4.5,
            preferLightOnDark = isDarkColor(cardBg)
        )

        val rawButtonBg = if (colors.customColorsEnabled) {
            UiColorsConfig.ensureOpaqueRgb(colors.buttonContainerArgb)
        } else {
            primaryAccent
        }
        val rawButtonContent = if (colors.customColorsEnabled) {
            UiColorsConfig.ensureOpaqueRgb(colors.buttonContentArgb)
        } else {
            (if (useDarkTheme) activePalette.darkOnPrimaryArgb else activePalette.lightOnPrimaryArgb).toLong() and 0xFFFFFFFFL
        }
        val buttonContent = ensureBestContrastOnBackground(rawButtonContent, rawButtonBg, minRatio = 4.5)

        val rawSelectedState = if (colors.customColorsEnabled) {
            UiColorsConfig.ensureOpaqueRgb(colors.activeStateArgb)
        } else {
            primaryAccent
        }
        val selectedState = ensureMinimumContrast(
            fgArgb = rawSelectedState,
            bgArgb = cardBg,
            minRatio = 3.2,
            preferLightOnDark = isDarkColor(cardBg)
        )

        val rawInactive = if (useDarkTheme) {
            UiColorsConfig.ensureOpaqueRgb(colors.inactiveStateArgb)
        } else {
            LIGHT_DISABLED_ARGB
        }
        val disabledState = ensureMinimumContrast(
            fgArgb = rawInactive,
            bgArgb = cardBg,
            minRatio = 3.0,
            preferLightOnDark = isDarkColor(cardBg)
        )

        val border = if (useDarkTheme) {
            UiColorsConfig.ensureOpaqueRgb(colors.borderArgb)
        } else {
            LIGHT_BORDER_ARGB
        }

        val secondaryIcon = ensureMinimumContrast(
            fgArgb = blendArgb(secondaryText, disabledState, 0.25f),
            bgArgb = cardBg,
            minRatio = 3.6,
            preferLightOnDark = isDarkColor(cardBg)
        )

        val sliderTrack = if (isDarkColor(cardBg)) {
            blendArgb(elevatedSurface, border, 0.45f)
        } else {
            LIGHT_BORDER_ARGB
        }

        return ResolvedSemanticPalette(
            primaryTextArgb = primaryText,
            secondaryTextArgb = secondaryText,
            primaryIconArgb = primaryText,
            secondaryIconArgb = secondaryIcon,
            primaryAccentArgb = primaryAccent,
            secondaryAccentArgb = secondaryAccent,
            surfaceBackgroundArgb = surfaceBg,
            elevatedSurfaceArgb = elevatedSurface,
            cardBackgroundArgb = cardBg,
            buttonBackgroundArgb = rawButtonBg,
            buttonContentArgb = buttonContent,
            borderArgb = border,
            selectedStateArgb = selectedState,
            disabledStateArgb = disabledState,
            sliderTrackArgb = sliderTrack,
            sliderProgressArgb = primaryAccent
        )
    }

    fun contrastRatio(foregroundArgb: Long, backgroundArgb: Long): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun isDarkColor(argb: Long): Boolean = relativeLuminance(argb) < 0.35

    fun relativeLuminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val srgb = ((argb ushr shift) and 0xFFL) / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun ensureMinimumContrast(
        fgArgb: Long,
        bgArgb: Long,
        minRatio: Double,
        preferLightOnDark: Boolean = isDarkColor(bgArgb)
    ): Long {
        val opaqueFg = UiColorsConfig.ensureOpaqueRgb(fgArgb)
        if (contrastRatio(opaqueFg, bgArgb) >= minRatio) return opaqueFg
        val targetArgb = if (preferLightOnDark) 0xFFF5F8FFL else 0xFF0B1018L
        for (step in 1..20) {
            val blended = blendArgb(opaqueFg, targetArgb, step / 20f)
            if (contrastRatio(blended, bgArgb) >= minRatio) {
                return blended
            }
        }
        return if (contrastRatio(0xFFFFFFFFL, bgArgb) >= contrastRatio(0xFF000000L, bgArgb)) {
            0xFFFFFFFFL
        } else {
            0xFF0B1018L
        }
    }

    private fun ensureBestContrastOnBackground(
        preferredFg: Long,
        bgArgb: Long,
        minRatio: Double
    ): Long {
        val opaqueFg = UiColorsConfig.ensureOpaqueRgb(preferredFg)
        if (contrastRatio(opaqueFg, bgArgb) >= minRatio) return opaqueFg
        val darkChoice = 0xFF05080DL
        val lightChoice = 0xFFF8FAFFL
        return if (contrastRatio(darkChoice, bgArgb) >= contrastRatio(lightChoice, bgArgb)) {
            darkChoice
        } else {
            lightChoice
        }
    }

    fun blendArgb(fromArgb: Long, toArgb: Long, fraction: Float): Long {
        val t = fraction.coerceIn(0f, 1f)
        val r1 = ((fromArgb ushr 16) and 0xFFL).toInt()
        val g1 = ((fromArgb ushr 8) and 0xFFL).toInt()
        val b1 = (fromArgb and 0xFFL).toInt()
        val r2 = ((toArgb ushr 16) and 0xFFL).toInt()
        val g2 = ((toArgb ushr 8) and 0xFFL).toInt()
        val b2 = (toArgb and 0xFFL).toInt()
        val r = (r1 + (r2 - r1) * t).roundToInt().coerceIn(0, 255)
        val g = (g1 + (g2 - g1) * t).roundToInt().coerceIn(0, 255)
        val b = (b1 + (b2 - b1) * t).roundToInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }
}
