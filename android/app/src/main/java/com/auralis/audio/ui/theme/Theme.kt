package com.auralis.audio.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.ui.design.LocalAuralisMotionReduced
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.design.rememberSystemReducedMotion
import com.auralis.audio.ui.design.resolveTypography

@Composable
fun AuralisTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    dynamicAccentEnabled: Boolean = true,
    manualAccentPreset: AccentColorPreset = AccentColorPreset.NEON_GREEN,
    extractedAccentPalette: ExtractedAccentPalette? = null,
    uiConfig: UiConfig = UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS),
    content: @Composable () -> Unit
) {
    val sanitizedConfig = remember(uiConfig) { uiConfig.sanitized() }
    val useDarkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val activePalette = if (dynamicAccentEnabled && extractedAccentPalette != null) {
        extractedAccentPalette
    } else {
        AlbumArtworkPaletteEngine.fromPreset(manualAccentPreset)
    }

    val customColors = sanitizedConfig.colors
    val targetPrimary = if (customColors.customColorsEnabled) {
        Color(customColors.accentArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkPrimaryArgb else activePalette.lightPrimaryArgb)
    }
    val targetOnPrimary = if (customColors.customColorsEnabled) {
        Color(customColors.buttonContentArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkOnPrimaryArgb else activePalette.lightOnPrimaryArgb)
    }
    val targetPrimaryContainer = if (customColors.customColorsEnabled) {
        Color(customColors.surfaceVariantArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkPrimaryContainerArgb else activePalette.lightPrimaryContainerArgb)
    }
    val targetOnPrimaryContainer = if (customColors.customColorsEnabled) {
        Color(customColors.primaryTextArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkOnPrimaryContainerArgb else activePalette.lightOnPrimaryContainerArgb)
    }
    val targetSecondary = if (customColors.customColorsEnabled) {
        Color(customColors.secondaryAccentArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkSecondaryArgb else activePalette.lightSecondaryArgb)
    }
    val targetOnSecondary = Color(if (useDarkTheme) activePalette.darkOnSecondaryArgb else activePalette.lightOnSecondaryArgb)
    val targetSecondaryContainer = if (customColors.customColorsEnabled) {
        Color(customColors.surfaceVariantArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkSecondaryContainerArgb else activePalette.lightSecondaryContainerArgb)
    }
    val targetOnSecondaryContainer = if (customColors.customColorsEnabled) {
        Color(customColors.primaryTextArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkOnSecondaryContainerArgb else activePalette.lightOnSecondaryContainerArgb)
    }

    val reducedMotion = rememberSystemReducedMotion()
    val animDuration = if (sanitizedConfig.animation.enabled && !(sanitizedConfig.animation.respectReducedMotion && reducedMotion)) {
        sanitizedConfig.animation.durationMs(280)
    } else {
        0
    }
    val animSpec = tween<Color>(durationMillis = animDuration)

    val primary by animateColorAsState(targetPrimary, animationSpec = animSpec, label = "primary_accent")
    val onPrimary by animateColorAsState(targetOnPrimary, animationSpec = animSpec, label = "on_primary_accent")
    val primaryContainer by animateColorAsState(targetPrimaryContainer, animationSpec = animSpec, label = "primary_container")
    val onPrimaryContainer by animateColorAsState(targetOnPrimaryContainer, animationSpec = animSpec, label = "on_primary_container")
    val secondary by animateColorAsState(targetSecondary, animationSpec = animSpec, label = "secondary_accent")
    val onSecondary by animateColorAsState(targetOnSecondary, animationSpec = animSpec, label = "on_secondary_accent")
    val secondaryContainer by animateColorAsState(targetSecondaryContainer, animationSpec = animSpec, label = "secondary_container")
    val onSecondaryContainer by animateColorAsState(targetOnSecondaryContainer, animationSpec = animSpec, label = "on_secondary_container")

    val backgroundColor by animateColorAsState(
        targetValue = if (useDarkTheme) Color(customColors.backgroundArgb) else AuralisLightBackground,
        animationSpec = animSpec,
        label = "bg_color"
    )
    val surfaceColor by animateColorAsState(
        targetValue = if (useDarkTheme) Color(customColors.surfaceArgb) else AuralisLightSurface,
        animationSpec = animSpec,
        label = "surface_color"
    )
    val surfaceVariantColor by animateColorAsState(
        targetValue = if (useDarkTheme) Color(customColors.surfaceVariantArgb) else AuralisLightSurfaceVariant,
        animationSpec = animSpec,
        label = "surface_variant_color"
    )
    val primaryTextColor = if (useDarkTheme) Color(customColors.primaryTextArgb) else AuralisLightOnSurface
    val secondaryTextColor = if (useDarkTheme) Color(customColors.secondaryTextArgb) else AuralisLightOnSurfaceVariant
    val borderColor = if (useDarkTheme) Color(customColors.borderArgb) else AuralisLightOutline

    val colorScheme = if (useDarkTheme) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = secondary,
            onTertiary = onSecondary,
            background = backgroundColor,
            onBackground = primaryTextColor,
            surface = surfaceColor,
            onSurface = primaryTextColor,
            surfaceVariant = surfaceVariantColor,
            onSurfaceVariant = secondaryTextColor,
            surfaceContainerLowest = backgroundColor,
            surfaceContainerLow = surfaceColor,
            surfaceContainer = surfaceVariantColor,
            surfaceContainerHigh = Color(customColors.surfaceVariantArgb),
            surfaceContainerHighest = Color(customColors.surfaceVariantArgb),
            outline = borderColor,
            outlineVariant = borderColor.copy(alpha = 0.65f)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = secondary,
            onTertiary = onSecondary,
            background = backgroundColor,
            onBackground = primaryTextColor,
            surface = surfaceColor,
            onSurface = primaryTextColor,
            surfaceVariant = surfaceVariantColor,
            onSurfaceVariant = secondaryTextColor,
            outline = borderColor
        )
    }

    val resolvedTypography = remember(sanitizedConfig.typography) {
        resolveTypography(sanitizedConfig.typography)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDarkTheme
                    isAppearanceLightNavigationBars = !useDarkTheme
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalAuralisUiConfig provides sanitizedConfig,
        LocalAuralisMotionReduced provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = resolvedTypography,
            content = content
        )
    }
}
