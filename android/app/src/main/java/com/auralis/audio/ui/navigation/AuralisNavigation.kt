package com.auralis.audio.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class AuralisDrawerSection(val title: String) {
    MAIN("MAIN"),
    AUDIO("AUDIO"),
    GENERAL("GENERAL")
}

enum class AuralisDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val drawerSection: AuralisDrawerSection?
) {
    DASHBOARD("dashboard", "Home", Icons.Outlined.Home, AuralisDrawerSection.MAIN),
    SONGS("library/songs", "Songs", Icons.Outlined.MusicNote, AuralisDrawerSection.MAIN),
    ALBUMS("library/albums", "Albums", Icons.Outlined.Album, AuralisDrawerSection.MAIN),
    ARTISTS("library/artists", "Artists", Icons.Outlined.PersonOutline, AuralisDrawerSection.MAIN),
    FOLDERS("library/folders", "Folders", Icons.Outlined.FolderOpen, AuralisDrawerSection.MAIN),
    PLAYLISTS("library/playlists", "Playlists", Icons.Outlined.QueueMusic, AuralisDrawerSection.MAIN),
    FAVORITES("library/favorites", "Favorites", Icons.Outlined.Favorite, AuralisDrawerSection.MAIN),

    EQUALIZER("equalizer", "Equalizer", Icons.Outlined.Equalizer, AuralisDrawerSection.AUDIO),
    EFFECTS("effects", "Effects", Icons.Outlined.GraphicEq, AuralisDrawerSection.AUDIO),
    VISUALIZER("visualizer", "Visualizer", Icons.Outlined.AutoGraph, AuralisDrawerSection.AUDIO),
    SHADER_LIBRARY("shader_library", "Shader Library", Icons.Outlined.GridView, AuralisDrawerSection.AUDIO),

    SETTINGS("settings", "Settings", Icons.Outlined.Settings, AuralisDrawerSection.GENERAL),
    ABOUT("about", "About Auralis", Icons.Outlined.Info, AuralisDrawerSection.GENERAL),

    PLAYER("player", "Now Playing", Icons.Outlined.PlayCircle, null),
    SHADER_DETAILS("shader_details/{shaderId}", "Shader Details", Icons.Outlined.Info, null);

    companion object {
        fun shaderDetailsRoute(shaderId: String): String = "shader_details/${Uri.encode(shaderId)}"

        fun fromRoute(route: String?): AuralisDestination {
            if (route != null && route.startsWith("shader_details/")) {
                return SHADER_DETAILS
            }
            return entries.firstOrNull { it.route == route } ?: DASHBOARD
        }
    }
}
