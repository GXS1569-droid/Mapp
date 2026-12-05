package com.auralis.audio.ui.screen

import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtVisSwitchStyle
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.ComponentSizePreset
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.HeroPresentationMode
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.ScreenComponentSlot
import com.auralis.audio.domain.model.UiButtonStyle
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.playback.TrackLyricsLoader
import com.auralis.audio.playback.TrackLyricsResult
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.ArtworkFinderDialog
import com.auralis.audio.ui.components.FullScreenArtworkDialog
import com.auralis.audio.ui.components.LiveSpectrumAnalyzerBar
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.RotaryVolumeKnob
import com.auralis.audio.ui.components.VisualizerSurfaceView
import com.auralis.audio.ui.components.VolumeKnobVariant
import com.auralis.audio.ui.components.formatTrackDurationMs
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.AuralisIconSize
import com.auralis.audio.ui.design.AuralisSectionSlotWrapper
import com.auralis.audio.ui.design.AuralisSpacing
import com.auralis.audio.ui.design.AuralisStyledSurface
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.features.FeatureTileRegistry
import com.auralis.audio.ui.features.resolveFeatureTileRuntime
import com.auralis.audio.ui.features.toImageVector
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import com.auralis.audio.ui.viewmodel.PlayerQuickSheetRequest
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
    onToggleWeakArtworkMatches: () -> Unit = {},
    onOpenEqualizer: () -> Unit,
    onOpenEffects: () -> Unit,
    onOpenVisualizer: () -> Unit,
    onBrowseSongs: () -> Unit,
    onVolumeChange: (Float) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onExecuteFeatureTile: (
        FeatureTileDefinition,
        openQueueSheet: () -> Unit,
        openLyricsSheet: () -> Unit,
        openTempoSheet: () -> Unit
    ) -> Unit = { _, _, _, _ -> },
    onOpenCustomizeFeatures: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playback = uiState.playback
    val track = playback.currentTrack
    val library = uiState.library
    val vis = uiState.visualizer
    val uiConfig = LocalAuralisUiConfig.current
    val semanticColors = LocalAuralisSemanticColors.current
    val playerLayout = uiConfig.layoutFor(CustomizableScreenId.NOW_PLAYING)
    val heroCfg = uiConfig.playerHero

    var showFullScreenArtwork by rememberSaveable { mutableStateOf(false) }
    var showQueueSheet by rememberSaveable { mutableStateOf(false) }
    var showLyricsSheet by rememberSaveable { mutableStateOf(false) }
    var showTempoSheet by rememberSaveable { mutableStateOf(false) }
    var isDraggingRotaryControl by remember { mutableStateOf(false) }

    val pendingPlayerSheet by viewModel.pendingPlayerSheet.collectAsStateWithLifecycle()
    LaunchedEffect(pendingPlayerSheet, track?.id) {
        when (pendingPlayerSheet) {
            PlayerQuickSheetRequest.QUEUE -> {
                showQueueSheet = true
                viewModel.consumePlayerSheet()
            }
            PlayerQuickSheetRequest.LYRICS -> {
                if (track != null) showLyricsSheet = true
                viewModel.consumePlayerSheet()
            }
            PlayerQuickSheetRequest.TEMPO -> {
                showTempoSheet = true
                viewModel.consumePlayerSheet()
            }
            null -> Unit
        }
    }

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

    val heroWantsVisualizer = when (heroCfg.presentationMode) {
        HeroPresentationMode.FOLLOW_SWITCH -> uiState.settings.playerInlineVisualizer
        HeroPresentationMode.ALWAYS_ARTWORK -> false
        HeroPresentationMode.ALWAYS_VISUALIZER -> true
        HeroPresentationMode.HYBRID_OVERLAY -> false
    }
    val showInlineGl = isRouteActive &&
        heroWantsVisualizer &&
        viewModel.visualizerRenderer != null &&
        track != null

    val horizontalPad = if (uiConfig.componentStyle.compactDensity) AuralisSpacing.md else AuralisSpacing.lg

    val renderPlayerSlot: @Composable (ScreenComponentSlot) -> Unit = { slot ->
        AuralisSectionSlotWrapper(slot = slot) { sizePreset ->
            when (slot.componentId) {
                UiComponentId.PLAYER_HERO_STAGE -> {
                    val sizeWidthFactor = when (sizePreset) {
                        ComponentSizePreset.COMPACT -> 0.82f
                        ComponentSizePreset.STANDARD -> 1.0f
                        ComponentSizePreset.EXPANDED -> 1.12f
                    }
                    val targetMaxWidth = (heroCfg.sizePreset.maxWidthDp * sizeWidthFactor).dp
                    val heroRadius = heroCfg.cornerRadiusDp.coerceAtLeast(14f).dp
                    val heroBorderColor = when {
                        !heroCfg.showBorder -> Color.Transparent
                        showInlineGl || uiConfig.designSystem == UiDesignSystem.NEON_FLOW ->
                            semanticColors.primaryAccent.copy(alpha = 0.62f)
                        uiConfig.designSystem == UiDesignSystem.MODERN_GLASS ->
                            Color.White.copy(alpha = 0.18f)
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.52f)
                    }
                    val heroBorder = if (heroCfg.showBorder) {
                        BorderStroke(
                            width = uiConfig.componentStyle.borderWidthDp.coerceAtLeast(0.8f).dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    heroBorderColor,
                                    semanticColors.secondaryAccent.copy(alpha = 0.72f),
                                    heroBorderColor.copy(alpha = 0.72f)
                                )
                            )
                        )
                    } else null

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        semanticColors.primaryAccent.copy(alpha = if (playback.isPlaying) 0.16f else 0.08f),
                                        Color.Transparent
                                    ),
                                    center = Offset.Unspecified,
                                    radius = 520f
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = if (showInlineGl) targetMaxWidth else minOf(targetMaxWidth, 356.dp))
                                .aspectRatio(if (showInlineGl) heroCfg.sizePreset.aspectRatio else 1f)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(heroRadius))
                                    .clickable(
                                        enabled = track != null && !showInlineGl && heroCfg.expandOnTap
                                    ) {
                                        showFullScreenArtwork = true
                                    },
                                shape = RoundedCornerShape(heroRadius),
                                shadowElevation = if (uiConfig.designSystem == UiDesignSystem.MINIMAL_FUSION) {
                                    0.dp
                                } else {
                                    uiConfig.componentStyle.shadowElevationDp.coerceAtLeast(8f).dp
                                },
                                color = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = heroBorder
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (showInlineGl && viewModel.visualizerRenderer != null) {
                                        VisualizerSurfaceView(
                                            renderer = viewModel.visualizerRenderer!!,
                                            keepScreenOn = uiState.settings.keepScreenOnVisualizer,
                                            isEnabled = vis.enabled,
                                            onTouchInput = onTouchVisualizer,
                                            onTapSurface = {
                                                if (heroCfg.expandOnTap) onOpenVisualizer()
                                            },
                                            onSurfaceActiveChanged = onSurfaceActiveChanged,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        AlbumArtworkCover(
                                            track = track,
                                            resolvedArtwork = resolvedNowPlayingArtwork,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (heroCfg.presentationMode == HeroPresentationMode.HYBRID_OVERLAY &&
                                            isRouteActive &&
                                            track != null
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .fillMaxWidth()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            colors = listOf(
                                                                Color.Transparent,
                                                                MaterialTheme.colorScheme.background.copy(alpha = 0.84f)
                                                            )
                                                        )
                                                    )
                                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                            ) {
                                                LiveSpectrumAnalyzerBar(
                                                    viewModel = viewModel,
                                                    consumerToken = "player_hybrid_spectrum",
                                                    height = 36.dp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Stage mode switcher pill (ART <-> VIS) at top-right when track is loaded
                            if (track != null && heroCfg.presentationMode == HeroPresentationMode.FOLLOW_SWITCH) {
                                val switchShape = RoundedCornerShape(
                                    when (heroCfg.artVisSwitchStyle) {
                                        ArtVisSwitchStyle.PILL -> 999.dp
                                        ArtVisSwitchStyle.ICON -> 10.dp
                                        ArtVisSwitchStyle.MINIMAL_TEXT -> 6.dp
                                    }
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                        .defaultMinSize(minHeight = 34.dp)
                                        .clip(switchShape)
                                        .clickable {
                                            onToggleInlineVisualizer(!uiState.settings.playerInlineVisualizer)
                                        },
                                    shape = switchShape,
                                    color = Color(0xFF0A0D14).copy(alpha = 0.78f),
                                    contentColor = Color.White,
                                    border = if (heroCfg.artVisSwitchStyle != ArtVisSwitchStyle.MINIMAL_TEXT) {
                                        BorderStroke(
                                            1.dp,
                                            semanticColors.primaryAccent.copy(alpha = if (showInlineGl) 0.75f else 0.38f)
                                        )
                                    } else null
                                ) {
                                    Row(
                                        modifier = Modifier.padding(
                                            horizontal = if (heroCfg.artVisSwitchStyle == ArtVisSwitchStyle.ICON) 8.dp else 11.dp,
                                            vertical = 6.dp
                                        ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (heroCfg.artVisSwitchStyle != ArtVisSwitchStyle.MINIMAL_TEXT) {
                                            Icon(
                                                imageVector = if (showInlineGl) Icons.Outlined.Album else Icons.Outlined.AutoGraph,
                                                contentDescription = "Switch artwork and visualizer view",
                                                tint = semanticColors.primaryAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        if (heroCfg.artVisSwitchStyle != ArtVisSwitchStyle.ICON) {
                                            Text(
                                                text = if (showInlineGl) "ART" else "VIS",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }

                            // Concise visualization label & tap-to-expand hint at bottom-left
                            if (showInlineGl && heroCfg.showOverlayHint) {
                                val hintRadius = if (uiConfig.designSystem == UiDesignSystem.LIQUID_UI) 999.dp else 10.dp
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(hintRadius))
                                        .clickable(enabled = heroCfg.expandOnTap, onClick = onOpenVisualizer),
                                    shape = RoundedCornerShape(hintRadius),
                                    color = Color(0xFF0A0D14).copy(alpha = 0.80f),
                                    contentColor = Color.White,
                                    border = BorderStroke(1.dp, semanticColors.primaryAccent.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(semanticColors.primaryAccent)
                                        )
                                        Text(
                                            text = if (heroCfg.expandOnTap) {
                                                "${vis.activeVisualizationName} · Tap to expand"
                                            } else {
                                                vis.activeVisualizationName
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                UiComponentId.PLAYER_TRACK_INFO -> {
                    AuralisStyledSurface(
                        contentPadding = 16.dp,
                        highlighted = playback.isPlaying
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (track != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { onToggleFavorite(track.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                                            tint = if (isFavorite) semanticColors.primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AuralisIconSize.lg)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onOpenArtworkFinder(track) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ImageSearch,
                                            contentDescription = "Find or change artwork",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AuralisIconSize.lg)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = track?.title ?: "No Track Loaded",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track?.let { "${it.artist}  ·  ${it.album}" }
                                    ?: "Browse your music library or open local audio files",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (track != null) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = semanticColors.primaryAccent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, semanticColors.primaryAccent.copy(alpha = 0.26f))
                                ) {
                                    Text(
                                        text = if (playback.isPlaying) "NOW PLAYING" else "PAUSED",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.1.sp,
                                        color = semanticColors.primaryAccent
                                    )
                                }
                            }
                        }
                    }
                }

                UiComponentId.PLAYER_AUDIO_BADGES -> {
                    if (track != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val formatSpec = buildString {
                                val ext = resolvedMimeType?.substringAfter('/', "")?.uppercase().orEmpty()
                                if (ext.isNotBlank()) append(ext)
                                if (track.sampleRateHz != null) {
                                    if (isNotEmpty()) append(" · ")
                                    val khz = track.sampleRateHz / 1000f
                                    append(
                                        if (track.sampleRateHz % 1000 == 0) {
                                            "${track.sampleRateHz / 1000} kHz"
                                        } else {
                                            "%.1f kHz".format(khz)
                                        }
                                    )
                                }
                                if (track.bitDepth != null) {
                                    append(" · ${track.bitDepth}-bit")
                                }
                                if (isEmpty()) append("LOCAL PCM")
                            }
                            PowerampMetricBadge(text = formatSpec, highlighted = true)
                            if (uiState.equalizer.enabled) {
                                PowerampMetricBadge(
                                    text = "EQ · ${uiState.equalizer.topology.displayName.uppercase()}",
                                    highlighted = true
                                )
                            }
                            if (uiState.effects.effectsMasterEnabled) {
                                PowerampMetricBadge(text = "DSP FX", highlighted = true)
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

                UiComponentId.PLAYER_SPECTRUM_STRIP -> {
                    if (isRouteActive && !showInlineGl && track != null &&
                        heroCfg.presentationMode != HeroPresentationMode.HYBRID_OVERLAY
                    ) {
                        val stripHeight = when (sizePreset) {
                            ComponentSizePreset.COMPACT -> 22.dp
                            ComponentSizePreset.STANDARD -> 30.dp
                            ComponentSizePreset.EXPANDED -> 38.dp
                        }
                        AuralisStyledSurface(
                            contentPadding = 8.dp
                        ) {
                            LiveSpectrumAnalyzerBar(
                                viewModel = viewModel,
                                consumerToken = "player_spectrum",
                                height = stripHeight
                            )
                        }
                    }
                }

                UiComponentId.PLAYER_SEEKBAR -> {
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
                            enabled = track != null && track.durationMs > 0L,
                            colors = SliderDefaults.colors(
                                thumbColor = semanticColors.primaryAccent,
                                activeTrackColor = semanticColors.sliderProgress,
                                inactiveTrackColor = semanticColors.sliderTrack.copy(alpha = 0.45f)
                            )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatTrackDurationMs(displayedPosMs),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = if (isScrubbing) semanticColors.primaryAccent else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatTrackDurationMs(track?.durationMs ?: 0L),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                UiComponentId.PLAYER_TRANSPORT_CONTROLS -> {
                    AuralisStyledSurface(
                        contentPadding = 12.dp,
                        highlighted = playback.isPlaying
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                        val playButtonSize = when (sizePreset) {
                            ComponentSizePreset.COMPACT -> 56.dp
                            ComponentSizePreset.STANDARD -> 64.dp
                            ComponentSizePreset.EXPANDED -> 72.dp
                        }
                        val playButtonShape = RoundedCornerShape(
                            when (uiConfig.componentStyle.buttonStyle) {
                                UiButtonStyle.PILL -> 999.dp
                                UiButtonStyle.OUTLINED, UiButtonStyle.GLASS ->
                                    uiConfig.componentStyle.cornerRadiusDp.coerceIn(6f, 24f).dp
                                UiButtonStyle.TONAL, UiButtonStyle.FILLED ->
                                    if (uiConfig.designSystem == UiDesignSystem.MINIMAL_FUSION) 6.dp else 20.dp
                            }
                        )
                        val containerColor = when (uiConfig.componentStyle.buttonStyle) {
                            UiButtonStyle.TONAL -> semanticColors.primaryAccent.copy(alpha = 0.22f)
                            UiButtonStyle.GLASS -> semanticColors.primaryAccent.copy(alpha = 0.28f)
                            UiButtonStyle.OUTLINED -> Color.Transparent
                            UiButtonStyle.FILLED, UiButtonStyle.PILL -> semanticColors.buttonBackground
                        }
                        val contentColor = when (uiConfig.componentStyle.buttonStyle) {
                            UiButtonStyle.TONAL, UiButtonStyle.GLASS, UiButtonStyle.OUTLINED ->
                                semanticColors.primaryAccent
                            UiButtonStyle.FILLED, UiButtonStyle.PILL ->
                                semanticColors.buttonContent
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onToggleShuffle,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = if (playback.shuffleEnabled) {
                                        semanticColors.selectedState
                                    } else {
                                        semanticColors.secondaryIcon
                                    },
                                    modifier = Modifier.size(AuralisIconSize.lg)
                                )
                            }
                            IconButton(
                                onClick = onSkipPrevious,
                                enabled = playback.queue.isNotEmpty(),
                                modifier = Modifier.size(50.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipPrevious,
                                    contentDescription = "Previous track",
                                    tint = if (playback.queue.isNotEmpty()) {
                                        semanticColors.primaryIcon
                                    } else {
                                        semanticColors.disabledState
                                    },
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .size(playButtonSize)
                                    .clip(playButtonShape)
                                    .clickable(enabled = track != null, onClick = onTogglePlayPause),
                                shape = playButtonShape,
                                shadowElevation = if (track != null && uiConfig.designSystem != UiDesignSystem.MINIMAL_FUSION) 8.dp else 0.dp,
                                color = if (track != null) containerColor else semanticColors.elevatedSurface,
                                contentColor = if (track != null) contentColor else semanticColors.disabledState,
                                border = if (uiConfig.componentStyle.buttonStyle == UiButtonStyle.OUTLINED ||
                                    uiConfig.componentStyle.buttonStyle == UiButtonStyle.GLASS ||
                                    uiConfig.designSystem == UiDesignSystem.NEON_FLOW
                                ) {
                                    BorderStroke(
                                        1.5.dp,
                                        Brush.linearGradient(
                                            colors = listOf(
                                                semanticColors.primaryAccent,
                                                semanticColors.secondaryAccent
                                            )
                                        )
                                    )
                                } else null
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                        tint = if (track != null) contentColor else semanticColors.disabledState,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onSkipNext,
                                enabled = playback.queue.isNotEmpty(),
                                modifier = Modifier.size(50.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = "Next track",
                                    tint = if (playback.queue.isNotEmpty()) {
                                        semanticColors.primaryIcon
                                    } else {
                                        semanticColors.disabledState
                                    },
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            IconButton(
                                onClick = onCycleRepeat,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (playback.repeatMode == RepeatMode.ONE) {
                                        Icons.Outlined.RepeatOne
                                    } else {
                                        Icons.Outlined.Repeat
                                    },
                                    contentDescription = "Repeat mode",
                                    tint = if (playback.repeatMode != RepeatMode.OFF) {
                                        semanticColors.selectedState
                                    } else {
                                        semanticColors.secondaryIcon
                                    },
                                    modifier = Modifier.size(AuralisIconSize.lg)
                                )
                            }
                        }

                        // Dedicated circular rotary output volume console
                        PowerampHardwarePanel(contentPadding = 12.dp) {
                            RotaryVolumeKnob(
                                volume = playback.volume,
                                isMuted = playback.isMuted,
                                onVolumeChange = onVolumeChange,
                                onToggleMute = onToggleMute,
                                variant = VolumeKnobVariant.EXPANDED,
                                knobSize = 92.dp,
                                onInteractiveDragChanged = { isDraggingRotaryControl = it },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        playback.errorMessage?.takeIf { it.isNotBlank() }?.let { errMsg ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ) {
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        }
                    }
                }

                UiComponentId.PLAYER_ACTION_DOCK -> {
                    val dockTiles = remember(uiState.featureCustomization) {
                        FeatureTileRegistry.activeDefinitionsFor(
                            uiState.featureCustomization,
                            FeatureTileDestination.NOW_PLAYING_ACTIONS
                        )
                    }

                    PowerampHardwarePanel(contentPadding = 8.dp) {
                        if (dockTiles.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "No quick actions active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = onOpenCustomizeFeatures) {
                                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Customize")
                                }
                            }
                        } else if (dockTiles.size <= 6) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                dockTiles.forEach { def ->
                                    val runtime = resolveFeatureTileRuntime(def, uiState)
                                    PlayerDockAction(
                                        icon = def.iconKey.toImageVector(
                                            isPlaying = playback.isPlaying,
                                            repeatMode = playback.repeatMode,
                                            isFavorite = isFavorite
                                        ),
                                        label = runtime.compactLabel ?: def.title,
                                        active = runtime.highlighted,
                                        enabled = runtime.enabled,
                                        onClick = {
                                            onExecuteFeatureTile(
                                                def,
                                                { showQueueSheet = true },
                                                { if (track != null) showLyricsSheet = true },
                                                { showTempoSheet = true }
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenCustomizeFeatures,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "Customize Now Playing actions",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                dockTiles.forEach { def ->
                                    val runtime = resolveFeatureTileRuntime(def, uiState)
                                    PlayerDockAction(
                                        icon = def.iconKey.toImageVector(
                                            isPlaying = playback.isPlaying,
                                            repeatMode = playback.repeatMode,
                                            isFavorite = isFavorite
                                        ),
                                        label = runtime.compactLabel ?: def.title,
                                        active = runtime.highlighted,
                                        enabled = runtime.enabled,
                                        onClick = {
                                            onExecuteFeatureTile(
                                                def,
                                                { showQueueSheet = true },
                                                { if (track != null) showLyricsSheet = true },
                                                { showTempoSheet = true }
                                            )
                                        },
                                        modifier = Modifier.widthIn(min = 66.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenCustomizeFeatures,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "Customize Now Playing actions",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                UiComponentId.PLAYER_LIBRARY_PROMPT -> {
                    if (track == null) {
                        PowerampHardwarePanel {
                            Text(
                                text = "Load Music Library",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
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

                else -> Unit
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        val isTwoPaneLandscape = maxWidth >= 600.dp
        if (isTwoPaneLandscape) {
            val leftIds = setOf(
                UiComponentId.PLAYER_HERO_STAGE,
                UiComponentId.PLAYER_SPECTRUM_STRIP
            )
            val leftSlots = playerLayout.slots.filter { it.componentId in leftIds }
            val rightSlots = playerLayout.slots.filter { it.componentId !in leftIds }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPad, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState(), enabled = !isDraggingRotaryControl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    leftSlots.forEach { slot -> renderPlayerSlot(slot) }
                }
                Column(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState(), enabled = !isDraggingRotaryControl),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    rightSlots.forEach { slot -> renderPlayerSlot(slot) }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState(), enabled = !isDraggingRotaryControl)
                    .padding(horizontal = horizontalPad, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                playerLayout.slots.forEach { slot -> renderPlayerSlot(slot) }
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
                                contentColor = MaterialTheme.colorScheme.onSurface,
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
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveQueueItem(idx, idx - 1) },
                                        enabled = idx > 0,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onMoveQueueItem(idx, idx + 1) },
                                        enabled = idx < playback.queue.lastIndex,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onRemoveFromQueue(idx) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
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
            onRemoveArtwork = onRemoveAssignedArtwork,
            onToggleWeakMatches = onToggleWeakArtworkMatches,
            artworkManager = artworkManager,
            artworkRevision = uiState.library.artworkRevision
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
    val semanticColors = LocalAuralisSemanticColors.current
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) semanticColors.primaryAccent.copy(alpha = 0.11f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                !enabled -> semanticColors.disabledState
                active -> semanticColors.primaryAccent
                else -> semanticColors.secondaryIcon
            },
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = when {
                !enabled -> semanticColors.disabledState
                active -> semanticColors.primaryAccent
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
