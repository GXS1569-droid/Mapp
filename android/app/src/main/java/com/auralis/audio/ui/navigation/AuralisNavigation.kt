package com.auralis.audio.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class AuralisDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "Home", Icons.Outlined.Dashboard),
    PLAYER("player", "Player", Icons.Outlined.PlayCircle),
    EQUALIZER("equalizer", "EQ", Icons.Outlined.Equalizer),
    EFFECTS("effects", "Effects", Icons.Outlined.GraphicEq),
    VISUALIZER("visualizer", "Visuals", Icons.Outlined.AutoGraph),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings)
}
