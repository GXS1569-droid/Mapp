package com.auralis.audio.ui.features

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.viewmodel.AuralisUiState

/**
 * Shared compact horizontal feature shortcut strip used on Audio Studio,
 * Visualization, and Library destinations.
 */
@Composable
fun FeatureTileShortcutStrip(
    title: String,
    activeTiles: List<FeatureTileDefinition>,
    uiState: AuralisUiState,
    onExecuteTile: (FeatureTileDefinition) -> Unit,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 0.dp
) {
    val uiConfig = LocalAuralisUiConfig.current
    val corner = (uiConfig.componentStyle.cornerRadiusDp * 0.65f).coerceIn(6f, 16f).dp
    val surfaceAlpha = uiConfig.colors.surfaceAlpha
    val listState = rememberLazyListState()
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            TextButton(
                onClick = onCustomize,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.defaultMinSize(minHeight = 36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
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

        if (activeTiles.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .clip(RoundedCornerShape(corner))
                    .clickable(onClick = onCustomize),
                shape = RoundedCornerShape(corner),
                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha * 0.85f),
                border = BorderStroke(
                    1.dp,
                    if (uiConfig.designSystem == UiDesignSystem.MODERN_GLASS) {
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.16f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        )
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "No active shortcuts configured. Tap to customize.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Customize shortcuts",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(activeTiles, key = { it.id }) { def ->
                    val runtime = resolveFeatureTileRuntime(def, uiState)
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 42.dp)
                            .alpha(if (runtime.enabled) 1f else 0.5f)
                            .clip(RoundedCornerShape(corner))
                            .clickable(enabled = runtime.enabled) { onExecuteTile(def) },
                        shape = RoundedCornerShape(corner),
                        color = if (runtime.highlighted) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha)
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                if (uiConfig.designSystem == UiDesignSystem.MODERN_GLASS) {
                                    if (runtime.highlighted) {
                                        listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.86f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.58f)
                                        )
                                    } else {
                                        listOf(
                                            Color.White.copy(alpha = 0.16f),
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                        )
                                    }
                                } else {
                                    val fallback = if (runtime.highlighted) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                                    }
                                    listOf(fallback, fallback)
                                }
                            )
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = def.iconKey.toImageVector(
                                    isPlaying = uiState.playback.isPlaying,
                                    repeatMode = uiState.playback.repeatMode,
                                    isFavorite = uiState.playback.currentTrack?.id in uiState.library.favoriteTrackIds
                                ),
                                contentDescription = def.title,
                                tint = if (runtime.highlighted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = def.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (runtime.highlighted) FontWeight.Bold else FontWeight.Medium,
                                color = if (runtime.highlighted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            runtime.badgeText?.let { badge ->
                                PowerampMetricBadge(
                                    text = badge,
                                    highlighted = runtime.highlighted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
