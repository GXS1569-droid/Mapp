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
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationAutoSwitchConfig
import com.auralis.audio.domain.model.VisualizationAutoSwitchInterval
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDelayConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationPerformanceMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.PowerampSegmentedTabs
import com.auralis.audio.ui.components.UniversalVisualizationDelayControl
import com.auralis.audio.ui.components.VisualizerSurfaceView
import com.auralis.audio.ui.design.AuralisCornerRadius
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisSectionHeader
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.features.FeatureTileRegistry
import com.auralis.audio.ui.features.FeatureTileShortcutStrip
import com.auralis.audio.ui.viewmodel.AuralisUiState
import com.auralis.audio.visualization.engine.VisualizationRegistry
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VisualizerScreen(
    uiState: AuralisUiState,
    renderer: GLSurfaceView.Renderer?,
    isRouteActive: Boolean = true,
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
    onUpdateDelayMs: (Int) -> Unit = {},
    onTouchInput: (Float, Float, Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSurfaceActiveChanged: (String, Boolean) -> Unit = { _, _ -> },
    onAdvanceSmart: () -> Unit = { onNextVisualization(null) },
    onUpdatePerformanceMode: (VisualizationPerformanceMode) -> Unit = {},
    onUpdateAutoSwitchConfig: (VisualizationAutoSwitchConfig) -> Unit = {},
    onEnqueueVisualization: (String, Boolean) -> Unit = { _, _ -> },
    onRemoveFromQueue: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    onSelectPlaylist: (String?) -> Unit = {},
    onCreatePlaylist: (String, List<String>) -> Unit = { _, _ -> },
    onAddActiveToPlaylist: (String, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (String) -> Unit = {},
    onExecuteFeatureTile: (FeatureTileDefinition) -> Unit = {},
    onOpenCustomizeFeatures: () -> Unit = {},
    focusPresetsSignal: Boolean = false,
    onConsumeFocusPresets: () -> Unit = {},
    onSetLaserShowOperatingMode: (LaserShowOperatingMode) -> Unit = {},
    onSelectLaserShowScene: (LaserShowSceneType) -> Unit = {},
    onTriggerNextLaserShowScene: () -> Unit = {},
    onSelectLaserShowBeamStyle: (LaserShowBeamStyle) -> Unit = {},
    onUpdateLaserShowSettings: (LaserShowSettings) -> Unit = {},
    onResetLaserShowSettings: () -> Unit = {},
    onApplyLaserShowPreset: (LaserShowPreset) -> Unit = {},
    onSaveCustomLaserShowPreset: (String) -> Unit = {},
    onRenameCustomLaserShowPreset: (String, String) -> Unit = { _, _ -> },
    onDuplicateLaserShowPreset: (String) -> Unit = {},
    onDeleteCustomLaserShowPreset: (String) -> Unit = {},
    onClearLaserShowPresetStatus: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val vis = uiState.visualizer
    val mode = uiState.settings.controlMode
    val keepScreenOn = uiState.settings.keepScreenOnVisualizer
    val uiConfig = LocalAuralisUiConfig.current
    val stageCorner = uiConfig.componentStyle.cornerRadiusDp.dp
    var showQueueAndPlaylistDialog by remember { mutableStateOf(false) }
    val presetsRequester = remember { BringIntoViewRequester() }
    val visualShortcutTiles = remember(uiState.featureCustomization) {
        FeatureTileRegistry.activeDefinitionsFor(
            uiState.featureCustomization,
            FeatureTileDestination.VISUALIZATION_SHORTCUTS
        )
    }

    LaunchedEffect(focusPresetsSignal, vis.visualizationMode) {
        if (focusPresetsSignal && vis.visualizationMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
            delay(80L)
            runCatching { presetsRequester.bringIntoView() }
            onConsumeFocusPresets()
        }
    }

    if (vis.isFullScreen) {
        FullScreenVisualizerOverlay(
            uiState = uiState,
            renderer = renderer,
            isRouteActive = isRouteActive,
            keepScreenOn = keepScreenOn,
            onTouchInput = onTouchInput,
            onExitFullScreen = { onSetFullScreen(false) },
            onSelectVisualizationMode = onSelectVisualizationMode,
            onSelectVisualization = onSelectVisualization,
            onNextVisualization = onAdvanceSmart,
            onPreviousVisualization = { onPreviousVisualization(null) },
            onUpdateVisualizationConfig = onUpdateVisualizationConfig,
            onUpdateAutoSwitchConfig = onUpdateAutoSwitchConfig,
            onUpdateOscilloscopeSettings = onUpdateOscilloscopeSettings,
            onTogglePlayPause = onTogglePlayPause,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onUpdateBrightness = onUpdateBrightness,
            onUpdateSensitivity = onUpdateSensitivity,
            onUpdateDelayMs = onUpdateDelayMs,
            onSurfaceActiveChanged = onSurfaceActiveChanged,
            onSetLaserShowOperatingMode = onSetLaserShowOperatingMode,
            onSelectLaserShowScene = onSelectLaserShowScene,
            onTriggerNextLaserShowScene = onTriggerNextLaserShowScene,
            onSelectLaserShowBeamStyle = onSelectLaserShowBeamStyle,
            onUpdateLaserShowSettings = onUpdateLaserShowSettings
        )
        return
    }

    if (showQueueAndPlaylistDialog) {
        VisualQueueAndPlaylistDialog(
            uiState = uiState,
            onDismiss = { showQueueAndPlaylistDialog = false },
            onSelectVisualization = onSelectVisualization,
            onEnqueueActive = { playNext -> onEnqueueVisualization(vis.activeVisualizationId, playNext) },
            onRemoveQueueIndex = onRemoveFromQueue,
            onClearQueue = onClearQueue,
            onSelectPlaylist = onSelectPlaylist,
            onCreatePlaylist = onCreatePlaylist,
            onAddActiveToPlaylist = onAddActiveToPlaylist,
            onDeletePlaylist = onDeletePlaylist
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val activeEngineMode = vis.visualizationMode
        val oscTelemetry = vis.oscilloscopeTelemetry

        // Studio Header + Engine Mode Switcher
        PowerampHardwarePanel(contentPadding = 12.dp, highlighted = vis.enabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = vis.engineName.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        PowerampMetricBadge(
                            text = when {
                                !vis.lastErrorMessage.isNullOrBlank() -> "ERR"
                                vis.enabled -> "${vis.measuredFps} FPS"
                                else -> "PAUSED"
                            },
                            highlighted = vis.enabled && vis.lastErrorMessage.isNullOrBlank()
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when (activeEngineMode) {
                            VisualizationEngineMode.AURALIS_VISUAL_ENGINE ->
                                "${vis.activeMainCategory.shortName} (Cat ${vis.activeVisualizationCategory.code}) · ${vis.activeVisualizationName} · ${vis.activeConfig.palette.displayName}"
                            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> {
                                val trig = if (oscTelemetry.triggered) "TRIG LOCK" else "AUTO"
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
                            VisualizationEngineMode.LASER_SHOW -> {
                                val laser = vis.laserShowState
                                val lt = laser.telemetry
                                val ls = laser.settings
                                val sceneDesc = if (lt.isTransitioning && lt.outgoingScene != null) {
                                    "${lt.outgoingScene.shortLabel} -> ${lt.activeScene.shortLabel}"
                                } else {
                                    lt.activeScene.displayName
                                }
                                "$sceneDesc · ${ls.beamStyle.shortLabel} · ${ls.operatingMode.shortLabel} · ${ls.colorPalette.displayName}"
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onOpenBrowser,
                    shape = RoundedCornerShape(AuralisCornerRadius.sm),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Icon(Icons.Outlined.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "All ${vis.availableVisualizations.size}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            PowerampSegmentedTabs(
                items = VisualizationEngineMode.entries,
                selectedItem = activeEngineMode,
                labelFor = { it.shortLabel },
                onSelect = onSelectVisualizationMode
            )

            if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AuralisCornerRadius.sm))
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            RoundedCornerShape(AuralisCornerRadius.sm)
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { onPreviousVisualization(null) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Outlined.SkipPrevious,
                            contentDescription = "Previous visualization",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = vis.activeVisualizationName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${vis.activeMainCategory.displayName} (Cat ${vis.activeVisualizationCategory.code})",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val isFav = vis.activeVisualizationId in vis.favoriteVisualizationIds
                    IconButton(
                        onClick = { onToggleFavoriteVisualization(vis.activeVisualizationId) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "Toggle favorite",
                            tint = if (isFav) Color(0xFFFFD166) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { onNextVisualization(null) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Outlined.SkipNext,
                            contentDescription = "Next visualization",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                val categoryPeers = remember(
                    vis.availableVisualizations,
                    vis.activeMainCategory,
                    vis.activeVisualizationCategory
                ) {
                    vis.availableVisualizations.filter {
                        it.belongsToMainCategory(vis.activeMainCategory) ||
                            it.category == vis.activeVisualizationCategory
                    }
                }
                if (categoryPeers.size > 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val peersListState = rememberLazyListState()
                    LazyRow(
                        state = peersListState,
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = peersListState),
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(categoryPeers, key = { it.id }) { peer ->
                            AuralisFilterPill(
                                label = peer.name,
                                selected = peer.id == vis.activeVisualizationId,
                                onClick = { onSelectVisualization(peer.id) }
                            )
                        }
                    }
                }
            } else if (activeEngineMode == VisualizationEngineMode.LASER_SHOW) {
                Spacer(modifier = Modifier.height(10.dp))
                LaserShowHeaderSceneSelector(
                    laserShowState = vis.laserShowState,
                    onSetOperatingMode = onSetLaserShowOperatingMode,
                    onSelectScene = onSelectLaserShowScene,
                    onSelectBeamStyle = onSelectLaserShowBeamStyle,
                    onTriggerNextScene = onTriggerNextLaserShowScene
                )
            }
        }

        FeatureTileShortcutStrip(
            title = "Visual Shortcuts",
            activeTiles = visualShortcutTiles,
            uiState = uiState,
            onExecuteTile = onExecuteFeatureTile,
            onCustomize = onOpenCustomizeFeatures
        )

        vis.lastErrorMessage?.takeIf { it.isNotBlank() }?.let { err ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Renderer Diagnostic", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        vis.fallbackNotice?.takeIf { it.isNotBlank() }?.let { notice ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // OpenGL ES 3.0 Stage & Live Telemetry
        PowerampHardwarePanel(
            contentPadding = 12.dp,
            highlighted = uiState.playback.isPlaying && vis.enabled
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.33f)
                    .clip(RoundedCornerShape(stageCorner))
                    .background(Color(0xFF040507))
                    .border(
                        width = if (uiState.playback.isPlaying && vis.enabled) 1.3.dp else 1.dp,
                        color = if (uiState.playback.isPlaying && vis.enabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        },
                        shape = RoundedCornerShape(stageCorner)
                    )
            ) {
                if (renderer != null && isRouteActive) {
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

                IconButton(
                    onClick = { onSetFullScreen(true) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(AuralisCornerRadius.sm))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(AuralisCornerRadius.sm))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fullscreen,
                        contentDescription = "Enter full-screen visualization",
                        tint = Color.White
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                            )
                        )
                        .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (activeEngineMode) {
                            VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> vis.activeVisualizationName
                            VisualizationEngineMode.LASER_SHOW ->
                                "Laser Show · ${vis.laserShowState.telemetry.activeScene.displayName}"
                            else -> activeEngineMode.displayName
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = when (activeEngineMode) {
                            VisualizationEngineMode.AURALIS_VISUAL_ENGINE ->
                                "${vis.measuredFps} FPS · ${vis.quality.displayName}"
                            VisualizationEngineMode.LASER_SHOW ->
                                "${vis.laserShowState.settings.beamStyle.shortLabel} · ${vis.measuredFps} FPS"
                            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> {
                                val osc = vis.oscilloscopeSettings
                                val shownTb = if (oscTelemetry.effectiveTimebaseMsPerDiv > 0f &&
                                    kotlin.math.abs(oscTelemetry.effectiveTimebaseMsPerDiv - osc.timebaseMsPerDiv) > 0.1f
                                ) oscTelemetry.effectiveTimebaseMsPerDiv else osc.timebaseMsPerDiv
                                "${String.format("%.1f", shownTb)} ms/div · ${vis.measuredFps} FPS"
                            }
                            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE ->
                                "${String.format("%.1f", vis.oscilloscopeSettings.xyGain)}x · ${vis.measuredFps} FPS"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BandMeterChip("BASS", vis.currentBassLevel, Modifier.weight(1f))
                    BandMeterChip("MID", vis.currentMidLevel, Modifier.weight(1f))
                    BandMeterChip("TREB", vis.currentTrebleLevel, Modifier.weight(1f))
                    BandMeterChip("BEAT", vis.currentBeatPulse, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(6.dp))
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
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Peak ${String.format("%.2f", vis.currentPeakLevel)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            } else if (activeEngineMode == VisualizationEngineMode.LASER_SHOW) {
                LaserShowTelemetryBar(laserShowState = vis.laserShowState)
                Spacer(modifier = Modifier.height(10.dp))
            } else if (vis.oscilloscopeSettings.showReadouts) {
                OscilloscopeTelemetryBar(
                    mode = activeEngineMode,
                    settings = vis.oscilloscopeSettings,
                    telemetry = oscTelemetry
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (activeEngineMode) {
                            VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> "Auralis GLES 3.0 Engine"
                            VisualizationEngineMode.LASER_SHOW -> "Laser Show GLES 3.0 Engine"
                            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
                            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Oscilloscope Engine"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (uiState.playback.isPlaying) {
                            "Post-DSP stereo PCM active · Tap canvas for fullscreen"
                        } else {
                            "Idle until audio plays · Tap canvas for fullscreen"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = vis.enabled, onCheckedChange = onToggleVisualizer)
            }
        }

        PowerampHardwarePanel(contentPadding = 12.dp) {
            UniversalVisualizationDelayControl(
                delayMs = vis.visualizationDelayMs,
                onDelayChange = onUpdateDelayMs
            )
        }

        if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE ||
            activeEngineMode == VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
        ) {
            PowerampHardwarePanel(contentPadding = 12.dp) {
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

            PowerampHardwarePanel(contentPadding = 12.dp) {
                OscilloscopeAppearanceCard(
                    settings = vis.oscilloscopeSettings,
                    controlMode = mode,
                    targetFps = vis.targetFps,
                    onUpdateTargetFps = onUpdateTargetFps,
                    onUpdateSettings = onUpdateOscilloscopeSettings,
                    onResetSettings = onResetOscilloscopeSettings
                )
            }
        } else if (activeEngineMode == VisualizationEngineMode.LASER_SHOW) {
            LaserShowWorkspaceSection(
                laserShowState = vis.laserShowState,
                controlMode = mode,
                targetFps = vis.targetFps,
                onUpdateTargetFps = onUpdateTargetFps,
                onSetOperatingMode = onSetLaserShowOperatingMode,
                onSelectScene = onSelectLaserShowScene,
                onTriggerNextScene = onTriggerNextLaserShowScene,
                onSelectBeamStyle = onSelectLaserShowBeamStyle,
                onUpdateSettings = onUpdateLaserShowSettings,
                onResetSettings = onResetLaserShowSettings,
                onApplyPreset = onApplyLaserShowPreset,
                onSaveCustomPreset = onSaveCustomLaserShowPreset,
                onRenameCustomPreset = onRenameCustomLaserShowPreset,
                onDuplicatePreset = onDuplicateLaserShowPreset,
                onDeleteCustomPreset = onDeleteCustomLaserShowPreset,
                onClearPresetStatus = onClearLaserShowPresetStatus
            )
        } else {
            PowerampHardwarePanel(contentPadding = 12.dp) {
                AuralisSectionHeader(
                    title = "Engine Gain & Performance",
                    badgeText = "${vis.quality.displayName}"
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
                if (mode != ControlMode.BASIC) {
                    SliderControlRow(
                        label = "Beat Sensitivity",
                        valueText = "${String.format("%.2f", vis.beatDetectionSensitivity)}x",
                        value = vis.beatDetectionSensitivity,
                        range = 0.2f..2.5f,
                        onValueChange = { onUpdateSensitivity(vis.audioSensitivity, it) }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Render Quality & FFT Resolution",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    PowerampSegmentedTabs(
                        items = VisualizerQuality.entries,
                        selectedItem = vis.quality,
                        labelFor = { it.displayName },
                        onSelect = onUpdateQuality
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
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Adaptive Performance Mode",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Scale ${(vis.adaptiveWorkloadScale * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualizationPerformanceMode.entries.forEach { pMode ->
                        AuralisFilterPill(
                            label = pMode.displayName,
                            selected = vis.performanceMode == pMode,
                            onClick = { onUpdatePerformanceMode(pMode) }
                        )
                    }
                }
            }

            PowerampHardwarePanel(contentPadding = 12.dp) {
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
                            text = "Auto-Switch, Queue & Playlists",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val activePl = vis.playlists.firstOrNull { it.id == vis.activePlaylistId }
                        Text(
                            text = buildString {
                                append(if (vis.autoSwitchConfig.isEnabled) "Every ${vis.autoSwitchConfig.interval.label}" else "Manual switch")
                                if (activePl != null) append(" · ${activePl.name}")
                                if (vis.visualizationQueue.isNotEmpty()) append(" · ${vis.visualizationQueue.size} queued")
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(onClick = { showQueueAndPlaylistDialog = true }) {
                        Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Manage", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualizationAutoSwitchInterval.entries.forEach { interval ->
                        AuralisFilterPill(
                            label = interval.label,
                            selected = vis.autoSwitchConfig.interval == interval,
                            onClick = {
                                onUpdateAutoSwitchConfig(vis.autoSwitchConfig.copy(interval = interval))
                            }
                        )
                    }
                    AuralisFilterPill(
                        label = "Shuffle",
                        selected = vis.autoSwitchConfig.shuffle,
                        leadingIcon = Icons.Outlined.Shuffle,
                        onClick = {
                            onUpdateAutoSwitchConfig(vis.autoSwitchConfig.copy(shuffle = !vis.autoSwitchConfig.shuffle))
                        }
                    )
                    AuralisFilterPill(
                        label = "Pause w/ Audio",
                        selected = vis.autoSwitchConfig.pauseWhenAudioPaused,
                        onClick = {
                            onUpdateAutoSwitchConfig(
                                vis.autoSwitchConfig.copy(pauseWhenAudioPaused = !vis.autoSwitchConfig.pauseWhenAudioPaused)
                            )
                        }
                    )
                }
            }

            Box(modifier = Modifier.bringIntoViewRequester(presetsRequester)) {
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
}

@Composable
private fun FullScreenVisualizerOverlay(
    uiState: AuralisUiState,
    renderer: GLSurfaceView.Renderer?,
    isRouteActive: Boolean,
    keepScreenOn: Boolean,
    onTouchInput: (Float, Float, Boolean) -> Unit,
    onExitFullScreen: () -> Unit,
    onSelectVisualizationMode: (VisualizationEngineMode) -> Unit,
    onSelectVisualization: (String) -> Unit,
    onNextVisualization: () -> Unit,
    onPreviousVisualization: () -> Unit,
    onUpdateVisualizationConfig: (VisualizationConfig) -> Unit,
    onUpdateAutoSwitchConfig: (VisualizationAutoSwitchConfig) -> Unit,
    onUpdateOscilloscopeSettings: (OscilloscopeSettings) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onUpdateBrightness: (Float) -> Unit,
    onUpdateSensitivity: (Float, Float) -> Unit,
    onUpdateDelayMs: (Int) -> Unit = {},
    onSurfaceActiveChanged: (String, Boolean) -> Unit,
    onSetLaserShowOperatingMode: (LaserShowOperatingMode) -> Unit,
    onSelectLaserShowScene: (LaserShowSceneType) -> Unit,
    onTriggerNextLaserShowScene: () -> Unit,
    onSelectLaserShowBeamStyle: (LaserShowBeamStyle) -> Unit,
    onUpdateLaserShowSettings: (LaserShowSettings) -> Unit
) {
    val vis = uiState.visualizer
    val activeEngineMode = vis.visualizationMode
    val osc = vis.oscilloscopeSettings
    val oscTelemetry = vis.oscilloscopeTelemetry
    val uiConfig = LocalAuralisUiConfig.current
    val fsLayout = uiConfig.layoutFor(CustomizableScreenId.FULLSCREEN_VISUALIZER)
    val showTopHud = fsLayout.isVisible(UiComponentId.FS_VIS_TOP_HUD)
    val showEngineControls = fsLayout.isVisible(UiComponentId.FS_VIS_ENGINE_CONTROLS)
    val showTransportHud = fsLayout.isVisible(UiComponentId.FS_VIS_TRANSPORT_HUD)
    val view = LocalView.current
    var showHud by remember { mutableStateOf(true) }
    var showQuickSettings by remember { mutableStateOf(false) }
    var pinControls by remember { mutableStateOf(false) }

    BackHandler { onExitFullScreen() }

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

    LaunchedEffect(showHud, showQuickSettings, pinControls) {
        if (showHud && !showQuickSettings && !pinControls) {
            delay(4000L)
            showHud = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (renderer != null && isRouteActive) {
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
                if (showTopHud) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF040507).copy(alpha = 0.88f), Color.Transparent)
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (activeEngineMode) {
                                    VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> vis.activeVisualizationName
                                    VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> "Classic Oscilloscope (X-T)"
                                    VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Stereo XY (Lissajous)"
                                    VisualizationEngineMode.LASER_SHOW ->
                                        "Laser Show · ${vis.laserShowState.telemetry.activeScene.displayName}"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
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
                                        ) oscTelemetry.effectiveTimebaseMsPerDiv else osc.timebaseMsPerDiv
                                        "${vis.measuredFps} FPS · ${if (oscTelemetry.triggered) "TRIG LOCK" else "AUTO"} · ${String.format("%.1f", shownTb)} ms/div · ${uiState.playback.currentTrack?.title ?: "No Track"}"
                                    }
                                    VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE ->
                                        "${vis.measuredFps} FPS · Phase ${String.format("%+.2f", oscTelemetry.stereoCorrelation)} · ${uiState.playback.currentTrack?.title ?: "No Track"}"
                                    VisualizationEngineMode.LASER_SHOW -> {
                                        val ls = vis.laserShowState.settings
                                        "${vis.measuredFps} FPS · ${ls.beamStyle.shortLabel} · ${ls.operatingMode.shortLabel} · ${uiState.playback.currentTrack?.title ?: "No Track"}"
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = Color(0xFFB3C2D6),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row {
                            IconButton(onClick = { pinControls = !pinControls }) {
                                Icon(
                                    imageVector = if (pinControls) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                    contentDescription = if (pinControls) "Unpin HUD controls" else "Pin HUD controls",
                                    tint = if (pinControls) MaterialTheme.colorScheme.primary else Color.White
                                )
                            }
                            if (showEngineControls) {
                                IconButton(onClick = { showQuickSettings = !showQuickSettings }) {
                                    Icon(Icons.Outlined.Tune, contentDescription = "Quick settings", tint = Color.White)
                                }
                            }
                            IconButton(onClick = onExitFullScreen) {
                                Icon(Icons.Outlined.FullscreenExit, contentDescription = "Exit full screen", tint = Color.White)
                            }
                        }
                    }
                } else {
                    IconButton(
                        onClick = onExitFullScreen,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF050608).copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Outlined.FullscreenExit, contentDescription = "Exit full screen", tint = Color.White)
                    }
                }

                if (showTransportHud || (showQuickSettings && showEngineControls)) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color(0xFF040507).copy(alpha = 0.90f))
                                )
                            )
                            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showQuickSettings && showEngineControls) {
                            PowerampSegmentedTabs(
                                items = VisualizationEngineMode.entries,
                                selectedItem = activeEngineMode,
                                labelFor = { it.shortLabel },
                                onSelect = onSelectVisualizationMode
                            )

                        when (activeEngineMode) {
                            VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AuralisColorPalette.entries.forEach { pal ->
                                        AuralisFilterPill(
                                            label = pal.displayName,
                                            selected = vis.activeConfig.palette == pal,
                                            onClick = { onUpdateVisualizationConfig(vis.activeConfig.copy(palette = pal)) }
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
                            VisualizationEngineMode.LASER_SHOW -> {
                                LaserShowFullScreenQuickControls(
                                    laserShowState = vis.laserShowState,
                                    onSetOperatingMode = onSetLaserShowOperatingMode,
                                    onSelectScene = onSelectLaserShowScene,
                                    onSelectBeamStyle = onSelectLaserShowBeamStyle,
                                    onUpdateSettings = onUpdateLaserShowSettings
                                )
                            }
                        }

                        UniversalVisualizationDelayControl(
                            delayMs = vis.visualizationDelayMs,
                            onDelayChange = onUpdateDelayMs,
                            titleColor = Color.White,
                            subtitleColor = Color(0xFFB3C2D6),
                            showSubtitle = false
                        )
                    }

                    if (showTransportHud) {
                        if (activeEngineMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                            val quickStripVisuals = remember(
                                vis.availableVisualizations,
                                vis.activeMainCategory,
                                vis.activePlaylistId,
                                vis.playlists,
                                vis.recentVisualizationIds
                            ) {
                                val plIds = vis.playlists.firstOrNull { it.id == vis.activePlaylistId }?.visualizationIds.orEmpty()
                                val combinedIds = (plIds + vis.recentVisualizationIds).distinct()
                                val resolved = combinedIds.mapNotNull { VisualizationRegistry.findDescriptor(it) }
                                val peers = vis.availableVisualizations.filter { it.belongsToMainCategory(vis.activeMainCategory) }
                                (resolved + peers).distinctBy { it.id }.take(18)
                            }
                            if (quickStripVisuals.isNotEmpty()) {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(quickStripVisuals, key = { "fs_strip_${it.id}" }) { itemDesc ->
                                        val selected = itemDesc.id == vis.activeVisualizationId
                                        Surface(
                                            modifier = Modifier
                                                .width(96.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onSelectVisualization(itemDesc.id) },
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF0E1420),
                                            border = BorderStroke(
                                                if (selected) 1.6.dp else 1.dp,
                                                if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.22f)
                                            )
                                        ) {
                                            Column {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(42.dp)
                                                        .background(Color(itemDesc.defaultConfig.effectiveBackgroundArgb()))
                                                ) {
                                                    VisualizationCardThumbnail(descriptor = itemDesc, modifier = Modifier.fillMaxSize())
                                                }
                                                Text(
                                                    text = itemDesc.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AuralisFilterPill(
                                    label = if (vis.autoSwitchConfig.isEnabled) "Auto ${vis.autoSwitchConfig.interval.label}" else "Auto Off",
                                    selected = vis.autoSwitchConfig.isEnabled,
                                    leadingIcon = Icons.Outlined.Timer,
                                    onClick = {
                                        val nextInt = if (vis.autoSwitchConfig.isEnabled) {
                                            VisualizationAutoSwitchInterval.OFF
                                        } else {
                                            VisualizationAutoSwitchInterval.SEC_30
                                        }
                                        onUpdateAutoSwitchConfig(vis.autoSwitchConfig.copy(interval = nextInt))
                                    }
                                )
                                AuralisFilterPill(
                                    label = "Shuffle",
                                    selected = vis.autoSwitchConfig.shuffle,
                                    leadingIcon = Icons.Outlined.Shuffle,
                                    onClick = {
                                        onUpdateAutoSwitchConfig(vis.autoSwitchConfig.copy(shuffle = !vis.autoSwitchConfig.shuffle))
                                    }
                                )
                            }
                        }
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
                            } else if (activeEngineMode == VisualizationEngineMode.LASER_SHOW) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(onClick = onTriggerNextLaserShowScene) {
                                        Text("Next", color = Color.White)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val styles = LaserShowBeamStyle.entries
                                            val nextIdx = (styles.indexOf(vis.laserShowState.settings.beamStyle) + 1) % styles.size
                                            onSelectLaserShowBeamStyle(styles[nextIdx])
                                        }
                                    ) {
                                        Text(vis.laserShowState.settings.beamStyle.shortLabel, color = Color.White)
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        val nextMode = if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
                                            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
                                        } else {
                                            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
                                        }
                                        onSelectVisualizationMode(nextMode)
                                    }
                                ) {
                                    Text(
                                        text = if (activeEngineMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) "XY" else "X-T",
                                        color = Color.White
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = onSkipPrevious,
                                    enabled = uiState.playback.queue.isNotEmpty()
                                ) {
                                    Icon(
                                        Icons.Outlined.SkipPrevious,
                                        contentDescription = "Previous Track",
                                        tint = if (uiState.playback.queue.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.45f)
                                    )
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
                                IconButton(
                                    onClick = onSkipNext,
                                    enabled = uiState.playback.queue.isNotEmpty()
                                ) {
                                    Icon(
                                        Icons.Outlined.SkipNext,
                                        contentDescription = "Next Track",
                                        tint = if (uiState.playback.queue.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.45f)
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val target = when (activeEngineMode) {
                                        VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> VisualizationEngineMode.LASER_SHOW
                                        VisualizationEngineMode.LASER_SHOW -> VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
                                        VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
                                        VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> VisualizationEngineMode.AURALIS_VISUAL_ENGINE
                                    }
                                    onSelectVisualizationMode(target)
                                }
                            ) {
                                Text(
                                    text = when (activeEngineMode) {
                                        VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> "Laser"
                                        VisualizationEngineMode.LASER_SHOW -> "Scope"
                                        VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
                                        VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> "Visuals"
                                    },
                                    color = Color.White
                                )
                            }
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
private fun VisualQueueAndPlaylistDialog(
    uiState: AuralisUiState,
    onDismiss: () -> Unit,
    onSelectVisualization: (String) -> Unit,
    onEnqueueActive: (Boolean) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onSelectPlaylist: (String?) -> Unit,
    onCreatePlaylist: (String, List<String>) -> Unit,
    onAddActiveToPlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    val vis = uiState.visualizer
    var newPlaylistName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Visual Queue & Playlists", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Up Next Queue (${vis.visualizationQueue.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onEnqueueActive(false) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Queue Current", maxLines = 1)
                    }
                    if (vis.visualizationQueue.isNotEmpty()) {
                        TextButton(onClick = onClearQueue) { Text("Clear") }
                    }
                }
                if (vis.visualizationQueue.isEmpty()) {
                    Text(
                        text = "Queue is empty. Add visuals from the browser or active view.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    vis.visualizationQueue.forEachIndexed { idx, qId ->
                        val qDesc = VisualizationRegistry.findDescriptor(qId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSelectVisualization(qId) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${idx + 1}. ${qDesc?.name ?: qId}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { onRemoveQueueIndex(idx) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Visualization Playlists",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        placeholder = { Text("New playlist name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newPlaylistName.isNotBlank()) {
                                onCreatePlaylist(newPlaylistName, listOf(vis.activeVisualizationId))
                                newPlaylistName = ""
                            }
                        },
                        enabled = newPlaylistName.isNotBlank()
                    ) {
                        Text("Create")
                    }
                }

                AuralisFilterPill(
                    label = "All Catalog",
                    countBadge = "${vis.availableVisualizations.size}",
                    selected = vis.activePlaylistId == null,
                    onClick = { onSelectPlaylist(null) }
                )

                vis.playlists.forEach { pl ->
                    val active = vis.activePlaylistId == pl.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectPlaylist(pl.id) },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${pl.visualizationIds.size} visuals · ${if (pl.isBuiltIn) "Curated" else "Custom"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!pl.isBuiltIn) {
                                Row {
                                    TextButton(onClick = { onAddActiveToPlaylist(pl.id, vis.activeVisualizationId) }) {
                                        Text("+Current")
                                    }
                                    IconButton(
                                        onClick = { onDeletePlaylist(pl.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
