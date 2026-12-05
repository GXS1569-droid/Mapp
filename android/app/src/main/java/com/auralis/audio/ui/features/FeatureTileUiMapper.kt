package com.auralis.audio.ui.features

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SurroundSound
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.ui.graphics.vector.ImageVector
import com.auralis.audio.domain.model.FeatureTileAction
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileIconKey
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlin.math.hypot

data class FeatureTileRuntime(
    val badgeText: String? = null,
    val highlighted: Boolean = false,
    val enabled: Boolean = true,
    val compactLabel: String? = null
)

data class TileBoundsRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(x: Float, y: Float): Boolean =
        x in left..right && y in top..bottom
}

/**
 * Pure-Kotlin coordinate hit-testing helper for Quick Settings-style tile drag-and-drop.
 */
object FeatureTileDragMath {

    fun findActiveReorderTargetIndex(
        pointerX: Float,
        pointerY: Float,
        activeTileBounds: Map<Int, TileBoundsRect>,
        itemCount: Int
    ): Int {
        if (itemCount <= 1 || activeTileBounds.isEmpty()) return 0

        activeTileBounds.entries.firstOrNull { (idx, rect) ->
            idx in 0 until itemCount && rect.contains(pointerX, pointerY)
        }?.let { return it.key }

        val validEntries = activeTileBounds.entries.filter { it.key in 0 until itemCount }
        if (validEntries.isEmpty()) return 0

        val minTop = validEntries.minOf { it.value.top }
        val maxBottom = validEntries.maxOf { it.value.bottom }
        if (pointerY < minTop) return 0
        if (pointerY > maxBottom) return itemCount - 1

        return validEntries.minByOrNull { (_, rect) ->
            val dy = (pointerY - rect.centerY) * 2.2f
            val dx = pointerX - rect.centerX
            hypot(dx, dy)
        }?.key ?: 0
    }

    fun findAvailableInsertTargetIndex(
        pointerX: Float,
        pointerY: Float,
        activeTileBounds: Map<Int, TileBoundsRect>,
        activeSectionBounds: TileBoundsRect?,
        itemCount: Int
    ): Int? {
        val hitDirect = activeTileBounds.entries.firstOrNull { (idx, rect) ->
            idx in 0 until itemCount && rect.contains(pointerX, pointerY)
        }
        val insideSection = hitDirect != null || activeSectionBounds?.contains(pointerX, pointerY) == true
        if (!insideSection) return null

        if (itemCount <= 0 || activeTileBounds.isEmpty()) return 0

        if (hitDirect != null) {
            val rect = hitDirect.value
            val idx = hitDirect.key
            return if (pointerX <= rect.centerX) idx else (idx + 1).coerceIn(0, itemCount)
        }

        val validEntries = activeTileBounds.entries.filter { it.key in 0 until itemCount }
        if (validEntries.isEmpty()) return itemCount

        val minTop = validEntries.minOf { it.value.top }
        val maxBottom = validEntries.maxOf { it.value.bottom }
        if (pointerY < minTop) return 0
        if (pointerY > maxBottom) return itemCount

        val nearest = validEntries.minByOrNull { (_, rect) ->
            val dy = (pointerY - rect.centerY) * 2.2f
            val dx = pointerX - rect.centerX
            hypot(dx, dy)
        } ?: return itemCount

        return if (pointerX <= nearest.value.centerX) {
            nearest.key.coerceIn(0, itemCount)
        } else {
            (nearest.key + 1).coerceIn(0, itemCount)
        }
    }
}

fun FeatureTileIconKey.toImageVector(
    isPlaying: Boolean = false,
    repeatMode: RepeatMode = RepeatMode.OFF,
    isFavorite: Boolean = false
): ImageVector = when (this) {
    FeatureTileIconKey.EQUALIZER -> Icons.Outlined.Equalizer
    FeatureTileIconKey.PARAMETRIC_EQ -> Icons.Outlined.Tune
    FeatureTileIconKey.TONE -> Icons.Outlined.GraphicEq
    FeatureTileIconKey.EFFECTS -> Icons.Outlined.Waves
    FeatureTileIconKey.REVERB -> Icons.Outlined.SurroundSound
    FeatureTileIconKey.COMPRESSOR -> Icons.Outlined.Speed
    FeatureTileIconKey.CROSSFEED -> Icons.Outlined.Headphones
    FeatureTileIconKey.STEREO_WIDTH -> Icons.Outlined.CompareArrows
    FeatureTileIconKey.BALANCE -> Icons.Outlined.VolumeUp
    FeatureTileIconKey.LIMITER -> Icons.Outlined.Shield
    FeatureTileIconKey.REPLAY_GAIN -> Icons.Outlined.GraphicEq
    FeatureTileIconKey.PLAY_PAUSE -> if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow
    FeatureTileIconKey.SHUFFLE -> Icons.Outlined.Shuffle
    FeatureTileIconKey.REPEAT -> if (repeatMode == RepeatMode.ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat
    FeatureTileIconKey.QUEUE -> Icons.AutoMirrored.Outlined.QueueMusic
    FeatureTileIconKey.PLAYBACK_SPEED -> Icons.Outlined.Speed
    FeatureTileIconKey.LYRICS -> Icons.Outlined.Lyrics
    FeatureTileIconKey.FAVORITES -> if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder
    FeatureTileIconKey.VISUAL_GALLERY -> Icons.Outlined.GridView
    FeatureTileIconKey.FULLSCREEN_VIS -> Icons.Outlined.Fullscreen
    FeatureTileIconKey.VISUAL_PRESETS -> Icons.Outlined.Bookmarks
    FeatureTileIconKey.OSCILLOSCOPE -> Icons.Outlined.ShowChart
    FeatureTileIconKey.ART_MODE -> Icons.Outlined.AutoGraph
    FeatureTileIconKey.SONGS -> Icons.Outlined.MusicNote
    FeatureTileIconKey.ALBUMS -> Icons.Outlined.Album
    FeatureTileIconKey.ARTISTS -> Icons.Outlined.PersonOutline
    FeatureTileIconKey.GENRES -> Icons.Outlined.Category
    FeatureTileIconKey.FOLDERS -> Icons.Outlined.FolderOpen
    FeatureTileIconKey.PLAYLISTS -> Icons.Outlined.LibraryMusic
    FeatureTileIconKey.RECENTLY_PLAYED -> Icons.Outlined.History
    FeatureTileIconKey.RECENTLY_ADDED -> Icons.Outlined.NewReleases
    FeatureTileIconKey.AUDIO_DIAGNOSTICS -> Icons.Outlined.Info
    FeatureTileIconKey.MUSIC_SCANNER -> Icons.Outlined.Refresh
    FeatureTileIconKey.ARTWORK -> Icons.Outlined.ImageSearch
    FeatureTileIconKey.AUDIO_PRESETS -> Icons.Outlined.Save
}

fun resolveFeatureTileRuntime(
    definition: FeatureTileDefinition,
    uiState: AuralisUiState
): FeatureTileRuntime {
    val playback = uiState.playback
    val track = playback.currentTrack
    val library = uiState.library
    val eq = uiState.equalizer
    val fx = uiState.effects
    val vis = uiState.visualizer
    val settings = uiState.settings

    return when (definition.action) {
        FeatureTileAction.OPEN_EQUALIZER -> FeatureTileRuntime(
            badgeText = if (eq.enabled) "ON" else "OFF",
            highlighted = eq.enabled,
            compactLabel = "EQ"
        )
        FeatureTileAction.OPEN_PARAMETRIC_EQ -> FeatureTileRuntime(
            badgeText = "${eq.parametricBands.count { it.enabled }}B",
            highlighted = eq.enabled && eq.topology.name == "PARAMETRIC",
            compactLabel = "PEQ"
        )
        FeatureTileAction.OPEN_TONE -> FeatureTileRuntime(
            badgeText = if (eq.bassDb != 0f || eq.trebleDb != 0f) "ACTIVE" else null,
            highlighted = eq.enabled && (eq.bassDb != 0f || eq.trebleDb != 0f),
            compactLabel = "Tone"
        )
        FeatureTileAction.OPEN_EFFECTS -> FeatureTileRuntime(
            badgeText = if (fx.effectsMasterEnabled) "ON" else "OFF",
            highlighted = fx.effectsMasterEnabled,
            compactLabel = "FX"
        )
        FeatureTileAction.OPEN_REVERB_SECTION -> FeatureTileRuntime(
            badgeText = if (fx.reverbEnabled) "ON" else "OFF",
            highlighted = fx.effectsMasterEnabled && fx.reverbEnabled,
            compactLabel = "Reverb"
        )
        FeatureTileAction.OPEN_COMPRESSOR_SECTION -> FeatureTileRuntime(
            badgeText = if (fx.compressorEnabled) "ON" else "OFF",
            highlighted = fx.effectsMasterEnabled && fx.compressorEnabled,
            compactLabel = "Comp"
        )
        FeatureTileAction.OPEN_CROSSFEED_SECTION -> FeatureTileRuntime(
            badgeText = if (fx.crossfeedEnabled) "ON" else "OFF",
            highlighted = fx.effectsMasterEnabled && fx.crossfeedEnabled,
            compactLabel = "Xfeed"
        )
        FeatureTileAction.OPEN_STEREO_WIDTH_SECTION -> FeatureTileRuntime(
            badgeText = if (fx.stereoWidenerEnabled) "${String.format("%.1f", fx.stereoWidth)}x" else "OFF",
            highlighted = fx.effectsMasterEnabled && fx.stereoWidenerEnabled,
            compactLabel = "Width"
        )
        FeatureTileAction.OPEN_BALANCE_SECTION -> FeatureTileRuntime(
            badgeText = if (kotlin.math.abs(fx.stereoBalance) > 0.02f) "BAL" else "CTR",
            highlighted = fx.effectsMasterEnabled && kotlin.math.abs(fx.stereoBalance) > 0.02f,
            compactLabel = "Bal"
        )
        FeatureTileAction.OPEN_LIMITER_SECTION -> FeatureTileRuntime(
            badgeText = if (fx.limiterEnabled) "ON" else "OFF",
            highlighted = fx.effectsMasterEnabled && fx.limiterEnabled,
            compactLabel = "Limit"
        )
        FeatureTileAction.OPEN_AUDIO_PRESETS -> FeatureTileRuntime(
            badgeText = "${uiState.presets.size}",
            highlighted = eq.activePresetId != null,
            compactLabel = "Presets"
        )
        FeatureTileAction.OPEN_AUDIO_DIAGNOSTICS -> FeatureTileRuntime(
            badgeText = "${uiState.eqDiagnostics.sampleRateHz / 1000}k",
            highlighted = playback.isPlaying,
            compactLabel = "Diag"
        )
        FeatureTileAction.TOGGLE_REPLAY_GAIN -> FeatureTileRuntime(
            badgeText = if (settings.replayGainEnabled) "ON" else "OFF",
            highlighted = settings.replayGainEnabled,
            compactLabel = "RG"
        )
        FeatureTileAction.TOGGLE_PLAY_PAUSE -> FeatureTileRuntime(
            badgeText = if (playback.isPlaying) "PLAY" else "PAUSE",
            highlighted = playback.isPlaying,
            enabled = track != null,
            compactLabel = if (playback.isPlaying) "Pause" else "Play"
        )
        FeatureTileAction.TOGGLE_SHUFFLE -> FeatureTileRuntime(
            badgeText = if (playback.shuffleEnabled) "ON" else "OFF",
            highlighted = playback.shuffleEnabled,
            compactLabel = "Shuffle"
        )
        FeatureTileAction.CYCLE_REPEAT -> FeatureTileRuntime(
            badgeText = when (playback.repeatMode) {
                RepeatMode.OFF -> "OFF"
                RepeatMode.ALL -> "ALL"
                RepeatMode.ONE -> "ONE"
            },
            highlighted = playback.repeatMode != RepeatMode.OFF,
            compactLabel = when (playback.repeatMode) {
                RepeatMode.ONE -> "Rpt 1"
                RepeatMode.ALL -> "Rpt All"
                RepeatMode.OFF -> "Repeat"
            }
        )
        FeatureTileAction.OPEN_QUEUE -> FeatureTileRuntime(
            badgeText = "${playback.queue.size}",
            highlighted = playback.queue.isNotEmpty(),
            compactLabel = "Queue (${playback.queue.size})"
        )
        FeatureTileAction.OPEN_PLAYBACK_SPEED -> FeatureTileRuntime(
            badgeText = "${"%.2f".format(playback.playbackSpeed)}x",
            highlighted = playback.playbackSpeed != 1.0f || playback.playbackPitch != 1.0f,
            compactLabel = "Tempo"
        )
        FeatureTileAction.OPEN_LYRICS -> FeatureTileRuntime(
            badgeText = null,
            highlighted = false,
            enabled = track != null,
            compactLabel = "Lyrics"
        )
        FeatureTileAction.TOGGLE_CURRENT_FAVORITE -> {
            val isFav = track != null && track.id in library.favoriteTrackIds
            FeatureTileRuntime(
                badgeText = if (isFav) "FAV" else null,
                highlighted = isFav,
                enabled = track != null,
                compactLabel = "Fav"
            )
        }
        FeatureTileAction.OPEN_VISUAL_GALLERY -> FeatureTileRuntime(
            badgeText = "${vis.availableVisualizations.size}",
            highlighted = vis.enabled,
            compactLabel = "Gallery"
        )
        FeatureTileAction.OPEN_FULLSCREEN_VIS -> FeatureTileRuntime(
            badgeText = if (vis.isFullScreen) "FULL" else null,
            highlighted = vis.enabled,
            compactLabel = "Full"
        )
        FeatureTileAction.OPEN_VISUAL_PRESETS -> FeatureTileRuntime(
            badgeText = "${uiState.visualPresets.size}",
            highlighted = vis.activePresetId != null,
            compactLabel = "Presets"
        )
        FeatureTileAction.ACTIVATE_OSCILLOSCOPE -> {
            val isScope = vis.visualizationMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE ||
                vis.visualizationMode == VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
            FeatureTileRuntime(
                badgeText = if (isScope) vis.visualizationMode.shortLabel else "SCOPE",
                highlighted = vis.enabled && isScope,
                compactLabel = "Scope"
            )
        }
        FeatureTileAction.TOGGLE_ART_MODE -> FeatureTileRuntime(
            badgeText = if (settings.playerInlineVisualizer) "VIS" else "ART",
            highlighted = settings.playerInlineVisualizer,
            compactLabel = if (settings.playerInlineVisualizer) "VIS" else "ART"
        )
        FeatureTileAction.OPEN_SONGS -> FeatureTileRuntime(badgeText = "${library.tracks.size}")
        FeatureTileAction.OPEN_ALBUMS -> FeatureTileRuntime(badgeText = "${library.albums.size}")
        FeatureTileAction.OPEN_ARTISTS -> FeatureTileRuntime(badgeText = "${library.artists.size}")
        FeatureTileAction.OPEN_GENRES -> FeatureTileRuntime(badgeText = "${library.genres.size}")
        FeatureTileAction.OPEN_FOLDERS -> FeatureTileRuntime(badgeText = "${library.folders.size}")
        FeatureTileAction.OPEN_PLAYLISTS -> FeatureTileRuntime(badgeText = "${library.playlists.size}")
        FeatureTileAction.OPEN_RECENTLY_PLAYED -> FeatureTileRuntime(badgeText = "${library.recentlyPlayedIds.size}")
        FeatureTileAction.OPEN_RECENTLY_ADDED -> FeatureTileRuntime(badgeText = "${library.tracks.size}")
        FeatureTileAction.OPEN_FAVORITES_LIBRARY -> FeatureTileRuntime(
            badgeText = "${library.favoriteTrackIds.size}",
            highlighted = library.favoriteTrackIds.isNotEmpty()
        )
        FeatureTileAction.RUN_MUSIC_SCANNER -> FeatureTileRuntime(
            badgeText = if (library.isScanning) "SCAN..." else "${library.tracks.size}",
            highlighted = library.isScanning,
            enabled = !library.isScanning,
            compactLabel = if (library.isScanning) "Scanning" else "Scan"
        )
        FeatureTileAction.OPEN_ARTWORK_MANAGER -> {
            val target = track ?: library.tracks.firstOrNull()
            FeatureTileRuntime(
                badgeText = null,
                highlighted = uiState.artworkSearch.targetTrack != null,
                enabled = target != null,
                compactLabel = "Artwork"
            )
        }
    }
}
