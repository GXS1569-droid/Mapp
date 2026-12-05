package com.auralis.audio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.AudioStudioFocusTarget
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.PreampPlacement
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.ui.components.ControlModeSelector
import com.auralis.audio.ui.components.InteractiveEqFrequencyGraph
import com.auralis.audio.ui.components.LiveSpectrumAnalyzerBar
import com.auralis.audio.ui.components.ParametricBandColorPalette
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.PowerampSegmentedTabs
import com.auralis.audio.ui.components.PowerampVerticalEqSlider
import com.auralis.audio.ui.components.ResponsiveRotaryKnobRow
import com.auralis.audio.ui.components.RotaryKnob
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisSectionSlotWrapper
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.navigation.EqualizerWorkspaceTab
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun EqualizerScreen(
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    activeWorkspaceTab: EqualizerWorkspaceTab,
    onSelectWorkspaceTab: (EqualizerWorkspaceTab) -> Unit,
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
    onUpdateEffects: ((AudioEffectsState) -> AudioEffectsState) -> Unit,
    onSelectReverbPreset: (ReverbPreset) -> Unit,
    onResetEffects: () -> Unit,
    onApplyEffectPreset: (EffectPreset) -> Unit,
    onSaveEffectPreset: (String) -> Unit,
    onUpdateEffectPreset: (String) -> Unit,
    onRenameEffectPreset: (String, String) -> Unit,
    onDuplicateEffectPreset: (String) -> Unit,
    onExportEffectPreset: (String, (String) -> Unit) -> Unit,
    onImportEffectPresetJson: (String) -> Unit,
    onDeleteEffectPreset: (String) -> Unit,
    showEffectsWorkspaceTab: Boolean = true,
    focusTarget: AudioStudioFocusTarget? = null,
    onConsumeFocusTarget: () -> Unit = {},
    onInteractiveDragChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val eq = uiState.equalizer
    val fx = uiState.effects
    val mode = uiState.settings.controlMode
    val uiConfig = LocalAuralisUiConfig.current
    val activePreset = uiState.presets.find { it.id == eq.activePresetId }
    val activeEffectPreset = uiState.effectPresets.firstOrNull { it.id == fx.activeEffectPresetId }
    val clipboardManager = LocalClipboardManager.current
    val eqPresetsRequester = remember { BringIntoViewRequester() }

    var isDraggingLocalControl by remember { mutableStateOf(false) }
    val reportDrag: (Boolean) -> Unit = { dragging ->
        isDraggingLocalControl = dragging
        onInteractiveDragChanged(dragging)
    }

    LaunchedEffect(focusTarget, activeWorkspaceTab) {
        if (focusTarget == AudioStudioFocusTarget.EQ_PRESETS &&
            (activeWorkspaceTab == EqualizerWorkspaceTab.GRAPHIC || activeWorkspaceTab == EqualizerWorkspaceTab.PARAMETRIC)
        ) {
            delay(80L)
            runCatching { eqPresetsRequester.bringIntoView() }
            onConsumeFocusTarget()
        }
    }

    var newPresetName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<AudioPreset?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletePresetTarget by remember { mutableStateOf<AudioPreset?>(null) }
    var exportedJsonPayload by remember { mutableStateOf<String?>(null) }
    var exportedPresetTitle by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }
    var showCurvePreview by remember { mutableStateOf(false) }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename EQ Preset") },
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
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deletePresetTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deletePresetTarget = null },
            title = { Text("Delete EQ Preset") },
            text = { Text("Delete custom EQ preset \"${target.name}\"? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePreset(target.id)
                        deletePresetTarget = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletePresetTarget = null }) { Text("Cancel") }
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
                ) { Text("Copy JSON") }
            },
            dismissButton = {
                TextButton(onClick = { exportedJsonPayload = null }) { Text("Close") }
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
                ) { Text("Import & Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    val headerCard: @Composable () -> Unit = {
        PowerampHardwarePanel(contentPadding = 14.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) {
                                "DSP Effects Rack"
                            } else {
                                "Equalizer · ${eq.topology.displayName}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        PowerampMetricBadge(
                            text = when {
                                activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS && fx.effectsMasterEnabled -> "ON"
                                activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS -> "OFF"
                                eq.enabled && eq.isDspEngineActive -> "ACTIVE"
                                eq.enabled -> "ON"
                                else -> "BYPASS"
                            },
                            highlighted = if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) {
                                fx.effectsMasterEnabled
                            } else {
                                eq.enabled
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) {
                            "Chain: ${activeEffectPreset?.name ?: "Custom Chain"} · 64-bit PCM"
                        } else {
                            "Preset: ${activePreset?.name ?: "Custom"} · ±${eq.gainRangeDb.roundToInt()} dB"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) {
                    Switch(
                        checked = fx.effectsMasterEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateEffects { it.copy(effectsMasterEnabled = enabled) }
                        }
                    )
                } else {
                    Switch(
                        checked = eq.enabled,
                        onCheckedChange = onToggleEqualizer
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val workspaceTabs = remember(showEffectsWorkspaceTab) {
                if (showEffectsWorkspaceTab) {
                    EqualizerWorkspaceTab.entries
                } else {
                    listOf(
                        EqualizerWorkspaceTab.GRAPHIC,
                        EqualizerWorkspaceTab.PARAMETRIC,
                        EqualizerWorkspaceTab.TONE
                    )
                }
            }
            PowerampSegmentedTabs(
                items = workspaceTabs,
                selectedItem = if (activeWorkspaceTab in workspaceTabs) activeWorkspaceTab else EqualizerWorkspaceTab.GRAPHIC,
                labelFor = { it.label },
                onSelect = { tab ->
                    onSelectWorkspaceTab(tab)
                    when (tab) {
                        EqualizerWorkspaceTab.GRAPHIC -> {
                            if (eq.topology != EqualizerTopology.GRAPHIC) {
                                onSelectTopology(EqualizerTopology.GRAPHIC)
                            }
                        }
                        EqualizerWorkspaceTab.PARAMETRIC -> {
                            if (eq.topology != EqualizerTopology.PARAMETRIC) {
                                onSelectTopology(EqualizerTopology.PARAMETRIC)
                            }
                        }
                        EqualizerWorkspaceTab.TONE,
                        EqualizerWorkspaceTab.EFFECTS -> Unit
                    }
                }
            )

            Spacer(modifier = Modifier.height(8.dp))
            ControlModeSelector(
                selectedMode = mode,
                onSelectMode = onSelectControlMode
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = !isDraggingLocalControl)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f),
                MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
            ))),
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("AURALIS AUDIO LAB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
                Text(if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) "Effects studio" else "Equalizer studio", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Text(if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) "Build your sound with spatial, dynamic and ambience controls." else "Shape every frequency with precise, responsive audio controls.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) {
                        Text(if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) { if (fx.effectsMasterEnabled) "EFFECTS ACTIVE" else "EFFECTS BYPASSED" } else if (eq.enabled) "EQ ACTIVE" else "EQ BYPASSED", modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Text(if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) "${activeEffectPreset?.name ?: "Custom chain"} · DSP effects" else "${eq.graphicBands.size} bands · ${mode.name.lowercase().replaceFirstChar { it.uppercase() }} mode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        when (activeWorkspaceTab) {
            EqualizerWorkspaceTab.GRAPHIC -> {
                val graphicLayout = uiConfig.layoutFor(CustomizableScreenId.GRAPHIC_EQ)
                val visibleBands = if (mode == ControlMode.BASIC) {
                    eq.graphicBands.filterIndexed { index, _ -> index % 2 == 0 }
                } else {
                    eq.graphicBands
                }
                val preampPlacement = uiConfig.componentStyle.preampPlacement

                graphicLayout.slots.forEach { slot ->
                    AuralisSectionSlotWrapper(slot = slot) {
                        when (slot.componentId) {
                            UiComponentId.EQ_HEADER_AND_TABS -> headerCard()

                            UiComponentId.EQ_CURVE_PREVIEW -> {
                                PowerampHardwarePanel(contentPadding = 14.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Frequency Response Curve",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        PowerampMetricBadge(text = "±${eq.gainRangeDb.roundToInt()} dB", highlighted = true)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    InteractiveEqFrequencyGraph(
                                        equalizerState = eq,
                                        onSelectParametricBand = onSelectParametricBand,
                                        onMoveParametricBand = { _, _, _ -> },
                                        onInteractiveDragChanged = reportDrag
                                    )
                                }
                            }

                            UiComponentId.EQ_GRAPHIC_SLIDERS -> {
                                PowerampHardwarePanel(contentPadding = 12.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (mode == ControlMode.BASIC) "5-Band Graphic Rack" else "10-Band Graphic Rack",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            PowerampMetricBadge(
                                                text = if (showCurvePreview) "HIDE CURVE" else "CURVE",
                                                highlighted = showCurvePreview,
                                                modifier = Modifier.clickable { showCurvePreview = !showCurvePreview }
                                            )
                                            PowerampMetricBadge(
                                                text = "RESET FLAT",
                                                modifier = Modifier.clickable(onClick = onResetEqualizer)
                                            )
                                        }
                                    }

                                    if (showCurvePreview) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        InteractiveEqFrequencyGraph(
                                            equalizerState = eq,
                                            onSelectParametricBand = onSelectParametricBand,
                                            onMoveParametricBand = { _, _, _ -> },
                                            onInteractiveDragChanged = reportDrag
                                        )
                                    }

                                    if (preampPlacement == PreampPlacement.TOP) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        ResponsiveRotaryKnobRow(
                                            dialCount = 3,
                                            preferredSize = 62.dp,
                                            narrowWrapThresholdDp = 260.dp
                                        ) { itemModifier, knobSize ->
                                            RotaryKnob(
                                                label = "Preamp",
                                                value = eq.preampDb,
                                                valueRange = -12f..12f,
                                                defaultValue = 0f,
                                                size = knobSize,
                                                accentColor = MaterialTheme.colorScheme.secondary,
                                                formattedValue = "${formatDb(eq.preampDb)} dB",
                                                onValueChange = onChangePreamp,
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                            RotaryKnob(
                                                label = "Bass",
                                                value = eq.bassDb,
                                                valueRange = -12f..12f,
                                                defaultValue = 0f,
                                                size = knobSize,
                                                formattedValue = "${formatDb(eq.bassDb)} dB",
                                                onValueChange = onChangeBass,
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                            RotaryKnob(
                                                label = "Treble",
                                                value = eq.trebleDb,
                                                valueRange = -12f..12f,
                                                defaultValue = 0f,
                                                size = knobSize,
                                                formattedValue = "${formatDb(eq.trebleDb)} dB",
                                                onValueChange = onChangeTreble,
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                        val hasSidePreamp = preampPlacement == PreampPlacement.LEFT || preampPlacement == PreampPlacement.RIGHT
                                        val columnCount = (visibleBands.size + if (hasSidePreamp) 1 else 0).coerceAtLeast(1)
                                        val gapDp = if (columnCount >= 10) 2.dp else 6.dp
                                        val dividerReserve = if (hasSidePreamp) 9.dp else 0.dp
                                        val rawWidth = (maxWidth - dividerReserve - gapDp * (columnCount - 1)) / columnCount
                                        val needsHorizontalScroll = rawWidth < 28.dp
                                        val columnWidth = if (needsHorizontalScroll) 38.dp else rawWidth.coerceAtMost(48.dp)

                                        val renderPreampFader: @Composable () -> Unit = {
                                            GraphicFaderColumn(
                                                widthConstraintModifier = Modifier.width(columnWidth),
                                                topContent = {
                                                    PowerampVerticalEqSlider(
                                                        topLabel = formatDbShort(eq.preampDb),
                                                        bottomLabel = "Pre",
                                                        value = eq.preampDb,
                                                        valueRange = -12f..12f,
                                                        defaultValue = 0f,
                                                        enabled = eq.enabled,
                                                        accentColor = MaterialTheme.colorScheme.secondary,
                                                        onValueChange = onChangePreamp,
                                                        onInteractiveDragChanged = reportDrag,
                                                        columnWidth = columnWidth
                                                    )
                                                },
                                                badgeText = "PRE",
                                                badgeActive = eq.enabled && abs(eq.preampDb) > 0.1f,
                                                onToggleBadge = null
                                            )
                                        }

                                        val renderVerticalDivider: @Composable () -> Unit = {
                                            Box(
                                                modifier = Modifier
                                                    .padding(horizontal = 3.dp, vertical = 14.dp)
                                                    .width(1.dp)
                                                    .height(206.dp)
                                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                            )
                                        }

                                        val rowModifier = if (needsHorizontalScroll) {
                                            Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState(), enabled = !isDraggingLocalControl)
                                        } else {
                                            Modifier.fillMaxWidth()
                                        }

                                        Row(
                                            modifier = rowModifier,
                                            horizontalArrangement = if (needsHorizontalScroll) {
                                                Arrangement.spacedBy(6.dp)
                                            } else {
                                                Arrangement.spacedBy(gapDp, Alignment.CenterHorizontally)
                                            },
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            if (preampPlacement == PreampPlacement.LEFT) {
                                                renderPreampFader()
                                                renderVerticalDivider()
                                            }

                                            visibleBands.forEach { band ->
                                                GraphicFaderColumn(
                                                    widthConstraintModifier = Modifier.width(columnWidth),
                                                    topContent = {
                                                        PowerampVerticalEqSlider(
                                                            topLabel = formatDbShort(band.gainDb),
                                                            bottomLabel = formatFreqCompact(band.centerFrequencyHz),
                                                            value = band.gainDb,
                                                            valueRange = -eq.gainRangeDb..eq.gainRangeDb,
                                                            defaultValue = 0f,
                                                            enabled = eq.enabled && band.enabled,
                                                            onValueChange = { nextGain ->
                                                                onChangeGraphicBand(band.index, nextGain)
                                                            },
                                                            onInteractiveDragChanged = reportDrag,
                                                            columnWidth = columnWidth
                                                        )
                                                    },
                                                    badgeText = if (band.enabled) "ON" else "OFF",
                                                    badgeActive = band.enabled,
                                                    onToggleBadge = { onToggleGraphicBand(band.index, !band.enabled) }
                                                )
                                            }

                                            if (preampPlacement == PreampPlacement.RIGHT) {
                                                renderVerticalDivider()
                                                renderPreampFader()
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Touch & drag any vertical slider · Double-tap fader to zero",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            UiComponentId.EQ_SPECTRUM_STRIP -> {
                                PowerampHardwarePanel(contentPadding = 12.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Live Post-DSP Spectrum",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        PowerampMetricBadge(text = "32-BAND FFT", highlighted = uiState.playback.isPlaying)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LiveSpectrumAnalyzerBar(
                                        viewModel = viewModel,
                                        consumerToken = "eq_graphic_spectrum",
                                        height = 42.dp
                                    )
                                }
                            }

                            UiComponentId.EQ_GAIN_RANGE -> {
                                if (mode != ControlMode.BASIC) {
                                    PowerampHardwarePanel(contentPadding = 12.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Gain Scale Range",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            PowerampMetricBadge(text = "±${eq.gainRangeDb.roundToInt()} dB", highlighted = true)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        PowerampSegmentedTabs(
                                            items = EqualizerState.SUPPORTED_GAIN_RANGES_DB,
                                            selectedItem = eq.gainRangeDb,
                                            labelFor = { "±${it.roundToInt()} dB" },
                                            onSelect = onChangeGainRange
                                        )
                                    }
                                }
                            }

                            UiComponentId.EQ_PRESET_MANAGER -> {
                                Box(modifier = Modifier.bringIntoViewRequester(eqPresetsRequester)) {
                                    EqualizerPresetManagerPanel(
                                        uiState = uiState,
                                        activePresetId = eq.activePresetId,
                                        newPresetName = newPresetName,
                                        onNewPresetNameChange = { newPresetName = it },
                                        onSaveNewPreset = {
                                            if (newPresetName.isNotBlank()) {
                                                onSavePreset(newPresetName)
                                                newPresetName = ""
                                            }
                                        },
                                        onOpenImport = { showImportDialog = true },
                                        onClearTransferStatus = onClearTransferStatus,
                                        onApplyPreset = onApplyPreset,
                                        onDuplicatePreset = onDuplicatePreset,
                                        onExportPreset = { preset ->
                                            exportedPresetTitle = preset.name
                                            onExportPreset(preset.id) { json -> exportedJsonPayload = json }
                                        },
                                        onUpdatePreset = onUpdatePreset,
                                        onRequestRename = { preset ->
                                            renameTarget = preset
                                            renameText = preset.name
                                        },
                                        onRequestDelete = { preset -> deletePresetTarget = preset }
                                    )
                                }
                            }

                            else -> Unit
                        }
                    }
                }
            }

            EqualizerWorkspaceTab.PARAMETRIC -> {
                val peqLayout = uiConfig.layoutFor(CustomizableScreenId.PARAMETRIC_EQ)
                val selectedIndex = eq.parametricBands.indexOfFirst { it.id == eq.selectedParametricBandId }
                    .let { if (it >= 0) it else 0 }
                val selectedBand = eq.parametricBands.getOrNull(selectedIndex)
                val selectedColor = ParametricBandColorPalette.colorForIndex(selectedIndex)

                peqLayout.slots.forEach { slot ->
                    AuralisSectionSlotWrapper(slot = slot) {
                        when (slot.componentId) {
                            UiComponentId.PEQ_HEADER_AND_TABS -> headerCard()

                            UiComponentId.PEQ_FREQUENCY_GRAPH -> {
                                PowerampHardwarePanel(contentPadding = 14.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Parametric Response Curve",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        Text(
                                            text = "±${eq.gainRangeDb.roundToInt()} dB · Drag nodes",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    InteractiveEqFrequencyGraph(
                                        equalizerState = eq,
                                        onSelectParametricBand = onSelectParametricBand,
                                        onMoveParametricBand = { bandId, freq, gain ->
                                            onUpdateParametricBand(bandId, null, freq, gain, null, null, null)
                                        },
                                        onInteractiveDragChanged = reportDrag
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        ) {
                                            Text("Stereo Channel Link", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = if (eq.stereoLinkEnabled) "Linked L+R" else "Dual-Mono L / R independent",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = eq.stereoLinkEnabled,
                                            onCheckedChange = onToggleStereoLink
                                        )
                                    }
                                }
                            }

                            UiComponentId.PEQ_BAND_SELECTOR -> {
                                PowerampHardwarePanel(
                                    contentPadding = 12.dp,
                                    borderColor = selectedColor.copy(alpha = 0.55f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Bands (${eq.parametricBands.size}/${EqualizerState.MAX_PARAMETRIC_BANDS})",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (mode != ControlMode.BASIC) {
                                                OutlinedButton(
                                                    onClick = onAddParametricBand,
                                                    enabled = eq.parametricBands.size < EqualizerState.MAX_PARAMETRIC_BANDS
                                                ) {
                                                    Icon(Icons.Outlined.Add, contentDescription = "Add band", modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Add", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                            OutlinedButton(onClick = onResetEqualizer) {
                                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Flat", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState(), enabled = !isDraggingLocalControl),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        eq.parametricBands.forEachIndexed { index, band ->
                                            val isSelected = band.id == selectedBand?.id
                                            val tint = ParametricBandColorPalette.colorForIndex(index)
                                            Surface(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onSelectParametricBand(band.id) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) tint.copy(alpha = 0.18f) else MaterialTheme.colorScheme.background,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    brush = Brush.linearGradient(
                                                        colors = if (isSelected) {
                                                            listOf(
                                                                tint.copy(alpha = 0.96f),
                                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.58f)
                                                            )
                                                        } else {
                                                            listOf(
                                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.48f),
                                                                tint.copy(alpha = 0.22f)
                                                            )
                                                        }
                                                    )
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(if (band.enabled) tint else MaterialTheme.colorScheme.outline)
                                                    )
                                                    Text(
                                                        text = "B${index + 1} ${band.filterType.shortLabel}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isSelected) tint else MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = formatFreqCompact(band.frequencyHz),
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            UiComponentId.PEQ_BAND_KNOBS -> {
                                if (selectedBand != null) {
                                    PowerampHardwarePanel(
                                        contentPadding = 14.dp,
                                        borderColor = selectedColor.copy(alpha = 0.55f)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            ) {
                                                Text(
                                                    text = "Band ${selectedIndex + 1} · ${selectedBand.filterType.label}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = selectedColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${formatFrequency(selectedBand.frequencyHz)} · ${formatDb(selectedBand.gainDb)} dB · Q ${String.format("%.2f", selectedBand.qFactor)}",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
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

                                        Spacer(modifier = Modifier.height(10.dp))
                                        ResponsiveRotaryKnobRow(
                                            dialCount = 3,
                                            preferredSize = 68.dp
                                        ) { itemModifier, knobSize ->
                                            RotaryKnob(
                                                label = "Frequency",
                                                value = selectedBand.frequencyHz,
                                                valueRange = 20f..20000f,
                                                defaultValue = 1000f,
                                                formattedValue = formatFrequency(selectedBand.frequencyHz),
                                                logarithmic = true,
                                                size = knobSize,
                                                accentColor = selectedColor,
                                                onValueChange = { freq ->
                                                    onUpdateParametricBand(selectedBand.id, null, freq, null, null, null, null)
                                                },
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                            RotaryKnob(
                                                label = "Gain",
                                                value = selectedBand.gainDb,
                                                valueRange = -eq.gainRangeDb..eq.gainRangeDb,
                                                defaultValue = 0f,
                                                formattedValue = "${formatDb(selectedBand.gainDb)} dB",
                                                size = knobSize,
                                                accentColor = selectedColor,
                                                onValueChange = { gain ->
                                                    onUpdateParametricBand(selectedBand.id, null, null, gain, null, null, null)
                                                },
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                            RotaryKnob(
                                                label = "Q Factor",
                                                value = selectedBand.qFactor,
                                                valueRange = 0.2f..12f,
                                                defaultValue = 1.0f,
                                                formattedValue = String.format("%.2f", selectedBand.qFactor),
                                                size = knobSize,
                                                accentColor = selectedColor,
                                                onValueChange = { q ->
                                                    onUpdateParametricBand(selectedBand.id, null, null, null, q, null, null)
                                                },
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                        }
                                    }
                                }
                            }

                            UiComponentId.PEQ_FILTER_CHIPS -> {
                                if (selectedBand != null) {
                                    PowerampHardwarePanel(contentPadding = 12.dp) {
                                        Text("Filter Shape", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ParametricFilterType.entries.forEach { type ->
                                                AuralisFilterPill(
                                                    label = type.label,
                                                    selected = selectedBand.filterType == type,
                                                    onClick = {
                                                        onUpdateParametricBand(selectedBand.id, null, null, null, null, type, null)
                                                    }
                                                )
                                            }
                                        }

                                        if (!eq.stereoLinkEnabled) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text("Channel Target", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            PowerampSegmentedTabs(
                                                items = EqChannelAssignment.entries,
                                                selectedItem = selectedBand.channel,
                                                labelFor = { it.label },
                                                onSelect = { ch ->
                                                    onUpdateParametricBand(selectedBand.id, null, null, null, null, null, ch)
                                                }
                                            )
                                        }

                                        if (mode != ControlMode.BASIC) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text("Gain Scale Range", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Spacer(modifier = Modifier.height(8.dp))
                                            PowerampSegmentedTabs(
                                                items = EqualizerState.SUPPORTED_GAIN_RANGES_DB,
                                                selectedItem = eq.gainRangeDb,
                                                labelFor = { "±${it.roundToInt()} dB" },
                                                onSelect = onChangeGainRange
                                            )
                                        }
                                    }
                                }
                            }

                            UiComponentId.PEQ_PRESET_MANAGER -> {
                                Box(modifier = Modifier.bringIntoViewRequester(eqPresetsRequester)) {
                                    EqualizerPresetManagerPanel(
                                        uiState = uiState,
                                        activePresetId = eq.activePresetId,
                                        newPresetName = newPresetName,
                                        onNewPresetNameChange = { newPresetName = it },
                                        onSaveNewPreset = {
                                            if (newPresetName.isNotBlank()) {
                                                onSavePreset(newPresetName)
                                                newPresetName = ""
                                            }
                                        },
                                        onOpenImport = { showImportDialog = true },
                                        onClearTransferStatus = onClearTransferStatus,
                                        onApplyPreset = onApplyPreset,
                                        onDuplicatePreset = onDuplicatePreset,
                                        onExportPreset = { preset ->
                                            exportedPresetTitle = preset.name
                                            onExportPreset(preset.id) { json -> exportedJsonPayload = json }
                                        },
                                        onUpdatePreset = onUpdatePreset,
                                        onRequestRename = { preset ->
                                            renameTarget = preset
                                            renameText = preset.name
                                        },
                                        onRequestDelete = { preset -> deletePresetTarget = preset }
                                    )
                                }
                            }

                            else -> Unit
                        }
                    }
                }
            }

            EqualizerWorkspaceTab.TONE -> {
                val toneLayout = uiConfig.layoutFor(CustomizableScreenId.TONE)
                toneLayout.slots.forEach { slot ->
                    AuralisSectionSlotWrapper(slot = slot) {
                        when (slot.componentId) {
                            UiComponentId.TONE_HEADER_AND_TABS -> headerCard()

                            UiComponentId.TONE_ROTARY_DIALS -> {
                                PowerampHardwarePanel(contentPadding = 14.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        ) {
                                            Text(
                                                text = "Global Tone Dials",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Hardware Bass & Treble shelving across all EQ curves",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                onChangeBass(0f)
                                                onChangeTreble(0f)
                                                onChangePreamp(0f)
                                            }
                                        ) {
                                            Text(
                                                text = "Zero Dials",
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                    val toneDialCount = if (mode != ControlMode.BASIC) 3 else 2
                                    ResponsiveRotaryKnobRow(
                                        dialCount = toneDialCount,
                                        preferredSize = 80.dp,
                                        narrowWrapThresholdDp = 300.dp
                                    ) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Bass",
                                            value = eq.bassDb,
                                            valueRange = -12f..12f,
                                            defaultValue = 0f,
                                            size = knobSize,
                                            formattedValue = "${formatDb(eq.bassDb)} dB",
                                            onValueChange = onChangeBass,
                                            onInteractiveDragChanged = reportDrag,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Treble",
                                            value = eq.trebleDb,
                                            valueRange = -12f..12f,
                                            defaultValue = 0f,
                                            size = knobSize,
                                            formattedValue = "${formatDb(eq.trebleDb)} dB",
                                            onValueChange = onChangeTreble,
                                            onInteractiveDragChanged = reportDrag,
                                            modifier = itemModifier
                                        )
                                        if (mode != ControlMode.BASIC) {
                                            RotaryKnob(
                                                label = "Preamp",
                                                value = eq.preampDb,
                                                valueRange = -12f..12f,
                                                defaultValue = 0f,
                                                size = knobSize,
                                                accentColor = MaterialTheme.colorScheme.secondary,
                                                formattedValue = "${formatDb(eq.preampDb)} dB",
                                                onValueChange = onChangePreamp,
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                        }
                                    }
                                }
                            }

                            UiComponentId.TONE_DSP_SHELVES -> {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    PowerampHardwarePanel(contentPadding = 14.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            ) {
                                                Text(
                                                    text = "DSP Tone Enhancement Shelves",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (fx.effectsMasterEnabled) "Effects Master Active" else "Enable Effects Master to engage shelves",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Switch(
                                                checked = fx.effectsMasterEnabled,
                                                onCheckedChange = { enabled ->
                                                    onUpdateEffects { it.copy(effectsMasterEnabled = enabled) }
                                                }
                                            )
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Sub-Bass Boost",
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            Switch(
                                                checked = fx.bassBoostEnabled,
                                                onCheckedChange = { enabled ->
                                                    onUpdateEffects { it.copy(bassBoostEnabled = enabled) }
                                                }
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        ResponsiveRotaryKnobRow(
                                            dialCount = if (mode == ControlMode.EXPERT) 2 else 1,
                                            preferredSize = 68.dp
                                        ) { itemModifier, knobSize ->
                                            RotaryKnob(
                                                label = "Bass Depth",
                                                value = fx.bassBoostStrength,
                                                valueRange = 0f..1f,
                                                defaultValue = 0f,
                                                size = knobSize,
                                                formattedValue = "${(fx.bassBoostStrength * 100).roundToInt()}%",
                                                onValueChange = { v -> onUpdateEffects { it.copy(bassBoostStrength = v) } },
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                            if (mode == ControlMode.EXPERT) {
                                                RotaryKnob(
                                                    label = "Corner Freq",
                                                    value = fx.bassCenterFreqHz,
                                                    valueRange = 40f..160f,
                                                    defaultValue = 85f,
                                                    size = knobSize,
                                                    formattedValue = "${fx.bassCenterFreqHz.roundToInt()} Hz",
                                                    onValueChange = { v -> onUpdateEffects { it.copy(bassCenterFreqHz = v.roundToInt().toFloat()) } },
                                                    onInteractiveDragChanged = reportDrag,
                                                    modifier = itemModifier
                                                )
                                            }
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Air / Treble Boost",
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            Switch(
                                                checked = fx.trebleBoostEnabled,
                                                onCheckedChange = { enabled ->
                                                    onUpdateEffects { it.copy(trebleBoostEnabled = enabled) }
                                                }
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        ResponsiveRotaryKnobRow(
                                            dialCount = if (mode == ControlMode.EXPERT) 2 else 1,
                                            preferredSize = 68.dp
                                        ) { itemModifier, knobSize ->
                                            RotaryKnob(
                                                label = "Air Depth",
                                                value = fx.trebleBoostStrength,
                                                valueRange = 0f..1f,
                                                defaultValue = 0f,
                                                size = knobSize,
                                                formattedValue = "${(fx.trebleBoostStrength * 100).roundToInt()}%",
                                                onValueChange = { v -> onUpdateEffects { it.copy(trebleBoostStrength = v) } },
                                                onInteractiveDragChanged = reportDrag,
                                                modifier = itemModifier
                                            )
                                            if (mode == ControlMode.EXPERT) {
                                                RotaryKnob(
                                                    label = "Corner Freq",
                                                    value = fx.trebleCenterFreqHz,
                                                    valueRange = 4000f..16000f,
                                                    defaultValue = 9500f,
                                                    size = knobSize,
                                                    logarithmic = true,
                                                    formattedValue = "${String.format("%.1f", fx.trebleCenterFreqHz / 1000f)} kHz",
                                                    onValueChange = { v -> onUpdateEffects { it.copy(trebleCenterFreqHz = v.roundToInt().toFloat()) } },
                                                    onInteractiveDragChanged = reportDrag,
                                                    modifier = itemModifier
                                                )
                                            }
                                        }
                                    }

                                    if (mode == ControlMode.EXPERT) {
                                        val diag = uiState.eqDiagnostics
                                        PowerampHardwarePanel(contentPadding = 12.dp) {
                                            Text("Live EQ DSP Diagnostics (Expert)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "Format: ${diag.sampleRateHz} Hz · ${diag.channelCount}ch · ${diag.encodingLabel}\n" +
                                                    "Active Biquads: L=${diag.activeLeftFilterCount} / R=${diag.activeRightFilterCount} · " +
                                                    "Preamp ${formatDb(diag.eqPreampDb)} dB · ReplayGain ${formatDb(diag.replayGainDb)} dB",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            else -> Unit
                        }
                    }
                }
            }

            EqualizerWorkspaceTab.EFFECTS -> {
                EffectsRackContent(
                    uiState = uiState,
                    onUpdateEffects = onUpdateEffects,
                    onSelectReverbPreset = onSelectReverbPreset,
                    onResetEffects = onResetEffects,
                    onApplyEffectPreset = onApplyEffectPreset,
                    onSaveEffectPreset = onSaveEffectPreset,
                    onUpdateEffectPreset = onUpdateEffectPreset,
                    onRenameEffectPreset = onRenameEffectPreset,
                    onDuplicateEffectPreset = onDuplicateEffectPreset,
                    onExportEffectPreset = onExportEffectPreset,
                    onImportEffectPresetJson = onImportEffectPresetJson,
                    onClearTransferStatus = onClearTransferStatus,
                    onDeleteEffectPreset = onDeleteEffectPreset,
                    headerContent = headerCard,
                    onInteractiveDragChanged = reportDrag
                )
            }
        }
    }
}

@Composable
private fun GraphicFaderColumn(
    widthConstraintModifier: Modifier,
    topContent: @Composable () -> Unit,
    badgeText: String,
    badgeActive: Boolean,
    onToggleBadge: (() -> Unit)?
) {
    Column(
        modifier = widthConstraintModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        topContent()
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .then(
                    if (onToggleBadge != null) {
                        Modifier.clickable(onClick = onToggleBadge)
                    } else {
                        Modifier
                    }
                ),
            shape = RoundedCornerShape(6.dp),
            color = if (badgeActive) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                1.dp,
                if (badgeActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            )
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold,
                color = if (badgeActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun EqualizerPresetManagerPanel(
    uiState: AuralisUiState,
    activePresetId: String?,
    newPresetName: String,
    onNewPresetNameChange: (String) -> Unit,
    onSaveNewPreset: () -> Unit,
    onOpenImport: () -> Unit,
    onClearTransferStatus: () -> Unit,
    onApplyPreset: (AudioPreset) -> Unit,
    onDuplicatePreset: (String) -> Unit,
    onExportPreset: (AudioPreset) -> Unit,
    onUpdatePreset: (String) -> Unit,
    onRequestRename: (AudioPreset) -> Unit,
    onRequestDelete: (AudioPreset) -> Unit
) {
    PowerampHardwarePanel(contentPadding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "EQ Preset Bank (${uiState.presets.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            OutlinedButton(onClick = onOpenImport) {
                Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Import JSON", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                TextButton(onClick = onClearTransferStatus) {
                    Text("Dismiss", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
                onValueChange = onNewPresetNameChange,
                label = { Text("Save Current Curve As") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onSaveNewPreset,
                enabled = newPresetName.isNotBlank()
            ) {
                Text("Save", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        uiState.presets.forEach { preset ->
            val isActive = preset.id == activePresetId
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                shape = RoundedCornerShape(10.dp),
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.background
                },
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    ) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${preset.equalizerState.topology.displayName} · " +
                                if (preset.isBuiltIn) "Built-in" else "Custom",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onDuplicatePreset(preset.id) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onExportPreset(preset) }) {
                            Icon(Icons.Outlined.Download, contentDescription = "Export JSON", modifier = Modifier.size(18.dp))
                        }
                        if (!preset.isBuiltIn) {
                            IconButton(onClick = { onUpdatePreset(preset.id) }) {
                                Icon(Icons.Outlined.Save, contentDescription = "Overwrite", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onRequestRename(preset) }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Rename", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onRequestDelete(preset) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        OutlinedButton(onClick = { onApplyPreset(preset) }) {
                            Text(
                                text = if (isActive) "Active" else "Apply",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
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

private fun formatFreqCompact(hz: Float): String =
    when {
        hz >= 1000f -> {
            val khz = hz / 1000f
            if (khz >= 10f || abs(khz - khz.roundToInt()) < 0.05f) "${khz.roundToInt()}k"
            else "${((khz * 10f).roundToInt() / 10f)}k"
        }
        hz < 100f && abs(hz - hz.roundToInt()) > 0.1f -> String.format("%.0f", hz)
        else -> "${hz.roundToInt()}"
    }

private fun formatDb(db: Float): String {
    val rounded = (db * 10f).roundToInt() / 10f
    return if (rounded > 0f) "+$rounded" else "$rounded"
}

private fun formatDbShort(db: Float): String {
    val rounded = (db * 10f).roundToInt() / 10f
    return when {
        abs(rounded) < 0.05f -> "0.0"
        rounded > 0f -> "+$rounded"
        else -> "$rounded"
    }
}
