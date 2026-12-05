package com.auralis.audio.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.artwork.ResolvedArtworkResult
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.ArtworkMatchTier
import com.auralis.audio.domain.model.ArtworkSourceType
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.ui.design.AuralisEmptyStateCard
import com.auralis.audio.ui.design.AuralisTouchTarget
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.viewmodel.OnlineArtworkSearchUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

@Composable
fun rememberTrackArtwork(
    track: AudioTrack?,
    artworkManager: AlbumArtworkManager,
    artworkRevision: Long,
    maxDimensionPx: Int = 720
): ResolvedArtworkResult? {
    val result by produceState<ResolvedArtworkResult?>(
        initialValue = null,
        key1 = track?.id,
        key2 = track?.albumKey,
        key3 = artworkRevision
    ) {
        value = if (track != null) {
            artworkManager.resolveArtwork(track, maxDimensionPx)
        } else {
            null
        }
    }
    return result
}

@Composable
fun AlbumArtworkCover(
    track: AudioTrack?,
    resolvedArtwork: ResolvedArtworkResult?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bmp: ImageBitmap? = remember(resolvedArtwork?.bitmap) {
        resolvedArtwork?.bitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    Crossfade(
        targetState = bmp,
        modifier = modifier,
        label = "artwork_crossfade"
    ) { image ->
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = track?.let { "${it.album} album cover" } ?: "Album cover",
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Album,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }
    }
}

private val remotePreviewCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

private fun loadSampledRemoteBitmap(urlString: String, maxDimPx: Int = 256): Bitmap? {
    remotePreviewCache.get(urlString)?.let { cached ->
        if (!cached.isRecycled) return cached
    }
    var currentUrl = URL(urlString)
    var conn: HttpURLConnection? = null
    try {
        repeat(5) {
            if (!currentUrl.protocol.equals("https", ignoreCase = true)) return null
            val nextConn = (currentUrl.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 5_000
                readTimeout = 7_000
                setRequestProperty("User-Agent", "AuralisAudio/1.0 (https://auralis.audio)")
                setRequestProperty("Accept", "image/*")
            }
            val code = nextConn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = nextConn.getHeaderField("Location")
                nextConn.disconnect()
                if (loc.isNullOrBlank()) return null
                currentUrl = URL(currentUrl, loc)
            } else {
                conn = nextConn
                return@repeat
            }
        }
        val activeConn = conn ?: return null
        if (activeConn.responseCode !in 200..299) return null
        val contentType = activeConn.contentType?.lowercase(Locale.ROOT).orEmpty()
        if (contentType.isNotBlank() &&
            !contentType.startsWith("image/") &&
            !contentType.startsWith("application/octet-stream")
        ) {
            return null
        }
        val bytes = activeConn.inputStream.use { input ->
            val buf = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > 5 * 1024 * 1024) return null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= maxDimPx && bounds.outHeight / (sampleSize * 2) >= maxDimPx) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: return null
        remotePreviewCache.put(urlString, decoded)
        return decoded
    } finally {
        conn?.disconnect()
    }
}

@Composable
private fun RemotePreviewThumbnail(url: String, maxDimPx: Int = 320, modifier: Modifier = Modifier) {
    val bmp by produceState<Bitmap?>(initialValue = null, key1 = url, key2 = maxDimPx) {
        value = withContext(Dispatchers.IO) {
            runCatching { loadSampledRemoteBitmap(url, maxDimPx) }.getOrNull()
        }
    }
    val image = remember(bmp) { bmp?.takeIf { !it.isRecycled }?.asImageBitmap() }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "Artwork candidate preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.ImageSearch,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun ArtworkFinderDialog(
    searchState: OnlineArtworkSearchUiState,
    onDismiss: () -> Unit,
    onUpdateFields: (String, String, String) -> Unit,
    onSearchOnline: () -> Unit,
    onSelectCandidate: (OnlineArtworkCandidate) -> Unit,
    onApplySelected: (ArtworkAssignmentScope) -> Unit,
    onAssignLocalImage: (AudioTrack, Uri, ArtworkAssignmentScope) -> Unit,
    onRemoveArtwork: (AudioTrack, ArtworkAssignmentScope) -> Unit,
    onToggleWeakMatches: () -> Unit = {},
    artworkManager: AlbumArtworkManager? = null,
    artworkRevision: Long = 0L
) {
    val track = searchState.targetTrack ?: return
    val uiConfig = LocalAuralisUiConfig.current
    val semanticColors = LocalAuralisSemanticColors.current

    var applyScopeName by rememberSaveable { mutableStateOf(ArtworkAssignmentScope.ENTIRE_ALBUM.name) }
    val applyScope = runCatching { ArtworkAssignmentScope.valueOf(applyScopeName) }
        .getOrDefault(ArtworkAssignmentScope.ENTIRE_ALBUM)

    val currentArtwork = if (artworkManager != null) {
        rememberTrackArtwork(
            track = track,
            artworkManager = artworkManager,
            artworkRevision = artworkRevision,
            maxDimensionPx = 256
        )
    } else {
        null
    }

    val isCustomAssigned = currentArtwork?.sourceType == ArtworkSourceType.USER_SONG ||
        currentArtwork?.sourceType == ArtworkSourceType.USER_ALBUM

    val localImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAssignLocalImage(track, uri, applyScope)
        }
    }

    val dialogCorner = uiConfig.componentStyle.cornerRadiusDp.coerceIn(14f, 24f).dp

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxDialogHeight = (maxHeight * 0.92f).coerceIn(420.dp, 760.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .heightIn(max = maxDialogHeight),
                shape = RoundedCornerShape(dialogCorner),
                color = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha.coerceAtLeast(0.95f)),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                tonalElevation = 6.dp,
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = "Album Artwork Finder",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "MusicBrainz · Cover Art Archive · Apple iTunes · Local SAF",
                                style = MaterialTheme.typography.labelSmall,
                                color = semanticColors.primaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close artwork finder")
                        }
                    }

                    // Current Artwork Preview + Track Context
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                AlbumArtworkCover(
                                    track = track,
                                    resolvedArtwork = currentArtwork,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist} · ${track.album}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PowerampMetricBadge(
                                        text = currentArtwork?.sourceType?.label ?: "LOCAL PRIORITY",
                                        highlighted = isCustomAssigned
                                    )
                                    currentArtwork?.attribution?.takeIf { it.isNotBlank() }?.let { note ->
                                        Text(
                                            text = note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Assignment Scope Selector
                    PowerampSegmentedTabs(
                        items = ArtworkAssignmentScope.entries,
                        selectedItem = applyScope,
                        labelFor = { it.label },
                        onSelect = { scope -> applyScopeName = scope.name }
                    )

                    // Search Metadata Fields
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = searchState.queryArtist,
                            onValueChange = { onUpdateFields(searchState.queryTitle, it, searchState.queryAlbum) },
                            label = { Text("Artist") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = searchState.queryAlbum,
                                onValueChange = { onUpdateFields(searchState.queryTitle, searchState.queryArtist, it) },
                                label = { Text("Album") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = searchState.queryTitle,
                                onValueChange = { onUpdateFields(it, searchState.queryArtist, searchState.queryAlbum) },
                                label = { Text("Song Title") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Search, Pick Local & Remove Custom Action Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onSearchOnline,
                            enabled = !searchState.isSearching && !searchState.isDownloading,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AuralisTouchTarget.compactChip),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (searchState.isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (searchState.isSearching) "Searching..." else "Search Online",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { localImagePicker.launch(arrayOf("image/*")) },
                            enabled = !searchState.isDownloading,
                            modifier = Modifier.defaultMinSize(minHeight = AuralisTouchTarget.compactChip),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Pick Local", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        Surface(
                            modifier = Modifier
                                .size(AuralisTouchTarget.compactChip)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onRemoveArtwork(track, applyScope) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove custom ${applyScope.label.lowercase()} artwork",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    // Error / Status Feedback Banners
                    searchState.errorMessage?.let { err ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.42f))
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                    searchState.statusMessage?.let { msg ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = semanticColors.primaryAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, semanticColors.primaryAccent.copy(alpha = 0.38f))
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = semanticColors.primaryAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // Candidate Grid Area
                    val confidentRows = remember(searchState.results) {
                        searchState.results.chunked(2)
                    }
                    val weakRows = remember(searchState.weakResults) {
                        searchState.weakResults.chunked(2)
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .heightIn(min = 120.dp, max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (searchState.isSearching && searchState.results.isEmpty()) {
                            item(key = "searching_artwork_card") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.4.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Querying official metadata sources…",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "MusicBrainz, Cover Art Archive & Apple iTunes (HTTPS verified, deterministic scoring).",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (!searchState.hasSearched && searchState.results.isEmpty()) {
                            item(key = "initial_artwork_guidance") {
                                AuralisEmptyStateCard(
                                    icon = Icons.Outlined.ImageSearch,
                                    title = "Search verified artwork or pick a local image",
                                    subtitle = "Local priority stays active first: Song Override → Album Override → Embedded → MediaStore → Folder Cover."
                                )
                            }
                        } else if (searchState.hasSearched && !searchState.isSearching && searchState.results.isEmpty()) {
                            item(key = "no_confident_match_guidance") {
                                AuralisEmptyStateCard(
                                    icon = Icons.Outlined.ImageSearch,
                                    title = "No confident artwork match found",
                                    subtitle = "Check album or artist spelling, remove extra remix/edition tags, or pick a local image. Existing artwork stays intact."
                                )
                            }
                        }

                        items(confidentRows, key = { row -> row.joinToString("_") { it.id } }) { rowPair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowPair.forEach { candidate ->
                                    ArtworkCandidateGridCard(
                                        candidate = candidate,
                                        isSelected = searchState.selectedCandidate?.id == candidate.id,
                                        onSelect = { onSelectCandidate(candidate) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowPair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        if (searchState.weakResults.isNotEmpty()) {
                            item(key = "weak_matches_toggle") {
                                TextButton(
                                    onClick = onToggleWeakMatches,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = if (searchState.showWeakMatches) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (searchState.showWeakMatches) {
                                            "Hide weak matches (${searchState.weakResults.size})"
                                        } else {
                                            "Show ${searchState.weakResults.size} weak match${if (searchState.weakResults.size == 1) "" else "es"}"
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (searchState.showWeakMatches) {
                                items(weakRows, key = { row -> "weak_" + row.joinToString("_") { it.id } }) { rowPair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowPair.forEach { candidate ->
                                            ArtworkCandidateGridCard(
                                                candidate = candidate,
                                                isSelected = searchState.selectedCandidate?.id == candidate.id,
                                                onSelect = { onSelectCandidate(candidate) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (rowPair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Selected Candidate Preview & Apply Dock
                    val selectedCandidate = searchState.selectedCandidate
                    if (selectedCandidate != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, semanticColors.primaryAccent.copy(alpha = 0.38f))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RemotePreviewThumbnail(
                                        url = selectedCandidate.previewUrl,
                                        maxDimPx = 384,
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = selectedCandidate.album,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${selectedCandidate.artist} · ${selectedCandidate.resolutionLabel}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Target (${applyScope.label}): ${if (applyScope == ArtworkAssignmentScope.ENTIRE_ALBUM) track.album else track.title}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semanticColors.primaryAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = selectedCandidate.licenseAndTermsNote,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.defaultMinSize(minHeight = AuralisTouchTarget.compactChip),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text("Cancel", maxLines = 1, softWrap = false)
                                    }
                                    Button(
                                        onClick = { onApplySelected(applyScope) },
                                        enabled = !searchState.isDownloading,
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = AuralisTouchTarget.compactChip),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        if (searchState.isDownloading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        } else {
                                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (searchState.isDownloading) "Downloading..." else "Download & Apply",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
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
}

@Composable
private fun ArtworkCandidateGridCard(
    candidate: OnlineArtworkCandidate,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalAuralisSemanticColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .semantics {
                contentDescription = "${candidate.album} by ${candidate.artist}, ${candidate.matchTier.label}, ${candidate.providerName}"
            },
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) {
            semanticColors.primaryAccent.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) {
                semanticColors.primaryAccent
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                RemotePreviewThumbnail(
                    url = candidate.previewUrl,
                    maxDimPx = 320,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    ArtworkTierBadge(tier = candidate.matchTier)
                }
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(semanticColors.primaryAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Selected",
                            tint = semanticColors.buttonContent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xCC06080C)
                ) {
                    Text(
                        text = candidate.resolutionLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color(0xFFF0F4FA),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = candidate.album,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = candidate.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = candidate.providerName,
                    style = MaterialTheme.typography.labelSmall,
                    color = semanticColors.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (candidate.matchReason.isNotBlank()) {
                    Text(
                        text = candidate.matchReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtworkTierBadge(tier: ArtworkMatchTier) {
    val (icon, tint) = when (tier) {
        ArtworkMatchTier.STRONG -> Icons.Outlined.Verified to MaterialTheme.colorScheme.primary
        ArtworkMatchTier.POSSIBLE -> Icons.Outlined.CheckCircle to MaterialTheme.colorScheme.secondary
        ArtworkMatchTier.WEAK -> Icons.Outlined.Warning to MaterialTheme.colorScheme.error
        ArtworkMatchTier.REJECTED -> Icons.Outlined.Close to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xD80A0E14),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tier.label,
                tint = tint,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = tier.label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun FullScreenArtworkDialog(
    track: AudioTrack,
    resolvedArtwork: ResolvedArtworkResult?,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onOpenFinder: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF06080C))
                .clickable(onClick = onDismiss)
                .padding(20.dp)
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Close full-screen artwork", tint = Color.White)
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    shadowElevation = 16.dp
                ) {
                    AlbumArtworkCover(
                        track = track,
                        resolvedArtwork = resolvedArtwork,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                    )
                }
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} · ${track.album}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB3C2D6),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF131922),
                    border = BorderStroke(1.dp, Color(0xFF56CCF2).copy(alpha = 0.35f))
                ) {
                    Text(
                        text = buildString {
                            append(resolvedArtwork?.sourceType?.label ?: ArtworkSourceType.FALLBACK.label)
                            resolvedArtwork?.attribution?.takeIf { it.isNotBlank() }?.let { note ->
                                append(" · ")
                                append(note)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color(0xFF56CCF2),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.defaultMinSize(minHeight = AuralisTouchTarget.min)
                    ) {
                        Text(
                            text = if (isPlaying) "Pause" else "Play",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenFinder,
                        modifier = Modifier.defaultMinSize(minHeight = AuralisTouchTarget.min)
                    ) {
                        Text(
                            text = "Find / Change Art",
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
