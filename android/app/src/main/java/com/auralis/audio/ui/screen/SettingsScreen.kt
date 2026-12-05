package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.ControlModeSelector
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.PowerampSegmentedTabs
import com.auralis.audio.ui.design.AuralisSectionHeader
import com.auralis.audio.ui.design.AuralisSectionSlotWrapper
import com.auralis.audio.ui.design.LocalAuralisUiConfig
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
    onTogglePlayerInlineVisualizer: (Boolean) -> Unit,
    onSelectOutputRouting: (AudioOutputRouting) -> Unit,
    onUpdateVisualizerQuality: (VisualizerQuality) -> Unit,
    onUpdateVisualizerTargetFps: (Int) -> Unit,
    onScanDeviceMusic: () -> Unit,
    onPickAudioFiles: (List<Uri>) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenEffects: () -> Unit,
    onOpenVisualizer: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUiStudio: () -> Unit = {},
    onOpenCustomizeFeatures: () -> Unit = {},
    onSelectDesignSystem: (UiDesignSystem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val vis = uiState.visualizer
    val library = uiState.library
    val uiConfig = LocalAuralisUiConfig.current
    val settingsLayout = uiConfig.layoutFor(CustomizableScreenId.SETTINGS)
    val activeProfileName = uiState.uiProfiles.firstOrNull { it.id == uiState.activeUiProfileId }?.name
        ?: uiConfig.designSystem.displayName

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
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        settingsLayout.slots.forEach { slot ->
            AuralisSectionSlotWrapper(slot = slot) {
                when (slot.componentId) {
                    UiComponentId.SETTINGS_UI_STUDIO_BANNER -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingsCategoryHeader("INTERFACE & UI STUDIO")
                            PowerampHardwarePanel(contentPadding = 12.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "Auralis UI Studio",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Active: $activeProfileName (${uiConfig.designSystem.displayName})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    PowerampMetricBadge(
                                        text = uiConfig.designSystem.displayName.uppercase(),
                                        highlighted = true
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Design System Quick Switch",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    UiDesignSystem.entries.forEach { sys ->
                                        FilterChip(
                                            selected = uiConfig.designSystem == sys,
                                            onClick = { onSelectDesignSystem(sys) },
                                            label = { Text(sys.displayName, maxLines = 1) }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onOpenUiStudio,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Palette,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Launch Auralis UI Studio")
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                                SettingsNavigationRow(
                                    icon = Icons.Outlined.Tune,
                                    title = "Customize Features",
                                    subtitle = "Reorder, add, or remove Quick Settings-style shortcut tiles",
                                    onClick = onOpenCustomizeFeatures
                                )
                            }
                        }
                    }

                    UiComponentId.SETTINGS_AUDIO_DSP -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingsCategoryHeader("AUDIO ENGINE & DSP")
                            PowerampHardwarePanel(contentPadding = 12.dp) {
                                ControlModeSelector(
                                    selectedMode = settings.controlMode,
                                    onSelectMode = onSelectControlMode
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )

                                SettingsSwitchRow(
                                    title = "Gapless Playback",
                                    subtitle = "Zero-gap transitions across consecutive queue items",
                                    checked = settings.gaplessPlayback,
                                    onCheckedChange = onToggleGapless
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                                SettingsSwitchRow(
                                    title = "ReplayGain Normalization",
                                    subtitle = "Balances playback loudness using track ReplayGain tags",
                                    checked = settings.replayGainEnabled,
                                    onCheckedChange = onToggleReplayGain
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )

                                SettingsNavigationRow(
                                    icon = Icons.Outlined.Equalizer,
                                    title = "Audio Studio — Equalizer",
                                    subtitle = if (uiState.equalizer.enabled) "${uiState.equalizer.topology.displayName} active" else "Bypassed",
                                    badgeText = if (uiState.equalizer.enabled) "ON" else "OFF",
                                    highlighted = uiState.equalizer.enabled,
                                    onClick = onOpenEqualizer
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                )
                                SettingsNavigationRow(
                                    icon = Icons.Outlined.GraphicEq,
                                    title = "Audio Studio — Effects",
                                    subtitle = if (uiState.effects.effectsMasterEnabled) "Preamp, stereo, compressor, reverb & -0.15 dBFS limiter" else "Bypassed",
                                    badgeText = if (uiState.effects.effectsMasterEnabled) "ON" else "OFF",
                                    highlighted = uiState.effects.effectsMasterEnabled,
                                    onClick = onOpenEffects
                                )

                                if (settings.controlMode == ControlMode.EXPERT) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    )
                                    Text("Audio Output Routing", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "Media3 DefaultAudioSink routes PCM via Android AudioTrack. AAudio is reserved for future native output.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    PowerampSegmentedTabs(
                                        items = AudioOutputRouting.entries,
                                        selectedItem = settings.outputRouting,
                                        labelFor = { routing ->
                                            when (routing) {
                                                AudioOutputRouting.AUTO -> "Auto"
                                                AudioOutputRouting.AUDIO_TRACK -> "AudioTrack"
                                                AudioOutputRouting.AAUDIO -> "AAudio"
                                            }
                                        },
                                        onSelect = onSelectOutputRouting
                                    )
                                }
                            }
                        }
                    }

                    UiComponentId.SETTINGS_VISUALS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingsCategoryHeader("NOW PLAYING & VISUALS")
                            PowerampHardwarePanel(contentPadding = 12.dp) {
                                SettingsSwitchRow(
                                    title = "Inline OpenGL Visualizer in Player",
                                    subtitle = "Embeds live OpenGL ES 3.0 stage inside Now Playing instead of album cover",
                                    checked = settings.playerInlineVisualizer,
                                    onCheckedChange = onTogglePlayerInlineVisualizer
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                                SettingsSwitchRow(
                                    title = "Blurred Album Backdrop",
                                    subtitle = "Ambient cover backdrop behind Now Playing & screens when Album Art mode is active",
                                    checked = settings.blurredNowPlayingBackground,
                                    onCheckedChange = onToggleBlurredBackground
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                                SettingsSwitchRow(
                                    title = "Keep Screen On in Visualizer",
                                    subtitle = "Prevents display sleep while visual engine or oscilloscopes run",
                                    checked = settings.keepScreenOnVisualizer,
                                    onCheckedChange = onToggleKeepScreenOn
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )

                                Text("Render Quality & FFT Resolution", style = MaterialTheme.typography.bodyLarge)
                                Spacer(modifier = Modifier.height(6.dp))
                                PowerampSegmentedTabs(
                                    items = VisualizerQuality.entries,
                                    selectedItem = vis.quality,
                                    labelFor = { it.displayName },
                                    onSelect = onUpdateVisualizerQuality
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Target Frame Rate", style = MaterialTheme.typography.bodyLarge)
                                    PowerampMetricBadge(text = "${vis.targetFps} FPS", highlighted = true)
                                }
                                Slider(
                                    value = vis.targetFps.toFloat().coerceIn(30f, 120f),
                                    onValueChange = { onUpdateVisualizerTargetFps(it.roundToInt()) },
                                    valueRange = 30f..120f
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                )
                                SettingsNavigationRow(
                                    icon = Icons.Outlined.AutoGraph,
                                    title = "Visualizations & Oscilloscopes",
                                    subtitle = if (vis.visualizationMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                                        "Active: ${vis.activeVisualizationName}"
                                    } else {
                                        "Active: ${vis.visualizationMode.displayName}"
                                    },
                                    badgeText = if (vis.enabled) "LIVE" else "PAUSED",
                                    highlighted = vis.enabled,
                                    onClick = onOpenVisualizer
                                )
                            }
                        }
                    }

                    UiComponentId.SETTINGS_THEME_APPEARANCE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingsCategoryHeader("THEME & ACCENT")
                            PowerampHardwarePanel(contentPadding = 12.dp) {
                                Text("Theme Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.height(8.dp))
                                PowerampSegmentedTabs(
                                    items = ThemePreference.entries,
                                    selectedItem = settings.themePreference,
                                    labelFor = { pref ->
                                        when (pref) {
                                            ThemePreference.SYSTEM -> "System"
                                            ThemePreference.LIGHT -> "Light"
                                            ThemePreference.DARK -> "Obsidian Dark"
                                        }
                                    },
                                    onSelect = onSelectTheme
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )

                                SettingsSwitchRow(
                                    title = "Dynamic Album Art Accent",
                                    subtitle = if (uiConfig.colors.customColorsEnabled) {
                                        "Overridden by custom UI Studio palette (disable Custom Colors in UI Studio to follow covers)"
                                    } else {
                                        "Adapts design system highlights to the active album cover"
                                    },
                                    checked = settings.dynamicAccentEnabled,
                                    onCheckedChange = onToggleDynamicAccent
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (settings.dynamicAccentEnabled) "Default / Fallback Accent" else "Hardware Accent Color",
                                    style = MaterialTheme.typography.bodyMedium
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
                                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), CircleShape)
                                                )
                                            },
                                            label = { Text(preset.displayName, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    UiComponentId.SETTINGS_LIBRARY -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingsCategoryHeader("LIBRARY & INDEXING")
                            PowerampHardwarePanel(contentPadding = 12.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PowerampMetricBadge(text = "${library.tracks.size} TRACKS")
                                    PowerampMetricBadge(text = "${library.albums.size} ALBUMS")
                                    PowerampMetricBadge(text = "${library.genres.size} GENRES")
                                    PowerampMetricBadge(text = "${library.playlists.size} LISTS")
                                }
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
                        }
                    }

                    UiComponentId.SETTINGS_ABOUT -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingsCategoryHeader("SYSTEM")
                            PowerampHardwarePanel(contentPadding = 12.dp) {
                                SettingsNavigationRow(
                                    icon = Icons.Outlined.Info,
                                    title = "About Auralis",
                                    subtitle = "DSP specs, OpenGL ES 3.0 capabilities & library diagnostics",
                                    onClick = onOpenAbout
                                )
                            }
                        }
                    }

                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryHeader(title: String) {
    AuralisSectionHeader(
        title = title,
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
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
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
    onClick: () -> Unit,
    badgeText: String? = null,
    highlighted: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (badgeText != null) {
            PowerampMetricBadge(text = badgeText, highlighted = highlighted)
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
