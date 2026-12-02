package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.LibraryMusic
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.LibrarySortOrder
import com.auralis.audio.domain.model.LibraryTab
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.ArtworkFinderDialog
import com.auralis.audio.ui.components.LibraryTrackRow
import com.auralis.audio.ui.components.SectionSurfaceCard
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.viewmodel.AuralisUiState

enum class LibraryBrowseSection(val title: String, val mappedTab: LibraryTab) {
    SONGS("Songs", LibraryTab.SONGS),
    ALBUMS("Albums", LibraryTab.ALBUMS),
    ARTISTS("Artists", LibraryTab.ARTISTS),
    FOLDERS("Folders", LibraryTab.FOLDERS),
    PLAYLISTS("Playlists", LibraryTab.PLAYLISTS),
    FAVORITES("Favorites", LibraryTab.FAVORITES)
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val library = uiState.library
    val currentTrack = uiState.playback.currentTrack

    var drillKind by rememberSaveable(section) { mutableStateOf("") }
    var drillKey by rememberSaveable(section) { mutableStateOf("") }
    var drillLabel by rememberSaveable(section) { mutableStateOf("") }
    var selectedGenreFilter by rememberSaveable(section) { mutableStateOf<String?>(null) }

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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "library_toolbar") {
            SectionSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (LocalMusicScanner.hasAudioPermission(context)) {
                                onScanDeviceMusic()
                            } else {
                                permissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
                            }
                        },
                        enabled = !library.isScanning,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (library.isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan Device", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Files", maxLines = 1)
                    }
                }

                library.lastScanMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = library.searchQuery,
                    onValueChange = onUpdateSearchQuery,
                    placeholder = { Text("Search ${section.title.lowercase()}, artists, albums...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (library.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onUpdateSearchQuery("") }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (section == LibraryBrowseSection.SONGS || section == LibraryBrowseSection.FAVORITES || activeDrill !is LibraryDrillFilter.None) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sort:",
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

                if (section == LibraryBrowseSection.SONGS && activeDrill is LibraryDrillFilter.None && library.genres.size > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedGenreFilter == null,
                            onClick = { selectedGenreFilter = null },
                            label = { Text("All Genres", maxLines = 1) }
                        )
                        library.genres.forEach { genre ->
                            val key = genre.genreName.trim().lowercase()
                            FilterChip(
                                selected = selectedGenreFilter == key,
                                onClick = {
                                    selectedGenreFilter = if (selectedGenreFilter == key) null else key
                                },
                                label = { Text(genre.genreName, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }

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
                SectionSurfaceCard {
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
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${drillTracks.size} track${if (drillTracks.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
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
                    SectionSurfaceCard {
                        Text(
                            text = "No tracks match the current filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                LibraryBrowseSection.SONGS, LibraryBrowseSection.FAVORITES -> {
                    val baseList = if (section == LibraryBrowseSection.FAVORITES) {
                        library.filteredSortedTracks.filter { it.id in library.favoriteTrackIds }
                    } else if (selectedGenreFilter != null) {
                        library.filteredSortedTracks.filter {
                            it.genre.trim().ifBlank { "Unknown Genre" }.lowercase() == selectedGenreFilter
                        }
                    } else {
                        library.filteredSortedTracks
                    }

                    item(key = "songs_summary") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${baseList.size} ${if (section == LibraryBrowseSection.FAVORITES) "favorite" else "track"}${if (baseList.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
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

                    if (baseList.isEmpty()) {
                        item(key = "songs_empty") {
                            SectionSurfaceCard {
                                Text(
                                    text = if (section == LibraryBrowseSection.FAVORITES) {
                                        "No favorite songs yet. Tap the heart icon on any track to add it here."
                                    } else {
                                        "No tracks found. Tap Scan Device or Add Files to import music."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        itemsIndexed(baseList, key = { _, item -> item.id }) { idx, item ->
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

                LibraryBrowseSection.ALBUMS -> {
                    item(key = "albums_summary") {
                        Text(
                            text = "${library.albums.size} Album${if (library.albums.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    if (library.albums.isEmpty()) {
                        item(key = "albums_empty") {
                            SectionSurfaceCard {
                                Text(
                                    text = "No albums indexed yet. Scan your device music or open audio files.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.32f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            setDrillFilter(LibraryDrillFilter.ByAlbum(album.albumKey, album.albumName))
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AlbumArtworkCover(
                                        track = album.representativeTrack,
                                        resolvedArtwork = albumArt,
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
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
                        Text(
                            text = "${library.artists.size} Artist${if (library.artists.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    if (library.artists.isEmpty()) {
                        item(key = "artists_empty") {
                            SectionSurfaceCard {
                                Text(
                                    text = "No artists indexed yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        itemsIndexed(library.artists, key = { idx, artist -> "artist_${idx}_${artist.artistName}" }) { _, artist ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.32f))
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
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Outlined.PersonOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(artist.artistName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${artist.albumCount} album(s) · ${artist.trackCount} track(s)",
                                            style = MaterialTheme.typography.bodySmall,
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
                        Text(
                            text = "${library.folders.size} Folder${if (library.folders.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    if (library.folders.isEmpty()) {
                        item(key = "folders_empty") {
                            SectionSurfaceCard {
                                Text(
                                    text = "No folders indexed yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        itemsIndexed(library.folders, key = { idx, folder -> "folder_${idx}_${folder.folderPath}_${folder.folderName}" }) { _, folder ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.32f))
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
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folder.folderName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${folder.trackCount} tracks · ${folder.folderPath.ifBlank { "SAF Storage" }}",
                                            style = MaterialTheme.typography.bodySmall,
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
                            Text(
                                text = "Playlists (${library.playlists.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Button(onClick = { showCreatePlaylistDialog = true }) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New Playlist", maxLines = 1)
                            }
                        }
                    }
                    if (library.playlists.isEmpty()) {
                        item(key = "playlists_empty") {
                            SectionSurfaceCard {
                                Text(
                                    text = "Create custom playlists to organize your favorite tracks.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        itemsIndexed(library.playlists, key = { _, pl -> pl.id }) { _, pl ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.32f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            setDrillFilter(LibraryDrillFilter.ByPlaylist(pl.id, pl.name))
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column {
                                            Text(pl.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${pl.trackIds.size} track(s)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeletePlaylist(pl.id) }) {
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
