package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.AudioAlbum
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.navigation.AuralisDestination
import com.auralis.audio.ui.viewmodel.AuralisUiState

private data class QuickDestinationTile(
    val title: String,
    val countLabel: String,
    val icon: ImageVector,
    val destination: AuralisDestination
)

@Composable
fun DashboardScreen(
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    onScanDeviceMusic: () -> Unit,
    onPickAudioFiles: (List<Uri>) -> Unit,
    onPlayLibraryTracks: (List<AudioTrack>, Int) -> Unit,
    onShuffleAllTracks: (List<AudioTrack>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onNavigate: (AuralisDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val library = uiState.library
    val playback = uiState.playback
    val activeTrack = playback.currentTrack

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickAudioFiles(uris)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onScanDeviceMusic()
        }
    }

    val resolvedActiveArt = rememberTrackArtwork(
        track = activeTrack,
        artworkManager = artworkManager,
        artworkRevision = library.artworkRevision,
        maxDimensionPx = 320
    )

    val recentlyPlayedTracks = remember(library.tracks, library.recentlyPlayedIds) {
        val byId = library.tracks.associateBy { it.id }
        library.recentlyPlayedIds.mapNotNull { byId[it] }.take(15)
    }

    val recentlyAddedTracks = remember(library.tracks) {
        library.tracks.sortedByDescending { it.dateAddedSec }.take(15)
    }

    val favoriteTracks = remember(library.tracks, library.favoriteTrackIds) {
        library.tracks.filter { it.id in library.favoriteTrackIds }.take(10)
    }

    val recentlyPlayedAlbums = remember(recentlyPlayedTracks, library.albums) {
        val albumsByKey = library.albums.associateBy { it.albumKey }
        recentlyPlayedTracks
            .map { it.albumKey }
            .distinct()
            .mapNotNull { albumsByKey[it] }
            .take(12)
    }

    val quickTiles = remember(
        library.tracks.size,
        library.albums.size,
        library.artists.size,
        library.genres.size,
        library.folders.size,
        library.playlists.size,
        library.favoriteTrackIds.size,
        library.recentlyPlayedIds.size,
        playback.queue.size
    ) {
        listOf(
            QuickDestinationTile("Songs", "${library.tracks.size}", Icons.Outlined.MusicNote, AuralisDestination.SONGS),
            QuickDestinationTile("Albums", "${library.albums.size}", Icons.Outlined.Album, AuralisDestination.ALBUMS),
            QuickDestinationTile("Artists", "${library.artists.size}", Icons.Outlined.PersonOutline, AuralisDestination.ARTISTS),
            QuickDestinationTile("Genres", "${library.genres.size}", Icons.Outlined.Category, AuralisDestination.GENRES),
            QuickDestinationTile("Folders", "${library.folders.size}", Icons.Outlined.FolderOpen, AuralisDestination.FOLDERS),
            QuickDestinationTile("Playlists", "${library.playlists.size}", Icons.Outlined.LibraryMusic, AuralisDestination.PLAYLISTS),
            QuickDestinationTile("Favorites", "${library.favoriteTrackIds.size}", Icons.Outlined.Favorite, AuralisDestination.FAVORITES),
            QuickDestinationTile("Recent", "${library.recentlyPlayedIds.size}", Icons.Outlined.History, AuralisDestination.RECENTLY_PLAYED),
            QuickDestinationTile("Queue", "${playback.queue.size}", Icons.AutoMirrored.Outlined.QueueMusic, AuralisDestination.QUEUE)
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Continue Playing / Welcome Hero Card
        item(key = "continue_playing") {
            if (activeTrack != null) {
                val durationMs = activeTrack.durationMs.coerceAtLeast(1L)
                val progress = if (activeTrack.durationMs > 0L) {
                    (playback.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .clickable { onNavigate(AuralisDestination.PLAYER) }
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                AlbumArtworkCover(
                                    track = activeTrack,
                                    resolvedArtwork = resolvedActiveArt,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (playback.isPlaying) "NOW PLAYING" else "CONTINUE LISTENING",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = activeTrack.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${activeTrack.artist} · ${activeTrack.album}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FilledIconButton(
                                        onClick = onTogglePlayPause,
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        Icon(
                                            imageVector = if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                            contentDescription = if (playback.isPlaying) "Pause" else "Play"
                                        )
                                    }
                                    IconButton(
                                        onClick = onSkipNext,
                                        enabled = playback.queue.isNotEmpty()
                                    ) {
                                        Icon(
                                            Icons.Outlined.SkipNext,
                                            contentDescription = "Next",
                                            tint = if (playback.queue.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                                        )
                                    }
                                }
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            } else {
                SectionSurfaceCard(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = "Your Music, Uncompromised",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Scan your device music library or open local folders and audio files to start listening.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (LocalMusicScanner.hasAudioPermission(context)) {
                                    onScanDeviceMusic()
                                } else {
                                    permissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
                                }
                            },
                            enabled = !library.isScanning,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (library.isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan Music", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Files", maxLines = 1)
                        }
                    }
                    library.lastScanMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 2. Quick Actions & Library Access Grid
        item(key = "quick_library_access") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (library.tracks.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onShuffleAllTracks(library.tracks) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Shuffle All", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        if (activeTrack != null) {
                            OutlinedButton(
                                onClick = {
                                    if (LocalMusicScanner.hasAudioPermission(context)) {
                                        onScanDeviceMusic()
                                    } else {
                                        permissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
                                    }
                                },
                                enabled = !library.isScanning,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Scan", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // 2 rows x 3 columns of quick library shortcuts
                quickTiles.chunked(3).forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTiles.forEach { tile ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onNavigate(tile.destination) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = tile.icon,
                                            contentDescription = tile.title,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = tile.countLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = tile.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Audio & Visualizer quick strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate(AuralisDestination.EQUALIZER) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.Equalizer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Equalizer", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = if (uiState.equalizer.enabled) uiState.equalizer.topology.displayName else "Off",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate(AuralisDestination.VISUALIZER) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Visualizer", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = when (uiState.visualizer.visualizationMode) {
                                        VisualizationEngineMode.AURALIS_VISUAL_ENGINE ->
                                            uiState.visualizer.activeVisualizationName
                                        VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> "Oscilloscope X-T"
                                        VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Stereo XY"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Recently Played Carousel
        if (recentlyPlayedTracks.isNotEmpty()) {
            item(key = "recently_played_header") {
                SectionHeaderRow(
                    title = "Recently Played",
                    actionLabel = "See All",
                    onAction = { onNavigate(AuralisDestination.RECENTLY_PLAYED) }
                )
            }
            item(key = "recently_played_carousel") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(recentlyPlayedTracks, key = { _, t -> "recent_${t.id}" }) { idx, item ->
                        TrackCarouselCard(
                            track = item,
                            artworkManager = artworkManager,
                            artworkRevision = library.artworkRevision,
                            onClick = { onPlayLibraryTracks(recentlyPlayedTracks, idx) }
                        )
                    }
                }
            }
        }

        // 4. Recently Played Albums
        if (recentlyPlayedAlbums.isNotEmpty()) {
            item(key = "recent_albums_header") {
                SectionHeaderRow(
                    title = "Recently Played Albums",
                    actionLabel = "Albums",
                    onAction = { onNavigate(AuralisDestination.ALBUMS) }
                )
            }
            item(key = "recent_albums_carousel") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(recentlyPlayedAlbums, key = { "rec_alb_${it.albumKey}" }) { album ->
                        AlbumCarouselCard(
                            album = album,
                            artworkManager = artworkManager,
                            artworkRevision = library.artworkRevision,
                            onClick = {
                                val albumTracks = library.tracks.filter { it.albumKey == album.albumKey }
                                if (albumTracks.isNotEmpty()) {
                                    onPlayLibraryTracks(albumTracks, 0)
                                }
                            }
                        )
                    }
                }
            }
        }

        // 5. Favorite Tracks Strip
        if (favoriteTracks.isNotEmpty()) {
            item(key = "favorites_header") {
                SectionHeaderRow(
                    title = "Favorites",
                    actionLabel = "See All",
                    onAction = { onNavigate(AuralisDestination.FAVORITES) }
                )
            }
            item(key = "favorites_carousel") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(favoriteTracks, key = { _, t -> "fav_${t.id}" }) { idx, item ->
                        TrackCarouselCard(
                            track = item,
                            artworkManager = artworkManager,
                            artworkRevision = library.artworkRevision,
                            onClick = { onPlayLibraryTracks(favoriteTracks, idx) }
                        )
                    }
                }
            }
        }

        // 6. Recently Added Carousel
        if (recentlyAddedTracks.isNotEmpty()) {
            item(key = "recently_added_header") {
                SectionHeaderRow(
                    title = "Recently Added",
                    actionLabel = "See All",
                    onAction = { onNavigate(AuralisDestination.RECENTLY_ADDED) }
                )
            }
            item(key = "recently_added_carousel") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(recentlyAddedTracks, key = { _, t -> "added_${t.id}" }) { idx, item ->
                        TrackCarouselCard(
                            track = item,
                            artworkManager = artworkManager,
                            artworkRevision = library.artworkRevision,
                            onClick = { onPlayLibraryTracks(recentlyAddedTracks, idx) }
                        )
                    }
                }
            }
        }

        // 7. Playlists Section
        if (library.playlists.isNotEmpty()) {
            item(key = "playlists_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeaderRow(
                        title = "Playlists",
                        actionLabel = "Manage",
                        onAction = { onNavigate(AuralisDestination.PLAYLISTS) }
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(library.playlists, key = { "home_pl_${it.id}" }) { playlist ->
                            val plTracks = playlist.trackIds.mapNotNull { id -> library.tracks.find { it.id == id } }
                            Surface(
                                modifier = Modifier
                                    .width(164.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (plTracks.isNotEmpty()) {
                                            onPlayLibraryTracks(plTracks, 0)
                                        } else {
                                            onNavigate(AuralisDestination.PLAYLISTS)
                                        }
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LibraryMusic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playlist.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${playlist.trackIds.size} track${if (playlist.trackIds.size == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        TextButton(onClick = onAction) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun TrackCarouselCard(
    track: AudioTrack,
    artworkManager: AlbumArtworkManager,
    artworkRevision: Long,
    onClick: () -> Unit
) {
    val art = rememberTrackArtwork(
        track = track,
        artworkManager = artworkManager,
        artworkRevision = artworkRevision,
        maxDimensionPx = 280
    )
    Surface(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            AlbumArtworkCover(
                track = track,
                resolvedArtwork = art,
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AlbumCarouselCard(
    album: AudioAlbum,
    artworkManager: AlbumArtworkManager,
    artworkRevision: Long,
    onClick: () -> Unit
) {
    val art = rememberTrackArtwork(
        track = album.representativeTrack,
        artworkManager = artworkManager,
        artworkRevision = artworkRevision,
        maxDimensionPx = 280
    )
    Surface(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            AlbumArtworkCover(
                track = album.representativeTrack,
                resolvedArtwork = art,
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = album.albumName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${album.artistName} · ${album.trackCount} tracks",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
