package com.auralis.audio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.auralis.audio.ui.navigation.AuralisRootScaffold
import com.auralis.audio.ui.theme.AuralisTheme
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

            AuralisTheme(themePreference = uiState.settings.themePreference) {
                AuralisRootScaffold(
                    uiState = uiState,
                    viewModel = mainViewModel
                )
            }
        }
    }
}
