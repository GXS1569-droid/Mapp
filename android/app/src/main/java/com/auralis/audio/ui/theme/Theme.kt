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
    manualAccentPreset: AccentColorPreset = AccentColorPreset.VIOLET,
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

    val resolvedSemantic = remember(
        sanitizedConfig,
        useDarkTheme,
        dynamicAccentEnabled,
        manualAccentPreset,
        extractedAccentPalette
    ) {
        com.auralis.audio.ui.design.AuralisColorResolver.resolve(
            uiConfig = sanitizedConfig,
            useDarkTheme = useDarkTheme,
            dynamicAccentEnabled = dynamicAccentEnabled,
            manualAccentPreset = manualAccentPreset,
            extractedAccentPalette = extractedAccentPalette
        )
    }

    val customColors = sanitizedConfig.colors
    val targetPrimary = Color(resolvedSemantic.primaryAccentArgb)
    val targetOnPrimary = Color(resolvedSemantic.buttonContentArgb)
    val targetPrimaryContainer = if (customColors.customColorsEnabled && useDarkTheme) {
        Color(resolvedSemantic.elevatedSurfaceArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkPrimaryContainerArgb else activePalette.lightPrimaryContainerArgb)
    }
    val targetOnPrimaryContainer = if (customColors.customColorsEnabled && useDarkTheme) {
        Color(resolvedSemantic.primaryTextArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkOnPrimaryContainerArgb else activePalette.lightOnPrimaryContainerArgb)
    }
    val targetSecondary = Color(resolvedSemantic.secondaryAccentArgb)
    val targetOnSecondary = Color(if (useDarkTheme) activePalette.darkOnSecondaryArgb else activePalette.lightOnSecondaryArgb)
    val targetSecondaryContainer = if (customColors.customColorsEnabled && useDarkTheme) {
        Color(resolvedSemantic.elevatedSurfaceArgb)
    } else {
        Color(if (useDarkTheme) activePalette.darkSecondaryContainerArgb else activePalette.lightSecondaryContainerArgb)
    }
    val targetOnSecondaryContainer = if (customColors.customColorsEnabled && useDarkTheme) {
        Color(resolvedSemantic.primaryTextArgb)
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
        targetValue = Color(resolvedSemantic.surfaceBackgroundArgb),
        animationSpec = animSpec,
        label = "bg_color"
    )
    val surfaceColor by animateColorAsState(
        targetValue = Color(resolvedSemantic.cardBackgroundArgb),
        animationSpec = animSpec,
        label = "surface_color"
    )
    val surfaceVariantColor by animateColorAsState(
        targetValue = Color(resolvedSemantic.elevatedSurfaceArgb),
        animationSpec = animSpec,
        label = "surface_variant_color"
    )
    val primaryTextColor = Color(resolvedSemantic.primaryTextArgb)
    val secondaryTextColor = Color(resolvedSemantic.secondaryTextArgb)
    val borderColor = Color(resolvedSemantic.borderArgb)
    val surfaceHighColor = androidx.compose.ui.graphics.lerp(
        surfaceVariantColor,
        if (useDarkTheme) Color.White else Color.Black,
        if (useDarkTheme) 0.045f else 0.03f
    )
    val surfaceHighestColor = androidx.compose.ui.graphics.lerp(
        surfaceVariantColor,
        if (useDarkTheme) Color.White else Color.Black,
        if (useDarkTheme) 0.09f else 0.06f
    )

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
            surfaceContainerHigh = surfaceHighColor,
            surfaceContainerHighest = surfaceHighestColor,
            outline = borderColor,
            outlineVariant = borderColor.copy(alpha = 0.55f)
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
            surfaceContainerLowest = backgroundColor,
            surfaceContainerLow = surfaceColor,
            surfaceContainer = surfaceVariantColor,
            surfaceContainerHigh = surfaceHighColor,
            surfaceContainerHighest = surfaceHighestColor,
            outline = borderColor,
            outlineVariant = borderColor.copy(alpha = 0.55f)
        )
    }

    val resolvedTypography = remember(sanitizedConfig.typography) {
        resolveTypography(sanitizedConfig.typography)
    }

    // Keep semantic controls in lockstep with the animated Material palette.
    // This prevents album-art accent changes from snapping on sliders, icons and custom controls.
    val semanticButtonBackground by animateColorAsState(
        targetValue = Color(resolvedSemantic.buttonBackgroundArgb),
        animationSpec = animSpec,
        label = "semantic_button_background"
    )
    val semanticColors = remember(resolvedSemantic, primary, secondary, semanticButtonBackground) {
        com.auralis.audio.ui.design.AuralisSemanticColors.fromResolved(resolvedSemantic).copy(
            primaryAccent = primary,
            secondaryAccent = secondary,
            buttonBackground = semanticButtonBackground,
            selectedState = primary,
            sliderProgress = primary
        )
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
        LocalAuralisMotionReduced provides reducedMotion,
        com.auralis.audio.ui.design.LocalAuralisSemanticColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = resolvedTypography,
            content = content
        )
    }
}
