package com.auralis.audio.ui.screen

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.StudioStatusHeader
import com.auralis.audio.ui.components.VisualizerSurfaceView
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun VisualizerScreen(
    uiState: AuralisUiState,
    renderer: GLSurfaceView.Renderer?,
    onToggleVisualizer: (Boolean) -> Unit,
    onSetFullScreen: (Boolean) -> Unit,
    onSelectVisualizationMode: (VisualizationEngineMode) -> Unit,
    onSelectVisualization: (String) -> Unit,
    onNextVisualization: (VisualizationCategory?) -> Unit,
    onPreviousVisualization: (VisualizationCategory?) -> Unit,
    onUpdateVisualizationConfig: (VisualizationConfig) -> Unit,
    onResetVisualizationConfig: () -> Unit,
    onToggleFavoriteVisualization: (String) -> Unit,
    onApplyVisualPreset: (VisualPreset) -> Unit,
    onSaveVisualPreset: (String) -> Unit,
    onDuplicateVisualPreset: (String) -> Unit,
    onRenameVisualPreset: (String, String) -> Unit,
    onDeleteVisualPreset: (String) -> Unit,
    onExportVisualPreset: (String, (String) -> Unit) -> Unit,
    onImportVisualPresetJson: (String) -> Unit,
    onClearVisualPresetStatus: () -> Unit,
    onOpenBrowser: () -> Unit,
    onUpdateOscilloscopeSettings: (OscilloscopeSettings) -> Unit,
    onResetOscilloscopeSettings: () -> Unit,
    onUpdateSensitivity: (Float, Float) -> Unit,
    onUpdateBrightness: (Float) -> Unit,
    onUpdateTargetFps: (Int) -> Unit,
    onUpdateQuality: (VisualizerQuality) -> Unit,
    onTouchInput: (Float, Float, Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSurfaceActiveChanged: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val vis = uiState.visualizer
    val mode = uiState.settings.controlMode
    val keepScreenOn = uiState.settings.keepScreenOnVisualizer

    if (vis.isFullScreen) {
        FullScreenVisualizerOverlay(
            uiState = uiState,
            renderer = renderer,
            keepScreenOn = keepScreenOn,
            onTouchInput = onTouchInput,
            onExitFullScreen = { onSetFullScreen(false) },
            onSelectVisualizationMode = onSelectVisualizationMode,
            onNextVisualization = { onNextVisualization(null) },
            onPreviousVisualization = { onPreviousVisualization(null) },
            onUpdateVisualizationConfig = onUpdateVisualizationConfig,
            onUpdateOscilloscopeSettings = onUpdateOscilloscopeSettings,
            onTogglePlayPause = onTogglePlayPause,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onUpdateBrightness = onUpdateBrightness,
            onUpdateSensitivity = onUpdateSensitivity,
            onSurfaceActiveChanged = onSurfaceActiveChanged
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val activeEngineMode = vis.visualizationMode
        val oscTelemetry = vis.oscilloscopeTelemetry

        StudioStatusHeader(
            title = vis.engineName,
            subtitle = when (activeEngineMode) {
                VisualizationEngineMode.AURALIS_VISUAL_ENGINE ->
                    "Cat ${vis.activeVisualizationCategory.code} · ${vis.activeVisualizationName} · ${vis.activeConfig.palette.displayName}"
                VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> {
                    val trig = if (oscTelemetry.triggered) "Trigger Lock" else "Auto Sweep"
                    val shownTb = if (oscTelemetry.effectiveTimebaseMsPerDiv > 0f &&
                        kotlin.math.abs(oscTelemetry.effectiveTimebaseMsPerDiv - vis.oscilloscopeSettings.timebaseMsPerDiv) > 0.1f
                    ) {
                        oscTelemetry.effectiveTimebaseMsPerDiv
                    } else {
                        vis.oscilloscopeSettings.timebaseMsPerDiv
                    }
                    "$trig · ${String.format("%.1f", shownTb)} ms/div"
                }
                VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE ->
                    "L/R Vectorscope · Corr ${String.format("%+.2f", oscTelemetry.stereoCorrelation)}"
            },
            badgeText = when {
                !vis.lastErrorMessage.isNullOrBlank() -> "Error"
                vis.enabled -> "${vis.measuredFps} FPS"
                else -> "Paused"
            },
            isActive = vis.enabled && vis.lastErrorMessage.isNullOrBlank()
        )

        // Visualization Mode Selector (Auralis Visual Engine / Classic X-T / Stereo XY)
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Visualization Mode",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = onOpenBrowser) {
                    Icon(Icons.Outlined.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Browse All (${vis.availableVisualizations.size})")
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VisualizationEngineMode.entries.forEach { engineMode ->
                    FilterChip(
                        selected = activeEngineMode == engineMode,
                        onClick = { onSelectVisualizationMode(engineMode) },
                        label = { Text(engineMode.shortLabel, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = activeEngineMode.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { onPreviousVisualization(null) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous visualization")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = vis.activeVisualizationName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Category ${vis.activeVisualizationCategory.code}: ${vis.activeVisualizationCategory.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                    val isFav = vis.activeVisualizationId in vis.favoriteVisualizationIds
                    IconButton(
                        onClick = { onToggleFavoriteVisualization(vis.activeVisualizationId) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "Toggle favorite",
                            tint = if (isFav) Color(0xFFFFD166) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onNextVisualization(null) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Outlined.SkipNext, contentDescription = "Next visualization")
                    }
                }

                val categoryPeers = remember(vis.availableVisualizations, vis.activeVisualizationCategory) {
                    vis.availableVisualizations.filter { it.category == vis.activeVisualizationCategory }
                }
                if (categoryPeers.size > 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categoryPeers.forEach { peer ->
                            FilterChip(
                                selected = peer.id == vis.activeVisualizationId,
                                onClick = { onSelectVisualization(peer.id) },
                                label = { Text(peer.name, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }

        vis.lastErrorMessage?.takeIf { it.isNotBlank() }?.let { err ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Renderer Diagnostic",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        vis.fallbackNotice?.takeIf { it.isNotBlank() }?.let { notice ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Visualization Canvas Card
        SectionSurfaceCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.33f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF070A0F))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp)
                    )
            ) {
                if (renderer != null) {
                    VisualizerSurfaceView(
                        renderer = renderer,
                        keepScreenOn = keepScreenOn && vis.enabled,
                        isEnabled = vis.enabled,
                        onTouchInput = onTouchInput,
                        onTapSurface = { onSetFullScreen(true) },
                        onSurfaceActiveChanged = onSurfaceActiveChanged,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Top-right Fullscreen toggle
                IconButton(
                    onClick = { onSetFullScreen(true) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.58f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fullscreen,
                        contentDescription = "Enter full-screen visualization",
                        tint = Color.White
                    )
                }

                // Bottom canvas overlay badge
                when (activeEngineMode) {
                    VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = vis.activeVisualizationName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Cat ${vis.activeVisualizationCategory.code} · ${vis.activeConfig.palette.displayName} · ${vis.measuredFps} FPS · ${vis.quality.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB3C2D6),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
                    VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                        val osc = vis.oscilloscopeSettings
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.56f))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = activeEngineMode.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
                                    val shownTb = if (oscTelemetry.effectiveTimebaseMsPerDiv > 0f &&
                                        kotlin.math.abs(oscTelemetry.effectiveTimebaseMsPerDiv - osc.timebaseMsPerDiv) > 0.1f
                                    ) {
                                        oscTelemetry.effectiveTimebaseMsPerDiv
                                    } else {
                                        osc.timebaseMsPerDiv
                                    }
                                    "${String.format("%.1f", shownTb)} ms/div · ${String.format("%.1f", osc.amplitudeGain)}x · ${vis.measuredFps} FPS"
                                } else {
                                    "Gain ${String.format("%.1f", osc.xyGain)}x · ${osc.xyRotationDeg.roundToInt()}° · ${vis.measuredFps} FPS"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB3C2D6),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Mode-appropriate live meters / instrumentation readouts
            if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BandMeterChip("BASS", vis.currentBassLevel, Modifier.weight(1f))
                    BandMeterChip("MID", vis.currentMidLevel, Modifier.weight(1f))
                    BandMeterChip("TREB", vis.currentTrebleLevel, Modifier.weight(1f))
                    BandMeterChip("BEAT", vis.currentBeatPulse, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (vis.estimatedBpm >= 40f) {
                            "Tempo ~${vis.estimatedBpm.roundToInt()} BPM · Width ${(vis.stereoWidth * 100f).roundToInt()}%"
                        } else {
                            "Stereo Width ${(vis.stereoWidth * 100f).roundToInt()}% · Corr ${String.format("%+.2f", vis.stereoCorrelation)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Peak ${String.format("%.2f", vis.currentPeakLevel)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            } else if (vis.oscilloscopeSettings.showReadouts) {
                OscilloscopeTelemetryBar(
                    mode = activeEngineMode,
                    settings = vis.oscilloscopeSettings,
                    telemetry = oscTelemetry
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                            "Enable Auralis Visual Engine"
                        } else {
                            "Enable Oscilloscope Engine"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (uiState.playback.isPlaying) {
                            "Synced to live Media3 post-DSP stereo PCM stream"
                        } else {
                            "Idle until audio plays · Tap canvas for full-screen"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = vis.enabled,
                    onCheckedChange = onToggleVisualizer
                )
            }
        }

        if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE ||
            activeEngineMode == VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
        ) {
            SectionSurfaceCard {
                if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
                    ClassicOscilloscopeControlsCard(
                        settings = vis.oscilloscopeSettings,
                        controlMode = mode,
                        onUpdateSettings = onUpdateOscilloscopeSettings
                    )
                } else {
                    StereoXyOscilloscopeControlsCard(
                        settings = vis.oscilloscopeSettings,
                        onUpdateSettings = onUpdateOscilloscopeSettings
                    )
                }
            }

            SectionSurfaceCard {
                OscilloscopeAppearanceCard(
                    settings = vis.oscilloscopeSettings,
                    controlMode = mode,
                    targetFps = vis.targetFps,
                    onUpdateTargetFps = onUpdateTargetFps,
                    onUpdateSettings = onUpdateOscilloscopeSettings,
                    onResetSettings = onResetOscilloscopeSettings
                )
            }
        } else {
            // Quick Category Switcher + Engine Performance Controls
            SectionSurfaceCard {
                Text(
                    text = "Engine Performance & Global Gain",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                SliderControlRow(
                    label = "Brightness",
                    valueText = "${String.format("%.0f", vis.brightness * 100)}%",
                    value = vis.brightness,
                    range = 0.4f..1.6f,
                    onValueChange = onUpdateBrightness
                )
                SliderControlRow(
                    label = "Audio Sensitivity",
                    valueText = "${String.format("%.2f", vis.audioSensitivity)}x",
                    value = vis.audioSensitivity,
                    range = 0.2f..2.5f,
                    onValueChange = { onUpdateSensitivity(it, vis.beatDetectionSensitivity) }
                )
                if (mode != ControlMode.BASIC) {
                    SliderControlRow(
                        label = "Beat Sensitivity",
                        valueText = "${String.format("%.2f", vis.beatDetectionSensitivity)}x",
                        value = vis.beatDetectionSensitivity,
                        range = 0.2f..2.5f,
                        onValueChange = { onUpdateSensitivity(vis.audioSensitivity, it) }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Render Quality & FFT Resolution", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VisualizerQuality.entries.forEach { q ->
                            FilterChip(
                                selected = vis.quality == q,
                                onClick = { onUpdateQuality(q) },
                                label = { Text(q.displayName) }
                            )
                        }
                    }
                }
                if (mode == ControlMode.EXPERT) {
                    Spacer(modifier = Modifier.height(6.dp))
                    SliderControlRow(
                        label = "Frame-Rate Limit",
                        valueText = "${vis.targetFps} FPS",
                        value = vis.targetFps.toFloat(),
                        range = 30f..120f,
                        onValueChange = { onUpdateTargetFps(it.toInt()) }
                    )
                }
            }

            // Palette, Custom RGB, Dynamic Per-Visual Parameters, and Visual Presets
            VisualizationConfigAndPresetsSection(
                uiState = uiState,
                onUpdateConfig = onUpdateVisualizationConfig,
                onResetConfig = onResetVisualizationConfig,
                onApplyVisualPreset = onApplyVisualPreset,
                onSaveVisualPreset = onSaveVisualPreset,
                onDuplicateVisualPreset = onDuplicateVisualPreset,
                onRenameVisualPreset = onRenameVisualPreset,
                onDeleteVisualPreset = onDeleteVisualPreset,
                onExportVisualPreset = onExportVisualPreset,
                onImportVisualPresetJson = onImportVisualPresetJson,
                onClearPresetStatus = onClearVisualPresetStatus
            )
        }
    }
}

@Composable
private fun FullScreenVisualizerOverlay(
    uiState: AuralisUiState,
    renderer: GLSurfaceView.Renderer?,
    keepScreenOn: Boolean,
    onTouchInput: (Float, Float, Boolean) -> Unit,
    onExitFullScreen: () -> Unit,
    onSelectVisualizationMode: (VisualizationEngineMode) -> Unit,
    onNextVisualization: () -> Unit,
    onPreviousVisualization: () -> Unit,
    onUpdateVisualizationConfig: (VisualizationConfig) -> Unit,
    onUpdateOscilloscopeSettings: (OscilloscopeSettings) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onUpdateBrightness: (Float) -> Unit,
    onUpdateSensitivity: (Float, Float) -> Unit,
    onSurfaceActiveChanged: (String, Boolean) -> Unit
) {
    val vis = uiState.visualizer
    val activeEngineMode = vis.visualizationMode
    val osc = vis.oscilloscopeSettings
    val oscTelemetry = vis.oscilloscopeTelemetry
    val view = LocalView.current
    var showHud by remember { mutableStateOf(true) }
    var showQuickSettings by remember { mutableStateOf(false) }

    BackHandler {
        onExitFullScreen()
    }

    DisposableEffect(view) {
        val activity = view.context.findActivity()
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(showHud, showQuickSettings) {
        if (showHud && !showQuickSettings) {
            delay(4000L)
            showHud = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (renderer != null) {
            VisualizerSurfaceView(
                renderer = renderer,
                keepScreenOn = keepScreenOn && vis.enabled,
                isEnabled = vis.enabled,
                onTouchInput = onTouchInput,
                onTapSurface = { showHud = !showHud },
                onSurfaceActiveChanged = onSurfaceActiveChanged,
                modifier = Modifier.fillMaxSize()
            )
        }

        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (activeEngineMode) {
                                VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> vis.activeVisualizationName
                                VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> "Classic Oscilloscope (X-T)"
                                VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Stereo XY (Lissajous)"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when (activeEngineMode) {
                                VisualizationEngineMode.AURALIS_VISUAL_ENGINE ->
                                    "Cat ${vis.activeVisualizationCategory.code} · ${vis.measuredFps} FPS · ${uiState.playback.currentTrack?.title ?: "No Track"}"
                                VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> {
                                    val shownTb = if (oscTelemetry.effectiveTimebaseMsPerDiv > 0f &&
                                        kotlin.math.abs(oscTelemetry.effectiveTimebaseMsPerDiv - osc.timebaseMsPerDiv) > 0.1f
                                    ) {
                                        oscTelemetry.effectiveTimebaseMsPerDiv
                                    } else {
                                        osc.timebaseMsPerDiv
                                    }
                                    "${vis.measuredFps} FPS · ${if (oscTelemetry.triggered) "TRIG LOCK" else "AUTO"} · ${String.format("%.1f", shownTb)} ms/div · ${uiState.playback.currentTrack?.title ?: "No Track"}"
                                }
                                VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE ->
                                    "${vis.measuredFps} FPS · Phase ${String.format("%+.2f", oscTelemetry.stereoCorrelation)} · Gain ${String.format("%.1f", osc.xyGain)}x · ${uiState.playback.currentTrack?.title ?: "No Track"}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB3C2D6),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row {
                        IconButton(onClick = { showQuickSettings = !showQuickSettings }) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "Quick settings",
                                tint = Color.White
                            )
                        }
                        IconButton(onClick = onExitFullScreen) {
                            Icon(
                                imageVector = Icons.Outlined.FullscreenExit,
                                contentDescription = "Exit full screen",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Bottom Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.70f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showQuickSettings) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VisualizationEngineMode.entries.forEach { engineMode ->
                                FilterChip(
                                    selected = activeEngineMode == engineMode,
                                    onClick = { onSelectVisualizationMode(engineMode) },
                                    label = { Text(engineMode.shortLabel) }
                                )
                            }
                        }

                        when (activeEngineMode) {
                            VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AuralisColorPalette.entries.forEach { pal ->
                                        FilterChip(
                                            selected = vis.activeConfig.palette == pal,
                                            onClick = {
                                                onUpdateVisualizationConfig(vis.activeConfig.copy(palette = pal))
                                            },
                                            label = { Text(pal.displayName, maxLines = 1) }
                                        )
                                    }
                                }
                                SliderControlRow(
                                    label = "Brightness",
                                    valueText = "${String.format("%.0f", vis.brightness * 100)}%",
                                    value = vis.brightness,
                                    range = 0.4f..1.6f,
                                    onValueChange = onUpdateBrightness,
                                    labelColor = Color.White
                                )
                                SliderControlRow(
                                    label = "Audio Sensitivity",
                                    valueText = "${String.format("%.2f", vis.audioSensitivity)}x",
                                    value = vis.audioSensitivity,
                                    range = 0.2f..2.5f,
                                    onValueChange = { onUpdateSensitivity(it, vis.beatDetectionSensitivity) },
                                    labelColor = Color.White
                                )
                            }
                            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> {
                                SliderControlRow(
                                    label = "Timebase",
                                    valueText = "${String.format("%.1f", osc.timebaseMsPerDiv)} ms/div",
                                    value = osc.timebaseMsPerDiv,
                                    range = OscilloscopeSettings.MIN_TIMEBASE_MS_PER_DIV..OscilloscopeSettings.MAX_TIMEBASE_MS_PER_DIV,
                                    onValueChange = { onUpdateOscilloscopeSettings(osc.copy(timebaseMsPerDiv = it)) },
                                    labelColor = Color.White
                                )
                                SliderControlRow(
                                    label = "Vertical Gain",
                                    valueText = "${String.format("%.2f", osc.amplitudeGain)}x",
                                    value = osc.amplitudeGain,
                                    range = OscilloscopeSettings.MIN_GAIN..OscilloscopeSettings.MAX_GAIN,
                                    onValueChange = { onUpdateOscilloscopeSettings(osc.copy(amplitudeGain = it)) },
                                    labelColor = Color.White
                                )
                                SliderControlRow(
                                    label = "Persistence",
                                    valueText = "${osc.persistenceDurationMs.roundToInt()} ms",
                                    value = osc.persistenceDurationMs,
                                    range = 0f..1200f,
                                    onValueChange = { onUpdateOscilloscopeSettings(osc.copy(persistenceDurationMs = it)) },
                                    labelColor = Color.White
                                )
                            }
                            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                                SliderControlRow(
                                    label = "XY Gain",
                                    valueText = "${String.format("%.2f", osc.xyGain)}x",
                                    value = osc.xyGain,
                                    range = OscilloscopeSettings.MIN_GAIN..OscilloscopeSettings.MAX_GAIN,
                                    onValueChange = { onUpdateOscilloscopeSettings(osc.copy(xyGain = it)) },
                                    labelColor = Color.White
                                )
                                SliderControlRow(
                                    label = "Persistence",
                                    valueText = "${osc.persistenceDurationMs.roundToInt()} ms",
                                    value = osc.persistenceDurationMs,
                                    range = 0f..1200f,
                                    onValueChange = { onUpdateOscilloscopeSettings(osc.copy(persistenceDurationMs = it)) },
                                    labelColor = Color.White
                                )
                            }
                        }
                    }

                    // Primary Full-screen Controls Row: Visual Switcher + Track Playback + Quick Mode Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onPreviousVisualization) {
                                    Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous Visual", tint = Color.White)
                                }
                                IconButton(onClick = onNextVisualization) {
                                    Icon(Icons.Outlined.SkipNext, contentDescription = "Next Visual", tint = Color.White)
                                }
                            }
                        } else {
                            OutlinedButton(onClick = {
                                val nextMode = if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
                                    VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
                                } else {
                                    VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
                                }
                                onSelectVisualizationMode(nextMode)
                            }) {
                                Text(
                                    if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) "XY" else "X-T"
                                )
                            }
                        }

                        // Playback Controls
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = onSkipPrevious,
                                enabled = uiState.playback.queue.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipPrevious,
                                    contentDescription = "Previous Track",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(23.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = if (uiState.playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            IconButton(
                                onClick = onSkipNext,
                                enabled = uiState.playback.queue.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = "Next Track",
                                    tint = Color.White
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val target = if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                                    VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
                                } else {
                                    VisualizationEngineMode.AURALIS_VISUAL_ENGINE
                                }
                                onSelectVisualizationMode(target)
                            }
                        ) {
                            Text(
                                if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) "Scope" else "Visuals"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BandMeterChip(
    label: String,
    level: Float,
    modifier: Modifier = Modifier
) {
    val norm = (level / 1.4f).coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = String.format("%.2f", level),
                style = MaterialTheme.typography.labelSmall,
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
private fun SliderControlRow(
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
                style = MaterialTheme.typography.labelMedium,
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
