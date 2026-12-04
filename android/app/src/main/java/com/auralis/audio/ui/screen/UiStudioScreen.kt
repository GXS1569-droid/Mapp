package com.auralis.audio.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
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
import com.auralis.audio.domain.model.PlayerHeroConfig
import com.auralis.audio.domain.model.PreampPlacement
import com.auralis.audio.domain.model.ScreenComponentSlot
import com.auralis.audio.domain.model.ScreenLayoutConfig
import com.auralis.audio.domain.model.UiBackgroundMode
import com.auralis.audio.domain.model.UiButtonStyle
import com.auralis.audio.domain.model.UiColorsConfig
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
import com.auralis.audio.ui.components.PowerampSegmentedTabs
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.AuralisBackdropLayer
import com.auralis.audio.ui.navigation.AuralisDestination
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlin.math.roundToInt

private enum class StudioWorkspaceTab(val label: String) {
    DESIGN_PROFILES("Design"),
    LAYOUT("Layout"),
    STYLE("Style"),
    NAVIGATION("Nav")
}

private enum class UiColorRole(val label: String) {
    ACCENT("Primary Accent"),
    SECONDARY("Secondary Accent"),
    BACKGROUND("Background"),
    SURFACE("Surface"),
    SURFACE_VARIANT("Surface Variant"),
    PRIMARY_TEXT("Primary Text"),
    SECONDARY_TEXT("Secondary Text"),
    BUTTON_CONTAINER("Button Fill"),
    BUTTON_CONTENT("Button Text"),
    ACTIVE_STATE("Active State"),
    INACTIVE_STATE("Inactive State"),
    BORDER("Border Line"),
    GRADIENT_START("Gradient Top"),
    GRADIENT_END("Gradient Bottom");

    fun read(colors: UiColorsConfig): Long = when (this) {
        ACCENT -> colors.accentArgb
        SECONDARY -> colors.secondaryAccentArgb
        BACKGROUND -> colors.backgroundArgb
        SURFACE -> colors.surfaceArgb
        SURFACE_VARIANT -> colors.surfaceVariantArgb
        PRIMARY_TEXT -> colors.primaryTextArgb
        SECONDARY_TEXT -> colors.secondaryTextArgb
        BUTTON_CONTAINER -> colors.buttonContainerArgb
        BUTTON_CONTENT -> colors.buttonContentArgb
        ACTIVE_STATE -> colors.activeStateArgb
        INACTIVE_STATE -> colors.inactiveStateArgb
        BORDER -> colors.borderArgb
        GRADIENT_START -> colors.gradientStartArgb
        GRADIENT_END -> colors.gradientEndArgb
    }

    fun write(colors: UiColorsConfig, newArgb: Long): UiColorsConfig {
        val safe = UiColorsConfig.ensureOpaqueRgb(newArgb)
        return when (this) {
            ACCENT -> colors.copy(customColorsEnabled = true, accentArgb = safe)
            SECONDARY -> colors.copy(customColorsEnabled = true, secondaryAccentArgb = safe)
            BACKGROUND -> colors.copy(customColorsEnabled = true, backgroundArgb = safe)
            SURFACE -> colors.copy(customColorsEnabled = true, surfaceArgb = safe)
            SURFACE_VARIANT -> colors.copy(customColorsEnabled = true, surfaceVariantArgb = safe)
            PRIMARY_TEXT -> colors.copy(customColorsEnabled = true, primaryTextArgb = safe)
            SECONDARY_TEXT -> colors.copy(customColorsEnabled = true, secondaryTextArgb = safe)
            BUTTON_CONTAINER -> colors.copy(customColorsEnabled = true, buttonContainerArgb = safe)
            BUTTON_CONTENT -> colors.copy(customColorsEnabled = true, buttonContentArgb = safe)
            ACTIVE_STATE -> colors.copy(customColorsEnabled = true, activeStateArgb = safe)
            INACTIVE_STATE -> colors.copy(customColorsEnabled = true, inactiveStateArgb = safe)
            BORDER -> colors.copy(customColorsEnabled = true, borderArgb = safe)
            GRADIENT_START -> colors.copy(customColorsEnabled = true, gradientStartArgb = safe)
            GRADIENT_END -> colors.copy(customColorsEnabled = true, gradientEndArgb = safe)
        }
    }
}

private val STUDIO_QUICK_SWATCHES: List<Long> = listOf(
    0xFF7AD7FFL,
    0xFF2BFF7CL,
    0xFF00F0FFL,
    0xFF8B7CFFL,
    0xFFFF5E8EL,
    0xFFFFB347L,
    0xFFE53935L,
    0xFFF4F6FAL,
    0xFF121A26L,
    0xFF070B12L
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UiStudioScreen(
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    artworkManager: AlbumArtworkManager,
    onExitStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val studio = uiState.studioState
    val draft = studio.draftConfig

    var activeTabIdx by rememberSaveable { mutableIntStateOf(0) }
    val activeTab = StudioWorkspaceTab.entries[activeTabIdx.coerceIn(0, StudioWorkspaceTab.entries.lastIndex)]

    var showDiscardExitDialog by remember { mutableStateOf(false) }
    var showSaveAsDialog by remember { mutableStateOf(false) }
    var saveAsName by remember { mutableStateOf("") }
    var showCreateProfileDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var renameTargetProfile by remember { mutableStateOf<UiProfile?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTargetProfile by remember { mutableStateOf<UiProfile?>(null) }
    var exportedJsonText by remember { mutableStateOf<String?>(null) }
    var showImportJsonDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }
    var editTabLabelTarget by remember { mutableStateOf<NavTabId?>(null) }
    var editTabLabelText by remember { mutableStateOf("") }

    BackHandler(enabled = studio.hasUnsavedChanges) {
        showDiscardExitDialog = true
    }

    val backgroundImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.updateStudioDraft { cfg ->
                cfg.copy(
                    background = cfg.background.copy(
                        mode = UiBackgroundMode.CUSTOM_IMAGE,
                        customImageUri = uri.toString()
                    )
                )
            }
        }
    }

    val jsonFileImporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                viewModel.importUiProfileJson(content)
            }
        }
    }

    val jsonFileExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = exportedJsonText
        if (uri != null && !payload.isNullOrBlank()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
            }
        }
    }

    val activeProfile = uiState.uiProfiles.firstOrNull { it.id == uiState.activeUiProfileId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Sticky Studio Draft Toolbar
        PowerampHardwarePanel(contentPadding = 12.dp, highlighted = studio.hasUnsavedChanges) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeProfile?.name ?: "Custom Profile",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        PowerampMetricBadge(
                            text = if (studio.hasUnsavedChanges) "UNSAVED" else draft.designSystem.displayName.uppercase(),
                            highlighted = studio.hasUnsavedChanges
                        )
                    }
                    Text(
                        text = "${draft.designSystem.displayName} · ${studio.selectedScreen.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = viewModel::undoStudioDraft, enabled = studio.canUndo) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = viewModel::redoStudioDraft, enabled = studio.canRedo) {
                        Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Test Preview Across App", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Applies draft visually across all screens until applied or discarded",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = studio.livePreviewAcrossApp,
                    onCheckedChange = viewModel::setStudioLivePreviewAcrossApp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { viewModel.applyStudioDraft() },
                    enabled = studio.hasUnsavedChanges || studio.livePreviewAcrossApp
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Apply")
                }
                OutlinedButton(
                    onClick = {
                        saveAsName = "${draft.designSystem.displayName} Custom"
                        showSaveAsDialog = true
                    }
                ) {
                    Icon(Icons.Outlined.SaveAs, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save As")
                }
                OutlinedButton(onClick = viewModel::restoreStudioDefaultsForCurrentSystem) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Defaults")
                }
                TextButton(
                    onClick = {
                        if (studio.hasUnsavedChanges) {
                            showDiscardExitDialog = true
                        } else {
                            viewModel.discardStudioDraft()
                            onExitStudio()
                        }
                    }
                ) {
                    Text(if (studio.hasUnsavedChanges) "Cancel" else "Close")
                }
            }

            val notice = studio.errorMessage ?: studio.statusMessage
            if (!notice.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (studio.errorMessage != null) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (studio.errorMessage != null) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (studio.errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = viewModel::clearStudioStatus, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }

        // 2. Live Pure-Compose Preview Stage (never spawns a second GLSurfaceView)
        UiStudioLiveScreenPreviewCard(
            draft = draft,
            selectedScreen = studio.selectedScreen,
            uiState = uiState,
            artworkManager = artworkManager,
            onSelectScreen = viewModel::selectStudioScreen
        )

        // 3. Studio Workspace Category Tabs
        PowerampSegmentedTabs(
            items = StudioWorkspaceTab.entries,
            selectedItem = activeTab,
            labelFor = { it.label },
            onSelect = { activeTabIdx = StudioWorkspaceTab.entries.indexOf(it) }
        )

        // 4. Tab Content
        when (activeTab) {
            StudioWorkspaceTab.DESIGN_PROFILES -> {
                StudioDesignAndProfilesTab(
                    uiState = uiState,
                    draft = draft,
                    onSelectDesignSystem = { sys -> viewModel.switchDesignSystem(sys, loadIntoDraftIfEditing = true) },
                    onSelectProfile = viewModel::selectUiProfile,
                    onDuplicateProfile = viewModel::duplicateUiProfile,
                    onRequestRename = { profile ->
                        renameTargetProfile = profile
                        renameText = profile.name
                    },
                    onRequestDelete = { profile -> deleteTargetProfile = profile },
                    onRequestExport = { profile ->
                        viewModel.exportUiProfileJson(profile.id) { json ->
                            exportedJsonText = json
                        }
                    },
                    onOpenCreateProfile = {
                        newProfileName = "My ${draft.designSystem.displayName}"
                        showCreateProfileDialog = true
                    },
                    onOpenImportJson = {
                        importJsonInput = ""
                        showImportJsonDialog = true
                    },
                    onLaunchImportFile = {
                        jsonFileImporter.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )
            }

            StudioWorkspaceTab.LAYOUT -> {
                StudioLayoutEditorTab(
                    draft = draft,
                    selectedScreen = studio.selectedScreen,
                    onSelectScreen = viewModel::selectStudioScreen,
                    onUpdateDraft = viewModel::updateStudioDraft
                )
            }

            StudioWorkspaceTab.STYLE -> {
                StudioStyleEditorTab(
                    draft = draft,
                    onUpdateDraft = viewModel::updateStudioDraft,
                    onPickBackgroundImage = {
                        backgroundImagePicker.launch(arrayOf("image/*"))
                    }
                )
            }

            StudioWorkspaceTab.NAVIGATION -> {
                StudioNavigationEditorTab(
                    draft = draft,
                    onUpdateDraft = viewModel::updateStudioDraft,
                    onEditTabLabel = { tabId ->
                        editTabLabelTarget = tabId
                        editTabLabelText = draft.navigation.labelFor(tabId)
                    }
                )
            }
        }
    }

    // Dialogs
    if (showDiscardExitDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardExitDialog = false },
            title = { Text("Unsaved Studio Changes") },
            text = { Text("Apply your UI changes before leaving, or discard the draft?") },
            confirmButton = {
                Button(onClick = {
                    viewModel.applyStudioDraft()
                    showDiscardExitDialog = false
                    onExitStudio()
                }) {
                    Text("Apply & Exit")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        showDiscardExitDialog = false
                        viewModel.discardStudioDraft()
                        onExitStudio()
                    }) {
                        Text("Discard", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { showDiscardExitDialog = false }) {
                        Text("Stay")
                    }
                }
            }
        )
    }

    if (showSaveAsDialog) {
        AlertDialog(
            onDismissRequest = { showSaveAsDialog = false },
            title = { Text("Save Draft As Profile") },
            text = {
                OutlinedTextField(
                    value = saveAsName,
                    onValueChange = { saveAsName = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveStudioDraftAsNewProfile(saveAsName.ifBlank { "Custom Profile" })
                        showSaveAsDialog = false
                    }
                ) {
                    Text("Save Profile")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveAsDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateProfileDialog) {
        AlertDialog(
            onDismissRequest = { showCreateProfileDialog = false },
            title = { Text("Create New UI Profile") },
            text = {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createUiProfile(newProfileName.ifBlank { "New UI Profile" })
                        showCreateProfileDialog = false
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateProfileDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTargetProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTargetProfile = null },
            title = { Text("Rename Profile") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank()) {
                            viewModel.renameUiProfile(target.id, renameText)
                        }
                        renameTargetProfile = null
                    }
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetProfile = null }) { Text("Cancel") }
            }
        )
    }

    deleteTargetProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTargetProfile = null },
            title = { Text("Delete UI Profile?") },
            text = { Text("Remove \"${target.name}\"? Built-in design systems cannot be deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteUiProfile(target.id)
                        deleteTargetProfile = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargetProfile = null }) { Text("Cancel") }
            }
        )
    }

    exportedJsonText?.let { json ->
        AlertDialog(
            onDismissRequest = { exportedJsonText = null },
            title = { Text("Exported UI Profile JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Copy to clipboard or save as a .json file to share or back up.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = json,
                        onValueChange = {},
                        readOnly = true,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cb?.setPrimaryClip(ClipData.newPlainText("Auralis UI Profile", json))
                    }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy")
                    }
                    Button(onClick = {
                        jsonFileExporter.launch("auralis-ui-profile.json")
                    }) {
                        Text("Save .json")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { exportedJsonText = null }) { Text("Close") }
            }
        )
    }

    if (showImportJsonDialog) {
        AlertDialog(
            onDismissRequest = { showImportJsonDialog = false },
            title = { Text("Import UI Profile JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = importJsonInput,
                        onValueChange = { importJsonInput = it },
                        label = { Text("Paste exported JSON") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            showImportJsonDialog = false
                            jsonFileImporter.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                    ) {
                        Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Choose .json File Instead")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importUiProfileJson(importJsonInput)
                        showImportJsonDialog = false
                    },
                    enabled = importJsonInput.isNotBlank()
                ) {
                    Text("Import & Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportJsonDialog = false }) { Text("Cancel") }
            }
        )
    }

    editTabLabelTarget?.let { tabId ->
        AlertDialog(
            onDismissRequest = { editTabLabelTarget = null },
            title = { Text("Rename '${tabId.defaultLabel}' Tab") },
            text = {
                OutlinedTextField(
                    value = editTabLabelText,
                    onValueChange = { editTabLabelText = it.take(18) },
                    label = { Text("Custom Label (max 18 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = editTabLabelText.trim()
                    viewModel.updateStudioDraft { cfg ->
                        val updated = cfg.navigation.customTabLabels.toMutableMap()
                        if (trimmed.isEmpty() || trimmed == tabId.defaultLabel) {
                            updated.remove(tabId)
                        } else {
                            updated[tabId] = trimmed
                        }
                        cfg.copy(navigation = cfg.navigation.copy(customTabLabels = updated))
                    }
                    editTabLabelTarget = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        viewModel.updateStudioDraft { cfg ->
                            val updated = cfg.navigation.customTabLabels.toMutableMap()
                            updated.remove(tabId)
                            cfg.copy(navigation = cfg.navigation.copy(customTabLabels = updated))
                        }
                        editTabLabelTarget = null
                    }) {
                        Text("Reset")
                    }
                    TextButton(onClick = { editTabLabelTarget = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun UiStudioLiveScreenPreviewCard(
    draft: UiConfig,
    selectedScreen: CustomizableScreenId,
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    onSelectScreen: (CustomizableScreenId) -> Unit
) {
    val activeTrack = uiState.playback.currentTrack
    val resolvedArt = if (activeTrack != null) {
        rememberTrackArtwork(
            track = activeTrack,
            artworkManager = artworkManager,
            artworkRevision = uiState.library.artworkRevision,
            maxDimensionPx = 220
        )
    } else {
        null
    }
    val artBitmap = remember(resolvedArt?.bitmap) {
        resolvedArt?.bitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    val accent = Color(draft.colors.accentArgb)
    val secondary = Color(draft.colors.secondaryAccentArgb)
    val bg = Color(draft.colors.backgroundArgb)
    val surface = Color(draft.colors.surfaceArgb).copy(alpha = draft.colors.surfaceAlpha)
    val surfaceVar = Color(draft.colors.surfaceVariantArgb).copy(alpha = draft.colors.surfaceAlpha)
    val textPrimary = Color(draft.colors.primaryTextArgb)
    val textSecondary = Color(draft.colors.secondaryTextArgb)
    val border = Color(draft.colors.borderArgb)
    val cardCorner = (draft.componentStyle.cornerRadiusDp * 0.72f).coerceIn(2f, 20f).dp
    val fontFamily = when (draft.typography.fontFamily) {
        UiFontFamilyOption.DEFAULT -> FontFamily.Default
        UiFontFamilyOption.SANS_SERIF, UiFontFamilyOption.ROUNDED -> FontFamily.SansSerif
        UiFontFamilyOption.SERIF -> FontFamily.Serif
        UiFontFamilyOption.MONOSPACE -> FontFamily.Monospace
    }

    PowerampHardwarePanel(contentPadding = 10.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LIVE PREVIEW · ${selectedScreen.displayName.uppercase()}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            PowerampMetricBadge(text = draft.designSystem.displayName, highlighted = true)
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Quick 12-screen selector strip right above the preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CustomizableScreenId.entries.forEach { screen ->
                FilterChip(
                    selected = screen == selectedScreen,
                    onClick = { onSelectScreen(screen) },
                    label = { Text(screen.displayName, maxLines = 1) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Miniature pure-Compose preview stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(232.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(14.dp))
        ) {
            AuralisBackdropLayer(
                uiConfig = draft,
                albumArtBitmap = artBitmap,
                isPlaying = uiState.playback.isPlaying,
                spectrumEnergy = 0.48f,
                modifier = Modifier.fillMaxSize()
            )

            val layout = draft.layoutFor(selectedScreen)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Top Nav preview if TOP
                if (draft.navigation.navBarPosition == UiNavBarPosition.TOP &&
                    draft.layoutFor(CustomizableScreenId.BOTTOM_NAVIGATION).isVisible(UiComponentId.NAV_TAB_BAR)
                ) {
                    MiniPreviewNavBar(draft, accent, surfaceVar, textSecondary, border)
                }

                // Miniature screen content reflecting live layout & style
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedScreen) {
                        CustomizableScreenId.NOW_PLAYING -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                layout.slots.filter { it.visible }.take(6).forEach { slot ->
                                    when (slot.componentId) {
                                        UiComponentId.PLAYER_HERO_STAGE -> {
                                            val heroH = when (draft.playerHero.sizePreset) {
                                                HeroSizePreset.COMPACT -> 66.dp
                                                HeroSizePreset.STANDARD -> 84.dp
                                                HeroSizePreset.LARGE -> 96.dp
                                                HeroSizePreset.WIDE -> 74.dp
                                            }
                                            val heroW = if (draft.playerHero.sizePreset == HeroSizePreset.WIDE) 1.0f else 0.52f
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(heroW)
                                                    .height(heroH)
                                                    .clip(RoundedCornerShape((draft.playerHero.cornerRadiusDp * 0.6f).dp))
                                                    .background(
                                                        Brush.linearGradient(listOf(accent.copy(alpha = 0.28f), secondary.copy(alpha = 0.24f)))
                                                    )
                                                    .border(
                                                        width = if (draft.playerHero.showBorder) 1.dp else 0.dp,
                                                        color = if (draft.playerHero.showBorder) accent.copy(alpha = 0.65f) else Color.Transparent,
                                                        shape = RoundedCornerShape((draft.playerHero.cornerRadiusDp * 0.6f).dp)
                                                    )
                                                    .padding(6.dp)
                                            ) {
                                                if (artBitmap != null && draft.playerHero.presentationMode != HeroPresentationMode.ALWAYS_VISUALIZER) {
                                                    Image(
                                                        bitmap = artBitmap,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                                                    )
                                                }
                                                if (draft.playerHero.presentationMode == HeroPresentationMode.FOLLOW_SWITCH) {
                                                    Text(
                                                        text = "ART | VIS",
                                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                        fontFamily = fontFamily,
                                                        color = textPrimary,
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(bg.copy(alpha = 0.72f))
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                                if (draft.playerHero.showOverlayHint) {
                                                    Text(
                                                        text = "Aurora Flow · Tap",
                                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                        color = Color.White,
                                                        modifier = Modifier.align(Alignment.BottomStart)
                                                    )
                                                }
                                            }
                                        }
                                        UiComponentId.PLAYER_TRACK_INFO -> {
                                            Text(
                                                text = activeTrack?.title ?: "Auralis Reference Track",
                                                color = textPrimary,
                                                fontFamily = fontFamily,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1
                                            )
                                        }
                                        UiComponentId.PLAYER_AUDIO_BADGES -> {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                MiniPreviewChip("FLAC 24/96", accent, surface)
                                                MiniPreviewChip("EQ ON", secondary, surface)
                                            }
                                        }
                                        UiComponentId.PLAYER_SPECTRUM_STRIP -> {
                                            Canvas(modifier = Modifier.fillMaxWidth().height(12.dp)) {
                                                val bars = 18
                                                val bw = size.width / (bars * 1.4f)
                                                for (i in 0 until bars) {
                                                    val h = size.height * (0.25f + 0.65f * ((i * 37 % 10) / 10f))
                                                    drawRoundRect(
                                                        color = accent.copy(alpha = 0.8f),
                                                        topLeft = Offset(i * bw * 1.4f, size.height - h),
                                                        size = Size(bw, h),
                                                        cornerRadius = CornerRadius(2f, 2f)
                                                    )
                                                }
                                            }
                                        }
                                        UiComponentId.PLAYER_SEEKBAR -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(border)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.58f)
                                                        .height(4.dp)
                                                        .background(accent)
                                                )
                                            }
                                        }
                                        UiComponentId.PLAYER_TRANSPORT_CONTROLS -> {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(Modifier.size(16.dp).clip(CircleShape).background(surfaceVar))
                                                Box(
                                                    Modifier
                                                        .size(26.dp)
                                                        .clip(RoundedCornerShape(if (draft.componentStyle.buttonStyle == UiButtonStyle.PILL) 13.dp else cardCorner))
                                                        .background(Color(draft.colors.buttonContainerArgb))
                                                )
                                                Box(Modifier.size(16.dp).clip(CircleShape).background(surfaceVar))
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                        }

                        CustomizableScreenId.GRAPHIC_EQ,
                        CustomizableScreenId.PARAMETRIC_EQ,
                        CustomizableScreenId.TONE,
                        CustomizableScreenId.EFFECTS -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MiniPreviewPanel(surface, border, cardCorner) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${selectedScreen.displayName} Rack", color = textPrimary, fontFamily = fontFamily, style = MaterialTheme.typography.labelLarge)
                                        Text("Preamp: ${draft.componentStyle.preampPlacement.displayName}", color = accent, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (draft.componentStyle.preampPlacement == PreampPlacement.LEFT) {
                                        Box(
                                            modifier = Modifier
                                                .width(18.dp)
                                                .height(92.dp)
                                                .clip(RoundedCornerShape(cardCorner))
                                                .background(secondary.copy(alpha = 0.25f))
                                                .border(1.dp, secondary, RoundedCornerShape(cardCorner))
                                        )
                                    }
                                    MiniPreviewPanel(surface, border, cardCorner, modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().height(84.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.Bottom
                                        ) {
                                            listOf(0.45f, 0.72f, 0.56f, 0.35f, 0.68f, 0.82f, 0.60f).forEach { lvl ->
                                                Box(
                                                    modifier = Modifier
                                                        .width(10.dp)
                                                        .height((72 * lvl).dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(accent.copy(alpha = 0.85f))
                                                )
                                            }
                                        }
                                    }
                                    if (draft.componentStyle.preampPlacement == PreampPlacement.RIGHT) {
                                        Box(
                                            modifier = Modifier
                                                .width(18.dp)
                                                .height(92.dp)
                                                .clip(RoundedCornerShape(cardCorner))
                                                .background(secondary.copy(alpha = 0.25f))
                                                .border(1.dp, secondary, RoundedCornerShape(cardCorner))
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                layout.slots.filter { it.visible }.take(4).forEachIndexed { idx, slot ->
                                    MiniPreviewPanel(
                                        surface = if (idx == 0) surfaceVar else surface,
                                        border = border,
                                        corner = cardCorner
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = slot.componentId.displayName,
                                                color = textPrimary,
                                                fontFamily = fontFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = slot.sizePreset.displayName,
                                                color = accent,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom / Floating Nav preview
                if (draft.navigation.navBarPosition != UiNavBarPosition.TOP &&
                    draft.layoutFor(CustomizableScreenId.BOTTOM_NAVIGATION).isVisible(UiComponentId.NAV_TAB_BAR)
                ) {
                    MiniPreviewNavBar(draft, accent, surfaceVar, textSecondary, border)
                }
            }
        }
    }
}

@Composable
private fun MiniPreviewPanel(
    surface: Color,
    border: Color,
    corner: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(corner),
        color = surface,
        border = BorderStroke(1.dp, border)
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            content()
        }
    }
}

@Composable
private fun MiniPreviewChip(text: String, accent: Color, surface: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Text(
            text = text,
            color = accent,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun MiniPreviewNavBar(
    draft: UiConfig,
    accent: Color,
    surfaceVar: Color,
    textSecondary: Color,
    border: Color
) {
    val tabs = draft.navigation.visibleBottomTabs()
    val corner = if (draft.navigation.navBarPosition == UiNavBarPosition.FLOATING ||
        draft.navigation.navBarStyle == UiNavBarStyle.LIQUID_CAPSULE
    ) 18.dp else 8.dp
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(corner),
        color = surfaceVar,
        border = BorderStroke(1.dp, if (draft.navigation.navBarStyle == UiNavBarStyle.NEON_EDGE) accent else border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tabs.forEachIndexed { i, tabId ->
                Text(
                    text = draft.navigation.labelFor(tabId),
                    color = if (i == 1) accent else textSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (i == 1) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioDesignAndProfilesTab(
    uiState: AuralisUiState,
    draft: UiConfig,
    onSelectDesignSystem: (UiDesignSystem) -> Unit,
    onSelectProfile: (String) -> Unit,
    onDuplicateProfile: (String) -> Unit,
    onRequestRename: (UiProfile) -> Unit,
    onRequestDelete: (UiProfile) -> Unit,
    onRequestExport: (UiProfile) -> Unit,
    onOpenCreateProfile: () -> Unit,
    onOpenImportJson: () -> Unit,
    onLaunchImportFile: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("4 BUILT-IN DESIGN SYSTEMS", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Each system transforms panel material, geometry, typography, navigation style, and motion behavior.",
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
                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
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
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(preset.colors.backgroundArgb))
                                    .border(1.dp, Color(preset.colors.accentArgb), RoundedCornerShape(8.dp))
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(preset.colors.accentArgb)))
                                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(preset.colors.secondaryAccentArgb)))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(sys.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (selected) {
                                    PowerampMetricBadge(text = "ACTIVE", highlighted = true)
                                }
                            }
                            Text(sys.tagline, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(sys.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("UI PROFILES (${uiState.uiProfiles.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onOpenImportJson) { Text("Import") }
                    Button(onClick = onOpenCreateProfile) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            TextButton(onClick = onLaunchImportFile) {
                Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Import UI Profile from .json File")
            }
            Spacer(modifier = Modifier.height(6.dp))

            uiState.uiProfiles.forEach { profile ->
                val isActive = profile.id == uiState.activeUiProfileId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectProfile(profile.id) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(profile.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioLayoutEditorTab(
    draft: UiConfig,
    selectedScreen: CustomizableScreenId,
    onSelectScreen: (CustomizableScreenId) -> Unit,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit
) {
    val screenLayout = draft.layoutFor(selectedScreen)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("SELECT TARGET SURFACE (12 SCREENS)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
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
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = selectedScreen.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (selectedScreen == CustomizableScreenId.NOW_PLAYING) {
            val hero = draft.playerHero
            PowerampHardwarePanel(contentPadding = 12.dp) {
                Text("NOW PLAYING HERO STAGE EDITOR", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Presentation Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeroPresentationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = hero.presentationMode == mode,
                            onClick = {
                                onUpdateDraft { it.copy(playerHero = it.playerHero.copy(presentationMode = mode)) }
                            },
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
                            onClick = {
                                onUpdateDraft { it.copy(playerHero = it.playerHero.copy(sizePreset = size)) }
                            },
                            label = { Text(size.displayName, maxLines = 1) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("ART / VIS Switch Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ArtVisSwitchStyle.entries.forEach { sw ->
                        FilterChip(
                            selected = hero.artVisSwitchStyle == sw,
                            onClick = {
                                onUpdateDraft { it.copy(playerHero = it.playerHero.copy(artVisSwitchStyle = sw)) }
                            },
                            label = { Text(sw.displayName, maxLines = 1) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                StudioSliderRow(
                    label = "Hero Corner Radius",
                    valueText = "${hero.cornerRadiusDp.roundToInt()} dp",
                    value = hero.cornerRadiusDp,
                    range = 0f..36f,
                    onValueChange = { v ->
                        onUpdateDraft { it.copy(playerHero = it.playerHero.copy(cornerRadiusDp = v)) }
                    }
                )
                StudioSwitchRow(
                    title = "Show Overlay Caption",
                    checked = hero.showOverlayHint,
                    onCheckedChange = { c -> onUpdateDraft { it.copy(playerHero = it.playerHero.copy(showOverlayHint = c)) } }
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

        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("COMPONENT SLOTS & ORDERING", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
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
                    Text("Reset Surface")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            screenLayout.slots.forEachIndexed { index, slot ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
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
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            onUpdateDraft { cfg ->
                                                moveSlot(cfg, selectedScreen, index, index - 1)
                                            }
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
                                            onUpdateDraft { cfg ->
                                                moveSlot(cfg, selectedScreen, index, index + 1)
                                            }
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
                                            updateSlot(cfg, selectedScreen, index) { it.copy(visible = checked) }
                                        }
                                    }
                                )
                            }
                        }

                        if (slot.visible) {
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                ComponentSizePreset.entries.forEach { sz ->
                                    FilterChip(
                                        selected = slot.sizePreset == sz,
                                        onClick = {
                                            onUpdateDraft { cfg ->
                                                updateSlot(cfg, selectedScreen, index) { it.copy(sizePreset = sz) }
                                            }
                                        },
                                        label = { Text(sz.displayName, maxLines = 1) }
                                    )
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                ComponentAlignment.entries.forEach { align ->
                                    FilterChip(
                                        selected = slot.alignment == align,
                                        onClick = {
                                            onUpdateDraft { cfg ->
                                                updateSlot(cfg, selectedScreen, index) { it.copy(alignment = align) }
                                            }
                                        },
                                        label = { Text(align.displayName, maxLines = 1) }
                                    )
                                }
                            }
                            StudioSliderRow(
                                label = "Spacing After",
                                valueText = "${slot.spacingAfterDp} dp",
                                value = slot.spacingAfterDp.toFloat(),
                                range = 0f..32f,
                                onValueChange = { v ->
                                    onUpdateDraft { cfg ->
                                        updateSlot(cfg, selectedScreen, index) { it.copy(spacingAfterDp = v.roundToInt()) }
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

private fun moveSlot(cfg: UiConfig, screen: CustomizableScreenId, from: Int, to: Int): UiConfig {
    val list = cfg.layoutFor(screen).slots.toMutableList()
    if (from !in list.indices || to !in list.indices) return cfg
    val item = list.removeAt(from)
    list.add(to, item)
    val map = cfg.screenLayouts.toMutableMap()
    map[screen] = ScreenLayoutConfig(screen = screen, slots = list)
    return cfg.copy(screenLayouts = map)
}

private fun updateSlot(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioStyleEditorTab(
    draft: UiConfig,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit,
    onPickBackgroundImage: () -> Unit
) {
    var selectedRoleIdx by rememberSaveable { mutableIntStateOf(0) }
    val selectedRole = UiColorRole.entries[selectedRoleIdx.coerceIn(0, UiColorRole.entries.lastIndex)]
    val activeArgb = selectedRole.read(draft.colors)
    val activeColor = Color(activeArgb)
    var hexText by remember(selectedRole, activeArgb) {
        mutableStateOf(String.format("#%06X", (activeArgb and 0xFFFFFFL).toInt()))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Full ARGB Color Palette Editor
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("COLOR SYSTEM & PALETTE ROLES", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            StudioSwitchRow(
                title = "Lock Custom Colors (Override Album Dynamic)",
                checked = draft.colors.customColorsEnabled,
                onCheckedChange = { c ->
                    onUpdateDraft { it.copy(colors = it.colors.copy(customColorsEnabled = c)) }
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UiColorRole.entries.forEachIndexed { idx, role ->
                    FilterChip(
                        selected = idx == selectedRoleIdx,
                        onClick = { selectedRoleIdx = idx },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(role.read(draft.colors)))
                                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                            )
                        },
                        label = { Text(role.label, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(activeColor)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                )
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        hexText = raw.take(7)
                        val clean = raw.trim().removePrefix("#")
                        if (clean.length == 6) {
                            clean.toLongOrNull(16)?.let { rgb ->
                                onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, rgb or 0xFF000000L)) }
                            }
                        }
                    },
                    label = { Text("${selectedRole.label} Hex") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            val r = (activeColor.red * 255f).roundToInt().toFloat()
            val g = (activeColor.green * 255f).roundToInt().toFloat()
            val b = (activeColor.blue * 255f).roundToInt().toFloat()

            StudioSliderRow("Red", "${r.roundToInt()}", r, 0f..255f) { nr ->
                val next = android.graphics.Color.rgb(nr.roundToInt(), g.roundToInt(), b.roundToInt()).toLong() and 0xFFFFFFFFL
                onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, next)) }
            }
            StudioSliderRow("Green", "${g.roundToInt()}", g, 0f..255f) { ng ->
                val next = android.graphics.Color.rgb(r.roundToInt(), ng.roundToInt(), b.roundToInt()).toLong() and 0xFFFFFFFFL
                onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, next)) }
            }
            StudioSliderRow("Blue", "${b.roundToInt()}", b, 0f..255f) { nb ->
                val next = android.graphics.Color.rgb(r.roundToInt(), g.roundToInt(), nb.roundToInt()).toLong() and 0xFFFFFFFFL
                onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, next)) }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                STUDIO_QUICK_SWATCHES.forEach { swatch ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(swatch))
                            .border(
                                width = if ((activeArgb and 0xFFFFFFL) == (swatch and 0xFFFFFFL)) 2.dp else 1.dp,
                                color = Color.White.copy(alpha = 0.7f),
                                shape = CircleShape
                            )
                            .clickable {
                                onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, swatch)) }
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            StudioSliderRow(
                label = "Surface Opacity",
                valueText = "${(draft.colors.surfaceAlpha * 100).roundToInt()}%",
                value = draft.colors.surfaceAlpha,
                range = 0.25f..1.0f
            ) { v -> onUpdateDraft { it.copy(colors = it.colors.copy(surfaceAlpha = v)) } }

            StudioSliderRow(
                label = "Glass Specular Blur",
                valueText = "${draft.colors.blurIntensityDp.roundToInt()} dp",
                value = draft.colors.blurIntensityDp,
                range = 0f..36f
            ) { v -> onUpdateDraft { it.copy(colors = it.colors.copy(blurIntensityDp = v)) } }
        }

        // 2. Typography Engine
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("TYPOGRAPHY ENGINE", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiFontFamilyOption.entries.forEach { fam ->
                    FilterChip(
                        selected = draft.typography.fontFamily == fam,
                        onClick = { onUpdateDraft { it.copy(typography = it.typography.copy(fontFamily = fam)) } },
                        label = { Text(fam.displayName, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiFontWeightPreset.entries.forEach { wt ->
                    FilterChip(
                        selected = draft.typography.weightPreset == wt,
                        onClick = { onUpdateDraft { it.copy(typography = it.typography.copy(weightPreset = wt)) } },
                        label = { Text(wt.displayName, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            StudioSliderRow(
                label = "Font Scale",
                valueText = "${String.format("%.2f", draft.typography.fontScale)}x",
                value = draft.typography.fontScale,
                range = 0.82f..1.32f
            ) { v -> onUpdateDraft { it.copy(typography = it.typography.copy(fontScale = v)) } }
            StudioSliderRow(
                label = "Letter Spacing",
                valueText = "${String.format("%.2f", draft.typography.letterSpacingEm)} em",
                value = draft.typography.letterSpacingEm,
                range = -0.04f..0.14f
            ) { v -> onUpdateDraft { it.copy(typography = it.typography.copy(letterSpacingEm = v)) } }
            StudioSwitchRow(
                title = "Tabular Numerals (Aligned Time/dB)",
                checked = draft.typography.tabularNumerals,
                onCheckedChange = { c -> onUpdateDraft { it.copy(typography = it.typography.copy(tabularNumerals = c)) } }
            )
        }

        // 3. Component Style, Geometry & DSP Controls
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("COMPONENT GEOMETRY & CONTROLS", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            StudioSliderRow(
                label = "Card Corner Radius",
                valueText = "${draft.componentStyle.cornerRadiusDp.roundToInt()} dp",
                value = draft.componentStyle.cornerRadiusDp,
                range = 0f..32f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(cornerRadiusDp = v)) } }
            StudioSliderRow(
                label = "Border Width",
                valueText = "${String.format("%.1f", draft.componentStyle.borderWidthDp)} dp",
                value = draft.componentStyle.borderWidthDp,
                range = 0f..3.0f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(borderWidthDp = v)) } }
            StudioSliderRow(
                label = "Shadow Elevation",
                valueText = "${draft.componentStyle.shadowElevationDp.roundToInt()} dp",
                value = draft.componentStyle.shadowElevationDp,
                range = 0f..20f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(shadowElevationDp = v)) } }
            StudioSliderRow(
                label = "Card Padding",
                valueText = "${draft.componentStyle.cardPaddingDp.roundToInt()} dp",
                value = draft.componentStyle.cardPaddingDp,
                range = 6f..24f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(cardPaddingDp = v)) } }
            StudioSliderRow(
                label = "Section Spacing",
                valueText = "${draft.componentStyle.sectionSpacingDp.roundToInt()} dp",
                value = draft.componentStyle.sectionSpacingDp,
                range = 4f..24f
            ) { v -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(sectionSpacingDp = v)) } }

            Text("Play / Primary Button Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiButtonStyle.entries.forEach { bs ->
                    FilterChip(
                        selected = draft.componentStyle.buttonStyle == bs,
                        onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(buttonStyle = bs)) } },
                        label = { Text(bs.displayName, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Rotary Knob Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiKnobStyle.entries.forEach { ks ->
                    FilterChip(
                        selected = draft.componentStyle.knobStyle == ks,
                        onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(knobStyle = ks)) } },
                        label = { Text(ks.displayName, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("EQ Slider Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiEqSliderStyle.entries.forEach { es ->
                    FilterChip(
                        selected = draft.componentStyle.eqSliderStyle == es,
                        onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(eqSliderStyle = es)) } },
                        label = { Text(es.displayName, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("EQ Preamp Placement", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PreampPlacement.entries.forEach { pp ->
                    FilterChip(
                        selected = draft.componentStyle.preampPlacement == pp,
                        onClick = { onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(preampPlacement = pp)) } },
                        label = { Text(pp.displayName, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            StudioSwitchRow(
                title = "Show Numeric dB Labels on EQ Sliders",
                checked = draft.componentStyle.showNumericEqValues,
                onCheckedChange = { c -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(showNumericEqValues = c)) } }
            )
            StudioSwitchRow(
                title = "Compact Layout Density",
                checked = draft.componentStyle.compactDensity,
                onCheckedChange = { c -> onUpdateDraft { it.copy(componentStyle = it.componentStyle.copy(compactDensity = c)) } }
            )
        }

        // 4. Background Engine
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("BACKGROUND ENGINE", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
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
            StudioSliderRow(
                label = "Backdrop Image Opacity",
                valueText = "${(draft.background.backdropAlpha * 100).roundToInt()}%",
                value = draft.background.backdropAlpha,
                range = 0.05f..0.75f
            ) { v -> onUpdateDraft { it.copy(background = it.background.copy(backdropAlpha = v)) } }
            StudioSliderRow(
                label = "Backdrop Blur Radius",
                valueText = "${draft.background.backdropBlurDp.roundToInt()} dp",
                value = draft.background.backdropBlurDp,
                range = 0f..56f
            ) { v -> onUpdateDraft { it.copy(background = it.background.copy(backdropBlurDp = v)) } }
            StudioSwitchRow(
                title = "Audio-Reactive Ambient Tint",
                checked = draft.background.audioReactiveTint,
                onCheckedChange = { c -> onUpdateDraft { it.copy(background = it.background.copy(audioReactiveTint = c)) } }
            )
        }

        // 5. Animation Engine
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("ANIMATIONS & MOTION", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            StudioSwitchRow(
                title = "Enable UI Transitions",
                checked = draft.animation.enabled,
                onCheckedChange = { c -> onUpdateDraft { it.copy(animation = it.animation.copy(enabled = c)) } }
            )
            StudioSwitchRow(
                title = "Respect System Reduced Motion",
                checked = draft.animation.respectReducedMotion,
                onCheckedChange = { c -> onUpdateDraft { it.copy(animation = it.animation.copy(respectReducedMotion = c)) } }
            )
            StudioSwitchRow(
                title = "Audio-Reactive Surface Glow",
                checked = draft.animation.audioReactiveGlow,
                onCheckedChange = { c -> onUpdateDraft { it.copy(animation = it.animation.copy(audioReactiveGlow = c)) } }
            )
            StudioSliderRow(
                label = "Animation Speed",
                valueText = "${String.format("%.2f", draft.animation.speedMultiplier)}x",
                value = draft.animation.speedMultiplier,
                range = 0.4f..2.0f
            ) { v -> onUpdateDraft { it.copy(animation = it.animation.copy(speedMultiplier = v)) } }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioNavigationEditorTab(
    draft: UiConfig,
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
    val protectedDrawerRoutes = remember { setOf("player", "library/songs", "settings", "ui_studio") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("NAVIGATION BAR STYLE & POSITION", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Bar Position", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiNavBarPosition.entries.forEach { pos ->
                    FilterChip(
                        selected = nav.navBarPosition == pos,
                        onClick = { onUpdateDraft { it.copy(navigation = it.navigation.copy(navBarPosition = pos)) } },
                        label = { Text(pos.displayName, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text("Dock Material Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiNavBarStyle.entries.forEach { style ->
                    FilterChip(
                        selected = nav.navBarStyle == style,
                        onClick = { onUpdateDraft { it.copy(navigation = it.navigation.copy(navBarStyle = style)) } },
                        label = { Text(style.displayName, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            StudioSwitchRow(
                title = "Show Tab Text Labels",
                checked = nav.showNavLabels,
                onCheckedChange = { c -> onUpdateDraft { it.copy(navigation = it.navigation.copy(showNavLabels = c)) } }
            )
        }

        PowerampHardwarePanel(contentPadding = 12.dp) {
            Text("PRIMARY TABS ORDER & VISIBILITY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Library & Player remain accessible so you can always reach your music and playback controls.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            val orderedTabs = nav.bottomTabOrder
            orderedTabs.forEachIndexed { idx, tabId ->
                val isVisible = tabId.isProtected || tabId !in nav.hiddenBottomTabs
                val visibleCount = orderedTabs.count { it.isProtected || it !in nav.hiddenBottomTabs }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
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
                                Text(nav.labelFor(tabId), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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

        PowerampHardwarePanel(contentPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("DRAWER MENU ORDER & VISIBILITY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    onUpdateDraft { cfg ->
                        cfg.copy(
                            navigation = cfg.navigation.copy(
                                drawerDestinationOrder = emptyList(),
                                hiddenDrawerRoutes = emptySet()
                            )
                        )
                    }
                }) {
                    Text("Reset Drawer")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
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
                            Text(dest.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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

@Composable
private fun StudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun StudioSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
