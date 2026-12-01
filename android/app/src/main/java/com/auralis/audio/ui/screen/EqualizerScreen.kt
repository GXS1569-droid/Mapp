package com.auralis.audio.ui.screen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ModuleStatus
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.ui.components.ControlModeSelector
import com.auralis.audio.ui.components.FoundationNoticeBanner
import com.auralis.audio.ui.components.InteractiveEqFrequencyGraph
import com.auralis.audio.ui.components.RotaryKnob
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    uiState: AuralisUiState,
    onSelectControlMode: (ControlMode) -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectTopology: (EqualizerTopology) -> Unit,
    onChangePreamp: (Float) -> Unit,
    onChangeBass: (Float) -> Unit,
    onChangeTreble: (Float) -> Unit,
    onChangeGainRange: (Float) -> Unit,
    onToggleStereoLink: (Boolean) -> Unit,
    onSelectParametricBand: (String) -> Unit,
    onAddParametricBand: () -> Unit,
    onRemoveParametricBand: (String) -> Unit,
    onChangeGraphicBand: (Int, Float) -> Unit,
    onToggleGraphicBand: (Int, Boolean) -> Unit,
    onUpdateParametricBand: (
        bandId: String,
        enabled: Boolean?,
        frequencyHz: Float?,
        gainDb: Float?,
        qFactor: Float?,
        filterType: ParametricFilterType?,
        channel: EqChannelAssignment?
    ) -> Unit,
    onResetEqualizer: () -> Unit,
    onApplyPreset: (AudioPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    onUpdatePreset: (String) -> Unit,
    onRenamePreset: (String, String) -> Unit,
    onDuplicatePreset: (String) -> Unit,
    onExportPreset: (String, (String) -> Unit) -> Unit,
    onImportPresetJson: (String) -> Unit,
    onClearTransferStatus: () -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val eq = uiState.equalizer
    val mode = uiState.settings.controlMode
    val activePreset = uiState.presets.find { it.id == eq.activePresetId }
    val clipboardManager = LocalClipboardManager.current

    var newPresetName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<AudioPreset?>(null) }
    var renameText by remember { mutableStateOf("") }
    var exportedJsonPayload by remember { mutableStateOf<String?>(null) }
    var exportedPresetTitle by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Preset") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Preset Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank()) {
                            onRenamePreset(target.id, renameText)
                        }
                        renameTarget = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    exportedJsonPayload?.let { payload ->
        AlertDialog(
            onDismissRequest = { exportedJsonPayload = null },
            title = { Text("Export Preset: $exportedPresetTitle") },
            text = {
                OutlinedTextField(
                    value = payload,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 8,
                    label = { Text("Auralis Preset JSON") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(payload))
                        exportedJsonPayload = null
                    }
                ) {
                    Text("Copy JSON")
                }
            },
            dismissButton = {
                TextButton(onClick = { exportedJsonPayload = null }) {
                    Text("Close")
                }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import EQ Preset JSON") },
            text = {
                OutlinedTextField(
                    value = importJsonInput,
                    onValueChange = { importJsonInput = it },
                    label = { Text("Paste exported JSON payload") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (importJsonInput.isNotBlank()) {
                            onImportPresetJson(importJsonInput)
                            importJsonInput = ""
                            showImportDialog = false
                        }
                    }
                ) {
                    Text("Import & Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FoundationNoticeBanner(
            moduleTitle = "Auralis EQ DSP Pipeline",
            status = if (eq.isDspEngineActive) ModuleStatus.FOUNDATION_READY else ModuleStatus.INTERFACE_DEFINED,
            detail = if (eq.isDspEngineActive) {
                "64-bit RBJ biquad Media3 AudioProcessor is active in the playback render chain."
            } else {
                "64-bit RBJ biquad EQ processor is ready; awaiting Media3 playback session attachment."
            }
        )

        SectionSurfaceCard {
            ControlModeSelector(
                selectedMode = mode,
                onSelectMode = onSelectControlMode
            )
        }

        // Master Equalizer + Topology Switcher + Interactive Frequency Response Graph
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Equalizer",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Active Preset: ${activePreset?.name ?: "Custom / Modified"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = eq.enabled,
                    onCheckedChange = onToggleEqualizer
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Separate Graphic EQ and Parametric EQ modes within the same EQ system
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                EqualizerTopology.entries.forEachIndexed { index, topology ->
                    SegmentedButton(
                        selected = eq.topology == topology,
                        onClick = { onSelectTopology(topology) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = EqualizerTopology.entries.size
                        ),
                        label = { Text(topology.displayName, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            InteractiveEqFrequencyGraph(
                equalizerState = eq,
                onSelectParametricBand = onSelectParametricBand,
                onMoveParametricBand = { bandId, freq, gain ->
                    onUpdateParametricBand(bandId, null, freq, gain, null, null, null)
                }
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "20 Hz · 100 Hz · 1 kHz · 10 kHz · 20 kHz",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "±${eq.gainRangeDb.roundToInt()} dB",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Global Equalization Rotary Controls (Preamp, Bass, Treble) & Gain Range
        SectionSurfaceCard {
            Text(
                text = "Global Tone & Output",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                if (mode != ControlMode.BASIC) {
                    RotaryKnob(
                        label = "Preamp",
                        value = eq.preampDb,
                        valueRange = -12f..12f,
                        defaultValue = 0f,
                        formattedValue = "${formatDb(eq.preampDb)} dB",
                        onValueChange = onChangePreamp
                    )
                }
                RotaryKnob(
                    label = "Bass",
                    value = eq.bassDb,
                    valueRange = -12f..12f,
                    defaultValue = 0f,
                    formattedValue = "${formatDb(eq.bassDb)} dB",
                    onValueChange = onChangeBass
                )
                RotaryKnob(
                    label = "Treble",
                    value = eq.trebleDb,
                    valueRange = -12f..12f,
                    defaultValue = 0f,
                    formattedValue = "${formatDb(eq.trebleDb)} dB",
                    onValueChange = onChangeTreble
                )
            }

            if (mode != ControlMode.BASIC) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Gain Scale Range",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EqualizerState.SUPPORTED_GAIN_RANGES_DB.forEachIndexed { index, range ->
                        SegmentedButton(
                            selected = eq.gainRangeDb == range,
                            onClick = { onChangeGainRange(range) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = EqualizerState.SUPPORTED_GAIN_RANGES_DB.size
                            ),
                            label = { Text("±${range.roundToInt()} dB", maxLines = 1) }
                        )
                    }
                }
            }
        }

        // Active EQ Mode Panel: Graphic OR Parametric
        SectionSurfaceCard {
            if (eq.topology == EqualizerTopology.GRAPHIC) {
                val visibleBands = if (mode == ControlMode.BASIC) {
                    eq.graphicBands.filterIndexed { index, _ -> index % 2 == 0 }
                } else {
                    eq.graphicBands
                }
                Text(
                    text = if (mode == ControlMode.BASIC) {
                        "Graphic Equalizer (5-Band Essential View)"
                    } else {
                        "Graphic Equalizer (10-Band Precision)"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))

                visibleBands.forEach { band ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatFrequency(band.centerFrequencyHz),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (band.enabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = if (band.enabled) "${formatDb(band.gainDb)} dB" else "Bypassed (${formatDb(band.gainDb)} dB)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (band.enabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        FilterChip(
                            selected = band.enabled,
                            onClick = { onToggleGraphicBand(band.index, !band.enabled) },
                            label = { Text(if (band.enabled) "Active" else "Off", maxLines = 1) }
                        )
                    }
                    Slider(
                        value = band.gainDb,
                        onValueChange = { onChangeGraphicBand(band.index, it) },
                        valueRange = -eq.gainRangeDb..eq.gainRangeDb,
                        enabled = band.enabled
                    )
                }
            } else {
                // PARAMETRIC EQUALIZER MODE
                val selectedBand = eq.parametricBands.find { it.id == eq.selectedParametricBandId }
                    ?: eq.parametricBands.firstOrNull()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Parametric Bands (${eq.parametricBands.size}/${EqualizerState.MAX_PARAMETRIC_BANDS})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (mode != ControlMode.BASIC) {
                        OutlinedButton(
                            onClick = onAddParametricBand,
                            enabled = eq.parametricBands.size < EqualizerState.MAX_PARAMETRIC_BANDS
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add band")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Stereo L/R Link Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stereo Channel Linking", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (eq.stereoLinkEnabled) {
                                "Linked (L+R) — unified stereo curve"
                            } else {
                                "Dual-Mono / Independent L & R bands active"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = eq.stereoLinkEnabled,
                        onCheckedChange = onToggleStereoLink
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Band selector chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    eq.parametricBands.forEachIndexed { index, band ->
                        FilterChip(
                            selected = band.id == selectedBand?.id,
                            onClick = { onSelectParametricBand(band.id) },
                            label = {
                                Text(
                                    text = "B${index + 1} · ${band.filterType.shortLabel}" +
                                        if (!band.enabled) " (Off)" else "",
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                if (selectedBand != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Band Active (${formatFrequency(selectedBand.frequencyHz)})",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = selectedBand.enabled,
                                onCheckedChange = { enabled ->
                                    onUpdateParametricBand(selectedBand.id, enabled, null, null, null, null, null)
                                }
                            )
                            if (eq.parametricBands.size > 1 && mode != ControlMode.BASIC) {
                                IconButton(onClick = { onRemoveParametricBand(selectedBand.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove band")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Rotary Knobs for Frequency (log), Gain, and Q Factor
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Frequency",
                            value = selectedBand.frequencyHz,
                            valueRange = 20f..20000f,
                            defaultValue = 1000f,
                            formattedValue = formatFrequency(selectedBand.frequencyHz),
                            logarithmic = true,
                            onValueChange = { freq ->
                                onUpdateParametricBand(selectedBand.id, null, freq, null, null, null, null)
                            }
                        )
                        RotaryKnob(
                            label = "Gain",
                            value = selectedBand.gainDb,
                            valueRange = -eq.gainRangeDb..eq.gainRangeDb,
                            defaultValue = 0f,
                            formattedValue = "${formatDb(selectedBand.gainDb)} dB",
                            onValueChange = { gain ->
                                onUpdateParametricBand(selectedBand.id, null, null, gain, null, null, null)
                            }
                        )
                        RotaryKnob(
                            label = "Q Factor",
                            value = selectedBand.qFactor,
                            valueRange = 0.2f..12f,
                            defaultValue = 1.0f,
                            formattedValue = String.format("%.2f", selectedBand.qFactor),
                            onValueChange = { q ->
                                onUpdateParametricBand(selectedBand.id, null, null, null, q, null, null)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Filter Type", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ParametricFilterType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedBand.filterType == type,
                                onClick = {
                                    onUpdateParametricBand(selectedBand.id, null, null, null, null, type, null)
                                },
                                label = { Text(type.label, maxLines = 1) }
                            )
                        }
                    }

                    if (!eq.stereoLinkEnabled) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Channel Target", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            EqChannelAssignment.entries.forEachIndexed { index, ch ->
                                SegmentedButton(
                                    selected = selectedBand.channel == ch,
                                    onClick = {
                                        onUpdateParametricBand(selectedBand.id, null, null, null, null, null, ch)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = EqChannelAssignment.entries.size
                                    ),
                                    label = { Text(ch.shortLabel, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(
                onClick = onResetEqualizer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reset Equalizer to Flat")
            }
        }

        if (mode == ControlMode.EXPERT) {
            val diag = uiState.eqDiagnostics
            SectionSurfaceCard {
                Text(
                    text = "Live EQ DSP Diagnostics (Expert)",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Format: ${diag.sampleRateHz} Hz · ${diag.channelCount}ch · ${diag.encodingLabel}\n" +
                        "Active Biquads: L=${diag.activeLeftFilterCount} / R=${diag.activeRightFilterCount} · " +
                        "Preamp ${formatDb(diag.eqPreampDb)} dB · ReplayGain ${formatDb(diag.replayGainDb)} dB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Preset Management (Create, Edit/Update, Rename, Duplicate, Export/Import, Delete, Apply)
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EQ Preset Manager (Room)",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedButton(onClick = { showImportDialog = true }) {
                    Icon(Icons.Outlined.Upload, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import")
                }
            }
            uiState.presetTransferStatus?.let { status ->
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClearTransferStatus) {
                        Text("Dismiss")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newPresetName,
                    onValueChange = { newPresetName = it },
                    label = { Text("New Preset Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (newPresetName.isNotBlank()) {
                            onSavePreset(newPresetName)
                            newPresetName = ""
                        }
                    }
                ) {
                    Text("Save")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            uiState.presets.forEach { preset ->
                val isActive = preset.id == eq.activePresetId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isActive) "• ${preset.name}" else preset.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${preset.equalizerState.topology.displayName} · " +
                                if (preset.isBuiltIn) "Built-in" else "Custom",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onDuplicatePreset(preset.id) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate preset")
                        }
                        IconButton(
                            onClick = {
                                exportedPresetTitle = preset.name
                                onExportPreset(preset.id) { json ->
                                    exportedJsonPayload = json
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = "Export preset JSON")
                        }
                        if (!preset.isBuiltIn) {
                            IconButton(onClick = { onUpdatePreset(preset.id) }) {
                                Icon(Icons.Outlined.Save, contentDescription = "Overwrite preset with current EQ")
                            }
                            IconButton(
                                onClick = {
                                    renameTarget = preset
                                    renameText = preset.name
                                }
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Rename preset")
                            }
                            IconButton(onClick = { onDeletePreset(preset.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete preset")
                            }
                        }
                        OutlinedButton(onClick = { onApplyPreset(preset) }) {
                            Text("Apply")
                        }
                    }
                }
            }
        }
    }
}

private fun formatFrequency(hz: Float): String =
    if (hz >= 1000f) {
        val khz = hz / 1000f
        if (khz >= 10f) "${khz.roundToInt()} kHz" else "${((khz * 10f).roundToInt() / 10f)} kHz"
    } else {
        "${hz.roundToInt()} Hz"
    }

private fun formatDb(db: Float): String {
    val rounded = (db * 10f).roundToInt() / 10f
    return if (rounded > 0f) "+$rounded" else "$rounded"
}
