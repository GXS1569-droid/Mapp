package com.auralis.audio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.auralis.audio.ui.navigation.AuralisRootScaffold
import com.auralis.audio.ui.theme.AlbumArtworkPaletteEngine
import com.auralis.audio.ui.theme.AuralisTheme
import com.auralis.audio.ui.theme.ExtractedAccentPalette
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Auralis)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as AuralisApplication).container

        setContent {
            val mainViewModel: AuralisMainViewModel = viewModel(
                factory = AuralisMainViewModel.Factory(appContainer)
            )
            val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
            val currentTrack = uiState.playback.currentTrack
            val artworkRevision = uiState.library.artworkRevision
            val dynamicEnabled = uiState.settings.dynamicAccentEnabled

            val extractedAccent by produceState<ExtractedAccentPalette?>(
                initialValue = null,
                key1 = currentTrack?.id,
                key2 = currentTrack?.albumKey,
                key3 = artworkRevision to dynamicEnabled
            ) {
                value = if (!dynamicEnabled || currentTrack == null) {
                    null
                } else {
                    val resolved = appContainer.musicLibraryRepository.artworkManager.resolveArtwork(
                        track = currentTrack,
                        maxDimensionPx = 180
                    )
                    val cacheKey = "${currentTrack.id}_${currentTrack.albumKey}_$artworkRevision"
                    AlbumArtworkPaletteEngine.extractPalette(cacheKey, resolved.bitmap)
                }
            }

            AuralisTheme(
                themePreference = uiState.settings.themePreference,
                dynamicAccentEnabled = dynamicEnabled,
                manualAccentPreset = uiState.settings.manualAccentPreset,
                extractedAccentPalette = extractedAccent
            ) {
                AuralisRootScaffold(
                    uiState = uiState,
                    viewModel = mainViewModel
                )
            }
        }
    }
}
