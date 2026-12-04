package com.auralis.audio.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.ThemePreference

@Composable
fun AuralisTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    dynamicAccentEnabled: Boolean = true,
    manualAccentPreset: AccentColorPreset = AccentColorPreset.NEON_GREEN,
    extractedAccentPalette: ExtractedAccentPalette? = null,
    content: @Composable () -> Unit
) {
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

    val targetPrimary = Color(if (useDarkTheme) activePalette.darkPrimaryArgb else activePalette.lightPrimaryArgb)
    val targetOnPrimary = Color(if (useDarkTheme) activePalette.darkOnPrimaryArgb else activePalette.lightOnPrimaryArgb)
    val targetPrimaryContainer = Color(if (useDarkTheme) activePalette.darkPrimaryContainerArgb else activePalette.lightPrimaryContainerArgb)
    val targetOnPrimaryContainer = Color(if (useDarkTheme) activePalette.darkOnPrimaryContainerArgb else activePalette.lightOnPrimaryContainerArgb)
    val targetSecondary = Color(if (useDarkTheme) activePalette.darkSecondaryArgb else activePalette.lightSecondaryArgb)
    val targetOnSecondary = Color(if (useDarkTheme) activePalette.darkOnSecondaryArgb else activePalette.lightOnSecondaryArgb)
    val targetSecondaryContainer = Color(if (useDarkTheme) activePalette.darkSecondaryContainerArgb else activePalette.lightSecondaryContainerArgb)
    val targetOnSecondaryContainer = Color(if (useDarkTheme) activePalette.darkOnSecondaryContainerArgb else activePalette.lightOnSecondaryContainerArgb)

    val animSpec = tween<Color>(durationMillis = 360)
    val primary by animateColorAsState(targetPrimary, animationSpec = animSpec, label = "primary_accent")
    val onPrimary by animateColorAsState(targetOnPrimary, animationSpec = animSpec, label = "on_primary_accent")
    val primaryContainer by animateColorAsState(targetPrimaryContainer, animationSpec = animSpec, label = "primary_container")
    val onPrimaryContainer by animateColorAsState(targetOnPrimaryContainer, animationSpec = animSpec, label = "on_primary_container")
    val secondary by animateColorAsState(targetSecondary, animationSpec = animSpec, label = "secondary_accent")
    val onSecondary by animateColorAsState(targetOnSecondary, animationSpec = animSpec, label = "on_secondary_accent")
    val secondaryContainer by animateColorAsState(targetSecondaryContainer, animationSpec = animSpec, label = "secondary_container")
    val onSecondaryContainer by animateColorAsState(targetOnSecondaryContainer, animationSpec = animSpec, label = "on_secondary_container")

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
            background = AuralisDarkBackground,
            onBackground = AuralisDarkOnSurface,
            surface = AuralisDarkSurface,
            onSurface = AuralisDarkOnSurface,
            surfaceVariant = AuralisDarkSurfaceVariant,
            onSurfaceVariant = AuralisDarkOnSurfaceVariant,
            surfaceContainerLowest = AuralisDarkBackground,
            surfaceContainerLow = AuralisDarkSurface,
            surfaceContainer = AuralisDarkSurfaceVariant,
            surfaceContainerHigh = AuralisDarkSurfaceElevated,
            surfaceContainerHighest = Color(0xFF212835),
            outline = AuralisDarkOutline,
            outlineVariant = Color(0xFF1A202A)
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
            background = AuralisLightBackground,
            onBackground = AuralisLightOnSurface,
            surface = AuralisLightSurface,
            onSurface = AuralisLightOnSurface,
            surfaceVariant = AuralisLightSurfaceVariant,
            onSurfaceVariant = AuralisLightOnSurfaceVariant,
            outline = AuralisLightOutline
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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuralisTypography,
        content = content
    )
}
