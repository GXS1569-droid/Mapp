package com.auralis.audio.ui.features

import com.auralis.audio.domain.model.AudioStudioFocusTarget
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.FeatureTileAction
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.ui.navigation.AuralisDestination
import com.auralis.audio.ui.navigation.EqualizerWorkspaceTab
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import com.auralis.audio.ui.viewmodel.PlayerQuickSheetRequest

data class FeatureTileExecutionCallbacks(
    val onNavigate: (AuralisDestination) -> Unit,
    val onOpenPlayer: () -> Unit,
    val onOpenCustomizeFeatures: (FeatureTileDestination) -> Unit,
    val onTriggerMusicScan: () -> Unit,
    val onOpenQueueSheetLocally: (() -> Unit)? = null,
    val onOpenLyricsSheetLocally: (() -> Unit)? = null,
    val onOpenTempoSheetLocally: (() -> Unit)? = null,
    val onOpenArtworkTargetLocally: ((AudioTrack) -> Unit)? = null
)

/**
 * Centralized real action dispatcher for all registered [FeatureTileDefinition] items.
 * Every tile executes genuine existing playback, DSP, library, or visualization behavior.
 */
fun executeFeatureTile(
    definition: FeatureTileDefinition,
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    callbacks: FeatureTileExecutionCallbacks
) {
    val playback = uiState.playback
    val track = playback.currentTrack

    when (definition.action) {
        FeatureTileAction.OPEN_EQUALIZER -> {
            viewModel.setEqualizerTopology(EqualizerTopology.GRAPHIC)
            callbacks.onNavigate(AuralisDestination.EQUALIZER)
        }
        FeatureTileAction.OPEN_PARAMETRIC_EQ -> {
            viewModel.setEqualizerTopology(EqualizerTopology.PARAMETRIC)
            callbacks.onNavigate(AuralisDestination.PARAMETRIC_EQ)
        }
        FeatureTileAction.OPEN_TONE -> {
            callbacks.onNavigate(AuralisDestination.TONE)
        }
        FeatureTileAction.OPEN_EFFECTS -> {
            callbacks.onNavigate(AuralisDestination.EFFECTS)
        }
        FeatureTileAction.OPEN_REVERB_SECTION -> {
            viewModel.requestAudioStudioFocus(AudioStudioFocusTarget.REVERB)
            callbacks.onNavigate(AuralisDestination.EFFECTS)
        }
        FeatureTileAction.OPEN_COMPRESSOR_SECTION -> {
            viewModel.requestAudioStudioFocus(AudioStudioFocusTarget.COMPRESSOR)
            callbacks.onNavigate(AuralisDestination.EFFECTS)
        }
        FeatureTileAction.OPEN_CROSSFEED_SECTION,
        FeatureTileAction.OPEN_STEREO_WIDTH_SECTION,
        FeatureTileAction.OPEN_BALANCE_SECTION -> {
            viewModel.requestAudioStudioFocus(AudioStudioFocusTarget.STEREO_MATRIX)
            callbacks.onNavigate(AuralisDestination.EFFECTS)
        }
        FeatureTileAction.OPEN_LIMITER_SECTION -> {
            viewModel.requestAudioStudioFocus(AudioStudioFocusTarget.LIMITER)
            callbacks.onNavigate(AuralisDestination.EFFECTS)
        }
        FeatureTileAction.OPEN_AUDIO_PRESETS -> {
            if (uiState.equalizer.topology == EqualizerTopology.PARAMETRIC) {
                viewModel.requestAudioStudioFocus(AudioStudioFocusTarget.EQ_PRESETS)
                callbacks.onNavigate(AuralisDestination.PARAMETRIC_EQ)
            } else {
                viewModel.requestAudioStudioFocus(AudioStudioFocusTarget.EQ_PRESETS)
                callbacks.onNavigate(AuralisDestination.EQUALIZER)
            }
        }
        FeatureTileAction.OPEN_AUDIO_DIAGNOSTICS -> {
            viewModel.requestAudioStudioFocus(AudioStudioFocusTarget.DIAGNOSTICS)
            callbacks.onNavigate(AuralisDestination.EFFECTS)
        }
        FeatureTileAction.TOGGLE_REPLAY_GAIN -> {
            viewModel.setReplayGainEnabled(!uiState.settings.replayGainEnabled)
        }
        FeatureTileAction.TOGGLE_PLAY_PAUSE -> {
            viewModel.togglePlayPause()
        }
        FeatureTileAction.TOGGLE_SHUFFLE -> {
            viewModel.setShuffleEnabled(!playback.shuffleEnabled)
        }
        FeatureTileAction.CYCLE_REPEAT -> {
            val next = when (playback.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            viewModel.setRepeatMode(next)
        }
        FeatureTileAction.OPEN_QUEUE -> {
            val local = callbacks.onOpenQueueSheetLocally
            if (local != null) {
                local()
            } else {
                callbacks.onNavigate(AuralisDestination.QUEUE)
            }
        }
        FeatureTileAction.OPEN_PLAYBACK_SPEED -> {
            val local = callbacks.onOpenTempoSheetLocally
            if (local != null) {
                local()
            } else {
                viewModel.requestPlayerSheet(PlayerQuickSheetRequest.TEMPO)
                callbacks.onOpenPlayer()
            }
        }
        FeatureTileAction.OPEN_LYRICS -> {
            if (track == null) return
            val local = callbacks.onOpenLyricsSheetLocally
            if (local != null) {
                local()
            } else {
                viewModel.requestPlayerSheet(PlayerQuickSheetRequest.LYRICS)
                callbacks.onOpenPlayer()
            }
        }
        FeatureTileAction.TOGGLE_CURRENT_FAVORITE -> {
            if (track != null) {
                viewModel.toggleFavoriteTrack(track.id)
            }
        }
        FeatureTileAction.OPEN_VISUAL_GALLERY -> {
            callbacks.onNavigate(AuralisDestination.VISUALIZER_BROWSER)
        }
        FeatureTileAction.OPEN_FULLSCREEN_VIS -> {
            viewModel.setVisualizerEnabled(true)
            viewModel.setVisualizerFullScreen(true)
            callbacks.onNavigate(AuralisDestination.VISUALIZER)
        }
        FeatureTileAction.OPEN_VISUAL_PRESETS -> {
            viewModel.setVisualizationMode(VisualizationEngineMode.AURALIS_VISUAL_ENGINE)
            viewModel.requestVisualizerFocusPresets()
            callbacks.onNavigate(AuralisDestination.VISUALIZER)
        }
        FeatureTileAction.ACTIVATE_OSCILLOSCOPE -> {
            val nextMode = if (uiState.visualizer.visualizationMode == VisualizationEngineMode.CLASSIC_OSCILLOSCOPE) {
                VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
            } else {
                VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
            }
            viewModel.setVisualizerEnabled(true)
            viewModel.setVisualizationMode(nextMode)
            callbacks.onNavigate(AuralisDestination.VISUALIZER)
        }
        FeatureTileAction.TOGGLE_ART_MODE -> {
            viewModel.setPlayerInlineVisualizer(!uiState.settings.playerInlineVisualizer)
        }
        FeatureTileAction.OPEN_SONGS -> callbacks.onNavigate(AuralisDestination.SONGS)
        FeatureTileAction.OPEN_ALBUMS -> callbacks.onNavigate(AuralisDestination.ALBUMS)
        FeatureTileAction.OPEN_ARTISTS -> callbacks.onNavigate(AuralisDestination.ARTISTS)
        FeatureTileAction.OPEN_GENRES -> callbacks.onNavigate(AuralisDestination.GENRES)
        FeatureTileAction.OPEN_FOLDERS -> callbacks.onNavigate(AuralisDestination.FOLDERS)
        FeatureTileAction.OPEN_PLAYLISTS -> callbacks.onNavigate(AuralisDestination.PLAYLISTS)
        FeatureTileAction.OPEN_RECENTLY_PLAYED -> callbacks.onNavigate(AuralisDestination.RECENTLY_PLAYED)
        FeatureTileAction.OPEN_RECENTLY_ADDED -> callbacks.onNavigate(AuralisDestination.RECENTLY_ADDED)
        FeatureTileAction.OPEN_FAVORITES_LIBRARY -> callbacks.onNavigate(AuralisDestination.FAVORITES)
        FeatureTileAction.RUN_MUSIC_SCANNER -> callbacks.onTriggerMusicScan()
        FeatureTileAction.OPEN_ARTWORK_MANAGER -> {
            val target = track ?: uiState.library.tracks.firstOrNull() ?: return
            val localFinder = callbacks.onOpenArtworkTargetLocally
            if (localFinder != null) {
                localFinder(target)
            } else {
                viewModel.openArtworkFinder(target)
                callbacks.onOpenPlayer()
            }
        }
    }
}
