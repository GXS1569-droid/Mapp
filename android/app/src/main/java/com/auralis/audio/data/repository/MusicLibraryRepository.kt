package com.auralis.audio.data.repository

import android.content.Context
import android.net.Uri
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.artwork.OnlineArtworkRepository
import com.auralis.audio.data.local.db.FavoriteTrackEntity
import com.auralis.audio.data.local.db.LibraryDao
import com.auralis.audio.data.local.db.PlaylistEntity
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioAlbum
import com.auralis.audio.domain.model.AudioArtist
import com.auralis.audio.domain.model.AudioFolder
import com.auralis.audio.domain.model.AudioGenre
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.LibrarySortOrder
import com.auralis.audio.domain.model.LibraryTab
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.domain.model.UserPlaylist
import com.auralis.audio.playback.AudioTrackResolver
import com.auralis.audio.playback.LocalMusicScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.UUID

data class LibraryState(
    val tracks: List<AudioTrack> = emptyList(),
    val favoriteTrackIds: Set<String> = emptySet(),
    val recentlyPlayedIds: List<String> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val selectedTab: LibraryTab = LibraryTab.SONGS,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.TITLE,
    val searchQuery: String = "",
    val isScanning: Boolean = false,
    val lastScanMessage: String? = null,
    val artworkRevision: Long = 0L
) {
    val filteredSortedTracks: List<AudioTrack>
        get() {
            val q = searchQuery.trim().lowercase()
            val base = tracks.filter { t ->
                val matchesTab = when (selectedTab) {
                    LibraryTab.FAVORITES -> t.id in favoriteTrackIds
                    LibraryTab.RECENT -> t.id in recentlyPlayedIds
                    else -> true
                }
                val matchesQuery = q.isEmpty() ||
                    t.title.lowercase().contains(q) ||
                    t.artist.lowercase().contains(q) ||
                    t.album.lowercase().contains(q) ||
                    t.genre.lowercase().contains(q) ||
                    t.folderName.lowercase().contains(q)
                matchesTab && matchesQuery
            }
            if (selectedTab == LibraryTab.RECENT) {
                val orderMap = recentlyPlayedIds.withIndex().associate { it.value to it.index }
                return base.sortedBy { orderMap[it.id] ?: Int.MAX_VALUE }
            }
            return when (sortOrder) {
                LibrarySortOrder.TITLE -> base.sortedBy { it.title.lowercase() }
                LibrarySortOrder.ARTIST -> base.sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.title.lowercase() }))
                LibrarySortOrder.ALBUM -> base.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
                LibrarySortOrder.DURATION -> base.sortedByDescending { it.durationMs }
                LibrarySortOrder.RECENT -> base.sortedByDescending { it.dateAddedSec }
            }
        }

    val recentTracks: List<AudioTrack>
        get() {
            val q = searchQuery.trim().lowercase()
            val byId = tracks.associateBy { it.id }
            return recentlyPlayedIds.mapNotNull { id ->
                byId[id]?.takeIf { t ->
                    q.isEmpty() ||
                        t.title.lowercase().contains(q) ||
                        t.artist.lowercase().contains(q) ||
                        t.album.lowercase().contains(q) ||
                        t.genre.lowercase().contains(q)
                }
            }
        }

    val albums: List<AudioAlbum>
        get() = filteredSortedTracks
            .groupBy { it.albumKey }
            .values
            .map { group ->
                val rep = group.first()
                AudioAlbum(
                    albumKey = rep.albumKey,
                    albumName = rep.album,
                    artistName = rep.artist,
                    albumId = group.firstNotNullOfOrNull { it.albumId },
                    trackCount = group.size,
                    representativeTrack = rep
                )
            }
            .sortedBy { it.albumName.lowercase() }

    val artists: List<AudioArtist>
        get() = filteredSortedTracks
            .groupBy { it.artist.trim().lowercase() }
            .values
            .map { group ->
                val rep = group.first()
                AudioArtist(
                    artistName = rep.artist,
                    trackCount = group.size,
                    albumCount = group.map { it.albumKey }.distinct().size,
                    representativeTrack = rep
                )
            }
            .sortedBy { it.artistName.lowercase() }

    val genres: List<AudioGenre>
        get() = filteredSortedTracks
            .groupBy { it.genre.trim().lowercase().ifBlank { "unknown genre" } }
            .values
            .map { group ->
                val rep = group.first()
                AudioGenre(
                    genreName = rep.genre.ifBlank { "Unknown Genre" },
                    trackCount = group.size,
                    representativeTrack = rep
                )
            }
            .sortedBy { it.genreName.lowercase() }

    val folders: List<AudioFolder>
        get() = filteredSortedTracks
            .groupBy { it.folderPath.ifBlank { it.folderName } }
            .values
            .map { group ->
                val rep = group.first()
                AudioFolder(
                    folderPath = rep.folderPath,
                    folderName = rep.folderName,
                    trackCount = group.size,
                    representativeTrack = rep
                )
            }
            .sortedBy { it.folderName.lowercase() }
}

class MusicLibraryRepository(
    private val context: Context,
    private val libraryDao: LibraryDao,
    val artworkManager: AlbumArtworkManager,
    private val onlineArtworkRepository: OnlineArtworkRepository,
    private val settingsRepository: SettingsRepository? = null
) {
    private val _scannedTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    private val _safTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    private val _recentlyPlayedIds = MutableStateFlow<List<String>>(emptyList())
    private val _selectedTab = MutableStateFlow(LibraryTab.SONGS)
    private val _sortOrder = MutableStateFlow(LibrarySortOrder.TITLE)
    private val _searchQuery = MutableStateFlow("")
    private val _isScanning = MutableStateFlow(false)
    private val _lastScanMessage = MutableStateFlow<String?>(null)

    private val favoriteIdsFlow: Flow<Set<String>> = libraryDao.observeFavoriteTrackIds().map { it.toSet() }
    private val playlistsFlow: Flow<List<UserPlaylist>> = libraryDao.observePlaylists().map { list ->
        list.map { entity ->
            UserPlaylist(
                id = entity.id,
                name = entity.name,
                trackIds = if (entity.trackIdsSerialized.isBlank()) emptyList() else entity.trackIdsSerialized.split("|").filter { it.isNotBlank() },
                updatedAtEpochMs = entity.updatedAtEpochMs
            )
        }
    }

    private data class FilterTuple(
        val tab: LibraryTab,
        val sort: LibrarySortOrder,
        val query: String,
        val scanning: Boolean,
        val message: String?
    )

    private data class UserLibraryTuple(
        val tracks: List<AudioTrack>,
        val favorites: Set<String>,
        val recentlyPlayed: List<String>,
        val playlists: List<UserPlaylist>
    )

    val libraryState: Flow<LibraryState> = combine(
        combine(
            combine(_scannedTracks, _safTracks, libraryDao.observeArtworkAssignments()) { scanned, saf, artList ->
                val artMap = artList.associateBy { it.targetKey }
                (scanned + saf)
                    .distinctBy { it.contentUri ?: it.id }
                    .map { track ->
                        val songArt = artMap["song::${track.id}"]
                        val albumArt = artMap["album::${track.albumKey}"]
                        val applied = songArt ?: albumArt
                        if (applied != null) {
                            track.copy(
                                customArtworkPath = applied.localFilePath,
                                artworkAttribution = applied.attributionNote
                            )
                        } else {
                            track
                        }
                    }
            },
            favoriteIdsFlow,
            _recentlyPlayedIds,
            playlistsFlow
        ) { tracks, favorites, recentIds, playlists ->
            UserLibraryTuple(tracks, favorites, recentIds, playlists)
        },
        combine(_selectedTab, _sortOrder, _searchQuery, _isScanning, _lastScanMessage) { tab, sort, query, scanning, msg ->
            FilterTuple(tab, sort, query, scanning, msg)
        },
        artworkManager.artworkRevision
    ) { userLib, filters, revision ->
        LibraryState(
            tracks = userLib.tracks,
            favoriteTrackIds = userLib.favorites,
            recentlyPlayedIds = userLib.recentlyPlayed,
            playlists = userLib.playlists,
            selectedTab = filters.tab,
            sortOrder = filters.sort,
            searchQuery = filters.query,
            isScanning = filters.scanning,
            lastScanMessage = filters.message,
            artworkRevision = revision
        )
    }

    suspend fun restoreRecentlyPlayed() {
        val loaded = settingsRepository?.loadRecentlyPlayedIds().orEmpty()
        if (loaded.isNotEmpty()) {
            _recentlyPlayedIds.value = loaded
        }
    }

    suspend fun recordRecentlyPlayed(trackId: String) {
        if (trackId.isBlank()) return
        val updated = (listOf(trackId) + _recentlyPlayedIds.value.filterNot { it == trackId }).take(50)
        _recentlyPlayedIds.value = updated
        settingsRepository?.saveRecentlyPlayedIds(updated)
    }

    suspend fun scanDeviceLibrary(): List<AudioTrack> {
        _isScanning.value = true
        return try {
            val found = LocalMusicScanner.scanDeviceLibrary(context)
            _scannedTracks.value = found
            _lastScanMessage.value = if (found.isEmpty()) {
                "No MediaStore music tracks found. Grant audio permission or load files via SAF."
            } else {
                "Scanned ${found.size} local track${if (found.size == 1) "" else "s"}"
            }
            found
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun addSafTracks(uris: List<Uri>): List<AudioTrack> {
        val resolved = AudioTrackResolver.resolveTracks(context, uris)
        if (resolved.isNotEmpty()) {
            _safTracks.update { current ->
                (current + resolved).distinctBy { it.contentUri ?: it.id }
            }
            val uriStrings = resolved.mapNotNull { it.contentUri }.toSet()
            settingsRepository?.addSafTrackUris(uriStrings)
            _lastScanMessage.value = "Added ${resolved.size} track${if (resolved.size == 1) "" else "s"} from storage"
        } else if (uris.isNotEmpty()) {
            _lastScanMessage.value = "Selected audio file(s) could not be read or permission was denied."
        }
        return resolved
    }

    suspend fun restoreSafTracks(): List<AudioTrack> {
        val savedUris = settingsRepository?.loadSafTrackUris().orEmpty()
        if (savedUris.isEmpty()) return emptyList()
        val parsed = savedUris.mapNotNull { raw -> runCatching { Uri.parse(raw) }.getOrNull() }
        val resolved = AudioTrackResolver.resolveTracks(context, parsed)
        if (resolved.isNotEmpty()) {
            _safTracks.update { current ->
                (current + resolved).distinctBy { it.contentUri ?: it.id }
            }
        }
        val validSet = resolved.mapNotNull { it.contentUri }.toSet()
        if (validSet.size != savedUris.size) {
            settingsRepository?.setSafTrackUris(validSet)
        }
        return resolved
    }

    fun setLibraryTab(tab: LibraryTab) {
        _selectedTab.value = tab
    }

    fun setSortOrder(order: LibrarySortOrder) {
        _sortOrder.value = order
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    suspend fun toggleFavorite(trackId: String) {
        val current = favoriteIdsFlow.first()
        if (trackId in current) {
            libraryDao.deleteFavorite(trackId)
        } else {
            libraryDao.insertFavorite(FavoriteTrackEntity(trackId = trackId, addedAtEpochMs = System.currentTimeMillis()))
        }
    }

    suspend fun createPlaylist(name: String, initialTrackIds: List<String> = emptyList()) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        libraryDao.upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = clean,
                trackIdsSerialized = initialTrackIds.distinct().joinToString("|"),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String) {
        val list = playlistsFlow.first()
        val target = list.find { it.id == playlistId } ?: return
        val updatedIds = (target.trackIds + trackId).distinct()
        libraryDao.upsertPlaylist(
            PlaylistEntity(
                id = target.id,
                name = target.name,
                trackIdsSerialized = updatedIds.joinToString("|"),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        val list = playlistsFlow.first()
        val target = list.find { it.id == playlistId } ?: return
        val updatedIds = target.trackIds.filterNot { it == trackId }
        libraryDao.upsertPlaylist(
            PlaylistEntity(
                id = target.id,
                name = target.name,
                trackIdsSerialized = updatedIds.joinToString("|"),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePlaylist(playlistId: String) {
        libraryDao.deletePlaylist(playlistId)
    }

    suspend fun searchOnlineArtwork(
        title: String,
        artist: String,
        album: String
    ): Result<List<OnlineArtworkCandidate>> = onlineArtworkRepository.searchArtwork(title, artist, album)

    suspend fun searchOnlineArtworkRanked(
        title: String,
        artist: String,
        album: String
    ): Result<com.auralis.audio.artwork.ArtworkMatchingEngine.ArtworkSearchResult> =
        onlineArtworkRepository.searchArtworkRanked(title, artist, album)

    suspend fun downloadAndAssignOnlineArtwork(
        track: AudioTrack,
        candidate: OnlineArtworkCandidate,
        scope: ArtworkAssignmentScope
    ): Result<String> {
        val bytesResult = onlineArtworkRepository.downloadArtworkBytes(candidate)
        val bytes = bytesResult.getOrElse { return Result.failure(it) }
        return artworkManager.assignArtworkBytes(
            track = track,
            rawBytes = bytes,
            scope = scope,
            sourceName = candidate.providerName,
            attributionNote = "${candidate.providerName} · ${candidate.licenseAndTermsNote}"
        )
    }

    suspend fun assignLocalArtworkUri(
        track: AudioTrack,
        imageUri: Uri,
        scope: ArtworkAssignmentScope
    ): Result<String> = runCatching {
        val bytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to read selected image file.")
        artworkManager.assignArtworkBytes(
            track = track,
            rawBytes = bytes,
            scope = scope,
            sourceName = "Local Device Image",
            attributionNote = "User-selected local image"
        ).getOrThrow()
    }

    suspend fun removeAssignedArtwork(track: AudioTrack, scope: ArtworkAssignmentScope) {
        artworkManager.removeAssignedArtwork(track, scope)
    }
}
