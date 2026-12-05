package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.auralis.audio.ui.components.UniversalVisualizationDelayControl
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisSectionHeader
import com.auralis.audio.ui.design.AuralisSectionSlotWrapper
import com.auralis.audio.ui.design.AuralisSpacing
import com.auralis.audio.ui.design.AuralisTouchTarget
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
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
    onUpdateVisualizerDelayMs: (Int) -> Unit = {},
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
    val totalActiveTiles = uiState.featureCustomization.configs.values.sumOf { it.size }
    val totalPresets = uiState.presets.size + uiState.effectPresets.size + uiState.visualPresets.size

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
        Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f),
                MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
            ))),
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 19.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("PERSONALIZE YOUR EXPERIENCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
                Text("Settings", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Text("Tune the look, sound, library and visual experience of Auralis.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsHeroChip(label = uiConfig.designSystem.displayName)
                    SettingsHeroChip(label = "$totalPresets presets")
                    SettingsHeroChip(label = "$totalActiveTiles shortcuts")
                    SettingsHeroChip(label = if (uiState.equalizer.enabled) "EQ active" else "EQ bypassed")
                    SettingsHeroChip(label = if (uiState.effects.effectsMasterEnabled) "Effects active" else "Effects bypassed")
                }
            }
        }
        settingsLayout.slots.forEach { slot ->
            AuralisSectionSlotWrapper(slot = slot) {
                when (slot.componentId) {
                    UiComponentId.SETTINGS_UI_STUDIO_BANNER -> {
                        Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.sm)) {
                            AuralisSectionHeader(
                                title = "Appearance & UI Studio",
                                subtitle = "Design systems, layouts, and shortcut tiles",
                                leadingIcon = Icons.Outlined.Palette,
                                badgeText = uiConfig.designSystem.displayName.uppercase(),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            PowerampHardwarePanel(contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp)
                                    ) {
                                        Text(
                                            text = "Active Profile: $activeProfileName",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${uiState.uiProfiles.size} saved profiles · ${uiConfig.designSystem.displayName} surface architecture",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    PowerampMetricBadge(
                                        text = if (uiConfig.colors.customColorsEnabled) "CUSTOM" else "PRESET",
                                        highlighted = true
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Design System Quick Switch",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    UiDesignSystem.entries.forEach { sys ->
                                        AuralisFilterPill(
                                            label = sys.displayName,
                                            selected = uiConfig.designSystem == sys,
                                            onClick = { onSelectDesignSystem(sys) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onOpenUiStudio,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = AuralisTouchTarget.min),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Palette,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Open Auralis UI Studio",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                                SettingsNavigationRow(
                                    icon = Icons.Outlined.Tune,
                                    title = "Customize Feature Tiles",
                                    subtitle = "Reorder, add, or remove Quick Settings-style shortcut tiles",
                                    badgeText = "$totalActiveTiles ACTIVE",
                                    highlighted = true,
                                    onClick = onOpenCustomizeFeatures
                                )
                            }
                        }
                    }

                    UiComponentId.SETTINGS_AUDIO_DSP -> {
                        val dspActive = uiState.equalizer.enabled || uiState.effects.effectsMasterEnabled
                        Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.sm)) {
                            AuralisSectionHeader(
                                title = "Audio Engine & DSP",
                                subtitle = "64-bit RBJ signal chain, gapless queue & gain",
                                leadingIcon = Icons.Outlined.Equalizer,
                                badgeText = if (dspActive) "DSP ACTIVE" else "BYPASSED",
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            PowerampHardwarePanel(contentPadding = 14.dp) {
                                ControlModeSelector(
                                    selectedMode = settings.controlMode,
                                    onSelectMode = onSelectControlMode
                                )

                                SettingsDivider()

                                SettingsSwitchRow(
                                    title = "Gapless Playback",
                                    subtitle = "Zero-gap transitions across consecutive queue tracks",
                                    checked = settings.gaplessPlayback,
                                    onCheckedChange = onToggleGapless
                                )

                                SettingsDivider()

                                SettingsSwitchRow(
                                    title = "ReplayGain Normalization",
                                    subtitle = "Balances playback loudness using embedded ReplayGain tags",
                                    checked = settings.replayGainEnabled,
                                    onCheckedChange = onToggleReplayGain
                                )

                                SettingsDivider()

                                SettingsNavigationRow(
                                    icon = Icons.Outlined.Equalizer,
                                    title = "Audio Studio — Equalizer",
                                    subtitle = if (uiState.equalizer.enabled) {
                                        "${uiState.equalizer.topology.displayName} active · ${uiState.presets.size} presets"
                                    } else {
                                        "Bypassed · ${uiState.presets.size} presets available"
                                    },
                                    badgeText = if (uiState.equalizer.enabled) "ON" else "OFF",
                                    highlighted = uiState.equalizer.enabled,
                                    onClick = onOpenEqualizer
                                )

                                SettingsDivider(verticalPadding = 8.dp)

                                SettingsNavigationRow(
                                    icon = Icons.Outlined.GraphicEq,
                                    title = "Audio Studio — Effects",
                                    subtitle = if (uiState.effects.effectsMasterEnabled) {
                                        "Preamp, stereo, compressor, reverb & -0.15 dBFS limiter"
                                    } else {
                                        "Bypassed · ${uiState.effectPresets.size} FX presets available"
                                    },
                                    badgeText = if (uiState.effects.effectsMasterEnabled) "ON" else "OFF",
                                    highlighted = uiState.effects.effectsMasterEnabled,
                                    onClick = onOpenEffects
                                )

                                if (settings.controlMode == ControlMode.EXPERT) {
                                    SettingsDivider()
                                    Text(
                                        text = "Audio Output Routing",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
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
                        Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.sm)) {
                            AuralisSectionHeader(
                                title = "Visualizer & Now Playing",
                                subtitle = "OpenGL ES 3.0 stage, inline visuals & frame rate",
                                leadingIcon = Icons.Outlined.AutoGraph,
                                badgeText = "${vis.targetFps} FPS",
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            PowerampHardwarePanel(contentPadding = 14.dp) {
                                SettingsSwitchRow(
                                    title = "Inline OpenGL Visualizer in Player",
                                    subtitle = "Embeds live OpenGL ES 3.0 stage inside Now Playing instead of album cover",
                                    checked = settings.playerInlineVisualizer,
                                    onCheckedChange = onTogglePlayerInlineVisualizer
                                )

                                SettingsDivider()

                                SettingsSwitchRow(
                                    title = "Blurred Album Backdrop",
                                    subtitle = "Ambient cover backdrop behind Now Playing & screens when Album Art mode is active",
                                    checked = settings.blurredNowPlayingBackground,
                                    onCheckedChange = onToggleBlurredBackground
                                )

                                SettingsDivider()

                                SettingsSwitchRow(
                                    title = "Keep Screen On in Visualizer",
                                    subtitle = "Prevents display sleep while visual engine or oscilloscopes run",
                                    checked = settings.keepScreenOnVisualizer,
                                    onCheckedChange = onToggleKeepScreenOn
                                )

                                SettingsDivider()

                                Text(
                                    text = "Render Quality & FFT Resolution",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                PowerampSegmentedTabs(
                                    items = VisualizerQuality.entries,
                                    selectedItem = vis.quality,
                                    labelFor = { it.displayName },
                                    onSelect = onUpdateVisualizerQuality
                                )

                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Target Frame Rate",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    PowerampMetricBadge(text = "${vis.targetFps} FPS", highlighted = true)
                                }
                                Slider(
                                    value = vis.targetFps.toFloat().coerceIn(30f, 120f),
                                    onValueChange = { onUpdateVisualizerTargetFps(it.roundToInt()) },
                                    valueRange = 30f..120f
                                )

                                SettingsDivider(verticalPadding = 8.dp)

                                UniversalVisualizationDelayControl(
                                    delayMs = vis.visualizationDelayMs,
                                    onDelayChange = onUpdateVisualizerDelayMs
                                )

                                SettingsDivider(verticalPadding = 8.dp)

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
                        Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.sm)) {
                            AuralisSectionHeader(
                                title = "Theme & Accent",
                                subtitle = "Choose your appearance and artwork-driven accent colors",
                                leadingIcon = Icons.Outlined.DarkMode,
                                badgeText = if (settings.dynamicAccentEnabled) {
                                    "DYNAMIC"
                                } else {
                                    settings.manualAccentPreset.displayName.uppercase()
                                },
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            PowerampHardwarePanel(contentPadding = 14.dp) {
                                Text(
                                    text = "Theme Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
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

                                SettingsDivider()

                                SettingsSwitchRow(
                                    title = "Dynamic Album Art Accent",
                                    subtitle = if (uiConfig.colors.customColorsEnabled) {
                                        "Overridden by custom UI Studio palette (disable Custom Colors in UI Studio to follow covers)"
                                    } else {
                                        "Adapts accent highlights automatically from active album artwork"
                                    },
                                    checked = settings.dynamicAccentEnabled,
                                    onCheckedChange = onToggleDynamicAccent
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (settings.dynamicAccentEnabled) {
                                        "Fallback Accent Color"
                                    } else {
                                        "Manual Accent Color"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AccentColorPreset.entries.forEach { preset ->
                                        AccentSwatchPill(
                                            preset = preset,
                                            selected = settings.manualAccentPreset == preset,
                                            onClick = { onSelectManualAccent(preset) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                    border = BorderStroke(
                                        1.dp,
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.58f),
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.36f)
                                            )
                                        )
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "LIVE ACCENT PREVIEW",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = when {
                                                    uiConfig.colors.customColorsEnabled -> "Using the custom UI Studio palette"
                                                    settings.dynamicAccentEnabled -> "Following the active album artwork"
                                                    else -> "Using ${settings.manualAccentPreset.displayName}"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(width = 62.dp, height = 34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(
                                                            MaterialTheme.colorScheme.primary,
                                                            MaterialTheme.colorScheme.secondary
                                                        )
                                                    )
                                                )
                                                .border(
                                                    1.dp,
                                                    Color.White.copy(alpha = 0.28f),
                                                    RoundedCornerShape(10.dp)
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    UiComponentId.SETTINGS_LIBRARY -> {
                        Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.sm)) {
                            AuralisSectionHeader(
                                title = "Library & Storage",
                                subtitle = "Device MediaStore indexing, SAF tracks & local banks",
                                leadingIcon = Icons.Outlined.LibraryMusic,
                                badgeText = "${library.tracks.size} TRACKS",
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            PowerampHardwarePanel(contentPadding = 14.dp) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PowerampMetricBadge(text = "${library.tracks.size} TRACKS", highlighted = library.tracks.isNotEmpty())
                                    PowerampMetricBadge(text = "${library.albums.size} ALBUMS")
                                    PowerampMetricBadge(text = "${library.artists.size} ARTISTS")
                                    PowerampMetricBadge(text = "${library.genres.size} GENRES")
                                    PowerampMetricBadge(text = "${library.playlists.size} LISTS")
                                    PowerampMetricBadge(text = "${library.favoriteTrackIds.size} FAVS")
                                    PowerampMetricBadge(text = "$totalPresets PRESETS")
                                }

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
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = AuralisTouchTarget.min),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (library.isScanning) "Scanning..." else "Scan Device",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = AuralisTouchTarget.min),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Import SAF",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                library.lastScanMessage?.let { msg ->
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f))
                                    ) {
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }

                                SettingsDivider()

                                Text(
                                    text = "Artwork & Offline Persistence",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Assigned song & album covers, Room presets, and UI Studio profiles persist locally on-device with a 16 MiB RAM cache and 64 MiB embedded art cache.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    UiComponentId.SETTINGS_ABOUT -> {
                        Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.sm)) {
                            AuralisSectionHeader(
                                title = "About & Diagnostics",
                                subtitle = "Architecture details, version & system overview",
                                leadingIcon = Icons.Outlined.Info,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            PowerampHardwarePanel(contentPadding = 14.dp) {
                                SettingsNavigationRow(
                                    icon = Icons.Outlined.Info,
                                    title = "About Auralis",
                                    subtitle = "DSP specs, OpenGL ES 3.0 capabilities & library diagnostics",
                                    badgeText = "v0.1.0",
                                    highlighted = true,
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
private fun AccentSwatchPill(
    preset: AccentColorPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val semanticColors = LocalAuralisSemanticColors.current
    val uiConfig = LocalAuralisUiConfig.current
    val radius = when (uiConfig.designSystem) {
        UiDesignSystem.MINIMAL_FUSION -> 4.dp
        UiDesignSystem.LIQUID_UI -> 22.dp
        else -> (uiConfig.componentStyle.cornerRadiusDp * 0.65f).coerceIn(8f, 18f).dp
    }
    val swatchColor = Color(preset.darkArgb)
    val targetBg = if (selected) {
        semanticColors.selectedState.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha)
    }
    val targetBorder = if (selected) {
        semanticColors.selectedState.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    val bg by animateColorAsState(targetBg, tween(180), label = "swatch_bg")
    val border by animateColorAsState(targetBorder, tween(180), label = "swatch_border")

    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = AuralisTouchTarget.compactChip)
            .clip(RoundedCornerShape(radius))
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(radius),
        color = bg,
        border = BorderStroke(if (selected) 1.3.dp else 0.9.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color(0xFF04070A),
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
            Text(
                text = preset.displayName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) semanticColors.selectedState else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsDivider(verticalPadding: androidx.compose.ui.unit.Dp = 10.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = verticalPadding),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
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
            .defaultMinSize(minHeight = AuralisTouchTarget.min)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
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
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    badgeText: String? = null,
    highlighted: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AuralisTouchTarget.min)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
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


@Composable
private fun SettingsHeroChip(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}
