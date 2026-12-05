package com.auralis.audio.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.audio.R
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.viewmodel.AuralisUiState

@Composable
fun AboutScreen(
    uiState: AuralisUiState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PowerampHardwarePanel(contentPadding = 16.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF050608))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_auralis_logo),
                        contentDescription = "Auralis logo",
                        modifier = Modifier.size(46.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PowerampMetricBadge(text = "64-BIT RBJ DSP", highlighted = true)
                    PowerampMetricBadge(text = "GLES 3.0")
                    PowerampMetricBadge(text = "MEDIA3")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Precision Music Player, 64-bit DSP & Native OpenGL ES 3.0 Visualizer",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text(
                text = "AUDIO & VISUALIZATION ARCHITECTURE",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            AboutInfoRow("Package ID", "com.auralis.audio")
            AboutDivider()
            AboutInfoRow("Android SDK Support", "API 26 – 36")
            AboutDivider()
            AboutInfoRow("Playback Pipeline", "Media3 ExoPlayer + MediaSession")
            AboutDivider()
            AboutInfoRow("Equalizer Engine", "10-Band Graphic & 12-Band Parametric 64-bit RBJ Biquad")
            AboutDivider()
            AboutInfoRow("Effects Stage", "Preamp, Tone Shelves, M/S Stereo, Crossfeed, Compressor, Reverb, -0.15 dBFS Limiter")
            AboutDivider()
            AboutInfoRow("Visualizer Engine", "Native Auralis OpenGL ES 3.0 Engine (300 Visuals) & Dual-Mode Oscilloscopes")
        }

        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text(
                text = "CURRENT LIBRARY & PRESET BANK",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            AboutInfoRow("Indexed Tracks", "${uiState.library.tracks.size}")
            AboutDivider()
            AboutInfoRow("Albums / Artists / Genres", "${uiState.library.albums.size} / ${uiState.library.artists.size} / ${uiState.library.genres.size}")
            AboutDivider()
            AboutInfoRow("Playlists", "${uiState.library.playlists.size}")
            AboutDivider()
            AboutInfoRow("EQ, Effect & Visual Presets", "${uiState.presets.size + uiState.effectPresets.size + uiState.visualPresets.size}")
            AboutDivider()
            AboutInfoRow(
                "Active Visualizer",
                if (uiState.visualizer.visualizationMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                    "${uiState.visualizer.activeVisualizationName} (Cat ${uiState.visualizer.activeVisualizationCategory.code})"
                } else {
                    uiState.visualizer.visualizationMode.displayName
                }
            )
        }
    }
}

@Composable
private fun AboutInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun AboutDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
}
