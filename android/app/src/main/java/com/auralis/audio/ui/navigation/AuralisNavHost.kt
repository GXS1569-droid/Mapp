package com.auralis.audio.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.auralis.audio.R
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.MiniPlayerBar
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.screen.AboutScreen
import com.auralis.audio.ui.screen.DashboardScreen
import com.auralis.audio.ui.screen.EffectsScreen
import com.auralis.audio.ui.screen.EqualizerScreen
import com.auralis.audio.ui.screen.LibraryBrowseSection
import com.auralis.audio.ui.screen.LibraryScreen
import com.auralis.audio.ui.screen.PlayerScreen
import com.auralis.audio.ui.screen.SettingsScreen
import com.auralis.audio.ui.screen.ShaderDetailsScreen
import com.auralis.audio.ui.screen.ShaderLibraryScreen
import com.auralis.audio.ui.screen.VisualizerScreen
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import com.auralis.audio.ui.viewmodel.AuralisUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuralisRootScaffold(
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AuralisDestination.DASHBOARD.route
    val currentDestination = AuralisDestination.fromRoute(currentRoute)

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    val isFullScreenVisualizer =
        currentRoute == AuralisDestination.VISUALIZER.route && uiState.visualizer.isFullScreen

    val showMiniPlayer = !isFullScreenVisualizer &&
        currentRoute != AuralisDestination.PLAYER.route &&
        uiState.playback.currentTrack != null

    LaunchedEffect(currentRoute) {
        if (currentRoute != AuralisDestination.VISUALIZER.route && uiState.visualizer.isFullScreen) {
            viewModel.setVisualizerFullScreen(false)
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        coroutineScope.launch { drawerState.close() }
    }

    val navigateTo: (AuralisDestination) -> Unit = { destination ->
        if (destination.route != currentRoute) {
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
        if (drawerState.isOpen) {
            coroutineScope.launch { drawerState.close() }
        }
    }

    val openPlayer: () -> Unit = {
        if (currentRoute != AuralisDestination.PLAYER.route) {
            navController.navigate(AuralisDestination.PLAYER.route) {
                launchSingleTop = true
            }
        }
        if (drawerState.isOpen) {
            coroutineScope.launch { drawerState.close() }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isFullScreenVisualizer,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(304.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                AuralisDrawerContent(
                    uiState = uiState,
                    viewModel = viewModel,
                    currentRoute = currentRoute,
                    onSelectDestination = navigateTo,
                    onOpenNowPlaying = openPlayer
                )
            }
        }
    ) {
        Scaffold(
            modifier = modifier,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (!isFullScreenVisualizer) {
                    TopAppBar(
                        navigationIcon = {
                            if (currentDestination == AuralisDestination.PLAYER ||
                                currentDestination == AuralisDestination.SHADER_DETAILS
                            ) {
                                IconButton(onClick = { navController.popBackStack() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Back"
                                    )
                                }
                            } else {
                                IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Menu,
                                        contentDescription = "Open navigation menu"
                                    )
                                }
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = currentDestination.label,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            if (currentDestination != AuralisDestination.PLAYER && uiState.playback.currentTrack != null) {
                                IconButton(onClick = openPlayer) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayCircle,
                                        contentDescription = "Open Now Playing",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            },
            bottomBar = {
                if (showMiniPlayer) {
                    MiniPlayerBar(
                        playback = uiState.playback,
                        artworkManager = viewModel.artworkManager,
                        artworkRevision = uiState.library.artworkRevision,
                        onOpenNowPlaying = openPlayer,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSkipNext = viewModel::skipToNext
                    )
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
                        onScanDeviceMusic = viewModel::scanDeviceMusic,
                        onPickAudioFiles = viewModel::loadAudioUris,
                        onPlayLibraryTracks = { tracks, idx ->
                            viewModel.playLibraryTracks(tracks, idx)
                        },
                        onShuffleAllTracks = viewModel::shuffleAndPlayTracks,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSkipNext = viewModel::skipToNext,
                        onNavigate = { dest ->
                            if (dest == AuralisDestination.PLAYER) openPlayer() else navigateTo(dest)
                        }
                    )
                }

                // Library Drawer Destinations
                composable(AuralisDestination.SONGS.route) {
                    LibraryHostScreen(LibraryBrowseSection.SONGS, uiState, viewModel, openPlayer)
                }
                composable(AuralisDestination.ALBUMS.route) {
                    LibraryHostScreen(LibraryBrowseSection.ALBUMS, uiState, viewModel, openPlayer)
                }
                composable(AuralisDestination.ARTISTS.route) {
                    LibraryHostScreen(LibraryBrowseSection.ARTISTS, uiState, viewModel, openPlayer)
                }
                composable(AuralisDestination.FOLDERS.route) {
                    LibraryHostScreen(LibraryBrowseSection.FOLDERS, uiState, viewModel, openPlayer)
                }
                composable(AuralisDestination.PLAYLISTS.route) {
                    LibraryHostScreen(LibraryBrowseSection.PLAYLISTS, uiState, viewModel, openPlayer)
                }
                composable(AuralisDestination.FAVORITES.route) {
                    LibraryHostScreen(LibraryBrowseSection.FAVORITES, uiState, viewModel, openPlayer)
                }

                // Now Playing
                composable(AuralisDestination.PLAYER.route) {
                    PlayerScreen(
                        uiState = uiState,
                        artworkManager = viewModel.artworkManager,
                        onScanDeviceMusic = viewModel::scanDeviceMusic,
                        onPickAudioFiles = viewModel::loadAudioUris,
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
                        onToggleFavorite = viewModel::toggleFavoriteTrack,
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
                        onOpenVisualizer = { navigateTo(AuralisDestination.VISUALIZER) },
                        onBrowseSongs = { navigateTo(AuralisDestination.SONGS) }
                    )
                }

                // Audio Processing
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
                        renderer = viewModel.visualizerRenderer,
                        onToggleVisualizer = viewModel::setVisualizerEnabled,
                        onSetFullScreen = viewModel::setVisualizerFullScreen,
                        onSelectVisualizationMode = viewModel::setVisualizationMode,
                        onSelectShader = viewModel::selectShader,
                        onUpdateIsfInputValue = viewModel::updateIsfInputValue,
                        onSelectIsfImageUri = viewModel::selectIsfImageUri,
                        onTriggerIsfEvent = viewModel::triggerIsfEvent,
                        onResetIsfInputs = viewModel::resetIsfInputsToDefaults,
                        onImportIsfFromUri = viewModel::importIsfFromUri,
                        onImportShaderFromUri = viewModel::importShaderFromUri,
                        onDeleteLocalShader = viewModel::deleteLocalShader,
                        onClearIsfImportStatus = viewModel::clearIsfImportStatus,
                        onOpenShaderLibrary = { navigateTo(AuralisDestination.SHADER_LIBRARY) },
                        onOpenShaderDetails = { shaderId ->
                            navController.navigate(AuralisDestination.shaderDetailsRoute(shaderId)) {
                                launchSingleTop = true
                            }
                        },
                        onUpdateOscilloscopeSettings = viewModel::updateOscilloscopeSettings,
                        onResetOscilloscopeSettings = viewModel::resetOscilloscopeSettings,
                        onUpdateSensitivity = viewModel::updateVisualizerSensitivity,
                        onUpdateBrightness = viewModel::updateVisualizerBrightness,
                        onUpdateTargetFps = viewModel::updateVisualizerTargetFps,
                        onUpdateQuality = viewModel::updateVisualizerQuality,
                        onTouchInput = viewModel::onVisualizerTouchInput,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSurfaceActiveChanged = viewModel::setVisualizerSurfaceActive
                    )
                }

                composable(AuralisDestination.SHADER_LIBRARY.route) {
                    ShaderLibraryScreen(
                        uiState = uiState,
                        onSelectCollection = viewModel::setShaderLibraryCollection,
                        onUpdateSearchQuery = viewModel::setShaderLibrarySearchQuery,
                        onSelectSortOrder = viewModel::setShaderLibrarySortOrder,
                        onUpdateFilter = viewModel::updateShaderLibraryFilter,
                        onResetFilters = viewModel::resetShaderLibraryFilters,
                        onImportShaderFromUri = viewModel::importShaderFromUri,
                        onActivateShader = { shaderId ->
                            viewModel.selectShader(shaderId)
                            navigateTo(AuralisDestination.VISUALIZER)
                        },
                        onOpenShaderDetails = { shaderId ->
                            navController.navigate(AuralisDestination.shaderDetailsRoute(shaderId)) {
                                launchSingleTop = true
                            }
                        },
                        onToggleFavorite = viewModel::toggleShaderFavorite,
                        onDeleteImportedShader = viewModel::deleteLocalShader,
                        onRestoreBuiltIns = viewModel::restoreBuiltInShaders,
                        onClearStatusMessage = viewModel::clearShaderLibraryStatus,
                        onRequestThumbnail = { entry -> viewModel.requestShaderThumbnail(entry) },
                        getCachedThumbnail = viewModel::getCachedShaderThumbnail,
                        isThumbnailFailed = viewModel::isShaderThumbnailFailed
                    )
                }

                composable(
                    route = AuralisDestination.SHADER_DETAILS.route,
                    arguments = listOf(
                        navArgument("shaderId") { type = NavType.StringType }
                    )
                ) { backStackEntry ->
                    val shaderId = backStackEntry.arguments?.getString("shaderId").orEmpty()
                    ShaderDetailsScreen(
                        shaderId = shaderId,
                        uiState = uiState,
                        onOpenInVisualizer = { id ->
                            viewModel.selectShader(id)
                            navigateTo(AuralisDestination.VISUALIZER)
                        },
                        onToggleFavorite = viewModel::toggleShaderFavorite,
                        onAddTag = viewModel::addShaderTag,
                        onRemoveTag = viewModel::removeShaderTag,
                        onSetCategory = viewModel::setShaderCategory,
                        onSetBuiltInAvailable = viewModel::setBuiltInShaderAvailable,
                        onDeleteImportedShader = viewModel::deleteLocalShader,
                        onRequestThumbnail = { entry, force ->
                            viewModel.requestShaderThumbnail(entry, force)
                        },
                        getCachedThumbnail = viewModel::getCachedShaderThumbnail,
                        isThumbnailFailed = viewModel::isShaderThumbnailFailed,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(AuralisDestination.SETTINGS.route) {
                    SettingsScreen(
                        uiState = uiState,
                        onSelectTheme = viewModel::setThemePreference,
                        onToggleDynamicAccent = viewModel::setDynamicAccentEnabled,
                        onSelectManualAccent = viewModel::setManualAccentPreset,
                        onSelectControlMode = viewModel::setControlMode,
                        onToggleGapless = viewModel::setGaplessPlayback,
                        onToggleReplayGain = viewModel::setReplayGainEnabled,
                        onToggleKeepScreenOn = viewModel::setKeepScreenOnVisualizer,
                        onToggleBlurredBackground = viewModel::setBlurredNowPlayingBackground,
                        onSelectOutputRouting = viewModel::setOutputRouting,
                        onUpdateVisualizerQuality = viewModel::updateVisualizerQuality,
                        onUpdateVisualizerTargetFps = viewModel::updateVisualizerTargetFps,
                        onScanDeviceMusic = viewModel::scanDeviceMusic,
                        onPickAudioFiles = viewModel::loadAudioUris,
                        onOpenEqualizer = { navigateTo(AuralisDestination.EQUALIZER) },
                        onOpenEffects = { navigateTo(AuralisDestination.EFFECTS) },
                        onOpenVisualizer = { navigateTo(AuralisDestination.VISUALIZER) },
                        onOpenAbout = { navigateTo(AuralisDestination.ABOUT) }
                    )
                }

                composable(AuralisDestination.ABOUT.route) {
                    AboutScreen(uiState = uiState)
                }
            }
        }
    }
}

@Composable
private fun LibraryHostScreen(
    section: LibraryBrowseSection,
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    onOpenNowPlaying: () -> Unit
) {
    LibraryScreen(
        section = section,
        uiState = uiState,
        artworkManager = viewModel.artworkManager,
        onScanDeviceMusic = viewModel::scanDeviceMusic,
        onPickAudioFiles = viewModel::loadAudioUris,
        onPlayLibraryTracks = viewModel::playLibraryTracks,
        onShuffleTracks = viewModel::shuffleAndPlayTracks,
        onAddToQueue = viewModel::addTrackToQueue,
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
        onOpenNowPlaying = onOpenNowPlaying
    )
}

@Composable
private fun AuralisDrawerContent(
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    currentRoute: String,
    onSelectDestination: (AuralisDestination) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val activeTrack = uiState.playback.currentTrack

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp)
    ) {
        // Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF090C11))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_auralis_logo),
                    contentDescription = "Auralis",
                    modifier = Modifier.size(26.dp)
                )
            }
            Column {
                Text(
                    text = "Auralis",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${uiState.library.tracks.size} tracks",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Compact Current Track Indicator
        if (activeTrack != null) {
            val drawerArt = rememberTrackArtwork(
                track = activeTrack,
                artworkManager = viewModel.artworkManager,
                artworkRevision = uiState.library.artworkRevision,
                maxDimensionPx = 120
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenNowPlaying),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AlbumArtworkCover(
                        track = activeTrack,
                        resolvedArtwork = drawerArt,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeTrack.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeTrack.artist,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        AuralisDrawerSection.entries.forEachIndexed { sectionIndex, section ->
            if (sectionIndex > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )
            }
            Text(
                text = section.title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
            )
            val sectionItems = AuralisDestination.entries.filter { it.drawerSection == section }
            sectionItems.forEach { dest ->
                val isSelected = currentRoute == dest.route
                NavigationDrawerItem(
                    label = { Text(dest.label, maxLines = 1) },
                    selected = isSelected,
                    onClick = { onSelectDestination(dest) },
                    icon = { Icon(dest.icon, contentDescription = null) },
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }
        }
    }
}
