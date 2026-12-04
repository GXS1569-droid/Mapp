package com.auralis.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.auralis.audio.ui.navigation.AuralisRootScaffold
import com.auralis.audio.ui.theme.AlbumArtworkPaletteEngine
import com.auralis.audio.ui.theme.AuralisTheme
import com.auralis.audio.ui.theme.ExtractedAccentPalette
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Auralis)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionOnceIfNeeded()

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
                extractedAccentPalette = extractedAccent,
                uiConfig = uiState.effectiveUiConfig
            ) {
                AuralisRootScaffold(
                    uiState = uiState,
                    viewModel = mainViewModel
                )
            }
        }
    }

    private fun requestNotificationPermissionOnceIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return

        val prefs = getSharedPreferences("auralis_runtime_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked_post_notifications", false)) return
        prefs.edit().putBoolean("asked_post_notifications", true).apply()
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
