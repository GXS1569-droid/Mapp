package com.auralis.audio.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.FeatureTileAction
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.features.resolveFeatureTileRuntime
import com.auralis.audio.ui.features.toImageVector
import com.auralis.audio.ui.viewmodel.AuralisUiState

@Composable
fun MiniPlayerBar(
    playback: PlaybackState,
    artworkManager: AlbumArtworkManager,
    artworkRevision: Long,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    onSkipPrevious: (() -> Unit)? = null,
    onVolumeChange: ((Float) -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    activeMiniTiles: List<FeatureTileDefinition> = emptyList(),
    uiState: AuralisUiState? = null,
    onExecuteFeatureTile: (FeatureTileDefinition) -> Unit = {},
    uiConfig: UiConfig = LocalAuralisUiConfig.current
) {
    val track = playback.currentTrack ?: return
    val resolvedArt = rememberTrackArtwork(
        track = track,
        artworkManager = artworkManager,
        artworkRevision = artworkRevision,
        maxDimensionPx = 160
    )
    val duration = track.durationMs.coerceAtLeast(1L)
    val progress = if (track.durationMs > 0L) {
        (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val miniLayout = uiConfig.layoutFor(CustomizableScreenId.MINI_PLAYER)
    val isFloating = uiConfig.designSystem == UiDesignSystem.MODERN_GLASS ||
        uiConfig.designSystem == UiDesignSystem.LIQUID_UI
    val outerPadH = if (isFloating) 10.dp else 0.dp
    val outerPadV = if (isFloating) 4.dp else 0.dp
    val corner = when (uiConfig.designSystem) {
        UiDesignSystem.MINIMAL_FUSION -> 0.dp
        UiDesignSystem.LIQUID_UI -> 22.dp
        UiDesignSystem.MODERN_GLASS -> uiConfig.componentStyle.cornerRadiusDp.coerceIn(10f, 20f).dp
        UiDesignSystem.NEON_FLOW -> 6.dp
    }
    val borderColor = when (uiConfig.designSystem) {
        UiDesignSystem.MODERN_GLASS -> Color.White.copy(alpha = 0.14f)
        UiDesignSystem.NEON_FLOW -> MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
        UiDesignSystem.LIQUID_UI -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
        UiDesignSystem.MINIMAL_FUSION -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    }
    val playBtnRadius = when (uiConfig.designSystem) {
        UiDesignSystem.LIQUID_UI -> 999.dp
        UiDesignSystem.MINIMAL_FUSION -> 3.dp
        else -> 12.dp
    }

    val semanticColors = LocalAuralisSemanticColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = outerPadH, vertical = outerPadV)
            .clip(RoundedCornerShape(corner))
            .clickable(onClick = onOpenNowPlaying),
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = if (uiConfig.designSystem == UiDesignSystem.MINIMAL_FUSION) 0.dp else 4.dp,
        border = if (isFloating || uiConfig.designSystem == UiDesignSystem.NEON_FLOW) {
            BorderStroke(
                1.dp,
                if (uiConfig.designSystem == UiDesignSystem.MODERN_GLASS) {
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.68f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.38f),
                            Color.White.copy(alpha = 0.16f)
                        )
                    )
                } else {
                    Brush.linearGradient(listOf(borderColor, borderColor))
                }
            )
        } else null
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!isFloating) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = borderColor
                )
            }
            if (miniLayout.isVisible(UiComponentId.MINI_PROGRESS_BAR)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = semanticColors.sliderProgress,
                    trackColor = semanticColors.sliderTrack.copy(alpha = 0.45f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 10.dp,
                        vertical = if (uiConfig.componentStyle.compactDensity) 5.dp else 7.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                miniLayout.slots
                    .filter { it.visible && it.componentId != UiComponentId.MINI_PROGRESS_BAR }
                    .forEach { slot ->
                        when (slot.componentId) {
                            UiComponentId.MINI_ARTWORK -> {
                                val artShape = RoundedCornerShape(
                                    when (uiConfig.designSystem) {
                                        UiDesignSystem.LIQUID_UI -> 14.dp
                                        UiDesignSystem.MINIMAL_FUSION -> 2.dp
                                        else -> 9.dp
                                    }
                                )
                                Surface(
                                    shape = artShape,
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    AlbumArtworkCover(
                                        track = track,
                                        resolvedArtwork = resolvedArt,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(artShape)
                                    )
                                }
                            }
                            UiComponentId.MINI_TRACK_INFO -> {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 2.dp)
                                ) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${track.artist} · ${formatTrackDurationMs(playback.positionMs)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            UiComponentId.MINI_PREV_BUTTON -> {
                                if (onSkipPrevious != null) {
                                    val enabled = playback.queue.isNotEmpty()
                                    IconButton(
                                        onClick = onSkipPrevious,
                                        enabled = enabled,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.SkipPrevious,
                                            contentDescription = "Previous track",
                                            tint = if (enabled) semanticColors.primaryIcon else semanticColors.disabledState,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                            UiComponentId.MINI_PLAY_PAUSE_BUTTON -> {
                                if (activeMiniTiles.isEmpty()) {
                                    FilledIconButton(
                                        onClick = onTogglePlayPause,
                                        modifier = Modifier.minimumInteractiveComponentSize().size(42.dp),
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
                                } else {
                                    val hasPlayPause = activeMiniTiles.any { it.action == FeatureTileAction.TOGGLE_PLAY_PAUSE }
                                    activeMiniTiles.forEach { def ->
                                        if (def.action == FeatureTileAction.TOGGLE_PLAY_PAUSE) {
                                            FilledIconButton(
                                                onClick = onTogglePlayPause,
                                                modifier = Modifier.minimumInteractiveComponentSize().size(42.dp),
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
                                        } else {
                                            val runtime = uiState?.let { resolveFeatureTileRuntime(def, it) }
                                            val enabled = runtime?.enabled ?: true
                                            val highlighted = runtime?.highlighted ?: false
                                            val isFav = uiState != null && track.id in uiState.library.favoriteTrackIds
                                            IconButton(
                                                onClick = { onExecuteFeatureTile(def) },
                                                enabled = enabled,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = def.iconKey.toImageVector(
                                                        isPlaying = playback.isPlaying,
                                                        repeatMode = playback.repeatMode,
                                                        isFavorite = isFav
                                                    ),
                                                    contentDescription = def.title,
                                                    tint = when {
                                                        !enabled -> semanticColors.disabledState
                                                        highlighted -> semanticColors.selectedState
                                                        else -> semanticColors.secondaryIcon
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (!hasPlayPause) {
                                        FilledIconButton(
                                            onClick = onTogglePlayPause,
                                            modifier = Modifier.minimumInteractiveComponentSize().size(42.dp),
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
                                    }
                                }
                            }
                            UiComponentId.MINI_NEXT_BUTTON -> {
                                val enabled = playback.queue.isNotEmpty()
                                IconButton(
                                    onClick = onSkipNext,
                                    enabled = enabled,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.SkipNext,
                                        contentDescription = "Next track",
                                        tint = if (enabled) semanticColors.primaryIcon else semanticColors.disabledState,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }

                if (onVolumeChange != null && onToggleMute != null) {
                    RotaryVolumeKnob(
                        volume = playback.volume,
                        isMuted = playback.isMuted,
                        onVolumeChange = onVolumeChange,
                        onToggleMute = onToggleMute,
                        variant = VolumeKnobVariant.COMPACT
                    )
                }
            }
        }
    }
}
