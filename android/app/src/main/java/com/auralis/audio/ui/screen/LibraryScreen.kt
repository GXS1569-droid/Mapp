package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.LibrarySortOrder
import com.auralis.audio.domain.model.LibraryTab
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UserPlaylist
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.ArtworkFinderDialog
import com.auralis.audio.ui.components.LibraryTrackRow
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.formatTrackDurationMs
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.AuralisEmptyStateCard
import com.auralis.audio.ui.design.AuralisSectionSlotWrapper
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.features.FeatureTileRegistry
import com.auralis.audio.ui.features.FeatureTileShortcutStrip
import com.auralis.audio.ui.viewmodel.AuralisUiState

enum class LibraryBrowseSection(val title: String, val mappedTab: LibraryTab) {
    SONGS("Songs", LibraryTab.SONGS),
    ALBUMS("Albums", LibraryTab.ALBUMS),
    ARTISTS("Artists", LibraryTab.ARTISTS),
    GENRES("Genres", LibraryTab.GENRES),
    FOLDERS("Folders", LibraryTab.FOLDERS),
    PLAYLISTS("Playlists", LibraryTab.PLAYLISTS),
    FAVORITES("Favorites", LibraryTab.FAVORITES),
    RECENTLY_PLAYED("Recent", LibraryTab.RECENT),
    RECENTLY_ADDED("Added", LibraryTab.SONGS),
    QUEUE("Queue", LibraryTab.SONGS)
}

private sealed class LibraryDrillFilter {
    data object None : LibraryDrillFilter()
    data class ByAlbum(val albumKey: String, val label: String) : LibraryDrillFilter()
    data class ByArtist(val artistLower: String, val label: String) : LibraryDrillFilter()
    data class ByGenre(val genreLower: String, val label: String) : LibraryDrillFilter()
    data class ByFolder(val folderKey: String, val label: String) : LibraryDrillFilter()
    data class ByPlaylist(val playlistId: String, val label: String) : LibraryDrillFilter()
}

@Composable
fun LibraryScreen(
    section: LibraryBrowseSection,
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    onScanDeviceMusic: () -> Unit,
    onPickAudioFiles: (List<Uri>) -> Unit,
    onPlayLibraryTracks: (List<AudioTrack>, Int) -> Unit,
    onShuffleTracks: (List<AudioTrack>) -> Unit,
    onAddToQueue: (AudioTrack) -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onSelectLibraryTab: (LibraryTab) -> Unit,
    onSelectSortOrder: (LibrarySortOrder) -> Unit,
    onUpdateSearchQuery: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onCreatePlaylist: (String, List<String>) -> Unit,
    onAddTrackToPlaylist: (String, String) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenArtworkFinder: (AudioTrack) -> Unit,
    onCloseArtworkFinder: () -> Unit,
    onUpdateArtworkSearchFields: (String, String, String) -> Unit,
    onSearchOnlineArtwork: () -> Unit,
    onSelectArtworkCandidate: (OnlineArtworkCandidate) -> Unit,
    onDownloadAndApplyArtwork: (ArtworkAssignmentScope) -> Unit,
    onAssignLocalArtworkUri: (AudioTrack, Uri, ArtworkAssignmentScope) -> Unit,
    onRemoveAssignedArtwork: (AudioTrack, ArtworkAssignmentScope) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onSwitchLibrarySection: (LibraryBrowseSection) -> Unit,
    onExecuteFeatureTile: (FeatureTileDefinition) -> Unit = {},
    onOpenCustomizeFeatures: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val library = uiState.library
    val playback = uiState.playback
    val currentTrack = playback.currentTrack
    val uiConfig = LocalAuralisUiConfig.current
    val libLayout = uiConfig.layoutFor(CustomizableScreenId.LIBRARY)
    val cardRadius = uiConfig.componentStyle.cornerRadiusDp.coerceIn(6f, 20f).dp
    val surfaceAlpha = uiConfig.colors.surfaceAlpha
    val chipRadius = (uiConfig.componentStyle.cornerRadiusDp * 0.58f).coerceIn(4f, 14f).dp

    var drillKind by rememberSaveable(section) { mutableStateOf("") }
    var drillKey by rememberSaveable(section) { mutableStateOf("") }
    var drillLabel by rememberSaveable(section) { mutableStateOf("") }

    LaunchedEffect(section) {
        onSelectLibraryTab(section.mappedTab)
    }

    val activeDrill: LibraryDrillFilter = remember(drillKind, drillKey, drillLabel) {
        when (drillKind) {
            "ALBUM" -> LibraryDrillFilter.ByAlbum(drillKey, drillLabel)
            "ARTIST" -> LibraryDrillFilter.ByArtist(drillKey, drillLabel)
            "GENRE" -> LibraryDrillFilter.ByGenre(drillKey, drillLabel)
            "FOLDER" -> LibraryDrillFilter.ByFolder(drillKey, drillLabel)
            "PLAYLIST" -> LibraryDrillFilter.ByPlaylist(drillKey, drillLabel)
            else -> LibraryDrillFilter.None
        }
    }

    fun setDrillFilter(filter: LibraryDrillFilter) {
        when (filter) {
            LibraryDrillFilter.None -> {
                drillKind = ""
                drillKey = ""
                drillLabel = ""
            }
            is LibraryDrillFilter.ByAlbum -> {
                drillKind = "ALBUM"
                drillKey = filter.albumKey
                drillLabel = filter.label
            }
            is LibraryDrillFilter.ByArtist -> {
                drillKind = "ARTIST"
                drillKey = filter.artistLower
                drillLabel = filter.label
            }
            is LibraryDrillFilter.ByGenre -> {
                drillKind = "GENRE"
                drillKey = filter.genreLower
                drillLabel = filter.label
            }
            is LibraryDrillFilter.ByFolder -> {
                drillKind = "FOLDER"
                drillKey = filter.folderKey
                drillLabel = filter.label
            }
            is LibraryDrillFilter.ByPlaylist -> {
                drillKind = "PLAYLIST"
                drillKey = filter.playlistId
                drillLabel = filter.label
            }
        }
    }

    BackHandler(enabled = activeDrill !is LibraryDrillFilter.None) {
        setDrillFilter(LibraryDrillFilter.None)
    }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var playlistPickerTargetTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var pendingDeletePlaylist by remember { mutableStateOf<UserPlaylist?>(null) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickAudioFiles(uris)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onScanDeviceMusic()
        }
    }

    val drillTracks: List<AudioTrack> = when (activeDrill) {
        is LibraryDrillFilter.ByAlbum ->
            library.filteredSortedTracks.filter { it.albumKey == activeDrill.albumKey }
        is LibraryDrillFilter.ByArtist ->
            library.filteredSortedTracks.filter { it.artist.trim().lowercase() == activeDrill.artistLower }
        is LibraryDrillFilter.ByGenre ->
            library.filteredSortedTracks.filter {
                it.genre.trim().ifBlank { "Unknown Genre" }.lowercase() == activeDrill.genreLower
            }
        is LibraryDrillFilter.ByFolder ->
            library.filteredSortedTracks.filter { it.folderPath.ifBlank { it.folderName } == activeDrill.folderKey }
        is LibraryDrillFilter.ByPlaylist -> {
            val pl = library.playlists.find { it.id == activeDrill.playlistId }
            val ids = pl?.trackIds.orEmpty()
            ids.mapNotNull { id -> library.tracks.find { it.id == id } }
        }
        LibraryDrillFilter.None -> emptyList()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (uiConfig.componentStyle.compactDensity) 6.dp else 8.dp)
    ) {
        val showQuickActions = libLayout.isVisible(UiComponentId.LIB_QUICK_ACTIONS)
        libLayout.slots.forEach { slot ->
            when (slot.componentId) {
                UiComponentId.LIB_CATEGORY_TABS -> if (slot.visible) {
                    item(key = "library_category_strip") {
                        AuralisSectionSlotWrapper(slot = slot) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LibraryBrowseSection.entries.forEach { cat ->
                                    val selected = cat == section && activeDrill is LibraryDrillFilter.None
                                    Surface(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 40.dp)
                                            .clip(RoundedCornerShape(chipRadius))
                                            .clickable {
                                                setDrillFilter(LibraryDrillFilter.None)
                                                onSwitchLibrarySection(cat)
                                            },
                                        shape = RoundedCornerShape(chipRadius),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha)
                                        },
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                        )
                                    ) {
                                        Text(
                                            text = cat.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                UiComponentId.LIB_SEARCH_AND_SORT -> if (slot.visible) {
                    item(key = "library_toolbar") {
                        AuralisSectionSlotWrapper(slot = slot) {
                            PowerampHardwarePanel(contentPadding = 10.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = library.searchQuery,
                                        onValueChange = onUpdateSearchQuery,
                                        placeholder = { Text("Filter ${section.title.lowercase()}...") },
                                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        trailingIcon = {
                                            if (library.searchQuery.isNotEmpty()) {
                                                IconButton(onClick = { onUpdateSearchQuery("") }) {
                                                    Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (LocalMusicScanner.hasAudioPermission(context)) {
                                                onScanDeviceMusic()
                                            } else {
                                                permissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
                                            }
                                        },
                                        enabled = !library.isScanning
                                    ) {
                                        if (library.isScanning) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Outlined.Refresh, contentDescription = "Scan device music", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    IconButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                                        Icon(Icons.Outlined.FolderOpen, contentDescription = "Open audio files (SAF)")
                                    }
                                }

                                library.lastScanMessage?.let { msg ->
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (section == LibraryBrowseSection.SONGS ||
                                    section == LibraryBrowseSection.FAVORITES ||
                                    activeDrill !is LibraryDrillFilter.None
                                ) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "SORT",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        LibrarySortOrder.entries.forEach { order ->
                                            FilterChip(
                                                selected = library.sortOrder == order,
                                                onClick = { onSelectSortOrder(order) },
                                                label = { Text(order.label, maxLines = 1) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                UiComponentId.LIB_QUICK_ACTIONS -> if (slot.visible && activeDrill is LibraryDrillFilter.None) {
                    item(key = "library_quick_actions") {
                        AuralisSectionSlotWrapper(slot = slot) {
                            val activeQuickActions = remember(uiState.featureCustomization) {
                                FeatureTileRegistry.activeDefinitionsFor(
                                    uiState.featureCustomization,
                                    FeatureTileDestination.LIBRARY_QUICK_ACTIONS
                                )
                            }
                            FeatureTileShortcutStrip(
                                title = "Quick Actions",
                                activeTiles = activeQuickActions,
                                uiState = uiState,
                                onExecuteTile = onExecuteFeatureTile,
                                onCustomize = onOpenCustomizeFeatures
                            )
                        }
                    }
                }

                UiComponentId.LIB_CONTENT_LIST -> if (slot.visible) {
                    if (activeDrill !is LibraryDrillFilter.None) {
                        val activeLabel = when (activeDrill) {
                            is LibraryDrillFilter.ByAlbum -> activeDrill.label
                            is LibraryDrillFilter.ByArtist -> activeDrill.label
                            is LibraryDrillFilter.ByGenre -> activeDrill.label
                            is LibraryDrillFilter.ByFolder -> activeDrill.label
                            is LibraryDrillFilter.ByPlaylist -> activeDrill.label
                            LibraryDrillFilter.None -> ""
                        }

            item(key = "drill_header") {
                PowerampHardwarePanel(contentPadding = 10.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(onClick = { setDrillFilter(LibraryDrillFilter.None) }) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                            }
                            Column {
                                Text(
                                    text = activeLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${drillTracks.size} track${if (drillTracks.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (drillTracks.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onShuffleTracks(drillTracks)
                                        onOpenNowPlaying()
                                    }
                                ) {
                                    Icon(Icons.Outlined.Shuffle, contentDescription = "Shuffle", modifier = Modifier.size(16.dp))
                                }
                                Button(
                                    onClick = {
                                        onPlayLibraryTracks(drillTracks, 0)
                                        onOpenNowPlaying()
                                    }
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Play", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            if (drillTracks.isEmpty()) {
                item(key = "drill_empty") {
                    AuralisEmptyStateCard(
                        icon = Icons.Outlined.MusicNote,
                        title = "No matching tracks",
                        subtitle = "No tracks match the active filter."
                    )
                }
            } else {
                itemsIndexed(drillTracks, key = { idx, item -> "drill_${idx}_${item.id}" }) { idx, item ->
                    LibraryTrackRow(
                        item = item,
                        isCurrent = item.id == currentTrack?.id,
                        isFav = item.id in library.favoriteTrackIds,
                        artworkManager = artworkManager,
                        artworkRevision = library.artworkRevision,
                        onPlay = {
                            onPlayLibraryTracks(drillTracks, idx)
                            onOpenNowPlaying()
                        },
                        onAddToQueue = { onAddToQueue(item) },
                        onToggleFavorite = { onToggleFavorite(item.id) },
                        onAddToPlaylist = { playlistPickerTargetTrack = item },
                        onFindArtwork = { onOpenArtworkFinder(item) },
                        removeFromPlaylistId = (activeDrill as? LibraryDrillFilter.ByPlaylist)?.playlistId,
                        onRemoveFromPlaylist = onRemoveTrackFromPlaylist
                    )
                }
            }
        } else {
            when (section) {
                LibraryBrowseSection.SONGS,
                LibraryBrowseSection.FAVORITES,
                LibraryBrowseSection.RECENTLY_PLAYED,
                LibraryBrowseSection.RECENTLY_ADDED -> {
                    val baseList = when (section) {
                        LibraryBrowseSection.FAVORITES ->
                            library.filteredSortedTracks.filter { it.id in library.favoriteTrackIds }
                        LibraryBrowseSection.RECENTLY_PLAYED ->
                            library.recentTracks
                        LibraryBrowseSection.RECENTLY_ADDED -> {
                            val q = library.searchQuery.trim().lowercase()
                            library.tracks
                                .filter { t ->
                                    q.isEmpty() ||
                                        t.title.lowercase().contains(q) ||
                                        t.artist.lowercase().contains(q) ||
                                        t.album.lowercase().contains(q) ||
                                        t.genre.lowercase().contains(q)
                                }
                                .sortedByDescending { it.dateAddedSec }
                        }
                        else -> library.filteredSortedTracks
                    }

                    if (showQuickActions) {
                        item(key = "songs_summary") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PowerampMetricBadge(
                                    text = "${baseList.size} ${section.title.uppercase()}",
                                    highlighted = baseList.isNotEmpty()
                                )
                                if (baseList.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                onShuffleTracks(baseList)
                                                onOpenNowPlaying()
                                            }
                                        ) {
                                            Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Shuffle", maxLines = 1)
                                        }
                                        Button(
                                            onClick = {
                                                onPlayLibraryTracks(baseList, 0)
                                                onOpenNowPlaying()
                                            }
                                        ) {
                                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Play All", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (baseList.isEmpty()) {
                        item(key = "songs_empty") {
                            AuralisEmptyStateCard(
                                icon = when (section) {
                                    LibraryBrowseSection.FAVORITES -> Icons.Outlined.FavoriteBorder
                                    else -> Icons.Outlined.MusicNote
                                },
                                title = "Nothing in ${section.title}",
                                subtitle = when (section) {
                                    LibraryBrowseSection.FAVORITES ->
                                        "No favorite songs yet. Tap the heart icon on any track to add it here."
                                    LibraryBrowseSection.RECENTLY_PLAYED ->
                                        "No recently played tracks recorded in this session yet."
                                    else ->
                                        "No tracks found. Tap the refresh icon to scan device music or folder icon to import files."
                                }
                            )
                        }
                    } else {
                        itemsIndexed(baseList, key = { idx, item -> "${section.name}_${idx}_${item.id}" }) { idx, item ->
                            LibraryTrackRow(
                                item = item,
                                isCurrent = item.id == currentTrack?.id,
                                isFav = item.id in library.favoriteTrackIds,
                                artworkManager = artworkManager,
                                artworkRevision = library.artworkRevision,
                                onPlay = {
                                    onPlayLibraryTracks(baseList, idx)
                                    onOpenNowPlaying()
                                },
                                onAddToQueue = { onAddToQueue(item) },
                                onToggleFavorite = { onToggleFavorite(item.id) },
                                onAddToPlaylist = { playlistPickerTargetTrack = item },
                                onFindArtwork = { onOpenArtworkFinder(item) }
                            )
                        }
                    }
                }

                LibraryBrowseSection.QUEUE -> {
                    item(key = "queue_summary") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PowerampMetricBadge(
                                text = "QUEUE · ${playback.queue.size} TRACKS",
                                highlighted = playback.queue.isNotEmpty()
                            )
                            if (playback.queue.isNotEmpty()) {
                                TextButton(onClick = onClearQueue) {
                                    Text("Clear Queue", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    if (playback.queue.isEmpty()) {
                        item(key = "queue_empty") {
                            AuralisEmptyStateCard(
                                icon = Icons.Outlined.LibraryMusic,
                                title = "Queue is Empty",
                                subtitle = "Play tracks from Songs, Albums, or Playlists to build your playback queue."
                            )
                        }
                    } else {
                        itemsIndexed(playback.queue, key = { idx, item -> "lib_q_${idx}_${item.id}" }) { idx, item ->
                            val isCurrent = idx == playback.currentIndex
                            val qArt = rememberTrackArtwork(
                                track = item,
                                artworkManager = artworkManager,
                                artworkRevision = library.artworkRevision,
                                maxDimensionPx = 140
                            )
                            Surface(
                                shape = RoundedCornerShape(cardRadius),
                                color = if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onPlayTrackAt(idx)
                                            onOpenNowPlaying()
                                        }
                                        .padding(vertical = 7.dp, horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "%02d".format(idx + 1),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    AlbumArtworkCover(
                                        track = item,
                                        resolvedArtwork = qArt,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.artist} · ${formatTrackDurationMs(item.durationMs)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveQueueItem(idx, idx - 1) },
                                        enabled = idx > 0,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Outlined.ArrowUpward,
                                            contentDescription = "Move up",
                                            tint = if (idx > 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveQueueItem(idx, idx + 1) },
                                        enabled = idx < playback.queue.lastIndex,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Outlined.ArrowDownward,
                                            contentDescription = "Move down",
                                            tint = if (idx < playback.queue.lastIndex) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveFromQueue(idx) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Remove from queue",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryBrowseSection.ALBUMS -> {
                    item(key = "albums_summary") {
                        PowerampMetricBadge(text = "${library.albums.size} ALBUMS", highlighted = library.albums.isNotEmpty())
                    }
                    if (library.albums.isEmpty()) {
                        item(key = "albums_empty") {
                            AuralisEmptyStateCard(
                                icon = Icons.Outlined.LibraryMusic,
                                title = "No Albums Indexed",
                                subtitle = "Scan your device music or open audio files to index albums."
                            )
                        }
                    } else {
                        itemsIndexed(library.albums, key = { _, album -> album.albumKey }) { _, album ->
                            val albumArt = rememberTrackArtwork(
                                track = album.representativeTrack,
                                artworkManager = artworkManager,
                                artworkRevision = library.artworkRevision,
                                maxDimensionPx = 220
                            )
                            Surface(
                                shape = RoundedCornerShape(cardRadius),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            setDrillFilter(LibraryDrillFilter.ByAlbum(album.albumKey, album.albumName))
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AlbumArtworkCover(
                                        track = album.representativeTrack,
                                        resolvedArtwork = albumArt,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.albumName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${album.artistName} · ${album.trackCount} track${if (album.trackCount == 1) "" else "s"}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(onClick = { onOpenArtworkFinder(album.representativeTrack) }) {
                                        Icon(Icons.Outlined.ImageSearch, contentDescription = "Find album cover")
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryBrowseSection.ARTISTS -> {
                    item(key = "artists_summary") {
                        PowerampMetricBadge(text = "${library.artists.size} ARTISTS", highlighted = library.artists.isNotEmpty())
                    }
                    if (library.artists.isEmpty()) {
                        item(key = "artists_empty") {
                            AuralisEmptyStateCard(
                                icon = Icons.Outlined.PersonOutline,
                                title = "No Artists Indexed",
                                subtitle = "Scan your device music or open audio files to view artists."
                            )
                        }
                    } else {
                        itemsIndexed(library.artists, key = { idx, artist -> "artist_${idx}_${artist.artistName}" }) { _, artist ->
                            Surface(
                                shape = RoundedCornerShape(cardRadius),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            setDrillFilter(
                                                LibraryDrillFilter.ByArtist(
                                                    artist.artistName.trim().lowercase(),
                                                    artist.artistName
                                                )
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Outlined.PersonOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(artist.artistName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${artist.albumCount} album(s) · ${artist.trackCount} track(s)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryBrowseSection.GENRES -> {
                    item(key = "genres_summary") {
                        PowerampMetricBadge(text = "${library.genres.size} GENRES", highlighted = library.genres.isNotEmpty())
                    }
                    if (library.genres.isEmpty()) {
                        item(key = "genres_empty") {
                            AuralisEmptyStateCard(
                                icon = Icons.Outlined.Category,
                                title = "No Genres Indexed",
                                subtitle = "Scan your device music or open audio files to view genres."
                            )
                        }
                    } else {
                        itemsIndexed(library.genres, key = { idx, genre -> "genre_${idx}_${genre.genreName}" }) { _, genre ->
                            Surface(
                                shape = RoundedCornerShape(cardRadius),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            setDrillFilter(
                                                LibraryDrillFilter.ByGenre(
                                                    genre.genreName.trim().lowercase(),
                                                    genre.genreName
                                                )
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Outlined.Category, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(genre.genreName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${genre.trackCount} track${if (genre.trackCount == 1) "" else "s"}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryBrowseSection.FOLDERS -> {
                    item(key = "folders_summary") {
                        PowerampMetricBadge(text = "${library.folders.size} FOLDERS", highlighted = library.folders.isNotEmpty())
                    }
                    if (library.folders.isEmpty()) {
                        item(key = "folders_empty") {
                            AuralisEmptyStateCard(
                                icon = Icons.Outlined.FolderOpen,
                                title = "No Folders Indexed",
                                subtitle = "Scan your device music or open audio files via SAF."
                            )
                        }
                    } else {
                        itemsIndexed(library.folders, key = { idx, folder -> "folder_${idx}_${folder.folderPath}_${folder.folderName}" }) { _, folder ->
                            Surface(
                                shape = RoundedCornerShape(cardRadius),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            setDrillFilter(
                                                LibraryDrillFilter.ByFolder(
                                                    folder.folderPath.ifBlank { folder.folderName },
                                                    folder.folderName
                                                )
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folder.folderName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${folder.trackCount} tracks · ${folder.folderPath.ifBlank { "SAF Storage" }}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryBrowseSection.PLAYLISTS -> {
                    item(key = "playlists_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PowerampMetricBadge(text = "${library.playlists.size} PLAYLISTS", highlighted = library.playlists.isNotEmpty())
                            Button(onClick = { showCreatePlaylistDialog = true }) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New Playlist", maxLines = 1)
                            }
                        }
                    }
                    if (library.playlists.isEmpty()) {
                        item(key = "playlists_empty") {
                            AuralisEmptyStateCard(
                                icon = Icons.Outlined.LibraryMusic,
                                title = "No Playlists Yet",
                                subtitle = "Create custom playlists to organize and queue your favorite tracks."
                            )
                        }
                    } else {
                        itemsIndexed(library.playlists, key = { _, pl -> pl.id }) { _, pl ->
                            Surface(
                                shape = RoundedCornerShape(cardRadius),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            setDrillFilter(LibraryDrillFilter.ByPlaylist(pl.id, pl.name))
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column {
                                            Text(pl.name, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${pl.trackIds.size} track(s)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(onClick = { pendingDeletePlaylist = pl }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete playlist",
                                            tint = MaterialTheme.colorScheme.error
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
                else -> Unit
            }
        }
    }

    if (uiState.artworkSearch.targetTrack != null) {
        ArtworkFinderDialog(
            searchState = uiState.artworkSearch,
            onDismiss = onCloseArtworkFinder,
            onUpdateFields = onUpdateArtworkSearchFields,
            onSearchOnline = onSearchOnlineArtwork,
            onSelectCandidate = onSelectArtworkCandidate,
            onApplySelected = onDownloadAndApplyArtwork,
            onAssignLocalImage = onAssignLocalArtworkUri,
            onRemoveArtwork = onRemoveAssignedArtwork
        )
    }

    pendingDeletePlaylist?.let { targetPl ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlaylist = null },
            title = { Text("Delete Playlist?") },
            text = { Text("Remove \"${targetPl.name}\" (${targetPl.trackIds.size} tracks)? Audio files on your device will not be deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlaylist(targetPl.id)
                        pendingDeletePlaylist = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlaylist = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Create Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Playlist Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreatePlaylist(newPlaylistName, currentTrack?.let { listOf(it.id) } ?: emptyList())
                        newPlaylistName = ""
                        showCreatePlaylistDialog = false
                    },
                    enabled = newPlaylistName.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val targetForPlaylist = playlistPickerTargetTrack
    if (targetForPlaylist != null) {
        AlertDialog(
            onDismissRequest = { playlistPickerTargetTrack = null },
            title = { Text("Add to Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (library.playlists.isEmpty()) {
                        Text("No playlists yet. Create one first.")
                    } else {
                        library.playlists.forEach { pl ->
                            OutlinedButton(
                                onClick = {
                                    onAddTrackToPlaylist(pl.id, targetForPlaylist.id)
                                    playlistPickerTargetTrack = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(pl.name, maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    playlistPickerTargetTrack = null
                    showCreatePlaylistDialog = true
                }) {
                    Text("New Playlist")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistPickerTargetTrack = null }) {
                    Text("Close")
                }
            }
        )
    }
}
