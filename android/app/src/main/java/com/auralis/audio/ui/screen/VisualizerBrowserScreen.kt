package com.auralis.audio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationPlaylist
import com.auralis.audio.domain.model.VisualizationThumbnailMotif
import com.auralis.audio.ui.design.AuralisCornerRadius
import com.auralis.audio.ui.design.AuralisEmptyStateCard
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisSectionHeader
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.viewmodel.AuralisUiState
import com.auralis.audio.visualization.engine.VisualizationRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class BrowserFilterScope {
    ALL,
    FAVORITES,
    RECENT,
    PLAYLISTS,
    CATEGORY
}

private enum class BrowserSortMode(val label: String) {
    DEFAULT("Catalog"),
    NAME_ASC("Name A-Z"),
    CATEGORY("Category"),
    PERF_LIGHT_FIRST("Lightest First")
}

@Composable
fun VisualizerBrowserScreen(
    uiState: AuralisUiState,
    onSelectVisualization: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onApplyPreset: (VisualPreset) -> Unit,
    onLaunchFullscreen: (String) -> Unit = onSelectVisualization,
    onEnqueueVisualization: (String, Boolean) -> Unit = { _, _ -> },
    onSelectPlaylist: (String?) -> Unit = {},
    onLaunchLaserShow: (LaserShowSceneType?) -> Unit = {},
    onLaunchLaserShowFullscreen: (LaserShowSceneType?) -> Unit = {},
    onEnableLaserShowAutoEvolution: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val vis = uiState.visualizer
    val allVisuals = vis.availableVisualizations
    val favorites = vis.favoriteVisualizationIds
    val recentIds = vis.recentVisualizationIds
    val uiConfig = LocalAuralisUiConfig.current
    val browserLayout = uiConfig.layoutFor(CustomizableScreenId.VISUALIZER_BROWSER)

    var searchQuery by remember { mutableStateOf("") }
    var filterScope by remember { mutableStateOf(BrowserFilterScope.ALL) }
    var selectedMainCategory by remember { mutableStateOf<VisualizationMainCategory?>(null) }
    var sortMode by remember { mutableStateOf(BrowserSortMode.DEFAULT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var inspectedDescriptor by remember { mutableStateOf<VisualizationDescriptor?>(null) }

    val orderedMainCategories = remember {
        VisualizationMainCategory.entries.sortedBy { it.sortOrder }
    }

    val filteredVisuals = remember(allVisuals, favorites, recentIds, searchQuery, filterScope, selectedMainCategory, sortMode) {
        val trimmed = searchQuery.trim()
        val recentSet = recentIds.toSet()
        val base = allVisuals.filter { desc ->
            val matchesScope = when (filterScope) {
                BrowserFilterScope.ALL -> true
                BrowserFilterScope.FAVORITES -> desc.id in favorites
                BrowserFilterScope.RECENT -> desc.id in recentSet
                BrowserFilterScope.PLAYLISTS -> false
                BrowserFilterScope.CATEGORY -> selectedMainCategory?.let { desc.belongsToMainCategory(it) } ?: true
            }
            val matchesQuery = trimmed.isEmpty() || VisualizationRegistry.matchesSearchQuery(desc, trimmed)
            matchesScope && matchesQuery
        }
        when {
            filterScope == BrowserFilterScope.RECENT && sortMode == BrowserSortMode.DEFAULT -> {
                val orderMap = recentIds.withIndex().associate { it.value to it.index }
                base.sortedBy { orderMap[it.id] ?: Int.MAX_VALUE }
            }
            sortMode == BrowserSortMode.DEFAULT -> base
            sortMode == BrowserSortMode.NAME_ASC -> base.sortedBy { it.name.lowercase() }
            sortMode == BrowserSortMode.CATEGORY -> base.sortedWith(compareBy({ it.primaryCategory.sortOrder }, { it.name.lowercase() }))
            sortMode == BrowserSortMode.PERF_LIGHT_FIRST -> base.sortedWith(compareBy({ it.perfTier.ordinal }, { it.name.lowercase() }))
            else -> base
        }
    }

    val mainCategoryCounts = remember(allVisuals) {
        orderedMainCategories.associateWith { cat ->
            allVisuals.count { it.belongsToMainCategory(cat) }
        }
    }

    val topHeaderSlots = browserLayout.slots.filter {
        it.visible && (it.componentId == UiComponentId.VIS_BROWSER_SEARCH || it.componentId == UiComponentId.VIS_BROWSER_CATEGORIES)
    }

    inspectedDescriptor?.let { detailDesc ->
        VisualizationDetailDialog(
            descriptor = detailDesc,
            isSelected = detailDesc.id == vis.activeVisualizationId,
            isFavorite = detailDesc.id in favorites,
            onDismiss = { inspectedDescriptor = null },
            onSelect = {
                onSelectVisualization(detailDesc.id)
                inspectedDescriptor = null
            },
            onLaunchFullscreen = {
                onLaunchFullscreen(detailDesc.id)
                inspectedDescriptor = null
            },
            onToggleFavorite = { onToggleFavorite(detailDesc.id) },
            onPlayNext = { onEnqueueVisualization(detailDesc.id, true) },
            onAddToQueue = { onEnqueueVisualization(detailDesc.id, false) }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        topHeaderSlots.forEach { slot ->
            when (slot.componentId) {
                UiComponentId.VIS_BROWSER_SEARCH -> {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search ${allVisuals.size} Auralis visualizations, tags, or categories...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(AuralisCornerRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                UiComponentId.VIS_BROWSER_CATEGORIES -> {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "filter_all") {
                            AuralisFilterPill(
                                label = "All",
                                countBadge = "${allVisuals.size}",
                                selected = filterScope == BrowserFilterScope.ALL,
                                onClick = {
                                    filterScope = BrowserFilterScope.ALL
                                    selectedMainCategory = null
                                }
                            )
                        }
                        item(key = "filter_favorites") {
                            AuralisFilterPill(
                                label = "Favorites",
                                countBadge = "${favorites.size}",
                                selected = filterScope == BrowserFilterScope.FAVORITES,
                                onClick = {
                                    filterScope = BrowserFilterScope.FAVORITES
                                    selectedMainCategory = null
                                }
                            )
                        }
                        item(key = "filter_recent") {
                            AuralisFilterPill(
                                label = "Recent",
                                countBadge = "${recentIds.size}",
                                selected = filterScope == BrowserFilterScope.RECENT,
                                onClick = {
                                    filterScope = BrowserFilterScope.RECENT
                                    selectedMainCategory = null
                                }
                            )
                        }
                        item(key = "filter_playlists") {
                            AuralisFilterPill(
                                label = "Playlists",
                                countBadge = "${vis.playlists.size}",
                                selected = filterScope == BrowserFilterScope.PLAYLISTS,
                                onClick = {
                                    filterScope = BrowserFilterScope.PLAYLISTS
                                    selectedMainCategory = null
                                }
                            )
                        }
                        items(orderedMainCategories, key = { it.name }) { category ->
                            val count = mainCategoryCounts[category] ?: 0
                            AuralisFilterPill(
                                label = category.shortName,
                                countBadge = "$count",
                                selected = filterScope == BrowserFilterScope.CATEGORY && selectedMainCategory == category,
                                onClick = {
                                    filterScope = BrowserFilterScope.CATEGORY
                                    selectedMainCategory = category
                                }
                            )
                        }
                    }
                }
                else -> Unit
            }
        }

        if (filterScope != BrowserFilterScope.PLAYLISTS) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (filterScope) {
                        BrowserFilterScope.ALL -> "Showing ${filteredVisuals.size} of ${allVisuals.size} visualizations"
                        BrowserFilterScope.FAVORITES -> "Favorites (${filteredVisuals.size})"
                        BrowserFilterScope.RECENT -> "Recently Used (${filteredVisuals.size})"
                        BrowserFilterScope.CATEGORY -> "${selectedMainCategory?.displayName ?: "Category"} (${filteredVisuals.size})"
                        BrowserFilterScope.PLAYLISTS -> ""
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )

                Box {
                    OutlinedButton(
                        onClick = { showSortMenu = true },
                        shape = RoundedCornerShape(AuralisCornerRadius.sm),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(sortMode.label, style = MaterialTheme.typography.labelMedium)
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        BrowserSortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                onClick = {
                                    sortMode = mode
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        val showPresets = browserLayout.isVisible(UiComponentId.VIS_BROWSER_PRESETS)
        val presetsFirst = browserLayout.slots.indexOfFirst { it.componentId == UiComponentId.VIS_BROWSER_PRESETS } <=
            browserLayout.slots.indexOfFirst { it.componentId == UiComponentId.VIS_BROWSER_GRID }.let { if (it < 0) Int.MAX_VALUE else it }
        val cardRadius = uiConfig.componentStyle.cornerRadiusDp.dp
        val cardBorderWidth = uiConfig.componentStyle.borderWidthDp.coerceAtLeast(0.6f).dp
        val trimmedLaserQuery = searchQuery.trim().lowercase()
        val showLaserShowShowcase = filterScope == BrowserFilterScope.ALL && (
            trimmedLaserQuery.isEmpty() ||
                trimmedLaserQuery.contains("laser") ||
                trimmedLaserQuery.contains("starburst") ||
                trimmedLaserQuery.contains("tunnel") ||
                trimmedLaserQuery.contains("matrix") ||
                trimmedLaserQuery.contains("spectrum") ||
                trimmedLaserQuery.contains("beam") ||
                trimmedLaserQuery.contains("glow") ||
                trimmedLaserQuery.contains("evolve")
            )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 168.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (filterScope == BrowserFilterScope.PLAYLISTS) {
                items(vis.playlists, key = { "vpl_${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { playlist ->
                    VisualizationPlaylistRowCard(
                        playlist = playlist,
                        isActive = vis.activePlaylistId == playlist.id,
                        cardRadius = cardRadius,
                        cardBorderWidth = cardBorderWidth,
                        onActivate = {
                            onSelectPlaylist(playlist.id)
                            playlist.visualizationIds.firstOrNull()?.let { onSelectVisualization(it) }
                        }
                    )
                }
            } else {
                if (showLaserShowShowcase) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "laser_show_showcase") {
                        LaserShowBrowserFeatureCard(
                            isActiveMode = vis.visualizationMode == VisualizationEngineMode.LASER_SHOW,
                            laserShowState = vis.laserShowState,
                            cardRadius = cardRadius,
                            onLaunchLaserShow = onLaunchLaserShow,
                            onLaunchFullscreen = onLaunchLaserShowFullscreen,
                            onEnableAutoEvolution = onEnableLaserShowAutoEvolution
                        )
                    }
                }
                if (showPresets && presetsFirst && searchQuery.isBlank() && filterScope == BrowserFilterScope.ALL && uiState.visualPresets.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "featured_presets_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AuralisSectionHeader(
                                title = "Curated Visual Presets",
                                badgeText = "${uiState.visualPresets.size}"
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(uiState.visualPresets, key = { "browser_preset_${it.id}" }) { preset ->
                                    val palette = preset.config.palette
                                    Surface(
                                        modifier = Modifier
                                            .width(172.dp)
                                            .clip(RoundedCornerShape(cardRadius))
                                            .clickable { onApplyPreset(preset) },
                                        shape = RoundedCornerShape(cardRadius),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha),
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        border = BorderStroke(
                                            if (vis.activePresetId == preset.id) cardBorderWidth + 0.6.dp else cardBorderWidth,
                                            Brush.linearGradient(
                                                if (uiConfig.designSystem == UiDesignSystem.MODERN_GLASS) {
                                                    if (vis.activePresetId == preset.id) {
                                                        listOf(
                                                            MaterialTheme.colorScheme.primary,
                                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.78f)
                                                        )
                                                    } else {
                                                        listOf(
                                                            Color.White.copy(alpha = 0.16f),
                                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f)
                                                        )
                                                    }
                                                } else {
                                                    val fallback = if (vis.activePresetId == preset.id) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                                    }
                                                    listOf(fallback, fallback)
                                                }
                                            )
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        Brush.linearGradient(
                                                            listOf(
                                                                Color(palette.primaryArgb),
                                                                Color(palette.secondaryArgb)
                                                            )
                                                        )
                                                    )
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = preset.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = palette.displayName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            AuralisSectionHeader(
                                title = "All Visualizations",
                                badgeText = "${filteredVisuals.size}"
                            )
                        }
                    }
                }

                if (filteredVisuals.isEmpty() && !showLaserShowShowcase) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty_visuals") {
                        AuralisEmptyStateCard(
                            icon = Icons.Outlined.AutoAwesome,
                            title = "No matching visualizations",
                            subtitle = when {
                                filterScope == BrowserFilterScope.FAVORITES && searchQuery.isBlank() ->
                                    "Tap the star on any visualization card to save it to Favorites."
                                filterScope == BrowserFilterScope.RECENT && searchQuery.isBlank() ->
                                    "Visualizations you launch will appear here for quick recall."
                                else ->
                                    "Try clearing your search query or selecting another category."
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(filteredVisuals, key = { it.id }) { descriptor ->
                        val isSelected = descriptor.id == vis.activeVisualizationId
                        val isFav = descriptor.id in favorites
                        VisualizationGridCard(
                            descriptor = descriptor,
                            isSelected = isSelected,
                            isFavorite = isFav,
                            onSelect = { onSelectVisualization(descriptor.id) },
                            onInspect = { inspectedDescriptor = descriptor },
                            onToggleFavorite = { onToggleFavorite(descriptor.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualizationPlaylistRowCard(
    playlist: VisualizationPlaylist,
    isActive: Boolean,
    cardRadius: androidx.compose.ui.unit.Dp,
    cardBorderWidth: androidx.compose.ui.unit.Dp,
    onActivate: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .clickable(onClick = onActivate),
        shape = RoundedCornerShape(cardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (isActive) cardBorderWidth + 0.8.dp else cardBorderWidth,
            Brush.linearGradient(
                if (isActive) {
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.16f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                    )
                }
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val previewDesc = playlist.visualizationIds.firstOrNull()?.let { VisualizationRegistry.findDescriptor(it) }
            if (previewDesc != null) {
                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(previewDesc.defaultConfig.effectiveBackgroundArgb()))
                ) {
                    VisualizationCardThumbnail(descriptor = previewDesc, modifier = Modifier.fillMaxSize())
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                if (playlist.description.isNotBlank()) {
                    Text(
                        text = playlist.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${playlist.visualizationIds.size} visualizations · ${if (playlist.isBuiltIn) "Curated" else "Custom"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = "Play playlist",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualizationDetailDialog(
    descriptor: VisualizationDescriptor,
    isSelected: Boolean,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onSelect: () -> Unit,
    onLaunchFullscreen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(descriptor.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${descriptor.primaryCategory.displayName} · Cat ${descriptor.category.code}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) Color(0xFFFFD166) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(descriptor.defaultConfig.effectiveBackgroundArgb()))
                ) {
                    VisualizationCardThumbnail(descriptor = descriptor, modifier = Modifier.fillMaxSize())
                }
                Text(descriptor.description, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Engine: ${descriptor.renderTech.label} · Tier: ${descriptor.perfTier.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (descriptor.searchTags.isNotEmpty() || descriptor.secondaryCategories.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        descriptor.secondaryCategories.forEach { cat ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    cat.shortName,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        descriptor.searchTags.take(6).forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
                if (descriptor.customParameterDefs.isNotEmpty()) {
                    Text(
                        text = "Custom Parameters: ${descriptor.customParameterDefs.joinToString { it.label }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onPlayNext, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play Next")
                    }
                    OutlinedButton(onClick = onAddToQueue, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Queue")
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onLaunchFullscreen) {
                    Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Fullscreen")
                }
                Button(onClick = onSelect) {
                    Text(if (isSelected) "Active" else "Apply")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun VisualizationGridCard(
    descriptor: VisualizationDescriptor,
    isSelected: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onInspect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val uiConfig = LocalAuralisUiConfig.current
    val cardRadius = uiConfig.componentStyle.cornerRadiusDp.dp
    val cardBorderWidth = uiConfig.componentStyle.borderWidthDp.coerceAtLeast(0.6f).dp
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }
    val cardBorder = if (uiConfig.designSystem == UiDesignSystem.MODERN_GLASS) {
        Brush.linearGradient(
            if (isSelected) {
                listOf(
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.78f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.16f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f)
                )
            }
        )
    } else {
        Brush.linearGradient(listOf(borderColor, borderColor))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(cardRadius),
        color = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (isSelected) (cardBorderWidth + 0.6.dp) else cardBorderWidth, cardBorder)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(Color(descriptor.defaultConfig.effectiveBackgroundArgb()))
            ) {
                VisualizationCardThumbnail(
                    descriptor = descriptor,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.56f), Color.Transparent)
                            )
                        )
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.2f)
                    )
                ) {
                    Text(
                        text = if (isSelected) "${descriptor.category.code} · ACTIVE" else "CAT ${descriptor.category.code}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                ) {
                    IconButton(
                        onClick = onInspect,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "Details & Queue",
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                            tint = if (isFavorite) Color(0xFFFFD166) else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = descriptor.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = descriptor.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (descriptor.isBuiltInOscilloscope) {
                        "Permanent Oscilloscope · ${descriptor.primaryCategory.shortName}"
                    } else {
                        "${descriptor.primaryCategory.shortName} · ${descriptor.supportedParameters.size} controls"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun VisualizationCardThumbnail(
    descriptor: VisualizationDescriptor,
    modifier: Modifier = Modifier
) {
    val cfg = descriptor.defaultConfig
    val c1 = Color(cfg.effectivePrimaryArgb())
    val c2 = Color(cfg.effectiveSecondaryArgb())
    val c3 = Color(cfg.effectiveAccentArgb())
    val seed = remember(descriptor.id) { descriptor.id.hashCode() }
    val motif = descriptor.thumbnailSpec.motif

    Canvas(modifier = modifier) {
        when (motif) {
            VisualizationThumbnailMotif.OSCILLOSCOPE_XT -> drawOscilloscopePreview(isXy = false, c1 = c1, c2 = c2)
            VisualizationThumbnailMotif.OSCILLOSCOPE_XY -> drawOscilloscopePreview(isXy = true, c1 = c1, c2 = c2)
            VisualizationThumbnailMotif.SPECTRUM_BARS -> drawSpectrumBarsPreview(mirrored = false, c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.SPECTRUM_MIRRORED -> drawSpectrumBarsPreview(mirrored = true, c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.SPECTRUM_RADIAL -> drawSpectrumRadialPreview(c1 = c1, c2 = c2)
            VisualizationThumbnailMotif.SPECTRUM_MOUNTAIN -> drawSpectrumMountainPreview(c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.SPECTRUM_COLUMNS -> drawSpectrumColumnsPreview(c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.WAVEFORM_RIBBON -> drawWaveformPreview(circular = false, layers = 1, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.WAVEFORM_CIRCULAR -> drawWaveformPreview(circular = true, layers = 1, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.WAVEFORM_LAYERED -> drawWaveformPreview(circular = false, layers = 2, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.PARTICLE_SWARM -> drawParticlePreview(orbital = false, burst = false, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.PARTICLE_ORBIT -> drawParticlePreview(orbital = true, burst = false, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.PARTICLE_BURST -> drawParticlePreview(orbital = false, burst = true, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.GEOMETRIC_POLYGONS -> drawGeometricPreview(sides = 6, stretchX = 1.0f, radialRays = false, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.GEOMETRIC_RINGS -> drawGeometricPreview(sides = 32, stretchX = 1.0f, radialRays = false, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.GEOMETRIC_TUNNEL -> drawGeometricPreview(sides = 8, stretchX = 1.18f, radialRays = true, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.GEOMETRIC_KALEIDOSCOPE -> drawGeometricPreview(sides = 10, stretchX = 1.05f, radialRays = true, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.GEOMETRIC_FRACTAL -> drawGeometricPreview(sides = 5, stretchX = 1.0f, radialRays = true, c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.ABSTRACT_FLUID -> drawAbstractFluidPreview(c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.ABSTRACT_WAVES -> drawAbstractWavesPreview(c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.ABSTRACT_LIGHT -> drawAbstractLightPreview(c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.RETRO_MATRIX -> drawRetroMatrixPreview(c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.RETRO_GRID -> drawRetroGridPreview(c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.RETRO_VECTOR -> drawRetroVectorPreview(c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.SPATIAL_METERS -> drawSpatialMetersPreview(c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.SPATIAL_RADAR -> drawSpatialPreview(orbitMode = false, c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.SPATIAL_ORBIT -> drawSpatialPreview(orbitMode = true, c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.CYBER_CITY -> drawCyberCityPreview(c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.OCEAN_CAUSTICS -> drawAbstractFluidPreview(c1 = c2, c2 = c1, c3 = c3, seed = seed + 3)
            VisualizationThumbnailMotif.CELLULAR_BIO -> drawParticlePreview(orbital = false, burst = false, c1 = c2, c2 = c1, c3 = c3, seed = seed + 5)
            VisualizationThumbnailMotif.MATHEMATICAL_CURVE -> drawWaveformPreview(circular = true, layers = 2, c1 = c1, c2 = c3, c3 = c2, seed = seed)
            VisualizationThumbnailMotif.MOTION_GLYPHS -> drawRetroMatrixPreview(c1 = c3, c2 = c1, c3 = c2, seed = seed + 11)
            VisualizationThumbnailMotif.DREAM_HORIZON -> drawDreamHorizonPreview(c1 = c1, c2 = c2, c3 = c3)
            VisualizationThumbnailMotif.AUDIO_CONSOLE -> drawSpatialMetersPreview(c1 = c1, c2 = c3, c3 = c2)
            VisualizationThumbnailMotif.LIGHT_BEAMS -> drawAbstractLightPreview(c1 = c1, c2 = c3, c3 = c2, seed = seed + 7)
            VisualizationThumbnailMotif.ARCHITECTURE_GRID -> drawRetroVectorPreview(c1 = c2, c2 = c1, c3 = c3)
            VisualizationThumbnailMotif.GLITCH_SIGNAL -> drawGlitchPreview(c1 = c1, c2 = c2, c3 = c3, seed = seed)
            VisualizationThumbnailMotif.MINIMAL_LINE -> drawMinimalLinePreview(c1 = c1, c2 = c2)
            VisualizationThumbnailMotif.NATURE_AURORA -> drawSpectrumMountainPreview(c1 = c1, c2 = c2, c3 = c3)
        }
    }
}

private fun DrawScope.drawCyberCityPreview(c1: Color, c2: Color, c3: Color) {
    drawRetroGridPreview(c1, c2, c3)
    val w = size.width; val h = size.height; val horizon = h * 0.42f
    for (b in 0 until 7) {
        val bx = w * (0.08f + b * 0.13f)
        val bh = h * (0.14f + ((b * 3) % 4) * 0.06f)
        drawRect(c2.copy(alpha = 0.7f), Offset(bx, horizon - bh), Size(w * 0.08f, bh))
    }
}

private fun DrawScope.drawDreamHorizonPreview(c1: Color, c2: Color, c3: Color) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(c2.copy(alpha = 0.55f), c1.copy(alpha = 0.35f), Color.Black)))
    drawCircle(Brush.radialGradient(listOf(c3.copy(alpha = 0.7f), Color.Transparent)), radius = h * 0.34f, center = Offset(w * 0.5f, h * 0.45f))
    drawLine(c3.copy(alpha = 0.65f), Offset(0f, h * 0.62f), Offset(w, h * 0.62f), strokeWidth = 2f)
}

private fun DrawScope.drawGlitchPreview(c1: Color, c2: Color, c3: Color, seed: Int) {
    val w = size.width; val h = size.height
    for (i in 0 until 6) {
        val y = h * (0.15f + i * 0.13f)
        val offset = (((seed + i * 17) % 10) - 5) * 4f
        drawRect(c1.copy(alpha = 0.7f), Offset(w * 0.15f + offset, y), Size(w * 0.55f, 4f))
        drawRect(c2.copy(alpha = 0.6f), Offset(w * 0.22f - offset, y + 3f), Size(w * 0.45f, 3f))
    }
    drawLine(c3, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.5f)
}

private fun DrawScope.drawMinimalLinePreview(c1: Color, c2: Color) {
    val w = size.width; val h = size.height
    val path = Path()
    for (i in 0..40) {
        val u = i / 40f
        val y = h * 0.5f + sin(u * PI.toFloat() * 2f) * h * 0.12f
        if (i == 0) path.moveTo(0f, y) else path.lineTo(u * w, y)
    }
    drawPath(path, c1, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
    drawCircle(c2.copy(alpha = 0.6f), radius = 4f, center = Offset(w * 0.5f, h * 0.5f))
}

private fun DrawScope.drawOscilloscopePreview(isXy: Boolean, c1: Color, c2: Color) {
    val w = size.width
    val h = size.height
    val gridColor = Color(0xFF1F4E35).copy(alpha = 0.6f)
    for (i in 1..3) {
        drawLine(gridColor, Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), strokeWidth = 1f)
        drawLine(gridColor, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), strokeWidth = 1f)
    }
    if (isXy) {
        val path = Path()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val rx = w * 0.30f
        val ry = h * 0.36f
        for (i in 0..72) {
            val t = i * (2f * PI.toFloat() / 72f)
            val x = cx + sin(t * 2f + 0.5f) * rx
            val y = cy + sin(t * 3f) * ry
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Color(0xFF2BFF7C), style = Stroke(width = 3f, cap = StrokeCap.Round))
    } else {
        val p1 = Path()
        val p2 = Path()
        for (i in 0..64) {
            val u = i / 64f
            val x = u * w
            val y1 = h * 0.45f + sin(u * PI.toFloat() * 4f) * h * 0.24f
            val y2 = h * 0.55f + cos(u * PI.toFloat() * 3f) * h * 0.18f
            if (i == 0) {
                p1.moveTo(x, y1)
                p2.moveTo(x, y2)
            } else {
                p1.lineTo(x, y1)
                p2.lineTo(x, y2)
            }
        }
        drawPath(p2, c2.copy(alpha = 0.7f), style = Stroke(width = 2.2f))
        drawPath(p1, Color(0xFF2BFF7C), style = Stroke(width = 3f))
    }
}

private fun DrawScope.drawSpectrumRadialPreview(c1: Color, c2: Color) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val baseR = size.height * 0.20f
    for (i in 0 until 24) {
        val angle = i * (2f * PI.toFloat() / 24f)
        val amp = 0.35f + 0.65f * abs(sin(i * 0.55f))
        val rOut = baseR + size.height * 0.22f * amp
        drawLine(
            color = if (i % 2 == 0) c1 else c2,
            start = Offset(cx + cos(angle) * baseR, cy + sin(angle) * baseR),
            end = Offset(cx + cos(angle) * rOut, cy + sin(angle) * rOut),
            strokeWidth = 3.5f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSpectrumMountainPreview(c1: Color, c2: Color, c3: Color) {
    val w = size.width
    val h = size.height
    val path = Path().apply { moveTo(0f, h) }
    for (i in 0..24) {
        val u = i / 24f
        val env = (0.35f + 0.65f * sin(u * PI.toFloat())) * (0.5f + 0.5f * abs(sin(u * 14f)))
        path.lineTo(u * w, h * (0.88f - env * 0.60f))
    }
    path.lineTo(w, h)
    path.close()
    drawPath(path, Brush.verticalGradient(listOf(c1.copy(alpha = 0.85f), c2.copy(alpha = 0.25f))))
    drawPath(path, c3, style = Stroke(width = 2f))
}

private fun DrawScope.drawSpectrumBarsPreview(mirrored: Boolean, c1: Color, c2: Color, c3: Color) {
    val w = size.width
    val h = size.height
    val count = 18
    val barW = w / (count * 1.4f)
    val step = w / count
    for (i in 0 until count) {
        val amp = 0.22f + 0.78f * abs(sin(i * 0.45f + 0.3f))
        val bh = h * 0.72f * amp
        val x = i * step + step * 0.15f
        if (mirrored) {
            drawRect(c1, Offset(x, h * 0.5f - bh * 0.5f), Size(barW, bh))
        } else {
            drawRect(
                brush = Brush.verticalGradient(listOf(c3, c1, c2)),
                topLeft = Offset(x, h - bh),
                size = Size(barW, bh)
            )
        }
    }
}

private fun DrawScope.drawSpectrumColumnsPreview(c1: Color, c2: Color, c3: Color) {
    val w = size.width
    val h = size.height
    val cols = 10
    val rows = 6
    val cw = w / cols
    val rh = h / rows
    for (c in 0 until cols) {
        val activeRows = 2 + ((c * 5) % (rows - 1))
        for (r in 0 until activeRows) {
            val y = h - (r + 1) * rh + 2f
            val col = if (r >= rows - 2) c3 else if (r % 2 == 0) c1 else c2
            drawRect(col.copy(alpha = 0.85f), Offset(c * cw + 3f, y), Size(cw - 6f, rh - 4f))
        }
    }
}

private fun DrawScope.drawWaveformPreview(
    circular: Boolean,
    layers: Int,
    c1: Color,
    c2: Color,
    c3: Color,
    seed: Int
) {
    val w = size.width
    val h = size.height
    if (circular) {
        val cx = w * 0.5f
        val cy = h * 0.5f
        val path = Path()
        for (i in 0..64) {
            val a = i * (2f * PI.toFloat() / 64f)
            val r = h * 0.28f + sin(a * 6f) * h * 0.08f
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, c1, style = Stroke(width = 3.5f))
    } else {
        for (layer in 0 until layers) {
            val path = Path()
            val yBase = if (layers == 2) h * (0.36f + layer * 0.28f) else h * 0.5f
            for (i in 0..48) {
                val u = i / 48f
                val y = yBase + sin(u * PI.toFloat() * (4f + layer) + seed) * h * 0.18f * sin(u * PI.toFloat())
                if (i == 0) path.moveTo(0f, y) else path.lineTo(u * w, y)
            }
            drawPath(path, if (layer == 0) c1 else c2, style = Stroke(width = if (layer == 0) 3.5f else 2.4f, cap = StrokeCap.Round))
        }
        drawCircle(c3.copy(alpha = 0.25f), radius = h * 0.16f, center = Offset(w * 0.5f, h * 0.5f))
    }
}

private fun DrawScope.drawParticlePreview(
    orbital: Boolean,
    burst: Boolean,
    c1: Color,
    c2: Color,
    c3: Color,
    seed: Int
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val count = 28
    for (i in 0 until count) {
        val frac = i / count.toFloat()
        val angle = frac * 6f * PI.toFloat() + (seed and 7)
        val radius = when {
            orbital -> h * (0.12f + frac * 0.34f)
            burst -> h * (0.16f + (i % 5) * 0.06f)
            else -> h * (0.10f + abs(sin(i * 1.7f)) * 0.36f)
        }
        val px = cx + cos(angle) * radius * 1.35f
        val py = cy + sin(angle) * radius
        if (burst && i % 3 == 0) {
            drawLine(c3.copy(alpha = 0.45f), Offset(cx, cy), Offset(px, py), strokeWidth = 1.5f)
        }
        val r = 2.5f + (i % 4) * 1.4f
        val col = when (i % 3) {
            0 -> c1
            1 -> c2
            else -> c3
        }
        drawCircle(col.copy(alpha = 0.85f), radius = r, center = Offset(px, py))
    }
}

private fun DrawScope.drawGeometricPreview(
    sides: Int,
    stretchX: Float,
    radialRays: Boolean,
    c1: Color,
    c2: Color,
    c3: Color,
    seed: Int
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val maxR = size.height * 0.38f
    val rings = 4
    for (rIdx in 1..rings) {
        val r = maxR * (rIdx / rings.toFloat())
        val rot = rIdx * 0.22f + (seed and 3) * 0.2f
        val path = Path()
        for (s in 0..sides) {
            val a = rot + s * (2f * PI.toFloat() / sides)
            val x = cx + cos(a) * r * stretchX
            val y = cy + sin(a) * r
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            if (radialRays && rIdx == rings && s < sides) {
                drawLine(c2.copy(alpha = 0.35f), Offset(cx, cy), Offset(x, y), strokeWidth = 1.2f)
            }
        }
        val col = when (rIdx % 3) {
            0 -> c3
            1 -> c1
            else -> c2
        }
        drawPath(path, col, style = Stroke(width = 2.4f))
    }
}

private fun DrawScope.drawAbstractFluidPreview(c1: Color, c2: Color, c3: Color, seed: Int) {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(c2.copy(alpha = 0.55f), c1.copy(alpha = 0.45f), Color.Black),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(c3.copy(alpha = 0.7f), Color.Transparent)),
        radius = size.height * 0.55f,
        center = Offset(size.width * (0.35f + (seed and 3) * 0.1f), size.height * 0.45f)
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(c1.copy(alpha = 0.65f), Color.Transparent)),
        radius = size.height * 0.45f,
        center = Offset(size.width * 0.7f, size.height * 0.65f)
    )
}

private fun DrawScope.drawAbstractWavesPreview(c1: Color, c2: Color, c3: Color, seed: Int) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(listOf(c2.copy(alpha = 0.35f), Color.Black))
    )
    for (band in 0..2) {
        val path = Path()
        val y0 = h * (0.30f + band * 0.22f)
        for (i in 0..32) {
            val u = i / 32f
            val y = y0 + sin(u * PI.toFloat() * 3f + band + (seed and 3)) * h * 0.12f
            if (i == 0) path.moveTo(0f, y) else path.lineTo(u * w, y)
        }
        val col = when (band) {
            0 -> c1
            1 -> c2
            else -> c3
        }
        drawPath(path, col.copy(alpha = 0.85f), style = Stroke(width = 3f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawAbstractLightPreview(c1: Color, c2: Color, c3: Color, seed: Int) {
    val cx = size.width * (0.45f + (seed and 1) * 0.1f)
    val cy = size.height * 0.5f
    drawCircle(
        brush = Brush.radialGradient(listOf(c3.copy(alpha = 0.9f), c1.copy(alpha = 0.4f), Color.Transparent)),
        radius = size.height * 0.52f,
        center = Offset(cx, cy)
    )
    for (i in 0 until 8) {
        val a = i * (PI.toFloat() / 4f)
        drawLine(
            color = c2.copy(alpha = 0.55f),
            start = Offset(cx, cy),
            end = Offset(cx + cos(a) * size.width * 0.45f, cy + sin(a) * size.height * 0.45f),
            strokeWidth = 2f
        )
    }
}

private fun DrawScope.drawRetroMatrixPreview(c1: Color, c2: Color, c3: Color, seed: Int) {
    val w = size.width
    val h = size.height
    val cols = 12
    val rows = 6
    val cw = w / cols
    val rh = h / rows
    for (c in 0 until cols) {
        val activeRows = 2 + ((c * 3 + abs(seed)) % (rows - 1))
        for (r in 0 until activeRows) {
            val y = h - (r + 1) * rh + 2f
            val col = if (r >= rows - 2) c3 else if (r % 2 == 0) c1 else c2
            drawRect(col.copy(alpha = 0.85f), Offset(c * cw + 2f, y), Size(cw - 4f, rh - 4f))
        }
    }
}

private fun DrawScope.drawRetroGridPreview(c1: Color, c2: Color, c3: Color) {
    val w = size.width
    val h = size.height
    val horizon = h * 0.42f
    drawLine(c2, Offset(0f, horizon), Offset(w, horizon), strokeWidth = 2f)
    for (i in -4..4) {
        val topX = w * 0.5f + i * w * 0.06f
        val botX = w * 0.5f + i * w * 0.22f
        drawLine(c1.copy(alpha = 0.7f), Offset(topX, horizon), Offset(botX, h), strokeWidth = 1.6f)
    }
    for (row in 1..4) {
        val t = row / 4f
        val y = horizon + t * t * (h - horizon)
        drawLine(c1.copy(alpha = 0.7f), Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
    }
    drawCircle(c3.copy(alpha = 0.75f), radius = h * 0.16f, center = Offset(w * 0.5f, horizon - h * 0.08f))
}

private fun DrawScope.drawRetroVectorPreview(c1: Color, c2: Color, c3: Color) {
    val w = size.width
    val h = size.height
    val frame = Path().apply {
        moveTo(w * 0.12f, h * 0.20f)
        lineTo(w * 0.88f, h * 0.20f)
        lineTo(w * 0.88f, h * 0.80f)
        lineTo(w * 0.12f, h * 0.80f)
        close()
    }
    drawPath(frame, c2.copy(alpha = 0.65f), style = Stroke(width = 2f))
    drawLine(c1, Offset(w * 0.20f, h * 0.50f), Offset(w * 0.42f, h * 0.34f), strokeWidth = 2.5f)
    drawLine(c1, Offset(w * 0.42f, h * 0.34f), Offset(w * 0.58f, h * 0.66f), strokeWidth = 2.5f)
    drawLine(c3, Offset(w * 0.58f, h * 0.66f), Offset(w * 0.80f, h * 0.48f), strokeWidth = 2.5f)
}

private fun DrawScope.drawSpatialMetersPreview(c1: Color, c2: Color, c3: Color) {
    val w = size.width
    val h = size.height
    val barH = h * 0.18f
    drawRect(c1.copy(alpha = 0.85f), Offset(w * 0.12f, h * 0.26f), Size(w * 0.56f, barH))
    drawRect(c2.copy(alpha = 0.85f), Offset(w * 0.12f, h * 0.56f), Size(w * 0.70f, barH))
    drawLine(c3, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.86f), strokeWidth = 2f)
}

private fun DrawScope.drawSpatialPreview(orbitMode: Boolean, c1: Color, c2: Color, c3: Color) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = size.height * 0.36f
    drawCircle(c2.copy(alpha = 0.45f), radius = r, center = Offset(cx, cy), style = Stroke(width = 2f))
    drawCircle(c1.copy(alpha = 0.35f), radius = r * 0.6f, center = Offset(cx, cy), style = Stroke(width = 1.5f))
    drawLine(c2.copy(alpha = 0.35f), Offset(cx - r * 1.2f, cy), Offset(cx + r * 1.2f, cy), strokeWidth = 1.5f)
    drawLine(c2.copy(alpha = 0.35f), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 1.5f)
    val leftOrb = Offset(cx - r * 0.65f, cy - r * 0.22f)
    val rightOrb = Offset(cx + r * 0.65f, cy + r * 0.22f)
    drawLine(c3.copy(alpha = 0.8f), leftOrb, rightOrb, strokeWidth = 2.5f)
    if (orbitMode) {
        drawCircle(c3.copy(alpha = 0.45f), radius = r * 0.82f, center = Offset(cx, cy), style = Stroke(width = 1.5f))
    }
    drawCircle(c1, radius = 6f, center = leftOrb)
    drawCircle(c2, radius = 6f, center = rightOrb)
}
