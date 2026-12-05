package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.AudioAlbum
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.AuralisEmptyStateCard
import com.auralis.audio.ui.design.AuralisSectionHeader
import com.auralis.audio.ui.design.AuralisSpacing
import com.auralis.audio.ui.features.FeatureTileRegistry
import com.auralis.audio.ui.features.resolveFeatureTileRuntime
import com.auralis.audio.ui.features.toImageVector
import com.auralis.audio.ui.navigation.AuralisDestination
import com.auralis.audio.ui.viewmodel.AuralisUiState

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
    onExecuteFeatureTile: (FeatureTileDefinition) -> Unit = {},
    onOpenCustomizeFeatures: () -> Unit = {},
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

    val activeHomeTiles = remember(uiState.featureCustomization) {
        FeatureTileRegistry.activeDefinitionsFor(
            uiState.featureCustomization,
            FeatureTileDestination.HOME_SHORTCUTS
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val quickColumns = if (maxWidth >= 600.dp) 5 else 3
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(AuralisSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AuralisSpacing.lg)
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
                                        modifier = Modifier.minimumInteractiveComponentSize(),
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
                                        enabled = playback.queue.isNotEmpty(),
                                        modifier = Modifier.minimumInteractiveComponentSize()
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

        // 2. Customized Home Feature Shortcuts Grid
        item(key = "quick_library_access") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Shortcuts",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (library.tracks.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onShuffleAllTracks(library.tracks) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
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
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Scan", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        IconButton(
                            onClick = onOpenCustomizeFeatures,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "Customize Home shortcuts",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (activeHomeTiles.isEmpty()) {
                    AuralisEmptyStateCard(
                        icon = Icons.Outlined.Tune,
                        title = "No active Home shortcuts",
                        subtitle = "Add and arrange Quick Settings-style shortcuts for library views, DSP tools, or visualizer controls.",
                        primaryActionLabel = "Customize Features",
                        onPrimaryAction = onOpenCustomizeFeatures
                    )
                } else {
                    val homeRows = remember(activeHomeTiles, quickColumns) {
                        val rows = mutableListOf<MutableList<FeatureTileDefinition>>()
                        var currentRow = mutableListOf<FeatureTileDefinition>()
                        var usedSpan = 0
                        activeHomeTiles.forEach { def ->
                            val span = def.tileSize.spanColumns.coerceIn(1, quickColumns)
                            if (currentRow.isNotEmpty() && usedSpan + span > quickColumns) {
                                rows.add(currentRow)
                                currentRow = mutableListOf()
                                usedSpan = 0
                            }
                            currentRow.add(def)
                            usedSpan += span
                        }
                        if (currentRow.isNotEmpty()) rows.add(currentRow)
                        rows
                    }

                    homeRows.forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            var usedSpan = 0
                            rowTiles.forEach { tile ->
                                val span = tile.tileSize.spanColumns.coerceIn(1, quickColumns)
                                usedSpan += span
                                val runtime = resolveFeatureTileRuntime(tile, uiState)
                                Surface(
                                    modifier = Modifier
                                        .weight(span.toFloat())
                                        .defaultMinSize(minHeight = 64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = runtime.enabled) {
                                            onExecuteFeatureTile(tile)
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (runtime.highlighted) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (runtime.highlighted) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                        }
                                    )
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
                                                imageVector = tile.iconKey.toImageVector(
                                                    isPlaying = playback.isPlaying,
                                                    repeatMode = playback.repeatMode,
                                                    isFavorite = activeTrack?.id in library.favoriteTrackIds
                                                ),
                                                contentDescription = tile.title,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            runtime.badgeText?.let { badge ->
                                                PowerampMetricBadge(
                                                    text = badge,
                                                    highlighted = runtime.highlighted
                                                )
                                            }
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
                            if (usedSpan < quickColumns) {
                                Spacer(modifier = Modifier.weight((quickColumns - usedSpan).toFloat()))
                            }
                        }
                    }
                }

                // Audio Studio & Visualizer quick strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate(AuralisDestination.AUDIO_STUDIO) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                                Text("Audio Studio", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                val audioSummary = buildString {
                                    append(if (uiState.equalizer.enabled) uiState.equalizer.topology.displayName else "EQ Off")
                                    append(" · ")
                                    append(if (uiState.effects.effectsMasterEnabled) "FX On" else "FX Off")
                                }
                                Text(
                                    text = audioSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    AuralisSectionHeader(
        title = title,
        actionLabel = actionLabel,
        onAction = onAction
    )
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
