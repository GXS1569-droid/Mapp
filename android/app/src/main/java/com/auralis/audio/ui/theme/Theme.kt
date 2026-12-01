package com.auralis.audio.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.auralis.audio.domain.model.ThemePreference

private val AuralisDarkColorScheme = darkColorScheme(
    primary = AuralisCyanPrimaryDark,
    onPrimary = AuralisOnCyanDark,
    primaryContainer = AuralisCyanContainerDark,
    onPrimaryContainer = AuralisOnCyanContainerDark,
    secondary = AuralisAmberSecondaryDark,
    onSecondary = AuralisOnAmberDark,
    secondaryContainer = AuralisAmberContainerDark,
    onSecondaryContainer = AuralisOnAmberContainerDark,
    background = AuralisDarkBackground,
    onBackground = AuralisDarkOnSurface,
    surface = AuralisDarkSurface,
    onSurface = AuralisDarkOnSurface,
    surfaceVariant = AuralisDarkSurfaceVariant,
    onSurfaceVariant = AuralisDarkOnSurfaceVariant,
    outline = AuralisDarkOutline
)

private val AuralisLightColorScheme = lightColorScheme(
    primary = AuralisCyanPrimaryLight,
    onPrimary = AuralisOnCyanLight,
    primaryContainer = AuralisCyanContainerLight,
    onPrimaryContainer = AuralisOnCyanContainerLight,
    secondary = AuralisAmberSecondaryLight,
    onSecondary = AuralisOnAmberLight,
    secondaryContainer = AuralisAmberContainerLight,
    onSecondaryContainer = AuralisOnAmberContainerLight,
    background = AuralisLightBackground,
    onBackground = AuralisLightOnSurface,
    surface = AuralisLightSurface,
    onSurface = AuralisLightOnSurface,
    surfaceVariant = AuralisLightSurfaceVariant,
    onSurfaceVariant = AuralisLightOnSurfaceVariant,
    outline = AuralisLightOutline
)

@Composable
fun AuralisTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDarkTheme -> AuralisDarkColorScheme
        else -> AuralisLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuralisTypography,
        content = content
    )
}
