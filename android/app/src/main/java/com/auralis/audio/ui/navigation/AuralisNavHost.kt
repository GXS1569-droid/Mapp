package com.auralis.audio.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Palette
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.auralis.audio.R
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiNavBarPosition
import com.auralis.audio.domain.model.UiNavBarStyle
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.ui.components.AlbumArtworkCover
import com.auralis.audio.ui.components.MiniPlayerBar
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.AuralisBackdropLayer
import com.auralis.audio.ui.design.LocalAuralisMotionReduced
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.design.auralisEnterTransition
import com.auralis.audio.ui.design.auralisExitTransition
import com.auralis.audio.ui.features.FeatureTileExecutionCallbacks
import com.auralis.audio.ui.features.FeatureTileRegistry
import com.auralis.audio.ui.features.executeFeatureTile
import com.auralis.audio.ui.screen.AboutScreen
import com.auralis.audio.ui.screen.AudioStudioScreen
import com.auralis.audio.ui.screen.CustomizeFeaturesScreen
import com.auralis.audio.ui.screen.DashboardScreen
import com.auralis.audio.ui.screen.LibraryBrowseSection
import com.auralis.audio.ui.screen.LibraryScreen
import com.auralis.audio.ui.screen.PlayerScreen
import com.auralis.audio.ui.screen.SettingsScreen
import com.auralis.audio.ui.screen.UiStudioScreen
import com.auralis.audio.ui.screen.VisualizerBrowserScreen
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

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(viewModel, lifecycleOwner) {
        viewModel.setUiForegroundActive(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        )
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setUiForegroundActive(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setUiForegroundActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val uiConfig = LocalAuralisUiConfig.current
    val reducedMotion = LocalAuralisMotionReduced.current

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    var activeEqTabName by rememberSaveable { mutableStateOf(EqualizerWorkspaceTab.GRAPHIC.name) }
    val activeEqTab = runCatching { EqualizerWorkspaceTab.valueOf(activeEqTabName) }
        .getOrDefault(EqualizerWorkspaceTab.GRAPHIC)

    val isFullScreenVisualizer =
        currentDestination == AuralisDestination.VISUALIZER && uiState.visualizer.isFullScreen

    val showMiniPlayer = !isFullScreenVisualizer &&
        currentDestination != AuralisDestination.PLAYER &&
        currentDestination != AuralisDestination.UI_STUDIO &&
        currentDestination != AuralisDestination.CUSTOMIZE_FEATURES &&
        uiState.playback.currentTrack != null

    val navBarVisible = uiConfig.layoutFor(CustomizableScreenId.BOTTOM_NAVIGATION)
        .isVisible(UiComponentId.NAV_TAB_BAR)

    LaunchedEffect(currentRoute) {
        if (currentDestination != AuralisDestination.VISUALIZER && uiState.visualizer.isFullScreen) {
            viewModel.setVisualizerFullScreen(false)
        }
        currentDestination.eqWorkspaceTab?.let { mappedTab ->
            activeEqTabName = mappedTab.name
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        coroutineScope.launch { drawerState.close() }
    }

    val context = LocalContext.current
    val scanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.scanDeviceMusic()
        }
    }
    val triggerMusicScan: () -> Unit = {
        if (LocalMusicScanner.hasAudioPermission(context)) {
            viewModel.scanDeviceMusic()
        } else {
            scanPermissionLauncher.launch(LocalMusicScanner.requiredAudioPermission())
        }
    }

    val navigateTo: (AuralisDestination) -> Unit = { destination ->
        destination.eqWorkspaceTab?.let { tab ->
            activeEqTabName = tab.name
        }
        val targetRoute = when (destination) {
            AuralisDestination.EQUALIZER,
            AuralisDestination.PARAMETRIC_EQ,
            AuralisDestination.TONE,
            AuralisDestination.EFFECTS -> AuralisDestination.AUDIO_STUDIO.route
            else -> destination.route
        }
        if (targetRoute != currentRoute) {
            navController.navigate(targetRoute) {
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
        if (currentDestination != AuralisDestination.PLAYER) {
            navController.navigate(AuralisDestination.PLAYER.route) {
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

    val openCustomizeFeatures: (FeatureTileDestination) -> Unit = { targetDestination ->
        val route = "${AuralisDestination.CUSTOMIZE_FEATURES.route}?destination=${targetDestination.name}"
        navController.navigate(route) {
            launchSingleTop = true
        }
        if (drawerState.isOpen) {
            coroutineScope.launch { drawerState.close() }
        }
    }

    val baseExecutionCallbacks = FeatureTileExecutionCallbacks(
        onNavigate = { dest ->
            if (dest == AuralisDestination.PLAYER) openPlayer() else navigateTo(dest)
        },
        onOpenPlayer = openPlayer,
        onOpenCustomizeFeatures = openCustomizeFeatures,
        onTriggerMusicScan = triggerMusicScan
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isFullScreenVisualizer,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(304.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha.coerceAtLeast(0.94f)),
                drawerContentColor = MaterialTheme.colorScheme.onSurface
            ) {
                AuralisDrawerContent(
                    uiState = uiState,
                    viewModel = viewModel,
                    currentRoute = currentRoute,
                    activeEqTab = activeEqTab,
                    onSelectDestination = navigateTo,
                    onOpenNowPlaying = openPlayer
                )
            }
        }
    ) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp && !isFullScreenVisualizer && navBarVisible
            val navAtTop = !isFullScreenVisualizer &&
                navBarVisible &&
                !useNavigationRail &&
                uiConfig.navigation.navBarPosition == UiNavBarPosition.TOP
            val navAtBottom = !isFullScreenVisualizer &&
                navBarVisible &&
                !useNavigationRail &&
                (uiConfig.navigation.navBarPosition == UiNavBarPosition.BOTTOM ||
                    uiConfig.navigation.navBarPosition == UiNavBarPosition.FLOATING)

            if (!isFullScreenVisualizer) {
                AuralisHostBackdrop(
                    uiState = uiState,
                    uiConfig = uiConfig,
                    viewModel = viewModel
                )
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavigationRail) {
                    AuralisAdaptiveNavRail(
                        uiConfig = uiConfig,
                        currentDestination = currentDestination,
                        onSelectDestination = { dest ->
                            if (dest == AuralisDestination.PLAYER) openPlayer()
                            else navigateTo(dest)
                        }
                    )
                }

                Scaffold(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    containerColor = if (isFullScreenVisualizer) Color.Black else Color.Transparent,
                    contentColor = if (isFullScreenVisualizer) Color.White else MaterialTheme.colorScheme.onBackground,
                    topBar = {
                        if (!isFullScreenVisualizer) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                TopAppBar(
                                    navigationIcon = {
                                        if (currentDestination == AuralisDestination.ABOUT ||
                                            currentDestination == AuralisDestination.VISUALIZER_BROWSER ||
                                            currentDestination == AuralisDestination.UI_STUDIO ||
                                            currentDestination == AuralisDestination.CUSTOMIZE_FEATURES
                                        ) {
                                            IconButton(onClick = { navController.popBackStack() }) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                                    contentDescription = "Back",
                                                    tint = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        } else {
                                            IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Menu,
                                                    contentDescription = "Open navigation drawer",
                                                    tint = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    },
                                    title = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (currentDestination == AuralisDestination.DASHBOARD) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                                        .border(
                                                            width = 1.dp,
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                                            shape = RoundedCornerShape(8.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Image(
                                                        painter = painterResource(R.drawable.ic_auralis_logo),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                                val titleText = when {
                                                    currentDestination == AuralisDestination.DASHBOARD -> "Auralis"
                                                    currentDestination == AuralisDestination.AUDIO_STUDIO ||
                                                        currentDestination == AuralisDestination.EQUALIZER ||
                                                        currentDestination == AuralisDestination.EFFECTS ->
                                                        "Audio Studio · ${activeEqTab.label}"
                                                    currentDestination == AuralisDestination.PLAYER &&
                                                        uiState.playback.queue.isNotEmpty() &&
                                                        uiState.playback.currentIndex >= 0 ->
                                                        "Now Playing · ${uiState.playback.currentIndex + 1}/${uiState.playback.queue.size}"
                                                    else -> currentDestination.label
                                                }
                                                Text(
                                                    text = titleText,
                                                    style = MaterialTheme.typography.titleLarge.copy(
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (currentDestination == AuralisDestination.DASHBOARD && uiState.library.tracks.isNotEmpty()) {
                                                    Text(
                                                        text = "${uiState.library.tracks.size} tracks · ${uiState.library.albums.size} albums",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    actions = {
                                        if (currentDestination == AuralisDestination.PLAYER) {
                                            IconButton(
                                                onClick = {
                                                    viewModel.setPlayerInlineVisualizer(!uiState.settings.playerInlineVisualizer)
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.AutoGraph,
                                                    contentDescription = "Toggle inline visualizer",
                                                    tint = if (uiState.settings.playerInlineVisualizer) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                            IconButton(onClick = { navigateTo(AuralisDestination.AUDIO_STUDIO) }) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Equalizer,
                                                    contentDescription = "Open Audio Studio",
                                                    tint = if (uiState.equalizer.enabled || uiState.effects.effectsMasterEnabled) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                        } else if (currentDestination == AuralisDestination.UI_STUDIO) {
                                            Text(
                                                text = uiConfig.designSystem.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(end = 12.dp)
                                            )
                                        } else {
                                            if (uiState.playback.currentTrack != null) {
                                                IconButton(onClick = openPlayer) {
                                                    Box(contentAlignment = Alignment.TopEnd) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.PlayCircle,
                                                            contentDescription = "Open Now Playing",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                        if (uiState.playback.isPlaying) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(7.dp)
                                                                    .clip(CircleShape)
                                                                    .background(MaterialTheme.colorScheme.primary)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface.copy(
                                            alpha = if (uiConfig.designSystem == UiDesignSystem.MINIMAL_FUSION) 0.97f else 0.93f
                                        ),
                                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                                        actionIconContentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                                if (!navAtTop) {
                                    HorizontalDivider(
                                        thickness = 0.8.dp,
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                    )
                                }

                            if (navAtTop) {
                                AuralisAdaptiveNavBar(
                                    uiConfig = uiConfig,
                                    currentDestination = currentDestination,
                                    onSelectDestination = { dest ->
                                        if (dest == AuralisDestination.PLAYER) openPlayer()
                                        else navigateTo(dest)
                                    }
                                )
                            }

                            if (uiState.studioState.isEditing &&
                                uiState.studioState.livePreviewAcrossApp &&
                                currentRoute != AuralisDestination.UI_STUDIO.route
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Palette,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Live Studio Preview (${uiConfig.designSystem.displayName})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            TextButton(onClick = { navigateTo(AuralisDestination.UI_STUDIO) }) {
                                                Text("Studio")
                                            }
                                            TextButton(onClick = { viewModel.applyStudioDraft() }) {
                                                Text("Apply")
                                            }
                                            TextButton(onClick = { viewModel.discardStudioDraft() }) {
                                                Text("Discard", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!isFullScreenVisualizer && (showMiniPlayer || navAtBottom)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            if (showMiniPlayer) {
                                MiniPlayerBar(
                                    playback = uiState.playback,
                                    artworkManager = viewModel.artworkManager,
                                    artworkRevision = uiState.library.artworkRevision,
                                    onOpenNowPlaying = openPlayer,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onSkipNext = viewModel::skipToNext,
                                    onSkipPrevious = viewModel::skipToPrevious,
                                    onVolumeChange = viewModel::setVolume,
                                    onToggleMute = viewModel::toggleMute,
                                    activeMiniTiles = FeatureTileRegistry.activeDefinitionsFor(
                                        uiState.featureCustomization,
                                        FeatureTileDestination.MINI_PLAYER_CONTROLS
                                    ),
                                    uiState = uiState,
                                    onExecuteFeatureTile = { tile ->
                                        executeFeatureTile(
                                            definition = tile,
                                            uiState = uiState,
                                            viewModel = viewModel,
                                            callbacks = baseExecutionCallbacks
                                        )
                                    }
                                )
                            }
                            if (navAtBottom) {
                                AuralisAdaptiveNavBar(
                                    uiConfig = uiConfig,
                                    currentDestination = currentDestination,
                                    onSelectDestination = { dest ->
                                        if (dest == AuralisDestination.PLAYER) openPlayer()
                                        else navigateTo(dest)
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
                    enterTransition = { auralisEnterTransition(uiConfig.animation, reducedMotion) },
                    exitTransition = { auralisExitTransition(uiConfig.animation, reducedMotion) },
                    popEnterTransition = { auralisEnterTransition(uiConfig.animation, reducedMotion) },
                    popExitTransition = { auralisExitTransition(uiConfig.animation, reducedMotion) },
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
                        },
                        onExecuteFeatureTile = { tile ->
                            executeFeatureTile(
                                definition = tile,
                                uiState = uiState,
                                viewModel = viewModel,
                                callbacks = baseExecutionCallbacks
                            )
                        },
                        onOpenCustomizeFeatures = {
                            openCustomizeFeatures(FeatureTileDestination.HOME_SHORTCUTS)
                        }
                    )
                }

                // Library Destinations
                val executeLibraryTile: (com.auralis.audio.domain.model.FeatureTileDefinition) -> Unit = { tile ->
                    executeFeatureTile(
                        definition = tile,
                        uiState = uiState,
                        viewModel = viewModel,
                        callbacks = baseExecutionCallbacks
                    )
                }
                val openCustomizeLibrary: () -> Unit = {
                    openCustomizeFeatures(FeatureTileDestination.LIBRARY_QUICK_ACTIONS)
                }

                composable(AuralisDestination.SONGS.route) {
                    LibraryHostScreen(LibraryBrowseSection.SONGS, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.ALBUMS.route) {
                    LibraryHostScreen(LibraryBrowseSection.ALBUMS, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.ARTISTS.route) {
                    LibraryHostScreen(LibraryBrowseSection.ARTISTS, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.GENRES.route) {
                    LibraryHostScreen(LibraryBrowseSection.GENRES, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.FOLDERS.route) {
                    LibraryHostScreen(LibraryBrowseSection.FOLDERS, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.PLAYLISTS.route) {
                    LibraryHostScreen(LibraryBrowseSection.PLAYLISTS, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.FAVORITES.route) {
                    LibraryHostScreen(LibraryBrowseSection.FAVORITES, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.RECENTLY_PLAYED.route) {
                    LibraryHostScreen(LibraryBrowseSection.RECENTLY_PLAYED, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.RECENTLY_ADDED.route) {
                    LibraryHostScreen(LibraryBrowseSection.RECENTLY_ADDED, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }
                composable(AuralisDestination.QUEUE.route) {
                    LibraryHostScreen(LibraryBrowseSection.QUEUE, uiState, viewModel, openPlayer, navigateTo, executeLibraryTile, openCustomizeLibrary)
                }

                // Now Playing
                composable(AuralisDestination.PLAYER.route) {
                    PlayerScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        isRouteActive = currentDestination == AuralisDestination.PLAYER,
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
                        onToggleInlineVisualizer = viewModel::setPlayerInlineVisualizer,
                        onSurfaceActiveChanged = viewModel::setVisualizerSurfaceActive,
                        onTouchVisualizer = viewModel::onVisualizerTouchInput,
                        onOpenArtworkFinder = viewModel::openArtworkFinder,
                        onCloseArtworkFinder = viewModel::closeArtworkFinder,
                        onUpdateArtworkSearchFields = viewModel::updateArtworkSearchFields,
                        onSearchOnlineArtwork = viewModel::searchOnlineArtwork,
                        onSelectArtworkCandidate = viewModel::selectArtworkCandidate,
                        onDownloadAndApplyArtwork = viewModel::downloadAndApplySelectedArtwork,
                        onAssignLocalArtworkUri = viewModel::assignLocalArtworkUri,
                        onRemoveAssignedArtwork = viewModel::removeAssignedArtwork,
                        onToggleWeakArtworkMatches = viewModel::toggleShowWeakArtworkMatches,
                        onOpenEqualizer = {
                            activeEqTabName = EqualizerWorkspaceTab.GRAPHIC.name
                            navigateTo(AuralisDestination.AUDIO_STUDIO)
                        },
                        onOpenEffects = {
                            activeEqTabName = EqualizerWorkspaceTab.EFFECTS.name
                            navigateTo(AuralisDestination.AUDIO_STUDIO)
                        },
                        onOpenVisualizer = { navigateTo(AuralisDestination.VISUALIZER) },
                        onBrowseSongs = { navigateTo(AuralisDestination.SONGS) },
                        onVolumeChange = viewModel::setVolume,
                        onToggleMute = viewModel::toggleMute,
                        onExecuteFeatureTile = { tile, openQueueSheet, openLyricsSheet, openTempoSheet ->
                            executeFeatureTile(
                                definition = tile,
                                uiState = uiState,
                                viewModel = viewModel,
                                callbacks = baseExecutionCallbacks.copy(
                                    onOpenQueueSheetLocally = openQueueSheet,
                                    onOpenLyricsSheetLocally = openLyricsSheet,
                                    onOpenTempoSheetLocally = openTempoSheet,
                                    onOpenArtworkTargetLocally = { target ->
                                        viewModel.openArtworkFinder(target)
                                    }
                                )
                            )
                        },
                        onOpenCustomizeFeatures = {
                            openCustomizeFeatures(FeatureTileDestination.NOW_PLAYING_ACTIONS)
                        }
                    )
                }

                // Unified Audio Studio (Swipeable Equalizer + Effects)
                val executeAudioStudioTile: (com.auralis.audio.domain.model.FeatureTileDefinition) -> Unit = { tile ->
                    executeFeatureTile(
                        definition = tile,
                        uiState = uiState,
                        viewModel = viewModel,
                        callbacks = baseExecutionCallbacks
                    )
                }
                val openCustomizeAudioStudio: () -> Unit = {
                    openCustomizeFeatures(FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS)
                }

                composable(AuralisDestination.AUDIO_STUDIO.route) {
                    AudioStudioScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        activeWorkspaceTab = activeEqTab,
                        onSelectWorkspaceTab = { tab -> activeEqTabName = tab.name },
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
                        onDeletePreset = viewModel::deleteCustomPreset,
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
                        onDeleteEffectPreset = viewModel::deleteCustomEffectPreset,
                        onExecuteFeatureTile = executeAudioStudioTile,
                        onOpenCustomizeFeatures = openCustomizeAudioStudio
                    )
                }

                composable(AuralisDestination.EQUALIZER.route) {
                    AudioStudioScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        activeWorkspaceTab = EqualizerWorkspaceTab.GRAPHIC,
                        onSelectWorkspaceTab = { tab -> activeEqTabName = tab.name },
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
                        onDeletePreset = viewModel::deleteCustomPreset,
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
                        onDeleteEffectPreset = viewModel::deleteCustomEffectPreset,
                        onExecuteFeatureTile = executeAudioStudioTile,
                        onOpenCustomizeFeatures = openCustomizeAudioStudio
                    )
                }

                composable(AuralisDestination.EFFECTS.route) {
                    AudioStudioScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        activeWorkspaceTab = EqualizerWorkspaceTab.EFFECTS,
                        onSelectWorkspaceTab = { tab -> activeEqTabName = tab.name },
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
                        onDeletePreset = viewModel::deleteCustomPreset,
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
                        onDeleteEffectPreset = viewModel::deleteCustomEffectPreset,
                        onExecuteFeatureTile = executeAudioStudioTile,
                        onOpenCustomizeFeatures = openCustomizeAudioStudio
                    )
                }

                composable(AuralisDestination.VISUALIZER.route) {
                    val focusVisPresetsSignal by viewModel.pendingVisualizerFocusPresets.collectAsStateWithLifecycle()
                    VisualizerScreen(
                        uiState = uiState,
                        renderer = viewModel.visualizerRenderer,
                        isRouteActive = currentDestination == AuralisDestination.VISUALIZER,
                        onToggleVisualizer = viewModel::setVisualizerEnabled,
                        onSetFullScreen = viewModel::setVisualizerFullScreen,
                        onSelectVisualizationMode = viewModel::setVisualizationMode,
                        onSelectVisualization = viewModel::selectVisualization,
                        onNextVisualization = viewModel::nextVisualization,
                        onPreviousVisualization = viewModel::previousVisualization,
                        onUpdateVisualizationConfig = viewModel::updateVisualizationConfig,
                        onResetVisualizationConfig = viewModel::resetActiveVisualizationConfig,
                        onToggleFavoriteVisualization = viewModel::toggleFavoriteVisualization,
                        onApplyVisualPreset = viewModel::applyVisualPreset,
                        onSaveVisualPreset = viewModel::saveCurrentAsVisualPreset,
                        onDuplicateVisualPreset = viewModel::duplicateVisualPreset,
                        onRenameVisualPreset = viewModel::renameVisualPreset,
                        onDeleteVisualPreset = viewModel::deleteVisualPreset,
                        onExportVisualPreset = viewModel::exportVisualPresetJson,
                        onImportVisualPresetJson = viewModel::importVisualPresetJson,
                        onClearVisualPresetStatus = viewModel::clearVisualPresetStatus,
                        onOpenBrowser = { navigateTo(AuralisDestination.VISUALIZER_BROWSER) },
                        onUpdateOscilloscopeSettings = viewModel::updateOscilloscopeSettings,
                        onResetOscilloscopeSettings = viewModel::resetOscilloscopeSettings,
                        onUpdateSensitivity = viewModel::updateVisualizerSensitivity,
                        onUpdateBrightness = viewModel::updateVisualizerBrightness,
                        onUpdateTargetFps = viewModel::updateVisualizerTargetFps,
                        onUpdateQuality = viewModel::updateVisualizerQuality,
                        onUpdateDelayMs = viewModel::updateVisualizerDelayMs,
                        onTouchInput = viewModel::onVisualizerTouchInput,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSkipNext = viewModel::skipToNext,
                        onSkipPrevious = viewModel::skipToPrevious,
                        onSurfaceActiveChanged = viewModel::setVisualizerSurfaceActive,
                        onAdvanceSmart = viewModel::advanceSmartVisualization,
                        onUpdatePerformanceMode = viewModel::setVisualizationPerformanceMode,
                        onUpdateAutoSwitchConfig = viewModel::updateVisualizationAutoSwitchConfig,
                        onEnqueueVisualization = viewModel::enqueueVisualization,
                        onRemoveFromQueue = viewModel::removeFromVisualizationQueue,
                        onClearQueue = viewModel::clearVisualizationQueue,
                        onSelectPlaylist = viewModel::selectVisualizationPlaylist,
                        onCreatePlaylist = viewModel::createVisualizationPlaylist,
                        onAddActiveToPlaylist = viewModel::addVisualizationToPlaylist,
                        onDeletePlaylist = viewModel::deleteVisualizationPlaylist,
                        onExecuteFeatureTile = { tile ->
                            executeFeatureTile(
                                definition = tile,
                                uiState = uiState,
                                viewModel = viewModel,
                                callbacks = baseExecutionCallbacks
                            )
                        },
                        onOpenCustomizeFeatures = {
                            openCustomizeFeatures(FeatureTileDestination.VISUALIZATION_SHORTCUTS)
                        },
                        focusPresetsSignal = focusVisPresetsSignal,
                        onConsumeFocusPresets = viewModel::consumeVisualizerFocusPresets,
                        onSetLaserShowOperatingMode = viewModel::setLaserShowOperatingMode,
                        onSelectLaserShowScene = viewModel::selectLaserShowScene,
                        onTriggerNextLaserShowScene = viewModel::triggerNextLaserShowScene,
                        onSelectLaserShowBeamStyle = viewModel::selectLaserShowBeamStyle,
                        onUpdateLaserShowSettings = viewModel::updateLaserShowSettings,
                        onResetLaserShowSettings = viewModel::resetLaserShowSettings,
                        onApplyLaserShowPreset = viewModel::applyLaserShowPreset,
                        onSaveCustomLaserShowPreset = viewModel::saveCustomLaserShowPreset,
                        onRenameCustomLaserShowPreset = viewModel::renameCustomLaserShowPreset,
                        onDuplicateLaserShowPreset = viewModel::duplicateLaserShowPreset,
                        onDeleteCustomLaserShowPreset = viewModel::deleteCustomLaserShowPreset,
                        onClearLaserShowPresetStatus = viewModel::clearLaserShowPresetStatus
                    )
                }

                composable(AuralisDestination.VISUALIZER_BROWSER.route) {
                    VisualizerBrowserScreen(
                        uiState = uiState,
                        onSelectVisualization = { visualizationId ->
                            viewModel.selectVisualization(visualizationId)
                            navigateTo(AuralisDestination.VISUALIZER)
                        },
                        onToggleFavorite = viewModel::toggleFavoriteVisualization,
                        onApplyPreset = { preset ->
                            viewModel.applyVisualPreset(preset)
                            navigateTo(AuralisDestination.VISUALIZER)
                        },
                        onLaunchFullscreen = { visualizationId ->
                            viewModel.selectVisualization(visualizationId)
                            viewModel.setVisualizerFullScreen(true)
                            navigateTo(AuralisDestination.VISUALIZER)
                        },
                        onEnqueueVisualization = viewModel::enqueueVisualization,
                        onSelectPlaylist = viewModel::selectVisualizationPlaylist,
                        onLaunchLaserShow = { scene ->
                            viewModel.launchLaserShow(scene)
                            navigateTo(AuralisDestination.VISUALIZER)
                        },
                        onLaunchLaserShowFullscreen = { scene ->
                            viewModel.launchLaserShow(scene)
                            viewModel.setVisualizerFullScreen(true)
                            navigateTo(AuralisDestination.VISUALIZER)
                        },
                        onEnableLaserShowAutoEvolution = {
                            viewModel.launchLaserShow(null)
                            viewModel.setLaserShowOperatingMode(LaserShowOperatingMode.AUTO_EVOLUTION)
                            navigateTo(AuralisDestination.VISUALIZER)
                        }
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
                        onTogglePlayerInlineVisualizer = viewModel::setPlayerInlineVisualizer,
                        onSelectOutputRouting = viewModel::setOutputRouting,
                        onUpdateVisualizerQuality = viewModel::updateVisualizerQuality,
                        onUpdateVisualizerTargetFps = viewModel::updateVisualizerTargetFps,
                        onUpdateVisualizerDelayMs = viewModel::updateVisualizerDelayMs,
                        onScanDeviceMusic = viewModel::scanDeviceMusic,
                        onPickAudioFiles = viewModel::loadAudioUris,
                        onOpenEqualizer = {
                            activeEqTabName = EqualizerWorkspaceTab.GRAPHIC.name
                            navigateTo(AuralisDestination.AUDIO_STUDIO)
                        },
                        onOpenEffects = {
                            activeEqTabName = EqualizerWorkspaceTab.EFFECTS.name
                            navigateTo(AuralisDestination.AUDIO_STUDIO)
                        },
                        onOpenVisualizer = { navigateTo(AuralisDestination.VISUALIZER) },
                        onOpenAbout = { navigateTo(AuralisDestination.ABOUT) },
                        onOpenUiStudio = {
                            viewModel.beginUiStudioEdit()
                            navigateTo(AuralisDestination.UI_STUDIO)
                        },
                        onOpenCustomizeFeatures = {
                            openCustomizeFeatures(FeatureTileDestination.HOME_SHORTCUTS)
                        },
                        onSelectDesignSystem = { system ->
                            viewModel.switchDesignSystem(system)
                        }
                    )
                }

                composable(AuralisDestination.UI_STUDIO.route) {
                    LaunchedEffect(Unit) {
                        viewModel.beginUiStudioEdit()
                    }
                    UiStudioScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        artworkManager = viewModel.artworkManager,
                        onExitStudio = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "${AuralisDestination.CUSTOMIZE_FEATURES.route}?destination={destination}",
                    arguments = listOf(
                        navArgument("destination") {
                            type = NavType.StringType
                            defaultValue = FeatureTileDestination.HOME_SHORTCUTS.name
                        }
                    )
                ) { entry ->
                    val destArg = entry.arguments?.getString("destination")
                    val initialDestination = runCatching {
                        FeatureTileDestination.valueOf(destArg.orEmpty())
                    }.getOrDefault(FeatureTileDestination.HOME_SHORTCUTS)
                    CustomizeFeaturesScreen(
                        uiState = uiState,
                        initialDestination = initialDestination,
                        onDone = { navController.popBackStack() },
                        onAddFeature = viewModel::addFeatureTile,
                        onRemoveFeature = viewModel::removeFeatureTile,
                        onReorderFeature = viewModel::reorderFeatureTile,
                        onRestoreDefaults = viewModel::restoreFeatureDefaults
                    )
                }

                composable(AuralisDestination.ABOUT.route) {
                    AboutScreen(uiState = uiState)
                }
            }
            }
            }
        }
    }
}

@Composable
private fun AuralisHostBackdrop(
    uiState: AuralisUiState,
    uiConfig: UiConfig,
    viewModel: AuralisMainViewModel
) {
    val activeTrack = uiState.playback.currentTrack
    val resolvedArt = if (activeTrack != null) {
        rememberTrackArtwork(
            track = activeTrack,
            artworkManager = viewModel.artworkManager,
            artworkRevision = uiState.library.artworkRevision,
            maxDimensionPx = 420
        )
    } else {
        null
    }
    val artBitmap = remember(resolvedArt?.bitmap) {
        resolvedArt?.bitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    val spectrumEnergy = if (uiConfig.background.audioReactiveTint &&
        uiConfig.animation.audioReactiveGlow &&
        uiState.playback.isPlaying
    ) {
        val snap by viewModel.liveSpectrum.collectAsStateWithLifecycle()
        if (snap.bands.isNotEmpty()) snap.bands.take(10).average().toFloat() else 0f
    } else {
        0f
    }

    AuralisBackdropLayer(
        uiConfig = uiConfig,
        albumArtBitmap = artBitmap,
        isPlaying = uiState.playback.isPlaying,
        spectrumEnergy = spectrumEnergy
    )
}

@Composable
private fun AuralisAdaptiveNavBar(
    uiConfig: UiConfig,
    currentDestination: AuralisDestination,
    onSelectDestination: (AuralisDestination) -> Unit
) {
    val nav = uiConfig.navigation
    val visibleTabIds = nav.visibleBottomTabs()
    val isFloating = nav.navBarPosition == UiNavBarPosition.FLOATING
    val style = nav.navBarStyle
    val reducedMotion = LocalAuralisMotionReduced.current
    val animMs = if (uiConfig.animation.enabled && !(uiConfig.animation.respectReducedMotion && reducedMotion)) {
        uiConfig.animation.durationMs(180)
    } else {
        0
    }

    val radius = when {
        isFloating || style == UiNavBarStyle.LIQUID_CAPSULE -> 24.dp
        style == UiNavBarStyle.GLASS_FLOAT -> 18.dp
        else -> 0.dp
    }
    val containerColor = when (style) {
        UiNavBarStyle.SOLID_DOCK -> MaterialTheme.colorScheme.surface
        UiNavBarStyle.GLASS_FLOAT -> MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha.coerceIn(0.62f, 0.94f))
        UiNavBarStyle.MINIMAL_HAIRLINE -> MaterialTheme.colorScheme.background
        UiNavBarStyle.NEON_EDGE -> MaterialTheme.colorScheme.background.copy(alpha = 0.95f)
        UiNavBarStyle.LIQUID_CAPSULE -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = uiConfig.colors.surfaceAlpha.coerceIn(0.68f, 0.96f))
    }
    val border = when (style) {
        UiNavBarStyle.MINIMAL_HAIRLINE -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
        UiNavBarStyle.NEON_EDGE -> BorderStroke(
            1.1.dp,
            Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.56f)
                )
            )
        )
        UiNavBarStyle.GLASS_FLOAT -> BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.20f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f)
                )
            )
        )
        UiNavBarStyle.LIQUID_CAPSULE -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f))
        UiNavBarStyle.SOLID_DOCK -> null
    }
    val outerModifier = if (isFloating || style == UiNavBarStyle.GLASS_FLOAT || style == UiNavBarStyle.LIQUID_CAPSULE) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    } else {
        Modifier.fillMaxWidth()
    }

    val semanticColors = com.auralis.audio.ui.design.LocalAuralisSemanticColors.current

    Surface(
        modifier = outerModifier,
        shape = RoundedCornerShape(radius),
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = border,
        shadowElevation = if (isFloating || style == UiNavBarStyle.GLASS_FLOAT) 10.dp else 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!isFloating && style == UiNavBarStyle.SOLID_DOCK) {
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleTabIds.forEach { tabId ->
                    val primaryTab = AuralisPrimaryTab.fromNavTabId(tabId)
                    val targetDestination = tabId.resolveDestination()
                    val selected = if (primaryTab != null) {
                        primaryTab == currentDestination.primaryTab()
                    } else {
                        currentDestination == targetDestination
                    }
                    val pillCorner = when (uiConfig.componentStyle.iconStyle) {
                        com.auralis.audio.domain.model.UiIconStyle.SHARP -> 6.dp
                        com.auralis.audio.domain.model.UiIconStyle.ROUNDED -> 16.dp
                        com.auralis.audio.domain.model.UiIconStyle.OUTLINED ->
                            if (style == UiNavBarStyle.LIQUID_CAPSULE) 20.dp else 12.dp
                    }
                    val tabColor by animateColorAsState(
                        targetValue = if (selected) semanticColors.selectedState else semanticColors.secondaryIcon,
                        animationSpec = tween(animMs),
                        label = "nav_tab_fg_${tabId.name}"
                    )
                    val indicatorBg by animateColorAsState(
                        targetValue = if (selected) {
                            semanticColors.selectedState.copy(
                                alpha = if (style == UiNavBarStyle.MINIMAL_HAIRLINE) 0.12f else 0.16f
                            )
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(animMs),
                        label = "nav_tab_bg_${tabId.name}"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 50.dp)
                            .clip(RoundedCornerShape(pillCorner))
                            .background(indicatorBg)
                            .clickable { onSelectDestination(targetDestination) }
                            .padding(
                                horizontal = 4.dp,
                                vertical = if (nav.showNavLabels) 5.dp else 9.dp
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(if (selected) 20.dp else 0.dp)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(if (selected) semanticColors.selectedState else Color.Transparent)
                        )
                        Icon(
                            imageVector = tabId.resolveIcon(selected = selected),
                            contentDescription = nav.labelFor(tabId),
                            tint = tabColor,
                            modifier = Modifier.size(if (selected) 22.dp else 20.dp)
                        )
                        if (nav.showNavLabels) {
                            Text(
                                text = nav.labelFor(tabId),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = tabColor,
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

@Composable
private fun AuralisAdaptiveNavRail(
    uiConfig: UiConfig,
    currentDestination: AuralisDestination,
    onSelectDestination: (AuralisDestination) -> Unit
) {
    val nav = uiConfig.navigation
    val visibleTabIds = nav.visibleBottomTabs()
    val semanticColors = com.auralis.audio.ui.design.LocalAuralisSemanticColors.current

    Row(modifier = Modifier.fillMaxHeight()) {
        NavigationRail(
            modifier = Modifier
                .statusBarsPadding()
                .navigationBarsPadding(),
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha.coerceIn(0.75f, 0.96f)),
            contentColor = MaterialTheme.colorScheme.onSurface,
            header = {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_auralis_logo),
                        contentDescription = "Auralis",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            visibleTabIds.forEach { tabId ->
                val primaryTab = AuralisPrimaryTab.fromNavTabId(tabId)
                val targetDestination = tabId.resolveDestination()
                val selected = if (primaryTab != null) {
                    primaryTab == currentDestination.primaryTab()
                } else {
                    currentDestination == targetDestination
                }
                NavigationRailItem(
                    selected = selected,
                    onClick = { onSelectDestination(targetDestination) },
                    icon = {
                        Icon(
                            imageVector = tabId.resolveIcon(selected = selected),
                            contentDescription = nav.labelFor(tabId),
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = if (nav.showNavLabels) {
                        {
                            Text(
                                text = nav.labelFor(tabId),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else null,
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = semanticColors.selectedState,
                        selectedTextColor = semanticColors.selectedState,
                        indicatorColor = semanticColors.selectedState.copy(alpha = 0.18f),
                        unselectedIconColor = semanticColors.secondaryIcon,
                        unselectedTextColor = semanticColors.secondaryIcon
                    )
                )
            }
        }
        Box(
            modifier = Modifier
                .width(0.8.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        )
    }
}

@Composable
private fun LibraryHostScreen(
    section: LibraryBrowseSection,
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    onOpenNowPlaying: () -> Unit,
    onNavigate: (AuralisDestination) -> Unit,
    onExecuteFeatureTile: (com.auralis.audio.domain.model.FeatureTileDefinition) -> Unit,
    onOpenCustomizeFeatures: () -> Unit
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
        onPlayTrackAt = viewModel::playTrackAt,
        onMoveQueueItem = viewModel::moveQueueItem,
        onRemoveFromQueue = viewModel::removeFromQueue,
        onClearQueue = viewModel::clearQueue,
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
        onToggleWeakArtworkMatches = viewModel::toggleShowWeakArtworkMatches,
        onOpenNowPlaying = onOpenNowPlaying,
        onSwitchLibrarySection = { nextSection ->
            val dest = when (nextSection) {
                LibraryBrowseSection.SONGS -> AuralisDestination.SONGS
                LibraryBrowseSection.ALBUMS -> AuralisDestination.ALBUMS
                LibraryBrowseSection.ARTISTS -> AuralisDestination.ARTISTS
                LibraryBrowseSection.GENRES -> AuralisDestination.GENRES
                LibraryBrowseSection.FOLDERS -> AuralisDestination.FOLDERS
                LibraryBrowseSection.PLAYLISTS -> AuralisDestination.PLAYLISTS
                LibraryBrowseSection.FAVORITES -> AuralisDestination.FAVORITES
                LibraryBrowseSection.RECENTLY_PLAYED -> AuralisDestination.RECENTLY_PLAYED
                LibraryBrowseSection.RECENTLY_ADDED -> AuralisDestination.RECENTLY_ADDED
                LibraryBrowseSection.QUEUE -> AuralisDestination.QUEUE
            }
            onNavigate(dest)
        },
        onExecuteFeatureTile = onExecuteFeatureTile,
        onOpenCustomizeFeatures = onOpenCustomizeFeatures
    )
}

@Composable
private fun AuralisDrawerContent(
    uiState: AuralisUiState,
    viewModel: AuralisMainViewModel,
    currentRoute: String,
    activeEqTab: EqualizerWorkspaceTab,
    onSelectDestination: (AuralisDestination) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val activeTrack = uiState.playback.currentTrack
    val uiConfig = LocalAuralisUiConfig.current
    val drawerLayout = uiConfig.layoutFor(CustomizableScreenId.NAVIGATION_DRAWER)
    val customOrder = uiConfig.navigation.drawerDestinationOrder
    val hiddenRoutes = uiConfig.navigation.hiddenDrawerRoutes

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp)
    ) {
        drawerLayout.slots.forEach { slot ->
            if (!slot.visible) return@forEach
            when (slot.componentId) {
                UiComponentId.DRAWER_BRAND_HEADER -> {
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                                            Color(0xFF050608)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f)
                                        )
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_auralis_logo),
                                contentDescription = "Auralis",
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AURALIS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${uiConfig.designSystem.displayName} · ${uiState.library.tracks.size} tracks",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                UiComponentId.DRAWER_NOW_PLAYING_CARD -> {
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
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(uiConfig.componentStyle.cornerRadiusDp.coerceIn(6f, 18f).dp))
                                .clickable(onClick = onOpenNowPlaying),
                            shape = RoundedCornerShape(uiConfig.componentStyle.cornerRadiusDp.coerceIn(6f, 18f).dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = uiConfig.colors.surfaceAlpha),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(
                                1.dp,
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.54f),
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f)
                                    )
                                )
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AlbumArtworkCover(
                                    track = activeTrack,
                                    resolvedArtwork = drawerArt,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeTrack.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = activeTrack.artist,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                PowerampMetricBadge(
                                    text = if (uiState.playback.isPlaying) "PLAYING" else "PAUSED",
                                    highlighted = uiState.playback.isPlaying
                                )
                            }
                        }
                    }
                }

                UiComponentId.DRAWER_NAV_ITEMS -> {
                    Spacer(modifier = Modifier.height(4.dp))
                    AuralisDrawerSection.entries.forEachIndexed { sectionIndex, section ->
                        val rawSectionItems = AuralisDestination.entries.filter {
                            it.drawerSection == section && it.route !in hiddenRoutes
                        }
                        val sectionItems = if (customOrder.isEmpty()) {
                            rawSectionItems
                        } else {
                            rawSectionItems.sortedBy { dest ->
                                val idx = customOrder.indexOf(dest.route)
                                if (idx >= 0) idx else 1000 + dest.ordinal
                            }
                        }
                        if (sectionItems.isEmpty()) return@forEachIndexed
                        if (sectionIndex > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )
                        }
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                        )
                        sectionItems.forEach { dest ->
                            val currentDestinationForDrawer = AuralisDestination.fromRoute(currentRoute)
                            val isSelected = when {
                                (currentDestinationForDrawer == AuralisDestination.AUDIO_STUDIO ||
                                    currentDestinationForDrawer == AuralisDestination.EQUALIZER) && dest.eqWorkspaceTab != null ->
                                    activeEqTab == dest.eqWorkspaceTab
                                else -> currentDestinationForDrawer == dest
                            }
                            val countBadge: String? = when (dest) {
                                AuralisDestination.SONGS -> "${uiState.library.tracks.size}"
                                AuralisDestination.ALBUMS -> "${uiState.library.albums.size}"
                                AuralisDestination.ARTISTS -> "${uiState.library.artists.size}"
                                AuralisDestination.GENRES -> "${uiState.library.genres.size}"
                                AuralisDestination.FOLDERS -> "${uiState.library.folders.size}"
                                AuralisDestination.PLAYLISTS -> "${uiState.library.playlists.size}"
                                AuralisDestination.FAVORITES -> "${uiState.library.favoriteTrackIds.size}"
                                AuralisDestination.RECENTLY_PLAYED -> "${uiState.library.recentlyPlayedIds.size}"
                                AuralisDestination.QUEUE -> "${uiState.playback.queue.size}"
                                AuralisDestination.EQUALIZER -> if (uiState.equalizer.enabled) "ON" else null
                                AuralisDestination.EFFECTS -> if (uiState.effects.effectsMasterEnabled) "ON" else null
                                AuralisDestination.UI_STUDIO -> uiConfig.designSystem.displayName
                                else -> null
                            }
                            NavigationDrawerItem(
                                label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                selected = isSelected,
                                onClick = { onSelectDestination(dest) },
                                icon = { Icon(dest.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                badge = countBadge?.let { txt ->
                                    {
                                        Text(
                                            text = txt,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFeatureSettings = "tnum"
                                            ),
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                            )
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}
