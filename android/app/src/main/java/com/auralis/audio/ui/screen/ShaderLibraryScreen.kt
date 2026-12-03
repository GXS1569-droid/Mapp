package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderLibraryCollection
import com.auralis.audio.domain.model.ShaderLibraryEntry
import com.auralis.audio.domain.model.ShaderLibraryFilter
import com.auralis.audio.domain.model.ShaderLibrarySortOrder
import com.auralis.audio.domain.model.ShaderOrigin
import com.auralis.audio.domain.model.ShaderThumbnailStatus
import com.auralis.audio.domain.model.ShaderCompatibilityFilter
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.StudioStatusHeader
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShaderLibraryScreen(
    uiState: AuralisUiState,
    onSelectCollection: (ShaderLibraryCollection) -> Unit,
    onUpdateSearchQuery: (String) -> Unit,
    onSelectSortOrder: (ShaderLibrarySortOrder) -> Unit,
    onUpdateFilter: ((ShaderLibraryFilter) -> ShaderLibraryFilter) -> Unit,
    onResetFilters: () -> Unit,
    onImportShaderFromUri: (Uri) -> Unit,
    onActivateShader: (String) -> Unit,
    onOpenShaderDetails: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteImportedShader: (String) -> Unit,
    onRestoreBuiltIns: () -> Unit,
    onClearStatusMessage: () -> Unit,
    onRequestThumbnail: (ShaderLibraryEntry) -> Unit,
    getCachedThumbnail: (ShaderLibraryEntry) -> android.graphics.Bitmap?,
    isThumbnailFailed: (ShaderLibraryEntry) -> Boolean,
    modifier: Modifier = Modifier
) {
    val lib = uiState.shaderLibrary
    val vis = uiState.visualizer
    val query = lib.query
    val activeShaderId = vis.activeShaderId

    var showSortMenu by remember { mutableStateOf(false) }
    var showFiltersPanel by remember { mutableStateOf(false) }
    var pendingDeleteEntry by remember { mutableStateOf<ShaderLibraryEntry?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportShaderFromUri(uri)
        }
    }

    val totalVisibleCount = lib.filteredEntries.size
    val totalInstalledCount = lib.allEntries.count { it.isAvailable }
    val hiddenBuiltInCount = lib.allEntries.count { it.origin == ShaderOrigin.BUILT_IN && !it.isAvailable }
    val hasActiveExtraFilters = query.filter != ShaderLibraryFilter() || query.searchQuery.isNotBlank() || query.collection != ShaderLibraryCollection.ALL

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StudioStatusHeader(
            title = "Universal Shader Library",
            subtitle = "$totalInstalledCount installed · Shadertoy & ISF v2 · Offline local engine",
            badgeText = "$totalVisibleCount shown",
            isActive = totalVisibleCount > 0 && (vis.enabled || lib.allEntries.any { it.id == activeShaderId })
        )

        // Primary action & search controls
        SectionSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Upload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Shader")
                }

                Box {
                    OutlinedButton(onClick = { showSortMenu = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(query.sortOrder.label, maxLines = 1)
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        ShaderLibrarySortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = order.label,
                                        fontWeight = if (order == query.sortOrder) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onSelectSortOrder(order)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                OutlinedButton(onClick = { showFiltersPanel = !showFiltersPanel }) {
                    Icon(
                        imageVector = Icons.Outlined.FilterList,
                        contentDescription = "Filters",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = query.searchQuery,
                onValueChange = onUpdateSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search name, author, tag, category, description") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (query.searchQuery.isNotBlank()) {
                        IconButton(onClick = { onUpdateSearchQuery("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Collection tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShaderLibraryCollection.entries.forEach { collection ->
                    FilterChip(
                        selected = query.collection == collection,
                        onClick = { onSelectCollection(collection) },
                        label = { Text(collection.label, maxLines = 1) }
                    )
                }
            }

            AnimatedVisibility(visible = showFiltersPanel) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Format & Origin",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = query.filter.format == ShaderFormat.SHADERTOY_GLSL,
                            onClick = {
                                onUpdateFilter { f ->
                                    f.copy(
                                        format = if (f.format == ShaderFormat.SHADERTOY_GLSL) null
                                        else ShaderFormat.SHADERTOY_GLSL
                                    )
                                }
                            },
                            label = { Text("Shadertoy") }
                        )
                        FilterChip(
                            selected = query.filter.format == ShaderFormat.ISF_GLSL,
                            onClick = {
                                onUpdateFilter { f ->
                                    f.copy(
                                        format = if (f.format == ShaderFormat.ISF_GLSL) null
                                        else ShaderFormat.ISF_GLSL
                                    )
                                }
                            },
                            label = { Text("ISF v2") }
                        )
                        FilterChip(
                            selected = query.filter.origin == ShaderOrigin.BUILT_IN,
                            onClick = {
                                onUpdateFilter { f ->
                                    f.copy(
                                        origin = if (f.origin == ShaderOrigin.BUILT_IN) null
                                        else ShaderOrigin.BUILT_IN
                                    )
                                }
                            },
                            label = { Text("Built-in") }
                        )
                        FilterChip(
                            selected = query.filter.origin == ShaderOrigin.LOCAL_IMPORT,
                            onClick = {
                                onUpdateFilter { f ->
                                    f.copy(
                                        origin = if (f.origin == ShaderOrigin.LOCAL_IMPORT) null
                                        else ShaderOrigin.LOCAL_IMPORT
                                    )
                                }
                            },
                            label = { Text("Imported") }
                        )
                        FilterChip(
                            selected = query.filter.favoritesOnly,
                            onClick = {
                                onUpdateFilter { f -> f.copy(favoritesOnly = !f.favoritesOnly) }
                            },
                            label = { Text("Favorites Only") }
                        )
                        FilterChip(
                            selected = query.filter.includeHiddenBuiltIns,
                            onClick = {
                                onUpdateFilter { f -> f.copy(includeHiddenBuiltIns = !f.includeHiddenBuiltIns) }
                            },
                            label = { Text("Show Hidden Built-ins") }
                        )
                    }

                    Text(
                        text = "Compatibility",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShaderCompatibilityFilter.entries.forEach { compat ->
                            FilterChip(
                                selected = query.filter.compatibility == compat,
                                onClick = {
                                    onUpdateFilter { f -> f.copy(compatibility = compat) }
                                },
                                label = { Text(compat.label) }
                            )
                        }
                    }

                    if (lib.availableCategories.isNotEmpty()) {
                        Text(
                            text = "Categories",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            lib.availableCategories.forEach { cat ->
                                val selected = query.filter.category.equals(cat, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onUpdateFilter { f ->
                                            f.copy(category = if (selected) null else cat)
                                        }
                                    },
                                    label = { Text(cat, maxLines = 1) }
                                )
                            }
                        }
                    }

                    if (lib.availableTags.isNotEmpty()) {
                        Text(
                            text = "Tags",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            lib.availableTags.take(16).forEach { tag ->
                                val selected = query.filter.tag.equals(tag, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onUpdateFilter { f ->
                                            f.copy(tag = if (selected) null else tag)
                                        }
                                    },
                                    label = { Text("#$tag", maxLines = 1) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hiddenBuiltInCount > 0) {
                            TextButton(onClick = onRestoreBuiltIns) {
                                Icon(
                                    imageVector = Icons.Outlined.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Restore Built-ins ($hiddenBuiltInCount)")
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        if (hasActiveExtraFilters) {
                            TextButton(onClick = onResetFilters) {
                                Text("Clear Filters")
                            }
                        }
                    }
                }
            }

            if (!lib.statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = lib.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onClearStatusMessage,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        if (lib.filteredEntries.isEmpty()) {
            SectionSurfaceCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoGraph,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (lib.allEntries.isEmpty()) "No shaders installed" else "No shaders match your filters",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Import local .fs, .glsl, .frag, .txt, or Shadertoy package files, or reset filters.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasActiveExtraFilters) {
                            OutlinedButton(onClick = onResetFilters) {
                                Text("Clear Filters")
                            }
                        }
                        if (hiddenBuiltInCount > 0) {
                            OutlinedButton(onClick = onRestoreBuiltIns) {
                                Text("Restore Built-ins")
                            }
                        }
                        Button(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                            Text("Import Shader")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = lib.filteredEntries,
                    key = { it.id }
                ) { entry ->
                    // Touch thumbnailRevision so visible cards recompose when cached bitmap finishes.
                    val thumbRev = lib.thumbnailRevision
                    val cachedBitmap = remember(entry.id, thumbRev, entry.thumbnailStatus) {
                        getCachedThumbnail(entry)
                    }
                    val thumbFailed = isThumbnailFailed(entry) ||
                        entry.thumbnailStatus == ShaderThumbnailStatus.FAILED

                    LaunchedEffect(entry.id, entry.contentHash, entry.canActivateInVisualizer, entry.isCompatibleForFiltering) {
                        if (cachedBitmap == null &&
                            !thumbFailed &&
                            entry.canActivateInVisualizer &&
                            entry.isCompatibleForFiltering
                        ) {
                            onRequestThumbnail(entry)
                        }
                    }

                    ShaderLibraryCard(
                        entry = entry,
                        isActive = entry.id == activeShaderId,
                        thumbnailBitmap = cachedBitmap,
                        isThumbnailFailed = thumbFailed,
                        onOpenDetails = { onOpenShaderDetails(entry.id) },
                        onActivate = { onActivateShader(entry.id) },
                        onToggleFavorite = { onToggleFavorite(entry.id) },
                        onRequestDelete = if (entry.supportsDeletion) {
                            { pendingDeleteEntry = entry }
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    val targetDelete = pendingDeleteEntry
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text("Delete Imported Shader") },
            text = {
                Text(
                    "Remove '${targetDelete.name}' (${targetDelete.format.shortLabel}) from Auralis? " +
                        "Its local package directory and cached preview will be permanently deleted."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteImportedShader(targetDelete.id)
                        pendingDeleteEntry = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShaderLibraryCard(
    entry: ShaderLibraryEntry,
    isActive: Boolean,
    thumbnailBitmap: android.graphics.Bitmap?,
    isThumbnailFailed: Boolean,
    onOpenDetails: () -> Unit,
    onActivate: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRequestDelete: (() -> Unit)?
) {
    val borderColor = if (isActive) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenDetails),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                ShaderThumbnailBox(
                    entry = entry,
                    bitmap = thumbnailBitmap,
                    isFailed = isThumbnailFailed,
                    modifier = Modifier
                        .width(124.dp)
                        .height(74.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (entry.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = if (entry.isFavorite) "Remove favorite" else "Add favorite",
                                tint = if (entry.isFavorite) Color(0xFFFFCA28) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Text(
                        text = "By ${entry.author} · ${entry.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FormatPill(
                            text = entry.format.shortLabel,
                            isWarning = false,
                            isError = false
                        )
                        FormatPill(
                            text = entry.origin.displayName,
                            isWarning = false,
                            isError = false
                        )
                        if (isActive) {
                            FormatPill(
                                text = "Active",
                                isWarning = false,
                                isError = false
                            )
                        }
                        if (!entry.isAvailable && entry.origin == ShaderOrigin.BUILT_IN) {
                            FormatPill(
                                text = "Hidden",
                                isWarning = true,
                                isError = false
                            )
                        }
                        when {
                            entry.isSourceMissing -> FormatPill(
                                text = "Missing File",
                                isWarning = false,
                                isError = true
                            )
                            entry.isCorrupted -> FormatPill(
                                text = "Corrupted",
                                isWarning = false,
                                isError = true
                            )
                            entry.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED -> FormatPill(
                                text = "Unsupported",
                                isWarning = false,
                                isError = true
                            )
                            entry.compatibilityStatus == IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS -> FormatPill(
                                text = "Warnings",
                                isWarning = true,
                                isError = false
                            )
                            else -> Unit
                        }
                    }
                }
            }

            if (entry.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = entry.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val metaSummary = buildString {
                        append("${entry.passCount}p")
                        if (entry.usesFeedback) append(" · FB")
                        if (entry.isAudioReactive) append(" · Audio")
                        if (entry.tags.isNotEmpty()) {
                            append(" · ")
                            append(entry.tags.take(2).joinToString(" ") { "#$it" })
                        }
                    }
                    Text(
                        text = metaSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onRequestDelete != null) {
                        IconButton(
                            onClick = onRequestDelete,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete imported shader",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenDetails,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "Shader details",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onActivate,
                        enabled = entry.canActivateInVisualizer,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (entry.canActivateInVisualizer) "Use" else "Unavailable")
                    }
                }
            }
        }
    }
}

@Composable
fun ShaderThumbnailBox(
    entry: ShaderLibraryEntry,
    bitmap: android.graphics.Bitmap?,
    isFailed: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = remember(entry.id) { deterministicThumbnailGradient(entry.id, entry.format) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(palette)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "${entry.name} preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val icon = when {
                entry.isSourceMissing || entry.isCorrupted -> Icons.Outlined.ErrorOutline
                entry.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED || isFailed -> Icons.Outlined.WarningAmber
                !entry.isAvailable -> Icons.Outlined.VisibilityOff
                else -> Icons.Outlined.AutoGraph
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(22.dp)
                )
                val statusLabel = when {
                    entry.isSourceMissing -> "Missing"
                    entry.isCorrupted -> "Corrupted"
                    entry.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED -> "Unsupported"
                    isFailed -> "No preview"
                    else -> entry.format.shortLabel
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1
                )
            }
        }
    }
}

private fun deterministicThumbnailGradient(id: String, format: ShaderFormat): List<Color> {
    val hash = abs(id.hashCode())
    return if (format == ShaderFormat.ISF_GLSL) {
        when (hash % 3) {
            0 -> listOf(Color(0xFF14284B), Color(0xFF0E6BA8))
            1 -> listOf(Color(0xFF1B3A4B), Color(0xFF065A60))
            else -> listOf(Color(0xFF2B193D), Color(0xFF484D6D))
        }
    } else {
        when (hash % 3) {
            0 -> listOf(Color(0xFF1A1E3A), Color(0xFF3E2F84))
            1 -> listOf(Color(0xFF2A142D), Color(0xFF7B2869))
            else -> listOf(Color(0xFF102A36), Color(0xFF1B6B7A))
        }
    }
}
