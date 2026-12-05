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
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.OscilloscopeBackgroundTheme
import com.auralis.audio.domain.model.OscilloscopeChannelDisplay
import com.auralis.audio.domain.model.OscilloscopeColorPreset
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.OscilloscopeTelemetry
import com.auralis.audio.domain.model.OscilloscopeTriggerSlope
import com.auralis.audio.domain.model.OscilloscopeTriggerSource
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisTouchTarget
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun OscilloscopeTelemetryBar(
    mode: VisualizationEngineMode,
    settings: OscilloscopeSettings,
    telemetry: OscilloscopeTelemetry,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryReadoutBox(
                label = "PEAK L / R",
                value = "${formatDbfs(telemetry.peakLeft)} / ${formatDbfs(telemetry.peakRight)}",
                modifier = Modifier.weight(1f)
            )
            TelemetryReadoutBox(
                label = "RMS L / R",
                value = "${formatDbfs(telemetry.rmsLeft)} / ${formatDbfs(telemetry.rmsRight)}",
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (mode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
                val isAdapted = telemetry.effectiveTimebaseMsPerDiv > 0f &&
                    kotlin.math.abs(telemetry.effectiveTimebaseMsPerDiv - settings.timebaseMsPerDiv) > 0.1f
                val shownTb = if (isAdapted) telemetry.effectiveTimebaseMsPerDiv else settings.timebaseMsPerDiv
                val tbSuffix = if (isAdapted) " (adapted)" else ""
                TelemetryReadoutBox(
                    label = "TRIGGER",
                    value = if (telemetry.triggered) {
                        "LOCK · ${settings.triggerSlope.displayName}"
                    } else {
                        "AUTO · ${settings.triggerSource.displayName}"
                    },
                    accentHighlight = telemetry.triggered,
                    modifier = Modifier.weight(1f)
                )
                TelemetryReadoutBox(
                    label = "TIMEBASE / FREQ",
                    value = if (telemetry.estimatedFreqHz >= 15f) {
                        "${formatMs(shownTb)}/div$tbSuffix · ${telemetry.estimatedFreqHz.roundToInt()} Hz"
                    } else {
                        "${formatMs(shownTb)}/div$tbSuffix · ${telemetry.sampleRateHz / 1000} kHz"
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                TelemetryReadoutBox(
                    label = "STEREO PHASE",
                    value = "${String.format("%+.2f", telemetry.stereoCorrelation)} (${phaseLabel(telemetry.stereoCorrelation)})",
                    accentHighlight = telemetry.stereoCorrelation >= 0f,
                    modifier = Modifier.weight(1f)
                )
                TelemetryReadoutBox(
                    label = "XY GAIN / RATE",
                    value = "${String.format("%.2f", settings.xyGain)}x · ${telemetry.sampleRateHz / 1000} kHz",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (mode == VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE) {
            val normalizedCorr = ((telemetry.stereoCorrelation + 1f) * 0.5f).coerceIn(0f, 1f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("-1.0 Out-of-Phase", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Correlation Meter", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("+1.0 Mono", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LinearProgressIndicator(
                    progress = { normalizedCorr },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassicOscilloscopeControlsCard(
    settings: OscilloscopeSettings,
    controlMode: ControlMode,
    onUpdateSettings: (OscilloscopeSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Classic Oscilloscope (X-T)", style = MaterialTheme.typography.titleMedium)

        // Timebase quick chips + continuous slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Timebase", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${formatMs(settings.timebaseMsPerDiv)} / div",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OscilloscopeSettings.PRESET_TIMEBASES_MS.forEach { tb ->
                val selected = kotlin.math.abs(settings.timebaseMsPerDiv - tb) < 0.05f
                AuralisFilterPill(
                    label = formatMs(tb),
                    selected = selected,
                    onClick = { onUpdateSettings(settings.copy(timebaseMsPerDiv = tb)) }
                )
            }
        }
        Slider(
            value = settings.timebaseMsPerDiv.coerceIn(
                OscilloscopeSettings.MIN_TIMEBASE_MS_PER_DIV,
                OscilloscopeSettings.MAX_TIMEBASE_MS_PER_DIV
            ),
            onValueChange = { onUpdateSettings(settings.copy(timebaseMsPerDiv = it)) },
            valueRange = OscilloscopeSettings.MIN_TIMEBASE_MS_PER_DIV..OscilloscopeSettings.MAX_TIMEBASE_MS_PER_DIV
        )

        // Amplitude Gain
        OscSliderRow(
            label = "Vertical Gain",
            valueText = "${String.format("%.2f", settings.amplitudeGain)}x",
            value = settings.amplitudeGain,
            range = OscilloscopeSettings.MIN_GAIN..OscilloscopeSettings.MAX_GAIN,
            onValueChange = { onUpdateSettings(settings.copy(amplitudeGain = it)) }
        )

        // Channel Display
        Text("Channel Trace", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OscilloscopeChannelDisplay.entries.forEach { ch ->
                AuralisFilterPill(
                    label = ch.displayName,
                    selected = settings.channelDisplay == ch,
                    onClick = { onUpdateSettings(settings.copy(channelDisplay = ch)) }
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        // Trigger Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Trigger Level", style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = String.format("%+.2f", settings.triggerLevel),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                AuralisFilterPill(
                    label = "Zero",
                    selected = kotlin.math.abs(settings.triggerLevel) < 0.01f,
                    onClick = { onUpdateSettings(settings.copy(triggerLevel = 0f)) }
                )
            }
        }
        Slider(
            value = settings.triggerLevel.coerceIn(-0.95f, 0.95f),
            onValueChange = { onUpdateSettings(settings.copy(triggerLevel = it)) },
            valueRange = -0.95f..0.95f
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Trigger Slope", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OscilloscopeTriggerSlope.entries.forEach { slope ->
                        AuralisFilterPill(
                            label = slope.displayName,
                            selected = settings.triggerSlope == slope,
                            onClick = { onUpdateSettings(settings.copy(triggerSlope = slope)) }
                        )
                    }
                }
            }
        }

        if (controlMode != ControlMode.BASIC) {
            Text("Trigger Source", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OscilloscopeTriggerSource.entries.forEach { src ->
                    AuralisFilterPill(
                        label = src.displayName,
                        selected = settings.triggerSource == src,
                        onClick = { onUpdateSettings(settings.copy(triggerSource = src)) }
                    )
                }
            }

            OscSwitchRow(
                title = "Show Trigger Markers",
                subtitle = "Renders trigger level & pre-trigger position reticle",
                checked = settings.showTriggerMarker,
                onCheckedChange = { onUpdateSettings(settings.copy(showTriggerMarker = it)) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StereoXyOscilloscopeControlsCard(
    settings: OscilloscopeSettings,
    onUpdateSettings: (OscilloscopeSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Stereo XY (Lissajous)", style = MaterialTheme.typography.titleMedium)

        OscSliderRow(
            label = "XY Input Gain",
            valueText = "${String.format("%.2f", settings.xyGain)}x",
            value = settings.xyGain,
            range = OscilloscopeSettings.MIN_GAIN..OscilloscopeSettings.MAX_GAIN,
            onValueChange = { onUpdateSettings(settings.copy(xyGain = it)) }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Phase Rotation", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${settings.xyRotationDeg.roundToInt()}°",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(0f to "0° (L/R)", -45f to "-45° M/S", 45f to "+45°", 90f to "90°").forEach { (deg, label) ->
                AuralisFilterPill(
                    label = label,
                    selected = kotlin.math.abs(settings.xyRotationDeg - deg) < 1f,
                    onClick = { onUpdateSettings(settings.copy(xyRotationDeg = deg)) }
                )
            }
        }
        Slider(
            value = settings.xyRotationDeg.coerceIn(-180f, 180f),
            onValueChange = { onUpdateSettings(settings.copy(xyRotationDeg = it)) },
            valueRange = -180f..180f
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        OscSwitchRow(
            title = "Invert Left Polarity (Display Only)",
            subtitle = "Flips X-axis polarity without altering playback audio",
            checked = settings.invertLeftChannel,
            onCheckedChange = { onUpdateSettings(settings.copy(invertLeftChannel = it)) }
        )

        OscSwitchRow(
            title = "Invert Right Polarity (Display Only)",
            subtitle = "Flips Y-axis polarity without altering playback audio",
            checked = settings.invertRightChannel,
            onCheckedChange = { onUpdateSettings(settings.copy(invertRightChannel = it)) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OscilloscopeAppearanceCard(
    settings: OscilloscopeSettings,
    controlMode: ControlMode,
    targetFps: Int,
    onUpdateTargetFps: (Int) -> Unit,
    onUpdateSettings: (OscilloscopeSettings) -> Unit,
    onResetSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Phosphor & Graticule Display", style = MaterialTheme.typography.titleMedium)

        Text("Trace Color Preset", style = MaterialTheme.typography.labelLarge)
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
            OscilloscopeColorPreset.entries.forEach { preset ->
                val swatchColor = Color(
                    if (preset == OscilloscopeColorPreset.CUSTOM) settings.customColorArgb else preset.primaryArgb
                )
                val selected = settings.colorPreset == preset
                Surface(
                    modifier = Modifier
                        .defaultMinSize(minHeight = AuralisTouchTarget.compactChip)
                        .clip(RoundedCornerShape(pillRadius))
                        .clickable { onUpdateSettings(settings.copy(colorPreset = preset)) },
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
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape)
                        )
                        Text(
                            text = preset.displayName,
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

        if (settings.colorPreset == OscilloscopeColorPreset.CUSTOM) {
            val rInt = ((settings.customColorArgb shr 16) and 0xFFL).toInt()
            val gInt = ((settings.customColorArgb shr 8) and 0xFFL).toInt()
            val bInt = (settings.customColorArgb and 0xFFL).toInt()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Custom Phosphor RGB", style = MaterialTheme.typography.labelMedium)
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(settings.effectivePrimaryArgb()))
                    )
                }
                RgbChannelSlider("Red", rInt, Color(0xFFFF5252)) { nr ->
                    val argb = 0xFF000000L or (nr.toLong() shl 16) or (gInt.toLong() shl 8) or bInt.toLong()
                    onUpdateSettings(settings.copy(customColorArgb = argb))
                }
                RgbChannelSlider("Green", gInt, Color(0xFF4ADE80)) { ng ->
                    val argb = 0xFF000000L or (rInt.toLong() shl 16) or (ng.toLong() shl 8) or bInt.toLong()
                    onUpdateSettings(settings.copy(customColorArgb = argb))
                }
                RgbChannelSlider("Blue", bInt, Color(0xFF38BDF8)) { nb ->
                    val argb = 0xFF000000L or (rInt.toLong() shl 16) or (gInt.toLong() shl 8) or nb.toLong()
                    onUpdateSettings(settings.copy(customColorArgb = argb))
                }
            }
        }

        OscSliderRow(
            label = "Phosphor Persistence",
            valueText = if (settings.persistenceDurationMs <= 5f) "Off" else "${settings.persistenceDurationMs.roundToInt()} ms",
            value = settings.persistenceDurationMs,
            range = 0f..1200f,
            onValueChange = { onUpdateSettings(settings.copy(persistenceDurationMs = it)) }
        )

        OscSliderRow(
            label = "Trace Brightness",
            valueText = "${(settings.traceBrightness * 100f).roundToInt()}%",
            value = settings.traceBrightness,
            range = 0.4f..1.6f,
            onValueChange = { onUpdateSettings(settings.copy(traceBrightness = it)) }
        )

        OscSliderRow(
            label = "Glow Intensity",
            valueText = "${(settings.glowIntensity * 100f).roundToInt()}%",
            value = settings.glowIntensity,
            range = 0f..1f,
            onValueChange = { onUpdateSettings(settings.copy(glowIntensity = it)) }
        )

        OscSliderRow(
            label = "Trace Thickness",
            valueText = "${String.format("%.1f", settings.traceThicknessPx)} px",
            value = settings.traceThicknessPx,
            range = 1.0f..6.0f,
            onValueChange = { onUpdateSettings(settings.copy(traceThicknessPx = it)) }
        )

        if (controlMode != ControlMode.BASIC) {
            OscSliderRow(
                label = "Persistence Decay Curve",
                valueText = "${(settings.decayStrength * 100f).roundToInt()}%",
                value = settings.decayStrength,
                range = 0.1f..0.98f,
                onValueChange = { onUpdateSettings(settings.copy(decayStrength = it)) }
            )

            Text("Screen Theme", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OscilloscopeBackgroundTheme.entries.forEach { bg ->
                    AuralisFilterPill(
                        label = bg.displayName,
                        selected = settings.backgroundTheme == bg,
                        onClick = { onUpdateSettings(settings.copy(backgroundTheme = bg)) }
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        OscSwitchRow(
            title = "Calibrated Grid",
            subtitle = "Displays major divisions and reference reticle",
            checked = settings.gridVisible,
            onCheckedChange = { onUpdateSettings(settings.copy(gridVisible = it)) }
        )

        if (settings.gridVisible || settings.centerAxesVisible) {
            OscSliderRow(
                label = "Grid Brightness",
                valueText = "${(settings.gridBrightness * 100f).roundToInt()}%",
                value = settings.gridBrightness,
                range = 0.05f..1.0f,
                onValueChange = { onUpdateSettings(settings.copy(gridBrightness = it)) }
            )
        }

        OscSwitchRow(
            title = "Center Axes & Sub-Ticks",
            subtitle = "Zero-amplitude crosshair and precision scale ticks",
            checked = settings.centerAxesVisible,
            onCheckedChange = { onUpdateSettings(settings.copy(centerAxesVisible = it)) }
        )

        OscSwitchRow(
            title = "Numeric Telemetry Readouts",
            subtitle = "Show Peak, RMS, frequency, and phase correlation meters",
            checked = settings.showReadouts,
            onCheckedChange = { onUpdateSettings(settings.copy(showReadouts = it)) }
        )

        if (controlMode == ControlMode.EXPERT) {
            OscSliderRow(
                label = "Frame-Rate Limit",
                valueText = "$targetFps FPS",
                value = targetFps.toFloat(),
                range = 30f..120f,
                onValueChange = { onUpdateTargetFps(it.roundToInt()) }
            )
        }

        OutlinedButton(
            onClick = onResetSettings,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reset Oscilloscope Defaults")
        }
    }
}

@Composable
private fun TelemetryReadoutBox(
    label: String,
    value: String,
    accentHighlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(
                width = 1.dp,
                color = if (accentHighlight) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                },
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            fontWeight = FontWeight.SemiBold,
            color = if (accentHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun OscSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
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

@Composable
private fun RgbChannelSlider(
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
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            modifier = Modifier.width(64.dp)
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

@Composable
private fun OscSwitchRow(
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

private fun formatDbfs(linear: Float): String {
    if (!linear.isFinite() || linear <= 1e-4f) return "-inf"
    val db = 20.0 * log10(max(linear.toDouble(), 1e-4))
    return String.format("%.1fdB", db)
}

private fun formatMs(ms: Float): String {
    return if (ms < 1f) String.format("%.1f ms", ms)
    else if (ms < 10f && (ms * 10f).roundToInt() % 10 != 0) String.format("%.1f ms", ms)
    else "${ms.roundToInt()} ms"
}

private fun phaseLabel(corr: Float): String = when {
    corr >= 0.75f -> "Mono/Tight"
    corr >= 0.15f -> "Stereo"
    corr >= -0.25f -> "Wide"
    else -> "Inverted"
}
