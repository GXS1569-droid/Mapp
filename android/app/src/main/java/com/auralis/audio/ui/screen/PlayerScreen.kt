package com.auralis.audio.ui.screen

import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.playback.TrackLyricsLoader
import com.auralis.audio.playback.TrackLyricsResult
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.ArtworkFinderDialog
import com.auralis.audio.ui.components.FullScreenArtworkDialog
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.formatTrackDurationMs
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    onScanDeviceMusic: () -> Unit,
    onPickAudioFiles: (List<Uri>) -> Unit,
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
    onToggleFavorite: (String) -> Unit,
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
    onBrowseSongs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playback = uiState.playback
    val track = playback.currentTrack
    val library = uiState.library
    val mode = uiState.settings.controlMode

    var showFullScreenArtwork by rememberSaveable { mutableStateOf(false) }
    var showQueueSheet by rememberSaveable { mutableStateOf(false) }
    var showLyricsSheet by rememberSaveable { mutableStateOf(false) }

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
        maxDimensionPx = 900
    )

    val resolvedMimeType by produceState<String?>(
        initialValue = null,
        key1 = track?.id,
        key2 = track?.contentUri
    ) {
        val uriString = track?.contentUri
        value = if (uriString.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val parsedUri = Uri.parse(uriString)
                    context.contentResolver.getType(parsedUri)
                        ?: MimeTypeMap.getFileExtensionFromUrl(uriString)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { extension ->
                                MimeTypeMap.getSingleton()
                                    .getMimeTypeFromExtension(extension.lowercase())
                            }
                }.getOrNull()
            }
        }
    }

    val blurBmp = resolvedNowPlayingArtwork?.bitmap
    val blurImageBitmap = remember(blurBmp) {
        blurBmp?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        if (uiState.settings.blurredNowPlayingBackground && blurImageBitmap != null) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier
                    .matchParentSize()
                    .alpha(0.24f)
                    .blur(40.dp)
            } else {
                Modifier
                    .matchParentSize()
                    .alpha(0.14f)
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
                                MaterialTheme.colorScheme.background.copy(alpha = 0.42f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.90f)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Artwork Frame
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(enabled = track != null) { showFullScreenArtwork = true },
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 12.dp,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                AlbumArtworkCover(
                    track = track,
                    resolvedArtwork = resolvedNowPlayingArtwork,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Track Metadata + Favorite + Artwork Finder
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = track?.title ?: "No Track Playing",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = track?.let { "${it.artist} · ${it.album}" }
                            ?: "Choose a song from your library or open an audio file",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (track != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val formatBadge = buildString {
                            val ext = resolvedMimeType?.substringAfter('/', "")?.uppercase().orEmpty()
                            if (ext.isNotBlank()) append(ext)
                            if (track.sampleRateHz != null) {
                                if (isNotEmpty()) append(" · ")
                                append("${track.sampleRateHz / 1000f} kHz")
                            }
                            if (track.bitDepth != null) {
                                append(" ${track.bitDepth}-bit")
                            }
                            if (playback.playbackSpeed != 1.0f || playback.playbackPitch != 1.0f) {
                                if (isNotEmpty()) append(" · ")
                                append("${String.format("%.2fx", playback.playbackSpeed)} / P ${String.format("%.2fx", playback.playbackPitch)}")
                            }
                        }
                        if (formatBadge.isNotBlank()) {
                            Text(
                                text = formatBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (track != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                                contentDescription = "Find or change artwork",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Seekbar & Timestamps
            Column(modifier = Modifier.fillMaxWidth()) {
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
                        text = formatTrackDurationMs(displayedPosMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatTrackDurationMs(track?.durationMs ?: 0L),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Primary Transport Controls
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
                    enabled = playback.queue.isNotEmpty(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipPrevious,
                        contentDescription = "Previous track",
                        modifier = Modifier.size(30.dp)
                    )
                }
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(66.dp),
                    shape = CircleShape,
                    enabled = track != null,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(
                    onClick = onSkipNext,
                    enabled = playback.queue.isNotEmpty(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = "Next track",
                        modifier = Modifier.size(30.dp)
                    )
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
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                ) {
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Secondary Action Strip: Queue Sheet, Lyrics Sheet, EQ, Effects, Visualizer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showQueueSheet = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Queue (${playback.queue.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { showLyricsSheet = true },
                    enabled = track != null,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Outlined.Lyrics, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Lyrics", maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenEqualizer,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("EQ", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenEffects,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Effects", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenVisualizer,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Outlined.AutoGraph, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Visualizer", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (track == null) {
                SectionSurfaceCard {
                    Text(
                        text = "Get Started",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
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
                                onBrowseSongs()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Browse Library", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open File", maxLines = 1)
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
                            text = "Speed & Pitch",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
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
            }
        }
    }

    // Queue Modal Bottom Sheet
    if (showQueueSheet) {
        val queueSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = queueSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Up Next Queue (${playback.queue.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (playback.queue.isNotEmpty()) {
                        TextButton(onClick = onClearQueue) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(8.dp))

                if (playback.queue.isEmpty()) {
                    Text(
                        text = "Your queue is empty. Play tracks from Songs, Albums, or Playlists.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            playback.queue,
                            key = { idx, item -> "sheet_q_${idx}_${item.id}" }
                        ) { idx, item ->
                            val isCurrent = idx == playback.currentIndex
                            val itemArt = rememberTrackArtwork(
                                track = item,
                                artworkManager = artworkManager,
                                artworkRevision = library.artworkRevision,
                                maxDimensionPx = 140
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onPlayTrackAt(idx)
                                            showQueueSheet = false
                                        }
                                        .padding(vertical = 8.dp, horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AlbumArtworkCover(
                                        track = item,
                                        resolvedArtwork = itemArt,
                                        modifier = Modifier
                                            .size(42.dp)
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
                                            text = "${item.artist} · ${formatTrackDurationMs(item.durationMs)}",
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
                                        Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Lyrics Modal Bottom Sheet (uses real sidecar .lrc / .txt lookup)
    if (showLyricsSheet && track != null) {
        val lyricsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val lyricsState by produceState<TrackLyricsResult?>(
            initialValue = null,
            key1 = track.id,
            key2 = track.folderPath
        ) {
            value = TrackLyricsLoader.loadLyricsForTrack(context, track)
        }

        ModalBottomSheet(
            onDismissRequest = { showLyricsSheet = false },
            sheetState = lyricsSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 260.dp, max = 540.dp)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(12.dp))

                when (val resolved = lyricsState) {
                    null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    else -> {
                        if (resolved.lines.isNotEmpty()) {
                            resolved.sourceLabel?.let { source ->
                                Text(
                                    text = source,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = resolved.lines.joinToString("\n"),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lyrics,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = "No lyrics found",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Place a matching .lrc or .txt file next to this audio track to view offline lyrics.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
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
}
