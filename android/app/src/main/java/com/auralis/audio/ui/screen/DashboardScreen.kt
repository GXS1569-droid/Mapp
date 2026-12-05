package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.navigation.AuralisDestination
import com.auralis.audio.ui.viewmodel.AuralisUiState

@Composable
fun DashboardScreen(
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    onScanDeviceMusic: () -> Unit,
    onPickAudioFiles: (List<Uri>) -> Unit,
    onPlayLibraryTracks: (List<AudioTrack>, Int) -> Unit,
    onShuffleAllTracks: (List<AudioTrack>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onNavigate: (AuralisDestination) -> Unit,
    onExecuteFeatureTile: (FeatureTileDefinition) -> Unit = {},
    onOpenCustomizeFeatures: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onPickAudioFiles(uris)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onScanDeviceMusic()
    }
    val triggerScan: () -> Unit = {
        if (LocalMusicScanner.hasAudioPermission(context)) {
            onScanDeviceMusic()
        } else {
            permissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
        }
    }
    val activeArtwork = rememberTrackArtwork(
        track = uiState.playback.currentTrack,
        artworkManager = artworkManager,
        artworkRevision = uiState.library.artworkRevision,
        maxDimensionPx = 360
    )

    AuralisDashboardExperience(
        uiState = uiState,
        artworkManager = artworkManager,
        activeArtwork = activeArtwork,
        onScanDeviceMusic = triggerScan,
        onPickAudioFiles = { audioPicker.launch(arrayOf("audio/*")) },
        onPlayLibraryTracks = onPlayLibraryTracks,
        onShuffleAllTracks = onShuffleAllTracks,
        onTogglePlayPause = onTogglePlayPause,
        onSkipNext = onSkipNext,
        onNavigate = onNavigate,
        modifier = modifier
    )
}
