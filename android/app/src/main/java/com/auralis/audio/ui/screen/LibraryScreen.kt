package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioAlbum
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
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.formatTrackDurationMs
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.AuralisArtworkPlayBadge
import com.auralis.audio.ui.design.AuralisEmptyStateCard
import com.auralis.audio.ui.design.AuralisFilterPill
import com.auralis.audio.ui.design.AuralisSectionSlotWrapper
import com.auralis.audio.ui.design.AuralisSpacing
import com.auralis.audio.ui.design.AuralisStyledSurface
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

private fun LibraryBrowseSection.icon(): ImageVector = when (this) {
    LibraryBrowseSection.SONGS -> Icons.Outlined.MusicNote
    LibraryBrowseSection.ALBUMS -> Icons.Outlined.Album
    LibraryBrowseSection.ARTISTS -> Icons.Outlined.PersonOutline
    LibraryBrowseSection.GENRES -> Icons.Outlined.Category
    LibraryBrowseSection.FOLDERS -> Icons.Outlined.FolderOpen
    LibraryBrowseSection.PLAYLISTS -> Icons.Outlined.LibraryMusic
    LibraryBrowseSection.FAVORITES -> Icons.Outlined.Favorite
    LibraryBrowseSection.RECENTLY_PLAYED -> Icons.Outlined.History
    LibraryBrowseSection.RECENTLY_ADDED -> Icons.Outlined.NewReleases
    LibraryBrowseSection.QUEUE -> Icons.AutoMirrored.Outlined.QueueMusic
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
    onToggleWeakArtworkMatches: () -> Unit = {},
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
    val surfaceAlpha = uiConfig.colors.surfaceAlpha.coerceIn(0.35f, 1.0f)
    val searchFieldRadius = (uiConfig.componentStyle.cornerRadiusDp * 0.72f).coerceIn(8f, 18f).dp

    var drillKind by rememberSaveable(section) { mutableStateOf("") }
    var drillKey by rememberSaveable(section) { mutableStateOf("") }
    var drillLabel by rememberSaveable(section) { mutableStateOf("") }
    var albumsGridView by rememberSaveable { mutableStateOf(true) }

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

    val triggerScan: () -> Unit = {
        if (LocalMusicScanner.hasAudioPermission(context)) {
            onScanDeviceMusic()
        } else {
            permissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
        }
    }
    val triggerOpenFiles: () -> Unit = { audioPicker.launch(arrayOf("audio/*")) }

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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp
        val horizontalGutter = if (isWide) AuralisSpacing.xl else AuralisSpacing.lg
        val albumColumns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = AuralisSpacing.md),
            verticalArrangement = Arrangement.spacedBy(if (uiConfig.componentStyle.compactDensity) 8.dp else 10.dp)
        ) {
            item(key = "library_hero_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalGutter, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "YOUR COLLECTION",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeDrill is LibraryDrillFilter.None) section.title else drillLabel,
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (activeDrill is LibraryDrillFilter.None) {
                                    when (section) {
                                        LibraryBrowseSection.SONGS -> "Browse, search and organize every track"
                                        LibraryBrowseSection.ALBUMS -> "Explore albums and their track collections"
                                        LibraryBrowseSection.ARTISTS -> "Discover music by artist"
                                        LibraryBrowseSection.GENRES -> "Find a sound for every mood"
                                        LibraryBrowseSection.FOLDERS -> "Browse music by device folder"
                                        LibraryBrowseSection.PLAYLISTS -> "Your personal mixes and playlists"
                                        LibraryBrowseSection.FAVORITES -> "The tracks you have saved"
                                        LibraryBrowseSection.RECENTLY_PLAYED -> "Pick up where your listening left off"
                                        LibraryBrowseSection.RECENTLY_ADDED -> "The newest music in your library"
                                        LibraryBrowseSection.QUEUE -> "Manage what plays next"
                                    }
                                } else {
                                    "Explore tracks in this collection"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.LibraryMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
            item(key = "library_collection_metrics") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalGutter),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(
                        Triple("SONGS", library.tracks.size, LibraryBrowseSection.SONGS),
                        Triple("ALBUMS", library.albums.size, LibraryBrowseSection.ALBUMS),
                        Triple("ARTISTS", library.artists.size, LibraryBrowseSection.ARTISTS)
                    ).forEach { (label, count, targetSection) ->
                        val selected = section == targetSection && activeDrill is LibraryDrillFilter.None
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    setDrillFilter(LibraryDrillFilter.None)
                                    onSwitchLibrarySection(targetSection)
                                },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                            },
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = if (selected) 0.48f else 0.18f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1
                                )
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
            val showQuickActions = libLayout.isVisible(UiComponentId.LIB_QUICK_ACTIONS)
            libLayout.slots.forEach { slot ->
                when (slot.componentId) {
                    UiComponentId.LIB_CATEGORY_TABS -> if (slot.visible) {
                        item(key = "library_category_strip") {
                            AuralisSectionSlotWrapper(slot = slot) {
                                val categoryRowState = rememberLazyListState()
                                LazyRow(
                                    state = categoryRowState,
                                    flingBehavior = rememberSnapFlingBehavior(lazyListState = categoryRowState),
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = horizontalGutter),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(LibraryBrowseSection.entries, key = { it.name }) { cat ->
                                        val selected = cat == section && activeDrill is LibraryDrillFilter.None
                                        val countBadge = when (cat) {
                                            LibraryBrowseSection.SONGS -> if (library.tracks.isNotEmpty()) "${library.tracks.size}" else null
                                            LibraryBrowseSection.ALBUMS -> if (library.albums.isNotEmpty()) "${library.albums.size}" else null
                                            LibraryBrowseSection.ARTISTS -> if (library.artists.isNotEmpty()) "${library.artists.size}" else null
                                            LibraryBrowseSection.PLAYLISTS -> if (library.playlists.isNotEmpty()) "${library.playlists.size}" else null
                                            LibraryBrowseSection.FAVORITES -> if (library.favoriteTrackIds.isNotEmpty()) "${library.favoriteTrackIds.size}" else null
                                            LibraryBrowseSection.QUEUE -> if (playback.queue.isNotEmpty()) "${playback.queue.size}" else null
                                            else -> null
                                        }
                                        AuralisFilterPill(
                                            label = cat.title,
                                            selected = selected,
                                            onClick = {
                                                setDrillFilter(LibraryDrillFilter.None)
                                                onSwitchLibrarySection(cat)
                                            },
                                            leadingIcon = cat.icon(),
                                            countBadge = countBadge
                                        )
                                    }
                                }
                            }
                        }
                    }

                    UiComponentId.LIB_SEARCH_AND_SORT -> if (slot.visible) {
                        item(key = "library_toolbar") {
                            AuralisSectionSlotWrapper(slot = slot) {
                                AuralisStyledSurface(
                                    modifier = Modifier.padding(horizontal = horizontalGutter),
                                    contentPadding = 12.dp
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = library.searchQuery,
                                            onValueChange = onUpdateSearchQuery,
                                            placeholder = {
                                                Text(
                                                    text = "Search ${section.title.lowercase()}...",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Search,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            trailingIcon = {
                                                if (library.searchQuery.isNotEmpty()) {
                                                    IconButton(onClick = { onUpdateSearchQuery("") }) {
                                                        Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(searchFieldRadius),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                                                unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.42f),
                                                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = triggerScan,
                                                enabled = !library.isScanning,
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                                            ) {
                                                if (library.isScanning) {
                                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                                } else {
                                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                                }
                                                Spacer(modifier = Modifier.width(7.dp))
                                                Text(if (library.isScanning) "Scanning…" else "Scan device")
                                            }
                                            OutlinedButton(
                                                onClick = triggerOpenFiles,
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                                            ) {
                                                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                                                Spacer(modifier = Modifier.width(7.dp))
                                                Text("Import audio")
                                            }
                                        }
                                    }

                                    library.lastScanMessage?.let { msg ->
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    if (section == LibraryBrowseSection.SONGS ||
                                        section == LibraryBrowseSection.FAVORITES ||
                                        activeDrill !is LibraryDrillFilter.None
                                    ) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.Sort,
                                                contentDescription = "Sort order",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            LibrarySortOrder.entries.forEach { order ->
                                                AuralisFilterPill(
                                                    label = order.label,
                                                    selected = library.sortOrder == order,
                                                    onClick = { onSelectSortOrder(order) }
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
                                    onCustomize = onOpenCustomizeFeatures,
                                    horizontalPadding = horizontalGutter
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
                                val leadTrack = drillTracks.firstOrNull()
                                val drillAlbumArt = if (activeDrill is LibraryDrillFilter.ByAlbum && leadTrack != null) {
                                    rememberTrackArtwork(
                                        track = leadTrack,
                                        artworkManager = artworkManager,
                                        artworkRevision = library.artworkRevision,
                                        maxDimensionPx = 220
                                    )
                                } else {
                                    null
                                }
                                AuralisStyledSurface(
                                    modifier = Modifier.padding(horizontal = horizontalGutter),
                                    highlighted = true,
                                    contentPadding = 12.dp
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        IconButton(
                                            onClick = { setDrillFilter(LibraryDrillFilter.None) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                        }
                                        if (activeDrill is LibraryDrillFilter.ByAlbum && leadTrack != null) {
                                            AlbumArtworkCover(
                                                track = leadTrack,
                                                resolvedArtwork = drillAlbumArt,
                                                modifier = Modifier
                                                    .size(52.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = when (activeDrill) {
                                                        is LibraryDrillFilter.ByArtist -> Icons.Outlined.PersonOutline
                                                        is LibraryDrillFilter.ByGenre -> Icons.Outlined.Category
                                                        is LibraryDrillFilter.ByFolder -> Icons.Outlined.FolderOpen
                                                        is LibraryDrillFilter.ByPlaylist -> Icons.Outlined.LibraryMusic
                                                        else -> Icons.Outlined.Album
                                                    },
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = activeLabel,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${drillTracks.size} track${if (drillTracks.size == 1) "" else "s"}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (activeDrill is LibraryDrillFilter.ByAlbum && leadTrack != null) {
                                            IconButton(
                                                onClick = { onOpenArtworkFinder(leadTrack) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ImageSearch,
                                                    contentDescription = "Find album cover",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    if (drillTracks.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    onPlayLibraryTracks(drillTracks, 0)
                                                    onOpenNowPlaying()
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Play All", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onShuffleTracks(drillTracks)
                                                    onOpenNowPlaying()
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Shuffle", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
                                        subtitle = "No tracks match the active filter.",
                                        modifier = Modifier.padding(horizontal = horizontalGutter)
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
                                        modifier = Modifier.padding(horizontal = horizontalGutter),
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
                                                    .padding(horizontal = horizontalGutter),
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
                                                            },
                                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                        ) {
                                                            Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("Shuffle", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                                        }
                                                        Button(
                                                            onClick = {
                                                                onPlayLibraryTracks(baseList, 0)
                                                                onOpenNowPlaying()
                                                            },
                                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                                        ) {
                                                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("Play All", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (baseList.isEmpty()) {
                                        item(key = "songs_empty") {
                                            val canScan = section == LibraryBrowseSection.SONGS ||
                                                section == LibraryBrowseSection.RECENTLY_ADDED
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
                                                        "Scan your device music folders or open local audio files to populate your library."
                                                },
                                                primaryActionLabel = if (canScan) "Scan Music" else null,
                                                onPrimaryAction = if (canScan) triggerScan else null,
                                                secondaryActionLabel = if (canScan) "Open Files" else null,
                                                onSecondaryAction = if (canScan) triggerOpenFiles else null,
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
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
                                                onFindArtwork = { onOpenArtworkFinder(item) },
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    }
                                }

                                LibraryBrowseSection.QUEUE -> {
                                    item(key = "queue_summary") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = horizontalGutter),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PowerampMetricBadge(
                                                text = "QUEUE · ${playback.queue.size} TRACKS",
                                                highlighted = playback.queue.isNotEmpty()
                                            )
                                            if (playback.queue.isNotEmpty()) {
                                                TextButton(onClick = onClearQueue) {
                                                    Text(
                                                        text = "Clear Queue",
                                                        color = MaterialTheme.colorScheme.error,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (playback.queue.isEmpty()) {
                                        item(key = "queue_empty") {
                                            AuralisEmptyStateCard(
                                                icon = Icons.Outlined.LibraryMusic,
                                                title = "Queue is Empty",
                                                subtitle = "Play tracks from Songs, Albums, or Playlists to build your playback queue.",
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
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
                                                modifier = Modifier.padding(horizontal = horizontalGutter),
                                                shape = RoundedCornerShape(cardRadius),
                                                color = if (isCurrent) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                } else {
                                                    MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha)
                                                },
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)
                                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.36f)
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            onPlayTrackAt(idx)
                                                            onOpenNowPlaying()
                                                        }
                                                        .padding(vertical = 8.dp, horizontal = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = "%02d".format(idx + 1),
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    AlbumArtworkCover(
                                                        track = item,
                                                        resolvedArtwork = qArt,
                                                        modifier = Modifier
                                                            .size(42.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = item.title,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${item.artist} · ${formatTrackDurationMs(item.durationMs)}",
                                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    var queueActionsExpanded by remember(item.id) { mutableStateOf(false) }
                                                    Box {
                                                        IconButton(
                                                            onClick = { queueActionsExpanded = true },
                                                            modifier = Modifier.minimumInteractiveComponentSize()
                                                        ) {
                                                            Icon(
                                                                Icons.Outlined.MoreVert,
                                                                contentDescription = "Queue item actions",
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        DropdownMenu(
                                                            expanded = queueActionsExpanded,
                                                            onDismissRequest = { queueActionsExpanded = false }
                                                        ) {
                                                            DropdownMenuItem(
                                                                text = { Text("Move up") },
                                                                leadingIcon = { Icon(Icons.Outlined.ArrowUpward, contentDescription = null) },
                                                                enabled = idx > 0,
                                                                onClick = {
                                                                    queueActionsExpanded = false
                                                                    onMoveQueueItem(idx, idx - 1)
                                                                }
                                                            )
                                                            DropdownMenuItem(
                                                                text = { Text("Move down") },
                                                                leadingIcon = { Icon(Icons.Outlined.ArrowDownward, contentDescription = null) },
                                                                enabled = idx < playback.queue.lastIndex,
                                                                onClick = {
                                                                    queueActionsExpanded = false
                                                                    onMoveQueueItem(idx, idx + 1)
                                                                }
                                                            )
                                                            DropdownMenuItem(
                                                                text = { Text("Remove from queue") },
                                                                leadingIcon = { Icon(Icons.Outlined.Close, contentDescription = null) },
                                                                onClick = {
                                                                    queueActionsExpanded = false
                                                                    onRemoveFromQueue(idx)
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                LibraryBrowseSection.ALBUMS -> {
                                    item(key = "albums_summary") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = horizontalGutter),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PowerampMetricBadge(
                                                text = "${library.albums.size} ALBUMS",
                                                highlighted = library.albums.isNotEmpty()
                                            )
                                            if (library.albums.isNotEmpty()) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    AuralisFilterPill(
                                                        label = if (albumsGridView) "Grid" else "List",
                                                        selected = true,
                                                        onClick = { albumsGridView = !albumsGridView },
                                                        leadingIcon = if (albumsGridView) {
                                                            Icons.Outlined.GridView
                                                        } else {
                                                            Icons.AutoMirrored.Outlined.ViewList
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (library.albums.isEmpty()) {
                                        item(key = "albums_empty") {
                                            AuralisEmptyStateCard(
                                                icon = Icons.Outlined.Album,
                                                title = "No Albums Indexed",
                                                subtitle = "Scan your device music or open audio files to organize your albums.",
                                                primaryActionLabel = "Scan Music",
                                                onPrimaryAction = triggerScan,
                                                secondaryActionLabel = "Open Files",
                                                onSecondaryAction = triggerOpenFiles,
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    } else if (albumsGridView) {
                                        val chunkedAlbums = library.albums.chunked(albumColumns)
                                        itemsIndexed(
                                            chunkedAlbums,
                                            key = { rowIdx, rowAlbums -> "album_row_${rowIdx}_${rowAlbums.first().albumKey}" }
                                        ) { _, rowAlbums ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = horizontalGutter),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                rowAlbums.forEach { album ->
                                                    LibraryAlbumGridCard(
                                                        album = album,
                                                        cardRadius = cardRadius,
                                                        surfaceAlpha = surfaceAlpha,
                                                        artworkManager = artworkManager,
                                                        artworkRevision = library.artworkRevision,
                                                        onOpenAlbum = {
                                                            setDrillFilter(LibraryDrillFilter.ByAlbum(album.albumKey, album.albumName))
                                                        },
                                                        onPlayAlbum = {
                                                            val albumTracks = library.tracks.filter { it.albumKey == album.albumKey }
                                                            if (albumTracks.isNotEmpty()) {
                                                                onPlayLibraryTracks(albumTracks, 0)
                                                                onOpenNowPlaying()
                                                            }
                                                        },
                                                        onFindArtwork = { onOpenArtworkFinder(album.representativeTrack) },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                                repeat(albumColumns - rowAlbums.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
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
                                                modifier = Modifier.padding(horizontal = horizontalGutter),
                                                shape = RoundedCornerShape(cardRadius),
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                                border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.18f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                )
            )
        )
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            setDrillFilter(LibraryDrillFilter.ByAlbum(album.albumKey, album.albumName))
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(9.dp),
                                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                                        color = MaterialTheme.colorScheme.surfaceVariant
                                                    ) {
                                                        AlbumArtworkCover(
                                                            track = album.representativeTrack,
                                                            resolvedArtwork = albumArt,
                                                            modifier = Modifier
                                                                .size(54.dp)
                                                                .clip(RoundedCornerShape(9.dp))
                                                        )
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = album.albumName,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${album.artistName} · ${album.trackCount} track${if (album.trackCount == 1) "" else "s"}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { onOpenArtworkFinder(album.representativeTrack) },
                                                        modifier = Modifier.minimumInteractiveComponentSize()
                                                    ) {
                                                        Icon(Icons.Outlined.ImageSearch, contentDescription = "Find album cover")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                LibraryBrowseSection.ARTISTS -> {
                                    item(key = "artists_summary") {
                                        Box(modifier = Modifier.padding(horizontal = horizontalGutter)) {
                                            PowerampMetricBadge(text = "${library.artists.size} ARTISTS", highlighted = library.artists.isNotEmpty())
                                        }
                                    }
                                    if (library.artists.isEmpty()) {
                                        item(key = "artists_empty") {
                                            AuralisEmptyStateCard(
                                                icon = Icons.Outlined.PersonOutline,
                                                title = "No Artists Indexed",
                                                subtitle = "Scan your device music or open audio files to view artists.",
                                                primaryActionLabel = "Scan Music",
                                                onPrimaryAction = triggerScan,
                                                secondaryActionLabel = "Open Files",
                                                onSecondaryAction = triggerOpenFiles,
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    } else {
                                        itemsIndexed(library.artists, key = { idx, artist -> "artist_${idx}_${artist.artistName}" }) { _, artist ->
                                            LibraryCategoryRowCard(
                                                title = artist.artistName,
                                                subtitle = "${artist.albumCount} album(s) · ${artist.trackCount} track(s)",
                                                icon = Icons.Outlined.PersonOutline,
                                                cardRadius = cardRadius,
                                                surfaceAlpha = surfaceAlpha,
                                                onClick = {
                                                    setDrillFilter(
                                                        LibraryDrillFilter.ByArtist(
                                                            artist.artistName.trim().lowercase(),
                                                            artist.artistName
                                                        )
                                                    )
                                                },
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    }
                                }

                                LibraryBrowseSection.GENRES -> {
                                    item(key = "genres_summary") {
                                        Box(modifier = Modifier.padding(horizontal = horizontalGutter)) {
                                            PowerampMetricBadge(text = "${library.genres.size} GENRES", highlighted = library.genres.isNotEmpty())
                                        }
                                    }
                                    if (library.genres.isEmpty()) {
                                        item(key = "genres_empty") {
                                            AuralisEmptyStateCard(
                                                icon = Icons.Outlined.Category,
                                                title = "No Genres Indexed",
                                                subtitle = "Scan your device music or open audio files to view genres.",
                                                primaryActionLabel = "Scan Music",
                                                onPrimaryAction = triggerScan,
                                                secondaryActionLabel = "Open Files",
                                                onSecondaryAction = triggerOpenFiles,
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    } else {
                                        itemsIndexed(library.genres, key = { idx, genre -> "genre_${idx}_${genre.genreName}" }) { _, genre ->
                                            LibraryCategoryRowCard(
                                                title = genre.genreName,
                                                subtitle = "${genre.trackCount} track${if (genre.trackCount == 1) "" else "s"}",
                                                icon = Icons.Outlined.Category,
                                                cardRadius = cardRadius,
                                                surfaceAlpha = surfaceAlpha,
                                                onClick = {
                                                    setDrillFilter(
                                                        LibraryDrillFilter.ByGenre(
                                                            genre.genreName.trim().lowercase(),
                                                            genre.genreName
                                                        )
                                                    )
                                                },
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    }
                                }

                                LibraryBrowseSection.FOLDERS -> {
                                    item(key = "folders_summary") {
                                        Box(modifier = Modifier.padding(horizontal = horizontalGutter)) {
                                            PowerampMetricBadge(text = "${library.folders.size} FOLDERS", highlighted = library.folders.isNotEmpty())
                                        }
                                    }
                                    if (library.folders.isEmpty()) {
                                        item(key = "folders_empty") {
                                            AuralisEmptyStateCard(
                                                icon = Icons.Outlined.FolderOpen,
                                                title = "No Folders Indexed",
                                                subtitle = "Scan your device music or open audio files via SAF.",
                                                primaryActionLabel = "Scan Music",
                                                onPrimaryAction = triggerScan,
                                                secondaryActionLabel = "Open Files",
                                                onSecondaryAction = triggerOpenFiles,
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    } else {
                                        itemsIndexed(library.folders, key = { idx, folder -> "folder_${idx}_${folder.folderPath}_${folder.folderName}" }) { _, folder ->
                                            LibraryCategoryRowCard(
                                                title = folder.folderName,
                                                subtitle = "${folder.trackCount} tracks · ${folder.folderPath.ifBlank { "SAF Storage" }}",
                                                icon = Icons.Outlined.FolderOpen,
                                                cardRadius = cardRadius,
                                                surfaceAlpha = surfaceAlpha,
                                                onClick = {
                                                    setDrillFilter(
                                                        LibraryDrillFilter.ByFolder(
                                                            folder.folderPath.ifBlank { folder.folderName },
                                                            folder.folderName
                                                        )
                                                    )
                                                },
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    }
                                }

                                LibraryBrowseSection.PLAYLISTS -> {
                                    item(key = "playlists_header") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = horizontalGutter),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PowerampMetricBadge(text = "${library.playlists.size} PLAYLISTS", highlighted = library.playlists.isNotEmpty())
                                            Button(onClick = { showCreatePlaylistDialog = true }) {
                                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("New Playlist", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    if (library.playlists.isEmpty()) {
                                        item(key = "playlists_empty") {
                                            AuralisEmptyStateCard(
                                                icon = Icons.Outlined.LibraryMusic,
                                                title = "No Playlists Yet",
                                                subtitle = "Create custom playlists to organize and queue your favorite tracks.",
                                                primaryActionLabel = "New Playlist",
                                                onPrimaryAction = { showCreatePlaylistDialog = true },
                                                modifier = Modifier.padding(horizontal = horizontalGutter)
                                            )
                                        }
                                    } else {
                                        itemsIndexed(library.playlists, key = { _, pl -> pl.id }) { _, pl ->
                                            val leadTrack = pl.trackIds.firstOrNull()?.let { id -> library.tracks.find { it.id == id } }
                                            val leadArt = rememberTrackArtwork(
                                                track = leadTrack,
                                                artworkManager = artworkManager,
                                                artworkRevision = library.artworkRevision,
                                                maxDimensionPx = 160
                                            )
                                            Surface(
                                                modifier = Modifier.padding(horizontal = horizontalGutter),
                                                shape = RoundedCornerShape(cardRadius),
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                                border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.18f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                )
            )
        )
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            setDrillFilter(LibraryDrillFilter.ByPlaylist(pl.id, pl.name))
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        if (leadTrack != null) {
                                                            AlbumArtworkCover(
                                                                track = leadTrack,
                                                                resolvedArtwork = leadArt,
                                                                modifier = Modifier
                                                                    .size(46.dp)
                                                                    .clip(RoundedCornerShape(9.dp))
                                                            )
                                                        } else {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(46.dp)
                                                                    .clip(RoundedCornerShape(9.dp))
                                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Outlined.LibraryMusic,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(21.dp)
                                                                )
                                                            }
                                                        }
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = pl.name,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "${pl.trackIds.size} track${if (pl.trackIds.size == 1) "" else "s"}",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = { pendingDeletePlaylist = pl },
                                                        modifier = Modifier.minimumInteractiveComponentSize()
                                                    ) {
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
            onRemoveArtwork = onRemoveAssignedArtwork,
            onToggleWeakMatches = onToggleWeakArtworkMatches,
            artworkManager = artworkManager,
            artworkRevision = uiState.library.artworkRevision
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

@Composable
private fun LibraryAlbumGridCard(
    album: AudioAlbum,
    cardRadius: Dp,
    surfaceAlpha: Float,
    artworkManager: AlbumArtworkManager,
    artworkRevision: Long,
    onOpenAlbum: () -> Unit,
    onPlayAlbum: () -> Unit,
    onFindArtwork: () -> Unit,
    modifier: Modifier = Modifier
) {
    val albumArt = rememberTrackArtwork(
        track = album.representativeTrack,
        artworkManager = artworkManager,
        artworkRevision = artworkRevision,
        maxDimensionPx = 320
    )
    val artRadius = (cardRadius.value * 0.72f).coerceIn(6f, 16f).dp
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .clickable(onClick = onOpenAlbum),
        shape = RoundedCornerShape(cardRadius),
        color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.18f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                )
            )
        )
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(artRadius))
            ) {
                AlbumArtworkCover(
                    track = album.representativeTrack,
                    resolvedArtwork = albumArt,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .clickable(onClick = onFindArtwork),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ImageSearch,
                        contentDescription = "Find album cover",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
                AuralisArtworkPlayBadge(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clickable(onClick = onPlayAlbum),
                    sizeDp = 28.dp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = album.albumName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${album.artistName} · ${album.trackCount} track${if (album.trackCount == 1) "" else "s"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryCategoryRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    cardRadius: Dp,
    surfaceAlpha: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(cardRadius),
        color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.18f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                )
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 58.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
