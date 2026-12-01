package com.auralis.audio.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.ControlModeSelector
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.navigation.AuralisDestination
import com.auralis.audio.ui.viewmodel.AuralisUiState

private data class ModuleOverviewRow(
    val title: String,
    val destination: AuralisDestination,
    val badge: String,
    val summary: String
)

@Composable
fun DashboardScreen(
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    onSelectControlMode: (ControlMode) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNavigate: (AuralisDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTrack = uiState.playback.currentTrack
    val resolvedArt = rememberTrackArtwork(
        track = activeTrack,
        artworkManager = artworkManager,
        artworkRevision = uiState.library.artworkRevision,
        maxDimensionPx = 240
    )

    val modules = listOf(
        ModuleOverviewRow(
            title = "Music Player & Library",
            destination = AuralisDestination.PLAYER,
            badge = if (uiState.library.tracks.isNotEmpty()) "${uiState.library.tracks.size} Tracks" else "Integrated",
            summary = "Media3 MediaSessionService, MediaStore & SAF library scanning, queue, playlists, favorites & album artwork finder."
        ),
        ModuleOverviewRow(
            title = "Graphic & Parametric Equalizer",
            destination = AuralisDestination.EQUALIZER,
            badge = if (uiState.equalizer.enabled) uiState.equalizer.topology.name else "Bypassed",
            summary = "10-band graphic & 12-band parametric 64-bit RBJ biquad PCM DSP (AuralisEqAudioProcessor) + Room presets."
        ),
        ModuleOverviewRow(
            title = "Audio Effects Engine",
            destination = AuralisDestination.EFFECTS,
            badge = if (uiState.effects.effectsMasterEnabled) "Active" else "Bypassed",
            summary = "Preamp, bass/treble shelves, M/S stereo, crossfeed, Peak/RMS compressor, Schroeder reverb & true-peak limiter."
        ),
        ModuleOverviewRow(
            title = "MilkDrop Visualization",
            destination = AuralisDestination.VISUALIZER,
            badge = if (uiState.visualizer.enabled) "${uiState.visualizer.measuredFps} FPS" else "Off",
            summary = "OpenGL ES 3.0 MilkDrop engine, .milk parser & EEL evaluator, SAF file/folder import, full-screen HUD & auto-switch."
        ),
        ModuleOverviewRow(
            title = "Settings & Audio Routing",
            destination = AuralisDestination.SETTINGS,
            badge = "${uiState.presets.size + uiState.effectPresets.size} Presets",
            summary = "DataStore preferences for Gapless Playback, ReplayGain, Blurred Artwork backdrop, themes & output routing."
        )
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Auralis Studio",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Unified Media3 Playback, Single-Decode 64-bit DSP & OpenGL ES 3.0 MilkDrop Engine",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (activeTrack != null) {
            SectionSurfaceCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(AuralisDestination.PLAYER) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AlbumArtworkCover(
                        track = activeTrack,
                        resolvedArtwork = resolvedArt,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Now Playing",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = activeTrack.title,
                            style = MaterialTheme.typography.titleMedium,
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
                        uiState.playback.errorMessage?.takeIf { it.isNotBlank() }?.let { errMsg ->
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    FilledIconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (uiState.playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (uiState.playback.isPlaying) "Pause" else "Play"
                        )
                    }
                }
            }
        }

        SectionSurfaceCard {
            ControlModeSelector(
                selectedMode = uiState.settings.controlMode,
                onSelectMode = onSelectControlMode
            )
        }

        SectionSurfaceCard {
            Text(
                text = "Audio & Visualization Modules",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))

            modules.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(item.destination) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = item.destination.icon,
                        contentDescription = item.title,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.badge,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (index < modules.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                }
            }
        }
    }
}
