package com.auralis.audio.domain.model

enum class FeatureTileDestination(
    val id: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val isCompactSurface: Boolean
) {
    HOME_SHORTCUTS(
        id = "home_shortcuts",
        displayName = "Home Shortcuts",
        shortName = "Home",
        subtitle = "Quick-access shortcut tiles on the Home dashboard",
        isCompactSurface = false
    ),
    NOW_PLAYING_ACTIONS(
        id = "now_playing_actions",
        displayName = "Now Playing Actions",
        shortName = "Now Playing",
        subtitle = "Quick action dock in the Now Playing screen",
        isCompactSurface = true
    ),
    MINI_PLAYER_CONTROLS(
        id = "mini_player_controls",
        displayName = "Mini-Player Controls",
        shortName = "Mini Player",
        subtitle = "Compact controls displayed inside the Mini Player bar",
        isCompactSurface = true
    ),
    AUDIO_STUDIO_SHORTCUTS(
        id = "audio_studio_shortcuts",
        displayName = "Audio Studio Shortcuts",
        shortName = "Audio Studio",
        subtitle = "DSP stage & preset shortcuts inside Audio Studio",
        isCompactSurface = false
    ),
    VISUALIZATION_SHORTCUTS(
        id = "visualization_shortcuts",
        displayName = "Visualization Shortcuts",
        shortName = "Visualizer",
        subtitle = "Quick actions in Visualizations & Oscilloscopes",
        isCompactSurface = false
    ),
    LIBRARY_QUICK_ACTIONS(
        id = "library_quick_actions",
        displayName = "Library Quick Actions",
        shortName = "Library",
        subtitle = "Quick action tiles at the top of Library views",
        isCompactSurface = false
    );

    companion object {
        fun fromIdOrNull(raw: String?): FeatureTileDestination? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull {
                it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            }
        }
    }
}

enum class FeatureTileCategory(val label: String) {
    AUDIO("Audio"),
    PLAYBACK("Playback"),
    VISUALIZATION("Visualization"),
    LIBRARY("Library"),
    OTHER("Other")
}

enum class FeatureTileSize(val spanColumns: Int) {
    COMPACT(1),
    STANDARD(1),
    WIDE(2)
}

enum class FeatureTileIconKey {
    EQUALIZER,
    PARAMETRIC_EQ,
    TONE,
    EFFECTS,
    REVERB,
    COMPRESSOR,
    CROSSFEED,
    STEREO_WIDTH,
    BALANCE,
    LIMITER,
    REPLAY_GAIN,
    PLAY_PAUSE,
    SHUFFLE,
    REPEAT,
    QUEUE,
    PLAYBACK_SPEED,
    LYRICS,
    FAVORITES,
    VISUAL_GALLERY,
    FULLSCREEN_VIS,
    VISUAL_PRESETS,
    OSCILLOSCOPE,
    ART_MODE,
    SONGS,
    ALBUMS,
    ARTISTS,
    GENRES,
    FOLDERS,
    PLAYLISTS,
    RECENTLY_PLAYED,
    RECENTLY_ADDED,
    AUDIO_DIAGNOSTICS,
    MUSIC_SCANNER,
    ARTWORK,
    AUDIO_PRESETS
}

enum class FeatureTileAction {
    OPEN_EQUALIZER,
    OPEN_PARAMETRIC_EQ,
    OPEN_TONE,
    OPEN_EFFECTS,
    OPEN_REVERB_SECTION,
    OPEN_COMPRESSOR_SECTION,
    OPEN_CROSSFEED_SECTION,
    OPEN_STEREO_WIDTH_SECTION,
    OPEN_BALANCE_SECTION,
    OPEN_LIMITER_SECTION,
    OPEN_AUDIO_PRESETS,
    OPEN_AUDIO_DIAGNOSTICS,
    TOGGLE_REPLAY_GAIN,
    TOGGLE_PLAY_PAUSE,
    TOGGLE_SHUFFLE,
    CYCLE_REPEAT,
    OPEN_QUEUE,
    OPEN_PLAYBACK_SPEED,
    OPEN_LYRICS,
    TOGGLE_CURRENT_FAVORITE,
    OPEN_VISUAL_GALLERY,
    OPEN_FULLSCREEN_VIS,
    OPEN_VISUAL_PRESETS,
    ACTIVATE_OSCILLOSCOPE,
    TOGGLE_ART_MODE,
    OPEN_SONGS,
    OPEN_ALBUMS,
    OPEN_ARTISTS,
    OPEN_GENRES,
    OPEN_FOLDERS,
    OPEN_PLAYLISTS,
    OPEN_RECENTLY_PLAYED,
    OPEN_RECENTLY_ADDED,
    OPEN_FAVORITES_LIBRARY,
    RUN_MUSIC_SCANNER,
    OPEN_ARTWORK_MANAGER
}

enum class AudioStudioFocusTarget {
    NONE,
    REVERB,
    COMPRESSOR,
    STEREO_MATRIX,
    LIMITER,
    EQ_PRESETS,
    EFFECT_PRESETS,
    DIAGNOSTICS
}

data class FeatureTileDefinition(
    val id: String,
    val title: String,
    val description: String,
    val category: FeatureTileCategory,
    val iconKey: FeatureTileIconKey,
    val tileSize: FeatureTileSize,
    val action: FeatureTileAction,
    val supportedDestinations: Set<FeatureTileDestination>,
    val defaultPositions: Map<FeatureTileDestination, Int> = emptyMap(),
    val nonRemovableInDestinations: Set<FeatureTileDestination> = emptySet()
) {
    fun isRemovableIn(destination: FeatureTileDestination): Boolean =
        destination !in nonRemovableInDestinations
}

data class FeatureCustomizationState(
    val configs: Map<FeatureTileDestination, List<String>> = emptyMap(),
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }

    fun activeIdsFor(destination: FeatureTileDestination): List<String> =
        configs[destination].orEmpty()

    fun withDestinationIds(
        destination: FeatureTileDestination,
        ids: List<String>
    ): FeatureCustomizationState {
        val updated = configs.toMutableMap()
        updated[destination] = ids.distinct()
        return copy(configs = updated)
    }

    fun addFeature(
        destination: FeatureTileDestination,
        featureId: String,
        targetIndex: Int? = null,
        validator: (FeatureTileDestination, String) -> Boolean
    ): FeatureCustomizationState {
        if (!validator(destination, featureId)) return this
        val current = activeIdsFor(destination).toMutableList()
        val existingIdx = current.indexOf(featureId)
        if (existingIdx >= 0) {
            if (targetIndex == null) return this
            current.removeAt(existingIdx)
        }
        val insertIdx = (targetIndex ?: current.size).coerceIn(0, current.size)
        current.add(insertIdx, featureId)
        return withDestinationIds(destination, current)
    }

    fun removeFeature(
        destination: FeatureTileDestination,
        featureId: String,
        canRemove: (FeatureTileDestination, String) -> Boolean
    ): FeatureCustomizationState {
        if (!canRemove(destination, featureId)) return this
        val current = activeIdsFor(destination)
        if (featureId !in current) return this
        return withDestinationIds(destination, current.filterNot { it == featureId })
    }

    fun reorderFeature(
        destination: FeatureTileDestination,
        fromIndex: Int,
        toIndex: Int
    ): FeatureCustomizationState {
        val current = activeIdsFor(destination).toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) {
            return this
        }
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        return withDestinationIds(destination, current)
    }

    fun moveFeatureToIndex(
        destination: FeatureTileDestination,
        featureId: String,
        toIndex: Int
    ): FeatureCustomizationState {
        val current = activeIdsFor(destination).toMutableList()
        val fromIndex = current.indexOf(featureId)
        if (fromIndex < 0) return this
        val clampedTo = toIndex.coerceIn(0, current.lastIndex)
        if (fromIndex == clampedTo) return this
        val moved = current.removeAt(fromIndex)
        current.add(clampedTo, moved)
        return withDestinationIds(destination, current)
    }
}
