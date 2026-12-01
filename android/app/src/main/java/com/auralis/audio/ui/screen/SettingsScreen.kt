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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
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
import com.auralis.audio.domain.model.AudioOutputRouting
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.ui.components.ControlModeSelector
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.viewmodel.AuralisUiState

@Composable
fun SettingsScreen(
    uiState: AuralisUiState,
    onSelectTheme: (ThemePreference) -> Unit,
    onSelectControlMode: (ControlMode) -> Unit,
    onToggleGapless: (Boolean) -> Unit,
    onToggleReplayGain: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleBlurredBackground: (Boolean) -> Unit,
    onSelectOutputRouting: (AudioOutputRouting) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Audio & Application Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        SectionSurfaceCard {
            Text("Appearance Theme", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemePreference.entries.forEachIndexed { index, pref ->
                    SegmentedButton(
                        selected = settings.themePreference == pref,
                        onClick = { onSelectTheme(pref) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = ThemePreference.entries.size
                        ),
                        label = {
                            Text(
                                text = when (pref) {
                                    ThemePreference.SYSTEM -> "System"
                                    ThemePreference.LIGHT -> "Light"
                                    ThemePreference.DARK -> "Dark"
                                },
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }

        SectionSurfaceCard {
            ControlModeSelector(
                selectedMode = settings.controlMode,
                onSelectMode = onSelectControlMode
            )
        }

        SectionSurfaceCard {
            Text("Playback & Output Preferences (DataStore)", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))

            SettingsSwitchRow(
                title = "Gapless Playback",
                subtitle = "Seamless track transitions via Media3 ExoPlayer",
                checked = settings.gaplessPlayback,
                onCheckedChange = onToggleGapless
            )
            Spacer(modifier = Modifier.height(10.dp))
            SettingsSwitchRow(
                title = "ReplayGain Normalization",
                subtitle = "Applies per-track ReplayGain gain without overriding user preamp",
                checked = settings.replayGainEnabled,
                onCheckedChange = onToggleReplayGain
            )
            Spacer(modifier = Modifier.height(10.dp))
            SettingsSwitchRow(
                title = "Blurred Now Playing Background",
                subtitle = "Uses soft-blurred album cover behind player controls",
                checked = settings.blurredNowPlayingBackground,
                onCheckedChange = onToggleBlurredBackground
            )
            Spacer(modifier = Modifier.height(10.dp))
            SettingsSwitchRow(
                title = "Keep Screen On in Visualizer",
                subtitle = "Prevents screen timeout during MilkDrop rendering",
                checked = settings.keepScreenOnVisualizer,
                onCheckedChange = onToggleKeepScreenOn
            )

            if (settings.controlMode == ControlMode.EXPERT) {
                Spacer(modifier = Modifier.height(14.dp))
                Text("Audio Output Routing (Expert)", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "Media3 DefaultAudioSink routes PCM via Android AudioTrack. AAudio is reserved for a future native Oboe sink.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AudioOutputRouting.entries.forEachIndexed { index, routing ->
                        SegmentedButton(
                            selected = settings.outputRouting == routing,
                            onClick = { onSelectOutputRouting(routing) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = AudioOutputRouting.entries.size
                            ),
                            label = {
                                Text(
                                    text = when (routing) {
                                        AudioOutputRouting.AUTO -> "Auto"
                                        AudioOutputRouting.AUDIO_TRACK -> "AudioTrack"
                                        AudioOutputRouting.AAUDIO -> "AAudio (Future)"
                                    },
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
        }

        SectionSurfaceCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0B0F14))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_auralis_logo),
                        contentDescription = "Auralis logo",
                        modifier = Modifier.size(42.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Precision Music Player & DSP Studio",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(12.dp))
            Text("Build & Architecture Info", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Package: com.auralis.audio · Min SDK 26 · Target SDK 36 · " +
                    "Tracks: ${uiState.library.tracks.size} · Playlists: ${uiState.library.playlists.size} · " +
                    "EQ/FX Presets: ${uiState.presets.size + uiState.effectPresets.size}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
