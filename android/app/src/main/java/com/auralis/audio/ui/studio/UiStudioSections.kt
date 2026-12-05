package com.auralis.audio.ui.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewQuilt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtVisSwitchStyle
import com.auralis.audio.domain.model.ComponentAlignment
import com.auralis.audio.domain.model.ComponentSizePreset
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.HeroPresentationMode
import com.auralis.audio.domain.model.HeroSizePreset
import com.auralis.audio.domain.model.NavTabId
import com.auralis.audio.domain.model.PreampPlacement
import com.auralis.audio.domain.model.ScreenComponentSlot
import com.auralis.audio.domain.model.ScreenLayoutConfig
import com.auralis.audio.domain.model.UiBackgroundMode
import com.auralis.audio.domain.model.UiButtonStyle
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.domain.model.UiEqSliderStyle
import com.auralis.audio.domain.model.UiFontFamilyOption
import com.auralis.audio.domain.model.UiFontWeightPreset
import com.auralis.audio.domain.model.UiIconStyle
import com.auralis.audio.domain.model.UiKnobStyle
import com.auralis.audio.domain.model.UiNavBarPosition
import com.auralis.audio.domain.model.UiNavBarStyle
import com.auralis.audio.domain.model.UiProfile
import com.auralis.audio.domain.model.UiTransitionCurve
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.navigation.AuralisDestination
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioOverviewSection(
    uiState: AuralisUiState,
    draft: UiConfig,
    activeProfile: UiProfile?,
    editMode: StudioEditMode,
    artworkManager: AlbumArtworkManager,
    onSetEditMode: (StudioEditMode) -> Unit,
    onNavigateSection: (StudioSection) -> Unit,
    onFocusSearch: () -> Unit,
    onSelectScreen: (CustomizableScreenId) -> Unit,
    onSelectComponentInLayout: (UiComponentId) -> Unit,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit,
    onRequestSaveAs: () -> Unit,
    onRequestRestoreDefaults: () -> Unit
) {
    val studio = uiState.studioState
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Active Identity & Edit Mode Switcher
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text(
                text = "WORKSPACE OVERVIEW",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "UI Studio lets you customize layouts, colors, fonts, controls, and navigation across all 12 Auralis screens with live preview, Undo/Redo, and sharable profiles.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onNavigateSection(StudioSection.DESIGN_SYSTEMS) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Design System", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(draft.designSystem.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(draft.designSystem.tagline, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onNavigateSection(StudioSection.PROFILES) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Active Profile", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(activeProfile?.name ?: "Custom Profile", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (studio.hasUnsavedChanges) "Draft modified" else "Saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Editing Experience Mode",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioEditMode.entries.forEach { mode ->
                    FilterChip(
                        selected = editMode == mode,
                        onClick = { onSetEditMode(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }
            Text(
                text = "${editMode.description} Switching modes never alters or resets your saved values.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Interactive Live Preview on Overview so users immediately see live effects
        UiStudioInteractivePreviewCard(
            draft = draft,
            selectedScreen = studio.selectedScreen,
            selectedComponentId = null,
            uiState = uiState,
            artworkManager = artworkManager,
            onSelectScreen = onSelectScreen,
            onSelectComponent = { comp ->
                onSelectComponentInLayout(comp)
            }
        )

        // Quick Actions
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text(
                text = "QUICK ACTIONS",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onFocusSearch) {
                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Search Any Setting")
                }
                OutlinedButton(onClick = { onNavigateSection(StudioSection.LAYOUT_EDITOR) }) {
                    Icon(Icons.Outlined.ViewQuilt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Layout Editor")
                }
                OutlinedButton(onClick = { onNavigateSection(StudioSection.COMPONENTS) }) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Style Components")
                }
                OutlinedButton(onClick = { onNavigateSection(StudioSection.APPEARANCE) }) {
                    Icon(Icons.Outlined.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Colors & Contrast")
                }
                OutlinedButton(onClick = onRequestSaveAs) {
                    Icon(Icons.Outlined.SaveAs, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Save As Profile")
                }
                OutlinedButton(onClick = onRequestRestoreDefaults) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Restore Defaults")
                }
            }
        }

        // Recent Customization Changes & Quick Reset Summary
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "RECENT DRAFT CHANGES",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (studio.hasUnsavedChanges) {
                    PowerampMetricBadge(text = "${studio.recentChanges.size.coerceAtLeast(1)} UNSAVED", highlighted = true)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (studio.recentChanges.isEmpty()) {
                Text(
                    text = "No unapplied changes yet. Edit any screen layout, color, or component to track changes here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    studio.recentChanges.forEach { change ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = change,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudioDesignSystemsSection(
    draft: UiConfig,
    highlightedSettingId: StudioSettingId?,
    onSelectDesignSystem: (UiDesignSystem) -> Unit
) {
    val isHighlighted = highlightedSettingId == StudioSettingId.DESIGN_SYSTEM_PRESET
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(isHighlighted) {
        if (isHighlighted) bringIntoView.bringIntoView()
    }

    Column(
        modifier = Modifier.bringIntoViewRequester(bringIntoView),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PowerampHardwarePanel(contentPadding = 12.dp, highlighted = isHighlighted) {
            Text(
                text = "4 AURALIS DESIGN SYSTEMS",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Switching a Design System loads its full panel material, typography, geometry, navigation dock, and animation style. Everything remains individually customizable afterward.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))

            UiDesignSystem.entries.forEach { sys ->
                val preset = remember(sys) { UiDesignSystemDefaults.presetFor(sys) }
                val selected = draft.designSystem == sys
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectDesignSystem(sys) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Visual swatch + mini corner card preview
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 40.dp, height = 34.dp)
                                    .clip(RoundedCornerShape((preset.componentStyle.cornerRadiusDp * 0.4f).coerceIn(2f, 12f).dp))
                                    .background(Color(preset.colors.backgroundArgb))
                                    .border(
                                        width = 1.2.dp,
                                        color = Color(preset.colors.accentArgb),
                                        shape = RoundedCornerShape((preset.componentStyle.cornerRadiusDp * 0.4f).coerceIn(2f, 12f).dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 24.dp, height = 10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(preset.colors.surfaceArgb))
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.size(9.dp).clip(CircleShape).background(Color(preset.colors.accentArgb)))
                                Box(Modifier.size(9.dp).clip(CircleShape).background(Color(preset.colors.secondaryAccentArgb)))
                                Box(Modifier.size(9.dp).clip(CircleShape).background(Color(preset.colors.primaryTextArgb)))
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = sys.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    PowerampMetricBadge(text = "ACTIVE", highlighted = true)
                                }
                            }
                            Text(
                                text = sys.tagline,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = sys.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${preset.typography.fontFamily.displayName} · ${preset.navigation.navBarPosition.displayName} Nav · ${preset.componentStyle.buttonStyle.displayName} Buttons",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioLayoutEditorSection(
    uiState: AuralisUiState,
    draft: UiConfig,
    selectedScreen: CustomizableScreenId,
    selectedComponentId: UiComponentId?,
    highlightedSettingId: StudioSettingId?,
    editMode: StudioEditMode,
    artworkManager: AlbumArtworkManager,
    onSelectScreen: (CustomizableScreenId) -> Unit,
    onSelectComponent: (UiComponentId) -> Unit,
    onStyleComponentCategory: (StudioComponentCategory) -> Unit,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit
) {
    val screenLayout = draft.layoutFor(selectedScreen)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Screen switcher across all 12 screens
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text(
                text = "SELECT TARGET SCREEN (12 SCREENS)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CustomizableScreenId.entries.forEach { screen ->
                    FilterChip(
                        selected = screen == selectedScreen,
                        onClick = { onSelectScreen(screen) },
                        label = { Text(screen.displayName, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = selectedScreen.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Interactive live preview stage where tapping selects & highlights the slot below
        UiStudioInteractivePreviewCard(
            draft = draft,
            selectedScreen = selectedScreen,
            selectedComponentId = selectedComponentId,
            uiState = uiState,
            artworkManager = artworkManager,
            onSelectScreen = onSelectScreen,
            onSelectComponent = onSelectComponent,
            showScreenSelector = false
        )

        // Now Playing Hero Stage controls (when NOW_PLAYING is active)
        if (selectedScreen == CustomizableScreenId.NOW_PLAYING) {
            val hero = draft.playerHero
            val heroHighlighted = highlightedSettingId in setOf(
                StudioSettingId.HERO_PRESENTATION_MODE,
                StudioSettingId.HERO_SIZE_PRESET,
                StudioSettingId.HERO_ART_VIS_SWITCH_STYLE,
                StudioSettingId.HERO_CORNER_RADIUS,
                StudioSettingId.HERO_OVERLAY_HINT,
                StudioSettingId.HERO_TAP_FULLSCREEN,
                StudioSettingId.HERO_BORDER
            ) || selectedComponentId == UiComponentId.PLAYER_HERO_STAGE

            PowerampHardwarePanel(contentPadding = 12.dp, highlighted = heroHighlighted) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NOW PLAYING HERO STAGE",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Controls the large artwork & visualization panel placed directly below the Now Playing header.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            onUpdateDraft { cfg ->
                                val def = UiDesignSystemDefaults.presetFor(cfg.designSystem).playerHero
                                cfg.copy(playerHero = def)
                            }
                        }
                    ) {
                        Text("Reset Hero")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Display Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeroPresentationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = hero.presentationMode == mode,
                            onClick = { onUpdateDraft { it.copy(playerHero = it.playerHero.copy(presentationMode = mode)) } },
                            label = { Text(mode.displayName, maxLines = 1) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Hero Size & Aspect", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeroSizePreset.entries.forEach { size ->
                        FilterChip(
                            selected = hero.sizePreset == size,
                            onClick = { onUpdateDraft { it.copy(playerHero = it.playerHero.copy(sizePreset = size)) } },
                            label = { Text(size.displayName, maxLines = 1) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                StudioSwitchRow(
                    title = "Show Overlay Status Caption",
                    subtitle = "Displays active preset name & tap hint on the visual stage",
                    checked = hero.showOverlayHint,
                    onCheckedChange = { c -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(showOverlayHint = c)) } }
                )

                if (editMode == StudioEditMode.ADVANCED || heroHighlighted) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("ART / VIS Switch Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ArtVisSwitchStyle.entries.forEach { sw ->
                            FilterChip(
                                selected = hero.artVisSwitchStyle == sw,
                                onClick = { onUpdateDraft { it.copy(playerHero = it.playerHero.copy(artVisSwitchStyle = sw)) } },
                                label = { Text(sw.displayName, maxLines = 1) }
                            )
                        }
                    }
                    StudioSliderRow(
                        label = "Hero Corner Radius",
                        valueText = "${hero.cornerRadiusDp.roundToInt()} dp",
                        value = hero.cornerRadiusDp,
                        range = 0f..36f,
                        onValueChange = { v -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(cornerRadiusDp = v)) } }
                    )
                    StudioSwitchRow(
                        title = "Tap Stage to Open Fullscreen",
                        checked = hero.expandOnTap,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(expandOnTap = c)) } }
                    )
                    StudioSwitchRow(
                        title = "Hero Frame Border",
                        checked = hero.showBorder,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(showBorder = c)) } }
                    )
                }
            }
        }

        // Screen Slots & Ordering
        val slotsHighlighted = highlightedSettingId == StudioSettingId.SCREEN_LAYOUT_SLOTS
        PowerampHardwarePanel(contentPadding = 12.dp, highlighted = slotsHighlighted) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${selectedScreen.displayName.uppercase()} SECTIONS",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Move sections up or down, toggle optional blocks, and adjust sizing & spacing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        onUpdateDraft { cfg ->
                            val updatedMap = cfg.screenLayouts.toMutableMap()
                            updatedMap[selectedScreen] = ScreenLayoutConfig(
                                screen = selectedScreen,
                                slots = UiDesignSystemDefaults.defaultLayoutFor(selectedScreen, cfg.designSystem)
                            )
                            cfg.copy(screenLayouts = updatedMap)
                        }
                    }
                ) {
                    Text("Reset Screen")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            screenLayout.slots.forEachIndexed { index, slot ->
                val isSelectedSlot = selectedComponentId == slot.componentId
                val slotBringIntoView = remember { BringIntoViewRequester() }
                LaunchedEffect(isSelectedSlot) {
                    if (isSelectedSlot) slotBringIntoView.bringIntoView()
                }
                val slotBorder by animateColorAsState(
                    targetValue = if (isSelectedSlot) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                    },
                    animationSpec = tween(220),
                    label = "slot_border"
                )
                val slotBg by animateColorAsState(
                    targetValue = if (isSelectedSlot) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.background
                    },
                    animationSpec = tween(220),
                    label = "slot_bg"
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .bringIntoViewRequester(slotBringIntoView)
                        .clickable { onSelectComponent(slot.componentId) },
                    shape = RoundedCornerShape(10.dp),
                    color = slotBg,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(if (isSelectedSlot) 1.5.dp else 1.dp, slotBorder)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${index + 1}. ${slot.componentId.displayName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (slot.componentId.isProtectedEssential) {
                                        Icon(
                                            Icons.Outlined.Lock,
                                            contentDescription = "Protected essential control",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                if (slot.componentId.isProtectedEssential) {
                                    Text(
                                        text = "Protected essential control (always stays accessible)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            onUpdateDraft { cfg -> moveLayoutSlot(cfg, selectedScreen, index, index - 1) }
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (index < screenLayout.slots.lastIndex) {
                                            onUpdateDraft { cfg -> moveLayoutSlot(cfg, selectedScreen, index, index + 1) }
                                        }
                                    },
                                    enabled = index < screenLayout.slots.lastIndex,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                }
                                Switch(
                                    checked = slot.visible,
                                    enabled = !slot.componentId.isProtectedEssential,
                                    onCheckedChange = { checked ->
                                        onUpdateDraft { cfg ->
                                            updateLayoutSlot(cfg, selectedScreen, index) { it.copy(visible = checked) }
                                        }
                                    }
                                )
                            }
                        }

                        if (slot.visible) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Size Preset", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(
                                    onClick = {
                                        onStyleComponentCategory(componentCategoryForSlot(slot.componentId))
                                    }
                                ) {
                                    Text("Style Component", style = MaterialTheme.typography.labelSmall)
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(13.dp))
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                ComponentSizePreset.entries.forEach { sz ->
                                    FilterChip(
                                        selected = slot.sizePreset == sz,
                                        onClick = {
                                            onUpdateDraft { cfg ->
                                                updateLayoutSlot(cfg, selectedScreen, index) { it.copy(sizePreset = sz) }
                                            }
                                        },
                                        label = { Text(sz.displayName, maxLines = 1) }
                                    )
                                }
                            }

                            if (editMode == StudioEditMode.ADVANCED || isSelectedSlot) {
                                Text("Horizontal Alignment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    ComponentAlignment.entries.forEach { align ->
                                        FilterChip(
                                            selected = slot.alignment == align,
                                            onClick = {
                                                onUpdateDraft { cfg ->
                                                    updateLayoutSlot(cfg, selectedScreen, index) { it.copy(alignment = align) }
                                                }
                                            },
                                            label = { Text(align.displayName, maxLines = 1) }
                                        )
                                    }
                                }
                                if (slot.alignment != ComponentAlignment.STRETCH && slot.sizePreset != ComponentSizePreset.COMPACT) {
                                    Text(
                                        text = "Tip: Select Compact size above to narrow width so Left/Center/Right alignment shows distinctly.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            StudioSliderRow(
                                label = "Spacing Below Section",
                                valueText = "${slot.spacingAfterDp} dp",
                                value = slot.spacingAfterDp.toFloat(),
                                range = 0f..32f,
                                onValueChange = { v ->
                                    onUpdateDraft { cfg ->
                                        updateLayoutSlot(cfg, selectedScreen, index) { it.copy(spacingAfterDp = v.roundToInt()) }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioComponentsSection(
    draft: UiConfig,
    selectedCategory: StudioComponentCategory,
    editMode: StudioEditMode,
    highlightedSettingId: StudioSettingId?,
    onSelectCategory: (StudioComponentCategory) -> Unit,
    onSwitchToAdvancedMode: () -> Unit,
    onJumpToLayoutScreen: (CustomizableScreenId, UiComponentId?) -> Unit,
    onJumpToNavigation: () -> Unit,
    onPickBackgroundImage: () -> Unit,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Category selector covering all 11 component categories
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text(
                text = "COMPONENT CATEGORIES",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = selectedCategory.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StudioComponentCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = cat == selectedCategory,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat.title, maxLines = 1) }
                    )
                }
            }
        }

        // Render working real controls specific to the active category
        when (selectedCategory) {
            StudioComponentCategory.BUTTONS -> {
                StudioSettingCard(StudioSettingId.PRIMARY_BUTTON_STYLE, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UiButtonStyle.entries.forEach { bs ->
                            FilterChip(
                                selected = draft.componentStyle.buttonStyle == bs,
                                onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(buttonStyle = bs)) } },
                                label = { Text(bs.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                StudioSettingCard(StudioSettingId.PRIMARY_ACCENT_COLOR, draft, highlightedSettingId, onUpdateDraft) {
                    QuickSwatchStrip(
                        activeArgb = draft.colors.accentArgb,
                        onSelect = { swatch ->
                            onUpdateDraft { it.copy(colors = it.colors.copy(customColorsEnabled = true, accentArgb = swatch)) }
                        }
                    )
                }
                if (editMode == StudioEditMode.ADVANCED) {
                    StudioSettingCard(StudioSettingId.BUTTON_BACKGROUND_COLOR, draft, highlightedSettingId, onUpdateDraft) {
                        QuickSwatchStrip(
                            activeArgb = draft.colors.buttonContainerArgb,
                            onSelect = { swatch ->
                                onUpdateDraft { it.copy(colors = it.colors.copy(customColorsEnabled = true, buttonContainerArgb = swatch)) }
                            }
                        )
                    }
                    StudioSettingCard(StudioSettingId.BUTTON_TEXT_COLOR, draft, highlightedSettingId, onUpdateDraft) {
                        QuickSwatchStrip(
                            activeArgb = draft.colors.buttonContentArgb,
                            onSelect = { swatch ->
                                onUpdateDraft { it.copy(colors = it.colors.copy(customColorsEnabled = true, buttonContentArgb = swatch)) }
                            }
                        )
                    }
                }
            }

            StudioComponentCategory.ICONS -> {
                if (editMode == StudioEditMode.ADVANCED) {
                    StudioSettingCard(StudioSettingId.ICON_STYLE, draft, highlightedSettingId, onUpdateDraft) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            UiIconStyle.entries.forEach { st ->
                                FilterChip(
                                    selected = draft.componentStyle.iconStyle == st,
                                    onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(iconStyle = st)) } },
                                    label = { Text(st.displayName, maxLines = 1) }
                                )
                            }
                        }
                    }
                    StudioSettingCard(StudioSettingId.INACTIVE_STATE_COLOR, draft, highlightedSettingId, onUpdateDraft) {
                        QuickSwatchStrip(
                            activeArgb = draft.colors.inactiveStateArgb,
                            onSelect = { swatch ->
                                onUpdateDraft { it.copy(colors = it.colors.copy(customColorsEnabled = true, inactiveStateArgb = swatch)) }
                            }
                        )
                    }
                }
                StudioSettingCard(StudioSettingId.PRIMARY_TEXT_COLOR, draft, highlightedSettingId, onUpdateDraft) {
                    QuickSwatchStrip(
                        activeArgb = draft.colors.primaryTextArgb,
                        onSelect = { swatch ->
                            onUpdateDraft { it.copy(colors = it.colors.copy(customColorsEnabled = true, primaryTextArgb = swatch)) }
                        }
                    )
                }
            }

            StudioComponentCategory.CARDS_SURFACES -> {
                StudioSettingCard(StudioSettingId.CARD_CORNER_RADIUS, draft, highlightedSettingId, onUpdateDraft) {
                    StudioSliderRow(
                        label = "Corner Roundness",
                        valueText = "${draft.componentStyle.cornerRadiusDp.roundToInt()} dp",
                        value = draft.componentStyle.cornerRadiusDp,
                        range = 0f..32f
                    ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(cornerRadiusDp = v)) } }
                }
                StudioSettingCard(StudioSettingId.SURFACE_OPACITY, draft, highlightedSettingId, onUpdateDraft) {
                    StudioSliderRow(
                        label = "Panel Opacity",
                        valueText = "${(draft.colors.surfaceAlpha * 100).roundToInt()}%",
                        value = draft.colors.surfaceAlpha,
                        range = 0.25f..1.0f
                    ) { v -> onUpdateDraft { it.copy(colors = it.colors.copy(surfaceAlpha = v)) } }
                }
                if (editMode == StudioEditMode.ADVANCED) {
                    StudioSettingCard(StudioSettingId.BORDER_WIDTH, draft, highlightedSettingId, onUpdateDraft) {
                        StudioSliderRow(
                            label = "Outline Thickness",
                            valueText = "${String.format("%.1f", draft.componentStyle.borderWidthDp)} dp",
                            value = draft.componentStyle.borderWidthDp,
                            range = 0f..3.0f
                        ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(borderWidthDp = v)) } }
                    }
                    StudioSettingCard(StudioSettingId.CARD_PADDING, draft, highlightedSettingId, onUpdateDraft) {
                        StudioSliderRow(
                            label = "Inner Padding",
                            valueText = "${draft.componentStyle.cardPaddingDp.roundToInt()} dp",
                            value = draft.componentStyle.cardPaddingDp,
                            range = 6f..24f
                        ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(cardPaddingDp = v)) } }
                    }
                    StudioSettingCard(StudioSettingId.GLOBAL_SECTION_SPACING, draft, highlightedSettingId, onUpdateDraft) {
                        StudioSliderRow(
                            label = "Section Gap",
                            valueText = "${draft.componentStyle.sectionSpacingDp.roundToInt()} dp",
                            value = draft.componentStyle.sectionSpacingDp,
                            range = 4f..24f
                        ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(sectionSpacingDp = v)) } }
                    }
                }
            }

            StudioComponentCategory.SLIDERS -> {
                StudioSettingCard(StudioSettingId.EQ_SLIDER_STYLE, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UiEqSliderStyle.entries.forEach { es ->
                            FilterChip(
                                selected = draft.componentStyle.eqSliderStyle == es,
                                onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(eqSliderStyle = es)) } },
                                label = { Text(es.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                StudioSettingCard(StudioSettingId.ROTARY_KNOB_STYLE, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UiKnobStyle.entries.forEach { ks ->
                            FilterChip(
                                selected = draft.componentStyle.knobStyle == ks,
                                onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(knobStyle = ks)) } },
                                label = { Text(ks.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                StudioSettingCard(StudioSettingId.SECONDARY_ACCENT_COLOR, draft, highlightedSettingId, onUpdateDraft) {
                    QuickSwatchStrip(
                        activeArgb = draft.colors.secondaryAccentArgb,
                        onSelect = { swatch ->
                            onUpdateDraft { it.copy(colors = it.colors.copy(customColorsEnabled = true, secondaryAccentArgb = swatch)) }
                        }
                    )
                }
            }

            StudioComponentCategory.TEXT_TYPOGRAPHY -> {
                StudioSettingCard(StudioSettingId.FONT_FAMILY, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UiFontFamilyOption.entries.forEach { fam ->
                            FilterChip(
                                selected = draft.typography.fontFamily == fam,
                                onClick = { onUpdateDraft { it.copy(typography = it.typography.copy(fontFamily = fam)) } },
                                label = { Text(fam.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                StudioSettingCard(StudioSettingId.FONT_SCALE, draft, highlightedSettingId, onUpdateDraft) {
                    StudioSliderRow(
                        label = "Text Size Multiplier",
                        valueText = "${String.format("%.2f", draft.typography.fontScale)}x",
                        value = draft.typography.fontScale,
                        range = 0.82f..1.32f
                    ) { v -> onUpdateDraft { it.copy(typography = it.typography.copy(fontScale = v)) } }
                }
                if (editMode == StudioEditMode.ADVANCED) {
                    StudioSettingCard(StudioSettingId.FONT_WEIGHT, draft, highlightedSettingId, onUpdateDraft) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            UiFontWeightPreset.entries.forEach { wt ->
                                FilterChip(
                                    selected = draft.typography.weightPreset == wt,
                                    onClick = { onUpdateDraft { it.copy(typography = it.typography.copy(weightPreset = wt)) } },
                                    label = { Text(wt.displayName, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }

            StudioComponentCategory.NAVIGATION_ELEMENTS -> {
                StudioSettingCard(StudioSettingId.NAV_BAR_POSITION, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UiNavBarPosition.entries.forEach { pos ->
                            FilterChip(
                                selected = draft.navigation.navBarPosition == pos,
                                onClick = { onUpdateDraft { it.copy(navigation = it.navigation.copy(navBarPosition = pos)) } },
                                label = { Text(pos.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                StudioSettingCard(StudioSettingId.NAV_BAR_STYLE, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UiNavBarStyle.entries.forEach { style ->
                            FilterChip(
                                selected = draft.navigation.navBarStyle == style,
                                onClick = { onUpdateDraft { it.copy(navigation = it.navigation.copy(navBarStyle = style)) } },
                                label = { Text(style.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                StudioSettingCard(StudioSettingId.SHOW_NAV_LABELS, draft, highlightedSettingId, onUpdateDraft) {
                    StudioSwitchRow(
                        title = "Display Tab Text Labels",
                        checked = draft.navigation.showNavLabels,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(navigation = it.navigation.copy(showNavLabels = c)) } }
                    )
                }
                OutlinedButton(onClick = onJumpToNavigation) {
                    Text("Open Tab Reordering & Renaming")
                }
            }

            StudioComponentCategory.PLAYBACK_CONTROLS -> {
                StudioSettingCard(StudioSettingId.HERO_PRESENTATION_MODE, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeroPresentationMode.entries.forEach { mode ->
                            FilterChip(
                                selected = draft.playerHero.presentationMode == mode,
                                onClick = { onUpdateDraft { it.copy(playerHero = it.playerHero.copy(presentationMode = mode)) } },
                                label = { Text(mode.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                StudioSettingCard(StudioSettingId.HERO_SIZE_PRESET, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeroSizePreset.entries.forEach { sz ->
                            FilterChip(
                                selected = draft.playerHero.sizePreset == sz,
                                onClick = { onUpdateDraft { it.copy(playerHero = it.playerHero.copy(sizePreset = sz)) } },
                                label = { Text(sz.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                if (editMode == StudioEditMode.ADVANCED) {
                    StudioSettingCard(StudioSettingId.HERO_CORNER_RADIUS, draft, highlightedSettingId, onUpdateDraft) {
                        StudioSliderRow(
                            label = "Hero Corner Radius",
                            valueText = "${draft.playerHero.cornerRadiusDp.roundToInt()} dp",
                            value = draft.playerHero.cornerRadiusDp,
                            range = 0f..36f
                        ) { v -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(cornerRadiusDp = v)) } }
                    }
                    StudioSettingCard(StudioSettingId.HERO_TAP_FULLSCREEN, draft, highlightedSettingId, onUpdateDraft) {
                        StudioSwitchRow(
                            title = "Tap Stage to Open Fullscreen",
                            checked = draft.playerHero.expandOnTap,
                            onCheckedChange = { c -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(expandOnTap = c)) } }
                        )
                    }
                    StudioSettingCard(StudioSettingId.HERO_BORDER, draft, highlightedSettingId, onUpdateDraft) {
                        StudioSwitchRow(
                            title = "Hero Frame Border",
                            checked = draft.playerHero.showBorder,
                            onCheckedChange = { c -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(showBorder = c)) } }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { onJumpToLayoutScreen(CustomizableScreenId.NOW_PLAYING, UiComponentId.PLAYER_HERO_STAGE) }
                ) {
                    Text("Edit Now Playing Section Order")
                }
            }

            StudioComponentCategory.EQ_CONTROLS -> {
                if (editMode == StudioEditMode.ADVANCED) {
                    StudioSettingCard(StudioSettingId.EQ_PREAMP_PLACEMENT, draft, highlightedSettingId, onUpdateDraft) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PreampPlacement.entries.forEach { pp ->
                                FilterChip(
                                    selected = draft.componentStyle.preampPlacement == pp,
                                    onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(preampPlacement = pp)) } },
                                    label = { Text(pp.displayName, maxLines = 1) }
                                )
                            }
                        }
                    }
                    StudioSettingCard(StudioSettingId.EQ_NUMERIC_LABELS, draft, highlightedSettingId, onUpdateDraft) {
                        StudioSwitchRow(
                            title = "Show Numeric dB Labels",
                            checked = draft.componentStyle.showNumericEqValues,
                            onCheckedChange = { c -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(showNumericEqValues = c)) } }
                        )
                    }
                }
                PowerampHardwarePanel(contentPadding = 12.dp) {
                    val eqLayout = draft.layoutFor(CustomizableScreenId.GRAPHIC_EQ)
                    Text(
                        text = "Graphic EQ Panels",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    StudioSwitchRow(
                        title = "Live Frequency Curve Preview",
                        checked = eqLayout.isVisible(UiComponentId.EQ_CURVE_PREVIEW),
                        onCheckedChange = { checked ->
                            onUpdateDraft { cfg -> toggleComponentVisibility(cfg, CustomizableScreenId.GRAPHIC_EQ, UiComponentId.EQ_CURVE_PREVIEW, checked) }
                        }
                    )
                    StudioSwitchRow(
                        title = "Post-DSP Live Spectrum Strip",
                        checked = eqLayout.isVisible(UiComponentId.EQ_SPECTRUM_STRIP),
                        onCheckedChange = { checked ->
                            onUpdateDraft { cfg -> toggleComponentVisibility(cfg, CustomizableScreenId.GRAPHIC_EQ, UiComponentId.EQ_SPECTRUM_STRIP, checked) }
                        }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(onClick = { onJumpToLayoutScreen(CustomizableScreenId.GRAPHIC_EQ, UiComponentId.EQ_GRAPHIC_SLIDERS) }) {
                        Text("Open Full Graphic EQ Layout")
                    }
                }
            }

            StudioComponentCategory.VISUALIZATION_PANELS -> {
                StudioSettingCard(StudioSettingId.HERO_OVERLAY_HINT, draft, highlightedSettingId, onUpdateDraft) {
                    StudioSwitchRow(
                        title = "Show Overlay Caption on Stage",
                        checked = draft.playerHero.showOverlayHint,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(showOverlayHint = c)) } }
                    )
                }
                if (editMode == StudioEditMode.ADVANCED) {
                    StudioSettingCard(StudioSettingId.HERO_ART_VIS_SWITCH_STYLE, draft, highlightedSettingId, onUpdateDraft) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ArtVisSwitchStyle.entries.forEach { sw ->
                                FilterChip(
                                    selected = draft.playerHero.artVisSwitchStyle == sw,
                                    onClick = { onUpdateDraft { it.copy(playerHero = it.playerHero.copy(artVisSwitchStyle = sw)) } },
                                    label = { Text(sw.displayName, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
                StudioSettingCard(StudioSettingId.BACKGROUND_MODE, draft, highlightedSettingId, onUpdateDraft) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UiBackgroundMode.entries.forEach { bm ->
                            FilterChip(
                                selected = draft.background.mode == bm,
                                onClick = { onUpdateDraft { it.copy(background = it.background.copy(mode = bm)) } },
                                label = { Text(bm.displayName, maxLines = 1) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(onClick = onPickBackgroundImage) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pick Custom Backdrop")
                    }
                }
                OutlinedButton(onClick = { onJumpToLayoutScreen(CustomizableScreenId.FULLSCREEN_VISUALIZER, UiComponentId.FS_VIS_TOP_HUD) }) {
                    Text("Edit Fullscreen HUD Layout")
                }
            }

            StudioComponentCategory.MINI_PLAYER -> {
                StudioSettingCard(StudioSettingId.COMPACT_DENSITY, draft, highlightedSettingId, onUpdateDraft) {
                    StudioSwitchRow(
                        title = "Compact Mini-Player & Track Rows",
                        checked = draft.componentStyle.compactDensity,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(compactDensity = c)) } }
                    )
                }
                PowerampHardwarePanel(contentPadding = 12.dp) {
                    val miniLayout = draft.layoutFor(CustomizableScreenId.MINI_PLAYER)
                    Text(
                        text = "Mini-Player Elements",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    StudioSwitchRow(
                        title = "Linear Track Progress Strip",
                        checked = miniLayout.isVisible(UiComponentId.MINI_PROGRESS_BAR),
                        onCheckedChange = { c -> onUpdateDraft { toggleComponentVisibility(it, CustomizableScreenId.MINI_PLAYER, UiComponentId.MINI_PROGRESS_BAR, c) } }
                    )
                    StudioSwitchRow(
                        title = "Mini-Player Album Cover",
                        checked = miniLayout.isVisible(UiComponentId.MINI_ARTWORK),
                        onCheckedChange = { c -> onUpdateDraft { toggleComponentVisibility(it, CustomizableScreenId.MINI_PLAYER, UiComponentId.MINI_ARTWORK, c) } }
                    )
                    StudioSwitchRow(
                        title = "Previous Track Button",
                        checked = miniLayout.isVisible(UiComponentId.MINI_PREV_BUTTON),
                        onCheckedChange = { c -> onUpdateDraft { toggleComponentVisibility(it, CustomizableScreenId.MINI_PLAYER, UiComponentId.MINI_PREV_BUTTON, c) } }
                    )
                    StudioSwitchRow(
                        title = "Next Track Button",
                        checked = miniLayout.isVisible(UiComponentId.MINI_NEXT_BUTTON),
                        onCheckedChange = { c -> onUpdateDraft { toggleComponentVisibility(it, CustomizableScreenId.MINI_PLAYER, UiComponentId.MINI_NEXT_BUTTON, c) } }
                    )
                }
            }

            StudioComponentCategory.DRAWER_ELEMENTS -> {
                PowerampHardwarePanel(contentPadding = 12.dp) {
                    val drawerLayout = draft.layoutFor(CustomizableScreenId.NAVIGATION_DRAWER)
                    Text(
                        text = "Side Drawer Header & Card",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    StudioSwitchRow(
                        title = "Auralis Brand Header",
                        checked = drawerLayout.isVisible(UiComponentId.DRAWER_BRAND_HEADER),
                        onCheckedChange = { c -> onUpdateDraft { toggleComponentVisibility(it, CustomizableScreenId.NAVIGATION_DRAWER, UiComponentId.DRAWER_BRAND_HEADER, c) } }
                    )
                    StudioSwitchRow(
                        title = "Drawer Current Track Card",
                        checked = drawerLayout.isVisible(UiComponentId.DRAWER_NOW_PLAYING_CARD),
                        onCheckedChange = { c -> onUpdateDraft { toggleComponentVisibility(it, CustomizableScreenId.NAVIGATION_DRAWER, UiComponentId.DRAWER_NOW_PLAYING_CARD, c) } }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(onClick = onJumpToNavigation) {
                        Text("Reorder & Hide Drawer Destinations")
                    }
                }
            }
        }

        if (editMode == StudioEditMode.BEGINNER) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Looking for borders, knob dials, or preamp layout?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onSwitchToAdvancedMode) {
                        Text("Unlock Advanced")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioAppearanceSection(
    uiState: AuralisUiState,
    draft: UiConfig,
    editMode: StudioEditMode,
    highlightedSettingId: StudioSettingId?,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit,
    onPickBackgroundImage: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Live Semantic Contrast Check Card
        StudioContrastPreviewCard(
            draft = draft,
            dynamicAccentEnabled = uiState.settings.dynamicAccentEnabled,
            manualAccentPreset = uiState.settings.manualAccentPreset
        )

        // 2. Semantic Color Palette
        StudioSettingCard(StudioSettingId.CUSTOM_COLORS_LOCK, draft, highlightedSettingId, onUpdateDraft) {
            StudioSwitchRow(
                title = "Lock Custom Studio Colors",
                subtitle = "Keep your custom palette even when playing tracks with bright album covers",
                checked = draft.colors.customColorsEnabled,
                onCheckedChange = { c -> onUpdateDraft { it.copy(colors = it.colors.copy(customColorsEnabled = c)) } }
            )
            Spacer(modifier = Modifier.height(6.dp))
            StudioColorRoleEditor(
                draft = draft,
                editMode = editMode,
                highlightedSettingId = highlightedSettingId,
                onUpdateDraft = onUpdateDraft
            )
        }

        StudioSettingCard(StudioSettingId.SURFACE_OPACITY, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Card & Panel Opacity",
                valueText = "${(draft.colors.surfaceAlpha * 100).roundToInt()}%",
                value = draft.colors.surfaceAlpha,
                range = 0.25f..1.0f
            ) { v -> onUpdateDraft { it.copy(colors = it.colors.copy(surfaceAlpha = v)) } }
        }

        // 3. Typography
        StudioSettingCard(StudioSettingId.FONT_FAMILY, draft, highlightedSettingId, onUpdateDraft) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiFontFamilyOption.entries.forEach { fam ->
                    FilterChip(
                        selected = draft.typography.fontFamily == fam,
                        onClick = { onUpdateDraft { it.copy(typography = it.typography.copy(fontFamily = fam)) } },
                        label = { Text(fam.displayName, maxLines = 1) }
                    )
                }
            }
        }

        StudioSettingCard(StudioSettingId.FONT_SCALE, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Text Size Scale",
                valueText = "${String.format("%.2f", draft.typography.fontScale)}x",
                value = draft.typography.fontScale,
                range = 0.82f..1.32f
            ) { v -> onUpdateDraft { it.copy(typography = it.typography.copy(fontScale = v)) } }
        }

        if (editMode == StudioEditMode.ADVANCED) {
            StudioSettingCard(StudioSettingId.FONT_WEIGHT, draft, highlightedSettingId, onUpdateDraft) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UiFontWeightPreset.entries.forEach { wt ->
                        FilterChip(
                            selected = draft.typography.weightPreset == wt,
                            onClick = { onUpdateDraft { it.copy(typography = it.typography.copy(weightPreset = wt)) } },
                            label = { Text(wt.displayName, maxLines = 1) }
                        )
                    }
                }
            }
        }

        // 4. Background Engine
        StudioSettingCard(StudioSettingId.BACKGROUND_MODE, draft, highlightedSettingId, onUpdateDraft) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiBackgroundMode.entries.forEach { bm ->
                    FilterChip(
                        selected = draft.background.mode == bm,
                        onClick = { onUpdateDraft { it.copy(background = it.background.copy(mode = bm)) } },
                        label = { Text(bm.displayName, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickBackgroundImage) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pick Custom Image")
                }
                if (!draft.background.customImageUri.isNullOrBlank()) {
                    TextButton(onClick = {
                        onUpdateDraft {
                            it.copy(
                                background = it.background.copy(
                                    customImageUri = null,
                                    mode = UiBackgroundMode.ALBUM_ART
                                )
                            )
                        }
                    }) {
                        Text("Clear Image", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        StudioSettingCard(StudioSettingId.BACKDROP_OPACITY, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Backdrop Image Visibility",
                valueText = "${(draft.background.backdropAlpha * 100).roundToInt()}%",
                value = draft.background.backdropAlpha,
                range = 0.05f..0.75f
            ) { v -> onUpdateDraft { it.copy(background = it.background.copy(backdropAlpha = v)) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioNavigationSection(
    draft: UiConfig,
    highlightedSettingId: StudioSettingId?,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit,
    onEditTabLabel: (NavTabId) -> Unit
) {
    val nav = draft.navigation
    val drawerDests = remember(nav.drawerDestinationOrder) {
        val base = AuralisDestination.entries.filter { it.drawerSection != null }
        if (nav.drawerDestinationOrder.isEmpty()) base
        else base.sortedBy { d ->
            val i = nav.drawerDestinationOrder.indexOf(d.route)
            if (i >= 0) i else 1000 + d.ordinal
        }
    }
    val protectedDrawerRoutes = remember { setOf("dashboard", "player", "library/songs", "audio_studio", "settings", "ui_studio") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioSettingCard(StudioSettingId.NAV_BAR_POSITION, draft, highlightedSettingId, onUpdateDraft) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiNavBarPosition.entries.forEach { pos ->
                    FilterChip(
                        selected = nav.navBarPosition == pos,
                        onClick = { onUpdateDraft { it.copy(navigation = it.navigation.copy(navBarPosition = pos)) } },
                        label = { Text(pos.displayName, maxLines = 1) }
                    )
                }
            }
        }

        StudioSettingCard(StudioSettingId.NAV_BAR_STYLE, draft, highlightedSettingId, onUpdateDraft) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiNavBarStyle.entries.forEach { style ->
                    FilterChip(
                        selected = nav.navBarStyle == style,
                        onClick = { onUpdateDraft { it.copy(navigation = it.navigation.copy(navBarStyle = style)) } },
                        label = { Text(style.displayName, maxLines = 1) }
                    )
                }
            }
        }

        StudioSettingCard(StudioSettingId.SHOW_NAV_LABELS, draft, highlightedSettingId, onUpdateDraft) {
            StudioSwitchRow(
                title = "Show Navigation Tab Labels",
                checked = nav.showNavLabels,
                onCheckedChange = { c -> onUpdateDraft { it.copy(navigation = it.navigation.copy(showNavLabels = c)) } }
            )
        }

        StudioSettingCard(StudioSettingId.BOTTOM_TABS_CONFIG, draft, highlightedSettingId, onUpdateDraft) {
            Text(
                text = "Primary 5 destinations are Home, Library, Player, Audio, and Settings. Optional shortcuts like Visuals or Studio can also be pinned.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            val orderedTabs = nav.bottomTabOrder
            orderedTabs.forEachIndexed { idx, tabId ->
                val isVisible = tabId.isProtected || tabId !in nav.hiddenBottomTabs
                val visibleCount = orderedTabs.count { it.isProtected || it !in nav.hiddenBottomTabs }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = nav.labelFor(tabId),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (tabId.isProtected) {
                                    Icon(Icons.Outlined.Lock, contentDescription = "Protected tab", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                }
                            }
                            if (nav.labelFor(tabId) != tabId.defaultLabel) {
                                Text("Default: ${tabId.defaultLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onEditTabLabel(tabId) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Rename tab", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        onUpdateDraft { cfg ->
                                            val list = cfg.navigation.bottomTabOrder.toMutableList()
                                            val moved = list.removeAt(idx)
                                            list.add(idx - 1, moved)
                                            cfg.copy(navigation = cfg.navigation.copy(bottomTabOrder = list))
                                        }
                                    }
                                },
                                enabled = idx > 0,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (idx < orderedTabs.lastIndex) {
                                        onUpdateDraft { cfg ->
                                            val list = cfg.navigation.bottomTabOrder.toMutableList()
                                            val moved = list.removeAt(idx)
                                            list.add(idx + 1, moved)
                                            cfg.copy(navigation = cfg.navigation.copy(bottomTabOrder = list))
                                        }
                                    }
                                },
                                enabled = idx < orderedTabs.lastIndex,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                            }
                            Switch(
                                checked = isVisible,
                                enabled = !tabId.isProtected && (!isVisible || visibleCount > 2),
                                onCheckedChange = { checked ->
                                    onUpdateDraft { cfg ->
                                        val nextHidden = cfg.navigation.hiddenBottomTabs.toMutableSet()
                                        if (checked) nextHidden.remove(tabId) else nextHidden.add(tabId)
                                        cfg.copy(navigation = cfg.navigation.copy(hiddenBottomTabs = nextHidden))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        StudioSettingCard(StudioSettingId.DRAWER_MENU_CONFIG, draft, highlightedSettingId, onUpdateDraft) {
            drawerDests.forEachIndexed { idx, dest ->
                val protected = dest.route in protectedDrawerRoutes
                val visible = protected || dest.route !in nav.hiddenDrawerRoutes
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(dest.icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(dest.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                            Text(dest.drawerSection?.title.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    onUpdateDraft { cfg ->
                                        val list = drawerDests.map { it.route }.toMutableList()
                                        val moved = list.removeAt(idx)
                                        list.add(idx - 1, moved)
                                        cfg.copy(navigation = cfg.navigation.copy(drawerDestinationOrder = list))
                                    }
                                }
                            },
                            enabled = idx > 0,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(15.dp))
                        }
                        IconButton(
                            onClick = {
                                if (idx < drawerDests.lastIndex) {
                                    onUpdateDraft { cfg ->
                                        val list = drawerDests.map { it.route }.toMutableList()
                                        val moved = list.removeAt(idx)
                                        list.add(idx + 1, moved)
                                        cfg.copy(navigation = cfg.navigation.copy(drawerDestinationOrder = list))
                                    }
                                }
                            },
                            enabled = idx < drawerDests.lastIndex,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(15.dp))
                        }
                        Switch(
                            checked = visible,
                            enabled = !protected,
                            onCheckedChange = { checked ->
                                onUpdateDraft { cfg ->
                                    val hidden = cfg.navigation.hiddenDrawerRoutes.toMutableSet()
                                    if (checked) hidden.remove(dest.route) else hidden.add(dest.route)
                                    cfg.copy(navigation = cfg.navigation.copy(hiddenDrawerRoutes = hidden))
                                }
                            }
                        )
                    }
                }
                if (idx < drawerDests.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioProfilesSection(
    uiState: AuralisUiState,
    draft: UiConfig,
    onSelectProfile: (String) -> Unit,
    onDuplicateProfile: (String) -> Unit,
    onRequestRename: (UiProfile) -> Unit,
    onRequestDelete: (UiProfile) -> Unit,
    onRequestExport: (UiProfile) -> Unit,
    onOpenCreateProfile: () -> Unit,
    onOpenSaveAs: () -> Unit,
    onOpenImportJson: () -> Unit,
    onLaunchImportFile: () -> Unit,
    onRequestRestoreDefaults: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "UI PROFILES (${uiState.uiProfiles.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Save, switch, duplicate, rename, or share full UI layouts and themes via JSON.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(onClick = onOpenCreateProfile) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Create Profile")
                }
                OutlinedButton(onClick = onOpenSaveAs) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save Draft As")
                }
                OutlinedButton(onClick = onOpenImportJson) {
                    Text("Paste JSON")
                }
                OutlinedButton(onClick = onLaunchImportFile) {
                    Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import .json")
                }
                OutlinedButton(onClick = onRequestRestoreDefaults) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Restore ${draft.designSystem.displayName} Defaults")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            uiState.uiProfiles.forEach { profile ->
                val isActive = profile.id == uiState.activeUiProfileId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectProfile(profile.id) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (profile.isBuiltIn) {
                                    PowerampMetricBadge(text = "BUILT-IN")
                                }
                                if (isActive) {
                                    Icon(Icons.Outlined.Check, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = "${profile.config.designSystem.displayName} · Nav ${profile.config.navigation.navBarPosition.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(onClick = { onDuplicateProfile(profile.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(17.dp))
                            }
                            IconButton(onClick = { onRequestExport(profile) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Outlined.SaveAs, contentDescription = "Export JSON", modifier = Modifier.size(17.dp))
                            }
                            if (!profile.isBuiltIn) {
                                IconButton(onClick = { onRequestRename(profile) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Rename", modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { onRequestDelete(profile) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioAdvancedSection(
    draft: UiConfig,
    highlightedSettingId: StudioSettingId?,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text(
                text = "EXPERT GEOMETRY, OPTICAL & MOTION CONTROLS",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Fine-grain spacing, elevation, glass shimmer, typography tracking, backdrop blur, and motion physics. Every setting includes one-tap reset.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        StudioSettingCard(StudioSettingId.GLASS_SPECULAR_BLUR, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Glass Specular Shimmer",
                valueText = "${draft.colors.blurIntensityDp.roundToInt()} dp",
                value = draft.colors.blurIntensityDp,
                range = 0f..36f
            ) { v -> onUpdateDraft { it.copy(colors = it.colors.copy(blurIntensityDp = v)) } }
        }

        StudioSettingCard(StudioSettingId.SHADOW_ELEVATION, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Card Drop Shadow",
                valueText = "${draft.componentStyle.shadowElevationDp.roundToInt()} dp",
                value = draft.componentStyle.shadowElevationDp,
                range = 0f..20f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(shadowElevationDp = v)) } }
        }

        StudioSettingCard(StudioSettingId.BORDER_WIDTH, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Border Thickness",
                valueText = "${String.format("%.1f", draft.componentStyle.borderWidthDp)} dp",
                value = draft.componentStyle.borderWidthDp,
                range = 0f..3.0f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(borderWidthDp = v)) } }
        }

        StudioSettingCard(StudioSettingId.CARD_PADDING, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Inner Card Padding",
                valueText = "${draft.componentStyle.cardPaddingDp.roundToInt()} dp",
                value = draft.componentStyle.cardPaddingDp,
                range = 6f..24f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(cardPaddingDp = v)) } }
        }

        StudioSettingCard(StudioSettingId.GLOBAL_SECTION_SPACING, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Global Section Spacing",
                valueText = "${draft.componentStyle.sectionSpacingDp.roundToInt()} dp",
                value = draft.componentStyle.sectionSpacingDp,
                range = 4f..24f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(sectionSpacingDp = v)) } }
        }

        StudioSettingCard(StudioSettingId.LETTER_SPACING, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Letter Spacing",
                valueText = "${String.format("%.2f", draft.typography.letterSpacingEm)} em",
                value = draft.typography.letterSpacingEm,
                range = -0.04f..0.14f
            ) { v -> onUpdateDraft { it.copy(typography = it.typography.copy(letterSpacingEm = v)) } }
        }

        StudioSettingCard(StudioSettingId.TABULAR_NUMERALS, draft, highlightedSettingId, onUpdateDraft) {
            StudioSwitchRow(
                title = "Aligned Digital Numbers (Timers & dB)",
                checked = draft.typography.tabularNumerals,
                onCheckedChange = { c -> onUpdateDraft { it.copy(typography = it.typography.copy(tabularNumerals = c)) } }
            )
        }

        StudioSettingCard(StudioSettingId.BACKDROP_BLUR, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Backdrop Blur Radius",
                valueText = "${draft.background.backdropBlurDp.roundToInt()} dp",
                value = draft.background.backdropBlurDp,
                range = 0f..56f
            ) { v -> onUpdateDraft { it.copy(background = it.background.copy(backdropBlurDp = v)) } }
        }

        StudioSettingCard(StudioSettingId.AUDIO_REACTIVE_TINT, draft, highlightedSettingId, onUpdateDraft) {
            StudioSwitchRow(
                title = "Music-Reactive Background Pulse",
                checked = draft.background.audioReactiveTint,
                onCheckedChange = { c -> onUpdateDraft { it.copy(background = it.background.copy(audioReactiveTint = c)) } }
            )
        }

        StudioSettingCard(StudioSettingId.UI_ANIMATIONS_ENABLED, draft, highlightedSettingId, onUpdateDraft) {
            StudioSwitchRow(
                title = "Enable UI Transitions",
                checked = draft.animation.enabled,
                onCheckedChange = { c -> onUpdateDraft { it.copy(animation = it.animation.copy(enabled = c)) } }
            )
        }

        StudioSettingCard(StudioSettingId.REDUCED_MOTION_RESPECT, draft, highlightedSettingId, onUpdateDraft) {
            StudioSwitchRow(
                title = "Follow System Reduced Motion",
                checked = draft.animation.respectReducedMotion,
                onCheckedChange = { c -> onUpdateDraft { it.copy(animation = it.animation.copy(respectReducedMotion = c)) } }
            )
        }

        StudioSettingCard(StudioSettingId.AUDIO_REACTIVE_GLOW, draft, highlightedSettingId, onUpdateDraft) {
            StudioSwitchRow(
                title = "Music-Reactive Panel Glow",
                checked = draft.animation.audioReactiveGlow,
                onCheckedChange = { c -> onUpdateDraft { it.copy(animation = it.animation.copy(audioReactiveGlow = c)) } }
            )
        }

        StudioSettingCard(StudioSettingId.ANIMATION_SPEED, draft, highlightedSettingId, onUpdateDraft) {
            StudioSliderRow(
                label = "Animation Speed",
                valueText = "${String.format("%.2f", draft.animation.speedMultiplier)}x",
                value = draft.animation.speedMultiplier,
                range = 0.4f..2.0f
            ) { v -> onUpdateDraft { it.copy(animation = it.animation.copy(speedMultiplier = v)) } }
        }

        StudioSettingCard(StudioSettingId.TRANSITION_CURVE, draft, highlightedSettingId, onUpdateDraft) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiTransitionCurve.entries.forEach { tc ->
                    FilterChip(
                        selected = draft.animation.transitionCurve == tc,
                        onClick = { onUpdateDraft { it.copy(animation = it.animation.copy(transitionCurve = tc)) } },
                        label = { Text(tc.displayName, maxLines = 1) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickSwatchStrip(
    activeArgb: Long,
    onSelect: (Long) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        STUDIO_COLOR_SWATCHES.forEach { swatch ->
            val isMatch = (activeArgb and 0xFFFFFFL) == (swatch and 0xFFFFFFL)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(swatch))
                    .border(
                        width = if (isMatch) 2.5.dp else 1.dp,
                        color = if (isMatch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .clickable { onSelect(swatch) }
            )
        }
    }
}

private fun moveLayoutSlot(cfg: UiConfig, screen: CustomizableScreenId, from: Int, to: Int): UiConfig {
    val list = cfg.layoutFor(screen).slots.toMutableList()
    if (from !in list.indices || to !in list.indices) return cfg
    val item = list.removeAt(from)
    list.add(to, item)
    val map = cfg.screenLayouts.toMutableMap()
    map[screen] = ScreenLayoutConfig(screen = screen, slots = list)
    return cfg.copy(screenLayouts = map)
}

private fun updateLayoutSlot(
    cfg: UiConfig,
    screen: CustomizableScreenId,
    index: Int,
    transform: (ScreenComponentSlot) -> ScreenComponentSlot
): UiConfig {
    val list = cfg.layoutFor(screen).slots.toMutableList()
    if (index !in list.indices) return cfg
    list[index] = transform(list[index])
    val map = cfg.screenLayouts.toMutableMap()
    map[screen] = ScreenLayoutConfig(screen = screen, slots = list)
    return cfg.copy(screenLayouts = map)
}

private fun toggleComponentVisibility(
    cfg: UiConfig,
    screen: CustomizableScreenId,
    componentId: UiComponentId,
    visible: Boolean
): UiConfig {
    val list = cfg.layoutFor(screen).slots.map { slot ->
        if (slot.componentId == componentId && !slot.componentId.isProtectedEssential) {
            slot.copy(visible = visible)
        } else {
            slot
        }
    }
    val map = cfg.screenLayouts.toMutableMap()
    map[screen] = ScreenLayoutConfig(screen = screen, slots = list)
    return cfg.copy(screenLayouts = map)
}

fun componentCategoryForSlot(componentId: UiComponentId): StudioComponentCategory = when (componentId) {
    UiComponentId.PLAYER_HERO_STAGE,
    UiComponentId.PLAYER_TRACK_INFO,
    UiComponentId.PLAYER_AUDIO_BADGES,
    UiComponentId.PLAYER_SEEKBAR,
    UiComponentId.PLAYER_TRANSPORT_CONTROLS,
    UiComponentId.PLAYER_ACTION_DOCK,
    UiComponentId.PLAYER_LIBRARY_PROMPT -> StudioComponentCategory.PLAYBACK_CONTROLS

    UiComponentId.PLAYER_SPECTRUM_STRIP,
    UiComponentId.VIS_BROWSER_SEARCH,
    UiComponentId.VIS_BROWSER_CATEGORIES,
    UiComponentId.VIS_BROWSER_PRESETS,
    UiComponentId.VIS_BROWSER_GRID,
    UiComponentId.FS_VIS_TOP_HUD,
    UiComponentId.FS_VIS_ENGINE_CONTROLS,
    UiComponentId.FS_VIS_TRANSPORT_HUD -> StudioComponentCategory.VISUALIZATION_PANELS

    UiComponentId.EQ_HEADER_AND_TABS,
    UiComponentId.EQ_GRAPHIC_SLIDERS,
    UiComponentId.EQ_CURVE_PREVIEW,
    UiComponentId.EQ_SPECTRUM_STRIP,
    UiComponentId.EQ_GAIN_RANGE,
    UiComponentId.EQ_PRESET_MANAGER,
    UiComponentId.PEQ_HEADER_AND_TABS,
    UiComponentId.PEQ_FREQUENCY_GRAPH,
    UiComponentId.PEQ_BAND_SELECTOR,
    UiComponentId.PEQ_BAND_KNOBS,
    UiComponentId.PEQ_FILTER_CHIPS,
    UiComponentId.PEQ_PRESET_MANAGER,
    UiComponentId.TONE_HEADER_AND_TABS,
    UiComponentId.TONE_ROTARY_DIALS,
    UiComponentId.TONE_DSP_SHELVES -> StudioComponentCategory.EQ_CONTROLS

    UiComponentId.MINI_PROGRESS_BAR,
    UiComponentId.MINI_ARTWORK,
    UiComponentId.MINI_TRACK_INFO,
    UiComponentId.MINI_PREV_BUTTON,
    UiComponentId.MINI_PLAY_PAUSE_BUTTON,
    UiComponentId.MINI_NEXT_BUTTON -> StudioComponentCategory.MINI_PLAYER

    UiComponentId.DRAWER_BRAND_HEADER,
    UiComponentId.DRAWER_NOW_PLAYING_CARD,
    UiComponentId.DRAWER_NAV_ITEMS -> StudioComponentCategory.DRAWER_ELEMENTS

    UiComponentId.NAV_TAB_BAR -> StudioComponentCategory.NAVIGATION_ELEMENTS

    else -> StudioComponentCategory.CARDS_SURFACES
}
