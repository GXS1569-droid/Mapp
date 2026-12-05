package com.auralis.audio.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.FeatureTileCategory
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.FeatureTileSize
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.design.AuralisCornerRadius
import com.auralis.audio.ui.design.AuralisEmptyStateCard
import com.auralis.audio.ui.design.AuralisSpacing
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.features.FeatureTileDragMath
import com.auralis.audio.ui.features.FeatureTileRegistry
import com.auralis.audio.ui.features.TileBoundsRect
import com.auralis.audio.ui.features.resolveFeatureTileRuntime
import com.auralis.audio.ui.features.toImageVector
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

private enum class DragSourceSection {
    ACTIVE,
    AVAILABLE
}

private data class ActiveDragSession(
    val feature: FeatureTileDefinition,
    val sourceSection: DragSourceSection,
    val startActiveIndex: Int,
    val pointerInContainer: Offset,
    val tileWidthPx: Float,
    val tileHeightPx: Float
)

@Composable
fun CustomizeFeaturesScreen(
    uiState: AuralisUiState,
    initialDestination: FeatureTileDestination,
    onDone: () -> Unit,
    onAddFeature: (FeatureTileDestination, String, Int?) -> Unit,
    onRemoveFeature: (FeatureTileDestination, String) -> Unit,
    onReorderFeature: (FeatureTileDestination, Int, Int) -> Unit,
    onRestoreDefaults: (FeatureTileDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedDestName by rememberSaveable(initialDestination) { mutableStateOf(initialDestination.name) }
    val selectedDestination = runCatching { FeatureTileDestination.valueOf(selectedDestName) }
        .getOrDefault(initialDestination)

    var selectedCategoryFilter by rememberSaveable { mutableStateOf<FeatureTileCategory?>(null) }

    val activeTiles = remember(uiState.featureCustomization, selectedDestination) {
        FeatureTileRegistry.activeDefinitionsFor(uiState.featureCustomization, selectedDestination)
    }
    val allAvailableTiles = remember(uiState.featureCustomization, selectedDestination) {
        FeatureTileRegistry.availableDefinitionsFor(uiState.featureCustomization, selectedDestination)
    }
    val filteredAvailableTiles = remember(allAvailableTiles, selectedCategoryFilter) {
        if (selectedCategoryFilter == null) allAvailableTiles
        else allAvailableTiles.filter { it.category == selectedCategoryFilter }
    }

    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val uiConfig = LocalAuralisUiConfig.current
    val cardRadius = uiConfig.componentStyle.cornerRadiusDp.coerceIn(8f, 20f).dp

    var containerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    var activeSectionBounds by remember { mutableStateOf<TileBoundsRect?>(null) }
    val activeTileBounds = remember { mutableStateMapOf<Int, TileBoundsRect>() }

    var dragSession by remember { mutableStateOf<ActiveDragSession?>(null) }
    var hoveringActiveIndex by remember { mutableIntStateOf(-1) }
    var hoveringAvailableIntoActiveIndex by remember { mutableStateOf<Int?>(null) }

    val latestActiveTiles by rememberUpdatedState(activeTiles)
    val latestSelectedDestination by rememberUpdatedState(selectedDestination)

    LaunchedEffect(selectedDestination, activeTiles.size) {
        activeTileBounds.keys.toList().forEach { idx ->
            if (idx !in activeTiles.indices) activeTileBounds.remove(idx)
        }
    }

    // Edge auto-scroll while dragging near top or bottom of viewport
    LaunchedEffect(dragSession != null) {
        if (dragSession == null) return@LaunchedEffect
        val edgeZonePx = with(density) { 64.dp.toPx() }
        val maxStepPx = with(density) { 14.dp.toPx() }
        while (isActive) {
            val session = dragSession ?: break
            val y = session.pointerInContainer.y
            if (containerHeightPx > 0f) {
                if (y < edgeZonePx && scrollState.value > 0) {
                    val ratio = ((edgeZonePx - y) / edgeZonePx).coerceIn(0f, 1f)
                    scrollState.scrollBy(-maxStepPx * ratio)
                } else if (y > containerHeightPx - edgeZonePx && scrollState.value < scrollState.maxValue) {
                    val ratio = ((y - (containerHeightPx - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
                    scrollState.scrollBy(maxStepPx * ratio)
                }
            }
            delay(16L)
        }
    }

    fun toContainerRect(coords: LayoutCoordinates): TileBoundsRect? {
        val root = containerCoords ?: return null
        if (!coords.isAttached || !root.isAttached) return null
        val rootPos = root.positionInRoot()
        val rect = coords.boundsInRoot()
        return TileBoundsRect(
            left = rect.left - rootPos.x,
            top = rect.top - rootPos.y,
            right = rect.right - rootPos.x,
            bottom = rect.bottom - rootPos.y
        )
    }

    fun rootToContainerOffset(coords: LayoutCoordinates, localOffset: Offset): Offset {
        val root = containerCoords
        if (root == null || !coords.isAttached || !root.isAttached) return localOffset
        return root.localPositionOf(coords, localOffset)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                containerCoords = coords
                containerHeightPx = coords.size.height.toFloat()
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Editor Header Bar: Title + Restore Defaults + Done
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AuralisSpacing.md, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Customize Features",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedDestination.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onRestoreDefaults(selectedDestination) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Defaults", maxLines = 1)
                            }
                            Button(
                                onClick = onDone,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Done", maxLines = 1)
                            }
                        }
                    }

                    // Edit mode indicator banner
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PowerampMetricBadge(text = "EDIT MODE", highlighted = true)
                            Text(
                                text = "Hold & drag tiles to reorder or drop into Active. Tap any Available tile to add.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Destination selector tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FeatureTileDestination.entries.forEach { dest ->
                            val selected = dest == selectedDestination
                            val count = FeatureTileRegistry.activeDefinitionsFor(
                                uiState.featureCustomization,
                                dest
                            ).size
                            FilterChip(
                                selected = selected,
                                onClick = { selectedDestName = dest.name },
                                label = { Text("${dest.shortName} ($count)", maxLines = 1) }
                            )
                        }
                    }
                }
            }

            // Main scrollable dual-section body
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val columnCount = if (maxWidth >= 600.dp) 3 else 2

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = AuralisSpacing.md, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // =====================================================
                    // SECTION A: ACTIVE FEATURES (Elevated Edit Surface)
                    // =====================================================
                    val dropHighlighted = hoveringAvailableIntoActiveIndex != null
                    val activePanelBorder by animateColorAsState(
                        targetValue = if (dropHighlighted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        },
                        label = "activeDropBorder"
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                activeSectionBounds = toContainerRect(coords)
                            },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "ACTIVE FEATURES",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${selectedDestination.displayName} · ${activeTiles.size} active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (dropHighlighted) {
                                PowerampMetricBadge(text = "DROP HERE", highlighted = true)
                            }
                        }

                        PowerampHardwarePanel(
                            contentPadding = 12.dp,
                            borderColor = activePanelBorder
                        ) {
                            if (activeTiles.isEmpty()) {
                                AuralisEmptyStateCard(
                                    icon = Icons.Outlined.Tune,
                                    title = "No active feature tiles",
                                    subtitle = if (dropHighlighted) {
                                        "Release to add tile to ${selectedDestination.displayName}."
                                    } else {
                                        "Tap any tile in Available Features below or drag it here to enable quick controls."
                                    },
                                    primaryActionLabel = "Restore Defaults",
                                    onPrimaryAction = { onRestoreDefaults(selectedDestination) }
                                )
                            } else {
                                val tileRows = remember(activeTiles, columnCount) {
                                    buildResponsiveRows(activeTiles, columnCount)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    tileRows.forEach { rowEntries ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            var usedSpans = 0
                                            rowEntries.forEach { (globalIdx, def) ->
                                                val span = effectiveSpan(def.tileSize, columnCount)
                                                usedSpans += span
                                                val isDraggedItem = dragSession?.let {
                                                    it.sourceSection == DragSourceSection.ACTIVE && it.feature.id == def.id
                                                } == true
                                                val isHoveredSlot = hoveringActiveIndex == globalIdx ||
                                                    hoveringAvailableIntoActiveIndex == globalIdx
                                                val runtime = resolveFeatureTileRuntime(def, uiState)
                                                val removable = def.isRemovableIn(selectedDestination)
                                                var myCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                                                ActiveEditableTileCard(
                                                    definition = def,
                                                    badgeText = runtime.badgeText,
                                                    highlighted = runtime.highlighted,
                                                    isPlaying = uiState.playback.isPlaying,
                                                    repeatMode = uiState.playback.repeatMode,
                                                    isFavorite = uiState.playback.currentTrack?.id in uiState.library.favoriteTrackIds,
                                                    removable = removable,
                                                    isDraggingThis = isDraggedItem,
                                                    isDropHighlight = isHoveredSlot,
                                                    cornerRadiusDp = cardRadius,
                                                    canMoveEarlier = globalIdx > 0,
                                                    canMoveLater = globalIdx < activeTiles.lastIndex,
                                                    onMoveEarlier = {
                                                        if (globalIdx > 0) {
                                                            onReorderFeature(selectedDestination, globalIdx, globalIdx - 1)
                                                        }
                                                    },
                                                    onMoveLater = {
                                                        if (globalIdx < activeTiles.lastIndex) {
                                                            onReorderFeature(selectedDestination, globalIdx, globalIdx + 1)
                                                        }
                                                    },
                                                    onRemove = { onRemoveFeature(selectedDestination, def.id) },
                                                    modifier = Modifier
                                                        .weight(span.toFloat())
                                                        .onGloballyPositioned { coords ->
                                                            myCoords = coords
                                                            toContainerRect(coords)?.let { rect ->
                                                                activeTileBounds[globalIdx] = rect
                                                            }
                                                        }
                                                        .pointerInput(def.id, selectedDestination) {
                                                            var draggingIdx = globalIdx
                                                            detectDragGesturesAfterLongPress(
                                                                onDragStart = { startOffset ->
                                                                    val coords = myCoords ?: return@detectDragGesturesAfterLongPress
                                                                    val listNow = latestActiveTiles
                                                                    val currentIdx = listNow.indexOfFirst { it.id == def.id }
                                                                    if (currentIdx < 0) return@detectDragGesturesAfterLongPress
                                                                    draggingIdx = currentIdx
                                                                    val pointerPos = rootToContainerOffset(coords, startOffset)
                                                                    dragSession = ActiveDragSession(
                                                                        feature = def,
                                                                        sourceSection = DragSourceSection.ACTIVE,
                                                                        startActiveIndex = currentIdx,
                                                                        pointerInContainer = pointerPos,
                                                                        tileWidthPx = coords.size.width.toFloat(),
                                                                        tileHeightPx = coords.size.height.toFloat()
                                                                    )
                                                                    hoveringActiveIndex = currentIdx
                                                                },
                                                                onDrag = { change, _ ->
                                                                    change.consume()
                                                                    val coords = myCoords ?: return@detectDragGesturesAfterLongPress
                                                                    val pointerPos = rootToContainerOffset(coords, change.position)
                                                                    dragSession = dragSession?.copy(pointerInContainer = pointerPos)
                                                                    val listNow = latestActiveTiles
                                                                    val targetIdx = FeatureTileDragMath.findActiveReorderTargetIndex(
                                                                        pointerX = pointerPos.x,
                                                                        pointerY = pointerPos.y,
                                                                        activeTileBounds = activeTileBounds,
                                                                        itemCount = listNow.size
                                                                    )
                                                                    hoveringActiveIndex = targetIdx
                                                                    if (targetIdx != draggingIdx && targetIdx in listNow.indices) {
                                                                        onReorderFeature(latestSelectedDestination, draggingIdx, targetIdx)
                                                                        draggingIdx = targetIdx
                                                                    }
                                                                },
                                                                onDragEnd = {
                                                                    dragSession = null
                                                                    hoveringActiveIndex = -1
                                                                },
                                                                onDragCancel = {
                                                                    dragSession = null
                                                                    hoveringActiveIndex = -1
                                                                }
                                                            )
                                                        }
                                                )
                                            }
                                            if (usedSpans < columnCount) {
                                                Spacer(modifier = Modifier.weight((columnCount - usedSpans).toFloat()))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    // =====================================================
                    // SECTION B: AVAILABLE FEATURES (Category Filter + Add/Drag)
                    // =====================================================
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "AVAILABLE FEATURES",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${allAvailableTiles.size} remaining for ${selectedDestination.shortName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { selectedCategoryFilter = null }) {
                                Text(if (selectedCategoryFilter == null) "All Categories" else "Show All")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedCategoryFilter == null,
                                onClick = { selectedCategoryFilter = null },
                                label = { Text("All (${allAvailableTiles.size})") }
                            )
                            FeatureTileCategory.entries.forEach { cat ->
                                val count = allAvailableTiles.count { it.category == cat }
                                if (count > 0) {
                                    FilterChip(
                                        selected = selectedCategoryFilter == cat,
                                        onClick = {
                                            selectedCategoryFilter = if (selectedCategoryFilter == cat) null else cat
                                        },
                                        label = { Text("${cat.label} ($count)") }
                                    )
                                }
                            }
                        }

                        if (filteredAvailableTiles.isEmpty()) {
                            AuralisEmptyStateCard(
                                icon = Icons.Outlined.Check,
                                title = if (allAvailableTiles.isEmpty()) {
                                    "All supported features are active"
                                } else {
                                    "No available tiles in ${selectedCategoryFilter?.label ?: "category"}"
                                },
                                subtitle = if (allAvailableTiles.isEmpty()) {
                                    "Every supported control for ${selectedDestination.displayName} is already enabled above."
                                } else {
                                    "Remove an active tile above or switch category filters to inspect remaining controls."
                                },
                                primaryActionLabel = if (selectedCategoryFilter != null) "Show All Categories" else null,
                                onPrimaryAction = if (selectedCategoryFilter != null) {
                                    { selectedCategoryFilter = null }
                                } else null
                            )
                        } else {
                            val availRows = remember(filteredAvailableTiles, columnCount) {
                                buildResponsiveRows(filteredAvailableTiles, columnCount)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                availRows.forEach { rowEntries ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        var usedSpans = 0
                                        rowEntries.forEach { (_, def) ->
                                            val span = effectiveSpan(def.tileSize, columnCount)
                                            usedSpans += span
                                            val isDraggingThis = dragSession?.let {
                                                it.sourceSection == DragSourceSection.AVAILABLE && it.feature.id == def.id
                                            } == true
                                            var availCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                                            AvailableAddTileCard(
                                                definition = def,
                                                isPlaying = uiState.playback.isPlaying,
                                                repeatMode = uiState.playback.repeatMode,
                                                isFavorite = uiState.playback.currentTrack?.id in uiState.library.favoriteTrackIds,
                                                isDraggingThis = isDraggingThis,
                                                cornerRadiusDp = cardRadius,
                                                onAdd = { onAddFeature(selectedDestination, def.id, null) },
                                                modifier = Modifier
                                                    .weight(span.toFloat())
                                                    .onGloballyPositioned { coords -> availCoords = coords }
                                                    .pointerInput(def.id, selectedDestination) {
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = { startOffset ->
                                                                val coords = availCoords ?: return@detectDragGesturesAfterLongPress
                                                                val pointerPos = rootToContainerOffset(coords, startOffset)
                                                                dragSession = ActiveDragSession(
                                                                    feature = def,
                                                                    sourceSection = DragSourceSection.AVAILABLE,
                                                                    startActiveIndex = -1,
                                                                    pointerInContainer = pointerPos,
                                                                    tileWidthPx = coords.size.width.toFloat(),
                                                                    tileHeightPx = coords.size.height.toFloat()
                                                                )
                                                                hoveringAvailableIntoActiveIndex =
                                                                    FeatureTileDragMath.findAvailableInsertTargetIndex(
                                                                        pointerX = pointerPos.x,
                                                                        pointerY = pointerPos.y,
                                                                        activeTileBounds = activeTileBounds,
                                                                        activeSectionBounds = activeSectionBounds,
                                                                        itemCount = latestActiveTiles.size
                                                                    )
                                                            },
                                                            onDrag = { change, _ ->
                                                                change.consume()
                                                                val coords = availCoords ?: return@detectDragGesturesAfterLongPress
                                                                val pointerPos = rootToContainerOffset(coords, change.position)
                                                                dragSession = dragSession?.copy(pointerInContainer = pointerPos)
                                                                hoveringAvailableIntoActiveIndex =
                                                                    FeatureTileDragMath.findAvailableInsertTargetIndex(
                                                                        pointerX = pointerPos.x,
                                                                        pointerY = pointerPos.y,
                                                                        activeTileBounds = activeTileBounds,
                                                                        activeSectionBounds = activeSectionBounds,
                                                                        itemCount = latestActiveTiles.size
                                                                    )
                                                            },
                                                            onDragEnd = {
                                                                val dropIdx = hoveringAvailableIntoActiveIndex
                                                                if (dropIdx != null) {
                                                                    onAddFeature(latestSelectedDestination, def.id, dropIdx)
                                                                }
                                                                dragSession = null
                                                                hoveringAvailableIntoActiveIndex = null
                                                            },
                                                            onDragCancel = {
                                                                dragSession = null
                                                                hoveringAvailableIntoActiveIndex = null
                                                            }
                                                        )
                                                    }
                                            )
                                        }
                                        if (usedSpans < columnCount) {
                                            Spacer(modifier = Modifier.weight((columnCount - usedSpans).toFloat()))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }

        // Floating Drag Ghost Preview
        dragSession?.let { session ->
            val wDp = with(density) { session.tileWidthPx.coerceAtLeast(160f).toDp() }
            val hDp = with(density) { session.tileHeightPx.coerceAtLeast(72f).toDp() }
            val offsetX = (session.pointerInContainer.x - session.tileWidthPx * 0.5f).roundToInt()
            val offsetY = (session.pointerInContainer.y - session.tileHeightPx * 0.5f).roundToInt()
            Surface(
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .width(wDp)
                    .height(hDp)
                    .graphicsLayer {
                        scaleX = 1.05f
                        scaleY = 1.05f
                    },
                shape = RoundedCornerShape(cardRadius),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                shadowElevation = 14.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = session.feature.iconKey.toImageVector(
                            isPlaying = uiState.playback.isPlaying,
                            repeatMode = uiState.playback.repeatMode,
                            isFavorite = uiState.playback.currentTrack?.id in uiState.library.favoriteTrackIds
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.feature.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (session.sourceSection == DragSourceSection.AVAILABLE) {
                                if (hoveringAvailableIntoActiveIndex != null) "Release to add to Active" else "Drag over Active section"
                            } else {
                                "Drop to place tile"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun effectiveSpan(size: FeatureTileSize, columnCount: Int): Int =
    size.spanColumns.coerceIn(1, columnCount)

private fun buildResponsiveRows(
    items: List<FeatureTileDefinition>,
    columnCount: Int
): List<List<Pair<Int, FeatureTileDefinition>>> {
    val rows = mutableListOf<MutableList<Pair<Int, FeatureTileDefinition>>>()
    var currentRow = mutableListOf<Pair<Int, FeatureTileDefinition>>()
    var currentSpan = 0

    items.forEachIndexed { idx, def ->
        val span = effectiveSpan(def.tileSize, columnCount)
        if (currentRow.isNotEmpty() && currentSpan + span > columnCount) {
            rows.add(currentRow)
            currentRow = mutableListOf()
            currentSpan = 0
        }
        currentRow.add(idx to def)
        currentSpan += span
    }
    if (currentRow.isNotEmpty()) {
        rows.add(currentRow)
    }
    return rows
}

@Composable
private fun ActiveEditableTileCard(
    definition: FeatureTileDefinition,
    badgeText: String?,
    highlighted: Boolean,
    isPlaying: Boolean,
    repeatMode: com.auralis.audio.domain.model.RepeatMode,
    isFavorite: Boolean,
    removable: Boolean,
    isDraggingThis: Boolean,
    isDropHighlight: Boolean,
    cornerRadiusDp: androidx.compose.ui.unit.Dp,
    canMoveEarlier: Boolean,
    canMoveLater: Boolean,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val a11yActions = buildList {
        if (canMoveEarlier) {
            add(CustomAccessibilityAction("Move ${definition.title} earlier") { onMoveEarlier(); true })
        }
        if (canMoveLater) {
            add(CustomAccessibilityAction("Move ${definition.title} later") { onMoveLater(); true })
        }
        if (removable) {
            add(CustomAccessibilityAction("Remove ${definition.title}") { onRemove(); true })
        }
    }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .alpha(if (isDraggingThis) 0.25f else 1f)
            .semantics {
                if (a11yActions.isNotEmpty()) {
                    customActions = a11yActions
                }
            },
        shape = RoundedCornerShape(cornerRadiusDp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (isDropHighlight) 2.dp else 1.dp,
            color = if (isDropHighlight) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DragIndicator,
                        contentDescription = "Drag to reorder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Icon(
                        imageVector = definition.iconKey.toImageVector(
                            isPlaying = isPlaying,
                            repeatMode = repeatMode,
                            isFavorite = isFavorite
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (removable) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Remove ${definition.title}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Required control",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Core",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Text(
                text = definition.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = definition.category.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                if (badgeText != null) {
                    PowerampMetricBadge(text = badgeText, highlighted = highlighted)
                }
            }
        }
    }
}

@Composable
private fun AvailableAddTileCard(
    definition: FeatureTileDefinition,
    isPlaying: Boolean,
    repeatMode: com.auralis.audio.domain.model.RepeatMode,
    isFavorite: Boolean,
    isDraggingThis: Boolean,
    cornerRadiusDp: androidx.compose.ui.unit.Dp,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .alpha(if (isDraggingThis) 0.35f else 1f)
            .clip(RoundedCornerShape(cornerRadiusDp))
            .clickable(onClick = onAdd)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Add ${definition.title}") { onAdd(); true }
                )
            },
        shape = RoundedCornerShape(cornerRadiusDp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = definition.iconKey.toImageVector(
                        isPlaying = isPlaying,
                        repeatMode = repeatMode,
                        isFavorite = isFavorite
                    ),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Add ${definition.title}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = definition.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = definition.description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
