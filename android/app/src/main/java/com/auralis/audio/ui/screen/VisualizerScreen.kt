package com.auralis.audio.ui.screen

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.MilkDropCompatibilityStatus
import com.auralis.audio.domain.model.MilkDropPresetInfo
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.ui.components.MilkDropSurfaceView
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.StudioStatusHeader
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
    onUpdateOscilloscopeSettings: (OscilloscopeSettings) -> Unit,
    onResetOscilloscopeSettings: () -> Unit,
    onUpdateSensitivity: (Float, Float) -> Unit,
    onUpdateBrightness: (Float) -> Unit,
    onUpdateTargetFps: (Int) -> Unit,
    onUpdateQuality: (VisualizerQuality) -> Unit,
    onUpdateTransitionDuration: (Float) -> Unit,
    onUpdateAutoSwitch: (Boolean, Int) -> Unit,
    onTouchInput: (Float, Float, Boolean) -> Unit,
    onSelectPreset: (MilkDropPresetInfo) -> Unit,
    onNextPreset: () -> Unit,
    onPreviousPreset: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onImportFiles: (List<Uri>) -> Unit,
    onImportFolder: (Uri) -> Unit,
    onInspectPresetCompatibility: suspend (MilkDropPresetInfo) -> List<String>,
    onTogglePlayPause: () -> Unit,
    onSurfaceActiveChanged: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val vis = uiState.visualizer
    val mode = uiState.settings.controlMode
    val keepScreenOn = uiState.settings.keepScreenOnVisualizer

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportFiles(uris)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onImportFolder(treeUri)
        }
    }

    if (vis.isFullScreen) {
        FullScreenMilkDropOverlay(
            uiState = uiState,
            renderer = renderer,
            keepScreenOn = keepScreenOn,
            onTouchInput = onTouchInput,
            onExitFullScreen = { onSetFullScreen(false) },
            onSelectVisualizationMode = onSelectVisualizationMode,
            onUpdateOscilloscopeSettings = onUpdateOscilloscopeSettings,
            onPreviousPreset = onPreviousPreset,
            onNextPreset = onNextPreset,
            onToggleFavorite = onToggleFavorite,
            onTogglePlayPause = onTogglePlayPause,
            onUpdateBrightness = onUpdateBrightness,
            onUpdateSensitivity = onUpdateSensitivity,
            onSurfaceActiveChanged = onSurfaceActiveChanged
        )
        return
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCollection by rememberSaveable { mutableStateOf("ALL") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var inspectedPreset by remember { mutableStateOf<MilkDropPresetInfo?>(null) }

    val collections = remember(vis.availablePresets) {
        vis.availablePresets.map { it.collectionName }.distinct().sorted()
    }

    val filteredPresets = remember(vis.availablePresets, searchQuery, selectedCollection, favoritesOnly) {
        val q = searchQuery.trim().lowercase()
        vis.availablePresets.filter { preset ->
            val matchesFav = !favoritesOnly || preset.isFavorite
            val matchesCollection = selectedCollection == "ALL" || preset.collectionName == selectedCollection
            val matchesQuery = q.isEmpty() ||
                preset.name.lowercase().contains(q) ||
                preset.author.lowercase().contains(q) ||
                preset.collectionName.lowercase().contains(q)
            matchesFav && matchesCollection && matchesQuery
        }
    }

    val activeCompatibilityDetails by produceState<List<String>>(
        initialValue = emptyList(),
        key1 = vis.activePreset?.id
    ) {
        value = vis.activePreset?.let { onInspectPresetCompatibility(it) } ?: emptyList()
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
                VisualizationEngineMode.MILKDROP -> vis.activePreset?.let { "${it.name} · ${it.author}" } ?: "OpenGL ES 3.0 MilkDrop engine"
                VisualizationEngineMode.SHADER_ENGINE -> "${vis.activeShaderName} · ${vis.shaderCompilationStatus.state.displayName}"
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
                VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                    "L/R Vectorscope · Corr ${String.format("%+.2f", oscTelemetry.stereoCorrelation)}"
                }
            },
            badgeText = when {
                !vis.lastErrorMessage.isNullOrBlank() -> "Error"
                vis.enabled -> "${vis.measuredFps} FPS"
                else -> "Paused"
            },
            isActive = vis.enabled && vis.lastErrorMessage.isNullOrBlank()
        )

        // Built-in Visualization Mode Selector (MilkDrop / Shader / Classic X-T / Stereo XY)
        SectionSurfaceCard {
            Text(
                text = "Visualization Mode",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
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
                            text = "Renderer / Shader Diagnostic",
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
                    MilkDropSurfaceView(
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
                    VisualizationEngineMode.MILKDROP -> {
                        vis.activePreset?.let { active ->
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
                                        text = active.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${active.author} · ${vis.measuredFps} FPS · ${vis.quality.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFB3C2D6),
                                        maxLines = 1
                                    )
                                }
                                Row {
                                    IconButton(onClick = onPreviousPreset, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous preset", tint = Color.White)
                                    }
                                    IconButton(onClick = onNextPreset, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Outlined.SkipNext, contentDescription = "Next preset", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }
                    VisualizationEngineMode.SHADER_ENGINE -> {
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
                                    text = vis.activeShaderName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${vis.activeShaderAuthor} · ${vis.shaderCompilationStatus.state.displayName} · ${vis.measuredFps} FPS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB3C2D6),
                                    maxLines = 1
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

            if (activeEngineMode == VisualizationEngineMode.MILKDROP && activeCompatibilityDetails.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Preset Compatibility Notes",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        activeCompatibilityDetails.forEach { note ->
                            Text(
                                text = "• $note",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Mode-appropriate live meters / instrumentation readouts
            if (activeEngineMode == VisualizationEngineMode.MILKDROP ||
                activeEngineMode == VisualizationEngineMode.SHADER_ENGINE
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BandMeterChip("BASS", vis.currentBassLevel, Modifier.weight(1f))
                    BandMeterChip("MID", vis.currentMidLevel, Modifier.weight(1f))
                    BandMeterChip("TREB", vis.currentTrebleLevel, Modifier.weight(1f))
                    BandMeterChip("RMS", vis.currentRmsLevel, Modifier.weight(1f))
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
                        text = when (activeEngineMode) {
                            VisualizationEngineMode.MILKDROP -> "Enable MilkDrop Engine"
                            VisualizationEngineMode.SHADER_ENGINE -> "Enable Shader Engine"
                            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
                            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Enable Oscilloscope Engine"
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
        } else if (activeEngineMode == VisualizationEngineMode.SHADER_ENGINE) {
            SectionSurfaceCard {
                Text(
                    text = "Shader Engine Foundation",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Active Shader: ${vis.activeShaderName} · ${vis.activeShaderAuthor}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Compiler Status: ${vis.shaderCompilationStatus.summary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (vis.shaderCompilationStatus.diagnostics.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    vis.shaderCompilationStatus.diagnostics.take(4).forEach { diag ->
                        val linePrefix = diag.lineNumber?.let { "L$it: " }.orEmpty()
                        Text(
                            text = "• [${diag.stage}] $linePrefix${diag.message}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (diag.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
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
                }
                if (mode == ControlMode.EXPERT) {
                    SliderControlRow(
                        label = "Frame-Rate Limit",
                        valueText = "${vis.targetFps} FPS",
                        value = vis.targetFps.toFloat(),
                        range = 30f..120f,
                        onValueChange = { onUpdateTargetFps(it.toInt()) }
                    )
                }
            }
        } else {
            // Visualization Controls
            SectionSurfaceCard {
                Text(
                    text = "Visualization Settings (${mode.displayName})",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(10.dp))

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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Switch Presets", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Every ${vis.autoSwitchIntervalSec}s · Crossfade ${String.format("%.1f", vis.transitionDurationSec)}s",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = vis.autoSwitchEnabled,
                    onCheckedChange = { onUpdateAutoSwitch(it, vis.autoSwitchIntervalSec) }
                )
            }

            if (mode != ControlMode.BASIC) {
                Spacer(modifier = Modifier.height(10.dp))
                SliderControlRow(
                    label = "Beat Sensitivity",
                    valueText = "${String.format("%.2f", vis.beatDetectionSensitivity)}x",
                    value = vis.beatDetectionSensitivity,
                    range = 0.2f..2.5f,
                    onValueChange = { onUpdateSensitivity(vis.audioSensitivity, it) }
                )

                SliderControlRow(
                    label = "Transition Duration",
                    valueText = "${String.format("%.1f", vis.transitionDurationSec)} s",
                    value = vis.transitionDurationSec,
                    range = 0f..8f,
                    onValueChange = onUpdateTransitionDuration
                )

                SliderControlRow(
                    label = "Auto-Switch Interval",
                    valueText = "${vis.autoSwitchIntervalSec} s",
                    value = vis.autoSwitchIntervalSec.toFloat(),
                    range = 5f..120f,
                    onValueChange = { onUpdateAutoSwitch(vis.autoSwitchEnabled, it.toInt()) }
                )
            }

            if (mode == ControlMode.EXPERT) {
                Spacer(modifier = Modifier.height(8.dp))
                SliderControlRow(
                    label = "Frame-Rate Limit",
                    valueText = "${vis.targetFps} FPS",
                    value = vis.targetFps.toFloat(),
                    range = 30f..120f,
                    onValueChange = { onUpdateTargetFps(it.toInt()) }
                )

                Spacer(modifier = Modifier.height(6.dp))
                Text("Render Resolution Quality", style = MaterialTheme.typography.labelLarge)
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
        }

        // Preset Browser & SAF Import
        SectionSurfaceCard {
            Text(
                text = "MilkDrop Presets (${vis.availablePresets.size})",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import .milk / .txt")
                }
                OutlinedButton(
                    onClick = { folderPickerLauncher.launch(null) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Folder")
                }
            }

            vis.lastImportSummary?.let { summary ->
                if (summary.message.isNotBlank() || summary.errorDetails.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (summary.message.isNotBlank()) {
                                Text(
                                    text = summary.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (summary.skippedCount > 0 && summary.importedCount == 0) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                            summary.errorDetails.take(6).forEach { detail ->
                                Text(
                                    text = "• $detail",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            if (summary.errorDetails.size > 6) {
                                Text(
                                    text = "...and ${summary.errorDetails.size - 6} more file issue(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search presets, authors, collections") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    label = { Text("Favorites") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (favoritesOnly) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                FilterChip(
                    selected = selectedCollection == "ALL",
                    onClick = { selectedCollection = "ALL" },
                    label = { Text("All Collections") }
                )
                collections.forEach { col ->
                    FilterChip(
                        selected = selectedCollection == col,
                        onClick = { selectedCollection = col },
                        label = { Text(col) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (filteredPresets.isEmpty()) {
                Text(
                    text = "No matching MilkDrop presets.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                filteredPresets.forEachIndexed { idx, preset ->
                    val isSelected = vis.activePreset?.id == preset.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else Color.Transparent
                            )
                            .clickable { onSelectPreset(preset) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${preset.author} · ${preset.collectionName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            if (preset.compatibility != MilkDropCompatibilityStatus.FULL_MILKDROP_CORE) {
                                Text(
                                    text = preset.compatibilityNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 2
                                )
                            }
                        }

                        IconButton(onClick = { inspectedPreset = preset }) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Inspect compatibility details",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(onClick = { onToggleFavorite(preset.id) }) {
                            Icon(
                                imageVector = if (preset.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Toggle favorite",
                                tint = if (preset.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!preset.isBuiltIn) {
                            IconButton(onClick = { onDeletePreset(preset.id) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Remove imported preset",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    if (idx < filteredPresets.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    }
                }
            }
        }
        } // end else (MilkDrop mode)
    }

    inspectedPreset?.let { preset ->
        val inspectedNotes by produceState<List<String>>(
            initialValue = emptyList(),
            key1 = preset.id
        ) {
            value = onInspectPresetCompatibility(preset)
        }
        AlertDialog(
            onDismissRequest = { inspectedPreset = null },
            title = { Text(preset.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Author: ${preset.author}\nCollection: ${preset.collectionName}\nCompatibility: ${preset.compatibility.name}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (preset.compatibilityNote.isNotBlank()) {
                        Text(
                            text = preset.compatibilityNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (inspectedNotes.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        inspectedNotes.forEach { line ->
                            Text(
                                text = "• $line",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSelectPreset(preset)
                    inspectedPreset = null
                }) {
                    Text("Activate Preset")
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectedPreset = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun FullScreenMilkDropOverlay(
    uiState: AuralisUiState,
    renderer: GLSurfaceView.Renderer?,
    keepScreenOn: Boolean,
    onTouchInput: (Float, Float, Boolean) -> Unit,
    onExitFullScreen: () -> Unit,
    onSelectVisualizationMode: (VisualizationEngineMode) -> Unit,
    onUpdateOscilloscopeSettings: (OscilloscopeSettings) -> Unit,
    onPreviousPreset: () -> Unit,
    onNextPreset: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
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

    // Immersive system bars handling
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
            MilkDropSurfaceView(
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
                                VisualizationEngineMode.MILKDROP -> vis.activePreset?.name ?: "MilkDrop Visualizer"
                                VisualizationEngineMode.SHADER_ENGINE -> vis.activeShaderName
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
                                VisualizationEngineMode.MILKDROP ->
                                    "${vis.measuredFps} FPS · Bass ${String.format("%.2f", vis.currentBassLevel)} · ${uiState.playback.currentTrack?.title ?: "No Track"}"
                                VisualizationEngineMode.SHADER_ENGINE ->
                                    "${vis.measuredFps} FPS · Bass ${String.format("%.2f", vis.currentBassLevel)} · ${uiState.playback.currentTrack?.title ?: "No Track"}"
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
                            maxLines = 1
                        )
                    }
                    Row {
                        if (activeEngineMode == VisualizationEngineMode.MILKDROP) {
                            vis.activePreset?.let { preset ->
                                IconButton(onClick = { onToggleFavorite(preset.id) }) {
                                    Icon(
                                        imageVector = if (preset.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                        contentDescription = "Favorite preset",
                                        tint = if (preset.isFavorite) MaterialTheme.colorScheme.primary else Color.White
                                    )
                                }
                            }
                        }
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
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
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
                        Spacer(modifier = Modifier.height(6.dp))

                        if (activeEngineMode == VisualizationEngineMode.MILKDROP ||
                            activeEngineMode == VisualizationEngineMode.SHADER_ENGINE
                        ) {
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
                        } else if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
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
                        } else {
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (activeEngineMode) {
                            VisualizationEngineMode.MILKDROP -> {
                                OutlinedButton(onClick = onPreviousPreset) {
                                    Icon(Icons.Outlined.SkipPrevious, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Prev Preset")
                                }
                            }
                            VisualizationEngineMode.SHADER_ENGINE -> {
                                OutlinedButton(onClick = { onSelectVisualizationMode(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) }) {
                                    Text("Oscilloscope")
                                }
                            }
                            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
                            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                                OutlinedButton(onClick = {
                                    val nextMode = if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
                                        VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
                                    } else {
                                        VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
                                    }
                                    onSelectVisualizationMode(nextMode)
                                }) {
                                    Text(
                                        if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) "Switch to XY"
                                        else "Switch to X-T"
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                imageVector = if (uiState.playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        if (activeEngineMode == VisualizationEngineMode.MILKDROP) {
                            OutlinedButton(onClick = onNextPreset) {
                                Text("Next Preset")
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Outlined.SkipNext, contentDescription = null)
                            }
                        } else {
                            OutlinedButton(onClick = { showQuickSettings = !showQuickSettings }) {
                                Icon(Icons.Outlined.Tune, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Controls")
                            }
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
    val norm = (level / 1.5f).coerceIn(0f, 1f)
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
