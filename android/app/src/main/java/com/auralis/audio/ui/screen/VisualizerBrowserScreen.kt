package com.auralis.audio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationThumbnailMotif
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
    CATEGORY
}

@Composable
fun VisualizerBrowserScreen(
    uiState: AuralisUiState,
    onSelectVisualization: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onApplyPreset: (VisualPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val vis = uiState.visualizer
    val allVisuals = vis.availableVisualizations
    val favorites = vis.favoriteVisualizationIds
    val uiConfig = LocalAuralisUiConfig.current
    val browserLayout = uiConfig.layoutFor(CustomizableScreenId.VISUALIZER_BROWSER)

    var searchQuery by remember { mutableStateOf("") }
    var filterScope by remember { mutableStateOf(BrowserFilterScope.ALL) }
    var selectedMainCategory by remember { mutableStateOf<VisualizationMainCategory?>(null) }

    val orderedMainCategories = remember {
        VisualizationMainCategory.entries.sortedBy { it.sortOrder }
    }

    val filteredVisuals = remember(allVisuals, favorites, searchQuery, filterScope, selectedMainCategory) {
        val trimmed = searchQuery.trim()
        allVisuals.filter { desc ->
            val matchesScope = when (filterScope) {
                BrowserFilterScope.ALL -> true
                BrowserFilterScope.FAVORITES -> desc.id in favorites
                BrowserFilterScope.CATEGORY -> selectedMainCategory?.let { desc.belongsToMainCategory(it) } ?: true
            }
            val matchesQuery = trimmed.isEmpty() || VisualizationRegistry.matchesSearchQuery(desc, trimmed)
            matchesScope && matchesQuery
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
                            FilterChip(
                                selected = filterScope == BrowserFilterScope.ALL,
                                onClick = {
                                    filterScope = BrowserFilterScope.ALL
                                    selectedMainCategory = null
                                },
                                label = { Text("All (${allVisuals.size})") }
                            )
                        }
                        item(key = "filter_favorites") {
                            FilterChip(
                                selected = filterScope == BrowserFilterScope.FAVORITES,
                                onClick = {
                                    filterScope = BrowserFilterScope.FAVORITES
                                    selectedMainCategory = null
                                },
                                label = { Text("Favorites (${favorites.size})") }
                            )
                        }
                        items(orderedMainCategories, key = { it.name }) { category ->
                            val count = mainCategoryCounts[category] ?: 0
                            FilterChip(
                                selected = filterScope == BrowserFilterScope.CATEGORY && selectedMainCategory == category,
                                onClick = {
                                    filterScope = BrowserFilterScope.CATEGORY
                                    selectedMainCategory = category
                                },
                                label = { Text("${category.shortName} ($count)") }
                            )
                        }
                    }
                }
                else -> Unit
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val showPresets = browserLayout.isVisible(UiComponentId.VIS_BROWSER_PRESETS)
        val presetsFirst = browserLayout.slots.indexOfFirst { it.componentId == UiComponentId.VIS_BROWSER_PRESETS } <=
            browserLayout.slots.indexOfFirst { it.componentId == UiComponentId.VIS_BROWSER_GRID }.let { if (it < 0) Int.MAX_VALUE else it }
        val cardRadius = uiConfig.componentStyle.cornerRadiusDp.dp
        val cardBorderWidth = uiConfig.componentStyle.borderWidthDp.coerceAtLeast(0.6f).dp

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 168.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (showPresets && presetsFirst && searchQuery.isBlank() && filterScope == BrowserFilterScope.ALL && uiState.visualPresets.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "featured_presets_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Curated Visual Presets",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(uiState.visualPresets, key = { "browser_preset_${it.id}" }) { preset ->
                                val palette = preset.config.palette
                                Surface(
                                    modifier = Modifier
                                        .width(168.dp)
                                        .clip(RoundedCornerShape(cardRadius))
                                        .clickable { onApplyPreset(preset) },
                                    shape = RoundedCornerShape(cardRadius),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(
                                        cardBorderWidth,
                                        if (vis.activePresetId == preset.id) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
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
                        Text(
                            text = "All Visualizations (${filteredVisuals.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            if (filteredVisuals.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty_visuals") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        shape = RoundedCornerShape(cardRadius),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(cardBorderWidth, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No matching visualizations",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when {
                                    filterScope == BrowserFilterScope.FAVORITES && searchQuery.isBlank() ->
                                        "Tap the star on any visualization card to save it to Favorites."
                                    filterScope == BrowserFilterScope.CATEGORY &&
                                        selectedMainCategory != null &&
                                        (mainCategoryCounts[selectedMainCategory] ?: 0) == 0 ->
                                        "${selectedMainCategory!!.displayName} is ready in the Auralis 24-category catalog; select All or another category."
                                    else ->
                                        "Try clearing your search query or selecting another category."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
                        onToggleFavorite = { onToggleFavorite(descriptor.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VisualizationGridCard(
    descriptor: VisualizationDescriptor,
    isSelected: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(cardRadius),
        color = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (isSelected) (cardBorderWidth + 0.6.dp) else cardBorderWidth, borderColor)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(Color(descriptor.defaultConfig.effectiveBackgroundArgb()))
            ) {
                VisualizationCardThumbnail(
                    descriptor = descriptor,
                    modifier = Modifier.fillMaxSize()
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
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(30.dp)
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                        tint = if (isFavorite) Color(0xFFFFD166) else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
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
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun VisualizationCardThumbnail(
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
        }
    }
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
