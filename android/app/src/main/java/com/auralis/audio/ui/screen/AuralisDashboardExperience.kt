package com.auralis.audio.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.artwork.ResolvedArtworkResult
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.formatTrackDurationMs
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.navigation.AuralisDestination
import com.auralis.audio.ui.viewmodel.AuralisUiState

@Composable
internal fun AuralisDashboardExperience(
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    activeArtwork: ResolvedArtworkResult?,
    onScanDeviceMusic: () -> Unit,
    onPickAudioFiles: () -> Unit,
    onPlayLibraryTracks: (List<AudioTrack>, Int) -> Unit,
    onShuffleAllTracks: (List<AudioTrack>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onNavigate: (AuralisDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val playback = uiState.playback
    val library = uiState.library
    val activeTrack = playback.currentTrack
    val semantic = LocalAuralisSemanticColors.current
    val (albumCount, artistCount) = remember(library.tracks) {
        library.tracks.map { it.album.trim().lowercase() }.filter { it.isNotBlank() }.distinct().size to
            library.tracks.map { it.artist.trim().lowercase() }.filter { it.isNotBlank() }.distinct().size
    }
    val (recentTracks, hasRecentPlaybackHistory) = remember(library.tracks, library.recentlyPlayedIds) {
        val byId = library.tracks.associateBy { it.id }
        val playedTracks = library.recentlyPlayedIds.mapNotNull(byId::get).take(8)
        if (playedTracks.isNotEmpty()) {
            playedTracks to true
        } else {
            library.tracks.sortedByDescending { it.dateAddedSec }.take(8) to false
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("AURALIS", style = MaterialTheme.typography.labelMedium, color = semantic.primaryAccent, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.8.sp)
                Text("Your sound,", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
                Text("beautifully organized.", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f), fontWeight = FontWeight.Light)
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                DashboardMetricCard(
                    value = library.tracks.size.toString(),
                    label = "TRACKS",
                    modifier = Modifier.weight(1f),
                    accent = semantic.primaryAccent
                )
                DashboardMetricCard(
                    value = albumCount.toString(),
                    label = "ALBUMS",
                    modifier = Modifier.weight(1f),
                    accent = semantic.secondaryAccent
                )
                DashboardMetricCard(
                    value = artistCount.toString(),
                    label = "ARTISTS",
                    modifier = Modifier.weight(1f),
                    accent = semantic.primaryAccent
                )
            }
        }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 10.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, Brush.linearGradient(listOf(semantic.primaryAccent.copy(alpha = 0.72f), semantic.secondaryAccent.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))))
            ) {
                Box(Modifier.background(Brush.linearGradient(listOf(semantic.primaryAccent.copy(alpha = 0.18f), semantic.secondaryAccent.copy(alpha = 0.08f), Color.Transparent))).padding(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("LISTENING SPACE", style = MaterialTheme.typography.labelSmall, color = semantic.primaryAccent, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                Text(if (activeTrack != null) "Continue listening" else "Ready when you are", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                if (activeTrack != null) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = semantic.primaryAccent.copy(alpha = 0.12f),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, semantic.primaryAccent.copy(alpha = 0.28f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(Modifier.size(6.dp).clip(CircleShape).background(if (playback.isPlaying) semantic.primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant))
                                            Text(if (playback.isPlaying) "PLAYING NOW" else "PAUSED", style = MaterialTheme.typography.labelSmall, color = if (playback.isPlaying) semantic.primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                                        }
                                    }
                                }
                            }
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(semantic.primaryAccent.copy(alpha = 0.20f), semantic.secondaryAccent.copy(alpha = 0.12f)))), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = semantic.primaryAccent)
                            }
                        }
                        if (activeTrack != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(116.dp)) {
                                    AlbumArtworkCover(activeTrack, activeArtwork, Modifier.fillMaxSize())
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(activeTrack.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(activeTrack.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(activeTrack.album, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledIconButton(onClick = onTogglePlayPause, colors = IconButtonDefaults.filledIconButtonColors(containerColor = semantic.buttonBackground, contentColor = semantic.buttonContent), modifier = Modifier.size(48.dp)) {
                                            Icon(if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = if (playback.isPlaying) "Pause" else "Play")
                                        }
                                        IconButton(onClick = onSkipNext, enabled = playback.queue.isNotEmpty()) {
                                            Icon(Icons.Outlined.SkipNext, contentDescription = "Next track", tint = MaterialTheme.colorScheme.onSurface)
                                        }
                                        Text("${formatTrackDurationMs(playback.positionMs)} / ${formatTrackDurationMs(activeTrack.durationMs)}", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                            val duration = activeTrack.durationMs.coerceAtLeast(1L)
                            val progress = (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                Box(Modifier.fillMaxWidth(progress).height(4.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(semantic.primaryAccent, semantic.secondaryAccent))))
                            }
                        } else {
                            Text("Add music from your device or choose audio files to build your library.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                androidx.compose.material3.Button(onClick = onScanDeviceMusic) { Icon(Icons.Outlined.FolderOpen, null); Spacer(Modifier.width(7.dp)); Text("Scan device") }
                                androidx.compose.material3.OutlinedButton(onClick = onPickAudioFiles) { Text("Choose files") }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Explore Auralis", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
                Text("${library.tracks.size} tracks", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DashboardActionTile("Library", "Your collection", Icons.Outlined.LibraryMusic, Modifier.weight(1f)) { onNavigate(AuralisDestination.SONGS) }
                DashboardActionTile("Equalizer", "Shape your sound", Icons.Outlined.Equalizer, Modifier.weight(1f)) { onNavigate(AuralisDestination.EQUALIZER) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DashboardActionTile("Effects", "Audio tools", Icons.Outlined.Tune, Modifier.weight(1f)) { onNavigate(AuralisDestination.EFFECTS) }
                DashboardActionTile("Visuals", "See your music", Icons.Outlined.AutoGraph, Modifier.weight(1f)) { onNavigate(AuralisDestination.VISUALIZER) }
            }
        }
        if (library.tracks.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (hasRecentPlaybackHistory) "Recently played" else "Recently added", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
                    Text("SEE ALL", style = MaterialTheme.typography.labelSmall, color = semantic.primaryAccent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onNavigate(AuralisDestination.SONGS) }.padding(6.dp))
                }
            }
            items(recentTracks, key = { it.id }) { track ->
                val art = rememberTrackArtwork(track, artworkManager, library.artworkRevision, 128)
                val isCurrentTrack = track.id == activeTrack?.id
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable {
                        val index = library.tracks.indexOfFirst { it.id == track.id }
                        if (index >= 0) onPlayLibraryTracks(library.tracks, index)
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = if (isCurrentTrack) semantic.primaryAccent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                semantic.primaryAccent.copy(alpha = if (isCurrentTrack) 0.58f else 0.24f),
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                                semantic.secondaryAccent.copy(alpha = if (isCurrentTrack) 0.36f else 0.18f)
                            )
                        )
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(Modifier.size(56.dp), shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            AlbumArtworkCover(track, art, Modifier.fillMaxSize())
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(track.title, style = MaterialTheme.typography.titleSmall, color = if (isCurrentTrack) semantic.primaryAccent else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (isCurrentTrack) Text("NOW", style = MaterialTheme.typography.labelSmall, color = semantic.primaryAccent, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp)
                            }
                            Text("${track.artist} · ${track.album}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(formatTrackDurationMs(track.durationMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Surface(Modifier.fillMaxWidth().clickable { onShuffleAllTracks(library.tracks) }, shape = RoundedCornerShape(18.dp), color = semantic.primaryAccent.copy(alpha = 0.12f), border = androidx.compose.foundation.BorderStroke(1.dp, semantic.primaryAccent.copy(alpha = 0.28f))) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Outlined.Shuffle, null, tint = semantic.primaryAccent)
                        Spacer(Modifier.width(9.dp))
                        Text("Shuffle all ${library.tracks.size} tracks", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardMetricCard(
    value: String,
    label: String,
    modifier: Modifier,
    accent: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.76f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DashboardActionTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.34f),
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.14f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f)
                )
            )
        )
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                        )
                    )
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
