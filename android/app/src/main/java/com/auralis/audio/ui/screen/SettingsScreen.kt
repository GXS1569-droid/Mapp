package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.AudioOutputRouting
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.ControlModeSelector
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: AuralisUiState,
    onSelectTheme: (ThemePreference) -> Unit,
    onToggleDynamicAccent: (Boolean) -> Unit,
    onSelectManualAccent: (AccentColorPreset) -> Unit,
    onSelectControlMode: (ControlMode) -> Unit,
    onToggleGapless: (Boolean) -> Unit,
    onToggleReplayGain: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleBlurredBackground: (Boolean) -> Unit,
    onSelectOutputRouting: (AudioOutputRouting) -> Unit,
    onUpdateVisualizerQuality: (VisualizerQuality) -> Unit,
    onUpdateVisualizerTargetFps: (Int) -> Unit,
    onUpdateVisualizerAutoSwitch: (Boolean, Int) -> Unit,
    onUpdateVisualizerTransitionDuration: (Float) -> Unit,
    onScanDeviceMusic: () -> Unit,
    onPickAudioFiles: (List<Uri>) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenEffects: () -> Unit,
    onOpenVisualizer: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val vis = uiState.visualizer
    val library = uiState.library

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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // PLAYBACK
        SettingsCategoryHeader("PLAYBACK")
        SectionSurfaceCard {
            SettingsSwitchRow(
                title = "Gapless Playback",
                subtitle = "Seamless track transitions across consecutive queue items",
                checked = settings.gaplessPlayback,
                onCheckedChange = onToggleGapless
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            )
            SettingsSwitchRow(
                title = "ReplayGain Normalization",
                subtitle = "Balances track loudness using embedded ReplayGain tags",
                checked = settings.replayGainEnabled,
                onCheckedChange = onToggleReplayGain
            )
        }

        // AUDIO
        SettingsCategoryHeader("AUDIO")
        SectionSurfaceCard {
            ControlModeSelector(
                selectedMode = settings.controlMode,
                onSelectMode = onSelectControlMode
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            )

            SettingsNavigationRow(
                icon = Icons.Outlined.Equalizer,
                title = "Equalizer",
                subtitle = if (uiState.equalizer.enabled) "${uiState.equalizer.topology.displayName} active" else "Bypassed",
                onClick = onOpenEqualizer
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
            )
            SettingsNavigationRow(
                icon = Icons.Outlined.GraphicEq,
                title = "Audio Effects",
                subtitle = if (uiState.effects.effectsMasterEnabled) "DSP chain active" else "Bypassed",
                onClick = onOpenEffects
            )

            if (settings.controlMode == ControlMode.EXPERT) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                )
                Text("Audio Output Routing", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Text(
                    text = "Media3 DefaultAudioSink routes PCM via Android AudioTrack. AAudio is reserved for a future native sink.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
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
                                        AudioOutputRouting.AAUDIO -> "AAudio"
                                    },
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
        }

        // VISUALIZATION
        SettingsCategoryHeader("VISUALIZATION")
        SectionSurfaceCard {
            SettingsSwitchRow(
                title = "Keep Screen On in Visualizer",
                subtitle = "Prevents screen timeout while MilkDrop renders",
                checked = settings.keepScreenOnVisualizer,
                onCheckedChange = onToggleKeepScreenOn
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            )

            Text("Render Quality", style = MaterialTheme.typography.bodyLarge)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VisualizerQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = vis.quality == quality,
                        onClick = { onUpdateVisualizerQuality(quality) },
                        label = { Text(quality.displayName) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Target Frame Rate", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "${vis.targetFps} FPS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = vis.targetFps.toFloat().coerceIn(30f, 120f),
                onValueChange = { onUpdateVisualizerTargetFps(it.roundToInt()) },
                valueRange = 30f..120f
            )

            SettingsSwitchRow(
                title = "Auto-Switch Presets",
                subtitle = "Cycles presets every ${vis.autoSwitchIntervalSec}s with ${String.format("%.1f", vis.transitionDurationSec)}s blend",
                checked = vis.autoSwitchEnabled,
                onCheckedChange = { onUpdateVisualizerAutoSwitch(it, vis.autoSwitchIntervalSec) }
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Preset Crossfade Duration", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "${String.format("%.1f", vis.transitionDurationSec)} s",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = vis.transitionDurationSec.coerceIn(0f, 8f),
                onValueChange = onUpdateVisualizerTransitionDuration,
                valueRange = 0f..8f
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
            )
            SettingsNavigationRow(
                icon = Icons.Outlined.AutoGraph,
                title = "Open Visualizer & Oscilloscopes",
                subtitle = "${vis.visualizationMode.shortLabel} · ${vis.availablePresets.size} MilkDrop presets",
                onClick = onOpenVisualizer
            )
        }

        // LIBRARY
        SettingsCategoryHeader("LIBRARY")
        SectionSurfaceCard {
            Text(
                text = "${library.tracks.size} Tracks · ${library.albums.size} Albums · ${library.artists.size} Artists · ${library.playlists.size} Playlists",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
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
                    },
                    enabled = !library.isScanning,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Device", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import SAF", maxLines = 1)
                }
            }
            library.lastScanMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // APPEARANCE
        SettingsCategoryHeader("APPEARANCE")
        SectionSurfaceCard {
            Text("Theme", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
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

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            )

            SettingsSwitchRow(
                title = "Dynamic Album Art Accent",
                subtitle = "Adapts accent highlights to the playing track's album cover",
                checked = settings.dynamicAccentEnabled,
                onCheckedChange = onToggleDynamicAccent
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (settings.dynamicAccentEnabled) {
                    "Fallback & Default Accent"
                } else {
                    "Manual Accent Color"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AccentColorPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = settings.manualAccentPreset == preset,
                        onClick = { onSelectManualAccent(preset) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.darkArgb))
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape)
                            )
                        },
                        label = { Text(preset.displayName, maxLines = 1) }
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            )

            SettingsSwitchRow(
                title = "Blurred Now Playing Background",
                subtitle = "Soft-blurred album cover backdrop behind player controls",
                checked = settings.blurredNowPlayingBackground,
                onCheckedChange = onToggleBlurredBackground
            )
        }

        SectionSurfaceCard {
            SettingsNavigationRow(
                icon = Icons.Outlined.Info,
                title = "About Auralis",
                subtitle = "App architecture, SDK details & library stats",
                onClick = onOpenAbout
            )
        }
    }
}

@Composable
private fun SettingsCategoryHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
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
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsNavigationRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
