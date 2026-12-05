package com.auralis.audio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.AudioStudioFocusTarget
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.ui.components.ControlModeSelector
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.design.AuralisCornerRadius
import com.auralis.audio.ui.design.AuralisSpacing
import com.auralis.audio.ui.design.AuralisStyledSurface
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.features.FeatureTileRegistry
import com.auralis.audio.ui.features.FeatureTileShortcutStrip
import com.auralis.audio.ui.navigation.EqualizerWorkspaceTab
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.launch

/**
 * Unified Audio Studio combining Equalizer (Page 0) and DSP Effects (Page 1)
 * in a swipeable [HorizontalPager] with gesture-lock protection during fader/knob/graph drags.
 */
@Composable
fun AudioStudioScreen(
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
    onExecuteFeatureTile: (FeatureTileDefinition) -> Unit = {},
    onOpenCustomizeFeatures: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var lastEqSubTabName by rememberSaveable {
        mutableStateOf(
            if (activeWorkspaceTab != EqualizerWorkspaceTab.EFFECTS) {
                activeWorkspaceTab.name
            } else if (uiState.equalizer.topology == EqualizerTopology.PARAMETRIC) {
                EqualizerWorkspaceTab.PARAMETRIC.name
            } else {
                EqualizerWorkspaceTab.GRAPHIC.name
            }
        )
    }

    LaunchedEffect(activeWorkspaceTab) {
        if (activeWorkspaceTab != EqualizerWorkspaceTab.EFFECTS) {
            lastEqSubTabName = activeWorkspaceTab.name
        }
    }

    val lastEqSubTab = runCatching { EqualizerWorkspaceTab.valueOf(lastEqSubTabName) }
        .getOrDefault(EqualizerWorkspaceTab.GRAPHIC)

    val pagerState = rememberPagerState(
        initialPage = if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) 1 else 0,
        pageCount = { 2 }
    )
    val coroutineScope = rememberCoroutineScope()
    var isDraggingControl by remember { mutableStateOf(false) }

    val pendingFocus by viewModel.pendingAudioStudioFocus.collectAsStateWithLifecycle()
    LaunchedEffect(pendingFocus) {
        val target = pendingFocus ?: return@LaunchedEffect
        when (target) {
            AudioStudioFocusTarget.REVERB,
            AudioStudioFocusTarget.COMPRESSOR,
            AudioStudioFocusTarget.STEREO_MATRIX,
            AudioStudioFocusTarget.LIMITER,
            AudioStudioFocusTarget.EFFECT_PRESETS,
            AudioStudioFocusTarget.DIAGNOSTICS -> {
                onSelectWorkspaceTab(EqualizerWorkspaceTab.EFFECTS)
                if (pagerState.currentPage != 1) {
                    pagerState.animateScrollToPage(1)
                }
            }
            AudioStudioFocusTarget.EQ_PRESETS -> {
                onSelectWorkspaceTab(lastEqSubTab)
                if (pagerState.currentPage != 0) {
                    pagerState.animateScrollToPage(0)
                }
            }
            AudioStudioFocusTarget.NONE -> Unit
        }
    }

    LaunchedEffect(activeWorkspaceTab) {
        val targetPage = if (activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) 1 else 0
        if (pagerState.currentPage != targetPage && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage == 1 && activeWorkspaceTab != EqualizerWorkspaceTab.EFFECTS) {
            onSelectWorkspaceTab(EqualizerWorkspaceTab.EFFECTS)
        } else if (pagerState.settledPage == 0 && activeWorkspaceTab == EqualizerWorkspaceTab.EFFECTS) {
            onSelectWorkspaceTab(lastEqSubTab)
        }
    }

    val eq = uiState.equalizer
    val fx = uiState.effects
    val semanticColors = LocalAuralisSemanticColors.current
    val activeEffectPreset = uiState.effectPresets.firstOrNull { it.id == fx.activeEffectPresetId }
    val studioShortcutTiles = remember(uiState.featureCustomization) {
        FeatureTileRegistry.activeDefinitionsFor(
            uiState.featureCustomization,
            FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Unified Audio Studio top page switcher & status indicator
        AuralisStyledSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AuralisSpacing.md, vertical = AuralisSpacing.xs),
            contentPadding = 12.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AudioStudioPageTab(
                        title = "Equalizer",
                        subtitle = if (eq.enabled) "ON" else "BYPASS",
                        selected = pagerState.currentPage == 0,
                        active = eq.enabled,
                        onClick = {
                            onSelectWorkspaceTab(lastEqSubTab)
                            coroutineScope.launch { pagerState.animateScrollToPage(0) }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AudioStudioPageTab(
                        title = "Effects",
                        subtitle = if (fx.effectsMasterEnabled) "ON" else "OFF",
                        selected = pagerState.currentPage == 1,
                        active = fx.effectsMasterEnabled,
                        onClick = {
                            onSelectWorkspaceTab(EqualizerWorkspaceTab.EFFECTS)
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (pagerState.currentPage == 0) {
                            "Page 1/2 · Swipe for Effects · −0.15 dBFS safety guard"
                        } else {
                            "Page 2/2 · Swipe for Equalizer · 64-bit DSP chain"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(2) { index ->
                            Box(
                                modifier = Modifier
                                    .size(width = if (pagerState.currentPage == index) 20.dp else 6.dp, height = 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (pagerState.currentPage == index) {
                                            semanticColors.primaryAccent
                                        } else {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                        }
                                    )
                            )
                        }
                    }
                }
            }
        }

        FeatureTileShortcutStrip(
            title = "Studio Shortcuts",
            activeTiles = studioShortcutTiles,
            uiState = uiState,
            onExecuteTile = onExecuteFeatureTile,
            onCustomize = onOpenCustomizeFeatures,
            horizontalPadding = AuralisSpacing.md,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
        )

        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isDraggingControl,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            when (page) {
                0 -> {
                    EqualizerScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        activeWorkspaceTab = lastEqSubTab,
                        onSelectWorkspaceTab = { tab ->
                            lastEqSubTabName = tab.name
                            onSelectWorkspaceTab(tab)
                        },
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
                        showEffectsWorkspaceTab = false,
                        focusTarget = if (pendingFocus == AudioStudioFocusTarget.EQ_PRESETS) pendingFocus else null,
                        onConsumeFocusTarget = viewModel::consumeAudioStudioFocus,
                        onInteractiveDragChanged = { dragging -> isDraggingControl = dragging }
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState(), enabled = !isDraggingControl)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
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
                            focusTarget = pendingFocus,
                            onConsumeFocusTarget = viewModel::consumeAudioStudioFocus,
                            onInteractiveDragChanged = { dragging -> isDraggingControl = dragging },
                            headerContent = {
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
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "DSP Effects Rack",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                PowerampMetricBadge(
                                                    text = if (fx.effectsMasterEnabled) "ON" else "OFF",
                                                    highlighted = fx.effectsMasterEnabled
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "Chain: ${activeEffectPreset?.name ?: "Custom Chain"} · 64-bit PCM",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Switch(
                                            checked = fx.effectsMasterEnabled,
                                            onCheckedChange = { enabled ->
                                                onUpdateEffects { it.copy(effectsMasterEnabled = enabled) }
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ControlModeSelector(
                                        selectedMode = uiState.settings.controlMode,
                                        onSelectMode = onSelectControlMode
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioStudioPageTab(
    title: String,
    subtitle: String,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalAuralisSemanticColors.current
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(AuralisCornerRadius.md))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(AuralisCornerRadius.md),
        color = if (selected) {
            semanticColors.primaryAccent.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = if (selected) {
                semanticColors.primaryAccent.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) semanticColors.primaryAccent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            PowerampMetricBadge(
                text = subtitle,
                highlighted = active
            )
        }
    }
}
