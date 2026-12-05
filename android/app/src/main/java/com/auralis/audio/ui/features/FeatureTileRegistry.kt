package com.auralis.audio.ui.features

import com.auralis.audio.domain.model.FeatureCustomizationState
import com.auralis.audio.domain.model.FeatureTileAction
import com.auralis.audio.domain.model.FeatureTileCategory
import com.auralis.audio.domain.model.FeatureTileDefinition
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.FeatureTileIconKey
import com.auralis.audio.domain.model.FeatureTileSize

/**
 * Single source of truth registry for Auralis feature tiles.
 * Only genuinely implemented features backed by real playback, DSP, library,
 * or visualization capabilities are registered here.
 */
object FeatureTileRegistry {

    val allFeatures: List<FeatureTileDefinition> = listOf(
        // ============================================================
        // AUDIO FEATURES
        // ============================================================
        FeatureTileDefinition(
            id = "equalizer",
            title = "Equalizer",
            description = "Open 10-band graphic equalizer workspace",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.EQUALIZER,
            tileSize = FeatureTileSize.WIDE,
            action = FeatureTileAction.OPEN_EQUALIZER,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 9,
                FeatureTileDestination.NOW_PLAYING_ACTIONS to 2,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS to 0
            )
        ),
        FeatureTileDefinition(
            id = "parametric_eq",
            title = "Parametric EQ",
            description = "Open 12-band 64-bit parametric filter curve",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.PARAMETRIC_EQ,
            tileSize = FeatureTileSize.WIDE,
            action = FeatureTileAction.OPEN_PARAMETRIC_EQ,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS to 1
            )
        ),
        FeatureTileDefinition(
            id = "tone_controls",
            title = "Tone Controls",
            description = "Open Bass & Treble global shelving dials",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.TONE,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_TONE,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS to 2
            )
        ),
        FeatureTileDefinition(
            id = "effects",
            title = "Effects",
            description = "Open DSP Effects rack",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.EFFECTS,
            tileSize = FeatureTileSize.WIDE,
            action = FeatureTileAction.OPEN_EFFECTS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS to 3,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS to 3
            )
        ),
        FeatureTileDefinition(
            id = "reverb",
            title = "Reverb",
            description = "Jump to Algorithmic Reverb controls",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.REVERB,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_REVERB_SECTION,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS to 4
            )
        ),
        FeatureTileDefinition(
            id = "compressor",
            title = "Compressor",
            description = "Jump to Dynamics Compressor controls",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.COMPRESSOR,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_COMPRESSOR_SECTION,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS to 5
            )
        ),
        FeatureTileDefinition(
            id = "crossfeed",
            title = "Crossfeed",
            description = "Jump to Headphone Crossfeed controls",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.CROSSFEED,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.OPEN_CROSSFEED_SECTION,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            )
        ),
        FeatureTileDefinition(
            id = "stereo_width",
            title = "Stereo Width",
            description = "Jump to Stereo Field width controls",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.STEREO_WIDTH,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.OPEN_STEREO_WIDTH_SECTION,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            )
        ),
        FeatureTileDefinition(
            id = "balance",
            title = "Balance",
            description = "Jump to L/R stereo balance controls",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.BALANCE,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.OPEN_BALANCE_SECTION,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            )
        ),
        FeatureTileDefinition(
            id = "limiter",
            title = "Limiter",
            description = "Jump to Brickwall Limiter & -0.15 dBFS ceiling",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.LIMITER,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.OPEN_LIMITER_SECTION,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            )
        ),
        FeatureTileDefinition(
            id = "replay_gain",
            title = "ReplayGain",
            description = "Toggle track loudness normalization",
            category = FeatureTileCategory.AUDIO,
            iconKey = FeatureTileIconKey.REPLAY_GAIN,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.TOGGLE_REPLAY_GAIN,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            )
        ),

        // ============================================================
        // PLAYBACK FEATURES
        // ============================================================
        FeatureTileDefinition(
            id = "play_pause",
            title = "Play / Pause",
            description = "Toggle active track playback",
            category = FeatureTileCategory.PLAYBACK,
            iconKey = FeatureTileIconKey.PLAY_PAUSE,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.TOGGLE_PLAY_PAUSE,
            supportedDestinations = setOf(
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.MINI_PLAYER_CONTROLS to 0
            ),
            nonRemovableInDestinations = setOf(FeatureTileDestination.MINI_PLAYER_CONTROLS)
        ),
        FeatureTileDefinition(
            id = "shuffle",
            title = "Shuffle",
            description = "Toggle playback queue shuffle mode",
            category = FeatureTileCategory.PLAYBACK,
            iconKey = FeatureTileIconKey.SHUFFLE,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.TOGGLE_SHUFFLE,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            )
        ),
        FeatureTileDefinition(
            id = "repeat",
            title = "Repeat",
            description = "Cycle Off, Repeat All, and Repeat One",
            category = FeatureTileCategory.PLAYBACK,
            iconKey = FeatureTileIconKey.REPEAT,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.CYCLE_REPEAT,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            )
        ),
        FeatureTileDefinition(
            id = "queue",
            title = "Queue",
            description = "Open active playback queue",
            category = FeatureTileCategory.PLAYBACK,
            iconKey = FeatureTileIconKey.QUEUE,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_QUEUE,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 8,
                FeatureTileDestination.NOW_PLAYING_ACTIONS to 0,
                FeatureTileDestination.MINI_PLAYER_CONTROLS to 1,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS to 1
            )
        ),
        FeatureTileDefinition(
            id = "playback_speed",
            title = "Playback Speed",
            description = "Open playback speed and pitch controls",
            category = FeatureTileCategory.PLAYBACK,
            iconKey = FeatureTileIconKey.PLAYBACK_SPEED,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_PLAYBACK_SPEED,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS to 4
            )
        ),
        FeatureTileDefinition(
            id = "lyrics",
            title = "Lyrics",
            description = "View sidecar offline track lyrics",
            category = FeatureTileCategory.PLAYBACK,
            iconKey = FeatureTileIconKey.LYRICS,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_LYRICS,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS to 1
            )
        ),
        FeatureTileDefinition(
            id = "favorites_toggle",
            title = "Favorite Track",
            description = "Bookmark or unbookmark the current track",
            category = FeatureTileCategory.PLAYBACK,
            iconKey = FeatureTileIconKey.FAVORITES,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.TOGGLE_CURRENT_FAVORITE,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.MINI_PLAYER_CONTROLS to 2
            )
        ),

        // ============================================================
        // VISUALIZATION FEATURES
        // ============================================================
        FeatureTileDefinition(
            id = "visualization_gallery",
            title = "Visual Gallery",
            description = "Browse all 300 OpenGL ES 3.0 visualizations",
            category = FeatureTileCategory.VISUALIZATION,
            iconKey = FeatureTileIconKey.VISUAL_GALLERY,
            tileSize = FeatureTileSize.WIDE,
            action = FeatureTileAction.OPEN_VISUAL_GALLERY,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 10,
                FeatureTileDestination.NOW_PLAYING_ACTIONS to 5,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS to 0
            )
        ),
        FeatureTileDefinition(
            id = "fullscreen_visualization",
            title = "Fullscreen Visuals",
            description = "Launch immersive fullscreen visualization",
            category = FeatureTileCategory.VISUALIZATION,
            iconKey = FeatureTileIconKey.FULLSCREEN_VIS,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_FULLSCREEN_VIS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.VISUALIZATION_SHORTCUTS to 1
            )
        ),
        FeatureTileDefinition(
            id = "visualization_presets",
            title = "Visual Presets",
            description = "Jump to visualization parameters & presets",
            category = FeatureTileCategory.VISUALIZATION,
            iconKey = FeatureTileIconKey.VISUAL_PRESETS,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_VISUAL_PRESETS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.VISUALIZATION_SHORTCUTS to 3
            )
        ),
        FeatureTileDefinition(
            id = "oscilloscope",
            title = "Oscilloscope",
            description = "Open real-time X-T / Stereo XY Oscilloscope",
            category = FeatureTileCategory.VISUALIZATION,
            iconKey = FeatureTileIconKey.OSCILLOSCOPE,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.ACTIVATE_OSCILLOSCOPE,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.VISUALIZATION_SHORTCUTS to 2
            )
        ),
        FeatureTileDefinition(
            id = "art_mode",
            title = "ART Mode",
            description = "Switch Now Playing hero between Album Art and Inline Visuals",
            category = FeatureTileCategory.VISUALIZATION,
            iconKey = FeatureTileIconKey.ART_MODE,
            tileSize = FeatureTileSize.COMPACT,
            action = FeatureTileAction.TOGGLE_ART_MODE,
            supportedDestinations = setOf(
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.MINI_PLAYER_CONTROLS,
                FeatureTileDestination.VISUALIZATION_SHORTCUTS
            )
        ),

        // ============================================================
        // LIBRARY FEATURES
        // ============================================================
        FeatureTileDefinition(
            id = "songs",
            title = "Songs",
            description = "Browse all indexed audio tracks",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.SONGS,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_SONGS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 0
            )
        ),
        FeatureTileDefinition(
            id = "albums",
            title = "Albums",
            description = "Browse indexed music albums",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.ALBUMS,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_ALBUMS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 1
            )
        ),
        FeatureTileDefinition(
            id = "artists",
            title = "Artists",
            description = "Browse music by artist",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.ARTISTS,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_ARTISTS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 2
            )
        ),
        FeatureTileDefinition(
            id = "genres",
            title = "Genres",
            description = "Browse tracks by audio genre",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.GENRES,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_GENRES,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 3
            )
        ),
        FeatureTileDefinition(
            id = "folders",
            title = "Folders",
            description = "Browse audio folders and SAF storage",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.FOLDERS,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_FOLDERS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 4
            )
        ),
        FeatureTileDefinition(
            id = "playlists",
            title = "Playlists",
            description = "Open and manage custom playlists",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.PLAYLISTS,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_PLAYLISTS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 5,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS to 2
            )
        ),
        FeatureTileDefinition(
            id = "recently_played",
            title = "Recently Played",
            description = "Open playback history tracks",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.RECENTLY_PLAYED,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_RECENTLY_PLAYED,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 7
            )
        ),
        FeatureTileDefinition(
            id = "recently_added",
            title = "Recently Added",
            description = "Browse newest scanned tracks",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.RECENTLY_ADDED,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_RECENTLY_ADDED,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            )
        ),
        FeatureTileDefinition(
            id = "favorites_library",
            title = "Favorites",
            description = "Open your bookmarked tracks list",
            category = FeatureTileCategory.LIBRARY,
            iconKey = FeatureTileIconKey.FAVORITES,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_FAVORITES_LIBRARY,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to 6,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS to 3
            )
        ),

        // ============================================================
        // OTHER FEATURES
        // ============================================================
        FeatureTileDefinition(
            id = "audio_diagnostics",
            title = "Audio Diagnostics",
            description = "Inspect live DSP telemetry & pipeline specs",
            category = FeatureTileCategory.OTHER,
            iconKey = FeatureTileIconKey.AUDIO_DIAGNOSTICS,
            tileSize = FeatureTileSize.WIDE,
            action = FeatureTileAction.OPEN_AUDIO_DIAGNOSTICS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            )
        ),
        FeatureTileDefinition(
            id = "music_scanner",
            title = "Music Scanner",
            description = "Scan device storage for new audio tracks",
            category = FeatureTileCategory.OTHER,
            iconKey = FeatureTileIconKey.MUSIC_SCANNER,
            tileSize = FeatureTileSize.WIDE,
            action = FeatureTileAction.RUN_MUSIC_SCANNER,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS to 0
            )
        ),
        FeatureTileDefinition(
            id = "artwork_management",
            title = "Artwork Manager",
            description = "Find, import, or assign track & album artwork",
            category = FeatureTileCategory.OTHER,
            iconKey = FeatureTileIconKey.ARTWORK,
            tileSize = FeatureTileSize.STANDARD,
            action = FeatureTileAction.OPEN_ARTWORK_MANAGER,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.LIBRARY_QUICK_ACTIONS
            )
        ),
        FeatureTileDefinition(
            id = "audio_presets",
            title = "Audio Presets",
            description = "Jump to EQ & DSP preset bank manager",
            category = FeatureTileCategory.OTHER,
            iconKey = FeatureTileIconKey.AUDIO_PRESETS,
            tileSize = FeatureTileSize.WIDE,
            action = FeatureTileAction.OPEN_AUDIO_PRESETS,
            supportedDestinations = setOf(
                FeatureTileDestination.HOME_SHORTCUTS,
                FeatureTileDestination.NOW_PLAYING_ACTIONS,
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS
            ),
            defaultPositions = mapOf(
                FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS to 6
            )
        )
    )

    private val byId: Map<String, FeatureTileDefinition> = allFeatures.associateBy { it.id }

    fun findById(id: String?): FeatureTileDefinition? =
        if (id.isNullOrBlank()) null else byId[id]

    fun isKnownId(id: String?): Boolean = findById(id) != null

    fun isSupportedIn(destination: FeatureTileDestination, featureId: String): Boolean {
        val def = findById(featureId) ?: return false
        return destination in def.supportedDestinations
    }

    fun isRemovableIn(destination: FeatureTileDestination, featureId: String): Boolean {
        val def = findById(featureId) ?: return true
        return def.isRemovableIn(destination)
    }

    fun supportedFeaturesFor(destination: FeatureTileDestination): List<FeatureTileDefinition> =
        allFeatures.filter { destination in it.supportedDestinations }

    fun defaultActiveIdsFor(destination: FeatureTileDestination): List<String> =
        allFeatures
            .filter { destination in it.supportedDestinations && destination in it.defaultPositions }
            .sortedBy { it.defaultPositions[destination] ?: Int.MAX_VALUE }
            .map { it.id }

    fun essentialIdsFor(destination: FeatureTileDestination): List<String> =
        allFeatures
            .filter { destination in it.supportedDestinations && destination in it.nonRemovableInDestinations }
            .map { it.id }

    fun defaultState(): FeatureCustomizationState {
        val map = FeatureTileDestination.entries.associateWith { dest ->
            defaultActiveIdsFor(dest)
        }
        return FeatureCustomizationState(configs = map)
    }

    fun activeDefinitionsFor(
        state: FeatureCustomizationState,
        destination: FeatureTileDestination
    ): List<FeatureTileDefinition> {
        val activeIds = state.activeIdsFor(destination)
        return activeIds.mapNotNull { id ->
            val def = findById(id) ?: return@mapNotNull null
            if (destination in def.supportedDestinations) def else null
        }
    }

    fun availableDefinitionsFor(
        state: FeatureCustomizationState,
        destination: FeatureTileDestination
    ): List<FeatureTileDefinition> {
        val activeSet = state.activeIdsFor(destination).toSet()
        return supportedFeaturesFor(destination).filter { it.id !in activeSet }
    }

    fun sanitize(state: FeatureCustomizationState): FeatureCustomizationState {
        val out = LinkedHashMap<FeatureTileDestination, List<String>>()
        FeatureTileDestination.entries.forEach { dest ->
            val hasExplicitEntry = state.configs.containsKey(dest)
            val rawIds = if (hasExplicitEntry) {
                state.configs[dest].orEmpty()
            } else {
                defaultActiveIdsFor(dest)
            }
            val validIds = rawIds
                .mapNotNull { findById(it) }
                .filter { dest in it.supportedDestinations }
                .map { it.id }
                .distinct()
                .toMutableList()
            essentialIdsFor(dest).forEach { requiredId ->
                if (requiredId !in validIds) {
                    validIds.add(0, requiredId)
                }
            }
            out[dest] = validIds
        }
        return FeatureCustomizationState(
            configs = out,
            schemaVersion = FeatureCustomizationState.CURRENT_SCHEMA_VERSION
        )
    }

    fun restoreDefaultFor(
        current: FeatureCustomizationState,
        destination: FeatureTileDestination
    ): FeatureCustomizationState {
        val sanitized = sanitize(current)
        return sanitized.withDestinationIds(destination, defaultActiveIdsFor(destination))
    }
}
