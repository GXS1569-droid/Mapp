package com.auralis.audio.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.CompressorDetectorMode
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.ModuleStatus
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.ui.components.ControlModeSelector
import com.auralis.audio.ui.components.FoundationNoticeBanner
import com.auralis.audio.ui.components.RotaryKnob
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffectsScreen(
    uiState: AuralisUiState,
    onSelectControlMode: (ControlMode) -> Unit,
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
    val fx = uiState.effects
    val mode = uiState.settings.controlMode
    val activePreset = uiState.effectPresets.firstOrNull { it.id == fx.activeEffectPresetId }
    val clipboardManager = LocalClipboardManager.current

    var showSaveDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<EffectPreset?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var exportedJsonPayload by remember { mutableStateOf<String?>(null) }
    var exportedPresetTitle by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FoundationNoticeBanner(
            moduleTitle = "Audio Effects Engine",
            status = if (fx.isDspEngineActive) ModuleStatus.FOUNDATION_READY else ModuleStatus.INTERFACE_DEFINED,
            detail = if (fx.isDspEngineActive) {
                "AuralisEffectsAudioProcessor executes real-time PCM Preamp, Bass/Treble shelves, " +
                    "M/S Stereo Matrix, Crossfeed, Soft-Knee Compressor, Schroeder Reverb, Limiter, and Output Gain " +
                    "after the EQ stage in Media3."
            } else {
                "Real-time PCM Effects AudioProcessor is ready; awaiting Media3 playback session attachment."
            }
        )

        SectionSurfaceCard {
            ControlModeSelector(
                selectedMode = mode,
                onSelectMode = onSelectControlMode
            )
        }

        // Master Bypass & Input/Output Gain Stage
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Effects Master Engine", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (fx.effectsMasterEnabled) {
                            "Active · ${activePreset?.name ?: "Custom Chain"}"
                        } else {
                            "Bypassed"
                        },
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

            if (mode != ControlMode.BASIC) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gain Stage", style = MaterialTheme.typography.bodyMedium)
                    TextButton(
                        onClick = { onUpdateEffects { it.copy(preampDb = 0f, outputGainDb = 0f) } }
                    ) {
                        Text("Reset")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Preamp",
                        value = fx.preampDb,
                        valueRange = -12f..12f,
                        defaultValue = 0f,
                        formattedValue = formatSignedDb(fx.preampDb),
                        onValueChange = { v -> onUpdateEffects { it.copy(preampDb = roundOne(v)) } }
                    )
                    RotaryKnob(
                        label = "Output Gain",
                        value = fx.outputGainDb,
                        valueRange = -24f..12f,
                        defaultValue = 0f,
                        formattedValue = formatSignedDb(fx.outputGainDb),
                        onValueChange = { v -> onUpdateEffects { it.copy(outputGainDb = roundOne(v)) } }
                    )
                }
            }
        }

        // Bass & Treble Enhancement
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tone Enhancement", style = MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = {
                        onUpdateEffects {
                            it.copy(
                                bassBoostEnabled = false,
                                bassBoostStrength = 0f,
                                bassCenterFreqHz = 85f,
                                trebleBoostEnabled = false,
                                trebleBoostStrength = 0f,
                                trebleCenterFreqHz = 9500f
                            )
                        }
                    }
                ) {
                    Text("Reset")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bass Enhancement", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = fx.bassBoostEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateEffects { it.copy(bassBoostEnabled = enabled) }
                    }
                )
            }
            if (mode == ControlMode.BASIC) {
                Slider(
                    value = fx.bassBoostStrength,
                    onValueChange = { v -> onUpdateEffects { it.copy(bassBoostStrength = v) } },
                    valueRange = 0f..1f,
                    enabled = fx.bassBoostEnabled
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Bass Boost",
                        value = fx.bassBoostStrength,
                        valueRange = 0f..1f,
                        defaultValue = 0f,
                        formattedValue = "${(fx.bassBoostStrength * 100).roundToInt()}%",
                        onValueChange = { v -> onUpdateEffects { it.copy(bassBoostStrength = v) } }
                    )
                    if (mode == ControlMode.EXPERT) {
                        RotaryKnob(
                            label = "Bass Freq",
                            value = fx.bassCenterFreqHz,
                            valueRange = 40f..160f,
                            defaultValue = 85f,
                            formattedValue = "${fx.bassCenterFreqHz.roundToInt()} Hz",
                            onValueChange = { v -> onUpdateEffects { it.copy(bassCenterFreqHz = v.roundToInt().toFloat()) } }
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Treble Enhancement", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = fx.trebleBoostEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateEffects { it.copy(trebleBoostEnabled = enabled) }
                    }
                )
            }
            if (mode == ControlMode.BASIC) {
                Slider(
                    value = fx.trebleBoostStrength,
                    onValueChange = { v -> onUpdateEffects { it.copy(trebleBoostStrength = v) } },
                    valueRange = 0f..1f,
                    enabled = fx.trebleBoostEnabled
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Treble Boost",
                        value = fx.trebleBoostStrength,
                        valueRange = 0f..1f,
                        defaultValue = 0f,
                        formattedValue = "${(fx.trebleBoostStrength * 100).roundToInt()}%",
                        onValueChange = { v -> onUpdateEffects { it.copy(trebleBoostStrength = v) } }
                    )
                    if (mode == ControlMode.EXPERT) {
                        RotaryKnob(
                            label = "Treble Freq",
                            value = fx.trebleCenterFreqHz,
                            valueRange = 4000f..16000f,
                            defaultValue = 9500f,
                            logarithmic = true,
                            formattedValue = "${String.format("%.1f", fx.trebleCenterFreqHz / 1000f)} kHz",
                            onValueChange = { v -> onUpdateEffects { it.copy(trebleCenterFreqHz = v.roundToInt().toFloat()) } }
                        )
                    }
                }
            }
        }

        // Stereo Widening, Balance & Channel Controls
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stereo Field & Channel Matrix", style = MaterialTheme.typography.titleMedium)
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
                ) {
                    Text("Reset")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stereo Widening (${String.format("%.2f", fx.stereoWidth)}x)")
                Switch(
                    checked = fx.stereoWidenerEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateEffects { it.copy(stereoWidenerEnabled = enabled) }
                    }
                )
            }

            if (mode == ControlMode.BASIC) {
                Slider(
                    value = fx.stereoWidth,
                    onValueChange = { v -> onUpdateEffects { it.copy(stereoWidth = v) } },
                    valueRange = 0f..2f,
                    enabled = fx.stereoWidenerEnabled
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Stereo Balance", style = MaterialTheme.typography.bodyMedium)
                    Text(formatBalance(fx.stereoBalance), style = MaterialTheme.typography.labelMedium)
                }
                Slider(
                    value = fx.stereoBalance,
                    onValueChange = { v -> onUpdateEffects { it.copy(stereoBalance = v) } },
                    valueRange = -1f..1f
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Width",
                        value = fx.stereoWidth,
                        valueRange = 0f..2f,
                        defaultValue = 1.0f,
                        formattedValue = "${String.format("%.2f", fx.stereoWidth)}x",
                        onValueChange = { v -> onUpdateEffects { it.copy(stereoWidth = v) } }
                    )
                    RotaryKnob(
                        label = "Balance",
                        value = fx.stereoBalance,
                        valueRange = -1f..1f,
                        defaultValue = 0f,
                        formattedValue = formatBalance(fx.stereoBalance),
                        onValueChange = { v -> onUpdateEffects { it.copy(stereoBalance = v) } }
                    )
                    RotaryKnob(
                        label = "Crossfeed",
                        value = fx.crossfeedAmount,
                        valueRange = 0f..1f,
                        defaultValue = 0.35f,
                        formattedValue = if (fx.crossfeedEnabled) "${(fx.crossfeedAmount * 100).roundToInt()}%" else "Off",
                        onValueChange = { v -> onUpdateEffects { it.copy(crossfeedAmount = v) } }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Headphone Crossfeed", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = fx.crossfeedEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateEffects { it.copy(crossfeedEnabled = enabled) }
                        }
                    )
                }
            }

            if (mode == ControlMode.EXPERT) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                Text("Per-Channel Calibration (Expert)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Left Trim",
                        value = fx.leftChannelGainDb,
                        valueRange = -12f..12f,
                        defaultValue = 0f,
                        formattedValue = formatSignedDb(fx.leftChannelGainDb),
                        onValueChange = { v -> onUpdateEffects { it.copy(leftChannelGainDb = roundOne(v)) } }
                    )
                    RotaryKnob(
                        label = "Right Trim",
                        value = fx.rightChannelGainDb,
                        valueRange = -12f..12f,
                        defaultValue = 0f,
                        formattedValue = formatSignedDb(fx.rightChannelGainDb),
                        onValueChange = { v -> onUpdateEffects { it.copy(rightChannelGainDb = roundOne(v)) } }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = fx.swapChannels,
                        onClick = { onUpdateEffects { it.copy(swapChannels = !it.swapChannels) } },
                        label = { Text("Swap L/R") }
                    )
                    FilterChip(
                        selected = fx.invertLeftPhase,
                        onClick = { onUpdateEffects { it.copy(invertLeftPhase = !it.invertLeftPhase) } },
                        label = { Text("Invert L Ø") }
                    )
                    FilterChip(
                        selected = fx.invertRightPhase,
                        onClick = { onUpdateEffects { it.copy(invertRightPhase = !it.invertRightPhase) } },
                        label = { Text("Invert R Ø") }
                    )
                    FilterChip(
                        selected = fx.monoSum,
                        onClick = { onUpdateEffects { it.copy(monoSum = !it.monoSum) } },
                        label = { Text("Mono Sum") }
                    )
                }
            }
        }

        // Dynamics Compressor
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dynamics Compressor", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${fx.compressorThresholdDb.roundToInt()} dB · ${String.format("%.1f", fx.compressorRatio)}:1 · ${fx.compressorDetectorMode.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    ) {
                        Text("Reset")
                    }
                    Switch(
                        checked = fx.compressorEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateEffects { it.copy(compressorEnabled = enabled) }
                        }
                    )
                }
            }

            if (mode != ControlMode.BASIC) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Threshold",
                        value = fx.compressorThresholdDb,
                        valueRange = -48f..0f,
                        defaultValue = -18f,
                        formattedValue = "${fx.compressorThresholdDb.roundToInt()} dB",
                        onValueChange = { v -> onUpdateEffects { it.copy(compressorThresholdDb = roundOne(v)) } }
                    )
                    RotaryKnob(
                        label = "Ratio",
                        value = fx.compressorRatio,
                        valueRange = 1f..20f,
                        defaultValue = 3.0f,
                        formattedValue = "${String.format("%.1f", fx.compressorRatio)}:1",
                        onValueChange = { v -> onUpdateEffects { it.copy(compressorRatio = roundOne(v)) } }
                    )
                    RotaryKnob(
                        label = "Makeup",
                        value = fx.compressorMakeupGainDb,
                        valueRange = -6f..24f,
                        defaultValue = 0f,
                        formattedValue = formatSignedDb(fx.compressorMakeupGainDb),
                        onValueChange = { v -> onUpdateEffects { it.copy(compressorMakeupGainDb = roundOne(v)) } }
                    )
                }
            }

            if (mode == ControlMode.EXPERT) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Attack",
                        value = fx.compressorAttackMs,
                        valueRange = 0.5f..100f,
                        defaultValue = 10f,
                        logarithmic = true,
                        formattedValue = "${String.format("%.1f", fx.compressorAttackMs)} ms",
                        onValueChange = { v -> onUpdateEffects { it.copy(compressorAttackMs = roundOne(v)) } }
                    )
                    RotaryKnob(
                        label = "Release",
                        value = fx.compressorReleaseMs,
                        valueRange = 20f..1000f,
                        defaultValue = 150f,
                        logarithmic = true,
                        formattedValue = "${fx.compressorReleaseMs.roundToInt()} ms",
                        onValueChange = { v -> onUpdateEffects { it.copy(compressorReleaseMs = v.roundToInt().toFloat()) } }
                    )
                    RotaryKnob(
                        label = "Knee",
                        value = fx.compressorKneeDb,
                        valueRange = 0f..18f,
                        defaultValue = 6f,
                        formattedValue = "${fx.compressorKneeDb.roundToInt()} dB",
                        onValueChange = { v -> onUpdateEffects { it.copy(compressorKneeDb = roundOne(v)) } }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Stereo Link (Sidechain)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = fx.compressorStereoLinked,
                        onCheckedChange = { linked ->
                            onUpdateEffects { it.copy(compressorStereoLinked = linked) }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompressorDetectorMode.entries.forEach { det ->
                        FilterChip(
                            selected = fx.compressorDetectorMode == det,
                            onClick = { onUpdateEffects { it.copy(compressorDetectorMode = det) } },
                            label = { Text("${det.displayName} Detector") }
                        )
                    }
                }
            }
        }

        // Algorithmic Reverb
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Algorithmic Reverb", style = MaterialTheme.typography.titleMedium)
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
                    ) {
                        Text("Reset")
                    }
                    Switch(
                        checked = fx.reverbEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateEffects {
                                it.copy(
                                    reverbEnabled = enabled,
                                    reverbPreset = if (!enabled) ReverbPreset.NONE else if (it.reverbPreset == ReverbPreset.NONE) ReverbPreset.STUDIO else it.reverbPreset
                                )
                            }
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReverbPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = fx.reverbPreset == preset,
                        onClick = { onSelectReverbPreset(preset) },
                        label = { Text(preset.displayName) }
                    )
                }
            }

            if (mode != ControlMode.BASIC) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Wet Level",
                        value = fx.reverbWetMix,
                        valueRange = 0f..1f,
                        defaultValue = 0.25f,
                        formattedValue = "${(fx.reverbWetMix * 100).roundToInt()}%",
                        onValueChange = { v -> onUpdateEffects { it.copy(reverbWetMix = v, reverbPreset = ReverbPreset.CUSTOM) } }
                    )
                    RotaryKnob(
                        label = "Dry Level",
                        value = fx.reverbDryLevel,
                        valueRange = 0f..1f,
                        defaultValue = 0.9f,
                        formattedValue = "${(fx.reverbDryLevel * 100).roundToInt()}%",
                        onValueChange = { v -> onUpdateEffects { it.copy(reverbDryLevel = v, reverbPreset = ReverbPreset.CUSTOM) } }
                    )
                    RotaryKnob(
                        label = "Room Size",
                        value = fx.reverbRoomSize,
                        valueRange = 0f..1f,
                        defaultValue = 0.45f,
                        formattedValue = "${(fx.reverbRoomSize * 100).roundToInt()}%",
                        onValueChange = { v -> onUpdateEffects { it.copy(reverbRoomSize = v, reverbPreset = ReverbPreset.CUSTOM) } }
                    )
                }
            }

            if (mode == ControlMode.EXPERT) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Decay",
                        value = fx.reverbDecaySeconds,
                        valueRange = 0.2f..6.0f,
                        defaultValue = 1.4f,
                        formattedValue = "${String.format("%.1f", fx.reverbDecaySeconds)} s",
                        onValueChange = { v -> onUpdateEffects { it.copy(reverbDecaySeconds = roundOne(v), reverbPreset = ReverbPreset.CUSTOM) } }
                    )
                    RotaryKnob(
                        label = "Damping",
                        value = fx.reverbDamping,
                        valueRange = 0f..1f,
                        defaultValue = 0.4f,
                        formattedValue = "${(fx.reverbDamping * 100).roundToInt()}%",
                        onValueChange = { v -> onUpdateEffects { it.copy(reverbDamping = v, reverbPreset = ReverbPreset.CUSTOM) } }
                    )
                    RotaryKnob(
                        label = "Pre-Delay",
                        value = fx.reverbPreDelayMs,
                        valueRange = 0f..120f,
                        defaultValue = 14f,
                        formattedValue = "${fx.reverbPreDelayMs.roundToInt()} ms",
                        onValueChange = { v -> onUpdateEffects { it.copy(reverbPreDelayMs = v.roundToInt().toFloat(), reverbPreset = ReverbPreset.CUSTOM) } }
                    )
                }
            }
        }

        // Peak Limiter
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Brickwall Limiter (${String.format("%.1f", fx.limiterCeilingDb)} dBFS)", modifier = Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            onUpdateEffects {
                                it.copy(
                                    limiterEnabled = true,
                                    limiterCeilingDb = -0.3f,
                                    limiterReleaseMs = 50f
                                )
                            }
                        }
                    ) {
                        Text("Reset")
                    }
                    Switch(
                        checked = fx.limiterEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateEffects { it.copy(limiterEnabled = enabled) }
                        }
                    )
                }
            }
            if (mode == ControlMode.EXPERT) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RotaryKnob(
                        label = "Ceiling",
                        value = fx.limiterCeilingDb,
                        valueRange = -6.0f..-0.1f,
                        defaultValue = -0.3f,
                        formattedValue = "${String.format("%.1f", fx.limiterCeilingDb)} dB",
                        onValueChange = { v -> onUpdateEffects { it.copy(limiterCeilingDb = roundOne(v)) } }
                    )
                    RotaryKnob(
                        label = "Release",
                        value = fx.limiterReleaseMs,
                        valueRange = 10f..300f,
                        defaultValue = 50f,
                        formattedValue = "${fx.limiterReleaseMs.roundToInt()} ms",
                        onValueChange = { v -> onUpdateEffects { it.copy(limiterReleaseMs = v.roundToInt().toFloat()) } }
                    )
                }
            }
        }

        if (mode == ControlMode.EXPERT) {
            val diag = uiState.effectsDiagnostics
            SectionSurfaceCard {
                Text("Live Effects DSP Diagnostics (Expert)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Format: ${diag.sampleRateHz} Hz · ${diag.channelCount}ch · ${diag.encodingLabel}\n" +
                        "Active Stages: ${if (diag.activeStages.isEmpty()) "Bypassed" else diag.activeStages.joinToString(" -> ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Effect Preset Manager (Create, Apply, Update, Rename, Duplicate, Export/Import, Delete)
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Effect Presets", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { showImportDialog = true }) {
                        Text("Import")
                    }
                    OutlinedButton(onClick = { showSaveDialog = true }) {
                        Text("Save New")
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
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClearTransferStatus) {
                        Text("Dismiss")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            uiState.effectPresets.forEach { preset ->
                val isSelected = preset.id == fx.activeEffectPresetId
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (preset.isBuiltIn) "Built-in" else "Custom",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onApplyEffectPreset(preset) }) {
                            Text(if (isSelected) "Active" else "Apply")
                        }
                        TextButton(onClick = { onDuplicateEffectPreset(preset.id) }) {
                            Text("Dup")
                        }
                        TextButton(
                            onClick = {
                                exportedPresetTitle = preset.name
                                onExportEffectPreset(preset.id) { json ->
                                    exportedJsonPayload = json
                                }
                            }
                        ) {
                            Text("Export")
                        }
                        if (!preset.isBuiltIn) {
                            TextButton(onClick = { onUpdateEffectPreset(preset.id) }) {
                                Text("Save")
                            }
                            TextButton(onClick = {
                                renameTarget = preset
                                renameInput = preset.name
                            }) {
                                Text("Rename")
                            }
                            TextButton(onClick = { onDeleteEffectPreset(preset.id) }) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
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
            Text("Reset Effects to Defaults")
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
