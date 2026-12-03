package com.auralis.audio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderLibraryEntry
import com.auralis.audio.domain.model.ShaderOrigin
import com.auralis.audio.domain.model.ShaderThumbnailStatus
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.viewmodel.AuralisUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShaderDetailsScreen(
    shaderId: String,
    uiState: AuralisUiState,
    onOpenInVisualizer: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddTag: (String, String) -> Unit,
    onRemoveTag: (String, String) -> Unit,
    onSetCategory: (String, String?) -> Unit,
    onSetBuiltInAvailable: (String, Boolean) -> Unit,
    onDeleteImportedShader: (String) -> Unit,
    onRequestThumbnail: (ShaderLibraryEntry, Boolean) -> Unit,
    getCachedThumbnail: (ShaderLibraryEntry) -> android.graphics.Bitmap?,
    isThumbnailFailed: (ShaderLibraryEntry) -> Boolean,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lib = uiState.shaderLibrary
    val entry = lib.allEntries.firstOrNull { it.id == shaderId }

    if (entry == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SectionSurfaceCard {
                Text(
                    text = "Shader Not Found",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "This shader may have been deleted from the local library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onNavigateBack) {
                    Text("Back to Library")
                }
            }
        }
        return
    }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var tagInput by remember { mutableStateOf("") }
    var categoryInput by remember(entry.id, entry.userCategory) {
        mutableStateOf(entry.userCategory ?: entry.defaultCategory)
    }

    val cachedBitmap = remember(entry.id, lib.thumbnailRevision, entry.thumbnailStatus) {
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
            onRequestThumbnail(entry, false)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Preview & Header Card
        SectionSurfaceCard {
            ShaderThumbnailBox(
                entry = entry,
                bitmap = cachedBitmap,
                isFailed = thumbFailed,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "By ${entry.author} · v${entry.version}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onToggleFavorite(entry.id) }) {
                    Icon(
                        imageVector = if (entry.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (entry.isFavorite) "Remove favorite" else "Add favorite",
                        tint = if (entry.isFavorite) Color(0xFFFFCA28) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FormatPill(text = entry.format.displayName, isWarning = false, isError = false)
                FormatPill(text = entry.origin.displayName, isWarning = false, isError = false)
                FormatPill(text = entry.category, isWarning = false, isError = false)
                FormatPill(
                    text = entry.compatibilityStatus.displayName,
                    isWarning = entry.compatibilityStatus == IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS,
                    isError = entry.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED
                )
                if (entry.isSourceMissing) {
                    FormatPill(text = "Missing Source", isWarning = false, isError = true)
                }
                if (entry.isCorrupted) {
                    FormatPill(text = "Corrupted File", isWarning = false, isError = true)
                }
            }

            if (entry.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = entry.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onOpenInVisualizer(entry.id) },
                    enabled = entry.canActivateInVisualizer,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (entry.canActivateInVisualizer) "Open in Visualizer" else "Shader Unavailable")
                }

                OutlinedButton(
                    onClick = { onRequestThumbnail(entry, true) },
                    enabled = entry.canActivateInVisualizer && entry.isCompatibleForFiltering
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh preview",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Metadata, License & Storage Card
        SectionSurfaceCard {
            Text(
                text = "Metadata, Attribution & Storage",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            DetailRow("Format", entry.format.displayName)
            DetailRow("Origin", entry.origin.displayName)
            DetailRow("License", entry.license)
            DetailRow("Passes", "${entry.passCount}${if (entry.usesFeedback) " (Persistent / Ping-Pong Feedback)" else ""}")
            DetailRow("Audio Reactive", if (entry.isAudioReactive) "Yes" else "No")
            if (entry.format == ShaderFormat.ISF_GLSL) {
                DetailRow("ISF Inputs", "${entry.inputCount} declared")
            }
            DetailRow("Created", formatEpoch(entry.createdAtEpochMs))
            DetailRow("Last Used", formatEpoch(entry.lastUsedAtEpochMs))
            if (entry.contentHash.isNotBlank()) {
                DetailRow("SHA-256", entry.contentHash.take(16))
            }
            if (!entry.sourceFilePath.isNullOrBlank()) {
                DetailRow("Local Source", entry.sourceFilePath)
            }

            val isfDoc = entry.definition.resolvedIsfDocument()
            if (isfDoc != null && isfDoc.metadata.inputs.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                )
                Text(
                    text = "ISF Input Parameters (${isfDoc.metadata.inputs.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                isfDoc.metadata.inputs.forEach { input ->
                    Text(
                        text = "• ${input.label} (${input.name}) — ${input.type.specName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (entry.dependencyRefs.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                )
                Text(
                    text = "Declared Asset Dependencies (${entry.dependencyRefs.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                entry.dependencyRefs.forEach { dep ->
                    val isMissing = entry.missingDependencies.any { it.equals(dep, ignoreCase = true) }
                    Text(
                        text = if (isMissing) "• $dep (MISSING)" else "• $dep (Present)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Compatibility & Diagnostics Card
        SectionSurfaceCard {
            Text(
                text = "Compatibility & Diagnostics",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Status: ${entry.compatibilityStatus.displayName}",
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    entry.isSourceMissing || entry.isCorrupted ||
                        entry.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED ->
                        MaterialTheme.colorScheme.error
                    entry.compatibilityStatus == IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS ->
                        Color(0xFFFFCC80)
                    else -> MaterialTheme.colorScheme.primary
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (entry.diagnostics.isEmpty()) {
                Text(
                    text = "No shader warnings or GLES 3.00 compatibility errors detected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        entry.diagnostics.forEach { diag ->
                            val lineStr = diag.lineNumber?.let { "L$it: " }.orEmpty()
                            val passStr = diag.passKind?.let { "${it.displayName} · " }.orEmpty()
                            Text(
                                text = "• [$passStr${diag.stage}] $lineStr${diag.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (diag.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Organization: Category & Tags Card
        SectionSurfaceCard {
            Text(
                text = "Organization, Category & Tags",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = categoryInput,
                    onValueChange = { categoryInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Category") }
                )
                OutlinedButton(
                    onClick = { onSetCategory(entry.id, categoryInput.trim().ifBlank { null }) }
                ) {
                    Text("Save")
                }
                if (!entry.userCategory.isNullOrBlank()) {
                    TextButton(onClick = { onSetCategory(entry.id, null) }) {
                        Text("Reset")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Tags",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (entry.tags.isEmpty()) {
                Text(
                    text = "No tags yet. Add custom tags for quick search and filtering.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    entry.tags.forEach { tag ->
                        val isUserTag = entry.userTags.any { it.equals(tag, ignoreCase = true) }
                        InputChip(
                            selected = isUserTag,
                            onClick = {
                                if (isUserTag) {
                                    onRemoveTag(entry.id, tag)
                                }
                            },
                            label = { Text("#$tag") },
                            trailingIcon = if (isUserTag) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove tag $tag",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { tagInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Add tag (e.g. ambient, bass)") }
                )
                OutlinedButton(
                    onClick = {
                        val trimmed = tagInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddTag(entry.id, trimmed)
                            tagInput = ""
                        }
                    },
                    enabled = tagInput.isNotBlank()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        // Lifecycle / Deletion Card
        SectionSurfaceCard {
            Text(
                text = "Library Management",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (entry.supportsDeletion) {
                Text(
                    text = "Imported shaders can be deleted permanently along with their local package folder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Delete Imported Shader",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                Text(
                    text = "Built-in shaders are protected and cannot be deleted. You can hide them from the library and restore them anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onSetBuiltInAvailable(entry.id, !entry.isAvailable) }
                ) {
                    Icon(
                        imageVector = if (entry.isAvailable) Icons.Outlined.VisibilityOff else Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (entry.isAvailable) "Hide Built-in Shader" else "Restore Built-in Shader")
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Imported Shader") },
            text = {
                Text(
                    "Remove '${entry.name}' (${entry.format.shortLabel}) from your local library? " +
                        "This deletes its stored shader package on disk."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteImportedShader(entry.id)
                        onNavigateBack()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(116.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatEpoch(epochMs: Long): String {
    if (epochMs <= 0L) return "Never"
    val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return formatter.format(Date(epochMs))
}
