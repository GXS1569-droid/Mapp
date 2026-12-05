package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationParameterId
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisTouchTarget
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualizationConfigAndPresetsSection(
    uiState: AuralisUiState,
    onUpdateConfig: (VisualizationConfig) -> Unit,
    onResetConfig: () -> Unit,
    onApplyVisualPreset: (VisualPreset) -> Unit,
    onSaveVisualPreset: (String) -> Unit,
    onDuplicateVisualPreset: (String) -> Unit,
    onRenameVisualPreset: (String, String) -> Unit,
    onDeleteVisualPreset: (String) -> Unit,
    onExportVisualPreset: (String, (String) -> Unit) -> Unit,
    onImportVisualPresetJson: (String) -> Unit,
    onClearPresetStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vis = uiState.visualizer
    val config = vis.activeConfig
    val supportedParams = remember(vis.supportedParameters) {
        VisualizationParameterId.entries.filter { it in vis.supportedParameters }
    }
    val presets = uiState.visualPresets
    val activePreset = presets.find { it.id == vis.activePresetId }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    var newPresetName by remember { mutableStateOf("") }
    var showAllPresets by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<VisualPreset?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<VisualPreset?>(null) }
    var exportedJsonPayload by remember { mutableStateOf<String?>(null) }
    var exportedPresetTitle by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var localFileError by remember { mutableStateOf<String?>(null) }

    val presetFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.size > 256 * 1024) {
                        error("Preset file exceeds 256 KB limit.")
                    }
                    bytes.toString(Charsets.UTF_8)
                } ?: error("Could not read selected file.")
            }.fold(
                onSuccess = { jsonText ->
                    onImportVisualPresetJson(jsonText)
                    showImportDialog = false
                    importJsonText = ""
                    localFileError = null
                },
                onFailure = { err ->
                    localFileError = err.message ?: "Failed reading preset file."
                }
            )
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Visual Preset") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank()) {
                            onRenameVisualPreset(target.id, renameText.trim())
                        }
                        renameTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Visual Preset") },
            text = { Text("Delete custom visual preset \"${target.name}\"? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteVisualPreset(target.id)
                        deleteTarget = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    exportedJsonPayload?.let { payload ->
        AlertDialog(
            onDismissRequest = { exportedJsonPayload = null },
            title = { Text("Export Visual Preset: $exportedPresetTitle") },
            text = {
                OutlinedTextField(
                    value = payload,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 10,
                    label = { Text("Auralis Visual Preset JSON") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(payload))
                        exportedJsonPayload = null
                    }
                ) { Text("Copy JSON") }
            },
            dismissButton = {
                TextButton(onClick = { exportedJsonPayload = null }) { Text("Close") }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = {
                showImportDialog = false
                localFileError = null
            },
            title = { Text("Import Visual Preset JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = importJsonText,
                        onValueChange = { importJsonText = it },
                        label = { Text("Paste Auralis Visual Preset JSON") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { presetFilePicker.launch(arrayOf("application/json", "text/*", "*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Load .json File")
                    }
                    localFileError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (importJsonText.isNotBlank()) {
                            onImportVisualPresetJson(importJsonText)
                            importJsonText = ""
                            localFileError = null
                            showImportDialog = false
                        }
                    }
                ) { Text("Import & Apply") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showImportDialog = false
                        localFileError = null
                    }
                ) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Color Palette & Custom Colors Card
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "COLOR PALETTE",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                PowerampMetricBadge(text = config.palette.displayName, highlighted = true)
            }
            Spacer(modifier = Modifier.height(8.dp))
            val uiConfig = LocalAuralisUiConfig.current
            val semanticColors = LocalAuralisSemanticColors.current
            val pillRadius = when (uiConfig.designSystem) {
                UiDesignSystem.MINIMAL_FUSION -> 4.dp
                UiDesignSystem.LIQUID_UI -> 22.dp
                else -> (uiConfig.componentStyle.cornerRadiusDp * 0.65f).coerceIn(8f, 18f).dp
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AuralisColorPalette.entries.forEach { pal ->
                    val primarySwatch = Color(
                        if (pal == AuralisColorPalette.CUSTOM) config.customPrimaryArgb else pal.primaryArgb
                    )
                    val secondarySwatch = Color(
                        if (pal == AuralisColorPalette.CUSTOM) config.customSecondaryArgb else pal.secondaryArgb
                    )
                    val selected = config.palette == pal
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = AuralisTouchTarget.compactChip)
                            .clip(RoundedCornerShape(pillRadius))
                            .clickable { onUpdateConfig(config.copy(palette = pal)) },
                        shape = RoundedCornerShape(pillRadius),
                        color = if (selected) {
                            semanticColors.selectedState.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.2.dp else uiConfig.componentStyle.borderWidthDp.coerceIn(0.6f, 1.2f).dp,
                            color = if (selected) semanticColors.selectedState.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(primarySwatch)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), CircleShape)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(secondarySwatch)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), CircleShape)
                                )
                            }
                            Text(
                                text = pal.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) semanticColors.selectedState else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (config.palette == AuralisColorPalette.CUSTOM) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomPaletteColorEditor(
                        title = "Primary Color",
                        argb = config.customPrimaryArgb,
                        onColorChanged = { newArgb -> onUpdateConfig(config.copy(customPrimaryArgb = newArgb)) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    CustomPaletteColorEditor(
                        title = "Secondary Color",
                        argb = config.customSecondaryArgb,
                        onColorChanged = { newArgb -> onUpdateConfig(config.copy(customSecondaryArgb = newArgb)) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    CustomPaletteColorEditor(
                        title = "Accent Highlight",
                        argb = config.customAccentArgb,
                        onColorChanged = { newArgb -> onUpdateConfig(config.copy(customAccentArgb = newArgb)) }
                    )
                }
            }
        }

        // 2. Dynamic Visualization Parameters Card
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VISUAL PARAMETERS",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vis.activeRenderTech.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = onResetConfig) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Defaults")
                }
            }

            if (vis.activeVisualizationDescription.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = vis.activeVisualizationDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (supportedParams.isEmpty() && vis.customParameterDefs.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "This visualization uses global engine sensitivity and brightness controls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                supportedParams.forEach { param ->
                    val currentValue = config.getParameter(param)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = param.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatParamValue(currentValue, param.unitSuffix),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = currentValue.coerceIn(param.min, param.max),
                            onValueChange = { nextVal ->
                                onUpdateConfig(config.withParameter(param, nextVal))
                            },
                            valueRange = param.min..param.max
                        )
                    }
                }
                vis.customParameterDefs.forEach { customDef ->
                    val currentValue = config.getExtraParameter(customDef.key, customDef.defaultValue)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = customDef.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatParamValue(currentValue, customDef.unitSuffix),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = currentValue.coerceIn(customDef.min, customDef.max),
                            onValueChange = { nextVal ->
                                onUpdateConfig(config.withExtraParameter(customDef.key, nextVal, customDef))
                            },
                            valueRange = customDef.min..customDef.max
                        )
                    }
                }
            }
        }

        // 3. Visual Presets Manager Card
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VISUAL PRESETS",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (vis.activePresetName != null) {
                            "Active: ${vis.activePresetName}"
                        } else {
                            "Custom unsaved configuration"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = { showImportDialog = true }) {
                    Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import")
                }
            }

            vis.presetStatusMessage?.takeIf { it.isNotBlank() }?.let { statusMsg ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = statusMsg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = onClearPresetStatus,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newPresetName,
                    onValueChange = { newPresetName = it },
                    label = { Text("Save Current Look As") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val trimmed = newPresetName.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveVisualPreset(trimmed)
                            newPresetName = ""
                        }
                    },
                    enabled = newPresetName.isNotBlank()
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            val matchingPresets = remember(presets, vis.activeVisualizationId) {
                presets.filter { it.visualizationId == vis.activeVisualizationId }
            }
            val shownPresets = if (showAllPresets || matchingPresets.isEmpty()) presets else matchingPresets

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showAllPresets || matchingPresets.isEmpty()) {
                        "All Presets (${presets.size})"
                    } else {
                        "Presets for ${vis.activeVisualizationName} (${matchingPresets.size})"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
                if (matchingPresets.isNotEmpty()) {
                    TextButton(onClick = { showAllPresets = !showAllPresets }) {
                        Text(if (showAllPresets) "Current Only" else "Show All (${presets.size})")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shownPresets.forEach { preset ->
                    AuralisFilterPill(
                        label = preset.name,
                        countBadge = if (preset.isBuiltIn) null else "CUSTOM",
                        selected = vis.activePresetId == preset.id,
                        onClick = { onApplyVisualPreset(preset) }
                    )
                }
            }

            activePreset?.let { selected ->
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = { onDuplicateVisualPreset(selected.id) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Duplicate")
                    }
                    OutlinedButton(
                        onClick = {
                            onExportVisualPreset(selected.id) { json ->
                                exportedPresetTitle = selected.name
                                exportedJsonPayload = json
                            }
                        }
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export JSON")
                    }
                    if (!selected.isBuiltIn) {
                        OutlinedButton(
                            onClick = {
                                renameTarget = selected
                                renameText = selected.name
                            }
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rename")
                        }
                        OutlinedButton(onClick = { deleteTarget = selected }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomPaletteColorEditor(
    title: String,
    argb: Long,
    onColorChanged: (Long) -> Unit
) {
    val rInt = ((argb shr 16) and 0xFFL).toInt()
    val gInt = ((argb shr 8) and 0xFFL).toInt()
    val bInt = (argb and 0xFFL).toInt()

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(argb or 0xFF000000L))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            )
        }
        PaletteRgbRow("R", rInt, Color(0xFFFF5252)) { nr ->
            onColorChanged(0xFF000000L or (nr.toLong() shl 16) or (gInt.toLong() shl 8) or bInt.toLong())
        }
        PaletteRgbRow("G", gInt, Color(0xFF4ADE80)) { ng ->
            onColorChanged(0xFF000000L or (rInt.toLong() shl 16) or (ng.toLong() shl 8) or bInt.toLong())
        }
        PaletteRgbRow("B", bInt, Color(0xFF38BDF8)) { nb ->
            onColorChanged(0xFF000000L or (rInt.toLong() shl 16) or (gInt.toLong() shl 8) or nb.toLong())
        }
    }
}

@Composable
private fun PaletteRgbRow(
    channel: String,
    value: Int,
    tint: Color,
    onChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$channel: $value",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            modifier = Modifier.width(60.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatParamValue(value: Float, suffix: String): String {
    val body = String.format("%.2f", value)
    return if (suffix.isNotEmpty()) "$body$suffix" else body
}
