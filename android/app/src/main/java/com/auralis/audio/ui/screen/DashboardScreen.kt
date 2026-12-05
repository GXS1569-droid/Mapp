package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.NewReleases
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.AudioAlbum
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.formatTrackDurationMs
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.AuralisArtworkPlayBadge
import com.auralis.audio.ui.design.AuralisEmptyStateCard
import com.auralis.audio.ui.design.AuralisSectionHeader
import com.auralis.audio.ui.design.AuralisSpacing
import com.auralis.audio.ui.design.AuralisStyledSurface
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.design.LocalAuralisUiConfig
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
    val uiConfig = LocalAuralisUiConfig.current
    val semanticColors = LocalAuralisSemanticColors.current

    val cardRadius = uiConfig.componentStyle.cornerRadiusDp.coerceIn(6f, 22f).dp
    val surfaceAlpha = uiConfig.colors.surfaceAlpha.coerceIn(0.35f, 1.0f)
    val borderWidth = if (uiConfig.componentStyle.borderWidthDp <= 0.05f) 0.dp else uiConfig.componentStyle.borderWidthDp.dp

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

    val triggerScan: () -> Unit = {
        if (LocalMusicScanner.hasAudioPermission(context)) {
            onScanDeviceMusic()
        } else {
            permissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
        }
    }

    val resolvedActiveArt = rememberTrackArtwork(
        track = activeTrack,
        artworkManager = artworkManager,
        artworkRevision = library.artworkRevision,
        maxDimensionPx = 360
    )

    val recentlyPlayedTracks = remember(library.tracks, library.recentlyPlayedIds) {
        val byId = library.tracks.associateBy { it.id }
        library.recentlyPlayedIds.mapNotNull { byId[it] }.take(15)
    }

    val recentlyAddedTracks = remember(library.tracks) {
        library.tracks.sortedByDescending { it.dateAddedSec }.take(15)
    }

    val favoriteTracks = remember(library.tracks, library.favoriteTrackIds) {
        library.tracks.filter { it.id in library.favoriteTrackIds }.take(12)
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

    AuralisDashboardExperience(
        uiState = uiState,
        artworkManager = artworkManager,
        activeArtwork = resolvedActiveArt,
        onScanDeviceMusic = triggerScan,
        onPickAudioFiles = { audioPicker.launch(arrayOf("audio/*")) },
        onPlayLibraryTracks = onPlayLibraryTracks,
        onShuffleAllTracks = onShuffleAllTracks,
        onTogglePlayPause = onTogglePlayPause,
        onSkipNext = onSkipNext,
        onNavigate = onNavigate,
        modifier = modifier
    )
    return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp
        val quickColumns = if (isWide) 5 else 3
        val horizontalGutter = if (isWide) AuralisSpacing.xl else AuralisSpacing.lg
        val sectionGap = if (uiConfig.componentStyle.compactDensity) 14.dp else 18.dp
        val carouselCardWidth = if (isWide) 156.dp else 140.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = AuralisSpacing.md),
            verticalArrangement = Arrangement.spacedBy(sectionGap)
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
                    val heroRadius = (uiConfig.componentStyle.cornerRadiusDp * 1.1f).coerceIn(10f, 24f).dp
                    val artRadius = (heroRadius.value * 0.65f).coerceIn(8f, 16f).dp
                    val playBtnRadius = when (uiConfig.designSystem) {
                        UiDesignSystem.LIQUID_UI -> 999.dp
                        UiDesignSystem.MINIMAL_FUSION -> 6.dp
                        else -> 14.dp
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalGutter),
                        shape = RoundedCornerShape(heroRadius),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shadowElevation = if (uiConfig.designSystem == UiDesignSystem.MINIMAL_FUSION) 0.dp else 6.dp,
                        border = BorderStroke(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.38f),
                                    Color.White.copy(alpha = 0.14f)
                                )
                            )
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.05f),
                                            Color.Transparent
                                        )
                                    )
                                )
                                .clickable { onNavigate(AuralisDestination.PLAYER) }
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(artRadius),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                        ),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        AlbumArtworkCover(
                                            track = activeTrack,
                                            resolvedArtwork = resolvedActiveArt,
                                            modifier = Modifier
                                                .size(if (isWide) 84.dp else 72.dp)
                                                .clip(RoundedCornerShape(artRadius))
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (playback.isPlaying) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                        }
                                                    )
                                            )
                                            Text(
                                                text = if (playback.isPlaying) "NOW PLAYING" else "PAUSED",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            if (activeTrack.durationMs > 0L) {
                                                Text(
                                                    text = "${formatTrackDurationMs(playback.positionMs)} / ${formatTrackDurationMs(activeTrack.durationMs)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Text(
                                            text = activeTrack.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        FilledIconButton(
                                            onClick = onTogglePlayPause,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(44.dp),
                                            shape = RoundedCornerShape(playBtnRadius),
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = semanticColors.buttonBackground,
                                                contentColor = semanticColors.buttonContent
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
                                                imageVector = Icons.Outlined.SkipNext,
                                                contentDescription = "Next",
                                                tint = if (playback.queue.isNotEmpty()) {
                                                    semanticColors.primaryIcon
                                                } else {
                                                    semanticColors.disabledState
                                                }
                                            )
                                        }
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp),
                                    color = semanticColors.sliderProgress,
                                    trackColor = semanticColors.sliderTrack.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                } else {
                    AuralisStyledSurface(
                        modifier = Modifier.padding(horizontal = horizontalGutter),
                        highlighted = library.tracks.isEmpty(),
                        contentPadding = 16.dp
                    ) {
                        Text(
                            text = if (library.tracks.isEmpty()) "WELCOME TO AURALIS" else "READY TO LISTEN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (library.tracks.isEmpty()) {
                                "Your Music, Uncompromised"
                            } else {
                                "Pick up where you left off"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (library.tracks.isEmpty()) {
                                "Scan your device music library or open local folders and audio files to start listening."
                            } else {
                                "${library.tracks.size} tracks across ${library.albums.size} albums and ${library.artists.size} artists indexed locally."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (library.tracks.isEmpty()) {
                                Button(
                                    onClick = triggerScan,
                                    enabled = !library.isScanning,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (library.isScanning) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Scan Music", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Files", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Button(
                                    onClick = { onShuffleAllTracks(library.tracks) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Shuffle All", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { onNavigate(AuralisDestination.SONGS) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Browse Library", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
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

            // 2. Quick Library Actions + Feature Shortcuts Grid
            item(key = "quick_library_access") {
                Column(
                    modifier = Modifier.padding(horizontal = horizontalGutter),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Shortcuts",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Quick actions & library views",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = onOpenCustomizeFeatures,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Customize",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (library.tracks.isNotEmpty() && activeTrack != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onShuffleAllTracks(library.tracks) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Shuffle All",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = triggerScan,
                                enabled = !library.isScanning,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (library.isScanning) {
                                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Scan Music",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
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
                                            .defaultMinSize(minHeight = 68.dp)
                                            .clip(RoundedCornerShape(cardRadius))
                                            .clickable(enabled = runtime.enabled) {
                                                onExecuteFeatureTile(tile)
                                            },
                                        shape = RoundedCornerShape(cardRadius),
                                        color = if (runtime.highlighted) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha)
                                        },
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        border = if (borderWidth > 0.dp) {
                                            BorderStroke(
                                                borderWidth,
                                                if (runtime.highlighted) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)
                                                } else {
                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
                                                }
                                            )
                                        } else null
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(11.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            MaterialTheme.colorScheme.primary.copy(
                                                                alpha = if (runtime.highlighted) 0.22f else 0.12f
                                                            )
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = tile.iconKey.toImageVector(
                                                            isPlaying = playback.isPlaying,
                                                            repeatMode = playback.repeatMode,
                                                            isFavorite = activeTrack?.id in library.favoriteTrackIds
                                                        ),
                                                        contentDescription = tile.title,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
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

                    // Audio Studio & Visualizer quick launch cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val audioActive = uiState.equalizer.enabled || uiState.effects.effectsMasterEnabled
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 60.dp)
                                .clip(RoundedCornerShape(cardRadius))
                                .clickable { onNavigate(AuralisDestination.AUDIO_STUDIO) },
                            shape = RoundedCornerShape(cardRadius),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = (surfaceAlpha * 0.8f).coerceIn(0.35f, 0.9f)),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(
                                1.dp,
                                if (audioActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Equalizer,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Audio Studio",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val audioSummary = buildString {
                                        append(if (uiState.equalizer.enabled) uiState.equalizer.topology.displayName else "EQ Off")
                                        append(" · ")
                                        append(if (uiState.effects.effectsMasterEnabled) "FX On" else "FX Off")
                                    }
                                    Text(
                                        text = audioSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (audioActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 60.dp)
                                .clip(RoundedCornerShape(cardRadius))
                                .clickable { onNavigate(AuralisDestination.VISUALIZER) },
                            shape = RoundedCornerShape(cardRadius),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = (surfaceAlpha * 0.8f).coerceIn(0.35f, 0.9f)),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoGraph,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Visualizer",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when (uiState.visualizer.visualizationMode) {
                                            VisualizationEngineMode.AURALIS_VISUAL_ENGINE ->
                                                uiState.visualizer.activeVisualizationName
                                            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> "Oscilloscope X-T"
                                            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Stereo XY"
                                            VisualizationEngineMode.LASER_SHOW ->
                                                "Laser · ${uiState.visualizer.laserShowState.telemetry.activeScene.shortLabel}"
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
                item(key = "recently_played_section") {
                    val recentListState = rememberLazyListState()
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AuralisSectionHeader(
                            title = "Recently Played",
                            leadingIcon = Icons.Outlined.History,
                            badgeText = "${recentlyPlayedTracks.size}",
                            actionLabel = "See All",
                            onAction = { onNavigate(AuralisDestination.RECENTLY_PLAYED) },
                            modifier = Modifier.padding(horizontal = horizontalGutter)
                        )
                        LazyRow(
                            state = recentListState,
                            flingBehavior = rememberSnapFlingBehavior(lazyListState = recentListState),
                            contentPadding = PaddingValues(horizontal = horizontalGutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(recentlyPlayedTracks, key = { _, t -> "recent_${t.id}" }) { idx, item ->
                                TrackCarouselCard(
                                    track = item,
                                    isCurrent = item.id == activeTrack?.id,
                                    cardWidth = carouselCardWidth,
                                    cardRadius = cardRadius,
                                    surfaceAlpha = surfaceAlpha,
                                    artworkManager = artworkManager,
                                    artworkRevision = library.artworkRevision,
                                    onClick = { onPlayLibraryTracks(recentlyPlayedTracks, idx) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. Recently Played Albums Carousel
            if (recentlyPlayedAlbums.isNotEmpty()) {
                item(key = "recent_albums_section") {
                    val albumsListState = rememberLazyListState()
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AuralisSectionHeader(
                            title = "Recent Albums",
                            leadingIcon = Icons.Outlined.Album,
                            badgeText = "${recentlyPlayedAlbums.size}",
                            actionLabel = "Albums",
                            onAction = { onNavigate(AuralisDestination.ALBUMS) },
                            modifier = Modifier.padding(horizontal = horizontalGutter)
                        )
                        LazyRow(
                            state = albumsListState,
                            flingBehavior = rememberSnapFlingBehavior(lazyListState = albumsListState),
                            contentPadding = PaddingValues(horizontal = horizontalGutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(recentlyPlayedAlbums, key = { "rec_alb_${it.albumKey}" }) { album ->
                                AlbumCarouselCard(
                                    album = album,
                                    cardWidth = carouselCardWidth,
                                    cardRadius = cardRadius,
                                    surfaceAlpha = surfaceAlpha,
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
            }

            // 5. Favorite Tracks Carousel
            if (favoriteTracks.isNotEmpty()) {
                item(key = "favorites_section") {
                    val favListState = rememberLazyListState()
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AuralisSectionHeader(
                            title = "Favorites",
                            leadingIcon = Icons.Outlined.Favorite,
                            badgeText = "${library.favoriteTrackIds.size}",
                            actionLabel = "See All",
                            onAction = { onNavigate(AuralisDestination.FAVORITES) },
                            modifier = Modifier.padding(horizontal = horizontalGutter)
                        )
                        LazyRow(
                            state = favListState,
                            flingBehavior = rememberSnapFlingBehavior(lazyListState = favListState),
                            contentPadding = PaddingValues(horizontal = horizontalGutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(favoriteTracks, key = { _, t -> "fav_${t.id}" }) { idx, item ->
                                TrackCarouselCard(
                                    track = item,
                                    isCurrent = item.id == activeTrack?.id,
                                    cardWidth = carouselCardWidth,
                                    cardRadius = cardRadius,
                                    surfaceAlpha = surfaceAlpha,
                                    artworkManager = artworkManager,
                                    artworkRevision = library.artworkRevision,
                                    onClick = { onPlayLibraryTracks(favoriteTracks, idx) }
                                )
                            }
                        }
                    }
                }
            }

            // 6. Recently Added Carousel
            if (recentlyAddedTracks.isNotEmpty()) {
                item(key = "recently_added_section") {
                    val addedListState = rememberLazyListState()
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AuralisSectionHeader(
                            title = "Recently Added",
                            leadingIcon = Icons.Outlined.NewReleases,
                            badgeText = "${recentlyAddedTracks.size}",
                            actionLabel = "See All",
                            onAction = { onNavigate(AuralisDestination.RECENTLY_ADDED) },
                            modifier = Modifier.padding(horizontal = horizontalGutter)
                        )
                        LazyRow(
                            state = addedListState,
                            flingBehavior = rememberSnapFlingBehavior(lazyListState = addedListState),
                            contentPadding = PaddingValues(horizontal = horizontalGutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(recentlyAddedTracks, key = { _, t -> "added_${t.id}" }) { idx, item ->
                                TrackCarouselCard(
                                    track = item,
                                    isCurrent = item.id == activeTrack?.id,
                                    cardWidth = carouselCardWidth,
                                    cardRadius = cardRadius,
                                    surfaceAlpha = surfaceAlpha,
                                    artworkManager = artworkManager,
                                    artworkRevision = library.artworkRevision,
                                    onClick = { onPlayLibraryTracks(recentlyAddedTracks, idx) }
                                )
                            }
                        }
                    }
                }
            }

            // 7. Playlists Section
            if (library.playlists.isNotEmpty()) {
                item(key = "playlists_section") {
                    val playlistStripState = rememberLazyListState()
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AuralisSectionHeader(
                            title = "Playlists",
                            leadingIcon = Icons.Outlined.LibraryMusic,
                            badgeText = "${library.playlists.size}",
                            actionLabel = "Manage",
                            onAction = { onNavigate(AuralisDestination.PLAYLISTS) },
                            modifier = Modifier.padding(horizontal = horizontalGutter)
                        )
                        LazyRow(
                            state = playlistStripState,
                            flingBehavior = rememberSnapFlingBehavior(lazyListState = playlistStripState),
                            contentPadding = PaddingValues(horizontal = horizontalGutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(library.playlists, key = { "home_pl_${it.id}" }) { playlist ->
                                val plTracks = playlist.trackIds.mapNotNull { id -> library.tracks.find { it.id == id } }
                                val leadTrack = plTracks.firstOrNull()
                                val leadArt = rememberTrackArtwork(
                                    track = leadTrack,
                                    artworkManager = artworkManager,
                                    artworkRevision = library.artworkRevision,
                                    maxDimensionPx = 160
                                )
                                Surface(
                                    modifier = Modifier
                                        .width(184.dp)
                                        .clip(RoundedCornerShape(cardRadius))
                                        .clickable {
                                            if (plTracks.isNotEmpty()) {
                                                onPlayLibraryTracks(plTracks, 0)
                                            } else {
                                                onNavigate(AuralisDestination.PLAYLISTS)
                                            }
                                        },
                                    shape = RoundedCornerShape(cardRadius),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.18f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                )
            )
        )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (leadTrack != null) {
                                            AlbumArtworkCover(
                                                track = leadTrack,
                                                resolvedArtwork = leadArt,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.LibraryMusic,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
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
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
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
private fun TrackCarouselCard(
    track: AudioTrack,
    isCurrent: Boolean,
    cardWidth: Dp,
    cardRadius: Dp,
    surfaceAlpha: Float,
    artworkManager: AlbumArtworkManager,
    artworkRevision: Long,
    onClick: () -> Unit
) {
    val art = rememberTrackArtwork(
        track = track,
        artworkManager = artworkManager,
        artworkRevision = artworkRevision,
        maxDimensionPx = 300
    )
    val artRadius = (cardRadius.value * 0.72f).coerceIn(6f, 16f).dp
    Surface(
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(cardRadius))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(cardRadius),
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha)
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = if (isCurrent) {
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.46f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    )
                }
            )
        )
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(artRadius))
            ) {
                AlbumArtworkCover(
                    track = track,
                    resolvedArtwork = art,
                    modifier = Modifier.fillMaxSize()
                )
                AuralisArtworkPlayBadge(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    sizeDp = 26.dp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
    cardWidth: Dp,
    cardRadius: Dp,
    surfaceAlpha: Float,
    artworkManager: AlbumArtworkManager,
    artworkRevision: Long,
    onClick: () -> Unit
) {
    val art = rememberTrackArtwork(
        track = album.representativeTrack,
        artworkManager = artworkManager,
        artworkRevision = artworkRevision,
        maxDimensionPx = 300
    )
    val artRadius = (cardRadius.value * 0.72f).coerceIn(6f, 16f).dp
    Surface(
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(cardRadius))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(cardRadius),
        color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.36f))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(artRadius))
            ) {
                AlbumArtworkCover(
                    track = album.representativeTrack,
                    resolvedArtwork = art,
                    modifier = Modifier.fillMaxSize()
                )
                AuralisArtworkPlayBadge(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    sizeDp = 26.dp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = album.albumName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${album.artistName} · ${album.trackCount} track${if (album.trackCount == 1) "" else "s"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
