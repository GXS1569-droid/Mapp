package com.auralis.audio.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.NavTabId
import com.auralis.audio.domain.model.UiBackgroundMode
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiProfile
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.studio.StudioAdvancedSection
import com.auralis.audio.ui.studio.StudioAppearanceSection
import com.auralis.audio.ui.studio.StudioComponentCategory
import com.auralis.audio.ui.studio.StudioComponentsSection
import com.auralis.audio.ui.studio.StudioDesignSystemsSection
import com.auralis.audio.ui.studio.StudioEditMode
import com.auralis.audio.ui.studio.StudioLayoutEditorSection
import com.auralis.audio.ui.studio.StudioNavigationSection
import com.auralis.audio.ui.studio.StudioOverviewSection
import com.auralis.audio.ui.studio.StudioProfilesSection
import com.auralis.audio.ui.studio.StudioSearchResultsView
import com.auralis.audio.ui.studio.StudioSection
import com.auralis.audio.ui.studio.StudioSettingId
import com.auralis.audio.ui.studio.UiStudioSettingRegistry
import com.auralis.audio.ui.studio.componentCategoryForSlot
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()
    val mainScrollState = rememberScrollState()
    val searchFocusRequester = remember { FocusRequester() }

    // 8-Section Navigation & Beginner/Advanced Mode
    var activeSectionIdx by rememberSaveable { mutableIntStateOf(StudioSection.OVERVIEW.ordinal) }
    val activeSection = StudioSection.entries[activeSectionIdx.coerceIn(0, StudioSection.entries.lastIndex)]

    var editModeOrdinal by rememberSaveable { mutableIntStateOf(StudioEditMode.BEGINNER.ordinal) }
    val editMode = StudioEditMode.entries[editModeOrdinal.coerceIn(0, StudioEditMode.entries.lastIndex)]

    var selectedCategoryOrdinal by rememberSaveable { mutableIntStateOf(StudioComponentCategory.BUTTONS.ordinal) }
    val selectedCategory = StudioComponentCategory.entries[
        selectedCategoryOrdinal.coerceIn(0, StudioComponentCategory.entries.lastIndex)
    ]

    var selectedComponentName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedComponentId = remember(selectedComponentName) {
        UiComponentId.fromName(selectedComponentName)
    }

    // Search & Highlight Navigation State
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResultsOpen by rememberSaveable { mutableStateOf(false) }
    var returnToSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var highlightedSettingId by remember { mutableStateOf<StudioSettingId?>(null) }

    LaunchedEffect(highlightedSettingId) {
        if (highlightedSettingId != null) {
            delay(2500L)
            highlightedSettingId = null
        }
    }

    // Dialog States
    var showDiscardExitDialog by remember { mutableStateOf(false) }
    var showRestoreDefaultsDialog by remember { mutableStateOf(false) }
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

    BackHandler(enabled = searchResultsOpen || returnToSearchQuery != null || studio.hasUnsavedChanges) {
        when {
            searchResultsOpen -> {
                searchResultsOpen = false
                searchQuery = ""
            }
            returnToSearchQuery != null -> {
                searchQuery = returnToSearchQuery.orEmpty()
                returnToSearchQuery = null
                searchResultsOpen = true
            }
            studio.hasUnsavedChanges -> showDiscardExitDialog = true
        }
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
    val searchResults = remember(searchQuery, draft) {
        UiStudioSettingRegistry.search(
            query = searchQuery,
            config = draft,
            includeAdvanced = true
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(mainScrollState)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Sticky Workspace Header: Identity, Undo/Redo, Live Test Preview, Mode Toggle, Apply/Save/Cancel, Search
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
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        PowerampMetricBadge(
                            text = if (studio.hasUnsavedChanges) "UNSAVED" else draft.designSystem.displayName.uppercase(),
                            highlighted = studio.hasUnsavedChanges
                        )
                    }
                    Text(
                        text = "${activeSection.title} · ${editMode.label} Mode · ${draft.designSystem.displayName}",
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
                    Text(
                        text = "Live Test Preview Across App",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Test changes on real Player, Library & EQ screens before applying",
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
                OutlinedButton(onClick = { showRestoreDefaultsDialog = true }) {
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
                    Text(if (studio.hasUnsavedChanges) "Discard" else "Close")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Persistent Global Studio Search + Mode Pill
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { next ->
                    searchQuery = next
                    searchResultsOpen = next.isNotBlank()
                    if (next.isNotBlank()) returnToSearchQuery = null
                },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                            searchResultsOpen = false
                            returnToSearchQuery = null
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    }
                },
                placeholder = { Text("Search settings (e.g. Play button, Accent, Preamp, Tabs)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(searchFocusRequester)
            )

            // Back-to-Search pill after jumping from search results to a setting
            val preservedSearch = returnToSearchQuery
            if (!searchResultsOpen && !preservedSearch.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        searchQuery = preservedSearch
                        returnToSearchQuery = null
                        searchResultsOpen = true
                    }
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Back to Search: \"$preservedSearch\"")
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
                    contentColor = MaterialTheme.colorScheme.onSurface,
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

        if (searchResultsOpen && searchQuery.isNotBlank()) {
            StudioSearchResultsView(
                query = searchQuery,
                results = searchResults,
                config = draft,
                onSelectResult = { result ->
                    val def = result.definition
                    returnToSearchQuery = searchQuery
                    searchResultsOpen = false
                    if (def.isAdvanced) {
                        editModeOrdinal = StudioEditMode.ADVANCED.ordinal
                    }
                    activeSectionIdx = def.section.ordinal
                    selectedCategoryOrdinal = def.componentCategory.ordinal
                    if (def.affectedScreens.size == 1) {
                        viewModel.selectStudioScreen(def.affectedScreens.first())
                    }
                    highlightedSettingId = def.id
                },
                onClearSearch = {
                    searchQuery = ""
                    searchResultsOpen = false
                    returnToSearchQuery = null
                }
            )
        } else {
            // 2. Clean 8-Section Studio Navigation Rail + Quick Beginner/Advanced Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioSection.entries.forEachIndexed { idx, section ->
                    FilterChip(
                        selected = idx == activeSectionIdx,
                        onClick = { activeSectionIdx = idx },
                        label = { Text(section.shortTitle, maxLines = 1) }
                    )
                }
            }

            // 3. Active Section Workspace
            when (activeSection) {
                StudioSection.OVERVIEW -> {
                    StudioOverviewSection(
                        uiState = uiState,
                        draft = draft,
                        activeProfile = activeProfile,
                        editMode = editMode,
                        artworkManager = artworkManager,
                        onSetEditMode = { mode -> editModeOrdinal = mode.ordinal },
                        onNavigateSection = { sec -> activeSectionIdx = sec.ordinal },
                        onFocusSearch = {
                            scope.launch {
                                mainScrollState.animateScrollTo(0)
                                runCatching { searchFocusRequester.requestFocus() }
                            }
                        },
                        onSelectScreen = viewModel::selectStudioScreen,
                        onSelectComponentInLayout = { comp ->
                            selectedComponentName = comp.name
                            viewModel.selectStudioScreen(comp.screen)
                            activeSectionIdx = StudioSection.LAYOUT_EDITOR.ordinal
                        },
                        onUpdateDraft = viewModel::updateStudioDraft,
                        onRequestSaveAs = {
                            saveAsName = "${draft.designSystem.displayName} Custom"
                            showSaveAsDialog = true
                        },
                        onRequestRestoreDefaults = { showRestoreDefaultsDialog = true }
                    )
                }

                StudioSection.DESIGN_SYSTEMS -> {
                    StudioDesignSystemsSection(
                        draft = draft,
                        highlightedSettingId = highlightedSettingId,
                        onSelectDesignSystem = { sys ->
                            viewModel.switchDesignSystem(sys, loadIntoDraftIfEditing = true)
                        }
                    )
                }

                StudioSection.LAYOUT_EDITOR -> {
                    StudioLayoutEditorSection(
                        uiState = uiState,
                        draft = draft,
                        selectedScreen = studio.selectedScreen,
                        selectedComponentId = selectedComponentId,
                        highlightedSettingId = highlightedSettingId,
                        editMode = editMode,
                        artworkManager = artworkManager,
                        onSelectScreen = { scr ->
                            viewModel.selectStudioScreen(scr)
                            selectedComponentName = null
                        },
                        onSelectComponent = { comp ->
                            selectedComponentName = comp.name
                        },
                        onStyleComponentCategory = { cat ->
                            selectedCategoryOrdinal = cat.ordinal
                            activeSectionIdx = StudioSection.COMPONENTS.ordinal
                        },
                        onUpdateDraft = viewModel::updateStudioDraft
                    )
                }

                StudioSection.COMPONENTS -> {
                    StudioComponentsSection(
                        draft = draft,
                        selectedCategory = selectedCategory,
                        editMode = editMode,
                        highlightedSettingId = highlightedSettingId,
                        onSelectCategory = { cat -> selectedCategoryOrdinal = cat.ordinal },
                        onSwitchToAdvancedMode = { editModeOrdinal = StudioEditMode.ADVANCED.ordinal },
                        onJumpToLayoutScreen = { screen, compId ->
                            viewModel.selectStudioScreen(screen)
                            selectedComponentName = compId?.name
                            activeSectionIdx = StudioSection.LAYOUT_EDITOR.ordinal
                        },
                        onJumpToNavigation = { activeSectionIdx = StudioSection.NAVIGATION.ordinal },
                        onPickBackgroundImage = { backgroundImagePicker.launch(arrayOf("image/*")) },
                        onUpdateDraft = viewModel::updateStudioDraft
                    )
                }

                StudioSection.APPEARANCE -> {
                    StudioAppearanceSection(
                        uiState = uiState,
                        draft = draft,
                        editMode = editMode,
                        highlightedSettingId = highlightedSettingId,
                        onUpdateDraft = viewModel::updateStudioDraft,
                        onPickBackgroundImage = { backgroundImagePicker.launch(arrayOf("image/*")) }
                    )
                }

                StudioSection.NAVIGATION -> {
                    StudioNavigationSection(
                        draft = draft,
                        highlightedSettingId = highlightedSettingId,
                        onUpdateDraft = viewModel::updateStudioDraft,
                        onEditTabLabel = { tabId ->
                            editTabLabelTarget = tabId
                            editTabLabelText = draft.navigation.labelFor(tabId)
                        }
                    )
                }

                StudioSection.PROFILES -> {
                    StudioProfilesSection(
                        uiState = uiState,
                        draft = draft,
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
                        onOpenSaveAs = {
                            saveAsName = "${draft.designSystem.displayName} Custom"
                            showSaveAsDialog = true
                        },
                        onOpenImportJson = {
                            importJsonInput = ""
                            showImportJsonDialog = true
                        },
                        onLaunchImportFile = {
                            jsonFileImporter.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        onRequestRestoreDefaults = { showRestoreDefaultsDialog = true }
                    )
                }

                StudioSection.ADVANCED -> {
                    StudioAdvancedSection(
                        draft = draft,
                        highlightedSettingId = highlightedSettingId,
                        onUpdateDraft = viewModel::updateStudioDraft
                    )
                }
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

    if (showRestoreDefaultsDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreDefaultsDialog = false },
            title = { Text("Restore ${draft.designSystem.displayName} Defaults?") },
            text = {
                Text("This resets layout slots, colors, typography, and navigation in your current draft back to ${draft.designSystem.displayName} factory defaults. You can still Undo or Apply afterward.")
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.restoreStudioDefaultsForCurrentSystem()
                    showRestoreDefaultsDialog = false
                }) {
                    Text("Restore Defaults")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDefaultsDialog = false }) {
                    Text("Cancel")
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
