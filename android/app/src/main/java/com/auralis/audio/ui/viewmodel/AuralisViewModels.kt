package com.auralis.audio.ui.viewmodel

import android.graphics.Bitmap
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
import com.auralis.audio.di.AppContainer
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.AppSettings
import com.auralis.audio.domain.model.ArtworkAssignmentScope
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioOutputRouting
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.ControlMode
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.LibrarySortOrder
import com.auralis.audio.domain.model.LibraryTab
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.domain.model.ShaderLibraryCollection
import com.auralis.audio.domain.model.ShaderLibraryEntry
import com.auralis.audio.domain.model.ShaderLibraryFilter
import com.auralis.audio.domain.model.ShaderLibraryQuery
import com.auralis.audio.domain.model.ShaderLibraryQueryEngine
import com.auralis.audio.domain.model.ShaderLibrarySortOrder
import com.auralis.audio.domain.model.ThemePreference
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.dsp.AuralisEffectsAudioProcessor
import com.auralis.audio.dsp.AuralisEqAudioProcessor
import com.auralis.audio.visualization.shader.ShaderThumbnailManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShaderLibraryUiState(
    val allEntries: List<ShaderLibraryEntry> = emptyList(),
    val filteredEntries: List<ShaderLibraryEntry> = emptyList(),
    val query: ShaderLibraryQuery = ShaderLibraryQuery(),
    val availableCategories: List<String> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val thumbnailRevision: Long = 0L,
    val statusMessage: String? = null
)

data class OnlineArtworkSearchUiState(
    val targetTrack: AudioTrack? = null,
    val isSearching: Boolean = false,
    val isDownloading: Boolean = false,
    val queryTitle: String = "",
    val queryArtist: String = "",
    val queryAlbum: String = "",
    val results: List<OnlineArtworkCandidate> = emptyList(),
    val selectedCandidate: OnlineArtworkCandidate? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class AuralisUiState(
    val settings: AppSettings = AppSettings(),
    val playback: PlaybackState = PlaybackState(),
    val library: LibraryState = LibraryState(),
    val artworkSearch: OnlineArtworkSearchUiState = OnlineArtworkSearchUiState(),
    val equalizer: EqualizerState = EqualizerState(),
    val effects: AudioEffectsState = AudioEffectsState(),
    val visualizer: VisualizerState = VisualizerState(),
    val shaderLibrary: ShaderLibraryUiState = ShaderLibraryUiState(),
    val presets: List<AudioPreset> = emptyList(),
    val effectPresets: List<EffectPreset> = emptyList(),
    val eqDiagnostics: AuralisEqAudioProcessor.EqDiagnostics = AuralisEqAudioProcessor.EqDiagnostics(),
    val effectsDiagnostics: AuralisEffectsAudioProcessor.EffectsDiagnostics = AuralisEffectsAudioProcessor.EffectsDiagnostics(),
    val presetTransferStatus: String? = null
)

/**
 * Shared ViewModel bridging the UI layer to [AudioSessionRepository], [MusicLibraryRepository],
 * [PresetRepository], and [SettingsRepository]. Switching Basic/Advanced/Expert modes or
 * navigating between Player, EQ, Effects, and Visualizer never resets playback or DSP state.
 */
class AuralisMainViewModel(
    private val audioSessionRepository: AudioSessionRepository,
    private val musicLibraryRepository: MusicLibraryRepository,
    private val presetRepository: PresetRepository,
    private val settingsRepository: SettingsRepository,
    private val shaderThumbnailManager: ShaderThumbnailManager? = null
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
    private val _shaderLibraryQuery = MutableStateFlow(ShaderLibraryQuery())
    private val _shaderLibraryStatus = MutableStateFlow<String?>(null)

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
        val shaderLibrary: ShaderLibraryUiState
    )

    private val shaderLibraryStateFlow = combine(
        audioSessionRepository.shaderLibraryEntries,
        _shaderLibraryQuery,
        shaderThumbnailManager?.thumbnailRevision ?: flowOf(0L),
        _shaderLibraryStatus
    ) { entries, query, thumbRev, statusMsg ->
        ShaderLibraryUiState(
            allEntries = entries,
            filteredEntries = ShaderLibraryQueryEngine.applyQuery(entries, query),
            query = query,
            availableCategories = ShaderLibraryQueryEngine.availableCategories(entries),
            availableTags = ShaderLibraryQueryEngine.availableTags(entries),
            thumbnailRevision = thumbRev,
            statusMessage = statusMsg
        )
    }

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
            shaderLibraryStateFlow
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            ExtraStateTuple(
                visualizer = values[0] as VisualizerState,
                artworkSearch = values[1] as OnlineArtworkSearchUiState,
                presets = values[2] as List<AudioPreset>,
                effectPresets = values[3] as List<EffectPreset>,
                presetTransferStatus = values[4] as String?,
                playbackErrorOverride = values[5] as String?,
                shaderLibrary = values[6] as ShaderLibraryUiState
            )
        }
    ) { core, extra ->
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
            shaderLibrary = extra.shaderLibrary,
            presets = extra.presets,
            effectPresets = extra.effectPresets,
            eqDiagnostics = audioSessionRepository.eqDiagnostics,
            effectsDiagnostics = audioSessionRepository.effectsDiagnostics,
            presetTransferStatus = extra.presetTransferStatus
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
            queryTitle = track.title,
            queryArtist = if (track.artist == "Local File" || track.artist == "Unknown Artist") "" else track.artist,
            queryAlbum = if (track.album == "Device Storage" || track.album == "Unknown Album") "" else track.album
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
                it.copy(isSearching = true, errorMessage = null, statusMessage = null, selectedCandidate = null)
            }
            val res = musicLibraryRepository.searchOnlineArtwork(
                title = current.queryTitle,
                artist = current.queryArtist,
                album = current.queryAlbum
            )
            res.fold(
                onSuccess = { list ->
                    _artworkSearch.update {
                        it.copy(
                            isSearching = false,
                            results = list,
                            selectedCandidate = list.firstOrNull(),
                            statusMessage = if (list.isEmpty()) "No matching artwork found for this query." else "Found ${list.size} artwork candidates"
                        )
                    }
                },
                onFailure = { err ->
                    _artworkSearch.update {
                        it.copy(
                            isSearching = false,
                            errorMessage = err.message ?: "Network error while searching artwork"
                        )
                    }
                }
            )
        }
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

    // Visualizer actions (Shader Engine & Dual-Mode Oscilloscopes)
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

    fun setVisualizationMode(mode: VisualizationEngineMode) {
        viewModelScope.launch { audioSessionRepository.setVisualizationMode(mode) }
    }

    fun selectShader(shaderId: String) {
        viewModelScope.launch { audioSessionRepository.selectShader(shaderId) }
    }

    fun updateIsfInputValue(inputName: String, value: IsfInputValue) {
        viewModelScope.launch { audioSessionRepository.updateIsfInputValue(inputName, value) }
    }

    fun selectIsfImageUri(inputName: String, uri: Uri) {
        viewModelScope.launch { audioSessionRepository.selectIsfImageUri(inputName, uri) }
    }

    fun triggerIsfEvent(inputName: String) {
        viewModelScope.launch { audioSessionRepository.triggerIsfEvent(inputName) }
    }

    fun resetIsfInputsToDefaults() {
        viewModelScope.launch { audioSessionRepository.resetIsfInputsToDefaults() }
    }

    fun importShaderFromUri(uri: Uri) {
        viewModelScope.launch {
            val status = audioSessionRepository.importShaderFromUri(uri)
            _shaderLibraryStatus.value = status
        }
    }

    fun importIsfFromUri(uri: Uri) {
        importShaderFromUri(uri)
    }

    fun deleteLocalShader(shaderId: String) {
        viewModelScope.launch {
            val removed = audioSessionRepository.deleteLocalShader(shaderId)
            _shaderLibraryStatus.value = if (removed) {
                "Deleted imported shader from local library."
            } else {
                "Built-in shaders cannot be deleted."
            }
        }
    }

    fun setShaderLibraryCollection(collection: ShaderLibraryCollection) {
        _shaderLibraryQuery.update { q ->
            val nextSort = if (collection == ShaderLibraryCollection.RECENTLY_USED) {
                ShaderLibrarySortOrder.RECENTLY_USED
            } else {
                q.sortOrder
            }
            q.copy(collection = collection, sortOrder = nextSort)
        }
    }

    fun setShaderLibrarySearchQuery(search: String) {
        _shaderLibraryQuery.update { it.copy(searchQuery = search) }
    }

    fun setShaderLibrarySortOrder(order: ShaderLibrarySortOrder) {
        _shaderLibraryQuery.update { it.copy(sortOrder = order) }
    }

    fun updateShaderLibraryFilter(transform: (ShaderLibraryFilter) -> ShaderLibraryFilter) {
        _shaderLibraryQuery.update { it.copy(filter = transform(it.filter)) }
    }

    fun resetShaderLibraryFilters() {
        _shaderLibraryQuery.value = ShaderLibraryQuery()
    }

    fun toggleShaderFavorite(shaderId: String) {
        viewModelScope.launch { audioSessionRepository.toggleShaderFavorite(shaderId) }
    }

    fun addShaderTag(shaderId: String, tag: String) {
        viewModelScope.launch { audioSessionRepository.addShaderTag(shaderId, tag) }
    }

    fun removeShaderTag(shaderId: String, tag: String) {
        viewModelScope.launch { audioSessionRepository.removeShaderTag(shaderId, tag) }
    }

    fun setShaderCategory(shaderId: String, category: String?) {
        viewModelScope.launch { audioSessionRepository.setShaderCategory(shaderId, category) }
    }

    fun setBuiltInShaderAvailable(shaderId: String, available: Boolean) {
        viewModelScope.launch {
            audioSessionRepository.setBuiltInShaderAvailable(shaderId, available)
            _shaderLibraryStatus.value = if (available) {
                "Built-in shader restored to library."
            } else {
                "Built-in shader hidden (can be restored anytime)."
            }
        }
    }

    fun restoreBuiltInShaders() {
        viewModelScope.launch {
            val restoredCount = audioSessionRepository.restoreBuiltInShaders()
            _shaderLibraryStatus.value = if (restoredCount > 0) {
                "Restored $restoredCount built-in shader(s) to library."
            } else {
                "All built-in shaders are already available."
            }
        }
    }

    fun clearShaderLibraryStatus() {
        _shaderLibraryStatus.value = null
    }

    fun clearIsfImportStatus() {
        viewModelScope.launch { audioSessionRepository.clearIsfImportStatus() }
    }

    fun requestShaderThumbnail(entry: ShaderLibraryEntry, forceRegenerate: Boolean = false) {
        shaderThumbnailManager?.requestThumbnail(entry, forceRegenerate)
    }

    fun getCachedShaderThumbnail(entry: ShaderLibraryEntry): Bitmap? =
        shaderThumbnailManager?.getMemoryCachedBitmap(entry)

    fun isShaderThumbnailFailed(entry: ShaderLibraryEntry): Boolean =
        shaderThumbnailManager?.isGenerationFailed(entry) ?: false

    fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {
        viewModelScope.launch { audioSessionRepository.updateOscilloscopeSettings(settings) }
    }

    fun resetOscilloscopeSettings() {
        viewModelScope.launch { audioSessionRepository.resetOscilloscopeSettings() }
    }

    fun onVisualizerTouchInput(nx: Float, ny: Float, isPressed: Boolean) {
        audioSessionRepository.onVisualizerTouchInput(nx, ny, isPressed)
    }

    fun setVisualizerSurfaceActive(surfaceToken: String, active: Boolean) {
        audioSessionRepository.setVisualizerSurfaceActive(surfaceToken, active)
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
                    shaderThumbnailManager = container.shaderThumbnailManager
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
