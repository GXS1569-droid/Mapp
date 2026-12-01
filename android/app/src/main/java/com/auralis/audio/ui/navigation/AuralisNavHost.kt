package com.auralis.audio.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.ui.screen.DashboardScreen
import com.auralis.audio.ui.screen.EffectsScreen
import com.auralis.audio.ui.screen.EqualizerScreen
import com.auralis.audio.ui.screen.PlayerScreen
import com.auralis.audio.ui.screen.SettingsScreen
import com.auralis.audio.ui.screen.VisualizerScreen
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuralisRootScaffold(
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AuralisDestination.DASHBOARD.route

    val isFullScreenVisualizer =
        currentRoute == AuralisDestination.VISUALIZER.route && uiState.visualizer.isFullScreen

    LaunchedEffect(currentRoute) {
        if (currentRoute != AuralisDestination.VISUALIZER.route && uiState.visualizer.isFullScreen) {
            viewModel.setVisualizerFullScreen(false)
        }
    }

    val navigateTo: (AuralisDestination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (!isFullScreenVisualizer) {
                TopAppBar(
                    title = {
                        Text(
                            text = "Auralis · ${uiState.settings.controlMode.displayName}",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        },
        bottomBar = {
            if (!isFullScreenVisualizer) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    AuralisDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = { navigateTo(destination) },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label
                                )
                            },
                            label = {
                                Text(
                                    text = destination.label,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AuralisDestination.DASHBOARD.route,
            modifier = if (isFullScreenVisualizer) Modifier else Modifier.padding(innerPadding)
        ) {
            composable(AuralisDestination.DASHBOARD.route) {
                DashboardScreen(
                    uiState = uiState,
                    artworkManager = viewModel.artworkManager,
                    onSelectControlMode = viewModel::setControlMode,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNavigate = navigateTo
                )
            }
            composable(AuralisDestination.PLAYER.route) {
                PlayerScreen(
                    uiState = uiState,
                    artworkManager = viewModel.artworkManager,
                    onScanDeviceMusic = viewModel::scanDeviceMusic,
                    onPickAudioFiles = viewModel::loadAudioUris,
                    onPlayLibraryTracks = viewModel::playLibraryTracks,
                    onAddToQueue = viewModel::addTrackToQueue,
                    onRemoveFromQueue = viewModel::removeFromQueue,
                    onMoveQueueItem = viewModel::moveQueueItem,
                    onClearQueue = viewModel::clearQueue,
                    onPlayTrackAt = viewModel::playTrackAt,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekTo = viewModel::seekTo,
                    onSkipNext = viewModel::skipToNext,
                    onSkipPrevious = viewModel::skipToPrevious,
                    onToggleShuffle = {
                        viewModel.setShuffleEnabled(!uiState.playback.shuffleEnabled)
                    },
                    onCycleRepeat = {
                        val next = when (uiState.playback.repeatMode) {
                            RepeatMode.OFF -> RepeatMode.ALL
                            RepeatMode.ALL -> RepeatMode.ONE
                            RepeatMode.ONE -> RepeatMode.OFF
                        }
                        viewModel.setRepeatMode(next)
                    },
                    onChangePlaybackSpeed = viewModel::setPlaybackSpeed,
                    onChangePlaybackPitch = viewModel::setPlaybackPitch,
                    onResetPlaybackParameters = viewModel::resetPlaybackParameters,
                    onSelectLibraryTab = viewModel::setLibraryTab,
                    onSelectSortOrder = viewModel::setLibrarySortOrder,
                    onUpdateSearchQuery = viewModel::setLibrarySearchQuery,
                    onToggleFavorite = viewModel::toggleFavoriteTrack,
                    onCreatePlaylist = viewModel::createPlaylist,
                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                    onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onOpenArtworkFinder = viewModel::openArtworkFinder,
                    onCloseArtworkFinder = viewModel::closeArtworkFinder,
                    onUpdateArtworkSearchFields = viewModel::updateArtworkSearchFields,
                    onSearchOnlineArtwork = viewModel::searchOnlineArtwork,
                    onSelectArtworkCandidate = viewModel::selectArtworkCandidate,
                    onDownloadAndApplyArtwork = viewModel::downloadAndApplySelectedArtwork,
                    onAssignLocalArtworkUri = viewModel::assignLocalArtworkUri,
                    onRemoveAssignedArtwork = viewModel::removeAssignedArtwork,
                    onOpenEqualizer = { navigateTo(AuralisDestination.EQUALIZER) },
                    onOpenEffects = { navigateTo(AuralisDestination.EFFECTS) },
                    onOpenVisualizer = { navigateTo(AuralisDestination.VISUALIZER) }
                )
            }
            composable(AuralisDestination.EQUALIZER.route) {
                EqualizerScreen(
                    uiState = uiState,
                    onSelectControlMode = viewModel::setControlMode,
                    onToggleEqualizer = viewModel::setEqualizerEnabled,
                    onSelectTopology = viewModel::setEqualizerTopology,
                    onChangePreamp = viewModel::setPreampDb,
                    onChangeBass = viewModel::setBassDb,
                    onChangeTreble = viewModel::setTrebleDb,
                    onChangeGainRange = viewModel::setGainRangeDb,
                    onToggleStereoLink = viewModel::setStereoLinkEnabled,
                    onSelectParametricBand = viewModel::selectParametricBand,
                    onAddParametricBand = viewModel::addParametricBand,
                    onRemoveParametricBand = viewModel::removeParametricBand,
                    onChangeGraphicBand = viewModel::setGraphicBandGain,
                    onToggleGraphicBand = viewModel::setGraphicBandEnabled,
                    onUpdateParametricBand = { bandId, enabled, freq, gain, q, filterType, channel ->
                        viewModel.updateParametricBand(
                            bandId = bandId,
                            enabled = enabled,
                            frequencyHz = freq,
                            gainDb = gain,
                            qFactor = q,
                            filterType = filterType,
                            channel = channel
                        )
                    },
                    onResetEqualizer = viewModel::resetEqualizer,
                    onApplyPreset = viewModel::applyPreset,
                    onSavePreset = viewModel::saveCustomPreset,
                    onUpdatePreset = viewModel::updateCustomPreset,
                    onRenamePreset = viewModel::renameCustomPreset,
                    onDuplicatePreset = viewModel::duplicateCustomPreset,
                    onExportPreset = viewModel::exportAudioPreset,
                    onImportPresetJson = viewModel::importAudioPresetJson,
                    onClearTransferStatus = viewModel::clearPresetTransferStatus,
                    onDeletePreset = viewModel::deleteCustomPreset
                )
            }
            composable(AuralisDestination.EFFECTS.route) {
                EffectsScreen(
                    uiState = uiState,
                    onSelectControlMode = viewModel::setControlMode,
                    onUpdateEffects = viewModel::updateEffects,
                    onSelectReverbPreset = viewModel::setReverbPreset,
                    onResetEffects = viewModel::resetEffects,
                    onApplyEffectPreset = viewModel::applyEffectPreset,
                    onSaveEffectPreset = viewModel::saveCustomEffectPreset,
                    onUpdateEffectPreset = viewModel::updateCustomEffectPreset,
                    onRenameEffectPreset = viewModel::renameCustomEffectPreset,
                    onDuplicateEffectPreset = viewModel::duplicateEffectPreset,
                    onExportEffectPreset = viewModel::exportEffectPreset,
                    onImportEffectPresetJson = viewModel::importEffectPresetJson,
                    onClearTransferStatus = viewModel::clearPresetTransferStatus,
                    onDeleteEffectPreset = viewModel::deleteCustomEffectPreset
                )
            }
            composable(AuralisDestination.VISUALIZER.route) {
                VisualizerScreen(
                    uiState = uiState,
                    renderer = viewModel.milkDropRenderer,
                    onToggleVisualizer = viewModel::setVisualizerEnabled,
                    onSetFullScreen = viewModel::setVisualizerFullScreen,
                    onUpdateSensitivity = viewModel::updateVisualizerSensitivity,
                    onUpdateBrightness = viewModel::updateVisualizerBrightness,
                    onUpdateTargetFps = viewModel::updateVisualizerTargetFps,
                    onUpdateQuality = viewModel::updateVisualizerQuality,
                    onUpdateTransitionDuration = viewModel::updateVisualizerTransitionDuration,
                    onUpdateAutoSwitch = viewModel::updateVisualizerAutoSwitch,
                    onTouchInput = viewModel::onVisualizerTouchInput,
                    onSelectPreset = viewModel::selectMilkDropPreset,
                    onNextPreset = viewModel::nextMilkDropPreset,
                    onPreviousPreset = viewModel::previousMilkDropPreset,
                    onToggleFavorite = viewModel::toggleMilkDropFavorite,
                    onDeletePreset = viewModel::deleteImportedMilkDropPreset,
                    onImportFiles = viewModel::importMilkDropFiles,
                    onImportFolder = viewModel::importMilkDropFolder,
                    onTogglePlayPause = viewModel::togglePlayPause
                )
            }
            composable(AuralisDestination.SETTINGS.route) {
                SettingsScreen(
                    uiState = uiState,
                    onSelectTheme = viewModel::setThemePreference,
                    onSelectControlMode = viewModel::setControlMode,
                    onToggleGapless = viewModel::setGaplessPlayback,
                    onToggleReplayGain = viewModel::setReplayGainEnabled,
                    onToggleKeepScreenOn = viewModel::setKeepScreenOnVisualizer,
                    onToggleBlurredBackground = viewModel::setBlurredNowPlayingBackground,
                    onSelectOutputRouting = viewModel::setOutputRouting
                )
            }
        }
    }
}
