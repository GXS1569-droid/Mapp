package com.auralis.audio.ui.screen

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowColorPalette
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.LaserShowState
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.PowerampSegmentedTabs
import com.auralis.audio.ui.design.AuralisCornerRadius
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisSectionHeader
import kotlin.math.roundToInt

private val LASER_CUSTOM_SWATCHES: List<Long> = listOf(
    0xFF00F5D4L,
    0xFFFF2A85L,
    0xFF7B2FFFL,
    0xFF00E5FFL,
    0xFF2BFF9CL,
    0xFFFF9E00L,
    0xFFFF2E4CL,
    0xFFFFD166L,
    0xFF56CCF2L,
    0xFFFFFFFFL
)

@Composable
fun LaserShowTelemetryBar(
    laserShowState: LaserShowState,
    modifier: Modifier = Modifier
) {
    val t = laserShowState.telemetry
    val s = laserShowState.settings
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LaserBandChip("BASS", t.bassLevel, Modifier.weight(1f))
            LaserBandChip("MID", t.midLevel, Modifier.weight(1f))
            LaserBandChip("TREB", t.trebleLevel, Modifier.weight(1f))
            LaserBandChip("BEAT", t.beatPulse, Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val sceneText = if (t.isTransitioning && t.outgoingScene != null) {
                "${t.outgoingScene.shortLabel} -> ${t.activeScene.shortLabel} (${(t.transitionProgress * 100f).roundToInt()}%)"
            } else {
                t.activeScene.displayName
            }
            Text(
                text = "$sceneText · ${s.beamStyle.shortLabel} · ${s.operatingMode.shortLabel}",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(
                text = "${t.activeBeamCount} beams${if (t.usesOffscreenGlow) " · HDR Glow" else ""}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun LaserShowHeaderSceneSelector(
    laserShowState: LaserShowState,
    onSetOperatingMode: (LaserShowOperatingMode) -> Unit,
    onSelectScene: (LaserShowSceneType) -> Unit,
    onSelectBeamStyle: (LaserShowBeamStyle) -> Unit,
    onTriggerNextScene: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = laserShowState.settings
    val t = laserShowState.telemetry

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                PowerampSegmentedTabs(
                    items = LaserShowOperatingMode.entries,
                    selectedItem = s.operatingMode,
                    labelFor = { it.shortLabel },
                    onSelect = onSetOperatingMode
                )
            }
            if (s.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) {
                OutlinedButton(
                    onClick = onTriggerNextScene,
                    shape = RoundedCornerShape(AuralisCornerRadius.sm)
                ) {
                    Icon(Icons.Outlined.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Evolve", maxLines = 1, softWrap = false)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LaserShowSceneType.entries.forEach { scene ->
                val isSelected = if (s.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) {
                    t.activeScene == scene
                } else {
                    s.selectedScene == scene
                }
                AuralisFilterPill(
                    label = scene.displayName,
                    selected = isSelected,
                    onClick = { onSelectScene(scene) }
                )
            }
        }

        PowerampSegmentedTabs(
            items = LaserShowBeamStyle.entries,
            selectedItem = s.beamStyle,
            labelFor = { it.shortLabel },
            onSelect = onSelectBeamStyle
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LaserShowWorkspaceSection(
    laserShowState: LaserShowState,
    controlMode: ControlMode,
    targetFps: Int,
    onUpdateTargetFps: (Int) -> Unit,
    onSetOperatingMode: (LaserShowOperatingMode) -> Unit,
    onSelectScene: (LaserShowSceneType) -> Unit,
    onTriggerNextScene: () -> Unit,
    onSelectBeamStyle: (LaserShowBeamStyle) -> Unit,
    onUpdateSettings: (LaserShowSettings) -> Unit,
    onResetSettings: () -> Unit,
    onApplyPreset: (LaserShowPreset) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onRenameCustomPreset: (String, String) -> Unit,
    onDuplicatePreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onClearPresetStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = laserShowState.settings
    val t = laserShowState.telemetry
    var showSaveDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<LaserShowPreset?>(null) }

    if (showSaveDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Laser Show Preset", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Saves all Visual Appearance, Animation, and Audio Reactivity Laser Show parameters cleanly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("Preset name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetName.isNotBlank()) {
                            onSaveCustomPreset(presetName)
                            showSaveDialog = false
                        }
                    },
                    enabled = presetName.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Laser Show Preset", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New preset name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onRenameCustomPreset(target.id, newName)
                            renameTarget = null
                        }
                    },
                    enabled = newName.isNotBlank()
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ============================================================
        // 1. OPERATING MODES, FOUR SCENES & BEAM STYLES
        // ============================================================
        PowerampHardwarePanel(contentPadding = 12.dp) {
            AuralisSectionHeader(
                title = "Laser Show Scenes & Beam Style",
                badgeText = if (s.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) "AUTO EVOLVE" else t.activeScene.shortLabel.uppercase()
            )
            Spacer(modifier = Modifier.height(10.dp))

            Text("Operating Mode", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    PowerampSegmentedTabs(
                        items = LaserShowOperatingMode.entries,
                        selectedItem = s.operatingMode,
                        labelFor = { it.displayName },
                        onSelect = onSetOperatingMode
                    )
                }
                if (s.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) {
                    OutlinedButton(onClick = onTriggerNextScene) {
                        Icon(Icons.Outlined.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Next")
                    }
                }
            }
            Text(
                text = s.operatingMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text("Scenes (4 Dedicated Engines)", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val scenes = LaserShowSceneType.entries
                for (rowIdx in 0 until 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (colIdx in 0 until 2) {
                            val scene = scenes[rowIdx * 2 + colIdx]
                            val isActive = t.activeScene == scene ||
                                (s.operatingMode == LaserShowOperatingMode.SELECTABLE_SCENES && s.selectedScene == scene)
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(AuralisCornerRadius.sm))
                                    .clickable { onSelectScene(scene) },
                                shape = RoundedCornerShape(AuralisCornerRadius.sm),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.background
                                },
                                border = BorderStroke(
                                    if (isActive) 1.5.dp else 1.dp,
                                    if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = scene.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isActive) {
                                            PowerampMetricBadge(text = "LIVE", highlighted = true)
                                        }
                                    }
                                    Text(
                                        text = scene.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Beam Style", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            PowerampSegmentedTabs(
                items = LaserShowBeamStyle.entries,
                selectedItem = s.beamStyle,
                labelFor = { it.displayName },
                onSelect = onSelectBeamStyle
            )
            Text(
                text = s.beamStyle.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // ============================================================
        // 2. DEDICATED LASER SHOW PRESETS
        // ============================================================
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AuralisSectionHeader(
                    title = "Laser Show Presets",
                    badgeText = "${laserShowState.presets.size}",
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { showSaveDialog = true },
                    shape = RoundedCornerShape(AuralisCornerRadius.sm)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save")
                }
            }

            laserShowState.presetStatusMessage?.takeIf { it.isNotBlank() }?.let { status ->
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .clickable { onClearPresetStatus() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Dismiss",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(laserShowState.presets, key = { it.id }) { preset ->
                    val isSelected = laserShowState.activePresetId == preset.id
                    Surface(
                        modifier = Modifier
                            .width(200.dp)
                            .clip(RoundedCornerShape(AuralisCornerRadius.sm))
                            .clickable { onApplyPreset(preset) },
                        shape = RoundedCornerShape(AuralisCornerRadius.sm),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.background
                        },
                        border = BorderStroke(
                            if (isSelected) 1.6.dp else 1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(preset.settings.effectivePrimaryArgb()),
                                                    Color(preset.settings.effectiveSecondaryArgb())
                                                )
                                            )
                                        )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${preset.settings.beamStyle.shortLabel} · ${if (preset.settings.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) "Auto" else preset.settings.selectedScene.shortLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onDuplicatePreset(preset.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.ContentCopy,
                                        contentDescription = "Duplicate preset",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (!preset.isBuiltIn) {
                                    IconButton(
                                        onClick = { renameTarget = preset },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = "Rename preset",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCustomPreset(preset.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete preset",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ============================================================
        // 3. SETTINGS PANEL — SECTION 1: VISUAL APPEARANCE
        // ============================================================
        PowerampHardwarePanel(contentPadding = 12.dp) {
            AuralisSectionHeader(
                title = "Visual Appearance",
                badgeText = s.colorPalette.displayName.uppercase()
            )
            Spacer(modifier = Modifier.height(10.dp))

            Text("Color Palette", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LaserShowColorPalette.entries.forEach { pal ->
                    AuralisFilterPill(
                        label = pal.displayName,
                        selected = s.colorPalette == pal,
                        onClick = { onUpdateSettings(s.copy(colorPalette = pal)) }
                    )
                }
            }

            if (s.colorPalette == LaserShowColorPalette.CUSTOM) {
                Spacer(modifier = Modifier.height(10.dp))
                LaserCustomColorRow(
                    label = "Primary Beam Color",
                    selectedArgb = s.customPrimaryArgb,
                    onSelect = { onUpdateSettings(s.copy(customPrimaryArgb = it)) }
                )
                LaserCustomColorRow(
                    label = "Secondary Beam Color",
                    selectedArgb = s.customSecondaryArgb,
                    onSelect = { onUpdateSettings(s.copy(customSecondaryArgb = it)) }
                )
                LaserCustomColorRow(
                    label = "Accent / Core Color",
                    selectedArgb = s.customAccentArgb,
                    onSelect = { onUpdateSettings(s.copy(customAccentArgb = it)) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            LaserSliderRow(
                label = "Brightness",
                valueText = "${(s.brightness * 100f).roundToInt()}%",
                value = s.brightness,
                range = LaserShowSettings.MIN_BRIGHTNESS..LaserShowSettings.MAX_BRIGHTNESS,
                onValueChange = { onUpdateSettings(s.copy(brightness = it)) }
            )
            LaserSliderRow(
                label = "Glow Intensity",
                valueText = "${(s.glowIntensity * 100f).roundToInt()}%",
                value = s.glowIntensity,
                range = LaserShowSettings.MIN_GLOW_INTENSITY..LaserShowSettings.MAX_GLOW_INTENSITY,
                onValueChange = { onUpdateSettings(s.copy(glowIntensity = it)) }
            )
            LaserSliderRow(
                label = "Beam Thickness",
                valueText = "${String.format("%.2f", s.beamThickness)}x",
                value = s.beamThickness,
                range = LaserShowSettings.MIN_BEAM_THICKNESS..LaserShowSettings.MAX_BEAM_THICKNESS,
                onValueChange = { onUpdateSettings(s.copy(beamThickness = it)) }
            )
            LaserSliderRow(
                label = "Background Darkness",
                valueText = "${(s.backgroundDarkness * 100f).roundToInt()}%",
                value = s.backgroundDarkness,
                range = LaserShowSettings.MIN_BG_DARKNESS..LaserShowSettings.MAX_BG_DARKNESS,
                onValueChange = { onUpdateSettings(s.copy(backgroundDarkness = it)) }
            )

            if (controlMode != ControlMode.BASIC) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                LaserSliderRow(
                    label = "Core Brightness",
                    valueText = "${(s.coreBrightness * 100f).roundToInt()}%",
                    value = s.coreBrightness,
                    range = LaserShowSettings.MIN_CORE_BRIGHTNESS..LaserShowSettings.MAX_CORE_BRIGHTNESS,
                    onValueChange = { onUpdateSettings(s.copy(coreBrightness = it)) }
                )
                LaserSliderRow(
                    label = "Glow Radius",
                    valueText = "${String.format("%.2f", s.glowRadius)}x",
                    value = s.glowRadius,
                    range = LaserShowSettings.MIN_GLOW_RADIUS..LaserShowSettings.MAX_GLOW_RADIUS,
                    onValueChange = { onUpdateSettings(s.copy(glowRadius = it)) }
                )
            }
        }

        // ============================================================
        // 4. SETTINGS PANEL — SECTION 2: ANIMATION
        // ============================================================
        PowerampHardwarePanel(contentPadding = 12.dp) {
            AuralisSectionHeader(
                title = "Animation & Geometry",
                badgeText = "${s.symmetry}-FOLD"
            )
            Spacer(modifier = Modifier.height(10.dp))

            LaserSliderRow(
                label = "Animation Speed",
                valueText = "${String.format("%.2f", s.animationSpeed)}x",
                value = s.animationSpeed,
                range = LaserShowSettings.MIN_ANIMATION_SPEED..LaserShowSettings.MAX_ANIMATION_SPEED,
                onValueChange = { onUpdateSettings(s.copy(animationSpeed = it)) }
            )
            LaserSliderRow(
                label = "Geometry Complexity",
                valueText = "${(s.geometryComplexity * 100f).roundToInt()}%",
                value = s.geometryComplexity,
                range = LaserShowSettings.MIN_COMPLEXITY..LaserShowSettings.MAX_COMPLEXITY,
                onValueChange = { onUpdateSettings(s.copy(geometryComplexity = it)) }
            )
            LaserSliderRow(
                label = "Symmetry Fold",
                valueText = "${s.symmetry}x",
                value = s.symmetry.toFloat(),
                range = LaserShowSettings.MIN_SYMMETRY.toFloat()..LaserShowSettings.MAX_SYMMETRY.toFloat(),
                onValueChange = { onUpdateSettings(s.copy(symmetry = it.roundToInt())) }
            )

            if (controlMode != ControlMode.BASIC) {
                LaserSliderRow(
                    label = "Transformation Intensity",
                    valueText = "${(s.transformationIntensity * 100f).roundToInt()}%",
                    value = s.transformationIntensity,
                    range = LaserShowSettings.MIN_TRANSFORMATION..LaserShowSettings.MAX_TRANSFORMATION,
                    onValueChange = { onUpdateSettings(s.copy(transformationIntensity = it)) }
                )
                LaserSliderRow(
                    label = "Movement Intensity",
                    valueText = "${(s.movementIntensity * 100f).roundToInt()}%",
                    value = s.movementIntensity,
                    range = LaserShowSettings.MIN_MOVEMENT..LaserShowSettings.MAX_MOVEMENT,
                    onValueChange = { onUpdateSettings(s.copy(movementIntensity = it)) }
                )
                LaserSliderRow(
                    label = "Scene Transition Speed",
                    valueText = "${String.format("%.2f", s.sceneTransitionSpeed)}x",
                    value = s.sceneTransitionSpeed,
                    range = LaserShowSettings.MIN_TRANSITION_SPEED..LaserShowSettings.MAX_TRANSITION_SPEED,
                    onValueChange = { onUpdateSettings(s.copy(sceneTransitionSpeed = it)) }
                )
            }

            if (controlMode == ControlMode.EXPERT || s.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Beat-Coordinated Auto Evolution", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Align scene morph transitions with musical beats",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = s.autoEvolutionBeatSync,
                        onCheckedChange = { onUpdateSettings(s.copy(autoEvolutionBeatSync = it)) }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LaserSliderRow(
                    label = "Auto-Evolution Scene Hold",
                    valueText = "${String.format("%.1f", s.autoEvolutionMinHoldSeconds)} s",
                    value = s.autoEvolutionMinHoldSeconds,
                    range = 4.0f..24.0f,
                    onValueChange = { onUpdateSettings(s.copy(autoEvolutionMinHoldSeconds = it)) }
                )
            }
        }

        // ============================================================
        // 5. SETTINGS PANEL — SECTION 3: AUDIO REACTIVITY
        // ============================================================
        PowerampHardwarePanel(contentPadding = 12.dp) {
            AuralisSectionHeader(
                title = "Audio Reactivity",
                badgeText = "${String.format("%.2f", s.overallSensitivity)}x"
            )
            Spacer(modifier = Modifier.height(10.dp))

            LaserSliderRow(
                label = "Overall Sensitivity",
                valueText = "${String.format("%.2f", s.overallSensitivity)}x",
                value = s.overallSensitivity,
                range = 0.1f..LaserShowSettings.MAX_BAND_SENSITIVITY,
                onValueChange = { onUpdateSettings(s.copy(overallSensitivity = it)) }
            )
            LaserSliderRow(
                label = "Bass Sensitivity",
                valueText = "${String.format("%.2f", s.bassSensitivity)}x",
                value = s.bassSensitivity,
                range = 0.0f..LaserShowSettings.MAX_BAND_SENSITIVITY,
                onValueChange = { onUpdateSettings(s.copy(bassSensitivity = it)) }
            )
            LaserSliderRow(
                label = "Mid Sensitivity",
                valueText = "${String.format("%.2f", s.midSensitivity)}x",
                value = s.midSensitivity,
                range = 0.0f..LaserShowSettings.MAX_BAND_SENSITIVITY,
                onValueChange = { onUpdateSettings(s.copy(midSensitivity = it)) }
            )
            LaserSliderRow(
                label = "Treble Sensitivity",
                valueText = "${String.format("%.2f", s.trebleSensitivity)}x",
                value = s.trebleSensitivity,
                range = 0.0f..LaserShowSettings.MAX_BAND_SENSITIVITY,
                onValueChange = { onUpdateSettings(s.copy(trebleSensitivity = it)) }
            )
            LaserSliderRow(
                label = "Beat Response",
                valueText = "${String.format("%.2f", s.beatResponse)}x",
                value = s.beatResponse,
                range = 0.0f..LaserShowSettings.MAX_BAND_SENSITIVITY,
                onValueChange = { onUpdateSettings(s.copy(beatResponse = it)) }
            )

            if (controlMode != ControlMode.BASIC) {
                LaserSliderRow(
                    label = "Reaction Smoothness",
                    valueText = "${(s.reactionSmoothness * 100f).roundToInt()}%",
                    value = s.reactionSmoothness,
                    range = 0.0f..1.0f,
                    onValueChange = { onUpdateSettings(s.copy(reactionSmoothness = it)) }
                )
            }

            if (controlMode == ControlMode.EXPERT) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                LaserSliderRow(
                    label = "Frame-Rate Limit",
                    valueText = "$targetFps FPS",
                    value = targetFps.toFloat(),
                    range = 30f..120f,
                    onValueChange = { onUpdateTargetFps(it.roundToInt()) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(onClick = onResetSettings) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset Laser Show")
                }
            }
        }
    }
}

@Composable
fun LaserShowFullScreenQuickControls(
    laserShowState: LaserShowState,
    onSetOperatingMode: (LaserShowOperatingMode) -> Unit,
    onSelectScene: (LaserShowSceneType) -> Unit,
    onSelectBeamStyle: (LaserShowBeamStyle) -> Unit,
    onUpdateSettings: (LaserShowSettings) -> Unit
) {
    val s = laserShowState.settings
    val t = laserShowState.telemetry

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AuralisFilterPill(
            label = "Auto Evolve",
            selected = s.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION,
            onClick = {
                val nextMode = if (s.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) {
                    LaserShowOperatingMode.SELECTABLE_SCENES
                } else {
                    LaserShowOperatingMode.AUTO_EVOLUTION
                }
                onSetOperatingMode(nextMode)
            }
        )
        LaserShowSceneType.entries.forEach { scene ->
            val selected = t.activeScene == scene ||
                (s.operatingMode == LaserShowOperatingMode.SELECTABLE_SCENES && s.selectedScene == scene)
            AuralisFilterPill(
                label = scene.shortLabel,
                selected = selected,
                onClick = { onSelectScene(scene) }
            )
        }
    }

    PowerampSegmentedTabs(
        items = LaserShowBeamStyle.entries,
        selectedItem = s.beamStyle,
        labelFor = { it.shortLabel },
        onSelect = onSelectBeamStyle
    )

    LaserSliderRow(
        label = "Brightness",
        valueText = "${(s.brightness * 100f).roundToInt()}%",
        value = s.brightness,
        range = LaserShowSettings.MIN_BRIGHTNESS..LaserShowSettings.MAX_BRIGHTNESS,
        onValueChange = { onUpdateSettings(s.copy(brightness = it)) },
        labelColor = Color.White
    )
    LaserSliderRow(
        label = "Glow Intensity",
        valueText = "${(s.glowIntensity * 100f).roundToInt()}%",
        value = s.glowIntensity,
        range = LaserShowSettings.MIN_GLOW_INTENSITY..LaserShowSettings.MAX_GLOW_INTENSITY,
        onValueChange = { onUpdateSettings(s.copy(glowIntensity = it)) },
        labelColor = Color.White
    )
    LaserSliderRow(
        label = "Overall Sensitivity",
        valueText = "${String.format("%.2f", s.overallSensitivity)}x",
        value = s.overallSensitivity,
        range = 0.1f..LaserShowSettings.MAX_BAND_SENSITIVITY,
        onValueChange = { onUpdateSettings(s.copy(overallSensitivity = it)) },
        labelColor = Color.White
    )
}

@Composable
fun LaserShowBrowserFeatureCard(
    isActiveMode: Boolean,
    laserShowState: LaserShowState,
    cardRadius: androidx.compose.ui.unit.Dp,
    onLaunchLaserShow: (LaserShowSceneType?) -> Unit,
    onLaunchFullscreen: (LaserShowSceneType?) -> Unit,
    onEnableAutoEvolution: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = laserShowState.settings
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .clickable { onLaunchLaserShow(null) },
        shape = RoundedCornerShape(cardRadius),
        color = Color(0xFF0A0F1A),
        border = BorderStroke(
            if (isActiveMode) 1.6.dp else 1.dp,
            if (isActiveMode) MaterialTheme.colorScheme.primary else Color(0xFF00F5D4).copy(alpha = 0.42f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF00F5D4), Color(0xFFFF2A85), Color(0xFF7B2FFF))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF05070B),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Laser Show",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            PowerampMetricBadge(
                                text = if (isActiveMode) "ACTIVE" else "GLES 3.0",
                                highlighted = isActiveMode
                            )
                        }
                        Text(
                            text = "4 real-time laser scenes · Sharp, Glow & Hybrid beams · Auto Evolution",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB3C2D6),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = { onLaunchFullscreen(null) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fullscreen,
                        contentDescription = "Launch Laser Show Fullscreen",
                        tint = Color.White
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AuralisFilterPill(
                    label = "Auto Evolve",
                    selected = isActiveMode && s.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION,
                    onClick = onEnableAutoEvolution
                )
                LaserShowSceneType.entries.forEach { scene ->
                    val sceneActive = isActiveMode &&
                        s.operatingMode == LaserShowOperatingMode.SELECTABLE_SCENES &&
                        s.selectedScene == scene
                    AuralisFilterPill(
                        label = scene.displayName,
                        selected = sceneActive,
                        onClick = { onLaunchLaserShow(scene) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(onClick = { onLaunchLaserShow(null) }) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isActiveMode) "Open Laser Show" else "Launch Laser Show")
                }
            }
        }
    }
}

@Composable
private fun LaserBandChip(
    label: String,
    level: Float,
    modifier: Modifier = Modifier
) {
    val norm = (level / 1.4f).coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = String.format("%.2f", level),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary
            )
        }
        LinearProgressIndicator(
            progress = { norm },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
        )
    }
}

@Composable
private fun LaserCustomColorRow(
    label: String,
    selectedArgb: Long,
    onSelect: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LASER_CUSTOM_SWATCHES.forEach { argb ->
                val active = (argb and 0x00FFFFFFL) == (selectedArgb and 0x00FFFFFFL)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (active) 2.5.dp else 1.dp,
                            color = if (active) Color.White else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(argb) }
                )
            }
        }
    }
}

@Composable
private fun LaserSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    labelColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = labelColor)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
