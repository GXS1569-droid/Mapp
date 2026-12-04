package com.auralis.audio.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.auralis.audio.domain.model.NavTabId

enum class EqualizerWorkspaceTab(val label: String) {
    GRAPHIC("Graphic EQ"),
    PARAMETRIC("Parametric"),
    TONE("Tone"),
    EFFECTS("Effects")
}

enum class AuralisPrimaryTab(
    val navTabId: NavTabId,
    val label: String,
    val icon: ImageVector,
    val destination: AuralisDestination
) {
    LIBRARY(NavTabId.LIBRARY, "Library", Icons.Outlined.LibraryMusic, AuralisDestination.SONGS),
    PLAYER(NavTabId.PLAYER, "Player", Icons.Outlined.PlayCircle, AuralisDestination.PLAYER),
    EQUALIZER(NavTabId.EQUALIZER, "EQ", Icons.Outlined.Equalizer, AuralisDestination.EQUALIZER),
    VISUALS(NavTabId.VISUALS, "Visuals", Icons.Outlined.AutoGraph, AuralisDestination.VISUALIZER);

    companion object {
        fun fromNavTabId(id: NavTabId): AuralisPrimaryTab? = when (id) {
            NavTabId.LIBRARY -> LIBRARY
            NavTabId.PLAYER -> PLAYER
            NavTabId.EQUALIZER -> EQUALIZER
            NavTabId.VISUALS -> VISUALS
            NavTabId.STUDIO -> null
        }
    }
}

fun NavTabId.resolveIcon(): ImageVector =
    AuralisPrimaryTab.fromNavTabId(this)?.icon ?: Icons.Outlined.Palette

fun NavTabId.resolveDestination(): AuralisDestination =
    AuralisPrimaryTab.fromNavTabId(this)?.destination ?: AuralisDestination.UI_STUDIO

enum class AuralisDrawerSection(val title: String) {
    LIBRARY("LIBRARY"),
    AUDIO("AUDIO & VISUALS"),
    GENERAL("SYSTEM")
}

enum class AuralisDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val drawerSection: AuralisDrawerSection?,
    val eqWorkspaceTab: EqualizerWorkspaceTab? = null
) {
    DASHBOARD("dashboard", "Library Home", Icons.Outlined.Home, AuralisDrawerSection.LIBRARY),
    SONGS("library/songs", "All Songs", Icons.Outlined.MusicNote, AuralisDrawerSection.LIBRARY),
    ALBUMS("library/albums", "Albums", Icons.Outlined.Album, AuralisDrawerSection.LIBRARY),
    ARTISTS("library/artists", "Artists", Icons.Outlined.PersonOutline, AuralisDrawerSection.LIBRARY),
    GENRES("library/genres", "Genres", Icons.Outlined.Category, AuralisDrawerSection.LIBRARY),
    FOLDERS("library/folders", "Folders", Icons.Outlined.FolderOpen, AuralisDrawerSection.LIBRARY),
    PLAYLISTS("library/playlists", "Playlists", Icons.Outlined.LibraryMusic, AuralisDrawerSection.LIBRARY),
    FAVORITES("library/favorites", "Favorites", Icons.Outlined.Favorite, AuralisDrawerSection.LIBRARY),
    RECENTLY_PLAYED("library/recent", "Recently Played", Icons.Outlined.History, AuralisDrawerSection.LIBRARY),
    RECENTLY_ADDED("library/added", "Recently Added", Icons.Outlined.NewReleases, AuralisDrawerSection.LIBRARY),
    QUEUE("library/queue", "Active Queue", Icons.AutoMirrored.Outlined.QueueMusic, AuralisDrawerSection.LIBRARY),

    EQUALIZER("equalizer", "Graphic Equalizer", Icons.Outlined.Equalizer, AuralisDrawerSection.AUDIO, EqualizerWorkspaceTab.GRAPHIC),
    PARAMETRIC_EQ("equalizer/parametric", "Parametric EQ", Icons.Outlined.Tune, AuralisDrawerSection.AUDIO, EqualizerWorkspaceTab.PARAMETRIC),
    TONE("equalizer/tone", "Tone (Bass & Treble)", Icons.Outlined.GraphicEq, AuralisDrawerSection.AUDIO, EqualizerWorkspaceTab.TONE),
    EFFECTS("effects", "Audio Effects", Icons.Outlined.Tune, AuralisDrawerSection.AUDIO, EqualizerWorkspaceTab.EFFECTS),
    VISUALIZER("visualizer", "Visualizations & Scopes", Icons.Outlined.AutoGraph, AuralisDrawerSection.AUDIO),
    VISUALIZER_BROWSER("visualizer_browser", "Visual Browser (300)", Icons.Outlined.GridView, AuralisDrawerSection.AUDIO),

    UI_STUDIO("ui_studio", "Auralis UI Studio", Icons.Outlined.Palette, AuralisDrawerSection.GENERAL),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings, AuralisDrawerSection.GENERAL),
    ABOUT("about", "About Auralis", Icons.Outlined.Info, AuralisDrawerSection.GENERAL),

    PLAYER("player", "Now Playing", Icons.Outlined.PlayCircle, null);

    fun primaryTab(): AuralisPrimaryTab? = when (this) {
        DASHBOARD,
        SONGS,
        ALBUMS,
        ARTISTS,
        GENRES,
        FOLDERS,
        PLAYLISTS,
        FAVORITES,
        RECENTLY_PLAYED,
        RECENTLY_ADDED,
        QUEUE -> AuralisPrimaryTab.LIBRARY
        PLAYER -> AuralisPrimaryTab.PLAYER
        EQUALIZER,
        PARAMETRIC_EQ,
        TONE,
        EFFECTS -> AuralisPrimaryTab.EQUALIZER
        VISUALIZER,
        VISUALIZER_BROWSER -> AuralisPrimaryTab.VISUALS
        UI_STUDIO,
        SETTINGS,
        ABOUT -> null
    }

    companion object {
        fun fromRoute(route: String?): AuralisDestination {
            return entries.firstOrNull { it.route == route } ?: PLAYER
        }
    }
}
