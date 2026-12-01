package com.auralis.audio.ui.screen

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.audio.R
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.LibrarySortOrder
import com.auralis.audio.domain.model.LibraryTab
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.ArtworkFinderDialog
import com.auralis.audio.ui.components.FullScreenArtworkDialog
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.viewmodel.AuralisUiState

private enum class PlayerSubPage(val label: String) {
    NOW_PLAYING("Now Playing"),
    LIBRARY("Library"),
    QUEUE("Queue")
}

private sealed class LibraryDrillFilter {
    data object None : LibraryDrillFilter()
    data class ByAlbum(val albumKey: String, val label: String) : LibraryDrillFilter()
    data class ByArtist(val artistLower: String, val label: String) : LibraryDrillFilter()
    data class ByGenre(val genreLower: String, val label: String) : LibraryDrillFilter()
    data class ByFolder(val folderKey: String, val label: String) : LibraryDrillFilter()
    data class ByPlaylist(val playlistId: String, val label: String) : LibraryDrillFilter()
}

@Composable
fun PlayerScreen(
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    onScanDeviceMusic: () -> Unit,
    onPickAudioFiles: (List<Uri>) -> Unit,
    onPlayLibraryTracks: (List<AudioTrack>, Int) -> Unit,
    onAddToQueue: (AudioTrack) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onClearQueue: () -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onChangePlaybackSpeed: (Float) -> Unit,
    onChangePlaybackPitch: (Float) -> Unit,
    onResetPlaybackParameters: () -> Unit,
    onSelectLibraryTab: (LibraryTab) -> Unit,
    onSelectSortOrder: (LibrarySortOrder) -> Unit,
    onUpdateSearchQuery: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onCreatePlaylist: (String, List<String>) -> Unit,
    onAddTrackToPlaylist: (String, String) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenArtworkFinder: (AudioTrack) -> Unit,
    onCloseArtworkFinder: () -> Unit,
    onUpdateArtworkSearchFields: (String, String, String) -> Unit,
    onSearchOnlineArtwork: () -> Unit,
    onSelectArtworkCandidate: (OnlineArtworkCandidate) -> Unit,
    onDownloadAndApplyArtwork: (ArtworkAssignmentScope) -> Unit,
    onAssignLocalArtworkUri: (AudioTrack, Uri, ArtworkAssignmentScope) -> Unit,
    onRemoveAssignedArtwork: (AudioTrack, ArtworkAssignmentScope) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenEffects: () -> Unit,
    onOpenVisualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playback = uiState.playback
    val track = playback.currentTrack
    val library = uiState.library
    val mode = uiState.settings.controlMode

    var subPageName by rememberSaveable { mutableStateOf(PlayerSubPage.NOW_PLAYING.name) }
    val subPage = runCatching { PlayerSubPage.valueOf(subPageName) }
        .getOrDefault(PlayerSubPage.NOW_PLAYING)

    var drillKind by rememberSaveable { mutableStateOf("") }
    var drillKey by rememberSaveable { mutableStateOf("") }
    var drillLabel by rememberSaveable { mutableStateOf("") }
    val drillFilter: LibraryDrillFilter = remember(drillKind, drillKey, drillLabel) {
        when (drillKind) {
            "ALBUM" -> LibraryDrillFilter.ByAlbum(drillKey, drillLabel)
            "ARTIST" -> LibraryDrillFilter.ByArtist(drillKey, drillLabel)
            "GENRE" -> LibraryDrillFilter.ByGenre(drillKey, drillLabel)
            "FOLDER" -> LibraryDrillFilter.ByFolder(drillKey, drillLabel)
            "PLAYLIST" -> LibraryDrillFilter.ByPlaylist(drillKey, drillLabel)
            else -> LibraryDrillFilter.None
        }
    }

    fun setDrillFilter(filter: LibraryDrillFilter) {
        when (filter) {
            LibraryDrillFilter.None -> {
                drillKind = ""
                drillKey = ""
                drillLabel = ""
            }
            is LibraryDrillFilter.ByAlbum -> {
                drillKind = "ALBUM"
                drillKey = filter.albumKey
                drillLabel = filter.label
            }
            is LibraryDrillFilter.ByArtist -> {
                drillKind = "ARTIST"
                drillKey = filter.artistLower
                drillLabel = filter.label
            }
            is LibraryDrillFilter.ByGenre -> {
                drillKind = "GENRE"
                drillKey = filter.genreLower
                drillLabel = filter.label
            }
            is LibraryDrillFilter.ByFolder -> {
                drillKind = "FOLDER"
                drillKey = filter.folderKey
                drillLabel = filter.label
            }
            is LibraryDrillFilter.ByPlaylist -> {
                drillKind = "PLAYLIST"
                drillKey = filter.playlistId
                drillLabel = filter.label
            }
        }
    }

    var showFullScreenArtwork by rememberSaveable { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var playlistPickerTargetTrack by remember { mutableStateOf<AudioTrack?>(null) }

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

    val resolvedNowPlayingArtwork = rememberTrackArtwork(
        track = track,
        artworkManager = artworkManager,
        artworkRevision = library.artworkRevision,
        maxDimensionPx = 800
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            PlayerSubPage.entries.forEachIndexed { index, page ->
                val label = if (page == PlayerSubPage.QUEUE && playback.queue.isNotEmpty()) {
                    "${page.label} (${playback.queue.size})"
                } else if (page == PlayerSubPage.LIBRARY && library.tracks.isNotEmpty()) {
                    "${page.label} (${library.tracks.size})"
                } else {
                    page.label
                }
                SegmentedButton(
                    selected = subPage == page,
                    onClick = { subPageName = page.name },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = PlayerSubPage.entries.size
                    ),
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (subPage) {
            PlayerSubPage.NOW_PLAYING -> {
                val durationMs = (track?.durationMs ?: 0L).coerceAtLeast(1L)
                val posMs = playback.positionMs.coerceIn(0L, durationMs)
                val liveFraction = if (track != null && track.durationMs > 0L) {
                    (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                var isScrubbing by remember(track?.id) { mutableStateOf(false) }
                var scrubFraction by remember(track?.id) { mutableFloatStateOf(0f) }
                val displayedFraction = if (isScrubbing) scrubFraction else liveFraction
                val displayedPosMs = if (isScrubbing && track != null && track.durationMs > 0L) {
                    (scrubFraction * track.durationMs).toLong()
                } else {
                    posMs
                }
                val isFavorite = track != null && track.id in library.favoriteTrackIds

                val blurBmp = resolvedNowPlayingArtwork?.bitmap
                val blurImageBitmap = remember(blurBmp) {
                    blurBmp?.takeIf { !it.isRecycled }?.asImageBitmap()
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        if (uiState.settings.blurredNowPlayingBackground && blurImageBitmap != null) {
                            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier
                                    .matchParentSize()
                                    .alpha(0.32f)
                                    .blur(32.dp)
                            } else {
                                Modifier
                                    .matchParentSize()
                                    .alpha(0.18f)
                            }
                            Image(
                                bitmap = blurImageBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = blurModifier
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                                            )
                                        )
                                    )
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(bottom = 10.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_auralis_logo),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "AURALIS",
                                    style = MaterialTheme.typography.labelSmall,
                                    letterSpacing = 2.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.86f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = track != null) { showFullScreenArtwork = true }
                            ) {
                                AlbumArtworkCover(
                                    track = track,
                                    resolvedArtwork = resolvedNowPlayingArtwork,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track?.title ?: "No Track Loaded",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track?.let { "${it.artist} · ${it.album}" }
                                            ?: "Scan device music or load files from the Library tab",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (track != null) {
                                        Text(
                                            text = buildString {
                                                append(resolvedNowPlayingArtwork?.sourceType?.label ?: "Artwork")
                                                if (track.sampleRateHz != null) {
                                                    append(" · ${track.sampleRateHz / 1000f} kHz")
                                                }
                                                if (track.bitDepth != null) {
                                                    append(" ${track.bitDepth}-bit")
                                                }
                                                if (playback.playbackSpeed != 1.0f || playback.playbackPitch != 1.0f) {
                                                    append(" · ${String.format("%.2fx", playback.playbackSpeed)} / P ${String.format("%.2fx", playback.playbackPitch)}")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (track != null) {
                                    Row {
                                        IconButton(onClick = { onToggleFavorite(track.id) }) {
                                            Icon(
                                                imageVector = if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                                contentDescription = "Favorite",
                                                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onOpenArtworkFinder(track) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.ImageSearch,
                                                contentDescription = "Find or change artwork"
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Slider(
                                value = displayedFraction,
                                onValueChange = { frac ->
                                    if (track != null && track.durationMs > 0L) {
                                        isScrubbing = true
                                        scrubFraction = frac.coerceIn(0f, 1f)
                                    }
                                },
                                onValueChangeFinished = {
                                    if (isScrubbing && track != null && track.durationMs > 0L) {
                                        onSeekTo((scrubFraction * track.durationMs).toLong())
                                    }
                                    isScrubbing = false
                                },
                                enabled = track != null && track.durationMs > 0L
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatTimeMs(displayedPosMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatTimeMs(track?.durationMs ?: 0L),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = onToggleShuffle) {
                                    Icon(
                                        imageVector = Icons.Outlined.Shuffle,
                                        contentDescription = "Shuffle",
                                        tint = if (playback.shuffleEnabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = onSkipPrevious,
                                    enabled = playback.queue.isNotEmpty()
                                ) {
                                    Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous track")
                                }
                                FilledIconButton(
                                    onClick = onTogglePlayPause,
                                    modifier = Modifier.size(58.dp),
                                    enabled = track != null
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
                                    Icon(Icons.Outlined.SkipNext, contentDescription = "Next track")
                                }
                                IconButton(onClick = onCycleRepeat) {
                                    Icon(
                                        imageVector = if (playback.repeatMode == RepeatMode.ONE) {
                                            Icons.Outlined.RepeatOne
                                        } else {
                                            Icons.Outlined.Repeat
                                        },
                                        contentDescription = "Repeat mode",
                                        tint = if (playback.repeatMode != RepeatMode.OFF) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }

                            playback.errorMessage?.takeIf { it.isNotBlank() }?.let { errMsg ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenEqualizer,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("EQ", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenEffects,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Effects", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenVisualizer,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.AutoGraph, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("MilkDrop", maxLines = 1)
                                }
                            }

                            if (track == null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (LocalMusicScanner.hasAudioPermission(context)) {
                                                onScanDeviceMusic()
                                            } else {
                                                permissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
                                            }
                                            subPageName = PlayerSubPage.LIBRARY.name
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Scan Music", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Load Files", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    if (mode != ControlMode.BASIC) {
                        SectionSurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Speed & Pitch (${mode.displayName})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                TextButton(onClick = onResetPlaybackParameters) {
                                    Text("Reset 1.0x")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Playback Speed", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${String.format("%.2f", playback.playbackSpeed)}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = playback.playbackSpeed,
                                onValueChange = onChangePlaybackSpeed,
                                valueRange = 0.5f..2.0f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Pitch Shift", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${String.format("%.2f", playback.playbackPitch)}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = playback.playbackPitch,
                                onValueChange = onChangePlaybackPitch,
                                valueRange = 0.5f..2.0f
                            )
                        }

                        SectionSurfaceCard {
                            Text(
                                text = "Playback & DSP Chain (${mode.displayName})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${playback.engineStatusNote}\n" +
                                    "Single-Decode PCM -> EQ (${if (uiState.equalizer.enabled) uiState.equalizer.topology.name else "Bypass"}) -> " +
                                    "Effects (${if (uiState.effects.effectsMasterEnabled) "On" else "Bypass"}) -> " +
                                    "Post-DSP Tap (${uiState.visualizer.measuredFps} FPS)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            PlayerSubPage.LIBRARY -> {
                val activeDrill = drillFilter
                val drillTracks: List<AudioTrack> = when (activeDrill) {
                    is LibraryDrillFilter.ByAlbum ->
                        library.filteredSortedTracks.filter { it.albumKey == activeDrill.albumKey }
                    is LibraryDrillFilter.ByArtist ->
                        library.filteredSortedTracks.filter { it.artist.trim().lowercase() == activeDrill.artistLower }
                    is LibraryDrillFilter.ByGenre ->
                        library.filteredSortedTracks.filter {
                            it.genre.trim().ifBlank { "Unknown Genre" }.lowercase() == activeDrill.genreLower
                        }
                    is LibraryDrillFilter.ByFolder ->
                        library.filteredSortedTracks.filter { it.folderPath.ifBlank { it.folderName } == activeDrill.folderKey }
                    is LibraryDrillFilter.ByPlaylist -> {
                        val pl = library.playlists.find { it.id == activeDrill.playlistId }
                        val ids = pl?.trackIds.orEmpty()
                        ids.mapNotNull { id -> library.tracks.find { it.id == id } }
                    }
                    LibraryDrillFilter.None -> emptyList()
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item(key = "library_controls") {
                        SectionSurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                    Text("Scan Device", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("SAF Files", maxLines = 1)
                                }
                            }

                            library.lastScanMessage?.let { msg ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = library.searchQuery,
                                onValueChange = onUpdateSearchQuery,
                                placeholder = { Text("Search songs, artists, albums, genres...") },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (library.searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { onUpdateSearchQuery("") }) {
                                            Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LibraryTab.entries.forEach { tab ->
                                    FilterChip(
                                        selected = library.selectedTab == tab,
                                        onClick = {
                                            setDrillFilter(LibraryDrillFilter.None)
                                            onSelectLibraryTab(tab)
                                        },
                                        label = { Text(tab.label, maxLines = 1) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Sort:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LibrarySortOrder.entries.forEach { order ->
                                    FilterChip(
                                        selected = library.sortOrder == order,
                                        onClick = { onSelectSortOrder(order) },
                                        label = { Text(order.label, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }

                    if (activeDrill !is LibraryDrillFilter.None) {
                        val activeLabel = when (activeDrill) {
                            is LibraryDrillFilter.ByAlbum -> activeDrill.label
                            is LibraryDrillFilter.ByArtist -> activeDrill.label
                            is LibraryDrillFilter.ByGenre -> activeDrill.label
                            is LibraryDrillFilter.ByFolder -> activeDrill.label
                            is LibraryDrillFilter.ByPlaylist -> activeDrill.label
                            LibraryDrillFilter.None -> ""
                        }

                        item(key = "drill_header") {
                            SectionSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        IconButton(onClick = { setDrillFilter(LibraryDrillFilter.None) }) {
                                            Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
                                        }
                                        Column {
                                            Text(
                                                text = activeLabel,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${drillTracks.size} track${if (drillTracks.size == 1) "" else "s"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (drillTracks.isNotEmpty()) {
                                        Button(onClick = {
                                            onPlayLibraryTracks(drillTracks, 0)
                                            subPageName = PlayerSubPage.NOW_PLAYING.name
                                        }) {
                                            Text("Play All", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }

                        itemsIndexed(drillTracks, key = { idx, item -> "drill_${idx}_${item.id}" }) { idx, item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                LibraryTrackRow(
                                    item = item,
                                    isCurrent = item.id == track?.id,
                                    isFav = item.id in library.favoriteTrackIds,
                                    artworkManager = artworkManager,
                                    artworkRevision = library.artworkRevision,
                                    onPlay = {
                                        onPlayLibraryTracks(drillTracks, idx)
                                        subPageName = PlayerSubPage.NOW_PLAYING.name
                                    },
                                    onAddToQueue = { onAddToQueue(item) },
                                    onToggleFavorite = { onToggleFavorite(item.id) },
                                    onAddToPlaylist = { playlistPickerTargetTrack = item },
                                    onFindArtwork = { onOpenArtworkFinder(item) },
                                    removeFromPlaylistId = (activeDrill as? LibraryDrillFilter.ByPlaylist)?.playlistId,
                                    onRemoveFromPlaylist = onRemoveTrackFromPlaylist
                                )
                            }
                        }
                    } else {
                        when (library.selectedTab) {
                            LibraryTab.SONGS, LibraryTab.FAVORITES, LibraryTab.RECENT -> {
                                val list = library.filteredSortedTracks
                                item(key = "songs_header") {
                                    SectionSurfaceCard {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${library.selectedTab.label} (${list.size})",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            if (list.isNotEmpty()) {
                                                TextButton(onClick = {
                                                    onPlayLibraryTracks(list, 0)
                                                    subPageName = PlayerSubPage.NOW_PLAYING.name
                                                }) {
                                                    Text("Play All")
                                                }
                                            }
                                        }
                                        if (list.isEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = when (library.selectedTab) {
                                                    LibraryTab.FAVORITES ->
                                                        "No favorite tracks yet. Tap the heart icon on any song."
                                                    LibraryTab.RECENT ->
                                                        "No recently played tracks yet. Play any song to build your listening history."
                                                    else ->
                                                        "No tracks loaded yet. Tap Scan Device or SAF Files."
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                itemsIndexed(list, key = { _, item -> item.id }) { idx, item ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        LibraryTrackRow(
                                            item = item,
                                            isCurrent = item.id == track?.id,
                                            isFav = item.id in library.favoriteTrackIds,
                                            artworkManager = artworkManager,
                                            artworkRevision = library.artworkRevision,
                                            onPlay = {
                                                onPlayLibraryTracks(list, idx)
                                                subPageName = PlayerSubPage.NOW_PLAYING.name
                                            },
                                            onAddToQueue = { onAddToQueue(item) },
                                            onToggleFavorite = { onToggleFavorite(item.id) },
                                            onAddToPlaylist = { playlistPickerTargetTrack = item },
                                            onFindArtwork = { onOpenArtworkFinder(item) }
                                        )
                                    }
                                }
                            }

                            LibraryTab.ALBUMS -> {
                                item(key = "albums_header") {
                                    SectionSurfaceCard {
                                        Text("Albums (${library.albums.size})", style = MaterialTheme.typography.titleMedium)
                                        if (library.albums.isEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text("No albums in library.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                itemsIndexed(library.albums, key = { _, album -> album.albumKey }) { _, album ->
                                    val albumArt = rememberTrackArtwork(
                                        track = album.representativeTrack,
                                        artworkManager = artworkManager,
                                        artworkRevision = library.artworkRevision,
                                        maxDimensionPx = 240
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    setDrillFilter(LibraryDrillFilter.ByAlbum(album.albumKey, album.albumName))
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AlbumArtworkCover(
                                                track = album.representativeTrack,
                                                resolvedArtwork = albumArt,
                                                modifier = Modifier
                                                    .size(52.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = album.albumName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${album.artistName} · ${album.trackCount} tracks",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            IconButton(onClick = { onOpenArtworkFinder(album.representativeTrack) }) {
                                                Icon(Icons.Outlined.ImageSearch, contentDescription = "Find album cover")
                                            }
                                        }
                                    }
                                }
                            }

                            LibraryTab.ARTISTS -> {
                                item(key = "artists_header") {
                                    SectionSurfaceCard {
                                        Text("Artists (${library.artists.size})", style = MaterialTheme.typography.titleMedium)
                                        if (library.artists.isEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text("No artists in library.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                itemsIndexed(library.artists, key = { idx, artist -> "artist_${idx}_${artist.artistName}" }) { _, artist ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    setDrillFilter(
                                                        LibraryDrillFilter.ByArtist(
                                                            artist.artistName.trim().lowercase(),
                                                            artist.artistName
                                                        )
                                                    )
                                                }
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(Icons.Outlined.PersonOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(artist.artistName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${artist.albumCount} album(s) · ${artist.trackCount} track(s)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            LibraryTab.GENRES -> {
                                item(key = "genres_header") {
                                    SectionSurfaceCard {
                                        Text("Genres (${library.genres.size})", style = MaterialTheme.typography.titleMedium)
                                        if (library.genres.isEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text("No genres indexed yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                itemsIndexed(library.genres, key = { idx, genre -> "genre_${idx}_${genre.genreName}" }) { _, genre ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    setDrillFilter(
                                                        LibraryDrillFilter.ByGenre(
                                                            genre.genreName.trim().lowercase(),
                                                            genre.genreName
                                                        )
                                                    )
                                                }
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(Icons.Outlined.Category, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(genre.genreName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${genre.trackCount} track(s)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            LibraryTab.FOLDERS -> {
                                item(key = "folders_header") {
                                    SectionSurfaceCard {
                                        Text("Folders (${library.folders.size})", style = MaterialTheme.typography.titleMedium)
                                        if (library.folders.isEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text("No folders indexed yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                itemsIndexed(library.folders, key = { idx, folder -> "folder_${idx}_${folder.folderPath}_${folder.folderName}" }) { _, folder ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    setDrillFilter(
                                                        LibraryDrillFilter.ByFolder(
                                                            folder.folderPath.ifBlank { folder.folderName },
                                                            folder.folderName
                                                        )
                                                    )
                                                }
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(folder.folderName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                                Text(
                                                    "${folder.trackCount} tracks · ${folder.folderPath.ifBlank { "SAF Storage" }}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            LibraryTab.PLAYLISTS -> {
                                item(key = "playlists_header") {
                                    SectionSurfaceCard {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Playlists (${library.playlists.size})", style = MaterialTheme.typography.titleMedium)
                                            Button(onClick = { showCreatePlaylistDialog = true }) {
                                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("New Playlist", maxLines = 1)
                                            }
                                        }
                                        if (library.playlists.isEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "Create custom playlists to organize your favorite tracks.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                itemsIndexed(library.playlists, key = { _, pl -> pl.id }) { _, pl ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    setDrillFilter(LibraryDrillFilter.ByPlaylist(pl.id, pl.name))
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                Column {
                                                    Text(pl.name, style = MaterialTheme.typography.titleSmall)
                                                    Text(
                                                        "${pl.trackIds.size} track(s)",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Delete playlist",
                                                    tint = MaterialTheme.colorScheme.error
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

            PlayerSubPage.QUEUE -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item(key = "queue_header") {
                        SectionSurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Playback Queue (${playback.queue.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (playback.queue.isNotEmpty()) {
                                    TextButton(onClick = onClearQueue) {
                                        Text("Clear Queue", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            if (playback.queue.isEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Queue is empty. Play a song or tap + Queue from your Library.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        playback.queue,
                        key = { idx, item -> "q_${idx}_${item.id}" }
                    ) { idx, item ->
                        val isCurrent = idx == playback.currentIndex
                        val itemArt = rememberTrackArtwork(
                            track = item,
                            artworkManager = artworkManager,
                            artworkRevision = library.artworkRevision,
                            maxDimensionPx = 180
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlayTrackAt(idx)
                                        subPageName = PlayerSubPage.NOW_PLAYING.name
                                    }
                                    .padding(vertical = 8.dp, horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AlbumArtworkCover(
                                    track = item,
                                    resolvedArtwork = itemArt,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.artist} · ${formatTimeMs(item.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveQueueItem(idx, idx - 1) },
                                    enabled = idx > 0
                                ) {
                                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveQueueItem(idx, idx + 1) },
                                    enabled = idx < playback.queue.lastIndex
                                ) {
                                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onRemoveFromQueue(idx) }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Remove from queue", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFullScreenArtwork && track != null) {
        FullScreenArtworkDialog(
            track = track,
            resolvedArtwork = resolvedNowPlayingArtwork,
            isPlaying = playback.isPlaying,
            onTogglePlayPause = onTogglePlayPause,
            onOpenFinder = {
                showFullScreenArtwork = false
                onOpenArtworkFinder(track)
            },
            onDismiss = { showFullScreenArtwork = false }
        )
    }

    if (uiState.artworkSearch.targetTrack != null) {
        ArtworkFinderDialog(
            searchState = uiState.artworkSearch,
            onDismiss = onCloseArtworkFinder,
            onUpdateFields = onUpdateArtworkSearchFields,
            onSearchOnline = onSearchOnlineArtwork,
            onSelectCandidate = onSelectArtworkCandidate,
            onApplySelected = onDownloadAndApplyArtwork,
            onAssignLocalImage = onAssignLocalArtworkUri,
            onRemoveArtwork = onRemoveAssignedArtwork
        )
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Create Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Playlist Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreatePlaylist(newPlaylistName, track?.let { listOf(it.id) } ?: emptyList())
                        newPlaylistName = ""
                        showCreatePlaylistDialog = false
                    },
                    enabled = newPlaylistName.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val targetForPlaylist = playlistPickerTargetTrack
    if (targetForPlaylist != null) {
        AlertDialog(
            onDismissRequest = { playlistPickerTargetTrack = null },
            title = { Text("Add to Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (library.playlists.isEmpty()) {
                        Text("No playlists yet. Create one first.")
                    } else {
                        library.playlists.forEach { pl ->
                            OutlinedButton(
                                onClick = {
                                    onAddTrackToPlaylist(pl.id, targetForPlaylist.id)
                                    playlistPickerTargetTrack = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(pl.name, maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    playlistPickerTargetTrack = null
                    showCreatePlaylistDialog = true
                }) {
                    Text("New Playlist")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistPickerTargetTrack = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun LibraryTrackRow(
    item: AudioTrack,
    isCurrent: Boolean,
    isFav: Boolean,
    artworkManager: AlbumArtworkManager,
    artworkRevision: Long,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onFindArtwork: () -> Unit,
    removeFromPlaylistId: String? = null,
    onRemoveFromPlaylist: ((String, String) -> Unit)? = null
) {
    val itemArt = rememberTrackArtwork(
        track = item,
        artworkManager = artworkManager,
        artworkRevision = artworkRevision,
        maxDimensionPx = 180
    )
    var menuExpanded by remember(item.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onPlay)
            .padding(vertical = 8.dp, horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AlbumArtworkCover(
            track = item,
            resolvedArtwork = itemArt,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.artist} · ${item.album}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (item.durationMs > 0L) {
            Text(
                text = formatTimeMs(item.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFav) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Outlined.MoreVert, contentDescription = "Track actions")
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Add to Queue") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Playlist") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Find / Change Artwork") },
                    leadingIcon = { Icon(Icons.Outlined.ImageSearch, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onFindArtwork()
                    }
                )
                if (removeFromPlaylistId != null && onRemoveFromPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text("Remove from Playlist") },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRemoveFromPlaylist(removeFromPlaylistId, item.id)
                        }
                    )
                }
            }
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
