package com.auralis.audio.ui.features

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.FeatureTileDefinition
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
    modifier: Modifier = Modifier
) {
    val uiConfig = LocalAuralisUiConfig.current
    val corner = (uiConfig.componentStyle.cornerRadiusDp * 0.65f).coerceIn(6f, 16f).dp
    val surfaceAlpha = uiConfig.colors.surfaceAlpha

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onCustomize,
                modifier = Modifier.defaultMinSize(minHeight = 36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.size(4.dp))
                Text("Customize", style = MaterialTheme.typography.labelMedium)
            }
        }

        if (activeTiles.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(corner))
                    .clickable(onClick = onCustomize),
                shape = RoundedCornerShape(corner),
                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha * 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "No active shortcuts configured. Tap to customize.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                activeTiles.forEach { def ->
                    val runtime = resolveFeatureTileRuntime(def, uiState)
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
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
                            color = if (runtime.highlighted) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                            }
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
