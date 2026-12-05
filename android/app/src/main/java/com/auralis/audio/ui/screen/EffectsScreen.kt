package com.auralis.audio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Save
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.AudioStudioFocusTarget
import com.auralis.audio.domain.model.CompressorDetectorMode
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.ResponsiveRotaryKnobRow
import com.auralis.audio.ui.components.RotaryKnob
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisSectionSlotWrapper
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.navigation.EqualizerWorkspaceTab
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Effects destination delegates to the unified Equalizer & Effects Workspace on the Effects tab.
 */
@Composable
fun EffectsScreen(
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    onNavigateWorkspaceTab: (EqualizerWorkspaceTab) -> Unit,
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
    onClearTransferStatus: () -> Unit,
    onDeleteEffectPreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    EqualizerScreen(
        uiState = uiState,
        viewModel = viewModel,
        activeWorkspaceTab = EqualizerWorkspaceTab.EFFECTS,
        onSelectWorkspaceTab = onNavigateWorkspaceTab,
        onSelectControlMode = onSelectControlMode,
        onToggleEqualizer = onToggleEqualizer,
        onSelectTopology = onSelectTopology,
        onChangePreamp = onChangePreamp,
        onChangeBass = onChangeBass,
        onChangeTreble = onChangeTreble,
        onChangeGainRange = onChangeGainRange,
        onToggleStereoLink = onToggleStereoLink,
        onSelectParametricBand = onSelectParametricBand,
        onAddParametricBand = onAddParametricBand,
        onRemoveParametricBand = onRemoveParametricBand,
        onChangeGraphicBand = onChangeGraphicBand,
        onToggleGraphicBand = onToggleGraphicBand,
        onUpdateParametricBand = onUpdateParametricBand,
        onResetEqualizer = onResetEqualizer,
        onApplyPreset = onApplyPreset,
        onSavePreset = onSavePreset,
        onUpdatePreset = onUpdatePreset,
        onRenamePreset = onRenamePreset,
        onDuplicatePreset = onDuplicatePreset,
        onExportPreset = onExportPreset,
        onImportPresetJson = onImportPresetJson,
        onClearTransferStatus = onClearTransferStatus,
        onDeletePreset = onDeletePreset,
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
        onDeleteEffectPreset = onDeleteEffectPreset,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun EffectsRackContent(
    uiState: AuralisUiState,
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
    onClearTransferStatus: () -> Unit,
    onDeleteEffectPreset: (String) -> Unit,
    headerContent: (@Composable () -> Unit)? = null,
    focusTarget: AudioStudioFocusTarget? = null,
    onConsumeFocusTarget: () -> Unit = {},
    onInteractiveDragChanged: (Boolean) -> Unit = {}
) {
    val fx = uiState.effects
    val mode = uiState.settings.controlMode
    val clipboardManager = LocalClipboardManager.current
    val uiConfig = LocalAuralisUiConfig.current
    val fxLayout = uiConfig.layoutFor(CustomizableScreenId.EFFECTS)

    var showSaveDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<EffectPreset?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<EffectPreset?>(null) }
    var exportedJsonPayload by remember { mutableStateOf<String?>(null) }
    var exportedPresetTitle by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }
    var forceDiagnosticsVisible by remember { mutableStateOf(false) }

    val stereoRequester = remember { BringIntoViewRequester() }
    val compressorRequester = remember { BringIntoViewRequester() }
    val reverbRequester = remember { BringIntoViewRequester() }
    val limiterRequester = remember { BringIntoViewRequester() }
    val diagnosticsRequester = remember { BringIntoViewRequester() }
    val effectPresetsRequester = remember { BringIntoViewRequester() }

    LaunchedEffect(focusTarget) {
        val target = focusTarget ?: return@LaunchedEffect
        if (target == AudioStudioFocusTarget.DIAGNOSTICS) {
            forceDiagnosticsVisible = true
        }
        delay(90L)
        val requester = when (target) {
            AudioStudioFocusTarget.STEREO_MATRIX -> stereoRequester
            AudioStudioFocusTarget.COMPRESSOR -> compressorRequester
            AudioStudioFocusTarget.REVERB -> reverbRequester
            AudioStudioFocusTarget.LIMITER -> limiterRequester
            AudioStudioFocusTarget.DIAGNOSTICS -> diagnosticsRequester
            AudioStudioFocusTarget.EFFECT_PRESETS -> effectPresetsRequester
            AudioStudioFocusTarget.NONE,
            AudioStudioFocusTarget.EQ_PRESETS -> null
        }
        if (requester != null) {
            runCatching { requester.bringIntoView() }
            onConsumeFocusTarget()
        }
    }

    Column {
        fxLayout.slots.forEach { slot ->
            AuralisSectionSlotWrapper(slot = slot) {
                when (slot.componentId) {
                    UiComponentId.FX_HEADER_AND_TABS -> headerContent?.invoke()

                    UiComponentId.FX_GAIN_STAGE -> {
                        if (mode != ControlMode.BASIC) {
                            PowerampHardwarePanel(contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Gain Stage",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        PowerampMetricBadge(
                                            text = "${formatSignedDb(fx.preampDb)} / ${formatSignedDb(fx.outputGainDb)}",
                                            highlighted = fx.preampDb != 0f || fx.outputGainDb != 0f
                                        )
                                    }
                                    TextButton(onClick = { onUpdateEffects { it.copy(preampDb = 0f, outputGainDb = 0f) } }) {
                                        Text("Reset", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                ResponsiveRotaryKnobRow(dialCount = 2, preferredSize = 72.dp) { itemModifier, knobSize ->
                                    RotaryKnob(
                                        label = "Preamp",
                                        value = fx.preampDb,
                                        valueRange = -12f..12f,
                                        defaultValue = 0f,
                                        size = knobSize,
                                        formattedValue = formatSignedDb(fx.preampDb),
                                        onValueChange = { v -> onUpdateEffects { it.copy(preampDb = roundOne(v)) } },
                                        onInteractiveDragChanged = onInteractiveDragChanged,
                                        modifier = itemModifier
                                    )
                                    RotaryKnob(
                                        label = "Output",
                                        value = fx.outputGainDb,
                                        valueRange = -24f..12f,
                                        defaultValue = 0f,
                                        size = knobSize,
                                        formattedValue = formatSignedDb(fx.outputGainDb),
                                        onValueChange = { v -> onUpdateEffects { it.copy(outputGainDb = roundOne(v)) } },
                                        onInteractiveDragChanged = onInteractiveDragChanged,
                                        modifier = itemModifier
                                    )
                                }
                            }
                        }
                    }

                    UiComponentId.FX_STEREO_MATRIX -> {
                        Box(modifier = Modifier.bringIntoViewRequester(stereoRequester)) {
                            PowerampHardwarePanel(
                                contentPadding = 14.dp,
                                highlighted = fx.stereoWidenerEnabled || fx.crossfeedEnabled || fx.monoSum
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Stereo Field & Matrix",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    TextButton(
                                        onClick = {
                                            onUpdateEffects {
                                                it.copy(
                                                    stereoWidenerEnabled = false,
                                                    stereoWidth = 1.0f,
                                                    stereoBalance = 0f,
                                                    leftChannelGainDb = 0f,
                                                    rightChannelGainDb = 0f,
                                                    swapChannels = false,
                                                    invertLeftPhase = false,
                                                    invertRightPhase = false,
                                                    monoSum = false,
                                                    crossfeedEnabled = false,
                                                    crossfeedAmount = 0.35f
                                                )
                                            }
                                        }
                                    ) { Text("Reset", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Stereo Widening (${String.format("%.2f", fx.stereoWidth)}x)",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    Switch(
                                        checked = fx.stereoWidenerEnabled,
                                        onCheckedChange = { enabled -> onUpdateEffects { it.copy(stereoWidenerEnabled = enabled) } }
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                if (mode == ControlMode.BASIC) {
                                    ResponsiveRotaryKnobRow(dialCount = 2, preferredSize = 68.dp) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Width",
                                            value = fx.stereoWidth,
                                            valueRange = 0f..2f,
                                            defaultValue = 1.0f,
                                            size = knobSize,
                                            formattedValue = "${String.format("%.2f", fx.stereoWidth)}x",
                                            onValueChange = { v -> onUpdateEffects { it.copy(stereoWidth = v) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Balance",
                                            value = fx.stereoBalance,
                                            valueRange = -1f..1f,
                                            defaultValue = 0f,
                                            size = knobSize,
                                            formattedValue = formatBalance(fx.stereoBalance),
                                            onValueChange = { v -> onUpdateEffects { it.copy(stereoBalance = v) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                    }
                                } else {
                                    ResponsiveRotaryKnobRow(dialCount = 3, preferredSize = 68.dp) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Width",
                                            value = fx.stereoWidth,
                                            valueRange = 0f..2f,
                                            defaultValue = 1.0f,
                                            size = knobSize,
                                            formattedValue = "${String.format("%.2f", fx.stereoWidth)}x",
                                            onValueChange = { v -> onUpdateEffects { it.copy(stereoWidth = v) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Balance",
                                            value = fx.stereoBalance,
                                            valueRange = -1f..1f,
                                            defaultValue = 0f,
                                            size = knobSize,
                                            formattedValue = formatBalance(fx.stereoBalance),
                                            onValueChange = { v -> onUpdateEffects { it.copy(stereoBalance = v) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Crossfeed",
                                            value = fx.crossfeedAmount,
                                            valueRange = 0f..1f,
                                            defaultValue = 0.35f,
                                            size = knobSize,
                                            formattedValue = if (fx.crossfeedEnabled) "${(fx.crossfeedAmount * 100).roundToInt()}%" else "Off",
                                            onValueChange = { v -> onUpdateEffects { it.copy(crossfeedAmount = v) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Headphone Crossfeed",
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        Switch(
                                            checked = fx.crossfeedEnabled,
                                            onCheckedChange = { enabled -> onUpdateEffects { it.copy(crossfeedEnabled = enabled) } }
                                        )
                                    }
                                }

                                if (mode == ControlMode.EXPERT) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                    Text("Per-Channel Calibration (Expert)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    ResponsiveRotaryKnobRow(dialCount = 2, preferredSize = 68.dp) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Left Trim",
                                            value = fx.leftChannelGainDb,
                                            valueRange = -12f..12f,
                                            defaultValue = 0f,
                                            size = knobSize,
                                            formattedValue = formatSignedDb(fx.leftChannelGainDb),
                                            onValueChange = { v -> onUpdateEffects { it.copy(leftChannelGainDb = roundOne(v)) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Right Trim",
                                            value = fx.rightChannelGainDb,
                                            valueRange = -12f..12f,
                                            defaultValue = 0f,
                                            size = knobSize,
                                            formattedValue = formatSignedDb(fx.rightChannelGainDb),
                                            onValueChange = { v -> onUpdateEffects { it.copy(rightChannelGainDb = roundOne(v)) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AuralisFilterPill(
                                            label = "Swap L/R",
                                            selected = fx.swapChannels,
                                            onClick = { onUpdateEffects { it.copy(swapChannels = !it.swapChannels) } }
                                        )
                                        AuralisFilterPill(
                                            label = "Invert L Ø",
                                            selected = fx.invertLeftPhase,
                                            onClick = { onUpdateEffects { it.copy(invertLeftPhase = !it.invertLeftPhase) } }
                                        )
                                        AuralisFilterPill(
                                            label = "Invert R Ø",
                                            selected = fx.invertRightPhase,
                                            onClick = { onUpdateEffects { it.copy(invertRightPhase = !it.invertRightPhase) } }
                                        )
                                        AuralisFilterPill(
                                            label = "Mono Sum",
                                            selected = fx.monoSum,
                                            onClick = { onUpdateEffects { it.copy(monoSum = !it.monoSum) } }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    UiComponentId.FX_COMPRESSOR -> {
                        Box(modifier = Modifier.bringIntoViewRequester(compressorRequester)) {
                            PowerampHardwarePanel(
                                contentPadding = 14.dp,
                                highlighted = fx.compressorEnabled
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
                                            text = "Dynamics Compressor",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${fx.compressorThresholdDb.roundToInt()} dB · ${String.format("%.1f", fx.compressorRatio)}:1 · ${fx.compressorDetectorMode.displayName}",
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
                                        TextButton(
                                            onClick = {
                                                onUpdateEffects {
                                                    it.copy(
                                                        compressorEnabled = false,
                                                        compressorThresholdDb = -18f,
                                                        compressorRatio = 3.0f,
                                                        compressorAttackMs = 10f,
                                                        compressorReleaseMs = 150f,
                                                        compressorKneeDb = 6f,
                                                        compressorMakeupGainDb = 0f,
                                                        compressorStereoLinked = true,
                                                        compressorDetectorMode = CompressorDetectorMode.RMS
                                                    )
                                                }
                                            }
                                        ) { Text("Reset", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                        Switch(
                                            checked = fx.compressorEnabled,
                                            onCheckedChange = { enabled -> onUpdateEffects { it.copy(compressorEnabled = enabled) } }
                                        )
                                    }
                                }

                                if (mode != ControlMode.BASIC) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ResponsiveRotaryKnobRow(dialCount = 3, preferredSize = 68.dp) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Threshold",
                                            value = fx.compressorThresholdDb,
                                            valueRange = -48f..0f,
                                            defaultValue = -18f,
                                            size = knobSize,
                                            formattedValue = "${fx.compressorThresholdDb.roundToInt()} dB",
                                            onValueChange = { v -> onUpdateEffects { it.copy(compressorThresholdDb = roundOne(v)) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Ratio",
                                            value = fx.compressorRatio,
                                            valueRange = 1f..20f,
                                            defaultValue = 3.0f,
                                            size = knobSize,
                                            formattedValue = "${String.format("%.1f", fx.compressorRatio)}:1",
                                            onValueChange = { v -> onUpdateEffects { it.copy(compressorRatio = roundOne(v)) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Makeup",
                                            value = fx.compressorMakeupGainDb,
                                            valueRange = -6f..24f,
                                            defaultValue = 0f,
                                            size = knobSize,
                                            formattedValue = formatSignedDb(fx.compressorMakeupGainDb),
                                            onValueChange = { v -> onUpdateEffects { it.copy(compressorMakeupGainDb = roundOne(v)) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                    }
                                }

                                if (mode == ControlMode.EXPERT) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    ResponsiveRotaryKnobRow(dialCount = 3, preferredSize = 68.dp) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Attack",
                                            value = fx.compressorAttackMs,
                                            valueRange = 0.5f..100f,
                                            defaultValue = 10f,
                                            size = knobSize,
                                            logarithmic = true,
                                            formattedValue = "${String.format("%.1f", fx.compressorAttackMs)} ms",
                                            onValueChange = { v -> onUpdateEffects { it.copy(compressorAttackMs = roundOne(v)) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Release",
                                            value = fx.compressorReleaseMs,
                                            valueRange = 20f..1000f,
                                            defaultValue = 150f,
                                            size = knobSize,
                                            logarithmic = true,
                                            formattedValue = "${fx.compressorReleaseMs.roundToInt()} ms",
                                            onValueChange = { v -> onUpdateEffects { it.copy(compressorReleaseMs = v.roundToInt().toFloat()) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Knee",
                                            value = fx.compressorKneeDb,
                                            valueRange = 0f..18f,
                                            defaultValue = 6f,
                                            size = knobSize,
                                            formattedValue = "${fx.compressorKneeDb.roundToInt()} dB",
                                            onValueChange = { v -> onUpdateEffects { it.copy(compressorKneeDb = roundOne(v)) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Stereo Link (Sidechain)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        Switch(
                                            checked = fx.compressorStereoLinked,
                                            onCheckedChange = { linked -> onUpdateEffects { it.copy(compressorStereoLinked = linked) } }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CompressorDetectorMode.entries.forEach { det ->
                                            AuralisFilterPill(
                                                label = "${det.displayName} Detector",
                                                selected = fx.compressorDetectorMode == det,
                                                onClick = { onUpdateEffects { it.copy(compressorDetectorMode = det) } }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    UiComponentId.FX_REVERB -> {
                        Box(modifier = Modifier.bringIntoViewRequester(reverbRequester)) {
                            PowerampHardwarePanel(
                                contentPadding = 14.dp,
                                highlighted = fx.reverbEnabled
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Algorithmic Reverb",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = {
                                                onUpdateEffects {
                                                    it.copy(
                                                        reverbEnabled = false,
                                                        reverbPreset = ReverbPreset.NONE,
                                                        reverbRoomSize = 0.45f,
                                                        reverbDecaySeconds = 1.4f,
                                                        reverbDamping = 0.4f,
                                                        reverbWetMix = 0.25f,
                                                        reverbDryLevel = 0.9f,
                                                        reverbPreDelayMs = 14f
                                                    )
                                                }
                                            }
                                        ) { Text("Reset", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                        Switch(
                                            checked = fx.reverbEnabled,
                                            onCheckedChange = { enabled ->
                                                onUpdateEffects {
                                                    it.copy(
                                                        reverbEnabled = enabled,
                                                        reverbPreset = if (!enabled) ReverbPreset.NONE
                                                        else if (it.reverbPreset == ReverbPreset.NONE) ReverbPreset.STUDIO
                                                        else it.reverbPreset
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ReverbPreset.entries.forEach { preset ->
                                        AuralisFilterPill(
                                            label = preset.displayName,
                                            selected = fx.reverbPreset == preset,
                                            onClick = { onSelectReverbPreset(preset) }
                                        )
                                    }
                                }

                                if (mode != ControlMode.BASIC) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    ResponsiveRotaryKnobRow(dialCount = 3, preferredSize = 68.dp) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Wet",
                                            value = fx.reverbWetMix,
                                            valueRange = 0f..1f,
                                            defaultValue = 0.25f,
                                            size = knobSize,
                                            formattedValue = "${(fx.reverbWetMix * 100).roundToInt()}%",
                                            onValueChange = { v -> onUpdateEffects { it.copy(reverbWetMix = v, reverbPreset = ReverbPreset.CUSTOM) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Dry",
                                            value = fx.reverbDryLevel,
                                            valueRange = 0f..1f,
                                            defaultValue = 0.9f,
                                            size = knobSize,
                                            formattedValue = "${(fx.reverbDryLevel * 100).roundToInt()}%",
                                            onValueChange = { v -> onUpdateEffects { it.copy(reverbDryLevel = v, reverbPreset = ReverbPreset.CUSTOM) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Room",
                                            value = fx.reverbRoomSize,
                                            valueRange = 0f..1f,
                                            defaultValue = 0.45f,
                                            size = knobSize,
                                            formattedValue = "${(fx.reverbRoomSize * 100).roundToInt()}%",
                                            onValueChange = { v -> onUpdateEffects { it.copy(reverbRoomSize = v, reverbPreset = ReverbPreset.CUSTOM) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                    }
                                }

                                if (mode == ControlMode.EXPERT) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    ResponsiveRotaryKnobRow(dialCount = 3, preferredSize = 68.dp) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Decay",
                                            value = fx.reverbDecaySeconds,
                                            valueRange = 0.2f..6.0f,
                                            defaultValue = 1.4f,
                                            size = knobSize,
                                            formattedValue = "${String.format("%.1f", fx.reverbDecaySeconds)} s",
                                            onValueChange = { v -> onUpdateEffects { it.copy(reverbDecaySeconds = roundOne(v), reverbPreset = ReverbPreset.CUSTOM) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Damping",
                                            value = fx.reverbDamping,
                                            valueRange = 0f..1f,
                                            defaultValue = 0.4f,
                                            size = knobSize,
                                            formattedValue = "${(fx.reverbDamping * 100).roundToInt()}%",
                                            onValueChange = { v -> onUpdateEffects { it.copy(reverbDamping = v, reverbPreset = ReverbPreset.CUSTOM) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Pre-Delay",
                                            value = fx.reverbPreDelayMs,
                                            valueRange = 0f..120f,
                                            defaultValue = 14f,
                                            size = knobSize,
                                            formattedValue = "${fx.reverbPreDelayMs.roundToInt()} ms",
                                            onValueChange = { v -> onUpdateEffects { it.copy(reverbPreDelayMs = v.roundToInt().toFloat(), reverbPreset = ReverbPreset.CUSTOM) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                    }
                                }
                            }
                        }
                    }

                    UiComponentId.FX_LIMITER -> {
                        Box(modifier = Modifier.bringIntoViewRequester(limiterRequester)) {
                            PowerampHardwarePanel(
                                contentPadding = 14.dp,
                                highlighted = fx.limiterEnabled
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Brickwall Limiter (${String.format("%.1f", fx.limiterCeilingDb)} dBFS)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = {
                                                onUpdateEffects {
                                                    it.copy(limiterEnabled = true, limiterCeilingDb = -0.3f, limiterReleaseMs = 50f)
                                                }
                                            }
                                        ) { Text("Reset", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                        Switch(
                                            checked = fx.limiterEnabled,
                                            onCheckedChange = { enabled -> onUpdateEffects { it.copy(limiterEnabled = enabled) } }
                                        )
                                    }
                                }
                                if (mode == ControlMode.EXPERT) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ResponsiveRotaryKnobRow(dialCount = 2, preferredSize = 68.dp) { itemModifier, knobSize ->
                                        RotaryKnob(
                                            label = "Ceiling",
                                            value = fx.limiterCeilingDb,
                                            valueRange = -6.0f..-0.1f,
                                            defaultValue = -0.3f,
                                            size = knobSize,
                                            formattedValue = "${String.format("%.1f", fx.limiterCeilingDb)} dB",
                                            onValueChange = { v -> onUpdateEffects { it.copy(limiterCeilingDb = roundOne(v)) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                        RotaryKnob(
                                            label = "Release",
                                            value = fx.limiterReleaseMs,
                                            valueRange = 10f..300f,
                                            defaultValue = 50f,
                                            size = knobSize,
                                            formattedValue = "${fx.limiterReleaseMs.roundToInt()} ms",
                                            onValueChange = { v -> onUpdateEffects { it.copy(limiterReleaseMs = v.roundToInt().toFloat()) } },
                                            onInteractiveDragChanged = onInteractiveDragChanged,
                                            modifier = itemModifier
                                        )
                                    }
                                }
                            }
                        }
                    }

                    UiComponentId.FX_DIAGNOSTICS -> {
                        if (mode == ControlMode.EXPERT || forceDiagnosticsVisible) {
                            val diag = uiState.effectsDiagnostics
                            Box(modifier = Modifier.bringIntoViewRequester(diagnosticsRequester)) {
                                PowerampHardwarePanel(contentPadding = 14.dp) {
                                    Text("Live Effects DSP Diagnostics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Format: ${diag.sampleRateHz} Hz · ${diag.channelCount}ch · ${diag.encodingLabel}\n" +
                                            "Peak Output: ${String.format("%.1f", diag.peakOutputDb)} dBFS · Limiter GR: ${String.format("%.2f", diag.limiterGainReductionDb)} dB\n" +
                                            "Safety Guard: -0.15 dBFS active · Stages: ${if (diag.activeStages.isEmpty()) "Bypassed" else diag.activeStages.joinToString(" -> ")}",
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

                    UiComponentId.FX_PRESET_MANAGER -> {
                        Column(
                            modifier = Modifier.bringIntoViewRequester(effectPresetsRequester),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PowerampHardwarePanel(contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Effect Presets (${uiState.effectPresets.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = { showImportDialog = true }) {
                                            Text("Import", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(onClick = { showSaveDialog = true }) {
                                            Text("Save New", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                        }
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

                                uiState.effectPresets.forEach { preset ->
                                    val isSelected = preset.id == fx.activeEffectPresetId
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        else MaterialTheme.colorScheme.background,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            Brush.linearGradient(
                                                colors = if (isSelected) {
                                                    listOf(
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.84f),
                                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.50f)
                                                    )
                                                } else {
                                                    listOf(
                                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.42f),
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                                    )
                                                }
                                            )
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
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (preset.isBuiltIn) "Built-in" else "Custom",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = { onDuplicateEffectPreset(preset.id) }) {
                                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        exportedPresetTitle = preset.name
                                                        onExportEffectPreset(preset.id) { json -> exportedJsonPayload = json }
                                                    }
                                                ) {
                                                    Icon(Icons.Outlined.Download, contentDescription = "Export JSON", modifier = Modifier.size(18.dp))
                                                }
                                                if (!preset.isBuiltIn) {
                                                    IconButton(onClick = { onUpdateEffectPreset(preset.id) }) {
                                                        Icon(Icons.Outlined.Save, contentDescription = "Save overwrite", modifier = Modifier.size(18.dp))
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            renameTarget = preset
                                                            renameInput = preset.name
                                                        }
                                                    ) {
                                                        Icon(Icons.Outlined.Edit, contentDescription = "Rename", modifier = Modifier.size(18.dp))
                                                    }
                                                    IconButton(onClick = { deleteTarget = preset }) {
                                                        Icon(
                                                            Icons.Outlined.Delete,
                                                            contentDescription = "Delete",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                OutlinedButton(onClick = { onApplyEffectPreset(preset) }) {
                                                    Text(
                                                        text = if (isSelected) "Active" else "Apply",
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

                            OutlinedButton(
                                onClick = onResetEffects,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Reset Effects to Defaults", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    else -> Unit
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Effect Preset") },
            text = {
                OutlinedTextField(
                    value = newPresetName,
                    onValueChange = { newPresetName = it },
                    label = { Text("Preset name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPresetName.isNotBlank()) {
                            onSaveEffectPreset(newPresetName)
                            newPresetName = ""
                            showSaveDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Effect Preset") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("New name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renameInput.isNotBlank()) {
                            onRenameEffectPreset(target.id, renameInput)
                            renameTarget = null
                        }
                    }
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Effect Preset") },
            text = { Text("Delete custom effect preset \"${target.name}\"? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEffectPreset(target.id)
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
            title = { Text("Export Effect Preset: $exportedPresetTitle") },
            text = {
                OutlinedTextField(
                    value = payload,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 8,
                    label = { Text("Auralis Effect Preset JSON") },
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
            title = { Text("Import Effect Preset JSON") },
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
                            onImportEffectPresetJson(importJsonInput)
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
}

private fun roundOne(v: Float): Float = (v * 10f).roundToInt() / 10f

private fun formatSignedDb(v: Float): String {
    val r = roundOne(v)
    return if (r > 0f) "+${String.format("%.1f", r)} dB" else "${String.format("%.1f", r)} dB"
}

private fun formatBalance(balance: Float): String = when {
    balance < -0.04f -> "L ${(-balance * 100).roundToInt()}%"
    balance > 0.04f -> "R ${(balance * 100).roundToInt()}%"
    else -> "Center"
}
