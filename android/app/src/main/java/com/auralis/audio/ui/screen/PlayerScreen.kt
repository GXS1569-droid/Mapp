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
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.playback.TrackLyricsLoader
import com.auralis.audio.playback.TrackLyricsResult
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.ArtworkFinderDialog
import com.auralis.audio.ui.components.FullScreenArtworkDialog
import com.auralis.audio.ui.components.LiveSpectrumAnalyzerBar
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.VisualizerSurfaceView
import com.auralis.audio.ui.components.formatTrackDurationMs
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    isRouteActive: Boolean,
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
    onToggleInlineVisualizer: (Boolean) -> Unit,
    onSurfaceActiveChanged: (String, Boolean) -> Unit,
    onTouchVisualizer: (Float, Float, Boolean) -> Unit,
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
    val vis = uiState.visualizer

    var showFullScreenArtwork by rememberSaveable { mutableStateOf(false) }
    var showQueueSheet by rememberSaveable { mutableStateOf(false) }
    var showLyricsSheet by rememberSaveable { mutableStateOf(false) }
    var showTempoSheet by rememberSaveable { mutableStateOf(false) }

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
    val showInlineGl = isRouteActive &&
        uiState.settings.playerInlineVisualizer &&
        viewModel.visualizerRenderer != null &&
        track != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        if (uiState.settings.blurredNowPlayingBackground && blurImageBitmap != null && !showInlineGl) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier
                    .matchParentSize()
                    .alpha(0.18f)
                    .blur(48.dp)
            } else {
                Modifier
                    .matchParentSize()
                    .alpha(0.10f)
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
                                MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Center Stage: Album Art OR Inline OpenGL ES 3.0 Visualization
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 356.dp)
                    .aspectRatio(1f)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = track != null && !showInlineGl) {
                            showFullScreenArtwork = true
                        },
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 10.dp,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (showInlineGl) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                        }
                    )
                ) {
                    if (showInlineGl && viewModel.visualizerRenderer != null) {
                        VisualizerSurfaceView(
                            renderer = viewModel.visualizerRenderer!!,
                            keepScreenOn = uiState.settings.keepScreenOnVisualizer,
                            isEnabled = vis.enabled,
                            onTouchInput = onTouchVisualizer,
                            onTapSurface = onOpenVisualizer,
                            onSurfaceActiveChanged = onSurfaceActiveChanged,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AlbumArtworkCover(
                            track = track,
                            resolvedArtwork = resolvedNowPlayingArtwork,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Stage mode switcher pill (Art <-> Visuals)
                if (track != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleInlineVisualizer(!uiState.settings.playerInlineVisualizer) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (showInlineGl) Icons.Outlined.Album else Icons.Outlined.AutoGraph,
                                contentDescription = "Switch stage view",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (showInlineGl) "ART" else "VIS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Inline visual label when inline GL active
                if (showInlineGl) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenVisualizer),
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
                    ) {
                        Text(
                            text = "${vis.activeVisualizationName} · Tap to expand",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Track Metadata + Spec Badges + Favorite & Artwork Actions
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = track?.title ?: "No Track Loaded",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = track?.let { "${it.artist} · ${it.album}" }
                                ?: "Browse your music library or open local audio files",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (track != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onToggleFavorite(track.id) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onOpenArtworkFinder(track) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ImageSearch,
                                    contentDescription = "Find or change artwork",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (track != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val formatSpec = buildString {
                            val ext = resolvedMimeType?.substringAfter('/', "")?.uppercase().orEmpty()
                            if (ext.isNotBlank()) append(ext)
                            if (track.sampleRateHz != null) {
                                if (isNotEmpty()) append(" · ")
                                val khz = track.sampleRateHz / 1000f
                                append(if (track.sampleRateHz % 1000 == 0) "${track.sampleRateHz / 1000} kHz" else "%.1f kHz".format(khz))
                            }
                            if (track.bitDepth != null) {
                                append(" · ${track.bitDepth}-bit")
                            }
                            if (isEmpty()) append("LOCAL PCM")
                        }
                        PowerampMetricBadge(text = formatSpec, highlighted = true)
                        if (uiState.equalizer.enabled) {
                            PowerampMetricBadge(
                                text = uiState.equalizer.topology.displayName.uppercase(),
                                highlighted = true
                            )
                        }
                        if (playback.playbackSpeed != 1.0f || playback.playbackPitch != 1.0f) {
                            PowerampMetricBadge(
                                text = "${"%.2fx".format(playback.playbackSpeed)} / P ${"%.2fx".format(playback.playbackPitch)}",
                                highlighted = true
                            )
                        }
                    }
                }
            }

            // Live 32-Band Spectrum Bar (Isolated recomposition; hidden if inline GL stage is active)
            if (isRouteActive && !showInlineGl && track != null) {
                LiveSpectrumAnalyzerBar(
                    viewModel = viewModel,
                    consumerToken = "player_spectrum",
                    height = 28.dp
                )
            }

            // Precision Seekbar & Tabular Timestamps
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
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatTrackDurationMs(track?.durationMs ?: 0L),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Poweramp Transport Deck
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
                    modifier = Modifier.size(62.dp),
                    shape = RoundedCornerShape(18.dp),
                    enabled = track != null,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(32.dp)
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
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                ) {
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Poweramp Bottom Utility Dock
            PowerampHardwarePanel(contentPadding = 8.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PlayerDockAction(
                        icon = Icons.AutoMirrored.Outlined.QueueMusic,
                        label = "Queue (${playback.queue.size})",
                        active = false,
                        onClick = { showQueueSheet = true },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerDockAction(
                        icon = Icons.Outlined.Lyrics,
                        label = "Lyrics",
                        active = false,
                        enabled = track != null,
                        onClick = { showLyricsSheet = true },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerDockAction(
                        icon = Icons.Outlined.Equalizer,
                        label = "EQ",
                        active = uiState.equalizer.enabled,
                        onClick = onOpenEqualizer,
                        modifier = Modifier.weight(1f)
                    )
                    PlayerDockAction(
                        icon = Icons.Outlined.Tune,
                        label = "FX",
                        active = uiState.effects.effectsMasterEnabled,
                        onClick = onOpenEffects,
                        modifier = Modifier.weight(1f)
                    )
                    PlayerDockAction(
                        icon = Icons.Outlined.Speed,
                        label = "Tempo",
                        active = playback.playbackSpeed != 1.0f || playback.playbackPitch != 1.0f,
                        onClick = { showTempoSheet = true },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerDockAction(
                        icon = Icons.Outlined.AutoGraph,
                        label = "Vis",
                        active = vis.enabled,
                        onClick = onOpenVisualizer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (track == null) {
                PowerampHardwarePanel {
                    Text(
                        text = "Load Music Library",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Scan device storage or select audio files via SAF to start playback.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
        }
    }

    // Speed & Pitch Modal Sheet
    if (showTempoSheet) {
        val tempoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTempoSheet = false },
            sheetState = tempoSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Speed & Pitch Control",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onResetPlaybackParameters) {
                        Text("Reset 1.00x")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Playback Speed", style = MaterialTheme.typography.bodyLarge)
                    PowerampMetricBadge(text = "${"%.2f".format(playback.playbackSpeed)}x", highlighted = playback.playbackSpeed != 1.0f)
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
                    Text("Pitch Shift", style = MaterialTheme.typography.bodyLarge)
                    PowerampMetricBadge(text = "${"%.2f".format(playback.playbackPitch)}x", highlighted = playback.playbackPitch != 1.0f)
                }
                Slider(
                    value = playback.playbackPitch,
                    onValueChange = onChangePlaybackPitch,
                    valueRange = 0.5f..2.0f
                )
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
                        fontWeight = FontWeight.Bold
                    )
                    if (playback.queue.isNotEmpty()) {
                        TextButton(onClick = onClearQueue) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Spacer(modifier = Modifier.height(8.dp))

                if (playback.queue.isEmpty()) {
                    Text(
                        text = "Your queue is empty. Play tracks from Songs, Albums, or Playlists.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                shape = RoundedCornerShape(10.dp),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onPlayTrackAt(idx)
                                            showQueueSheet = false
                                        }
                                        .padding(vertical = 7.dp, horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AlbumArtworkCover(
                                        track = item,
                                        resolvedArtwork = itemArt,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.artist} · ${formatTrackDurationMs(item.durationMs)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveQueueItem(idx, idx - 1) },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { onMoveQueueItem(idx, idx + 1) },
                                        enabled = idx < playback.queue.lastIndex,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { onRemoveFromQueue(idx) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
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
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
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
                                PowerampMetricBadge(text = source, highlighted = true)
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
                                    style = MaterialTheme.typography.bodyMedium,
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

@Composable
private fun PlayerDockAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
