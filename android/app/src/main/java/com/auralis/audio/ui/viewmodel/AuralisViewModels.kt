package com.auralis.audio.ui.viewmodel

import android.net.Uri
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.data.repository.AudioSessionRepository
import com.auralis.audio.data.repository.LibraryState
import com.auralis.audio.data.repository.MusicLibraryRepository
import com.auralis.audio.data.repository.PresetRepository
import com.auralis.audio.data.repository.SettingsRepository
import com.auralis.audio.data.repository.UiProfileRepository
import com.auralis.audio.di.AppContainer
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.AppSettings
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioOutputRouting
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.AudioStudioFocusTarget
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.FeatureCustomizationState
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.LibrarySortOrder
import com.auralis.audio.domain.model.LibraryTab
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.domain.model.UiProfile
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationAutoSwitchConfig
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationPerformanceMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.dsp.AuralisEffectsAudioProcessor
import com.auralis.audio.dsp.AuralisEqAudioProcessor
import com.auralis.audio.ui.features.FeatureTileRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class OnlineArtworkSearchUiState(
    val targetTrack: AudioTrack? = null,
    val isSearching: Boolean = false,
    val isDownloading: Boolean = false,
    val hasSearched: Boolean = false,
    val queryTitle: String = "",
    val queryArtist: String = "",
    val queryAlbum: String = "",
    val results: List<OnlineArtworkCandidate> = emptyList(),
    val weakResults: List<OnlineArtworkCandidate> = emptyList(),
    val showWeakMatches: Boolean = false,
    val selectedCandidate: OnlineArtworkCandidate? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class UiStudioState(
    val isEditing: Boolean = false,
    val draftConfig: UiConfig = UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS),
    val livePreviewAcrossApp: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val selectedScreen: CustomizableScreenId = CustomizableScreenId.NOW_PLAYING,
    val recentChanges: List<String> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

enum class PlayerQuickSheetRequest {
    QUEUE,
    LYRICS,
    TEMPO
}

data class AuralisUiState(
    val settings: AppSettings = AppSettings(),
    val playback: PlaybackState = PlaybackState(),
    val library: LibraryState = LibraryState(),
    val artworkSearch: OnlineArtworkSearchUiState = OnlineArtworkSearchUiState(),
    val equalizer: EqualizerState = EqualizerState(),
    val effects: AudioEffectsState = AudioEffectsState(),
    val visualizer: VisualizerState = VisualizerState(),
    val visualPresets: List<VisualPreset> = emptyList(),
    val presets: List<AudioPreset> = emptyList(),
    val effectPresets: List<EffectPreset> = emptyList(),
    val eqDiagnostics: AuralisEqAudioProcessor.EqDiagnostics = AuralisEqAudioProcessor.EqDiagnostics(),
    val effectsDiagnostics: AuralisEffectsAudioProcessor.EffectsDiagnostics = AuralisEffectsAudioProcessor.EffectsDiagnostics(),
    val presetTransferStatus: String? = null,
    val uiProfiles: List<UiProfile> = UiDesignSystemDefaults.builtInProfiles(),
    val activeUiProfileId: String = UiDesignSystemDefaults.ID_MODERN_GLASS,
    val activeUiConfig: UiConfig = UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS),
    val studioState: UiStudioState = UiStudioState(),
    val featureCustomization: FeatureCustomizationState = FeatureTileRegistry.defaultState()
) {
    val effectiveUiConfig: UiConfig
        get() = if (studioState.isEditing && studioState.livePreviewAcrossApp) {
            studioState.draftConfig
        } else {
            activeUiConfig
        }
}

data class SpectrumSnapshot(
    val bands: List<Float> = List(32) { 0f },
    val isActive: Boolean = false
)

/**
 * Shared ViewModel bridging the UI layer to [AudioSessionRepository], [MusicLibraryRepository],
 * [PresetRepository], [SettingsRepository], and [UiProfileRepository].
 */
class AuralisMainViewModel(
    private val audioSessionRepository: AudioSessionRepository,
    private val musicLibraryRepository: MusicLibraryRepository,
    private val presetRepository: PresetRepository,
    private val settingsRepository: SettingsRepository,
    private val uiProfileRepository: UiProfileRepository
) : ViewModel() {

    companion object {
        private const val TAG = "AuralisMainViewModel"

        private fun safeLogE(msg: String, tr: Throwable) {
            runCatching { Log.e(TAG, msg, tr) }
        }
    }

    val visualizerRenderer: GLSurfaceView.Renderer?
        get() = audioSessionRepository.compositeVisualizerRenderer

    val artworkManager: AlbumArtworkManager
        get() = musicLibraryRepository.artworkManager

    private val _artworkSearch = MutableStateFlow(OnlineArtworkSearchUiState())
    private val _presetTransferStatus = MutableStateFlow<String?>(null)
    private val _playbackErrorOverride = MutableStateFlow<String?>(null)
    private val _liveSpectrum = MutableStateFlow(SpectrumSnapshot())
    val liveSpectrum: StateFlow<SpectrumSnapshot> = _liveSpectrum.asStateFlow()

    private val _optimisticFeatureCustomization = MutableStateFlow<FeatureCustomizationState?>(null)
    private val _pendingAudioStudioFocus = MutableStateFlow<AudioStudioFocusTarget?>(null)
    val pendingAudioStudioFocus: StateFlow<AudioStudioFocusTarget?> = _pendingAudioStudioFocus.asStateFlow()
    private val _pendingPlayerSheet = MutableStateFlow<PlayerQuickSheetRequest?>(null)
    val pendingPlayerSheet: StateFlow<PlayerQuickSheetRequest?> = _pendingPlayerSheet.asStateFlow()
    private val _pendingVisualizerFocusPresets = MutableStateFlow(false)
    val pendingVisualizerFocusPresets: StateFlow<Boolean> = _pendingVisualizerFocusPresets.asStateFlow()

    private val activeSpectrumTokens = mutableSetOf<String>()
    private var spectrumPollingJob: Job? = null
    private val spectrumScratch = FloatArray(32)

    @Volatile
    private var isUiForegroundActive: Boolean = true

    init {
        viewModelScope.launch {
            audioSessionRepository.playbackState.collect { playback ->
                if (isUiForegroundActive && playback.isPlaying && activeSpectrumTokens.isNotEmpty()) {
                    ensureSpectrumPollingActive()
                }
            }
        }
    }

    private fun launchSafe(
        actionName: String,
        isPlaybackAction: Boolean = false,
        block: suspend () -> Unit
    ) {
        viewModelScope.launch {
            try {
                if (isPlaybackAction) {
                    _playbackErrorOverride.value = null
                }
                block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                safeLogE("Action '$actionName' failed", t)
                if (isPlaybackAction) {
                    _playbackErrorOverride.value =
                        "Playback failed: ${t.message ?: t.javaClass.simpleName}"
                }
            }
        }
    }

    private val _studioState = MutableStateFlow(UiStudioState())
    private val studioUndoStack = ArrayDeque<UiConfig>()
    private val studioRedoStack = ArrayDeque<UiConfig>()

    private data class CoreAudioTuple(
        val settings: AppSettings,
        val playback: PlaybackState,
        val library: LibraryState,
        val equalizer: EqualizerState,
        val effects: AudioEffectsState
    )

    private data class ExtraStateTuple(
        val visualizer: VisualizerState,
        val artworkSearch: OnlineArtworkSearchUiState,
        val presets: List<AudioPreset>,
        val effectPresets: List<EffectPreset>,
        val presetTransferStatus: String?,
        val playbackErrorOverride: String?,
        val visualPresets: List<VisualPreset>
    )

    private data class UiCustomizationTuple(
        val profiles: List<UiProfile>,
        val activeProfileId: String,
        val activeConfig: UiConfig,
        val studioState: UiStudioState,
        val featureCustomization: FeatureCustomizationState
    )

    val uiState: StateFlow<AuralisUiState> = combine(
        combine(
            settingsRepository.settings,
            audioSessionRepository.playbackState,
            musicLibraryRepository.libraryState,
            audioSessionRepository.equalizerState,
            audioSessionRepository.effectsState
        ) { settings, playback, library, equalizer, effects ->
            CoreAudioTuple(settings, playback, library, equalizer, effects)
        },
        combine(
            audioSessionRepository.visualizerState,
            _artworkSearch,
            presetRepository.presets,
            presetRepository.effectPresets,
            _presetTransferStatus,
            _playbackErrorOverride,
            audioSessionRepository.visualPresets
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            ExtraStateTuple(
                visualizer = values[0] as VisualizerState,
                artworkSearch = values[1] as OnlineArtworkSearchUiState,
                presets = values[2] as List<AudioPreset>,
                effectPresets = values[3] as List<EffectPreset>,
                presetTransferStatus = values[4] as String?,
                playbackErrorOverride = values[5] as String?,
                visualPresets = values[6] as List<VisualPreset>
            )
        },
        combine(
            uiProfileRepository.profiles,
            uiProfileRepository.activeProfileId,
            uiProfileRepository.activeConfig,
            _studioState,
            combine(
                settingsRepository.featureCustomization,
                _optimisticFeatureCustomization
            ) { persisted, optimistic ->
                FeatureTileRegistry.sanitize(optimistic ?: persisted)
            }
        ) { profiles, activeProfileId, activeConfig, studioState, featureCustomization ->
            UiCustomizationTuple(profiles, activeProfileId, activeConfig, studioState, featureCustomization)
        }
    ) { core, extra, uiCustom ->
        val mergedError = extra.playbackErrorOverride ?: core.playback.errorMessage
        val mergedPlayback = if (mergedError != core.playback.errorMessage) {
            core.playback.copy(isPlaying = false, errorMessage = mergedError)
        } else {
            core.playback
        }
        AuralisUiState(
            settings = core.settings,
            playback = mergedPlayback,
            library = core.library,
            artworkSearch = extra.artworkSearch,
            equalizer = core.equalizer,
            effects = core.effects,
            visualizer = extra.visualizer,
            visualPresets = extra.visualPresets,
            presets = extra.presets,
            effectPresets = extra.effectPresets,
            eqDiagnostics = audioSessionRepository.eqDiagnostics,
            effectsDiagnostics = audioSessionRepository.effectsDiagnostics,
            presetTransferStatus = extra.presetTransferStatus,
            uiProfiles = uiCustom.profiles,
            activeUiProfileId = uiCustom.activeProfileId,
            activeUiConfig = uiCustom.activeConfig,
            studioState = uiCustom.studioState,
            featureCustomization = uiCustom.featureCustomization
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AuralisUiState()
    )

    fun setControlMode(mode: ControlMode) {
        viewModelScope.launch { settingsRepository.setControlMode(mode) }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch { settingsRepository.setThemePreference(theme) }
    }

    fun setGaplessPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setGaplessPlayback(enabled) }
    }

    fun setReplayGainEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setReplayGainEnabled(enabled) }
    }

    fun setKeepScreenOnVisualizer(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOnVisualizer(enabled) }
    }

    fun setBlurredNowPlayingBackground(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBlurredNowPlayingBackground(enabled) }
    }

    fun setPlayerInlineVisualizer(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setPlayerInlineVisualizer(enabled) }
    }

    fun setOutputRouting(routing: AudioOutputRouting) {
        viewModelScope.launch { settingsRepository.setOutputRouting(routing) }
    }

    fun setDynamicAccentEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicAccentEnabled(enabled) }
    }

    fun setManualAccentPreset(preset: AccentColorPreset) {
        viewModelScope.launch { settingsRepository.setManualAccentPreset(preset) }
    }

    // Library & Playback actions
    fun scanDeviceMusic() {
        launchSafe("scanDeviceMusic") { musicLibraryRepository.scanDeviceLibrary() }
    }

    fun loadAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        launchSafe("loadAudioUris", isPlaybackAction = true) {
            val tracks = musicLibraryRepository.addSafTracks(uris)
            if (tracks.isNotEmpty()) {
                audioSessionRepository.loadQueue(tracks, startIndex = 0, autoPlay = true)
            } else {
                _playbackErrorOverride.value = "Selected audio file(s) could not be read or permission was denied."
            }
        }
    }

    fun playLibraryTracks(tracks: List<AudioTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        launchSafe("playLibraryTracks", isPlaybackAction = true) {
            audioSessionRepository.loadQueue(tracks, startIndex = startIndex, autoPlay = true)
        }
    }

    fun shuffleAndPlayTracks(tracks: List<AudioTrack>) {
        if (tracks.isEmpty()) return
        launchSafe("shuffleAndPlayTracks", isPlaybackAction = true) {
            audioSessionRepository.setShuffleEnabled(true)
            val startIdx = kotlin.random.Random.nextInt(tracks.size)
            audioSessionRepository.loadQueue(tracks, startIndex = startIdx, autoPlay = true)
        }
    }

    fun addTrackToQueue(track: AudioTrack) {
        launchSafe("addTrackToQueue", isPlaybackAction = true) { audioSessionRepository.addToQueue(track) }
    }

    fun removeFromQueue(index: Int) {
        launchSafe("removeFromQueue", isPlaybackAction = true) { audioSessionRepository.removeFromQueue(index) }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        launchSafe("moveQueueItem", isPlaybackAction = true) { audioSessionRepository.moveQueueItem(fromIndex, toIndex) }
    }

    fun clearQueue() {
        launchSafe("clearQueue", isPlaybackAction = true) { audioSessionRepository.clearQueue() }
    }

    fun setLibraryTab(tab: LibraryTab) {
        musicLibraryRepository.setLibraryTab(tab)
    }

    fun setLibrarySortOrder(order: LibrarySortOrder) {
        musicLibraryRepository.setSortOrder(order)
    }

    fun setLibrarySearchQuery(query: String) {
        musicLibraryRepository.setSearchQuery(query)
    }

    fun toggleFavoriteTrack(trackId: String) {
        viewModelScope.launch { musicLibraryRepository.toggleFavorite(trackId) }
    }

    fun createPlaylist(name: String, initialTrackIds: List<String> = emptyList()) {
        viewModelScope.launch { musicLibraryRepository.createPlaylist(name, initialTrackIds) }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { musicLibraryRepository.addTrackToPlaylist(playlistId, trackId) }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { musicLibraryRepository.removeTrackFromPlaylist(playlistId, trackId) }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch { musicLibraryRepository.deletePlaylist(playlistId) }
    }

    // Online & Local Album Artwork Finder actions
    fun openArtworkFinder(track: AudioTrack) {
        _artworkSearch.value = OnlineArtworkSearchUiState(
            targetTrack = track,
            queryTitle = com.auralis.audio.artwork.ArtworkMatchingEngine.sanitizeMetadataField(track.title),
            queryArtist = com.auralis.audio.artwork.ArtworkMatchingEngine.sanitizeMetadataField(track.artist),
            queryAlbum = com.auralis.audio.artwork.ArtworkMatchingEngine.sanitizeMetadataField(track.album)
        )
    }

    fun closeArtworkFinder() {
        _artworkSearch.value = OnlineArtworkSearchUiState()
    }

    fun updateArtworkSearchFields(title: String, artist: String, album: String) {
        _artworkSearch.update {
            it.copy(queryTitle = title, queryArtist = artist, queryAlbum = album)
        }
    }

    fun searchOnlineArtwork() {
        val current = _artworkSearch.value
        viewModelScope.launch {
            _artworkSearch.update {
                it.copy(
                    isSearching = true,
                    errorMessage = null,
                    statusMessage = null,
                    selectedCandidate = null
                )
            }
            val res = musicLibraryRepository.searchOnlineArtworkRanked(
                title = current.queryTitle,
                artist = current.queryArtist,
                album = current.queryAlbum
            )
            res.fold(
                onSuccess = { ranked ->
                    val confident = ranked.confidentMatches
                    val weak = ranked.weakMatches
                    val statusMsg = when {
                        confident.isNotEmpty() -> {
                            val strongCount = confident.count {
                                it.matchTier == com.auralis.audio.domain.model.ArtworkMatchTier.STRONG
                            }
                            if (strongCount > 0) {
                                "Found $strongCount strong and ${confident.size - strongCount} possible match${if (confident.size - strongCount == 1) "" else "es"}"
                            } else {
                                "Found ${confident.size} possible artwork match${if (confident.size == 1) "" else "es"}"
                            }
                        }
                        weak.isNotEmpty() ->
                            "No confident match found (${weak.size} weak match${if (weak.size == 1) "" else "es"} hidden). Existing artwork preserved."
                        else ->
                            "No confident artwork match found. Existing artwork preserved."
                    }
                    _artworkSearch.update {
                        it.copy(
                            isSearching = false,
                            hasSearched = true,
                            results = confident,
                            weakResults = weak,
                            showWeakMatches = false,
                            // Never auto-select weak or rejected candidates
                            selectedCandidate = confident.firstOrNull(),
                            statusMessage = statusMsg
                        )
                    }
                },
                onFailure = { err ->
                    _artworkSearch.update {
                        it.copy(
                            isSearching = false,
                            hasSearched = true,
                            errorMessage = err.message ?: "Network error while searching artwork. Existing artwork preserved."
                        )
                    }
                }
            )
        }
    }

    fun toggleShowWeakArtworkMatches() {
        _artworkSearch.update { it.copy(showWeakMatches = !it.showWeakMatches) }
    }

    fun selectArtworkCandidate(candidate: OnlineArtworkCandidate) {
        _artworkSearch.update { it.copy(selectedCandidate = candidate) }
    }

    fun downloadAndApplySelectedArtwork(scope: ArtworkAssignmentScope) {
        val state = _artworkSearch.value
        val track = state.targetTrack ?: return
        val candidate = state.selectedCandidate ?: return
        viewModelScope.launch {
            _artworkSearch.update { it.copy(isDownloading = true, errorMessage = null, statusMessage = null) }
            val result = musicLibraryRepository.downloadAndAssignOnlineArtwork(track, candidate, scope)
            result.fold(
                onSuccess = {
                    _artworkSearch.update {
                        it.copy(
                            isDownloading = false,
                            statusMessage = "Saved offline (${scope.label}) · ${candidate.providerName}"
                        )
                    }
                },
                onFailure = { err ->
                    _artworkSearch.update {
                        it.copy(
                            isDownloading = false,
                            errorMessage = err.message ?: "Failed to download artwork"
                        )
                    }
                }
            )
        }
    }

    fun assignLocalArtworkUri(track: AudioTrack, imageUri: Uri, scope: ArtworkAssignmentScope) {
        viewModelScope.launch {
            _artworkSearch.update { it.copy(isDownloading = true, errorMessage = null) }
            val result = musicLibraryRepository.assignLocalArtworkUri(track, imageUri, scope)
            result.fold(
                onSuccess = {
                    _artworkSearch.update {
                        it.copy(isDownloading = false, statusMessage = "Assigned local image (${scope.label})")
                    }
                },
                onFailure = { err ->
                    _artworkSearch.update {
                        it.copy(isDownloading = false, errorMessage = err.message ?: "Could not load selected image")
                    }
                }
            )
        }
    }

    fun removeAssignedArtwork(track: AudioTrack, scope: ArtworkAssignmentScope) {
        viewModelScope.launch {
            musicLibraryRepository.removeAssignedArtwork(track, scope)
            _artworkSearch.update {
                it.copy(statusMessage = "Removed custom ${scope.label.lowercase()} artwork")
            }
        }
    }

    fun playTrackAt(index: Int) {
        launchSafe("playTrackAt", isPlaybackAction = true) { audioSessionRepository.playTrackAt(index) }
    }

    fun togglePlayPause() {
        launchSafe("togglePlayPause", isPlaybackAction = true) {
            if (audioSessionRepository.playbackState.value.isPlaying) {
                audioSessionRepository.pause()
            } else {
                audioSessionRepository.play()
            }
        }
    }

    fun stopPlayback() {
        launchSafe("stopPlayback", isPlaybackAction = true) {
            audioSessionRepository.stop()
        }
    }

    fun seekTo(positionMs: Long) {
        launchSafe("seekTo", isPlaybackAction = true) { audioSessionRepository.seekTo(positionMs) }
    }

    fun skipToNext() {
        launchSafe("skipToNext", isPlaybackAction = true) { audioSessionRepository.skipToNext() }
    }

    fun skipToPrevious() {
        launchSafe("skipToPrevious", isPlaybackAction = true) { audioSessionRepository.skipToPrevious() }
    }

    fun setRepeatMode(mode: RepeatMode) {
        launchSafe("setRepeatMode", isPlaybackAction = true) { audioSessionRepository.setRepeatMode(mode) }
    }

    fun setShuffleEnabled(enabled: Boolean) {
        launchSafe("setShuffleEnabled", isPlaybackAction = true) { audioSessionRepository.setShuffleEnabled(enabled) }
    }

    fun setPlaybackSpeed(speed: Float) {
        launchSafe("setPlaybackSpeed", isPlaybackAction = true) { audioSessionRepository.setPlaybackSpeed(speed) }
    }

    fun setPlaybackPitch(pitch: Float) {
        launchSafe("setPlaybackPitch", isPlaybackAction = true) { audioSessionRepository.setPlaybackPitch(pitch) }
    }

    fun resetPlaybackParameters() {
        launchSafe("resetPlaybackParameters", isPlaybackAction = true) { audioSessionRepository.resetPlaybackParameters() }
    }

    fun setVolume(volume: Float) {
        launchSafe("setVolume", isPlaybackAction = false) { audioSessionRepository.setVolume(volume) }
    }

    fun setMuted(muted: Boolean) {
        launchSafe("setMuted", isPlaybackAction = false) { audioSessionRepository.setMuted(muted) }
    }

    fun toggleMute() {
        launchSafe("toggleMute", isPlaybackAction = false) { audioSessionRepository.toggleMute() }
    }

    // Equalizer state actions (shared across Basic, Advanced, Expert and Graphic/Parametric)
    fun setEqualizerEnabled(enabled: Boolean) {
        viewModelScope.launch { audioSessionRepository.setEqualizerEnabled(enabled) }
    }

    fun setEqualizerTopology(topology: EqualizerTopology) {
        viewModelScope.launch { audioSessionRepository.setEqualizerTopology(topology) }
    }

    fun setPreampDb(preampDb: Float) {
        viewModelScope.launch { audioSessionRepository.setPreampDb(preampDb) }
    }

    fun setBassDb(bassDb: Float) {
        viewModelScope.launch { audioSessionRepository.setBassDb(bassDb) }
    }

    fun setTrebleDb(trebleDb: Float) {
        viewModelScope.launch { audioSessionRepository.setTrebleDb(trebleDb) }
    }

    fun setGainRangeDb(rangeDb: Float) {
        viewModelScope.launch { audioSessionRepository.setGainRangeDb(rangeDb) }
    }

    fun setStereoLinkEnabled(linked: Boolean) {
        viewModelScope.launch { audioSessionRepository.setStereoLinkEnabled(linked) }
    }

    fun selectParametricBand(bandId: String) {
        viewModelScope.launch { audioSessionRepository.selectParametricBand(bandId) }
    }

    fun addParametricBand() {
        viewModelScope.launch { audioSessionRepository.addParametricBand() }
    }

    fun removeParametricBand(bandId: String) {
        viewModelScope.launch { audioSessionRepository.removeParametricBand(bandId) }
    }

    fun setGraphicBandGain(bandIndex: Int, gainDb: Float) {
        viewModelScope.launch { audioSessionRepository.setGraphicBandGain(bandIndex, gainDb) }
    }

    fun setGraphicBandEnabled(bandIndex: Int, enabled: Boolean) {
        viewModelScope.launch { audioSessionRepository.setGraphicBandEnabled(bandIndex, enabled) }
    }

    fun updateParametricBand(
        bandId: String,
        enabled: Boolean? = null,
        frequencyHz: Float? = null,
        gainDb: Float? = null,
        qFactor: Float? = null,
        filterType: ParametricFilterType? = null,
        channel: EqChannelAssignment? = null
    ) {
        viewModelScope.launch {
            audioSessionRepository.updateParametricBand(
                bandId = bandId,
                enabled = enabled,
                frequencyHz = frequencyHz,
                gainDb = gainDb,
                qFactor = qFactor,
                filterType = filterType,
                channel = channel
            )
        }
    }

    fun resetEqualizer() {
        viewModelScope.launch { audioSessionRepository.resetEqualizer() }
    }

    // Audio Effects state actions
    fun updateEffects(transform: (AudioEffectsState) -> AudioEffectsState) {
        viewModelScope.launch { audioSessionRepository.updateEffects(transform) }
    }

    fun setReverbPreset(preset: ReverbPreset) {
        viewModelScope.launch { audioSessionRepository.setReverbPreset(preset) }
    }

    fun resetEffects() {
        viewModelScope.launch { audioSessionRepository.resetEffects() }
    }

    // Combined EQ Preset Manager actions
    fun applyPreset(preset: AudioPreset) {
        viewModelScope.launch { audioSessionRepository.applyPreset(preset) }
    }

    fun saveCustomPreset(name: String) {
        viewModelScope.launch { audioSessionRepository.saveCurrentAsPreset(name) }
    }

    fun updateCustomPreset(presetId: String) {
        viewModelScope.launch { audioSessionRepository.updateExistingPreset(presetId) }
    }

    fun renameCustomPreset(presetId: String, newName: String) {
        viewModelScope.launch { audioSessionRepository.renameCustomPreset(presetId, newName) }
    }

    fun duplicateCustomPreset(sourceId: String) {
        viewModelScope.launch {
            val copy = audioSessionRepository.duplicatePreset(sourceId)
            if (copy != null) {
                _presetTransferStatus.value = "Duplicated EQ preset '${copy.name}'"
            }
        }
    }

    fun exportAudioPreset(presetId: String, onExported: (String) -> Unit) {
        viewModelScope.launch {
            val json = audioSessionRepository.exportAudioPresetJson(presetId)
            if (json != null) {
                onExported(json)
            } else {
                _presetTransferStatus.value = "Could not export preset."
            }
        }
    }

    fun importAudioPresetJson(rawJson: String) {
        viewModelScope.launch {
            audioSessionRepository.importAudioPresetJson(rawJson).fold(
                onSuccess = { imported ->
                    _presetTransferStatus.value = "Imported & applied EQ preset '${imported.name}'"
                },
                onFailure = { err ->
                    _presetTransferStatus.value = err.message ?: "Invalid EQ preset JSON."
                }
            )
        }
    }

    fun deleteCustomPreset(id: String) {
        viewModelScope.launch { audioSessionRepository.deleteCustomPreset(id) }
    }

    // Dedicated Effect Preset Manager actions
    fun applyEffectPreset(preset: EffectPreset) {
        viewModelScope.launch { audioSessionRepository.applyEffectPreset(preset) }
    }

    fun saveCustomEffectPreset(name: String) {
        viewModelScope.launch { audioSessionRepository.saveCurrentEffectsAsPreset(name) }
    }

    fun updateCustomEffectPreset(presetId: String) {
        viewModelScope.launch { audioSessionRepository.updateExistingEffectPreset(presetId) }
    }

    fun renameCustomEffectPreset(presetId: String, newName: String) {
        viewModelScope.launch { audioSessionRepository.renameCustomEffectPreset(presetId, newName) }
    }

    fun duplicateEffectPreset(sourceId: String) {
        viewModelScope.launch {
            val copy = audioSessionRepository.duplicateEffectPreset(sourceId)
            if (copy != null) {
                _presetTransferStatus.value = "Duplicated effect preset '${copy.name}'"
            }
        }
    }

    fun exportEffectPreset(presetId: String, onExported: (String) -> Unit) {
        viewModelScope.launch {
            val json = audioSessionRepository.exportEffectPresetJson(presetId)
            if (json != null) {
                onExported(json)
            } else {
                _presetTransferStatus.value = "Could not export effect preset."
            }
        }
    }

    fun importEffectPresetJson(rawJson: String) {
        viewModelScope.launch {
            audioSessionRepository.importEffectPresetJson(rawJson).fold(
                onSuccess = { imported ->
                    _presetTransferStatus.value = "Imported & applied effect preset '${imported.name}'"
                },
                onFailure = { err ->
                    _presetTransferStatus.value = err.message ?: "Invalid Effect preset JSON."
                }
            )
        }
    }

    fun clearPresetTransferStatus() {
        _presetTransferStatus.value = null
    }

    fun deleteCustomEffectPreset(presetId: String) {
        viewModelScope.launch { audioSessionRepository.deleteCustomEffectPreset(presetId) }
    }

    // Visualizer actions (Auralis Visual Engine & Dual-Mode Oscilloscopes)
    fun setVisualizerEnabled(enabled: Boolean) {
        viewModelScope.launch { audioSessionRepository.setVisualizerEnabled(enabled) }
    }

    fun setVisualizerFullScreen(fullScreen: Boolean) {
        viewModelScope.launch { audioSessionRepository.setVisualizerFullScreen(fullScreen) }
    }

    fun updateVisualizerSensitivity(audio: Float, beat: Float) {
        viewModelScope.launch { audioSessionRepository.updateVisualizerSensitivity(audio, beat) }
    }

    fun updateVisualizerBrightness(brightness: Float) {
        viewModelScope.launch { audioSessionRepository.updateVisualizerBrightness(brightness) }
    }

    fun updateVisualizerTargetFps(fps: Int) {
        viewModelScope.launch { audioSessionRepository.updateVisualizerTargetFps(fps) }
    }

    fun updateVisualizerQuality(quality: VisualizerQuality) {
        viewModelScope.launch { audioSessionRepository.updateVisualizerQuality(quality) }
    }

    fun updateVisualizerDelayMs(delayMs: Int) {
        viewModelScope.launch { audioSessionRepository.updateVisualizerDelayMs(delayMs) }
    }

    fun setVisualizationMode(mode: VisualizationEngineMode) {
        viewModelScope.launch { audioSessionRepository.setVisualizationMode(mode) }
    }

    fun selectVisualization(visualizationId: String) {
        viewModelScope.launch { audioSessionRepository.selectVisualization(visualizationId) }
    }

    fun nextVisualization(categoryFilter: VisualizationCategory? = null) {
        viewModelScope.launch { audioSessionRepository.nextVisualization(categoryFilter) }
    }

    fun previousVisualization(categoryFilter: VisualizationCategory? = null) {
        viewModelScope.launch { audioSessionRepository.previousVisualization(categoryFilter) }
    }

    fun advanceSmartVisualization() {
        viewModelScope.launch { audioSessionRepository.advanceSmartVisualization() }
    }

    fun setVisualizationPerformanceMode(mode: VisualizationPerformanceMode) {
        viewModelScope.launch { audioSessionRepository.setPerformanceMode(mode) }
    }

    fun updateVisualizationAutoSwitchConfig(config: VisualizationAutoSwitchConfig) {
        viewModelScope.launch { audioSessionRepository.updateAutoSwitchConfig(config) }
    }

    fun enqueueVisualization(visualizationId: String, playNext: Boolean = false) {
        viewModelScope.launch { audioSessionRepository.enqueueVisualization(visualizationId, playNext) }
    }

    fun removeFromVisualizationQueue(index: Int) {
        viewModelScope.launch { audioSessionRepository.removeFromVisualizationQueue(index) }
    }

    fun clearVisualizationQueue() {
        viewModelScope.launch { audioSessionRepository.clearVisualizationQueue() }
    }

    fun selectVisualizationPlaylist(playlistId: String?) {
        viewModelScope.launch { audioSessionRepository.selectVisualizationPlaylist(playlistId) }
    }

    fun createVisualizationPlaylist(name: String, initialIds: List<String> = emptyList()) {
        viewModelScope.launch { audioSessionRepository.createVisualizationPlaylist(name, initialIds) }
    }

    fun addVisualizationToPlaylist(playlistId: String, visualizationId: String) {
        viewModelScope.launch { audioSessionRepository.addVisualizationToPlaylist(playlistId, visualizationId) }
    }

    fun removeVisualizationFromPlaylist(playlistId: String, visualizationId: String) {
        viewModelScope.launch { audioSessionRepository.removeVisualizationFromPlaylist(playlistId, visualizationId) }
    }

    fun deleteVisualizationPlaylist(playlistId: String) {
        viewModelScope.launch { audioSessionRepository.deleteVisualizationPlaylist(playlistId) }
    }

    fun updateVisualizationConfig(config: VisualizationConfig) {
        viewModelScope.launch { audioSessionRepository.updateVisualizationConfig(config) }
    }

    fun resetActiveVisualizationConfig() {
        viewModelScope.launch { audioSessionRepository.resetActiveVisualizationConfig() }
    }

    fun toggleFavoriteVisualization(visualizationId: String) {
        viewModelScope.launch { audioSessionRepository.toggleFavoriteVisualization(visualizationId) }
    }

    fun applyVisualPreset(preset: VisualPreset) {
        viewModelScope.launch { audioSessionRepository.applyVisualPreset(preset) }
    }

    fun saveCurrentAsVisualPreset(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { audioSessionRepository.saveCurrentAsVisualPreset(name) }
    }

    fun duplicateVisualPreset(presetId: String) {
        viewModelScope.launch { audioSessionRepository.duplicateVisualPreset(presetId) }
    }

    fun renameVisualPreset(presetId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { audioSessionRepository.renameVisualPreset(presetId, newName) }
    }

    fun deleteVisualPreset(presetId: String) {
        viewModelScope.launch { audioSessionRepository.deleteVisualPreset(presetId) }
    }

    fun exportVisualPresetJson(presetId: String, onExported: (String) -> Unit) {
        viewModelScope.launch {
            val json = audioSessionRepository.exportVisualPresetJson(presetId)
            if (json != null) {
                onExported(json)
            }
        }
    }

    fun importVisualPresetJson(rawJson: String) {
        viewModelScope.launch { audioSessionRepository.importVisualPresetJson(rawJson) }
    }

    fun clearVisualPresetStatus() {
        viewModelScope.launch { audioSessionRepository.clearVisualPresetStatus() }
    }

    fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {
        viewModelScope.launch { audioSessionRepository.updateOscilloscopeSettings(settings) }
    }

    fun resetOscilloscopeSettings() {
        viewModelScope.launch { audioSessionRepository.resetOscilloscopeSettings() }
    }

    // Laser Show controls & isolated presets
    fun updateLaserShowSettings(settings: LaserShowSettings) {
        viewModelScope.launch { audioSessionRepository.updateLaserShowSettings(settings) }
    }

    fun setLaserShowOperatingMode(mode: LaserShowOperatingMode) {
        viewModelScope.launch { audioSessionRepository.setLaserShowOperatingMode(mode) }
    }

    fun selectLaserShowScene(scene: LaserShowSceneType) {
        viewModelScope.launch { audioSessionRepository.selectLaserShowScene(scene) }
    }

    fun triggerNextLaserShowScene() {
        viewModelScope.launch { audioSessionRepository.triggerNextLaserShowScene() }
    }

    fun selectLaserShowBeamStyle(style: LaserShowBeamStyle) {
        viewModelScope.launch { audioSessionRepository.selectLaserShowBeamStyle(style) }
    }

    fun resetLaserShowSettings() {
        viewModelScope.launch { audioSessionRepository.resetLaserShowSettings() }
    }

    fun applyLaserShowPreset(preset: LaserShowPreset) {
        viewModelScope.launch { audioSessionRepository.applyLaserShowPreset(preset) }
    }

    fun saveCustomLaserShowPreset(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { audioSessionRepository.saveCustomLaserShowPreset(name) }
    }

    fun renameCustomLaserShowPreset(presetId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { audioSessionRepository.renameCustomLaserShowPreset(presetId, newName) }
    }

    fun duplicateLaserShowPreset(presetId: String) {
        viewModelScope.launch { audioSessionRepository.duplicateLaserShowPreset(presetId) }
    }

    fun deleteCustomLaserShowPreset(presetId: String) {
        viewModelScope.launch { audioSessionRepository.deleteCustomLaserShowPreset(presetId) }
    }

    fun clearLaserShowPresetStatus() {
        viewModelScope.launch { audioSessionRepository.clearLaserShowPresetStatus() }
    }

    fun launchLaserShow(scene: LaserShowSceneType? = null) {
        viewModelScope.launch {
            audioSessionRepository.setVisualizerEnabled(true)
            audioSessionRepository.setVisualizationMode(VisualizationEngineMode.LASER_SHOW)
            if (scene != null) {
                audioSessionRepository.selectLaserShowScene(scene)
            }
        }
    }

    fun onVisualizerTouchInput(nx: Float, ny: Float, isPressed: Boolean) {
        audioSessionRepository.onVisualizerTouchInput(nx, ny, isPressed)
    }

    fun setUiForegroundActive(active: Boolean) {
        isUiForegroundActive = active
        audioSessionRepository.setUiForegroundActive(active)
        if (!active) {
            spectrumPollingJob?.cancel()
            spectrumPollingJob = null
            if (_liveSpectrum.value.isActive) {
                _liveSpectrum.value = SpectrumSnapshot()
            }
        } else if (activeSpectrumTokens.isNotEmpty()) {
            ensureSpectrumPollingActive()
        }
    }

    fun setVisualizerSurfaceActive(surfaceToken: String, active: Boolean) {
        audioSessionRepository.setVisualizerSurfaceActive(surfaceToken, active)
    }

    fun setSpectrumConsumerActive(consumerToken: String, active: Boolean) {
        if (active) activeSpectrumTokens.add(consumerToken) else activeSpectrumTokens.remove(consumerToken)
        audioSessionRepository.setSpectrumConsumerActive(consumerToken, active)
        if (!isUiForegroundActive || activeSpectrumTokens.isEmpty()) {
            spectrumPollingJob?.cancel()
            spectrumPollingJob = null
            if (_liveSpectrum.value.isActive) {
                _liveSpectrum.value = SpectrumSnapshot()
            }
        } else {
            ensureSpectrumPollingActive()
        }
    }

    private fun ensureSpectrumPollingActive() {
        if (!isUiForegroundActive || activeSpectrumTokens.isEmpty()) return
        if (spectrumPollingJob?.isActive == true) return
        spectrumPollingJob = viewModelScope.launch(Dispatchers.Default) {
            var idleCycles = 0
            while (isActive && isUiForegroundActive && activeSpectrumTokens.isNotEmpty()) {
                val hasEnergy = audioSessionRepository.sampleSpectrumBars(spectrumScratch)
                val playing = audioSessionRepository.playbackState.value.isPlaying
                if (hasEnergy || playing) {
                    idleCycles = 0
                    _liveSpectrum.value = SpectrumSnapshot(
                        bands = spectrumScratch.toList(),
                        isActive = hasEnergy
                    )
                } else {
                    idleCycles++
                    if (_liveSpectrum.value.isActive) {
                        _liveSpectrum.value = SpectrumSnapshot()
                    }
                    if (idleCycles >= 6) {
                        // Stop polling once paused and bars have decayed cleanly to silence
                        break
                    }
                }
                delay(35L) // ~28 Hz smooth UI update without taxing main thread
            }
        }
    }

    // Auralis UI Studio & Design System actions
    fun beginUiStudioEdit() {
        val currentActive = uiProfileRepository.activeConfig.value.sanitized()
        if (!_studioState.value.isEditing) {
            studioUndoStack.clear()
            studioRedoStack.clear()
            _studioState.update {
                it.copy(
                    isEditing = true,
                    draftConfig = currentActive,
                    canUndo = false,
                    canRedo = false,
                    hasUnsavedChanges = false,
                    statusMessage = null,
                    errorMessage = null
                )
            }
        }
    }

    fun selectStudioScreen(screen: CustomizableScreenId) {
        _studioState.update { it.copy(selectedScreen = screen) }
    }

    fun setStudioLivePreviewAcrossApp(enabled: Boolean) {
        _studioState.update { it.copy(livePreviewAcrossApp = enabled) }
    }

    fun updateStudioDraft(transform: (UiConfig) -> UiConfig) {
        val state = _studioState.value
        val base = if (state.isEditing) state.draftConfig else uiProfileRepository.activeConfig.value
        val next = transform(base).sanitized()
        if (next == base) return
        if (studioUndoStack.size >= 30) {
            studioUndoStack.removeFirst()
        }
        studioUndoStack.addLast(base)
        studioRedoStack.clear()
        val active = uiProfileRepository.activeConfig.value
        val changeSummary = com.auralis.audio.ui.studio.UiStudioChangeDescriber.describeChange(base, next)
        _studioState.update {
            val nextChanges = if (changeSummary != null) {
                (listOf(changeSummary) + it.recentChanges.filterNot { item -> item == changeSummary }).take(8)
            } else {
                it.recentChanges
            }
            it.copy(
                isEditing = true,
                draftConfig = next,
                canUndo = studioUndoStack.isNotEmpty(),
                canRedo = false,
                hasUnsavedChanges = next != active,
                recentChanges = nextChanges,
                statusMessage = null,
                errorMessage = null
            )
        }
    }

    fun undoStudioDraft() {
        if (studioUndoStack.isEmpty()) return
        val previous = studioUndoStack.removeLast()
        val current = _studioState.value.draftConfig
        studioRedoStack.addLast(current)
        val active = uiProfileRepository.activeConfig.value
        _studioState.update {
            it.copy(
                isEditing = true,
                draftConfig = previous,
                canUndo = studioUndoStack.isNotEmpty(),
                canRedo = studioRedoStack.isNotEmpty(),
                hasUnsavedChanges = previous != active
            )
        }
    }

    fun redoStudioDraft() {
        if (studioRedoStack.isEmpty()) return
        val next = studioRedoStack.removeLast()
        val current = _studioState.value.draftConfig
        studioUndoStack.addLast(current)
        val active = uiProfileRepository.activeConfig.value
        _studioState.update {
            it.copy(
                isEditing = true,
                draftConfig = next,
                canUndo = studioUndoStack.isNotEmpty(),
                canRedo = studioRedoStack.isNotEmpty(),
                hasUnsavedChanges = next != active
            )
        }
    }

    fun applyStudioDraft() {
        val draft = _studioState.value.draftConfig.sanitized()
        launchSafe("applyStudioDraft") {
            val saved = uiProfileRepository.applyCustomConfig(draft)
            studioUndoStack.clear()
            studioRedoStack.clear()
            _studioState.update {
                it.copy(
                    isEditing = true,
                    draftConfig = saved.config,
                    livePreviewAcrossApp = false,
                    canUndo = false,
                    canRedo = false,
                    hasUnsavedChanges = false,
                    recentChanges = emptyList(),
                    statusMessage = "Applied '${saved.name}'",
                    errorMessage = null
                )
            }
        }
    }

    fun saveStudioDraftAsNewProfile(name: String) {
        val draft = _studioState.value.draftConfig.sanitized()
        launchSafe("saveStudioDraftAsNewProfile") {
            val created = uiProfileRepository.createProfile(name, draft)
            studioUndoStack.clear()
            studioRedoStack.clear()
            _studioState.update {
                it.copy(
                    isEditing = true,
                    draftConfig = created.config,
                    livePreviewAcrossApp = false,
                    canUndo = false,
                    canRedo = false,
                    hasUnsavedChanges = false,
                    recentChanges = emptyList(),
                    statusMessage = "Saved profile '${created.name}'",
                    errorMessage = null
                )
            }
        }
    }

    fun discardStudioDraft() {
        val active = uiProfileRepository.activeConfig.value.sanitized()
        studioUndoStack.clear()
        studioRedoStack.clear()
        _studioState.update {
            it.copy(
                isEditing = false,
                draftConfig = active,
                livePreviewAcrossApp = false,
                canUndo = false,
                canRedo = false,
                hasUnsavedChanges = false,
                recentChanges = emptyList(),
                statusMessage = "Discarded unsaved changes",
                errorMessage = null
            )
        }
    }

    fun restoreStudioDefaultsForCurrentSystem() {
        val system = _studioState.value.draftConfig.designSystem
        val factory = UiDesignSystemDefaults.presetFor(system)
        updateStudioDraft { factory }
        _studioState.update {
            it.copy(statusMessage = "Loaded factory defaults for ${system.displayName} (tap Apply to save)")
        }
    }

    fun switchDesignSystem(system: UiDesignSystem, loadIntoDraftIfEditing: Boolean = true) {
        launchSafe("switchDesignSystem") {
            val profile = uiProfileRepository.selectDesignSystem(system)
            studioUndoStack.clear()
            studioRedoStack.clear()
            _studioState.update { current ->
                current.copy(
                    draftConfig = if (loadIntoDraftIfEditing || !current.isEditing) profile.config else current.draftConfig,
                    canUndo = false,
                    canRedo = false,
                    hasUnsavedChanges = false,
                    recentChanges = listOf("Switched design system to ${system.displayName}"),
                    statusMessage = "Switched to ${system.displayName}",
                    errorMessage = null
                )
            }
        }
    }

    fun selectUiProfile(profileId: String) {
        launchSafe("selectUiProfile") {
            val profile = uiProfileRepository.selectProfile(profileId) ?: return@launchSafe
            studioUndoStack.clear()
            studioRedoStack.clear()
            _studioState.update {
                it.copy(
                    draftConfig = profile.config,
                    canUndo = false,
                    canRedo = false,
                    hasUnsavedChanges = false,
                    recentChanges = emptyList(),
                    statusMessage = "Active profile: ${profile.name}",
                    errorMessage = null
                )
            }
        }
    }

    fun createUiProfile(name: String) {
        val base = if (_studioState.value.isEditing) {
            _studioState.value.draftConfig
        } else {
            uiProfileRepository.activeConfig.value
        }
        launchSafe("createUiProfile") {
            val created = uiProfileRepository.createProfile(name, base)
            studioUndoStack.clear()
            studioRedoStack.clear()
            _studioState.update {
                it.copy(
                    draftConfig = created.config,
                    canUndo = false,
                    canRedo = false,
                    hasUnsavedChanges = false,
                    statusMessage = "Created profile '${created.name}'",
                    errorMessage = null
                )
            }
        }
    }

    fun duplicateUiProfile(profileId: String) {
        launchSafe("duplicateUiProfile") {
            val copy = uiProfileRepository.duplicateProfile(profileId) ?: return@launchSafe
            studioUndoStack.clear()
            studioRedoStack.clear()
            _studioState.update {
                it.copy(
                    draftConfig = copy.config,
                    canUndo = false,
                    canRedo = false,
                    hasUnsavedChanges = false,
                    statusMessage = "Duplicated '${copy.name}'",
                    errorMessage = null
                )
            }
        }
    }

    fun renameUiProfile(profileId: String, newName: String) {
        launchSafe("renameUiProfile") {
            val renamed = uiProfileRepository.renameProfile(profileId, newName) ?: return@launchSafe
            _studioState.update {
                it.copy(statusMessage = "Renamed profile to '${renamed.name}'", errorMessage = null)
            }
        }
    }

    fun deleteUiProfile(profileId: String) {
        launchSafe("deleteUiProfile") {
            val deleted = uiProfileRepository.deleteProfile(profileId)
            if (deleted) {
                val nowActive = uiProfileRepository.activeConfig.value
                studioUndoStack.clear()
                studioRedoStack.clear()
                _studioState.update {
                    it.copy(
                        draftConfig = nowActive,
                        canUndo = false,
                        canRedo = false,
                        hasUnsavedChanges = false,
                        statusMessage = "Deleted custom UI profile",
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun exportUiProfileJson(profileId: String, onExported: (String) -> Unit) {
        launchSafe("exportUiProfileJson") {
            val json = uiProfileRepository.exportProfileJson(profileId)
            if (json != null) {
                onExported(json)
            } else {
                _studioState.update { it.copy(errorMessage = "Could not export UI profile.") }
            }
        }
    }

    fun importUiProfileJson(rawJson: String) {
        launchSafe("importUiProfileJson") {
            uiProfileRepository.importProfileJson(rawJson, applyImmediately = true).fold(
                onSuccess = { imported ->
                    studioUndoStack.clear()
                    studioRedoStack.clear()
                    _studioState.update {
                        it.copy(
                            draftConfig = imported.config,
                            canUndo = false,
                            canRedo = false,
                            hasUnsavedChanges = false,
                            statusMessage = "Imported & applied '${imported.name}'",
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _studioState.update {
                        it.copy(errorMessage = err.message ?: "Invalid UI profile JSON.")
                    }
                }
            )
        }
    }

    fun clearStudioStatus() {
        _studioState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    // =====================================================================
    // QUICK SETTINGS-STYLE FEATURE TILE CUSTOMIZATION & NAVIGATION FOCUS
    // =====================================================================

    private fun updateFeatureCustomization(
        transform: (FeatureCustomizationState) -> FeatureCustomizationState
    ) {
        val base = _optimisticFeatureCustomization.value ?: uiState.value.featureCustomization
        val next = FeatureTileRegistry.sanitize(transform(base))
        _optimisticFeatureCustomization.value = next
        launchSafe("saveFeatureCustomization") {
            settingsRepository.saveFeatureCustomization(next)
            if (_optimisticFeatureCustomization.value == next) {
                _optimisticFeatureCustomization.value = null
            }
        }
    }

    fun addFeatureTile(
        destination: FeatureTileDestination,
        featureId: String,
        targetIndex: Int? = null
    ) {
        updateFeatureCustomization { current ->
            current.addFeature(
                destination = destination,
                featureId = featureId,
                targetIndex = targetIndex,
                validator = FeatureTileRegistry::isSupportedIn
            )
        }
    }

    fun removeFeatureTile(
        destination: FeatureTileDestination,
        featureId: String
    ) {
        updateFeatureCustomization { current ->
            current.removeFeature(
                destination = destination,
                featureId = featureId,
                canRemove = FeatureTileRegistry::isRemovableIn
            )
        }
    }

    fun reorderFeatureTile(
        destination: FeatureTileDestination,
        fromIndex: Int,
        toIndex: Int
    ) {
        updateFeatureCustomization { current ->
            current.reorderFeature(destination, fromIndex, toIndex)
        }
    }

    fun moveFeatureTile(
        destination: FeatureTileDestination,
        featureId: String,
        toIndex: Int
    ) {
        updateFeatureCustomization { current ->
            current.moveFeatureToIndex(destination, featureId, toIndex)
        }
    }

    fun restoreFeatureDefaults(destination: FeatureTileDestination) {
        updateFeatureCustomization { current ->
            FeatureTileRegistry.restoreDefaultFor(current, destination)
        }
    }

    fun restoreAllFeatureDefaults() {
        updateFeatureCustomization { FeatureTileRegistry.defaultState() }
    }

    fun requestAudioStudioFocus(target: AudioStudioFocusTarget) {
        _pendingAudioStudioFocus.value = target
    }

    fun consumeAudioStudioFocus() {
        _pendingAudioStudioFocus.value = null
    }

    fun requestPlayerSheet(sheet: PlayerQuickSheetRequest) {
        _pendingPlayerSheet.value = sheet
    }

    fun consumePlayerSheet() {
        _pendingPlayerSheet.value = null
    }

    fun requestVisualizerFocusPresets() {
        _pendingVisualizerFocusPresets.value = true
    }

    fun consumeVisualizerFocusPresets() {
        _pendingVisualizerFocusPresets.value = false
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AuralisMainViewModel::class.java)) {
                return AuralisMainViewModel(
                    audioSessionRepository = container.audioSessionRepository,
                    musicLibraryRepository = container.musicLibraryRepository,
                    presetRepository = container.presetRepository,
                    settingsRepository = container.settingsRepository,
                    uiProfileRepository = container.uiProfileRepository
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
